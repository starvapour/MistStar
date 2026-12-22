package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

final class FigurineLightMenu extends AbstractContainerMenu {
    private final Player owner;
    private final Figurines.Display display;
    private final DataSlot model=DataSlot.standalone();
    private final DataSlot light=DataSlot.standalone();

    FigurineLightMenu(int id,Inventory inventory) { this(id,inventory,null); }
    private FigurineLightMenu(int id,Inventory inventory,Figurines.Display display) {
        super(Miststar.FIGURINE_LIGHT_MENU.get(),id);
        owner=inventory.player;
        this.display=display;
        model.set(display==null?-1:((Figurines.Plinth)display.getBlockState().getBlock()).index);
        light.set(display==null?0:display.getBlockState().getValue(BlockStateProperties.LEVEL));
        addDataSlot(model);
        addDataSlot(light);
    }

    int model() { return model.get(); }
    int light() { return light.get(); }

    // 原版菜单只回传窗口编号和亮度，坐标、维度及目标实例由服务端保留
    static boolean open(Player player,BlockPos pos) {
        if (!(player instanceof ServerPlayer sp) || sp.containerMenu!=sp.inventoryMenu
                || !sp.inventoryMenu.getCarried().isEmpty() || !sp.serverLevel().hasChunkAt(pos)
                || !(sp.serverLevel().getBlockEntity(pos) instanceof Figurines.Display display)
                || !allowed(sp,display)) return false;
        return sp.openMenu(new SimpleMenuProvider((id,inv,p)->new FigurineLightMenu(id,inv,display),
                Component.translatable("menu.miststar.figurine_light"))).isPresent();
    }

    private static boolean allowed(Player player,Figurines.Display target) {
        var w=player.level();
        var pos=target.getBlockPos();
        return player.isAlive() && !player.isRemoved() && !player.isSpectator() && player.mayBuild()
                && !target.isRemoved() && target.getLevel()==w && player.canInteractWithBlock(pos,0)
                && w.hasChunkAt(pos) && w.mayInteract(player,pos) && w.getBlockEntity(pos)==target
                && w.getBlockState(pos).getBlock() instanceof Figurines.Plinth;
    }

    @Override public boolean stillValid(Player player) {
        return owner==player && (display==null?player.level().isClientSide:allowed(player,display));
    }

    @Override public boolean clickMenuButton(Player player,int value) {
        if (value<0 || value>15 || display==null || player.containerMenu!=this || !stillValid(player)) return false;
        var state=display.getBlockState();
        if (state.getValue(BlockStateProperties.LEVEL)==value) return true;
        if (!player.level().setBlockAndUpdate(display.getBlockPos(),state.setValue(BlockStateProperties.LEVEL,value))) return false;
        broadcastChanges();
        return true;
    }

    @Override public void broadcastChanges() {
        if (display!=null && !display.isRemoved()) light.set(display.getBlockState().getValue(BlockStateProperties.LEVEL));
        super.broadcastChanges();
    }

    @Override public ItemStack quickMoveStack(Player player,int slot) { return ItemStack.EMPTY; }
}
