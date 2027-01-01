package cn.miststar;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.level.ChunkEvent;

// 按维度记录装料磁罐与拆卸时未加载的区块，等自然加载后才撤去外壳或已湮灭的构件
final class ColliderCleanup extends SavedData {
    private static final String RUPTURE="trap_rupture";
    private record Machine(BlockPos root,Direction front,String kind) {}
    private static final Factory<ColliderCleanup> FACTORY=new Factory<>(ColliderCleanup::new,ColliderCleanup::read,null);
    private final Map<Long,Set<Machine>> pending=new HashMap<>();
    private final Map<BlockPos,Direction> charged=new HashMap<>();

    static ColliderCleanup get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY,"miststar_collider_cleanup");
    }

    void defer(long chunk,BlockPos root,Direction front,String kind) {
        if (pending.computeIfAbsent(chunk,k->new HashSet<>()).add(new Machine(root.immutable(),front,kind))) setDirty();
    }

    void deferRupture(BlockPos point,BlockPos root,Direction front) {
        defer(ChunkPos.asLong(point),root,front,RUPTURE);
    }

    boolean pendingRupture(BlockPos point,BlockPos root,Direction front) {
        var entries=pending.get(ChunkPos.asLong(point));
        return entries!=null && entries.contains(new Machine(root,front,RUPTURE));
    }

    boolean charged(BlockPos root,Direction front) { return charged.get(root)==front; }

    void track(BlockPos root,Direction front,boolean active) {
        if (active) {
            if (!pendingRupture(root,root,front) && charged.put(root.immutable(),front)!=front) setDirty();
        } else if (charged.remove(root,front)) setDirty();
    }

    // 主控不在时由第一件被破坏的构件结算事故，移除索引后才清理其余构件
    boolean ruptureDetached(ServerLevel level,BlockPos root,Direction front,BlockPos removed) {
        if (VaporCloud.loaded(level,root) || !charged.remove(root,front)) return false;
        setDirty();
        clearRuinedParts(level,null,new Machine(root,front,RUPTURE),removed);
        ResearchBurst.detonate(level,root,front);
        return true;
    }

    // 重新装配前所有区块必已加载，即使先于加载回调成型，也不能再清这台机器
    void cancel(BlockPos root,Direction front,String kind) {
        if (pending.isEmpty()) return;
        var machine=new Machine(root,front,kind);
        var ruined=kind.equals(Research.TRAP)?new Machine(root,front,RUPTURE):null;
        for (var entries:pending.values()) {
            if (entries.remove(machine)) setDirty();
            if (ruined!=null && entries.remove(ruined)) setDirty();
        }
        pending.values().removeIf(Set::isEmpty);
    }

    static void loaded(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getChunk() instanceof LevelChunk chunk)
                || event.isNewChunk()) return;
        var pos=chunk.getPos();
        var cleanup=get(level);
        if (!cleanup.pending.containsKey(pos.toLong())) return;
        var server=level.getServer();
        server.tell(new TickTask(server.getTickCount()+1,()->cleanup.flush(level,pos)));
    }

    void flush(ServerLevel level,ChunkPos chunk) {
        if (level.getChunkSource().getChunkNow(chunk.x,chunk.z)==null) return;
        var entries=pending.remove(chunk.toLong());
        if (entries==null) return;
        setDirty();
        for (var machine:entries) {
            if (machine.kind.equals(RUPTURE)) {
                clearRuinedParts(level,chunk,machine,null);
                continue;
            }
            boolean tank=machine.kind.equals(Research.TRAP);
            if (tank || machine.kind.equals(Research.COLLIDER))
                ColliderShell.clear(level,machine.root,machine.front,tank,chunk);
            else RocketShell.clear(level,machine.root,machine.front,machine.kind,chunk);
        }
    }

    private void clearRuinedParts(ServerLevel level,ChunkPos only,Machine machine,BlockPos removed) {
        for (var part:ResearchPlan.layout(true)) {
            var pos=ResearchPlan.pos(machine.root,machine.front,true,part);
            if (pos.equals(removed) || only!=null && ChunkPos.asLong(pos)!=only.toLong()) continue;
            if (!VaporCloud.loaded(level,pos)) {
                deferRupture(pos,machine.root,machine.front);
                continue;
            }
            if (part.core()) {
                if (level.getBlockEntity(pos) instanceof ResearchCore core && core.facing()==machine.front)
                    core.removeRupturedTrap();
                continue;
            }
            if (!(level.getBlockEntity(pos) instanceof ResearchNode node) || !node.tank() || !node.belongs(machine.root)
                    || !node.getBlockState().is(Research.get(part.id()))
                    || node.getBlockState().getValue(Research.FACING)!=machine.front) continue;
            node.rupture();
            level.setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
        }
    }

    private static ColliderCleanup read(CompoundTag tag,HolderLookup.Provider provider) {
        var data=new ColliderCleanup();
        var list=tag.getList("Pending",Tag.TAG_COMPOUND);
        for (int i=0;i<list.size();i++) {
            var row=list.getCompound(i);
            data.defer(row.getLong("Chunk"),BlockPos.of(row.getLong("Root")),Direction.from2DDataValue(row.getInt("Front")),
                    row.contains("Kind")?row.getString("Kind"):Research.COLLIDER);
        }
        for (var entry:tag.getList("ChargedTraps",Tag.TAG_COMPOUND)) {
            var row=(CompoundTag)entry;
            data.track(BlockPos.of(row.getLong("Root")),Direction.from2DDataValue(row.getInt("Front")),true);
        }
        data.setDirty(false);
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider provider) {
        var list=new ListTag();
        pending.forEach((chunk,entries)->{
            for (var machine:entries) {
                var row=new CompoundTag();
                row.putLong("Chunk",chunk);
                row.putLong("Root",machine.root.asLong());
                row.putInt("Front",machine.front.get2DDataValue());
                row.putString("Kind",machine.kind);
                list.add(row);
            }
        });
        tag.put("Pending",list);
        var traps=new ListTag();
        charged.forEach((root,front)->{
            var row=new CompoundTag();
            row.putLong("Root",root.asLong());
            row.putInt("Front",front.get2DDataValue());
            traps.add(row);
        });
        tag.put("ChargedTraps",traps);
        return tag;
    }
}
