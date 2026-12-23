package cn.miststar;

import com.google.gson.JsonParser;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;

/** Only installed with the admin feather. No region files are touched by a running level. */
final class StarReset {
    private static final String MARKER="miststar-reset.pending";
    private static final Map<ServerPlayer,Integer> prompts=new WeakHashMap<>();
    private static MinecraftServer pending;
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();

    static void register() {
        NeoForge.EVENT_BUS.addListener(StarReset::start);
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e)->{ prompts.clear(); pending=null; });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent e)->{
            if (pending!=null && e.getEntity().getServer()==pending && e.getDimension()==Transit.STAR) e.setCanceled(true);
        });
    }

    static boolean queued(MinecraftServer server) { return server!=null && pending==server; }

    private static int message(ServerPlayer player,String key) {
        player.sendSystemMessage(Component.translatable("reset.miststar."+key));
        return 0;
    }

    static int cancel(ServerPlayer player) {
        prompts.remove(player);
        return 1;
    }

    static int request(ServerPlayer p,boolean confirm) {
        var server=p.server;
        var star=server.getLevel(Transit.STAR);
        Integer deadline=prompts.remove(p);
        if (!p.isCreative() || !p.isHolding(s->s.getItem() instanceof AdminFeather)
                || !(server.isSingleplayerOwner(p.getGameProfile()) || p.hasPermissions(4))) return message(p,"denied");
        if (star==null || Transit.home(server.overworld()) || p.level()==star) return message(p,"outside");
        if (!star.players().isEmpty()) return message(p,"occupied");
        if (queued(server)) return message(p,"queued");
        if (!confirm) {
            prompts.put(p,server.getTickCount()+1200);
            return 1;
        }
        if (deadline==null || deadline<server.getTickCount()) return message(p,"expired");
        try {
            queue(server.getWorldPath(LevelResource.ROOT));
            pending=server;
            message(p,"queued");
            return 1;
        } catch (IOException e) {
            LOG.error("Failed to queue Mist Star reset",e);
            return message(p,"error");
        }
    }

    static void queue(Path root) throws IOException {
        Files.writeString(root.resolve(MARKER),UUID.randomUUID().toString(),StandardOpenOption.CREATE_NEW);
    }

    private static void start(ServerAboutToStartEvent event) {
        var server=event.getServer();
        var root=server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        if (Files.notExists(root.resolve(MARKER),LinkOption.NOFOLLOW_LINKS)) return;
        var stems=server.registryAccess().registryOrThrow(Registries.LEVEL_STEM);
        if (stems.getOrThrow(LevelStem.OVERWORLD).type().value().effectsLocation().equals(Transit.ID)
                || !stems.containsKey(Transit.ID)) {
            LOG.warn("Skipping reset without a separate Mist Star dimension");
            return;
        }
        try {
            LOG.info("Mist Star reset complete, backup at {}",apply(root));
        } catch (IOException | RuntimeException e) {
            // Refuse to open half-restored chunks. A failed preflight or a successful
            // rollback has no in-progress flag, so it can be retired without retrying.
            try {
                var marker=child(root,MARKER);
                String id=UUID.fromString(Files.readString(marker)).toString();
                var backup=child(child(root,"miststar-backups"),id);
                if (!Files.notExists(child(backup,"in-progress")))
                    throw new IOException("Interrupted transaction at "+backup);
                Files.move(marker,root.resolve("miststar-reset.failed-"+id),ATOMIC_MOVE);
                LOG.error("Mist Star reset skipped. Live data unchanged.",e);
            } catch (IOException | RuntimeException recovery) {
                e.addSuppressed(recovery);
                throw new IllegalStateException("Inspect Mist Star backup before opening the world",e);
            }
        }
    }

    private static Path child(Path parent,String name) throws IOException {
        var path=parent.resolve(name);
        if (Files.isSymbolicLink(path) || (Files.exists(path) && !path.toRealPath().startsWith(parent.toRealPath())))
            throw new IOException("Unsafe reset path "+path);
        return path;
    }

    // Runs before levels or player advancements are loaded, under the world's session lock.
    static Path apply(Path root) throws IOException {
        var marker=child(root,MARKER);
        if (Files.notExists(marker)) return null;
        String id=UUID.fromString(Files.readString(marker)).toString();
        var star=child(child(child(root,"dimensions"),"miststar"),"mist_star");
        var advancements=child(root,"advancements");
        var backups=child(root,"miststar-backups");
        Files.createDirectories(backups);
        var backup=child(backups,id);
        Files.createDirectory(backup);
        var old=Files.createDirectory(backup.resolve("advancements"));
        var next=Files.createDirectory(backup.resolve("staged"));
        var changed=new ArrayList<String>();
        if (Files.exists(advancements)) {
            try (var files=Files.newDirectoryStream(advancements,"*.json")) {
                for (var file:files) {
                    String name=file.getFileName().toString();
                    if (!name.matches("(?i)[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}\\.json")) continue;
                    child(advancements,name);
                    var json=JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                    if (!json.keySet().removeIf(key->key.startsWith("miststar:"))) continue;
                    Files.copy(file,old.resolve(name));
                    Files.writeString(next.resolve(name),json.toString(),StandardOpenOption.CREATE_NEW);
                    changed.add(name);
                }
            }
        }
        var moved=new ArrayList<String>();
        var savedStar=backup.resolve("mist_star");
        var active=Files.createFile(backup.resolve("in-progress"));
        try {
            if (Files.exists(star)) Files.move(star,savedStar,ATOMIC_MOVE);
            for (String file:changed) {
                Files.move(next.resolve(file),advancements.resolve(file),ATOMIC_MOVE,REPLACE_EXISTING);
                moved.add(file);
            }
            Files.move(marker,backup.resolve("completed"),ATOMIC_MOVE);
        } catch (IOException error) {
            for (String file:moved) {
                Files.copy(old.resolve(file),next.resolve(file),REPLACE_EXISTING);
                Files.move(next.resolve(file),advancements.resolve(file),ATOMIC_MOVE,REPLACE_EXISTING);
            }
            if (Files.exists(savedStar)) Files.move(savedStar,star,ATOMIC_MOVE);
            Files.move(active,backup.resolve("rolled-back"),ATOMIC_MOVE);
            throw error;
        }
        // The completed marker is the commit record. Keep a journal even if cleanup fails.
        try { Files.move(active,backup.resolve("committed"),ATOMIC_MOVE); }
        catch (IOException e) { LOG.warn("Reset committed, journal not renamed",e); }
        return backup;
    }
}
