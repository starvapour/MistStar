package cn.miststar;

import java.util.Arrays;
import java.util.Collection;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

// 柜内样品只发给当前查看者，不占用玩家背包和合成槽的槽位编号。
final class StorageMenu extends AbstractContainerMenu {
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"miststar");
    static final DeferredHolder<MenuType<?>,MenuType<StorageMenu>> TYPE=MENUS.register("storage",
            ()->IMenuTypeExtension.create((id,inv,buf)->new StorageMenu(id,inv,null,null,buf.readBoolean(),buf.readBoolean(),buf.readBoolean())));
    static final int CRAFT=36,RESULT=45;
    static final int VALID=0,KIND=1,TIER=2,WIDTH=3,HEIGHT=4,DEPTH=5,CELLS=6,CAPACITY=7,AMOUNT=8,
            RATE=9,TYPES=10,LIMIT=11,MODE=12,AUTO=13,FACE=14,COUNT=15;
    static final int OFF=0,INPUT=1,OUTPUT=2,BOTH=3,TOGGLE=4,MARK=5,STORE=6,TAKE=7,ONE=8,QUICK=9,STORE_ONE=10;
    private static final AtomicLong SERIAL=new AtomicLong();
    private final Player owner;
    private final BlockEntity target;
    private final BlockPos hit;
    final boolean port,warehouse,crafting;
    private final WarehouseCraft craft;
    private long lastRequest=Long.MIN_VALUE;
    private long revision;
    private long[] values=new long[COUNT];
    private final StorageItems items=new StorageItems();
    private StoragePool.Reader reader;
    private long sentAt=Long.MIN_VALUE;
    private FluidStack liquid=FluidStack.EMPTY;
    private StorageCore linked;

    static void register(IEventBus bus) {
        MENUS.register(bus);
        bus.addListener(StorageMenu::packets);
    }

    static void registerClient(IEventBus bus) { StorageScreen.register(bus); }

    private StorageMenu(int id,Inventory inventory,BlockEntity block,BlockPos hit,boolean port,boolean warehouse,boolean crafting) {
        super(TYPE.get(),id);
        owner=inventory.player;
        target=block;
        this.hit=hit;
        this.port=port;
        this.warehouse=warehouse;
        this.crafting=crafting;
        if (!port) {
            for (int y=0;y<3;y++) for (int x=0;x<9;x++)
                addSlot(new Slot(inventory,9+9*y+x,35+18*x,144+18*y));
            for (int x=0;x<9;x++) addSlot(new Slot(inventory,x,35+18*x,202));
        }
        craft=crafting?new WarehouseCraft(owner,(StorageCore)block):null;
        if (crafting) for (int i=0;i<=9;i++) addSlot(craft.slot(i,35,144));
    }

    void moveInventory(int left,int top) {
        if (!warehouse || !owner.level().isClientSide) return;
        if (getSlot(0).x==left && getSlot(0).y==top) return;
        for (int i=0;i<CRAFT;i++) {
            var old=slots.get(i);
            int x=left+18*(i%9),y=top+(i>=27?58:18*(i/9));
            if (old.x==x && old.y==y) continue;
            var slot=new Slot(old.container,old.getSlotIndex(),x,y);
            slot.index=i;
            slots.set(i,slot);
        }
        if (crafting) for (int i=0;i<=9;i++) {
            var slot=craft.slot(i,left,top);
            slot.index=CRAFT+i;
            slots.set(slot.index,slot);
        }
    }

    static Component label(String key,Object... args) {
        return Component.translatable("menu.miststar.storage."+key,args);
    }

    static void open(ServerPlayer player,BlockEntity target) {
        if (target instanceof StoragePort port) openAt(player,port,port.getBlockPos(),true);
        else if (target instanceof StorageCore core) open(player,core,core.getBlockPos());
    }

    static void open(ServerPlayer player,StorageCore target,BlockPos hit) {
        openAt(player,target,hit.immutable(),false);
    }

    private static void openAt(ServerPlayer player,BlockEntity target,BlockPos hit,boolean port) {
        if (player.containerMenu!=player.inventoryMenu || !player.inventoryMenu.getCarried().isEmpty()
                || !allowed(player,target,hit)) return;
        var title=target instanceof StorageCore core?kindName(core.kind):target.getBlockState().getBlock().getName();
        boolean warehouse=target instanceof StorageCore core && core.kind!=Storage.Kind.POWER && core.formed;
        boolean crafting=warehouse && ((StorageCore)target).kind==Storage.Kind.ITEM;
        player.openMenu(new SimpleMenuProvider((id,inv,p)->new StorageMenu(id,inv,target,hit,port,warehouse,crafting),
                title),buf->{buf.writeBoolean(port);buf.writeBoolean(warehouse);buf.writeBoolean(crafting);});
        if (player.containerMenu instanceof StorageMenu menu && menu.target==target) menu.broadcastChanges();
    }

    static Component kindName(Storage.Kind kind) {
        return Component.translatable("atlas.miststar.storage_"+kind.name().toLowerCase(java.util.Locale.ROOT));
    }

    private static boolean allowed(Player player,BlockEntity target,BlockPos hit) {
        var world=player.level();
        var pos=target.getBlockPos();
        if (!player.isAlive() || player.isRemoved() || player.isSpectator() || !player.mayBuild()
                || target.isRemoved() || target.getLevel()!=world || !player.canInteractWithBlock(hit,0)
                || !world.hasChunkAt(hit) || !world.hasChunkAt(pos) || world.getBlockEntity(pos)!=target
                || !world.mayInteract(player,hit)) return false;
        if (target instanceof StoragePort port) return pos.equals(hit) && port.tier>=2 && port.tier<=5;
        if (!(target instanceof StorageCore core) || !core.workingTier()) return false;
        if (!core.formed) return pos.equals(hit);
        return StorageStructure.find(world,hit)==core;
    }

    @Override public boolean stillValid(Player player) {
        if (owner!=player) return false;
        if (target==null) return player.level().isClientSide;
        return allowed(player,target,hit) && (!(target instanceof StorageCore core)
                || warehouse==(core.kind!=Storage.Kind.POWER && core.formed));
    }

    private boolean usable(Player player) {
        if (target==null || player.containerMenu!=this || !stillValid(player)) return false;
        var face=port?((StoragePort)target).outward():((StorageCore)target).front();
        return player.mayUseItemAt(hit,face,getCarried());
    }

    long value(int field) { return values[field]; }
    boolean ready() { return revision!=0; }
    boolean valid() { return values[VALID]!=0; }
    boolean overflow() { return values[VALID]==2; }
    Storage.Kind kind() { return Storage.Kind.values()[(int)values[KIND]]; }
    Direction face() { return Direction.values()[(int)values[FACE]]; }
    Collection<Integer> itemIds() { return items.ids(); }
    ItemStack sample(int id) { return items.sample(id); }
    long count(int id) { return items.count(id); }
    boolean limited(int id) { return items.limited(id); }
    long itemRevision() { return items.revision(); }
    long catalogRevision() { return items.catalog(); }
    FluidStack fluid() { return liquid; }
    FluidStack fluid(int id) { return items.fluid(id); }
    boolean media() { return warehouse && ready() && (kind()==Storage.Kind.LIQUID || kind()==Storage.Kind.GAS); }
    long version() { return revision; }

    @Override public void removed(Player player) {
        if (crafting) craft.close();
        if (reader!=null) reader.close();
        reader=null;
        super.removed(player);
    }

    // 重装货架时开启新会话，同一会话的物品编号不随货架压实或数量变化而改变
    private void sync(ServerPlayer player) {
        var data=new long[values.length];
        var core=port?((StoragePort)target).core():(StorageCore)target;
        boolean formed=core!=null && core.operational();
        data[TIER]=port?((StoragePort)target).tier:core.tier;
        if (target instanceof StoragePort p) {
            data[MODE]=p.mode();
            data[AUTO]=p.active?1:0;
            data[FACE]=p.outward().ordinal();
        }
        var fluid=FluidStack.EMPTY;
        if (core!=null) {
            data[KIND]=core.kind.ordinal();
            if (formed) {
                var stock=core.stock;
                data[VALID]=stock.overflow()?2:1;
                data[WIDTH]=core.width;
                data[HEIGHT]=core.height;
                data[DEPTH]=core.depth;
                data[CELLS]=core.cells;
                data[CAPACITY]=core.capacity();
                data[AMOUNT]=stock.amount();
                data[RATE]=core.rate();
                if (warehouse) {
                    data[TYPES]=stock.types();
                    if (core.kind==Storage.Kind.ITEM) data[LIMIT]=core.typeLimit();
                    else fluid=core.marked();
                }
            }
        }
        boolean replace=revision==0 || core!=linked || formed!=valid() || reader!=null && !reader.active()
                || data[MODE]!=values[MODE] || data[AUTO]!=values[AUTO] || data[FACE]!=values[FACE];
        boolean selection=replace || !FluidStack.matches(fluid,liquid);
        if (replace) {
            revision=SERIAL.incrementAndGet();
            if (reader!=null) reader.close();
            reader=warehouse && formed?core.stock.watch():null;
            items.clear();
            linked=core;
        }
        if (selection || !Arrays.equals(data,values)) {
            liquid=fluid;
            values=data;
            PacketDistributor.sendToPlayer(player,new View(containerId,revision,data,selection?liquid:null));
        }
        if (reader!=null && reader.pending() && sentAt!=player.level().getGameTime()) {
            var payload=items.batch(reader,player);
            if (payload!=null) {
                sentAt=player.level().getGameTime();
                PacketDistributor.sendToPlayer(player,new Batch(containerId,revision,payload));
            }
        }
    }

    @Override public void broadcastChanges() {
        if (crafting) craft.checkRecipes();
        super.broadcastChanges();
        if (owner instanceof ServerPlayer player && player.containerMenu==this && stillValid(player)) sync(player);
    }

    private record View(int window,long serial,long[] values,FluidStack fluid) implements CustomPacketPayload {
        private static final Type<View> TYPE=MiststarPayloads.type("storage_view");
        @Override public Type<View> type() { return TYPE; }
        private void write(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(window);
            buf.writeLong(serial);
            for (long value:values) buf.writeVarLong(value);
            buf.writeBoolean(fluid!=null);
            if (fluid!=null) FluidStack.OPTIONAL_STREAM_CODEC.encode(buf,fluid);
        }
        private static View read(RegistryFriendlyByteBuf buf) {
            int window=buf.readVarInt();
            long serial=buf.readLong();
            var values=new long[COUNT];
            for (int i=0;i<values.length;i++) values[i]=buf.readVarLong();
            return new View(window,serial,values,buf.readBoolean()?FluidStack.OPTIONAL_STREAM_CODEC.decode(buf):null);
        }
    }

    private record Batch(int window,long serial,byte[] data) implements CustomPacketPayload {
        private static final Type<Batch> TYPE=MiststarPayloads.type("storage_items");
        @Override public Type<Batch> type() { return TYPE; }
        private void write(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(window);
            buf.writeLong(serial);
            buf.writeByteArray(data);
        }
        private static Batch read(RegistryFriendlyByteBuf buf) {
            return new Batch(buf.readVarInt(),buf.readLong(),buf.readByteArray(StorageItems.MAXIMUM));
        }
    }

    private record Action(int window,long serial,int action,int index) implements CustomPacketPayload {
        private static final Type<Action> TYPE=MiststarPayloads.type("storage_action");
        @Override public Type<Action> type() { return TYPE; }
        private void write(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(window);
            buf.writeLong(serial);
            buf.writeVarInt(action);
            buf.writeVarInt(index);
        }
        private static Action read(RegistryFriendlyByteBuf buf) {
            return new Action(buf.readVarInt(),buf.readLong(),buf.readVarInt(),buf.readVarInt());
        }
    }

    private record Craft(int window,long serial,ItemStack target) implements CustomPacketPayload {
        private static final Type<Craft> TYPE=MiststarPayloads.type("storage_craft");
        @Override public Type<Craft> type() { return TYPE; }
        private void write(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(window);
            buf.writeLong(serial);
            ItemStack.STREAM_CODEC.encode(buf,target);
        }
        private static Craft read(RegistryFriendlyByteBuf buf) {
            return new Craft(buf.readVarInt(),buf.readLong(),ItemStack.STREAM_CODEC.decode(buf));
        }
    }

    private static void packets(RegisterPayloadHandlersEvent event) {
        var registrar=event.registrar("1");
        registrar.playToServer(Craft.TYPE,StreamCodec.ofMember(Craft::write,Craft::read),(msg,ctx)->{
            if (ctx.player() instanceof ServerPlayer player && player.containerMenu instanceof StorageMenu menu
                    && menu.crafting && msg.window==menu.containerId && msg.serial==menu.revision
                    && menu.lastRequest!=player.level().getGameTime()) {
                menu.lastRequest=player.level().getGameTime();
                menu.fillCraft(player,msg.target);
                menu.broadcastChanges();
            }
        });
        registrar.playToClient(View.TYPE,StreamCodec.ofMember(View::write,View::read),(msg,ctx)->{
            if (!(ctx.player().containerMenu instanceof StorageMenu menu) || menu.containerId!=msg.window) return;
            if (msg.fluid!=null && msg.serial>menu.revision) {
                menu.revision=msg.serial;
                menu.items.clear();
            }
            if (menu.revision==msg.serial) {
                if (msg.fluid!=null) menu.liquid=msg.fluid;
                menu.values=msg.values;
            }
        });
        registrar.playToClient(Batch.TYPE,StreamCodec.ofMember(Batch::write,Batch::read),(msg,ctx)->{
            if (ctx.player().containerMenu instanceof StorageMenu menu && menu.warehouse
                    && menu.containerId==msg.window && menu.revision==msg.serial)
                menu.items.accept(msg.data,ctx.player().registryAccess(),ctx.listener().getConnectionType());
        });
        registrar.playToServer(Action.TYPE,StreamCodec.ofMember(Action::write,Action::read),(msg,ctx)->{
            if (ctx.player() instanceof ServerPlayer player && player.containerMenu instanceof StorageMenu menu
                    && msg.window==menu.containerId && msg.serial==menu.revision && menu.usable(player)) {
                menu.apply(player,msg.action,msg.index);
                menu.broadcastChanges();
            }
        });
    }

    void request(int action,int index) {
        if (ready() && owner.level().isClientSide) PacketDistributor.sendToServer(new Action(containerId,revision,action,index));
    }

    void requestCraft(ItemStack stack) {
        if (crafting && ready() && owner.level().isClientSide && !stack.isEmpty())
            PacketDistributor.sendToServer(new Craft(containerId,revision,stack.copyWithCount(1)));
    }

    private boolean canCraft(Player player) {
        return crafting && valid() && usable(player) && linked==target && reader!=null && reader.active()
                && linked.operational() && !linked.transfer.busy() && !linked.grid.editing();
    }

    boolean fillCraft(ServerPlayer player,ItemStack stack) {
        return canCraft(player) && getCarried().isEmpty() && craft.fill(stack);
    }

    @Override public boolean canTakeItemForPickAll(ItemStack stack,Slot slot) {
        return slot.index!=RESULT && super.canTakeItemForPickAll(stack,slot);
    }

    @Override public void clicked(int index,int button,ClickType type,Player player) {
        if (crafting && target!=null && !canCraft(player)) return;
        if (crafting && index==RESULT) {
            if (target!=null && (type==ClickType.PICKUP || type==ClickType.QUICK_MOVE))
                craft.take(this,type==ClickType.QUICK_MOVE);
            return;
        }
        super.clicked(index,button,type,player);
    }

    private void apply(ServerPlayer player,int action,int index) {
        var core=linked;
        if (core==null || !valid() || !core.operational() || core.transfer.busy()) return;
        if (target instanceof StoragePort p) {
            if (p.core()!=core || p.mode()!=values[MODE] || p.outward()!=face() || p.active!=(values[AUTO]!=0)) return;
            if (action==TOGGLE && p.tier>=3 && (p.mode()==INPUT || p.mode()==OUTPUT)) p.configure(p.mode(),!p.active);
            else if (action>=OFF && action<=BOTH) p.select(action);
            return;
        }
        if (core!=target) return;
        if (core.kind==Storage.Kind.ITEM) {
            if (reader==null || !reader.active() || index< -1 || limited(index) || !core.transfer.begin()) return;
            try {
                var sample=sample(index);
                int slot=sample.isEmpty()?-1:core.stock.find(index,sample);
                if (index>=0 && slot<0) return;
                if (action==STORE || action==STORE_ONE) {
                    var stack=getCarried();
                    if (stack.isEmpty() || core.stock.overflow() || index>=0 && !ItemStack.isSameItemSameComponents(stack,sample)) return;
                    int n=action==STORE_ONE?1:stack.getCount();
                    int accepted=n-core.stock.insert(stack.copyWithCount(n),false).getCount();
                    if (accepted>0) setCarried(stack.copyWithCount(stack.getCount()-accepted));
                } else if (slot>=0 && (action==TAKE || action==ONE || action==QUICK)) withdraw(core,slot,sample,action);
            } finally { core.transfer.end(); }
            return;
        }
        var held=getCarried();
        if (core.kind==Storage.Kind.POWER) {
            if (!held.isEmpty() && (action==TAKE || action==STORE && !core.stock.overflow())) battery(core,held,action==STORE);
        } else {
            if (reader==null || !reader.active() || index< -1 || limited(index)) return;
            var sample=fluid(index);
            if (index>=0 && !core.stock.has(index,sample)) return;
            if (action==MARK && held.isEmpty()) {
                core.mark(sample);
                return;
            }
            if (held.isEmpty() || action!=STORE && action!=TAKE || action==STORE && core.stock.overflow()) return;
            if (index<0 && action==TAKE) {
                if (!FluidStack.matches(core.marked(),liquid) || liquid.isEmpty() && core.stock.size()!=1) return;
                sample=liquid;
            }
            var result=StorageMedia.move(core,player,held,action==STORE,hit,sample);
            if (result!=null) replaceOne(held,result.item());
        }
    }

    private void withdraw(StorageCore core,int slot,ItemStack sample,int action) {
        int limit=sample.getMaxStackSize();
        var held=getCarried();
        if (action==QUICK) {
            int room=0;
            for (var s:slots.subList(0,CRAFT)) {
                var stack=s.getItem();
                if (s.mayPlace(sample) && (stack.isEmpty() || ItemStack.isSameItemSameComponents(sample,stack)))
                    room+=Math.max(0,s.getMaxStackSize(sample)-stack.getCount());
                if (room>=limit) break;
            }
            limit=Math.min(limit,room);
        } else {
            if (!held.isEmpty() && !ItemStack.isSameItemSameComponents(sample,held)) return;
            limit-=held.getCount();
            if (action==ONE) limit=Math.min(1,limit);
        }
        if (limit<=0) return;
        var stack=core.stock.take(slot,limit,false);
        if (stack.isEmpty()) return;
        if (action==QUICK) {
            moveItemStackTo(stack,0,CRAFT,false);
            if (!stack.isEmpty()) owner.getInventory().placeItemBackInInventory(stack);
        } else setCarried(stack.copyWithCount(held.getCount()+stack.getCount()));
    }

    @Override public ItemStack quickMoveStack(Player player,int index) {
        if (index==RESULT) return canCraft(player)?craft.take(this,true):ItemStack.EMPTY;
        if (index<0 || index>=slots.size() || !valid() || !usable(player) || !(target instanceof StorageCore core)
                || core.kind!=Storage.Kind.ITEM || core!=linked
                || reader==null || !reader.active() || !core.operational() || core.stock.overflow() || !core.transfer.begin())
            return ItemStack.EMPTY;
        try {
            var slot=slots.get(index);
            if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
            var before=slot.getItem().copy();
            var rest=core.stock.insert(before.copy(),false);
            if (rest.getCount()>=before.getCount()) return ItemStack.EMPTY;
            slot.set(rest);
            return before;
        } finally { core.transfer.end(); }
    }

    private void replaceOne(ItemStack stack,ItemStack result) {
        if (stack.getCount()==1) setCarried(result);
        else {
            setCarried(stack.copyWithCount(stack.getCount()-1));
            if (!result.isEmpty()) owner.getInventory().placeItemBackInInventory(result);
        }
    }

    // 只给电池副本充放电。原物、实际电量差及阵列余额均复核通过后才一起提交。
    private void battery(StorageCore core,ItemStack stack,boolean deposit) {
        if (!core.transfer.begin()) return;
        try {
            var saved=stack.copy();
            var item=stack.copyWithCount(1);
            var power=item.getCapability(Capabilities.EnergyStorage.ITEM);
            if (power==null || (deposit?!power.canExtract():!power.canReceive())) return;
            int before=power.getEnergyStored();
            int limit=deposit?core.stock.receive(Integer.MAX_VALUE,true):core.stock.extract(Integer.MAX_VALUE,true);
            if (limit<=0) return;
            int n=deposit?power.extractEnergy(limit,true):power.receiveEnergy(limit,true);
            if (n<=0 || n>limit || (deposit?power.extractEnergy(n,false):power.receiveEnergy(n,false))!=n) return;
            var after=item.copy().getCapability(Capabilities.EnergyStorage.ITEM);
            if (after==null || item.getCount()!=1 || (long)after.getEnergyStored()-before!=(deposit?-n:n)
                    || getCarried()!=stack || !ItemStack.matches(saved,stack) || !usable(owner) || !core.operational()) return;
            if ((deposit?core.stock.receive(n,true):core.stock.extract(n,true))!=n) return;
            int moved=deposit?core.stock.receive(n,false):core.stock.extract(n,false);
            if (moved!=n) {
                if (deposit) core.stock.extract(moved,false);
                else core.stock.receive(moved,false);
                return;
            }
            replaceOne(stack,item);
        } finally { core.transfer.end(); }
    }
}
