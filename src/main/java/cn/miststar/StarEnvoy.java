package cn.miststar;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

/** A Tianyuan specialist with a permanently attached reservoir in a sealed transfer chamber */
final class StarEnvoy extends Mob {
    static final String ID="tianyuan_star_envoy",DROP="star_envoy_sampler";
    static final float WIDTH=1.9375f,HEIGHT=1.25f;
    static final int HOLD=12,END=320;
    static DeferredHolder<EntityType<?>, EntityType<StarEnvoy>> TYPE;
    private static final EntityDataAccessor<Byte> STATE=SynchedEntityData.defineId(StarEnvoy.class,EntityDataSerializers.BYTE);
    private int elapsed,steady,shy,study=-1;
    private boolean shared;
    private UUID listener;

    static void register() {
        TYPE=Wildlife.animal(ID,StarEnvoy::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,8).add(Attributes.KNOCKBACK_RESISTANCE,1).add(Attributes.MOVEMENT_SPEED,0));
        Wildlife.item(DROP,Sampler::new);
        NeoForge.EVENT_BUS.addListener((FinalizeSpawnEvent event)->{
            if (event.getEntity() instanceof StarEnvoy visitor && (!CanopyFanbackGiant.allowed(event.getSpawnType())
                    || !room(visitor.level(),visitor.getBoundingBox(),visitor))) event.setSpawnCancelled(true);
        });
    }
    StarEnvoy(EntityType<? extends StarEnvoy> type,Level level) {super(type,level);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(STATE,(byte)0);
    }
    @Override protected int decreaseAirSupply(int air) {return air;}
    @Override public boolean isPushable() {return false;}
    @Override public boolean isPushedByFluid() {return false;}
    @Override public boolean isPushedByFluid(net.neoforged.neoforge.fluids.FluidType f) {return false;}
    @Override protected void pushEntities() {}
    @Override public boolean canBeCollidedWith() {return isAlive();}
    @Override public boolean canBeLeashed() {return false;}
    @Override public boolean removeWhenFarAway(double d) {return false;}
    @Override protected MovementEmission getMovementEmission(){return MovementEmission.NONE;}
    @Override public boolean hurt(DamageSource s,float amount) {
        boolean hit=super.hurt(s,amount);
        if (hit && s.getEntity()!=null && !level().isClientSide && isAlive()) {
            reset();
            shy=45;
            state(6);
        }
        return hit;
    }
    static boolean room(LevelReader w,AABB box,Entity e) {
        if (!CanopyFanbackGiant.clear(w,box,e)) return false;
        var floor=BlockPos.containing(box.minX,box.minY-.01,box.minZ);
        var far=BlockPos.containing(Math.nextDown(box.maxX),box.minY-.01,Math.nextDown(box.maxZ));
        for (var pos:BlockPos.betweenClosed(floor,far)) {
            if (w.isOutsideBuildHeight(pos) || !w.getBlockState(pos).isFaceSturdy(w,pos,Direction.UP)) return false;
        }
        return !(w instanceof Level level) || level.getEntities(e,box,q->q.isAlive() && !q.isSpectator()).isEmpty();
    }
    static boolean habitat(EntityType<StarEnvoy> type,ServerLevelAccessor w,MobSpawnType r,BlockPos p,RandomSource rand) {
        return CanopyFanbackGiant.allowed(r) && room(w,type.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(p)),null);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType r) {
        return w instanceof ServerLevelAccessor a && habitat(TYPE.get(),a,r,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {return room(w,getBoundingBox(),this);}
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("EnvoyShared",shared);
        tag.putInt("EnvoyRest",shy);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        shared=tag.getBoolean("EnvoyShared");
        shy=Math.clamp(tag.getInt("EnvoyRest"),0,45);
        reset();
    }
    @Override protected boolean shouldDropLoot(){return !shared && super.shouldDropLoot();}
    @Override public void travel(Vec3 input) {
        setDeltaMovement(0,getDeltaMovement().y,0);
        super.travel(Vec3.ZERO);
    }
    private void state(int n){entityData.set(STATE,(byte)n);}
    int state(){return study>=0?study==3?5:study:entityData.get(STATE);}
    int beat(){return Math.floorMod(tickCount/4,12);}
    void preview(int n){if(!isAddedToLevel())study=n;}
    boolean serving(Player p){return p.getUUID().equals(listener);}
    private void reset() {
        listener=null;
        elapsed=steady=0;
        state(shy>0?6:shared?5:0);
    }
    private static Component text(String k,Object...args){return Component.translatable("message.miststar.star_envoy."+k,args);}
    private static void tell(Player p,String key){p.displayClientMessage(text(key),true);}
    private boolean near(Player p) {
        return p!=null && p.level()==level() && isAlive() && !isRemoved() && !isNoAi() && !isPassenger()
                && p.isAlive() && !p.isRemoved() && !p.isSpectator() && p.distanceToSqr(this)<=25
                && p.hasLineOfSight(this) && onGround() && room(level(),getBoundingBox(),this);
    }
    static int hands(Player p) {
        ItemStack a=p.getMainHandItem(),b=p.getOffhandItem();
        if(a.isEmpty() && b.is(Items.REDSTONE))return 0;
        if(a.is(Items.REDSTONE) && b.isEmpty())return 1;
        return -1;
    }
    private static String signal(int state){return state==1?"first":state==2?"back":state==3?"next":"finish";}
    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        var held=player.getItemInHand(hand);
        if(!held.isEmpty() && !held.is(Items.REDSTONE))return super.mobInteract(player,hand);
        if(!(player instanceof ServerPlayer p))return InteractionResult.SUCCESS;
        if(hand!=InteractionHand.MAIN_HAND)return InteractionResult.CONSUME;
        if(shared)tell(p,"done");
        else if(shy>0 || listener!=null && !serving(p))tell(p,"busy");
        else if(!near(p))tell(p,"support");
        else if(serving(p))tell(p,signal(state()));
        else if(hands(p)!=0)tell(p,"setup");
        else {
            listener=p.getUUID();
            elapsed=steady=0;
            state(1);
            tell(p,"first");
        }
        return InteractionResult.CONSUME;
    }
    void converse(ServerLevel w) {
        if(shy>0){if(--shy==0)reset();return;}
        if(listener==null)return;
        if(!(w.getPlayerByUUID(listener) instanceof ServerPlayer p) || !near(p) || hands(p)<0 || ++elapsed>=END) {
            if(w.getPlayerByUUID(listener) instanceof ServerPlayer q)tell(q,"cancel");
            reset();
            return;
        }
        int stage=state();
        if(hands(p)!=(stage&1)) {
            steady=0;
            if(elapsed%40==0)tell(p,signal(stage));
            return;
        }
        if(++steady<HOLD)return;
        steady=0;
        if(stage<4) {
            state(stage+1);
            tell(p,signal(stage+1));
            return;
        }
        // Only the free main hand receives the detachable reader
        if(!p.getMainHandItem().isEmpty() || !p.getOffhandItem().is(Items.REDSTONE)){reset();return;}
        shared=true;
        reset();
        Survey.inventory(p);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Wildlife.get(DROP)));
        Survey.inventory(p);
        Wildlife.award(p,"two_channel_check");
        tell(p,"gift");
    }
    @Override public void tick() {
        super.tick();
        if(isAlive() && level() instanceof ServerLevel w)converse(w);
    }

    static final class Sampler extends Item {
        static final int TICKS=100;
        private final Map<ServerPlayer,Reading> reads=new WeakHashMap<>();
        static final class Reading {
            final BlockPos spot;
            final net.minecraft.resources.ResourceKey<Level> dimension;
            net.minecraft.world.level.block.state.BlockState previous;
            int changes,samples;
            Reading(Level level,BlockPos pos) {
                spot=pos.immutable();
                dimension=level.dimension();
                previous=level.getBlockState(pos);
            }
            void update(Level level) {
                var now=level.getBlockState(spot);
                if(previous!=now)changes++;
                previous=now;
                samples++;
            }
        }
        Sampler(){super(new Item.Properties().stacksTo(1));}
        @Override public void appendHoverText(ItemStack stack,TooltipContext c,List<Component> lines,TooltipFlag f){
            lines.add(text("hint"));
        }
        @Override public int getUseDuration(ItemStack s,LivingEntity user){return TICKS;}
        private static boolean aim(Player p,BlockPos pos) {
            var w=p.level();
            if(!p.isAlive() || p.isRemoved() || p.isSpectator() || !p.canInteractWithBlock(pos,0)
                    || !w.hasChunkAt(pos) || !w.mayInteract(p,pos))return false;
            var eye=p.getEyePosition();
            var end=eye.add(p.getLookAngle().scale(Math.min(6,p.blockInteractionRange())));
            if(!CanopyFanbackGiant.loaded(w,new AABB(eye,end).inflate(.005)))return false;
            var hit=w.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,p));
            return hit.getType()==HitResult.Type.BLOCK && hit.getBlockPos().equals(pos);
        }
        @Override public InteractionResult useOn(net.minecraft.world.item.context.UseOnContext c) {
            Player p=c.getPlayer();
            if(p==null || c.getHand()!=InteractionHand.MAIN_HAND || !aim(p,c.getClickedPos()))return InteractionResult.PASS;
            if(p instanceof ServerPlayer sp) {
                reads.put(sp,new Reading(c.getLevel(),c.getClickedPos()));
                tell(p,"sampling");
            }
            p.startUsingItem(c.getHand());
            return InteractionResult.sidedSuccess(c.getLevel().isClientSide);
        }
        @Override public void onUseTick(Level level,LivingEntity user,ItemStack stack,int remaining) {
            if(!(user instanceof ServerPlayer p))return;
            var track=reads.get(p);
            if(track==null || !p.isUsingItem() || p.getMainHandItem()!=stack || track.dimension!=level.dimension()
                    || remaining!=TICKS-track.samples || !aim(p,track.spot)) {
                reads.remove(p);
                p.stopUsingItem();
                tell(p,"lost");
                return;
            }
            track.update(level);
            if(remaining==1) {
                reads.remove(p);
                p.displayClientMessage(text("count",track.changes),true);
            }
        }
        @Override public void releaseUsing(ItemStack stack,Level level,LivingEntity user,int remaining) {
            if(user instanceof ServerPlayer p)reads.remove(p);
        }
        @Override public ItemStack finishUsingItem(ItemStack stack,Level level,LivingEntity user) {
            if(user instanceof ServerPlayer p)reads.remove(p);
            return stack;
        }
        boolean active(ServerPlayer p){return reads.containsKey(p);}
    }
}
