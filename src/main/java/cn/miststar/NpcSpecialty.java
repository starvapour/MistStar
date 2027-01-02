package cn.miststar;

import java.util.Locale;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

enum NpcSpecialty {
    QIYUE_PRIEST(
            new Shelf(sell(3, "auk_feather", 3), sell(10, "stripe_carved_lamp", 2), sell(18, "shadow_fox_fur", 2)),
            new Shelf(sell(3, Items.PAPER, 8), sell(7, "dish_bloom_stone_basin", 1), sell(17, "petal_torch", 2)),
            buy("cloud_bloom_pollen", 6, 2), buy("silkbind_spider_silk", 6, 2)),
    QIYUE_FORAGER(
            new Shelf(sell(3, "honey_crisp", 4), sell(8, "hollow_vine_flower_fruit", 2), sell(20, "golden_nectar", 2)),
            new Shelf(sell(2, "line_leaf_grass", 8), sell(7, "cliff_shadow_tree_fiber", 3), enchanted(26, Items.IRON_AXE, Enchantments.EFFICIENCY, 4)),
            buy("indigo_mat_grass_rosette", 8, 2), buy("stone_fissure_moss_sprig", 6, 2)),
    QIYUE_SCOUT(
            new Shelf(sell(3, Items.PAPER, 8), sell(8, Items.COMPASS, 1), sell(16, Items.CLOCK, 1)),
            new Shelf(sell(3, Items.TORCH, 12), sell(10, "glowdance_resin_lamp", 2), sell(15, "bellhart_pillow", 1)),
            buy("furball_fur", 8, 2), buy("glimmerstripe_tree_resin", 4, 2)),
    QIYUE_SENTINEL(
            new Shelf(sell(4, "cooked_snowfield_furball", 4), sell(10, "snowdisc_hide_helmet", 1), sell(18, "thaw_caddy", 1)),
            new Shelf(sell(3, Items.ARROW, 12), sell(11, "arcbamboo_bow", 1), sell(16, Items.SPYGLASS, 1)),
            buy("snowfield_furball_meat", 6, 2), buy("snow_crystal_rabbit_snow_mucus", 4, 3)),
    HUNTER(
            new Shelf(sell(4, Items.LANTERN, 2), sell(8, Items.LEAD, 3), sell(16, Items.SPYGLASS, 1)),
            new Shelf(sell(3, Items.ARROW, 12), sell(7, "snowdisc_quadruped_cooked_meat", 3), enchanted(24, Items.BOW, Enchantments.POWER, 3)),
            buy("snowfield_furball_meat", 6, 2), buy("snow_crystal_rabbit_snow_mucus", 4, 3)),
    XIHAI_WANDERER(
            new Shelf(sell(3, Items.PAPER, 8), sell(8, Items.COMPASS, 1), sell(16, Items.SPYGLASS, 1)),
            new Shelf(sell(3, "cooked_whitestone_clam", 4), sell(6, "cooked_bipolar_eel", 4), sell(16, "bipolar_eel_bucket", 1)),
            buy("sea_salt_tree_crystals", 8, 2), buy("white_tower_coral_fragment", 4, 3)),
    XIHAI_MECHANIC(
            new Shelf(sell(4, Items.REDSTONE, 6), sell(12, Items.PISTON, 2), sell(14, Items.OBSERVER, 2)),
            new Shelf(sell(3, "glow_torch", 6), sell(8, "glow_post", 3), sell(22, "sea_carved_lamp", 3)),
            buy("silver_fiber", 6, 2), buy("sea_tree_silver_sac_fragment", 4, 2)),
    XIHAI_CONVOY(
            new Shelf(sell(3, "anchorgrass_stalk", 4), sell(8, "stone_mooring", 2), sell(14, "sea_boat", 1)),
            new Shelf(sell(3, "cooked_flamefish", 4), sell(6, "sea_tree", 6), potion(16, Potions.WATER_BREATHING)),
            buy("ribbonweed_strands", 10, 2), buy("flamefish", 8, 2)),
    XIHAI_ATTENDANT(
            new Shelf(sell(3, "auk_feather", 3), sell(8, Items.WRITABLE_BOOK, 1), sell(16, Items.LECTERN, 1)),
            new Shelf(sell(3, "glow_torch", 6), sell(7, "sea_carved_lamp", 1), sell(18, "thunderwood_inverted_chime", 1)),
            buy("white_tower_coral_fragment", 4, 3), buy("sea_salt_tree_crystals", 8, 2)),
    XINYU_RESIDENT(
            new Shelf(sell(3, Items.PAPER, 8), sell(7, "wind_tube_knot_tube", 2), sell(12, Items.NOTE_BLOCK, 2)),
            new Shelf(sell(4, Items.REDSTONE, 6), sell(7, Items.COPPER_INGOT, 6), sell(15, Items.REDSTONE_LAMP, 2)),
            buy("arcbamboo_culm", 8, 2), buy("indigo_mat_grass_rosette", 8, 2)),
    XINYU_FIELD(
            new Shelf(sell(3, Items.PAPER, 8), sell(6, Items.BOOK, 2), sell(16, Items.SPYGLASS, 1)),
            new Shelf(sell(3, Items.TORCH, 12), sell(8, Items.IRON_PICKAXE, 1), enchanted(24, Items.IRON_PICKAXE, Enchantments.UNBREAKING, 3)),
            buy("stone_fissure_moss_sprig", 6, 2), buy("cliff_shadow_tree_fiber", 6, 2)),
    XINYU_HOST(
            new Shelf(sell(2, "line_leaf_grass", 8), sell(4, "leaf_soup", 2), sell(15, "bellhart_pillow", 1)),
            new Shelf(sell(4, Items.STRING, 6), sell(6, Items.SHEARS, 1), enchanted(18, Items.SHEARS, Enchantments.UNBREAKING, 3)),
            buy("indigo_mat_grass_rosette", 8, 2), buy("silkbind_spider_silk", 6, 2)),
    XINYU_VOYAGER(
            new Shelf(sell(4, "cooked_white_auk", 4), sell(8, Items.COMPASS, 1), sell(16, "sea_salt_tree_boat", 1)),
            new Shelf(sell(3, Items.LADDER, 8), sell(8, Items.LEAD, 3), enchanted(24, Items.IRON_BOOTS, Enchantments.FEATHER_FALLING, 3)),
            buy("silver_bream_meat", 7, 2), buy("arcbamboo_culm", 8, 2)),
    HENGGUANG_TRAVELER(
            new Shelf(sell(2, "line_leaf_grass", 8), sell(6, "stripe_sapling", 3), sell(17, "petal_torch", 2)),
            new Shelf(sell(3, "honey_crisp", 4), sell(4, "leaf_soup", 2), sell(15, "bellhart_pillow", 1)),
            buy("arcbamboo_culm", 8, 2), buy("cracklefruit", 6, 2)),
    HENGGUANG_PHYSICIAN(
            new Shelf(sell(3, Items.GLASS_BOTTLE, 6), sell(4, "leaf_soup", 2), sell(24, "remedy_case", 1)),
            new Shelf(sell(3, "honey_crisp", 4), sell(8, "hollow_vine_flower_leaf_sap", 2), potion(18, Potions.LONG_REGENERATION)),
            buy("cloud_bloom_pollen", 6, 2), buy("silkbind_spider_silk", 6, 2)),
    HENGGUANG_GUIDE(
            new Shelf(sell(3, "cooked_leaper", 4), sell(8, "stone_mooring", 2), sell(16, "rain_canopy_tree_boat", 1)),
            new Shelf(sell(3, "honey_crisp", 4), sell(8, Items.COMPASS, 1), sell(16, Items.SPYGLASS, 1)),
            buy("hollow_vine_flower_leaf", 6, 2), buy("cracklefruit_spice", 5, 3)),
    CITY_CHEF_XIHAI(
            new Shelf(sell(6, "feast_shore_broth", 1), sell(13, "feast_eel_clam_pot", 1), sell(21, "feast_glazed_eel", 1)),
            new Shelf(sell(6, "feast_reef_fritters", 1), sell(11, "feast_striped_parcels", 1), sell(21, "feast_chaff_dumplings", 1)),
            buy("whitestone_clam_meat", 6, 2), buy("bipolar_eel_meat", 6, 2)),
    CITY_CHEF_QIYUE(
            new Shelf(sell(6, "feast_cream_caps", 1), sell(12, "feast_violet_braise", 1), sell(22, "feast_violet_venison", 1)),
            new Shelf(sell(6, "feast_cap_buns", 1), sell(12, "feast_stonehide_patties", 1), sell(21, "feast_snow_clouds", 1)),
            buy("bellhart", 6, 2), buy("snowfield_furball_meat", 6, 2)),
    CITY_CHEF_XINYU(
            new Shelf(sell(6, "feast_striped_parcels", 1), sell(11, "feast_bream_pillows", 1), sell(21, "feast_river_chowder", 1)),
            new Shelf(sell(6, "feast_auk_roll", 1), sell(12, "feast_auk_stew", 1), sell(21, "feast_snow_clouds", 1)),
            buy("silver_bream_meat", 7, 2), buy("white_auk", 6, 2)),
    CITY_CHEF_HENGGUANG(
            new Shelf(sell(6, "feast_honey_gourd", 1), sell(11, "feast_berry_blossoms", 1), sell(21, "feast_snow_clouds", 1)),
            new Shelf(sell(6, "feast_cream_caps", 1), sell(12, "feast_violet_braise", 1), sell(22, "feast_violet_venison", 1)),
            buy("rain_canopy_nectar", 6, 2), buy("irrigator_violet_berry", 6, 2)),
    CITY_TEACHER(
            new Shelf(sell(3, "auk_feather", 3), sell(8, "line_leaf_ink_bottle", 2), sell(14, Items.BOOKSHELF, 2)),
            new Shelf(sell(4, "sea_tree", 4), sell(8, Items.COMPASS, 1), sell(16, Items.SPYGLASS, 1)),
            buy("silver_fiber", 6, 2), buy("ribbonweed_strands", 10, 2)),
    CITY_ENGINEER(
            new Shelf(sell(4, Items.REDSTONE, 6), sell(12, Items.STICKY_PISTON, 1), sell(16, Items.DROPPER, 3)),
            new Shelf(sell(3, Items.REDSTONE_TORCH, 4), sell(7, Items.REPEATER, 2), sell(15, Items.COMPARATOR, 3)),
            buy("anchorgrass_stalk", 8, 2), buy("sea_tree_silver_sac_fragment", 4, 2)),
    CITY_SCHOLAR(
            new Shelf(sell(3, Items.GLASS_BOTTLE, 6), sell(8, Items.WRITABLE_BOOK, 1), potion(16, Potions.WATER_BREATHING)),
            new Shelf(sell(3, Items.PAPER, 8), sell(8, "glow_post", 3), sell(20, Items.SEA_LANTERN, 2)),
            buy("silver_fiber", 6, 2), buy("sea_salt_tree_crystals", 8, 2)),
    CITY_PILGRIM(
            new Shelf(sell(2, "line_leaf_grass", 8), sell(7, "dish_bloom_stone_basin", 1), sell(17, "petal_torch", 2)),
            new Shelf(sell(3, Items.TORCH, 12), sell(8, Items.COMPASS, 1), sell(15, "bellhart_pillow", 1)),
            buy("moonprayer_tree_leaf", 6, 2), buy("cloud_bloom_pollen", 6, 2)),
    CITY_TAILOR(
            new Shelf(sell(4, "furball_hide", 2), sell(9, "furball_hide_helmet", 1), sell(16, "furball_hide_chestplate", 1)),
            new Shelf(sell(3, "snowfield_furball_tuft", 4), sell(10, "snowdisc_hide_helmet", 1), sell(16, "sunback_winter_cloak", 1)),
            buy("cliff_shadow_tree_fiber", 6, 2), buy("silkbind_spider_silk", 6, 2)),
    CITY_INNKEEPER(
            new Shelf(sell(3, "honey_crisp", 4), sell(8, "cooked_sunback", 5), sell(14, Items.CAKE, 1)),
            new Shelf(sell(3, "cooked_leaper", 4), sell(7, "leaper_chowder", 3), sell(20, "golden_nectar", 2)),
            buy("furball_meat", 6, 2), buy("cracklefruit_spice", 5, 3)),
    CITY_SHIPWRIGHT(
            new Shelf(sell(4, "sea_tree", 4), sell(8, "stone_mooring", 2), sell(16, "sea_salt_tree_boat", 1)),
            new Shelf(sell(4, "stripe_log", 4), sell(8, Items.LEAD, 3), sell(16, "common_moonprayer_tree_boat", 1)),
            buy("anchorgrass_stalk", 8, 2), buy("sea_salt_tree_crystals", 8, 2)),
    CITY_TRADER(
            new Shelf(sell(3, "honey_crisp", 4), sell(8, Items.COMPASS, 1), sell(16, Items.SPYGLASS, 1)),
            new Shelf(sell(3, "dried_anchorgrass", 6), sell(6, "cooked_silver_bream", 4), sell(14, "sea_boat", 1)),
            buy("arcbamboo_culm", 8, 2), buy("white_tower_coral_fragment", 4, 3)),
    CITY_FISHER(
            new Shelf(sell(3, "cooked_leaper", 4), sell(8, "leaper_bucket", 1), enchanted(24, Items.FISHING_ROD, Enchantments.LUCK_OF_THE_SEA, 2)),
            new Shelf(sell(3, "cooked_whitestone_clam", 4), sell(9, "ridgeback_fish_bucket", 1), sell(16, "bipolar_eel_bucket", 1)),
            buy("anchorgrass_stalk", 8, 2), buy("silver_fiber", 6, 2)),
    CITY_RESEARCHER(
            new Shelf(sell(3, Items.PAPER, 8), sell(8, "line_leaf_ink_bottle", 2), sell(16, Items.CLOCK, 1)),
            new Shelf(sell(3, Items.TORCH, 12), sell(8, Items.IRON_PICKAXE, 1), enchanted(26, Items.IRON_PICKAXE, Enchantments.EFFICIENCY, 4)),
            buy("auk_feather", 6, 2), buy("stone_fissure_moss_sprig", 6, 2)),
    CITY_HUNTER(
            new Shelf(sell(4, Items.STRING, 6), sell(8, Items.LEAD, 3), sell(20, "bounce_sling", 1)),
            new Shelf(sell(3, Items.ARROW, 12), sell(11, "arcbamboo_bow", 1), sell(14, "silkbind_arrow", 8)),
            buy("silkbind_spider_silk", 6, 2), buy("auk_feather", 6, 2)),
    CITY_MACHINIST(
            new Shelf(sell(4, Items.RAIL, 12), sell(10, Items.HOPPER, 1), sell(18, Items.POWERED_RAIL, 6)),
            new Shelf(sell(2, Items.LEVER, 4), sell(7, Items.TRIPWIRE_HOOK, 6), sell(16, Items.DISPENSER, 2)),
            buy("arcbamboo_culm", 8, 2), buy("glimmerstripe_tree_resin", 4, 2)),
    CITY_BOTANIST(
            new Shelf(sell(3, "stripe_sapling", 2), sell(8, "dawn_mist_tree_sapling", 2), sell(16, "dream_pollen_tree_sapling", 1)),
            new Shelf(sell(2, "line_leaf_grass", 8), sell(6, "indigo_mat_grass", 4), sell(17, "petal_torch", 2)),
            buy("indigo_mat_grass_rosette", 8, 2), buy("stone_fissure_moss_sprig", 6, 2)),
    QIYUE_APPRENTICE(
            new Shelf(sell(3, Items.PAPER, 8), sell(8, Items.WRITABLE_BOOK, 1), null),
            new Shelf(sell(3, Items.TORCH, 12), sell(8, Items.COMPASS, 1), null)),
    HENGGUANG_CHILD(
            new Shelf(sell(2, "syrup_pie", 2), null, null),
            new Shelf(sell(2, "line_leaf_grass", 4), null, null));

