package cn.miststar;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** 星茧移栽用的六种固着生物、源孢材料和跨生态收购。 */
final class XinglanTrade extends NamedTrade {
    @Override CompoundTag account(ServerPlayer p) {
        var saved = p.getPersistentData().getCompound(ServerPlayer.PERSISTED_NBT_TAG);
        p.getPersistentData().put(ServerPlayer.PERSISTED_NBT_TAG, saved);
        var account = saved.getCompound("miststar_xinglan_trade");
        saved.put("miststar_xinglan_trade", account);
        return account;
    }

    @Override void onPurchase(ServerPlayer p, Item result) {
        // 原版结果槽完成扣款时，商品可能仍在光标或等待移入背包。
        if (Wallet.isCoin(result)) return;
        var key = Survey.source(BuiltInRegistries.ITEM.getKey(result));
        if (!key.isEmpty()) Survey.unlock(p, key);
    }

    @Override void supply(int tier) {
        Item white = Miststar.WHITE_COIN.get(), purple = Miststar.PURPLE_COIN.get();
        switch (tier) {
            case 1 -> {
                add("Indigo", item("indigo_mat_grass_harvest"), 8, new ItemStack(white, 2), 12, 2);
                add("Anchorgrass", item("anchorgrass_harvest"), 8, new ItemStack(white, 2), 12, 2);
                add("Sedge", white, 5, new ItemStack(item(DullSedge.ID)), 6, 2);
                add("Dusk", white, 6, new ItemStack(item(DuskCarpet.ID)), 6, 2);
            }
            case 2 -> {
                add("Feather", item("auk_feather"), 6, new ItemStack(white, 2), 12, 5);
                add("Magnet", white, 8, new ItemStack(item(ReactiveFlora.GRASS)), 6, 5);
                add("Watermoon", white, 10, new ItemStack(item(WatermoonMat.ID)), 6, 5);
            }
            case 3 -> {
                add("Resin", item("glimmerstripe_tree_resin"), 4, new ItemStack(white, 2), 8, 10);
                add("Highforest", white, 16, new ItemStack(item(Highforest.BUD)), 4, 10);
            }
            case 4 -> {
                add("Mist", item("charged_mist"), 2, new ItemStack(white, 5), 6, 15);
                add("Siphon", white, 24, new ItemStack(item(SiphonAlgae.ID)), 4, 15);
                add("Change", white, 64, new ItemStack(purple), 8, 0);
            }
            case 5 -> add("Spore", purple, 1, new ItemStack(item(OriginSpore.DROP)), 9, 15);
        }
    }
}
