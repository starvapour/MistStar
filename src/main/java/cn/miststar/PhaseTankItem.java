package cn.miststar;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

final class PhaseTankItem extends BlockItem {
    private static final int VOLUME=FluidType.BUCKET_VOLUME;
    final boolean gas;
    final int tier;

    PhaseTankItem(PhaseTank block,boolean gas) {
        super(block,new Properties().stacksTo(1));
        this.gas=gas;
        this.tier=block.tier;
    }

    static boolean isGasTank(ItemStack stack) {
        return stack.getItem() instanceof PhaseTankItem tank && tank.gas;
    }

    static boolean locked(ItemStack stack) { return !stack.getOrDefault(PhaseTank.UNLOCKED.get(),false); }

    static void setLocked(ItemStack stack,boolean locked) {
        if (locked) stack.remove(PhaseTank.UNLOCKED.get());
        else stack.set(PhaseTank.UNLOCKED.get(),true);
    }

    private static Component lockStatus(ItemStack stack) {
        boolean locked=locked(stack);
        return Component.translatable(locked?"hint.miststar.tank_locked":"hint.miststar.tank_unlocked")
                .withStyle(locked?ChatFormatting.GOLD:ChatFormatting.GREEN);
    }

    @Override public boolean isBarVisible(ItemStack stack) {
        return !PhaseTank.contents(stack).isEmpty();
    }

    @Override public int getBarWidth(ItemStack stack) {
        return Math.clamp(Math.round(13f*PhaseTank.contents(stack).getAmount()/PhaseTank.capacity(tier)),1,13);
    }

    @Override public int getBarColor(ItemStack stack) {
        var fluid=PhaseTank.contents(stack).getFluid();
        int tint=ReactorGases.tint(fluid);
        if (tint!=0) return tint&0xffffff;
        String key=MaterialPhases.key(fluid);
        return key.isEmpty()?(gas?0xd2aaff:0x68cfff):MaterialPhases.color(key)&0xffffff;
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        super.appendHoverText(stack,context,lines,flag);
        var medium=PhaseTank.contents(stack);
        lines.add(PhaseTank.reading(medium,tier).copy().withStyle(ChatFormatting.AQUA));
        if (gas && PhaseTank.valve(stack)) lines.add(Component.translatable("hint.miststar.valve_installed").withColor(0xefca87));
        if (!gas && tier==4) lines.add(ProcessFluids.insulation(tier,PhaseTank.jacket(stack)));
        if (tier==0) lines.add(Component.translatable("hint.miststar.tank_cold").withStyle(ChatFormatting.GOLD));
        if (tier==1) lines.add(Component.translatable("hint.miststar.tank_manual").withStyle(ChatFormatting.GRAY));
        if (tier>=2) {
            lines.add(Component.translatable("hint.miststar.tank_configure").withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable(tier==2?"hint.miststar.tank_passive":"hint.miststar.tank_flow",
                    PhaseTank.rate(gas,tier)).withStyle(ChatFormatting.GRAY));
        }
        lines.add(lockStatus(stack).copy().append(Component.translatable("hint.miststar.tank_toggle").withStyle(ChatFormatting.GRAY)));
        if (!locked(stack)) lines.add(Component.translatable(medium.isEmpty()?"hint.miststar.tank_use":"hint.miststar.tank_filled")
                .withStyle(ChatFormatting.GRAY));
    }

    private boolean canUse(Player player,ItemStack held) {
        return player!=null && held.is(this) && PhaseTank.valid(held) && player.isAlive() && !player.isSpectator()
                && player.mayBuild() && !player.isUsingItem() && !player.getCooldowns().isOnCooldown(this);
    }

    private static boolean medium(BlockState state) {
        return state.getBlock() instanceof VaporCloud || state.getBlock() instanceof LiquidBlock;
    }

