package cn.miststar;

import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import static cn.miststar.Conduits.*;
import static cn.miststar.PhaseTank.Mode;

final class ConduitEntity extends BlockEntity {
    private final Mode[] modes={Mode.BOTH,Mode.BOTH,Mode.BOTH,Mode.BOTH,Mode.BOTH,Mode.BOTH};
    private int speed,active,cursor,disconnected;
    private long last=Long.MIN_VALUE;
    private int used;
    boolean dirty=true;
    boolean jacket;
    int links,ends;
    volatile int mounts;
    ConduitRoutes routes;
    LogisticsNetwork.Grid logistics;
    private WeakHashMap<ConduitRoutes,Boolean> observers;
    ConduitPorts.Parcel pending;
    Direction origin;
    boolean pulled,fromStorage;
    long powerTick=Long.MIN_VALUE;
    long lastTrace=Long.MIN_VALUE;

    // 每个通道独立记账和寻路，只有外壳注册在区块中
    private final ConduitEntity owner;
    private final Pipe part;
    private ConduitEntity[] lanes;
    private ComputeShare bandwidth;

    ComputeShare bandwidth() {
        if (bandwidth==null) bandwidth=new ComputeShare();
        return bandwidth;
    }
    private int covers,channels;

    ConduitEntity(BlockPos pos,BlockState state) {
        super(TYPE.get(),pos,state);
        owner=this;
        part=(Pipe)state.getBlock();
        if (part.kind==Kind.BUNDLE) lanes=new ConduitEntity[BundleParts.KINDS.length];
        else channels=1<<part.kind.ordinal();
    }

    private ConduitEntity(ConduitEntity owner,Kind kind) {
        super(TYPE.get(),owner.getBlockPos(),owner.getBlockState());
        this.owner=owner;
        part=Conduits.pipe(kind,owner.part.tier);
        channels=1<<kind.ordinal();
        if (owner.level!=null) setLevel(owner.level);
    }

    Pipe pipe() { return part; }
    int rating() { return ProcessFluids.rating(part.tier,jacket); }

    boolean insulate() {
        if (part.kind!=Kind.LIQUID || part.tier!=4 || jacket || isRemoved()) return false;
        jacket=true;
        invalidateRoutes();
        owner.setChanged();
        owner.invalidateCapabilities();
        return true;
    }
    ConduitEntity physical() { return owner; }
    boolean needsRefresh() { return dirty || owner.dirty; }
    int mask() { return channels; }
    boolean has(Kind kind) { return (channels&(1<<kind.ordinal()))!=0; }
    ConduitEntity lane(Kind kind) { return !has(kind)?null:lanes==null?this:lanes[kind.ordinal()]; }

    int usableMask() {
        if (lanes==null) return rate()>0?channels:0;
        int bits=0;
        for (var lane:lanes) if (lane!=null && lane.rate()>0) bits|=lane.channels;
        return bits;
    }

    @Override public void setLevel(Level level) {
        super.setLevel(level);
        if (lanes!=null) for (var lane:lanes) if (lane!=null) lane.setLevel(level);
    }

    boolean opaque() { return getBlockState().getValue(OPAQUE); }

    @Override public void setBlockState(BlockState state) {
        boolean clear=level!=null && level.isClientSide && !opaque() && state.getValue(OPAQUE);
        super.setBlockState(state);
        if (lanes!=null) for (var lane:lanes) if (lane!=null) lane.setBlockState(state);
        if (clear) ConduitRenderer.clear(this);
    }

    @Override protected void applyImplicitComponents(DataComponentInput components) {
        super.applyImplicitComponents(components);
        // 状态已经由方块恢复，避免回收时覆盖玩家后续切换的新值
        components.get(DataComponents.BLOCK_STATE);
    }
    int rate() {
        int rate=part.rate();
        return rate==0?0:Math.max(1,rate>>speed);
    }
    int speed() { return speed; }
    int disconnectedMask() { return disconnected|owner.disconnected; }
    boolean disconnected(Direction side) {
        return side!=null && (disconnectedMask()&(1<<side.ordinal()))!=0;
    }

