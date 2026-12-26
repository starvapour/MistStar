package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

final class RemoteTrade {
    private static final String SHOPS = "MerchantContacts";
    private static volatile List<Contact> inbox = List.of();

    record Letter(String time, List<ItemStack> items) {}
    record Contact(String key, List<Letter> letters, int read, int buying, int selling) {}

    static List<Contact> contacts() { return inbox; }
    static boolean hasUnread() { return inbox.stream().anyMatch(c -> c.read < c.letters.size()); }
    static void resetClient() { inbox = List.of(); }

    private record Directory(List<Contact> contacts) implements CustomPacketPayload {
        static final Type<Directory> TYPE = MiststarPayloads.type("mail/merchants");
        @Override public Type<Directory> type() { return TYPE; }

        void encode(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(contacts.size());
            for (var contact : contacts) {
                buf.writeUtf(contact.key);
                buf.writeVarInt(contact.read);
                buf.writeVarInt(contact.buying);
                buf.writeVarInt(contact.selling);
                buf.writeVarInt(contact.letters.size());
                for (var letter : contact.letters) {
                    buf.writeUtf(letter.time);
                    buf.writeVarInt(letter.items.size());
                    for (var item : letter.items) ItemStack.STREAM_CODEC.encode(buf, item);
                }
            }
        }

        static Directory decode(RegistryFriendlyByteBuf buf) {
            List<Contact> contacts = new ArrayList<>();
            for (int i = buf.readVarInt(); i > 0; --i) {
                String key = buf.readUtf();
                int read = buf.readVarInt(), buying = buf.readVarInt(), selling = buf.readVarInt();
                List<Letter> letters = new ArrayList<>();
                for (int j = buf.readVarInt(); j > 0; --j) {
                    String time = buf.readUtf();
                    List<ItemStack> items = new ArrayList<>();
                    for (int k = buf.readVarInt(); k > 0; --k) items.add(ItemStack.STREAM_CODEC.decode(buf));
                    letters.add(new Letter(time, List.copyOf(items)));
                }
                contacts.add(new Contact(key, List.copyOf(letters), read, buying, selling));
            }
            return new Directory(List.copyOf(contacts));
        }
    }

    private record Request(String key, boolean open, int value) implements CustomPacketPayload {
        static final Type<Request> TYPE = MiststarPayloads.type("mail/shop");
        @Override public Type<Request> type() { return TYPE; }
        void encode(RegistryFriendlyByteBuf buf) {
            buf.writeUtf(key);
            buf.writeBoolean(open);
            buf.writeVarInt(value);
        }
        static Request decode(RegistryFriendlyByteBuf buf) {
            return new Request(buf.readUtf(), buf.readBoolean(), buf.readVarInt());
        }
    }

    static void registerPayloads(PayloadRegistrar registrar) {
        registrar.playToClient(Directory.TYPE, StreamCodec.ofMember(Directory::encode, Directory::decode),
                (mail, ctx) -> inbox = mail.contacts);
        registrar.playToServer(Request.TYPE, StreamCodec.ofMember(Request::encode, Request::decode), (req, ctx) -> {
            var player = (ServerPlayer)ctx.player();
            if (req.open) open(player, req.key, req.value);
            else read(player, req.key, req.value);
        });
    }

    static void read(String key, int count) { PacketDistributor.sendToServer(new Request(key, false, count)); }
    static void open(String key, int filter) { PacketDistributor.sendToServer(new Request(key, true, filter)); }

    private static CompoundTag shops(ServerPlayer player) {
        var data = StarMail.persisted(player);
        if (!data.contains(SHOPS)) data.put(SHOPS, new CompoundTag());
        return data.getCompound(SHOPS);
    }

    private static MerchantOffers load(ServerPlayer player, CompoundTag shop) {
        if (!shop.contains("Offers")) return new MerchantOffers();
        var offers = MerchantOffers.CODEC.parse(player.registryAccess().createSerializationContext(NbtOps.INSTANCE),
                shop.get("Offers")).getOrThrow();
        if (offers.stream().anyMatch(NpcTrades::exchange)) {
            // 旧信按货单下标分段，删除兑换时同步压缩下标和已读数。
            var letters = shop.getList("Letters", Tag.TAG_COMPOUND);
            var kept = new ListTag();
            var goods = new MerchantOffers();
            int read = 0;
            for (int i = 0; i < letters.size(); ++i) {
                var letter = letters.getCompound(i);
                int end = i + 1 < letters.size() ? letters.getCompound(i + 1).getInt("Start") : offers.size();
                int start = goods.size();
                for (var row : offers.subList(letter.getInt("Start"), end))
                    if (!NpcTrades.exchange(row)) goods.add(row);
                if (start == goods.size()) continue;
                letter.putInt("Start", start);
                kept.add(letter);
                if (i < shop.getInt("Read")) read++;
            }
            shop.put("Letters", kept);
            shop.putInt("Read", read);
            store(player, shop, goods);
            return goods;
        }
        return offers;
    }

