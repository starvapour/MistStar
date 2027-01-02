package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.util.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class ThermocolorFish extends AbstractSchoolingFish {
    static final String ID="thermocolor_fish", DROP=ID+"_skin", BUCKET=ID+"_bucket";
    static DeferredHolder<EntityType<?>, EntityType<ThermocolorFish>> TYPE;
    private static final ResourceLocation SHELF=ResourceLocation.parse("miststar:rainbow_shelf");
    private static final EntityDataAccessor<Integer> SHADE=SynchedEntityData.defineId(ThermocolorFish.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PULSE=SynchedEntityData.defineId(ThermocolorFish.class,EntityDataSerializers.INT);
    private int flashStart=-100,rest,flee;
    private Vec3 away=Vec3.ZERO;

    static void register() {
        TYPE=Wildlife.animal(ID,ThermocolorFish::new,.62f,.40f,AbstractFish::createAttributes);
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    ThermocolorFish(EntityType<? extends ThermocolorFish> type,Level level) { super(type,level); }
    @Override public int getMaxSchoolSize() { return 5; }
    @Override protected SoundEvent getFlopSound() { return SoundEvents.COD_FLOP; }
    @Override public ItemStack getBucketItemStack() { return new ItemStack(Wildlife.get(BUCKET)); }

    static boolean habitat(EntityType<ThermocolorFish> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (!w.hasChunkAt(p) || !w.isWaterAt(p) || !w.getBlockState(p).getCollisionShape(w,p).isEmpty()) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        int depth=w.getSeaLevel()-p.getY();
        return depth>=2 && depth<=12 && w.getBiome(p).is(SHELF) && w.isWaterAt(p.above()) && w.isWaterAt(p.below())
                && w.canSeeSkyFromBelowWater(p) && w.getEntitiesOfClass(ThermocolorFish.class,new AABB(p).inflate(24),Entity::isAlive).size()<12;
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(SHADE,4);
        b.define(PULSE,0);
    }
    int shade() { return entityData.get(SHADE); }
    int flashAge() { return tickCount-flashStart; }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key==PULSE) flashStart=tickCount;
    }
    private void saveShade(CompoundTag tag) { tag.putInt("WaterShade",shade()); }
    private void readShade(CompoundTag tag) {
        if (tag.contains("WaterShade")) entityData.set(SHADE,Mth.clamp(tag.getInt("WaterShade"),0,8));
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) { super.addAdditionalSaveData(tag); saveShade(tag); }
    @Override public void readAdditionalSaveData(CompoundTag tag) { super.readAdditionalSaveData(tag); readShade(tag); }
    @Override public void saveToBucketTag(ItemStack bucket) {
        super.saveToBucketTag(bucket);
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA,bucket,this::saveShade);
    }
    @Override public void loadFromBucketTag(CompoundTag tag) { super.loadFromBucketTag(tag); readShade(tag); }

    private void evade(Vec3 origin) {
        away=position().subtract(origin).normalize();
        if (away.lengthSqr()<.001) away=getLookAngle();
        flee=22;
        rest=48;
        entityData.set(PULSE,entityData.get(PULSE)+1);
    }
    void disturb(Vec3 origin) {
        evade(origin);
        for (var fish:level().getEntitiesOfClass(ThermocolorFish.class,getBoundingBox().inflate(5),
                f->f!=this && f.isAlive() && f.isInWater() && f.rest==0 && f.hasLineOfSight(this))) fish.evade(origin);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (level() instanceof ServerLevel && isInWater()) disturb(source.getSourcePosition()==null?position():source.getSourcePosition());
        return true;
    }
    // 只靠近带状海藻取食，不破坏方块或强行拉离鱼群
    private void graze() {
        if (isFollower() || !getNavigation().isDone()) return;
        var weed=((BlockItem)Wildlife.get("ribbonweed")).getBlock();
        for (var pos:BlockPos.withinManhattan(blockPosition(),3,2,3)) {
            if (!level().hasChunkAt(pos) || !level().getBlockState(pos).is(weed) || !level().isWaterAt(pos.above())) continue;
            getNavigation().moveTo(pos.getX()+.5,pos.getY()+1.3,pos.getZ()+.5,.85);
            return;
        }
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isEffectiveAi() || !isInWater()) { super.travel(input); return; }
        if (rest>0) rest--;
        // 用所在水域群系的基准温度近似水温，装桶后保留原色再逐档适应
        if (tickCount%20==0) {
            float base=level().getBiome(blockPosition()).value().getBaseTemperature();
            int goal=Mth.clamp(Math.round(base*8),0,8);
            entityData.set(SHADE,shade()+Integer.compare(goal,shade()));
        }
        if (rest==0 && tickCount%5==0) {
            for (var p:level().getEntitiesOfClass(net.minecraft.world.entity.player.Player.class,getBoundingBox().inflate(2),
                    e->!e.isSpectator() && e.isInWater() && (e.swinging || e.isSwimming()) && hasLineOfSight(e))) {
                disturb(p.position());
                break;
            }
        }
        if (flee>0) {
            flee--;
            var ahead=BlockPos.containing(position().add(away.scale(.7)));
            if (horizontalCollision || verticalCollision || !level().hasChunkAt(ahead) || !level().isWaterAt(ahead))
                away=new Vec3(-away.z,-away.y,away.x).normalize();
            var v=getDeltaMovement().lerp(away.scale(.25),.45);
            setDeltaMovement(v);
            move(MoverType.SELF,v);
            if (v.horizontalDistanceSqr()>.00001) setYRot((float)Math.toDegrees(Math.atan2(-v.x,v.z)));
            yHeadRot=yBodyRot=getYRot();
            return;
        }
        if (rest==0 && (tickCount+getId())%100==0) graze();
        super.travel(input);
    }
}
