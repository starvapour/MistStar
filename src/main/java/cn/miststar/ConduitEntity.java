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
    int links,ends,mounts;
    ConduitRoutes routes;
    private WeakHashMap<ConduitRoutes,Boolean> observers;
    ConduitPorts.Parcel pending;
    Direction origin;
    boolean pulled;
    long lastTrace=Long.MIN_VALUE;

    ConduitEntity(BlockPos pos,BlockState state) { super(TYPE.get(),pos,state); }

    Pipe pipe() { return (Pipe)getBlockState().getBlock(); }
    boolean opaque() { return getBlockState().getValue(OPAQUE); }

    @Override public void setBlockState(BlockState state) {
        boolean clear=level!=null && level.isClientSide && !opaque() && state.getValue(OPAQUE);
        super.setBlockState(state);
        if (clear) ConduitRenderer.clear(this);
    }

    @Override protected void applyImplicitComponents(DataComponentInput components) {
        super.applyImplicitComponents(components);
        // 状态已经由方块恢复，避免回收时覆盖玩家后续切换的新值
        components.get(DataComponents.BLOCK_STATE);
    }
    int rate() { return Math.max(1,pipe().rate()>>speed); }
    int speed() { return speed; }
    int disconnectedMask() { return disconnected; }
    boolean disconnected(Direction side) {
        return side!=null && (disconnected&(1<<side.ordinal()))!=0;
    }

    Mode mode(Direction side) { return side==null || disconnected(side)?Mode.OFF:modes[side.ordinal()]; }

    boolean open(Kind kind,Direction side) {
        return !isRemoved() && level!=null && pipe().kind==kind && mode(side)!=Mode.OFF;
    }

    void configure(Direction side,Mode mode) {
        if (side==null || !mode.available(pipe().tier)) return;
        // 面板直接指定下次使用的模式。明确选择关闭时，扳手再接回按双向处理
        setLink(side,mode==Mode.OFF?Mode.BOTH:mode,mode==Mode.OFF);
    }

    boolean toggleLink(Direction side) {
        if (side==null || level==null || level.isClientSide || isRemoved()
                || !level.hasChunkAt(worldPosition) || level.getBlockEntity(worldPosition)!=this) return false;
        setLink(side,modes[side.ordinal()],!disconnected(side));
        return true;
    }

    private void setLink(Direction side,Mode mode,boolean closed) {
        int index=side.ordinal();
        boolean changed=closed!=disconnected(side);
        if (!changed && modes[index]==mode) return;
        modes[index]=mode;
        if (closed) disconnected|=1<<index;
        else disconnected&=~(1<<index);
        updateActive();
        markNetwork(side);
        invalidateCapabilities();
        setChanged();
        // 空端也可断开，连接形状没有变化时仍须同步封口
        if (changed && level!=null && !level.isClientSide && !isRemoved()) {
            var state=getBlockState();
            level.sendBlockUpdated(worldPosition,state,state,Block.UPDATE_CLIENTS);
        }
    }

    void speed(int step) {
        if (pipe().tier<3 || step<0 || step>pipe().kind.lastStep(pipe().tier) || step==speed) return;
        speed=step;
        setChanged();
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
            var pos=worldPosition.relative(d);
            if (level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof ConduitEntity other) {
                other.dirty=true;
                other.invalidateRoutes();
            }
        }
    }

    @Override public void onLoad() {
        super.onLoad();
        markNetwork();
    }

    @Override public void setRemoved() {
        super.setRemoved();
        invalidateRoutes();
    }

    @Override public void onChunkUnloaded() {
        super.onChunkUnloaded();
        invalidateRoutes();
    }

    private int socket(BlockEntity machine,Direction face) {
        int[] sides;
        if (machine instanceof MachineEntity e) sides=e.sides;
        else if (machine instanceof GridPowerEntity e) sides=e.sides;
        else return 0;
        if (pipe().kind==Kind.ENERGY) return 3;
        var front=machine.getBlockState().getValue(Machines.FACING);
        for (int i=0;i<sides.length;i++) if (MachinePorts.side(front,i)==face) return sides[i];
        return 0;
    }

    // 外设可独立切换能力而不发邻居更新，错开轮询，只在连通性变化时刷新区块网格
    void refresh() {
        dirty=false;
        var state=getBlockState();
        int mask=0,ports=0,fittings=0;
        for (var side:SIDES) {
            var pos=worldPosition.relative(side);
            int bit=1<<side.ordinal();
            if (mode(side)==Mode.OFF || !level.hasChunkAt(pos)) continue;
            var adjacent=level.getBlockEntity(pos);
            if (adjacent instanceof ConduitEntity next) {
                if (next.open(pipe().kind,side.getOpposite())) mask|=bit;
            } else if (!level.getBlockState(pos).isAir() && ConduitPorts.connected(this,side)) {
                ports|=bit;
                fittings|=socket(adjacent,side.getOpposite())<<(2*side.ordinal());
            }
        }
        mask|=ports;
        if (links!=mask || ends!=ports) invalidateRoutes();
        links=mask;
        ends=ports;
        for (int i=0;i<6;i++) state=state.setValue(LINKS[i],(mask&(1<<i))!=0);
        boolean changed=mounts!=fittings;
        mounts=fittings;
        if (state!=getBlockState() && !isRemoved()) level.setBlock(worldPosition,state,Block.UPDATE_CLIENTS);
        else if (changed && !isRemoved()) level.sendBlockUpdated(worldPosition,state,state,Block.UPDATE_CLIENTS);
    }

    void tick() {
        if (dirty || (level.getGameTime()+worldPosition.hashCode())%20==0) refresh();
        if (routes!=null && !routes.valid()) routes=null;
        if (pending!=null) {
            ConduitRoutes.retry(this);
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
        return stack.getOrDefault(DataComponents.BLOCK_ENTITY_DATA,CustomData.EMPTY).contains("Side");
    }

    void pack(ItemStack stack) {
        if (pending!=null) saveToItem(stack,level.registryAccess());
    }

    // 扳手保留空管配置，未改过的空管仍和新管叠放
    void recover(ItemStack stack) {
        if (pending!=null || speed!=0 || ports()!=0 || disconnected!=0) saveToItem(stack,level.registryAccess());
        else stack.applyComponents(collectComponents());
    }

    private int ports() {
        int bits=0;
        for (int i=0;i<6;i++) bits|=modes[i].ordinal()<<(3*i);
        return bits;
    }

    static boolean upgrade(Pipe pipe,CustomData data,ItemStack result,HolderLookup.Provider lookup) {
        var saved=data.copyTag();
        if (!TYPE.getId().toString().equals(saved.getString("id"))) return false;
        int ports=saved.getInt("Ports"),speed=saved.getInt("Speed");
        // 存档中的步进可能来自调低服务器额定流量之前，放置时再按新管的可用步进夹紧
        if (speed<0 || speed>(pipe.tier<3?0:4)) return false;
        for (int i=0;i<6;i++) {
            int index=(ports>>(3*i))&7;
            if (index!=0 && (index>=Mode.ALL.length || !Mode.ALL[index].available(pipe.tier))) return false;
        }
        var tag=new CompoundTag();
        tag.putInt("Ports",ports);
        tag.putInt("Speed",speed);
        int closed=saved.getInt("Disconnected");
        if ((closed&~63)!=0) return false;
        if (closed!=0) tag.putByte("Disconnected",(byte)closed);
        if (saved.contains("Side")) {
            int side=saved.getInt("Side");
            if (side<0 || side>=SIDES.length) return false;
            // 调低服务器流量不缩减已取出的货物，完整余额按新管每刻限额分批交付
            var parcel=ConduitPorts.Parcel.load(pipe.kind,saved,lookup);
            if (parcel==null || parcel.amount()<1 || parcel.amount()>pipe.kind.maximumRate()
                    || !parcel.matches(pipe.kind,saved.contains("Gas")?Kind.GAS:null)
                    || pipe.tier==0 && !parcel.cold()) return false;
            tag.putInt("Side",side);
            tag.putBoolean("Pulled",saved.getBoolean("Pulled"));
            parcel.save(tag,lookup);
        }
        BlockItem.setBlockEntityData(result,TYPE.get(),tag);
        return true;
    }

    // 客户端只需六个接口的外观，不发送待交付物品及其组件
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        var tag=new CompoundTag();
        tag.putInt("Mounts",mounts);
        tag.putByte("Disconnected",(byte)disconnected);
        return tag;
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
        super.saveAdditional(tag,lookup);
        tag.putInt("Ports",ports());
        tag.putInt("Speed",speed);
        if (disconnected!=0) tag.putByte("Disconnected",(byte)disconnected);
        if (pending!=null) {
            tag.putInt("Side",origin.ordinal());
            tag.putBoolean("Pulled",pulled);
            pending.save(tag,lookup);
        }
    }

    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
        super.loadAdditional(tag,lookup);
        disconnected=tag.getByte("Disconnected")&63;
        if (tag.contains("Mounts")) {
            mounts=tag.getInt("Mounts");
            return;
        }
        int bits=tag.getInt("Ports");
        for (int i=0;i<6;i++) {
            int index=(bits>>(3*i))&7;
            modes[i]=index<Mode.ALL.length && Mode.ALL[index].available(pipe().tier)?Mode.ALL[index]:Mode.BOTH;
            if (modes[i]==Mode.OFF) {
                modes[i]=Mode.BOTH;
                disconnected|=1<<i;
            }
        }
        updateActive();
        speed=pipe().tier<3?0:Math.clamp(tag.getInt("Speed"),0,pipe().kind.lastStep(pipe().tier));
        pending=tag.contains("Side")?ConduitPorts.Parcel.load(pipe().kind,tag,lookup):null;
        origin=Direction.from3DDataValue(tag.getInt("Side"));
        pulled=tag.getBoolean("Pulled");
        dirty=true;
    }
}
