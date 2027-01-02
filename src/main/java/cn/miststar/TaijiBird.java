package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;

final class TaijiBird extends PathfinderMob {
    private static final EntityDataAccessor<Byte> POSTURE=SynchedEntityData.defineId(TaijiBird.class,EntityDataSerializers.BYTE);
    private int lift,flight,display,rest,meal;
    private Vec3 direction=Vec3.ZERO;
    private GhostMouse prey;

    TaijiBird(EntityType<? extends TaijiBird> type,Level world) { super(type,world); }

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(POSTURE,(byte)0);
    }

    byte posture() { return entityData.get(POSTURE); }

    static boolean habitat(EntityType<TaijiBird> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos pos,RandomSource rng) {
        var floor=w.getBlockState(pos.below());
        return floor.is(BlockTags.DIRT) || floor.is(BlockTags.LEAVES) || floor.is(BlockTags.LOGS)
                || Habitat.valleyLedge(w,pos)
                || w.getBiome(pos).is(Cocoon.id("xiankong_mountain")) && w.canSeeSky(pos)
                && floor.is(net.minecraft.world.level.block.Blocks.STONE);
    }

    private void launch() {
        lift=7;
        flight=36+random.nextInt(35);
        display=0;
        direction=Vec3.directionFromRotation(0,random.nextFloat()*360);
        playSound(SoundEvents.PARROT_AMBIENT,.6f,1.4f);
        playSound(SoundEvents.FIREWORK_ROCKET_LAUNCH,.28f,1.6f);
    }

    @Override public boolean hurt(DamageSource source,float damage) {
        if (!super.hurt(source,damage)) return false;
        if (isAlive()) {
            prey=null;
            launch();
        }
        return true;
    }

    private boolean visiblePrey(GhostMouse mouse) {
        return mouse.isAlive() && !mouse.hasCustomName() && mouse.mode()==GhostMouse.GLIDE
                && distanceToSqr(mouse)<144 && hasLineOfSight(mouse);
    }

    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isEffectiveAi()) return;
        if (DiveCombat.travel(this)) {
            entityData.set(POSTURE,(byte)(DiveCombat.stunned(this)?0:DiveCombat.diving(this)?3:2));
            return;
        }
        fallDistance=0;
        if (rest>0) rest--;
        if (meal>0) meal--;
        if (prey!=null && !visiblePrey(prey)) prey=null;
        if (tickCount%5==0 && prey==null && meal==0 && lift==0) {
            for (var mouse:level().getEntitiesOfClass(GhostMouse.class,getBoundingBox().inflate(12),this::visiblePrey)) {
                prey=mouse;
                if (onGround()) launch();
                break;
            }
        }
        if (flight==0 && prey==null && onGround() && rest==0) {
            var player=level().getNearestPlayer(this,4);
            if (player!=null && !player.isSpectator()) {
                setYRot((float)Math.toDegrees(Math.atan2(getX()-player.getX(),player.getZ()-getZ())));
                if (player.isSprinting()) launch();
                else display=28;
                rest=140;
            } else if (random.nextInt(130)==0) launch();
        }
        if (isInWater() && lift==0 && flight==0) launch();
        Vec3 velocity;
        if (lift>0 && (!verticalCollision || lift==7)) {
            lift--;
            entityData.set(POSTURE,(byte)2);
            velocity=new Vec3(0,.48,0);
            ((ServerLevel)level()).sendParticles(ParticleTypes.POOF,getX(),getY()+.18,getZ(),2,.26,.02,.26,.012);
        } else if (prey!=null) {
            lift=0;
            entityData.set(POSTURE,(byte)3);
            var target=prey.position().subtract(position());
            velocity=target.normalize().scale(Math.min(.53,target.length()));
            if (distanceToSqr(prey)<.64) {
                prey.hurt(damageSources().mobAttack(this),7);
                prey=null;
                meal=400;
                launch();
            }
        } else if (flight>0) {
            lift=0;
            flight--;
            entityData.set(POSTURE,(byte)2);
            if (horizontalCollision) direction=direction.yRot(1.8f);
            velocity=direction.scale(.21).add(0,flight<14?-.135:0,0);
        } else {
            entityData.set(POSTURE,(byte)(display>0 || !onGround()?1:0));
            if (display>0) display--;
            velocity=new Vec3(0,-.12,0);
        }
        if (prey==null && lift==0 && getTarget()!=null && DayNightEcology.active(level()))
            velocity=getTarget().getBoundingBox().getCenter().subtract(getBoundingBox().getCenter()).normalize().scale(.31);
        if (velocity.horizontalDistanceSqr()>.001) setYRot((float)Math.toDegrees(Math.atan2(-velocity.x,velocity.z)));
        yHeadRot=yBodyRot=getYRot();
        setDeltaMovement(velocity);
        move(MoverType.SELF,velocity);
    }
}
