package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

/** 具名角色在玩家身上各有一本账。实体只持有当前交易窗口，重生、换装或转移均不重置。 */
abstract class NamedTrade {
    // 原版快捷交易会将 Merchant 转为实体，菜单必须由角色本人提供。
    interface Seller extends Merchant {
        NamedTrade tradeSession();
        boolean formal();
        boolean inCombat();
        @Override default void setTradingPlayer(Player player) { tradeSession().select(player); }
        @Override default Player getTradingPlayer() { return tradeSession().guest; }
        @Override default MerchantOffers getOffers() { return tradeSession().offers; }
        @Override default void overrideOffers(MerchantOffers offers) {
            offers.removeIf(NpcTrades::exchange);
            tradeSession().offers = offers;
        }
        @Override default void notifyTrade(MerchantOffer offer) { tradeSession().paid(offer); }
        @Override default void notifyTradeUpdated(ItemStack stack) {}
        @Override default int getVillagerXp() { return tradeSession().xp; }
        @Override default void overrideXp(int value) { tradeSession().levelUp(value); }
        @Override default boolean canRestock() { return true; }
        @Override default boolean showProgressBar() { return true; }
        @Override default SoundEvent getNotifyTradeSound() { return SoundEvents.AMETHYST_BLOCK_CHIME; }
        @Override default boolean isClientSide() { return ((PathfinderMob)this).level().isClientSide; }
    }

    private static final int PERIOD = 24000;
    private static final int MAX_XP = 250;
    private ServerPlayer guest;
    private MerchantMenu menu;
    private CompoundTag account;
    private MerchantOffers offers = new MerchantOffers();
    private final List<String> stock = new ArrayList<>();
    private int xp, supplied, earned;
    private long totalXp, nextRestock;

    abstract CompoundTag account(ServerPlayer p);
    abstract void supply(int tier);
    abstract void onPurchase(ServerPlayer p, Item result);
    int tier() { return xp < 10 ? 1 : xp < 70 ? 2 : xp < 150 ? 3 : xp < MAX_XP ? 4 : 5; }
    long totalXp() { return totalXp; }

    // 羽毛只写当前玩家的经验。下次打开窗口时按原有商品余量和补货时钟供货。
    final boolean maximize(ServerPlayer player) {
        var saved = account(player);
        if (saved.getInt("Xp") >= MAX_XP || saved.getLong("TotalXp") >= MAX_XP) return false;
        saved.putInt("Xp", MAX_XP);
        saved.putLong("TotalXp", MAX_XP);
        return true;
    }

    static <T extends PathfinderMob & Seller> boolean open(T avatar, ServerPlayer p) {
        if (!available(avatar, p) || p.containerMenu != p.inventoryMenu) return false;
        var s = avatar.tradeSession();
        if (s.guest != null) {
            String id = BuiltInRegistries.ENTITY_TYPE.getKey(avatar.getType()).getPath();
            p.displayClientMessage(Component.translatable("npc.miststar." + id + ".trade_busy"), true);
            return false;
        }
        avatar.setTradingPlayer(p);
        WalletTrade.open(avatar, p, avatar.getDisplayName(), s.tier());
        if (p.containerMenu instanceof MerchantMenu menu) {
            s.menu = menu;
            return true;
        }
        avatar.setTradingPlayer(null);
        return false;
    }

    static boolean available(Seller seller, ServerPlayer p) {
        var avatar = (PathfinderMob)seller;
        return seller.formal() && avatar.isAlive() && !seller.inCombat() && !BossAdmin.active(avatar)
                && p.isAlive() && !p.isSpectator() && p.level() == avatar.level() && avatar.distanceToSqr(p) <= 64;
    }

    static <T extends PathfinderMob & Seller> void check(T avatar) {
        var s = avatar.tradeSession();
        if (s.guest == null) return;
        if (s.guest.containerMenu != s.menu || !available(avatar, s.guest)) close(avatar);
        else if (avatar.level().getGameTime() >= s.nextRestock) s.restock(avatar.level().getGameTime());
    }

