package cn.miststar;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

// 调查终端星际信箱：管理玩家邮件进度、发送时间戳、周边天体造访追踪与可重复领取附件
final class StarMail {
    private static final String TAG = "miststar:mail";
    private static final String KEY_INTRO_SENT = "introSent";
    private static final String KEY_INTRO_READ = "introRead";
    private static final String KEY_XINGLAN_ORDER = "xinglanOrder";
    private static final String KEY_XINGLAN_SHOWN = "xinglanShown";
    private static final String VICTORY = "xinglan_victory", DEFEAT = "xinglan_defeat";
    private static final String KEY_CELESTIAL_SENT = "celestialSent";
    private static final String KEY_CELESTIAL_READ = "celestialRead";
    private static final String KEY_FIGURINE_TIME = "figurineTime";
    private static final String KEY_TEN_TIME = "tenTime";
    private static final String KEY_HUNDRED_TIME = "hundredTime";
    private static final String KEY_ALBUM_TIME = "albumTime";
    private static final String KEY_CHANGMING_FIRST = "changmingFirstTime";
    private static final String KEY_CHANGMING_BOTH = "changmingBothTime";
    private static final String KEY_CHANGMING_SHOWN = "changmingShown";
    private static final String KEY_CHANGMING_ECHO = "changmingAfterBattle";
    private static final String KEY_CHANGMING_SLOT = "changmingEchoSlot";
    private static final String KEY_CHANGMING_FIGURE = "changmingFigure";
    private static final String KEY_CHANGMING_FIGURE_SLOT = "changmingFigureSlot";
    private static final String KEY_SEEN_NEURAL = "seenNeuralTree";
    private static final String KEY_SEEN_COLDFLAME = "seenColdflame";
    private static final String KEY_XIAOJI_ORDER = "xiaojiOrder";
    private static final String KEY_XIAOJI_TIMES = "xiaojiTimes";
    private static final String KEY_XIAOJI_SHOWN = "xiaojiShown";
    private static final String KEY_XIAOJI_CLOUD = "xiaojiCloud";
    private static final String KEY_XIAOJI_SPACE = "xiaojiSpace";
    private static final String KEY_XIAOJI_COCOON = "xiaojiCocoon";
    private static final String KEY_XIAOJI_RIVAL = "xiaojiRival";
    private static final String ROCKET = "rocket", ROCKET_OVERFLOW = "rocket_overflow";
    private static final String KEY_FENGYU_TIME = "fengyuTime";
    private static final String KEY_FENGYU_SHOWN = "fengyuLinesRead";
    private static final List<String> ARTIST_TIMES = List.of(
            KEY_FIGURINE_TIME, KEY_TEN_TIME, KEY_HUNDRED_TIME, KEY_ALBUM_TIME);
    private static final WeakHashMap<ServerPlayer, Integer> lastArtistNotice = new WeakHashMap<>();
    private static final WeakHashMap<ServerPlayer, Integer> lastXiaojiNotice = new WeakHashMap<>();
    private static final String KEY_ARTIST_SHOWN = "artistShown";
    private static final String KEY_VISITED = "visited";
    private static final String SENDER_MYSTERY = "mail.miststar.sender.mystery";
    private static final String SENDER_XINGLAN = "mail.miststar.sender.xinglan";
    private static final String SENDER_ARTIST = "mail.miststar.sender.artist";
    private static final String SENDER_DAOXUE = "mail.miststar.sender.daoxue";
    private static final String SENDER_ECHO = "mail.miststar.sender.echo";
    private static final String SENDER_CHANGMING = "mail.miststar.sender.changming";
    private static final String SENDER_SKYPLAYER = "mail.miststar.sender.skyplayer";
    private static final String SENDER_XIAOJI = "mail.miststar.sender.xiaoji";
    static final String SENDER_OMNISCIENT = "mail.miststar.sender.omniscient";
    private static final String SENDER_FENGYU = "mail.miststar.sender.fengyu";
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    enum Sender { XINGLAN, ARTIST, CHANGMING, XIAOJI, FENGYU }
    record Message(String key, String batch, String senderKey, boolean batchStart, boolean revealsName, boolean attachment) {}

    static final List<Message> INTRO_MESSAGES = List.of(
            new Message("mail.miststar.intro.1", "intro", SENDER_MYSTERY, true, false, false),
            new Message("mail.miststar.intro.2", "intro", SENDER_MYSTERY, false, false, false),
            new Message("mail.miststar.intro.3", "intro", SENDER_MYSTERY, false, false, false),
            new Message("mail.miststar.intro.4", "intro", SENDER_MYSTERY, false, false, false),
            new Message("mail.miststar.intro.settings", "intro", SENDER_MYSTERY, false, false, false),
            new Message("mail.miststar.intro.5", "intro", SENDER_MYSTERY, false, false, false),
            new Message("mail.miststar.intro.6", "intro", SENDER_MYSTERY, false, false, false),
            new Message("mail.miststar.intro.7", "intro", SENDER_XINGLAN, false, true, false)
    );

    static final List<Message> CELESTIAL_MESSAGES = List.of(
            new Message("mail.miststar.celestial.1", "celestial", SENDER_XINGLAN, true, false, false),
            new Message("mail.miststar.celestial.2", "celestial", SENDER_XINGLAN, false, false, false),
            new Message("mail.miststar.celestial.3", "celestial", SENDER_XINGLAN, false, false, false),
            new Message("mail.miststar.celestial.4", "celestial", SENDER_XINGLAN, false, false, true)
    );

    // 四种来信按实际投递顺序追加，战果可以早于首次取得终端
    record Xinglan(List<String> order, List<String> times, int shown) {
        static final Xinglan EMPTY = new Xinglan(List.of(), List.of(), 0);

        int end(String batch) {
            int cursor = 0;
            for (String id : order) {
                cursor += switch (id) {
                    case "intro" -> INTRO_MESSAGES.size();
                    case "celestial" -> CELESTIAL_MESSAGES.size();
                    default -> 1;
                };
                if (id.equals(batch)) return cursor;
            }
            return -1;
        }

        boolean read(String batch) {
            int last = end(batch);
            return last > 0 && shown >= last;
        }

        String timeFor(String batch) {
            int i = order.indexOf(batch);
            return i < 0 ? "" : times.get(i);
        }

        boolean hasUnread() { return !order.isEmpty() && shown < end(order.getLast()); }

