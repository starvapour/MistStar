package cn.miststar;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class MachineMenu extends AbstractContainerMenu {
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"miststar");
    static final DeferredHolder<MenuType<?>,MenuType<MachineMenu>> TYPE=MENUS.register("machine",
            ()->IMenuTypeExtension.create((id,inv,buf)->new MachineMenu(id,inv,
                    inv.player.level().getBlockEntity(buf.readBlockPos()) instanceof MachineEntity e?e:null)));
    static final int CLEAR=31, MARK=32;
    private final Player owner;
    private final MachineEntity machine;
    private final ContainerData data;
    final int tier;
    final boolean freezer, alloy;

    static void register(IEventBus bus) { MENUS.register(bus); }

    MachineMenu(int window,Inventory inv,MachineEntity e) {
        super(TYPE.get(),window);
        owner=inv.player;
        machine=e;
        // 打开消息和拆机可能先后到达，客户端仍需接收原菜单的槽位和数据
        Container inventory=e==null?new SimpleContainer(4):e;
        data=e==null?new SimpleContainerData(17):e.data;
        tier=e==null?-1:e.tier;
        freezer=e!=null && e.kind.equals("freezer");
        alloy=e!=null && e.kind.equals("alloy");
        machineSlot(inventory,0,freezer || alloy?43:55,43,true);
        machineSlot(inventory,1,68,43,freezer || alloy);
        machineSlot(inventory,2,134,43,true);
        machineSlot(inventory,3,10,77,tier>=2);
        for (int row=0;row<3;row++) for (int col=0;col<9;col++)
            addSlot(new Slot(inv,9+9*row+col,8+18*col,116+18*row));
        for (int col=0;col<9;col++) addSlot(new Slot(inv,col,8+18*col,174));
        addDataSlots(data);
    }

    private void machineSlot(Container inventory,int position,int x,int y,boolean active) {
        addSlot(new Slot(inventory,position,x,y) {
            @Override public boolean isActive() { return active; }
            @Override public boolean mayPickup(Player player) { return active; }
            @Override public boolean mayPlace(ItemStack stack) {
                return active && position!=2 && machine!=null && machine.canPlaceItem(position,stack);
            }
            @Override public void onTake(Player player,ItemStack stack) {
                super.onTake(player,stack);
                if (position==2 && player instanceof ServerPlayer server) machine.award(server);
            }
        });
    }

    int value(int id) { return data.get(id); }
    int energy() { return (value(2)&65535) | (value(3)<<16); }
    boolean hasMarker() { return alloy && tier>=3; }
    MachineRecipe locked() { return hasMarker() && value(14)>=0?machine.locked():null; }

    boolean canMark(ItemStack sample) {
        if (!hasMarker() || sample.isEmpty()) return false;
        for (var recipe:MachineRecipe.all(owner.level())) {
            var r=recipe.value();
            if (r.kind().equals("alloy") && r.secondCount()>0 && r.output().is(sample.getItem())) return true;
        }
        return false;
    }

    @Override public boolean stillValid(Player player) {
        return player==owner && player.isAlive() && machine!=null && machine.getLevel()==player.level()
                && !machine.isRemoved() && machine.stillValid(player);
    }

    @Override public boolean clickMenuButton(Player player,int id) {
        if (player.containerMenu!=this || !stillValid(player) || player.isSpectator()
                || !player.mayBuild() || !player.level().mayInteract(player,machine.getBlockPos())) return false;
        if (id>=CLEAR) {
            if (!hasMarker()) return false;
            if (id==CLEAR) return machine.pin(ItemStack.EMPTY);
            // 标记只传物品编号，成品类型与配方由服务端重新核对
            Item item=Item.byId(id-MARK);
            if (item==null || Item.getId(item)!=id-MARK) return false;
            var sample=new ItemStack(item);
            return canMark(sample) && machine.pin(sample);
        }
        boolean allowed=switch (id) {
            case 7,8 -> tier>=3;
            case 9,10,11,12,13 -> tier>=2;
            case 15 -> hasMarker() && value(14)>=0;
            case 20,21,22,23,24 -> freezer && tier>=2;
            default -> false;
        };
        return allowed && machine.setting(id);
    }

    @Override public ItemStack quickMoveStack(Player player,int index) {
        if (!stillValid(player) || index<0 || index>=slots.size()) return ItemStack.EMPTY;
        var slot=getSlot(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var stack=slot.getItem();
        var before=stack.copy();
        if (index<4) {
            if (!moveItemStackTo(stack,4,slots.size(),true)) return ItemStack.EMPTY;
        } else {
            // 原版合并已有物品时不会检查 mayPlace，逐格验证配方限制
            for (int i=0;i<4;i++)
                if (getSlot(i).mayPlace(stack) && moveItemStackTo(stack,i,i+1,false)) break;
            if (stack.getCount()==before.getCount()) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player,stack);
        return before;
    }
}
