package cn.miststar;

import cn.miststar.GridPowerEntity.Access;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

final class GeothermalTank {
    private final GridPowerEntity machine;
    private FluidStack fluid=FluidStack.EMPTY;
    private long tick=Long.MIN_VALUE;
    private int received;

    GeothermalTank(GridPowerEntity machine) { this.machine=machine; }

    net.minecraft.world.level.material.Fluid fluidType() { return fluid.getFluid(); }
    FluidStack contents() { return fluid.copy(); }
    int amount() { return fluid.getAmount(); }
    boolean discard(FluidStack displayed) {
        if (fluid.isEmpty() || !FluidStack.isSameFluidSameComponents(fluid,displayed)) return false;
        fluid=FluidStack.EMPTY;
        return true;
    }

    private int capacity() { return PowerTuning.heatCapacity(machine.tier); }
    private int space() { return Math.max(0,capacity()-amount()); }

    void save(CompoundTag tag,HolderLookup.Provider lookup) {
        tag.put("HotFluid",fluid.saveOptional(lookup));
    }

    void load(CompoundTag tag,HolderLookup.Provider lookup) {
        fluid=FluidStack.parseOptional(lookup,tag.getCompound("HotFluid"));
    }

    private boolean accepts(FluidStack sample) {
        return !sample.isEmpty() && sample.isComponentsPatchEmpty() && HeatFluids.temperature(sample)>0
                && (fluid.isEmpty() || FluidStack.isSameFluidSameComponents(fluid,sample));
    }

    int yieldFE(Factories.Line line) {
        return fluid.isEmpty()?0:HeatFluids.yieldFE(line,machine.tier,fluid);
    }

    // 每桶收益的数值恰好等于每 mB 的千分 FE。只取补齐本刻缺口的最小整 mB。
    long consume(long deficit,int perBucket) {
        if (deficit<=0 || perBucket<=0) return 0;
        int used=(int)Math.min(amount(),(deficit+perBucket-1)/perBucket);
        fluid=fluid.copyWithAmount(amount()-used);
        return (long)used*perBucket;
    }

    private int remaining() {
        long now=machine.getLevel().getGameTime();
        if (tick!=now) {
            received=0;
            tick=now;
        }
        return Math.max(0,Math.min(space(),PowerTuning.heatRate(machine.tier)-received));
    }

    boolean needsFluid() { return remaining()>0; }

    private int receive(FluidStack sample,boolean execute) {
        if (!accepts(sample)) return 0;
        int n=Math.min(remaining(),sample.getAmount());
        if (n>0 && execute) {
            fluid=sample.copyWithAmount(amount()+n);
            received+=n;
            machine.setChanged();
        }
        return n;
    }

    void pull(Direction face,IFluidHandler source) { pull(Access.at(face),source); }

    void pull(Access face,IFluidHandler source) {
        int limit=remaining();
        if (limit<=0) return;
        var offer=fluid.isEmpty()?source.drain(limit,SIMULATE):source.drain(fluid.copyWithAmount(limit),SIMULATE);
        int n=receive(offer,false);
        if (n<=0 || !machine.hotOpen(face,true)) return;
        var taken=source.drain(offer.copyWithAmount(n),EXECUTE);
        if (taken.isEmpty()) return;
        int stored=!machine.isRemoved() && FluidStack.isSameFluidSameComponents(offer,taken)?receive(taken,true):0;
        if (stored<taken.getAmount()) source.fill(taken.copyWithAmount(taken.getAmount()-stored),EXECUTE);
    }

    IFluidHandler port(Direction face) { return port(Access.at(face)); }

    IFluidHandler port(Access face) {
        return machine.hotOpen(face,false)?new Inlet(face):null;
    }

    private final class Inlet implements IFluidHandler {
        private final Access face;
        Inlet(Access face) { this.face=face; }
        private boolean open() { return machine.hotOpen(face,false); }
        @Override public int getTanks() { return 1; }
        @Override public FluidStack getFluidInTank(int tank) {
            return tank==0 && open()?contents():FluidStack.EMPTY;
        }
        @Override public int getTankCapacity(int tank) {
            return tank==0 && open()?Math.max(amount(),capacity()):0;
        }
        @Override public boolean isFluidValid(int tank,FluidStack sample) {
            return tank==0 && open() && accepts(sample);
        }
        @Override public int fill(FluidStack sample,FluidAction action) {
            if (!open() || action.execute() && machine.getLevel().isClientSide) return 0;
            return receive(sample,action.execute());
        }
        @Override public FluidStack drain(int max,FluidAction action) { return FluidStack.EMPTY; }
        @Override public FluidStack drain(FluidStack sample,FluidAction action) { return FluidStack.EMPTY; }
    }

    static boolean container(ItemStack stack) {
        return stack.getItem() instanceof BucketItem || stack.getItem() instanceof PhaseTankItem;
    }

    ItemInteractionResult interact(Player player,InteractionHand hand,Access face) {
        var stack=player.getItemInHand(hand);
        boolean bucket=stack.getItem() instanceof BucketItem;
        var level=player.level();
        var pos=machine.getBlockPos();
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (!GridPower.canUseContainer(machine,player,stack,face)) return ItemInteractionResult.CONSUME;
        if (bucket && !stack.getComponentsPatch().isEmpty() || !bucket && (!PhaseTank.valid(stack) || PhaseTankItem.isGasTank(stack)))
            return ItemInteractionResult.CONSUME;

        // 在单件副本上完成操作，桶必须完整转换，液罐则允许部分装卸。
        var container=stack.copyWithCount(1).getCapability(Capabilities.FluidHandler.ITEM);
        if (container==null || container.getTanks()!=1) return ItemInteractionResult.CONSUME;
        var held=container.getFluidInTank(0);
        boolean pour=!held.isEmpty();
        FluidStack next;
        if (pour) {
            if (!accepts(held) || space()==0) return ItemInteractionResult.CONSUME;
            int n=Math.min(space(),held.getAmount());
            var moved=container.drain(held.copyWithAmount(n),EXECUTE);
            if (moved.getAmount()!=n || !FluidStack.isSameFluidSameComponents(held,moved)
                    || bucket && !container.getContainer().is(Items.BUCKET)) return ItemInteractionResult.CONSUME;
            next=moved.copyWithAmount(amount()+n);
        } else {
            if (fluid.isEmpty() || bucket && !stack.is(Items.BUCKET)) return ItemInteractionResult.CONSUME;
            int n=container.fill(contents(),EXECUTE);
            if (n<=0 || n>amount()) return ItemInteractionResult.CONSUME;
            var result=FluidUtil.getFluidContained(container.getContainer()).orElse(FluidStack.EMPTY);
            if (result.getAmount()!=n || !FluidStack.isSameFluidSameComponents(fluid,result)) return ItemInteractionResult.CONSUME;
            next=fluid.copyWithAmount(amount()-n);
        }
        var result=container.getContainer();
        if (result.isEmpty()) return ItemInteractionResult.CONSUME;
        fluid=next;
        machine.setChanged();
        if (!pour || !player.hasInfiniteMaterials())
            player.setItemInHand(hand,ItemUtils.createFilledResult(stack,player,result));
        level.gameEvent(player,pour?GameEvent.FLUID_PLACE:GameEvent.FLUID_PICKUP,pos);
        return ItemInteractionResult.CONSUME;
    }
}