        List<Message> messages() {
            var result = new ArrayList<Message>();
            boolean named = false;
            for (String id : order) {
                if (id.equals("intro")) {
                    result.addAll(INTRO_MESSAGES);
                    named = true;
                } else if (id.equals("celestial")) {
                    for (var m : CELESTIAL_MESSAGES) result.add(named ? m :
                            new Message(m.key, id, SENDER_MYSTERY, m.batchStart, false, m.attachment));
                } else {
                    result.add(new Message("mail.miststar." + id, id, named ? SENDER_XINGLAN : SENDER_MYSTERY,
                            true, false, false));
                }
            }
            return result;
        }

        Xinglan advance(int count) {
            return count == shown + 1 && hasUnread() ? new Xinglan(order, times, count) : this;
        }
    }

    static final List<Message> FIGURINE_MESSAGES = List.of(
            new Message("mail.miststar.figurine.1", "figurine", SENDER_ARTIST, true, false, false),
            new Message("mail.miststar.figurine.2", "figurine", SENDER_ARTIST, false, false, false),
            new Message("mail.miststar.figurine.3", "figurine", SENDER_ARTIST, false, false, false),
            new Message("mail.miststar.figurine.4", "figurine", SENDER_ARTIST, false, false, false)
    );
    private static final List<Message> TEN_MESSAGES = List.of(
            new Message("mail.miststar.ten.1", "ten", SENDER_DAOXUE, true, true, false),
            new Message("mail.miststar.ten.2", "ten", SENDER_DAOXUE, false, false, false)
    );
    private static final List<Message> HUNDRED_MESSAGES = List.of(
            new Message("mail.miststar.hundred.1", "hundred", SENDER_DAOXUE, true, false, false),
            new Message("mail.miststar.hundred.2", "hundred", SENDER_DAOXUE, false, false, false)
    );
    private static final List<Message> ALBUM_MESSAGES = List.of(
            new Message("mail.miststar.album.1", "album", SENDER_DAOXUE, true, false, false),
            new Message("mail.miststar.album.2", "album", SENDER_DAOXUE, false, false, false),
            new Message("mail.miststar.album.3", "album", SENDER_DAOXUE, false, false, false)
    );
    private static final List<Message> ARTIST_MESSAGES = java.util.stream.Stream.of(
            FIGURINE_MESSAGES, TEN_MESSAGES, HUNDRED_MESSAGES, ALBUM_MESSAGES).flatMap(List::stream).toList();

    static final int CHANGMING_REVEAL_INDEX = 3;
    private static final List<Message> CHANGMING_FIRST_MESSAGES = List.of(
            new Message("mail.miststar.changming.1", "changming_first", SENDER_ECHO, true, false, false),
            new Message("mail.miststar.changming.2", "changming_first", SENDER_ECHO, false, false, false),
            new Message("mail.miststar.changming.3", "changming_first", SENDER_ECHO, false, false, false),
            new Message("mail.miststar.changming.4", "changming_first", SENDER_CHANGMING, false, true, false),
            new Message("mail.miststar.changming.5", "changming_first", SENDER_CHANGMING, false, false, false)
    );
    private static final List<Message> CHANGMING_BOTH_MESSAGES = List.of(
            new Message("mail.miststar.changming_both.1", "changming_both", SENDER_CHANGMING, true, false, false),
            new Message("mail.miststar.changming_both.2", "changming_both", SENDER_CHANGMING, false, false, false)
    );
    private static final List<Message> CHANGMING_MESSAGES = java.util.stream.Stream.of(
            CHANGMING_FIRST_MESSAGES, CHANGMING_BOTH_MESSAGES).flatMap(List::stream).toList();

    // 首次扫描神经树或长明火触发初遇来信，读至第 4 条揭面长明；两项全扫齐再补发第二批彩蛋
    private static final Message AFTER_BATTLE = new Message("mail.miststar.changming.after", "changming_after",
            SENDER_CHANGMING, true, true, false);
    private static final Message LITTLE_SELF = new Message("mail.miststar.changming.figure", "changming_figure",
            SENDER_CHANGMING, true, true, false);
    record Changming(String firstTime, String bothTime, int shown, String afterTime, int slot, String figureTime, int figureSlot) {
        static final Changming EMPTY = new Changming("", "", 0, "", 0, "", 0);
        boolean active() { return !firstTime.isEmpty() || !afterTime.isEmpty() || !figureTime.isEmpty(); }

        List<Message> messages() {
            List<Message> initial=firstTime.isEmpty()?List.of():bothTime.isEmpty()?CHANGMING_FIRST_MESSAGES:CHANGMING_MESSAGES;
            if (afterTime.isEmpty() && figureTime.isEmpty()) return initial;
            var list=new ArrayList<>(initial);
            if (!figureTime.isEmpty() && figureSlot<slot) list.add(figureSlot,LITTLE_SELF);
            if (!afterTime.isEmpty()) list.add(slot,AFTER_BATTLE);
            if (!figureTime.isEmpty() && figureSlot>=slot) list.add(figureSlot,LITTLE_SELF);
            return List.copyOf(list);
        }

        int count() {
            return (firstTime.isEmpty()?0:bothTime.isEmpty()?CHANGMING_FIRST_MESSAGES.size():CHANGMING_MESSAGES.size())
                    +(afterTime.isEmpty()?0:1)+(figureTime.isEmpty()?0:1);
        }

        boolean hasUnread() { return shown < count(); }

        boolean readName() {
            return !firstTime.isEmpty() && shown > CHANGMING_REVEAL_INDEX
                    +(!afterTime.isEmpty() && slot<2?1:0)+(!figureTime.isEmpty() && figureSlot<2?1:0);
        }
        boolean identified() { return !afterTime.isEmpty() && shown>slot || !figureTime.isEmpty() && shown>figureSlot || readName(); }
        String senderNameKey() { return identified() ? SENDER_CHANGMING : SENDER_ECHO; }

        Changming advance(int count) {
            return count == shown + 1 && count <= count() ? withShown(count) : this;
        }

        Changming withShown(int count) { return new Changming(firstTime, bothTime, count, afterTime, slot, figureTime, figureSlot); }
    }

