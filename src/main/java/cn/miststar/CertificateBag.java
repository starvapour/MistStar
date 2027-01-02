package cn.miststar;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class CertificateBag extends Item {
    static final String ID="angler_wallet";
    static final int CAPACITY=1024, ROWS=9;
    private static final String KEY="miststar:certificates", COUNT="miststar:entries";
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"miststar");
    static final DeferredHolder<MenuType<?>,MenuType<Menu>> MENU=MENUS.register(ID,
            ()->new MenuType<>(Menu::new,FeatureFlags.VANILLA_SET));

    static void register(IEventBus bus) {
        MENUS.register(bus);
        Wildlife.item(ID,CertificateBag::new);
    }

    private CertificateBag() { super(new Properties().stacksTo(1)); }

    static int count(ItemStack bag) {
        return bag.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getInt(COUNT);
    }

    private static boolean valid(ItemStack stack) {
        return stack.is(Wildlife.get(CatchCertificate.ID)) && stack.getCount()==1
                && !CatchCertificate.data(stack).getString("Species").isEmpty();
    }

    // 压缩随物品携带的原始证书，避免每张证书的重复字段占用同步带宽
    static List<ItemStack> read(Player player,ItemStack bag) {
        var data=bag.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
        var list=new ArrayList<ItemStack>();
        if (!data.contains(KEY)) return data.getInt(COUNT)==0?list:null;
        var bytes=data.getByteArray(KEY);
        if (bytes.length>65536) return null;
        try {
            var root=NbtIo.readCompressed(new ByteArrayInputStream(bytes),NbtAccounter.create(4194304));
            var tags=root.getList("Pages",Tag.TAG_COMPOUND);
            if (tags.size()>CAPACITY || tags.size()!=data.getInt(COUNT)) return null;
            for (int i=0;i<tags.size();i++) {
                var stack=ItemStack.parseOptional(player.registryAccess(),tags.getCompound(i));
                if (!valid(stack)) return null;
                list.add(stack);
            }
            return list;
        } catch (IOException | RuntimeException ex) {
            return null;
        }
    }

    static boolean write(Player player,ItemStack bag,List<ItemStack> pages) {
        if (pages.size()>CAPACITY) return false;
        var tags=new ListTag();
        for (var stack:pages) {
            if (!valid(stack)) return false;
            tags.add(stack.save(player.registryAccess()));
        }
        var root=new CompoundTag();
        root.put("Pages",tags);
        var buffer=new ByteArrayOutputStream();
        try {
            NbtIo.writeCompressed(root,buffer);
            if (buffer.size()>65536) return false;
            NbtIo.readCompressed(new ByteArrayInputStream(buffer.toByteArray()),NbtAccounter.create(4194304));
        } catch (IOException | RuntimeException ex) {
            return false;
        }
        CustomData.update(DataComponents.CUSTOM_DATA,bag,data->{
            if (pages.isEmpty()) {
                data.remove(KEY);
                data.remove(COUNT);
            } else {
                data.putByteArray(KEY,buffer.toByteArray());
                data.putInt(COUNT,pages.size());
            }
        });
        player.getInventory().setChanged();
        return true;
    }

    static boolean store(Player player, ItemStack certificate) {
        if (!(player instanceof ServerPlayer) || !valid(certificate)) return false;
        var inv=player.getInventory();
        for (int i=0;i<inv.getContainerSize();i++) {
            var bag=inv.getItem(i);
            if (!(bag.getItem() instanceof CertificateBag) || count(bag)>=CAPACITY) continue;
            var pages=read(player,bag);
            if (pages==null) continue;
            pages.add(certificate);
            if (write(player,bag,pages)) return true;
        }
        return false;
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var bag=player.getItemInHand(hand);
        if (player instanceof ServerPlayer server && !player.isSpectator())
            server.openMenu(new SimpleMenuProvider((id,inv,p)->new Menu(id,inv,hand),bag.getHoverName()));
        return InteractionResultHolder.sidedSuccess(bag,level.isClientSide);
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context,List<Component> lines,TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.miststar.angler_wallet",count(stack),CAPACITY).withStyle(ChatFormatting.AQUA));
    }

    static final class Menu extends AbstractContainerMenu {
        final DataSlot page=DataSlot.standalone(), sort=DataSlot.standalone(), size=DataSlot.standalone();
        private final Player owner;
        private final InteractionHand hand;
        private final ItemStack bag;
        private CustomData current;
        private final SimpleContainer preview=new SimpleContainer(ROWS);
        private List<ItemStack> pages;
        private boolean closed;

        Menu(int id,Inventory inv) { this(id,inv,null); }

        Menu(int id,Inventory inv,InteractionHand hand) {
            super(MENU.get(),id);
            this.hand=hand;
            owner=inv.player;
            bag=hand==null?ItemStack.EMPTY:owner.getItemInHand(hand);
            addDataSlot(page);
            addDataSlot(sort);
            addDataSlot(size);
            // 仅投影当前页，取证操作由服务端从原件结算
            for (int i=0;i<ROWS;i++) addSlot(new Slot(preview,i,9,39+18*i) {
                @Override public boolean mayPickup(Player p) { return false; }
                @Override public boolean mayPlace(ItemStack stack) { return false; }
            });
            if (hand!=null) {
                pages=read(owner,bag);
                sort.set(3);
                if (pages!=null) refresh();
            }
        }

        int last() { return Math.max(0,(size.get()-1)/ROWS); }

        private void refresh() {
            current=bag.get(DataComponents.CUSTOM_DATA);
            size.set(pages.size());
            page.set(Math.clamp(page.get(),0,last()));
            Comparator<ItemStack> cmp=switch (sort.get()/2) {
                case 0 -> Comparator.comparing(s->CatchCertificate.data(s).getString("Species"));
                case 1 -> Comparator.comparingLong(s->CatchCertificate.data(s).getLong("Time"));
                default -> Comparator.comparingInt(s->CatchCertificate.data(s).getInt("Weight"));
            };
            pages.sort(sort.get()%2==0?cmp:cmp.reversed());
            for (int i=0;i<ROWS;i++) {
                int at=page.get()*ROWS+i;
                preview.setItem(i,at<pages.size()?pages.get(at).copy():ItemStack.EMPTY);
            }
        }

        @Override public boolean stillValid(Player p) {
            return !closed && p==owner && p.isAlive() && !p.isSpectator() && (hand==null ||
                    pages!=null && bag.getItem() instanceof CertificateBag && p.getItemInHand(hand)==bag
                    && bag.get(DataComponents.CUSTOM_DATA)==current);
        }

        @Override public boolean clickMenuButton(Player p,int button) {
            if (hand==null || !stillValid(p) || button<0) return false;
            var inv=p.getInventory();
            if (button<3) {
                sort.set(sort.get()/2==button?sort.get()^1:button*2+(button==0?0:1));
                page.set(0);
            } else if (button<=6) {
                page.set(page.get()+switch (button) { case 3 -> -1; case 4 -> 1; case 5 -> -10; default -> 10; });
            } else if (button==7) {
                var added=new ArrayList<Integer>();
                var updated=new ArrayList<>(pages);
                for (int i=0;i<inv.getContainerSize() && updated.size()<CAPACITY;i++) {
                    var stack=inv.getItem(i);
                    if (!valid(stack)) continue;
                    added.add(i);
                    updated.add(stack.copy());
                }
                if (added.isEmpty() || !write(p,bag,updated)) return false;
                for (int i:added) inv.setItem(i,ItemStack.EMPTY);
                pages=updated;
            } else {
                int index=page.get()*ROWS+button-8;
                int free=inv.getFreeSlot();
                if (button>=8+ROWS || index>=pages.size() || free<0) return false;
                var updated=new ArrayList<>(pages);
                var taken=updated.remove(index);
                if (!write(p,bag,updated)) return false;
                inv.setItem(free,taken);
                pages=updated;
            }
            refresh();
            return true;
        }

        @Override public void clicked(int slot,int button,ClickType type,Player player) {}
        @Override public ItemStack quickMoveStack(Player player,int index) { return ItemStack.EMPTY; }
        @Override public void removed(Player player) {
            closed=true;
            super.removed(player);
        }
    }
}
