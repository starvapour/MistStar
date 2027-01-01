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
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.level.ChunkEvent;

// 解体时仅记未加载的区块。按维度持久化，等自然加载后才撤去仍属于原装配位置的外壳。
final class ColliderCleanup extends SavedData {
    private record Machine(BlockPos root,Direction front,String kind) {}
    private static final Factory<ColliderCleanup> FACTORY=new Factory<>(ColliderCleanup::new,ColliderCleanup::read,null);
    private final Map<Long,Set<Machine>> pending=new HashMap<>();

    static ColliderCleanup get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY,"miststar_collider_cleanup");
    }

    void defer(long chunk,BlockPos root,Direction front,String kind) {
        if (pending.computeIfAbsent(chunk,k->new HashSet<>()).add(new Machine(root.immutable(),front,kind))) setDirty();
    }

    // 重新装配前所有区块必已加载。即使先于加载回调成型，也不能再清这台机器。
    void cancel(BlockPos root,Direction front,String kind) {
        if (pending.isEmpty()) return;
        var machine=new Machine(root,front,kind);
        for (var entries:pending.values()) if (entries.remove(machine)) setDirty();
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
            boolean tank=machine.kind.equals(Research.TRAP);
            if (tank || machine.kind.equals(Research.COLLIDER))
                ColliderShell.clear(level,machine.root,machine.front,tank,chunk);
            else RocketShell.clear(level,machine.root,machine.front,machine.kind,chunk);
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
        return tag;
    }
}
