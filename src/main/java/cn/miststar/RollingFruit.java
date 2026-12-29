package cn.miststar;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.joml.Quaternionf;

final class RollingFruit extends Entity {
    static DeferredHolder<EntityType<?>,EntityType<RollingFruit>> TYPE;
    private static final EntityDataAccessor<ItemStack> FRUIT=SynchedEntityData.defineId(RollingFruit.class,EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Quaternionf> TURN=SynchedEntityData.defineId(RollingFruit.class,EntityDataSerializers.QUATERNION);
    private static final EntityDataAccessor<Optional<BlockPos>> REST=SynchedEntityData.defineId(RollingFruit.class,EntityDataSerializers.OPTIONAL_BLOCK_POS);
    private static final int SETTLE=26;
    private final Set<UUID> struck=new HashSet<>();
    private UUID owner;
    private Vec3 next;
    private Quaternionf previous=new Quaternionf(),current=new Quaternionf();
    private BlockPos destination;
    private Vec3 from,drift;
    private Quaternionf startingTurn;
    private int settling;

    static void register() {
        TYPE=Miststar.ENTITIES.register("rolling_fruit",()->EntityType.Builder.<RollingFruit>of(RollingFruit::new,MobCategory.MISC)
                .sized(.9375f,.9375f).noSummon().clientTrackingRange(6).updateInterval(1).build("miststar:rolling_fruit"));
    }

    private RollingFruit(EntityType<? extends RollingFruit> type,Level level) { super(type,level); }

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(FRUIT,ItemStack.EMPTY);
        b.define(TURN,new Quaternionf());
        b.define(REST,Optional.empty());
    }

    static boolean launch(Player player,ItemStack stack) {
        var level=player.level();
        var entity=new RollingFruit(TYPE.get(),level);
        var aim=player.getLookAngle();
        entity.setPos(player.getEyePosition().add(aim.scale(.15)).add(0,-.5,0));
        if (!level.noCollision(entity,entity.getBoundingBox())) return false;
        entity.setDeltaMovement(aim.scale(.34).add(0,.16,0));
        entity.owner=player.getUUID();
        entity.entityData.set(FRUIT,stack.copyWithCount(1));
        return level.addFreshEntity(entity);
    }

    ItemStack fruit() { return entityData.get(FRUIT); }
    boolean aligning() { return destination!=null; }
    Optional<BlockPos> restPosition() { return entityData.get(REST); }
    Quaternionf rotation(float partial) { return new Quaternionf(previous).slerp(current,partial); }

    @Override public boolean isPickable() { return isAlive(); }
    @Override public boolean canChangeDimensions(Level from,Level to) { return false; }
    @Override protected MovementEmission getMovementEmission() { return MovementEmission.NONE; }

