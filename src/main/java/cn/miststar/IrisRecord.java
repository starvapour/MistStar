package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/** 第 1021–22、1033、1036 章。以弹性轮廓辨认旧时记录 */
final class IrisRecord extends FlyingMob {
    static final String ID="iridescent_star_folk", DROP="iridescent_star_folk_gauge";
    static final float WIDTH=1.625f, HEIGHT=1.875f, EYE=1.46f;
    static final int TALL=0,STEP=1,REST=2,PERIOD=192,LIFE=2400;
    static DeferredHolder<EntityType<?>, EntityType<IrisRecord>> TYPE;
    private static final EntityDataAccessor<Long> ORIGIN=SynchedEntityData.defineId(IrisRecord.class,EntityDataSerializers.LONG);
    private int first=-1,view=-1;
    private long deadline;
    private Vec3 bearing;
    private UUID observer;
    private boolean copied;

    static void register() {
        TYPE=Wildlife.animal(ID,IrisRecord::new,WIDTH,HEIGHT,
                ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,1).add(Attributes.MOVEMENT_SPEED,.07));
        Wildlife.item(DROP,Gauge::new);
    }
    IrisRecord(EntityType<? extends IrisRecord> type,Level w) {
        super(type,w);
        noPhysics=true;
        setNoGravity(true);
        setSilent(true);
        entityData.set(ORIGIN,w.getGameTime());
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(ORIGIN,0L);
    }
    static boolean alone(ServerLevelAccessor w,BlockPos p) {
        return w.getEntitiesOfClass(IrisRecord.class,new AABB(p).inflate(64),Entity::isAlive).isEmpty();
    }
    static boolean habitat(EntityType<IrisRecord> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource rng) {
        var box=type.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(p));
        return CanopyFanbackGiant.allowed(why) && ShimmerMoteColony.air(w,box,null) && alone(w,p);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,why,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {
        return ShimmerMoteColony.air(w,getBoundingBox(),this);
    }
    @Override protected MovementEmission getMovementEmission() { return MovementEmission.NONE; }
    @Override public boolean isIgnoringBlockTriggers() { return true; }
    @Override public boolean dampensVibrations() { return true; }
    @Override protected boolean canRide(Entity e) { return false; }
    @Override protected boolean canAddPassenger(Entity e) { return false; }
    @Override public boolean isPushable() { return false; }
    @Override protected void pushEntities() {}
    @Override public boolean isPushedByFluid() { return false; }
    @Override public boolean canBeLeashed() { return false; }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override protected boolean shouldDropLoot() { return !copied && super.shouldDropLoot(); }
    @Override public boolean canBeAffected(net.minecraft.world.effect.MobEffectInstance effect) { return false; }
    @Override public void travel(Vec3 input) { setDeltaMovement(Vec3.ZERO); }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putLong("IrisStart",entityData.get(ORIGIN));
        tag.putBoolean("IrisCopied",copied);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("IrisStart")) entityData.set(ORIGIN,tag.getLong("IrisStart"));
        copied=tag.getBoolean("IrisCopied");
        observer=null;
        first=-1;
        bearing=null;
    }
    boolean copied() { return copied; }
    long elapsed() { return level().getGameTime()-entityData.get(ORIGIN); }
    void preview(int form) { if (!isAddedToLevel()) view=form; }
    int frame(float partial) {
        if (view>=0) return switch(view){case STEP->41;case REST->66;default->9;};
        return Math.floorMod(elapsed(),PERIOD)/2;
    }
    int state() {
        int i=frame(0);
        if (i<=21 || i>=93) return TALL;
        if (i>=56 && i<=78) return REST;
        return STEP;
    }
    private static Component note(String suffix,Object... args) {
        return Component.translatable("message.miststar.iris_record."+suffix,args);
    }
    private Vec3 direction(Player p) {
        return p.position().subtract(position()).multiply(1,0,1).normalize();
    }
    private boolean inRange(ServerPlayer p) {
        double dist=p.getEyePosition().distanceToSqr(getBoundingBox().getCenter());
        return p.level()==level() && p.isAlive() && !p.isSpectator() && dist<=144
                && p.position().subtract(position()).horizontalDistanceSqr()>=4;
    }
    private void release() { observer=null;first=-1;bearing=null; }
    @Override public void tick() {
        super.tick();
        if (!isAlive() || !(level() instanceof ServerLevel w)) return;
        if (elapsed()<0 || elapsed()>=LIFE || !ShimmerMoteColony.air(w,getBoundingBox(),this)) { discard();return; }
        if ((tickCount<=1 || tickCount%20==0) && !w.getEntitiesOfClass(IrisRecord.class,
                getBoundingBox().inflate(64),e->e.isAlive() && e.getId()<getId()).isEmpty()) { discard();return; }
        if (observer!=null && (w.getGameTime()>=deadline || !(w.getPlayerByUUID(observer) instanceof ServerPlayer p)
                || !inRange(p))) release();
    }
    Component observe(ServerPlayer p) {
        if (!isAlive() || copied || elapsed()>=LIFE) return note("done");
        if (!inRange(p) || !p.isHolding(Miststar.PDA.get()) || Survey.observed(p)!=this) return note("range");
        if (observer!=null && !observer.equals(p.getUUID())) return note("busy");
        int current=state();
        if (current==STEP) return note("moving");
        if (p.getInventory().getFreeSlot()<0) return note("full");
        if (first<0) {
            first=current;
            observer=p.getUUID();
            bearing=direction(p);
            deadline=level().getGameTime()+400;
        }
        if (first==current) return note(current==TALL?"rest":"stand");
        if (bearing.dot(direction(p))>.5) return note("angle");
        if (!p.getInventory().add(new ItemStack(Wildlife.get(DROP)))) return note("full");
        copied=true;
        release();
        Survey.inventory(p);
        Wildlife.award(p,"an_elastic_outline");
        return note("record");
    }

    // 八格视线内直接命中的模组生物，读当前碰撞箱，不保存名称、位置、标识或观测结果
    static final class Gauge extends Item {
        Gauge() { super(new Item.Properties().stacksTo(1)); }
        static boolean eligible(Entity e) {
            if (!(e instanceof Mob m) || m instanceof IrisRecord || m instanceof TianyuanRecord
                    || m instanceof DriftLens || m instanceof WakeRecord || m instanceof Lingting
                    || m instanceof MeltLink || m instanceof CrystalSoul
                    || m instanceof StarGatherer || m instanceof RefugeLink || m instanceof HorizonFolk
                    || m instanceof CloudFolk || m instanceof ImitationVessel || m instanceof OceanStarFolk
                    || m instanceof RingworldOrb || m.isInvisible() || !m.isPickable() || !m.isAlive()) return false;
            var id=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(m.getType());
            var type=id.getNamespace().equals("miststar")?Wildlife.SPECIES.get(id.getPath()):null;
            return type!=null && type.get()==m.getType();
        }
        static AABB bounds(Player p) {
            Vec3 a=p.getEyePosition(),end=a.add(p.getLookAngle().scale(8));
            if (!CanopyFanbackGiant.loaded(p.level(),new AABB(a,end))) return null;
            var block=p.level().clip(new ClipContext(a,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p));
            var stop=block.getLocation();
            var hit=net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(p,a,stop,
                    new AABB(a,stop).inflate(1),e->!e.isSpectator() && e.isPickable(),a.distanceToSqr(stop));
            if (hit==null || !eligible(hit.getEntity())) return null;
            AABB box=hit.getEntity().getBoundingBox();
            return box.contains(a) || box.clip(a,stop).isPresent()?box:null;
        }
        @Override public InteractionResult interactLivingEntity(ItemStack stack,Player p,LivingEntity target,InteractionHand hand) {
            if (!eligible(target)) return InteractionResult.PASS;
            return use(p.level(),p,hand).getResult();
        }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player p,InteractionHand hand) {
            if (w instanceof ServerLevel && !p.isSpectator() && !p.getCooldowns().isOnCooldown(this)) {
                var box=bounds(p);
                if (box==null) p.displayClientMessage(note("aim"),true);
                else p.displayClientMessage(note("size",format(box.getXsize()),format(box.getYsize())),true);
                p.getCooldowns().addCooldown(this,8);
            }
            return InteractionResultHolder.sidedSuccess(p.getItemInHand(hand),w.isClientSide);
        }
        private static String format(double size) { return String.format(java.util.Locale.ROOT,"%.3f",size); }
    }
}
