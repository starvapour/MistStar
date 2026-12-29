package cn.miststar;

import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

final class LogisticsDriverMenu extends AbstractContainerMenu implements RedstoneMenu {
    private static final DeferredRegister<MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"miststar");
    static final DeferredHolder<MenuType<?>,MenuType<LogisticsDriverMenu>> TYPE=MENUS.register(LogisticsDriver.KIND,
            ()->IMenuTypeExtension.create((id,inv,buf)->new LogisticsDriverMenu(id,inv,null,buf.readUnsignedByte())));
    private static final int SIZE=26;
    private static final int ITEM=0,CONTENT=1,CLEAR=2,TOGGLE=3,GHOST=4;
    private static final AtomicLong SERIAL=new AtomicLong();
    private final Player owner;
    private final LogisticsDriver.Entity machine;
    private final ContainerData data;
    private final DataSlot signal;
    private final DriverFilter filter;
    private long serial,shown=-1;
    final int tier;

    static void register(IEventBus bus) {
        MENUS.register(bus);
        bus.addListener(LogisticsDriverMenu::packets);
    }

    LogisticsDriverMenu(int id,Inventory inv,LogisticsDriver.Entity driver,int tier) {
        super(TYPE.get(),id);
        this.tier=tier;
        owner=inv.player;
        machine=driver;
        filter=driver==null?new DriverFilter():driver.filter;
        if (driver!=null) serial=SERIAL.incrementAndGet();
        data=driver==null?new SimpleContainerData(SIZE):new ContainerData() {
            @Override public int getCount() { return SIZE; }
            @Override public void set(int index,int value) {}
            @Override public int get(int index) {
                if (index==6) return driver.batches;
                if (index==7) return driver.connected();
                if (index==8) return driver.wear;
                if (index>=9 && index<=13) return driver.sides[index-9];
                int n=switch (index) {
                    case 0,1 -> driver.energy;
                    case 2,3 -> driver.capacity();
                    case 4,5 -> driver.cost();
                    case 14,15 -> driver.rate();
                    case 16,17 -> driver.limit(Conduits.Kind.ITEM);
                    case 18,19 -> driver.limit(Conduits.Kind.LIQUID);
                    case 20,21 -> driver.limit(Conduits.Kind.GAS);
                    case 22,23 -> driver.burnTime;
                    case 24,25 -> driver.burnDuration;
                    default -> 0;
                };
                return (index&1)==0?n&65535:n>>>16;
            }
        };
        if (tier!=0) addSlot(new Slot(driver==null?new SimpleContainer(1):driver.inventory,0,21,38) {
            @Override public boolean mayPlace(ItemStack stack) { return tier==1?LogisticsDriver.Entity.burnValue(stack)>0:LogisticsDriver.Entity.acceptsBattery(stack); }
            @Override public int getMaxStackSize(ItemStack stack) {
                return tier==1 || EquipmentEnergy.source(stack)>0?super.getMaxStackSize(stack):1;
            }
        });
        for (int row=0;row<3;row++) for (int col=0;col<9;col++)
            addSlot(new Slot(inv,9+9*row+col,8+18*col,136+18*row));
        for (int col=0;col<9;col++) addSlot(new Slot(inv,col,8+18*col,194));
        addDataSlots(data);
        signal=addDataSlot(MachineRedstone.slot(machine));
    }

    @Override public int signalState() { return signal.get(); }

    int value(int index) { return data.get(index); }
    private int read(int index) { return MachineMenu.join(value(index),value(index+1)); }
    int energy() { return read(0); }
    int wear() { return value(8); }
    int burnTime() { return read(22); }
    int burnDuration() { return read(24); }
    int capacity() { return read(2); }
    int cost() { return read(4); }
    int rate() { return read(14); }
    int connected() { return value(7); }
    boolean active() { return value(6)>0; }
    int limit(Conduits.Kind kind) { return kind==Conduits.Kind.ENERGY?0:read(16+kind.ordinal()*2); }
    boolean blacklist() { return filter.blacklist(); }
    DriverFilter.Mark mark(int slot) { return filter.mark(slot); }

    void filter(int slot,boolean content) { send(content?CONTENT:ITEM,slot,null); }
    void clear(int slot) { send(CLEAR,slot,null); }
    void toggleFilter() { send(TOGGLE,-1,null); }
    void ghost(int slot,DriverFilter.Mark mark) {
        if (mark!=null && mark.id().toString().length()<=DriverFilter.MAX_NAME) send(GHOST,slot,mark);
    }

    private void send(int action,int slot,DriverFilter.Mark mark) {
        if (serial==0 || !owner.level().isClientSide) return;
        if (action!=TOGGLE && (slot<0 || slot>=DriverFilter.SLOTS)) return;
        PacketDistributor.sendToServer(new Edit(containerId,serial,action,slot,
                mark==null?-1:mark.kind().ordinal(),mark==null?"":mark.id().toString()));
    }

    @Override public void broadcastChanges() {
        super.broadcastChanges();
        if (shown==filter.revision() || !(owner instanceof ServerPlayer player)
                || owner.containerMenu!=this || !stillValid(player)) return;
        var marks=new DriverFilter.Mark[DriverFilter.SLOTS];
        for (int i=0;i<marks.length;i++) marks[i]=filter.mark(i);
        shown=filter.revision();
        PacketDistributor.sendToPlayer(player,new View(containerId,serial,blacklist(),marks));
    }

    // 普通点击只看服务端光标，配方查询只接收种类和注册名，两个入口都不会操作物品槽
    private void apply(ServerPlayer player,Edit msg) {
        if (player.containerMenu!=this || msg.window!=containerId || msg.serial!=serial || !stillValid(player)
                || machine.busy() || !player.mayBuild() || !player.level().mayInteract(player,machine.getBlockPos())) return;
        if (msg.action==TOGGLE && msg.slot==-1) filter.toggle();
        else {
            if (msg.slot<0 || msg.slot>=DriverFilter.SLOTS) return;
            var sample=switch (msg.action) {
                case CLEAR -> null;
                case GHOST -> DriverFilter.resolve(msg.kind,msg.key);
                case ITEM -> DriverFilter.item(getCarried());
                case CONTENT -> {
                    var content=DriverFilter.content(getCarried());
                    yield content!=null?content:DriverFilter.item(getCarried());
                }
                default -> null;
            };
            if (msg.action!=CLEAR && sample==null || !filter.set(msg.slot,sample)) return;
        }
        machine.setChanged();
        broadcastChanges();
    }

    private record View(int window,long serial,boolean blacklist,DriverFilter.Mark[] marks) implements CustomPacketPayload {
        private static final Type<View> TYPE=MiststarPayloads.type("driver_filter");
        @Override public Type<View> type() { return TYPE; }
        private void write(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(window);
            buf.writeLong(serial);
            buf.writeBoolean(blacklist);
            for (var mark:marks) {
                buf.writeByte(mark==null?-1:mark.kind().ordinal());
                if (mark!=null) buf.writeUtf(mark.id().toString(),DriverFilter.MAX_NAME);
            }
        }
        private static View read(RegistryFriendlyByteBuf buf) {
            int window=buf.readVarInt();
            long serial=buf.readLong();
            boolean blacklist=buf.readBoolean();
            var marks=new DriverFilter.Mark[DriverFilter.SLOTS];
            for (int i=0;i<marks.length;i++) {
                int type=buf.readByte();
                if (type>=0) marks[i]=DriverFilter.resolve(type,buf.readUtf(DriverFilter.MAX_NAME));
            }
            return new View(window,serial,blacklist,marks);
        }
    }

    private record Edit(int window,long serial,int action,int slot,int kind,String key) implements CustomPacketPayload {
        private static final Type<Edit> TYPE=MiststarPayloads.type("driver_filter_edit");
        @Override public Type<Edit> type() { return TYPE; }
        private void write(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(window);
            buf.writeLong(serial);
            buf.writeByte(action);
            buf.writeByte(slot);
            buf.writeByte(kind);
            buf.writeUtf(key,DriverFilter.MAX_NAME);
        }
        private static Edit read(RegistryFriendlyByteBuf buf) {
            return new Edit(buf.readVarInt(),buf.readLong(),buf.readByte(),buf.readByte(),buf.readByte(),
                    buf.readUtf(DriverFilter.MAX_NAME));
        }
    }

    private static void packets(RegisterPayloadHandlersEvent event) {
        var registrar=event.registrar("1");
        registrar.playToClient(View.TYPE,StreamCodec.ofMember(View::write,View::read),(msg,ctx)->{
            if (!(ctx.player().containerMenu instanceof LogisticsDriverMenu menu) || menu.containerId!=msg.window
                    || menu.serial!=0 && menu.serial!=msg.serial) return;
            menu.serial=msg.serial;
            if (menu.blacklist()!=msg.blacklist) menu.filter.toggle();
            for (int i=0;i<msg.marks.length;i++) menu.filter.set(i,msg.marks[i]);
        });
        registrar.playToServer(Edit.TYPE,StreamCodec.ofMember(Edit::write,Edit::read),(msg,ctx)->{
            if (ctx.player() instanceof ServerPlayer player && player.containerMenu instanceof LogisticsDriverMenu menu)
                menu.apply(player,msg);
        });
    }

    @Override public boolean stillValid(Player player) {
        return player==owner && player.isAlive() && !player.isRemoved() && !player.isSpectator()
                && machine!=null && !machine.isRemoved() && machine.getLevel()==player.level()
                && player.level().hasChunkAt(machine.getBlockPos()) && Container.stillValidBlockEntity(machine,player);
    }

    @Override public boolean clickMenuButton(Player player,int id) {
        if (tier<2 || player.containerMenu!=this || !stillValid(player) || !player.mayBuild()
                || !player.level().mayInteract(player,machine.getBlockPos())) return false;
        if (id==MachineRedstone.BUTTON) return !machine.busy() && MachineRedstone.cycle(machine);
        return machine.setting(id);
    }

    @Override public ItemStack quickMoveStack(Player player,int index) {
        if (player!=owner || index<0 || index>=slots.size() || machine!=null && (!stillValid(player) || machine.busy()))
            return ItemStack.EMPTY;
        var slot=getSlot(index);
        if (!slot.hasItem() || !slot.mayPickup(player)) return ItemStack.EMPTY;
        var source=slot.getItem();
        var before=source.copy();
        int start=slots.size()-36;
        int hotbar=start+27;
        if (index<start) {
            if (!moveItemStackTo(source,1,slots.size(),true)) return ItemStack.EMPTY;
        } else if (start>0 && getSlot(0).mayPlace(source) && moveItemStackTo(source,0,1,false)) {
            getSlot(0).setChanged();
        } else if (index<hotbar?!moveItemStackTo(source,hotbar,slots.size(),false):!moveItemStackTo(source,start,hotbar,false)) {
            return ItemStack.EMPTY;
        }
        if (source.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player,source);
        return before;
    }
}
