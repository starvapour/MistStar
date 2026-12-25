package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;

/** A short-lived aperture, never the resident leaving the city. The dial condenses at the near lip. */
final class RefugeLink extends FlyingMob implements Specimen.Animated {
    static final String ID="crowned_refuge_folk",DROP="refuge_moon_dial";
    static final float WIDTH=1.8125f,HEIGHT=1.9375f;
    static final int LIFETIME=3600,FAREWELL=80;
    static DeferredHolder<EntityType<?>, EntityType<RefugeLink>> TYPE;
    private static final EntityDataAccessor<Integer> VIEW=SynchedEntityData.defineId(RefugeLink.class,EntityDataSerializers.INT);
    // No persistent claim, dimensions, items, or input changes. Only the viewer swaps to the archive.
    private static final EntityDataAccessor<java.util.Optional<java.util.UUID>> READER=
            SynchedEntityData.defineId(RefugeLink.class,EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Integer> ARCHIVE=SynchedEntityData.defineId(RefugeLink.class,EntityDataSerializers.INT);
    private final RefugeForest forest=new RefugeForest();
    int archive(Player viewer) {
        return viewer!=null && entityData.get(READER).filter(viewer.getUUID()::equals).isPresent()
                ?entityData.get(ARCHIVE):RefugeForest.OFF;
    }
    private void closeArchive() {
        entityData.set(READER,java.util.Optional.empty());
        entityData.set(ARCHIVE,RefugeForest.OFF);
    }
    private void tickArchive() {
        int state=entityData.get(ARCHIVE);
        if (state==RefugeForest.OFF) return;
        var p=entityData.get(READER).map(level()::getPlayerByUUID).orElse(null);
        if (p==null || p.isRemoved() || !p.isAlive() || p.isSpectator() || distanceToSqr(p)>16 || !p.hasLineOfSight(this)
                || !p.getMainHandItem().is(Wildlife.get(DROP))) { closeArchive();return; }
        int next=forest.advance(state);
        if (next==RefugeForest.OFF) closeArchive();
        else if (state!=next) {
            entityData.set(ARCHIVE,next);
            p.displayClientMessage(text("trail_today"),true);
        }
    }
    private boolean aimedAtInstrument(ServerPlayer p) {
        var eye=p.getEyePosition();
        var ray=p.getLookAngle();
        var q=eye.subtract(position());
        double d=RefugeForest.range(q.x,q.y,q.z,ray.x,ray.y,ray.z,getScale());
        return d>=0 && level().clip(new ClipContext(eye,eye.add(ray.scale(d)),ClipContext.Block.VISUAL,
                ClipContext.Fluid.NONE,p)).getType()==net.minecraft.world.phys.HitResult.Type.MISS;
    }
    private InteractionResult readArchive(Player player) {
        if (!(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
        int state=archive(p);
        if (state==RefugeForest.OFF) {
            if (entityData.get(READER).isPresent()) p.displayClientMessage(text("trail_busy"),true);
            else {
                entityData.set(READER,java.util.Optional.of(p.getUUID()));
                entityData.set(ARCHIVE,forest.begin());
                p.displayClientMessage(text("trail_yesterday"),true);
            }
        } else if (state==RefugeForest.TODAY) {
            if (!aimedAtInstrument(p)) p.displayClientMessage(text("trail_today"),true);
            else {
                entityData.set(ARCHIVE,forest.report());
                Wildlife.award(p,"refuge_moving_forest");
                p.displayClientMessage(text("trail_signal"),true);
            }
        }
        return InteractionResult.CONSUME;
    }
    private int remaining=LIFETIME,cycle,charm,study=-1,pose,weight;
    static void register() {
        TYPE=Wildlife.animal(ID,RefugeLink::new,WIDTH,HEIGHT,
                ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,4).add(Attributes.MOVEMENT_SPEED,.01));
        Wildlife.item(DROP,Dial::new);
    }
    RefugeLink(EntityType<? extends RefugeLink> type,Level w) {
        super(type,w);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(VIEW,0);
        b.define(READER,java.util.Optional.empty());
        b.define(ARCHIVE,RefugeForest.OFF);
    }
    static boolean habitat(EntityType<RefugeLink> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource rng) {
        var box=type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        return CanopyFanbackGiant.allowed(why) && ShimmerMoteColony.air(w,box,null)
                && w.getEntitiesOfClass(LivingEntity.class,box,Entity::isAlive).isEmpty();
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor world && habitat(TYPE.get(),world,why,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {
        return super.checkSpawnObstruction(w) && ShimmerMoteColony.air(w,getBoundingBox(),this);
    }
    @Override public boolean removeWhenFarAway(double d) { return false; }
    @Override public boolean canBeLeashed() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override protected void pushEntities() {}
    @Override protected MovementEmission getMovementEmission() { return MovementEmission.NONE; }
    @Override protected boolean shouldDropLoot() { return !recorded() && super.shouldDropLoot(); }
    @Override public boolean shouldRenderAtSqrDistance(double d) { return d<64*64; }
    @Override public void travel(Vec3 input) { setDeltaMovement(Vec3.ZERO); }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("RefugeRemaining",remaining);
        tag.putInt("RefugeCycle",cycle);
        tag.putBoolean("RefugeRecorded",recorded());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        boolean done=tag.getBoolean("RefugeRecorded");
        int limit=done?FAREWELL:LIFETIME;
        remaining=tag.contains("RefugeRemaining")?Math.clamp(tag.getInt("RefugeRemaining"),1,limit):limit;
        cycle=Math.floorMod(tag.getInt("RefugeCycle"),200);
        charm=0;
        closeArchive();
        sync(done);
    }
    private void sync(boolean done) {
        int mode=done?4:cycle>=80 && cycle<120?1:charm>0?2:cycle>=150 && cycle<190?3:0;
        int state=mode*40+cycle/5;
        if (entityData.get(VIEW)!=state) entityData.set(VIEW,state);
    }
    boolean recorded() { return state()==4; }
    int state() { return entityData.get(VIEW)/40; }
    boolean studying() { return study>=0; }
    int frame() {
        return study>=0 ? Math.floorMod(tickCount/2,40) : entityData.get(VIEW)%40;
    }
    int poseIndex() { return pose; }
    int weight() { return weight; }
    void preview(int form) {
        if (isAddedToLevel()) return;
        study=pose=form;
        weight=form==0?0:8;
    }
    @Override public void previewTick(int tick) {
        study=0;
        int goal=(tick/88)%5;
        if (goal!=pose && weight>0) weight--;
        else {
            pose=goal;
            if (pose!=0) weight=Math.min(8,weight+1);
        }
    }
    void advance() {
        if (--remaining<=0) { closeArchive();discard();return; }
        tickArchive();
        cycle=(cycle+1)%200;
        if (charm>0) charm--;
        sync(recorded());
    }
    @Override public void tick() {
        super.tick();
        if (!isAlive() || studying()) return;
        if (!level().isClientSide) {
            advance();
            return;
        }
        if (pose!=state() && weight>0) weight=Math.max(0,weight-2);
        else {
            pose=state();
            if (pose!=0) weight=Math.min(8,weight+2);
        }
    }
    private static Component text(String key,Object... args) {
        return Component.translatable("message.miststar.crowned_refuge_folk."+key,args);
    }
    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        if (hand!=InteractionHand.MAIN_HAND || !isAlive() || !player.isAlive() || player.isSpectator() || player.level()!=level()
                || distanceToSqr(player)>16 || !player.hasLineOfSight(this)) return InteractionResult.PASS;
        var held=player.getItemInHand(hand);
        if (held.is(Wildlife.get(DROP))) return readArchive(player);
        if (recorded()) return InteractionResult.PASS;
        boolean seed=held.is(Wildlife.get(HoverSeed.LUCKY));
        if (!seed && !held.isEmpty()) return super.mobInteract(player,hand);
        if (!(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
        if (seed) {
            charm=60;
            sync(false);
            p.displayClientMessage(text("seed"),true);
        } else if (state()!=1) {
            int left=Math.floorMod(80-cycle,200);
            p.displayClientMessage(text("wait",(left+19)/20),true);
        } else {
            remaining=FAREWELL;
            sync(true);
            Survey.inventory(p);
            p.setItemInHand(hand,new ItemStack(Wildlife.get(DROP)));
            Survey.inventory(p);
            Wildlife.award(p,"moon_above_refuge");
            p.displayClientMessage(text("recorded"),true);
        }
        return InteractionResult.CONSUME;
    }

    record Reading(int current,int next,long ticks) {
        Component label() {
            var name=Component.translatable(CocoonTide.name(current));
            if (ticks<0) return text("still",name);
            return text("clock",name,(ticks+19)/20,Component.translatable(CocoonTide.name(next)));
        }
    }
    // A read-only prediction. Account for queued catches, the half-way switch and the final fade.
    static Reading read(CocoonTide.Wave wave,long now,long sun,boolean running) {
        int day=wave.day(now,sun),here=CocoonTide.visible(day);
        if (wave.from()<0 && !running) return new Reading(here,here,-1);
        long ticks=6000-(day+200)%6000;
        if (wave.active(now)) {
            long first=wave.start()+CocoonTide.LENGTH/2;
            long i=Math.max(0,Math.floorDiv(now-first,CocoonTide.LENGTH)+1);
            long end=wave.start()+(long)wave.count()*CocoonTide.LENGTH;
            ticks=end-now+5800;
            while(i<wave.count()) {
                long delta=first+i*CocoonTide.LENGTH-now;
                if (CocoonTide.visible(wave.day(now+delta,sun+delta))!=here) { ticks=delta;break; }
                i++;
            }
        }
        int next=CocoonTide.visible(wave.day(now+ticks,sun+ticks));
        return new Reading(here,next,ticks);
    }
    static final class Dial extends Item {
        Dial() { super(new Item.Properties().stacksTo(1)); }
        @Override public void appendHoverText(ItemStack stack,TooltipContext context,java.util.List<Component> lines,TooltipFlag flag) {
            lines.add(text("hint"));
        }
        @Override public InteractionResultHolder<ItemStack> use(Level level,Player user,InteractionHand hand) {
            var stack=user.getItemInHand(hand);
            if (user instanceof ServerPlayer p && !p.isSpectator() && !p.getCooldowns().isOnCooldown(this)) {
                var w=p.serverLevel();
                Component result=w.dimension()==Cocoon.KEY?read(CocoonTide.get(w).wave(),w.getGameTime(),w.getDayTime(),
                        w.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)).label():text("away");
                p.displayClientMessage(result,true);
                p.getCooldowns().addCooldown(this,10);
            }
            return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
        }
    }
}
