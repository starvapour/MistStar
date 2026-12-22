package cn.miststar;

import java.util.HashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

// 只记录实际剪过或采过的植株，不给每格叶片挂方块实体
final class PlantHarvest extends SavedData {
    static final long BARK_RECOVERY_MS=5*60_000L;
    private final HashMap<Long,Long> bark=new HashMap<>();
    private final HashMap<Long,Long> resin=new HashMap<>();
    private final java.util.HashSet<Long> dew=new java.util.HashSet<>();
    private long cycle=Long.MIN_VALUE;
    private static final Factory<PlantHarvest> FACTORY=new Factory<>(PlantHarvest::new,(tag,lookup)->load(tag),null);

    static PlantHarvest load(CompoundTag tag) {
        var data=new PlantHarvest();
        data.cycle=tag.getLong("Cycle");
        for (long pos:tag.getLongArray("Dew")) data.dew.add(pos);
        readPairs(data.resin,tag.getLongArray("Resin"));
        readPairs(data.bark,tag.getLongArray("Bark"));
        return data;
    }

    static PlantHarvest get(ServerLevel w) {
        return w.getDataStorage().computeIfAbsent(FACTORY,"miststar_plant_harvest");
    }

    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider lookup) {
        tag.putLong("Cycle",cycle);
        tag.putLongArray("Dew",dew.stream().mapToLong(Long::longValue).toArray());
        tag.putLongArray("Resin",pairs(resin));
        tag.putLongArray("Bark",pairs(bark));
        return tag;
    }

    private static void readPairs(HashMap<Long,Long> dates,long[] pairs) {
        for (int i=1;i<pairs.length;i+=2) dates.put(pairs[i-1],pairs[i]);
    }

    private static long[] pairs(HashMap<Long,Long> dates) {
        long[] pairs=new long[2*dates.size()];
        int i=0;
        for (var entry:dates.entrySet()) {
            pairs[i++]=entry.getKey();
            pairs[i++]=entry.getValue();
        }
        return pairs;
    }

    // 树皮按现实时间再生，区块卸载、关服和跳过夜晚不改变截止时刻
    void peel(BlockPos p,long now) {
        bark.put(p.asLong(),now+BARK_RECOVERY_MS);
        setDirty();
    }

    long barkDeadline(BlockPos p) {
        return bark.getOrDefault(p.asLong(),0L);
    }

    void clearBark(BlockPos p) {
        if (bark.remove(p.asLong())!=null) setDirty();
    }

    boolean picked(ServerLevel w,BlockPos p) {
        return cycle==Math.floorDiv(w.getDayTime()+3000,24000L) && dew.contains(p.asLong());
    }

    void pick(ServerLevel w,BlockPos p) {
        long current=Math.floorDiv(w.getDayTime()+3000,24000L);
        if (cycle!=current) {
            cycle=current;
            dew.clear();
        }
        dew.add(p.asLong());
        setDirty();
    }

    void recover(ServerLevel w,BlockPos p) {
        resin.put(p.asLong(),w.getGameTime()+1200);
        w.scheduleTick(p,Shore.block("resin_grass"),1200);
        setDirty();
    }

    long waitTicks(ServerLevel w,BlockPos p) {
        return Math.max(0,resin.getOrDefault(p.asLong(),0L)-w.getGameTime());
    }

    void clear(BlockPos p) {
        if (resin.remove(p.asLong())!=null) setDirty();
    }
}
