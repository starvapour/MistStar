package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.DeferredHolder;

@EventBusSubscriber(modid="miststar")
final class BoatLotus extends PathfinderMob {
    static final String ID="boat_lotus",DROP=ID+"_pad";
    static final DeferredHolder<EntityType<?>, EntityType<BoatLotus>> TYPE=Wildlife.animal(ID,BoatLotus::new,2.06f,.24f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,16).add(Attributes.ARMOR,6)
                    .add(Attributes.STEP_HEIGHT,0).add(Attributes.KNOCKBACK_RESISTANCE,.75));
    private Vec3 drift=Vec3.ZERO;

    private BoatLotus(EntityType<? extends BoatLotus> type,Level level) {
        super(type,level);
    }

    static void register() { Wildlife.item(DROP,Pad::new); }

    @SubscribeEvent public static void placements(RegisterSpawnPlacementsEvent event) {
        event.register(TYPE.get(),SpawnPlacementTypes.IN_WATER,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                BoatLotus::habitat,RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }

    static boolean habitat(EntityType<BoatLotus> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random) {
        if (!w.isWaterAt(p) || !w.isEmptyBlock(p.above()) || !w.canSeeSky(p.above())) return false;
        for (var q:BlockPos.betweenClosed(p.offset(-1,0,-1),p.offset(1,0,1)))
            if (!w.isWaterAt(q) || !w.isEmptyBlock(q.above())) return false;
        return w.getEntitiesOfClass(BoatLotus.class,new AABB(p).inflate(12)).isEmpty();
    }

    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public boolean checkSpawnObstruction(LevelReader w) { return w.isUnobstructed(this); }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public boolean dismountsUnderwater() { return false; }
    @Override protected int decreaseAirSupply(int air) { return air; }

    private static double surface(Level w,BlockPos p) {
        return p.getY()+w.getFluidState(p).getHeight(w,p)-.018;
    }

    @Override public void travel(Vec3 input) {
        var p=blockPosition();
        if (!level().isWaterAt(p)) {
            super.travel(input);
            return;
        }
        if (!isEffectiveAi()) return;
        var flow=level().getFluidState(p).getFlow(level(),p).multiply(1,0,1);
        // 优先按液体流向漂行，静水河段以微流模拟缓漂，碰岸后沿岸偏转
        if (flow.lengthSqr()>.001) drift=flow.normalize().scale(.065);
        else if (drift==Vec3.ZERO) drift=Vec3.directionFromRotation(0,getYRot()).scale(.027);
        else if (horizontalCollision) drift=drift.yRot(1.8f).normalize().scale(.027);
        else drift=drift.normalize().scale(.027);
        var motion=drift;
        var holder=getLeashHolder();
        if (holder!=null) {
            var tether=holder.position().subtract(position()).multiply(1,0,1);
            motion=tether.lengthSqr()>4?tether.normalize().scale(.085):Vec3.ZERO;
        }
        // 岸边不越过支撑水面，低矮障碍物下不将乘客拖进墙内
        var next=BlockPos.containing(position().add(motion));
        if (!level().isWaterAt(next) || isVehicle() && !level().noCollision(getFirstPassenger(),getFirstPassenger().getBoundingBox().move(motion))) {
            motion=Vec3.ZERO;
            drift=drift.yRot(1.8f);
        }
        double lift=level().isWaterAt(p.above())?.12:Math.clamp(surface(level(),p)-getY(),-.08,.12);
        var delta=motion.add(0,lift,0);
        setDeltaMovement(delta);
        move(MoverType.SELF,delta);
    }

    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        var held=player.getItemInHand(hand);
        if (!isAlive() || player.isSpectator() || isVehicle()
                || !level().isWaterAt(blockPosition()) || level().isWaterAt(blockPosition().above()))
            return super.mobInteract(player,hand);
        if (held.is(Items.SHEARS)) {
            if (getLeashData()!=null || isPassenger() || !player.mayBuild() || !level().mayInteract(player,blockPosition()))
                return InteractionResult.FAIL;
            if (!level().isClientSide) {
                held.hurtAndBreak(1,player,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
                player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(DROP)));
                playSound(net.minecraft.sounds.SoundEvents.SHEEP_SHEAR,.7f,.95f);
                discard();
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (!held.isEmpty() || player.isSecondaryUseActive()) return super.mobInteract(player,hand);
        if (!level().isClientSide) {
            if (!player.startRiding(this)) return InteractionResult.FAIL;
            Wildlife.award(player,"ride_lotus");
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    // 舟莲叶心顶面在 1.13 模型像素处。原版 positionRider 会自动扣除乘客自己的坐姿挂点。
    private static final Vec3 SEAT=new Vec3(0,1.13/16,0);
    @Override protected Vec3 getPassengerAttachmentPoint(Entity rider,EntityDimensions size,float scale) {
        return SEAT;
    }

    private static final class Pad extends Item {
        Pad() { super(new Item.Properties()); }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player player,InteractionHand hand) {
            var stack=player.getItemInHand(hand);
            if (PlantRemains.dried(stack)) return InteractionResultHolder.fail(stack);
            var hit=getPlayerPOVHitResult(w,player,ClipContext.Fluid.ANY);
            var p=hit.getBlockPos();
            if (hit.getType()!=HitResult.Type.BLOCK || !w.isWaterAt(p) || w.isWaterAt(p.above())) return InteractionResultHolder.pass(stack);
            if (!w.mayInteract(player,p) || !player.mayUseItemAt(p,hit.getDirection(),stack)) return InteractionResultHolder.fail(stack);
            if (w instanceof ServerLevel server) {
                var plant=TYPE.get().create(server);
                plant.moveTo(p.getX()+.5,surface(w,p),p.getZ()+.5,player.getYRot(),0);
                plant.setPersistenceRequired();
                if (!w.noCollision(plant) || !w.getEntities(plant,plant.getBoundingBox(),Entity::isPickable).isEmpty()
                        || !server.addFreshEntity(plant)) return InteractionResultHolder.fail(stack);
                stack.consume(1,player);
            }
            return InteractionResultHolder.sidedSuccess(stack,w.isClientSide);
        }
    }
}
