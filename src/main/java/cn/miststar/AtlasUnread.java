package cn.miststar;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

final class AtlasUnread {
    private static final String TAG="miststar:atlas_unread";
    private static final Map<ServerPlayer,Set<String>> additions=new HashMap<>();

    // 目录依赖已注册的物品。只在首次处理玩家数据时遍历，多个入口共用一个词条键。
    private static final class Pages {
        static final Set<String> KEYS=pages();

        private static Set<String> pages() {
            var keys=new HashSet<String>();
            for (var root:AtlasTree.MAPS) collect(root,keys);
            keys.retainAll(Survey.KEYS);
            return Set.copyOf(keys);
        }

        private static void collect(AtlasTree.Node node,Set<String> keys) {
            for (var page:node.sheets) keys.add(page.key);
            for (var child:node.children) collect(child,keys);
        }
    }

    static boolean visible(String key) { return key!=null && Pages.KEYS.contains(key); }

    // 只记录新发现。旧存档没有此项时，已有图鉴保持已读。
    static void discovered(ServerPlayer player,String key) {
        if (!visible(key)) return;
        var saved=Survey.persisted(player);
        var entries=saved.getCompound(TAG);
        entries.putBoolean(key,true);
        saved.put(TAG,entries);
        if (player.connection!=null) additions.computeIfAbsent(player,p->new HashSet<>()).add(key);
    }

    static void admin(ServerPlayer player,boolean all,Set<String> previous) {
        var saved=Survey.persisted(player);
        if (!all) {
            saved.remove(TAG);
            return;
        }
        var entries=saved.getCompound(TAG);
        for (String key:Pages.KEYS) if (!previous.contains(key)) entries.putBoolean(key,true);
        if (!entries.isEmpty()) saved.put(TAG,entries);
    }

    static Set<String> snapshot(ServerPlayer player) {
        var saved=Survey.persisted(player);
        var entries=saved.getCompound(TAG);
        if (entries.isEmpty()) return Set.of();
        var known=Survey.known(player);
        for (String key:Set.copyOf(entries.getAllKeys()))
            if (!entries.getBoolean(key) || !visible(key) || !known.contains(key)) entries.remove(key);
        if (entries.isEmpty()) saved.remove(TAG);
        return Set.copyOf(entries.getAllKeys());
    }

    static boolean read(ServerPlayer player,String key) {
        if (!visible(key) || !Survey.known(player).contains(key)) return false;
        var saved=Survey.persisted(player);
        var entries=saved.getCompound(TAG);
        if (!entries.getBoolean(key)) return false;
        entries.remove(key);
        if (entries.isEmpty()) saved.remove(TAG);
        var batch=additions.get(player);
        if (batch!=null) batch.remove(key);
        send(player,Change.READ,List.of(key));
        return true;
    }

    static boolean readAll(ServerPlayer player) {
        var saved=Survey.persisted(player);
        boolean changed=!saved.getCompound(TAG).isEmpty();
        saved.remove(TAG);
        additions.remove(player);
        // 先前的单条已读可能刚好清掉最后一项，仍需确认本次全读请求。
        send(player,Change.REPLACE,List.of());
        return changed;
    }

    static void sync(ServerPlayer player) {
        additions.remove(player);
        send(player,Change.REPLACE,List.copyOf(snapshot(player)));
    }

    static void logout(ServerPlayer player) { additions.remove(player); }

    // 父子条目、背包及状态补发可能同刻解锁多项，只发一份新增列表。
    static void flush() {
        if (additions.isEmpty()) return;
        additions.forEach((player,keys)->{
            if (!keys.isEmpty()) send(player,Change.ADD,List.copyOf(keys));
        });
        additions.clear();
    }

    private static void send(ServerPlayer player,Change change,List<String> keys) {
        if (player.connection!=null && player.connection.player==player)
            PacketDistributor.sendToPlayer(player,new Update(change,keys));
    }

    private enum Change { REPLACE, ADD, READ }
    private record Update(Change change,List<String> keys) implements CustomPacketPayload {
        static final Type<Update> TYPE=MiststarPayloads.type("survey/unread");
        @Override public Type<Update> type() { return TYPE; }
    }
    private record Read(String key) implements CustomPacketPayload {
        static final Type<Read> TYPE=MiststarPayloads.type("survey/read");
        @Override public Type<Read> type() { return TYPE; }
    }
    private record ReadAll() implements CustomPacketPayload {
        static final Type<ReadAll> TYPE=MiststarPayloads.type("survey/read_all");
        @Override public Type<ReadAll> type() { return TYPE; }
    }

    static void registerPayloads(PayloadRegistrar registrar) {
        var key=ByteBufCodecs.stringUtf8(128);
        var keys=Survey.keyCodec(128).apply(ByteBufCodecs.list(4096));
        registrar.playToClient(Update.TYPE,StreamCodec.ofMember((u,b)->{
            b.writeEnum(u.change);
            keys.encode(b,u.keys);
        },b->new Update(b.readEnum(Change.class),keys.decode(b))),(u,ctx)->Client.accept(ctx.connection(),u));
        registrar.playToServer(Read.TYPE,key.map(Read::new,Read::key),
                (r,ctx)->read((ServerPlayer)ctx.player(),r.key));
        registrar.playToServer(ReadAll.TYPE,StreamCodec.unit(new ReadAll()),
                (r,ctx)->readAll((ServerPlayer)ctx.player()));
    }

    static boolean unread(String key) { return Client.entries.contains(key); }
    static boolean any() { return !Client.entries.isEmpty(); }
    static long revision() { return Client.revision; }

    static void read(String key) {
        if (unread(key) && !Client.clearing && Client.connected() && Client.pending.add(key))
            PacketDistributor.sendToServer(new Read(key));
    }

    static void readAll() {
        if (any() && !Client.clearing && Client.connected()) {
            Client.clearing=true;
            PacketDistributor.sendToServer(new ReadAll());
        }
    }

    @EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
    public static final class Client {
        private static final Set<String> entries=new HashSet<>(),pending=new HashSet<>();
        private static Connection session;
        private static long revision;
        private static boolean clearing;

        private static Connection connection() {
            var listener=net.minecraft.client.Minecraft.getInstance().getConnection();
            return listener==null?null:listener.getConnection();
        }

        private static boolean connected() {
            return session!=null && session==connection() && session.isConnected();
        }

        private static void reset() {
            entries.clear();
            pending.clear();
            clearing=false;
            session=null;
            revision++;
        }

        private static void accept(Connection source,Update update) {
            if (source!=connection() || !source.isConnected()) return;
            if (source!=session || update.change==Change.REPLACE) {
                reset();
                session=source;
            }
            if (update.change==Change.READ) {
                pending.removeAll(update.keys);
                if (entries.removeAll(update.keys)) revision++;
            } else {
                boolean changed=false;
                for (String key:update.keys) if (visible(key)) changed|=entries.add(key);
                if (changed) revision++;
            }
        }

        @SubscribeEvent
        public static void logout(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
            if (event.getConnection()==null || event.getConnection()==session) reset();
        }
    }
}
