package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class StasisDecomposer extends PathfinderMob implements Specimen.Animated {
    static final String ID="stasis_decomposer_colony_dome",DROP="stasis_decomposer_fused_scrap";
    static final float WIDTH=.9375f,HEIGHT=1.125f,DOWN=.6875f;
    static DeferredHolder<EntityType<?>, EntityType<StasisDecomposer>> TYPE;
    private static final EntityDataAccessor<Boolean> BROKEN=SynchedEntityData.defineId(StasisDecomposer.class,EntityDataSerializers.BOOLEAN);
    private static final DustParticleOptions DRIP=new DustParticleOptions(new org.joml.Vector3f(.59f,.30f,.19f),.48f);
    private int repair,rest=100,attack,dash,repath;
    private boolean low;
    private float lastFold,fold,previewStride;
    static void register() {
        TYPE=Wildlife.animal(ID,StasisDecomposer::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,24).add(Attributes.MOVEMENT_SPEED,.17)
                .add(Attributes.FOLLOW_RANGE,12).add(Attributes.KNOCKBACK_RESISTANCE,.36).add(Attributes.ATTACK_DAMAGE,3));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    StasisDecomposer(EntityType<? extends StasisDecomposer> type,Level w) {
        super(type,w);
        setPersistenceRequired();
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(4,new WaterAvoidingRandomStrollGoal(this,.7,100) {
            @Override public boolean canUse() { return !broken() && getTarget()==null && super.canUse(); }
            @Override public boolean canContinueToUse() { return !broken() && getTarget()==null && super.canContinueToUse(); }
        });
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(BROKEN,false);
    }
    boolean broken() { return entityData.get(BROKEN); }
    float fold(float partial) { return Mth.lerp(partial,lastFold,fold); }
    float previewStride() { return previewStride; }
    void preview(int form) {
        if (isAddedToLevel()) return;
        previewStride=form==1?1:0;
        fold=lastFold=form==2?1:0;
        entityData.set(BROKEN,form==2);
    }
    @Override public void previewTick(int tick) {
        previewStride=Specimen.approach(previewStride,(tick/72)%2==1?1:0,.1f);
        lastFold=fold=0;
        entityData.set(BROKEN,false);
    }
    @Override protected EntityDimensions getDefaultDimensions(Pose pose) {
        return low?EntityDimensions.scalable(WIDTH,DOWN).withEyeHeight(.45f):super.getDefaultDimensions(pose);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> k) {
        super.onSyncedDataUpdated(k);
        if (k==BROKEN && low!=broken()) {
            low=broken();
            refreshDimensions();
        }
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("ColonyRepair",repair);
        tag.putInt("ColonyGrace",rest);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        repair=Math.clamp(tag.getInt("ColonyRepair"),0,120);
        rest=Math.clamp(tag.getInt("ColonyGrace"),0,100);
        entityData.set(BROKEN,repair>0);
    }
    static boolean habitat(EntityType<StasisDecomposer> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION || !w.hasChunkAt(p)
                || w.isOutsideBuildHeight(p) || w.isOutsideBuildHeight(p.above())
                || !w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)) return false;
        var box=type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        return w.noCollision(box) && !w.containsAnyLiquid(box)
                && w.getEntitiesOfClass(LivingEntity.class,box,Entity::isAlive).isEmpty();
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        return w instanceof ServerLevelAccessor world && habitat(TYPE.get(),world,reason,blockPosition(),random);
    }
    private boolean knee(DamageSource hit) {
        if (!(hit.getDirectEntity() instanceof Projectile projectile) || !hit.is(DamageTypeTags.IS_PROJECTILE)) return false;
        // Sweep in the same local frame as the two legs, including the step range
        float turn=(yBodyRot-180)*Mth.DEG_TO_RAD;
        var start=projectile.position().subtract(position()).yRot(turn).scale(1/getScale());
        var v=projectile.getDeltaMovement().yRot(turn).scale(1/getScale());
        if (v.lengthSqr()<.12) v=v.normalize().scale(.7);
        var from=start.subtract(v);
        var to=start.add(v);
        for(int sign:new int[]{-1,1}) {
            var joint=new AABB(.055*sign,.21,-.35,.316*sign,.572,.14);
            if (joint.contains(start) || joint.contains(from) || joint.clip(from,to).isPresent()) return true;
        }
        return false;
    }
    @Override public boolean hurt(DamageSource hit,float amount) {
        boolean joint=!broken() && knee(hit);
        if (hit.is(DamageTypeTags.IS_FIRE)) amount*=3;
        if (!super.hurt(hit,amount)) return false;
        if (!level().isClientSide && joint && isAlive()) {
            repair=120;
            dash=0;
            setTarget(null);
            getNavigation().stop();
            setSprinting(false);
            setDeltaMovement(Vec3.ZERO);
            entityData.set(BROKEN,true);
            playSound(SoundEvents.CHAIN_BREAK,.54f,.67f);
            if (hit.getEntity() instanceof Player player) Wildlife.award(player,"snap_the_joint");
        }
        return true;
    }
    @Override public void tick() {
        super.tick();
        if (level().isClientSide) {
            lastFold=fold;
            fold=Mth.approach(fold,broken()?1:0,broken()?.17f:.10f);
        }
    }
    @Override public void travel(Vec3 input) {
        if (broken()) {
            setJumping(false);
            setDeltaMovement(0,getDeltaMovement().y,0);
            super.travel(Vec3.ZERO);
        } else super.travel(input);
    }
    boolean eligible(Player p) {
        return p.level()==level() && p.isAlive() && !p.isRemoved() && !p.isSpectator() && !p.isCreative()
                && !isAlliedTo(p) && level().getDifficulty()!=Difficulty.PEACEFUL && !p.isInWater()
                && distanceToSqr(p)<144 && hasLineOfSight(p);
    }
    void mend() {
        if (--repair>0) return;
        var volume=getBoundingBox().expandTowards(0,(HEIGHT-DOWN)*getScale(),0);
        if (!level().noCollision(this,volume) || level().containsAnyLiquid(volume)
                || !level().getEntitiesOfClass(LivingEntity.class,volume,e->e!=this && e.isAlive()).isEmpty()) {
            repair=10;
            return;
        }
        entityData.set(BROKEN,false);
        rest=40;
        playSound(SoundEvents.IRON_TRAPDOOR_OPEN,.46f,.75f);
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (broken()) {
            getNavigation().stop();
            setTarget(null);
            mend();
            return;
        }
        var w=(ServerLevel)level();
        if (onGround() && getDeltaMovement().horizontalDistanceSqr()>.0003 && (tickCount+getId())%12==0) {
            double side=(tickCount+getId())%24==0?.155:-.155;
            var joint=position().add(new Vec3(side,.42,0).yRot(-yBodyRot*Mth.DEG_TO_RAD).scale(getScale()));
            w.sendParticles(DRIP,joint.x,joint.y,joint.z,2,.017,.048,.017,.012);
        }
        if (rest>0) {rest--;return;}
        if (attack>0) attack--;
        var target=getTarget();
        if (target!=null && (!(target instanceof Player p) || !eligible(p))) {
            setTarget(null);
            getNavigation().stop();
            setSprinting(false);
            dash=0;
            return;
        }
        // Broken optics respond to nearby motion, with a short point-blank fallback
        if (target==null && (tickCount+getId())%12==0) {
            double best=81;
            for(var p:w.getEntitiesOfClass(ServerPlayer.class,getBoundingBox().inflate(9,3,9))) {
                double d=distanceToSqr(p);
                if (d>=best || d>6.25 && (p.isShiftKeyDown() || p.getKnownMovement().horizontalDistanceSqr()<.0004
                        && p.walkDist<=p.walkDistO+.006f && !p.isSprinting()) || !eligible(p)) continue;
                best=d;
                target=p;
            }
            if (target!=null) setTarget(target);
        }
        if (target==null) return;
        double d=distanceToSqr(target);
        if (dash>0) dash--;
        else if (dash<0) dash++;
        if (dash==0 && d>=2.25 && d<30) dash=15;
        if (dash==1) dash=-60;
        if (isSprinting()!=(dash>0)) setSprinting(dash>0);
        if (--repath<=0) {
            repath=6;
            getNavigation().moveTo(target,dash>0?1.95:.89);
        }
        if (attack==0 && d<2.25 && getBoundingBox().inflate(.61,.22,.61).intersects(target.getBoundingBox())) {
            attack=28;
            doHurtTarget(target);
        }
    }
}
