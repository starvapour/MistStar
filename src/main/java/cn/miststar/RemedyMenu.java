package cn.miststar;

import cn.miststar.CampGear.Remedy;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

final class RemedyMenu extends ChestMenu {
    private final Inventory owner;
    private final InteractionHand hand;
    private final ItemStack box;
    private boolean closed;

    RemedyMenu(int id,Inventory inv) { this(id,inv,null); }

    RemedyMenu(int id,Inventory inv,InteractionHand hand) {
        super(Miststar.REMEDY_MENU.get(),id,inv,new SimpleContainer(Remedy.CAPACITY),1);
        this.owner=inv;
        this.hand=hand;
        box=hand==null?ItemStack.EMPTY:inv.player.getItemInHand(hand);
        if (hand!=null) {
            var tray=(SimpleContainer)getContainer();
            Remedy.contents(box).copyInto(tray.getItems());
            tray.addListener(c->{
                if (!stillValid(inv.player)) return;
                Remedy.store(box,tray.getItems());
                inv.setChanged();
            });
        }
    }

    // 客户端和服务端共用同一排单份槽，保留箱子菜单的布局、拖放和快速转移
    @Override protected Slot addSlot(Slot slot) {
        if (slot.container instanceof Inventory)
            return super.addSlot(new Slot(slot.container,slot.getSlotIndex(),slot.x,slot.y) {
                @Override public boolean mayPickup(Player p) { return !(getItem().getItem() instanceof Remedy); }
            });
        return super.addSlot(new Slot(slot.container,slot.getSlotIndex(),slot.x,slot.y) {
            @Override public int getMaxStackSize() { return 1; }
            @Override public boolean mayPlace(ItemStack stack) { return Remedy.accepts(stack); }
        });
    }

    @Override public boolean stillValid(Player p) {
        return !closed && p==owner.player && (hand==null || p.isAlive() && !p.isSpectator()
                && box.getItem() instanceof Remedy && p.getItemInHand(hand)==box);
    }

    @Override public void clicked(int index,int button,ClickType type,Player p) {
        if (!stillValid(p)) return;
        // 收纳袋的右键和数字键换手可能绕过常规的槽位判断
        if (index>=0 && index<Remedy.CAPACITY && (type==ClickType.CLONE
                || !getCarried().isEmpty() && !Remedy.accepts(getCarried()))) return;
        if (index>=Remedy.CAPACITY && index<slots.size() && !slots.get(index).mayPickup(p)) return;
        if (type==ClickType.SWAP && (button==40 || button>=0 && button<9)
                && owner.getItem(button).getItem() instanceof Remedy) return;
        super.clicked(index,button,type,p);
    }

    @Override public ItemStack quickMoveStack(Player p,int index) {
        if (!stillValid(p) || index<0 || index>=slots.size() || !slots.get(index).mayPickup(p)) return ItemStack.EMPTY;
        return super.quickMoveStack(p,index);
    }

    @Override public void removed(Player p) {
        closed=true;
        super.removed(p);
    }
}