    static final int XIAOJI_REVEAL_INDEX = 3;
    private static final java.util.Map<String, List<Message>> XIAOJI_BATCHES = java.util.Map.ofEntries(
            java.util.Map.entry("cloud_first", xiaojiFirst("cloud_first")),
            java.util.Map.entry("cloud_after_space", xiaojiFollow("cloud_after_space", 3)),
            java.util.Map.entry("cloud_after_cocoon", xiaojiFollow("cloud_after_cocoon", 3)),
            java.util.Map.entry("space_first", xiaojiFirst("space_first")),
            java.util.Map.entry("space_after_cloud", xiaojiFollow("space_after_cloud", 3)),
            java.util.Map.entry("space_after_cocoon", xiaojiFollow("space_after_cocoon", 2)),
            java.util.Map.entry("cocoon_first", xiaojiFirst("cocoon_first")),
            java.util.Map.entry("cocoon_after_space", xiaojiFollow("cocoon_after_space", 3)),
            java.util.Map.entry("cocoon_after_cloud", xiaojiFollow("cocoon_after_cloud", 3)),
            java.util.Map.entry("rival", xiaojiFollow("rival", 2)),
            java.util.Map.entry(ROCKET, rocketLetter(ROCKET, 3)),
            java.util.Map.entry(ROCKET_OVERFLOW, rocketLetter(ROCKET_OVERFLOW, 4))
    );

    private static List<Message> xiaojiFirst(String batch) {
        String prefix = "mail.miststar.xiaoji." + batch + ".";
        String tag = "xiaoji_" + batch;
        return List.of(
                new Message(prefix + "1", tag, SENDER_SKYPLAYER, true, false, false),
                new Message(prefix + "2", tag, SENDER_SKYPLAYER, false, false, false),
                new Message(prefix + "3", tag, SENDER_SKYPLAYER, false, false, false),
                new Message(prefix + "4", tag, SENDER_XIAOJI, false, true, false),
                new Message(prefix + "5", tag, SENDER_XIAOJI, false, false, false)
        );
    }

    private static List<Message> xiaojiFollow(String batch, int count) {
        String prefix = "mail.miststar.xiaoji." + batch + ".";
        String tag = "xiaoji_" + batch;
        var list = new ArrayList<Message>(count);
        for (int i = 1; i <= count; i++) {
            list.add(new Message(prefix + i, tag, SENDER_XIAOJI, i == 1, false, false));
        }
        return List.copyOf(list);
    }

    private static List<Message> rocketLetter(String batch, int lastLine) {
        String tag = "xiaoji_" + batch;
        return List.of(
                new Message("mail.miststar.xiaoji.rocket.1", tag, SENDER_XIAOJI, true, false, false),
                new Message("mail.miststar.xiaoji.rocket.2", tag, SENDER_XIAOJI, false, false, false),
                new Message("mail.miststar.xiaoji.rocket." + lastLine, tag, SENDER_XIAOJI, false, false, false)
        );
    }

    // 霄霁按玩家真实踏足顺序（云穹、星外天体、往世星茧）即时追加对应分支，首次抵达任意一处即在第四句揭面
    record Xiaoji(List<String> order, List<String> times, int shown) {
        static final Xiaoji EMPTY = new Xiaoji(List.of(), List.of(), 0);

        boolean active() { return !order.isEmpty(); }

        List<Message> messages() {
            if (order.isEmpty()) return List.of();
            var list = new ArrayList<Message>();
            for (String b : order) list.addAll(XIAOJI_BATCHES.getOrDefault(b, List.of()));
            return list;
        }

        String timeFor(String batch) {
            if (!batch.startsWith("xiaoji_")) return "";
            int idx = order.indexOf(batch.substring(7));
            return idx >= 0 && idx < times.size() ? times.get(idx) : "";
        }

        boolean hasUnread() { return shown < messages().size(); }

        boolean identified() { return active() && shown > XIAOJI_REVEAL_INDEX; }
        String senderNameKey() { return identified() ? SENDER_XIAOJI : SENDER_SKYPLAYER; }

        Xiaoji advance(int count) {
            return count == shown + 1 && count <= messages().size() ? withShown(count) : this;
        }

        Xiaoji withShown(int count) { return new Xiaoji(order, times, count); }
    }

    // 书中来信只投递一批，风羽自报姓名时才切换署名和头像
    private static final List<Message> FENGYU_MESSAGES = List.of(
            new Message("mail.miststar.fengyu.1", "fengyu", SENDER_OMNISCIENT, true, false, false),
            new Message("mail.miststar.fengyu.2", "fengyu", SENDER_OMNISCIENT, false, false, false),
            new Message("mail.miststar.fengyu.3", "fengyu", SENDER_OMNISCIENT, false, false, false),
            new Message("mail.miststar.fengyu.4", "fengyu", SENDER_FENGYU, false, true, false),
            new Message("mail.miststar.fengyu.5", "fengyu", SENDER_FENGYU, false, false, false),
            new Message("mail.miststar.fengyu.6", "fengyu", SENDER_FENGYU, false, false, false)
    );
    record Fengyu(String time, int shown) {
        static final Fengyu EMPTY = new Fengyu("", 0);

        Fengyu {
            shown = time.isEmpty() ? 0 : Math.clamp(shown, 0, FENGYU_MESSAGES.size());
        }

        static Fengyu load(CompoundTag tag) {
            // 旧信的开场和致谢各拆为两段，按原来读到的内容恢复进度
            int count = tag.contains(KEY_FENGYU_SHOWN) ? tag.getInt(KEY_FENGYU_SHOWN) : switch (tag.getInt("fengyuShown")) {
                case 1 -> 2;
                case 2 -> 3;
                case 3 -> 4;
                case 4 -> 6;
                default -> 0;
            };
            return new Fengyu(tag.getString(KEY_FENGYU_TIME), count);
        }

        boolean active() { return !time.isEmpty(); }
        List<Message> messages() { return active() ? FENGYU_MESSAGES : List.of(); }
        boolean hasUnread() { return shown < messages().size(); }
        String senderNameKey() { return shown == 0 ? SENDER_OMNISCIENT : FENGYU_MESSAGES.get(shown - 1).senderKey(); }
        boolean identified() { return senderNameKey().equals(SENDER_FENGYU); }

        Fengyu advance(int count) {
            return count == shown + 1 && hasUnread() ? new Fengyu(time, count) : this;
        }
    }

    // 入册十种即公开身份，已读进度独立记录
    record Artist(String firstTime, String tenTime, String hundredTime, String albumTime, int shown) {
        static final Artist EMPTY = new Artist("", "", "", "", 0);

        List<Message> messages() {
            if (firstTime.isEmpty()) return List.of();
            if (tenTime.isEmpty()) return FIGURINE_MESSAGES;
            int end = FIGURINE_MESSAGES.size() + TEN_MESSAGES.size();
            if (hundredTime.isEmpty()) return ARTIST_MESSAGES.subList(0, end);
            if (albumTime.isEmpty()) return ARTIST_MESSAGES.subList(0, end + HUNDRED_MESSAGES.size());
            return ARTIST_MESSAGES;
        }

        boolean hasUnread() { return shown < messages().size(); }

