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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

/** 原版快捷交易会将 Merchant 转为实体，由分身本人提供菜单。进度、库存和计时均属于来访者。 */
interface ChangmingTrade extends Merchant {
    int PERIOD = 24000;
    Session tradeSession();

    static boolean open(Changming avatar, ServerPlayer p) {
        if (!avatar.formal() || !available(avatar, p) || p.containerMenu != p.inventoryMenu) return false;
        var s = avatar.tradeSession();
        if (s.guest != null) {
            p.displayClientMessage(Component.translatable("npc.miststar.changming.trade_busy"), true);
            return false;
        }
        avatar.setTradingPlayer(p);
        avatar.openTradingScreen(p, avatar.getDisplayName(), s.tier());
        if (p.containerMenu instanceof MerchantMenu menu) {
            s.menu = menu;
            return true;
        }
        avatar.setTradingPlayer(null);
        return false;
    }

    private static boolean available(Changming avatar, ServerPlayer p) {
        return avatar.isAlive() && !avatar.inCombat() && p.isAlive() && !p.isSpectator()
                && p.level() == avatar.level() && avatar.distanceToSqr(p) <= 64;
    }

    static void check(Changming avatar) {
        var s = avatar.tradeSession();
        if (s.guest != null && (s.guest.containerMenu != s.menu || !available(avatar, s.guest))) close(avatar);
    }

    static void close(Changming avatar) {
        var s = avatar.tradeSession();
        if (s.guest == null) return;
        if (s.guest.containerMenu == s.menu) s.guest.closeContainer();
        avatar.setTradingPlayer(null);
    }

    final class Session {
        private ServerPlayer guest;
        private MerchantMenu menu;
        private CompoundTag account;
        private MerchantOffers offers = new MerchantOffers();
        private final List<String> stock = new ArrayList<>();
        private int xp, supplied, earned;

        int tier() { return xp < 10 ? 1 : xp < 70 ? 2 : xp < 150 ? 3 : xp < 250 ? 4 : 5; }

        void select(Player player) {
            menu = null;
            guest = player instanceof ServerPlayer p ? p : null;
            offers = new MerchantOffers();
            stock.clear();
            account = null;
            xp = supplied = earned = 0;
            if (guest == null) return;
            var memory = StarMail.changmingMemory(guest);
            account = memory.getCompound("Trade");
            memory.put("Trade", account);
            xp = Math.clamp(account.getInt("Xp"), 0, 250);
            supply();
        }

        private static Item item(String id) {
            return BuiltInRegistries.ITEM.getOptional(Cocoon.id(id)).orElseThrow();
        }

        private void supply() {
            Item white = Miststar.WHITE_COIN.get(), purple = Miststar.PURPLE_COIN.get();
            while (supplied < tier()) switch (++supplied) {
                case 1 -> {
                    add("Light", item("luminous_colony_powder"), 6, new ItemStack(white, 2), 12, 2);
                    add("Pollen", item("cloud_bloom_pollen"), 6, new ItemStack(white, 2), 12, 2);
                    add("Crisp", white, 3, new ItemStack(item("honey_crisp"), 4), 8, 2);
                }
                case 2 -> {
                    add("Silk", item("silver_fiber"), 5, new ItemStack(white, 3), 12, 5);
                    add("Compass", white, 7, new ItemStack(Items.COMPASS), 6, 5);
                    add("Books", white, 5, new ItemStack(Items.BOOK, 2), 8, 5);
                }
                case 3 -> {
                    add("Lamp", white, 10, new ItemStack(item("sea_carved_lamp")), 8, 10);
                    add("Vision", white, 18, PotionContents.createItemStack(Items.POTION, Potions.LONG_NIGHT_VISION), 4, 10);
                }
                case 4 -> {
                    add("Spyglass", white, 18, new ItemStack(Items.SPYGLASS), 4, 15);
                    add("Tree", white, 12, new ItemStack(item("longlight_tree_living_sapling")), 4, 15);
                    add("Change", white, 64, new ItemStack(purple), 8, 0);
                }
                case 5 -> {
                    add("Tether", purple, 2, new ItemStack(item("hengguang_silk_tether")), 2, 0);
                    add("Model", new MerchantOffer(new ItemCost(purple, 2), Optional.of(new ItemCost(item("glowdance_resin_lamp"))),
                            new ItemStack(Figurines.changming()), 1, 0, 0F));
                }
            }
        }

        private void add(String key, Item payment, int amount, ItemStack result, int max, int reward) {
            add(key, new MerchantOffer(new ItemCost(payment, amount), Optional.empty(), result, max, reward, 0F));
        }

        private void add(String key, MerchantOffer offer) {
            CompoundTag row = account.getCompound(key);
            if (guest.level().getGameTime() < row.getLong("Until")) {
                int uses = Math.min(row.getInt("Uses"), offer.getMaxUses());
                for (int i = 0; i < uses; i++) offer.increaseUses();
            }
            offers.add(offer);
            stock.add(key);
        }

        void paid(MerchantOffer offer) {
            int index = offers.indexOf(offer);
            if (index < 0 || index >= stock.size() || guest == null) return;
            String key = stock.get(index);
            CompoundTag row = account.getCompound(key);
            long now = guest.level().getGameTime();
            if (now >= row.getLong("Until")) {
                row.putLong("Until", now + PERIOD);
                row.putInt("Uses", 0);
                offer.resetUses();
            }
            offer.increaseUses();
            row.putInt("Uses", offer.getUses());
            account.put(key, row);
            earned = offer.getXp();
            if (earned > 0) ExperienceOrb.award(guest.serverLevel(), guest.position(), 3);
            if (key.equals("Model")) guest.sendSystemMessage(Component.translatable("npc.miststar.changming.keepsake"));
        }

        void levelUp(int value) {
            if (guest == null || earned <= 0 || value != xp + earned) return;
            earned = 0;
            int old = tier();
            xp = Math.min(value, 250);
            account.putInt("Xp", xp);
            if (old < tier()) {
                supply();
                if (guest.containerMenu == menu) guest.sendMerchantOffers(menu.containerId, offers, tier(), xp, true, true);
            }
        }
    }

    @Override default void setTradingPlayer(Player player) { tradeSession().select(player); }
    @Override default Player getTradingPlayer() { return tradeSession().guest; }
    @Override default MerchantOffers getOffers() { return tradeSession().offers; }
    @Override default void overrideOffers(MerchantOffers offers) { tradeSession().offers = offers; }
    @Override default void notifyTrade(MerchantOffer offer) { tradeSession().paid(offer); }
    @Override default void notifyTradeUpdated(ItemStack stack) {}
    @Override default int getVillagerXp() { return tradeSession().xp; }
    @Override default void overrideXp(int value) { tradeSession().levelUp(value); }
    @Override default boolean canRestock() { return true; }
    @Override default boolean showProgressBar() { return true; }
    @Override default SoundEvent getNotifyTradeSound() { return SoundEvents.AMETHYST_BLOCK_CHIME; }
    @Override default boolean isClientSide() { return ((Changming)this).level().isClientSide; }
}