    Mode mode(Direction side) { return side==null || disconnected(side)?Mode.OFF:modes[side.ordinal()]; }

    boolean visible(Kind kind,Direction side) {
        var lane=lane(kind);
        return lane!=null && !lane.isRemoved() && level!=null && lane.mode(side)!=Mode.OFF;
    }

    boolean open(Kind kind,Direction side) {
        return visible(kind,side) && kind.rate(part.tier)>0;
    }

    void configure(Direction side,Mode mode) {
        if (side==null || lanes!=null || !mode.available(part.tier) || rate()==0) return;
        if (owner!=this && owner.disconnected(side) && mode!=Mode.OFF)
            owner.setLink(side,Mode.BOTH,false);
        // 面板直接指定下次使用的模式。明确选择关闭时，扳手再接回按双向处理
        setLink(side,mode==Mode.OFF || part.kind.signal()?Mode.BOTH:mode,mode==Mode.OFF);
    }

    boolean toggleLink(Direction side) {
        if (side==null || level==null || level.isClientSide || isRemoved()
                || !level.hasChunkAt(worldPosition) || level.getBlockEntity(worldPosition)!=this) return false;
        setLink(side,modes[side.ordinal()],!disconnected(side));
        return true;
    }

    private void setLink(Direction side,Mode mode,boolean closed) {
        int index=side.ordinal();
        boolean changed=closed!=((disconnected&(1<<index))!=0);
        if (!changed && modes[index]==mode) return;
        modes[index]=mode;
        if (closed) disconnected|=1<<index;
        else disconnected&=~(1<<index);
        updateActive();
        owner.markNetwork(side);
        owner.invalidateCapabilities();
        owner.setChanged();
        // 空端也可断开，连接形状没有变化时仍须同步封口
        if (changed && level!=null && !level.isClientSide && !isRemoved()) {
            var state=getBlockState();
            level.sendBlockUpdated(worldPosition,state,state,Block.UPDATE_CLIENTS);
        }
    }

    void speed(int step) {
        if (pipe().tier<3 || step<0 || step>pipe().kind.lastStep(pipe().tier) || step==speed) return;
        speed=step;
        owner.setChanged();
        if (level!=null && !level.isClientSide && !isRemoved())
            level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
    }

    private void updateActive() {
        active=0;
        for (int i=0;i<6;i++) if (modes[i]==Mode.PULL || modes[i]==Mode.PUSH) active|=1<<i;
        active&=~disconnected;
    }

    int flow() {
        return level!=null && last>=level.getGameTime()-1?used:0;
    }

    int remaining() {
        return Math.max(0,rate()-(last==level.getGameTime()?used:0));
    }

    void debit(int amount) {
        if (last!=level.getGameTime()) {
            last=level.getGameTime();
            used=0;
        }
        used+=amount;
    }

    void watch(ConduitRoutes routes) {
        if (observers==null) observers=new WeakHashMap<>();
        observers.put(routes,Boolean.TRUE);
    }

    // 只清理经过本节点的路径，拆线后入口淘汰的旧树由弱键释放
    void invalidateRoutes() {
        if (lanes!=null) for (var lane:lanes) if (lane!=null) lane.invalidateRoutes();
        logistics=null;
        if (observers!=null) {
            observers.keySet().forEach(ConduitRoutes::invalidate);
            observers.clear();
        }
        routes=null;
    }

    void markNetwork() { markNetwork(null); }

    private void markNetwork(Direction side) {
        dirty=true;
        invalidateRoutes();
        if (level==null || level.isClientSide) return;
        for (var d:SIDES) {
            if (side!=null && side!=d) continue;
            MachinePortState.dirty(level,worldPosition.relative(d));
        }
    }

    @Override public void onLoad() {
        super.onLoad();
        markNetwork();
    }

