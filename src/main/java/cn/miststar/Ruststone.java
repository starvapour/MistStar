package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.core.particles.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;

final class Ruststone extends PathfinderMob {
    static final String ID="ruststone_creature";
    static final String SHELL=ID+"_streaked_shell";
    private static final EntityDataAccessor<Boolean> PEBBLE=SynchedEntityData.defineId(Ruststone.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> SHIFT=SynchedEntityData.defineId(Ruststone.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> GIANT=SynchedEntityData.defineId(Ruststone.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> COMBAT_AVATAR=SynchedEntityData.defineId(Ruststone.class,EntityDataSerializers.BOOLEAN);
    private static final ResourceLocation GROVE=ResourceLocation.parse("miststar:snow_grove");
    static final EntityDimensions MASS=EntityDimensions.scalable(5.6f,5.5f);
    static final EntityDimensions AVATAR_SIZE=EntityDimensions.scalable(2.65f,2.25f);
    private int feeding,nudge,still;
    ChangmingBoulder boulder;

    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(PEBBLE,false);
        data.define(SHIFT,false);
        data.define(GIANT,false);
        data.define(COMBAT_AVATAR,false);
    }

    boolean giant() { return entityData.get(GIANT); }
    boolean combatAvatar() { return entityData.get(COMBAT_AVATAR); }
    void markCombatAvatar() {
        entityData.set(COMBAT_AVATAR,true);
        entityData.set(GIANT,false);
        entityData.set(PEBBLE,false);
        refreshDimensions();
    }

    @Override protected boolean shouldDropLoot() { return boulder==null && super.shouldDropLoot(); }
    @Override public boolean shouldBeSaved() { return boulder==null && super.shouldBeSaved(); }

    @Override protected EntityDimensions getDefaultDimensions(Pose pose) {
        return combatAvatar()?AVATAR_SIZE:giant()?MASS:super.getDefaultDimensions(pose);
    }

    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key==GIANT || key==COMBAT_AVATAR) refreshDimensions();
    }

    boolean pebble() { return entityData.get(PEBBLE); }
    boolean shifting() { return entityData.get(SHIFT); }

