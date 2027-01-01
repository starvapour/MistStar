package cn.miststar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

import static cn.miststar.Conduits.Kind;

// 驱动器只发送动力信号。货物不经过驱动器，也不在它的方块实体里另存一份。
final class LogisticsNetwork {
    private final Map<Grid,Boolean> attached=new WeakHashMap<>();

    void detach(DriverFilter filter) {
        for (var grid:attached.keySet()) grid.scans.remove(filter);
        attached.clear();
    }

    int pump(LogisticsDriver.Entity driver,Direction face,Kind kind,int limit) {
        if (limit<=0 || face==null || driver.isRemoved() || !(driver.getLevel() instanceof ServerLevel level)
                || !level.getServer().isSameThread() || !driver.accepts(face)) return 0;
        var pos=driver.getBlockPos().relative(face);
        if (!VaporCloud.loaded(level,pos) || !(level.getBlockEntity(pos) instanceof ConduitEntity shell)
                || !kind.cargo() || !shell.open(kind,face.getOpposite())) return 0;
        var pipe=shell.lane(kind);
        int sent=ConduitRoutes.drive(pipe,limit,driver.filter);
        var grid=pipe.logistics;
        if (grid!=null && grid.signal.valid()) {
            if (driver.isRemoved()) grid.scans.remove(driver.filter);
            else attached.put(grid,Boolean.TRUE);
        }
        return sent;
    }

    static int transfer(ConduitEntity pipe,int limit,DriverFilter filter) {
        if (pipe.needsRefresh()) pipe.refresh();
        var grid=pipe.logistics;
        long now=pipe.getLevel().getGameTime();
        if (grid!=null && grid.checked!=now) grid.signal.checkGaps();
        if (grid==null || !grid.signal.valid()) {
            grid=new Grid();
            var ends=grid.signal.survey(pipe,grid);
            if (!grid.signal.valid()) return 0;
            grid.nodes=ends.stream().map(e->new Tap(e.step().node(),e.side())).toList();
        }
        grid.checked=now;
        return grid.transfer(now,limit,filter);
    }

    private enum Role {INPUT,OUTPUT,FREE,CLOSED}

    // Mek 的化学品 API 仅在实际装有该模组且需要查询面板时加载。
    private static final class Mek {
        static Role role(BlockEntity unit,Direction face,Kind kind) {
            if (!(unit instanceof mekanism.common.tile.interfaces.ISideConfiguration machine)) return Role.FREE;
            var config=machine.getConfig();
            var type=switch (kind) {
                case ITEM -> mekanism.common.lib.transmitter.TransmissionType.ITEM;
                case GAS -> mekanism.common.lib.transmitter.TransmissionType.CHEMICAL;
                case LIQUID -> mekanism.common.lib.transmitter.TransmissionType.FLUID;
                case ENERGY, COMPUTE, BUNDLE -> throw new IllegalArgumentException();
            };
            if (config==null || !config.supports(type)) return Role.FREE;
            var slot=config.getSlotInfo(type,face);
            if (slot==null) return Role.CLOSED;
            if (slot.canInput()) return slot.canOutput()?Role.FREE:Role.INPUT;
            return slot.canOutput()?Role.OUTPUT:Role.CLOSED;
        }
    }

