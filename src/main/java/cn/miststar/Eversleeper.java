package cn.miststar;

import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.entity.SculkSensorBlockEntity;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

/** The refractive chamber is visual only. Only the floating organism takes hits. */
final class Eversleeper extends PathfinderMob {
    static final String ID="eversleeper",DROP="eversleeper_signal_strip";
    static final float WIDTH=4.875f,HEIGHT=5.375f,LIFT=2.25f,SHELL=9.875f;
    static final int REST=0,LISTEN=1,SEND=2,FOLD=3;
    static DeferredHolder<EntityType<?>, EntityType<Eversleeper>> TYPE;
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(Eversleeper.class,EntityDataSerializers.INT);
    private int preview=-1,delay,focus,recoil,reply;
    private UUID reader;
    private boolean read;

    static void register() {
        TYPE=Wildlife.animal(ID,Eversleeper::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,34).add(Attributes.MOVEMENT_SPEED,0).add(Attributes.KNOCKBACK_RESISTANCE,1));
        Wildlife.item(DROP,Strip::new);
        NeoForge.EVENT_BUS.addListener((FinalizeSpawnEvent event)->{
            if (event.getEntity() instanceof Eversleeper t) {
                if (!CanopyFanbackGiant.allowed(event.getSpawnType()) || !t.dock(t.position(),false))
                    event.setSpawnCancelled(true);
            }
        });
    }
    Eversleeper(EntityType<? extends Eversleeper> type,Level w) {
        super(type,w);
        setPersistenceRequired();
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {super.defineSynchedData(b);b.define(MODE,REST);}

    static AABB shell(Vec3 base) {
        return new AABB(base.x-SHELL/2,base.y,base.z-SHELL/2,base.x+SHELL/2,base.y+SHELL,base.z+SHELL/2);
    }
    @Override public AABB getBoundingBoxForCulling() {return getBoundingBox().inflate((SHELL-HEIGHT)/2+.31);}
    static boolean room(LevelReader level,Vec3 base,Entity self,boolean landing) {
        AABB envelope=shell(base);
        if (!ShimmerMoteColony.air(level,envelope,self)) return false;
        if (level instanceof Level w) {
            if (w.dimension()==Cocoon.KEY) {
                double r=Math.hypot(base.x-.5,base.z-.5);
                if (r<14 || r>23 || base.y<67) return false;
            }
            // A player can place an egg from within the transparent chamber. No occupants in the body.
            var body=TYPE.get().getDimensions().makeBoundingBox(base.add(0,LIFT,0));
            if (!w.getEntities(self,envelope.inflate(SHELL/2),e->e.isAlive() && !e.isSpectator()
                    && (e instanceof Eversleeper && shell(e.position().add(0,-LIFT,0)).intersects(envelope)
                    || e instanceof LivingEntity && e.getBoundingBox().intersects(landing?envelope:body))).isEmpty())return false;
        }
        return true;
    }
    static boolean habitat(EntityType<Eversleeper> type,ServerLevelAccessor level,MobSpawnType why,BlockPos p,RandomSource rng) {
        return CanopyFanbackGiant.allowed(why) && room(level,Vec3.atBottomCenterOf(p),null,false);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor a && habitat(TYPE.get(),a,why,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {
        return super.checkSpawnObstruction(w) && room(w,position().add(0,-LIFT,0),this,false);
    }
    boolean dock(Vec3 base,boolean landing) {
        if (!room(level(),base,this,landing)) return false;
        moveTo(base.add(0,LIFT,0),getYRot(),0);
        return true;
    }
    int mode() {return preview>=0?preview:entityData.get(MODE);}
    boolean studying() {return preview>=0;}
    void preview(int pose) {if (!isAddedToLevel())preview=Math.clamp(pose,0,3);}
    @Override public boolean canBeLeashed() {return false;}
    @Override public boolean isPushable() {return false;}
    @Override protected void pushEntities() {}
    @Override protected boolean canRide(Entity e) {return false;}
    @Override protected boolean canAddPassenger(Entity e) {return false;}
    @Override public boolean isPushedByFluid() {return false;}
    @Override public void travel(Vec3 input) {setDeltaMovement(Vec3.ZERO);}
    @Override public void push(Entity e) {}
    @Override public boolean removeWhenFarAway(double distance) {return false;}
    @Override protected boolean shouldDropLoot() {return !read && super.shouldDropLoot();}
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("SignalRead",read);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        read=tag.getBoolean("SignalRead");
        setNoGravity(true);
        reset();recoil=reply=0;
    }
    private void reset() {
        reader=null;delay=focus=0;
        entityData.set(MODE,REST);
    }
    private static Component msg(String key,Object... args) {
        return Component.translatable("message.miststar.eversleeper."+key,args);
    }
    private boolean near(Player p) {
        return p!=null && isAlive() && p.isAlive() && !p.isSpectator() && !p.isRemoved()
                && p.level()==level() && p.getMainHandItem().isEmpty() && getBoundingBox().distanceToSqr(p.getEyePosition())<=12.25
                && distanceToSqr(p)<=42.25 && p.hasLineOfSight(this);
    }
    @Override public InteractionResult mobInteract(Player p,InteractionHand hand) {
        if(hand!=InteractionHand.MAIN_HAND || !p.getMainHandItem().isEmpty())return super.mobInteract(p,hand);
        if (!near(p))return InteractionResult.PASS;
        if (!(p instanceof ServerPlayer player))return InteractionResult.SUCCESS;
        String key;
        if (read)key="read";
        else if (recoil>0)key="shy";
        else if (reader!=null)key=reader.equals(player.getUUID())?"look":"busy";
        else {
            reader=p.getUUID();
            delay=200;
            entityData.set(MODE,LISTEN);
            key="look";
        }
        p.displayClientMessage(msg(key),true);
        return InteractionResult.CONSUME;
    }
    void listen(Player viewer) {
        if (reader==null) return;
        if (!(viewer instanceof ServerPlayer p) || !reader.equals(p.getUUID()) || !near(p) || --delay<=0) {
            reset();return;
        }
        Vec3 delta=p.position().subtract(position());
        float yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
        setYRot(yaw);setYHeadRot(yaw);setYBodyRot(yaw);
        if(delay>180)return;
        entityData.set(MODE,SEND);
        Vec3 membrane=getEyePosition().subtract(p.getEyePosition()).normalize();
        if(p.getLookAngle().dot(membrane)<.965) {
            focus=0;
            if (delay%50==0)p.displayClientMessage(msg("look"),true);
            return;
        }
        if (++focus<24)return;
        read=true;reset();reply=45;
        entityData.set(MODE,SEND);
        Survey.inventory(p);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Wildlife.get(DROP)));
        Survey.inventory(p);
        Wildlife.award(p,"quiet_fan");
        p.displayClientMessage(msg("received"),true);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount))return false;
        if(!level().isClientSide) {
            reset();reply=0;recoil=65;
            entityData.set(MODE,FOLD);
        }
        return true;
    }
    @Override public void aiStep() {
        setDeltaMovement(Vec3.ZERO);
        super.aiStep();
        if (level() instanceof ServerLevel w && isAlive()) {
            if (recoil>0) {if (--recoil==0)reset();}
            else if (reply>0) {if (--reply==0)reset();}
            else if (reader!=null)listen(w.getPlayerByUUID(reader));
        }
    }
    /** Converts the last stored vibration frequency to text without modifying the signal. */
    static final class Strip extends Item {
        Strip(){super(new Properties().stacksTo(1));}
        @Override public InteractionResult useOn(UseOnContext ctx) {
            var p=ctx.getPlayer();
            var w=ctx.getLevel();
            var pos=ctx.getClickedPos();
            if (p==null || p.isSpectator() || !w.hasChunkAt(pos) || !w.mayInteract(p,pos)
                    || !(w.getBlockEntity(pos) instanceof SculkSensorBlockEntity sensor))return InteractionResult.PASS;
            if (!w.isClientSide)p.displayClientMessage(frequency(sensor),true);
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
        static Component frequency(SculkSensorBlockEntity sensor) {
            int f=sensor.getLastVibrationFrequency();
            return f==0?msg("none"):msg("frequency",f);
        }
    }
}
