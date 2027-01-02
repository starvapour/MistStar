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
import net.minecraft.core.particles.DustParticleOptions;
import org.joml.Vector3f;

/** Ch. 1533 and 1546. An anonymous crew member meets visitors across a sealed window. */
final class CranialDome extends PathfinderMob {
    static final String ID="cranial_dome_folk", DROP=ID+"_gravity_plate";
    static final float WIDTH=1.9375f, HEIGHT=2.875f, EYE=1.56f;
    static final double CABIN_G=.0008, IMPULSE=.029;
    static final int WATCH=0,TAP=1,RETREAT=2,OFFER=3,SENT=4;
    static DeferredHolder<EntityType<?>, EntityType<CranialDome>> TYPE;
    private static final EntityDataAccessor<Byte> STATE=SynchedEntityData.defineId(CranialDome.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> MOTION=SynchedEntityData.defineId(CranialDome.class,EntityDataSerializers.INT);
    private int life=6000,study=-1,waiting,away,clear,knock;
    private double altitude,velocity=IMPULSE,depth,dz;
    private int previous=2048<<12;
    private UUID partner;
    static void register() {
        TYPE=Wildlife.animal(ID,CranialDome::new,WIDTH,HEIGHT,
                ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,22).add(Attributes.MOVEMENT_SPEED,0));
        Wildlife.item(DROP,ComparatorPlate::new);
    }
    CranialDome(EntityType<? extends CranialDome> type,Level w) { super(type,w); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(STATE,(byte)WATCH);
        b.define(MOTION,2048<<12);
    }
    static boolean habitat(EntityType<CranialDome> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource rng) {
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
    @Override protected boolean shouldDropLoot() { return !sent() && super.shouldDropLoot(); }
    @Override public boolean canBeCollidedWith() { return isAlive(); }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public void travel(Vec3 input) {
        if (isEffectiveAi()) super.travel(Vec3.ZERO);
    }
    boolean sent() { return state()==SENT; }
    int state() { return entityData.get(STATE); }
    private void state(int n) { entityData.set(STATE,(byte)n); }
    private int motion() { return entityData.get(MOTION); }
    private float sample(int bits,int mask,float f) {
        int a=(previous>>>bits)&mask,b=(motion()>>>bits)&mask;
        return a+f*(b-a);
    }
    float rise(float partial) {
        if (study>=0) {
            double t=(tickCount%72)+partial;
            return (float)(5.5+16*(IMPULSE*t-CABIN_G*t*(t+1)/2));
        }
        return 5.5f+sample(0,4095,partial)/256;
    }
    float offset(float partial) {
        return study<0?(sample(12,4095,partial)-2048)/512:study==0?0:study==1?2:-2.15f;
    }
    float tap(float partial) {
        if (study>=0) return study==1?stroke(tickCount+partial):0;
        return sample(24,255,partial)/255;
    }
    private static float stroke(float tick) {
        return Math.max(0,1-Math.abs(tick%16-8)/4);
    }
    void preview(int form) {
        if (isAddedToLevel()) return;
        study=form;
        state(form==1?TAP:form==2?OFFER:WATCH);
    }
    private void sendMotion(float touch) {
        int dy=(int)Math.round(altitude*4096);
        int z=2048+(int)Math.round(depth*512);
        entityData.set(MOTION,dy|(z<<12)|(Math.round(touch*255)<<24));
    }
    // Chamber acceleration is in blocks per tick squared. The carrier remains subject to world gravity.
    private void integrate() {
        velocity-=CABIN_G;
        altitude+=velocity;
        if (altitude<=0) { altitude=0; velocity=IMPULSE; }
        double goal=state()==TAP?2:state()>=RETREAT?-2.15:0;
        dz=.68*dz+(goal-depth)*.064;
        depth+=dz;
        if (depth>=2 || depth<=-2.15 || Math.abs(goal-depth)<.012) {
            depth=Math.clamp(depth,-2.15,2);
            if (Math.abs(goal-depth)<.012) depth=goal;
            dz=0;
        }
        boolean atGlass=state()==TAP && depth==2;
        if (atGlass) knock++;
        else knock=0;
        sendMotion(atGlass?stroke(knock):0);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("CabinLife",life);
        tag.putBoolean("CabinSent",sent());
        tag.putDouble("CabinAltitude",altitude);
        tag.putDouble("CabinVelocity",velocity);
        tag.putDouble("CabinDepth",depth);
        tag.putDouble("CabinDepthSpeed",dz);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        state(tag.getBoolean("CabinSent")?SENT:WATCH);
        int max=sent()?140:6000;
        life=tag.contains("CabinLife")?Math.clamp(tag.getInt("CabinLife"),1,max):max;
        altitude=tag.getDouble("CabinAltitude");
        velocity=tag.contains("CabinVelocity")?tag.getDouble("CabinVelocity"):IMPULSE;
        depth=tag.getDouble("CabinDepth");
        dz=tag.getDouble("CabinDepthSpeed");
        partner=null;
        sendMotion(0);
        previous=motion();
    }
    private static void say(Player p,String key,Object... args) {
        p.displayClientMessage(Component.translatable("message.miststar.cranial_dome."+key,args),true);
    }
    private boolean visible(Player p) {
        return p!=null && p.isAlive() && p.level()==level() && !p.isSpectator()
                && p.distanceToSqr(this)<=49 && p.hasLineOfSight(this) && hasLineOfSight(p);
    }
    private void release() {
        state(WATCH);
        partner=null;
        clear=waiting=away=knock=0;
    }
    private int shy;
    @Override public boolean hurt(DamageSource hit,float amount) {
        if (!super.hurt(hit,amount)) return false;
        if (isAlive() && isEffectiveAi() && !sent()) {
            release();
            state(RETREAT);
            shy=80;
        }
        return true;
    }
    @Override public void tick() {
        previous=motion();
        super.tick();
        if (!isAlive() || !(level() instanceof ServerLevel w)) return;
        if (--life<=0) { discard(); return; }
        if (isNoAi()) return;
        integrate();
        if (shy>0 && --shy==0) release();
        if (partner==null || sent()) return;
        var caller=w.getPlayerByUUID(partner);
        if (++waiting>=600) { release(); return; }
        if (!visible(caller)) {
            clear=0;
            if (++away>=80) release();
            return;
        }
        away=0;
        float yaw=(float)Math.toDegrees(Math.atan2(getX()-caller.getX(),caller.getZ()-getZ()));
        setYRot(net.minecraft.util.Mth.approachDegrees(getYRot(),yaw,12));
        if (state()==TAP) {
            clear=knock>=8 && distanceToSqr(caller)>=12.25?clear+1:0;
            if (clear>=20) state(RETREAT);
        } else if (state()==RETREAT && depth<=-2.1) {
            state(OFFER);
            say(caller,"return");
        }
    }
    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand) {
        if (!isAlive() || sent() || shy>0 || isNoAi() || !visible(p) || p.distanceToSqr(this)>20.25) return InteractionResult.FAIL;
        if (!p.getItemInHand(hand).isEmpty()) {
            if (!level().isClientSide) say(p,"empty");
            return InteractionResult.FAIL;
        }
        if (level() instanceof ServerLevel) {
            if (partner!=null && !partner.equals(p.getUUID())) {
                say(p,"busy");
                return InteractionResult.FAIL;
            }
            if (state()==WATCH) {
                if (distanceToSqr(p)>9) {
                    say(p,"approach");
                    return InteractionResult.CONSUME;
                }
                partner=p.getUUID();
                state(TAP);
            }
            if (state()!=OFFER) {
                say(p,state()==RETREAT?"wait":"back");
                return InteractionResult.CONSUME;
            }
            var plate=new ItemStack(Wildlife.get(DROP));
            var tag=new CompoundTag();
            tag.putBoolean("CabinGift",true);
            plate.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
            state(SENT);
            partner=null;
            life=140;
            p.setItemInHand(hand,plate);
            say(p,"given");
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    static double descent(double gravity,int t) {
        return Math.clamp(gravity*t*(t+1)/2,-1,1);
    }
    private static final class ComparatorPlate extends Item {
        private static final DustParticleOptions ICE=new DustParticleOptions(new Vector3f(.32f,.88f,1),.5f);
        private static final DustParticleOptions GOLD=new DustParticleOptions(new Vector3f(1,.64f,.24f),.5f);
        ComparatorPlate() { super(new Item.Properties().stacksTo(1)); }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player p,InteractionHand hand) {
            var stack=p.getItemInHand(hand);
            if (p.isSpectator()) return InteractionResultHolder.pass(stack);
            p.startUsingItem(hand);
            return InteractionResultHolder.consume(stack);
        }
        @Override public int getUseDuration(ItemStack s,LivingEntity user) { return 51; }
        @Override public void onUseTick(Level level,LivingEntity user,ItemStack s,int remaining) {
            if (!(level instanceof ServerLevel w) || !(user instanceof ServerPlayer p) || p.isSpectator()
                    || !p.isUsingItem() || p.getItemInHand(p.getUsedItemHand())!=s) return;
            var eye=p.getEyePosition();
            var top=eye.add(Vec3.directionFromRotation(0,p.getYRot()).scale(1.35)).add(0,-.06,0);
            var side=Vec3.directionFromRotation(0,p.getYRot()+90).scale(.21);
            int t=getUseDuration(s,p)-remaining;
            int seen=0;
            for (int i=0;i<2;i++) {
                double dy=descent(i==0?CABIN_G:p.getGravity(),t);
                var spot=top.add(side.scale(i==0?-1:1)).add(0,-dy,0);
                if (!w.hasChunkAt(BlockPos.containing(spot)) || w.clip(new ClipContext(eye,spot,
                        ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,p)).getType()!=HitResult.Type.MISS) continue;
                seen++;
                w.sendParticles(p,i==0?ICE:GOLD,true,spot.x,spot.y,spot.z,1,0,0,0,0);
            }
            if (t%10==0) say(p,"read",Math.round(p.getGravity()/CABIN_G*100)/100.);
            if (t==50 && seen==2 && s.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getBoolean("CabinGift"))
                Wildlife.award(p,"room_to_drift");
        }
    }
}
