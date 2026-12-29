package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

// 专件只延长核心原有的接口。库存、忙碌锁和本刻余量都由核心唯一的方块实体持有。
final class FactoryPorts {
    private FactoryPorts() {}

    static void register(RegisterCapabilitiesEvent event) {
        var type=Factories.TYPE.get();
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,type,(anchor,face)->{
            var port=port(anchor,face);
            if (port==null) return null;
            var inner=anchor.getLevel().getCapability(Capabilities.ItemHandler.BLOCK,port.core().getBlockPos(),port.side());
            return inner==null?null:new Items(port,inner);
        });
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,type,(anchor,face)->{
            var port=port(anchor,face);
            if (port==null) return null;
            var inner=anchor.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,port.core().getBlockPos(),port.side());
            return inner==null?null:new Fluids(port,inner);
        });
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,type,(anchor,face)->{
            var port=port(anchor,face);
            if (port==null) return null;
            var inner=anchor.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK,port.core().getBlockPos(),port.side());
            return inner==null?null:new Energy(port,inner);
        });
    }

    // 正面引出右口，顶面引出背口。避开裂变冷却水与风轮桅杆。
    static Direction outside(Factories.Head head,Direction front,int index) {
        return switch (index) {
            case 3 -> head.part.equals("fission")?Direction.DOWN:front;
            case 4 -> head.part.equals("wind")?front.getCounterClockWise():Direction.UP;
            default -> throw new IndexOutOfBoundsException(index);
        };
    }

    static int index(Factories.Head head,Direction front,Direction side) {
        return side==outside(head,front,3)?3:side==outside(head,front,4)?4:-1;
    }

    private static BlockEntity loaded(Level level,BlockPos pos) {
        var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        return chunk==null?null:chunk.getBlockEntity(pos);
    }

    record Binding(Factories.Anchor anchor,BlockEntity core,Factories.Head head,Direction front,Factories.Plan plan) {}

    private static Binding resolve(Factories.Anchor anchor) {
        var level=anchor.getLevel();
        if (level==null || anchor.isRemoved() || loaded(level,anchor.getBlockPos())!=anchor) return null;
        var state=anchor.getBlockState();
        if (!(state.getBlock() instanceof Factories.Head head) || head.ice || head.tier<head.plan.tier()) return null;
        var front=state.getValue(Machines.FACING);
        var origin=anchor.getBlockPos().relative(front.getClockWise());
        var plan=Factories.formed(level,origin,front,head);
        if (plan==null) return null;
        var core=loaded(level,origin);
        if (!(core instanceof MachineEntity || core instanceof GridPowerEntity) || core.isRemoved()) return null;
        var old=anchor.ports;
        return old!=null && old.core==core && old.head==head && old.front==front && old.plan==plan
                ?old:new Binding(anchor,core,head,front,plan);
    }

    private static Binding refresh(Factories.Anchor anchor) {
        var next=resolve(anchor);
        if (next!=anchor.ports) {
            anchor.ports=next;
            anchor.portsChanged=true;
        }
        return next;
    }

    // 重查在每次使用接口前同步生效，外部能力缓存另在服务端刻中失效，避免在查询回调中重入。
    static void tick(Factories.Anchor anchor) {
        refresh(anchor);
        if (!anchor.portsChanged) return;
        anchor.portsChanged=false;
        anchor.invalidateCapabilities();
        for (var side:Direction.Plane.HORIZONTAL) MachineRedstone.refreshWire(anchor,side);
        refreshWires(anchor.getLevel(),anchor.getBlockPos(),anchor.getBlockState().getValue(Machines.FACING));
        for (var side:Direction.values())
            MachinePortState.dirty(anchor.getLevel(),anchor.getBlockPos().relative(side));
    }

    // 装拆后原有单机变为核心或辅机，远离机头的红石线也要重新判断连接
    static void refreshWires(Level level,BlockPos head,Direction front) {
        for (int i=1;i<=2;i++) {
            var unit=loaded(level,head.relative(front.getClockWise(),i));
            if (unit instanceof MachineLight) for (var side:Direction.Plane.HORIZONTAL)
                MachineRedstone.refreshWire(unit,side);
        }
    }

    private static Binding station(BlockEntity machine,Direction front) {
        var pos=machine.getBlockPos().relative(front.getCounterClockWise());
        var level=machine.getLevel();
        var state=Factories.loaded(level,pos);
        if (state==null || !(state.getBlock() instanceof Factories.Head) || !(loaded(level,pos) instanceof Factories.Anchor anchor)) return null;
        var binding=refresh(anchor);
        return binding!=null && binding.core==machine?binding:null;
    }

    static void changed(BlockEntity machine,int index,Direction front) {
        if (index<3 || index>4) return;
        var binding=station(machine,front);
        if (binding==null) return;
        var anchor=binding.anchor;
        anchor.versions[index-3]++;
        anchor.invalidateCapabilities();
        var side=outside(binding.head,front,index);
        MachineRedstone.refreshWire(anchor,side);
        MachinePortState.dirty(machine.getLevel(),anchor.getBlockPos().relative(side));
    }

    record Neighbor(BlockPos pos,Direction face) {}

    // 主动传输和被动能力查询沿同一对接面。核心左侧是辅机，不能作为外部源或目标。
    static Neighbor neighbor(BlockEntity machine,Direction front,int index) {
        if (index>=2) {
            var binding=station(machine,front);
            if (index==2 && (binding!=null || Factories.displayOnly(machine))) return null;
            if (binding!=null) {
                var face=outside(binding.head,front,index);
                return new Neighbor(binding.anchor.getBlockPos().relative(face),face);
            }
        }
        var side=MachinePorts.side(front,index);
        return new Neighbor(machine.getBlockPos().relative(side),side);
    }

    record Port(Binding binding,int index,int version) {
        BlockEntity core() { return binding.core; }
        Direction side() { return MachinePorts.side(binding.front,index); }
        boolean open() {
            var anchor=binding.anchor;
            return anchor.ports==binding && anchor.versions[index-3]==version && refresh(anchor)==binding;
        }
    }

    static Port port(Factories.Anchor anchor,Direction face) {
        if (face==null || !(anchor.getBlockState().getBlock() instanceof Factories.Head head)) return null;
        int index=index(head,anchor.getBlockState().getValue(Machines.FACING),face);
        if (index<0) return null;
        var binding=refresh(anchor);
        return binding==null?null:new Port(binding,index,anchor.versions[index-3]);
    }

    private record Items(Port port,IItemHandler inner) implements IItemHandler {
        @Override public int getSlots() { return port.open()?inner.getSlots():0; }
        @Override public int getSlotLimit(int slot) { return port.open()?inner.getSlotLimit(slot):0; }
        @Override public ItemStack getStackInSlot(int slot) { return port.open()?inner.getStackInSlot(slot):ItemStack.EMPTY; }
        @Override public boolean isItemValid(int slot,ItemStack stack) { return port.open() && inner.isItemValid(slot,stack); }
        @Override public ItemStack insertItem(int slot,ItemStack stack,boolean simulate) {
            return port.open()?inner.insertItem(slot,stack,simulate):stack;
        }
        @Override public ItemStack extractItem(int slot,int amount,boolean simulate) {
            return port.open()?inner.extractItem(slot,amount,simulate):ItemStack.EMPTY;
        }
    }

    record Fluids(Port port,IFluidHandler inner) implements IFluidHandler {
        @Override public int getTanks() { return port.open()?inner.getTanks():0; }
        @Override public int getTankCapacity(int tank) { return port.open()?inner.getTankCapacity(tank):0; }
        @Override public FluidStack getFluidInTank(int tank) {
            return port.open()?inner.getFluidInTank(tank):FluidStack.EMPTY;
        }
        @Override public boolean isFluidValid(int tank,FluidStack stack) { return port.open() && inner.isFluidValid(tank,stack); }
        @Override public int fill(FluidStack stack,FluidAction action) { return port.open()?inner.fill(stack,action):0; }
        @Override public FluidStack drain(int amount,FluidAction action) {
            return port.open()?inner.drain(amount,action):FluidStack.EMPTY;
        }
        @Override public FluidStack drain(FluidStack stack,FluidAction action) {
            return port.open()?inner.drain(stack,action):FluidStack.EMPTY;
        }
    }

    private record Energy(Port port,IEnergyStorage inner) implements IEnergyStorage {
        @Override public boolean canReceive() { return port.open() && inner.canReceive(); }
        @Override public boolean canExtract() { return port.open() && inner.canExtract(); }
        @Override public int getEnergyStored() { return port.open()?inner.getEnergyStored():0; }
        @Override public int getMaxEnergyStored() { return port.open()?inner.getMaxEnergyStored():0; }
        @Override public int receiveEnergy(int amount,boolean simulate) { return port.open()?inner.receiveEnergy(amount,simulate):0; }
        @Override public int extractEnergy(int amount,boolean simulate) { return port.open()?inner.extractEnergy(amount,simulate):0; }
    }
}
