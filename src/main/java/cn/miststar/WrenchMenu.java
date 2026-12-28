package cn.miststar;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class WrenchMenu extends AbstractContainerMenu {
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"miststar");
    static final DeferredHolder<MenuType<?>,MenuType<WrenchMenu>> TYPE=MENUS.register("machine_wrench",
            ()->new MenuType<>((id,inv)->new WrenchMenu(id,inv,null),FeatureFlags.VANILLA_SET));
    private final Player owner;
    private final InteractionHand hand;
    private final ItemStack tool;
    private final SimpleContainerData data=new SimpleContainerData(3);

    static void register(IEventBus bus) { MENUS.register(bus); }

    private WrenchMenu(int id,Inventory inv,InteractionHand hand) {
        super(TYPE.get(),id);
        this.hand=hand;
        owner=inv.player;
        tool=hand==null?ItemStack.EMPTY:owner.getItemInHand(hand);
        data.set(2,hand==InteractionHand.OFF_HAND?1:0);
        sync();
        addDataSlots(data);
    }

    static void open(ServerPlayer player,InteractionHand hand) {
        var tool=player.getItemInHand(hand);
        if (player.containerMenu==player.inventoryMenu && player.inventoryMenu.getCarried().isEmpty()
                && MachineWrench.adjustable(tool) && player.isAlive() && !player.isSpectator())
            player.openMenu(new SimpleMenuProvider((id,inv,p)->new WrenchMenu(id,inv,hand),tool.getHoverName()));
    }

    static Component label(int id) {
        return Component.translatable("wrench.miststar."+switch (id) {
            case 0 -> "dismantle";
            case 1 -> "configure";
            default -> "network";
        });
    }

    int mode() { return data.get(0); }
    boolean network() { return data.get(1)!=0; }
    ItemStack icon() { return owner.getItemInHand(data.get(2)==0?InteractionHand.MAIN_HAND:InteractionHand.OFF_HAND); }

    private void sync() {
        data.set(0,MachineWrench.mode(tool));
        data.set(1,MachineWrench.network(tool)?1:0);
    }

    @Override public boolean stillValid(Player player) {
        return player==owner && player.isAlive() && !player.isRemoved() && !player.isSpectator()
                && (hand==null?player.level().isClientSide:
                    player.getItemInHand(hand)==tool && MachineWrench.adjustable(tool));
    }

    @Override public boolean clickMenuButton(Player player,int button) {
        if (hand==null || player.containerMenu!=this || !stillValid(player)
                || button<0 || button>2 || button==2 && mode()!=1) return false;
        MachineWrench.setMode(tool,button==2?mode():button,button==2?!network():network());
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
        sync();
        broadcastChanges();
        return true;
    }

    @Override public ItemStack quickMoveStack(Player player,int slot) { return ItemStack.EMPTY; }
}
