package cn.miststar;

import com.mojang.serialization.Codec;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class BeakEwer extends Item {
    static final String ID="beak_ewer";
    private static final DeferredRegister.DataComponents DATA=DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE,"miststar");
    private static final DeferredHolder<DataComponentType<?>,DataComponentType<Integer>> WATER=DATA.registerComponentType(
            "ewer_water",b->b.persistent(Codec.intRange(1,3)).networkSynchronized(ByteBufCodecs.VAR_INT));
    private static final int FILL=10, FLIGHT=3;
    private static final Map<ServerPlayer,Action> active=new WeakHashMap<>();

    static void register(IEventBus bus) {
        DATA.register(bus);
        Wildlife.item(ID,BeakEwer::new);
        NeoForge.EVENT_BUS.addListener(BeakEwer::tick);
    }

    private BeakEwer() { super(new Properties().durability(120)); }

    static int stage(ItemStack stack) { return stack.getOrDefault(WATER.get(),0); }

    private static void water(ItemStack stack,int amount) {
        if (amount==0) stack.remove(WATER.get());
        else stack.set(WATER.get(),amount);
    }

    @Override public boolean isValidRepairItem(ItemStack stack,ItemStack material) { return material.is(Items.COPPER_INGOT); }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        lines.add(Component.translatable("hint.miststar.beak_ewer").withStyle(ChatFormatting.GRAY));
    }

    private static boolean fire(BlockState state) { return state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE); }

    private static BlockHitResult aim(Player player,ItemStack stack,boolean fill) {
        var w=player.level();
        var eye=player.getEyePosition();
        var end=eye.add(player.getLookAngle().scale(5));
        if (!CanopyFanbackGiant.loaded(w,new AABB(eye,end).inflate(.01))) return null;
        // 沿用原版逐格射线，只给没有实体碰撞的火焰补上整格命中范围
        var hit=w.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,
                fill ? ClipContext.Fluid.ANY : ClipContext.Fluid.NONE,player) {
            @Override public VoxelShape getBlockShape(BlockState state,BlockGetter world,BlockPos pos) {
                return fire(state) ? Shapes.block() : super.getBlockShape(state,world,pos);
            }
        });
        if (hit.getType()!=HitResult.Type.BLOCK) return null;
        var pos=hit.getBlockPos();
        var state=w.getBlockState(pos);
        boolean valid=fill ? state.is(Blocks.WATER_CAULDRON) || state.is(Blocks.WATER) && state.getFluidState().isSource()
                : fire(state) || CampfireBlock.isLitCampfire(state) || AbstractCandleBlock.isLit(state);
        if (!valid || !w.mayInteract(player,pos) || !player.mayUseItemAt(pos,hit.getDirection(),stack)) return null;
        return hit;
    }

    // 水量属于物品，瞄准与飞行只在当前玩家的这次使用期间保留
    private static final class Action {
        final ResourceKey<Level> dimension;
        final InteractionHand hand;
        final ItemStack stack;
        final BlockPos pos;
        final Block block;
        final int amount;
        int ticks;

        Action(ServerPlayer player,InteractionHand hand,BlockPos pos) {
            dimension=player.level().dimension();
            this.hand=hand;
            stack=player.getItemInHand(hand);
            this.pos=pos.immutable();
            block=player.level().getBlockState(pos).getBlock();
            amount=stage(stack);
        }

        BlockHitResult check(ServerPlayer p) {
            if (!p.isAlive() || p.isSpectator() || p.level().dimension()!=dimension || p.getItemInHand(hand)!=stack
                    || stage(stack)!=amount || p.isShiftKeyDown()!=(amount==0)
                    || p.getCooldowns().isOnCooldown(stack.getItem())) return null;
            var hit=aim(p,stack,amount==0);
            return hit!=null && hit.getBlockPos().equals(pos) && p.level().getBlockState(pos).is(block) ? hit : null;
        }
    }

    @Override public InteractionResult onItemUseFirst(ItemStack stack,UseOnContext context) {
        var player=context.getPlayer();
        return player==null ? InteractionResult.PASS : use(context.getLevel(),player,context.getHand()).getResult();
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        boolean fill=stage(stack)==0;
        if (player.isSpectator() || !player.isAlive() || player.isUsingItem() || player.getCooldowns().isOnCooldown(this)
                || player.isShiftKeyDown()!=fill) return InteractionResultHolder.pass(stack);
        var hit=aim(player,stack,fill);
        if (hit==null) return InteractionResultHolder.pass(stack);
        if (player instanceof ServerPlayer p && active.containsKey(p)) return InteractionResultHolder.fail(stack);
        if (fill) player.startUsingItem(hand);
        if (player instanceof ServerPlayer p && (!fill || p.isUsingItem()))
            active.put(p,new Action(p,hand,hit.getBlockPos()));
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
    }

    @Override public int getUseDuration(ItemStack stack,LivingEntity entity) { return stage(stack)==0 ? FILL : 0; }

    @Override public void onUseTick(Level level,LivingEntity user,ItemStack stack,int remaining) {
        if (!(user instanceof ServerPlayer p)) return;
        var a=active.get(p);
        if (a==null || a.amount!=0 || a.ticks!=FILL-remaining || a.check(p)==null) p.stopUsingItem();
        else a.ticks++;
    }

    @Override public void onStopUsing(ItemStack stack,LivingEntity user,int remaining) {
        if (user instanceof ServerPlayer p) active.remove(p);
    }

    @Override public ItemStack finishUsingItem(ItemStack stack,Level level,LivingEntity user) {
        if (!(user instanceof ServerPlayer p)) return stack;
        var a=active.remove(p);
        if (a==null || a.stack!=stack || a.ticks!=FILL || a.check(p)==null) return stack;
        if (a.block==Blocks.WATER_CAULDRON) {
            var before=level.getBlockState(a.pos);
            LayeredCauldronBlock.lowerFillLevel(before,level,a.pos);
            if (level.getBlockState(a.pos)==before) return stack;
        }
        water(stack,3);
        level.playSound(null,a.pos,SoundEvents.BOTTLE_FILL,SoundSource.PLAYERS,.65f,1.15f);
        level.gameEvent(p,GameEvent.FLUID_PICKUP,a.pos);
        return stack;
    }

    // 普通点按后分三刻送出水弧，每刻复查目标，直到水滴落下才结算
    private static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        var a=active.get(p);
        if (a==null) return;
        if (a.amount==0) {
            if (!p.isUsingItem() || p.getUseItem()!=a.stack) active.remove(p);
            return;
        }
        var hit=a.check(p);
        if (hit==null || !spray(p,a,hit.getLocation())) {
            active.remove(p);
            return;
        }
        if (++a.ticks<FLIGHT) return;
        active.remove(p);
        if (!extinguish(p,a.pos)) return;
        water(a.stack,a.amount-1);
        p.getCooldowns().addCooldown(a.stack.getItem(),8);
        a.stack.hurtAndBreak(1,p,LivingEntity.getSlotForHand(a.hand));
    }

    private static boolean spray(ServerPlayer player,Action a,Vec3 end) {
        var w=player.serverLevel();
        var arm=a.hand==InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        var side=Vec3.directionFromRotation(0,player.getYRot()+(arm==HumanoidArm.RIGHT ? 90 : -90));
        var start=player.getEyePosition().add(side.scale(.28)).add(0,-.25,0).add(player.getLookAngle().scale(.36));
        var last=start;
        double rise=start.distanceTo(end)*.23;
        for (int i=1;i<=FLIGHT;i++) {
            double t=(double)i/FLIGHT;
            var next=start.lerp(end,t).add(0,rise*t*(1-t),0);
            var hit=w.clip(new ClipContext(last,next,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player));
            if (hit.getType()==HitResult.Type.BLOCK && !hit.getBlockPos().equals(a.pos)) return false;
            if (i==a.ticks+1) for (int j=1;j<=4;j++) {
                var drop=last.lerp(next,j*.25);
                w.sendParticles(ParticleTypes.SPLASH,drop.x,drop.y,drop.z,1,.015,.015,.015,.01);
            }
            last=next;
        }
        return true;
    }

    private static int signal(ServerLevel w,BlockPos pos) {
        var state=w.getBlockState(pos);
        return state.is(Blocks.REDSTONE_WIRE) ? state.getValue(RedStoneWireBlock.POWER) : 0;
    }

    private static boolean extinguish(ServerPlayer p,BlockPos pos) {
        var w=p.serverLevel();
        var state=w.getBlockState(pos);
        if (fire(state)) return w.destroyBlock(pos,false,p);
        if (AbstractCandleBlock.isLit(state)) {
            AbstractCandleBlock.extinguish(p,state,w,pos);
            return w.getBlockState(pos).is(state.getBlock()) && !AbstractCandleBlock.isLit(w.getBlockState(pos));
        }
        if (!CampfireBlock.isLitCampfire(state)) return false;
        var directions=Direction.values();
        int[] before=new int[directions.length];
        for (var side:directions) before[side.ordinal()]=signal(w,pos.relative(side));
        w.levelEvent(null,1009,pos,0);
        CampfireBlock.dowse(p,w,pos,state);
        if (!w.setBlockAndUpdate(pos,state.setValue(CampfireBlock.LIT,false))) return false;
        boolean powered=false;
        for (var side:directions) {
            int power=before[side.ordinal()];
            if (power==0) continue;
            if (signal(w,pos.relative(side))!=power) return true;
            powered=true;
        }
        if (powered) Wildlife.award(p,ID);
        return true;
    }
}
