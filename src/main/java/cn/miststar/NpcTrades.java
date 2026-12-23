package cn.miststar;

import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.server.level.ServerLevel;

final class NpcTrades {
    private static final Item WHITE = Miststar.WHITE_COIN.get(), BLUE = Miststar.BLUE_COIN.get();
    private static final Item PURPLE = Miststar.PURPLE_COIN.get(), RED = Miststar.RED_COIN.get();
    private final MerchantOffers offers;
    private final int tier;
    private final ServerLevel level;
    private final Item currency;

    private NpcTrades(NpcRole role, int tier, MerchantOffers offers, ServerLevel level) {
        this.offers = offers;
        this.level = level;
        this.tier = tier;
        currency = role.id.startsWith("xihai_") ? BLUE : WHITE;
    }

    static void append(LanxingNpc npc, int tier, MerchantOffers offers, ServerLevel level, boolean unlock) {
        NpcTrades table = new NpcTrades(npc.role(), tier, offers, level);
        if (unlock) table.regular(npc);
        NpcSpecialty.append(table, npc, tier);
    }

    private void regular(LanxingNpc npc) {
        NpcRole role = npc.role();
        if (tier == 1 && !role.young()) pair(Items.EMERALD, 1, currency, currency == BLUE ? 6 : 5);
        if (!npc.cityJob().isEmpty()) {
            city(npc.cityJob());
            return;
        }
        addTier(role, npc.landmark());
        if (tier == 5 && !role.young()) {
            appendMasterExtras(role, offers, level);
            inscriptions(role);
        }
    }

