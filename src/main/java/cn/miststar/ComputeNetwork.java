package cn.miststar;

import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import static cn.miststar.Conduits.Kind.COMPUTE;

// 用量由正在工作的产线发起，只保留仪表采样，空闲算力不能结转到下一刻
final class ComputeNetwork {
    private ComputeNetwork() {}

    private record Sample(long tick,int supplied) {}
    private static final WeakHashMap<BlockEntity,Sample> SAMPLES=new WeakHashMap<>();

    static int demand(BlockEntity machine) { return ComputeLoad.demand(machine); }
    static boolean requires(BlockEntity machine) { return demand(machine)>0; }

    static int received(BlockEntity machine) {
        if (!(machine.getLevel() instanceof ServerLevel level)) return 0;
        var sample=SAMPLES.get(machine);
        return sample!=null && sample.tick>=level.getGameTime()-1?sample.supplied:0;
    }

    private static BlockEntity loaded(Level level,BlockPos pos) {
        var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        return chunk==null?null:chunk.getBlockEntity(pos);
    }

    static boolean connects(Level level,BlockPos pos,Direction face) {
        var machine=loaded(level,pos);
        if (machine instanceof Factories.Anchor anchor) {
            var port=FactoryPorts.port(anchor,face);
            // 本次查询接口时刚核验过整座结构，直接使用这次绑定的装配图和档位
            return port!=null && MachinePorts.compute(port.core(),port.side())
                    && ComputeLoad.demand(port.binding().plan().id(),port.binding().head().tier)>0;
        }
        if (machine instanceof ComputeServer.Entity) return ComputeServer.output(machine,face);
        if (!MachinePorts.compute(machine,face) || !requires(machine)) return false;
        var front=machine.getBlockState().getValue(Machines.FACING);
        for (int i=0;i<5;i++) {
            if (MachinePorts.side(front,i)!=face) continue;
            var port=FactoryPorts.neighbor(machine,front,i);
            return port!=null && port.face()==face && port.pos().equals(pos.relative(face));
        }
        return false;
    }

    static int draw(BlockEntity machine,int requested) {
        if (requested<=0 || machine.isRemoved() || !(machine.getLevel() instanceof ServerLevel level)
                || !level.getServer().isSameThread() || !requires(machine)) return 0;
        long now=level.getGameTime();
        var prior=SAMPLES.get(machine);
        if (prior!=null && prior.tick==now) return 0;
        var front=machine.getBlockState().getValue(Machines.FACING);
        int supplied=0;
        for (int i=0;i<5 && supplied<requested;i++) {
            if (!MachinePorts.compute(machine,MachinePorts.side(front,i))) continue;
            var port=FactoryPorts.neighbor(machine,front,i);
            if (port==null) continue;
            var source=loaded(level,port.pos());
            var side=port.face().getOpposite();
            if (source instanceof ConduitEntity pipe) {
                var lane=pipe.lane(COMPUTE);
                if (lane!=null && lane.open(COMPUTE,side))
                    supplied+=pull(level,lane,side,machine.getBlockPos(),requested-supplied);
            } else if (source instanceof ComputeServer.Entity server && ComputeServer.output(server,side)
                    && server.redstoneAllowed()) {
                supplied+=ComputeServer.serve(server,machine.getBlockPos(),requested-supplied);
            }
        }
        SAMPLES.put(machine,new Sample(now,supplied));
        return supplied;
    }

    // 复用管路的最短路径树、区块失效监听和各段独立限额，多条线接到同一机组时由机组统一扣费
    private static int pull(ServerLevel level,ConduitEntity root,Direction side,BlockPos core,int requested) {
        var routes=ConduitRoutes.routes(root);
        var ends=routes.wires(root);
        int supplied=0;
        for (int i=0;i<ends.size() && supplied<requested && routes.valid();i++) {
            var end=ends.get((routes.cursor+i)%ends.size());
            if (!(loaded(level,end.position()) instanceof ComputeServer.Entity server)
                    || !ComputeServer.output(server,end.side().getOpposite()) || !server.redstoneAllowed()) continue;
            int limit=requested-supplied;
            for (var step=end.step();step!=null && limit>0;step=step.previous()) {
                var lane=step.node();
                if (lane.isRemoved() || !level.hasChunkAt(lane.getBlockPos())) {
                    limit=0;
                    break;
                }
                int share=lane.bandwidth().allow(level.getGameTime(),core,limit,lane.rate());
                limit=Math.min(share,lane.remaining());
            }
            if (limit==0) continue;
            int moved=ComputeServer.serve(server,core,limit);
            if (moved<=0) continue;
            for (var step=end.step();step!=null;step=step.previous()) {
                step.node().debit(moved);
                step.node().bandwidth().debit(core,moved);
            }
            routes.display(root,side,end,false,COMPUTE,moved);
            supplied+=moved;
        }
        if (!ends.isEmpty()) routes.cursor=(routes.cursor+1)%ends.size();
        return supplied;
    }
}
