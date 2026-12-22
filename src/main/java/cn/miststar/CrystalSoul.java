package cn.miststar;

import java.util.*;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

/** Only this end of an electromagnetic connection is present on the island. */
final class CrystalSoul extends FlyingMob {
    static final String ID="stellar_plasma_folk",DROP=ID+"_link_fragment",CODEX=ID+"_codex";
    static final int HOLD=15,TIMEOUT=240,FADE=60;
    static final double HORIZON=48,RISE=17,IMAGE_WIDTH=11.5;
    static DeferredHolder<EntityType<?>, EntityType<CrystalSoul>> TYPE;
    private static final EntityDataAccessor<Integer> OWNER=SynchedEntityData.defineId(CrystalSoul.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> RETURN=SynchedEntityData.defineId(CrystalSoul.class,EntityDataSerializers.BOOLEAN);
    private UUID caller;
    private int timer,aligned,study=-1;
    private boolean repair,copied;

    static void register() {
        TYPE=Wildlife.animal(ID,CrystalSoul::new,.9375f,.9375f,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,4).add(Attributes.KNOCKBACK_RESISTANCE,1).add(Attributes.MOVEMENT_SPEED,0));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
        Wildlife.item(CODEX,Transcript::new);
    }
    CrystalSoul(EntityType<? extends CrystalSoul> type,Level w) {super(type,w);setNoGravity(true);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(OWNER,-1);
        b.define(RETURN,false);
    }
    static boolean habitat(EntityType<CrystalSoul> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource r) {
        return CanopyFanbackGiant.allowed(why) && ShimmerMoteColony.air(w,type.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(p)),null);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor world && habitat(TYPE.get(),world,why,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {
        return super.checkSpawnObstruction(w) && ShimmerMoteColony.air(w,getBoundingBox(),this);
    }
    @Override public boolean removeWhenFarAway(double d) {return false;}
    @Override public boolean canBeLeashed() {return false;}
    @Override public boolean isPushable() {return false;}
    @Override protected void pushEntities() {}
    @Override public boolean isPushedByFluid() {return false;}
    @Override public boolean isPushedByFluid(net.neoforged.neoforge.fluids.FluidType f) {return false;}
    @Override protected MovementEmission getMovementEmission() {return MovementEmission.NONE;}
    @Override public void travel(Vec3 input) {setDeltaMovement(Vec3.ZERO);}
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Transcribed",copied);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        copied=tag.getBoolean("Transcribed");
        close();
    }
    @Override protected net.minecraft.sounds.SoundEvent getAmbientSound() {return null;}
    @Override protected net.minecraft.sounds.SoundEvent getHurtSound(DamageSource s) {return null;}
    @Override protected net.minecraft.sounds.SoundEvent getDeathSound() {return null;}
    @Override public boolean hurt(DamageSource source,float amount) {
        if(!super.hurt(source,amount))return false;
        if(!level().isClientSide)close();
        return true;
    }
    int study(){return study;}
    void preview(int n){if(!isAddedToLevel())study=n;}
    int owner(){return entityData.get(OWNER);}
    boolean replying(){return study<0?entityData.get(RETURN):study==2;}
    double heading(){return Math.atan2(getX(),getZ());}
    Vec3 view() {
        double a=heading();
        return getBoundingBox().getCenter().add(HORIZON*Math.sin(a),RISE,HORIZON*Math.cos(a));
    }
    static Component compass(Vec3 v) {
        int i=Math.floorMod((int)Math.round(Math.atan2(v.x,-v.z)*4/Math.PI),8);
        return Component.translatable("message.miststar.crystal_soul.wind."+i);
    }
    private static void tell(Player p,String key,Object... a) {
        p.displayClientMessage(Component.translatable("message.miststar.crystal_soul."+key,a),true);
    }
    static boolean clear(Level w,Player p,Vec3 end) {
        var eye=p.getEyePosition();
        return CanopyFanbackGiant.loaded(w,new AABB(eye,end).inflate(.01)) &&
                w.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.ANY,p)).getType()==HitResult.Type.MISS;
    }
    boolean local(Player p,double range) {
        return isAlive() && isAddedToLevel() && level()==p.level() && p.isAlive() && !p.isRemoved() && !p.isSpectator() &&
                !isInvisibleTo(p) && distanceToSqr(p)<=range*range && clear(level(),p,getBoundingBox().getCenter());
    }
    void close() {
        caller=null;
        aligned=timer=0;
        repair=false;
        entityData.set(OWNER,-1);
        entityData.set(RETURN,false);
    }
    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand) {
        var held=p.getItemInHand(hand);
        if(hand!=InteractionHand.MAIN_HAND || !held.isEmpty() && !held.is(Wildlife.get(DROP)) && !(p.isShiftKeyDown() && owner()==p.getId()))return InteractionResult.PASS;
        if (!local(p,3.5) || isNoAi())return InteractionResult.FAIL;
        if (level().isClientSide)return InteractionResult.SUCCESS;
        if (caller!=null) {
            if (caller.equals(p.getUUID()) && p.isShiftKeyDown()) {
                close();
                tell(p,"ended");
            } else if(caller.equals(p.getUUID()))tell(p,"look",compass(view().subtract(p.position())));
            else tell(p,"busy");
            return InteractionResult.CONSUME;
        }
        if (p.isShiftKeyDown()) return InteractionResult.PASS;
        if(!level().getEntitiesOfClass(CrystalSoul.class,p.getBoundingBox().inflate(12),m->p.getUUID().equals(m.caller)).isEmpty()) {
            tell(p,"busy");
            return InteractionResult.FAIL;
        }
        if(!clear(level(),p,view())) {
            tell(p,"blocked");
            return InteractionResult.FAIL;
        }
        caller=p.getUUID();
        repair=!held.isEmpty();
        aligned=timer=0;
        entityData.set(OWNER,p.getId());
        tell(p,"look",compass(view().subtract(p.position())));
        return InteractionResult.CONSUME;
    }
    void exchange(ServerLevel w) {
        if (caller==null) return;
        if (!(w.getEntity(caller) instanceof ServerPlayer p) || p.getId()!=owner() || !local(p,7) || isNoAi()) {close();return;}
        if (replying()) {
            if (++timer>=FADE)close();
            return;
        }
        var held=p.getMainHandItem();
        if ((repair?!held.is(Wildlife.get(DROP)):!held.isEmpty()) || ++timer>=TIMEOUT) {
            close();
            tell(p,"ended");
            return;
        }
        var target=view();
        var aim=target.subtract(p.getEyePosition()).normalize();
        if (p.getLookAngle().dot(aim)<.995 || !clear(w,p,target)) {
            aligned=0;
            return;
        }
        if (++aligned<HOLD)return;
        entityData.set(RETURN,true);
        timer=0;
        if (!copied || repair) {
            if (repair)held.consume(1,p);
            copied=true;
            p.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(CODEX)));
            Survey.inventory(p);
        }
        Wildlife.award(p,"beyond_the_heat");
        tell(p,"reply");
    }
    @Override public void tick() {
        super.tick();
        if(level() instanceof ServerLevel w && isAlive())exchange(w);
    }
    static final class Transcript extends Item {
        Transcript(){super(new Item.Properties());}
        static CrystalSoul find(Player p) {
            return p.level().getEntitiesOfClass(CrystalSoul.class,p.getBoundingBox().inflate(36),m->m.local(p,36)).stream()
                    .min(Comparator.comparingDouble((CrystalSoul m)->m.distanceToSqr(p)).thenComparingInt(Entity::getId)).orElse(null);
        }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player p,InteractionHand hand) {
            if(!w.isClientSide && !p.isSpectator()) {
                var target=find(p);
                if(target==null) tell(p,"lost");
                else tell(p,"bearing",compass(target.position().subtract(p.position())));
            }
            return InteractionResultHolder.sidedSuccess(p.getItemInHand(hand),w.isClientSide);
        }
    }
}