    private interface Trade {
        void add(NpcTrades table);
    }

    private record Shelf(Trade first, Trade third, Trade fifth) {}

    private final Shelf first, second;
    private final Trade[] purchases;

    NpcSpecialty(Shelf first, Shelf second, Trade... purchases) {
        this.first = first;
        this.second = second;
        this.purchases = purchases;
    }

    static String key(LanxingNpc npc) {
        if (!npc.cityJob().isEmpty()) return "city_" + npc.cityJob();
        return npc.landmark() == Landmark.LODGE ? "hunter" : npc.role().id;
    }

    static Component title(String key) {
        if (key.startsWith("city_")) return Component.translatable("npc.miststar.city." + key.substring(5) + ".title");
        if (key.equals("hunter")) return Component.translatable("npc.miststar.hunter.title");
        return Component.translatable("entity.miststar." + key);
    }

    static Component heading(LanxingNpc npc) {
        if (Bank.isClerk(npc) || SeaAngler.is(npc)) return npc.getDisplayName();
        String prefix = "npc.miststar.specialty." + key(npc) + ".";
        Component name = npc.hasCustomName() ? npc.getDisplayName() : Component.translatable(prefix + "title");
        return Component.translatable("npc.miststar.specialty.shop", name, Component.translatable(prefix + npc.ledger.branch));
    }

