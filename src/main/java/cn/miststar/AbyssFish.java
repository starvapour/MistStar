package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.CopperBulbBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

final class AbyssFish extends AbstractFish {
    static final String TUBE="triple_tube_fish", EEL="bipolar_eel";
    private static final EntityDataAccessor<Boolean> REVERSE=SynchedEntityData.defineId(AbyssFish.class,EntityDataSerializers.BOOLEAN);
    private static final net.minecraft.tags.TagKey<Item> ALGAE=net.minecraft.tags.TagKey.create(
            net.minecraft.core.registries.Registries.ITEM,net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("miststar","seaweeds"));
    private int flipCooldown, discharge, impulse;
    private Vec3 response=Vec3.ZERO;
    private float roll,previous;
    private boolean linked;

    AbyssFish(EntityType<? extends AbyssFish> type,Level world) { super(type,world); }
    boolean eel() { return getType()==Wildlife.EEL.get(); }
    boolean reverse() { return entityData.get(REVERSE); }
    float roll(float partial) { return previous+(roll-previous)*partial; }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(REVERSE,false);
    }
    @Override protected SoundEvent getFlopSound() { return SoundEvents.COD_FLOP; }
    @Override public ItemStack getBucketItemStack() {
        return new ItemStack(Wildlife.get((eel()?EEL:TUBE)+"_bucket"));
    }
    static boolean habitat(EntityType<AbyssFish> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        int depth=w.getSeaLevel()-p.getY();
        return (type==Wildlife.EEL.get()?depth>=12:depth>=1 && depth<=8)
                && w.isWaterAt(p) && w.isWaterAt(p.below());
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor w,DifficultyInstance d,MobSpawnType reason,SpawnGroupData group) {
        if (eel() && reason==MobSpawnType.NATURAL) entityData.set(REVERSE,random.nextBoolean());
        return super.finalizeSpawn(w,d,reason,group);
    }
    private void saveSide(CompoundTag tag) {
        if (!eel()) return;
        tag.putBoolean("GreenOutside",reverse());
        tag.putInt("Discharge",discharge);
    }
    private void readSide(CompoundTag tag) {
        if (!eel()) return;
        entityData.set(REVERSE,tag.getBoolean("GreenOutside"));
        discharge=Math.clamp(tag.getInt("Discharge"),0,100);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) { super.addAdditionalSaveData(tag); saveSide(tag); }
    @Override public void readAdditionalSaveData(CompoundTag tag) { super.readAdditionalSaveData(tag); readSide(tag); }
    @Override public void saveToBucketTag(ItemStack bucket) {
        super.saveToBucketTag(bucket);
        if (eel()) CustomData.update(DataComponents.BUCKET_ENTITY_DATA,bucket,this::saveSide);
    }
    @Override public void loadFromBucketTag(CompoundTag tag) { super.loadFromBucketTag(tag); readSide(tag); }

    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand) {
        if (!eel() || !p.getItemInHand(hand).isEmpty() || !isInWater()) return super.mobInteract(p,hand);
        if (!level().isClientSide && flipCooldown==0) {
            entityData.set(REVERSE,!reverse());
            flipCooldown=24;
            playSound(SoundEvents.FISH_SWIM,.7f,.7f);
            Wildlife.award(p,"other_side");
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    @Override public void tick() {
        super.tick();
        if (level().isClientSide) {
            previous=roll;
            roll=reverse()?Math.min(1,roll+.05f):Math.max(0,roll-.05f);
        }
    }

    // One pulse on contact, never one per tick. A paired bulb retains its normal redstone behaviour.
    private void couple(ServerLevel w) {
        var mates=w.getEntitiesOfClass(AbyssFish.class,getBoundingBox().inflate(2),
                other->other!=this && other.isAlive() && other.eel() && other.isInWater()
                        && other.reverse()!=reverse() && distanceToSqr(other)<=4 && hasLineOfSight(other));
        if (mates.isEmpty()) { linked=false; return; }
        if (linked || discharge>0) return;
        var mate=mates.getFirst();
        if (mate.linked || mate.discharge>0) return;
        linked=mate.linked=true;
        discharge=mate.discharge=100;
        var mid=position().lerp(mate.position(),.5);
        w.sendParticles(ParticleTypes.ELECTRIC_SPARK,mid.x,mid.y+.15,mid.z,9,.35,.16,.35,.02);
        for (var pos:BlockPos.withinManhattan(BlockPos.containing(mid),2,2,2)) {
            if (!w.hasChunkAt(pos)) continue;
            var state=w.getBlockState(pos);
            if (state.getBlock() instanceof CopperBulbBlock && !state.getValue(BlockStateProperties.LIT)) {
                w.setBlockAndUpdate(pos.immutable(),state.setValue(BlockStateProperties.LIT,true));
                w.playSound(null,pos,SoundEvents.COPPER_BULB_TURN_ON,net.minecraft.sounds.SoundSource.BLOCKS,.6f,1);
                break;
            }
        }
    }

    private void sense() {
        double strongest=.002;
        Vec3 drift=null;
        for (var e:level().getEntities(this,getBoundingBox().inflate(5),e->e.isInWater() && !e.isSpectator())) {
            if (e instanceof ItemEntity it && it.getItem().is(ALGAE)) {
                if (drift==null && hasLineOfSight(it)) drift=it.position().subtract(position());
            } else if (e instanceof LivingEntity && !(e instanceof AbyssFish)) {
                double speed=e.getDeltaMovement().lengthSqr();
                if (speed>strongest && hasLineOfSight(e)) {
                    strongest=speed;
                    drift=e.position().subtract(position());
                }
            }
        }
        if (drift!=null) {
            response=drift.normalize().scale(strongest>.032?-.15:.065);
            impulse=10;
        } else if (level().isDay() && random.nextInt(8)==0) {
            response=new Vec3(0,.075,0);
            impulse=24;
        }
    }
    void chase(Vec3 delta) {
        if (impulse>0 || hurtTime>0) return;
        response=delta.normalize().scale(.21);
        impulse=16;
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isEffectiveAi() || !isInWater()) { super.travel(input); return; }
        if (eel()) {
            if (flipCooldown>0) flipCooldown--;
            if (discharge>0) discharge--;
            if ((tickCount+getId())%10==0) couple((ServerLevel)level());
        } else if ((tickCount+getId())%12==0 && hurtTime==0) sense();
        if (impulse>0 && hurtTime==0 && level().isWaterAt(BlockPos.containing(position().add(response.scale(3))))) {
            impulse--;
            if (response.horizontalDistanceSqr()>.0001)
                setYRot((float)Math.toDegrees(Math.atan2(-response.x,response.z)));
            yBodyRot=yHeadRot=getYRot();
            setDeltaMovement(response);
            move(MoverType.SELF,response);
            return;
        }
        impulse=0;
        super.travel(input);
    }
}