        boolean identified() { return !tenTime.isEmpty() && shown > FIGURINE_MESSAGES.size(); }
        String senderNameKey() { return identified() ? SENDER_DAOXUE : SENDER_ARTIST; }

        Artist advance(int count) {
            return count == shown + 1 && count <= messages().size() ? withShown(count) : this;
        }

        Artist withShown(int count) { return new Artist(firstTime, tenTime, hundredTime, albumTime, count); }
    }

    record State(Xinglan xinglan, Artist artist, Changming changming, Xiaoji xiaoji, Fengyu fengyu) implements CustomPacketPayload {
        static final Type<State> TYPE = MiststarPayloads.type("mail/state");
        @Override public Type<State> type() { return TYPE; }

        static final State EMPTY = new State(Xinglan.EMPTY, Artist.EMPTY, Changming.EMPTY, Xiaoji.EMPTY, Fengyu.EMPTY);

        boolean introSent() { return xinglan.order.contains("intro"); }
        boolean introRead() { return xinglan.read("intro"); }
        boolean revealed() { return introRead(); }
        boolean celestialSent() { return xinglan.order.contains("celestial"); }
        boolean celestialRead() { return xinglan.read("celestial"); }
        String introTime() { return xinglan.timeFor("intro"); }
        String celestialTime() { return xinglan.timeFor("celestial"); }

        void encode(FriendlyByteBuf b) {
            b.writeVarInt(xinglan.order.size());
            for (int i = 0; i < xinglan.order.size(); i++) {
                b.writeUtf(xinglan.order.get(i));
                b.writeUtf(xinglan.times.get(i));
            }
            b.writeVarInt(xinglan.shown);
            b.writeUtf(artist.firstTime);
            b.writeUtf(artist.tenTime);
            b.writeUtf(artist.hundredTime);
            b.writeUtf(artist.albumTime);
            b.writeVarInt(artist.shown);
            b.writeUtf(changming.firstTime);
            b.writeUtf(changming.bothTime);
            b.writeVarInt(changming.shown);
            b.writeUtf(changming.afterTime);
            b.writeVarInt(changming.slot);
            b.writeUtf(changming.figureTime);
            b.writeVarInt(changming.figureSlot);
            b.writeVarInt(xiaoji.order.size());
            for (int i = 0; i < xiaoji.order.size(); i++) {
                b.writeUtf(xiaoji.order.get(i));
                b.writeUtf(i < xiaoji.times.size() ? xiaoji.times.get(i) : "");
            }
            b.writeVarInt(xiaoji.shown);
            b.writeUtf(fengyu.time);
            b.writeVarInt(fengyu.shown);
        }

        static State decode(FriendlyByteBuf b) {
            int letters = b.readVarInt();
            var batches = new ArrayList<String>(letters);
            var stamps = new ArrayList<String>(letters);
            for (int i = 0; i < letters; i++) {
                batches.add(b.readUtf());
                stamps.add(b.readUtf());
            }
            var star = new Xinglan(List.copyOf(batches), List.copyOf(stamps), b.readVarInt());
            var artist = new Artist(b.readUtf(), b.readUtf(), b.readUtf(), b.readUtf(), b.readVarInt());
            var changming = new Changming(b.readUtf(), b.readUtf(), b.readVarInt(), b.readUtf(), b.readVarInt(),
                    b.readUtf(), b.readVarInt());
            int n = b.readVarInt();
            var order = new ArrayList<String>(n);
            var times = new ArrayList<String>(n);
            for (int i = 0; i < n; i++) {
                order.add(b.readUtf());
                times.add(b.readUtf());
            }
            var xiaoji = new Xiaoji(List.copyOf(order), List.copyOf(times), b.readVarInt());
            return new State(star, artist, changming, xiaoji, new Fengyu(b.readUtf(), b.readVarInt()));
        }

        State withXinglan(Xinglan next) { return new State(next, artist, changming, xiaoji, fengyu); }
        State withArtist(Artist next) { return new State(xinglan, next, changming, xiaoji, fengyu); }
        State withChangming(Changming next) { return new State(xinglan, artist, next, xiaoji, fengyu); }
        State withXiaoji(Xiaoji next) { return new State(xinglan, artist, changming, next, fengyu); }
        State withFengyu(Fengyu next) { return new State(xinglan, artist, changming, xiaoji, next); }

        boolean hasUnread(Sender sender) {
            return switch (sender) {
                case ARTIST -> artist.hasUnread();
                case CHANGMING -> changming.hasUnread();
                case XIAOJI -> xiaoji.hasUnread();
                case FENGYU -> fengyu.hasUnread();
                case XINGLAN -> xinglan.hasUnread();
            };
        }

        boolean hasUnread() {
            return xinglan.hasUnread() || artist.hasUnread() || changming.hasUnread() || xiaoji.hasUnread() || fengyu.hasUnread();
        }

        boolean hasAny() {
            return !xinglan.order.isEmpty() || !artist.firstTime.isEmpty() || changming.active() || xiaoji.active() || fengyu.active();
        }

        List<Sender> senders() {
            var list = new ArrayList<Sender>(5);
            if (!xinglan.order.isEmpty()) list.add(Sender.XINGLAN);
            if (!artist.firstTime.isEmpty()) list.add(Sender.ARTIST);
            if (changming.active()) list.add(Sender.CHANGMING);
            if (xiaoji.active()) list.add(Sender.XIAOJI);
            if (fengyu.active()) list.add(Sender.FENGYU);
            return list;
        }
    }

    private record Progress(int shown) implements CustomPacketPayload {
        static final Type<Progress> TYPE = MiststarPayloads.type("mail/xinglan");
        @Override public Type<Progress> type() { return TYPE; }
    }
    private record ClaimRing() implements CustomPacketPayload {
        static final Type<ClaimRing> TYPE = MiststarPayloads.type("mail/claim_ring");
        @Override public Type<ClaimRing> type() { return TYPE; }
    }
    private record NewMail() implements CustomPacketPayload {
        static final Type<NewMail> TYPE = MiststarPayloads.type("mail/new");
        @Override public Type<NewMail> type() { return TYPE; }
    }
    private record ArtistProgress(int shown) implements CustomPacketPayload {
        static final Type<ArtistProgress> TYPE = MiststarPayloads.type("mail/artist");
        @Override public Type<ArtistProgress> type() { return TYPE; }
    }
    private record ChangmingProgress(int shown) implements CustomPacketPayload {
        static final Type<ChangmingProgress> TYPE = MiststarPayloads.type("mail/changming");
        @Override public Type<ChangmingProgress> type() { return TYPE; }
    }
    private record XiaojiProgress(int shown) implements CustomPacketPayload {
        static final Type<XiaojiProgress> TYPE = MiststarPayloads.type("mail/xiaoji");
        @Override public Type<XiaojiProgress> type() { return TYPE; }
    }
    private record FengyuProgress(int shown) implements CustomPacketPayload {
        static final Type<FengyuProgress> TYPE = MiststarPayloads.type("mail/fengyu");
        @Override public Type<FengyuProgress> type() { return TYPE; }
    }

