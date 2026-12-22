package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.network.syncher.*;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

final class GhostMouse extends PathfinderMob {
    static final byte CRAWL=0,CLING=1,GLIDE=2,SWIM=3;
    private static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(GhostMouse.class,EntityDataSerializers.BYTE);
    private int alarm,rest,meal,light=-1;
    private Vec3 heading=Vec3.ZERO;

    GhostMouse(EntityType<? extends GhostMouse> type,Level w) { super(type,w); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE,CRAWL);
    }
    byte mode() { return entityData.get(MODE); }
    static boolean habitat(EntityType<GhostMouse> type,ServerLevelAccessor world,MobSpawnType reason,BlockPos pos,RandomSource rng) {
        var floor=world.getBlockState(pos.below());
        return floor.is(BlockTags.DIRT) || floor.is(BlockTags.LEAVES) || floor.is(BlockTags.LOGS);
    }

    @Override protected void playStepSound(BlockPos pos,BlockState state) {}
    @Override protected SoundEvent getDeathSound() { return SoundEvents.BAT_DEATH; }

    private void startle(Entity source) {
        if (alarm==0) playSound(SoundEvents.BAT_HURT,.45f,1.45f);
        alarm=46;
        var delta=source==null?Vec3.ZERO:position().subtract(source.position()).multiply(1,0,1);
        heading=delta.lengthSqr()<.001?Vec3.directionFromRotation(0,getYRot()+180):delta.normalize();
    }

    @Override public boolean hurt(DamageSource hit,float amount) {
        if (!super.hurt(hit,amount)) return false;
        if (isAlive()) startle(hit.getEntity());
        return true;
    }

    private Direction wall() {
        for (var side:Direction.Plane.HORIZONTAL) {
            var block=BlockPos.containing(position().add(Vec3.atLowerCornerOf(side.getNormal()).scale(.23)));
            if (level().getBlockState(block).isFaceSturdy(level(),block,side.getOpposite())) return side;
        }
        return null;
    }

    private void advance(byte state,Vec3 velocity) {
        entityData.set(MODE,state);
        if (heading.lengthSqr()>.001) {
            setYRot((float)Math.toDegrees(Math.atan2(-heading.x,heading.z)));
            yHeadRot=yBodyRot=getYRot();
        }
        setDeltaMovement(velocity);
        move(MoverType.SELF,velocity);
    }

    private long hearingUntil;
    void maskHearing() { hearingUntil=level().getGameTime()+40; }
    boolean masked() { return level().getGameTime()<hearingUntil; }

    private CaveBeetle quarry;

    void forage() {
        if (level().getBrightness(LightLayer.BLOCK,blockPosition())>=10 && alarm==0) startle(null);
        if (alarm>0 || meal>0 || masked() || isInWater()) {
            quarry=null;
            return;
        }
        quarry=EcologyLink.nearest(this,CaveBeetle.class,8,e->!e.hasCustomName() && !e.isInWater());
    }

    private boolean hunt() {
        if (masked()) return false;
        for (var beetle:level().getEntitiesOfClass(CaveBeetle.class,getBoundingBox().inflate(3),
                e->e.isAlive() && e.isInWater() && !e.hasCustomName())) {
            if (!hasLineOfSight(beetle)) continue;
            var toward=beetle.position().subtract(position()).normalize();
            heading=toward.multiply(1,0,1).normalize();
            if (distanceToSqr(beetle)<.25) {
                beetle.discard();
                heal(1);
                meal=400;
            }
            advance(SWIM,toward.scale(.17));
            return true;
        }
        return false;
    }

    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi()) return;
        var pos=blockPosition();
        int now=level().getMaxLocalRawBrightness(pos);
        if (light>=0 && now-light>=6 && now>=10) startle(null);
        light=now;
        if (alarm>0) alarm--;
        else for (var shot:level().getEntitiesOfClass(Projectile.class,getBoundingBox().inflate(3))) {
            if (shot.getDeltaMovement().dot(position().subtract(shot.position()))>.1) {
                startle(shot);
                break;
            }
        }
        if (heading.lengthSqr()<.001 || horizontalCollision || (mode()==CRAWL || mode()==SWIM) && alarm==0 && tickCount%45==0)
            heading=Vec3.directionFromRotation(0,random.nextFloat()*360);
        if (meal>0) meal--;
        if (isInWater()) {
            if (alarm==0 && meal==0 && getAirSupply()>100 && hunt()) return;
            double lift=level().isWaterAt(pos.above())?.11:.022;
            advance(SWIM,heading.scale(.17).add(0,horizontalCollision?.28:lift,0));
            return;
        }
        if (quarry!=null && alarm==0 && !masked() && quarry.isAlive() && quarry.level()==level()
                && DayNightEcology.active(level()) && !quarry.hasCustomName() && hasLineOfSight(quarry)) {
            var toward=quarry.position().subtract(position());
            heading=toward.multiply(1,0,1).normalize();
            if (toward.lengthSqr()<.4) {
                if (quarry.hurt(damageSources().mobAttack(this),2) && !quarry.isAlive()) {
                    heal(1);
                    meal=400;
                }
                quarry=null;
            }
            if (onGround()) {
                advance(CRAWL,heading.scale(.115).add(0,-.08,0));
                return;
            }
        } else quarry=null;
        var side=wall();
        if (side!=null && alarm>0) {
            var outward=Vec3.atLowerCornerOf(side.getOpposite().getNormal());
            if (heading.dot(outward)<.2) heading=outward;
        }
        boolean night=level().isNight();
        if (side!=null && alarm==0 && rest>=0) {
            heading=Vec3.atLowerCornerOf(side.getNormal());
            boolean climb=night && rest<55 && !verticalCollision;
            if (night && ++rest>=85) {
                rest=-12;
                heading=heading.reverse();
            } else {
                advance(CLING,new Vec3(0,climb?.082:0,0));
                return;
            }
        }
        if (rest<0) rest++;
        else rest=0;
        boolean drop=!level().getBlockState(pos.below()).blocksMotion() && !onGround();
        if (drop && (mode()==GLIDE || mode()==CLING || !level().getBlockState(pos.below(2)).blocksMotion())) {
            fallDistance=0;
            advance(GLIDE,heading.scale(alarm>0?.32:.23).add(0,-.062,0));
        } else {
            double speed=alarm>0?.13:night?.055:0;
            advance(CRAWL,heading.scale(speed).add(0,Math.max(-.42,getDeltaMovement().y-.08),0));
        }
    }
}
