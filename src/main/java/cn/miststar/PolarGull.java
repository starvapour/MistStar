package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

final class PolarGull extends FlyingMob {
    static final String ID="polar_gull";
    private Vec3 course=Vec3.ZERO;
    final FishSnatch snatch = new FishSnatch();
    private LivingEntity fish;
    private int meal,escape,rest,flight,turn;
    private float spread,oldSpread,bank,oldBank;

    PolarGull(EntityType<? extends PolarGull> type,Level level) {
        super(type,level);
        setNoGravity(true);
    }

    static boolean habitat(EntityType<PolarGull> type,ServerLevelAccessor level,MobSpawnType reason,BlockPos pos,RandomSource rng) {
        if (!level.isEmptyBlock(pos) || !level.canSeeSky(pos)) return false;
        var floor=pos.below();
        var state=level.getBlockState(floor);
        return state.isFaceSturdy(level,floor,net.minecraft.core.Direction.UP) || state.is(net.minecraft.world.level.block.Blocks.SNOW)
                || level.getFluidState(floor).is(FluidTags.WATER);
    }

    @Override protected SoundEvent getAmbientSound() { return WildSound.POLAR_GULL.sound(); }
    @Override public int getAmbientSoundInterval() { return 320; }
    @Override protected float getSoundVolume() { return 1.45f; }

    @Override public boolean hurt(DamageSource cause,float amount) {
        if (!super.hurt(cause,amount)) return false;
        fish=null;
        rest=0;
        escape=60;
        var origin=cause.getSourcePosition();
        var away=origin==null ? Vec3.directionFromRotation(0,getYRot()) : position().subtract(origin).multiply(1,0,1).normalize();
        course=new Vec3(away.x*.42,.23,away.z*.42);
        if (isAlive()) playAmbientSound();
        return true;
    }

    boolean exposed(LivingEntity e) {
        if (!e.isAlive() || e.hasCustomName() || !e.isInWater() || e instanceof Mob mob && mob.isPersistenceRequired()) return false;
        if (!(e instanceof AuroraFish || e instanceof AbstractFish f && f.getType()!=Wildlife.CLEANER.get() && !f.fromBucket())) return false;
        var water=e.blockPosition();
        return distanceToSqr(e)<144 && level().canSeeSky(water.above()) && level().isEmptyBlock(water.above())
                && hasLineOfSight(e);
    }

    private void hunt(ServerLevel level) {
        if (fish!=null && !exposed(fish)) fish=null;
        if (fish==null && meal==0 && (tickCount+getId())%30==0) {
            for (var target:level.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(9,10,9),this::exposed))
                if (fish==null || distanceToSqr(target)<distanceToSqr(fish)) fish=target;
        }
        if (fish==null) return;
        var delta=fish.getEyePosition().subtract(position());
        if (delta.lengthSqr()>.55) {
            course=delta.normalize().scale(.52);
            return;
        }
        if (fish.hurt(damageSources().mobAttack(this),4)) {
            level.sendParticles(ParticleTypes.SPLASH,getX(),getY(),getZ(),8,.2,.07,.2,.07);
            meal=600;
        }
        fish=null;
        escape=17;
        course=new Vec3(course.x,.28,course.z);
    }

    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!(level() instanceof ServerLevel world) || !isEffectiveAi()) return;
        if (meal>0) meal--;
        if (isInWater() || horizontalCollision || verticalCollision && !onGround()) {
            rest=0;
            escape=12;
            fish=null;
            course=new Vec3(-course.x,isInWater() || horizontalCollision ? .25 : -.1,-course.z);
        }
        Vec3 dive=snatch.approach(this);
        if (dive!=null) {
            course=dive;
            fish=null;
            rest=0;
            escape=1;
        }
        if (rest>0 && onGround()) {
            rest--;
            setDeltaMovement(Vec3.ZERO);
            return;
        }
        if (escape>0) {
            escape--;
            if (escape==0) turn=0;
        }
        else {
            hunt(world);
            if (fish==null && escape==0) patrol(world);
        }
        if (course.horizontalDistanceSqr()>.001) {
            float yaw=(float)Math.toDegrees(Math.atan2(-course.x,course.z));
            setYRot(Mth.approachDegrees(getYRot(),yaw,20));
            yHeadRot=yBodyRot=getYRot();
        }
        setXRot((float)Math.toDegrees(-Math.atan2(course.y,Math.max(.13,course.horizontalDistance()))));
        setDeltaMovement(course);
        move(MoverType.SELF,course);
    }

    private void patrol(ServerLevel world) {
        if (flight<=0 && onGround()) {
            rest=50+random.nextInt(90);
            flight=240+random.nextInt(250);
            course=Vec3.ZERO;
            return;
        }
        if (flight>0) flight--;
        if (flight==0 && getY()<world.getSeaLevel()-1) flight=80;
        if (--turn<=0 || course.horizontalDistanceSqr()<.001) {
            turn=30+random.nextInt(55);
            var heading=Vec3.directionFromRotation(0,getYRot()+random.nextFloat()*130-65);
            course=heading.scale(.26);
        }
        // 前探只读已加载地面高度，水上保持低空，冰岸允许落脚
        var ahead=BlockPos.containing(position().add(course.x*12,0,course.z*12));
        if (!world.hasChunkAt(ahead)) {
            course=new Vec3(-course.x,0,-course.z);
            return;
        }
        int y=world.getHeight(Heightmap.Types.MOTION_BLOCKING,ahead.getX(),ahead.getZ());
        boolean water=world.isWaterAt(ahead.atY(y-1));
        if (water && flight<=0) flight=100;
        double target=y+(flight>0 ? 4.5+1.5*Math.sin((tickCount+getId())*.043) : -.3);
        course=new Vec3(course.x,Math.clamp((target-getY())*.12,-.19,.24),course.z);
    }

    @Override public void tick() {
        super.tick();
        if (!level().isClientSide) return;
        oldSpread=spread;
        oldBank=bank;
        spread=Mth.approach(spread,onGround()?0:getXRot()>35?.38f:1,.16f);
        bank=Mth.lerp(.25f,bank,Mth.clamp(Mth.wrapDegrees(getYRot()-yRotO)/11,-1,1));
    }
    float spread(float partial) { return Mth.lerp(partial,oldSpread,spread); }
    float bank(float partial) { return Mth.lerp(partial,oldBank,bank); }
}
