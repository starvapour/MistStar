package cn.miststar;

import java.util.ArrayList;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

@EventBusSubscriber(modid="miststar")
final class PlayerLetterMenu extends AbstractContainerMenu {
    static final int COUNT=5, LIMIT=1024;
    private final SimpleContainer attachments=new SimpleContainer(COUNT);
    private final UUID to;
    private final Player owner;

    PlayerLetterMenu(int id,Inventory inv) { this(id,inv,null); }

    PlayerLetterMenu(int id,Inventory inv,UUID to) {
        super(Miststar.PLAYER_LETTER_MENU.get(),id);
        this.to=to;
        owner=inv.player;
        for (int i=0;i<COUNT;i++) addSlot(new Slot(attachments,i,11+i*18,97));
        for (int i=0;i<27;i++) addSlot(new Slot(inv,i+9,28+i%9*18,133+i/9*18));
        for (int i=0;i<9;i++) addSlot(new Slot(inv,i,28+i*18,191));
    }

    static void open(ServerPlayer player,UUID to,String name) {
        if (player.containerMenu!=player.inventoryMenu || !player.inventoryMenu.getCarried().isEmpty()
                || !player.isAlive() || player.isSpectator() || player.getUUID().equals(to)) return;
        player.openMenu(new SimpleMenuProvider((id,inv,p)->new PlayerLetterMenu(id,inv,to),
                Component.translatable("mail.miststar.player.write_to",name)));
    }

    @Override public boolean stillValid(Player player) {
        return player==owner && player.isAlive() && !player.isSpectator();
    }

    boolean empty() { return attachments.isEmpty(); }

    void send(ServerPlayer player,String text) {
        if (player.containerMenu!=this || !stillValid(player) || text.length()>LIMIT || text.isBlank() && empty()) return;
        // 附件只取自服务端菜单，投递成功才解除退回义务
        var items=new ArrayList<ItemStack>(COUNT);
        for (int i=0;i<COUNT;i++) items.add(attachments.getItem(i));
        if (!PlayerMail.deliver(player,to,text,items)) return;
        attachments.clearContent();
        back(player);
    }

    private void back(ServerPlayer player) {
        player.closeContainer();
        PlayerMail.back(player,to);
    }

    @Override public boolean clickMenuButton(Player player,int action) {
        if (action!=0 || !(player instanceof ServerPlayer server) || server.containerMenu!=this || !stillValid(player)) return false;
        back(server);
        return true;
    }

    @Override public ItemStack quickMoveStack(Player player,int index) {
        if (!stillValid(player) || index<0 || index>=slots.size()) return ItemStack.EMPTY;
        var slot=slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var stack=slot.getItem();
        var original=stack.copy();
        if (!(index<COUNT ? moveItemStackTo(stack,COUNT,slots.size(),true) : moveItemStackTo(stack,0,COUNT,false)))
            return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player,stack);
        return original;
    }

    @Override public void removed(Player player) {
        super.removed(player);
        if (player instanceof ServerPlayer) clearContainer(player,attachments);
    }

    // 断线时玩家存档早于容器清理，先收回未寄出的附件和鼠标上的物品
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !p.isAlive()
                || !(p.containerMenu instanceof PlayerLetterMenu menu)) return;
        var inv=p.getInventory();
        inv.placeItemBackInInventory(menu.getCarried(),false);
        menu.setCarried(ItemStack.EMPTY);
        for (int i=0;i<COUNT;i++) inv.placeItemBackInInventory(menu.attachments.removeItemNoUpdate(i),false);
    }
}
