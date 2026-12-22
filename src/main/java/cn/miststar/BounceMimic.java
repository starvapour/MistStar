package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;

final class BounceMimic extends PathfinderMob {
    static final String ID="black_bounce_mimic", SAMPLE=ID+"_observation";
    private static final EntityDataAccessor<Byte> PHASE=SynchedEntityData.defineId(BounceMimic.class,EntityDataSerializers.BYTE);
    private static final byte PERCHED=1, WIND=2, SPRING=3;
    private BlockPos anchor;
    private Vec3 heading=Vec3.ZERO;
    private int clock,bounces,scan,quiet;
    int compression;

    BounceMimic(EntityType<? extends BounceMimic> type,Level level) { super(type,level); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(PHASE,(byte)0);
    }
    boolean waiting() { return entityData.get(PHASE)==PERCHED; }
    boolean winding() { return entityData.get(PHASE)==WIND; }
    boolean bouncing() { return entityData.get(PHASE)==SPRING; }
    @Override public boolean isPushable() { return false; }
    @Override protected void pushEntities() {}
    @Override public boolean requiresCustomPersistence() { return anchor!=null || super.requiresCustomPersistence(); }
    @Override public boolean causeFallDamage(float distance,float multiplier,DamageSource source) { return false; }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (anchor!=null) tag.putLong("Branch",anchor.asLong());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Branch")) hang(BlockPos.of(tag.getLong("Branch")));
        else setNoGravity(false);
    }
    static boolean nest(ServerLevelAccessor w,BlockPos p) {
        if (!w.isEmptyBlock(p.below()) || !w.getEntitiesOfClass(BounceMimic.class,new AABB(p.below())).isEmpty()) return false;
        var animal=Wildlife.BOUNCE.get().create(w.getLevel());
        if (animal==null) return false;
        animal.hang(p);
        return w.noCollision(animal) && w.addFreshEntity(animal);
    }
    private void hang(BlockPos p) {
        anchor=p.immutable();
        clock=0;
        setNoGravity(true);
        setDeltaMovement(Vec3.ZERO);
        setPos(p.getX()+.5,p.getY()-(double)getBbHeight(),p.getZ()+.5);
        entityData.set(PHASE,PERCHED);
        quiet=1800+random.nextInt(3000);
    }
    private void chirp() {
        playSound(SoundEvents.SLIME_SQUISH_SMALL,.48f,1.52f+random.nextFloat()*.32f);
    }
    private void flee(Vec3 danger) {
        heading=position().subtract(danger).multiply(1,0,1).normalize();
        if (heading.horizontalDistanceSqr()<.01) heading=Vec3.directionFromRotation(0,random.nextFloat()*360);
        if (waiting()) {
            clock=0;
            entityData.set(PHASE,WIND);
            chirp();
        } else if (!winding()) launch(.77);
    }
    private void alarm(Vec3 source) {
        flee(source);
        int n=0;
        for (var mate:level().getEntitiesOfClass(BounceMimic.class,getBoundingBox().inflate(18,9,18),
                e->e!=this && e.waiting() && e.isAlive() && !e.isLeashed())) {
            mate.flee(source);
            if (++n>=5) break;
        }
    }
    private void launch(double y) {
        anchor=null;
        clock=0;
        bounces=3+random.nextInt(3);
        entityData.set(PHASE,SPRING);
        setNoGravity(false);
        setDeltaMovement(heading.scale(.43).add(0,y,0));
        hasImpulse=true;
        chirp();
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (isAlive() && !level().isClientSide) alarm(source.getSourcePosition()==null?position():source.getSourcePosition());
        return true;
    }
    @Override public void handleEntityEvent(byte status) {
        if (status==60) compression=5;
        else super.handleEntityEvent(status);
    }
    @Override public void tick() {
        if (compression>0) compression--;
        super.tick();
    }
    private boolean grasp() {
        var w=level();
        for (var leaf:BlockPos.withinManhattan(blockPosition().above(),1,1,1)) {
            if (!w.hasChunkAt(leaf) || !w.getBlockState(leaf).is(Shore.block(Clearspace.LOG)) || !w.isEmptyBlock(leaf.below())) continue;
            var target=Vec3.atBottomCenterOf(leaf).subtract(0,getBbHeight(),0);
            if (distanceToSqr(target)>1.2 || !w.getEntitiesOfClass(BounceMimic.class,new AABB(leaf.below()),e->e!=this).isEmpty()) continue;
            if (!w.noCollision(this,getBoundingBox().expandTowards(target.subtract(position())))) continue;
            if (w.getEntitiesOfClass(BounceMimic.class,new AABB(leaf).inflate(6,10,6),BounceMimic::waiting).size()>=2) continue;
            hang(leaf);
            return true;
        }
        return false;
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi()) return;
        if (isLeashed() || isPassenger() || isInWater()) {
            anchor=null;
            entityData.set(PHASE,(byte)0);
            setNoGravity(false);
            super.travel(input);
            return;
        }
        if (anchor!=null) {
            if (!level().getBlockState(anchor).is(Shore.block(Clearspace.LOG))) {
                heading=Vec3.directionFromRotation(0,random.nextFloat()*360);
                launch(-.12);
            } else if (waiting()) {
                setDeltaMovement(Vec3.ZERO);
                if (--quiet==0) flee(position());
                else if (--scan<=0) {
                    scan=12+random.nextInt(9);
                    var runner=level().getNearestPlayer(getX(),getY(),getZ(),8,true);
                    if (runner!=null && runner.isSprinting() && hasLineOfSight(runner)) alarm(runner.position());
                }
                return;
            } else {
                if (++clock>=16) launch(-.14);
                else {
                    double angle=Math.PI*4*clock*clock/256;
                    var aim=Vec3.atBottomCenterOf(anchor).add(Math.sin(angle)*.42,-getBbHeight()-.18*(1-Math.cos(angle)),0);
                    move(MoverType.SELF,aim.subtract(position()));
                    setDeltaMovement(Vec3.ZERO);
                    return;
                }
            }
        }
        if (!bouncing() && onGround()) {
            if (--quiet>0) return;
            heading=Vec3.directionFromRotation(0,random.nextFloat()*360);
            launch(.68);
        }
        clock++;
        if (clock>9 && tickCount%3==0 && grasp()) return;
        var old=getDeltaMovement();
        var step=old.add(0,-.08,0);
        move(MoverType.SELF,step);
        if (horizontalCollision) heading=heading.scale(-1);
        if (onGround() && step.y<0) {
            if (bounces--<=0) {
                setDeltaMovement(Vec3.ZERO);
                entityData.set(PHASE,(byte)0);
                quiet=55+random.nextInt(85);
                return;
            }
            level().broadcastEntityEvent(this,(byte)60);
            chirp();
            setDeltaMovement(heading.scale(.34).add(0,Math.clamp(-step.y+.12,.79,1.05),0));
            hasImpulse=true;
        } else {
            setDeltaMovement(heading.scale(bouncing()?.34:0).add(0,verticalCollision?0:Math.max(-1.7,step.y*.98),0));
        }
        if (heading.horizontalDistanceSqr()>.01) setYRot((float)Math.toDegrees(Math.atan2(-heading.x,heading.z)));
        fallDistance=0;
    }
}
