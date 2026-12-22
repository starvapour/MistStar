package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;

final class BoneAnt extends PathfinderMob {
    private static final EntityDataAccessor<Boolean> LOADED=SynchedEntityData.defineId(BoneAnt.class,EntityDataSerializers.BOOLEAN);
    private BlockPos nest;
    private Vec3 remains;
    private int search;

    BoneAnt(EntityType<? extends BoneAnt> type,Level world) { super(type,world); }

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(LOADED,false);
    }

    boolean loaded() { return entityData.get(LOADED); }

    static boolean habitat(EntityType<BoneAnt> type,ServerLevelAccessor world,MobSpawnType reason,BlockPos pos,RandomSource random) {
        return world.getBlockState(pos.below()).is(BlockTags.DIRT) && world.getFluidState(pos).isEmpty();
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.4));
        goalSelector.addGoal(3,new WaterAvoidingRandomStrollGoal(this,.8) {
            @Override public boolean canUse() { return remains==null && !loaded() && super.canUse(); }
        });
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (nest!=null) tag.putLong("AntNest",nest.asLong());
        tag.putBoolean("NestMaterial",loaded());
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("AntNest")) nest=BlockPos.of(tag.getLong("AntNest"));
        entityData.set(LOADED,tag.getBoolean("NestMaterial"));
    }

    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (nest==null) nest=blockPosition();
        if (isInWater() || hurtTime>0 || tickCount%5!=0) return;
        if (loaded()) {
            if (nest.closerToCenterThan(position(),1.1)) {
                entityData.set(LOADED,false);
                getNavigation().stop();
            } else if (getNavigation().isDone()) getNavigation().moveTo(nest.getX()+.5,nest.getY(),nest.getZ()+.5,1);
            return;
        }
        if (remains==null) {
            for (var animal:level().getEntitiesOfClass(Animal.class,getBoundingBox().inflate(6),
                    e->e.isDeadOrDying() && !e.isRemoved() && !e.isInWater())) {
                if (!hasLineOfSight(animal)) continue;
                remains=animal.position();
                search=32;
                getNavigation().stop();
                break;
            }
        }
        if (remains==null) return;
        if (distanceToSqr(remains)<1) {
            entityData.set(LOADED,true);
            remains=null;
            getNavigation().stop();
        } else if (--search==0) remains=null;
        else if (getNavigation().isDone()) getNavigation().moveTo(remains.x,remains.y,remains.z,1.15);
    }
}
