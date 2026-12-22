package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.particles.*;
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
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class CascadeBarMouth extends WaterAnimal {
    static final String ID="cascade_bar_mouth", DROP=ID+"_observation";
    static DeferredHolder<EntityType<?>, EntityType<CascadeBarMouth>> TYPE;
    private static final ResourceLocation RIVER=ResourceLocation.parse("miststar:river");
    private static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(CascadeBarMouth.class,EntityDataSerializers.BYTE);
    static final byte LURE=0, LEAP=1, CLOSED=2;
    private int cooldown,burst;
    private Vec3 velocity=Vec3.ZERO;
    private LivingEntity victim;

    static void register() {
        TYPE=Wildlife.animal(ID,CascadeBarMouth::new,1.42f,1.08f,
                ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,24).add(Attributes.ATTACK_DAMAGE,6));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    CascadeBarMouth(EntityType<? extends CascadeBarMouth> type,Level level) { super(type,level); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE,LURE);
    }
    byte mode() { return entityData.get(MODE); }
    void preview(int form) { if (!isAddedToLevel()) entityData.set(MODE,form==1?CLOSED:LURE); }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public boolean isPushedByFluid() { return mode()!=LURE; }
    static boolean pool(LevelReader w,BlockPos p) {
        if (!w.isWaterAt(p.below()) || !w.isWaterAt(p.above())) return false;
        int arms=0;
        boolean falls=false;
        for (var side:Direction.Plane.HORIZONTAL) {
            int reach=0;
            for (int i=1;i<=4;i++) {
                var q=p.relative(side,i);
                if (!w.hasChunkAt(q) || !w.isWaterAt(q)) break;
                reach++;
                if (w.isWaterAt(q.above(2)) && !w.getFluidState(q.above(2)).isSource()) falls=true;
            }
            if (reach==4) arms++;
        }
        return falls || arms>=3;
    }
    static boolean habitat(EntityType<CascadeBarMouth> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        for (var q:BlockPos.betweenClosed(p.offset(-1,0,-1),p.offset(1,1,1)))
            if (!w.hasChunkAt(q) || !w.isWaterAt(q) || !w.getBlockState(q).getCollisionShape(w,q).isEmpty()) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        return w.getBiome(p).is(RIVER) && pool(w,p)
                && w.getEntitiesOfClass(CascadeBarMouth.class,new AABB(p).inflate(32),Entity::isAlive).isEmpty();
    }
    boolean eligible(LivingEntity target) {
        if (!target.isAlive() || target.isSpectator() || target.isPassenger() || target.level()!=level()) return false;
        if (target instanceof Player player)
            return !player.isCreative() && level().getDifficulty()!=Difficulty.PEACEFUL
                    && (player.isInWater() || player.onGround()) && player.getY()>=getY() && player.getY()-getY()<=2.65
                    && player.position().subtract(position()).horizontalDistanceSqr()<3.61;
        return target instanceof AbstractFish f && f.isInWater() && !f.hasCustomName() && !f.fromBucket()
                && !f.isLeashed() && !f.isPersistenceRequired() && f.getBbWidth()<.8 && f.getBbHeight()<.55;
    }
    Vec3 mouth() {
        return position().add(0,getBbHeight()*.5,0).add(Vec3.directionFromRotation(-30,getYRot()).scale(.56*getScale()));
    }
    private void close(int ticks) {
        entityData.set(MODE,CLOSED);
        cooldown=ticks;
        burst=0;
        velocity=Vec3.ZERO;
        victim=null;
    }
    @Override public boolean hurt(DamageSource hit,float amount) {
        if (!super.hurt(hit,amount)) return false;
        if (isAlive() && level() instanceof ServerLevel w && (amount>=6 || getHealth()<=getMaxHealth()*.4f)) {
            if (mode()!=CLOSED) {
                var m=mouth();
                w.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,Blocks.MUD.defaultBlockState()),
                        m.x,m.y,m.z,17,.16,.1,.16,.08);
                w.sendParticles(ParticleTypes.SPLASH,m.x,m.y,m.z,32,.32,.2,.32,.12);
                playSound(SoundEvents.SQUID_HURT,1.1f,1.6f);
                if (hit.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)
                    Wildlife.award(player,"close_the_abyss");
            }
            close(160);
        }
        return true;
    }
    private boolean clear(Vec3 v) {
        var box=getBoundingBox().expandTowards(v);
        return level().hasChunkAt(BlockPos.containing(box.minX,box.minY,box.minZ))
                && level().hasChunkAt(BlockPos.containing(box.maxX,box.maxY,box.maxZ))
                && !level().getBlockCollisions(this,box).iterator().hasNext();
    }
    private boolean visible(Vec3 to) {
        return level().clip(new ClipContext(mouth(),to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this))
                .getType()==HitResult.Type.MISS;
    }
    boolean lunge(Player prey) {
        if (!eligible(prey) || !hasLineOfSight(prey) || !visible(prey.getBoundingBox().getCenter())) return false;
        var d=prey.position().subtract(position());
        var launch=d.normalize().scale(.33);
        if (!clear(launch)) return false;
        setYRot((float)Math.toDegrees(Math.atan2(-d.x,d.z)));
        yBodyRot=yHeadRot=getYRot();
        velocity=launch;
        victim=prey;
        burst=7;
        entityData.set(MODE,LEAP);
        playSound(SoundEvents.PLAYER_SPLASH,.8f,.7f);
        return true;
    }
    void waitForPrey() {
        var at=mouth();
        for (var prey:level().getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(3),this::eligible)) {
            var center=prey.getBoundingBox().getCenter();
            if (prey instanceof Player player) {
                if (lunge(player)) return;
                continue;
            }
            if (!hasLineOfSight(prey) || !visible(center)) continue;
            var toward=at.subtract(center);
            if (toward.lengthSqr()<.18) {
                if (prey.hurt(damageSources().mobAttack(this),6)) close(55);
                return;
            }
            if (toward.lengthSqr()<9 && toward.dot(Vec3.directionFromRotation(-30,getYRot()))<0)
                prey.setDeltaMovement(prey.getDeltaMovement().lerp(toward.normalize().scale(.16),.64));
        }
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi()) { super.travel(input); return; }
        if (mode()==LEAP) {
            if (burst--<=0 || victim==null || !eligible(victim) || !clear(velocity)) { close(50); return; }
            move(MoverType.SELF,velocity);
            if (victim.getBoundingBox().inflate(.55).contains(mouth()) && visible(victim.getBoundingBox().getCenter())) {
                if (victim.hurt(damageSources().mobAttack(this),6))
                    victim.knockback(.85,getX()-victim.getX(),getZ()-victim.getZ());
                close(70);
            }
            return;
        }
        if (!isInWater()) { close(40); super.travel(input); return; }
        setDeltaMovement(Vec3.ZERO);
        if (cooldown>0) {
            cooldown--;
            var v=new Vec3(0,-.085,0);
            if (cooldown>25 && level().isWaterAt(BlockPos.containing(position().add(v))) && clear(v)) move(MoverType.SELF,v);
            return;
        }
        if (level().isWaterAt(BlockPos.containing(position().add(0,1.30,0)))) {
            entityData.set(MODE,CLOSED);
            var v=new Vec3(0,.045,0);
            if (clear(v)) move(MoverType.SELF,v);
            else entityData.set(MODE,LURE);
            return;
        }
        entityData.set(MODE,LURE);
        if ((tickCount+getId())%4==0) waitForPrey();
    }
}
