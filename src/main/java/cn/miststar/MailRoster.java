package cn.miststar;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.util.FakePlayer;

final class MailRoster extends SavedData {
    private static final Factory<MailRoster> FACTORY=new Factory<>(MailRoster::new,MailRoster::load,null);
    private final Map<UUID,GameProfile> profiles=new LinkedHashMap<>();
    private boolean indexed;

    static void login(ServerPlayer player) {
        if (player instanceof FakePlayer) return;
        var roster=data(player.server);
        roster.record(player.getGameProfile());
    }

    static Map<UUID,GameProfile> players(MinecraftServer server) {
        return Collections.unmodifiableMap(data(server).profiles);
    }

    private static MailRoster data(MinecraftServer server) {
        var roster=server.overworld().getDataStorage().computeIfAbsent(FACTORY,"miststar_mail_roster");
        if (!roster.indexed) {
            roster.indexed=true;
            roster.indexWorld(server);
            for (var player:server.getPlayerList().getPlayers())
                if (!(player instanceof FakePlayer)) roster.record(player.getGameProfile());
        }
        return roster;
    }

    private void indexWorld(MinecraftServer server) {
        // 旧存档按本世界实际玩家文件收录，服务器共用的档案缓存只按 UUID 补名字
        var cache=server.getProfileCache();
        var dir=server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
        if (!Files.isDirectory(dir)) return;
        try (var files=Files.newDirectoryStream(dir,"*.dat")) {
            for (var file:files) {
                var name=file.getFileName().toString();
                if (name.length()!=40 || !Files.isRegularFile(file)) continue;
                UUID id;
                try {
                    id=UUID.fromString(name.substring(0,36));
                } catch (IllegalArgumentException ignored) {
                    continue;
                }
                if (profiles.containsKey(id)) continue;
                var profile=cache==null?null:cache.get(id).orElse(null);
                // 档案名失效时仍能按 UUID 投递，下次登录再补全名字与皮肤
                if (profile!=null) record(profile);
                else profiles.put(id,new GameProfile(id,id.toString().substring(0,13)));
            }
        } catch (IOException e) {
            LogUtils.getLogger().warn("Cannot index player data for the mail roster",e);
        }
    }

    private void record(GameProfile profile) {
        var id=profile.getId();
        var entry=new GameProfile(id,profile.getName());
        var textures=profile.getProperties().get("textures");
        if (textures.isEmpty() && profiles.containsKey(id)) textures=profiles.get(id).getProperties().get("textures");
        textures.stream().findFirst().ifPresent(texture->entry.getProperties().put("textures",texture));
        profiles.put(id,entry);
        setDirty();
    }

    private static MailRoster load(CompoundTag tag,HolderLookup.Provider lookup) {
        var roster=new MailRoster();
        for (var row:tag.getList("Players",Tag.TAG_COMPOUND)) {
            var item=(CompoundTag)row;
            var profile=new GameProfile(item.getUUID("Id"),item.getString("Name"));
            if (item.contains("Texture")) profile.getProperties().put("textures",new Property("textures",
                    item.getString("Texture"),item.contains("Signature")?item.getString("Signature"):null));
            roster.profiles.put(profile.getId(),profile);
        }
        return roster;
    }

    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider lookup) {
        var rows=new ListTag();
        for (var profile:profiles.values()) {
            var item=new CompoundTag();
            item.putUUID("Id",profile.getId());
            item.putString("Name",profile.getName());
            profile.getProperties().get("textures").stream().findFirst().ifPresent(texture->{
                item.putString("Texture",texture.value());
                if (texture.signature()!=null) item.putString("Signature",texture.signature());
            });
            rows.add(item);
        }
        tag.put("Players",rows);
        return tag;
    }
}
