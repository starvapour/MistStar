package cn.miststar;

import cn.miststar.weather.WeatherKind;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

/** A temporary, non-collectible part of the parent. No crop, egg or loot source. */
final class Wingseed extends Entity {
    static final String ID="hollow_gourd_wingseed", MODEL="hollow_gourd_landed_wingseed";
    private static final EntityDataAccessor<Boolean> LANDED=SynchedEntityData.defineId(Wingseed.class,EntityDataSerializers.BOOLEAN);
    static DeferredHolder<EntityType<?>, EntityType<Wingseed>> TYPE;
    private int rest;
    private double speed;
    private Vec3 heading=Vec3.ZERO;
    private boolean stalled;
    static void register() {
        TYPE=Miststar.ENTITIES.register(ID,()->EntityType.Builder.<Wingseed>of(Wingseed::new,MobCategory.MISC)
                .sized(.93f,.16f).noSummon().noSave().clientTrackingRange(5).updateInterval(1).build("miststar:"+ID));
    }
    Wingseed(EntityType<? extends Wingseed> type,Level w) { super(type,w); }
    @Override public boolean isPickable() { return isAlive(); }
    @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource source,float damage) {
        if (damage<=0 || !isAlive() || isInvulnerableTo(source)) return false;
        if (!level().isClientSide) discard();
        return true;
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) { b.define(LANDED,false); }
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override public boolean isIgnoringBlockTriggers() { return true; }
    @Override public boolean canChangeDimensions(Level from,Level to) { return false; }
    @Override protected MovementEmission getMovementEmission() { return MovementEmission.NONE; }
    @Override public float getPickRadius() { return .04f; }
    boolean landed() { return entityData.get(LANDED); }

    static boolean flurry(ServerLevel w,BlockPos crown) {
        return LocalWeather.outdoors(w,crown) && (LocalWeather.precipitation(w,crown)==Biome.Precipitation.SNOW
                || LocalWeather.at(w,crown).get(WeatherKind.BLIZZARD)>.35f);
    }
    static Vec3 launch(Understory plant) {
        // Top centre of the existing 7,-41,-1 folded seed on the crown at -26.
        return plant.position().add(new Vec3(7./16,4.25,-1./16).yRot((float)Math.toRadians(180-plant.getYRot())));
    }
    static boolean loaded(ServerLevel w,AABB box) {
        return w.hasChunksAt(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ))
                && w.getWorldBorder().isWithinBounds(box) && box.maxY<=w.getMaxBuildHeight() && box.minY>=w.getMinBuildHeight();
    }
    static boolean clear(ServerLevel w,Vec3 at) {
        var box=TYPE.get().getDimensions().makeBoundingBox(at);
        return loaded(w,box) && LocalWeather.outdoors(w,BlockPos.containing(at))
                && !w.containsAnyLiquid(box) && !w.getBlockCollisions(null,box).iterator().hasNext();
    }
    static boolean release(Understory plant,boolean strong) {
        if (!plant.gourd() || !(plant.level() instanceof ServerLevel w) || !plant.isAlive()) return false;
        Vec3 from=launch(plant);
        if (!clear(w,from) || w.getEntitiesOfClass(Wingseed.class,plant.getBoundingBox().inflate(16),Entity::isAlive).size()>=4)
            return false;
        var seed=TYPE.get().create(w);
        if (seed==null) return false;
        // Share a regional course, sampling the wind only at launch. No flapping or propulsion.
        double angle=(w.getGameTime()%144000)*Math.PI/72000;
        double wind=angle*31+Math.sin(angle*53)*.7;
        seed.heading=new Vec3(Math.cos(wind),0,Math.sin(wind));
        seed.speed=strong?.164:.100;
        seed.moveTo(from.x,from.y,from.z,(float)Math.toDegrees(Math.atan2(-seed.heading.x,seed.heading.z)),0);
        return w.addFreshEntity(seed);
    }
    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel w)) return;
        if (tickCount>340 || !loaded(w,getBoundingBox()) || w.containsAnyLiquid(getBoundingBox())) { discard();return; }
        if (landed()) {
            if (++rest>200 || w.noCollision(this,getBoundingBox().move(0,-.015,0))
                    || !w.noCollision(this,getBoundingBox())) discard();
            return;
        }
        if (tickCount>115 || stalled) speed*=.83;
        Vec3 step=heading.scale(speed).add(0,stalled || tickCount>115?-.133:-.047,0);
        if (!loaded(w,getBoundingBox().expandTowards(step))) { discard();return; }
        move(MoverType.SELF,step);
        if (horizontalCollision) stalled=true;
        if (verticalCollisionBelow) {
            entityData.set(LANDED,true);
            setDeltaMovement(Vec3.ZERO);
        }
    }
}