    private static volatile State clientState = State.EMPTY;

    static void registerPayloads(PayloadRegistrar registrar) {
        RemoteTrade.registerPayloads(registrar);
        PlayerMail.registerPayloads(registrar);
        registrar.playToClient(State.TYPE, StreamCodec.ofMember(State::encode, State::decode),
                (s, ctx) -> receive(s));
        registrar.playToClient(NewMail.TYPE, StreamCodec.unit(new NewMail()),
                (m, ctx) -> ScannerView.newMail());
        registrar.playToServer(ClaimRing.TYPE, StreamCodec.unit(new ClaimRing()),
                (msg, ctx) -> giveRing((ServerPlayer) ctx.player()));
        registrar.playToServer(Progress.TYPE, ByteBufCodecs.VAR_INT.map(Progress::new, Progress::shown),
                (p, ctx) -> readXinglan((ServerPlayer) ctx.player(), p.shown));
        registrar.playToServer(ArtistProgress.TYPE, ByteBufCodecs.VAR_INT.map(ArtistProgress::new, ArtistProgress::shown),
                (p, ctx) -> readArtist((ServerPlayer) ctx.player(), p.shown));
        registrar.playToServer(ChangmingProgress.TYPE, ByteBufCodecs.VAR_INT.map(ChangmingProgress::new, ChangmingProgress::shown),
                (p, ctx) -> readChangming((ServerPlayer) ctx.player(), p.shown));
        registrar.playToServer(XiaojiProgress.TYPE, ByteBufCodecs.VAR_INT.map(XiaojiProgress::new, XiaojiProgress::shown),
                (p, ctx) -> readXiaoji((ServerPlayer) ctx.player(), p.shown));
        registrar.playToServer(FengyuProgress.TYPE, ByteBufCodecs.VAR_INT.map(FengyuProgress::new, FengyuProgress::shown),
                (p, ctx) -> readFengyu((ServerPlayer) ctx.player(), p.shown));
    }

    // 星际信箱根据可抵达的天体列表记录玩家的造访进度
    static List<ResourceKey<Level>> celestialTargets() {
        return List.copyOf(Transit.MOONS.values());
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(StarMail::onLogin);
        NeoForge.EVENT_BUS.addListener(StarMail::onRespawn);
        NeoForge.EVENT_BUS.addListener(StarMail::onClone);
        NeoForge.EVENT_BUS.addListener(StarMail::onChangeDimension);
        NeoForge.EVENT_BUS.addListener(StarMail::onTick);
    }

    static State client() {
        return clientState;
    }

    private static void receive(State state) {
        // 快速连点时，上一条回执可能比下一条气泡更晚抵达
        var oldStar = clientState.xinglan;
        var newStar = state.xinglan;
        int n = oldStar.order.size();
        if (oldStar.shown > newStar.shown && n <= newStar.order.size()
                && newStar.order.subList(0, n).equals(oldStar.order)
                && newStar.times.subList(0, n).equals(oldStar.times)) {
            state = state.withXinglan(new Xinglan(newStar.order, newStar.times, oldStar.shown));
        }
        var local = clientState.artist;
        var server = state.artist;
        if (local.firstTime.equals(server.firstTime) && local.shown > server.shown && local.shown <= server.messages().size()) {
            state = state.withArtist(server.withShown(local.shown));
        }
        var localCm = clientState.changming;
        var serverCm = state.changming;
        if (localCm.firstTime.equals(serverCm.firstTime) && localCm.afterTime.equals(serverCm.afterTime)
                && localCm.figureTime.equals(serverCm.figureTime) && localCm.shown > serverCm.shown && localCm.shown <= serverCm.count()) {
            state = state.withChangming(serverCm.withShown(localCm.shown));
        }
        var localXj = clientState.xiaoji;
        var serverXj = state.xiaoji;
        if (localXj.active() && serverXj.active() && localXj.order.get(0).equals(serverXj.order.get(0))
                && localXj.shown > serverXj.shown && localXj.shown <= serverXj.messages().size()) {
            state = state.withXiaoji(serverXj.withShown(localXj.shown));
        }
        var localFy = clientState.fengyu;
        if (localFy.time.equals(state.fengyu.time) && localFy.shown > state.fengyu.shown) {
            state = state.withFengyu(localFy);
        }
        clientState = state;
    }

    static boolean hasUnread() {
        return clientState.hasUnread() || RemoteTrade.hasUnread() || PlayerMail.hasUnread();
    }

    static boolean hasUnread(Sender sender) { return clientState.hasUnread(sender); }

    static List<Sender> senders() { return clientState.senders(); }

    static boolean hasSender() {
        return clientState.hasAny() || !RemoteTrade.contacts().isEmpty();
    }

    static boolean artistPortrait() { return clientState.artist.identified(); }

    static boolean changmingPortrait() { return clientState.changming.identified(); }

    static boolean xiaojiPortrait() { return clientState.xiaoji.identified(); }

    static boolean fengyuPortrait() { return clientState.fengyu.identified(); }

    static String senderNameKey(Sender sender) {
        if (sender == Sender.ARTIST) return clientState.artist.senderNameKey();
        if (sender == Sender.CHANGMING) return clientState.changming.senderNameKey();
        if (sender == Sender.XIAOJI) return clientState.xiaoji.senderNameKey();
        if (sender == Sender.FENGYU) return clientState.fengyu.senderNameKey();
        return clientState.revealed() ? SENDER_XINGLAN : SENDER_MYSTERY;
    }

    static String batchTime(String batch) {
        if (batch.startsWith("xiaoji_")) return clientState.xiaoji.timeFor(batch);
        return switch (batch) {
            case "intro", "celestial", VICTORY, DEFEAT -> clientState.xinglan.timeFor(batch);
            case "figurine" -> clientState.artist.firstTime;
            case "ten" -> clientState.artist.tenTime;
            case "hundred" -> clientState.artist.hundredTime;
            case "album" -> clientState.artist.albumTime;
            case "changming_first" -> clientState.changming.firstTime;
            case "changming_both" -> clientState.changming.bothTime;
            case "changming_after" -> clientState.changming.afterTime;
            case "changming_figure" -> clientState.changming.figureTime;
            case "fengyu" -> clientState.fengyu.time;
            default -> "";
        };
    }

