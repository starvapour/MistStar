package cn.miststar;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

final class TowelMenu extends AbstractContainerMenu {
    private final InteractionHand hand;
    private final ItemStack towel;
    private final Inventory owner;
    private final DataSlot seal=DataSlot.standalone();
    private boolean closed;

    TowelMenu(int id,Inventory inv) { this(id,inv,null); }

    TowelMenu(int id,Inventory inv,InteractionHand hand) {
        super(Miststar.TOWEL_MENU.get(),id);
        owner=inv;
        this.hand=hand;
        towel=hand==null?ItemStack.EMPTY:inv.player.getItemInHand(hand);
        var pocket=new SimpleContainer(1);
        addDataSlot(seal);
        if (hand!=null) {
            seal.set(PrismaticTowel.locked(towel)?1:0);
            pocket.setItem(0,PrismaticTowel.content(towel));
            pocket.addListener(c->{
                if (!stillValid(inv.player) || locked()) return;
                PrismaticTowel.setContent(towel,c.getItem(0));
                inv.setChanged();
            });
        }
        addSlot(new Slot(pocket,0,80,29) {
            @Override public int getMaxStackSize() { return 1; }
            @Override public boolean mayPlace(ItemStack item) { return !locked() && PrismaticTowel.accepts(item); }
            @Override public boolean mayPickup(Player p) { return !locked() && stillValid(p); }
        });
        for (int row=0;row<4;row++) for (int col=0;col<9;col++) {
            int index=(row==3?0:9*(row+1))+col;
            addSlot(new Slot(inv,index,8+18*col,row==3?142:84+18*row) {
                @Override public boolean mayPickup(Player p) { return !(getItem().getItem() instanceof PrismaticTowel); }
            });
        }
    }

    boolean locked() { return hand==null?seal.get()!=0:PrismaticTowel.locked(towel); }

    @Override public boolean stillValid(Player p) {
        return !closed && p==owner.player && (hand==null || p.isAlive() && !p.isSpectator()
                && towel.getItem() instanceof PrismaticTowel && p.getItemInHand(hand)==towel
                && (!(p instanceof ServerPlayer server) || !Transit.active(server)));
    }

    @Override public void removed(Player p) {
        closed=true;
        super.removed(p);
    }

    @Override public boolean canDragTo(Slot slot) { return slot!=slots.get(0) && super.canDragTo(slot); }

    @Override public void clicked(int index,int button,ClickType type,Player p) {
        if (!stillValid(p)) return;
        // 原版收纳袋可在常规 mayPickup 判断之前接管右键，先挡住受保护槽位
        if (index==0 && (locked() || type==ClickType.CLONE
                || !getCarried().isEmpty() && !PrismaticTowel.accepts(getCarried()))) return;
        if (index>0 && index<slots.size() && slots.get(index).getItem().getItem() instanceof PrismaticTowel) return;
        if (type==ClickType.SWAP && (button==40 || button>=0 && button<9)
                && owner.getItem(button).getItem() instanceof PrismaticTowel) return;
        super.clicked(index,button,type,p);
    }

    @Override public ItemStack quickMoveStack(Player p,int index) {
        if (!stillValid(p) || locked() || index<0 || index>=slots.size()) return ItemStack.EMPTY;
        var slot=slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(p)) return ItemStack.EMPTY;
        var stack=slot.getItem();
        var original=stack.copy();
        if (index!=0) {
            var pocket=slots.get(0);
            if (pocket.hasItem() || !pocket.mayPlace(stack)) return ItemStack.EMPTY;
            var one=slot.remove(1);
            pocket.setByPlayer(one);
            slot.onTake(p,one);
        } else {
            if (!moveItemStackTo(stack,1,slots.size(),true)) return ItemStack.EMPTY;
            slot.setByPlayer(ItemStack.EMPTY);
            slot.onTake(p,original);
        }
        return original;
    }
}
