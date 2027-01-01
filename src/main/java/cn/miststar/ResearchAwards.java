package cn.miststar;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

// 发起人离线时也可能由同伴维持产线。只缓存尚未送达的成功记录，不保留玩家或机器引用。
final class ResearchAwards extends SavedData {
    private final Set<UUID> pending=new HashSet<>();

    private static ResearchAwards get(ServerLevel world) {
        return world.getServer().overworld().getDataStorage().computeIfAbsent(
                new Factory<>(ResearchAwards::new,ResearchAwards::read,null),"miststar_research_awards");
    }

    private static void grant(ServerPlayer player) {
        Wildlife.award(player,"brute_force");
        Wildlife.award(player,"do_not_touch");
    }

    static void capture(ServerLevel world,UUID id) {
        var player=world.getServer().getPlayerList().getPlayer(id);
        if (player==null && world.getPlayerByUUID(id) instanceof ServerPlayer local) player=local;
        if (player!=null && !player.hasDisconnected()) grant(player);
        else {
            var saved=get(world);
            if (saved.pending.add(id)) saved.setDirty();
        }
    }

    static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) get(player.serverLevel()).deliver(player);
    }

    void deliver(ServerPlayer player) {
        if (pending.remove(player.getUUID())) {
            grant(player);
            setDirty();
        }
    }

    private static ResearchAwards read(CompoundTag tag,HolderLookup.Provider provider) {
        var saved=new ResearchAwards();
        for (var id:tag.getList("Operators",Tag.TAG_INT_ARRAY)) saved.pending.add(NbtUtils.loadUUID(id));
        return saved;
    }

    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider provider) {
        var ids=new ListTag();
        for (var id:pending) ids.add(NbtUtils.createUUID(id));
        tag.put("Operators",ids);
        return tag;
    }
}
