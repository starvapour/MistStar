package cn.miststar;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class FigurineAlbumMenu extends AbstractContainerMenu {
    static final int SIZE=Figurines.KEYS.size(), AUTO=SIZE, PLAYER=AUTO+1;
    private static final String ID="figurine_album", TAG="miststar:"+ID;
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"miststar");
    private static final DeferredHolder<MenuType<?>, MenuType<FigurineAlbumMenu>> MENU=MENUS.register(ID,
            ()->new MenuType<>(FigurineAlbumMenu::new,FeatureFlags.VANILLA_SET));

    // 只允许客户端请求打开自己的图鉴，由服务端确定物品和数量
    private record Open() implements CustomPacketPayload {
        static final Type<Open> TYPE = MiststarPayloads.type("figurine_album");
        @Override public Type<Open> type() { return TYPE; }
    }

    static void registerPayloads(PayloadRegistrar registrar) {
        registrar.playToServer(Open.TYPE,StreamCodec.unit(new Open()),
                (msg,ctx)->openFor((ServerPlayer)ctx.player()));
    }

    static void register(IEventBus bus) { MENUS.register(bus); }
    static MenuType<FigurineAlbumMenu> type() { return MENU.get(); }
    static void open() { PacketDistributor.sendToServer(new Open()); }

    private static boolean allowed(Player player) {
        return player.isAlive() && !player.isRemoved() && !player.isSpectator() && player.isHolding(Miststar.PDA.get())
                && (!(player instanceof ServerPlayer server) || !Transit.active(server));
    }

    private static void openFor(ServerPlayer player) {
        if (player==null || !allowed(player) || player.containerMenu!=player.inventoryMenu
                || !player.inventoryMenu.getCarried().isEmpty()) return;
        player.openMenu(new SimpleMenuProvider((id,inv,p)->new FigurineAlbumMenu(id,inv),
                Component.translatable("menu.miststar.figurine_album")));
    }

    // 图鉴按词条 ID 保存到重生时保留的玩家数据，调整展示顺序不影响归属
    private static CompoundTag storage(ServerPlayer player) {
        var root=player.getPersistentData();
        var saved=root.getCompound(ServerPlayer.PERSISTED_NBT_TAG);
        if (!root.contains(ServerPlayer.PERSISTED_NBT_TAG,Tag.TAG_COMPOUND))
            root.put(ServerPlayer.PERSISTED_NBT_TAG,saved);
        var album=saved.getCompound(TAG);
        if (!saved.contains(TAG,Tag.TAG_COMPOUND)) saved.put(TAG,album);
        return album;
    }

    private final Player owner;
    private final CompoundTag album;
    private int revision;
    private boolean closed;

    static void debug(ServerPlayer player,int count) {
        var album=storage(player);
        if (count==0) {
            for (String key:Figurines.KEYS) album.remove(key);
            return;
        }
        int missing=count;
        for (int i=0;i<SIZE;i++) if (collected(player,album,i)) missing--;
        for (int i=0;i<SIZE && missing>0;i++) {
            if (collected(player,album,i)) continue;
            album.putBoolean(Figurines.KEYS.get(i),true);
            missing--;
        }
        progress(player,album);
    }

    private static boolean collected(ServerPlayer player,CompoundTag album,int i) {
        String key=Figurines.KEYS.get(i);
        if (album.getBoolean(key)) return true;
        if (!album.contains(key,Tag.TAG_COMPOUND)) return false;
        var stack=ItemStack.parseOptional(player.registryAccess(),album.getCompound(key));
        return stack.getCount()==1 && stack.is(Figurines.item(i));
    }

    private static void progress(ServerPlayer player,CompoundTag album) {
        Survey.obtainedModel(player);
        if (album.size()<10) return;
        int count=0;
        for (int i=0;i<SIZE;i++) if (collected(player,album,i)) count++;
        if (count<SIZE) {
            StarMail.albumMilestones(player,count);
            return;
        }
        Wildlife.award(player,"complete_album");
        StarMail.completeAlbum(player);
    }

    private ItemStack stored(int index) {
        String key=Figurines.KEYS.get(index);
        if (album.getBoolean(key)) return new ItemStack(Figurines.item(index));
        return ItemStack.parseOptional(owner.registryAccess(),album.getCompound(key));
    }

    FigurineAlbumMenu(int id,Inventory inventory) {
        super(type(),id);
        owner=inventory.player;
        album=owner instanceof ServerPlayer player?storage(player):null;
        var collection=new SimpleContainer(SIZE);
        for (int i=0;i<SIZE;i++) {
            int index=i;
            String key=Figurines.KEYS.get(index);
            if (album!=null && album.contains(key)) {
                var item=stored(index);
                if (item.getCount()==1 && item.is(Figurines.item(index))) collection.setItem(index,item);
            }
            // 界面翻页、筛选只改变绘制位置，原版槽号始终按词条表顺序同步
            addSlot(new Slot(collection,index,-10000,-10000) {
                @Override public boolean isActive() { return false; } // 仅由图鉴绘制当前页
                @Override public int getMaxStackSize() { return 1; }
                @Override public boolean mayPlace(ItemStack stack) {
                    return !hasItem() && stack.is(Figurines.item(index)) && (album==null || !album.contains(key));
                }
            });
        }
        collection.addListener(c->revision++);
        // 自动槽只作投递入口，任何时刻都没有需要在关闭或断线时退回的暂存物
        addSlot(new Slot(new SimpleContainer(1),0,28,168) {
            @Override public int getMaxStackSize() { return 1; }
            @Override public boolean mayPickup(Player player) { return false; }
            @Override public boolean mayPlace(ItemStack stack) {
                int target=Figurines.index(stack.getItem());
                return target>=0 && target<SIZE && slots.get(target).mayPlace(stack);
            }
        });
        for (int row=0;row<4;row++) for (int col=0;col<9;col++) {
            int index=(row==3?0:9*(row+1))+col;
            addSlot(new Slot(inventory,index,74+18*col,row==3?207:149+18*row) {
                @Override public boolean mayPickup(Player player) { return !getItem().is(Miststar.PDA.get()); }
            });
        }
    }

    int occupancyRevision() { return revision; }

    @Override public boolean stillValid(Player player) { return !closed && player==owner && allowed(player); }

    @Override public void removed(Player player) {
        closed=true;
        super.removed(player);
    }

    @Override public boolean canDragTo(Slot slot) { return slot.index>=PLAYER && super.canDragTo(slot); }

    @Override public boolean canTakeItemForPickAll(ItemStack stack,Slot slot) {
        return slot.index>=PLAYER && super.canTakeItemForPickAll(stack,slot);
    }

    private boolean deposit(int target,ItemStack source) {
        if (target<0 || target>=SIZE || source.isEmpty() || !slots.get(target).mayPlace(source)) return false;
        var one=source.copyWithCount(1);
        if (album!=null && one.getComponentsPatch().isEmpty()) {
            // 普通模型按键直接还原一件，满册无需重复解码数百份相同的默认组件
            album.putBoolean(Figurines.KEYS.get(target),true);
        } else if (album!=null) {
            // 改过名称或带有其他自定义组件的模型完整保存
            var ops=owner.registryAccess().createSerializationContext(NbtOps.INSTANCE);
            var encoded=ItemStack.CODEC.encodeStart(ops,one).result();
            if (encoded.isEmpty()) return false;
            album.put(Figurines.KEYS.get(target),encoded.get());
        }
        source.shrink(1);
        slots.get(target).setByPlayer(one);
        if (owner instanceof ServerPlayer player) progress(player,album);
        return true;
    }

    private ItemStack withdraw(int index,boolean intoInventory) {
        var slot=slots.get(index);
        var item=slot.getItem();
        if (item.getCount()!=1 || !item.is(Figurines.item(index))) return ItemStack.EMPTY;
        String key=Figurines.KEYS.get(index);
        if (album!=null && !ItemStack.matches(item,stored(index)))
            return ItemStack.EMPTY;
        if (intoInventory && !moveItemStackTo(item.copy(),PLAYER,slots.size(),true)) return ItemStack.EMPTY;
        if (album!=null) album.remove(key);
        slot.setByPlayer(ItemStack.EMPTY);
        slot.onTake(owner,item);
        return item;
    }

    @Override public void clicked(int index,int button,ClickType click,Player player) {
        if (!stillValid(player) || index>=slots.size()) return;
        if (index>=0 && index<PLAYER) {
            // 收录格仅允许单件存取，拦截交换、复制、收纳袋右键与批量拖拽等旁路
            if (button!=0 && button!=1) return;
            if (click==ClickType.QUICK_MOVE) quickMoveStack(player,index);
            else if (click==ClickType.PICKUP) {
                var carried=getCarried();
                if (carried.isEmpty()) {
                    if (index<SIZE) setCarried(withdraw(index,false));
                } else if (deposit(index==AUTO?Figurines.index(carried.getItem()):index,carried) && carried.isEmpty()) {
                    setCarried(ItemStack.EMPTY);
                }
            }
            return;
        }
        if (index<0) {
            if (index!=-999 || click!=ClickType.PICKUP && (click!=ClickType.QUICK_CRAFT || getQuickcraftHeader(button)==1)) return;
        } else if (slots.get(index).getItem().is(Miststar.PDA.get())) return;
        if (click==ClickType.SWAP && (button==40 || button>=0 && button<9)
                && owner.getInventory().getItem(button).is(Miststar.PDA.get())) return;
        super.clicked(index,button,click,player);
    }

    @Override public ItemStack quickMoveStack(Player player,int index) {
        if (!stillValid(player) || index<0 || index>=slots.size() || index==AUTO) return ItemStack.EMPTY;
        if (index<SIZE) return withdraw(index,true);
        var slot=slots.get(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var source=slot.getItem();
        var original=source.copy();
        if (!deposit(Figurines.index(source.getItem()),source)) return ItemStack.EMPTY;
        if (source.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        slot.onTake(player,original.copyWithCount(1));
        return original;
    }
}