    @Override public InteractionResult interact(Player player,InteractionHand hand) {
        if (isRemoved() || player.isSpectator()) return InteractionResult.PASS;
        if (!level().isClientSide) {
            if (!player.addItem(fruit().copy())) return InteractionResult.FAIL;
            discard();
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    private void drop() {
        if (isRemoved()) return;
        spawnAtLocation(fruit().copy());
        discard();
    }

    @Override public boolean hurt(DamageSource source,float amount) {
        if (amount<=0 || isInvulnerableTo(source)) return false;
        if (!level().isClientSide) drop();
        return true;
    }

    @Override public void lerpTo(double x,double y,double z,float yaw,float pitch,int steps) {
        next=new Vec3(x,y,z);
    }

    // 位置包和转角在同一刻取样，让客户端渲染按同一段路程插值
    @Override public void tick() {
        super.tick();
        if (isRemoved()) return;
        if (!(level() instanceof ServerLevel world)) {
            // 最后几毫米不足以触发原版位置包，终点单独同步到实际格心
            var rest=restPosition();
            if (rest.isPresent()) setPos(Vec3.atBottomCenterOf(rest.get()));
            else if (next!=null) setPos(next);
            previous=current;
            current=entityData.get(TURN);
            return;
        }
        if (getY()<world.getMinBuildHeight()) {
            var player=world.getPlayerByUUID(owner);
            if (player!=null) setPos(player.position());
            drop();
            return;
        }
        if (tickCount>300 || isInWaterOrBubble() || isInLava()) drop();
        else if (aligning()) settle(world);
        else roll(world);
    }

    private void roll(ServerLevel world) {
        var velocity=getDeltaMovement().add(0,-.074,0);
        var start=position();
        boolean landed=onGround();
        if (!world.hasChunkAt(BlockPos.containing(start.add(velocity)))) {
            drop();
            return;
        }
        move(MoverType.SELF,velocity);
        var step=position().subtract(start);
        double distance=step.horizontalDistance();
        // 半径半格，弧长等于实际行程，撞墙时只保留沿墙方向的转动
        if (distance>0) {
            var turn=new Quaternionf().rotationAxis((float)(distance*2),(float)(step.z/distance),0,(float)(-step.x/distance));
            entityData.set(TURN,turn.mul(entityData.get(TURN)).normalize());
        }
        var motion=getDeltaMovement();
        if (!onGround()) {
            setDeltaMovement(motion.x*.99,verticalCollision?0:velocity.y,motion.z*.99);
            return;
        }
        if (!landed && velocity.y<-.1)
            world.playSound(null,blockPosition(),SoundEvents.DEEPSLATE_PLACE,SoundSource.BLOCKS,.75f,.62f);
        if (distance>.025) strike(world,step);
        // 着地时吸收冲击，此后以较小的滚动阻力滑行
        double drag=landed?.965:Math.min(.965,.13/Math.max(distance,.001));
        setDeltaMovement(motion.x*drag,0,motion.z*drag);
        if (getDeltaMovement().horizontalDistance()<.024) {
            var target=BlockPos.containing(position().add(getDeltaMovement().scale(16)).add(0,.07,0));
            if (!supported(world,target)) target=BlockPos.containing(position().add(0,.07,0));
            if (!supported(world,target)) drop();
            else beginSettling(target);
        }
    }

    private void strike(ServerLevel world,Vec3 step) {
        Player player=world.getPlayerByUUID(owner);
        if (player==null) return;
        var swept=getBoundingBox().expandTowards(-step.x,0,-step.z);
        for (var victim:world.getEntitiesOfClass(LivingEntity.class,swept)) {
            if (victim==player || !victim.isAlive() || victim.isSpectator() || player.isAlliedTo(victim)
                    || victim instanceof Player other && !player.canHarmPlayer(other) || !struck.add(victim.getUUID())) continue;
            float before=victim.getHealth();
            if (victim.hurt(damageSources().thrown(this,player),1) && victim instanceof Player injured
                    && injured.getHealth()<before) Wildlife.award(injured,"rolling_fruit_hit");
        }
    }

    private boolean supported(ServerLevel world,BlockPos pos) {
        if (!world.hasChunkAt(pos) || !world.getWorldBorder().isWithinBounds(pos) || !world.isEmptyBlock(pos)) return false;
        var box=new AABB(pos);
        return !world.noCollision(this,box.deflate(.04).move(0,-.12,0))
                && world.getEntities(this,box,e->e.blocksBuilding && !e.isSpectator()).isEmpty();
    }

    private void beginSettling(BlockPos target) {
        destination=target;
        from=position();
        drift=getDeltaMovement().scale(SETTLE);
        startingTurn=entityData.get(TURN);
        setDeltaMovement(Vec3.ZERO);
    }

    private void settle(ServerLevel world) {
        if (!supported(world,destination)) {
            drop();
            return;
        }
        // 用进入收尾阶段的速度作起点切线，终点精确落在方块中心且速度为零
        if (++settling<=SETTLE) {
            float t=(float)settling/SETTLE;
            float amount=t*t*(3-2*t);
            var at=from.lerp(Vec3.atBottomCenterOf(destination),amount).add(drift.scale(t*(1-t)*(1-t)));
            if (!world.noCollision(this,getBoundingBox().move(at.subtract(position())))) {
                drop();
                return;
            }
            setPos(at);
            entityData.set(TURN,new Quaternionf(startingTurn).slerp(new Quaternionf(),amount));
            if (settling==SETTLE) entityData.set(REST,Optional.of(destination));
            return;
        }
        // 最后一帧停留数刻，让客户端在替换方块前完成姿态插值
        if (settling<SETTLE+3) return;
        var player=world.getPlayerByUUID(owner);
        var copy=fruit().copy();
        if (player!=null && !player.isSpectator() && player.mayBuild() && world.mayInteract(player,destination)
                && player.mayUseItemAt(destination,Direction.UP,copy)) {
            var hit=new BlockHitResult(Vec3.atBottomCenterOf(destination),Direction.UP,destination,false);
            copy.useOn(new UseOnContext(world,player,InteractionHand.MAIN_HAND,copy,hit));
            if (world.getBlockState(destination).is(((GiantFruit)fruit().getItem()).getBlock())) {
                // 常规区块更新可能比移除实体晚一刻。先通知正在跟踪果实的客户端，
                // 让它们能在实体消失时确认落点，区块网格上传前继续画最后一帧。
                world.getChunkSource().broadcast(this,new ClientboundBlockUpdatePacket(world,destination));
                discard();
                return;
            }
        }
        drop();
    }

    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        tag.put("Fruit",fruit().saveOptional(registryAccess()));
        tag.putUUID("Owner",owner);
        var turn=entityData.get(TURN);
        tag.putFloat("QX",turn.x);
        tag.putFloat("QY",turn.y);
        tag.putFloat("QZ",turn.z);
        tag.putFloat("QW",turn.w);
        var victims=new ListTag();
        for (var id:struck) victims.add(NbtUtils.createUUID(id));
        tag.put("Struck",victims);
        if (aligning()) tag.putLong("Target",destination.asLong());
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        var stack=ItemStack.parseOptional(registryAccess(),tag.getCompound("Fruit"));
        if (!(stack.getItem() instanceof GiantFruit) || !tag.hasUUID("Owner")) {
            discard();
            return;
        }
        entityData.set(FRUIT,stack.copyWithCount(1));
        owner=tag.getUUID("Owner");
        entityData.set(TURN,new Quaternionf(tag.getFloat("QX"),tag.getFloat("QY"),tag.getFloat("QZ"),tag.getFloat("QW")));
        for (Tag id:tag.getList("Struck",Tag.TAG_INT_ARRAY)) struck.add(NbtUtils.loadUUID(id));
        if (tag.contains("Target")) beginSettling(BlockPos.of(tag.getLong("Target")));
    }
}
