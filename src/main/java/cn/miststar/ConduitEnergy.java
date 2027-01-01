package cn.miststar;

import it.unimi.dsi.fastutil.longs.Long2ObjectArrayMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectArrayMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

import static cn.miststar.Conduits.Kind.ENERGY;
import static cn.miststar.ConduitRoutes.*;

// 电网只保留寻路树。每轮重新读取外设的供受电能力，模拟与实际交付之间不持有外部接口。
final class ConduitEnergy {
    static final int RECEIVE=1,SUPPLY=2;
    private final Device[] devices;
    private int count;
    private final Map<BlockPos,Device> index;
    private final Long2ObjectMap<Device> contacts;
    private Map<StorageCore,Integer> matrices;

    private Device device(BlockPos pos) {
        if (index!=null) return index.get(pos);
        for (int i=0;i<count;i++) if (devices[i].pos.equals(pos)) return devices[i];
        return null;
    }

    private static BlockPos owner(Level level,BlockEntity entity,Direction side,BlockPos pos) {
        if (entity==null && level.getBlockState(pos).is(Rocket.block("rocket_foundation"))) {
            var link=RocketPorts.port(level,pos,side.getOpposite());
            if (link!=null) return link.core().getBlockPos();
        }
        var port=ConduitPorts.factory(level,pos,side.getOpposite(),entity);
        return port==null?pos:port.core().getBlockPos();
    }

    private static IEnergyStorage power(ConduitEntity wire,Direction side,BlockPos pos) {
        if (!wire.open(ENERGY,side)) return null;
        var level=wire.getLevel();
        if (!VaporCloud.loaded(level,pos)) return null;
        return query(level,pos,side,level.getBlockEntity(pos));
    }