    static int maxTier(NpcRole role) {
        return switch (role) {
            case HENGGUANG_CHILD -> 2;
            case QIYUE_APPRENTICE -> 3;
            default -> 5;
        };
    }

    // 只在建账时查看附近同职商人的已选方向，不触发他们备货或加载区块
    static int choose(LanxingNpc npc, ServerLevel level) {
        int balance = 0;
        if (npc.isAddedToLevel() && npc.homePos() != null) {
            String job = key(npc);
            for (var other : level.getEntitiesOfClass(LanxingNpc.class, npc.getBoundingBox().inflate(96, 32, 96))) {
                if (other == npc || other.homePos() == null || other.ledger.branch == 0 || !other.isAlive()
                        || !job.equals(key(other))) continue;
                balance += other.ledger.branch == 1 ? 1 : -1;
            }
        }
        if (balance != 0) return balance < 0 ? 1 : 2;
        return npc.getRandom().nextBoolean() ? 1 : 2;
    }

    static void append(NpcTrades table, LanxingNpc npc, int tier) {
        var job = valueOf(key(npc).toUpperCase(Locale.ROOT));
        Shelf shelf = npc.ledger.branch == 1 ? job.first : job.second;
        Trade trade = switch (tier) {
            case 1 -> shelf.first;
            case 2 -> job.purchases.length == 0 ? null : job.purchases[npc.getRandom().nextInt(job.purchases.length)];
            case 3 -> shelf.third;
            case 5 -> shelf.fifth;
            default -> null;
        };
        // 高原聚落二级已有风管结，保留原有特产并在三级补另一种乐器
        if (tier == 3 && job == XINYU_RESIDENT && shelf == job.first && npc.landmark() == Landmark.HIGHLAND)
            table.sell(12, Items.JUKEBOX, 1);
        else if (trade != null) trade.add(table);
    }

    private static Trade buy(String id, int count, int price) {
        return table -> table.buy(NpcTrades.local(id), count, price);
    }

    private static Trade sell(int price, String id, int count) {
        return table -> table.sell(price, NpcTrades.local(id), count);
    }

    private static Trade sell(int price, Item item, int count) {
        return table -> table.sell(price, item, count);
    }

    private static Trade enchanted(int price, Item item, ResourceKey<Enchantment> enchantment, int level) {
        return table -> table.sell(price, table.enchant(new ItemStack(item), enchantment, level));
    }

    private static Trade potion(int price, Holder<Potion> potion) {
        return table -> table.sell(price, PotionContents.createItemStack(Items.POTION, potion));
    }
}
