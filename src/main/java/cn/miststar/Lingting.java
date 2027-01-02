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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/** Ch. 935, 982. The field is a short-lived optical contact with one traveller. */
final class Lingting extends FlyingMob implements Specimen.Animated {
    static final String ID="lingting", DROP=ID+"_signal_plate";
    static final float WIDTH=1.875f, HEIGHT=1.875f, EYE=.96f;
    static final int MIST=0,ANSWER=1,LEAVE=2,EXPOSURE=28,FADE=32;
    static DeferredHolder<EntityType<?>, EntityType<Lingting>> TYPE;
    private static final EntityDataAccessor<Byte> STATE=SynchedEntityData.defineId(Lingting.class,EntityDataSerializers.BYTE);
    private int life=2400,frames;
    private UUID observer;
    private float focus,priorFocus,fade,priorFade;

    static void register() {
        TYPE=Wildlife.animal(ID,Lingting::new,WIDTH,HEIGHT,
                ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,1).add(Attributes.MOVEMENT_SPEED,.07));
        Wildlife.item(DROP,RecordPlate::new);
    }
    Lingting(EntityType<? extends Lingting> type,Level w) {
        super(type,w);
        noPhysics=true;
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(STATE,(byte)MIST);
    }
    static boolean alone(ServerLevelAccessor w,BlockPos p) {
        return w.getEntitiesOfClass(Lingting.class,new AABB(p).inflate(64),Entity::isAlive).isEmpty();
    }
    static boolean habitat(EntityType<Lingting> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource rng) {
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
    @Override public boolean isPushable() { return false; }
    @Override protected void pushEntities() {}
    @Override public boolean isPushedByFluid() { return false; }
    @Override public boolean canBeLeashed() { return false; }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override protected boolean shouldDropLoot() { return !sent() && super.shouldDropLoot(); }
    boolean sent() { return state()==LEAVE; }
    int state() { return entityData.get(STATE); }
    private void state(int value) { entityData.set(STATE,(byte)value); }
    float focus(float f) { return priorFocus+f*(focus-priorFocus); }
    float fade(float f) { return priorFade+f*(fade-priorFade); }
    void preview(int form) {
        if (isAddedToLevel()) return;
        state(form);
        focus=priorFocus=form==ANSWER?1:0;
        fade=priorFade=form==LEAVE?.63f:0;
    }
    @Override public void previewTick(int tick) {
        int form=(tick/72)%3;
        state(form);
        priorFocus=focus;focus=Specimen.approach(focus,form==ANSWER?1:0,.1f);
        priorFade=fade;fade=Specimen.approach(fade,form==LEAVE?.63f:0,.08f);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("MistLeft",life);
        tag.putBoolean("MistRecorded",sent());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        state(tag.getBoolean("MistRecorded")?LEAVE:MIST);
        observer=null;
        frames=0;
        int max=sent()?FADE:2400;
        life=tag.contains("MistLeft")?Math.clamp(tag.getInt("MistLeft"),1,max):max;
    }
    private static Component note(String part,Object... args) {
        return Component.translatable("message.miststar.lingting."+part,args);
    }
    private boolean inRange(ServerPlayer p) {
        double d=p.getEyePosition().distanceToSqr(getBoundingBox().getCenter());
        return d>=4 && d<=144 && p.level()==level() && p.isAlive() && !p.isSpectator()
                && p.isHolding(Miststar.PDA.get()) && Survey.observed(p)==this;
    }
    Component observe(ServerPlayer p) {
        if (sent() || !isAlive() || life<=FADE+EXPOSURE) return note("fade");
        if (!inRange(p)) return note("range");
        if (observer!=null && !observer.equals(p.getUUID())) return note("busy");
        if (p.getInventory().getFreeSlot()<0) return note("full");
        if (observer==null) {
            observer=p.getUUID();
            state(ANSWER);
            setYRot((float)Math.toDegrees(Math.atan2(getX()-p.getX(),p.getZ()-getZ())));
        }
        return note("watch");
    }
    private void resetContact() {
        state(MIST);
        observer=null;
        frames=0;
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi() || !(level() instanceof ServerLevel w)) return;
        setDeltaMovement(Vec3.ZERO);
        if (state()==ANSWER) return;
        // The image moves in a bounded lobe. Its apparent speed is not the speed of neutrinos.
        double t=tickCount*.059,u=t-.059;
        var step=new Vec3(.39*(Math.sin(t)-Math.sin(u)),.12*(Math.cos(u)-Math.cos(t)),.22*(Math.sin(2*t)-Math.sin(2*u)));
        if (ShimmerMoteColony.air(w,getBoundingBox().expandTowards(step),this)) move(MoverType.SELF,step);
    }
    @Override public void tick() {
        super.tick();
        if (!isAlive()) return;
        priorFocus=focus;
        priorFade=fade;
        focus=Math.clamp(focus+(state()==ANSWER?.057f:-.055f),0f,1f);
        if (sent()) fade=Math.min(1,fade+1f/FADE);
        if (!(level() instanceof ServerLevel w)) return;
        if (--life<=0) { discard(); return; }
        if (life<=FADE && !sent()) { observer=null; state(LEAVE); }
        // Second copies from direct summon, chunk re-entry or dispensers lose to the earlier field.
        if ((tickCount<=1 || tickCount%20==0) && !w.getEntitiesOfClass(Lingting.class,
                getBoundingBox().inflate(64),e->e.isAlive() && e.getId()<getId()).isEmpty()) { discard(); return; }
        if (observer==null) return;
        var player=w.getPlayerByUUID(observer);
        if (!(player instanceof ServerPlayer p) || !inRange(p)) {
            resetContact();
            return;
        }
        if (++frames<EXPOSURE) return;
        var record=new ItemStack(Wildlife.get(DROP));
        var tag=new CompoundTag();
        tag.putBoolean("MistExposure",true);
        record.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
        var inventory=p.getInventory();
        if (inventory.getFreeSlot()<0 || !inventory.add(record)) {
            p.displayClientMessage(note("full"),true);
            resetContact();
            return;
        }
        state(LEAVE);
        observer=null;
        life=FADE;
        Survey.inventory(p);
        p.displayClientMessage(note("record"),true);
    }
    static final int DEPTH=24,READ=60;
    // Four-block bins only. No block identity or position is disclosed.
    static int cavity(ServerLevel w,BlockPos from) {
        boolean crossed=false;
        int gap=0;
        if (!w.hasChunkAt(from) || !w.getWorldBorder().isWithinBounds(from)) return -1;
        for (int d=1;d<=DEPTH;d++) {
            var p=from.below(d);
            if (w.isOutsideBuildHeight(p)) return -1;
            var block=w.getBlockState(p);
            if (!block.getCollisionShape(w,p).isEmpty()) {
                crossed=true;
                gap=0;
            } else if (crossed && block.isAir()) {
                if (++gap>=2) return (d-2)/4;
            } else gap=0;
        }
        return -1;
    }
    private static final class RecordPlate extends Item {
        RecordPlate() { super(new Item.Properties().stacksTo(1)); }
        @Override public int getUseDuration(ItemStack s,LivingEntity e) { return READ; }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player p,InteractionHand hand) {
            var s=p.getItemInHand(hand);
            if (p.isSpectator()) return InteractionResultHolder.pass(s);
            p.startUsingItem(hand);
            return InteractionResultHolder.consume(s);
        }
        @Override public void onUseTick(Level level,LivingEntity user,ItemStack s,int remaining) {
            if (!(level instanceof ServerLevel w) || !(user instanceof ServerPlayer p) || p.isSpectator()
                    || !p.isUsingItem() || p.getItemInHand(p.getUsedItemHand())!=s) return;
            if (remaining==READ) p.displayClientMessage(note("integrate"),true);
            if (remaining!=1) return;
            int bin=cavity(w,p.blockPosition());
            p.displayClientMessage(bin<0?note("none"):note("depth",bin*4+1,bin*4+4),true);
            if (bin>=0 && s.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getBoolean("MistExposure"))
                Wildlife.award(p,"faint_returns");
        }
    }
}