    private static void store(ServerPlayer player, CompoundTag shop, MerchantOffers offers) {
        shop.put("Offers", MerchantOffers.CODEC.encodeStart(
                player.registryAccess().createSerializationContext(NbtOps.INSTANCE), offers).getOrThrow());
    }

    private static boolean currency(ItemStack result) {
        return result.is(Items.EMERALD) || result.is(Miststar.WHITE_COIN.get()) || result.is(Miststar.BLUE_COIN.get())
                || result.is(Miststar.PURPLE_COIN.get()) || result.is(Miststar.RED_COIN.get());
    }

    // 对比基础交易内容，不带现场折扣、需求、库存和商人自身经验
    private static boolean same(MerchantOffer a, MerchantOffer b) {
        return ItemStack.matches(a.getBaseCostA(), b.getBaseCostA())
                && ItemStack.matches(a.getCostB(), b.getCostB())
                && a.getItemCostA().components().equals(b.getItemCostA().components())
                && a.getItemCostB().map(c -> c.components()).equals(b.getItemCostB().map(c -> c.components()))
                && ItemStack.matches(a.getResult(), b.getResult());
    }

    static long window(long dayTime) {
        long day = Math.floorDiv(dayTime, 24000L);
        int time = Math.floorMod(dayTime, 24000);
        return day * 2 + (time < 2000 ? -1 : time < 8000 ? 0 : 1);
    }

    private static long window(ServerPlayer player) {
        return window(player.getServer().overworld().getDayTime());
    }

    static void hint(ServerPlayer player, LanxingNpc npc) {
        if (Bank.isClerk(npc)) {
            if (!shops(player).contains(Bank.KEY))
                player.displayClientMessage(Component.translatable("mail.miststar.merchant.bank_hint"), false);
        } else if (npc.tier() == NpcSpecialty.maxTier(npc.role()) && !shops(player).contains(NpcSpecialty.key(npc)))
            player.displayClientMessage(Component.translatable("mail.miststar.merchant.qualify"), false);
    }

    private static boolean current(ServerPlayer player, LanxingNpc npc, MerchantOffer offer) {
        return npc.getTradingPlayer() == player && player.containerMenu instanceof MerchantMenu menu
                && menu.getOffers() == npc.getOffers() && menu.getOffers().contains(offer);
    }

    // 原版结果槽已扣款，稍后才写入本笔经验。银行在升满当笔开户。
    static void exchanged(ServerPlayer player, LanxingNpc npc, MerchantOffer offer) {
        if (!Bank.isClerk(npc) || !NpcTrades.exchange(offer) || !current(player, npc, offer)
                || npc.getVillagerXp() + offer.getXp() < Bank.MAX_XP) return;
        var shops = shops(player);
        if (shops.contains(Bank.KEY)) return;
        var bank = new CompoundTag();
        var letters = new ListTag();
        var letter = new CompoundTag();
        letter.putString("Time", StarMail.nowStamp());
        letters.add(letter);
        bank.put("Letters", letters);
        shops.put(Bank.KEY, bank);
        sync(player);
        StarMail.alert(player);
        player.displayClientMessage(Component.translatable("mail.miststar.merchant.banked"), false);
    }

    // 结果槽已扣款，等级仍是成交前的数值。买入和卖出都能收到邀请。
    static void traded(ServerPlayer player, LanxingNpc npc, MerchantOffer offer) {
        if (npc.tier() < NpcSpecialty.maxTier(npc.role()) || NpcTrades.exchange(offer)
                || Bank.isClerk(npc) || !current(player, npc, offer)) return;
        var shops = shops(player);
        String key = NpcSpecialty.key(npc);
        var shop = shops.getCompound(key);
        var offers = load(player, shop);
        int before = offers.size();
        for (var row : npc.getOffers()) {
            if (offers.stream().noneMatch(saved -> same(saved, row))) {
                offers.add(new MerchantOffer(row.getItemCostA(), row.getItemCostB(), row.assemble(), row.getMaxUses(), 0, 0F));
            }
        }
        if (offers.size() == before) return;
        if (before == 0) shop.putLong("Window", window(player));
        store(player, shop, offers);

        // 货单只追加，每封信仅保存本次追加的起点，避免重复存储商品和组件
        var letters = shop.getList("Letters", Tag.TAG_COMPOUND);
        var letter = new CompoundTag();
        letter.putString("Time", StarMail.nowStamp());
        letter.putInt("Start", before);
        letters.add(letter);
        shop.put("Letters", letters);
        shops.put(key, shop);
        sync(player);
        StarMail.alert(player);
        if (before == 0)
            player.displayClientMessage(Component.translatable("mail.miststar.merchant.joined", NpcSpecialty.title(key)), false);
    }

