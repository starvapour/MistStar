package cn.miststar;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.*;

final class RiftRing extends Item {
    static final String ID="space_rift_ring", COCOON="past_cocoon_anchor";
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"miststar");
    private static final DeferredHolder<MenuType<?>, MenuType<Socket>> MENU=MENUS.register(ID,
            ()->new MenuType<>(Socket::new,FeatureFlags.VANILLA_SET));
    private record UseWorn(boolean open) implements CustomPacketPayload {
        static final Type<UseWorn> TYPE = MiststarPayloads.type("ring");
        @Override public Type<UseWorn> type() { return TYPE; }
    }

    static void registerPayloads(PayloadRegistrar registrar) {
        registrar.playToServer(UseWorn.TYPE,ByteBufCodecs.BOOL.map(UseWorn::new,UseWorn::open),
                (msg,ctx)->useWorn((ServerPlayer)ctx.player(),msg.open));
    }

    static void register(IEventBus bus) {
        MENUS.register(bus);
        Wildlife.item(ID,RiftRing::new);
        Wildlife.item(COCOON,()->new Anchor(Cocoon.KEY));
    }

    static MenuType<Socket> menu() { return MENU.get(); }
    static void worn(boolean open) { PacketDistributor.sendToServer(new UseWorn(open)); }

    static final class Anchor extends Item {
        final ResourceKey<Level> destination;
        Anchor(ResourceKey<Level> destination) {
            super(new Properties().stacksTo(1).rarity(Rarity.EPIC));
            this.destination=destination;
        }
    }

    RiftRing() { super(new Properties().stacksTo(1).rarity(Rarity.EPIC)); }

    static ItemStack anchor(ItemStack ring) {
        return ring.getOrDefault(DataComponents.CONTAINER,ItemContainerContents.EMPTY).copyOne();
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        var stone=anchor(stack);
        lines.add((stone.isEmpty()?Component.translatable("ring.miststar.empty"):stone.getHoverName().copy()).withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("ring.miststar.use").withStyle(ChatFormatting.GRAY));
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        if (player instanceof ServerPlayer p) activate(p,()->p.getItemInHand(hand),p.isShiftKeyDown());
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand),level.isClientSide);
    }

    static void useWorn(ServerPlayer player,boolean open) { activate(player,WornRing.source(player),open); }

    private static void activate(ServerPlayer p,Supplier<ItemStack> source,boolean open) {
        if (!p.isAlive() || p.isSpectator() || p.containerMenu!=p.inventoryMenu || RingTravel.active(p)) return;
        ItemStack ring=source.get();
        if (!(ring.getItem() instanceof RiftRing)) {
            p.displayClientMessage(Component.translatable("ring.miststar.none"),true);
            return;
        }
        if (open) {
            p.openMenu(new SimpleMenuProvider((id,inv,owner)->new Socket(id,inv,source),
                    Component.translatable("menu.miststar.ring")));
        } else {
            var item=anchor(ring).getItem();
            RingTravel.start(p,item instanceof Anchor a?a.destination:null);
        }
    }

    static final class Socket extends AbstractContainerMenu {
        private final Supplier<ItemStack> source;
        private final ItemStack ring;
        Socket(int id,Inventory inventory) { this(id,inventory,null); }
        Socket(int id,Inventory inventory,Supplier<ItemStack> source) {
            super(menu(),id);
            this.source=source;
            ring=source==null?ItemStack.EMPTY:source.get();
            // 每次实际变更都写回同一枚戒指，客户端槽内容由原版菜单同步
            var socket=new SimpleContainer(1);
            if (source!=null) {
                socket.setItem(0,anchor(ring));
                socket.addListener(c->{
                    var item=c.getItem(0);
                    if (item.isEmpty()) ring.remove(DataComponents.CONTAINER);
                    else ring.set(DataComponents.CONTAINER,ItemContainerContents.fromItems(List.of(item)));
                    inventory.setChanged();
                });
            }
            addSlot(new Slot(socket,0,80,35) {
                @Override public boolean mayPlace(ItemStack stack) { return stack.getItem() instanceof Anchor; }
                @Override public int getMaxStackSize() { return 1; }
            });
            for (int row=0;row<4;row++) for (int col=0;col<9;col++) {
                int index=(row==3?0:9*(row+1))+col;
                addSlot(new Slot(inventory,index,8+18*col,row==3?142:84+18*row) {
                    @Override public boolean mayPickup(Player player) { return !(getItem().getItem() instanceof RiftRing); }
                });
            }
        }

        @Override public boolean stillValid(Player player) {
            return source==null || player.isAlive() && !ring.isEmpty() && source.get()==ring;
        }

        @Override public void clicked(int slot,int button,ClickType type,Player player) {
            if (!stillValid(player)) return;
            if (type==ClickType.SWAP && (button==40 || button>=0 && button<9)
                    && player.getInventory().getItem(button).getItem() instanceof RiftRing) return;
            super.clicked(slot,button,type,player);
        }

        @Override public ItemStack quickMoveStack(Player player,int index) {
            if (!stillValid(player) || index<0 || index>=slots.size()) return ItemStack.EMPTY;
            Slot slot=slots.get(index);
            if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
            var stack=slot.getItem();
            var original=stack.copy();
            if (index==0?!moveItemStackTo(stack,1,slots.size(),true):!moveItemStackTo(stack,0,1,false))
                return ItemStack.EMPTY;
            if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
            else slot.setChanged();
            slot.onTake(player,stack);
            return original;
        }
    }
}
