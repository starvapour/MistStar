package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

final class ParachuteAnt extends PathfinderMob {
    static final String ID="parachute_ant", SILK=ID+"_silk_canopy";
    private static final long NEVER=Long.MIN_VALUE;
    private static final EntityDataAccessor<Long> LAUNCH=SynchedEntityData.defineId(ParachuteAnt.class,EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> CUT=SynchedEntityData.defineId(ParachuteAnt.class,EntityDataSerializers.LONG);
    private static final EntityDataAccessor<BlockPos> ORIGIN=SynchedEntityData.defineId(ParachuteAnt.class,EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Vector3f> OFFSET=SynchedEntityData.defineId(ParachuteAnt.class,EntityDataSerializers.VECTOR3);
    private static final int BURROW=30;
    private int wait,flight,dig;
    private boolean checkDensity;

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor w,net.minecraft.world.DifficultyInstance difficulty,
                                                   MobSpawnType reason,SpawnGroupData group) {
        // 生成阶段相邻区块的实体可能还未进入查询索引，加载后再核一次，不干预刷怪蛋。
        checkDensity=reason==MobSpawnType.CHUNK_GENERATION;
        return super.finalizeSpawn(w,difficulty,reason,group);
    }

    ParachuteAnt(EntityType<? extends ParachuteAnt> type,Level world) {
        super(type,world);
        wait=20+random.nextInt(20);
        flight=100+random.nextInt(40);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(LAUNCH,NEVER);
        b.define(CUT,NEVER);
        b.define(ORIGIN,BlockPos.ZERO);
        b.define(OFFSET,new Vector3f());
    }

    private static boolean crown(LevelReader w,BlockPos p) {
        return w.getBlockState(p.below()).is(BlockTags.LEAVES) && w.isEmptyBlock(p)
                && w.isEmptyBlock(p.above()) && w.canSeeSky(p)
                && w.getHeight(Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ())==p.getY();
    }

    private static boolean wild(MobSpawnType reason) {
        return reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION;
    }

    private static boolean available(ServerLevelAccessor w,BlockPos p,ParachuteAnt self) {
        return crown(w,p) && w.getBiome(p).is(GlowEyeVulture.FOREST) && room(w,p,self);
    }

    static boolean room(ServerLevelAccessor w,BlockPos p,ParachuteAnt self) {
        return w.getEntitiesOfClass(ParachuteAnt.class,new AABB(p).inflate(24),e->e!=self && e.isAlive()).size()<2;
    }

    static boolean habitat(EntityType<ParachuteAnt> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        return wild(reason)?available(w,p,null):w.isEmptyBlock(p);
    }

    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        return !wild(reason) || w instanceof ServerLevelAccessor server && available(server,blockPosition(),this);
    }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public boolean causeFallDamage(float distance,float multiplier,DamageSource source) { return false; }
    @Override public float getPickRadius() { return .12f; }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.5) {
            @Override public boolean canUse() { return !gliding() && super.canUse(); }
        });
        goalSelector.addGoal(2,new WaterAvoidingRandomStrollGoal(this,.8) {
            private boolean free() {
                return onGround() && (spent()?dig==BURROW || !soil():!crown(level(),blockPosition()));
            }
            @Override public boolean canUse() { return free() && super.canUse(); }
            @Override public boolean canContinueToUse() { return free() && super.canContinueToUse(); }
        });
    }

    boolean spent() { return entityData.get(CUT)!=NEVER; }
    private boolean gliding() { return !spent() && entityData.get(LAUNCH)!=NEVER; }
    private long age(EntityDataAccessor<Long> start) { return Math.max(0,level().getGameTime()-entityData.get(start)); }
    float canopy(float partial) { return gliding()?Math.min(1,(age(LAUNCH)+partial)/12f):0; }
    float detached(float partial) { return spent()?age(CUT)+partial:-1; }

    // 用格位和格内偏移保存断丝点，远离世界原点时也能让丝伞贴合小虫
    Vec3 releasedAt() {
        var offset=entityData.get(OFFSET);
        return Vec3.atLowerCornerOf(entityData.get(ORIGIN)).add(offset.x,offset.y,offset.z);
    }
    private void anchor(Vec3 point) {
        var origin=BlockPos.containing(point);
        entityData.set(ORIGIN,origin);
        entityData.set(OFFSET,point.subtract(Vec3.atLowerCornerOf(origin)).toVector3f());
    }
    // 同一片林冠共享基准风向。断丝后沿当时风向送走空伞。
    private double bearing() {
        double time=Math.floorMod(spent()?entityData.get(CUT):level().getGameTime(),144000)*Math.PI/72000;
        return time*31+Math.sin(time*53)*.7+.16*Math.sin(time*71+(getUUID().hashCode() & 65535));
    }
    Vec3 wind() { return new Vec3(Math.cos(bearing()),0,Math.sin(bearing())); }

    @Override public AABB getBoundingBoxForCulling() {
        var box=getBoundingBox().inflate(.5).expandTowards(0,1,0);
        if (!spent() || age(CUT)>=32) return box;
        var point=releasedAt();
        return distanceToSqr(point)<64*64?box.minmax(AABB.ofSize(point.add(0,2,0),8,6,8)):box;
    }

    private void release() {
        anchor(position());
        entityData.set(CUT,level().getGameTime());
        if (!onGround() && !isInWater()) setDeltaMovement(wind().scale(.07).add(0,-.13,0));
    }

    private void glide() {
        int t=(int)age(LAUNCH);
        if (t>=flight || t>0 && (onGround() || isInWater() || isLeashed() || isPassenger())) {
            release();
            return;
        }
        double gust=t*.104+bearing();
        double yaw=bearing()+.33*Math.sin(gust);
        double speed=.142+.024*Math.cos(gust*.7);
        double lift=t<5?.32-.06*t:.012+.067*Math.sin(t*.092)+.009*Math.cos(gust);
        setDeltaMovement(speed*Math.cos(yaw),lift,speed*Math.sin(yaw));
        setYRot((float)Math.toDegrees(yaw)-90);
        setYHeadRot(getYRot());
        setYBodyRot(getYRot());
    }

    private boolean soil() { return level().getBlockState(blockPosition().below()).is(BlockTags.DIRT); }
    private void burrow() {
        if (dig==BURROW) return;
        if (!onGround() || hurtTime>0 || isInWater() || !soil()) {
            dig=0;
            return;
        }
        getNavigation().stop();
        if (dig%4==0) {
            var soil=level().getBlockState(blockPosition().below());
            ((ServerLevel)level()).sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,soil),
                    getX(),getY()+.04,getZ(),3,.08,.02,.08,.025);
        }
        if (++dig==BURROW && !hasCustomName() && !isPersistenceRequired()) discard();
    }

    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (checkDensity) {
            checkDensity=false;
            if (!hasCustomName() && !isPersistenceRequired() &&
                    level().getEntitiesOfClass(ParachuteAnt.class,new AABB(blockPosition()).inflate(24),
                            other->other.isAlive() && other.getId()<getId()).size()>=2) {
                discard();
                return;
            }
        }
        if (gliding()) {
            glide();
            return;
        }
        if (isPassenger() || isLeashed()) return;
        if (spent()) burrow();
        else if (onGround() && hurtTime==0 && crown(level(),blockPosition()) && --wait<=0) {
            getNavigation().stop();
            entityData.set(LAUNCH,level().getGameTime());
            glide();
        }
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("CheckDensity",checkDensity);
        tag.putInt("CrownWait",wait);
        tag.putInt("DriftDuration",flight);
        if (spent()) {
            var p=releasedAt();
            tag.putLong("DetachedTicks",age(CUT));
            tag.putDouble("ReleaseX",p.x);
            tag.putDouble("ReleaseY",p.y);
            tag.putDouble("ReleaseZ",p.z);
            tag.putInt("DigTicks",dig);
        } else if (gliding()) tag.putLong("GlideTicks",age(LAUNCH));
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        checkDensity=tag.getBoolean("CheckDensity");
        if (tag.contains("CrownWait")) wait=Mth.clamp(tag.getInt("CrownWait"),0,39);
        if (tag.contains("DriftDuration")) flight=Mth.clamp(tag.getInt("DriftDuration"),100,139);
        long now=level().getGameTime();
        entityData.set(LAUNCH,tag.contains("GlideTicks")?now-Mth.clamp(tag.getLong("GlideTicks"),0L,flight):NEVER);
        entityData.set(CUT,tag.contains("DetachedTicks")?now-Math.max(0,tag.getLong("DetachedTicks")):NEVER);
        if (spent()) anchor(new Vec3(tag.getDouble("ReleaseX"),tag.getDouble("ReleaseY"),tag.getDouble("ReleaseZ")));
        dig=Mth.clamp(tag.getInt("DigTicks"),0,BURROW);
    }
}
