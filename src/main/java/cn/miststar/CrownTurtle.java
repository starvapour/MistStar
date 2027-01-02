package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;

final class CrownTurtle extends AgeableMob {
    private static final net.minecraft.resources.ResourceLocation RIVER=net.minecraft.resources.ResourceLocation.parse("miststar:river");
    private static final net.minecraft.network.syncher.EntityDataAccessor<Boolean> CLOSE=
            net.minecraft.network.syncher.SynchedEntityData.defineId(CrownTurtle.class,net.minecraft.network.syncher.EntityDataSerializers.BOOLEAN);
    private Vec3 spacing=Vec3.ZERO;
    private float previous,folded;
    @Override protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CLOSE,false);
    }
    boolean closeSchool() { return entityData.get(CLOSE); }
    float tuck(float partial) { return previous+(folded-previous)*partial; }
    @Override public void tick() {
        super.tick();
        if (level().isClientSide) {
            previous=folded;
            folded=Math.clamp(folded+(closeSchool()?.085f:-.14f),0,1);
        }
    }
    private void scatter() {
        spacing=Vec3.ZERO;
        entityData.set(CLOSE,false);
    }

    // The current sets the heading. A separate, bounded sideways correction brings existing shells together.
    void regroup() {
        if (alarm>0 || !isInWater() || !level().getBiome(blockPosition()).is(RIVER)) { scatter(); return; }
        var current=level().getFluidState(blockPosition()).getFlow(level(),blockPosition()).multiply(1,0,1);
        if (current.lengthSqr()>.001) course=current.normalize().reverse();
        var pull=Vec3.ZERO;
        var avoid=Vec3.ZERO;
        int near=0,count=0;
        CrownTurtle leader=this;
        for (var mate:level().getEntitiesOfClass(CrownTurtle.class,getBoundingBox().inflate(6,1,6),
                e->e!=this && e.isAlive() && e.isInWater() && e.alarm==0)) {
            Vec3 offset=mate.position().subtract(position()).multiply(1,0,1);
            double d=offset.length();
            if (d<.01 || d>6 || Math.abs(mate.getY()-getY())>.72
                    || !level().getBiome(mate.blockPosition()).is(RIVER) || !hasLineOfSight(mate)) continue;
            if (mate.getId()<leader.getId() && mate.course.lengthSqr()>.001) leader=mate;
            double gap=(getBbWidth()+mate.getBbWidth())*.5+.46;
            if (d<gap) avoid=avoid.add(offset.scale((d-gap)/d));
            if (d<2.45 && !mate.isBaby()) near++;
            if (d>gap+.18) pull=pull.add(offset.scale((d-gap-.18)/d));
            if (++count==8) break;
        }
        if (count==0) { scatter(); return; }
        if (current.lengthSqr()<=.001 && leader!=this) course=leader.course;
        var drift=avoid.scale(.095).add(pull.scale(.016/count));
        spacing=drift.lengthSqr()>.001296?drift.normalize().scale(.036):drift;
        entityData.set(CLOSE,near>=2 && !isBaby());
    }
    private Vec3 course=Vec3.ZERO;
    private int alarm;

    CrownTurtle(EntityType<? extends CrownTurtle> type,Level level) { super(type,level); }

    static boolean habitat(EntityType<CrownTurtle> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        return w.isWaterAt(p) && w.isWaterAt(p.below()) && !w.isWaterAt(p.above(5));
    }

    @Override public boolean checkSpawnObstruction(LevelReader w) { return w.isUnobstructed(this); }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public boolean dismountsUnderwater() { return false; }
    @Override protected int decreaseAirSupply(int air) { return air; }
    @Override public CrownTurtle getBreedOffspring(ServerLevel w,AgeableMob other) { return null; }

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor w,DifficultyInstance difficulty,MobSpawnType reason,SpawnGroupData group) {
        var result=super.finalizeSpawn(w,difficulty,reason,group==null?new AgeableMobGroupData(false):group);
        if ((reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION) && random.nextInt(4)==0) setBaby(true);
        return result;
    }

    @Override protected void ageBoundaryReached() {
        super.ageBoundaryReached();
        if (!isBaby() && level() instanceof ServerLevel w && w.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT))
            spawnAtLocation(Items.TURTLE_SCUTE);
    }

    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        if (!isBaby() && !isVehicle() && player.getItemInHand(hand).isEmpty() && !player.isSecondaryUseActive()) {
            if (!level().isClientSide && !player.startRiding(this)) return InteractionResult.PASS;
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.mobInteract(player,hand);
    }

    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        for (var turtle:level().getEntitiesOfClass(CrownTurtle.class,getBoundingBox().inflate(6))) {
            var origin=turtle==this && source.getEntity()!=null?source.getEntity().position():position();
            var away=turtle.position().subtract(origin).multiply(1,0,1);
            turtle.course=away.lengthSqr()<.001?turtle.getLookAngle().reverse():away.normalize();
            turtle.scatter();
            turtle.alarm=50;
        }
        return true;
    }

    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isInWater()) {
            if (!level().isClientSide && (closeSchool() || spacing.lengthSqr()>0)) scatter();
            super.travel(input);
            return;
        }
        if (!isEffectiveAi()) return;
        var pos=blockPosition();
        if (alarm>0) alarm--;
        else if (course.lengthSqr()<.001 || horizontalCollision || tickCount%60==0) {
            var current=level().getFluidState(pos).getFlow(level(),pos).multiply(1,0,1);
            if (!horizontalCollision && current.lengthSqr()>.001) course=current.normalize().reverse();
            else {
                double angle=random.nextDouble()*Math.PI*2;
                course=new Vec3(Math.sin(angle),0,Math.cos(angle));
                if (!horizontalCollision) {
                    for (var other:level().getEntitiesOfClass(CrownTurtle.class,getBoundingBox().inflate(6))) {
                        if (other.getId()>=getId() || other.alarm>0 || other.course.lengthSqr()<.001) continue;
                        course=other.course;
                        break;
                    }
                }
            }
        }
        if (alarm==0 && !horizontalCollision && Math.floorMod(tickCount+getId(),8)==0) regroup();
        var next=BlockPos.containing(position().add(course));
        if (!level().hasChunkAt(next) || !level().isWaterAt(next) && !level().isWaterAt(next.below())) {
            course=course.reverse();
            scatter();
        }
        setYRot((float)Math.toDegrees(Math.atan2(-course.x,course.z)));
        yBodyRot=yHeadRot=getYRot();
        double surface=pos.getY()+level().getFluidState(pos).getHeight(level(),pos);
        double rise=level().isWaterAt(pos.above())?.09:Math.clamp((surface-getY()-getBbHeight()*.54)*.28,-.06,.09);
        var delta=course.multiply(1,0,1).scale(alarm>0?.19:.078).add(0,rise,0);
        if (alarm==0 && !horizontalCollision && spacing.lengthSqr()>0) {
            var steered=delta.add(spacing);
            var ahead=BlockPos.containing(position().add(steered.scale(6)));
            if (level().hasChunkAt(ahead) && level().isWaterAt(ahead)) delta=steered;
        }
        setDeltaMovement(delta);
        move(MoverType.SELF,delta);
    }
}
