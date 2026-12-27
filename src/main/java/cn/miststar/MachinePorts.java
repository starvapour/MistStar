package cn.miststar;

import net.minecraft.core.Direction;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

final class MachinePorts {
    private static final int INPUT=1,OUTPUT=2,POWER=3;
    private static final FluidStack WATER=new FluidStack(Fluids.WATER,1);
    private long time=Long.MIN_VALUE;
    private int items,water,energy,cursor;
    private boolean busy;

    static void register(IEventBus bus) {
        bus.addListener((RegisterCapabilitiesEvent event)->{
            var type=Machines.TYPE.get();
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,type,(e,side)->{
                int mode=mode(e,side);
                return mode==INPUT || mode==OUTPUT ? new Cargo(e,side,mode,false) : null;
            });
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,type,
                    (e,side)->mode(e,side)==POWER ? new Power(e,side) : null);
            event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,type,
                    (e,side)->e.kind.equals("freezer") && mode(e,side)==INPUT ? new Inlet(e,side,false) : null);
        });
    }

    static void invalidate(MachineEntity e) { e.invalidateCapabilities(); }

    // 左右按玩家面对操作面时的位置计算
    static Direction side(Direction front,int index) {
        return switch (index) {
            case 0 -> Direction.UP;
            case 1 -> Direction.DOWN;
            case 2 -> front.getClockWise();
            case 3 -> front.getCounterClockWise();
            case 4 -> front.getOpposite();
            default -> throw new IndexOutOfBoundsException(index);
        };
    }

    private static int mode(MachineEntity e,Direction face) {
        if (face==null || e.tier<2 || e.isRemoved() || e.getLevel()==null) return 0;
        var front=e.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
        for (int i=0;i<e.sides.length;i++) if (side(front,i)==face) return e.sides[i];
        return 0;
    }

    // 同一游戏刻内换面、重查能力或切换主动开关都不重置整机余量
    private void refresh(MachineEntity e) {
        long now=e.getLevel().getGameTime();
        if (now==time) return;
        time=now;
        items=1 << (2*(e.tier-2));
        water=PhaseTank.rate(false,e.tier);
        energy=1000*items;
    }

    private void commit(Runnable operation) {
        boolean previous=busy;
        busy=true;
        try { operation.run(); }
        finally { busy=previous; }
    }

    private static int inputs(MachineEntity e) { return e.kind.equals("alloy") || e.kind.equals("freezer") ? 2 : 1; }

    private static boolean hasRoom(MachineEntity e) {
        for (int i=0;i<inputs(e);i++) {
            var stack=e.getItem(i);
            if (stack.isEmpty() || stack.getCount()<e.getMaxStackSize(stack)) return true;
        }
        return false;
    }

    private record Cargo(MachineEntity e,Direction face,int access,boolean local) implements IItemHandler {
        private boolean open() { return mode(e,face)==access && (local || !e.ports.busy); }
        @Override public int getSlots() { return access==OUTPUT?1:inputs(e); }
        @Override public int getSlotLimit(int slot) {
            return open() && slot>=0 && slot<getSlots()?e.getMaxStackSize():0;
        }
        @Override public ItemStack getStackInSlot(int slot) {
            return open() && slot>=0 && slot<getSlots()?e.getItem(access==OUTPUT?2:slot).copy():ItemStack.EMPTY;
        }
        @Override public boolean isItemValid(int slot,ItemStack stack) {
            return access==INPUT && open() && slot>=0 && slot<inputs(e) && !stack.isEmpty() && e.canPlaceItem(slot,stack);
        }
        @Override public ItemStack insertItem(int slot,ItemStack stack,boolean simulate) {
            if (!isItemValid(slot,stack) || !simulate && e.getLevel().isClientSide) return stack;
            var current=e.getItem(slot);
            if (!current.isEmpty() && !ItemStack.isSameItemSameComponents(current,stack)) return stack;
            e.ports.refresh(e);
            int n=Math.min(e.ports.items,Math.min(stack.getCount(),e.getMaxStackSize(stack)-current.getCount()));
            if (n<=0) return stack;
            if (!simulate) {
                e.ports.items-=n;
                e.ports.commit(()->e.setItem(slot,stack.copyWithCount(current.getCount()+n)));
            }
            return stack.copyWithCount(stack.getCount()-n);
        }
        @Override public ItemStack extractItem(int slot,int amount,boolean simulate) {
            if (access!=OUTPUT || slot!=0 || !open() || amount<=0 || !simulate && e.getLevel().isClientSide)
                return ItemStack.EMPTY;
            var current=e.getItem(2);
            e.ports.refresh(e);
            int n=Math.min(e.ports.items,Math.min(current.getCount(),amount));
            if (n<=0) return ItemStack.EMPTY;
            var taken=current.copyWithCount(n);
            if (!simulate) {
                e.ports.items-=n;
                e.ports.commit(()->e.setItem(2,current.copyWithCount(current.getCount()-n)));
            }
            return taken;
        }
    }

    private record Power(MachineEntity e,Direction face) implements IEnergyStorage {
        @Override public boolean canReceive() { return mode(e,face)==POWER && !e.ports.busy; }
        @Override public boolean canExtract() { return false; }
        @Override public int getEnergyStored() { return canReceive()?e.energy:0; }
        @Override public int getMaxEnergyStored() { return canReceive()?MachineEntity.CAPACITY:0; }
        @Override public int extractEnergy(int amount,boolean simulate) { return 0; }
        @Override public int receiveEnergy(int amount,boolean simulate) {
            if (!canReceive() || amount<=0 || !simulate && e.getLevel().isClientSide) return 0;
            e.ports.refresh(e);
            int n=Math.min(amount,Math.min(e.ports.energy,MachineEntity.CAPACITY-e.energy));
            if (n<=0) return 0;
            if (!simulate) {
                e.ports.energy-=n;
                e.energy+=n;
                e.ports.commit(e::changed);
            }
            return n;
        }
    }

    private record Inlet(MachineEntity e,Direction face,boolean local) implements IFluidHandler {
        private boolean open() { return mode(e,face)==INPUT && (local || !e.ports.busy); }
        @Override public int getTanks() { return 1; }
        @Override public FluidStack getFluidInTank(int tank) {
            return tank==0 && open() && e.water>0?WATER.copyWithAmount(e.water):FluidStack.EMPTY;
        }
        @Override public int getTankCapacity(int tank) { return tank==0 && open()?MachineEntity.WATER:0; }
        @Override public boolean isFluidValid(int tank,FluidStack fluid) {
            return tank==0 && open() && !fluid.isEmpty() && FluidStack.isSameFluidSameComponents(fluid,WATER);
        }
        @Override public int fill(FluidStack fluid,FluidAction action) {
            if (!isFluidValid(0,fluid) || action.execute() && e.getLevel().isClientSide) return 0;
            e.ports.refresh(e);
            int n=Math.min(fluid.getAmount(),Math.min(e.ports.water,MachineEntity.WATER-e.water));
            if (n<=0) return 0;
            if (action.execute()) {
                e.ports.water-=n;
                e.water+=n;
                e.ports.commit(e::changed);
            }
            return n;
        }
        @Override public FluidStack drain(FluidStack fluid,FluidAction action) { return FluidStack.EMPTY; }
        @Override public FluidStack drain(int amount,FluidAction action) { return FluidStack.EMPTY; }
    }

    static void tick(MachineEntity e) {
        var level=e.getLevel();
        if (level==null || level.isClientSide || e.isRemoved() || e.tier<3 || !e.pull && !e.push || e.ports.busy) return;
        e.ports.refresh(e);
        // 邻机回调只能看到被占用的外部端口，内部操作仍走同样的槽位判定和限额
        e.ports.commit(()->e.ports.transfer(e));
    }

    private void transfer(MachineEntity e) {
        var level=e.getLevel();
        var front=e.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
        int first=cursor;
        for (int i=0;i<e.sides.length;i++) {
            int index=(first+i)%e.sides.length;
            int access=e.sides[index];
            boolean pull=access==INPUT && e.pull;
            if (!pull && (access!=OUTPUT || !e.push || e.getItem(2).isEmpty())) continue;
            boolean fill=pull && e.kind.equals("freezer") && water>0 && e.water<MachineEntity.WATER;
            boolean cargo=items>0 && (!pull || hasRoom(e));
            if (!cargo && !fill) continue;
            var face=side(front,index);
            var pos=e.getBlockPos().relative(face);
            if (!level.hasChunkAt(pos)) continue;
            var opposite=face.getOpposite();
            if (fill) {
                var source=level.getCapability(Capabilities.FluidHandler.BLOCK,pos,opposite);
                if (source!=null) {
                    var moved=FluidUtil.tryFluidTransfer(new Inlet(e,face,true),source,WATER.copyWithAmount(water),true);
                    if (!moved.isEmpty() && cursor==first) cursor=(index+1)%e.sides.length;
                }
            }
            if (!cargo) continue;
            var neighbor=level.getCapability(Capabilities.ItemHandler.BLOCK,pos,opposite);
            if (neighbor==null) continue;
            var here=new Cargo(e,face,access,true);
            int before=items;
            if (pull) move(e,neighbor,here);
            else move(e,here,neighbor);
            if (items<before) cursor=(index+1)%e.sides.length;
        }
    }

    private void move(MachineEntity e,IItemHandler from,IItemHandler to) {
        for (int slot=0;slot<from.getSlots() && items>0;slot++) {
            var offer=from.extractItem(slot,items,true);
            if (offer.isEmpty()) continue;
            int count=offer.getCount()-ItemHandlerHelper.insertItem(to,offer,true).getCount();
            if (count<=0) continue;
            var actual=from.extractItem(slot,count,false);
            if (actual.isEmpty()) continue;
            var rest=ItemHandlerHelper.insertItem(to,actual,false);
            if (rest.isEmpty()) continue;
            // 邻机实际收量少于模拟时先退回原槽，外部只读源无法退回的余量原地落出
            if (from instanceof Cargo source && source.local) {
                items+=rest.getCount();
                e.setItem(2,rest.copyWithCount(e.getItem(2).getCount()+rest.getCount()));
            } else {
                var remainder=from.insertItem(slot,rest,false);
                var p=e.getBlockPos();
                if (!remainder.isEmpty()) Containers.dropItemStack(e.getLevel(),p.getX(),p.getY(),p.getZ(),remainder);
            }
        }
    }
}