    static List<Contact> contacts(ServerPlayer player) {
        var result = new ArrayList<Contact>();
        var shops = shops(player);
        for (var key : shops.getAllKeys().stream().sorted().toList()) {
            var shop = shops.getCompound(key);
            var offers = Bank.KEY.equals(key) ? Bank.remoteOffers() : load(player, shop);
            var records = shop.getList("Letters", Tag.TAG_COMPOUND);
            if (records.isEmpty()) continue;
            List<Letter> letters = new ArrayList<>();
            for (int i = 0; i < records.size(); ++i) {
                var record = records.getCompound(i);
                int end = i + 1 < records.size() ? records.getCompound(i + 1).getInt("Start") : offers.size();
                var items = offers.subList(record.getInt("Start"), end).stream()
                        .map(row -> currency(row.getResult()) && !NpcTrades.exchange(row)
                                ? row.getBaseCostA().copy() : row.assemble()).toList();
                letters.add(new Letter(record.getString("Time"), items));
            }
            int buying = 0, selling = 0;
            for (var row : offers) {
                if (!currency(row.getResult())) buying++;
                else if (!NpcTrades.exchange(row)) selling++;
            }
            result.add(new Contact(key, List.copyOf(letters), shop.getInt("Read"), buying, selling));
        }
        return List.copyOf(result);
    }

    static void sync(ServerPlayer player) {
        if (player.connection != null) PacketDistributor.sendToPlayer(player, new Directory(contacts(player)));
    }

    static void read(ServerPlayer player, String key, int count) {
        var shop = shops(player).getCompound(key);
        if (count <= shop.getInt("Read") || count > shop.getList("Letters", Tag.TAG_COMPOUND).size()) return;
        shop.putInt("Read", count);
        sync(player);
    }

    static boolean open(ServerPlayer player, String key, int filter) {
        if (filter < 0 || filter > 3 || player.isSpectator() || !player.isAlive()
                || player.containerMenu != player.inventoryMenu || !StarMail.hasPda(player)) return false;
        var shop = shops(player).getCompound(key);
        boolean bank = Bank.KEY.equals(key);
        if (bank && filter != 0) return false;
        var all = bank ? Bank.remoteOffers() : load(player, shop);
        var records = shop.getList("Letters", Tag.TAG_COMPOUND);
        if (records.isEmpty()) return false;
        long window = window(player);
        if (!bank && window > shop.getLong("Window")) {
            all.forEach(MerchantOffer::resetUses);
            store(player, shop, all);
            shop.putLong("Window", window);
        }
        int start = filter == 3 ? records.getCompound(records.size() - 1).getInt("Start") : 0;
        var shown = new MerchantOffers();
        for (int i = start; i < all.size(); ++i) {
            var row = all.get(i);
            if (filter == 1 && currency(row.getResult())) continue;
            if (filter == 2 && (!currency(row.getResult()) || NpcTrades.exchange(row))) continue;
            shown.add(row);
        }
        if (shown.isEmpty()) {
            player.displayClientMessage(Component.translatable("mail.miststar.shop.empty"), true);
            return false;
        }
        var session = new Session(player, shop, all, shown);
        var id = player.openMenu(new SimpleMenuProvider((container, inventory, guest) ->
                new Menu(container, inventory, session), bank ? Bank.title() : NpcSpecialty.title(key)));
        if (id.isEmpty()) return false;
        player.sendMerchantOffers(id.getAsInt(), shown, 0, 0, false, true);
        return true;
    }

    // 各筛选视图引用同一份交易行，仅持久化当前玩家的完整职业货单
    private static final class Session implements Merchant {
        private ServerPlayer buyer;
        private final CompoundTag shop;
        private final MerchantOffers all, shown;

        Session(ServerPlayer buyer, CompoundTag shop, MerchantOffers all, MerchantOffers shown) {
            this.buyer = buyer;
            this.shop = shop;
            this.all = all;
            this.shown = shown;
        }

        @Override public void setTradingPlayer(Player player) { if (player == null) buyer = null; }
        @Override public Player getTradingPlayer() { return buyer; }
        @Override public MerchantOffers getOffers() { return shown; }
        @Override public void overrideOffers(MerchantOffers offers) {}
        @Override public void notifyTradeUpdated(ItemStack stack) {}
        @Override public int getVillagerXp() { return 0; }
        @Override public void overrideXp(int value) {}
        @Override public boolean showProgressBar() { return false; }
        @Override public boolean canRestock() { return true; }
        @Override public boolean isClientSide() { return false; }
        @Override public SoundEvent getNotifyTradeSound() { return SoundEvents.AMETHYST_BLOCK_CHIME; }

        @Override public void notifyTrade(MerchantOffer offer) {
            if (NpcTrades.exchange(offer)) return;
            offer.increaseUses();
            store(buyer, shop, all);
            buyer.playNotifySound(getNotifyTradeSound(), net.minecraft.sounds.SoundSource.PLAYERS, .6F, 1F);
            Wildlife.award(buyer, "remote_market");
        }
    }

    private static final class Menu extends WalletTrade {
        Menu(int id, Inventory inventory, Session session) { super(id, inventory, session); }

        @Override public boolean stillValid(Player player) {
            return player instanceof ServerPlayer server && server.isAlive() && !server.isSpectator()
                    && super.stillValid(player) && StarMail.hasPda(server);
        }
    }
}
