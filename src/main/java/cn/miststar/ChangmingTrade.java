package cn.miststar;

import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;

final class ChangmingTrade extends NamedTrade {
    @Override CompoundTag account(ServerPlayer p) {
        var memory = StarMail.changmingMemory(p);
        var account = memory.getCompound("Trade");
        memory.put("Trade", account);
        return account;
    }

    @Override void supply(int tier) {
        Item white = Miststar.WHITE_COIN.get(), purple = Miststar.PURPLE_COIN.get();
        switch (tier) {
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
                add("TravelLamp", white, 10, new ItemStack(item("glowdance_resin_lamp")), 6, 10);
            }
            case 4 -> {
                add("Spyglass", white, 18, new ItemStack(Items.SPYGLASS), 4, 15);
                add("Tree", white, 12, new ItemStack(item("longlight_tree_living_sapling")), 4, 15);
                add("Change", white, 64, new ItemStack(purple), 8, 0);
                add("Pillow", white, 15, new ItemStack(item("bellhart_pillow")), 4, 15);
            }
            case 5 -> {
                add("Tether", purple, 2, new ItemStack(item("hengguang_silk_tether")), 2, 15);
                add("Model", new MerchantOffer(new ItemCost(purple, 2), Optional.of(new ItemCost(item("glowdance_resin_lamp"))),
                        new ItemStack(Figurines.changming()), 1, 15, 0F));
            }
        }
    }

    @Override void onPurchase(ServerPlayer p, Item result) {
        if (result == Figurines.changming()) p.sendSystemMessage(Component.translatable("npc.miststar.changming.keepsake"));
    }
}
