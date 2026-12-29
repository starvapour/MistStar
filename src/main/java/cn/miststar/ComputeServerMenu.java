package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class ComputeServerMenu extends AbstractContainerMenu implements RedstoneMenu {
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"miststar");
    static final DeferredHolder<MenuType<?>,MenuType<ComputeServerMenu>> TYPE=MENUS.register(ComputeServer.KIND,
            ()->IMenuTypeExtension.create((id,inv,buf)->new ComputeServerMenu(id,inv,null,buf.readUnsignedByte())));
    private static final int SIZE=28;
    private final Player owner;
    private final ComputeServer.Entity machine;
    private final ComputeServer.Shape openedShape;
    private final BlockPos openedOrigin;
    private final ContainerData data;
    private final DataSlot signal;
    final int tier;

    static void register(IEventBus bus) { MENUS.register(bus); }

    ComputeServerMenu(int id,Inventory inv,ComputeServer.Entity e,int tier) {
        super(TYPE.get(),id);
        owner=inv.player;
        machine=e;
        openedShape=e==null?ComputeServer.Shape.SINGLE:e.shape;
        openedOrigin=e==null?BlockPos.ZERO:e.origin.immutable();
        this.tier=tier;
        data=e==null?new SimpleContainerData(SIZE):new ContainerData() {
            @Override public int getCount() { return SIZE; }
            @Override public void set(int index,int value) {}
            @Override public int get(int index) {
                if (index==8) return openedShape.ordinal();
                if (index>=9 && index<=13) return e.exterior(MachinePorts.side(e.getBlockState().getValue(Machines.FACING),index-9))
                        ?e.side(index-9):-1;
                if (index==26) return e.pull?1:0;
                if (index==27) return e.push?1:0;
                int value=switch (index) {
                    case 0,1 -> e.totalStored();
                    case 2,3 -> e.totalCapacity();
                    case 4,5 -> e.flow();
                    case 6,7 -> e.limit();
                    case 14,15 -> e.totalCost();
                    case 16,17 -> e.totalInput();
                    case 18,19 -> e.water();
                    case 20,21 -> e.steam();
                    case 22,23 -> e.coolantCapacity();
                    case 24,25 -> e.coolantRate();
                    default -> 0;
                };
                return (index&1)==0?value&65535:value>>>16;
            }
        };
        for (int row=0;row<3;row++) for (int col=0;col<9;col++)
            addSlot(new Slot(inv,9+9*row+col,8+18*col,127+18*row));
        for (int col=0;col<9;col++) addSlot(new Slot(inv,col,8+18*col,185));
        addDataSlots(data);
        signal=addDataSlot(MachineRedstone.slot(machine));
    }

    @Override public int signalState() { return signal.get(); }

    private int read(int i) { return MachineMenu.join(data.get(i),data.get(i+1)); }
    int value(int i) { return i==16?read(16):data.get(i); }
    // 侧栏的开关编号与算力高位及机组尺寸重叠
    int panelValue(int id) { return value(id==7 || id==8?id+19:id); }
    int energy() { return read(0); }
    int capacity() { return read(2); }
    int flow() { return read(4); }
    int limit() { return read(6); }
    int cost() { return read(14); }
    int water() { return read(18); }
    int steam() { return read(20); }
    int coolantCapacity() { return read(22); }
    int coolantRate() { return read(24); }
    ComputeServer.Shape shape() { return ComputeServer.Shape.values()[value(8)]; }
    boolean cooling() { return shape()!=ComputeServer.Shape.SINGLE; }

    // 拆阵后服务器可单独运转，原阵列的面板不可继续操作这台单机。
    @Override public boolean stillValid(Player player) {
        return player==owner && player.isAlive() && !player.isRemoved() && !player.isSpectator()
                && machine!=null && !machine.isRemoved() && machine.getLevel()==player.level()
                && ComputeServer.usable(tier) && machine.assembled() && machine.intact()
                && machine.shape==openedShape && machine.origin.equals(openedOrigin)
                && player.level().hasChunkAt(machine.getBlockPos()) && Container.stillValidBlockEntity(machine,player);
    }

    @Override public boolean clickMenuButton(Player player,int id) {
        if (!stillValid(player) || player.containerMenu!=this
                || !player.mayBuild() || !player.level().mayInteract(player,machine.getBlockPos())) return false;
        if (id==MachineRedstone.BUTTON) return player.level().mayInteract(player,machine.signalOwner().getBlockPos())
                && MachineRedstone.cycle(machine);
        if (id==7 || id==8) {
            if (!machine.cooling()) return false;
            machine.setActive(id==7?!machine.pull:machine.pull,id==8?!machine.push:machine.push);
            return true;
        }
        int index=id>=25 && id<=29?id-25:id>=9 && id<=13?id-9:id;
        if (index<0 || index>=5) return false;
        int mode=value(index+9);
        if (mode<0) return false;
        var options=machine.portOptions();
        machine.setPort(index,id>=9 && id<=13?options.next(mode,false,machine.signalPort()):options.toggle(mode,id>=25));
        return true;
    }

    @Override public ItemStack quickMoveStack(Player player,int index) {
        if (index<0 || index>=slots.size() || player!=owner || machine!=null && !stillValid(player)) return ItemStack.EMPTY;
        var slot=getSlot(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var stack=slot.getItem();
        var before=stack.copy();
        if (!moveItemStackTo(stack,index<27?27:0,index<27?36:27,false)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player,stack);
        return before;
    }
}
