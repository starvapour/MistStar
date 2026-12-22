package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/** Ch. 333 and 566. The moving figure is a fragment of a recording, never a living survivor. */
final class TianyuanRecord extends FlyingMob {
    static final String ID="ancient_tianyuan_crystal_folk", DROP="ancient_tianyuan_folk_codex";
    static final float WIDTH=1.875f, HEIGHT=1.875f, EYE=1.25f;
    static final int OPEN=0,FOLDED=1,LOAD=2,PERIOD=240,LIFE=2400;
    static DeferredHolder<EntityType<?>, EntityType<TianyuanRecord>> TYPE;
    private static final EntityDataAccessor<Long> ORIGIN=SynchedEntityData.defineId(TianyuanRecord.class,EntityDataSerializers.LONG);
    private int first=-1,view=-1;
    private long deadline;
    private UUID observer;
    private boolean copied;

    static void register() {
        TYPE=Wildlife.animal(ID,TianyuanRecord::new,WIDTH,HEIGHT,
                ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,1).add(Attributes.MOVEMENT_SPEED,.07));
        Wildlife.item(DROP,Codex::new);
    }
    TianyuanRecord(EntityType<? extends TianyuanRecord> type,Level w) {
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
        return w.getEntitiesOfClass(TianyuanRecord.class,new AABB(p).inflate(64),Entity::isAlive).isEmpty();
    }
    static boolean habitat(EntityType<TianyuanRecord> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource rng) {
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
        tag.putLong("TianyuanStart",entityData.get(ORIGIN));
        tag.putBoolean("TianyuanCopied",copied);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("TianyuanStart")) entityData.set(ORIGIN,tag.getLong("TianyuanStart"));
        copied=tag.getBoolean("TianyuanCopied");
        observer=null;
        first=-1;
    }
    boolean copied() { return copied; }
    long elapsed() { return level().getGameTime()-entityData.get(ORIGIN); }
    void preview(int form) { if (!isAddedToLevel()) view=form; }
    float phase(float partial) {
        if (view>=0) {
            float drift=(float)Math.sin(((level().getGameTime()%120)+partial)*Math.PI/60);
            return view==FOLDED?116+22*drift:view==LOAD?200+6*drift:34+25*drift;
        }
        return (int)Math.floorMod(elapsed(),(long)PERIOD)+partial;
    }
    int state() {
        float t=phase(0);
        if (t<=66) return OPEN;
        if (t>=86 && t<=150) return FOLDED;
        return t>=188 && t<=218 ? LOAD : -1;
    }
    private static Component note(String suffix,Object... args) {
        return Component.translatable("message.miststar.tianyuan_record."+suffix,args);
    }
    private boolean inRange(ServerPlayer p) {
        double dist=p.getEyePosition().distanceToSqr(getBoundingBox().getCenter());
        return p.level()==level() && p.isAlive() && !p.isSpectator() && dist>=4 && dist<=144;
    }
    private void release() { observer=null; first=-1; }
    @Override public void tick() {
        super.tick();
        if (!isAlive() || !(level() instanceof ServerLevel w)) return;
        if (elapsed()<0 || elapsed()>=LIFE || !ShimmerMoteColony.air(w,getBoundingBox(),this)) { discard(); return; }
        if ((tickCount<=1 || tickCount%20==0) && !w.getEntitiesOfClass(TianyuanRecord.class,
                getBoundingBox().inflate(64),e->e.isAlive() && e.getId()<getId()).isEmpty()) { discard(); return; }
        if (observer!=null && (w.getGameTime()>=deadline || !(w.getPlayerByUUID(observer) instanceof ServerPlayer p)
                || !inRange(p))) release();
    }
    Component observe(ServerPlayer p) {
        if (!isAlive() || copied || elapsed()>=LIFE) return note("done");
        if (!inRange(p) || !p.isHolding(Miststar.PDA.get()) || Survey.observed(p)!=this) return note("range");
        if (observer!=null && !observer.equals(p.getUUID())) return note("busy");
        int current=state();
        if (current!=OPEN && current!=FOLDED) return note("moving");
        if (p.getInventory().getFreeSlot()<0) return note("full");
        if (first<0) {
            first=current;
            observer=p.getUUID();
            deadline=level().getGameTime()+320;
        }
        if (first==current) return note(current==OPEN?"fold":"open");
        var record=new ItemStack(Wildlife.get(DROP));
        var tag=new CompoundTag();
        tag.putBoolean("PairedFrames",true);
        record.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
        if (!p.getInventory().add(record)) return note("full");
        copied=true;
        release();
        Survey.inventory(p);
        return note("record");
    }

    // Two readings of emitted power, no reference to the first position or inventory of a target block.
    static final class Codex extends Item {
        Codex() { super(new Item.Properties().stacksTo(1)); }
        static int power(Level w,BlockPos p) {
            var state=w.getBlockState(p);
            int max=0;
            for (var face:Direction.values()) max=Math.max(max,state.getSignal(w,p,face));
            return Math.min(15,max);
        }
        @Override public InteractionResult useOn(net.minecraft.world.item.context.UseOnContext ctx) {
            var w=ctx.getLevel();
            var p=ctx.getPlayer();
            var pos=ctx.getClickedPos();
            if (p==null || p.isSpectator() || !w.mayInteract(p,pos) || !w.hasChunksAt(pos.offset(-2,0,-2),pos.offset(2,0,2))
                    || !p.canInteractWithBlock(pos,0)) return InteractionResult.FAIL;
            if (w instanceof ServerLevel) {
                var stack=ctx.getItemInHand();
                var data=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
                int current=power(w,pos);
                if (!data.contains("TianyuanPower")) {
                    data.putInt("TianyuanPower",current);
                    p.displayClientMessage(note("first",current),true);
                } else {
                    int first=Math.clamp(data.getInt("TianyuanPower"),0,15);
                    data.remove("TianyuanPower");
                    p.displayClientMessage(note("pair",first,current,Math.abs(first-current)),true);
                    if (first!=current && data.getBoolean("PairedFrames")) Wildlife.award(p,"two_fields");
                }
                stack.set(DataComponents.CUSTOM_DATA,CustomData.of(data));
            }
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
    }
}
