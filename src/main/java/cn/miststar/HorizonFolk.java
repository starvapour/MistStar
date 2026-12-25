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

/** A temporary aperture for a visitor on Horizon */
final class HorizonFolk extends FlyingMob {
    static final String ID="horizon_579",DROP="horizon_fin_dust";
    static final float WIDTH=.9375f,HEIGHT=.5625f;
    static final int LIFETIME=3600,FAREWELL=80;
    static DeferredHolder<EntityType<?>, EntityType<HorizonFolk>> TYPE;
    private static final EntityDataAccessor<Integer> VIEW=SynchedEntityData.defineId(HorizonFolk.class,EntityDataSerializers.INT);
    private static final net.minecraft.core.particles.DustParticleOptions DUST=
            new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(.82f,.54f,1f),.78f);
    private int remaining=LIFETIME,study=-1,bearing,timeout,steady;
    private java.util.UUID watcher;
    private Vec3 previous=Vec3.ZERO;
    static void register() {
        TYPE=Wildlife.animal(ID,HorizonFolk::new,WIDTH,HEIGHT,
                ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,4).add(Attributes.MOVEMENT_SPEED,.01));
        Wildlife.item(DROP,FinDust::new);
    }
    HorizonFolk(EntityType<? extends HorizonFolk> type,Level w) {
        super(type,w);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(VIEW,0);
    }
    static boolean habitat(EntityType<HorizonFolk> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource rng) {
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
        tag.putInt("HorizonVisit",remaining);
        tag.putBoolean("HorizonGift",recorded());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        boolean given=tag.getBoolean("HorizonGift");
        int limit=given?FAREWELL:LIFETIME;
        remaining=tag.contains("HorizonVisit")?Math.clamp(tag.getInt("HorizonVisit"),1,limit):limit;
        cancel();
        sync(given);
    }
    boolean recorded() { return (entityData.get(VIEW)&1)!=0; }
    boolean tracking() { return watcher!=null; }
    int phase() {
        return study<0?entityData.get(VIEW)>>5:switch(study){case 1->1;case 2->3;default->0;};
    }
    int sector() { return study<0?(entityData.get(VIEW)>>1)&15:0; }
    int beat() { return study<0?(tickCount/(recorded()?2:6))&7:(tickCount/4)&7; }
    void preview(int form) { if (!isAddedToLevel()) study=form; }
    private void sync(boolean given) {
        int step=given?5:!tracking()?0:steady==0?1:2+(steady-1)/10;
        entityData.set(VIEW,(step<<5)|(bearing<<1)|(given?1:0));
    }
    private void cancel() {
        watcher=null;
        steady=timeout=0;
    }
    private boolean visible(Player p) {
        return p.isAlive() && !p.isSpectator() && p.level()==level() && distanceToSqr(p)<=42.25
                && Math.abs(p.getY()-getY())<=2 && p.hasLineOfSight(this);
    }
    private void face(Player p) {
        bearing=Math.floorMod((int)Math.round(Math.atan2(p.getX()-getX(),p.getZ()-getZ())*8/Math.PI),16);
    }
    private void follow(ServerLevel w) {
        if (!(w.getPlayerByUUID(watcher) instanceof ServerPlayer p) || !visible(p)
                || !p.getMainHandItem().isEmpty() || --timeout<=0 || previous.distanceToSqr(p.position())>1.44) {
            cancel();
            return;
        }
        double movement=previous.distanceToSqr(p.position());
        previous=p.position();
        face(p);
        double radius=position().subtract(previous).horizontalDistanceSqr();
        if (radius<16 || radius>36 || movement>.0025) {
            if (steady>0 || timeout%40==0) p.displayClientMessage(text(radius>36?"closer":"begin"),true);
            steady=0;
            return;
        }
        if (++steady==1) p.displayClientMessage(text("still"),true);
        if (steady<30) return;
        cancel();
        remaining=FAREWELL;
        sync(true);
        Survey.inventory(p);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Wildlife.get(DROP)));
        Survey.inventory(p);
        Wildlife.award(p,"room_for_fins");
        p.displayClientMessage(text("gift"),true);
    }
    @Override public void tick() {
        super.tick();
        if (isAlive() && level() instanceof ServerLevel w) advance(w);
    }
    void advance(ServerLevel w) {
        if (--remaining<=0) { discard();return; }
        if (tracking()) follow(w);
        else if (!recorded() && tickCount%12==0) {
            var p=w.getNearestPlayer(getX(),getY(),getZ(),6,false);
            if (p!=null && visible(p)) face(p);
        }
        if (recorded() && remaining>=FAREWELL-24 && remaining%4==0)
            w.sendParticles(DUST,getX(),getY()+.41*getScale(),getZ(),4,.09,.038,.1,.004);
        sync(recorded());
    }
    private static Component text(String key) {
        return Component.translatable("message.miststar.horizon_579."+key);
    }
    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        if (hand!=InteractionHand.MAIN_HAND || !isAlive() || recorded() || !visible(player) || distanceToSqr(player)>12.25)
            return InteractionResult.PASS;
        if (!player.getItemInHand(hand).isEmpty()) return super.mobInteract(player,hand);
        if (!(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
        if (tracking()) p.displayClientMessage(text(watcher.equals(p.getUUID())?"begin":"busy"),true);
        else if (remaining<260) p.displayClientMessage(text("leaving"),true);
        else {
            watcher=p.getUUID();
            timeout=240;
            previous=p.position();
            face(p);
            sync(false);
            p.displayClientMessage(text("begin"),true);
        }
        return InteractionResult.CONSUME;
    }

    // Trace a path while the player chooses to scatter dust
    static final class FinDust extends Item {
        FinDust() { super(new Item.Properties()); }
        @Override public void appendHoverText(ItemStack stack,TooltipContext context,java.util.List<Component> lines,TooltipFlag flag) {
            lines.add(text("hint"));
        }
        @Override public InteractionResultHolder<ItemStack> use(Level level,Player user,InteractionHand hand) {
            var stack=user.getItemInHand(hand);
            if (user.isSpectator() || hand!=InteractionHand.MAIN_HAND) return InteractionResultHolder.pass(stack);
            user.startUsingItem(hand);
            return InteractionResultHolder.consume(stack);
        }
        @Override public int getUseDuration(ItemStack s,LivingEntity user) { return 600; }
        @Override public void onUseTick(Level level,LivingEntity user,ItemStack stack,int remaining) {
            if (!(level instanceof ServerLevel w) || !(user instanceof ServerPlayer p) || !p.isUsingItem()
                    || p.getUsedItemHand()!=InteractionHand.MAIN_HAND || p.getMainHandItem()!=stack
                    || !p.isAlive() || p.isSpectator() || p.isInvisible() || !p.onGround() || p.isPassenger()
                    || !p.getInBlockState().getFluidState().isEmpty() || remaining%5!=0) return;
            var side=Vec3.directionFromRotation(0,p.getYRot()+90).scale(remaining%10==0?.135:-.135);
            w.sendParticles(DUST,p.getX()+side.x,p.getY()+.058,p.getZ()+side.z,5,.056,.017,.056,.004);
        }
    }
}
