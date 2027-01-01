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

final class RocketMenu extends AbstractContainerMenu {
    static final int PHASE=0,FE_LOW=1,FE_HIGH=2,HYDROGEN=3,OXYGEN=4,PROGRESS=5,TOTAL=6,SELECTION=7,
            STAGE=8,FLIGHT=9,CREW=10,COUNT=11;
    static final int PREV=0,NEXT=1,BOARD=2,CHECK=3;
    final String name;
    final int kind;
    final boolean pad;
    final BlockPos pos;
    private final RocketCore core;
    private final ContainerData data;
    private final Player owner;

    RocketMenu(int id,Inventory inv,BlockPos pos,int kind) { this(id,inv,pos,kind,null); }

    RocketMenu(int id,Inventory inv,RocketCore controller) {
        this(id,inv,controller.getBlockPos(),controller.kind,controller);
        controller.visit((ServerPlayer)inv.player);
    }

    private RocketMenu(int id,Inventory inv,BlockPos pos,int kind,RocketCore controller) {
        super(Rocket.MENU.get(),id);
        this.kind=kind;
        this.pos=pos;
        name=RocketPlan.IDS.get(kind);
        pad=RocketPlan.PAD.equals(name);
        owner=inv.player;
        core=controller;
        data=core==null?new SimpleContainerData(COUNT):new ContainerData() {
            @Override public int get(int i) { return core.data(i); }
            @Override public void set(int i,int value) {}
            @Override public int getCount() { return COUNT; }
        };
        addDataSlots(data);
        var contents=core==null?new SimpleContainer(7):core.cargo;
        for (int i=0;i<7;i++) {
            int index=i;
            int x=i==6?136:29+22*(i%3);
            int y=i==6?51:41+22*(i/3);
            addSlot(new Slot(contents,i,x,y) {
                @Override public boolean mayPlace(ItemStack stack) { return RocketCore.accepts(name,index,stack); }
                @Override public boolean mayPickup(Player player) { return index!=6 || !pad || value(FLIGHT)<0; }
                @Override public int getMaxStackSize() { return index==6 && pad?1:super.getMaxStackSize(); }
            });
        }
        for (int row=0;row<4;row++) for (int col=0;col<9;col++) {
            int index=(row==3?0:9*(row+1))+col;
            addSlot(new Slot(inv,index,37+18*col,row==3?187:129+18*row));
        }
    }

    int value(int i) { return data.get(i); }
    int energy() { return value(FE_HIGH)<<15 | value(FE_LOW); }
    int progress(int width) { return Math.min(width,value(PROGRESS)*width/Math.max(1,value(TOTAL))); }

    @Override public boolean stillValid(Player player) {
        return owner==player && (core==null?player.level().isClientSide:core.cargo.stillValid(player) && player.mayBuild());
    }

    @Override public boolean clickMenuButton(Player player,int button) {
        if (!(player instanceof ServerPlayer p) || player.containerMenu!=this || !stillValid(player) || !getCarried().isEmpty()) return false;
        if (button==CHECK) {
            core.inspect();
            p.displayClientMessage(core.fault(),false);
            return true;
        }
        if (pad) return button==BOARD && core.board(p);
        if (button!=PREV && button!=NEXT) return false;
        core.select(button==PREV?-1:1);
        return true;
    }

    @Override public ItemStack quickMoveStack(Player player,int index) {
        if (index<0 || index>=slots.size() || !stillValid(player)) return ItemStack.EMPTY;
        var slot=slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var item=slot.getItem();
        var copy=item.copy();
        boolean moved=index<7?moveItemStackTo(item,7,slots.size(),true)
                :pad && !RocketCore.destination(item).isEmpty()?moveItemStackTo(item,6,7,false):moveItemStackTo(item,0,6,false);
        if (!moved) return ItemStack.EMPTY;
        if (item.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player,item);
        return copy;
    }
}
