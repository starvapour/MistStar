package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;

final class AggregateJelly extends WaterAnimal {
    private static final EntityDataAccessor<Boolean> TENSE=SynchedEntityData.defineId(AggregateJelly.class,EntityDataSerializers.BOOLEAN);
    private boolean study;
    void inspect() {if(!isAddedToLevel())study=true;}
    boolean inspecting() {return study;}
    private LivingEntity meal;
    private Vec3 course=Vec3.ZERO;
    private int hold,escape,cooldown;

    AggregateJelly(EntityType<? extends AggregateJelly> type,Level world) { super(type,world); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(TENSE,false);
    }
    boolean tense() { return entityData.get(TENSE); }
    boolean holding() { return meal!=null; }
    static boolean habitat(EntityType<AggregateJelly> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        int depth=w.getSeaLevel()-p.getY();
        return depth>=3 && depth<=11 && w.isWaterAt(p) && w.isWaterAt(p.above()) && w.isWaterAt(p.below());
    }

    private boolean edible(LivingEntity e) {
        if (!e.isAlive() || !e.isInWater() || !hasLineOfSight(e)) return false;
        if (e instanceof Player p) return level().getDifficulty()!=Difficulty.PEACEFUL && !p.isSpectator() && !p.isCreative();
        return e instanceof AbstractFish fish && !fish.hasCustomName() && !fish.fromBucket();
    }
    private void release() {
        meal=null;
        cooldown=100;
        entityData.set(TENSE,false);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (isAlive() && isInWater()) {
            release();
            escape=32;
            var origin=source.getSourcePosition();
            course=(origin==null?getLookAngle().reverse():position().subtract(origin)).normalize().scale(.25);
            entityData.set(TENSE,true);
        }
        return true;
    }

    @Override public void travel(Vec3 input) {
        if (!isInWater()) {
            if (isEffectiveAi() && holding()) release();
            super.travel(input);
            return;
        }
        if (!isEffectiveAi()) return;
        if (cooldown>0) cooldown--;
        if (escape>0 && --escape==0) {
            entityData.set(TENSE,false);
            course=Vec3.ZERO;
        }
        // 只在腹面接触带捕食，保留挣脱和受击脱离的机会
        var reach=getBoundingBox().move(0,-1.15,0).deflate(.2,.16,.2);
        if (!holding() && cooldown==0 && tickCount%5==0) {
            for (var target:level().getEntitiesOfClass(LivingEntity.class,reach,this::edible)) {
                meal=target;
                hold=30;
                entityData.set(TENSE,true);
                break;
            }
        }
        if (holding()) {
            if (!edible(meal) || !reach.intersects(meal.getBoundingBox())) release();
            else if (--hold==0) {
                meal.hurt(damageSources().mobAttack(this),4);
                release();
            } else {
                var pull=position().subtract(meal.position()).normalize().scale(.055);
                meal.push(pull.x,pull.y,pull.z);
                meal.hurtMarked=true;
            }
        }
        if (escape==0 && (course.lengthSqr()<.0001 || horizontalCollision || verticalCollision || tickCount%75==0)) {
            double angle=random.nextDouble()*2*Math.PI;
            double lift=Math.clamp((level().getSeaLevel()-getY()-5)*.008,-.04,.04);
            course=new Vec3(.042*Math.cos(angle),verticalCollision?.035:lift,.042*Math.sin(angle));
        }
        var velocity=holding()?Vec3.ZERO:course;
        setDeltaMovement(velocity);
        move(MoverType.SELF,velocity);
    }
}