    // 普通准星会选中液面后的实心方块。两端在 useOn 里只分流，PASS 后由 use 核对射线并收取一次。
    @Override public InteractionResult useOn(UseOnContext context) {
        var player=context.getPlayer();
        var held=context.getItemInHand();
        if (!locked(held) && !context.isSecondaryUseActive() && !PhaseTank.contents(held).isEmpty()) return InteractionResult.PASS;
        if (!canUse(player,held)) return InteractionResult.FAIL;
        var level=context.getLevel();
        var clicked=context.getClickedPos();
        if (!VaporCloud.loaded(level,clicked) || !player.canInteractWithBlock(clicked,0)
                || !level.mayInteract(player,clicked)) return InteractionResult.FAIL;
        var eye=player.getEyePosition();
        var end=eye.lerp(context.getClickLocation(),1.001);
        var hit=trace(player,eye,end,true);
        if (hit==null || hit.getType()!=HitResult.Type.BLOCK) return InteractionResult.FAIL;
        var state=level.getBlockState(hit.getBlockPos());
        if (medium(state))
            return !locked(held) && canCollect(held,PhaseTank.contents(held),source(state))?InteractionResult.PASS:InteractionResult.FAIL;
        // 含水方块的液面方向不一定是实际点击面，放罐按原版实体轮廓复核。
        var solid=state.getFluidState().isEmpty()?hit:
                level.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,player));
        if (solid.getType()!=HitResult.Type.BLOCK || !solid.getBlockPos().equals(clicked)
                || solid.getDirection()!=context.getClickedFace()) return InteractionResult.FAIL;
        var destination=new BlockPlaceContext(context).getClickedPos();
        if (!VaporCloud.loaded(level,destination) || !level.mayInteract(player,destination)
                || !player.mayUseItemAt(destination,context.getClickedFace(),held)
                || medium(level.getBlockState(destination))) return InteractionResult.FAIL;
        return super.useOn(context);
    }

    // 液罐不会激活气体选框。放罐时挡住气体后面的放置面，包括升入上格的部分。
    private static boolean crossesGas(Level level,BlockPos pos,Vec3 eye,Vec3 end) {
        var state=level.getBlockState(pos);
        if (!(state.getBlock() instanceof VaporCloud)) return false;
        double y=pos.getY()+VaporCloud.lift(level,pos,0);
        var box=new AABB(pos.getX(),y+(state.getValue(VaporCloud.BOTTOM)?1d/9:0),pos.getZ(),
                pos.getX()+1,y+1,pos.getZ()+1);
        return box.contains(eye) || box.clip(eye,end).isPresent();
    }

    private BlockHitResult trace(Player player,Vec3 eye,Vec3 end,boolean placing) {
        var level=player.level();
        if (!BlockGetter.traverseBlocks(eye,end,level,(w,p)->VaporCloud.loaded(w,p)?null:Boolean.FALSE,w->Boolean.TRUE))
            return null;
        var hit=gas?VaporCloud.clip(level,player,eye,end)
                :level.clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.ANY,player));
        if (!gas && (placing || player.isSecondaryUseActive())) {
            var stop=hit.getLocation();
            if (BlockGetter.traverseBlocks(eye,stop,level,(w,p)->
                    crossesGas(w,p,eye,stop) || crossesGas(w,p.below(),eye,stop)?Boolean.TRUE:null,w->Boolean.FALSE))
                return null;
        }
        return hit;
    }

    private boolean canCollect(ItemStack held,FluidStack current,FluidStack unit) {
        return PhaseTank.accepts(gas,unit) && ProcessFluids.accepts(unit.getFluid(),tier,PhaseTank.jacket(held))
                && current.getAmount()<=PhaseTank.capacity(tier)-unit.getAmount()
                && (current.isEmpty() || FluidStack.isSameFluidSameComponents(current,unit));
    }

    // 只在服务端确认玩家能取到这一份介质后判热，烧罐不扣原料
    private boolean burnIfHot(Player player,ItemStack held,FluidStack unit) {
        if (tier!=0 || PhaseTank.allowsTemperature(tier,unit.getFluidType().getTemperature(unit))) return false;
        held.shrink(1);
        player.igniteForSeconds(4);
        return true;
    }

    boolean burnFrom(Player player,ItemStack held,IFluidHandler source) {
        if (tier!=0 || !canUse(player,held)) return false;
        var unit=source.drain(PhaseTank.capacity(tier),IFluidHandler.FluidAction.SIMULATE);
        return canCollect(held,PhaseTank.contents(held),unit) && burnIfHot(player,held,unit);
    }

    private record Target(BlockPos pos,Direction face) {}

    private Target target(Player player,ItemStack stack,boolean pour,BlockHitResult hit) {
        var level=player.level();
        var eye=player.getEyePosition();
        var look=player.getLookAngle();
        double reach=player.blockInteractionRange();
        BlockPos pos;
        Direction face;
        if (hit.getType()==HitResult.Type.MISS) {
            if (!gas || !pour) return null;
            face=Direction.getNearest(look.x,look.y,look.z);
            pos=BlockPos.containing(eye.add(look.scale(Math.min(1.5,reach))));
        } else {
            var clicked=hit.getBlockPos();
            if (!VaporCloud.loaded(level,clicked) || !level.mayInteract(player,clicked) || pour && hit.isInside()) return null;
            face=hit.getDirection();
            pos=pour?clicked.relative(face):clicked;
        }
        if (!VaporCloud.loaded(level,pos) || level.isOutsideBuildHeight(pos) || !player.canInteractWithBlock(pos,0)
                || !level.mayInteract(player,pos) || !player.mayUseItemAt(pos,face,stack)) return null;
        if (pour && (!VaporCloud.open(level,pos) || !VaporCloud.loaded(level,pos.relative(face.getOpposite())))) return null;
        // 液体增删会检查邻格并触发源头更新，不能借装桶加载相邻区块
        if (!gas) for (var side:Direction.Plane.HORIZONTAL)
            if (!VaporCloud.loaded(level,pos.relative(side))) return null;
        return new Target(pos,face);
    }

    private FluidStack source(BlockState state) {
        if (gas) return state.getBlock() instanceof VaporCloud cloud
                ?new FluidStack(cloud.fluid(),VOLUME):FluidStack.EMPTY;
        var fluid=state.getFluidState();
        if (!(state.getBlock() instanceof LiquidBlock) || state.hasBlockEntity() || !fluid.isSource()) return FluidStack.EMPTY;
        return new FluidStack(fluid.getType(),VOLUME);
    }

    private BlockState emitted(Level level,BlockPos pos,FluidStack unit) {
        if (gas) {
            var cloud=VaporCloud.forFluid(unit.getFluid());
            return cloud==null?null:cloud.connected(level,pos);
        }
        var type=unit.getFluidType();
        var fluid=type.getStateForPlacement(level,pos,unit);
        if (!fluid.isSource() || !type.canBePlacedInLevel(level,pos,fluid)) return null;
        var state=type.getBlockForFluidState(level,pos,fluid);
        return FluidStack.isSameFluidSameComponents(source(state),unit)?state:null;
    }

    private boolean place(Level level,Player player,Target target,FluidStack unit) {
        var pos=target.pos;
        var state=emitted(level,pos,unit);
        if (state==null) return false;
        if (!gas && unit.getFluidType().isVaporizedOnPlacement(level,pos,unit)) {
            unit.getFluidType().onVaporize(player,level,pos,unit);
            return true;
        }
        int flags=gas?VaporCloud.FLAGS:Block.UPDATE_ALL;
        var previous=BlockSnapshot.create(level.dimension(),level,pos,flags);
        if (!level.setBlock(pos,state,flags)) return false;
        if (EventHooks.onBlockPlace(player,previous,target.face)) {
            previous.restore();
            return false;
        }
        return true;
    }

    private void feedback(Level level,Player player,BlockPos pos,FluidStack unit,boolean pour) {
        SoundEvent sound=gas?(pour?SoundEvents.CANDLE_EXTINGUISH:SoundEvents.BUCKET_FILL)
                :unit.getFluidType().getSound(unit,pour?SoundActions.BUCKET_EMPTY:SoundActions.BUCKET_FILL);
        if (sound==null) sound=pour?SoundEvents.BUCKET_EMPTY:SoundEvents.BUCKET_FILL;
        level.playSound(null,pos,sound,SoundSource.PLAYERS,gas?.5f:1f,gas?1.4f:1f);
        level.gameEvent(player,pour?GameEvent.FLUID_PLACE:GameEvent.FLUID_PICKUP,pos);
        player.awardStat(Stats.ITEM_USED.get(this));
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        var held=player.getItemInHand(hand);
        if (!canUse(player,held)) return InteractionResultHolder.pass(held);
        boolean sneak=player.isSecondaryUseActive();
        if (locked(held) && !sneak) return InteractionResultHolder.pass(held);
        var eye=player.getEyePosition();
        var hit=trace(player,eye,eye.add(player.getLookAngle().scale(player.blockInteractionRange())),false);
        if (hit==null) return InteractionResultHolder.fail(held);
        // 方块或实体交互回落到 use 时不能切锁，液面和上升中的气团也要参与判定
        if (sneak && hit.getType()==HitResult.Type.MISS) {
            double reach=player.entityInteractionRange();
            var ray=player.getLookAngle().scale(reach);
            if (ProjectileUtil.getEntityHitResult(player,eye,eye.add(ray),player.getBoundingBox().expandTowards(ray).inflate(1),
                    e->e.isPickable() && !e.isSpectator(),reach*reach)!=null) return InteractionResultHolder.pass(held);
            if (!level.isClientSide) {
                setLocked(held,!locked(held));
                player.displayClientMessage(lockStatus(held),true);
                player.getCooldowns().addCooldown(this,8);
            }
            return InteractionResultHolder.sidedSuccess(held,level.isClientSide);
        }
        if (locked(held)) return InteractionResultHolder.pass(held);
        var current=PhaseTank.contents(held);
        // 一格世界方块不携带流体组件。带组分的介质仍可在两个容器之间转移
        if (!current.isComponentsPatchEmpty()) return InteractionResultHolder.fail(held);
        boolean pour=!sneak && current.getAmount()>=VOLUME;
        var target=target(player,held,pour,hit);
        if (target==null) return pour?InteractionResultHolder.fail(held):InteractionResultHolder.pass(held);
        var state=level.getBlockState(target.pos);
        var unit=pour?current.copyWithAmount(VOLUME):source(state);
        if (!pour && !canCollect(held,current,unit)) return InteractionResultHolder.pass(held);
        if (level.isClientSide) return InteractionResultHolder.success(held);

        if (pour) {
            if (!place(level,player,target,unit)) return InteractionResultHolder.fail(held);
        } else {
            // 领地保护可否决取料，回调中被替换的源或手持罐也不能参与结算
            var event=new BlockEvent.BreakEvent(level,target.pos,state,player);
            if (NeoForge.EVENT_BUS.post(event).isCanceled() || level.getBlockState(target.pos)!=state
                    || player.getItemInHand(hand)!=held || locked(held) || !canUse(player,held) || !FluidStack.matches(current,PhaseTank.contents(held)))
                return InteractionResultHolder.fail(player.getItemInHand(hand));
            if (burnIfHot(player,held,unit)) return InteractionResultHolder.consume(held);
            if (!level.setBlock(target.pos,Blocks.AIR.defaultBlockState(),gas?VaporCloud.FLAGS:Block.UPDATE_ALL))
                return InteractionResultHolder.fail(held);
        }
        feedback(level,player,target.pos,unit,pour);
        if (pour && player.hasInfiniteMaterials()) return InteractionResultHolder.consume(held);
        var result=held.copy();
        PhaseTank.setContents(result,unit.copyWithAmount(current.getAmount()+(pour?-VOLUME:VOLUME)));
        // 潜行连续灌装始终更新手中这一只罐。创造模式普通取样仍按原版桶另给样品。
        if (player.hasInfiniteMaterials() && player.isSecondaryUseActive()) return InteractionResultHolder.consume(result);
        return InteractionResultHolder.consume(ItemUtils.createFilledResult(held,player,result));
    }
}
