package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.util.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.joml.Vector3f;

final class CannonLobeFish extends WaterAnimal {
    static final String ID="cannon_lobe_fish", DROP=ID+"_sac";
    static DeferredHolder<EntityType<?>, EntityType<CannonLobeFish>> TYPE;
    private static final ResourceLocation SHELF=ResourceLocation.parse("miststar:rainbow_shelf");
    private static final EntityDataAccessor<Integer> LOBE=SynchedEntityData.defineId(CannonLobeFish.class,EntityDataSerializers.INT);
    private static final DustParticleOptions COAT=new DustParticleOptions(new Vector3f(.29f,.15f,.075f),.79f);
    private static final DustParticleOptions METAL=new DustParticleOptions(new Vector3f(.83f,.89f,.95f),.72f);
    private static final int CAPACITY=3, RECOVERY=2400;
    private int stock=CAPACITY, refill, cooldown, pursuit, flee, recoil;
    private Vec3 course=Vec3.ZERO;
    private Vec3 ball, velocity, offset;
    private LivingEntity latched;
    private int remaining, fuse;
    final VolleyCombat volley=new VolleyCombat();

    static void register() {
        TYPE=Wildlife.animal(ID,CannonLobeFish::new,.42f,.21f,()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,8));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    CannonLobeFish(EntityType<? extends CannonLobeFish> type,Level world) { super(type,world); }