    static void close(Seller avatar) {
        var s = avatar.tradeSession();
        if (s.guest == null) return;
        if (s.guest.containerMenu == s.menu) s.guest.closeContainer();
        avatar.setTradingPlayer(null);
    }

    private void select(Player player) {
        menu = null;
        guest = player instanceof ServerPlayer p ? p : null;
        offers = new MerchantOffers();
        stock.clear();
        account = null;
        xp = supplied = earned = 0;
        totalXp = 0;
        nextRestock = Long.MAX_VALUE;
        if (guest == null) return;
        account = account(guest);
        account.remove("Change");
        // 旧账只有封顶的 Xp，保留已有等级和所有商品余量。
        totalXp = Math.max(Math.clamp(account.getInt("Xp"), 0, MAX_XP), account.getLong("TotalXp"));
        xp = Math.clamp(totalXp, 0, MAX_XP);
        while (supplied < tier()) supply(++supplied);
    }

    static Item item(String id) {
        return BuiltInRegistries.ITEM.getOptional(Cocoon.id(id)).orElseThrow();
    }

    final void add(String key, Item payment, int amount, ItemStack result, int max, int reward) {
        add(key, new MerchantOffer(new ItemCost(payment, amount), Optional.empty(), result, max, reward, 0F));
    }

    final void add(String key, MerchantOffer offer) {
        CompoundTag row = account.getCompound(key);
        long until = row.getLong("Until");
        if (guest.level().getGameTime() < until) {
            int uses = Math.min(row.getInt("Uses"), offer.getMaxUses());
            for (int i = 0; i < uses; i++) offer.increaseUses();
            nextRestock = Math.min(nextRestock, until);
        }
        offers.add(offer);
        stock.add(key);
    }

    // 窗口一直开着时，已售罄的商品也要按各自的时钟重新上架。
    private void restock(long now) {
        nextRestock = Long.MAX_VALUE;
        for (int i = 0; i < stock.size(); i++) {
            var offer = offers.get(i);
            if (offer.getUses() == 0) continue;
            long until = account.getCompound(stock.get(i)).getLong("Until");
            if (now >= until) offer.resetUses();
            else nextRestock = Math.min(nextRestock, until);
        }
        menu.slotsChanged(menu.getSlot(0).container);
        sync();
    }

    private void paid(MerchantOffer offer) {
        int index = offers.indexOf(offer);
        if (index < 0 || index >= stock.size() || guest == null) return;
        String key = stock.get(index);
        CompoundTag row = account.getCompound(key);
        long now = guest.level().getGameTime();
        if (now >= row.getLong("Until")) {
            row.putLong("Until", now + PERIOD);
            nextRestock = Math.min(nextRestock, now + PERIOD);
            offer.resetUses();
        }
        offer.increaseUses();
        row.putInt("Uses", offer.getUses());
        account.put(key, row);
        earned = offer.getXp();
        if (earned > 0) ExperienceOrb.award(guest.serverLevel(), guest.position(), 3);
        onPurchase(guest, offer.getResult().getItem());
    }

    // MerchantResultSlot 成功扣款后先通知成交，再用界面经验加本单奖励回调一次。
    private void levelUp(int value) {
        if (guest == null || earned <= 0 || value != xp + earned) return;
        int old = tier();
        totalXp = Math.min(totalXp, Long.MAX_VALUE - earned) + earned;
        earned = 0;
        xp = Math.min(value, MAX_XP);
        account.putLong("TotalXp", totalXp);
        account.putInt("Xp", xp);
        if (old < tier()) {
            while (supplied < tier()) supply(++supplied);
            sync();
        }
    }

    private void sync() {
        if (guest.containerMenu == menu) guest.sendMerchantOffers(menu.containerId, offers, tier(), xp, true, true);
    }
}