    // 城内职业共用账本、货币与等级库存，按职业独立配货以免叠入野外同族的专属商品
    private void city(String job) {
        switch (job) {
            case "teacher" -> {
                switch (tier) {
                    case 1 -> { buy(local("anchorgrass_harvest"), 8, 2); sell(3, Items.PAPER, 6); }
                    case 2 -> sell(5, Items.BOOK, 2);
                    case 3 -> sell(8, Items.WRITABLE_BOOK, 1);
                    case 4 -> sell(16, Items.LECTERN, 1);
                    case 5 -> book(BLUE, 28, Enchantments.RESPIRATION, 2, Enchantments.AQUA_AFFINITY, 1);
                }
            }
            case "engineer" -> {
                switch (tier) {
                    case 1 -> { buy(local("resin_grass_resin"), 5, 2); sell(3, local("glow_torch"), 6); }
                    case 2 -> sell(6, Items.COPPER_INGOT, 4);
                    case 3 -> sell(9, local("glow_post"), 3);
                    case 4 -> sell(14, Items.PISTON, 2);
                    case 5 -> sell(22, Items.COPPER_BULB, 4);
                }
            }
            case "scholar" -> {
                switch (tier) {
                    case 1 -> { buy(local("white_tower_coral_fragment"), 4, 3); sell(3, local("luminous_colony_powder"), 4); }
                    case 2 -> sell(5, local("luminous_colony_harvest"), 3);
                    case 3 -> sell(10, local("sea_carved_lamp"), 1);
                    case 4 -> sell(16, Items.SPYGLASS, 1);
                    case 5 -> sell(22, PotionContents.createItemStack(Items.POTION, Potions.LONG_NIGHT_VISION));
                }
            }
            case "pilgrim" -> {
                switch (tier) {
                    case 1 -> { buy(local("stone_fissure_moss_sprig"), 8, 2); sell(3, local("honey_crisp"), 4); }
                    case 2 -> sell(5, local("common_moonprayer_tree_seed"), 2);
                    case 3 -> sell(8, local("moonprayer_tree_cured_resin"), 2);
                    case 4 -> sell(16, local("glowdance_resin_lamp"), 2);
                    case 5 -> sell(24, local("shadow_fox_ceremonial_garment"), 1);
                }
            }
            case "tailor" -> {
                switch (tier) {
                    case 1 -> { buy(local("furball_fur"), 8, 2); sell(4, Items.STRING, 6); }
                    case 2 -> sell(6, Items.SHEARS, 1);
                    case 3 -> sell(12, local("heartbind_inner_vine_garment"), 1);
                    case 4 -> sell(18, local("prismatic_furball_fur"), 3);
                    case 5 -> sell(26, local("prismatic_towel"), 1);
                }
            }
            case "innkeeper" -> {
                switch (tier) {
                    case 1 -> { buy(local("bellhart"), 6, 2); sell(3, local("leaf_soup"), 1); }
                    case 2 -> sell(5, local("syrup_pie"), 3);
                    case 3 -> sell(8, local("cooked_bellhart"), 5);
                    case 4 -> sell(15, local("bellhart_pillow"), 1);
                    case 5 -> sell(22, local("golden_confection"), 3);
                }
            }
            case "shipwright" -> {
                switch (tier) {
                    case 1 -> { buy(local("arcbamboo_harvest"), 8, 2); sell(4, local("silver_fiber"), 3); }
                    case 2 -> sell(6, local("resin_grass_resin"), 3);
                    case 3 -> sell(10, local("stripe_boat"), 1);
                    case 4 -> sell(16, local("sea_boat"), 1);
                    case 5 -> sell(24, local("forgewire_arcbamboo_raft"), 1);
                }
            }
            case "trader" -> {
                switch (tier) {
                    case 1 -> { buy(local("sea_salt_tree_crystals"), 8, 2); sell(3, local("cooked_whitestone_clam"), 4); }
                    case 2 -> pair(WHITE, 5, BLUE, 6);
                    case 3 -> sell(9, Items.LEAD, 3);
                    case 4 -> pair(WHITE, 64, PURPLE, 1);
                    case 5 -> sell(18, Items.NAME_TAG, 1);
                }
            }
            case "fisher" -> {
                switch (tier) {
                    case 1 -> { buy(local("silver_bream_meat"), 7, 2); sell(3, local("cooked_flamefish"), 4); }
                    case 2 -> sell(5, local("cooked_silver_bream"), 4);
                    case 3 -> sell(8, local("flamefish_bucket"), 1);
                    case 4 -> sell(14, enchant(new ItemStack(Items.FISHING_ROD), Enchantments.LURE, 2));
                    case 5 -> book(WHITE, 26, Enchantments.LURE, 3, Enchantments.LUCK_OF_THE_SEA, 3);
                }
            }
            case "researcher" -> {
                switch (tier) {
                    case 1 -> { buy(local("trident_crab_shell_fragment"), 3, 5); sell(4, Items.BRUSH, 1); }
                    case 2 -> sell(8, Items.WRITABLE_BOOK, 2);
                    case 3 -> sell(16, Items.SPYGLASS, 1);
                    case 4 -> sell(18, local("charged_mist"), 2);
                    case 5 -> book(WHITE, 32, Enchantments.SILK_TOUCH, 1, Enchantments.FORTUNE, 2);
                }
            }
            case "hunter" -> {
                switch (tier) {
                    case 1 -> { buy(local("bone_ant_nest_aggregate"), 8, 2); sell(3, local("bellhart"), 2); sell(4, local("furball_hide"), 2); }
                    case 2 -> sell(7, local("bellhart_leather"), 2);
                    case 3 -> sell(10, local(FlightGear.MEMBRANE), 1);
                    case 4 -> sell(16, local("qiyue_longbow"), 1);
                    case 5 -> book(WHITE, 28, Enchantments.POWER, 3, Enchantments.PUNCH, 2);
                }
            }
            case "machinist" -> {
                switch (tier) {
                    case 1 -> { buy(Items.COPPER_INGOT, 7, 2); sell(4, Items.REDSTONE, 6); }
                    case 2 -> sell(6, Items.REPEATER, 2);
                    case 3 -> sell(10, Items.COMPARATOR, 2);
                    case 4 -> sell(14, Items.OBSERVER, 2);
                    case 5 -> sell(22, local("thunderwood_inverted_chime"), 1);
                }
            }
            case "botanist" -> {
                switch (tier) {
                    case 1 -> { buy(local("cloud_bloom_pollen"), 6, 2); sell(4, local("dish_bloom_stone_basin"), 1); }
                    case 2 -> sell(6, local("cloud_bloom_indigo_planter"), 1);
                    case 3 -> sell(10, local("rain_canopy_nectar"), 3);
                    case 4 -> sell(16, local("dream_pollen_tree_pollen"), 2);
                    case 5 -> sell(24, local("golden_nectar"), 2);
                }
            }
            default -> throw new IllegalArgumentException(job);
        }
    }