    private record Tap(ConduitEntity pipe,Direction side) {
        Port inspect() {
            var level=pipe.getLevel();
            var pos=pipe.getBlockPos().relative(side);
            if (pipe.isRemoved() || !VaporCloud.loaded(level,pipe.getBlockPos()) || !VaporCloud.loaded(level,pos)) return null;
            var unit=level.getBlockEntity(pos);
            var face=side.getOpposite();
            var part=ConduitPorts.factory(level,pos,face,unit);
            Role role;
            if (part!=null) {
                unit=part.core();
                int access=ConduitPorts.material(part);
                if (access==0 || unit instanceof MachineEntity machine
                        && !machine.ports.portOpen(machine,part.side(),access,false,part)) return null;
                role=access==1?Role.INPUT:Role.OUTPUT;
            } else if (unit instanceof Factories.Anchor) return null;
            else if (unit instanceof MachineEntity machine) {
                role=machine.ports.portOpen(machine,face,2,false)?Role.OUTPUT:
                        machine.ports.portOpen(machine,face,1,false)?Role.INPUT:Role.CLOSED;
            } else if (unit instanceof PipeAssembler.Entity assembler) {
                role=switch (MachinePortState.material(assembler.mode(face))) {
                    case 1 -> Role.INPUT;
                    case 2 -> Role.OUTPUT;
                    default -> Role.CLOSED;
                };
            } else if (unit instanceof GridPowerEntity power) {
                role=switch (MachinePortState.gridBase(power.mode(face))) {
                    case 1 -> Role.INPUT;
                    case 3 -> Role.OUTPUT;
                    default -> Role.CLOSED;
                };
            } else if (unit instanceof PhaseTank.Vessel vessel) {
                role=switch (vessel.mode(face)) {
                    case INPUT,PULL -> Role.INPUT;
                    case OUTPUT,PUSH -> Role.OUTPUT;
                    case BOTH -> Role.FREE;
                    default -> Role.CLOSED;
                };
            } else if (unit instanceof StoragePort port) {
                unit=port.core();
                if (unit==null || face!=port.outward()) return null;
                role=port.mode()==1?Role.INPUT:port.mode()==2?Role.OUTPUT:port.mode()==3?Role.FREE:Role.CLOSED;
            } else role=Conduits.MEK?Mek.role(unit,face,pipe.pipe().kind):Role.FREE;
            return role==Role.CLOSED?null:new Port(this,unit,role);
        }
    }

    private record Port(Tap tap,BlockEntity owner,Role role) {
        boolean open() {
            return tap.pipe.pending==null && !tap.pipe.isRemoved() && tap.pipe.remaining()>0
                    && equals(tap.inspect());
        }
        ConduitPorts.Terminal endpoint() { return ConduitPorts.terminal(tap.pipe,tap.side); }
    }

    private record Root(ConduitEntity pipe,boolean forward,int grade) {}
    private static final class Tree {
        final ConduitRoutes paths;
        final Map<Tap,ConduitRoutes.End> ends=new HashMap<>();
        Tree(Root root,ConduitRoutes signal) {
            paths=new ConduitRoutes(signal);
            for (var end:paths.find(root.pipe,root.forward,root.grade))
                ends.put(new Tap(end.step().node(),end.side()),end);
        }
    }

    // 同一张网共享拓扑和路树，各驱动器独立记住轮询进度与拒收退避
    static final class Grid {
        private final ConduitRoutes signal=new ConduitRoutes();
        private List<Tap> nodes=List.of();
        private List<Port> inputs,outputs,freeSources,freeTargets;
        private final LinkedHashMap<Root,Tree> trees=new LinkedHashMap<>(8,.75f,true);
        private final Map<DriverFilter,Scan> scans=new WeakHashMap<>();
        private long recheck=Long.MIN_VALUE;
        private long checked=Long.MIN_VALUE;

        void clear() {
            nodes=List.of();
            inputs=outputs=freeSources=freeTargets=List.of();
            scans.clear();
            trees.clear();
        }

        private void index(long now) {
            inputs=new ArrayList<>();
            outputs=new ArrayList<>();
            freeSources=new ArrayList<>();
            freeTargets=new ArrayList<>();
            for (var node:nodes) {
                var port=node.inspect();
                if (!signal.valid()) return;
                if (port==null) continue;
                var mode=node.pipe.mode(node.side);
                if (mode.input()) {
                    if (port.role==Role.OUTPUT) outputs.add(port);
                    if (port.role==Role.FREE) freeSources.add(port);
                }
                if (mode.output()) {
                    if (port.role==Role.INPUT) inputs.add(port);
                    if (port.role==Role.FREE) freeTargets.add(port);
                }
            }
            recheck=now+20;
        }

        private int transfer(long now,int limit,DriverFilter filter) {
            if (now>=recheck) index(now);
            if (!signal.valid()) return 0;
            var scan=scans.get(filter);
            if (scan==null || scan.revision!=filter.revision()) {
                scan=new Scan(filter.revision());
                scans.put(filter,scan);
            }
            return scan.transfer(now,limit,filter);
        }

        private final class Scan {
            private final long revision;
            private final Map<Tap,Integer> nextSlot=new HashMap<>();
            private final int[] firstSource=new int[3],firstTarget=new int[3];
            private int phase,source,slot,target,checks,builds;
            private long tick=Long.MIN_VALUE,worked=Long.MIN_VALUE,retry=Long.MIN_VALUE;

