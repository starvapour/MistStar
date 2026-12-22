package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

final class SnowRabbit extends PathfinderMob {
    private static final EntityDataAccessor<Boolean> CURLED=SynchedEntityData.defineId(SnowRabbit.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> KIT=SynchedEntityData.defineId(SnowRabbit.class,EntityDataSerializers.BOOLEAN);
    private int alarm,nextHop,remaining;
    private Vec3 away=Vec3.ZERO;

    SnowRabbit(EntityType<? extends SnowRabbit> type,Level w) { super(type,w); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(CURLED,false);
        b.define(KIT,false);
    }
    @Override public boolean isBaby() { return entityData.get(KIT); }

    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (KIT.equals(key)) refreshDimensions();
    }

    void kit(int ticks) {
        remaining=ticks;
        entityData.set(KIT,ticks>0);
    }

    @Override public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (isBaby()) tag.putInt("KitTicks",remaining);
    }

    @Override public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        kit(Math.clamp(tag.getInt("KitTicks"),0,24400));
    }

    @Override public void tick() {
        super.tick();
        if (!level().isClientSide && remaining>0 && --remaining==0) {
            var adult=getType().getDimensions().scale(getScale()).makeBoundingBox(position());
            if (level().noCollision(this,adult)) kit(0);
            else remaining=100;
        }
    }

    boolean curled() { return entityData.get(CURLED); }
    static boolean habitat(EntityType<SnowRabbit> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        var floor=w.getBlockState(p.below());
        return floor.is(BlockTags.DIRT) || floor.is(Blocks.SNOW_BLOCK) || floor.is(Blocks.SNOW);
    }

    @Override protected net.minecraft.world.InteractionResult mobInteract(Player player,net.minecraft.world.InteractionHand hand) {
        var meat=player.getItemInHand(hand);
        if (!meat.is(Wildlife.get(Whiplash.RAW)) || getHealth()>=getMaxHealth()) return super.mobInteract(player,hand);
        if (!level().isClientSide) {
            heal(3);
            if (isBaby()) Wildlife.award(player,"snow_nursery");
            meat.consume(1,player);
            playSound(SoundEvents.GENERIC_EAT,.55f,1.45f);
        }
        return net.minecraft.world.InteractionResult.sidedSuccess(level().isClientSide);
    }

    private void startle(Entity threat) {
        tremble(threat);
        if (isBaby()) {
            for (var other:level().getEntitiesOfClass(SnowRabbit.class,getBoundingBox().inflate(.8),
                    r->r!=this && r.isBaby() && r.alarm==0 && r.isAlive() && hasLineOfSight(r))) other.tremble(threat);
        }
    }

    private void tremble(Entity threat) {
        alarm=65;
        away=position().subtract(threat.position()).multiply(1,0,1).normalize();
        entityData.set(CURLED,true);
        playSound(SoundEvents.RABBIT_HURT,.45f,1.45f);
    }

    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (isAlive() && source.getEntity()!=null) startle(source.getEntity());
        return true;
    }

    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (alarm==0 && tickCount%5==0) {
            for (var threat:level().getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(4),
                    e->(e.getType()==Wildlife.NIGHT.get() || e instanceof Player pl && !pl.isSpectator() && pl.isSprinting())
                            && e.isAlive() && hasLineOfSight(e))) {
                startle(threat);
                break;
            }
        }
        // 先抱团发抖，再连续短跳避开惊吓来源
        if (alarm>0 && --alarm==42) {
            entityData.set(CURLED,false);
            nextHop=0;
        }
        if (isInWater()) {
            getJumpControl().jump();
            return;
        }
        if (curled() || --nextHop>0 || !onGround()) return;
        float yaw=alarm>0 ? (float)Math.toDegrees(Math.atan2(-away.x,away.z)) : random.nextFloat()*360;
        setYRot(yaw);
        yHeadRot=yBodyRot=yaw;
        var dir=Vec3.directionFromRotation(0,yaw);
        var dest=BlockPos.containing(position().add(dir));
        nextHop=alarm>0?10:25+random.nextInt(35);
        if (level().isEmptyBlock(dest.below()) && level().isEmptyBlock(dest.below(2))) return;
        setDeltaMovement(dir.scale(alarm>0?.26:.15).add(0,horizontalCollision?.46:.31,0));
        hasImpulse=true;
    }
}