    private static IEnergyStorage query(Level level,BlockPos pos,Direction side,BlockEntity entity) {
        if (entity instanceof ConduitEntity) return null;
        var state=level.getBlockState(pos);
        return level.getCapability(Capabilities.EnergyStorage.BLOCK,pos,state,state.hasBlockEntity()?entity:null,side.getOpposite());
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
        BlockPos outlet,inlet;
        Device(BlockPos pos,BlockEntity entity) {
            this.pos=pos;
            this.entity=entity;
            cell=StorageTransfer.cell(entity);
        }
        boolean storage() { return cell!=null || supply!=null && load!=null; }

        IEnergyStorage port(boolean giving) {
            var end=giving?supply:load;
            var node=end.step().node();
            var contact=giving?outlet:inlet;
            var level=node.getLevel();
            if (!VaporCloud.loaded(level,contact)) return null;
            var current=level.getBlockEntity(contact);
            IEnergyStorage port;
            if (!pos.equals(owner(level,current,end.side(),contact))) return null;
            if (!pos.equals(contact) || current instanceof Factories.Anchor || entity instanceof StoragePort) {
                // 工厂端口和仓储核心在归属解析中会再次访问世界，交付前须复查实体和能力
                if (!VaporCloud.loaded(level,pos) || level.getBlockEntity(pos)!=entity
                        || entity instanceof StoragePort link && link.core()!=cell) return null;
                port=power(node,end.side(),contact);
            } else {
                // 普通端口的归属和实体校验间没有回调，每次模拟和实付仍独立向外设查询
                if (current!=entity || !node.open(ENERGY,end.side())) return null;
                port=query(level,contact,end.side(),current);
            }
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
        long now=root.getLevel().getGameTime();
        var ends=paths.wires(root);
        // 按首次发现顺序供电，小网用短数组，大网另建索引，能力别名只在本轮探测时存活
        int n=ends.size();
        boolean small=n<=8;
        devices=new Device[n];
        index=small?null:HashMap.newHashMap(n);
        contacts=small?new Long2ObjectArrayMap<>(n):new Long2ObjectOpenHashMap<>(n);
        Map<IEnergyStorage,Device> aliases=small?new Reference2ObjectArrayMap<>(n):new IdentityHashMap<>(n);
        for (int i=0;i<n;i++) {
            var end=ends.get(i);
            var wire=end.step().node();
            if (schedule) wire.powerTick=now;
            var contact=end.position();
            var port=power(wire,end.side(),contact);
            if (port==null) continue;
            // 能力提供者可能已替换端口，须在查询返回后重新取实体
            var level=wire.getLevel();
            if (!VaporCloud.loaded(level,contact)) continue;
            var current=level.getBlockEntity(contact);
            var pos=owner(level,current,end.side(),contact);
            var alias=aliases.get(port);
            if (alias!=null && !alias.pos.equals(pos)) {
                contacts.put(contact.asLong(),alias);
                continue;
            }
            var device=device(pos);
            if (device==null) {
                var entity=pos.equals(contact)?current:level.getBlockEntity(pos);
                device=new Device(pos,entity);
                devices[count++]=device;
                if (index!=null) index.put(pos,device);
            }
            aliases.put(port,device);
            contacts.put(contact.asLong(),device);
            int roles=roles(port,device.entity,end.side().getOpposite());
            if (device.cell instanceof StorageCore core) {
                if (matrices==null) matrices=new IdentityHashMap<>(2);
                matrices.merge(core,roles,(a,b)->a|b);
            }
            if ((roles&SUPPLY)!=0 && prefer(wire,device.supply)) {
                device.supply=end;
                device.outlet=contact;
            }
            if ((roles&RECEIVE)!=0 && prefer(wire,device.load)) {
                device.load=end;
                device.inlet=contact;
            }
        }
        if (!paths.valid()) {
            count=0;
            if (index!=null) index.clear();
            contacts.clear();
        }
    }

    private static boolean prefer(ConduitEntity wire,End old) {
        return old==null || wire.remaining()>old.step().node().remaining();
    }

    static void distribute(ConduitEntity root) {
        var network=new ConduitEnergy(root,true);
        if (network.count<2) return;
        boolean generator=false,load=false,charging=false,discharging=false,directed=false;
        for (int i=0;i<network.count;i++) {
            var device=network.devices[i];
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
        for (int i=0;i<count;i++) {
            var source=devices[i];
            if (source.supply==null || source.storage()!=fromStorage) continue;
            var wire=source.supply.step().node();
            if (wire.pending==null && wire.remaining()>0)
                send(wire,source.supply.side(),source.pos,true,source,wire.remaining(),false,charge?1:0,1);
        }
    }

    // 外部设备可直接推送或抽取。来源已丢失的储电余量只交付负载。
    static int external(ConduitEntity wire,Direction side,boolean outward,int amount,boolean simulate,boolean fromStorage) {
        var network=new ConduitEnergy(wire,false);
        var contact=wire.getBlockPos().relative(side);
        var level=wire.getLevel();
        var origin=VaporCloud.loaded(level,contact)?owner(level,level.getBlockEntity(contact),side,contact):contact;
        var self=network.contacts.get(contact.asLong());
        if (self==null) self=network.device(origin);
        if (self!=null) origin=self.pos;
        if (self!=null && self.cell!=null && wire.pending==null) {
            var port=power(wire,side,contact);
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
        var local=device(origin);
        int start=first==1?paths.chargeCursor:paths.cursor,total=0;
        Reference2IntOpenHashMap<BlockEntity> reserved=null;
        for (int pass=first;pass<first+passes;pass++) {
            for (int i=0;i<ends.size();i++) {
                if (!paths.valid() || total==amount || source!=null && wire.pending!=null) return total;
                int index=(start+i)%ends.size();
                var end=ends.get(index);
                var remote=contacts.get(BlockPos.offset(end.step().node().getBlockPos().asLong(),end.side()));
                if (remote==null || origin.equals(remote.pos) || remote.storage()!=(pass==1)) continue;
                if (local!=null && local.cell!=null && local.cell==remote.cell) continue;
                var contact=outward?remote.load:remote.supply;
                if (contact==null || contact.step().node()!=end.step().node() || contact.side()!=end.side()) continue;
                var sender=outward?local:remote;
                var receiver=outward?remote:local;
                boolean pair=local!=null && local.storage() && remote.storage();
                if (pair && !canCharge(sender,receiver)) continue;
                int limit=end.step().limit(amount-total,reserved);
                if (simulate && remote.cell instanceof StorageCore core) {
                    long available=outward?core.capacity()-core.stock.energy():core.stock.energy();
                    limit=(int)Math.min(limit,Math.max(0,available-(reserved==null?0:reserved.getInt(core))));
                }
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
                    // 只有还要询问后续支路时才需要记录模拟预留，按实体身份区分复合管的各个通道
                    if (total==amount) return total;
                    if (reserved==null) reserved=new Reference2IntOpenHashMap<>(end.step().depth());
                    if (remote.cell instanceof StorageCore core) reserved.addTo(core,n);
                    for (var step=end.step();step!=null;step=step.previous()) reserved.addTo(step.node(),n);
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
