package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class Branchstreamer extends PathfinderMob {
    static final String ID="branchstreamer", DROP=ID+"_observation";
    static DeferredHolder<EntityType<?>, EntityType<Branchstreamer>> TYPE;
    private static final EntityDataAccessor<Boolean> HELD=SynchedEntityData.defineId(Branchstreamer.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> RAIN=SynchedEntityData.defineId(Branchstreamer.class,EntityDataSerializers.BOOLEAN);
    private int release,turn;
    private Vec3 drift=Vec3.ZERO;
    private BlockPos target;

    static void register() {
        TYPE=Wildlife.animal(ID,Branchstreamer::new,.42f,.8f,()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,5));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }

    Branchstreamer(EntityType<? extends Branchstreamer> type,Level w) {
        super(type,w);
        setNoGravity(true);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(HELD,false);
        b.define(RAIN,false);
    }
    boolean held() { return entityData.get(HELD); }
    boolean wet() { return entityData.get(RAIN); }

    private static boolean branch(LevelReader w,BlockPos pos) {
        var state=w.getBlockState(pos);
        return state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES);
    }

    static boolean habitat(EntityType<Branchstreamer> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return w.isEmptyBlock(p);
        var biome=w.getBiome(p);
        return (biome.is(EclipseColony.ISLES) || biome.is(GlowEyeVulture.FOREST))
                && w.isEmptyBlock(p) && (branch(w,p.above()) || branch(w,p.below()) && w.canSeeSky(p))
                && w.getEntitiesOfClass(Branchstreamer.class,new AABB(p).inflate(12)).isEmpty();
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        return reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION
                || w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,reason,blockPosition(),random);
    }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public boolean causeFallDamage(float distance,float multiplier,DamageSource source) { return false; }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Attached",held());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(HELD,tag.getBoolean("Attached"));
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        entityData.set(HELD,false);
        release=60;
        target=null;
        turn=0;
        return true;
    }

    // 仅选择能从当前位置直接滑抵的枝下空间
    private BlockPos perch() {
        var origin=blockPosition();
        for (var q:BlockPos.withinManhattan(origin,3,4,3)) {
            if (!level().hasChunkAt(q) || !level().isEmptyBlock(q) || !branch(level(),q.above())) continue;
            var hit=level().clip(new ClipContext(getBoundingBox().getCenter(),q.getCenter(),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this));
            if (hit.getType()==HitResult.Type.MISS) return q.immutable();
        }
        return null;
    }

    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi()) return;
        var w=(ServerLevel)level();
        if (tickCount%20==1) entityData.set(RAIN,w.canSeeSky(blockPosition().above(2))
                && LocalWeather.precipitation(w,blockPosition())==Biome.Precipitation.RAIN);
        if (held()) {
            if (branch(w,blockPosition().above())) {
                // 在枝下缓慢横移，吸附端不离开支撑面
                double creep=.0015*Math.sin((tickCount+getId())*.016);
                setDeltaMovement(Vec3.ZERO);
                move(MoverType.SELF,new Vec3(creep,0,0));
                return;
            }
            entityData.set(HELD,false);
            turn=0;
        }
        if (release>0) release--;
        if (--turn<=0 || horizontalCollision || verticalCollision) {
            turn=24+random.nextInt(24);
            target=release>0?null:perch();
            drift=Vec3.directionFromRotation(0,random.nextFloat()*360).scale(.083).add(0,onGround()?.06:-.012,0);
        }
        if (target!=null) {
            var end=Vec3.atBottomCenterOf(target).add(0,1-getBbHeight(),0);
            var gap=end.subtract(position());
            if (!w.hasChunkAt(target) || !branch(w,target.above()) || !w.isEmptyBlock(target)) target=null;
            else if (gap.lengthSqr()<.0064) {
                setPos(end);
                setDeltaMovement(Vec3.ZERO);
                entityData.set(HELD,true);
                target=null;
                return;
            } else drift=gap.normalize().scale(.08);
        }
        var v=getDeltaMovement().lerp(drift,.25);
        if (!w.hasChunkAt(BlockPos.containing(position().add(v)))) v=Vec3.ZERO;
        setDeltaMovement(v);
        move(MoverType.SELF,v);
    }
}
