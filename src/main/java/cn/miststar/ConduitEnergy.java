package cn.miststar;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

import static cn.miststar.Conduits.Kind.ENERGY;
import static cn.miststar.ConduitRoutes.*;

// 电网只保留寻路树。每轮重新读取外设的供受电能力，模拟与实际交付之间不持有外部接口。
final class ConduitEnergy {
    static final int RECEIVE=1,SUPPLY=2;
    private final Map<BlockPos,Device> devices=new LinkedHashMap<>();
    private final Map<BlockPos,Device> contacts=new HashMap<>();
    private final Map<StorageCore,Integer> matrices=new IdentityHashMap<>();

    private static BlockPos owner(ConduitEntity wire,Direction side) {
        var pos=wire.getBlockPos().relative(side);
        var level=wire.getLevel();
        if (VaporCloud.loaded(level,pos)) {
            var entity=level.getBlockEntity(pos);
            if (entity instanceof Factories.Anchor anchor) {
                var port=FactoryPorts.port(anchor,side.getOpposite());
                if (port!=null) return port.core().getBlockPos();
            }
        }
        return pos;
    }

    private static IEnergyStorage power(ConduitEntity wire,Direction side) {
        if (!wire.open(ENERGY,side)) return null;
        var level=wire.getLevel();
        var pos=wire.getBlockPos().relative(side);
        if (!VaporCloud.loaded(level,pos) || level.getBlockEntity(pos) instanceof ConduitEntity) return null;
        return level.getCapability(Capabilities.EnergyStorage.BLOCK,pos,side.getOpposite());
    }

    static int roles(IEnergyStorage port,BlockEntity entity,Direction face) {
        int roles=(port.canReceive()?RECEIVE:0) | (port.canExtract()?SUPPLY:0);
        return Conduits.MEK?MekPowerPort.filter(entity,face,roles):roles;
    }

    // 单机和工厂各选一个供电口和受电口。储电阵列按端口独立寻路，按所属核心判断库存和流向。
    private static final class Device {
        final BlockPos pos;
        final BlockEntity entity;
        final BlockEntity cell;
        End supply,load;
        Device(BlockPos pos,ConduitEntity wire) {
            this.pos=pos;
            entity=wire.getLevel().getBlockEntity(pos);
            cell=StorageTransfer.cell(entity);
        }
        boolean storage() { return cell!=null || supply!=null && load!=null; }

        IEnergyStorage port(boolean giving) {
            var end=giving?supply:load;
            var node=end.step().node();
            if (!pos.equals(owner(node,end.side())) || !VaporCloud.loaded(node.getLevel(),pos)
                    || node.getLevel().getBlockEntity(pos)!=entity
                    || entity instanceof StoragePort link && link.core()!=cell) return null;
            var port=power(node,end.side());
            if (port==null || !(giving?port.canExtract():port.canReceive())) return null;
            return port;
        }
    }

    private boolean dual(Device device) {
        return device.cell instanceof StorageCore core?matrices.getOrDefault(core,0)==(RECEIVE|SUPPLY)
                :device.supply!=null && device.load!=null;
    }

    private boolean canCharge(Device sender,Device receiver) {
        // 两端都已双接到同一片电网，没有确定方向，互相隔离。
        return sender.supply!=null && receiver.load!=null && !(dual(sender) && dual(receiver))
                && StorageTransfer.cellAllowed(sender.cell,true) && StorageTransfer.cellAllowed(receiver.cell,false);
    }

    private ConduitEnergy(ConduitEntity root,boolean schedule) {
        var paths=routes(root);
        var aliases=new IdentityHashMap<IEnergyStorage,Device>();
        long now=root.getLevel().getGameTime();
        for (var end:paths.wires(root)) {
            var wire=end.step().node();
            if (schedule) wire.powerTick=now;
            var port=power(wire,end.side());
            if (port==null) continue;
            var pos=owner(wire,end.side());
            var alias=aliases.get(port);
            if (alias!=null && !alias.pos.equals(pos)) {
                contacts.put(end.position(),alias);
                continue;
            }
            var device=devices.computeIfAbsent(pos,key->new Device(key,wire));
            aliases.put(port,device);
            contacts.put(end.position(),device);
            int roles=roles(port,device.entity,end.side().getOpposite());
            if (device.cell instanceof StorageCore core) matrices.merge(core,roles,(a,b)->a|b);
            if ((roles&SUPPLY)!=0 && prefer(wire,device.supply)) device.supply=end;
            if ((roles&RECEIVE)!=0 && prefer(wire,device.load)) device.load=end;
        }
        if (!paths.valid()) {
            devices.clear();
            contacts.clear();
        }
    }

    private static boolean prefer(ConduitEntity wire,End old) {
        return old==null || wire.remaining()>old.step().node().remaining();
    }

    static void distribute(ConduitEntity root) {
        var network=new ConduitEnergy(root,true);
        if (network.devices.size()<2) return;
        boolean generator=false,load=false,charging=false,discharging=false,directed=false;
        for (var device:network.devices.values()) {
            if (device.storage()) {
                charging|=device.load!=null;
                discharging|=device.supply!=null;
                directed|=!network.dual(device);
            } else if (device.supply!=null) generator=true;
            else if (device.load!=null) load=true;
        }
        // 先供负载，再用发电余量充电，最后按储电箱橙出、蓝进的方向串送。
        if (generator && load) network.supply(false,false);
        if (discharging && load) network.supply(true,false);
        if (generator && charging) network.supply(false,true);
        if (directed && discharging && charging) network.supply(true,true);
    }

