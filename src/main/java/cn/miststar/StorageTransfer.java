package cn.miststar;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

// 外调锁属于当前阵列。吞吐按世界和端口坐标记账，本刻换面、重放端口、重选主机都不会刷新。
final class StorageTransfer {
    private static final int IN=1,OUT=2;
    private static final WeakHashMap<Level,Traffic> TRAFFIC=new WeakHashMap<>();
    private int cursor;
    private WeakHashMap<StoragePort,Integer> cursors;
    private boolean busy;

    boolean busy() { return busy; }
    boolean begin() {
        if (busy) return false;
        busy=true;
        return true;
    }
    void end() { busy=false; }

    private static final class Traffic {
        long tick=Long.MIN_VALUE;
        final Long2IntOpenHashMap used=new Long2IntOpenHashMap();
        final Long2IntOpenHashMap direction=new Long2IntOpenHashMap();
    }

    private static synchronized Traffic traffic(StorageCore core) {
        var level=core.getLevel();
        var traffic=TRAFFIC.computeIfAbsent(level,k->new Traffic());
        long now=level.getGameTime();
        if (traffic.tick!=now) {
            traffic.tick=now;
            traffic.used.clear();
            traffic.direction.clear();
        }
        return traffic;
    }

    private static int remaining(StorageCore core,StoragePort port) {
        return Math.max(0,core.rate()-traffic(core).used.get(port.getBlockPos().asLong()));
    }

