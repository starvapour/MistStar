package cn.miststar;

import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

// 封存的实体只保留在本存档，跨维度共享。复制罐子不会复制可放出的生命。
final class StasisArchive extends SavedData {
    private final Map<UUID,CompoundTag> occupants=new HashMap<>();

    static StasisArchive get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                new Factory<>(StasisArchive::new,(tag,provider)->load(tag),null),"miststar_stasis");
    }

    static StasisArchive load(CompoundTag tag) {
        var result=new StasisArchive();
        for (var row:tag.getList("Occupants",Tag.TAG_COMPOUND)) {
            var mob=(CompoundTag)row;
            result.occupants.put(mob.getUUID("StasisToken"),mob);
        }
        return result;
    }

    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider provider) {
        var list=new ListTag();
        list.addAll(occupants.values());
        tag.put("Occupants",list);
        return tag;
    }

    void store(CompoundTag data) {
        occupants.put(data.getUUID("StasisToken"),data);
        setDirty();
    }

    CompoundTag find(UUID token) {return occupants.get(token);}

    void release(UUID token) {
        occupants.remove(token);
        setDirty();
    }
}