    private void supply(boolean fromStorage,boolean charge) {
        for (var source:devices.values()) {
            if (source.supply==null || source.storage()!=fromStorage) continue;
            var wire=source.supply.step().node();
            if (wire.pending==null && wire.remaining()>0)
                send(wire,source.supply.side(),source.pos,true,source,wire.remaining(),false,charge?1:0,1);
        }
    }

    // 外部设备可直接推送或抽取。来源已丢失的储电余量只交付负载。
    static int external(ConduitEntity wire,Direction side,boolean outward,int amount,boolean simulate,boolean fromStorage) {
        var network=new ConduitEnergy(wire,false);
        var origin=owner(wire,side);
        var self=network.contacts.getOrDefault(wire.getBlockPos().relative(side),network.devices.get(origin));
        if (self!=null) origin=self.pos;
        if (self!=null && self.cell!=null && wire.pending==null) {
            var port=power(wire,side);
            if (port==null || !(outward?port.canExtract():port.canReceive())) return 0;
        }
        boolean unknown=fromStorage && (self==null || self.cell==null);
        return network.send(wire,side,origin,outward,null,amount,simulate,0,unknown?1:2);
    }

    // 模拟时按线段预留流量。两条支路各有余量，也不能把共同的干线额度算两次。
    private int send(ConduitEntity wire,Direction side,BlockPos origin,boolean outward,Device source,int amount,
                     boolean simulate,int first,int passes) {
        var paths=routes(wire);
        var ends=paths.wires(wire);
        var local=devices.get(origin);
        int start=first==1?paths.chargeCursor:paths.cursor,total=0;
        var reserved=simulate?new IdentityHashMap<BlockEntity,Integer>():null;
        for (int pass=first;pass<first+passes;pass++) {
            for (int i=0;i<ends.size();i++) {
                if (!paths.valid() || total==amount || source!=null && wire.pending!=null) return total;
                int index=(start+i)%ends.size();
                var end=ends.get(index);
                var remote=contacts.get(end.position());
                if (remote==null || origin.equals(remote.pos) || remote.storage()!=(pass==1)) continue;
                if (local!=null && local.cell!=null && local.cell==remote.cell) continue;
                var contact=outward?remote.load:remote.supply;
                if (contact==null || contact.step().node()!=end.step().node() || contact.side()!=end.side()) continue;
                var sender=outward?local:remote;
                var receiver=outward?remote:local;
                boolean pair=local!=null && local.storage() && remote.storage();
                if (pair && !canCharge(sender,receiver)) continue;
                int limit=end.step().limit(amount-total);
                if (simulate && remote.cell instanceof StorageCore core) {
                    long available=outward?core.capacity()-core.stock.energy():core.stock.energy();
                    limit=(int)Math.min(limit,Math.max(0,available-reserved.getOrDefault(core,0)));
                }
                if (simulate) for (var step=end.step();step!=null && limit>0;step=step.previous())
                    limit=Math.min(limit,step.node().remaining()-reserved.getOrDefault(step.node(),0));
                if (limit<=0) continue;
                var from=outward?source:remote;
                var to=outward?remote:null;
                int n=transfer(paths,end,from,to,limit,simulate);
                if (n<=0) continue;
                // 以首个成功的支路轮换。即使第二条支路也分到少量余电，下刻仍由它先取。
                if (!simulate && total==0) {
                    int next=(index+1)%ends.size();
                    if (first==1) paths.chargeCursor=next;
                    else paths.cursor=next;
                }
                total+=n;
                if (simulate) {
                    if (remote.cell instanceof StorageCore core) reserved.merge(core,n,Integer::sum);
                    for (var step=end.step();step!=null;step=step.previous()) reserved.merge(step.node(),n,Integer::sum);
                } else {
                    end.step().debit(n);
                    int delivered=source!=null && wire.pending!=null?n-wire.pending.amount():n;
                    if (pair) {
                        StorageTransfer.cellMoved(sender.cell,true);
                        if (delivered>0) StorageTransfer.cellMoved(receiver.cell,false);
                    }
                    if (delivered>0) paths.display(wire,side,end,outward,ENERGY,delivered);
                }
            }
        }
        return total;
    }

    private static int transfer(ConduitRoutes paths,End end,Device from,Device to,int limit,boolean simulate) {
        if (from!=null) {
            if (from.supply.step().node().pending!=null) return 0;
            var supply=from.port(true);
            if (supply==null) return 0;
            limit=Math.clamp(supply.extractEnergy(limit,true),0,limit);
        }
        if (limit<=0 || !paths.valid()) return 0;
        if (to!=null) {
            var load=to.port(false);
            if (load==null) return 0;
            limit=Math.clamp(load.receiveEnergy(limit,true),0,limit);
        }
        if (limit<=0 || !paths.valid() || end.step().limit(limit)<limit) return 0;
        if (simulate) return limit;
        if (from!=null) {
            var supply=from.port(true);
            if (supply==null || !paths.valid()) return 0;
            limit=Math.clamp(supply.extractEnergy(limit,false),0,limit);
        }
        if (to==null || limit==0) return limit;
        var load=paths.valid()?to.port(false):null;
        int sent=load==null || !paths.valid()?0:Math.clamp(load.receiveEnergy(limit,false),0,limit);
        if (from==null) return sent;
        if (sent<limit) {
            // 真实取电后，外设可能临时拒收。余额随入口线段保存，重试仍遵守原来的储电隔离。
            var wire=from.supply.step().node();
            wire.pending=new ConduitPorts.Parcel(ENERGY,limit-sent);
            wire.origin=from.supply.side();
            wire.pulled=true;
            wire.fromStorage=from.storage();
            wire.setChanged();
        }
        return limit;
    }
}
