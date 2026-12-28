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
    private int speed,active,cursor;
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
    int rate() { return Math.max(1,pipe().rate()>>speed); }
    int speed() { return speed; }
    Mode mode(Direction side) { return side==null?Mode.OFF:modes[side.ordinal()]; }

    boolean open(Kind kind,Direction side) {
        return !isRemoved() && level!=null && pipe().kind==kind && mode(side)!=Mode.OFF;
    }

    void configure(Direction side,Mode mode) {
        if (!mode.available(pipe().tier) || mode(side)==mode) return;
        modes[side.ordinal()]=mode;
        updateActive();
        markNetwork();
        invalidateCapabilities();
        setChanged();
    }

    void speed(int step) {
        if (pipe().tier<3 || step<0 || step>pipe().kind.lastStep(pipe().tier) || step==speed) return;
        speed=step;
        setChanged();
    }

    private void updateActive() {
        active=0;
        for (int i=0;i<6;i++) if (modes[i]==Mode.PULL || modes[i]==Mode.PUSH) active|=1<<i;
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

    void markNetwork() {
        dirty=true;
        invalidateRoutes();
        if (level==null || level.isClientSide) return;
        for (var d:SIDES) {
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
        if (pending!=null || speed!=0 || ports()!=0) saveToItem(stack,level.registryAccess());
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
        if (speed<0 || speed>(pipe.tier<3?0:pipe.kind.lastStep(pipe.tier))) return false;
        for (int i=0;i<6;i++) {
            int index=(ports>>(3*i))&7;
            if (index!=0 && (index>=Mode.ALL.length || !Mode.ALL[index].available(pipe.tier))) return false;
        }
        var tag=new CompoundTag();
        tag.putInt("Ports",ports);
        tag.putInt("Speed",speed);
        if (saved.contains("Side")) {
            int side=saved.getInt("Side");
            if (side<0 || side>=SIDES.length) return false;
            // 在途余量可能先于调速产生，按原管未降速时的单次上限核对
            var parcel=ConduitPorts.Parcel.load(pipe.kind,saved,lookup);
            if (parcel==null || parcel.amount()<1 || parcel.amount()>pipe.rate()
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
        return tag;
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
        super.saveAdditional(tag,lookup);
        tag.putInt("Ports",ports());
        tag.putInt("Speed",speed);
        if (pending!=null) {
            tag.putInt("Side",origin.ordinal());
            tag.putBoolean("Pulled",pulled);
            pending.save(tag,lookup);
        }
    }

    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup) {
        super.loadAdditional(tag,lookup);
        if (tag.contains("Mounts")) {
            mounts=tag.getInt("Mounts");
            return;
        }
        int bits=tag.getInt("Ports");
        for (int i=0;i<6;i++) {
            int index=(bits>>(3*i))&7;
            modes[i]=index<Mode.ALL.length && Mode.ALL[index].available(pipe().tier)?Mode.ALL[index]:Mode.BOTH;
        }
        updateActive();
        speed=pipe().tier<3?0:Math.clamp(tag.getInt("Speed"),0,pipe().kind.lastStep(pipe().tier));
        pending=tag.contains("Side")?ConduitPorts.Parcel.load(pipe().kind,tag,lookup):null;
        origin=Direction.from3DDataValue(tag.getInt("Side"));
        pulled=tag.getBoolean("Pulled");
        dirty=true;
    }
}