    // 五阶限定追加口
    private static void appendMasterExtras(NpcRole role, MerchantOffers offers, ServerLevel level) {
        switch (role) {
            case XIHAI_WANDERER, XIHAI_ATTENDANT, QIYUE_PRIEST, XINYU_RESIDENT, XINYU_HOST,
                    HENGGUANG_TRAVELER, HENGGUANG_PHYSICIAN ->
                new NpcTrades(role, 5, offers, level).special(PURPLE, 2, 0, "figurine_race_" + role.race);
        }
    }

    static boolean exchange(MerchantOffer offer) {
        Item item = offer.getBaseCostA().getItem();
        return money(offer.getResult().getItem()) && (money(item)
                || BuiltInRegistries.ITEM.getKey(item).getPath().startsWith(HeartwoodCoin.BASE));
    }

    private static boolean money(Item item) {
        return item == WHITE || item == BLUE || item == PURPLE || item == RED || item == Items.EMERALD;
    }

    static Item local(String id) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath("miststar", id))
                .orElseThrow(() -> new IllegalArgumentException(id));
    }

    private void add(ItemCost cost, Optional<ItemCost> extra, ItemStack result, int stock) {
        // 整批交付汤、墨瓶等单件物品时只调整该批次的堆叠上限
        if (result.getCount() > result.getMaxStackSize()) result.set(DataComponents.MAX_STACK_SIZE, result.getCount());
        int xp = switch (tier) {
            case 1 -> 2;
            case 2 -> 5;
            case 3 -> 10;
            case 4 -> 15;
            default -> 30;
        };
        offers.add(new MerchantOffer(cost, extra, result, stock, xp, 0F));
    }

    private void convert(Item from, int count, Item to, int amount) {
        add(new ItemCost(from, count), Optional.empty(), new ItemStack(to, amount), 16);
    }

    private void pair(Item a, int count, Item b, int amount) {
        convert(a, count, b, amount);
        convert(b, amount, a, count);
    }

    void buy(Item item, int count, int price) {
        // 两瓶墨水分占原版商人两个输入栏
        if (item == local(WritingDesk.INK)) {
            add(new ItemCost(item), Optional.of(new ItemCost(item)), new ItemStack(currency, price), 12);
        } else add(new ItemCost(item, count), Optional.empty(), new ItemStack(currency, price), 12);
    }

    void sell(int price, Item item, int count) {
        sell(price, new ItemStack(item, count));
    }

    void sell(int price, ItemStack result) {
        add(new ItemCost(currency, price), Optional.empty(), result, tier >= 4 ? 4 : 8);
    }

    private void special(Item coin, int count, int supplement, String id) {
        add(new ItemCost(coin, count), supplement == 0 ? Optional.empty() : Optional.of(new ItemCost(currency, supplement)),
                new ItemStack(local(id)), 2);
    }

    ItemStack enchant(ItemStack stack, ResourceKey<Enchantment> key, int level) {
        var registry = this.level.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        stack.enchant(registry.getHolderOrThrow(key), level);
        return stack;
    }

    private void book(Item coin, int price, ResourceKey<Enchantment> a, int first, ResourceKey<Enchantment> b, int second) {
        boolean pick = level.random.nextBoolean();
        ItemStack book = enchant(new ItemStack(Items.ENCHANTED_BOOK), pick ? a : b, pick ? first : second);
        add(new ItemCost(coin, price), Optional.of(new ItemCost(Items.BOOK)), book, 2);
    }

    private static ResourceKey<Enchantment> inscription(String id) {
        return ResourceKey.create(Registries.ENCHANTMENT, Cocoon.id(id));
    }

    private void inscriptions(NpcRole role) {
        // 五阶职员各增加一格主题书，沿用书本加货币的交易方式
        switch (role) {
            case QIYUE_PRIEST -> book(PURPLE, 1, inscription("night_ward"), 2, inscription("mercy_edge"), 1);
            case QIYUE_SENTINEL -> book(WHITE, 36, inscription("warm_vein"), 1, inscription("land_bane"), 3);
            case XIHAI_MECHANIC -> book(BLUE, 42, inscription("arc_grounding"), 1, inscription("sea_bane"), 3);
            case XINYU_VOYAGER -> book(WHITE, 36, inscription("wind_glide"), 2, inscription("sky_bane"), 3);
            case XINYU_FIELD -> book(WHITE, 36, inscription("swift_volley"), 2, inscription("shell_breaker"), 2);
            case HENGGUANG_GUIDE -> book(WHITE, 36, inscription("cosmos_bane"), 3, inscription("mercy_edge"), 1);
        }
    }

    // 特产随定居点和职业解锁，巡旅者或其他聚落的同职业居民沿用原货单
    private void addTier(NpcRole role, Landmark landmark) {
        switch (role) {
            case XIHAI_WANDERER -> {
                switch (tier) {
                    case 1 -> {
                        buy(local("silver_fiber"), 6, 2);
                        buy(local("flamefish"), 8, 2);
                        sell(2, local("glow_torch"), 4);
                        if (landmark == Landmark.TIDE) sell(3, local("anchorgrass_harvest"), 4);
                    }
                    case 2 -> {
                        convert(WHITE, 5, BLUE, 6);
                        buy(local("ribbonweed_harvest"), 10, 2);
                        sell(4, local("sea_sapling"), 2);
                        sell(4, local("glow_post"), 2);
                        if (landmark == Landmark.TIDE) sell(5, local("bipolar_eel_small_bones"), 2);
                    }
                    case 3 -> {
                        convert(BLUE, 6, WHITE, 5);
                        sell(8, local("flamefish_bucket"), 1);
                        sell(6, local("sea_carved_lamp"), 1);
                    }
                    case 4 -> {
                        sell(12, local("silver_sac"), 2);
                        sell(14, local("sea_boat"), 1);
                    }
                    case 5 -> {
                        sell(24, PotionContents.createItemStack(Items.POTION, Potions.LONG_WATER_BREATHING));
                        sell(20, Items.SEA_LANTERN, 2);
                    }
                }
            }
            case XIHAI_MECHANIC -> {
                switch (tier) {
                    case 1 -> {
                        buy(local("resin_grass_resin"), 4, 2);
                        buy(local("anchorgrass_harvest"), 8, 2);
                        sell(4, local("resin_grass_harvest"), 4);
                    }
                    case 2 -> {
                        convert(WHITE, 5, BLUE, 6);
                        buy(local("roost_leather"), 3, 4);
                        buy(Items.COPPER_INGOT, 6, 2);
                        sell(6, Items.IRON_INGOT, 4);
                    }
                    case 3 -> {
                        buy(local("radiant_sea_scorpion_shell_fragment"), 2, 6);
                        sell(10, local("sea_boat"), 1);
                        sell(12, local("resin_grass_book_mould"), 1);
                    }
                    case 4 -> {
                        sell(22, local("living_timewheel"), 1);
                        sell(18, local("siphon_algae_laminate"), 2);
                    }
                    case 5 -> {
                        book(BLUE, 36, Enchantments.AQUA_AFFINITY, 1, Enchantments.DEPTH_STRIDER, 2);
                        special(PURPLE, 1, 16, "xihai_gill_rebreather");
                    }
                }
            }
            case XIHAI_CONVOY -> {
                switch (tier) {
                    case 1 -> {
                        buy(local("sea_tree_silver_sac_fragment"), 4, 2);
                        sell(2, local("luminous_colony_powder"), 4);
                    }
                    case 2 -> {
                        convert(WHITE, 5, BLUE, 6);
                        buy(local("porous_tubeworm_tissue"), 4, 4);
                        sell(4, local("luminous_colony_harvest"), 3);
                        sell(4, local("glow_torch"), 6);
                    }
                    case 3 -> {
                        buy(local("white_tower_coral_fragment"), 4, 4);
                        sell(8, local("glow_post"), 3);
                        sell(10, Items.GLOW_INK_SAC, 4);
                    }
                    case 4 -> {
                        sell(16, PotionContents.createItemStack(Items.POTION, Potions.NIGHT_VISION));
                        sell(16, local("siphon_algae_film"), 3);
                    }
                    case 5 -> {
                        sell(28, local("sea_carved_lamp"), 4);
                        sell(32, local("siphon_algae_laminate"), 3);
                    }
                }
            }
            case XIHAI_ATTENDANT -> {
                switch (tier) {
                    case 1 -> {
                        buy(local("line_leaf_ink_bottle"), 2, 2);
                        sell(2, Items.PAPER, 8);
                        sell(4, local("cooked_flamefish"), 4);
                    }
                    case 2 -> {
                        pair(WHITE, 5, BLUE, 6);
                        sell(6, local("pda"), 1);
                    }
                    case 3 -> {
                        sell(8, Items.COMPASS, 1);
                        sell(10, local("stripe_carved_lamp"), 2);
                        sell(12, local("common_moonprayer_tree_seed"), 2);
                    }
                    case 4 -> {
                        pair(WHITE, 64, PURPLE, 1);
                        sell(20, local("prismatic_towel"), 1);
                        sell(24, Miststar.RECORDS.get(level.random.nextInt(Miststar.RECORDS.size())).get(), 1);
                    }
                    case 5 -> {
                        convert(RED, 1, PURPLE, 16);
                        sell(36, enchant(new ItemStack(Items.IRON_CHESTPLATE), Enchantments.PROTECTION, 3));
                        special(PURPLE, 1, 16, "xihai_gill_rebreather");
                    }
                }
            }
            case QIYUE_PRIEST -> {
                switch (tier) {
                    case 1 -> {
                        buy(local("moonprayer_tree_leaf"), 6, 2);
                        buy(local("glimmerstripe_tree_resin"), 4, 2);
                        sell(4, local("common_moonprayer_tree_seed"), 2);
                    }
                    case 2 -> {
                        convert(local("moonprayer_heartwood_coin_copper"), 2, WHITE, 1);
                        convert(local("moonprayer_heartwood_coin_silver"), 1, WHITE, 2);
                        sell(6, local("moonprayer_tree_cured_resin"), 2);
                    }
                    case 3 -> {
                        convert(local("moonprayer_heartwood_coin_gold"), 1, WHITE, 8);
                        pair(WHITE, 5, BLUE, 6);
                        sell(10, local("starphantom_silver_leaf_sample"), 3);
                        sell(12, local("line_leaf_ink_bottle"), 3);
                    }
                    case 4 -> {
                        pair(WHITE, 64, PURPLE, 1);
                        sell(18, local("shadow_fox_ceremonial_garment"), 1);
                        sell(20, local("starplate_projector"), 1);
                    }
                    case 5 -> {
                        sell(32, local("enchanted_confection"), 1);
                        book(PURPLE, 1, Enchantments.MENDING, 1, Enchantments.UNBREAKING, 3);
                        special(PURPLE, 1, 16, "qiyue_lunar_mirror");
                    }
                }
            }
            case QIYUE_FORAGER -> {
                switch (tier) {
                    case 1 -> {
                        buy(local("adhesive_gourd_slurry"), 5, 2);
                        buy(local("heartbind_vine_segment"), 6, 2);
                        sell(2, local("bubble_cap"), 4);
                        if (landmark == Landmark.STREAM) sell(4, local("glimmerstripe_tree_resin"), 2);
                    }
                    case 2 -> {
                        convert(BLUE, 6, WHITE, 5);
                        buy(local("silkbind_spider_silk"), 6, 2);
                        buy(local("furball_fur"), 8, 2);
                        sell(4, local("leaf_soup"), 2);
                        if (landmark == Landmark.STREAM) sell(9, local(FlightGear.MEMBRANE), 1);
                    }
                    case 3 -> {
                        buy(local("ironbark_tree_bark_chip"), 4, 4);
                        sell(8, local("heartbind_inner_vine_garment"), 1);
                        sell(6, local("syrup_pie"), 3);
                    }
                    case 4 -> {
                        sell(10, local("hollow_gourd_sap"), 4);
                        sell(12, local("stripe_boat"), 1);
                    }
                    case 5 -> {
                        sell(24, enchant(enchant(new ItemStack(Items.SHEARS), Enchantments.EFFICIENCY, 3), Enchantments.UNBREAKING, 2));
                        sell(20, local("prismatic_furball_fur"), 4);
                    }
                }
            }
            case QIYUE_SCOUT -> {
                switch (tier) {
                    case 1 -> {
                        buy(Items.BONE_MEAL, 12, 2);
                        buy(local("stone_fissure_moss_sprig"), 6, 2);
                        sell(2, local("honey_crisp"), 4);
                    }
                    case 2 -> {
                        convert(BLUE, 6, WHITE, 5);
                        buy(local("furball_hide"), 4, 2);
                        sell(4, local("cooked_furball"), 4);
                        sell(6, Items.LEAD, 2);
                    }
                    case 3 -> {
                        buy(local("ironbark_tree_cured_resin_sample"), 2, 6);
                        sell(12, local("ironbark_sword"), 1);
                        sell(14, local("ironbark_pickaxe"), 1);
                    }
                    case 4 -> {
                        sell(16, PotionContents.createItemStack(Items.POTION, Potions.SWIFTNESS));
                        sell(16, Items.SPYGLASS, 1);
                    }
                    case 5 -> sell(28, enchant(enchant(new ItemStack(Items.BOW), Enchantments.POWER, 2), Enchantments.UNBREAKING, 2));
                }
            }
            case QIYUE_SENTINEL -> {
                switch (tier) {
                    case 1 -> {
                        buy(local("snowfield_furball_tuft"), 6, 2);
                        buy(Items.COAL, 12, 2);
                        sell(2, local("dull_sedge_soup"), 2);
                        if (landmark == Landmark.LODGE) {
                            sell(3, local(Whiplash.RAW), 2);
                            sell(4, local(Whiplash.DISC), 2);
                        }
                    }
                    case 2 -> {
                        convert(BLUE, 6, WHITE, 5);
                        buy(local("sunback_leather"), 3, 4);
                        if (landmark == Landmark.LODGE) sell(8, local(Whiplash.HIDE), 2);
                        else buy(local(Whiplash.HIDE), 2, 4);
                        sell(4, Items.TORCH, 16);
                    }
                    case 3 -> {
                        buy(local("frostblood_crystal"), 3, 6);
                        sell(14, local("sunback_winter_cloak"), 1);
                    }
                    case 4 -> {
                        sell(16, Items.PACKED_ICE, 8);
                        sell(18, local("polar_gull_feather"), 6);
                    }
                    case 5 -> {
                        book(WHITE, 32, Enchantments.FROST_WALKER, 2, Enchantments.FEATHER_FALLING, 3);
                        convert(local("moonprayer_heartwood_coin_gold"), 1, WHITE, 8);
                    }
                }
            }
            case QIYUE_APPRENTICE -> {
                switch (tier) {
                    case 1 -> {
                        buy(Items.CLAY_BALL, 16, 2);
                        buy(local("jawreed"), 10, 2);
                        sell(2, local("thunderwood_wrapped_ration"), 2);
                    }
                    case 2 -> {
                        buy(local("gilded_crown_turtle_shell"), 2, 4);
                        sell(4, local("leaper_chowder"), 2);
                        sell(4, Items.GLASS_BOTTLE, 6);
                    }
                    case 3 -> {
                        buy(local("auk_feather"), 6, 2);
                        sell(8, Items.IRON_PICKAXE, 1);
                    }
                }
            }
            case XINYU_RESIDENT -> {
                switch (tier) {
                    case 1 -> {
                        buy(local("thunderwood_hollow_relic_chip"), 6, 2);
                        buy(local("stormlink_vine_segment_sample"), 5, 2);
                        sell(2, local("thunderwood_whiteclam_wood_treat"), 4);
                        if (landmark == Landmark.HIGHLAND) sell(4, local("moss_crawler_turf"), 2);
                    }
                    case 2 -> {
                        convert(BLUE, 6, WHITE, 5);
                        buy(local("stone_fissure_moss_sprig"), 6, 2);
                        sell(4, local("thunderwood_wrapped_ration"), 3);
                        sell(6, local("thunderwood_tree_branch"), 1);
                        if (landmark == Landmark.HIGHLAND) sell(7, local("wind_tube_knot_tube"), 2);
                    }
                    case 3 -> {
                        pair(WHITE, 64, PURPLE, 1);
                        sell(8, local("thunderwood_inverted_chime"), 1);
                        sell(10, Items.COPPER_BLOCK, 3);
                    }
                    case 4 -> {
                        sell(14, local("charged_mist"), 2);
                        sell(16, Items.REDSTONE_BLOCK, 3);
                    }
                    case 5 -> {
                        convert(PURPLE, 16, RED, 1);
                        book(WHITE, 32, Enchantments.CHANNELING, 1, Enchantments.EFFICIENCY, 3);
                        sell(12, Items.LIGHTNING_ROD, 2);
                        special(PURPLE, 2, 0, "xinyu_magnet_glider");
                    }
                }
            }
            case XINYU_FIELD -> {
                switch (tier) {
                    case 1 -> {
                        buy(local("celestial_songbird_feather"), 3, 4);
                        buy(local("auk_feather"), 6, 2);
                        sell(4, Items.BRUSH, 1);
                    }
                    case 2 -> {
                        convert(BLUE, 6, WHITE, 5);
                        buy(local("flamefish_rift_fossil"), 1, 8);
                        buy(local("mirror_snake_specimen"), 1, 8);
                        sell(6, Items.WRITABLE_BOOK, 2);
                    }
                    case 3 -> {
                        buy(local("dune_hookvine_fragment"), 4, 4);
                        buy(local("trident_crab_shell_fragment"), 2, 6);
                    }
                    case 4 -> {
                        sell(20, local("myriad_of_beyond"), 1);
                        sell(22, Items.BREWING_STAND, 1);
                    }
                    case 5 -> book(PURPLE, 1, Enchantments.SILK_TOUCH, 1, Enchantments.FORTUNE, 2);
                }
            }
            case XINYU_HOST -> {
                switch (tier) {
                    case 1 -> {
                        buy(local("furball_fur"), 6, 2);
                        sell(2, local("syrup_pie"), 3);
                        sell(2, local("honey_crisp"), 4);
                    }
                    case 2 -> {
                        pair(WHITE, 5, BLUE, 6);
                        buy(local("prismatic_furball_fur"), 2, 8);
                        sell(6, Items.LEAD, 3);
                    }
                    case 3 -> {
                        pair(WHITE, 64, PURPLE, 1);
                        sell(10, local("golden_confection"), 2);
                    }
                    case 4 -> {
                        convert(PURPLE, 16, RED, 1);
                        sell(14, local("prismatic_towel"), 1);
                        sell(10, Items.NAME_TAG, 1);
                    }
                    case 5 -> {
                        convert(RED, 1, PURPLE, 16);
                        sell(28, local("enchanted_confection"), 1);
                        special(RED, 1, 0, "furball_whistle_bell");
                    }
                }
            }
            case XINYU_VOYAGER -> {
                switch (tier) {
                    case 1 -> {
                        buy(local("sea_salt_tree_crystals"), 6, 2);
                        buy(local("auk_feather"), 5, 2);
                        sell(4, local("thunderwood_wrapped_ration_open"), 4);
                    }
                    case 2 -> {
                        convert(BLUE, 6, WHITE, 5);
                        buy(local("eclipse_bee_hive_fragment"), 4, 4);
                        buy(local("trident_crab_shell_fragment"), 2, 6);
                        sell(6, local("thunderwood_tree_branch"), 1);
                    }
                    case 3 -> {
                        buy(local("spirit_tendril_butterfly_tendril"), 3, 6);
                        sell(10, local("forgewire_arcbamboo_raft"), 1);
                        sell(10, local("charged_mist"), 2);
                    }
                    case 4 -> {
                        sell(16, local("cloud_dew"), 2);
                        sell(18, local("thunder_shock_condensate"), 2);
                        sell(16, local(StrataWingDrake.DROP), 1);
                    }
                    case 5 -> {
                        sell(28, PotionContents.createItemStack(Items.POTION, Potions.SLOW_FALLING).copyWithCount(2));
                        sell(32, local(CanopyFanbackGiant.DROP), 1);
                        book(WHITE, 34, Enchantments.LOYALTY, 2, Enchantments.RIPTIDE, 2);
                        special(PURPLE, 2, 0, "xinyu_magnet_glider");
                    }
                }
            }
            case HENGGUANG_TRAVELER -> {
                switch (tier) {
                    case 1 -> {
                        buy(local("indigo_mat_grass_harvest"), 8, 2);
                        buy(local("cloud_bloom_pollen"), 5, 2);
                        sell(4, local("indigo_mat_soil"), 6);
                    }
                    case 2 -> {
                        convert(BLUE, 6, WHITE, 5);
                        buy(local("dish_bloom_disc"), 4, 4);
                        sell(6, local("cloud_bloom_indigo_planter"), 1);
                        sell(6, local("dish_bloom_stone_basin"), 1);
                    }
                    case 3 -> {
                        pair(WHITE, 64, PURPLE, 1);
                        sell(8, local("dawn_mist_dew_leaf_branch"), 1);
                        sell(10, local("glowdance_resin_lamp"), 2);
                    }
                    case 4 -> {
                        convert(PURPLE, 16, RED, 1);
                        sell(14, local("dream_pollen_tree_pollen"), 3);
                        sell(18, local("gilded_lumen"), 1);
                    }
                    case 5 -> {
                        convert(RED, 1, PURPLE, 16);
                        sell(28, local("stasis_tree_amber"), 2);
                        sell(24, local("golden_nectar"), 3);
                        special(PURPLE, 2, 0, "hengguang_silk_tether");
                    }
                }
            }
            case HENGGUANG_PHYSICIAN -> {
                switch (tier) {
                    case 1 -> {
                        buy(local("rain_canopy_nectar"), 4, 2);
                        buy(local("dawn_mist_tree_dew"), 4, 2);
                        sell(4, local("vinefruit_juice"), 2);
                    }
                    case 2 -> {
                        convert(BLUE, 6, WHITE, 5);
                        buy(local("radiant_sea_scorpion_shell_fragment"), 2, 6);
                        buy(local("stasis_tree_amber"), 2, 6);
                        sell(6, PotionContents.createItemStack(Items.POTION, Potions.HEALING));
                    }
                    case 3 -> {
                        buy(local("cracklefruit_spice"), 4, 4);
                        sell(8, PotionContents.createItemStack(Items.POTION, Potions.REGENERATION));
                        sell(10, local("bubble_cap"), 6);
                    }
                    case 4 -> {
                        sell(16, PotionContents.createItemStack(Items.SPLASH_POTION, Potions.STRONG_HEALING));
                        sell(16, local("golden_confection"), 2);
                    }
                    case 5 -> {
                        sell(30, PotionContents.createItemStack(Items.LINGERING_POTION, Potions.REGENERATION));
                        sell(24, Items.BREWING_STAND, 1);
                        special(PURPLE, 2, 0, "hengguang_silk_tether");
                    }
                }
            }
            case HENGGUANG_GUIDE -> {
                switch (tier) {
                    case 1 -> {
                        buy(local("arcbamboo_harvest"), 8, 2);
                        buy(local("vapor_cloud_fruit_whole"), 5, 2);
                        sell(4, local("boat_lotus_pad"), 4);
                    }
                    case 2 -> {
                        convert(BLUE, 6, WHITE, 5);
                        buy(local("cracklefruit"), 6, 2);
                        buy(local("silkbind_spider_silk"), 6, 2);
                        sell(6, local("forgewire_arcbamboo_raft"), 1);
                    }
                    case 3 -> {
                        sell(8, local("rain_canopy_nectar"), 4);
                        sell(10, local("glowdance_resin_lamp"), 2);
                        sell(8, local("glow_torch"), 8);
                    }
                    case 4 -> {
                        sell(16, PotionContents.createItemStack(Items.POTION, Potions.WATER_BREATHING));
                        sell(18, PotionContents.createItemStack(Items.POTION, Potions.LONG_SWIFTNESS));
                    }
                    case 5 -> sell(32, enchant(enchant(new ItemStack(Items.IRON_BOOTS), Enchantments.DEPTH_STRIDER, 2), Enchantments.FEATHER_FALLING, 2));
                }
            }
            case HENGGUANG_CHILD -> {
                switch (tier) {
                    case 1 -> {
                        buy(local("cloud_bloom_pollen"), 2, 2);
                        sell(2, local("honey_crisp"), 3);
                        sell(2, local("cloud_bloom_indigo_planter"), 1);
                    }
                    case 2 -> {
                        buy(local("celestial_songbird_feather"), 2, 4);
                        sell(4, local("golden_confection"), 1);
                        sell(4, local("dawn_mist_tree_dew"), 3);
                    }
                }
            }
        }
    }
}
