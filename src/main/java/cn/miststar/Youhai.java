package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.tags.FluidTags;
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

/** 第 1356 章，海水里的路人。湿舱不把水方块带进往世星茧。 */
final class Youhai extends FlyingMob {
    static final String ID="youhai_folk",DROP="youhai_luminous_knot",CHART="youhai_sounding_card";
    static final float WIDTH=1.9375f,HEIGHT=1.8125f,EYE=1.03f;
    static final int STAY=3600,GREETING=48,RETREAT=48;
    static DeferredHolder<EntityType<?>, EntityType<Youhai>> TYPE;
    private static final EntityDataAccessor<Integer> POSE=SynchedEntityData.defineId(Youhai.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> START=SynchedEntityData.defineId(Youhai.class,EntityDataSerializers.LONG);
    private int remaining=STAY,elapsed,recoil,sample=-1;
    private boolean charted;
    private java.util.UUID listener;

    static void register() {
        TYPE=Wildlife.animal(ID,Youhai::new,WIDTH,HEIGHT,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,12).add(Attributes.MOVEMENT_SPEED,.01));
        Wildlife.item(DROP,()->new GlowInkSacItem(new Item.Properties()));
        Wildlife.item(CHART,SoundingCard::new);
    }
    Youhai(EntityType<? extends Youhai> type,Level w) {
        super(type,w);
        setNoGravity(true);
        setSilent(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(POSE,0);
        b.define(START,0L);
    }
    static boolean room(ServerLevelAccessor w,BlockPos p) {
        return w.getEntitiesOfClass(Youhai.class,new AABB(p).inflate(56),Entity::isAlive).size()<2;
    }
    static boolean habitat(EntityType<Youhai> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource rng) {
        var box=type.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(p));
        return CanopyFanbackGiant.allowed(why) && ShimmerMoteColony.air(w,box,null)
            && w.getEntitiesOfClass(LivingEntity.class,box,Entity::isAlive).isEmpty() && room(w,p);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor world && habitat(TYPE.get(),world,why,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {
        return super.checkSpawnObstruction(w) && ShimmerMoteColony.air(w,getBoundingBox(),this);
    }
    @Override public boolean canBeLeashed() {return false;}
    @Override public boolean removeWhenFarAway(double d) {return false;}
    @Override public boolean isPushable() {return false;}
    @Override protected boolean canAddPassenger(Entity e) {return false;}
    @Override protected boolean canRide(Entity e) {return false;}
    @Override protected void pushEntities() {}
    @Override public void travel(Vec3 v) {setDeltaMovement(Vec3.ZERO);}
    @Override protected MovementEmission getMovementEmission() {return MovementEmission.NONE;}
    @Override public boolean shouldRenderAtSqrDistance(double d) {return d<64*64;}

    @Override public void addAdditionalSaveData(CompoundTag n) {
        super.addAdditionalSaveData(n);
        n.putInt("YouhaiStay",remaining);
        n.putBoolean("YouhaiRecorded",charted);
    }
    @Override public void readAdditionalSaveData(CompoundTag n) {
        super.readAdditionalSaveData(n);
        charted=n.getBoolean("YouhaiRecorded");
        remaining=n.contains("YouhaiStay")?Math.clamp(n.getInt("YouhaiStay"),1,charted?120:STAY):STAY;
        reset();
        recoil=0;
        pose(0);
    }
    private void pose(int k) {
        if (entityData.get(POSE)==k)return;
        entityData.set(POSE,k);
        entityData.set(START,level().getGameTime());
    }
    int frame(float partial) {
        if (sample>=0)return Math.floorMod(tickCount/2,24);
        int k=entityData.get(POSE);
        long n=k==0?level().getGameTime()+getId()*7L:level().getGameTime()-entityData.get(START);
        return k*24+(k==0?Math.floorMod(n/2,24):Math.clamp(n/2,0,23));
    }
    void preview(int form) {if (!isAddedToLevel())sample=switch(form){case 1->35;case 2->57;default->6;};}
    boolean greeting(){return listener!=null;}
    boolean recorded(){return charted;}
    private void reset(){listener=null;elapsed=0;pose(0);}
    private boolean visible(Player p) {
        return p.isAlive() && !p.isSpectator() && p.level()==level() && p.distanceToSqr(this)<=16
              && p.hasLineOfSight(this) && !p.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS)
              && !p.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS);
    }
    private void turn(Player p) {
        float a=(float)-Math.toDegrees(Math.atan2(p.getX()-getX(),p.getZ()-getZ()));
        setYRot(a);setYBodyRot(a);setYHeadRot(a);
    }
    private static void hint(Player p,String key,Object... args) {
        p.displayClientMessage(Component.translatable("message.miststar.youhai."+key,args),true);
    }
    @Override public InteractionResult mobInteract(Player who,InteractionHand hand) {
        var held=who.getItemInHand(hand);
        if (hand!=InteractionHand.MAIN_HAND || (!held.isEmpty() && !held.is(Items.PAPER)))
            return super.mobInteract(who,hand);
        if (!isAlive() || !visible(who))return InteractionResult.PASS;
        if (!(who instanceof ServerPlayer p))return InteractionResult.SUCCESS;
        if (charted || remaining<=GREETING)hint(p,"leaving");
        else if (recoil>0 || greeting())hint(p,"busy");
        else if (held.isEmpty())hint(p,"paper");
        else {
            listener=p.getUUID();
            elapsed=0;
            turn(p);
            pose(1);
            hint(p,"still");
        }
        return InteractionResult.CONSUME;
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        boolean hit=super.hurt(source,amount);
        if (hit && isAlive() && !level().isClientSide) {
            reset();
            recoil=RETREAT;
            pose(2);
        }
        return hit;
    }
    @Override public void tick() {
        super.tick();
        if (isAlive() && level() instanceof ServerLevel w)advance(w);
    }
    void advance(ServerLevel w) {
        if (--remaining<=0){discard();return;}
        if (recoil>0) {
            if (--recoil==0)pose(0);
            return;
        }
        if (greeting()) {
            if (!(w.getPlayerByUUID(listener) instanceof ServerPlayer p) || !visible(p)
                    || !p.getMainHandItem().is(Items.PAPER)) {
                reset();
                return;
            }
            turn(p);
            if (++elapsed<GREETING)return;
            charted=true;
            remaining=Math.min(remaining,120);
            reset();
            p.getMainHandItem().consume(1,p);
            p.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(CHART)));
            Wildlife.award(p,"greeting_under_ice");
            hint(p,"done");
        } else if(tickCount%16==0) {
            var p=w.getNearestPlayer(getX(),getY(),getZ(),4,false);
            if(p!=null && visible(p))turn(p);
        }
    }
    /** 仅计算命中位置向下连续含水的格数，不读方块实体，不加载区块。 */
    static final class SoundingCard extends Item {
        static final int MAX=32;
        SoundingCard(){super(new Properties().stacksTo(1));}
        static int depth(Level w,BlockPos p) {
            if (!w.hasChunkAt(p) || !w.getWorldBorder().isWithinBounds(p))return 0;
            int count=0;
            for(;count<MAX;count++) {
                var q=p.below(count);
                if (w.isOutsideBuildHeight(q) || !w.getFluidState(q).is(FluidTags.WATER))break;
            }
            return count;
        }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player p,InteractionHand hand) {
            var card=p.getItemInHand(hand);
            if(p.isSpectator())return InteractionResultHolder.pass(card);
            var hit=getPlayerPOVHitResult(w,p,ClipContext.Fluid.ANY);
            if (hit.getType()!=HitResult.Type.BLOCK || !w.hasChunkAt(hit.getBlockPos())
                    || !w.mayInteract(p,hit.getBlockPos()) || !w.getFluidState(hit.getBlockPos()).is(FluidTags.WATER))
                return InteractionResultHolder.pass(card);
            if(!w.isClientSide) {
                int n=depth(w,hit.getBlockPos());
                if(n==0)return InteractionResultHolder.pass(card);
                hint(p,n==MAX?"deep":"depth",n);
                p.getCooldowns().addCooldown(this,12);
            }
            return InteractionResultHolder.sidedSuccess(card,w.isClientSide);
        }
    }
}