    static List<Message> visibleMessages(Sender sender) {
        if (sender == Sender.ARTIST) return clientState.artist.messages();
        if (sender == Sender.CHANGMING) return clientState.changming.messages();
        if (sender == Sender.XIAOJI) return clientState.xiaoji.messages();
        if (sender == Sender.FENGYU) return clientState.fengyu.messages();
        return clientState.xinglan.messages();
    }

    static int initiallyReadCount(Sender sender) {
        if (sender == Sender.ARTIST) return clientState.artist.shown;
        if (sender == Sender.CHANGMING) return clientState.changming.shown;
        if (sender == Sender.XIAOJI) return clientState.xiaoji.shown;
        if (sender == Sender.FENGYU) return clientState.fengyu.shown;
        return clientState.xinglan.shown;
    }

    static void reportProgress(Sender sender, int shown) {
        State cur = clientState;
        if (sender == Sender.ARTIST) {
            var next = cur.artist.advance(shown);
            if (next == cur.artist) return;
            clientState = cur.withArtist(next);
            PacketDistributor.sendToServer(new ArtistProgress(shown));
            return;
        }
        if (sender == Sender.CHANGMING) {
            var next = cur.changming.advance(shown);
            if (next == cur.changming) return;
            clientState = cur.withChangming(next);
            PacketDistributor.sendToServer(new ChangmingProgress(shown));
            return;
        }
        if (sender == Sender.XIAOJI) {
            var next = cur.xiaoji.advance(shown);
            if (next == cur.xiaoji) return;
            clientState = cur.withXiaoji(next);
            PacketDistributor.sendToServer(new XiaojiProgress(shown));
            return;
        }
        if (sender == Sender.FENGYU) {
            var next = cur.fengyu.advance(shown);
            if (next == cur.fengyu) return;
            clientState = cur.withFengyu(next);
            PacketDistributor.sendToServer(new FengyuProgress(shown));
            return;
        }
        var next = cur.xinglan.advance(shown);
        if (next == cur.xinglan) return;
        clientState = cur.withXinglan(next);
        PacketDistributor.sendToServer(new Progress(shown));
    }

    static void claimRing() {
        if (!clientState.celestialSent()) return;
        PacketDistributor.sendToServer(new ClaimRing());
    }

    static void resetClient() {
        RemoteTrade.resetClient();
        PlayerMail.resetClient();
        clientState = State.EMPTY;
    }

    static String nowStamp() {
        return LocalDateTime.now().format(TIME_FMT);
    }

    static CompoundTag persisted(ServerPlayer p) {
        var root = p.getPersistentData().getCompound(ServerPlayer.PERSISTED_NBT_TAG);
        p.getPersistentData().put(ServerPlayer.PERSISTED_NBT_TAG, root);
        var mail = root.getCompound(TAG);
        root.put(TAG, mail);
        return mail;
    }

    private static ListTag xinglanOrder(CompoundTag tag) {
        if (tag.contains(KEY_XINGLAN_ORDER)) return tag.getList(KEY_XINGLAN_ORDER, Tag.TAG_STRING);
        // 原来的两封信按原有顺序恢复，首次追加战果也保留旧的阅读位置
        var order = new ListTag();
        if (tag.getBoolean(KEY_INTRO_SENT)) order.add(StringTag.valueOf("intro"));
        if (tag.getBoolean(KEY_CELESTIAL_SENT)) order.add(StringTag.valueOf("celestial"));
        return order;
    }

    private static Xinglan xinglan(CompoundTag tag) {
        var order = new ArrayList<String>();
        var times = new ArrayList<String>();
        var list = xinglanOrder(tag);
        for (int i = 0; i < list.size(); i++) {
            var batch = list.getString(i);
            order.add(batch);
            String key = batch + "Time";
            if (tag.getString(key).isEmpty()) tag.putString(key, nowStamp());
            times.add(tag.getString(key));
        }
        int shown = tag.getInt(KEY_XINGLAN_SHOWN);
        if (!tag.contains(KEY_XINGLAN_SHOWN)) {
            if (tag.getBoolean(KEY_INTRO_READ)) shown += INTRO_MESSAGES.size();
            if (tag.getBoolean(KEY_CELESTIAL_READ)) shown += CELESTIAL_MESSAGES.size();
        }
        return new Xinglan(List.copyOf(order), List.copyOf(times), shown);
    }

    static State readState(ServerPlayer p) {
        var tag = persisted(p);
        var xjOrder = new ArrayList<String>();
        var xjTimes = new ArrayList<String>();
        var xjList = tag.getList(KEY_XIAOJI_ORDER, Tag.TAG_STRING);
        var xjTimeMap = tag.getCompound(KEY_XIAOJI_TIMES);
        for (int i = 0; i < xjList.size(); i++) {
            String b = xjList.getString(i);
            xjOrder.add(b);
            xjTimes.add(xjTimeMap.getString(b));
        }
        return new State(
                xinglan(tag),
                new Artist(tag.getString(KEY_FIGURINE_TIME), tag.getString(KEY_TEN_TIME),
                        tag.getString(KEY_HUNDRED_TIME), tag.getString(KEY_ALBUM_TIME), tag.getInt(KEY_ARTIST_SHOWN)),
                new Changming(tag.getString(KEY_CHANGMING_FIRST), tag.getString(KEY_CHANGMING_BOTH),
                        tag.getInt(KEY_CHANGMING_SHOWN),tag.getString(KEY_CHANGMING_ECHO),tag.getInt(KEY_CHANGMING_SLOT),
                        tag.getString(KEY_CHANGMING_FIGURE),tag.getInt(KEY_CHANGMING_FIGURE_SLOT)),
                new Xiaoji(List.copyOf(xjOrder), List.copyOf(xjTimes), tag.getInt(KEY_XIAOJI_SHOWN)),
                Fengyu.load(tag)
        );
    }

    private static Set<String> readVisited(CompoundTag tag) {
        var set = new HashSet<String>();
        var list = tag.getList(KEY_VISITED, Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) set.add(list.getString(i));
        return set;
    }

    private static void writeVisited(CompoundTag tag, Set<String> set) {
        var list = new ListTag();
        for (String id : set) list.add(StringTag.valueOf(id));
        tag.put(KEY_VISITED, list);
    }

    static void sync(ServerPlayer p) {
        if (p.connection != null) PacketDistributor.sendToPlayer(p, readState(p));
    }

