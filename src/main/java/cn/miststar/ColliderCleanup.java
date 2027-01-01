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
    private record Ring(BlockPos root,Direction front) {}
    private static final Factory<ColliderCleanup> FACTORY=new Factory<>(ColliderCleanup::new,ColliderCleanup::read,null);
    private final Map<Long,Set<Ring>> pending=new HashMap<>();

    static ColliderCleanup get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY,"miststar_collider_cleanup");
    }

    void defer(long chunk,BlockPos root,Direction front) {
        if (pending.computeIfAbsent(chunk,k->new HashSet<>()).add(new Ring(root.immutable(),front))) setDirty();
    }

    // 重新装配前所有区块必已加载。即使先于加载回调成型，也不能再清这台机器。
    void cancel(BlockPos root,Direction front) {
        if (pending.isEmpty()) return;
        var ring=new Ring(root,front);
        for (var rings:pending.values()) if (rings.remove(ring)) setDirty();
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
        var rings=pending.remove(chunk.toLong());
        if (rings==null) return;
        setDirty();
        for (var ring:rings) ColliderShell.clear(level,ring.root,ring.front,chunk);
    }

    private static ColliderCleanup read(CompoundTag tag,HolderLookup.Provider provider) {
        var data=new ColliderCleanup();
        var list=tag.getList("Pending",Tag.TAG_COMPOUND);
        for (int i=0;i<list.size();i++) {
            var row=list.getCompound(i);
            data.defer(row.getLong("Chunk"),BlockPos.of(row.getLong("Root")),Direction.from2DDataValue(row.getInt("Front")));
        }
        data.setDirty(false);
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider provider) {
        var list=new ListTag();
        pending.forEach((chunk,rings)->{
            for (var ring:rings) {
                var row=new CompoundTag();
                row.putLong("Chunk",chunk);
                row.putLong("Root",ring.root.asLong());
                row.putInt("Front",ring.front.get2DDataValue());
                list.add(row);
            }
        });
        tag.put("Pending",list);
        return tag;
    }
}
