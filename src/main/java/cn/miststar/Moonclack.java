package cn.miststar;

import java.util.*;
import net.minecraft.core.*;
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
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

/** The visitor remains in its own closed zero-g volume. Only the outer case contacts the floor. */
final class Moonclack extends Mob {
    static final String ID="moonclack_species",DROP=ID+"_observation";
    static final float WIDTH=1.3125f,HEIGHT=.9375f;
    static final int ANSWER=24,END=84;
    static DeferredHolder<EntityType<?>, EntityType<Moonclack>> TYPE;
    private static final EntityDataAccessor<Byte> STATE=SynchedEntityData.defineId(Moonclack.class,EntityDataSerializers.BYTE);
    private int elapsed,shy,study=-1;
    private boolean shared;
    private UUID listener;

    static void register() {
        TYPE=Wildlife.animal(ID,Moonclack::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,8).add(Attributes.KNOCKBACK_RESISTANCE,1).add(Attributes.MOVEMENT_SPEED,0));
        Wildlife.item(DROP,Waveprint::new);
        NeoForge.EVENT_BUS.addListener((FinalizeSpawnEvent event)->{
            if (event.getEntity() instanceof Moonclack visitor && (!CanopyFanbackGiant.allowed(event.getSpawnType())
                    || !room(visitor.level(),visitor.getBoundingBox(),visitor))) event.setSpawnCancelled(true);
        });
    }
    Moonclack(EntityType<? extends Moonclack> type,Level level) {super(type,level);}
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
            state(3);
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
    static boolean habitat(EntityType<Moonclack> type,ServerLevelAccessor w,MobSpawnType r,BlockPos p,RandomSource rand) {
        return CanopyFanbackGiant.allowed(r) && room(w,type.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(p)),null);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType r) {
        return w instanceof ServerLevelAccessor a && habitat(TYPE.get(),a,r,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {return room(w,getBoundingBox(),this);}
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("WaveShared",shared);
        tag.putInt("ShyTicks",shy);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        shared=tag.getBoolean("WaveShared");
        shy=Math.clamp(tag.getInt("ShyTicks"),0,45);
        reset();
    }

    private void state(int n) {entityData.set(STATE,(byte)n);}
    int state() {return study>0?(study==1?3:2):entityData.get(STATE);}
    boolean detail() {return study>0;}
    void preview(int n) {if (!isAddedToLevel()) study=n;}
    private void reset() {elapsed=0; listener=null; state(shy>0?3:0);}
    private boolean visible(Player p) {
        if (!isAlive() || p==null || p.level()!=level() || !p.isAlive() || p.isSpectator() || p.isRemoved()) return false;
        var eye=p.getEyePosition();
        var pane=position().add(0,HEIGHT*getScale(),0);
        return eye.y>pane.y && eye.distanceToSqr(pane)<=9 && CanopyFanbackGiant.loaded(level(),new AABB(eye,pane).inflate(.01))
                && level().clip(new ClipContext(eye,pane,ClipContext.Block.OUTLINE,ClipContext.Fluid.ANY,p)).getType()==HitResult.Type.MISS;
    }
    boolean window(Player p) {
        if(!visible(p)) return false;
        var eye=p.getEyePosition();
        var look=p.getLookAngle();
        if (look.y>=-.001) return false;
        double t=(getY()+HEIGHT*getScale()-eye.y)/look.y;
        if(t<0 || t>3)return false;
        var aim=eye.add(look.scale(t));
        return Math.abs(aim.x-getX())<=.4375*getScale() && Math.abs(aim.z-getZ())<=.375*getScale()
                && level().clip(new ClipContext(eye,aim,ClipContext.Block.OUTLINE,ClipContext.Fluid.ANY,p)).getType()==HitResult.Type.MISS;
    }
    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand) {
        if (hand!=InteractionHand.MAIN_HAND || !p.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (!window(p)) return InteractionResult.PASS;
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (!(p instanceof ServerPlayer sender) || shared || shy>0 || isNoAi()) return InteractionResult.PASS;
        if(listener==null) {
            listener=sender.getUUID();
            elapsed=0;
            state(1);
            sender.displayClientMessage(Component.translatable("message.miststar.moonclack.wait"),true);
        } else if(listener.equals(sender.getUUID()) && elapsed>=ANSWER && state()==2) {
            shared=true;
            reset();
            sender.setItemInHand(hand,new ItemStack(Wildlife.get(DROP)));
            Survey.inventory(sender);
            Wildlife.award(sender,"under_glass");
            sender.displayClientMessage(Component.translatable("message.miststar.moonclack.print"),true);
        }
        return InteractionResult.CONSUME;
    }
    void converse(ServerLevel w) {
        if(shy>0) {
            if(--shy==0) reset();
            return;
        }
        if(listener==null) return;
        if (!(w.getEntity(listener) instanceof ServerPlayer p) || !visible(p) || !p.getMainHandItem().isEmpty() || ++elapsed>=END || isNoAi()) {
            reset();
            return;
        }
        if(elapsed==ANSWER) {
            state(2);
            p.displayClientMessage(Component.translatable("message.miststar.moonclack.reply"),true);
        }
    }
    @Override public void tick() {
        super.tick();
        if(isAlive() && level() instanceof ServerLevel w) converse(w);
    }

    static final class Waveprint extends Item {
        Waveprint() {super(new Item.Properties());}
        static double measure(Player p) {
            var w=p.level();
            var eye=p.getEyePosition();
            var dir=p.getLookAngle();
            // Probe short sections in order. Stop before an unloaded chunk.
            for (int j=0;j<32;j+=4) {
                var a=eye.add(dir.scale(j));
                var b=eye.add(dir.scale(j+4));
                if(!CanopyFanbackGiant.loaded(w,new AABB(a,b).inflate(.001))) break;
                var hit=w.clip(new ClipContext(a,b,ClipContext.Block.OUTLINE,ClipContext.Fluid.ANY,p));
                if(hit.getType()==HitResult.Type.BLOCK)return eye.distanceTo(hit.getLocation());
            }
            return -1;
        }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player p,InteractionHand hand) {
            if(!w.isClientSide && !p.isSpectator()) {
                double range=measure(p);
                p.displayClientMessage(range<0?Component.translatable("message.miststar.moonclack.far"):
                        Component.translatable("message.miststar.moonclack.range",String.format(Locale.ROOT,"%.1f",range)),true);
            }
            return InteractionResultHolder.sidedSuccess(p.getItemInHand(hand),w.isClientSide);
        }
    }
}