    @Override public void setRemoved() {
        super.setRemoved();
        if (lanes!=null) for (var lane:lanes) if (lane!=null) lane.setRemoved();
        invalidateRoutes();
    }

    @Override public void clearRemoved() {
        super.clearRemoved();
        if (lanes!=null) for (var lane:lanes) if (lane!=null) lane.clearRemoved();
    }

    @Override public void onChunkUnloaded() {
        super.onChunkUnloaded();
        invalidateRoutes();
    }

    private int socket(BlockPos pos,BlockEntity machine,Direction face) {
        if (machine instanceof LogisticsDriver.Entity driver) return driver.mode(face);
        if (machine instanceof RocketCore || machine==null && level.getBlockState(pos).is(Rocket.block("rocket_foundation"))) {
            var link=RocketPorts.port(level,pos,face);
            if (link==null) return 0;
            return part.kind==Kind.ENERGY || part.kind==Kind.COMPUTE?3:MachinePortState.material(link.mode());
        }
        if (machine==null || machine instanceof Factories.Anchor) {
            var port=ConduitPorts.factory(level,pos,face,machine);
            if (port==null) return 0;
            if (part.kind==Kind.COMPUTE) return MachinePortState.compute(port.mode())?3:0;
            if (part.kind==Kind.ENERGY) {
                boolean power=port.core() instanceof GridPowerEntity grid && grid.generator
                        ?MachinePortState.gridPower(port.mode()):MachinePortState.power(port.mode());
                return power?3:0;
            }
            return ConduitPorts.material(port);
        }
        if (part.kind==Kind.COMPUTE) return 3;
        if (machine instanceof ResearchNode) return part.kind==Kind.ENERGY?3:part.kind==Kind.GAS?1:0;
        if (machine instanceof ResearchCore core) return part.kind==Kind.ITEM && core.items(face)!=null?2:0;
        if (part.kind==Kind.ENERGY && (machine instanceof MachineEntity || machine instanceof ComputeServer.Entity
                || machine instanceof PipeAssembler.Entity || machine instanceof GridPowerEntity grid && grid.generator)) return 3;
        if (machine instanceof PipeAssembler.Entity assembler) return MachinePortState.material(assembler.mode(face));
        if (machine instanceof ComputeServer.Entity server) return MachinePortState.material(server.mode(face));
        if (machine instanceof GridPowerEntity grid) {
            int mode=MachinePortState.gridBase(grid.mode(face));
            return mode==3?2:mode;
        }
        if (machine instanceof MachineEntity e) {
            var front=machine.getBlockState().getValue(Machines.FACING);
            for (int i=0;i<e.sides.length;i++) if (MachinePorts.side(front,i)==face)
                return MachinePortState.material(e.sides[i]);
        }
        return 0;
    }

    // 外设可独立切换能力而不发邻居更新，错开轮询，只在连通性变化时刷新区块网格
    void refresh() {
        if (owner!=this) {
            owner.refresh();
            return;
        }
        var state=getBlockState();
        int old=mounts;
        boolean laneChanged=false;
        dirty=false;
        int shape=0;
        if (lanes==null) shape=scan(null);
        else {
            mounts=links=ends=0;
            var neighbors=new Neighbors();
            for (var lane:lanes) if (lane!=null) {
                int contacts=lane.mounts,connected=lane.links,ports=lane.ends;
                shape|=lane.scan(neighbors);
                laneChanged|=contacts!=lane.mounts || connected!=lane.links || ports!=lane.ends;
                links|=lane.links;
                ends|=lane.ends;
                for (int i=0;i<12;i+=2) if ((mounts&(3<<i))==0) mounts|=lane.mounts&(3<<i);
            }
        }
        for (int i=0;i<6;i++) state=state.setValue(LINKS[i],(shape&(1<<i))!=0);
        if (state!=getBlockState() && !isRemoved()) level.setBlock(worldPosition,state,Block.UPDATE_CLIENTS);
        else if ((mounts!=old || laneChanged) && !isRemoved()) level.sendBlockUpdated(worldPosition,state,state,Block.UPDATE_CLIENTS);
    }

