package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class CityFerry extends Entity {
    static final DeferredHolder<EntityType<?>, EntityType<CityFerry>> TYPE=Miststar.ENTITIES.register("city_ferry",()->
            EntityType.Builder.<CityFerry>of(CityFerry::new,MobCategory.MISC).sized(1.875f,2.4375f)
                    .noSummon().clientTrackingRange(6).updateInterval(2).setShouldReceiveVelocityUpdates(false).build("miststar:city_ferry"));
    private static final EntityDataAccessor<Byte> FLAGS=SynchedEntityData.defineId(CityFerry.class,EntityDataSerializers.BYTE);
    private static final int DEEP=1,SAILING=2,WAITING=4,PAUSED=8;
    private BlockPos from=BlockPos.ZERO,to=BlockPos.ZERO;
    private Direction forward=Direction.NORTH;
    private long readyAt;
    private Vec3 landing,target;
    private float targetYaw,damage;
    private int steps;

    static void register() {}
    CityFerry(EntityType<? extends CityFerry> type,Level w) {
        super(type,w);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) { data.define(FLAGS,(byte)0); }
    boolean deep() { return (entityData.get(FLAGS)&DEEP)!=0; }
    boolean sailing() { return (entityData.get(FLAGS)&SAILING)!=0; }
    boolean waiting() { return (entityData.get(FLAGS)&WAITING)!=0; }
    private boolean paused() { return (entityData.get(FLAGS)&PAUSED)!=0; }
    private void route(BlockPos start,BlockPos end,int flags) {
        from=start.immutable();
        to=end.immutable();
        forward=Direction.getNearest(to.getX()-from.getX(),0,to.getZ()-from.getZ());
        entityData.set(FLAGS,(byte)flags);
        setYRot(forward.toYRot());
    }
    private void berth(BlockPos start,BlockPos end,int flags) {
        route(start,end,flags);
        setPos(Vec3.atBottomCenterOf(start));
        setOldPosAndRot();
    }
    static boolean place(WorldGenLevel w,BlockPos start,BlockPos end,boolean underwater) {
        var dock=TYPE.get().create(w.getLevel());
        dock.berth(start,end,underwater?DEEP:0);
        return w.addFreshEntity(dock);
    }
    @Override protected void addAdditionalSaveData(CompoundTag t) {
        t.putLong("From",from.asLong());
        t.putLong("To",to.asLong());
        t.putByte("FerryFlags",entityData.get(FLAGS));
        t.putLong("ReadyAt",readyAt);
        t.putFloat("HullDamage",damage);
    }
    @Override protected void readAdditionalSaveData(CompoundTag t) {
        route(BlockPos.of(t.getLong("From")),BlockPos.of(t.getLong("To")),t.getByte("FerryFlags"));
        readyAt=t.getLong("ReadyAt");
        damage=t.getFloat("HullDamage");
        reapplyPosition();
    }
    @Override protected AABB makeBoundingBox() {
        boolean eastWest=Direction.fromYRot(getYRot()).getAxis()==Direction.Axis.X;
        double x=eastWest?2.1875:.9375,z=eastWest?.9375:2.1875;
        return new AABB(getX()-x,getY()-.1875,getZ()-z,getX()+x,getY()+2.4375,getZ()+z);
    }
    @Override public boolean canUsePortal(boolean passengers) { return false; }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public boolean dismountsUnderwater() { return false; }
    @Override public boolean isPickable() { return isAlive() && !waiting(); }
    @Override public boolean isAttackable() { return isPickable(); }
    @Override protected boolean canAddPassenger(Entity rider) { return sailing() && !isVehicle() && rider instanceof Player; }
    @Override public Vec3 getPassengerRidingPosition(Entity rider) { return position().add(0,.3125,0); }
    @Override public Vec3 getDismountLocationForPassenger(LivingEntity rider) { return landing!=null?landing:position(); }

    private void closeBerth(int ticks) {
        readyAt=level().getGameTime()+ticks;
        entityData.set(FLAGS,(byte)(entityData.get(FLAGS)|WAITING));
        damage=0;
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if(!isPickable() || isInvulnerableTo(source) || amount<=0 || !(source.getEntity() instanceof Player player)
                || player.isSpectator()) return false;
        if(getFirstPassenger() instanceof Player p && p!=player && !player.canHarmPlayer(p)) return false;
        if(level().isClientSide) return true;
        damage+=amount;
        markHurt();
        gameEvent(GameEvent.ENTITY_DAMAGE,player);
        if(damage<12) {
            playSound(deep()?SoundEvents.COPPER_HIT:SoundEvents.WOOD_HIT,1,1);
            return true;
        }
        // 损坏的公船不掉出载具，航行中损毁时只在当前位置离船
        playSound(deep()?SoundEvents.COPPER_BREAK:SoundEvents.WOOD_BREAK,1,1);
        if(player instanceof ServerPlayer attacker)
            CityProperty.report(attacker,blockPosition(),CityWorld.at(attacker.serverLevel(),blockPosition()),false);
        if(sailing()) {
            ejectPassengers();
            discard();
        } else closeBerth(600);
        return true;
    }

    @Override public InteractionResult interact(Player player,InteractionHand hand) {
        if(hand!=InteractionHand.MAIN_HAND || waiting() || sailing() || player.isPassenger()
                || player.isSpectator() || player.isShiftKeyDown()) return InteractionResult.PASS;
        if(level().isClientSide) return InteractionResult.SUCCESS;
        if(!player.canInteractWithEntity(this,0) || !player.hasLineOfSight(this)) return InteractionResult.FAIL;
        var fare=deep()?Miststar.BLUE_COIN.get():Miststar.WHITE_COIN.get();
        var held=player.getMainHandItem();
        if(!held.is(fare)) {
            player.displayClientMessage(Component.translatable("message.miststar.city_ferry.fare",fare.getDescription()),true);
            return InteractionResult.CONSUME;
        }
        // 泊位留在原区块，乘客带着实际行船沿途加载
        var boat=TYPE.get().create(level());
        boat.berth(from,to,entityData.get(FLAGS)|SAILING);
        boat.damage=damage;
        if(!boat.clear(boat.course(boat.speed())) || !level().addFreshEntity(boat) || !player.startRiding(boat)) {
            boat.discard();
            player.displayClientMessage(Component.translatable("message.miststar.city_ferry.blocked"),true);
            return InteractionResult.FAIL;
        }
        // 成功登船后再关闭泊位和收款，副手和重复交互不会进入下一班
        closeBerth(60);
        held.consume(1,player);
        return InteractionResult.CONSUME;
    }

    private double speed() { return deep()?.5:.36; }
    private Vec3 course(double distance) {
        // 用两端坐标确定船首及右舷，城市转向时航道随之转动
        return Vec3.atBottomCenterOf(from).relative(forward,distance)
                .relative(forward.getClockWise(),1.2*Math.min(1,distance/2.5));
    }
    private boolean loaded(AABB box) {
        var bounds=box.inflate(1);
        return level().getWorldBorder().isWithinBounds(box)
                && level().hasChunksAt(BlockPos.containing(bounds.minX,bounds.minY,bounds.minZ),
                        BlockPos.containing(bounds.maxX,bounds.maxY,bounds.maxZ));
    }
    private boolean occupied(AABB box) {
        return !level().getEntitiesOfClass(CityFerry.class,box,b->b!=this && b.sailing()).isEmpty();
    }
    private boolean clear(Vec3 next) {
        var span=getBoundingBox().expandTowards(next.subtract(position()));
        if(!loaded(span) || !level().noBlockCollision(this,span) || occupied(span)) return false;
        var water=BlockPos.containing(next);
        if(deep()) return level().isWaterAt(water) && level().isWaterAt(water.above());
        return level().isWaterAt(water.below()) && level().isEmptyBlock(water);
    }
    private Vec3 findLanding(Player rider) {
        // 只在船侧检查相邻的码头踏面或水中出口，不能隔墙离船
        var center=to.relative(forward.getOpposite(),7);
        for(var side:new Direction[]{forward.getClockWise(),forward.getCounterClockWise()}) {
            var feet=deep()?center.relative(side,2):center.relative(side,3).above();
            var point=Vec3.atBottomCenterOf(feet);
            var body=rider.getDimensions(Pose.STANDING).makeBoundingBox(point);
            if(!loaded(body) || !level().noCollision(rider,body)) continue;
            if(deep()) {
                if(!level().isWaterAt(feet) || !level().isWaterAt(feet.above())) continue;
            } else if(!level().getBlockState(feet.below()).isFaceSturdy(level(),feet.below(),Direction.UP)) continue;
            if(level().clip(new ClipContext(position().add(0,1.25,0),point.add(0,.75,0),
                    ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,rider)).getType()==HitResult.Type.MISS) return point;
        }
        return null;
    }
    private void pause(Player rider) {
        if(!paused()) rider.displayClientMessage(Component.translatable("message.miststar.city_ferry.paused"),true);
        entityData.set(FLAGS,(byte)(entityData.get(FLAGS)|PAUSED));
    }
    private void sail(Player rider) {
        if(deep()) rider.setAirSupply(rider.getMaxAirSupply());
        if(paused() && tickCount%10!=0) return;
        // 从船身实际位置恢复航程，停在对向泊位之前以让开出发船
        double progress=position().subtract(Vec3.atBottomCenterOf(from)).dot(Vec3.atLowerCornerOf(forward.getNormal()));
        double end=from.distManhattan(to)-7;
        if(progress<end-1e-5) {
            var next=course(Math.min(end,progress+speed()));
            if(!clear(next)) { pause(rider); return; }
            entityData.set(FLAGS,(byte)(entityData.get(FLAGS)&~PAUSED));
            move(MoverType.SELF,next.subtract(position()));
            return;
        }
        landing=findLanding(rider);
        if(landing==null) { pause(rider); return; }
        rider.stopRiding();
        landing=null;
        if(rider.getVehicle()==this) { pause(rider); return; }
        if(rider instanceof ServerPlayer) Wildlife.award(rider,"city_crossing");
        discard();
    }
    @Override public void tick() {
        if(firstTick && level().isClientSide) reapplyPosition();
        if(sailing() || firstTick) super.tick();
        if(level().isClientSide) { animate(); return; }
        if(!sailing()) {
            if(waiting() && level().getGameTime()>=readyAt) {
                if(occupied(getBoundingBox())) readyAt=level().getGameTime()+20;
                else entityData.set(FLAGS,(byte)(entityData.get(FLAGS)&~WAITING));
            }
            return;
        }
        if(getFirstPassenger() instanceof Player rider) sail(rider);
        else if(tickCount>5) discard();
    }
    @Override public void lerpTo(double x,double y,double z,float yaw,float pitch,int count) {
        target=new Vec3(x,y,z);
        targetYaw=yaw;
        steps=Math.max(1,count);
    }
    private void animate() {
        if(steps>0) lerpPositionAndRotationStep(steps--,target.x,target.y,target.z,targetYaw,0);
        if(!sailing() || paused() || tickCount%3!=0) return;
        var aft=Direction.fromYRot(getYRot()).getOpposite();
        for(int side:new int[]{-1,1}) {
            var p=position().relative(aft,2.05).relative(aft.getClockWise(),side*.47);
            level().addParticle(deep()?ParticleTypes.BUBBLE:ParticleTypes.SPLASH,p.x,p.y+(deep()?.62:0),p.z,
                    aft.getStepX()*.05,.025,aft.getStepZ()*.05);
        }
    }
}