    static boolean habitat(EntityType<CannonLobeFish> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION) {
            var biome=w.getBiome(p);
            if ((!biome.is(SHELF) && !biome.is(DrapeWorm.ABYSS)) || p.getY()<w.getSeaLevel()-16) return false;
            if (w.getEntitiesOfClass(CannonLobeFish.class,new AABB(p).inflate(24),Entity::isAlive).size()>=8) return false;
        }
        return w.hasChunkAt(p) && w.isWaterAt(p) && w.getBlockState(p).getCollisionShape(w,p).isEmpty();
    }
    @Override public int getMaxSpawnClusterSize() { return 4; }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(LOBE,0);
    }
    int firedLobe() { return entityData.get(LOBE); }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Stock",stock);
        tag.putInt("Refill",refill);
        tag.putInt("ShotDelay",cooldown);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        stock=tag.contains("Stock")?Mth.clamp(tag.getInt("Stock"),0,CAPACITY):CAPACITY;
        refill=stock==CAPACITY?0:Mth.clamp(tag.getInt("Refill"),1,RECOVERY);
        cooldown=Mth.clamp(tag.getInt("ShotDelay"),0,60);
    }

    private boolean eligible(LivingEntity e) {
        if (e==this || !e.isAlive() || e.level()!=level() || e.isSpectator() || !e.isInWater() || isAlliedTo(e)) return false;
        return !(e instanceof Player p) || (!p.isCreative() && level().getDifficulty()!=Difficulty.PEACEFUL);
    }
    private void evade(Vec3 danger,int ticks) {
        course=position().subtract(danger).normalize();
        flee=ticks;
    }
    void retaliate(LivingEntity attacker) {
        if (stock==0 || !eligible(attacker)) return;
        setTarget(attacker);
        pursuit=220;
        cooldown=Math.max(cooldown,12+random.nextInt(12));
    }
    @Override public boolean hurt(DamageSource hit,float amount) {
        if (!super.hurt(hit,amount)) return false;
        if (isAlive() && level() instanceof ServerLevel && hit.getEntity() instanceof LivingEntity attacker && eligible(attacker)) {
            evade(attacker.position(),18);
            if (!(attacker instanceof CannonLobeFish)) {
                retaliate(attacker);
                for (var peer:level().getEntitiesOfClass(CannonLobeFish.class,getBoundingBox().inflate(10),
                        f->f!=this && f.isAlive() && f.isInWater() && f.stock>0 && f.getTarget()==null && f.hasLineOfSight(this)))
                    peer.retaliate(attacker);
            }
        }
        return true;
    }
    boolean readyToShoot() { return stock>0 && ball==null && recoil==0; }
    int availableRounds() { return stock; }
    Vec3 nozzle(int side) {
        int index=side*(CAPACITY-stock+1);
        var nozzle=CannonLobeFishGeometry.nozzle(tickCount,index);
        Vec3 out=new Vec3(nozzle.x(),-nozzle.y(),-nozzle.z()).scale(CannonLobeFishGeometry.BLOCK_PER_UNIT)
                .yRot(-getYRot()*Mth.DEG_TO_RAD);
        return getBoundingBox().getCenter().add(out);
    }
    void shoot(Vec3 aim,int side) {
        int index=side*(CAPACITY-stock+1);
        ball=nozzle(side);
        velocity=aim.subtract(ball).normalize().scale(.58);
        remaining=DayNightEcology.active(level())?24:20;
        entityData.set(LOBE,index);
        recoil=5;
        cooldown=42;
        refill=DayNightEcology.active(level())?56:RECOVERY;
        if (--stock==0) {
            setTarget(null);
            evade(aim,80);
        }
    }
    private boolean clear(Vec3 a,Vec3 b) {
        return level().clip(new ClipContext(a,b,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()==HitResult.Type.MISS;
    }

    // 每鱼同一时间仅有一枚在途钠球，先截断方块后的射线再取最近的拦截者
    private void trace(ServerLevel w) {
        Vec3 end=ball.add(velocity);
        if (!w.hasChunkAt(BlockPos.containing(end))) { ball=null; return; }
        var wall=w.clip(new ClipContext(ball,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this));
        var hit=ProjectileUtil.getEntityHitResult(w,this,ball,wall.getLocation(),new AABB(ball,end).inflate(.08),
                e->e instanceof LivingEntity living && eligible(living) && e.isPickable(),.05f);
        if (hit!=null) {
            latched=(LivingEntity)hit.getEntity();
            ball=hit.getLocation();
            offset=ball.subtract(latched.position());
            fuse=6;
        } else if (wall.getType()!=HitResult.Type.MISS || --remaining==0 || !w.isWaterAt(BlockPos.containing(end))) {
            ball=null;
            return;
        } else {
            ball=end;
            for (var peer:w.getEntitiesOfClass(CannonLobeFish.class,new AABB(ball,ball).inflate(.9),f->f!=this && f.isAlive()))
                peer.evade(ball,9);
        }
        w.sendParticles(COAT,ball.x,ball.y,ball.z,2,.012,.012,.012,0);
    }
    private void react(ServerLevel w) {
        if (!eligible(latched)) { latched=null; ball=null; return; }
        ball=latched.position().add(offset);
        w.sendParticles(fuse>3?COAT:METAL,ball.x,ball.y,ball.z,2,.024,.024,.024,0);
        w.sendParticles(ParticleTypes.BUBBLE,ball.x,ball.y,ball.z,3,.08,.08,.08,.04);
        if (--fuse>0) return;
        w.playSound(null,ball.x,ball.y,ball.z,SoundEvents.GENERIC_EXPLODE.value(),SoundSource.NEUTRAL,.43f,1.65f);
        w.sendParticles(ParticleTypes.BUBBLE,ball.x,ball.y,ball.z,20,.24,.24,.24,.13);
        // 生物伤害沿用锥齿鱼矿甲的减伤路径，不创建爆炸或改动方块
        for (var e:w.getEntitiesOfClass(LivingEntity.class,new AABB(ball,ball).inflate(1.3),this::eligible)) {
            if (e==latched || (e.getBoundingBox().getCenter().distanceToSqr(ball)<1.69 && clear(ball,e.getBoundingBox().getCenter())))
                e.hurt(DayNightEcology.active(w)?damageSources().thrown(this,this):damageSources().mobAttack(this),
                        e==latched?CombatTiers.damage(this):2);
        }
        latched=null;
        ball=null;
    }
    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel w)) return;
        if (recoil>0 && --recoil==0) entityData.set(LOBE,0);
        if (cooldown>0) cooldown--;
        if (ball!=null) {
            if (latched==null) trace(w);
            else react(w);
        }
        if (refill>0 && isInWater() && --refill==0) stock=CAPACITY;
    }

    private void school() {
        var peers=level().getEntitiesOfClass(CannonLobeFish.class,getBoundingBox().inflate(7),f->f!=this && f.isAlive() && f.isInWater());
        Vec3 center=Vec3.ZERO;
        for (var f:peers) center=center.add(f.position());
        if (!peers.isEmpty()) {
            var delta=center.scale(1.0/peers.size()).subtract(position());
            if (delta.lengthSqr()>5) { course=delta.normalize(); return; }
        }
        double a=random.nextDouble()*Math.PI*2;
        course=new Vec3(Math.cos(a),random.nextDouble()*.44-.22,Math.sin(a));
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isEffectiveAi() || !isInWater()) { super.travel(input); return; }
        if (volley.swimming(this)) return;
        boolean turn=false;
        double speed=.064;
        if (getTarget()!=null && (!DayNightEcology.active(level()) && --pursuit<=0 || !eligible(getTarget()) || distanceToSqr(getTarget())>256
                || getTarget() instanceof SighWhale whale && !whale.isBaby())) setTarget(null);
        if (flee>0) {
            flee--;
            speed=.23;
        } else {
            if (stock>0 && getTarget()==null && tickCount%30==0) {
                for (var calf:level().getEntitiesOfClass(SighWhale.class,getBoundingBox().inflate(10),
                        s->s.isBaby() && eligible(s) && hasLineOfSight(s))) {
                    setTarget(calf);
                    pursuit=180;
                    break;
                }
            }
            var target=getTarget();
            if (target!=null) {
                var center=getBoundingBox().getCenter();
                var aim=target.getBoundingBox().getCenter();
                var delta=aim.subtract(center);
                double reach=delta.horizontalDistance();
                if (reach<1.8) {
                    course=reach<.01?new Vec3(1,0,0):delta.normalize().reverse();
                    speed=.17;
                } else if (reach>8 || Math.abs(delta.y)>reach*.65 || !clear(center,aim)) {
                    course=delta.normalize();
                    speed=.14;
                } else {
                    turn=true;
                    float yaw=(float)Math.toDegrees(Math.atan2(delta.z,delta.x));
                    int side=Math.abs(Mth.wrapDegrees(yaw-getYRot()))<=90?1:-1;
                    if (side<0) yaw+=180;
                    setYRot(Mth.approachDegrees(getYRot(),yaw,16));
                    course=new Vec3(0,Mth.clamp(delta.y,-1,1),0);
                    if (!DayNightEcology.active(level()) && cooldown==0 && ball==null && stock>0 && Math.abs(Mth.wrapDegrees(yaw-getYRot()))<3)
                        shoot(aim,side);
                }
            } else if (tickCount%56==0 || course.lengthSqr()<.0001) school();
        }
        var ahead=BlockPos.containing(position().add(course.scale(.6)));
        if (horizontalCollision || verticalCollision || !level().hasChunkAt(ahead) || !level().isWaterAt(ahead)) {
            course=new Vec3(-course.x,position().y>=level().getSeaLevel()-2?-.42:-course.y,-course.z).normalize();
        }
        var v=getDeltaMovement().lerp(course.scale(speed),.26);
        setDeltaMovement(v);
        move(MoverType.SELF,v);
        if (!turn && v.horizontalDistanceSqr()>.00001) setYRot((float)Math.toDegrees(Math.atan2(-v.x,v.z)));
        yBodyRot=yHeadRot=getYRot();
    }
}
