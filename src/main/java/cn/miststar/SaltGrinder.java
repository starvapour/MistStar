package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.particles.*;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;

final class SaltGrinder extends PathfinderMob {
    static final String ID="salt_grinder_bug", CLAW=ID+"_observation";
    static final byte WALK=0,CRUSH=1,CLUSTER=2;
    private static final EntityDataAccessor<Byte> STATE=SynchedEntityData.defineId(SaltGrinder.class,EntityDataSerializers.BYTE);
    private int wait,fright;
    private Vec3 walk=Vec3.ZERO;
    SaltGrinder(EntityType<? extends SaltGrinder> type,Level w) { super(type,w); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(STATE,WALK);
    }
    byte state() { return entityData.get(STATE); }
    @Override public float getPickRadius() { return .16f; }
    @Override public boolean isPushable() { return false; }
    @Override protected void pushEntities() {}
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(.7); }
    static boolean habitat(EntityType<SaltGrinder> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r) {
        return SaltFlat.habitat(w,p,false);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        if (reason==MobSpawnType.NATURAL && w instanceof ServerLevel level
                && level.getEntitiesOfClass(SaltGrinder.class,getBoundingBox().inflate(14),Entity::isAlive).size()>=4) return false;
        return super.checkSpawnRules(w,reason);
    }
    @Override public boolean hurt(DamageSource hit,float amount) {
        if (!super.hurt(hit,amount)) return false;
        if (isAlive() && !level().isClientSide) {
            fright=32;
            entityData.set(STATE,WALK);
            var src=hit.getSourcePosition();
            walk=src==null?Vec3.directionFromRotation(0,random.nextInt(360)):position().subtract(src).multiply(1,0,1).normalize();
        }
        return true;
    }
    @Override protected void customServerAiStep() {
        var w=(ServerLevel)level();
        var p=blockPosition().below();
        boolean salt=SaltFlat.salt(w,p);
        if (fright>0) {
            fright--;
            wait=0;
        } else if (--wait<=0 || horizontalCollision || !salt && state()!=WALK) {
            wait=20+random.nextInt(24);
            boolean eat=salt && state()==WALK;
            if (eat) {
                boolean edge=SaltFlat.salt(w,p.below());
                for (var side:Direction.Plane.HORIZONTAL) {
                    var pos=p.relative(side);
                    if (w.hasChunkAt(pos) && !SaltFlat.salt(w,pos)) edge=true;
                }
                entityData.set(STATE,edge?CLUSTER:CRUSH);
                walk=Vec3.ZERO;
            } else {
                entityData.set(STATE,WALK);
                walk=Vec3.directionFromRotation(0,random.nextInt(360));
                for (var side:Direction.Plane.HORIZONTAL) {
                    var pos=p.relative(side);
                    if (w.hasChunkAt(pos) && SaltFlat.salt(w,pos) && w.isEmptyBlock(pos.above())
                            && (!salt || random.nextBoolean())) walk=Vec3.atLowerCornerOf(side.getNormal());
                }
            }
        }
        if (state()!=WALK && wait==10 && salt) {
            w.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,w.getBlockState(p)),getX(),getY()+.08,getZ(),4,.06,.02,.06,.018);
            playSound(SoundEvents.CALCITE_HIT,.21f,1.64f);
        }
        var v=walk.scale(fright>0?.14:.045);
        if (!w.hasChunkAt(BlockPos.containing(position().add(v)))) v=Vec3.ZERO;
        if (v.lengthSqr()>0) {
            setYRot((float)Math.toDegrees(Math.atan2(-v.x,v.z)));
            yBodyRot=yHeadRot=getYRot();
        }
        setDeltaMovement(v.x,getDeltaMovement().y,v.z);
    }
}
