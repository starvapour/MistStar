package cn.miststar;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

final class PlayerMail {
    record Contact(GameProfile profile, boolean unread, long lastTime) {}
    record Letter(long id, boolean mine, long time, String text, List<ItemStack> items, boolean showTime, int claimedMask) {}

    private record Directory(boolean clear, List<Contact> rows) implements CustomPacketPayload {
        static final Type<Directory> TYPE=MiststarPayloads.type("mail/players");
        @Override public Type<Directory> type() { return TYPE; }
        void encode(RegistryFriendlyByteBuf buf) {
            buf.writeBoolean(clear);
            buf.writeVarInt(rows.size());
            for (var row:rows) {
                ByteBufCodecs.GAME_PROFILE.encode(buf,row.profile);
                buf.writeBoolean(row.unread);
                buf.writeLong(row.lastTime);
            }
        }
        static Directory decode(RegistryFriendlyByteBuf buf) {
            boolean clear=buf.readBoolean();
            var contacts=new ArrayList<Contact>();
            for (int n=buf.readVarInt();n>0;n--)
                contacts.add(new Contact(ByteBufCodecs.GAME_PROFILE.decode(buf),buf.readBoolean(),buf.readLong()));
            return new Directory(clear,contacts);
        }
    }

    private record History(UUID other,List<Letter> page,boolean more,boolean update) implements CustomPacketPayload {
        static final Type<History> TYPE=MiststarPayloads.type("mail/history");
        @Override public Type<History> type() { return TYPE; }
        void encode(RegistryFriendlyByteBuf buf) {
            buf.writeUUID(other);
            buf.writeBoolean(more);
            buf.writeBoolean(update);
            buf.writeVarInt(page.size());
            for (var row:page) {
                buf.writeVarLong(row.id);
                buf.writeBoolean(row.mine);
                buf.writeLong(row.time);
                buf.writeUtf(row.text);
                buf.writeBoolean(row.showTime);
                buf.writeByte(row.claimedMask);
                for (var item:row.items) {
                    // 大型容器仅同步图标、数量和名称，实际寄送物一直由服务端保存
                    int start=buf.writerIndex();
                    ItemStack.OPTIONAL_STREAM_CODEC.encode(buf,item);
                    if (buf.writerIndex()-start>8192) {
                        buf.writerIndex(start);
                        var icon=new ItemStack(item.getItem(),item.getCount());
                        icon.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                                net.minecraft.network.chat.Component.literal(item.getHoverName().getString()));
                        ItemStack.OPTIONAL_STREAM_CODEC.encode(buf,icon);
                    }
                }
            }
        }
        static History decode(RegistryFriendlyByteBuf buf) {
            UUID other=buf.readUUID();
            boolean more=buf.readBoolean(),update=buf.readBoolean();
            var rows=new ArrayList<Letter>();
            for (int n=buf.readVarInt();n>0;n--) {
                long id=buf.readVarLong();
                boolean mine=buf.readBoolean();
                long time=buf.readLong();
                String text=buf.readUtf();
                boolean stamp=buf.readBoolean();
                int claimed=buf.readUnsignedByte();
                var items=new ArrayList<ItemStack>();
                for (int i=0;i<PlayerLetterMenu.COUNT;i++) items.add(ItemStack.OPTIONAL_STREAM_CODEC.decode(buf));
                rows.add(new Letter(id,mine,time,text,items,stamp,claimed));
            }
            return new History(other,rows,more,update);
        }
    }

    private enum Action { LIST, READ, COMPOSE, CLAIM }
    private record Request(Action action, UUID other, long id, int slot) implements CustomPacketPayload {
        static final Type<Request> TYPE=MiststarPayloads.type("mail/player_request");
        @Override public Type<Request> type() { return TYPE; }
        void encode(RegistryFriendlyByteBuf buf) {
            buf.writeEnum(action);
            buf.writeUUID(other);
            buf.writeVarLong(id);
            buf.writeVarInt(slot);
        }
        static Request decode(RegistryFriendlyByteBuf buf) {
            return new Request(buf.readEnum(Action.class),buf.readUUID(),buf.readVarLong(),buf.readVarInt());
        }
    }

    private record Send(int menu,String text) implements CustomPacketPayload {
        static final Type<Send> TYPE=MiststarPayloads.type("mail/send");
        @Override public Type<Send> type() { return TYPE; }
        void encode(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(menu);
            buf.writeUtf(text,PlayerLetterMenu.LIMIT);
        }
        static Send decode(RegistryFriendlyByteBuf buf) {
            return new Send(buf.readVarInt(),buf.readUtf(PlayerLetterMenu.LIMIT));
        }
    }

    private record Back(UUID other) implements CustomPacketPayload {
        static final Type<Back> TYPE=MiststarPayloads.type("mail/back");
        @Override public Type<Back> type() { return TYPE; }
    }

    static void registerPayloads(PayloadRegistrar registrar) {
        registrar.playToClient(Directory.TYPE,StreamCodec.ofMember(Directory::encode,Directory::decode),
                (msg,ctx)->receive(msg.rows,msg.clear));
        registrar.playToClient(History.TYPE,StreamCodec.ofMember(History::encode,History::decode),
                (msg,ctx)->{
                    if (msg.update) update(msg);
                    else receive(msg.other,msg.page,msg.more);
                });
        registrar.playToClient(Back.TYPE,StreamCodec.ofMember((b,buf)->buf.writeUUID(b.other),
                buf->new Back(buf.readUUID())),(msg,ctx)->PdaScreen.returnToPlayerMail(msg.other));
        registrar.playToServer(Request.TYPE,StreamCodec.ofMember(Request::encode,Request::decode),
                (msg,ctx)->handle((ServerPlayer)ctx.player(),msg));
        registrar.playToServer(Send.TYPE,StreamCodec.ofMember(Send::encode,Send::decode),(msg,ctx)->{
            var player=(ServerPlayer)ctx.player();
            if (player.containerMenu instanceof PlayerLetterMenu menu && menu.containerId==msg.menu
                    && menu.stillValid(player) && !player.isSpectator()) menu.send(player,msg.text);
        });
    }

    static void login(ServerPlayer player) {
        MailRoster.login(player);
        var store=MailStore.get(player.server);
        if (directory(player,store)) StarMail.alert(player);
    }

    private static Contact contact(ServerPlayer player,GameProfile other,MailStore store) {
        return new Contact(other,store.unread(player.getUUID(),other.getId()),store.lastTime(player.getUUID(),other.getId()));
    }

    private static boolean directory(ServerPlayer player, MailStore store) {
        var rows=new ArrayList<Contact>();
        for (var profile:MailRoster.players(player.server).values())
            if (!profile.getId().equals(player.getUUID())) rows.add(contact(player,profile,store));
        if (player.connection!=null) {
            // 分批发送皮肤资料，避免历史玩家较多时单包过大
            for (int i=0;i<Math.max(1,rows.size());i+=64)
                PacketDistributor.sendToPlayer(player,new Directory(i==0,rows.subList(i,Math.min(i+64,rows.size()))));
        }
        return rows.stream().anyMatch(Contact::unread);
    }

    private static void handle(ServerPlayer player,Request req) {
        var store=MailStore.get(player.server);
        if (req.action==Action.LIST) {
            directory(player,store);
            return;
        }
        var other=MailRoster.players(player.server).get(req.other);
        if (other==null || req.other.equals(player.getUUID())) return;
        switch (req.action) {
            case READ -> {
                var page=store.page(player.getUUID(),req.other,req.id);
                if (req.id==0) {
                    store.read(player.getUUID(),req.other);
                    PacketDistributor.sendToPlayer(player,new Directory(false,List.of(contact(player,other,store))));
                }
                boolean more=!page.isEmpty() && store.more(player.getUUID(),req.other,page.getFirst().id);
                PacketDistributor.sendToPlayer(player,new History(req.other,page,more,false));
            }
            case COMPOSE -> {
                if (!player.isSpectator() && player.containerMenu==player.inventoryMenu)
                    PlayerLetterMenu.open(player,req.other,other.getName());
            }
            case CLAIM -> {
                if (player.containerMenu==player.inventoryMenu) claim(player,req.other,req.id,req.slot);
            }
            default -> {}
        }
    }

    static boolean deliver(ServerPlayer player,UUID to,String text,List<ItemStack> items) {
        if (player.isSpectator() || player.getUUID().equals(to) || items.size()!=PlayerLetterMenu.COUNT
                || text.length()>PlayerLetterMenu.LIMIT || text.isBlank() && items.stream().allMatch(ItemStack::isEmpty))
            return false;
        var recipient=MailRoster.players(player.server).get(to);
        if (recipient==null) return false;
        var store=MailStore.get(player.server);
        long id=store.append(player.getUUID(),to,text,items,System.currentTimeMillis());
        push(player,recipient,store,id);
        var online=player.server.getPlayerList().getPlayer(to);
        if (online!=null) {
            push(online,player.getGameProfile(),store,id);
            StarMail.alert(online);
        }
        return true;
    }

    static boolean claim(ServerPlayer player,UUID sender,long id,int slot) {
        var store=MailStore.get(player.server);
        if (player.isSpectator() || !store.claim(player,sender,id,slot)) return false;
        var source=MailRoster.players(player.server).get(sender);
        if (source!=null) push(player,source,store,id);
        var online=player.server.getPlayerList().getPlayer(sender);
        if (online!=null) push(online,player.getGameProfile(),store,id);
        return true;
    }

    private static void push(ServerPlayer player,GameProfile other,MailStore store,long id) {
        if (player.connection==null) return;
        var row=store.letter(player.getUUID(),other.getId(),id);
        PacketDistributor.sendToPlayer(player,new Directory(false,List.of(contact(player,other,store))),
                new History(other.getId(),List.of(row),false,true));
    }

    static void back(ServerPlayer player,UUID to) {
        if (player.connection!=null) PacketDistributor.sendToPlayer(player,new Back(to));
    }

    private static final Map<UUID,Contact> people=new HashMap<>();
    private static List<Contact> sorted=List.of();
    private static final Map<UUID,TreeMap<Long,Letter>> conversations=new HashMap<>();
    private static final Map<UUID,List<Letter>> visible=new HashMap<>();
    private static final Set<UUID> older=new HashSet<>();
    private static final Set<Request> pending=new HashSet<>();

    static void resetClient() {
        people.clear();
        sorted=List.of();
        conversations.clear();
        visible.clear();
        older.clear();
        pending.clear();
    }

    static void receive(List<Contact> rows,boolean clear) {
        if (clear) people.clear();
        for (var row:rows) people.put(row.profile.getId(),row);
        sorted=people.values().stream().sorted(Comparator.comparingLong(Contact::lastTime).reversed()
                .thenComparing(c->c.profile.getName(),String.CASE_INSENSITIVE_ORDER)).toList();
    }

    private static void update(History msg) {
        // 尚未打开的会话等玩家选择时再拉取完整的最近一页
        var log=conversations.get(msg.other);
        if (log==null) return;
        var letter=msg.page.getFirst();
        if (log.isEmpty() || letter.id>=log.firstKey()) {
            log.put(letter.id,letter);
            visible.put(msg.other,List.copyOf(log.values()));
        }
    }

    static void receive(UUID other,List<Letter> page,boolean more) {
        pending.removeIf(req->req.other.equals(other));
        var log=conversations.computeIfAbsent(other,key->new TreeMap<>());
        if (log.isEmpty() || page.isEmpty() || page.getFirst().id<=log.firstKey()) {
            if (more) older.add(other);
            else older.remove(other);
        }
        for (var row:page) log.put(row.id,row);
        visible.put(other,List.copyOf(log.values()));
    }

    static List<Contact> contacts() { return sorted; }
    static boolean hasUnread() { return sorted.stream().anyMatch(Contact::unread); }
    static List<Letter> letters(UUID other) { return visible.getOrDefault(other,List.of()); }
    static boolean more(UUID other) { return older.contains(other); }
    static void refresh() { PacketDistributor.sendToServer(new Request(Action.LIST,net.minecraft.Util.NIL_UUID,0,0)); }
    static void read(UUID id,long before) {
        var req=new Request(Action.READ,id,before,0);
        if (pending.add(req)) PacketDistributor.sendToServer(req);
    }
    static void compose(UUID id) { PacketDistributor.sendToServer(new Request(Action.COMPOSE,id,0,0)); }
    static void claim(UUID id,long letterId,int slot) {
        PacketDistributor.sendToServer(new Request(Action.CLAIM,id,letterId,slot));
    }
    static void send(int containerId,String text) { PacketDistributor.sendToServer(new Send(containerId,text)); }
}
