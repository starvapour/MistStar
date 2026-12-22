package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class CavitationEel extends WaterAnimal {
    static final String ID="cavitation_eel", DROP=ID+"_fin_web";
    static DeferredHolder<EntityType<?>, EntityType<CavitationEel>> TYPE;
    private static final ResourceLocation SHELF=ResourceLocation.parse("miststar:rainbow_shelf");
    private static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(CavitationEel.class,EntityDataSerializers.BYTE);
    static final byte CRUISE=0, BURST=1, GLIDE=2;
    private Vec3 course=Vec3.ZERO, flight=Vec3.ZERO;
    private LivingEntity prey;
    private int rest,arc;
    final VolleyCombat volley=new VolleyCombat();

    static void register() {
        TYPE=Wildlife.animal(ID,CavitationEel::new,1.72f,.84f,()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,32));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    CavitationEel(EntityType<? extends CavitationEel> type,Level level) { super(type,level); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE,CRUISE);
    }
    byte mode() { return entityData.get(MODE); }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(3.3); }
    static boolean habitat(EntityType<CavitationEel> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (!w.hasChunkAt(p) || !w.isWaterAt(p) || !w.getBlockState(p).getCollisionShape(w,p).isEmpty()) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        int depth=w.getSeaLevel()-p.getY();
        var biome=w.getBiome(p);
        if (depth<3 || depth>9 || !(biome.is(SHELF) || biome.is(DrapeWorm.ABYSS)) || !w.canSeeSkyFromBelowWater(p)) return false;
        for (int x=-3;x<=3;x+=3) for (int z=-3;z<=3;z+=3) {
            var q=p.offset(x,0,z);
            if (!w.hasChunkAt(q) || !w.isWaterAt(q.below()) || !w.isWaterAt(q) || !w.isWaterAt(q.above())) return false;
        }
        return w.getEntitiesOfClass(CavitationEel.class,new AABB(p).inflate(80),Entity::isAlive).isEmpty();
    }
    boolean eligible(LivingEntity e) {
        if (!e.isAlive() || e.isPassenger() || e.isSpectator() || e.level()!=level() || e.isInWater() || e.onGround()) return false;
        if (e instanceof Player p) {
            if (p.isCreative() || !p.isFallFlying() || level().getDifficulty()==Difficulty.PEACEFUL) return false;
        } else if (!(e instanceof Mob m) || m.isPersistenceRequired() || m.isLeashed() || m.hasCustomName()
                || !(e.getType()==Wildlife.JELLY.get() || e.getType()==Wildlife.AUK.get() || e instanceof SeaJetHunter
                || e instanceof FlyingAnimal bird && bird.isFlying() && e.getBbWidth()<1.5f)) return false;
        // 以猎物下方的实际水面为准，排除高空、陆地和有顶棚的水池
        var pos=e.blockPosition();
        if (!level().hasChunkAt(pos) || !level().canSeeSky(pos)) return false;
        for (int i=1;i<=6;i++) {
            var q=pos.below(i);
            if (level().isWaterAt(q)) return level().isWaterAt(q.below());
            if (!level().isEmptyBlock(q)) break;
        }
        return false;
    }
    private boolean clear(Vec3 v) {
        var box=getBoundingBox().expandTowards(v).inflate(.05);
        return level().hasChunkAt(BlockPos.containing(box.minX,box.minY,box.minZ))
                && level().hasChunkAt(BlockPos.containing(box.maxX,box.maxY,box.maxZ))
                && !level().getBlockCollisions(this,box).iterator().hasNext()
                && level().getEntitiesOfClass(Boat.class,box.inflate(1.3),Entity::isAlive).isEmpty();
    }
    private void hunt(ServerLevel w) {
        double best=24*24;
        for (var e:w.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(24,16,24),this::eligible)) {
            double d=distanceToSqr(e);
            if (d>=best || !hasLineOfSight(e)) continue;
            prey=e;
            best=d;
        }
        if (prey==null) return;
        course=prey.getBoundingBox().getCenter().subtract(getBoundingBox().getCenter()).normalize();
        flight=course.scale(2.85);
        arc=9;
        entityData.set(MODE,BURST);
    }
    private void splash(ServerLevel w) {
        w.sendParticles(ParticleTypes.SPLASH,getX(),getY(),getZ(),90,1.2,.32,1.2,.44);
        w.sendParticles(ParticleTypes.FALLING_WATER,getX(),getY()+2.4,getZ(),40,1,.75,1,.12);
        playSound(SoundEvents.GENERIC_SPLASH,1.6f,.58f);
        for (var p:w.players()) if (distanceToSqr(p)<=576 && p.hasLineOfSight(this)) Wildlife.award(p,"breaking_surface");
    }
    private void finish() {
        arc=0;
        prey=null;
        rest=140;
        course=Vec3.directionFromRotation(0,getYRot()+130);
        entityData.set(MODE,CRUISE);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (isAlive() && level() instanceof ServerLevel && mode()!=GLIDE) {
            finish();
            if (source.getSourcePosition()!=null) course=position().subtract(source.getSourcePosition()).multiply(1,0,1).normalize();
        }
        return true;
    }
    private Vec3 patrol(ServerLevel w) {
        if (course.lengthSqr()<.01 || horizontalCollision || tickCount%90==0)
            course=Vec3.directionFromRotation(0,random.nextFloat()*360);
        var ahead=BlockPos.containing(position().add(course.scale(4)));
        if (!w.hasChunkAt(ahead) || !w.isWaterAt(ahead)
                || !w.getEntitiesOfClass(Boat.class,getBoundingBox().expandTowards(course.scale(4)).inflate(.8,1.6,.8),Entity::isAlive).isEmpty())
            course=course.reverse();
        int depth=0;
        while (depth<8 && w.isWaterAt(blockPosition().above(depth))) depth++;
        return course.scale(rest>100?.25:.12).add(0,(depth-4)*.045,0);
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi()) return;
        if (arc==0 && !isInWater()) { super.travel(input); return; }
        var w=(ServerLevel)level();
        if (rest>0) rest--;
        if (volley.swimming(this)) return;
        var pursuit=arc==0 && rest<=100?EcologyLink.swimToward(this,.32):null;
        if (pursuit==null && arc==0 && rest==0 && (tickCount==1 || (tickCount+getId())%12==0)) hunt(w);
        var v=arc>0?flight:pursuit!=null?pursuit:patrol(w);
        if (arc>0 && !clear(v)) { finish(); setDeltaMovement(Vec3.ZERO); return; }
        var start=getBoundingBox().getCenter();
        move(MoverType.SELF,v);
        setYRot((float)Math.toDegrees(Math.atan2(-v.x,v.z)));
        yBodyRot=yHeadRot=getYRot();
        setXRot((float)-Math.toDegrees(Math.atan2(v.y,v.horizontalDistance())));
        setDeltaMovement(Vec3.ZERO);
        if (arc==0) return;
        boolean wet=w.isWaterAt(blockPosition());
        if (mode()==BURST && !wet) {
            splash(w);
            entityData.set(MODE,GLIDE);
            arc=22;
            flight=course.scale(1.1);
        }
        if (mode()==BURST) {
            // 在冲刺轴的两个截面上留下环状气泡，沿航迹扩散
            var side=course.cross(new Vec3(0,1,0)).normalize();
            if (side.lengthSqr()<.01) side=new Vec3(1,0,0);
            var up=course.cross(side);
            for (int i=0;i<12;i++) {
                double a=i*Math.PI/3;
                var offset=side.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
                var q=start.add(v.scale(i<6?.2:.8)).add(offset.scale(i<6?.55:.34));
                if (w.isWaterAt(BlockPos.containing(q))) w.sendParticles(ParticleTypes.BUBBLE,q.x,q.y,q.z,2,.04,.04,.04,.025);
            }
        }
        // 沿头部掠过的线段判定一次，避免高速跳过小目标或隔墙攻击
        if (prey!=null && eligible(prey) && hasLineOfSight(prey)) {
            var end=getBoundingBox().getCenter().add(v.normalize().scale(2.8));
            var hit=prey.getBoundingBox().inflate(.32);
            if (hit.contains(start) || hit.clip(start,end).isPresent()) {
                prey.hurt(damageSources().mobAttack(this),10);
                prey=null;
            }
        }
        if (mode()==GLIDE) flight=flight.add(0,-.12,0);
        if (--arc==0 || mode()==GLIDE && wet) finish();
    }
}
