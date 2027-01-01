package cn.miststar;

import java.util.Comparator;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;

final class Frostblood extends PathfinderMob implements HarvestAnimal.Target {
    @Override public int harvestRemaining(Vec3 hit) { return rest; }

    static final String ID="frostblood_insect",SAMPLE=ID+"_specimen",CRYSTAL="frostblood_crystal";
    private static final TagKey<Item> CARRION=TagKey.create(Registries.ITEM,ResourceLocation.parse("miststar:frostblood_food"));
    private static final EntityDataAccessor<Boolean> FEEDING=SynchedEntityData.defineId(Frostblood.class,EntityDataSerializers.BOOLEAN);
    private static final ResourceLocation PEAK=ResourceLocation.parse("miststar:tianzhu_mountain");
    private ItemEntity target;
    private int rest,panic,search,chew,approach,feedingTicks;

    Frostblood(EntityType<? extends Frostblood> type,Level w) { super(type,w); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(FEEDING,false);
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.45));
        goalSelector.addGoal(4,new WaterAvoidingRandomStrollGoal(this,.75) {
            @Override public boolean canUse() { return target==null && !feeding() && super.canUse(); }
            @Override public boolean canContinueToUse() { return target==null && !feeding() && super.canContinueToUse(); }
        });
    }
    static boolean habitat(EntityType<Frostblood> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos pos,RandomSource rng) {
        return FrostShade.snowfield(w,pos) && !w.getBiome(pos).is(PEAK)
                && w.getEntitiesOfClass(Frostblood.class,new AABB(pos).inflate(32),Entity::isAlive).size()<3;
    }
    @Override public boolean canFreeze() { return false; }
    @Override public int getMaxSpawnClusterSize() { return 2; }
    @Override protected MovementEmission getMovementEmission() { return MovementEmission.NONE; }
    boolean feeding() { return entityData.get(FEEDING); }
    boolean hungry() { return rest==0 && panic==0; }
    void storeTimers(CompoundTag tag) {
        tag.putInt("Sated",rest);
        tag.putInt("Flee",panic);
    }
    void loadTimers(CompoundTag tag) {
        rest=Math.max(0,tag.getInt("Sated"));
        panic=Math.max(0,tag.getInt("Flee"));
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        storeTimers(tag);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        loadTimers(tag);
    }
    private void abandon() {
        target=null;
        chew=approach=0;
        search=20;
        entityData.set(FEEDING,false);
        getNavigation().stop();
    }
    @Override public boolean hurt(DamageSource src,float amount) {
        if (!super.hurt(src,amount)) return false;
        if (!level().isClientSide) {
            abandon();
            panic=80;
        }
        return true;
    }
    private void freezeMeal(ServerLevel w) {
        abandon();
        rest=HarvestAnimal.FROST_MEAL.duration(random);
        feedingTicks=35;
        heal(1);
        entityData.set(FEEDING,true);
        playSound(SoundEvents.AMETHYST_BLOCK_CHIME,.75f,1.38f);
        w.sendParticles(ParticleTypes.SNOWFLAKE,getX(),getY()+.11,getZ(),10,.13,.05,.13,.018);
        spawnAtLocation(Wildlife.get(CRYSTAL));
    }
    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if (player.isSpectator() || !isAlive()) return InteractionResult.PASS;
        if (!stack.is(CARRION)) return super.mobInteract(player,hand);
        if (!hungry()) {
            if (rest>0) HarvestAnimal.waiting(player,rest,"message.miststar.harvest.animal.frost");
            return super.mobInteract(player,hand);
        }
        if (level() instanceof ServerLevel w) {
            stack.consume(1,player);
            freezeMeal(w);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    private boolean edible(ItemEntity e) {
        return e.isAlive() && e.level()==level() && e.getOwner()==null && !e.hasPickUpDelay()
                && e.getItem().is(CARRION) && !e.isInWater() && distanceToSqr(e)<64
                && Math.abs(e.getY()-getY())<1.35 && hasLineOfSight(e);
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (panic>0) panic--;
        if (rest>0) {
            rest--;
            if (feedingTicks>0 && --feedingTicks==0) entityData.set(FEEDING,false);
            return;
        }
        var w=(ServerLevel)level();
        if (panic>0 || !w.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
            if (target!=null) abandon();
            return;
        }
        if (target==null) {
            if (--search>0) return;
            search=24+random.nextInt(12);
            target=w.getEntitiesOfClass(ItemEntity.class,getBoundingBox().inflate(7,1.5,7),this::edible).stream()
                    .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
            if (target==null) return;
            getNavigation().stop();
        }
        if (++approach>140 || !edible(target)) { abandon(); return; }
        var dir=target.position().subtract(position());
        setYRot((float)Math.toDegrees(Math.atan2(-dir.x,dir.z)));
        yHeadRot=yBodyRot=getYRot();
        if (distanceToSqr(target)>.24) {
            chew=0;
            entityData.set(FEEDING,false);
            if (dir.horizontalDistanceSqr()<1.44 && Math.abs(dir.y)<.5) {
                getNavigation().stop();
                getMoveControl().setWantedPosition(target.getX(),target.getY(),target.getZ(),.82);
            } else if (approach%10==1) getNavigation().moveTo(target,1.08);
            return;
        }
        getNavigation().stop();
        entityData.set(FEEDING,true);
        if (++chew>=28) {
            var scraps=target.getItem().copy();
            scraps.shrink(1);
            if (scraps.isEmpty()) target.discard();
            else target.setItem(scraps);
            freezeMeal(w);
        }
    }
}
