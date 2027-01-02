package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;
import static cn.miststar.HoverSeedShape.*;

final class HoverSeed extends PathfinderMob {
    static final String ID="hover_seed",DROP="hover_seed_magnetic_base",GRAIN="hover_seed_mature",LUCKY="hover_seed_lucky";
    static final float WIDTH=.8125f,HEIGHT=.9375f;
    static DeferredHolder<EntityType<?>, EntityType<HoverSeed>> TYPE;
    private static final EntityDataAccessor<Integer> STAGE=SynchedEntityData.defineId(HoverSeed.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> AIRBORNE=SynchedEntityData.defineId(HoverSeed.class,EntityDataSerializers.BOOLEAN);
    private int form=-1;
    private boolean tall;
    static void register() {
        TYPE=Wildlife.animal(ID,HoverSeed::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,5).add(Attributes.KNOCKBACK_RESISTANCE,1));
        for (var id:java.util.List.of(DROP,GRAIN,LUCKY)) Wildlife.item(id,()->new Item(new Item.Properties()));
    }
    HoverSeed(EntityType<? extends HoverSeed> type,Level w) {
        super(type,w);
        setNoGravity(true);
        setPersistenceRequired();
        refreshDimensions();
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(STAGE,0);
        b.define(AIRBORNE,false);
    }
    int stage() { return entityData.get(STAGE); }
    boolean airborne() { return entityData.get(AIRBORNE); }
    int form() { return form; }
    void preview(int mode) {
        if (isAddedToLevel()) return;
        form=mode;
        entityData.set(STAGE,mode==1?0:FIRST-1);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key==STAGE && tall!=(stage()>=LIFT)) {
            tall=stage()>=LIFT;
            refreshDimensions();
        }
    }
    @Override protected EntityDimensions getDefaultDimensions(Pose pose) {
        return tall?super.getDefaultDimensions(pose):EntityDimensions.scalable(WIDTH,.1875f).withEyeHeight(.09375f);
    }
    @Override public AABB getBoundingBoxForCulling() {
        return airborne()?getBoundingBox().inflate(4*getScale()):getBoundingBox();
    }
    @Override public void addAdditionalSaveData(CompoundTag n) {
        super.addAdditionalSaveData(n);
        n.putInt("HoverAge",stage());
        n.putBoolean("InGlide",airborne());
    }
    @Override public void readAdditionalSaveData(CompoundTag n) {
        super.readAdditionalSaveData(n);
        entityData.set(STAGE,Math.clamp(n.getInt("HoverAge"),0,STOP));
        entityData.set(AIRBORNE,n.getBoolean("InGlide") && stage()>=FIRST && stage()<STOP);
    }
    @Override public boolean isPushable() { return false; }
    @Override public void push(Entity e) {}
    @Override protected void pushEntities() {}
    @Override public boolean isPushedByFluid() { return false; }
    @Override public boolean isPushedByFluid(net.neoforged.neoforge.fluids.FluidType f) { return false; }
    @Override public boolean canBeLeashed() { return false; }
    @Override protected boolean canRide(Entity e) { return false; }
    @Override public void move(MoverType type,Vec3 vec) { setDeltaMovement(Vec3.ZERO); }
    @Override public void travel(Vec3 input) { setDeltaMovement(Vec3.ZERO); }
    private static boolean supported(LevelReader level,BlockPos p) {
        return !level.isOutsideBuildHeight(p) && level.hasChunkAt(p)
                && level.getBlockState(p.below()).isFaceSturdy(level,p.below(),Direction.UP);
    }
    static boolean habitat(EntityType<HoverSeed> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION || !supported(w,p)) return false;
        var full=type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        return w.noCollision(full) && !w.containsAnyLiquid(full) && w.getEntitiesOfClass(HoverSeed.class,full,Entity::isAlive).isEmpty();
    }
    @Override public boolean checkSpawnRules(LevelAccessor level,MobSpawnType reason) {
        return level instanceof ServerLevelAccessor w && habitat(TYPE.get(),w,reason,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {
        return supported(w,blockPosition()) && Math.abs(getY()-getBlockY())<.01 && super.checkSpawnObstruction(w);
    }
    Vec3 grain(int age) {
        int slot=shot(age);
        double t=elapsed(age),d=reach(t);
        return position().add(new Vec3(dx(slot)*d,height(t),dz(slot)*d).scale(getScale()));
    }
    private void land(ServerLevel w,Vec3 p) {
        entityData.set(AIRBORNE,false);
        var grain=new ItemEntity(w,p.x,p.y,p.z,new ItemStack(Wildlife.get(GRAIN)));
        grain.setDeltaMovement(Vec3.ZERO);
        w.addFreshEntity(grain);
    }
    // Test the swept arc before awarding a midair catch
    private void glide(ServerLevel w,int age) {
        var from=grain(age-1);
        var to=grain(age);
        if (!w.hasChunkAt(BlockPos.containing(to))) {
            land(w,from);
            return;
        }
        var hit=w.clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,this));
        if (hit.getType()!=HitResult.Type.MISS || elapsed(age)>=36) {
            land(w,from);
            return;
        }
        for(var p:w.getEntitiesOfClass(ServerPlayer.class,new AABB(from,to).inflate(.32))) {
            if (!p.isAlive() || p.isSpectator() || !p.isShiftKeyDown() || !p.getMainHandItem().isEmpty()) continue;
            if (w.clip(new ClipContext(to,p.getEyePosition(),ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,this))
                    .getType()!=HitResult.Type.MISS) continue;
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(Wildlife.get(LUCKY)));
            entityData.set(AIRBORNE,false);
            Survey.inventory(p);
            Wildlife.award(p,"caught_in_flight");
            playSound(SoundEvents.ITEM_PICKUP,.5f,1.27f);
            break;
        }
    }
    @Override public void tick() {
        super.tick();
        if (level() instanceof ServerLevel w && isAlive()) grow(w);
    }
    void grow(ServerLevel w) {
        if (!supported(w,blockPosition()) || Math.abs(getY()-getBlockY())>.01) {
            entityData.set(AIRBORNE,false);
            hurt(damageSources().genericKill(),Float.MAX_VALUE);
            return;
        }
        int age=stage()+1;
        if (age>STOP || isInWater()) return;
        if (age==LIFT) {
            var full=getBoundingBox().expandTowards(0,(HEIGHT-.1875)*getScale(),0);
            if (!w.noCollision(this,full) || w.containsAnyLiquid(full)) return;
            playSound(SoundEvents.CROSSBOW_LOADING_END.value(),.43f,1.72f);
        }
        entityData.set(STAGE,age);
        if (age>=FIRST && elapsed(age)==0) {
            entityData.set(AIRBORNE,true);
            playSound(SoundEvents.FIREWORK_ROCKET_BLAST,.29f,1.85f);
        } else if (airborne()) glide(w,age);
    }
}
