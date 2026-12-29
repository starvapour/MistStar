package cn.miststar;

import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

// 水随控制器保存。拆站后仍可手动取回，只有工作中的进水口接受新水。
final class GridPowerWater {
    private final GridPowerEntity machine;
    int amount;
    private int received;
    private long tick=Long.MIN_VALUE;

    GridPowerWater(GridPowerEntity machine) { this.machine=machine; }

    static boolean bucket(ItemStack stack) {
        return stack.is(Items.WATER_BUCKET) && stack.getCount()==1 && stack.getComponentsPatch().isEmpty();
    }

    private boolean room() { return amount<=PowerTuning.waterCapacity()-1000; }

    void emptyBucket() {
        if (room() && bucket(machine.getItem(0))) {
            amount+=1000;
            machine.inventory.setItem(0,new ItemStack(Items.BUCKET));
        }
    }

    ItemInteractionResult interact(Player player,InteractionHand hand,Direction face) {
        var stack=player.getItemInHand(hand);
        boolean pour=bucket(stack);
        if (face.getAxis()==Direction.Axis.Y || face==machine.getBlockState().getValue(Machines.FACING)
                || !pour && !stack.is(Items.BUCKET)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        var level=player.level();
        var pos=machine.getBlockPos();
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (!machine.canHandleFluid() || !player.isAlive() || player.isSpectator() || !player.mayBuild()
                || !level.mayInteract(player,pos) || !player.canInteractWithBlock(pos,0)
                || !player.mayUseItemAt(pos,face,stack) || player.getCooldowns().isOnCooldown(stack.getItem()))
            return ItemInteractionResult.CONSUME;
        if (pour?!room() || !machine.steam.canFillWater(Factories.inspect(machine)):amount<1000)
            return ItemInteractionResult.CONSUME;
        amount+=pour?1000:-1000;
        machine.setChanged();
        if (!pour || !player.hasInfiniteMaterials())
            player.setItemInHand(hand,ItemUtils.createFilledResult(stack,player,new ItemStack(pour?Items.BUCKET:Items.WATER_BUCKET)));
        level.gameEvent(player,pour?GameEvent.FLUID_PLACE:GameEvent.FLUID_PICKUP,pos);
        return ItemInteractionResult.CONSUME;
    }

    private int remaining() {
        long now=machine.getLevel().getGameTime();
        if (tick!=now) {
            received=0;
            tick=now;
        }
        return Math.max(0,Math.min(PowerTuning.waterRate(machine.tier)-received,PowerTuning.waterCapacity()-amount));
    }

    boolean needsWater() { return remaining()>0; }

    void pull(Direction face,IFluidHandler from) {
        int room=remaining();
        if (room>0) FluidUtil.tryFluidTransfer(new Inlet(face,true),from,new FluidStack(Fluids.WATER,room),true);
    }

    IFluidHandler port(Direction face) {
        return machine.waterOpen(face,false)?new Inlet(face,false):null;
    }

    private final class Inlet implements IFluidHandler {
        private final Direction face;
        private final boolean internal;
        Inlet(Direction face,boolean internal) {
            this.face=face;
            this.internal=internal;
        }
        private boolean open() { return machine.waterOpen(face,internal); }
        @Override public int getTanks() { return 1; }
        @Override public FluidStack getFluidInTank(int tank) {
            return tank==0 && amount>0 && open()?new FluidStack(Fluids.WATER,amount):FluidStack.EMPTY;
        }
        @Override public int getTankCapacity(int tank) {
            return tank==0 && open()?Math.max(amount,PowerTuning.waterCapacity()):0;
        }
        @Override public boolean isFluidValid(int tank,FluidStack fluid) {
            return tank==0 && fluid.is(Fluids.WATER) && fluid.isComponentsPatchEmpty() && open();
        }
        @Override public int fill(FluidStack stack,FluidAction action) {
            if (!isFluidValid(0,stack) || action.execute() && machine.getLevel().isClientSide) return 0;
            int n=Math.min(remaining(),stack.getAmount());
            if (n>0 && action.execute()) {
                amount+=n;
                received+=n;
                machine.setChanged();
            }
            return n;
        }
        @Override public FluidStack drain(int max,FluidAction action) { return FluidStack.EMPTY; }
        @Override public FluidStack drain(FluidStack request,FluidAction action) { return FluidStack.EMPTY; }
    }
}