    // 仅在同一管壳本次刷新中共用空气与相邻管壳，各路独立判断阀门、速率和可见性
    private static final class Neighbors {
        int known;
        final ConduitEntity[] pipes=new ConduitEntity[6];

        void remember(Direction side,ConduitEntity pipe) {
            known|=1<<side.ordinal();
            pipes[side.ordinal()]=pipe;
        }
    }

    private int scan(Neighbors neighbors) {
        dirty=false;
        int mask=0,ports=0,fittings=0,decoration=0;
        var kind=part.kind;
        boolean usable=rate()>0;
        for (var side:SIDES) {
            int bit=1<<side.ordinal();
            boolean known=neighbors!=null && (neighbors.known&bit)!=0;
            if (mode(side)==Mode.OFF || known && neighbors.pipes[side.ordinal()]==null) continue;
            var pos=known?neighbors.pipes[side.ordinal()].getBlockPos():worldPosition.relative(side);
            if (!known && !level.hasChunkAt(pos)) continue;
            var adjacent=known?neighbors.pipes[side.ordinal()]:level.getBlockEntity(pos);
            var face=side.getOpposite();
            if (adjacent instanceof ConduitEntity next) {
                if (!known && neighbors!=null) neighbors.remember(side,next);
                if (usable && next.open(kind,face)) mask|=bit;
                else if (next.visible(kind,face)) decoration|=bit;
                continue;
            }
            var neighbor=level.getBlockState(pos);
            if (neighbor.isAir()) {
                if (neighbors!=null) neighbors.remember(side,null);
                continue;
            }
            if (neighbor.getBlock() instanceof Pipe pipe) {
                if (pipe.kind==kind && (pipe.kind.signal() || neighbor.getValue(LINKS[face.ordinal()]))) decoration|=bit;
                continue;
            }
            // 外设能力回调可能改动其他方向，后续通道须重新取邻居
            if (neighbors!=null) neighbors.known=0;
            if (kind.cargo() && adjacent instanceof LogisticsDriver.Entity driver && driver.accepts(face)) {
                decoration|=bit;
                if (usable) fittings|=socket(pos,driver,face)<<(2*side.ordinal());
            } else if (kind==Kind.COMPUTE?ComputeNetwork.connects(level,pos,face):ConduitPorts.connected(this,side)) {
                if (usable) {
                    ports|=bit;
                    fittings|=socket(pos,adjacent,face)<<(2*side.ordinal());
                } else decoration|=bit;
            }
        }
        mask|=ports;
        if (links!=mask || ends!=ports) invalidateRoutes();
        links=mask;
        ends=ports;
        mounts=fittings;
        return mask|decoration;
    }

    void tick() {
        if (dirty || (level.getGameTime()+worldPosition.hashCode())%20==0) refresh();
        if (lanes==null) tickChannel();
        else for (var lane:lanes) if (lane!=null && lane.rate()>0) lane.tickChannel();
    }

    private void tickChannel() {
        if (part.kind==Kind.COMPUTE) return;
        if (routes!=null && !routes.valid()) routes=null;
        if (pending!=null) {
            ConduitRoutes.retry(this);
            return;
        }
        if (pipe().kind==Kind.ENERGY) {
            if (ends!=0 && powerTick!=level.getGameTime()) ConduitRoutes.power(this);
            return;
        }
        if ((active&ends)==0 || remaining()<=0) return;
        int first=cursor;
        for (int i=0;i<6;i++) {
            int index=(i+first)%6;
            if ((active&ends&(1<<index))==0) continue;
            if (ConduitRoutes.pump(this,SIDES[index],modes[index]==Mode.PULL)) {
                cursor=(index+1)%6;
                break;
            }
        }
    }

