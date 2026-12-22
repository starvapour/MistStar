package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;

final class Timewheel extends PathfinderMob {
    static final String ID="timewheel_colony", SAMPLE=ID+"_observation", LIVE="living_timewheel";
    Timewheel(EntityType<? extends Timewheel> type,Level level) {
        super(type,level);
        setPersistenceRequired();
        setNoGravity(true);
        setNoAi(true);
    }
    // Minecraft 0 is sunrise. Count forward from midnight, one stripe per 1,500 ticks.
    static int phase(long dayTime) { return Math.floorMod(dayTime+6000L,24000); }
    static float visible(long dayTime) { return (12000-Math.abs(phase(dayTime)-12000))/1500f; }
    static String clock(long dayTime) {
        int minutes=phase(dayTime)*60/1000;
        return String.format(java.util.Locale.ROOT,"%02d:%02d",minutes/60,minutes%60);
    }
    @Override public boolean isPushable() { return false; }
    @Override public boolean isPushedByFluid() { return false; }
    @Override protected int decreaseAirSupply(int air) { return air; }
    @Override public void travel(Vec3 input) { setDeltaMovement(Vec3.ZERO); }

    static boolean support(Level world,BlockPos pos) {
        var below=pos.below();
        return world.getBlockState(below).isFaceSturdy(world,below,Direction.UP)
                && (world.isWaterAt(pos) || world.isEmptyBlock(pos));
    }
    @Override public void tick() {
        super.tick();
        if (!level().isClientSide && isAlive() && !isPassenger() && tickCount%10==0 && !support(level(),blockPosition())) {
            spawnAtLocation(Wildlife.get(LIVE));
            discard();
        }
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        if (!player.getItemInHand(hand).isEmpty()) return super.mobInteract(player,hand);
        if (!level().isClientSide && isAlive() && level().mayInteract(player,blockPosition())) {
            var item=new ItemStack(Wildlife.get(LIVE));
            if (!player.addItem(item)) player.drop(item,false);
            discard();
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    static final class LivingDisc extends Item {
        LivingDisc() { super(new Properties().stacksTo(1)); }
        @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
            if (!level.isClientSide) {
                var time=level.getDayTime();
                player.displayClientMessage(Component.translatable(phase(time)<12000?"timewheel.miststar.growing":"timewheel.miststar.fading",
                        clock(time),String.format(java.util.Locale.ROOT,"%.2f",visible(time))),true);
                Wildlife.award(player,"eight_marks");
            }
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand),level.isClientSide);
        }
        @Override public InteractionResult useOn(UseOnContext context) {
            if (!context.isSecondaryUseActive()) return InteractionResult.PASS;
            var world=context.getLevel();
            var player=context.getPlayer();
            var pos=context.getClickedPos().above();
            if (player==null || context.getClickedFace()!=Direction.UP || !world.mayInteract(player,pos)
                    || !player.mayUseItemAt(pos,Direction.UP,context.getItemInHand()) || !support(world,pos)) return InteractionResult.FAIL;
            var bounds=Wildlife.WHEEL.get().getSpawnAABB(pos.getX()+.5,pos.getY(),pos.getZ()+.5);
            if (!world.noCollision(bounds) || !world.getEntitiesOfClass(Timewheel.class,bounds).isEmpty()) return InteractionResult.FAIL;
            if (!world.isClientSide) {
                if (Wildlife.WHEEL.get().spawn((net.minecraft.server.level.ServerLevel)world,pos,MobSpawnType.EVENT)==null)
                    return InteractionResult.FAIL;
                context.getItemInHand().consume(1,player);
            }
            return InteractionResult.sidedSuccess(world.isClientSide);
        }
    }
}
