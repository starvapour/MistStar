package cn.miststar;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class KitchenMenu extends AbstractContainerMenu {
    private static final int SIZE=8;
    final String station;
    final boolean wet;
    final int machineSlots;
    private final Container contents;
    private final ContainerData data;

    KitchenMenu(int id,Inventory inv,String station) {
        this(id,inv,station,new SimpleContainer(station.equals("skillet")?8:9),new SimpleContainerData(SIZE));
    }

    KitchenMenu(int id,Inventory inv,KitchenCore core) {
        this(id,inv,core.station,core,new ContainerData() {
            @Override public int getCount() { return SIZE; }
            @Override public void set(int i,int value) {}
            @Override public int get(int i) {
                return switch (i) {
                    case 0 -> core.phase.ordinal();
                    case 1 -> core.recipe==null?0:core.recipe.index()+1;
                    case 2 -> core.progress;
                    case 3 -> core.water;
                    case 4 -> core.heat & 65535;
                    case 5 -> core.heat >>> 16;
                    case 6 -> core.total & 65535;
                    case 7 -> core.total >>> 16;
                    default -> 0;
                };
            }
        });
    }

    private KitchenMenu(int id,Inventory inv,String station,Container contents,ContainerData data) {
        super(Kitchen.MENU.get(),id);
        this.station=station;
        this.wet=!station.equals("skillet");
        this.contents=contents;
        this.machineSlots=contents.getContainerSize();
        this.data=data;
        for (int i=0;i<=KitchenCore.BOWL;i++) kitchenSlot(i,40+24*(i%3),52+30*(i/3));
        kitchenSlot(KitchenCore.FUEL,12,wet?52:67);
        kitchenSlot(KitchenCore.RESULT,187,67);
        if (wet) kitchenSlot(KitchenCore.BUCKET,12,82);
        for (int i=0;i<27;i++) addSlot(new Slot(inv,i+9,31+(i%9)*18,128+(i/9)*18));
        for (int i=0;i<9;i++) addSlot(new Slot(inv,i,31+i*18,186));
        addDataSlots(data);
    }

    private void kitchenSlot(int slot,int x,int y) {
        addSlot(new Slot(contents,slot,x,y) {
            @Override public boolean mayPlace(ItemStack stack) { return KitchenCore.accepts(station,contents,slot,stack); }
        });
    }

    KitchenCore.Phase phase() { return KitchenCore.Phase.values()[data.get(0)]; }
    int selected() { return data.get(1)-1; }
    int progress() { return data.get(2); }
    int water() { return data.get(3); }
    int heat() { return data.get(5)<<16 | data.get(4)&65535; }
    int total() { return data.get(7)<<16 | data.get(6)&65535; }

    @Override public boolean stillValid(Player player) { return contents.stillValid(player); }

    @Override public ItemStack quickMoveStack(Player player,int index) {
        if (index<0 || index>=slots.size() || !stillValid(player)) return ItemStack.EMPTY;
        var source=slots.get(index);
        if (!source.hasItem() || !source.mayPickup(player)) return ItemStack.EMPTY;
        var stack=source.getItem();
        var before=stack.copy();
        if (index<machineSlots) {
            if (!moveItemStackTo(stack,machineSlots,slots.size(),true)) return ItemStack.EMPTY;
        } else if (KitchenBook.of(station).accepts(stack.getItem())) {
            if (!moveItemStackTo(stack,0,KitchenCore.INPUTS,false)) return ItemStack.EMPTY;
        } else {
            int target=stack.is(Items.BOWL)?KitchenCore.BOWL:
                    wet && stack.is(Items.WATER_BUCKET)?KitchenCore.BUCKET:KitchenCore.FUEL;
            if (!slots.get(target).mayPlace(stack) || !moveItemStackTo(stack,target,target+1,false))
                return ItemStack.EMPTY;
        }
        if (stack.getCount()==before.getCount()) return ItemStack.EMPTY;
        if (stack.isEmpty()) source.setByPlayer(ItemStack.EMPTY);
        else source.setChanged();
        source.onTake(player,stack);
        return before;
    }
}