    static void register(IEventBus bus) {
        bus.addListener((RegisterCapabilitiesEvent event)->{
            var type=StoragePort.TYPE.get();
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,type,(port,side)->{
                var e=endpoint(port,side);
                return e!=null && e.core.kind==Storage.Kind.POWER?new Power(e):null;
            });
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,type,(port,side)->{
                var e=endpoint(port,side);
                return e!=null && e.core.kind==Storage.Kind.ITEM?new Items(e):null;
            });
            event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,type,StorageTransfer::fluid);
        });
    }

    static IFluidHandler fluid(StoragePort port,Direction side) {
        var e=endpoint(port,side);
        return e!=null && (e.core.kind==Storage.Kind.LIQUID || e.core.kind==Storage.Kind.GAS)?new Fluids(e):null;
    }

    private static Endpoint endpoint(StoragePort port,Direction side) {
        if (side==null || port.isRemoved() || !(port.getLevel() instanceof ServerLevel level)
                || !level.getServer().isSameThread() || port.outward()!=side || port.mode()==0) return null;
        var core=port.core();
        return core==null?null:new Endpoint(port,side,core,port.mode());
    }

    // 外部可以长时间缓存能力。旧引用永远不能随端口改向、拆装而改为访问另一座仓库。
    private record Endpoint(StoragePort port,Direction side,StorageCore core,int mode) {
        private boolean bound() {
            return !port.isRemoved() && !core.isRemoved()
                    && port.getLevel() instanceof ServerLevel level && level.getServer().isSameThread()
                    && port.mode()==mode && port.outward()==side && port.core()==core;
        }

        boolean open() { return !core.transfer.busy && bound(); }
        boolean active() { return port.active && bound(); }
        boolean permits(int role) { return (mode&role)!=0; }

        int begin(int want,int role) {
            if (want<=0 || !permits(role) || !open()) return 0;
            int n=Math.min(want,remaining(core,port));
            return n>0 && core.transfer.begin()?n:0;
        }
        void debit(int n,boolean simulate) {
            if (!simulate && n>0) traffic(core).used.addTo(port.getBlockPos().asLong(),n);
        }
        void end() { core.transfer.end(); }
    }

    private static int visible(long n) { return Math.clamp(n,0,Integer.MAX_VALUE); }

    private record Power(Endpoint e) implements IEnergyStorage {
        @Override public boolean canReceive() { return e.permits(IN) && e.open(); }
        @Override public boolean canExtract() { return e.permits(OUT) && e.open(); }
        @Override public int getEnergyStored() { return e.open()?visible(e.core.stock.energy()):0; }
        @Override public int getMaxEnergyStored() {
            return e.open()?visible(Math.max(e.core.capacity(),e.core.stock.energy())):0;
        }
        private int move(int amount,boolean simulate,int role) {
            int n=e.begin(amount,role);
            if (n==0) return 0;
            try {
                int moved=role==IN?e.core.stock.receive(n,simulate):e.core.stock.extract(n,simulate);
                e.debit(moved,simulate);
                return moved;
            } finally { e.end(); }
        }
        @Override public int receiveEnergy(int amount,boolean simulate) { return move(amount,simulate,IN); }
        @Override public int extractEnergy(int amount,boolean simulate) { return move(amount,simulate,OUT); }
    }

    private record Fluids(Endpoint e) implements IFluidHandler {
        @Override public int getTanks() { return e.open()?Math.max(1,e.core.stock.size()):1; }
        @Override public int getTankCapacity(int tank) {
            if (tank<0 || !e.open() || tank>=Math.max(1,e.core.stock.size())) return 0;
            var stock=e.core.stock;
            return visible(stock.count(tank)+Math.max(0,e.core.capacity()-stock.amount()));
        }
        @Override public FluidStack getFluidInTank(int tank) {
            return tank>=0 && e.open()?e.core.stock.storedFluid(tank):FluidStack.EMPTY;
        }
        @Override public boolean isFluidValid(int tank,FluidStack sample) {
            return tank>=0 && e.permits(IN) && e.open() && tank<Math.max(1,e.core.stock.size()) && e.core.stock.accepts(sample);
        }
        @Override public int fill(FluidStack sample,FluidAction action) {
            int n=e.begin(sample.getAmount(),IN);
            if (n==0) return 0;
            try {
                int moved=e.core.stock.fill(sample,n,action.simulate());
                e.debit(moved,action.simulate());
                return moved;
            } finally { e.end(); }
        }
        private FluidStack take(int max,FluidStack filter,FluidAction action) {
            int n=e.begin(max,OUT);
            if (n==0) return FluidStack.EMPTY;
            try {
                var sample=e.core.stock.drain(filter,n,action.simulate());
                e.debit(sample.getAmount(),action.simulate());
                return sample;
            } finally { e.end(); }
        }
        @Override public FluidStack drain(int max,FluidAction action) { return take(max,FluidStack.EMPTY,action); }
        @Override public FluidStack drain(FluidStack sample,FluidAction action) {
            return take(sample.getAmount(),sample,action);
        }
    }

    // 双向口逐类展示总量并在末尾保留投料位，每种物品只允许一个槽接受，避免总线模拟重复计算
    private record Items(Endpoint e) implements IItemHandler {
        @Override public int getSlots() {
            return !e.permits(OUT) || !e.open()?1:Math.max(1,e.core.stock.size()+(e.permits(IN)?1:0));
        }
        @Override public int getSlotLimit(int slot) { return slot>=0 && slot<getSlots()?Integer.MAX_VALUE:0; }
        @Override public ItemStack getStackInSlot(int slot) {
            return e.permits(OUT) && slot>=0 && e.open()?e.core.stock.storedItem(slot):ItemStack.EMPTY;
        }
        @Override public boolean isItemValid(int slot,ItemStack stack) {
            return accepts(slot,stack) && StorageStock.allowed(stack);
        }
        private boolean accepts(int slot,ItemStack stack) {
            if (slot<0 || !e.permits(IN) || !e.open() || stack.isEmpty()) return false;
            return slot==destination(stack);
        }
        private int destination(ItemStack stack) {
            if (!e.permits(OUT)) return 0;
            int prior=e.core.stock.slot(stack);
            return prior<0?e.core.stock.size():prior;
        }
        @Override public ItemStack insertItem(int slot,ItemStack stack,boolean simulate) {
            if (!accepts(slot,stack)) return stack;
            int n=e.begin(stack.getCount(),IN);
            if (n==0) return stack;
            try {
                int moved=e.core.stock.insertCount(stack,n,simulate);
                e.debit(moved,simulate);
                if (moved==0) return stack;
                return moved==stack.getCount()?ItemStack.EMPTY:stack.copyWithCount(stack.getCount()-moved);
            } finally { e.end(); }
        }
        @Override public ItemStack extractItem(int slot,int amount,boolean simulate) {
            int n=e.begin(amount,OUT);
            if (n==0) return ItemStack.EMPTY;
            try {
                if (slot<0 || slot>=e.core.stock.size()) return ItemStack.EMPTY;
                var stack=e.core.stock.take(slot,n,simulate);
                e.debit(stack.getCount(),simulate);
                return stack;
            } finally { e.end(); }
        }
    }

    static StorageCore owner(Level level,BlockPos pos) {
        return VaporCloud.loaded(level,pos) && level.getBlockEntity(pos) instanceof StoragePort port?port.core():null;
    }

    // 多个端口和普通储电箱共用箱间流向锁。只在实际箱间交付时记方向，给负载供电仍可同时补电。
    static BlockEntity cell(BlockEntity device) {
        if (device instanceof StoragePort port) device=port.core();
        if (device instanceof StorageCore core && core.kind==Storage.Kind.POWER) return core;
        return device instanceof GridPowerEntity grid && !grid.generator?grid:null;
    }

    static boolean cellAllowed(BlockEntity cell,boolean sending) {
        if (cell instanceof GridPowerEntity grid) return grid.cellAllowed(sending);
        if (!(cell instanceof StorageCore core)) return true;
        if (core.isRemoved()) return false;
        int direction=traffic(core).direction.get(core.origin().asLong());
        return direction==0 || direction==(sending?OUT:IN);
    }

    static void cellMoved(BlockEntity cell,boolean sending) {
        if (cell instanceof GridPowerEntity grid) grid.cellMoved(sending);
        else if (cell instanceof StorageCore core)
            traffic(core).direction.put(core.origin().asLong(),sending?OUT:IN);
    }

    static void tick(StorageCore core) {
        var transfer=core.transfer;
        if (transfer.busy || !(core.getLevel() instanceof ServerLevel level)
                || !level.getServer().isSameThread()) return;
        if (core.tier<3 && core.kind!=Storage.Kind.POWER) return;
        var ports=core.ports();
        if (ports.isEmpty() || !transfer.begin()) return;
        try {
            int first=transfer.cursor%ports.size();
            boolean rotate=true;
            for (int i=0;i<ports.size();i++) {
                int index=(first+i)%ports.size();
                var port=ports.get(index);
                if (!port.active || port.isRemoved() || port.mode()==0 || port.mode()==3) continue;
                boolean send=port.mode()==OUT;
                if (send && (core.kind==Storage.Kind.LIQUID || core.kind==Storage.Kind.GAS) && core.marked().isEmpty()) continue;
                if (core.tier<3 && !send || send && core.stock.amount()==0 || !send && core.stock.overflow()) continue;
                int limit=remaining(core,port);
                if (limit<=0) continue;
                var side=port.outward();
                var pos=port.getBlockPos().relative(side);
                if (core.includes(pos) || !VaporCloud.loaded(level,pos)) continue;
                var link=new Endpoint(port,side,core,port.mode());
                if (!link.active()) continue;
                var neighbor=level.getBlockEntity(pos);
                if (neighbor instanceof StoragePort other && (other.outward()!=side.getOpposite()
                        || (other.mode()&(send?IN:OUT))==0 || other.core()==core)) continue;
                int moved=switch (core.kind) {
                    case POWER -> transfer.power(link,pos,side.getOpposite(),neighbor,send,limit);
                    case LIQUID,GAS -> transfer.media(link,pos,side.getOpposite(),send,limit);
                    case ITEM -> transfer.items(link,pos,side.getOpposite(),send,limit);
                };
                if (moved<=0) continue;
                link.debit(moved,false);
                if (rotate) {
                    transfer.cursor=index+1;
                    rotate=false;
                }
                if (core.isRemoved() || !core.operational()) break;
            }
        } finally { transfer.end(); }
    }

    private int power(Endpoint link,BlockPos pos,Direction face,BlockEntity neighbor,boolean send,int limit) {
        // 岚星电线有独立的网络调度，直连设备只访问正外侧，并按实际交付量记账。
        if (neighbor instanceof ConduitEntity) return 0;
        var core=link.core;
        var port=core.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK,pos,face);
        if (port==null) return 0;
        int roles=ConduitEnergy.roles(port,neighbor,face);
        if ((roles&(send?ConduitEnergy.RECEIVE:ConduitEnergy.SUPPLY))==0 || !link.active()) return 0;
        var other=cell(neighbor);
        boolean between=other!=null || roles==(ConduitEnergy.RECEIVE|ConduitEnergy.SUPPLY);
        if (between && (!cellAllowed(core,send) || !cellAllowed(other,!send))) return 0;
        int max=send?core.stock.extract(limit,true):core.stock.receive(limit,true);
        if (max<=0) return 0;
        int n=Math.clamp(send?port.receiveEnergy(max,false):port.extractEnergy(max,false),0,max);
        if (n==0) return 0;
        if (send) core.stock.extract(n,false);
        else core.stock.receive(n,false);
        if (between) {
            cellMoved(core,send);
            cellMoved(other,!send);
        }
        return n;
    }

    private int media(Endpoint link,BlockPos pos,Direction face,boolean send,int limit) {
        var core=link.core;
        var level=core.getLevel();
        var port=core.kind==Storage.Kind.GAS?StorageMedia.neighbor(level,pos,face)
                :level.getCapability(Capabilities.FluidHandler.BLOCK,pos,face);
        if (port==null || !link.active()) return 0;
        if (send) {
            var selected=core.marked();
            var offered=core.stock.drain(selected,limit,true);
            if (offered.isEmpty()) return 0;
            int max=offered.getAmount();
            int n=Math.clamp(port.fill(offered,EXECUTE),0,max);
            if (n>0) core.stock.drain(selected,n,false);
            return n;
        }
        int tanks=port.getTanks();
        if (cursors==null) cursors=new WeakHashMap<>();
        int next=cursors.getOrDefault(link.port,0);
        boolean triedDefault=false;
        for (int i=0;i<Math.min(tanks,64);i++) {
            int slot=next%tanks;
            next=slot+1;
            var sample=port.getFluidInTank(slot);
            if (sample.isEmpty()) {
                if (triedDefault) continue;
                triedDefault=true;
            }
            var offer=sample.isEmpty()?port.drain(limit,SIMULATE):port.drain(sample.copyWithAmount(limit),SIMULATE);
            if (offer.isEmpty()) continue;
            int n=Math.min(limit,core.stock.fill(offer,true));
            if (n<=0) continue;
            if (!link.active()) return 0;
            var actual=port.drain(offer.copyWithAmount(n),EXECUTE);
            if (actual.isEmpty()) continue;
            int moved=FluidStack.isSameFluidSameComponents(offer,actual)
                    ?core.stock.fill(actual,n,false):0;
            if (moved<actual.getAmount()) port.fill(actual.copyWithAmount(actual.getAmount()-moved),EXECUTE);
            cursors.put(link.port,next);
            return moved;
        }
        cursors.put(link.port,next);
        return 0;
    }

    private int items(Endpoint link,BlockPos pos,Direction face,boolean send,int limit) {
        var core=link.core;
        var level=core.getLevel();
        var port=level.getCapability(Capabilities.ItemHandler.BLOCK,pos,face);
        if (port==null) return 0;
        int slots=send?core.stock.size():port.getSlots();
        // 各端口分开轮换。限制一次探查的种类，畅通时允许连续发送多堆，阻塞时不遍历整个仓库。
        if (cursors==null) cursors=new WeakHashMap<>();
        int next=cursors.getOrDefault(link.port,0);
        int moved=0,misses=0;
        for (int i=0;i<256 && misses<Math.min(slots,64) && moved<limit;i++) {
            int slot=next%slots;
            next=slot+1;
            misses++;
            int max=limit-moved;
            if (send) {
                // 对端满种类时先查私有索引。外部能力仍拿到独立的物品栈，不共享可变样品。
                if (port instanceof Items target && !target.e.core.stock.mayAcceptType(core.stock,slot)) continue;
                var sample=core.stock.take(slot,max,true);
                if (sample.isEmpty()) continue;
                if (!link.active()) break;
                int size=sample.getCount();
                // 两座仓库直连时由目标目录定位接收位，避免每堆都扫描整张目录。
                var rest=port instanceof Items target?target.insertItem(target.destination(sample),sample,false)
                        :ItemHandlerHelper.insertItem(port,sample,false);
                int n=size-Math.clamp(rest.getCount(),0,size);
                if (n==0) continue;
                core.stock.take(slot,n,false);
                moved+=n;
                misses=0;
                slots=core.stock.size();
            } else {
                var offer=port.extractItem(slot,max,true);
                int n=core.stock.insertCount(offer,max,true);
                if (n<=0) continue;
                if (!link.active()) break;
                var actual=port.extractItem(slot,n,false);
                if (actual.isEmpty()) continue;
                int size=actual.getCount();
                int count=Math.min(n,size);
                int accepted=ItemStack.isSameItemSameComponents(actual,offer)
                        ?core.stock.insertCount(actual,count,false):0;
                moved+=accepted;
                if (accepted>0) misses=0;
                if (accepted<size) {
                    var rest=actual.copyWithCount(size-accepted);
                    if (slot<port.getSlots()) rest=port.insertItem(slot,rest,false);
                    if (!rest.isEmpty()) Block.popResource(level,pos,rest);
                    break;
                }
                slots=port.getSlots();
            }
        }
        cursors.put(link.port,next);
        return moved;
    }
}
