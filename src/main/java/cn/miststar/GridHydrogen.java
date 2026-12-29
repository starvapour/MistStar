package cn.miststar;

import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

// 单机火力发电机的燃气喷口，只收纯氢，不储气，也不借用聚变耗材的燃值
record GridHydrogen(GridPowerEntity machine,Direction side) implements IFluidHandler {
    static final int YIELD=3;

    static boolean accepts(GridPowerEntity machine,Factories.Line line) {
        return machine.kind.equals("generator") && machine.tier>=2 && machine.tier<=5
                && line.id().isEmpty() && !Factories.displayOnly(machine);
    }

    static boolean hydrogen(FluidStack stack) {
        return !stack.isEmpty() && stack.is(ReactorGases.hydrogen()) && stack.isComponentsPatchEmpty();
    }

    private boolean open() {
        return machine.configured(side)==1 && accepts(machine,Factories.inspect(machine));
    }

    @Override public int getTanks() { return 1; }
    @Override public FluidStack getFluidInTank(int tank) { return FluidStack.EMPTY; }
    @Override public int getTankCapacity(int tank) {
        return tank==0 && machine.canHandleFluid() && open()?PowerTuning.gasRate(machine.tier):0;
    }
    @Override public boolean isFluidValid(int tank,FluidStack stack) {
        return hydrogen(stack) && getTankCapacity(tank)>0;
    }
    @Override public int fill(FluidStack stack,FluidAction action) {
        if (!isFluidValid(0,stack) || action.execute() && machine.getLevel().isClientSide) return 0;
        return machine.burnHydrogen(stack.getAmount(),action.execute());
    }
    @Override public FluidStack drain(int amount,FluidAction action) { return FluidStack.EMPTY; }
    @Override public FluidStack drain(FluidStack stack,FluidAction action) { return FluidStack.EMPTY; }

    // 整机主动拉取期间锁住外部端口，按实际取到的纯氢点火
    boolean pull(IFluidHandler source) {
        int ask=machine.burnHydrogen(Integer.MAX_VALUE,false);
        if (ask<=0 || !open()) return false;
        var offer=source.drain(new FluidStack(ReactorGases.hydrogen(),ask),FluidAction.SIMULATE);
        if (!hydrogen(offer) || !open()) return false;
        var moved=source.drain(offer.copyWithAmount(Math.min(ask,offer.getAmount())),FluidAction.EXECUTE);
        if (moved.isEmpty()) return false;
        int n=hydrogen(moved) && open()?machine.burnHydrogen(Math.min(ask,moved.getAmount()),true):0;
        if (moved.getAmount()>n) source.fill(moved.copyWithAmount(moved.getAmount()-n),FluidAction.EXECUTE);
        return n>0;
    }

    ItemInteractionResult interact(Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        var level=player.level();
        var pos=machine.getBlockPos();
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (!player.isAlive() || player.isSpectator() || !player.mayBuild() || !level.mayInteract(player,pos)
                || !player.canInteractWithBlock(pos,0) || !player.mayUseItemAt(pos,side,stack)
                || player.getCooldowns().isOnCooldown(stack.getItem()) || !PhaseTank.valid(stack))
            return ItemInteractionResult.CONSUME;
        var tank=stack.copyWithCount(1).getCapability(Capabilities.FluidHandler.ITEM);
        int n=fill(PhaseTank.contents(stack),FluidAction.SIMULATE);
        if (tank==null || n<=0) return ItemInteractionResult.CONSUME;
        var moved=tank.drain(new FluidStack(ReactorGases.hydrogen(),n),FluidAction.EXECUTE);
        if (fill(moved,FluidAction.EXECUTE)>0) {
            if (!player.hasInfiniteMaterials()) player.setItemInHand(hand,tank.getContainer());
            level.gameEvent(player,GameEvent.FLUID_PLACE,pos);
        }
        return ItemInteractionResult.CONSUME;
    }
}
