package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class FishingBeast extends PathfinderMob {
    static final String ID="fishing_beast", DROP=ID+"_tail_tip_sample";
    static DeferredHolder<EntityType<?>, EntityType<FishingBeast>> TYPE;
    private static final ResourceLocation RIVER=ResourceLocation.parse("miststar:river");
    private static final ResourceLocation PRAIRIE=Cocoon.id("prairie"), FOREST=Cocoon.id("moonlight_forest"),
            GLADE=Cocoon.id("indigo_glade");
    private static final EntityDataAccessor<Boolean> CAST=SynchedEntityData.defineId(FishingBeast.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> SNAP=SynchedEntityData.defineId(FishingBeast.class,EntityDataSerializers.BOOLEAN);
    private int rest, waiting, defense, recovery;
    private BlockPos water;
    private RiverFish caught;
    private float cast, prevCast, snap, prevSnap;
    static void register() {
        TYPE=Wildlife.animal(ID,FishingBeast::new,1.24f,1.32f,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,28).add(Attributes.ATTACK_DAMAGE,5)
                .add(Attributes.MOVEMENT_SPEED,.23).add(Attributes.STEP_HEIGHT,1));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    FishingBeast(EntityType<? extends FishingBeast> type,Level w) { super(type,w); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(CAST,false);
        b.define(SNAP,false);
    }
    @Override public void tick() {
        super.tick();
        if (level().isClientSide) {
            prevCast=cast;
            prevSnap=snap;
            cast=Math.clamp(cast+(casting()?.08f:-.09f),0f,1f);
            snap=Math.clamp(snap+(entityData.get(SNAP)?.24f:-.09f),0f,1f);
        }
    }
    float cast(float t) { return prevCast+(cast-prevCast)*t; }
    float snap(float t) { return prevSnap+(snap-prevSnap)*t; }
    boolean casting() { return entityData.get(CAST); }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new MeleeAttackGoal(this,1.15,false));
        goalSelector.addGoal(3,new WaterAvoidingRandomStrollGoal(this,.79,95) {
            @Override public boolean canUse() { return !casting() && caught==null && getTarget()==null && super.canUse(); }
            @Override public boolean canContinueToUse() { return !casting() && caught==null && getTarget()==null && super.canContinueToUse(); }
        });
    }
    @Override public int getMaxSpawnClusterSize() { return 3; }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("FishingRest",rest);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        rest=Math.clamp(tag.getInt("FishingRest"),0,2400);
    }
    private static boolean temperate(Holder<Biome> biome) {
        return biome.is(PRAIRIE) || biome.is(FOREST) || biome.is(GLADE);
    }
    private static boolean surface(LevelReader w,BlockPos q) {
        return w.hasChunkAt(q) && w.getFluidState(q).is(FluidTags.WATER)
                && w.getBlockState(q).getCollisionShape(w,q).isEmpty() && w.isEmptyBlock(q.above());
    }
    // 群系按四格气候网格模糊取样，边界两侧的候选区块都要已加载
    private static boolean sampled(LevelReader w,BlockPos p) {
        return w.hasChunksAt(p.offset(-2,0,-2),p.offset(2,0,2));
    }
    // 第142、211至212章，尾尖仍在岸外两格，沿该方向核对连通水面
    private static boolean riverArm(LevelReader w,BlockPos tip,Direction dir) {
        var middle=tip.relative(dir);
        var far=middle.relative(dir);
        if (!surface(w,middle) || !surface(w,far)) return false;
        return sampled(w,tip) && w.getBiome(tip).is(RIVER)
                || sampled(w,middle) && w.getBiome(middle).is(RIVER)
                || sampled(w,far) && w.getBiome(far).is(RIVER);
    }
    static BlockPos bank(LevelReader w,BlockPos p) {
        return bank(w,p,false);
    }
    private static BlockPos bank(LevelReader w,BlockPos p,boolean riverOnly) {
        BlockPos first=null;
        for (var dir:Direction.Plane.HORIZONTAL) {
            var path=p.relative(dir);
            var q=p.relative(dir,2).below();
            if (!surface(w,q) || !w.hasChunkAt(path) || !w.isEmptyBlock(path) || !w.isEmptyBlock(path.above())) continue;
            if (!riverOnly && first==null) {
                if (!sampled(w,p) || !temperate(w.getBiome(p))) return q;
                first=q;
            }
            if (riverArm(w,q,dir)) return q;
        }
        return first;
    }
    static boolean habitat(EntityType<FishingBeast> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r) {
        if (!w.hasChunksAt(p.offset(-1,0,-1),p.offset(1,0,1))) return false;
        boolean wild=reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION;
        if (wild) {
            if (!sampled(w,p)) return false;
            var site=w.getBiome(p);
            boolean neighbor=!site.is(RIVER);
            if (neighbor && (reason!=MobSpawnType.NATURAL || !temperate(site))) return false;
            if (bank(w,p,neighbor)==null) return false;
        }
        var box=type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        if (!w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP) || w.containsAnyLiquid(box) || !w.noCollision(box)) return false;
        return !wild || w.getEntitiesOfClass(FishingBeast.class,new AABB(p).inflate(20),Entity::isAlive).size()<5;
    }
    private void release() {
        water=null;
        caught=null;
        waiting=0;
        entityData.set(CAST,false);
        entityData.set(SNAP,false);
    }
    void defend(LivingEntity e) {
        if (casting() || caught!=null || !threat(e) || getTarget()==e) return;
        defense=140;
        setTarget(e);
    }
    private boolean threat(LivingEntity e) {
        return e.isAlive() && e.level()==level() && !isAlliedTo(e) && !(e instanceof FishingBeast)
                && !e.isSpectator() && !(e instanceof Player p && (p.isCreative() || level().getDifficulty()==Difficulty.PEACEFUL));
    }
    @Override public boolean hurt(DamageSource source,float damage) {
        if (!super.hurt(source,damage)) return false;
        if (!level().isClientSide && source.getEntity() instanceof LivingEntity e && threat(e)) {
            for (var ally:level().getEntitiesOfClass(FishingBeast.class,getBoundingBox().inflate(9))) {
                if (ally.isAlive() && ally.threat(e) && ally.hasLineOfSight(e) && ally.distanceToSqr(e)<144) {
                    ally.release();
                    ally.defense=140;
                    ally.setTarget(e);
                }
            }
        }
        return true;
    }
    private static boolean wild(RiverFish f) {
        return f.getType()==Wildlife.SILVER.get() && f.isAlive() && !f.hasCustomName() && !f.fromBucket()
                && !f.isPassenger() && !f.isLeashed() && !f.isPersistenceRequired();
    }
    private void lure(ServerLevel w) {
        var tip=Vec3.atCenterOf(water).add(0,.25,0);
        w.sendParticles(ParticleTypes.SPLASH,tip.x,tip.y+.15,tip.z,3,.1,.04,.1,.015);
        for (var f:w.getEntitiesOfClass(RiverFish.class,new AABB(water).inflate(3,1,3),FishingBeast::wild)) {
            if (!f.isInWater() || !hasLineOfSight(f)) continue;
            if (f.distanceToSqr(tip)>.72) {
                f.getNavigation().moveTo(tip.x,tip.y,tip.z,.92);
                continue;
            }
            var dir=position().subtract(tip).multiply(1,0,1).normalize();
            f.getNavigation().stop();
            f.setDeltaMovement(dir.x*.23,.98,dir.z*.23);
            f.hasImpulse=true;
            playSound(SoundEvents.FISHING_BOBBER_SPLASH,.8f,.92f);
            caught=f;
            rest=1200;
            recovery=0;
            entityData.set(SNAP,true);
            entityData.set(CAST,false);
            return;
        }
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (rest>0) rest--;
        var foe=getTarget();
        if (foe!=null) {
            if (--defense<=0 || !threat(foe) || distanceToSqr(foe)>144) { setTarget(null); getNavigation().stop(); }
            return;
        }
        if (caught!=null) {
            if (++recovery>=6) entityData.set(SNAP,false);
            if (recovery>55 || !wild(caught) || caught.level()!=level() || distanceToSqr(caught)>36) { release(); return; }
            if (recovery>=8 && !caught.isInWater() && caught.onGround() && hasLineOfSight(caught)) {
                if (distanceToSqr(caught)<4) {
                    doHurtTarget(caught);
                    playSound(SoundEvents.GENERIC_EAT,.6f,.77f);
                    release();
                } else getNavigation().moveTo(caught,.91);
            }
            return;
        }
        if (rest>0 || !onGround() || isInWater()) {
            if (casting()) release();
            return;
        }
        if (water==null) {
            if (tickCount%40!=0) return;
            var q=bank(level(),blockPosition());
            if (q==null || !level().getEntitiesOfClass(FishingBeast.class,getBoundingBox().inflate(1.25),m->m!=this && m.casting()).isEmpty()) return;
            water=q;
            getNavigation().stop();
            entityData.set(CAST,true);
        }
        if (++waiting>800 || (waiting%5==0 && !water.equals(bank(level(),blockPosition())))) { release(); rest=100; return; }
        var d=position().subtract(Vec3.atCenterOf(water));
        float yaw=(float)Math.toDegrees(Math.atan2(-d.x,d.z));
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
        if (waiting%20==0) lure((ServerLevel)level());
    }
}
