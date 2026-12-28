package cn.miststar;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gameevent.GameEvent;

// 窗口绑定服务端的罐体实例。客户端只选择上、下口和模式，不提供目标坐标。
final class TankPortMenu extends AbstractContainerMenu {
    private final Player owner;
    private final PhaseTank.Vessel tank;
    private final DataSlot model=DataSlot.standalone();
    private final DataSlot top=DataSlot.standalone(),bottom=DataSlot.standalone();

    TankPortMenu(int id,Inventory inventory) { this(id,inventory,null); }

    private TankPortMenu(int id,Inventory inventory,PhaseTank.Vessel tank) {
        super(Miststar.TANK_PORT_MENU.get(),id);
        this.owner=inventory.player;
        this.tank=tank;
        top.set(PhaseTank.Mode.OFF.ordinal());
        bottom.set(PhaseTank.Mode.OFF.ordinal());
        if (tank!=null) model.set(tank.tier()*2+(tank.gas()?1:0));
        syncPorts();
        addDataSlot(model);
        addDataSlot(top);
        addDataSlot(bottom);
    }

    static boolean open(Player player,PhaseTank.Vessel tank) {
        if (!(player instanceof ServerPlayer sp) || sp.containerMenu!=sp.inventoryMenu
                || !sp.inventoryMenu.getCarried().isEmpty() || !allowed(sp,tank)) return false;
        return sp.openMenu(new SimpleMenuProvider((id,inv,p)->new TankPortMenu(id,inv,tank),
                tank.getBlockState().getBlock().getName())).isPresent();
    }

    private static boolean allowed(Player player,PhaseTank.Vessel tank) {
        var level=player.level();
        var pos=tank.getBlockPos();
        return !player.isRemoved() && player.isAlive() && !player.isSpectator() && player.mayBuild()
                && tank.getLevel()==level && !tank.isRemoved() && tank.tier()>=2
                && player.canInteractWithBlock(pos,0) && level.hasChunkAt(pos)
                && level.getBlockEntity(pos)==tank && level.mayInteract(player,pos);
    }

    int tier() { return model.get()/2; }
    boolean gas() { return (model.get()&1)!=0; }
    PhaseTank.Mode mode(Direction side) {
        return PhaseTank.Mode.ALL[(side==Direction.UP?top:bottom).get()];
    }

    static int button(Direction side,PhaseTank.Mode mode) {
        return (side==Direction.UP?0:PhaseTank.Mode.ALL.length)+mode.ordinal();
    }

    @Override public boolean stillValid(Player player) {
        return owner==player && (tank==null?player.level().isClientSide:allowed(player,tank));
    }

    @Override public boolean clickMenuButton(Player player,int button) {
        int count=PhaseTank.Mode.ALL.length;
        if (tank==null || button<0 || button>=2*count || player.containerMenu!=this || !stillValid(player)) return false;
        var side=button<count?Direction.UP:Direction.DOWN;
        var mode=PhaseTank.Mode.ALL[button%count];
        if (!mode.available(tank.tier()) || !player.mayUseItemAt(tank.getBlockPos(),side,ItemStack.EMPTY)) return false;
        if (mode!=tank.mode(side)) {
            tank.setMode(side,mode);
            player.level().gameEvent(player,GameEvent.BLOCK_CHANGE,tank.getBlockPos());
            broadcastChanges();
        }
        return true;
    }

    private void syncPorts() {
        if (tank==null || tank.isRemoved()) return;
        top.set(tank.mode(Direction.UP).ordinal());
        bottom.set(tank.mode(Direction.DOWN).ordinal());
    }

    @Override public void broadcastChanges() {
        syncPorts();
        super.broadcastChanges();
    }

    @Override public ItemStack quickMoveStack(Player player,int slot) { return ItemStack.EMPTY; }
}
