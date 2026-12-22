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

/** A temporary view onto a communal nursery on Watermoon */
final class CloudFolk extends FlyingMob {
    static final String ID="watermoon_cloud_folk",DROP="cloud_folk_oxygen_lens";
    static final float WIDTH=1.8125f,HEIGHT=.9375f;
    static final int LIFETIME=3600,FAREWELL=80;
    static DeferredHolder<EntityType<?>, EntityType<CloudFolk>> TYPE;
    private static final EntityDataAccessor<Integer> VIEW=SynchedEntityData.defineId(CloudFolk.class,EntityDataSerializers.INT);
    private int remaining=LIFETIME,cycle,study=-1,bearing,timeout;
    private java.util.UUID watcher;
    private Vec3 previous=Vec3.ZERO;
    private double traversed;
    static void register() {
        TYPE=Wildlife.animal(ID,CloudFolk::new,WIDTH,HEIGHT,
                ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,4).add(Attributes.MOVEMENT_SPEED,.01));
        Wildlife.item(DROP,Lens::new);
    }
    CloudFolk(EntityType<? extends CloudFolk> type,Level w) {
        super(type,w);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(VIEW,0);
    }
    static boolean habitat(EntityType<CloudFolk> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource rng) {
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
        tag.putInt("CloudVisit",remaining);
        tag.putInt("CloudCycle",cycle);
        tag.putBoolean("CloudGift",recorded());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        boolean done=tag.getBoolean("CloudGift");
        int limit=done?FAREWELL:LIFETIME;
        remaining=tag.contains("CloudVisit")?Math.clamp(tag.getInt("CloudVisit"),1,limit):limit;
        cycle=Math.floorMod(tag.getInt("CloudCycle"),240);
        cancel();
        sync(done);
    }
    boolean recorded() { return (entityData.get(VIEW)&1)!=0; }
    int frame() { return study>=0?switch(study){case 1->21;case 2->33;case 3->19;default->5;}:entityData.get(VIEW)>>5; }
    int gaze() { return study>=0?switch(study){case 2->5;case 3->1;default->0;}:entityData.get(VIEW)>>1&15; }
    int view() { return study; }
    void preview(int form) { if (!isAddedToLevel()) study=form; }
    private void sync(boolean given) {
        entityData.set(VIEW,(cycle/6<<5)|(bearing<<1)|(given?1:0));
    }
    private void cancel() {
        watcher=null;
        traversed=0;
        timeout=0;
    }
    private Vec3 relative(Player p) { return p.position().subtract(position()).multiply(1,0,1); }
    private boolean visible(Player p) {
        return p.isAlive() && !p.isSpectator() && p.level()==level() && distanceToSqr(p)<=25 && p.hasLineOfSight(this);
    }
    boolean tracking() { return watcher!=null; }
    // Three eye directions are fixed to the breathing pad, only the pupils move
    private void follow(ServerLevel w) {
        Player p=watcher==null?null:w.getPlayerByUUID(watcher);
        if (p!=null && visible(p) && p.getMainHandItem().isEmpty() && --timeout>0 && relative(p).lengthSqr()>=1.21) {
            var next=relative(p).normalize();
            double delta=Math.atan2(previous.z*next.x-previous.x*next.z,previous.dot(next));
            if (Math.abs(delta)>.45) {cancel();return;}
            traversed+=delta;
            previous=next;
            bearing=sector(next);
            if (Math.abs(traversed)>=2*Math.PI/3) {
                if (p instanceof ServerPlayer sp) {
                    cancel();
                    remaining=FAREWELL;
                    sync(true);
                    Survey.inventory(sp);
                    sp.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Wildlife.get(DROP)));
                    Survey.inventory(sp);
                    Wildlife.award(sp,"three_eyes_follow");
                    sp.displayClientMessage(text("gift"),true);
                    return;
                }
                cancel();
            }
        } else if (watcher!=null) cancel();
    }
    static int sector(Vec3 direction) {
        return Math.floorMod((int)Math.round(Math.atan2(direction.x,direction.z)*6/Math.PI),12);
    }
    @Override public void tick() {
        super.tick();
        if (isAlive() && level() instanceof ServerLevel w) advance(w);
    }
    void advance(ServerLevel w) {
        if (--remaining<=0) { discard();return; }
        cycle=(cycle+1)%240;
        if (tracking()) follow(w);
        if (!tracking() && !recorded() && tickCount%12==0) {
            var p=w.getNearestPlayer(getX(),getY(),getZ(),5,true);
            bearing=p!=null && visible(p)?sector(relative(p)):0;
        }
        sync(recorded());
    }
    private static Component text(String key,Object... args) {
        return Component.translatable("message.miststar.watermoon_cloud_folk."+key,args);
    }
    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        if (hand!=InteractionHand.MAIN_HAND || !isAlive() || recorded() || !visible(player) || distanceToSqr(player)>16)
            return InteractionResult.PASS;
        if (!player.getItemInHand(hand).isEmpty()) return super.mobInteract(player,hand);
        if (!(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
        if (tracking()) p.displayClientMessage(text("busy"),true);
        else if (relative(p).lengthSqr()<1.21) p.displayClientMessage(text("space"),true);
        else {
            if (remaining<260) { p.displayClientMessage(text("leaving"),true);return InteractionResult.CONSUME; }
            watcher=p.getUUID();
            timeout=240;
            previous=relative(p).normalize();
            bearing=sector(previous);
            sync(false);
            p.displayClientMessage(text("begin"),true);
        }
        return InteractionResult.CONSUME;
    }

    // Query the existing water column rule without modifying the water or the user's air
    static BlockPos nearest(Level w,BlockPos eye) {
        BlockPos candidate=null;
        double best=17;
        for (int dx=-4;dx<=4;dx++) for (int dz=-4;dz<=4;dz++) {
            int d=dx*dx+dz*dz;
            if (d>=best) continue;
            var at=eye.offset(dx,0,dz);
            if (WatermoonMat.supplied(w,at)) {
                candidate=at;
                best=d;
            }
        }
        return candidate;
    }
    static final class Lens extends Item {
        Lens() { super(new Item.Properties().stacksTo(1)); }
        @Override public void appendHoverText(ItemStack stack,TooltipContext context,java.util.List<Component> lines,TooltipFlag flag) {
            lines.add(text("hint"));
        }
        @Override public InteractionResultHolder<ItemStack> use(Level level,Player user,InteractionHand hand) {
            var stack=user.getItemInHand(hand);
            if (user instanceof ServerPlayer p && !p.isSpectator() && !p.getCooldowns().isOnCooldown(this)) {
                var eye=BlockPos.containing(p.getEyePosition());
                var pos=nearest(level,eye);
                p.displayClientMessage(pos==null?text("none"):pos.equals(eye)?text("here"):text("near",pos.getX(),pos.getZ()),true);
                p.getCooldowns().addCooldown(this,15);
            }
            return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
        }
    }
}
