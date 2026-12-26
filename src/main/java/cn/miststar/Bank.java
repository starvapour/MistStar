package cn.miststar;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

// 四族柜台独立成长，共用同一份汇率和个人远程开户记录。
final class Bank {
    static final String KEY = "bank";
    static final String ENTRY = "union_bank";
    static final String OUTPOST = "bank_outpost";
    static final String SIGN_ZH = "岚星联合银行";
    static final String SIGN_EN = "Mist Star Bank";
    static final java.util.List<String> CLERKS = java.util.List.of(
            "banker_qiyue", "banker_xihai", "banker_xinyu", "banker_hengguang");
    static final int MAX_XP = 250;

    private Bank() {}

    static boolean isClerk(LanxingNpc npc) {
        return CLERKS.contains(npc.cityJob());
    }

    static Component title() {
        return Component.translatable("mail.miststar.merchant.bank");
    }

    static MerchantOffers offers() { return offers(10); }
    static MerchantOffers remoteOffers() { return offers(0); }

    private static MerchantOffers offers(int xp) {
        var offers = new MerchantOffers();
        var white = Miststar.WHITE_COIN.get();
        var blue = Miststar.BLUE_COIN.get();
        var purple = Miststar.PURPLE_COIN.get();
        pair(offers, Items.EMERALD, 1, white, 5, xp);
        pair(offers, Items.EMERALD, 1, blue, 6, xp);
        pair(offers, white, 5, blue, 6, xp);
        pair(offers, white, 64, purple, 1, xp);
        pair(offers, purple, 16, Miststar.RED_COIN.get(), 1, xp);
        return offers;
    }

    private static void pair(MerchantOffers offers, Item a, int n, Item b, int m, int xp) {
        offers.add(rate(a, n, b, m, xp));
        offers.add(rate(b, m, a, n, xp));
    }

    private static MerchantOffer rate(Item from, int n, Item to, int m, int xp) {
        // 客户端会独立预测库存。柜台只计职业经验，玩家不获得经验球。
        return new MerchantOffer(new ItemCost(from, n), new ItemStack(to, m), Integer.MAX_VALUE, xp, 0F) {
            @Override public boolean shouldRewardExp() { return false; }
        };
    }
}
