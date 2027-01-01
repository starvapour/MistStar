package cn.miststar;

import java.util.LinkedHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.capabilities.Capabilities;

// 缓存末次有电时供电路径穿过的区块。仅在失供复核时读区块状态，不申请或续期区块票
final class ResearchSupply {
    private BlockPos source;
    private ConduitRoutes observed;
    private long[] path=new long[0];

    void received(BlockPos pos) {
        if (!pos.equals(source)) {
            source=pos;
            observed=null;
            path=new long[0];
        }
    }

    void track(ServerLevel world) {
        if (source==null || observed!=null && observed.valid() || !VaporCloud.loaded(world,source)) return;
        if (!(world.getBlockEntity(source) instanceof ConduitEntity shell)) return;
        var wire=shell.lane(Conduits.Kind.ENERGY);
        if (wire==null) return;
        var routes=ConduitRoutes.routes(wire);
        var chunks=new LinkedHashMap<Long,BlockPos>();
        for (var end:routes.wires(wire)) {
            var target=end.position();
            if (!VaporCloud.loaded(world,target)) continue;
            var port=world.getCapability(Capabilities.EnergyStorage.BLOCK,target,end.side().getOpposite());
            if (port==null || !port.canExtract()) continue;
            chunks.put(ChunkPos.asLong(target),target);
            for (var step=end.step();step!=null;step=step.previous()) {
                var pos=step.node().getBlockPos();
                chunks.put(ChunkPos.asLong(pos),pos);
            }
        }
        if (routes.valid()) {
            observed=routes;
            if (!chunks.isEmpty()) path=chunks.values().stream().mapToLong(BlockPos::asLong).toArray();
        }
    }

    boolean suspended(ServerLevel world) {
        if (source==null) return false;
        if (!VaporCloud.loaded(world,source) || !world.shouldTickBlocksAt(source)) return true;
        if (!(world.getBlockEntity(source) instanceof ConduitEntity shell) || shell.lane(Conduits.Kind.ENERGY)==null)
            return false;
        for (long point:path) {
            var pos=BlockPos.of(point);
            if (!VaporCloud.loaded(world,pos) || !world.shouldTickBlocksAt(pos)) return true;
        }
        return false;
    }

    void save(CompoundTag tag) {
        if (source!=null) tag.putLong("PowerContact",source.asLong());
        if (path.length>0) tag.putLongArray("FeedRoute",path);
    }

    void load(CompoundTag tag) {
        source=tag.contains("PowerContact")?BlockPos.of(tag.getLong("PowerContact")):null;
        path=tag.getLongArray("FeedRoute");
        observed=null;
    }
}