    private void size(boolean small,boolean giant) {
        entityData.set(GIANT,giant);
        entityData.set(PEBBLE,small);
        getAttribute(Attributes.SCALE).setBaseValue(small?.18:1);
        refreshDimensions();
    }

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor w,DifficultyInstance difficulty,MobSpawnType reason,SpawnGroupData group) {
        var result=super.finalizeSpawn(w,difficulty,reason,group);
        if (reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION) {
            boolean snow=w.getBiome(blockPosition()).is(GROVE);
            size(!snow && random.nextInt(3)!=0,snow);
        }
        return result;
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Pebble",pebble());
        tag.putBoolean("Colossus",giant());
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Colossus") || tag.contains("Pebble"))
            size(!tag.getBoolean("Colossus") && tag.getBoolean("Pebble"),tag.getBoolean("Colossus"));
    }

    Ruststone(EntityType<? extends Ruststone> type,Level level) { super(type,level); }

    static boolean habitat(EntityType<Ruststone> type,ServerLevelAccessor world,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (world.getBiome(p).is(GROVE)) return world instanceof ServerLevel server && snowSpace(server,p);
        return soil(world,p);
    }

    static boolean snowSpace(ServerLevel world,BlockPos p) {
        if (!world.getBlockState(p).is(Blocks.SNOW) && !world.getBlockState(p.below()).is(Blocks.SNOW_BLOCK)) return false;
        if (!world.hasChunksAt(p.offset(-3,0,-3),p.offset(3,6,3))) return false;
        var box=MASS.makeBoundingBox(p.getX()+.5,p.getY(),p.getZ()+.5);
        return world.noCollision(box) && !world.containsAnyLiquid(box)
                && world.getEntitiesOfClass(Ruststone.class,box.inflate(32),Ruststone::giant).isEmpty();
    }

    static boolean summonGiant(ServerLevel world,BlockPos pos) {
        var giant=Wildlife.RUST.get().create(world);
        if (giant==null) return false;
        giant.size(false,true);
        giant.moveTo(pos,world.random.nextFloat()*360,0);
        return world.addFreshEntity(giant);
    }

    private static boolean soil(LevelAccessor world,BlockPos p) {
        var soil=world.getBlockState(p.below());
        return (soil.is(BlockTags.DIRT) || soil.is(Shore.block("indigo_mat_soil"))) && world.getFluidState(p).isEmpty();
    }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(2,new WaterAvoidingRandomStrollGoal(this,.75) {
            @Override public boolean canUse() { return still==0 && nudge==0 && feeding==0 && !isVehicle() && super.canUse(); }
            @Override public boolean canContinueToUse() { return still==0 && feeding==0 && !isVehicle() && super.canContinueToUse(); }
        });
    }

    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        if (combatAvatar() || giant() || !player.getItemInHand(hand).isEmpty() || player.isSecondaryUseActive() || isVehicle() || !isAlive())
            return super.mobInteract(player,hand);
        if (pebble()) {
            if (!level().isClientSide && nudge==0) {
                getNavigation().stop();
                feeding=0;
                nudge=16;
                entityData.set(SHIFT,true);
                lookAt(player,180,90);
                setYRot(getYHeadRot());
                var away=position().subtract(player.position()).multiply(1,0,1).normalize();
                push(away.x*.13,0,away.z*.13);
                playSound(SoundEvents.GRAVEL_STEP,.28f,1.4f);
                Wildlife.award(player,"pebble_gaze");
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (!level().noCollision(player,player.getBoundingBox().move(getX()-player.getX(),
                getY()+getBbHeight()-player.getY(),getZ()-player.getZ()))) return InteractionResult.PASS;
        if (!level().isClientSide) {
            if (!player.startRiding(this)) return InteractionResult.PASS;
            getNavigation().stop();
            Wildlife.award(player,"living_seat");
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (isAlive() && isEffectiveAi() && !combatAvatar() && !isVehicle()) {
            still=pebble()?80:45;
            feeding=0;
            getNavigation().stop();
        }
        return true;
    }

    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (boulder!=null) {
            boulder.tick(this);
            return;
        }
        if (nudge>0) {
            if (--nudge==0) entityData.set(SHIFT,false);
            return;
        }
        if (still>0) { still--; return; }
        if (isVehicle() || !onGround() || isInWater()) { feeding=0; return; }
        if (giant() && tickCount%8==0 && getDeltaMovement().horizontalDistanceSqr()>.00001) {
            var rear=position().subtract(getForward().scale(2.55));
            var p=BlockPos.containing(rear);
            if (level().getBlockState(p).is(Blocks.SNOW) || level().getBlockState(p.below()).is(Blocks.SNOW_BLOCK))
                ((ServerLevel)level()).sendParticles(ParticleTypes.SNOWFLAKE,rear.x,rear.y+.13,rear.z,6,.55,.03,.55,.01);
        }
        if (feeding==0 && tickCount%100==0 && soil(level(),blockPosition())) {
            feeding=32;
            getNavigation().stop();
        }
        if (feeding>0) {
            if (feeding%8==0) {
                var soil=level().getBlockState(blockPosition().below());
                var front=position().add(getForward().scale(.42*getScale()));
                ((ServerLevel)level()).sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,soil),
                        front.x,getY()+.06*getScale(),front.z,pebble()?1:4,.14*getScale(),.04*getScale(),.14*getScale(),.02);
                playSound(SoundEvents.GRAVEL_HIT,.35f,.55f);
            }
            feeding--;
        } else if (tickCount%36==0 && getDeltaMovement().horizontalDistanceSqr()>.00001)
            playSound(SoundEvents.GRINDSTONE_USE,.19f,.55f);
    }

    boolean feeding() { return feeding>0; }
}