            Scan(long revision) { this.revision=revision; }

            private Tree tree(Root root) {
                var tree=trees.get(root);
                if (tree!=null && tree.paths.valid()) return tree;
                if (builds==0) return null;
                builds--;
                tree=new Tree(root,signal);
                if (!tree.paths.valid() || !signal.valid()) return null;
                if (trees.size()>=8) trees.pollFirstEntry();
                trees.put(root,tree);
                return tree;
            }

            private void nextSource() {
                source++;
                slot=target=0;
            }

            private int transfer(long now,int limit,DriverFilter filter) {
                if (now<retry) return 0;
                if (tick!=now) {
                    tick=now;
                    checks=96;
                    builds=4;
                }
                // 两端都有明确方向优先。其次从普通容器补充指定输入，最后才将剩余产物送入普通容器。
                while (checks>0 && signal.valid()) {
                    var sources=phase==1?freeSources:outputs;
                    var targets=phase==2?freeTargets:inputs;
                    if (source>=sources.size() || targets.isEmpty()) {
                        source=slot=target=0;
                        if (++phase<3) continue;
                        phase=0;
                        retry=now+(worked==now?1:5);
                        return 0;
                    }
                    int i=(firstSource[phase]+source)%sources.size();
                    var from=sources.get(i);
                    var outlet=from.open()?from.endpoint():null;
                    int slots=outlet==null?0:outlet.slots();
                    if (slot>=slots) {
                        checks--;
                        nextSource();
                        continue;
                    }
                    int pick=(int)(((long)nextSlot.getOrDefault(from.tap,0)+slot)%slots);
                    var offer=outlet.preview(pick,Math.min(limit,from.tap.pipe.remaining()));
                    if (offer==null || !offer.matches(from.tap.pipe.pipe().kind,null) || !filter.allows(offer.sample())) {
                        checks--;
                        slot++;
                        target=0;
                        continue;
                    }
                    while (target<targets.size() && checks>0 && signal.valid()) {
                        int j=(firstTarget[phase]+target)%targets.size();
                        var to=targets.get(j);
                        int n=attempt(from,to,pick,offer,filter);
                        if (n<0) {
                            retry=now+1;
                            return 0;
                        }
                        if (n==0) {
                            checks--;
                            target++;
                            continue;
                        }
                        firstSource[phase]=i+1;
                        firstTarget[phase]=j+1;
                        if (slots>1 && signal.valid()) nextSlot.put(from.tap,(pick+1)%slots);
                        phase=source=slot=target=0;
                        worked=now;
                        return n;
                    }
                    if (target>=targets.size()) {
                        target=0;
                        slot++;
                    }
                }
                return 0;
            }

            private int attempt(Port from,Port to,int pick,ConduitPorts.Parcel offer,DriverFilter filter) {
                if (from.owner==to.owner || !to.open()) return 0;
                var inlet=to.endpoint();
                if (inlet==null) return 0;
                int accepted=inlet.put(offer,true);
                if (accepted<=0 || !signal.valid()) return 0;
                // 普通容器补料时从指定目标反向查路。外部收端临时缩量，余货只能等待原目标恢复。
                // 两端都有标记时从端点较少的方向建树，多台机器共用一个目标时只需一棵树。
                boolean forward=phase==2 || phase==0 && outputs.size()<=inputs.size();
                var local=forward?from.tap:to.tap;
                var remote=forward?to.tap:from.tap;
                var tree=tree(new Root(local.pipe,forward,offer.grade()));
                if (tree==null) return -1;
                var end=tree.ends.get(remote);
                if (end==null) return 0;
                int n=end.step().limit(Math.min(accepted,offer.amount()));
                if (n>0 && n<offer.amount()) n=Math.min(n,inlet.put(offer.with(n),true));
                if (n<=0 || !from.open() || !to.open() || !signal.valid() || !tree.paths.valid()
                        || revision!=filter.revision()) return 0;
                var sent=tree.paths.deliver(local.pipe,local.side,end,forward,pick,offer.with(n),null,true,true);
                return sent==null?0:sent.amount();
            }
        }
    }
}