    static boolean carrying(ItemStack stack) {
        var data=stack.getOrDefault(DataComponents.BLOCK_ENTITY_DATA,CustomData.EMPTY);
        if (data.contains("Side")) return true;
        if (!data.contains("Channels")) return false;
        var tag=data.getUnsafe();
        for (var kind:BundleParts.KINDS) if (tag.contains("Lane"+kind.ordinal())
                && tag.getCompound("Lane"+kind.ordinal()).contains("Side")) return true;
        return false;
    }

    boolean carrying() {
        if (lanes!=null) for (var lane:lanes) if (lane!=null && lane.pending!=null) return true;
        return pending!=null;
    }

    void pack(ItemStack stack) {
        if (lanes!=null || pending!=null || jacket) saveToItem(stack,level.registryAccess());
    }

    // 扳手保留空管配置，未改过的空管仍和新管叠放
    void recover(ItemStack stack) {
        if (lanes!=null || pending!=null || jacket || speed!=0 || ports()!=0 || disconnected!=0) saveToItem(stack,level.registryAccess());
        else stack.applyComponents(collectComponents());
    }

    private int ports() {
        int bits=0;
        for (int i=0;i<6;i++) bits|=modes[i].ordinal()<<(3*i);
        return bits;
    }

    static boolean upgrade(Pipe pipe,CustomData data,ItemStack result,HolderLookup.Provider lookup) {
        if (pipe.kind==Kind.BUNDLE || data.contains("Channels")) return false;
        var saved=data.copyTag();
        if (!TYPE.getId().toString().equals(saved.getString("id"))) return false;
        int ports=saved.getInt("Ports"),speed=saved.getInt("Speed");
        // 存档中的步进可能来自调低服务器额定流量之前，放置时再按新管的可用步进夹紧
        if (speed<0 || speed>(pipe.tier<3?0:4)) return false;
        int closed=saved.getInt("Disconnected");
        for (int i=0;i<6;i++) {
            int index=(ports>>(3*i))&7;
            if (index!=0 && (index>=Mode.ALL.length || !Mode.ALL[index].available(pipe.tier))) return false;
            if (pipe.kind.signal() && Mode.ALL[index]==Mode.OFF) closed|=1<<i;
        }
        var tag=new CompoundTag();
        tag.putInt("Ports",pipe.kind.signal()?0:ports);
        tag.putInt("Speed",speed);
        boolean jacket=pipe.kind==Kind.LIQUID && pipe.tier==4 && saved.getBoolean("VacuumJacket");
        if ((closed&~63)!=0) return false;
        if (closed!=0) tag.putByte("Disconnected",(byte)closed);
        if (saved.contains("Side")) {
            int side=saved.getInt("Side");
            if (side<0 || side>=SIDES.length) return false;
            // 调低服务器流量不缩减已取出的货物，完整余额按新管每刻限额分批交付
            var parcel=ConduitPorts.Parcel.load(pipe.kind,saved,lookup);
            if (parcel==null || parcel.amount()<1 || parcel.amount()>pipe.kind.maximumRate()
                    || !parcel.matches(pipe.kind,saved.contains("Gas")?Kind.GAS:null)
                    || parcel.grade()>ProcessFluids.rating(pipe.tier,jacket)) return false;
            tag.putInt("Side",side);
            tag.putBoolean("Pulled",saved.getBoolean("Pulled"));
            if (pipe.kind==Kind.ENERGY && saved.getBoolean("FromStorage")) tag.putBoolean("FromStorage",true);
            parcel.save(tag,lookup);
        }
        BlockItem.setBlockEntityData(result,TYPE.get(),tag);
        return true;
    }

