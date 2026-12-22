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
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/** Ch. 1007. The bounds describe an optical field. There is no physical specimen. */
final class DriftLens extends FlyingMob {
    static final String ID="driftform_soft_ripple_specimen", DROP="driftform_soft_ripple_specimen_folio";
    static final float WIDTH=1.875f, HEIGHT=1.875f, EYE=.9375f;
    static final int ZOOM=42,WINDOW=220,LIFE=2400;
    static DeferredHolder<EntityType<?>, EntityType<DriftLens>> TYPE;
    private static final EntityDataAccessor<Long> ORIGIN=SynchedEntityData.defineId(DriftLens.class,EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> LOCK=SynchedEntityData.defineId(DriftLens.class,EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Boolean> COPIED=SynchedEntityData.defineId(DriftLens.class,EntityDataSerializers.BOOLEAN);
    private int session=-1,view=-1;
    private UUID observer;

    static void register() {
        TYPE=Wildlife.animal(ID,DriftLens::new,WIDTH,HEIGHT,
                ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,1).add(Attributes.MOVEMENT_SPEED,.07));
        Wildlife.item(DROP,Folio::new);
    }
    DriftLens(EntityType<? extends DriftLens> type,Level w) {
        super(type,w);
        noPhysics=true;
        setNoGravity(true);
        setSilent(true);
        entityData.set(ORIGIN,w.getGameTime());
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(ORIGIN,0L);
        b.define(LOCK,-1L);
        b.define(COPIED,false);
    }
    static boolean alone(ServerLevelAccessor w,BlockPos p) {
        return w.getEntitiesOfClass(DriftLens.class,new AABB(p).inflate(64),Entity::isAlive).isEmpty();
    }
    static boolean habitat(EntityType<DriftLens> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource rng) {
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
    @Override protected boolean shouldDropLoot() { return !copied() && super.shouldDropLoot(); }
    @Override public boolean canBeAffected(net.minecraft.world.effect.MobEffectInstance effect) { return false; }
    @Override public void travel(Vec3 input) { setDeltaMovement(Vec3.ZERO); }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putLong("LensStart",entityData.get(ORIGIN));
        tag.putBoolean("LensCopied",copied());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("LensStart")) entityData.set(ORIGIN,tag.getLong("LensStart"));
        entityData.set(COPIED,tag.getBoolean("LensCopied"));
        clear();
    }
    boolean copied() {return entityData.get(COPIED);}
    long elapsed() {return view>=0?tickCount:level().getGameTime()-entityData.get(ORIGIN);}
    void preview(int form) {if(!isAddedToLevel())view=Math.clamp(form,0,2);}
    double frame(float partial) {
        if(view>=0)return switch(view) {case 0->-1;case 1->21;default->ZOOM;};
        if(copied())return ZOOM;
        long start=entityData.get(LOCK);
        return start<0?-1:Math.max(0,level().getGameTime()-start)+partial;
    }
    private static Component note(String suffix,Object... args) {
        return Component.translatable("message.miststar.drift_lens."+suffix,args);
    }
    private boolean local(ServerPlayer p) {
        return p.level()==level() && p.isAlive() && !p.isRemoved() && !p.isSpectator() && !isInvisibleTo(p)
                && p.getEyePosition().distanceToSqr(getBoundingBox().getCenter())<=100;
    }
    private void clear() {
        observer=null;
        session=-1;
        entityData.set(LOCK,-1L);
    }
    @Override public void tick() {
        super.tick();
        if(!isAlive() || !(level() instanceof ServerLevel w))return;
        if(elapsed()<0 || elapsed()>=LIFE || !ShimmerMoteColony.air(w,getBoundingBox(),this)) {discard();return;}
        if((tickCount<=1 || tickCount%20==0) && !w.getEntitiesOfClass(DriftLens.class,getBoundingBox().inflate(64),
                e->e.isAlive() && e.getId()<getId()).isEmpty()) {discard();return;}
        if(observer==null)return;
        if(!(w.getEntity(observer) instanceof ServerPlayer p) || p.getId()!=session || !local(p)) {clear();return;}
        if(frame(0)>=WINDOW) {clear();p.displayClientMessage(note("timeout"),true);return;}
        if(frame(0)==ZOOM || frame(0)==ZOOM+90)p.displayClientMessage(note("ready"),true);
    }
    Component observe(ServerPlayer p) {
        if(!isAlive() || isRemoved() || copied() || elapsed()>=LIFE)return note("done");
        if(!local(p) || p.getEyePosition().distanceToSqr(getBoundingBox().getCenter())<4 ||
                !p.isHolding(Miststar.PDA.get()) || Survey.observed(p)!=this)return note("range");
        if(observer!=null && frame(0)>=WINDOW)clear();
        if(observer!=null && (!observer.equals(p.getUUID()) || p.getId()!=session))return note("busy");
        if(p.getInventory().getFreeSlot()<0)return note("full");
        if(observer==null) {
            if(elapsed()+ZOOM+20>=LIFE)return note("closing");
            session=p.getId();
            observer=p.getUUID();
            entityData.set(LOCK,level().getGameTime());
            return note("start");
        }
        if(frame(0)<ZOOM)return note("wait");
        if(!p.getInventory().add(new ItemStack(Wildlife.get(DROP))))return note("full");
        entityData.set(COPIED,true);
        clear();
        Survey.inventory(p);
        Wildlife.award(p,"ripples_under_glass");
        return note("record");
    }

    // The scale bar doubles as a caliper for the outer collision bounds of one block.
    static final class Folio extends Item {
        Folio() {super(new Item.Properties().stacksTo(1));}
        static int[] read(Level level,BlockPos pos) {
            var shape=level.getBlockState(pos).getCollisionShape(level,pos);
            if(shape.isEmpty())return new int[0];
            var b=shape.bounds();
            return new int[]{(int)Math.ceil(16*b.getXsize()),(int)Math.ceil(16*b.getYsize()),(int)Math.ceil(16*b.getZsize())};
        }
        @Override public InteractionResult useOn(UseOnContext ctx) {
            var p=ctx.getPlayer();
            var w=ctx.getLevel();
            var pos=ctx.getClickedPos();
            if(p==null || p.isSpectator() || !p.isAlive() || !w.mayInteract(p,pos)
                    || !w.hasChunksAt(pos.offset(-1,0,-1),pos.offset(1,0,1)))return InteractionResult.FAIL;
            if(!p.isShiftKeyDown())return InteractionResult.PASS;
            if(!w.isClientSide) {
                int[] size=read(w,pos);
                p.displayClientMessage(size.length==0?note("empty"):note("size",size[0],size[1],size[2]),true);
            }
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
    }
}
