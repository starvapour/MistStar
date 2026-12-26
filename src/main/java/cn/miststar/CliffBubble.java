package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class CliffBubble extends WaterAnimal {
    static final String ID="cliff_bubble", DROP=ID+"_specimen";
    static DeferredHolder<EntityType<?>, EntityType<CliffBubble>> TYPE;
    static final ResourceLocation RIVER=ResourceLocation.parse("miststar:river");
    static final ResourceLocation PEAK=ResourceLocation.parse("miststar:xiankong_mountain");
    private static final EntityDataAccessor<Direction> WALL=SynchedEntityData.defineId(CliffBubble.class,EntityDataSerializers.DIRECTION);
    private static final EntityDataAccessor<Boolean> PRESS=SynchedEntityData.defineId(CliffBubble.class,EntityDataSerializers.BOOLEAN);
    private int brood,contact;
    private float previous,compression;
    private boolean fixed;

    static void register() {
        TYPE=Wildlife.animal(ID,CliffBubble::new,.14f,.10f,()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,6)
                .add(Attributes.KNOCKBACK_RESISTANCE,1));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    CliffBubble(EntityType<? extends CliffBubble> type,Level level) { super(type,level); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(WALL,Direction.SOUTH);
        b.define(PRESS,false);
    }
    Direction wall() { return entityData.get(WALL); }
    float pressure(float part) { return previous+(compression-previous)*part; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public boolean isPushedByFluid(net.neoforged.neoforge.fluids.FluidType f) { return false; }
    @Override public boolean canBeLeashed() { return false; }
    @Override public boolean canBeCollidedWith() { return fixed && isAlive(); }
    @Override public float getPickRadius() { return .075f; }
    @Override protected void pushEntities() {}
    @Override public int getMaxSpawnClusterSize() { return 4; }
    static Direction support(LevelReader w,BlockPos p) {
        if (!w.hasChunkAt(p) || !w.getBlockState(p).is(Blocks.WATER)) return null;
        Direction fallback=null;
        for (var side:Direction.Plane.HORIZONTAL) {
            var q=p.relative(side);
            if (!w.hasChunkAt(q)) continue;
            var state=w.getBlockState(q);
            if (!state.isFaceSturdy(w,q,side.getOpposite())) continue;
            if (state.is(BlockTags.BASE_STONE_OVERWORLD)) return side;
            if (fallback==null) fallback=side;
        }
        return fallback;
    }
    static boolean waterfall(LevelReader w,BlockPos p) {
        var wall=support(w,p);
        if (wall==null || !w.getBlockState(p.relative(wall)).is(BlockTags.BASE_STONE_OVERWORLD)) return false;
        var biome=w.getBiome(p);
        return (biome.is(RIVER) || biome.is(PEAK))
                && (!w.getFluidState(p).isSource() || w.isWaterAt(p.above()) && !w.getFluidState(p.above()).isSource());
    }
    static boolean habitat(EntityType<CliffBubble> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        boolean natural=reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION;
        if (natural ? !waterfall(w,p) : support(w,p)==null) return false;
        return w.getEntitiesOfClass(CliffBubble.class,new AABB(p),Entity::isAlive).isEmpty()
                && (!natural || w.getEntitiesOfClass(CliffBubble.class,new AABB(p).inflate(10),Entity::isAlive).size()<12);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {
        return support(w,blockPosition())!=null && w.isUnobstructed(this);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("BroodRest",brood);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        brood=tag.getInt("BroodRest");
    }
    private void attach(BlockPos p,Direction side) {
        entityData.set(WALL,side);
        fixed=true;
        double y=level().getFluidState(p).getHeight(level(),p)*.5-getBbHeight()*.5;
        var target=Vec3.atBottomCenterOf(p).add(0,y,0).add(Vec3.atLowerCornerOf(side.getNormal()).scale(.499-getBbWidth()*.5));
        if (position().distanceToSqr(target)>.0000001) setPos(target);
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi()) return;
        var p=blockPosition();
        var side=support(level(),p);
        if (side==null) {
            fixed=false;
            super.travel(input);
            return;
        }
        setDeltaMovement(Vec3.ZERO);
        attach(p,side);
    }
    private void press() {
        if (contact==0) playSound(SoundEvents.SLIME_SQUISH_SMALL,.16f,1.55f);
        contact=7;
        entityData.set(PRESS,true);
    }
    @Override public void tick() {
        super.tick();
        if (level().isClientSide) fixed=support(level(),blockPosition())!=null;
        else {
            if (brood>0) brood--;
            if (contact>0 && --contact==0) entityData.set(PRESS,false);
            if (fixed && tickCount%3==0) {
                var top=getBoundingBox().inflate(.01,.025,.01);
                if (!level().getEntitiesOfClass(LivingEntity.class,top,e->e!=this && e.isAlive()
                        && !e.isSpectator() && Math.abs(e.getY()-getBoundingBox().maxY)<.03).isEmpty()) press();
            }
        }
        previous=compression;
        compression=Math.clamp(compression+(entityData.get(PRESS)?.28f:-.15f),0f,1f);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (fixed && source.getEntity() instanceof Player p && p.getMainHandItem().isEmpty() && !p.isCreative()) {
            press();
            return false;
        }
        return super.hurt(source,amount);
    }
    private boolean bud(ServerLevel w) {
        if (brood>0 || w.getEntitiesOfClass(CliffBubble.class,getBoundingBox().inflate(8),Entity::isAlive).size()>=12) return false;
        for (var dir:new Direction[]{Direction.UP,Direction.DOWN,wall().getClockWise(),wall().getCounterClockWise()}) {
            var p=blockPosition().relative(dir);
            if (support(w,p)!=wall() || !w.getEntitiesOfClass(CliffBubble.class,new AABB(p),Entity::isAlive).isEmpty()) continue;
            var child=TYPE.get().create(w);
            child.attach(p,wall());
            child.brood=24000;
            if (!w.noCollision(child) || !w.addFreshEntity(child)) continue;
            child.setPersistenceRequired();
            setPersistenceRequired();
            brood=24000;
            w.sendParticles(ParticleTypes.BUBBLE,child.getX(),child.getY(),child.getZ(),5,.02,.02,.02,.012);
            return true;
        }
        return false;
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        var held=player.getItemInHand(hand);
        if (!fixed || !isAlive()) return super.mobInteract(player,hand);
        if (held.isEmpty()) {
            if (!level().isClientSide) press();
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (!held.is(Wildlife.get("leaf_meal"))) return super.mobInteract(player,hand);
        if (level() instanceof ServerLevel w) {
            if (!bud(w)) return InteractionResult.PASS;
            if (!player.isCreative()) held.shrink(1);
            Wildlife.award(player,"living_foothold");
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
}