    // 客户端只需六个接口的外观，不发送待交付物品及其组件
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        var tag=new CompoundTag();
        tag.putInt("Mounts",mounts);
        if (speed!=0) tag.putByte("Speed",(byte)speed);
        if (lanes!=null) {
            tag.putInt("Channels",channels);
            for (var lane:lanes) if (lane!=null) {
                var data=new CompoundTag();
                data.putInt("Mounts",lane.mounts);
                if (lane.speed!=0) data.putByte("Speed",(byte)lane.speed);
                data.putByte("Disconnected",(byte)lane.disconnected);
                data.putInt("Links",lane.links);
                data.putInt("Ends",lane.ends);
                tag.put("Lane"+lane.part.kind.ordinal(),data);
            }
        }
        tag.putByte("Disconnected",(byte)disconnected);
        return tag;
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
        super.saveAdditional(tag,lookup);
        if (lanes!=null) {
            tag.putInt("Channels",channels);
            if (covers!=0) tag.putInt("Covers",covers);
            if (disconnected!=0) tag.putByte("Disconnected",(byte)disconnected);
            for (var lane:lanes) if (lane!=null && (lane.pending!=null || lane.jacket || lane.ports()!=0
                    || lane.speed!=0 || lane.disconnected!=0)) {
                var data=new CompoundTag();
                lane.saveAdditional(data,lookup);
                tag.put("Lane"+lane.part.kind.ordinal(),data);
            }
            return;
        }
        tag.putInt("Ports",ports());
        tag.putInt("Speed",speed);
        if (jacket) tag.putBoolean("VacuumJacket",true);
        if (disconnected!=0) tag.putByte("Disconnected",(byte)disconnected);
        if (pending!=null) {
            tag.putInt("Side",origin.ordinal());
            tag.putBoolean("Pulled",pulled);
            if (fromStorage && pipe().kind==Kind.ENERGY) tag.putBoolean("FromStorage",true);
            pending.save(tag,lookup);
        }
    }

    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
        super.loadAdditional(tag,lookup);
        disconnected=tag.getByte("Disconnected")&63;
        if (lanes!=null) {
            int mask=BundleParts.mask(tag);
            if (mask!=channels) {
                invalidateRoutes();
                channels=mask;
                for (var kind:BundleParts.KINDS) {
                    int index=kind.ordinal();
                    if (lanes[index]!=null && !has(kind)) {
                        lanes[index].setRemoved();
                        lanes[index]=null;
                    } else if (lanes[index]==null && has(kind)) lanes[index]=new ConduitEntity(this,kind);
                }
                if (level!=null) invalidateCapabilities();
            }
            covers=tag.getInt("Covers")&channels;
            int before=mounts;
            mounts=tag.getInt("Mounts");
            if (mounts!=before && level!=null && level.isClientSide)
                level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS);
            for (var lane:lanes) if (lane!=null) lane.loadAdditional(tag.getCompound("Lane"+lane.part.kind.ordinal()),lookup);
            dirty=true;
            return;
        }
        if (tag.contains("Mounts")) {
            speed=Math.clamp(tag.getInt("Speed"),0,4);
            links=tag.getInt("Links");
            ends=tag.getInt("Ends");
            mounts=tag.getInt("Mounts");
            return;
        }
        jacket=part.kind==Kind.LIQUID && part.tier==4 && tag.getBoolean("VacuumJacket");
        int bits=tag.getInt("Ports");
        for (int i=0;i<6;i++) {
            int index=(bits>>(3*i))&7;
            modes[i]=index<Mode.ALL.length && Mode.ALL[index].available(pipe().tier)?Mode.ALL[index]:Mode.BOTH;
            if (modes[i]==Mode.OFF) {
                modes[i]=Mode.BOTH;
                disconnected|=1<<i;
            }
            if (part.kind.signal()) modes[i]=Mode.BOTH;
        }
        updateActive();
        speed=pipe().tier<3?0:Math.clamp(tag.getInt("Speed"),0,pipe().kind.lastStep(pipe().tier));
        pending=tag.contains("Side")?ConduitPorts.Parcel.load(pipe().kind,tag,lookup):null;
        origin=Direction.from3DDataValue(tag.getInt("Side"));
        pulled=tag.getBoolean("Pulled");
        fromStorage=pipe().kind==Kind.ENERGY && tag.getBoolean("FromStorage");
        dirty=true;
    }
}
