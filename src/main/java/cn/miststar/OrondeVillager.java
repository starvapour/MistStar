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

/** Ch. 1197–1199. One resident in a shore shell, not the messenger or the celestial framework. */
final class OrondeVillager extends PathfinderMob implements Specimen.Animated {
    static final String ID="oronde_villager", DROP=ID+"_observation";
    static final float WIDTH=1.9375f, HEIGHT=1.75f, EYE=1.465f, TRAVEL=.5625f;
    static final int RISE=24;
    static DeferredHolder<EntityType<?>, EntityType<OrondeVillager>> TYPE;
    private static final EntityDataAccessor<Byte> LIFT=SynchedEntityData.defineId(OrondeVillager.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> GIVEN=SynchedEntityData.defineId(OrondeVillager.class,EntityDataSerializers.BOOLEAN);
    private int lifetime=6000,study=-1,retreat;
    private float previous;
    private Player observer;
    static void register() {
        TYPE=Wildlife.animal(ID,OrondeVillager::new,WIDTH,HEIGHT,
                ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,24).add(Attributes.MOVEMENT_SPEED,.19));
        Wildlife.item(DROP,Gauge::new);
    }
    OrondeVillager(EntityType<? extends OrondeVillager> type,Level w) { super(type,w); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(LIFT,(byte)0);
        b.define(GIVEN,false);
    }
    int lift() { return entityData.get(LIFT); }
    boolean given() { return entityData.get(GIVEN); }
    int study() { return study; }
    float lift(float partial) {
        float f=(float)lift()/RISE;
        return Math.abs(previous-f)>.1f ? f : previous+partial*(f-previous);
    }
    void preview(int form) {
        if (isAddedToLevel()) return;
        study=form;
        entityData.set(LIFT,(byte)(form==2?RISE:0));
        previous=(float)lift()/RISE;
    }
    @Override public void previewTick(int tick) {
        int form=(tick/76)%2==1?2:0;
        study=form;
        previous=(float)lift()/RISE;
        int cur=lift(),target=form==2?RISE:0;
        entityData.set(LIFT,(byte)(cur+Integer.signum(target-cur)));
    }
    @Override protected EntityDimensions getDefaultDimensions(Pose pose) {
        float h=TRAVEL*lift()/RISE;
        return EntityDimensions.scalable(WIDTH,HEIGHT+h).withEyeHeight(EYE+h);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key==LIFT) refreshDimensions();
    }
    static boolean habitat(EntityType<OrondeVillager> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource rng) {
        if (!CanopyFanbackGiant.allowed(why) || !w.hasChunkAt(p)) return false;
        return site(w,type.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(p)),null,w.isWaterAt(p));
    }
    private static boolean site(LevelReader w,AABB box,Entity e,boolean water) {
        return site(w,box,e,water,false);
    }
    private static boolean site(LevelReader w,AABB box,Entity e,boolean water,boolean crossing) {
        var low=BlockPos.containing(box.minX,box.minY,box.minZ);
        var high=BlockPos.containing(Math.nextDown(box.maxX),Math.nextDown(box.maxY),Math.nextDown(box.maxZ));
        if (!w.hasChunksAt(low,high) || w.isOutsideBuildHeight(low) || w.isOutsideBuildHeight(high)
                || !w.getWorldBorder().isWithinBounds(low) || !w.getWorldBorder().isWithinBounds(high)
                || !w.noCollision(e,box)) return false;
        if (!water && (w.isOutsideBuildHeight(low.below()) || Math.abs(box.minY-low.getY())>.001)) return false;
        for (var q:BlockPos.betweenClosed(low,high)) {
            if (!w.getFluidState(q).isEmpty() && (!water && !crossing || !w.isWaterAt(q))) return false;
            if (q.getY()!=low.getY()) continue;
            if (crossing && w.isWaterAt(q)) continue;
            if (water && !crossing) {
                if (!w.isWaterAt(q)) return false;
            } else {
                if (w.isOutsideBuildHeight(q.below()) || Math.abs(box.minY-low.getY())>.001) return false;
                var floor=q.below();
                if (!w.getFluidState(floor).isEmpty() || !w.getBlockState(floor).isFaceSturdy(w,floor,Direction.UP)) return false;
            }
        }
        return true;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,why,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {
        return site(w,getBoundingBox(),this,w.isWaterAt(blockPosition())) && w.isUnobstructed(this);
    }
    @Override protected int decreaseAirSupply(int air) { return air; }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override protected void pushEntities() {}
    @Override public boolean canBeLeashed() { return false; }
    @Override public boolean removeWhenFarAway(double d) { return false; }
    @Override protected boolean shouldDropLoot() { return !given() && super.shouldDropLoot(); }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("OrondeVisit",lifetime);
        tag.putBoolean("OrondeGift",given());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(GIVEN,tag.getBoolean("OrondeGift"));
        int max=given()?160:6000;
        lifetime=tag.contains("OrondeVisit")?Math.clamp(tag.getInt("OrondeVisit"),1,max):max;
        // Never restore a tall collision box before checking the new surroundings.
        observer=null;
        entityData.set(LIFT,(byte)0);
    }
    boolean canRise() {
        var box=getBoundingBox();
        var full=box.setMaxY(box.minY+(HEIGHT+TRAVEL)*getScale());
        return !isPassenger() && !isVehicle() && site(level(),full,this,false)
                && level().getEntities(this,full,e->e instanceof LivingEntity && e.isAlive() && !e.isSpectator()).isEmpty();
    }
    private boolean visible(Player p) {
        return p!=null && p.level()==level() && !p.isRemoved() && p.isAlive() && !p.isSpectator()
                && distanceToSqr(p)<=49 && hasLineOfSight(p);
    }
    @Override public boolean hurt(DamageSource hit,float amount) {
        if (!super.hurt(hit,amount)) return false;
        if (isAlive() && isEffectiveAi()) {
            observer=null;
            retreat=80;
            var from=hit.getSourcePosition();
            if (from!=null) setYRot((float)Math.toDegrees(Math.atan2(from.x-getX(),getZ()-from.z)));
        }
        return true;
    }
    @Override public void tick() {
        previous=(float)lift()/RISE;
        super.tick();
        if (!isAlive() || !(level() instanceof ServerLevel w)) return;
        if (--lifetime<=0) { discard(); return; }
        if (retreat>0) retreat--;
        if (given() || isNoAi() || lifetime<=RISE || retreat>0) observer=null;
        else if (!visible(observer)) {
            observer=null;
            if ((tickCount+getId())%6==0) for (var player:w.players())
                if ((observer==null || distanceToSqr(player)<distanceToSqr(observer)) && visible(player)) observer=player;
        }
        if (observer!=null && lift()==0 && canRise()) {
            double dx=observer.getX()-getX(),dz=observer.getZ()-getZ();
            setYRot((float)Math.toDegrees(Math.atan2(-dx,dz)));
        }
        if (lift()==0 && observer==null) return;
        int next=!canRise()?0:observer!=null?Math.min(RISE,lift()+1):Math.max(0,lift()-1);
        if (next!=lift()) entityData.set(LIFT,(byte)next);
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi() || !(level() instanceof ServerLevel w)) return;
        var here=getBoundingBox();
        boolean wet=isInWaterOrBubble() || w.isWaterAt(blockPosition());
        if (!site(w,here,this,wet,true)) { super.travel(Vec3.ZERO); return; }
        setDeltaMovement(Vec3.ZERO);
        if (!wet) setOnGround(true);
        if (lift()>0 || (observer!=null && !wet && canRise())) return;
        int phase=retreat>0?1:(tickCount+getId())%120;
        if (phase>=(wet?80:42)) return;
        if (phase==0) setYRot(getYRot()+66+random.nextFloat()*97);
        var step=Vec3.directionFromRotation(0,getYRot()).scale(wet?.112:phase<12?.087:.052);
        if (w.dimension()==Cocoon.KEY && Math.hypot(getX()-.5+step.x,getZ()-.5+step.z)>24
                && (getX()-.5)*step.x+(getZ()-.5)*step.z>0) {
            setYRot((float)Math.toDegrees(Math.atan2(getX()-.5,.5-getZ())));
            return;
        }
        if (site(w,here.expandTowards(step),this,wet,true)) move(MoverType.SELF,step);
        else setYRot(getYRot()+105);
    }
    private static void say(Player p,String key,Object... args) {
        p.displayClientMessage(Component.translatable("message.miststar.oronde_villager."+key,args),true);
    }
    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand) {
        if (!isAlive() || isNoAi() || given() || lifetime<=RISE || retreat>0 || !visible(p)
                || p.distanceToSqr(this)>20.25 || !p.hasLineOfSight(this)) return InteractionResult.FAIL;
        if (!p.getItemInHand(hand).isEmpty()) {
            if (!level().isClientSide) say(p,"empty");
            return InteractionResult.FAIL;
        }
        if (level() instanceof ServerLevel) {
            if (!canRise()) { say(p,"low"); return InteractionResult.CONSUME; }
            if (lift()<RISE) {
                observer=p;
                say(p,"wait");
                return InteractionResult.CONSUME;
            }
            var gauge=new ItemStack(Wildlife.get(DROP));
            var tag=new CompoundTag();
            tag.putBoolean("OrondeGift",true);
            gauge.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
            entityData.set(GIVEN,true);
            observer=null;
            lifetime=160;
            p.setItemInHand(hand,gauge);
            say(p,"given");
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    static double clearance(Player p) {
        var box=p.getBoundingBox();
        double high=box.minY+8;
        var column=box.setMaxY(high).deflate(1e-6,0,1e-6);
        for (var shape:p.level().getBlockCollisions(p,column)) for (var part:shape.toAabbs())
            if (part.intersects(column)) high=Math.min(high,part.minY);
        return Math.max(0,high-box.minY);
    }
    private static final class Gauge extends Item {
        Gauge() { super(new Item.Properties().stacksTo(1)); }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player p,InteractionHand hand) {
            var stack=p.getItemInHand(hand);
            if (p.isSpectator()) return InteractionResultHolder.pass(stack);
            if (w instanceof ServerLevel) {
                double space=clearance(p);
                say(p,space>=8?"open":"read",String.format(java.util.Locale.ROOT,"%.2f",space));
                if (Math.abs(space-2)<1e-5 && stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY)
                        .copyTag().getBoolean("OrondeGift")) Wildlife.award(p,"just_above_the_brim");
                p.getCooldowns().addCooldown(this,8);
            }
            return InteractionResultHolder.sidedSuccess(stack,w.isClientSide);
        }
    }
}
