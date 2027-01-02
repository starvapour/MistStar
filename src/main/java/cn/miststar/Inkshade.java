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

/** Anonymous visitor. The commander's mask and orders are not species traits (ch.1512). */
final class Inkshade extends PathfinderMob implements Specimen.Animated {
    static final String ID="inkshade", DROP=ID+"_message_bead";
    static final float WIDTH=1.0625f, HEIGHT=1.9375f, EYE=1.594f;
    static final int WATCH=0, ROLL=1, OFFER=2, SENT=3, ROLL_TICKS=40;
    static DeferredHolder<EntityType<?>, EntityType<Inkshade>> TYPE;
    private static final EntityDataAccessor<Byte> STATE=SynchedEntityData.defineId(Inkshade.class,EntityDataSerializers.BYTE);
    private int lifetime=6000,left,study=-1,reading;
    private float reach,oldReach,offer,oldOffer;
    static void register() {
        TYPE=Wildlife.animal(ID,Inkshade::new,WIDTH,HEIGHT,
                ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,20).add(Attributes.MOVEMENT_SPEED,.16));
        Wildlife.item(DROP,Bead::new);
    }
    Inkshade(EntityType<? extends Inkshade> type, Level w) { super(type,w); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(STATE,(byte)WATCH);
    }
    static boolean habitat(EntityType<Inkshade> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource rng) {
        if (!CanopyFanbackGiant.allowed(why)) return false;
        var box=type.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(p));
        return room(w,box,null) && floor(w,box);
    }
    private static boolean room(LevelReader w,AABB box,Entity e) {
        return ShimmerMoteColony.air(w,box,e);
    }
    private static boolean floor(LevelReader w,AABB box) {
        int y=(int)Math.floor(box.minY-.01);
        if (w.isOutsideBuildHeight(y)) return false;
        var low=BlockPos.containing(box.minX,y,box.minZ);
        var high=BlockPos.containing(Math.nextDown(box.maxX),y,Math.nextDown(box.maxZ));
        for (var p:BlockPos.betweenClosed(low,high))
            if (!w.getFluidState(p).isEmpty() || !w.getBlockState(p).isFaceSturdy(w,p,Direction.UP)) return false;
        return true;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,why,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {
        return super.checkSpawnObstruction(w) && room(w,getBoundingBox(),this) && floor(w,getBoundingBox());
    }
    @Override public boolean isPushable() { return false; }
    @Override protected void pushEntities() {}
    @Override public boolean canBeLeashed() { return false; }
    @Override public boolean removeWhenFarAway(double d) { return false; }
    @Override protected boolean shouldDropLoot() { return state()!=SENT && super.shouldDropLoot(); }
    int state() { return entityData.get(STATE); }
    private void state(int n) { entityData.set(STATE,(byte)n); }
    int study() { return study; }
    float reach(float partial) { return oldReach+partial*(reach-oldReach); }
    float offer(float partial) { return oldOffer+partial*(offer-oldOffer); }
    void preview(int form) {
        if (isAddedToLevel()) return;
        study=form;
        state(form);
        reach=oldReach=form==WATCH?0:1;
        offer=oldOffer=form==OFFER?1:0;
    }
    @Override public void previewTick(int tick) {
        int form=(tick/72)%3;
        study=form;
        state(form);
        oldReach=reach;reach=Specimen.approach(reach,form==WATCH?0:1,.12f);
        oldOffer=offer;offer=Specimen.approach(offer,form==OFFER?1:0,.12f);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("InkVisit",lifetime);
        tag.putInt("InkGesture",state());
        tag.putInt("InkRoll",left);
        tag.putInt("InkLight",reading);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        state(Math.clamp(tag.getInt("InkGesture"),WATCH,SENT));
        int max=state()==SENT?180:6000;
        lifetime=tag.contains("InkVisit")?Math.clamp(tag.getInt("InkVisit"),1,max):max;
        left=Math.clamp(tag.getInt("InkRoll"),0,ROLL_TICKS);
        reading=Math.clamp(tag.getInt("InkLight"),0,15);
    }
    private int wary;
    @Override public boolean hurt(DamageSource hit,float amount) {
        if (!super.hurt(hit,amount)) return false;
        if (isAlive() && isEffectiveAi() && state()!=SENT) {
            state(WATCH);
            wary=100;
            left=reading=0;
            var from=hit.getSourcePosition();
            if (from!=null) setYRot((float)Math.toDegrees(Math.atan2(from.x-getX(),getZ()-from.z)));
        }
        return true;
    }
    private void begin() {
        if (state()==WATCH) {
            state(ROLL);
            left=ROLL_TICKS;
        }
    }
    @Override public void tick() {
        super.tick();
        if (!isAlive()) return;
        oldReach=reach;
        oldOffer=offer;
        reach=Math.clamp(reach+(state()==ROLL || state()==OFFER?.06f:-.05f),0f,1f);
        offer=Math.clamp(offer+(state()==OFFER?.09f:-.09f),0f,1f);
        if (!(level() instanceof ServerLevel w)) return;
        if (--lifetime<=0) { discard(); return; }
        if (isNoAi()) return;
        if (wary>0) { wary--; return; }
        if ((tickCount+getId())%6==0 && state()!=SENT) {
            var p=w.getNearestPlayer(this,6);
            if (p!=null && !p.isSpectator() && p.isAlive() && hasLineOfSight(p)) {
                lookAt(p,30,15);
                begin();
            }
        }
        if (state()==ROLL && --left<=0) {
            reading=w.getMaxLocalRawBrightness(blockPosition());
            state(OFFER);
        }
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi() || !(level() instanceof ServerLevel w)) return;
        if (!onGround() || isInWaterOrBubble()) { super.travel(Vec3.ZERO); return; }
        setDeltaMovement(Vec3.ZERO);
        int phase=wary>45?1:(tickCount+getId())%160;
        if (state()!=WATCH || phase>=36) return;
        if (phase==0) setYRot(getYRot()+72+random.nextFloat()*105);
        var step=Vec3.directionFromRotation(0,getYRot()).scale(.034);
        var box=getBoundingBox().expandTowards(step);
        if (w.dimension()==Cocoon.KEY && Math.hypot(getX()-.5+step.x,getZ()-.5+step.z)>24
                && (getX()-.5)*step.x+(getZ()-.5)*step.z>0) {
            setYRot((float)Math.toDegrees(Math.atan2(getX()-.5,.5-getZ())));
            return;
        }
        if (room(w,box,this) && floor(w,box)) move(MoverType.SELF,step);
    }
    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand) {
        if (!isAlive() || isNoAi() || wary>0 || state()==SENT || p.isSpectator() || !p.isAlive() || p.level()!=level()
                || p.distanceToSqr(this)>20.25 || !p.hasLineOfSight(this)) return InteractionResult.FAIL;
        if (!p.getItemInHand(hand).isEmpty()) {
            if (!level().isClientSide) p.displayClientMessage(Component.translatable("message.miststar.inkshade.empty"),true);
            return InteractionResult.FAIL;
        }
        if (level() instanceof ServerLevel) {
            if (state()!=OFFER) {
                begin();
                p.displayClientMessage(Component.translatable("message.miststar.inkshade.wait"),true);
                return InteractionResult.CONSUME;
            }
            var bead=new ItemStack(Wildlife.get(DROP));
            var tag=new CompoundTag();
            tag.putUUID("InkSender",getUUID());
            tag.putInt("InkLight",reading);
            bead.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
            state(SENT);
            lifetime=180;
            p.setItemInHand(hand,bead);
            p.displayClientMessage(Component.translatable("message.miststar.inkshade.given",reading),true);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    private static final class Bead extends Item {
        Bead() { super(new Item.Properties().stacksTo(1)); }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player p,InteractionHand hand) {
            var stack=p.getItemInHand(hand);
            if (p.isSpectator()) return InteractionResultHolder.pass(stack);
            if (w instanceof ServerLevel) {
                var saved=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
                int now=w.getMaxLocalRawBrightness(p.blockPosition());
                if (saved.hasUUID("InkSender") && saved.contains("InkLight")) {
                    var sender=saved.getUUID("InkSender").toString().substring(0,8);
                    int then=Math.clamp(saved.getInt("InkLight"),0,15);
                    p.displayClientMessage(Component.translatable("message.miststar.inkshade.read",sender,then,now),true);
                    if (now==0) Wildlife.award(p,"ink_in_the_dark");
                } else p.displayClientMessage(Component.translatable("message.miststar.inkshade.blank",now),true);
                p.getCooldowns().addCooldown(this,8);
            }
            return InteractionResultHolder.sidedSuccess(stack,w.isClientSide);
        }
    }
}
