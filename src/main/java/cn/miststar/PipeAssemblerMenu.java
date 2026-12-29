package cn.miststar;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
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

final class PipeAssemblerMenu extends AbstractContainerMenu implements RedstoneMenu {
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"miststar");
    static final DeferredHolder<MenuType<?>,MenuType<PipeAssemblerMenu>> TYPE=MENUS.register(PipeAssembler.KIND,
            ()->IMenuTypeExtension.create((id,inv,buf)->new PipeAssemblerMenu(id,inv,null,buf.readUnsignedByte())));

    private static final int SIZE=24;
    private final Player owner;
    private final PipeAssembler.Entity machine;
    private final ContainerData data;
    private final DataSlot signal;
    private final SimpleContainer inventory;
    final int tier;

    static void register(IEventBus bus) { MENUS.register(bus); }

    PipeAssemblerMenu(int id,Inventory inv,PipeAssembler.Entity machine,int tier) {
        super(TYPE.get(),id);
        this.tier=tier;
        owner=inv.player;
        this.machine=machine;
        inventory=machine==null?new SimpleContainer(11):machine.inventory;
        data=machine==null?new SimpleContainerData(SIZE):new ContainerData() {
            @Override public int getCount() { return SIZE; }
            @Override public void set(int index,int value) {}
            @Override public int get(int index) {
                if (index==0) return machine.progress;
                if (index==1) return machine.duration();
                if (index==4) return machine.wear;
                if (index==5) return (machine.split?1:0)|(machine.armed?2:0);
                if (index==6) return machine.armed?machine.mask:PipeAssembler.Entity.channels(inventory);
                if (index==7) return machine.pull?1:0;
                if (index==8) return machine.push?1:0;
                if (index>=9 && index<=13) return machine.sides[index-9];
                int n=switch (index) {
                    case 2,3 -> machine.energy;
                    case 14,15 -> machine.capacity();
                    case 16,17 -> machine.cost();
                    case 18,19 -> machine.burnTime;
                    case 20,21 -> machine.burnDuration;
                    case 22,23 -> machine.rate();
                    default -> 0;
                };
                return (index&1)==0?n&65535:n>>>16;
            }
        };
        for (int i=0;i<10;i++) {
            int slot=i;
            addSlot(new Slot(inventory,i,left(i%5),i<5?48:94) {
                @Override public boolean mayPlace(ItemStack stack) {
                    return PipeAssembler.Entity.accepts(tier,armed()?mask():0,split(),inventory,slot,stack);
                }
                @Override public boolean isActive() {
                    return hasItem() || (split()?slot==0 || slot>=5:slot==5 || slot<5);
                }
            });
        }
        if (tier!=0) addSlot(new Slot(inventory,10,9,94) {
            @Override public boolean mayPlace(ItemStack stack) {
                return tier==1?LogisticsDriver.Entity.burnValue(stack)>0:LogisticsDriver.Entity.acceptsBattery(stack);
            }
            @Override public int getMaxStackSize(ItemStack stack) {
                return tier==1 || EquipmentEnergy.source(stack)>0?super.getMaxStackSize(stack):1;
            }
        });
        for (int row=0;row<3;row++) for (int col=0;col<9;col++)
            addSlot(new Slot(inv,9+9*row+col,8+18*col,136+18*row));
        for (int col=0;col<9;col++) addSlot(new Slot(inv,col,8+18*col,194));
        addDataSlots(data);
        signal=addDataSlot(MachineRedstone.slot(machine));
    }

    @Override public int signalState() { return signal.get(); }

    static int left(int column) { return 39+26*column; }
    int value(int index) { return data.get(index); }
    int read(int index) { return MachineMenu.join(value(index),value(index+1)); }
    int mask() { return value(6); }
    boolean split() { return (value(5)&1)!=0; }
    boolean armed() { return (value(5)&2)!=0; }
    boolean canStart() { return split() || Integer.bitCount(mask())>=2; }
    boolean canSwitch() {
        if (value(0)!=0) return false;
        for (int i=0;i<10;i++) if (getSlot(i).hasItem()) return false;
        return true;
    }

    private boolean insert(ItemStack stack,int end) {
        for (int i=0;i<end;i++) if (getSlot(i).mayPlace(stack) && moveItemStackTo(stack,i,i+1,false)) return true;
        return false;
    }

    @Override public boolean stillValid(Player player) {
        return player==owner && player.isAlive() && !player.isRemoved() && !player.isSpectator()
                && machine!=null && !machine.isRemoved() && machine.getLevel()==player.level()
                && player.level().hasChunkAt(machine.getBlockPos()) && Container.stillValidBlockEntity(machine,player);
    }

    @Override public boolean clickMenuButton(Player player,int id) {
        if (player.containerMenu!=this || !stillValid(player) || !player.mayBuild()
                || !player.level().mayInteract(player,machine.getBlockPos())) return false;
        if (id==MachineRedstone.BUTTON) return !machine.busy() && MachineRedstone.cycle(machine);
        return machine.setting(id);
    }

    @Override public ItemStack quickMoveStack(Player player,int index) {
        if (player!=owner || index<0 || index>=slots.size() || machine!=null && (!stillValid(player) || machine.busy()))
            return ItemStack.EMPTY;
        var slot=getSlot(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var source=slot.getItem();
        var before=source.copy();
        int start=slots.size()-36;
        int hotbar=start+27;
        if (index<start) {
            if (!moveItemStackTo(source,start,slots.size(),true)) return ItemStack.EMPTY;
        } else if (insert(source,start)) {
            inventory.setChanged();
        } else if (index<hotbar?!moveItemStackTo(source,hotbar,slots.size(),false):!moveItemStackTo(source,start,hotbar,false)) {
            return ItemStack.EMPTY;
        }
        if (source.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player,source);
        return before;
    }
}
