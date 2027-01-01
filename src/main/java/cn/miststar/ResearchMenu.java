package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

// 科研改装件按运行设备与槽号授权，不接受任何普通工厂的升级方块
final class ResearchMenu extends AbstractContainerMenu {
    interface Module {
        boolean fits(String id,int slot);
    }

    static final int OUTPUT=38;
    private static final int SIZE=16;
    private final Player owner;
    private final ResearchCore core;
    private final BlockPos access;
    private final ContainerData state;
    final boolean tank;

    ResearchMenu(int id,Inventory inv,ResearchCore core,BlockPos access,boolean tank) {
        super(Research.MENU.get(),id);
        this.owner=inv.player;
        this.core=core;
        this.access=access;
        this.tank=tank;
        state=core==null?new SimpleContainerData(SIZE):new ContainerData() {
            @Override public int getCount() { return SIZE; }
            @Override public void set(int i,int value) {}
            @Override public int get(int i) {
                return switch (i) {
                    case 0 -> core.enabled()?1:0;
                    case 1 -> core.status.ordinal();
                    case 2 -> core.progress();
                    case 3 -> core.stock;
                    case 4 -> core.hydrogen;
                    case 5 -> core.compute;
                    case 6 -> core.powered()?1:0;
                    case 7 -> core.fault==null?0:1;
                    case 8,9,10,11,12,13 -> {
                        var pos=core.fault;
                        int coordinate=pos==null?0:i<=9?pos.getX():i<=11?pos.getY():pos.getZ();
                        yield coordinate>>>((i&1)*16)&65535;
                    }
                    case 14 -> !tank && core.output.active()?1:0;
                    case 15 -> core.lastDelivery==null?0:1+core.lastDelivery.ordinal();
                    default -> 0;
                };
            }
        };
        addDataSlots(state);
        for (int row=0;row<3;row++) for (int x=0;x<9;x++) addSlot(new Slot(inv,9+9*row+x,27+18*x,119+18*row));
        for (int x=0;x<9;x++) addSlot(new Slot(inv,x,27+18*x,177));
        if (!tank) {
            var modules=core==null?new SimpleContainer(2):core.modules;
            for (int i=0;i<2;i++) addSlot(new Slot(modules,i,158+i*22,28) {
                @Override public int getMaxStackSize() { return 1; }
                @Override public boolean mayPlace(ItemStack stack) {
                    return stack.getItem() instanceof Module module && module.fits(Research.COLLIDER,getContainerSlot());
                }
            });
            addSlot(new Slot(core==null?new SimpleContainer(1):core.output,0,158,54) {
                @Override public boolean mayPlace(ItemStack stack) { return false; }
            });
        }
    }

    boolean enabled() { return state.get(0)!=0; }
    ResearchCore.Status status() { return ResearchCore.Status.values()[state.get(1)]; }
    int progress() { return state.get(2); }
    int stock() { return state.get(3); }
    int gas() { return state.get(4); }
    int compute() { return state.get(5); }
    int demand() { return progress()>=ResearchCore.CHARGE_TICKS?4096:1024; }
    boolean powered() { return state.get(6)!=0; }
    boolean push() { return state.get(14)!=0; }
    ResearchCore.Status lastDelivery() {
        return state.get(15)==0?null:ResearchCore.Status.values()[state.get(15)-1];
    }
    boolean locked() { return tank && stock()>0; }
    int pulse() {
        int tick=progress();
        return tick<ResearchCore.CHARGE_TICKS?tick*ResearchCore.CHARGE:(ResearchCore.CYCLE-tick)*(ResearchCore.STORED/ResearchCore.BEAM_TICKS);
    }
    private int coordinate(int i) { return MachineMenu.join(state.get(i),state.get(i+1)); }
    BlockPos fault() { return state.get(7)==0?null:new BlockPos(coordinate(8),coordinate(10),coordinate(12)); }

    @Override public boolean stillValid(Player player) {
        if (core==null) return player==owner;
        var level=player.level();
        if (player!=owner || !player.isAlive() || player.isSpectator() || !player.mayBuild() || core.getLevel()!=level
                || !core.online() || !player.canInteractWithBlock(access,0) || !level.mayInteract(player,access)
                || !level.mayInteract(player,core.getBlockPos())
                || !VaporCloud.loaded(level,access) || !VaporCloud.loaded(level,core.getBlockPos())
                || level.getBlockEntity(core.getBlockPos())!=core) return false;
        return access.equals(core.getBlockPos()) || level.getBlockEntity(access) instanceof ResearchNode n && n.owner()==core
                || level.getBlockState(access).getBlock() instanceof ColliderShell && ColliderShell.owner(level,access)==core;
    }

    @Override public boolean clickMenuButton(Player player,int id) {
        if (!(player instanceof ServerPlayer server) || core==null || !stillValid(player)) return false;
        if (id==0) {
            if (tank && core.stock>0) return false;
            core.toggle(server);
            return true;
        }
        if (id==2 && !tank) {
            core.output.toggle();
            return true;
        }
        if (id!=1 || tank || core.hydrogen>=ResearchCore.GAS_CAP) return false;
        var stack=getCarried();
        if (!PhaseTank.valid(stack) || stack.getCount()!=1) return false;
        var copy=stack.copy();
        var pipe=copy.getCapability(Capabilities.FluidHandler.ITEM);
        if (pipe==null) return false;
        var sample=new FluidStack(ReactorGases.hydrogen(),ResearchCore.GAS_CAP-core.hydrogen);
        var gas=pipe.drain(sample,IFluidHandler.FluidAction.EXECUTE);
        if (gas.isEmpty() || !FluidStack.isSameFluidSameComponents(gas,sample) || gas.getAmount()>sample.getAmount()) return false;
        core.hydrogen+=gas.getAmount();
        core.setChanged();
        if (!player.hasInfiniteMaterials()) setCarried(pipe.getContainer());
        return true;
    }

    @Override public ItemStack quickMoveStack(Player player,int index) {
        if (!stillValid(player) || index<0 || index>=slots.size()) return ItemStack.EMPTY;
        var slot=slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        var stack=slot.getItem();
        var old=stack.copy();
        if (index>=36) {
            if (!moveItemStackTo(stack,0,36,true)) return ItemStack.EMPTY;
        } else if (tank || !moveItemStackTo(stack,36,OUTPUT,false)) {
            if (index<27?!moveItemStackTo(stack,27,36,false):!moveItemStackTo(stack,0,27,false)) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player,stack);
        return old;
    }
}