    static boolean hasPda(ServerPlayer p) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(Miststar.PDA.get())) return true;
        }
        return false;
    }

    // 只在首次投递一批信息时提醒，重登和已读回执只同步状态
    private static void deliver(ServerPlayer p) {
        sync(p);
        alert(p);
    }

    static void alert(ServerPlayer p) {
        if (p.connection != null) PacketDistributor.sendToPlayer(p, new NewMail());
    }

    private static boolean sendXinglan(ServerPlayer p, String batch) {
        var tag = persisted(p);
        if (tag.getBoolean(batch + "Sent")) return false;
        var order = xinglanOrder(tag);
        order.add(StringTag.valueOf(batch));
        tag.put(KEY_XINGLAN_ORDER, order);
        tag.putBoolean(batch + "Sent", true);
        tag.putString(batch + "Time", nowStamp());
        deliver(p);
        return true;
    }

    static boolean xinglanBattle(ServerPlayer p, boolean victory) {
        return sendXinglan(p, victory ? VICTORY : DEFEAT);
    }

    static boolean checkIntro(ServerPlayer p) {
        return !persisted(p).getBoolean(KEY_INTRO_SENT) && hasPda(p) && sendXinglan(p, "intro");
    }

    static boolean fengyuSent(ServerPlayer p) {
        return p.getPersistentData().get(ServerPlayer.PERSISTED_NBT_TAG) instanceof CompoundTag root
                && root.get(TAG) instanceof CompoundTag mail && !mail.getString(KEY_FENGYU_TIME).isEmpty();
    }

    static boolean sendFengyu(ServerPlayer p) {
        if (fengyuSent(p)) return false;
        persisted(p).putString(KEY_FENGYU_TIME, nowStamp());
        deliver(p);
        return true;
    }

    static void readFengyu(ServerPlayer p, int shown) {
        if (p == null || !fengyuSent(p)) return;
        var letter = readState(p).fengyu;
        if (letter.advance(shown) == letter) return;
        persisted(p).putInt(KEY_FENGYU_SHOWN, shown);
        sync(p);
    }

    static boolean firstFigurine(ServerPlayer p) { return deliverArtist(p, 1); }

    static boolean albumMilestones(ServerPlayer p, int count) {
        return count >= 10 && deliverArtist(p, count >= 100 ? 3 : 2);
    }

    static boolean completeAlbum(ServerPlayer p) { return deliverArtist(p, ARTIST_TIMES.size()); }

    // 跨档位时补齐此前来信，同一刻批量入册只播放一次画师提醒
    private static boolean deliverArtist(ServerPlayer p, int stage) {
        var tag = persisted(p);
        if (tag.contains(ARTIST_TIMES.get(stage - 1))) return false;
        String stamp = nowStamp();
        for (int i = 0; i < stage; i++) {
            String key = ARTIST_TIMES.get(i);
            if (!tag.contains(key)) tag.putString(key, stamp);
        }
        int tick = p.getServer().getTickCount();
        var previous = lastArtistNotice.put(p, tick);
        if (previous != null && previous == tick) sync(p);
        else deliver(p);
        return true;
    }

    static void readArtist(ServerPlayer p, int shown) {
        if (p == null) return;
        var artist = readState(p).artist;
        if (artist.advance(shown) == artist) return;
        persisted(p).putInt(KEY_ARTIST_SHOWN, shown);
        if (artist.messages().get(shown-1).revealsName()) CityAtlas.readName(p,Sender.ARTIST);
        sync(p);
    }

    // 所有分身共用来访者自己的见闻，面谈不改变信件的已读位置
    static CompoundTag changmingMemory(ServerPlayer p) {
        var tag=persisted(p);
        var notes=tag.getCompound("changmingVisits");
        tag.put("changmingVisits",notes);
        return notes;
    }

    // 按当时已送达的批次插入回信，日后补扫不会把旧的已读位置挤到别处
    static boolean changmingNote(ServerPlayer p,boolean figure) {
        var tag=persisted(p);
        String time=figure?KEY_CHANGMING_FIGURE:KEY_CHANGMING_ECHO;
        if (tag.contains(time)) return false;
        tag.putInt(figure?KEY_CHANGMING_FIGURE_SLOT:KEY_CHANGMING_SLOT,readState(p).changming.count());
        tag.putString(time,nowStamp());
        deliver(p);
        return true;
    }

    static boolean scanChangming(ServerPlayer p, String key) {
        if (p == null || (!key.equals(NeuralTree.ID) && !key.equals(ColdflameMistbird.ID))) return false;
        var tag = persisted(p);
        if (key.equals(NeuralTree.ID)) tag.putBoolean(KEY_SEEN_NEURAL, true);
        if (key.equals(ColdflameMistbird.ID)) tag.putBoolean(KEY_SEEN_COLDFLAME, true);
        boolean delivered = false;
        String stamp = nowStamp();
        if (!tag.contains(KEY_CHANGMING_FIRST)) {
            tag.putString(KEY_CHANGMING_FIRST, stamp);
            delivered = true;
        }
        if (tag.getBoolean(KEY_SEEN_NEURAL) && tag.getBoolean(KEY_SEEN_COLDFLAME) && !tag.contains(KEY_CHANGMING_BOTH)) {
            tag.putString(KEY_CHANGMING_BOTH, stamp);
            delivered = true;
        }
        if (delivered) deliver(p);
        return delivered;
    }

    static void readChangming(ServerPlayer p, int shown) {
        if (p == null) return;
        var cm = readState(p).changming;
        if (cm.advance(shown) == cm) return;
        persisted(p).putInt(KEY_CHANGMING_SHOWN, shown);
        if (cm.messages().get(shown-1).revealsName()) CityAtlas.readName(p,Sender.CHANGMING);
        sync(p);
    }

    private static void appendXiaoji(ServerPlayer p, CompoundTag tag, String batch) {
        var order = tag.getList(KEY_XIAOJI_ORDER, Tag.TAG_STRING);
        order.add(StringTag.valueOf(batch));
        tag.put(KEY_XIAOJI_ORDER, order);
        var times = tag.getCompound(KEY_XIAOJI_TIMES);
        times.putString(batch, nowStamp());
        tag.put(KEY_XIAOJI_TIMES, times);
        int tick = p.getServer().getTickCount();
        var previous = lastXiaojiNotice.put(p, tick);
        if (previous != null && previous == tick) sync(p);
        else deliver(p);
    }

    static boolean visitCloudVault(ServerPlayer p) {
        if (p == null) return false;
        var tag = persisted(p);
        if (tag.getBoolean(KEY_XIAOJI_CLOUD)) return false;
        String batch = tag.getBoolean(KEY_XIAOJI_COCOON) ? "cloud_after_cocoon"
                : tag.getBoolean(KEY_XIAOJI_SPACE) ? "cloud_after_space" : "cloud_first";
        tag.putBoolean(KEY_XIAOJI_CLOUD, true);
        appendXiaoji(p, tag, batch);
        return true;
    }

    static boolean visitXiaojiSpace(ServerPlayer p) {
        if (p == null) return false;
        var tag = persisted(p);
        if (tag.getBoolean(KEY_XIAOJI_SPACE)) return false;
        String batch = tag.getBoolean(KEY_XIAOJI_COCOON) ? "space_after_cocoon"
                : tag.getBoolean(KEY_XIAOJI_CLOUD) ? "space_after_cloud" : "space_first";
        tag.putBoolean(KEY_XIAOJI_SPACE, true);
        appendXiaoji(p, tag, batch);
        return true;
    }

    static boolean visitXiaojiCocoon(ServerPlayer p) {
        if (p == null) return false;
        var tag = persisted(p);
        if (tag.getBoolean(KEY_XIAOJI_COCOON)) return false;
        String batch = tag.getBoolean(KEY_XIAOJI_SPACE) ? "cocoon_after_space"
                : tag.getBoolean(KEY_XIAOJI_CLOUD) ? "cocoon_after_cloud" : "cocoon_first";
        tag.putBoolean(KEY_XIAOJI_COCOON, true);
        appendXiaoji(p, tag, batch);
        return true;
    }

    // 驾驶员首次着陆后按实际回收去向选一句结尾，两种结尾共用一次投递
    static boolean rocketLanded(ServerPlayer p, boolean overflow) {
        var tag = persisted(p);
        var times = tag.getCompound(KEY_XIAOJI_TIMES);
        if (times.contains(ROCKET) || times.contains(ROCKET_OVERFLOW)) return false;
        appendXiaoji(p, tag, overflow ? ROCKET_OVERFLOW : ROCKET);
        return true;
    }

    static boolean scanXiaojiRival(ServerPlayer p, String key) {
        if (p == null || (!key.equals(PinnacleBird.ID) && !key.equals(SkyConeSnail.ID) && !key.equals(SkyLightFilter.ID))) return false;
        var tag = persisted(p);
        if (tag.getBoolean(KEY_XIAOJI_RIVAL) || tag.getList(KEY_XIAOJI_ORDER, Tag.TAG_STRING).isEmpty()) return false;
        tag.putBoolean(KEY_XIAOJI_RIVAL, true);
        appendXiaoji(p, tag, "rival");
        return true;
    }

    static void readXiaoji(ServerPlayer p, int shown) {
        if (p == null) return;
        var xj = readState(p).xiaoji;
        if (xj.advance(shown) == xj) return;
        persisted(p).putInt(KEY_XIAOJI_SHOWN, shown);
        if (xj.messages().get(shown-1).revealsName()) CityAtlas.readName(p,Sender.XIAOJI);
        sync(p);
    }

    static boolean recordDimension(ServerPlayer p, ResourceKey<Level> dimension) {
        if (dimension == Cocoon.KEY) return visitXiaojiCocoon(p);
        var targets = celestialTargets();
        if (targets.isEmpty() || !targets.contains(dimension)) return false;
        boolean xiaojiSent = visitXiaojiSpace(p);
        var tag = persisted(p);
        var visited = readVisited(tag);
        boolean changed = visited.add(dimension.location().toString());
        if (changed) writeVisited(tag, visited);
        if (!tag.getBoolean(KEY_CELESTIAL_SENT)) {
            boolean allVisited = true;
            for (var key : targets) {
                if (!visited.contains(key.location().toString())) {
                    allVisited = false;
                    break;
                }
            }
            if (allVisited) return sendXinglan(p, "celestial");
        }
        return xiaojiSent;
    }

    static void readXinglan(ServerPlayer p, int shown) {
        if (p == null) return;
        var tag = persisted(p);
        var current = xinglan(tag);
        if (current.advance(shown) == current) return;
        tag.putInt(KEY_XINGLAN_SHOWN, shown);
        if (shown == current.end("intro")) CityAtlas.readName(p, Sender.XINGLAN);
        sync(p);
    }

    // 整封已读回执只接受当前这一批，不跨过更早收到的战果信
    static void applyProgress(ServerPlayer p, boolean reveal, boolean readIntro, boolean readCelestial) {
        if (p == null) return;
        var mail = xinglan(persisted(p));
        if (!mail.hasUnread()) return;
        var batch = mail.messages().get(mail.shown).batch;
        if (batch.equals("intro") && reveal && readIntro || batch.equals("celestial") && readCelestial)
            for (int i = mail.shown + 1; i <= mail.end(batch); i++) readXinglan(p, i);
    }

    static boolean giveRing(ServerPlayer p) {
        if (p == null || !p.isAlive()) return false;
        var tag = persisted(p);
        if (!tag.getBoolean(KEY_CELESTIAL_SENT)) return false;
        ItemStack ring = new ItemStack(Wildlife.get(RiftRing.ID));
        if (!p.getInventory().add(ring)) p.drop(ring, false);
        p.level().playSound(null, p.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.75F, 1.15F);
        if (p.connection != null) p.displayClientMessage(Component.translatable("mail.miststar.claimed"), true);
        return true;
    }

    private static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        checkIntro(p);
        recordDimension(p, p.level().dimension());
        sync(p);
        RemoteTrade.sync(p);
        PlayerMail.login(p);
    }

    private static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            sync(p);
            RemoteTrade.sync(p);
        }
    }

    private static void onClone(PlayerEvent.Clone event) {
        if (!(event.getOriginal() instanceof ServerPlayer oldP) || !(event.getEntity() instanceof ServerPlayer newP)) return;
        var oldRoot = oldP.getPersistentData().getCompound(ServerPlayer.PERSISTED_NBT_TAG);
        if (oldRoot.contains(TAG)) {
            var newRoot = newP.getPersistentData().getCompound(ServerPlayer.PERSISTED_NBT_TAG);
            newRoot.put(TAG, oldRoot.getCompound(TAG).copy());
            newP.getPersistentData().put(ServerPlayer.PERSISTED_NBT_TAG, newRoot);
        }
    }

    private static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) recordDimension(p, event.getTo());
    }

    private static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        if (p.tickCount % 20 != 0) return;
        checkIntro(p);
        recordDimension(p, p.level().dimension());
    }
}
