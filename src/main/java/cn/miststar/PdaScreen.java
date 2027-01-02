package cn.miststar;

import cn.miststar.AtlasTree.Node;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.ItemLike;
import org.lwjgl.glfw.GLFW;

// 服务端战斗判定与客户端星图读取同一棵目录树，目录本身不加载屏幕类
final class AtlasTree {
    static final java.util.List<String> FISHING_ITEMS=java.util.List.of(
            "ironbark_spinning_rod","catch_certificate","angler_wallet");
    private static final java.util.Set<String> FOLDED = java.util.Set.of(
        "fishing_bait", "banner_art", "armor_trims", "crystal_dyeing", "dye_blending", "ink_making",
        "lighting_craft", "brewing_craft",
        "dye_red", "dye_orange", "dye_yellow", "dye_lime", "dye_green", "dye_cyan",
        "dye_light_blue", "dye_blue", "dye_purple", "dye_magenta", "dye_pink",
        "dye_brown", "dye_white", "dye_light_gray", "dye_gray", "dye_black"
    );
    static final class Node {
        final String key,recipe;
        final ItemLike icon;
        final Node[] children;
        final java.util.List<Node> sheets;

        Node(String key,ItemLike icon,String recipe,Node... entries) {
            this.key=key;
            this.icon=icon;
            this.recipe=recipe;
            var branches=new java.util.ArrayList<Node>();
            var pages=new java.util.ArrayList<Node>();
            pages.add(this);
            // 调查对象各自解锁，只有附属用途收进物种详情
            if (Survey.SCANNABLE.contains(key) || FOLDED.contains(key)) collect(entries,branches,pages);
            else java.util.Collections.addAll(branches,entries);
            children=branches.toArray(Node[]::new);
            sheets=java.util.List.copyOf(pages);
        }

        private static void collect(Node[] entries,java.util.List<Node> branches,java.util.List<Node> pages) {
            for (var entry:entries) {
                if (Survey.KEYS.contains(entry.key)) branches.add(entry);
                else {
                    pages.add(entry);
                    collect(entry.children,branches,pages);
                }
            }
        }
    }
    private static Node storage(Storage.Part part) {
        String page=MachineGuide.storagePage(part);
        return new Node(page,MachineGuide.item(Storage.id(part,4)),Storage.id(part,MachineGuide.firstModel(page)));
    }

    // 构件和改装模块的目录图标固定用超导档，详情仍从各自可用的首档打开。
    private static ItemLike superPart(String part) {
        return MachineGuide.item(Factories.id(part,4));
    }

    private static Node factoryPart(String part,Node... children) {
        return new Node("factory_"+part,superPart(part),Factories.id(part,Factories.minimum(part)),children);
    }

    private static Node lunar(String moon) {
        var children=new java.util.ArrayList<Node>();
        for (var region:LunarJournal.REGIONS.get(moon)) {
            var samples=region.samples().stream().map(id->new Node(id,Wildlife.get(id),null)).toArray(Node[]::new);
            children.add(new Node(region.key(),samples[0].icon,null,samples));
        }
        String key="lunar_"+moon;
        return new Node(key,null,null,children.toArray(Node[]::new));
    }

    private static Node civilization() {
        var directory=NpcDirectory.DATA;
        var branches=new java.util.ArrayList<Node>();
        for (var branch:directory.branches()) {
            var children=new java.util.ArrayList<Node>();
            for (var child:branch.children()) children.add(new Node(child.id(),null,null));
            if (branch.id().equals("race_hengguang")) {
                children.add(new Node("hengguang_split_bodies",Wildlife.get(ColdflameMistbird.TRACE),null,
                        new Node("library_spirit",Wildlife.get(LibrarySpirit.DROP),null),
                        new Node("coldflame_mistbird",Wildlife.get(ColdflameMistbird.TRACE),null),
                        new Node("neural_helix_tree",Wildlife.get(NeuralTree.SAMPLE),null),
                        new Node("ascending_cloud",Wildlife.get(AscendingCloud.DROP),null)));
            }
            branches.add(new Node(branch.id(),null,null,children.toArray(Node[]::new)));
        }
        var races=new Node(NpcDirectory.RACES,null,null,branches.toArray(Node[]::new));
        return new Node(directory.subtab_key().substring("atlas.miststar.".length()),Items.MAP,null,
                races,CityAtlas.node(CityAtlas.PEOPLE));
    }

    private static Node architecture() {
        var groups=new java.util.ArrayList<Node>();
        for (var child:CityAtlas.node(CityAtlas.ROOT).children) groups.add(child);
        groups.add(new Node(Bank.ENTRY,Miststar.BLUE_COIN.get(),null,
                new Node(Bank.OUTPOST,Items.QUARTZ_BRICKS,null)));
        var lunarSites=new java.util.ArrayList<Node>();
        for (String moon:java.util.List.of("shuanglin","gangli","qingshang")) {
            lunarSites.add(new Node(LunarSurface.MAIN.get(moon),Items.CHEST,null));
            lunarSites.add(new Node(LunarSurface.REMOTE.get(moon),Items.SPYGLASS,null));
        }
        groups.add(new Node("lunar_sites",Items.LODESTONE,null,lunarSites.toArray(Node[]::new)));
        return new Node(CityAtlas.ROOT,Items.STONE_BRICKS,null,groups.toArray(Node[]::new));
    }

    private static final java.util.Set<String> NON_ORE_GUIDES=java.util.Set.of(
            MineralGuide.AMBER,"mineral_quartz_sand","mineral_oil_sand","mineral_crude_oil","mineral_natural_gas","mineral_molten_sulfur");

    private static Node[] specimens(java.util.List<String> entries) {
        return entries.stream().map(key->new Node(key,Wildlife.get(AlloyGuide.specimens(key).getFirst().getPath()),null))
                .toArray(Node[]::new);
    }

    private static Node oreNode(String key) {
        return new Node(key,net.minecraft.core.registries.BuiltInRegistries.ITEM.get(MineralGuide.ENTRIES.get(key)),null);
    }

    private static Node oreGroup(String key,ItemLike icon,java.util.List<String> keys) {
        return new Node(key,icon,null,keys.stream().map(AtlasTree::oreNode).toArray(Node[]::new));
    }

    private static Node[] minerals() {
        var groups=java.util.List.of(
                oreGroup("ore_common_metals",Items.IRON_ORE,java.util.List.of(
                        "mineral_iron","mineral_copper","mineral_tin","mineral_zinc","mineral_lead",
                        "mineral_aluminum","mineral_nickel","mineral_magnesium","mineral_antimony")),
                oreGroup("ore_precious_rare",Items.GOLD_ORE,java.util.List.of(
                        "mineral_gold","mineral_silver","mineral_cobalt","mineral_tungsten","mineral_platinum",
                        "mineral_iridium","mineral_osmium","mineral_lithium","mineral_ancient_debris")),
                oreGroup("ore_gems_crystals",Items.DIAMOND_ORE,java.util.List.of(
                        "mineral_diamond","mineral_emerald","mineral_lapis","mineral_ruby","mineral_sapphire",
                        "mineral_peridot","mineral_amethyst","mineral_quartz","mineral_fluorite")),
                oreGroup("ore_energy_industrial",Items.REDSTONE_ORE,java.util.List.of(
                        "mineral_coal","mineral_lignite_coal","mineral_redstone","mineral_sulfur","mineral_niter",
                        "mineral_salt","mineral_apatite","mineral_cinnabar","mineral_monazite","mineral_uranium")),
                oreGroup("ore_landform_deposits",Minerals.item("banded_ore"),java.util.List.of(
                        "mineral_banded_ore","mineral_manganese_nodule","mineral_silicate_bloom")));
        var grouped=new java.util.HashSet<String>();
        for (var g:groups) for (var ch:g.children) grouped.add(ch.key);
        var out=new java.util.ArrayList<>(groups);
        MineralGuide.ENTRIES.forEach((key,icon)->{
            if (!NON_ORE_GUIDES.contains(key) && !grouped.contains(key)) out.add(oreNode(key));
        });
        return out.toArray(Node[]::new);
    }

    private static Node alloyGroup(String key,String iconIngot,java.util.List<String> ids) {
        var entryKeys=ids.stream().map(id->"alloy_"+id).toList();
        return new Node(key,Wildlife.get(iconIngot),null,specimens(entryKeys));
    }

    private static Node[] alloys() {
        var groups=java.util.List.of(
                alloyGroup("alloy_group_steels","steel_ingot",java.util.List.of(
                        "steel","spring_steel","manganese_steel","tungsten_steel","nickel_steel","cast_iron")),
                alloyGroup("alloy_group_copper","bronze_ingot",java.util.List.of(
                        "bronze","aluminum_bronze","brass","constantan")),
                alloyGroup("alloy_group_light","magnalium_ingot",java.util.List.of(
                        "magnalium","silumin","aluminum_cerium")),
                alloyGroup("alloy_group_precious","electrum_ingot",java.util.List.of(
                        "electrum","rose_gold","osmiridium")),
                alloyGroup("alloy_group_solders","solder_ingot",java.util.List.of(
                        "solder","silver_braze","hard_lead")),
                alloyGroup("alloy_group_magnetic","alnico_ingot",java.util.List.of(
                        "alnico","samarium_cobalt","iron_platinum","silicon_steel")),
                alloyGroup("alloy_group_special","invar_ingot",java.util.List.of(
                        "invar","kovar","nickel_aluminide","lanthanum_nickel",
                        "shape_memory_bronze","magnetocaloric_alloy")));
        var grouped=new java.util.HashSet<String>();
        for (var g:groups) for (var ch:g.children) grouped.add(ch.key);
        var out=new java.util.ArrayList<>(groups);
        for (var key:AlloyGuide.ALLOYS)
            if (!grouped.contains(key)) out.add(new Node(key,Wildlife.get(AlloyGuide.specimens(key).getFirst().getPath()),null));
        return out.toArray(Node[]::new);
    }

    private static Node[] appendCompat(Node... core) {
        var compat=CompatGuide.page();
        if (compat==null) return core;
        var all=java.util.Arrays.copyOf(core,core.length+1);
        all[core.length]=compat;
        return all;
    }

    static final Node[] MAPS = appendCompat(
        new Node("land", Items.GRASS_BLOCK, null,
            new Node("meadow", Wildlife.get("leaf_bale"), null,
                new Node("tall_grass", Wildlife.get(TallGrass.ID), null),
                new Node("line_leaf_grass", Wildlife.get("line_leaf_grass"), null,
                    new Node("leaf_soup", Wildlife.get("leaf_soup"), "leaf_soup",
                        new Node("leaper_chowder", Wildlife.get("leaper_chowder"), "leaper_chowder"),
                        new Node("field_stew", Items.SUSPICIOUS_STEW, null,
                            new Node("bitter_stew", Items.SUSPICIOUS_STEW, null))),
                    new Node("select_grain", Wildlife.get("leaf_meal"), "select_grain",
                        new Node("leaf_target", Items.TARGET, "leaf_target"))),
                new Node("adhesive_gourd", Wildlife.get("adhesive_gourd"), null),
                new Node("moss_crawler", Wildlife.get("moss_crawler_turf"), null),
                new Node("crooked_tube_gnat", Wildlife.get(CrookedTubeGnat.DROP), null),
                new Node("spiral_snail", Wildlife.get(SpiralSnail.PLATE), null),
                new Node("footmaw_drake", Wildlife.get(FootmawDrake.DROP), null),
                new Node("bellhart", Items.LIGHT_BLUE_WOOL, null,
                    new Node("down", Items.SHEARS, null),
                    new Node("leather", Wildlife.get("bellhart_leather"), null),
                    new Node("roast_bellhart", Wildlife.get("cooked_bellhart"), "cooked_bellhart")),
                new Node("pulse_beast", Wildlife.get(PulseBeast.DROP), null),
                new Node("furball", Miststar.PELT.get(), null,
                    new Node("rare_furball", Miststar.PRISM_FUR.get(), null,
                        new Node("prismatic_towel", Miststar.TOWEL.get(), "prismatic_towel")),
                    new Node("pelt", Items.LEATHER, "furball_leather"),
                    new Node("roast", Miststar.ROAST.get(), "cooked_furball"),
                    new Node("coins", Miststar.WHITE_COIN.get(), null),
                    new Node("hidepaper", Items.PAPER, "furball_hide_paper")),
                new Node("wind_tube_knot", Wildlife.get("wind_tube_knot_tube"), null,
                    new Node("tube_gust", Items.BREEZE_ROD, "tube_gust"))),
            new Node("northern_plains", Wildlife.get(TallGrass.ID), null,
                new Node("sunback", Wildlife.get("sunback"), null,
                    new Node("leather", Wildlife.get("sunback_leather"), null),
                    new Node("roast_sunback", Wildlife.get("cooked_sunback"), "cooked_sunback")),
                new Node("volt_runner", Items.IRON_HORSE_ARMOR, null),
                new Node("iridescent_armored_drake", Wildlife.get(RainbowDrake.STONE), null),
                new Node("steppe_carapace_runner", Wildlife.get(PlainsHunter.PLATE), null),
                new Node("mistjaw_drake", Wildlife.get(MistjawDrake.CLAW), null,
                    new Node("mistjaw_fossil_note", null, null)),
                new Node("hollow_gourd", Wildlife.get("hollow_gourd_sap"), null,
                    new Node("sap_ink", Items.INK_SAC, "sap_ink"),
                    new Node("sap_sugar", Items.SUGAR, "sap_sugar"))),
            new Node("woods", Miststar.STRIPE_SAPLING.get(), null,
                new Node("stripe", Miststar.STRIPE_SAPLING.get(), null,
                    new Node("seedling", Miststar.STRIPE_SAPLING.get(), null),
                    new Node("lumber", Miststar.STRIPE_PLANKS.get(), "stripe_planks"),
                    new Node("stripe_tree_branch_stone_strings", Wildlife.get(StoneStrings.ID), "stripe_tree_branch_stone_strings"),
                    new Node("stripe_signs", Timber.STRIPE.items.get("hanging_sign").get(), "stripe_hanging_sign")),
                new Node("canopy_fanback_giant", Wildlife.get(CanopyFanbackGiant.DROP), null),
                new Node("stasis_tree", Wildlife.get(StasisTree.AMBER), null,
                    new Node(MineralGuide.AMBER, Wildlife.get(StasisTree.AMBER), null)),
                new Node("heartbind_vine", Wildlife.get(Heartbind.SEGMENT), null),
                new Node("common_moonprayer_tree", Wildlife.get(Grove.SEED), null,
                    new Node("moonprayer_tree_cured_resin", Wildlife.get(Heartbind.RESIN), null),
                    new Node("moonprayer_heartwood_coin_copper", Wildlife.get(HeartwoodCoin.COPPER), "moonprayer_heartwood_coin_copper"),
                    new Node("moonprayer_heartwood_coin_silver", Wildlife.get(HeartwoodCoin.SILVER), "moonprayer_heartwood_coin_silver"),
                    new Node("moonprayer_heartwood_coin_gold", Wildlife.get(HeartwoodCoin.GOLD), "moonprayer_heartwood_coin_gold")),
                new Node("longlight_tree_living", Wildlife.get(Grove.SAPLING), null,
                    new Node("glowdance_insect", Wildlife.get(GlowdanceInsect.DROP), null)),
                new Node("moonprayer_ancestor", Wildlife.get(Grove.LEAF), null),
                new Node("glimmerstripe_tree", Wildlife.get("glimmerstripe_tree_resin"), null),
                new Node("starphantom_tree", Wildlife.get("starphantom_silver_leaf"), null,
                    new Node("nightglow_butterfly", Wildlife.get("nightglow_butterfly_wing"), null,
                        new Node("wing_post", Miststar.BEACON.get(), "wing_post"),
                        new Node("wing_frame", Items.GLOW_ITEM_FRAME, "wing_frame"))),
                new Node("ironbark_tree", Wildlife.get(Ironbark.CHIP), null,
                    new Node("ironbark_tree_cured_resin_sample", Wildlife.get(Ironbark.RESIN), null),
                    new Node("forgewire_vine", Wildlife.get(Forgewire.SEGMENT), null)),
                new Node("leafback", Wildlife.get("bubble_cap"), null,
                    new Node("stew", Items.MUSHROOM_STEW, "cap_stew"),
                    new Node("roast_leafback", Wildlife.get("cooked_leafback"), "cooked_leafback"),
                    new Node("leather", Wildlife.get("leafback_leather"), null)),
                new Node("woodland_plated_beast", Wildlife.get(WoodlandPlatedBeast.DROP), null),
                new Node("stonehide", Wildlife.get("stonehide"), null,
                    new Node("roast_stonehide", Wildlife.get("cooked_stonehide"), "cooked_stonehide")),
                new Node("white_ridge", Items.BONE, null),
                new Node("night_cat", Items.BLACK_WOOL, null),
                new Node("parachute_ant", Wildlife.get(ParachuteAnt.SILK), null,
                    new Node("canopy_thread", Items.STRING, "canopy_thread")),
                new Node("prism_beetle", Wildlife.get(PrismBeetle.DROP), null),
                new Node("fruit_mimic_bug", Wildlife.get(FruitMimicBug.MEAT), null,
                    new Node("roast_fruit_mimic_bug", Wildlife.get(FruitMimicBug.COOKED), "cooked_fruit_mimic_bug")),
                new Node("bonecracker_bird", Wildlife.get(BonecrackerBird.DROP), null),
                new Node("luminous_threadworm", Wildlife.get(LuminousThreadworm.DROP), null),
                new Node("paired_arm_primate", Wildlife.get(PairedArm.DROP), null),
                new Node("lure_beetle", Wildlife.get(LureInsect.DROP), null),
                new Node("forest_mouse", Wildlife.get("forest_mouse_meat"), null,
                    new Node("roast_forest_mouse", Wildlife.get("cooked_forest_mouse"), "cooked_forest_mouse")),
                new Node("glide_ghost_mouse", Wildlife.get("glide_ghost_mouse_membrane"), null,
                    new Node("sewn_membrane", Items.PHANTOM_MEMBRANE, "sewn_membrane")),
                new Node("starlit_whisker_drake", Wildlife.get(WhiskerDrake.DROP), null),
                new Node("silk_spider", Wildlife.get(SilkSpider.DROP), null,
                    new Node("coated_silk", Items.STRING, "coated_silk")),
                new Node("silkbind_spider", Wildlife.get("silkbind_spider_silk"), null,
                    new Node("silkbind_white_silk_curtain", Wildlife.get("silkbind_spider_silk"), null),
                    new Node("cap_eye", Items.FERMENTED_SPIDER_EYE, "cap_eye"),
                    new Node("spider_string", Items.STRING, "spider_string"))),
            new Node("wetland", Wildlife.get("indigo_mat_grass"), null,
                new Node("curtain_anemone", Wildlife.get(CurtainAnemone.FROND), null),
                new Node("goldscale_butterfly", Wildlife.get(GoldscaleButterfly.DROP), null),
                new Node("drumwing_butterfly", Wildlife.get(Drumwing.DROP), null),
                new Node("porcelain_fur_beast", Wildlife.get(PorcelainFurBeast.DROP), null),
                new Node("twin_saw_serpent", Wildlife.get(TwinSawSerpent.DROP), null),
                new Node("dawn_mist_tree", Wildlife.get(DawnMist.SEED), null,
                    new Node("dawn_mist_tree_planks", Wildlife.get(DawnMist.BOARD), "dawn_mist_tree_planks"),
                    new Node("bottle_dew", Wildlife.get(DawnMist.DEW), "bottle_dew")),
                new Node("indigo_mat_grass", Wildlife.get("indigo_mat_grass"), null,
                    new Node("indigo_mat_soil", Wildlife.get("indigo_mat_soil"), null)),
                new Node("floating_trileaf", Wildlife.get("floating_trileaf_plant"), null)),
            new Node("rainforest", Wildlife.get("rain_canopy_root"), null,
                new Node("inverted_root_tree", Wildlife.get(InvertedRoot.SAMPLE), null,
                    new Node("inverted_root_samples", Wildlife.get(InvertedRoot.BOARD), "inverted_root_samples"),
                    new Node("inverted_root_tree_planks", Wildlife.get(InvertedRoot.BOARD), "inverted_root_tree_planks",
                        new Node("inverted_root_tree_stairs", Wildlife.get(InvertedRoot.STAIRS), "inverted_root_tree_stairs")),
                    new Node("inverted_root_tree_grip", Wildlife.get(InvertedRoot.GRIP), "inverted_root_tree_grip")),
                new Node("hostwood_tree", Wildlife.get(Hostwood.SAMPLE), null,
                    new Node("hostwood_host_canopy_pair_planks", Wildlife.get(Hostwood.BOARD), "hostwood_host_canopy_pair_planks"),
                    new Node("hostwood_sticks", Items.STICK, "hostwood_sticks")),
                new Node("spire_tree", Wildlife.get(SpireTree.CHIP), null),
                new Node("hollow_vine_flower", Wildlife.get(HollowVine.LEAF), null),
                new Node("ghostface_tree_living", Wildlife.get(Ghostface.BARK), null),
                new Node("needlewood_tree", Wildlife.get(Needlewood.SEED), null,
                    new Node("needlewood_tree_planks", Wildlife.get(Needlewood.ID+"_planks"), "needlewood_tree_planks"),
                    new Node("needlewood_tree_needle", Wildlife.get(Needlewood.NEEDLE), null)),
                new Node("dusk_bark_firefly", Wildlife.get(DuskFirefly.SAMPLE), null,
                    new Node("dusk_dust", Items.GLOWSTONE_DUST, "dusk_dust")),
                new Node("needle_tree_parasite", Wildlife.get(NeedleParasite.SPECIMEN), null),
                new Node("rain_canopy_tree", Wildlife.get("rain_canopy_root"), null,
                    new Node("canopy_fish", Wildlife.get("canopy_fish_bucket"), null,
                        new Node("roast_canopy_fish", Wildlife.get("cooked_canopy_fish"), "cooked_canopy_fish"))),
                new Node("arcbamboo", Wildlife.get("arcbamboo"), null,
                    new Node("raft", Items.BAMBOO_RAFT, "arc_raft"),
                    new Node("forgewire_arcbamboo_raft", Wildlife.get(SailRaft.ID), "forgewire_arcbamboo_raft"),
                    new Node("scaffold", Items.SCAFFOLDING, "arc_scaffold"),
                    new Node("arc_stick", Items.STICK, "arc_stick"),
                    new Node("beam", Items.BAMBOO_BLOCK, "arc_block"),
                    new Node("arc_sign", Items.BAMBOO_HANGING_SIGN, "minecraft:bamboo_hanging_sign")),
                new Node("cracklefruit", Wildlife.get("cracklefruit_spice"), null,
                    new Node("spiced_fish", Items.SUSPICIOUS_STEW, "spiced_fish")),
                new Node("vapor_cloud_fruit", Wildlife.get("vapor_cloud_fruit_whole"), null),
                new Node("rotorwing_gnat", Wildlife.get(RotorwingGnat.DROP), null),
                new Node("prismcoat_beast", Wildlife.get(SpearBeast.TUFT), null),
                new Node("roseband_kit", Wildlife.get(RosebandKit.DROP), null),
                new Node("astral_eyestalk", Wildlife.get(AstralEyestalk.DROP), null),
                new Node("wheelface_beast", Wildlife.get(WheelfaceBeast.DROP), null),
                new Node("giant_centipede", Wildlife.get(GiantCentipede.DROP), null),
                new Node("azure_crown_runner", Wildlife.get(AzureRunner.DROP), null),
                new Node("burrow_trap_beast", Wildlife.get(BurrowTrap.DROP), null),
                new Node("groundshield_wing_beast", Wildlife.get(Ironwing.DROP), null),
                new Node("living_vine_octopod", Wildlife.get(LivingVine.DROP), null),
                new Node("tripod_mantid", Wildlife.get(TripodMantid.LEG), null,
                    new Node("mantid_striker", Items.FLINT_AND_STEEL, "mantid_striker"))),
            new Node("qiumo_desert", Wildlife.get("sandcastle_tree_blossom"), null,
                new Node("shadow_fox", Wildlife.get("shadow_fox_fur"), null,
                    new Node("shadow_wool", Items.GRAY_WOOL, "shadow_wool")),
                new Node("sandcastle_tree", Wildlife.get("sandcastle_tree_blossom"), null),
                new Node("dune_pattern_grass", Wildlife.get("dune_pattern_grass_specimen"), null),
                new Node("salt_crust", Wildlife.get(SaltFlat.ID), null,
                    new Node("mirror_snake", Wildlife.get(MirrorSnake.SAMPLE), null,
                        new Node("mirror_glass", Items.TINTED_GLASS, "mirror_glass")),
                    new Node("salt_grinder_bug", Wildlife.get(SaltGrinder.CLAW), null,
                        new Node("salt_white", Items.WHITE_DYE, "salt_white")))),
            new Node("tianming_valley", Wildlife.get("tianming_crystal_azure"), null,
                new Node("chimepipe_tree", Wildlife.get(Chimepipe.PIPE), null,
                    new Node("chimepipe_tree_planks", Wildlife.get(Chimepipe.ID+"_planks"), "chimepipe_tree_planks")),
                new Node("starplate_plant", Wildlife.get(Starplate.ID), null,
                    new Node("starplate_projector", Wildlife.get(StarLamp.ID), "starplate_projector"))),
            new Node("tianhuang_barrens", Wildlife.get(HookedVine.ID), null,
                new Node("cliff_shadow_tree", Wildlife.get("cliff_shadow_tree_fiber"), null,
                    new Node("cliff_thread", Items.STRING, "cliff_thread")),
                new Node("darkeye_vault_runner", Wildlife.get(Darkeye.DROP), null,
                    new Node("flare_powder", Items.GLOWSTONE_DUST, "flare_powder")),
                new Node("green_vine_snake", Wildlife.get(GreenVineSnake.DROP), null),
                new Node("spire_skein_tree", Wildlife.get(SpireSkein.WHOLE), null),
                new Node("green_vine_fruit", Wildlife.get(Vinefruit.WHOLE), null),
                new Node("dune_hookvine", Wildlife.get(HookedVine.ID), null,
                    new Node("hook_string", Items.STRING, "hook_string"))),
            new Node("xundi_rift", Wildlife.get("stone_fissure_moss_sprig"), null,
                new Node("mountain_bristle", Wildlife.get(MountainBristle.SEED), null),
                new Node("canyon_sideways_sapling", Wildlife.get(CanyonSapling.SAMPLE), null),
                new Node("tram_vine", Wildlife.get(TramVine.TUFT), null),
                new Node("stone_fissure_moss", Wildlife.get("stone_fissure_moss_sprig"), null,
                    new Node("sprig_cobble", Items.MOSSY_COBBLESTONE, "sprig_cobble"),
                    new Node("sprig_bricks", Items.MOSSY_STONE_BRICKS, "sprig_bricks")),
                new Node("rockplate_giant_drake", Wildlife.get(RockplateGiantDrake.DROP), null),
                new Node("ruststone_creature", Wildlife.get(Ruststone.SHELL), null,
                    new Node("rust_sand", Items.RED_SAND, "rust_sand"),
                    new Node("rust_iron", Items.IRON_NUGGET, "rust_iron")),
                new Node("bone_ant", Wildlife.get("bone_ant_nest_aggregate"), null,
                    new Node("rejoin_bone", Items.BONE, "rejoin_bone"))),
            new Node("dragon_volcano", Wildlife.get(Firegod.SHOOT), null,
                new Node("firegod_tree", Wildlife.get(Firegod.SAMPLE), null),
                new Node("volcanic_sulfur_grass", Wildlife.get("volcanic_sulfur_grass_leaf"), null)),
            new Node("nuclear_wasteland", Wildlife.get("cinder_red_mycelial_felt_tuft"), null,
                new Node("radiation_protection", Wildlife.get("lead_helmet"), null),
                new Node("clearspace_tree", Wildlife.get(Clearspace.SEED), null,
                    new Node("clearspace_tree_planks", Wildlife.get(Clearspace.BOARD), "clearspace_tree_planks")),
                new Node("black_bounce_mimic", Wildlife.get(BounceMimic.SAMPLE), null,
                    new Node("spring_pad", Items.SLIME_BLOCK, "spring_pad")),
                new Node("light_platform", Wildlife.get(LightPlatform.ID), null,
                    new Node("platform_shell", Wildlife.get(LightPlatform.SHELL), "platform_shell"),
                    new Node("blue_shade", Items.TINTED_GLASS, "blue_shade")),
                new Node("cinder_red_mycelial_felt", Wildlife.get("cinder_red_mycelial_felt_tuft"), null),
                new Node("borderland_wisp", Wildlife.get(BorderlandWisp.DROP), null),
                new Node("emerald_glint_ant", Wildlife.get(GhostfireAnt.DROP), null),
                new Node("ember_mouse", Wildlife.get(EmberMouse.FUR), null,
                    new Node("ember_wool", Items.RED_WOOL, "ember_wool")),
                new Node("silkfoot", Wildlife.get(Silkfoot.BEADS), null,
                    new Node("beaded_ink", Items.GLOW_INK_SAC, "beaded_ink")),
                new Node("spirit_tendril_butterfly", Wildlife.get(TendrilButterfly.TENDRIL), null,
                    new Node("tendril_string", Items.STRING, "tendril_string"),
                    new Node("violet_light", Items.GLOWSTONE, "violet_light")),
                new Node("ember_roller", Wildlife.get("ember_roller_scute"), null,
                    new Node("scute_rod", Items.BLAZE_ROD, "scute_rod"),
                    new Node("scute_powder", Items.GUNPOWDER, "scute_powder")),
                new Node("geothermal_drake", Wildlife.get("geothermal_drake_claw"), null,
                    new Node("drake_rod", Items.BLAZE_ROD, "drake_rod"),
                    new Node("drake_powder", Items.GUNPOWDER, "drake_powder"))),
            new Node("snow_grove", Wildlife.get(ThawTree.LEAF), null,
                new Node("thawgrove_tree", Wildlife.get(ThawTree.LEAF), null),
                new Node("waveblade_insect", Wildlife.get(Waveblade.DROP), null),
                new Node("ice_littoral_gel", Wildlife.get(IceLittoralGel.FILM), null),
                new Node("jointclaw_monkey", Wildlife.get(JointclawMonkey.DROP), null),
                new Node("snow_crystal_rabbit", Wildlife.get("snow_crystal_rabbit_snow_mucus"), null),
                new Node("snowfield_furball", Wildlife.get(SnowPuff.TUFT), null,
                    new Node("snowpuff_wool", Items.WHITE_WOOL, "snowpuff_wool"),
                    new Node("roast_snowfield_furball", Wildlife.get(SnowPuff.COOKED), "cooked_snowfield_furball")),
                new Node("snowdisc_quadruped", Wildlife.get(Whiplash.HIDE), null,
                    new Node("roast_whiplash", Wildlife.get(Whiplash.COOKED), "snowdisc_quadruped_cooked_meat"),
                    new Node("snowdisc_quadruped_disc_bone", Wildlife.get(Whiplash.DISC), "rejoin_bone"),
                    new Node("leather", Wildlife.get(Whiplash.HIDE), null))),
            new Node("polar_ice", Wildlife.get(FrostShade.SCUTE), null,
                new Node("snow_membrane", Wildlife.get("snow_membrane_mucilage"), null),
                new Node("spiral_horn_drake", Wildlife.get(SpiralHornDrake.DROP), null),
                new Node("glacier_shadow_beast", Wildlife.get(FrostShade.SCUTE), null,
                    new Node("scute_ice", Items.ICE, "scute_ice")),
                new Node("frostblood_insect", Wildlife.get(Frostblood.SAMPLE), null,
                    new Node("frost_pack", Wildlife.get(Frostblood.CRYSTAL), "frost_pack"))),
            new Node("tianzhu_mountain", Items.OBSIDIAN, null,
                new Node("sky_pillar", Items.OBSIDIAN, null)),
            new Node("deep_caverns", Wildlife.get(LivingSpire.SAMPLE), null,
                new Node("cavern_mantis_crab", Wildlife.get(CavernMantisCrab.DROP), null,
                    new Node("roast_cavern_mantis_crab", Wildlife.get(CavernMantisCrab.COOKED), "cooked_cavern_mantis_crab")),
                new Node("spring_drake", Wildlife.get(SpringDrake.DROP), null),
                new Node("living_cavern_spire", Wildlife.get(LivingSpire.SAMPLE), null,
                    new Node("spire_calcite", Items.CALCITE, "spire_calcite")),
                new Node("cave_scavenger_beetle", Wildlife.get("whole_cave_scavenger_beetle"), null),
                new Node("glow_eye_vulture", Wildlife.get(GlowEyeVulture.FEATHER), null,
                    new Node("eyespots_ink", Items.GLOW_INK_SAC, "eyespots_ink")))),
        new Node("waters", Items.WATER_BUCKET, null,
            new Node("coast", Wildlife.get("sea_salt_tree_crystals"), null,
                new Node("floating_thornfruit", Wildlife.get(Thornfruit.SEED), null),
                new Node("dream_pollen_tree", Wildlife.get(DreamPollen.SEED), null,
                    new Node("branchstreamer", Wildlife.get(Branchstreamer.DROP), null),
                    new Node("dream_pollen_tree_planks", Wildlife.get(DreamPollen.ID+"_planks"), "dream_pollen_tree_planks"),
                    new Node("dream_pollen_tree_pollen", Wildlife.get(DreamPollen.POLLEN), null)),
                new Node("foliage_mimic_insect", Wildlife.get(FoliageMimicInsect.DROP), null),
                new Node("glass_thread_vine", Wildlife.get(GlassThread.SAMPLE), null),
                new Node("cliff_crack_seedling", Wildlife.get(CliffSeedling.SAMPLE), null),
                new Node("sea_salt_tree", Wildlife.get("sea_salt_tree_crystals"), null,
                    new Node("salt_planks", Wildlife.get("sea_salt_tree_planks"), "sea_salt_tree_planks")),
                new Node("beach_edge_shrub", Wildlife.get("beach_edge_shrub_cutting"), null),
                new Node("marine_furball", Wildlife.get(MarineFurball.DROP), null),
                new Node("shoal_sandfish", Wildlife.get(ShoalSandfish.DROP), null),
                new Node("sevenstripe_fish", Wildlife.get("sevenstripe_fish"), null),
                new Node("sand_sponge", Wildlife.get(SandSponge.TISSUE), null,
                    new Node("press_sponge", Items.WET_SPONGE, "press_sponge"),
                    new Node("foam_sponge", Items.SPONGE, "foam_sponge")),
                new Node("skeletal_hand_insect", Wildlife.get(HandInsect.DROP), null),
                new Node("rock_lizard", Wildlife.get(RockLizard.DROP), null),
                new Node("sea_glow_swarm", Wildlife.get(SeaGlowSwarm.DROP), null),
                new Node("trident_crab", Wildlife.get(TridentCrab.SHELL), null),
                new Node("tidal_horseshoe", Wildlife.get(TidalHorseshoe.SHELL), null,
                    new Node("tune_echo", Items.ECHO_SHARD, "tune_echo",
                        new Node("mount_sensor", Items.SCULK_SENSOR, "mount_sensor"))),
                new Node("cave_drape_worm", Wildlife.get(DrapeWorm.SAMPLE), null),
                new Node("mirage_beast", Wildlife.get(MirageBeast.SKIN), null)),
            new Node("xiankong_mountain", Items.LIGHTNING_ROD, null,
                new Node("bubblecap_mushroom_patch", Wildlife.get(Bubblecap.ID), null),
                new Node("thunderwood_tree_living", Wildlife.get(Thunderwood.LOG), null,
                    new Node("thunderwood_tree_branch", Wildlife.get(ThunderRation.BRANCH), null),
                    new Node("thunderwood_inverted_chime", Wildlife.get(ThunderChime.ID), "thunderwood_inverted_chime"),
                    new Node("thunderwood_wrapped_ration", Wildlife.get(ThunderRation.SEALED), "thunderwood_wrapped_ration"),
                    new Node("thunderwood_wrapped_ration_open", Wildlife.get(ThunderRation.OPEN), null),
                    new Node("thunderwood_whiteclam_wood_treat", Wildlife.get(ThunderRation.BATON), "thunderwood_whiteclam_wood_treat")),
                new Node("lacquer_borer", Wildlife.get(LacquerBorer.DROP), null),
                new Node("stormlink_vine", Wildlife.get(Stormlink.SAMPLE), null),
                new Node("xiankong_halo", Wildlife.get(HaloDrift.DROP), null),
                new Node("wandering_prism_wisp", Wildlife.get(PrismWisp.DROP), null)),
            new Node("shelf_sea", Wildlife.get("meadow_seagrass_dry_leaf"), null,
                new Node("seafloor_velvet_colony", Wildlife.get(SeafloorVelvet.DROP), null),
                new Node("alga_raft_patch", Wildlife.get(AlgaRaft.DROP), null),
                new Node("meadow_seagrass", Wildlife.get("meadow_seagrass"), null,
                    new Node("select_grain", Wildlife.get("leaf_meal"), "select_grain",
                        new Node("leaf_target", Items.TARGET, "leaf_target"))),
                new Node("ribbonweed", Wildlife.get("ribbonweed"), null,
                    new Node("reef_cobble", Items.MOSSY_COBBLESTONE, "reef_cobble"),
                    new Node("dry", Wildlife.get("dried_ribbonweed"), "dry_ribbonweed")),
                new Node("resin_grass", Wildlife.get("resin_grass_resin"), null),
                new Node("roaming_reef", Wildlife.get("roaming_reef_fragment"), null,
                    new Node("roaming_reef_fossil_fragment", Wildlife.get(ReefStratum.CHIP), null)),
                new Node("cleaner_suckerfish", Wildlife.get("cleaner_suckerfish_mouth_disc"), null),
                new Node("aggregate_jellyfish", Wildlife.get("aggregate_jellyfish_colony_fragment"), null),
                new Node("green_beacon_colony", Wildlife.get(GreenBeacon.DROP), null),
                new Node("baitfish", Wildlife.get(Baitfish.DROP), null),
                new Node("knotfish", Wildlife.get(Knotfish.DROP), null),
                new Node("sluicefish", Wildlife.get(Sluicefish.DROP), null),
                new Node("vine_anemone", Wildlife.get(VineAnemone.DROP), null),
                new Node("thermocolor_fish", Wildlife.get(ThermocolorFish.DROP), null),
                new Node("cannon_lobe_fish", Wildlife.get(CannonLobeFish.DROP), null),
                new Node("cavitation_eel", Wildlife.get(CavitationEel.DROP), null),
                new Node("ridgeback_fish", Wildlife.get(Ridgeback.RAW), null,
                    new Node("roast_ridgeback_fish", Wildlife.get(Ridgeback.COOKED), "cooked_ridgeback_fish")),
                new Node("air_sac_jellyfish", Wildlife.get("air_sac_jellyfish_fragment"), null,
                    new Node("sewn_membrane", Items.PHANTOM_MEMBRANE, "sewn_membrane"),
                    new Node("jelly_eye", Items.FERMENTED_SPIDER_EYE, "jelly_eye"),
                    new Node("jelly_tear", Items.GHAST_TEAR, "jelly_tear")),
                new Node("bell_crown_drifter", Wildlife.get(StormBell.THREAD), null,
                    new Node("filament_lantern", Items.SEA_LANTERN, "filament_lantern"))),
            new Node("ocean", Items.HEART_OF_THE_SEA, null,
                new Node("grove", Miststar.TREE.get(), null,
                    new Node("scaffold", Items.SCAFFOLDING, "arc_scaffold"),
                    new Node("nursery", Miststar.SAPLING.get(), "sea_sapling"),
                    new Node("sac", Miststar.SAC.get(), null,
                        new Node("fiber", Miststar.FIBER.get(), null),
                        new Node("sea_tree_silver_sac_fragment", Wildlife.get(SacFragment.ID), null),
                        new Node("thread", Items.STRING, "fiber_string"),
                        new Node("hide", Items.LEATHER, "leather")),
                    new Node("craft", Miststar.PLANKS.get(), null,
                        new Node("timber", Miststar.TREE.get(), null),
                        new Node("branch", Miststar.BRANCH.get(), "branch_planks"),
                        new Node("boards", Miststar.PLANKS.get(), "sea_planks"),
                        new Node("sea_signs", Timber.SEA.items.get("hanging_sign").get(), "sea_hanging_sign"),
                        new Node("slab", Miststar.SLAB.get(), "sea_slab"),
                        new Node("panel", Miststar.PANEL.get(), "sea_panel"))),
                new Node("fish", Miststar.RAW_FISH.get(), null),
                new Node("anchorgrass", Wildlife.get("anchorgrass"), null,
                    new Node("seapaper", Items.PAPER, "anchorgrass_paper"),
                    new Node("dry", Wildlife.get("dried_anchorgrass"), "dry_anchorgrass")),
                new Node("white_tower_coral", Wildlife.get("white_tower_coral"), null,
                    new Node("reef_shards", Items.PRISMARINE_SHARD, "reef_shards")),
                new Node("luminous_colony", Wildlife.get("luminous_colony_powder"), null,
                    new Node("colony_dust", Items.GLOWSTONE_DUST, "colony_dust"),
                    new Node("reef_crystals", Items.PRISMARINE_CRYSTALS, "reef_crystals"),
                    new Node("current_rod", Items.BLAZE_ROD, "current_rod"),
                    new Node("current_powder", Items.GUNPOWDER, "current_powder"),
                    new Node("colony_frame", Items.GLOW_ITEM_FRAME, "colony_frame")),
                new Node("roost", Wildlife.get("anchorgrass"), null,
                    new Node("cloud_bloom_flower", Wildlife.get("cloud_bloom_flower"), null,
                        new Node("bloom_honey", Items.HONEY_BOTTLE, "bloom_honey"),
                        new Node("bloom_sugar", Items.SUGAR, "bloom_sugar"))),
                new Node("bladefin_pelagic_fish", Wildlife.get(Bladefin.FINS), null,
                    new Node("fin_stonecutter", Items.STONECUTTER, "fin_stonecutter")),
                new Node("silt_disc_animal", Wildlife.get(SeaDisc.LINING), null,
                    new Node("loosen_wool", Items.STRING, "loosen_wool")),
                new Node("sand_filter_mollusk", Wildlife.get(SandFilter.MEMBRANE), null),
                new Node("deep_gel_creature", Wildlife.get(AmbushAnimal.FILM), null),
                new Node("prismatic_reef_shark", Wildlife.get(PrismaticReefShark.DROP), null),
                new Node("silt_mimic", Wildlife.get(SiltMimic.DROP), null),
                new Node("sea_whorl_swarm", Wildlife.get(SeaWhorlSwarm.DROP), null),
                new Node("ancient_drill_crab", Wildlife.get(AncientDrillCrab.DROP), null),
                new Node("noctiluca_microbe", Wildlife.get(Noctiluca.DROP), null),
                new Node("abyssal_needle_swimmer", Wildlife.get(AmbushAnimal.REMAINS), null),
                new Node("porous_tubeworm", Wildlife.get(CurrentAnimal.TISSUE), null,
                    new Node("tubeworm_flakes", Wildlife.get(CurrentAnimal.FEED), "tubeworm_flakes")),
                new Node("fourarm_current_spinner", Wildlife.get(CurrentAnimal.EDGE), null,
                    new Node("spinner_shears", Items.SHEARS, "spinner_shears")),
                new Node("radiant_sea_scorpion", Wildlife.get(RadiantScorpion.SHELL), null,
                    new Node("timewheel_colony", Wildlife.get(Timewheel.LIVE), null,
                        new Node("timewheel_clock", Items.CLOCK, "timewheel_clock"))),
                new Node("triple_tube_fish", Wildlife.get("triple_tube_fish_sensory_tubes"), null),
                new Node("conetooth_cave_fish", Wildlife.get(Conetooth.DROP), null),
                new Node("bipolar_eel", Wildlife.get("bipolar_eel_small_bones"), null,
                    new Node("roast_bipolar_eel", Wildlife.get("cooked_bipolar_eel"), "cooked_bipolar_eel")),
                new Node("longbody_twistworm", Wildlife.get("longbody_twistworm_luminous_skin"), null),
                new Node("rockbed_disc_starfish", Wildlife.get("rockbed_disc_starfish_lobe"), null),
                new Node("swellback_whale", Wildlife.get(SwellbackWhale.DROP), null),
                new Node("sigh_whale", Wildlife.get("sigh_whale_filaments"), null),
                new Node("abyssal_lantern_squid", Wildlife.get("abyssal_lantern_squid_sucker"), null),
                new Node("shatterbone_squid", Wildlife.get("shatterbone_squid_bone_fragment"), null,
                    new Node("rejoin_bone", Items.BONE, "rejoin_bone")),
                new Node("ringfish", Wildlife.get(Ringfish.DROP), null),
                new Node("aurora_fish", Wildlife.get("aurora_fish_prism_film"), null)),
            new Node("polar_sea", Wildlife.get(IceBurrower.DROP), null,
                new Node("echo_basin_whale", Wildlife.get(EchoBasinWhale.DROP), null),
                new Node("iceberg_turtle", Wildlife.get("iceberg_turtle_scute"), null),
                new Node("ice_burrower", Wildlife.get(IceBurrower.DROP), null,
                    new Node("thaw_ice", Items.WATER_BUCKET, "thaw_ice"),
                    new Node("bind_blue_ice", Items.BLUE_ICE, "bind_blue_ice"))),
            new Node("wailing_gorge", Items.ECHO_SHARD, null),
            new Node("river", Wildlife.get("jawreed"), null,
                new Node("primordial_vine", Wildlife.get(PrimordialVine.NOTE), null),
                new Node("boat_lotus", Wildlife.get("boat_lotus_pad"), null),
                new Node("jawreed", Wildlife.get("jawreed"), null,
                    new Node("sweet", Items.SUGAR, null),
                    new Node("dry", Wildlife.get("dried_jawreed"), "dry_jawreed"),
                    new Node("reedpaper", Items.PAPER, "jawreed_paper")),
                new Node("dish_bloom", Wildlife.get("dish_bloom"), null,
                    new Node("dish_bloom_stone_basin", Wildlife.get(DishBasin.ID), "dish_bloom_stone_basin"),
                    new Node("disc_ink", Items.GLOW_INK_SAC, "disc_ink"),
                    new Node("disc_dust", Items.GLOWSTONE_DUST, "disc_dust")),
                new Node("leaper", Wildlife.get("leaper"), null,
                    new Node("jump", Wildlife.get("leaper_bucket"), null),
                    new Node("roast_leaper", Wildlife.get("cooked_leaper"), "cooked_leaper")),
                new Node("cliff_bubble", Wildlife.get(CliffBubble.DROP), null),
                new Node("cascade_bar_mouth", Wildlife.get(CascadeBarMouth.DROP), null),
                new Node("riffle_grappler", Wildlife.get(RiffleGrappler.DROP), null),
                new Node("hong_turtle", Wildlife.get(HongTurtle.DROP), null,
                    new Node("roast_hong_turtle", Wildlife.get(HongTurtle.COOKED), "cooked_hong_turtle")),
                new Node("fishing_beast", Wildlife.get(FishingBeast.DROP), null),
                new Node("silver_bream", Wildlife.get("silver_bream_meat"), null,
                    new Node("roast_silver_bream", Wildlife.get("cooked_silver_bream"), "cooked_silver_bream")),
                new Node("mudstripe_fish", Wildlife.get("mudstripe_fish_roe_strand"), null,
                    new Node("roast_mudstripe_fish", Wildlife.get("cooked_mudstripe_fish"), "cooked_mudstripe_fish")),
                new Node("whitestone_clam", Wildlife.get("whitestone_clam_meat"), null,
                    new Node("roast_whitestone_clam", Wildlife.get("cooked_whitestone_clam"), "cooked_whitestone_clam")),
                new Node("gilded_crown_turtle", Wildlife.get("gilded_crown_turtle_shell"), null))),
        new Node("aviary", Items.FEATHER, null,
            new Node("low_sky", Wildlife.get("cloud_dew"), null,
                new Node("crimson_ring_dragonbird", Wildlife.get(Dragonbird.DROP), null),
                new Node("mottled_plain_vulture", Wildlife.get(MottledPlainVulture.DROP), null),
                new Node("pelagic_wind_dancer", Wildlife.get(PelagicWindDancer.DROP), null),
                new Node("longneck_raptor", Wildlife.get(LongneckRaptor.DROP), null),
                new Node("irrigator_drake", Wildlife.get(IrrigatorDrake.MEAT), null,
                    new Node("roast_irrigator_drake", Wildlife.get("cooked_irrigator_drake"), "cooked_irrigator_drake")),
                new Node("blue_spine_drake", Wildlife.get(BlueSpineDrake.DROP), null),
                new Node("flutebeak_crane", Wildlife.get(FlutebeakCrane.DROP), null),
                new Node("grey_ring_crane", Wildlife.get(GreyRingCrane.DROP), null),
                new Node("sea_crow", Wildlife.get(SeaCrow.DROP), null,
                    new Node("roast_sea_crow", Wildlife.get(SeaCrow.COOKED), "cooked_sea_crow")),
                new Node("white_auk", Wildlife.get("auk_egg"), null,
                    new Node("wing", Wildlife.get("auk_feather"), "auk_brush"),
                    new Node("roast_white_auk", Wildlife.get("cooked_white_auk"), "cooked_white_auk"),
                    new Node("egg", Wildlife.get("auk_egg"), null),
                    new Node("sap_pie", Wildlife.get("syrup_pie"), "sap_pie"),
                    new Node("nectar_cake", Items.CAKE, "nectar_cake")),
                new Node("celestial_songbird", Wildlife.get("celestial_songbird_feather"), null),
                new Node("polar_gull", Wildlife.get("polar_gull_feather"), null,
                    new Node("roast_polar_gull", Wildlife.get("cooked_polar_gull"), "cooked_polar_gull"),
                    new Node("ice_gull", Items.SUSPICIOUS_STEW, "ice_gull")),
                new Node("prism_dancer", Wildlife.get(PrismDancer.DROP), null),
                new Node("strata_wing_drake", Wildlife.get(StrataWingDrake.DROP), null),
                new Node("mistwing_luan", Wildlife.get(MistwingLuan.DROP), null),
                new Node("gilded_cliff_bird", Wildlife.get(GildedCliffBird.DROP), null),
                new Node("taiji_bird", Wildlife.get("taiji_bird_feather_pair"), null,
                    new Node("taiji_dye", Items.BLACK_DYE, "taiji_dye")),
                new Node("giant_sphere_alga", Wildlife.get("giant_sphere_alga_root_net"), null,
                    new Node("alga_gust", Items.BREEZE_ROD, "alga_gust")),
                new Node("living_flying_disc", Wildlife.get(LivingFlyingDisc.DROP), null),
                new Node("pale_hover_orb", Wildlife.get(SkyReaper.REMAINS), null,
                    new Node("polar_compass", Items.COMPASS, "polar_compass")),
                new Node("shimmer_mote_colony", Wildlife.get(ShimmerMoteColony.DROP), null),
                new Node("eclipse_bee", Wildlife.get(EclipseBee.SHELL), null,
                    new Node("comb_wax", Items.HONEYCOMB, "comb_wax")),
                new Node("eclipse_colony", Wildlife.get(EclipseColony.PLATE), null),
                new Node("cloud_swallow", Wildlife.get("cloud_dew"), null,
                    new Node("dew_tear", Items.GHAST_TEAR, "dew_tear")),
                new Node("thunder_shock", Wildlife.get("flicker_mist_egg"), null),
                new Node("flicker_mist", Wildlife.get("charged_mist"), null,
                    new Node("mote_pearl", Wildlife.get("flicker_mist_motes"), "mote_pearl"),
                    new Node("mist_pearl", Items.ENDER_PEARL, "mist_pearl"))),
            new Node("cloud_vault", Items.ELYTRA, null,
                new Node("sea_jet_hunter", Wildlife.get(SeaJetHunter.DROP), null),
                new Node("sky_light_filter_volume", Wildlife.get(SkyLightFilter.DROP), null),
                new Node("phantom_plume_qiyi", Wildlife.get(PhantomPlumeQiyi.DROP), null),
                new Node("pinnacle_bird", Wildlife.get(PinnacleBird.DROP), null),
                new Node("sky_cone_snail", Wildlife.get(SkyConeSnail.DROP), null))),
        new Node("cosmos", Items.NETHER_STAR, null,
            new Node("past_cocoon", null, null,
                new Node("space_lattice", null, null),
                new Node("space_dissociation_enzyme", null, null),
                new Node("universe_end", null, null),
                new Node("endseer", Wildlife.get(Endseer.DROP), null)),
            new Node("world_tianyuan", Wildlife.get(QuartzEdgeButterfly.DROP), null,
                new Node("primordial_origin", Wildlife.get(PrimordialOrigin.DROP), null),
                new Node("ancient_tianyuan_crystal_folk", Wildlife.get(TianyuanRecord.DROP), null),
                new Node("tianyuan_nexus", null, null),
                new Node("tianyuan_common_abyssfolk", Wildlife.get(Abyssfolk.DROP), null),
                new Node("tianyuan_ringeye_folk", Wildlife.get(Ringeye.DROP), null),
                new Node("tianyuan_sightwright", Wildlife.get(Sightwright.DROP), null),
                new Node("tianyuan_star_envoy", Wildlife.get(StarEnvoy.DROP), null),
                new Node("quartz_edge_butterfly", Wildlife.get(QuartzEdgeButterfly.DROP), null)),
            new Node("world_shiji", Wildlife.get(HoverSeed.DROP), null,
                new Node("crowned_refuge_folk", Wildlife.get(RefugeLink.DROP), null),
                new Node("dull_sedge", Wildlife.get(DullSedge.ID), null),
                new Node("magnet_grass", Wildlife.get("magnet_grass_fibers"), null,
                    new Node("static_thread", Items.STRING, "static_thread")),
                new Node("hover_seed", Wildlife.get(HoverSeed.DROP), null),
                new Node("stasis_decomposer_colony_dome", Wildlife.get(StasisDecomposer.DROP), null),
                new Node("cloud_weaver", Wildlife.get(SkybridgeFlyer.FILM), null),
                new Node("jixing_glider", Wildlife.get(SkybridgeFlyer.VANE), null)),
            new Node("world_xistar", Wildlife.get(Highforest.BUD), null,
                new Node("lingting", Wildlife.get(Lingting.DROP), null,
                    new Node("xi_relics", null, null)),
                new Node("highforest_shell_grove", Wildlife.get(Highforest.BUD), null),
                new Node("hakun_sky_drifter", Wildlife.get("hakun_sky_drifter_fin"), null),
                new Node("chaka_creature", Wildlife.get("chaka_creature_ear_plume"), null),
                new Node("shifting_hound", Wildlife.get("shifting_hound_photoscale"), null)),
            new Node("world_tianshuo", Wildlife.get(DuskCarpet.ID), null,
                new Node("dark_lantern", Wildlife.get(DarkLantern.DROP), null),
                new Node("glimmer_sheet_folk", Wildlife.get(GlimmerSheet.DROP), null),
                new Node("atmospheric_canopy_puff", null, null),
                new Node("ocean_star_folk", Wildlife.get(OceanStarFolk.DROP), null),
                new Node("dusk_carpet_colony", Wildlife.get(DuskCarpet.ID), null),
                new Node("sea_chaff_bug", Wildlife.get(SeaChaffBug.DROP), null),
                new Node("flute_beast", Wildlife.get(OceanStock.PORTION), null),
                new Node("island_lizard", Wildlife.get(OceanStock.CUT), null)),
            new Node("world_watermoon", Wildlife.get(WatermoonMat.ID), null,
                new Node("watermoon_cloud_folk", Wildlife.get(CloudFolk.DROP), null),
                new Node("watermoon_surface_mat", Wildlife.get(WatermoonMat.ID), null),
                new Node("mercury_wing_butterfly", Wildlife.get(MercuryWing.DROP), null),
                new Node("dormant_sentinel", null, null,
                    new Node("sentinel_echo", null, null))),
            new Node("world_horizon", Wildlife.get(SilverCrystalVortex.DROP), null,
                new Node("horizon_579", Wildlife.get(HorizonFolk.DROP), null),
                new Node("silver_crystal_vortex", Wildlife.get(SilverCrystalVortex.DROP), null,
                    new Node("veilrealm_bark_sample", null, null)),
                new Node("nightmare_drake", Wildlife.get(NightmareDrake.DROP), null),
                new Node("living_mist_fen", Wildlife.get(MistFen.DROP), null)),
            new Node("world_hong", Wildlife.get(IrisRecord.DROP), null,
                new Node("iridescent_star_folk", Wildlife.get(IrisRecord.DROP), null),
                new Node("driftform_soft_ripple_specimen", Wildlife.get(DriftLens.DROP), null)),
            new Node("world_black_mountain", Wildlife.get(SiphonAlgae.ID), null,
                new Node("black_mountain_folk", Wildlife.get(BlackMountainFolk.DROP), null),
                new Node("siphon_algae", Wildlife.get(SiphonAlgae.ID), null,
                    new Node("blackmountain_section_codex", null, null))),
            new Node("world_yuxing", Wildlife.get(CryogenicBeast.FUR), null,
                new Node("cryogenic_beast", Wildlife.get(CryogenicBeast.FUR), null),
                new Node("cryogenic_flag_symbiont", Wildlife.get(FlagSymbiont.VEIL), null)),
            new Node("world_moonclack", Wildlife.get(Moonclack.DROP), null,
                new Node("moonclack_species", Wildlife.get(Moonclack.DROP), null),
                new Node("star_gatherer", Wildlife.get(StarGatherer.DROP), null)),
            new Node("world_fourth_sector", Wildlife.get(Eversleeper.DROP), null,
                new Node("yixing_civilian_species", Wildlife.get(Yixing.DROP), null),
                new Node("eversleeper", Wildlife.get(Eversleeper.DROP), null),
                new Node("false_star_machine", null, null),
                new Node("eraser_construct_neutral", Wildlife.get(Eraser.DROP), null)),
            new Node("world_star_alliances", Wildlife.get(Whisperer.DROP), null,
                new Node("crystal_whisperer_folk", Wildlife.get(Whisperer.DROP), null),
                new Node("ironspine", Wildlife.get(Ironspine.DROP), null),
                new Node("inkshade", Wildlife.get(Inkshade.DROP), null),
                new Node("cranial_dome_folk", Wildlife.get(CranialDome.DROP), null),
                new Node("oronde_villager", Wildlife.get(OrondeVillager.DROP), null),
                new Node("youhai_folk", Wildlife.get(Youhai.DROP), null),
                new Node("vinefolk", Wildlife.get(Vinefolk.DROP), null),
                new Node("trifocal_folk", Wildlife.get(Trifocal.DROP), null),
                new Node("millennium_bi", Wildlife.get(MillenniumBi.DROP), null),
                new Node("clan_wake_record", Wildlife.get(WakeRecord.DROP), null),
                new Node("ringworld_orb", Wildlife.get(RingworldOrb.DROP), null),
                new Node("imitation_vessel", Wildlife.get(ImitationVessel.DROP), null)),
            new Node("world_ultimate_realms", Wildlife.get(StarElf.DROP), null,
                new Node("star_elf", Wildlife.get(StarElf.DROP), null),
                new Node("stellar_plasma_folk", Wildlife.get(CrystalSoul.CODEX), null),
                new Node("quasar_gel_folk", Wildlife.get(QuasarGel.DROP), null),
                new Node("magnet_melt_folk", Wildlife.get(MeltLink.DROP), null),
                new Node("light_excavator", Wildlife.get(LightExcavator.DROP), null),
                new Node("soul_modulator", null, null),
                new Node("dark_voice", null, null),
                new Node("architect", null, null)),
            new Node("world_galactic_core", Wildlife.get(OriginSpore.DROP), null,
                new Node("origin_spore_drifting_cloud", Wildlife.get(OriginSpore.DROP), null,
                    new Node("yikong_disc_observation_folio", null, null)),
                new Node("stellar_migrant_avian", Wildlife.get("stellar_migrant_feather"), null),
                new Node("stellar_aurora_drifter", Wildlife.get(AuroraDrifter.DROP), null),
                new Node("string_flash_swarm", Wildlife.get(StringFlash.CHART), null),
                new Node("fractal_veil_dust", Wildlife.get(FractalDust.SILK), null),
                new Node("pulsar_tree", null, null),
                new Node("stellar_spot", null, null),
                new Node("attention_flyby_organism", null, null),
                new Node("stellar_echo_mote", Wildlife.get(EchoMote.DROP), null),
                new Node("velocity_fold_web", null, null)),
            new Node("mist_star_orbit", Items.ENDER_EYE, null,
                new Node("flowing_crystal", Wildlife.get(FlowingCrystal.SHARD), null),
                new Node("celestial_demon", Wildlife.get("celestial_demon_carapace_strip"), null))),
        civilization(),
        architecture(),
        new Node("conditions", Wildlife.get(BeastMilk.SUNBACK), null,
                new Node("status_frostbite", Items.POWDER_SNOW_BUCKET, null),
                new Node("status_electric_shock", Items.LIGHTNING_ROD, null),
                new Node("status_radiation", Wildlife.get(PinnacleBird.DROP), null),
                new Node("status_lunar_vacuum", Wildlife.get("eva_helmet"), null),
                new Node("status_hypoxia", Wildlife.get(Suit.TANK), null),
                new Node("status_lunar_heat", Wildlife.get("eva_chestplate"), null),
                new Node("status_amphibious", Wildlife.get("feast_wild_pot"), null),
                new Node("status_blood_scent", Items.RED_DYE, null),
                new Node("status_hooked_roots", Items.SHEARS, null),
                new Node("status_rainforest_outcast", Wildlife.get(MistwingLuan.DROP), null),
                new Node("status_plume_trance", Wildlife.get(PhantomPlumeQiyi.DROP), null),
                new Node("status_abyssal_venom", Wildlife.get(AmbushAnimal.REMAINS), null),
                new Node("status_gale_poise", null, null),
                new Node("status_carapace_ward", null, null),
                new Node("status_night_keen", null, null),
                new Node("status_polar_insulation", null, null)),
        new Node("cond_enchantments_overview", Items.ENCHANTED_BOOK, null,
            new Node("realm_banes", Items.DIAMOND_SWORD, null,
                new Node("enchantment_land_bane", null, null),
                new Node("enchantment_sea_bane", null, null),
                new Node("enchantment_sky_bane", null, null),
                new Node("enchantment_cosmos_bane", null, null)),
            new Node("specialized_inscriptions", Items.LAPIS_LAZULI, null,
                new Node("enchantment_wind_glide", null, null),
                new Node("enchantment_night_ward", null, null),
                new Node("enchantment_shell_breaker", null, null),
                new Node("enchantment_warm_vein", null, null),
                new Node("enchantment_arc_grounding", null, null),
                new Node("enchantment_swift_volley", null, null),
                new Node("enchantment_mercy", null, null),
                new Node("enchantment_heavy_lure", null, null),
                new Node("enchantment_rare_lure", null, null))),
        new Node("weather", Items.WIND_CHARGE, null,
            new Node("weather_regional", Items.COMPASS, null,
                new Node("weather_blizzard", Items.POWDER_SNOW_BUCKET, null),
                new Node("weather_vortex", Items.LIGHTNING_ROD, null),
                new Node("weather_sandstorm", Items.SAND, null),
                new Node("weather_canopy_rain", Wildlife.get("rain_canopy_root"), null),
                new Node("weather_tornado", Items.WIND_CHARGE, null),
                new Node("weather_ocean_storm", Items.HEART_OF_THE_SEA, null),
                new Node("weather_sea_fog", Items.OAK_BOAT, null),
                new Node("weather_radiation", Wildlife.get("cinder_red_mycelial_felt_tuft"), null),
                new Node("weather_star_thunder", Items.WATER_BUCKET, null)),
            new Node("weather_bio", Wildlife.get("cloud_dew"), null,
                new Node("weather_dawn_fog", Wildlife.get(DawnMist.DEW), null),
                new Node("weather_warmth", Wildlife.get(ThawTree.LEAF), null),
                new Node("weather_cloud_rain", Wildlife.get("cloud_dew"), null),
                new Node("weather_thunderhead", Wildlife.get("charged_mist"), null)),
            new Node("weather_lunar", Items.FIRE_CHARGE, null,
                new Node("weather_meteor", Items.PACKED_ICE, null),
                new Node("weather_fire_rain", Items.FIRE_CHARGE, null),
                new Node("weather_moon_storm", Items.LIGHTNING_ROD, null))),
        new Node("planet", null, null,
            new Node("sun", null, null),
            new Node("star_eye", null, null),
            new Node("shuanglin", null, null),
            new Node("gangli", null, null),
            new Node("qingshang", null, null),
            new Node("nie", null, null),
            new Node("chi", null, null),
            new Node("cang", null, null),
            new Node("jie", null, null),
            new Node("qiong", null, null),
            new Node("yu", null, null)),
        new Node("terminal", Miststar.PDA.get(), "pda",
            new Node("tech_tier1", null, null)),
        new Node("tech1_weapons", Wildlife.get("flowing_crystal_sword"), null,
            new Node("melee_weapons", Wildlife.get("flowing_crystal_sword"), null,
                new Node("ironbark_sword", Wildlife.get("ironbark_sword"), "ironbark_sword"),
                new Node("flowing_crystal_sword", Wildlife.get("flowing_crystal_sword"), "flowing_crystal_sword"),
                new Node("pinnacle_bird_feather", Wildlife.get(PinnacleBird.DROP), null)),
            new Node("ranged_weapons", Wildlife.get(FieldArchery.LONG), null,
                new Node("field_archery", Wildlife.get(FieldArchery.SHORT), null,
                    new Node("arcbamboo_bow", Wildlife.get("arcbamboo_bow"), "arcbamboo_bow"),
                    new Node("silverweb_bow", Wildlife.get("silverweb_bow"), "silverweb_bow"),
                    new Node("qiyue_longbow", Wildlife.get("qiyue_longbow"), "qiyue_longbow"),
                    new Node("firegod_burst_arrow", Wildlife.get("firegod_burst_arrow"), "firegod_burst_arrow"),
                    new Node("silkbind_arrow", Wildlife.get("silkbind_arrow"), "silkbind_arrow"),
                    new Node("prismcoat_arrow", Wildlife.get("prismcoat_arrow"), "prismcoat_arrow"),
                    new Node("echo_lure_arrow", Wildlife.get("echo_lure_arrow"), "echo_lure_arrow"),
                    new Node("bell_crown_arrow", Wildlife.get("bell_crown_arrow"), "bell_crown_arrow")),
                new Node("ranged_gear", Wildlife.get("thorn_blowpipe"), null,
                    new Node("thorn_blowpipe", Wildlife.get("thorn_blowpipe"), "thorn_blowpipe"),
                    new Node("thorn_dart", Wildlife.get("thorn_dart"), "thorn_dart"),
                    new Node("venom_dart", Wildlife.get("venom_dart"), "venom_dart"),
                    new Node("frost_dart", Wildlife.get("frost_dart"), "frost_dart"),
                    new Node("bounce_sling", Wildlife.get("bounce_sling"), "bounce_sling"),
                    new Node("spinner_boomerang", Wildlife.get("spinner_boomerang"), "spinner_boomerang")))),
        new Node("tech1_armor", Wildlife.get("flowing_crystal_chestplate"), null,
            new Node("bio_armor", Wildlife.get("bellhart_hide_chestplate"), null,
                new Node("vine_armor", Wildlife.get(WovenGear.VINE), null,
                    new Node("heartbind_inner_vine_garment", Wildlife.get(WovenGear.VINE), "heartbind_inner_vine_garment"),
                    new Node("ironbark_chestplate", Wildlife.get("ironbark_chestplate"), "ironbark_chestplate")),
                new Node("hide_armor", Wildlife.get("bellhart_hide_chestplate"), null,
                    new Node("snowdisc_hide_chestplate", Wildlife.get("snowdisc_hide_chestplate"), "snowdisc_hide_chestplate"),
                    new Node("sunback_hide_chestplate", Wildlife.get("sunback_hide_chestplate"), "sunback_hide_chestplate"),
                    new Node("leafback_hide_chestplate", Wildlife.get("leafback_hide_chestplate"), "leafback_hide_chestplate"),
                    new Node("bellhart_hide_chestplate", Wildlife.get("bellhart_hide_chestplate"), "bellhart_hide_chestplate"),
                    new Node("volt_runner_hide_chestplate", Wildlife.get("volt_runner_hide_chestplate"), "volt_runner_hide_chestplate"),
                    new Node("white_ridge_hide_chestplate", Wildlife.get("white_ridge_hide_chestplate"), "white_ridge_hide_chestplate"),
                    new Node("roost_hide_chestplate", Wildlife.get("roost_hide_chestplate"), "roost_hide_chestplate"),
                    new Node("hong_turtle_hide_chestplate", Wildlife.get("hong_turtle_hide_chestplate"), "hong_turtle_hide_chestplate"),
                    new Node("swellback_whale_hide_chestplate", Wildlife.get("swellback_whale_hide_chestplate"), "swellback_whale_hide_chestplate"),
                    new Node("stonehide_hide_chestplate", Wildlife.get("stonehide_hide_chestplate"), "stonehide_hide_chestplate"),
                    new Node("burrow_trap_hide_chestplate", Wildlife.get("burrow_trap_hide_chestplate"), "burrow_trap_hide_chestplate"),
                    new Node("furball_hide_chestplate", Wildlife.get("furball_hide_chestplate"), "furball_hide_chestplate"),
                    new Node("sunback_winter_cloak", Wildlife.get(CrystalGear.COAT), "sunback_winter_cloak"),
                    new Node("shadow_fox_ceremonial_garment", Wildlife.get(WovenGear.FOX), "shadow_fox_ceremonial_garment")),
                new Node("carapace_armor", Wildlife.get("flowing_crystal_chestplate"), null,
                    new Node("crown_helmet", Items.TURTLE_HELMET, "crown_helmet"),
                    new Node("flowing_crystal_chestplate", Wildlife.get("flowing_crystal_chestplate"), "flowing_crystal_chestplate"))),
            new Node("tech_armor", Wildlife.get("siphon_algae_chestplate"), null,
                new Node("lead_chestplate", Wildlife.get("lead_chestplate"), "lead_chestplate"),
                new Node("siphon_algae_chestplate", Wildlife.get("siphon_algae_chestplate"), "siphon_algae_chestplate"),
                new Node("diving_chestplate", Wildlife.get("diving_chestplate"), "diving_chestplate")),
            new Node("flight_gear", Wildlife.get("canopy_star_wings"), null,
                new Node("ghost_mouse_glider", Wildlife.get("ghost_mouse_glider"), "ghost_mouse_glider",
                    new Node("thornfruit_jet_pack", Wildlife.get("thornfruit_jet_pack"), "thornfruit_jet_pack",
                        new Node("canopy_pulse_wings", Wildlife.get("canopy_pulse_wings"), "canopy_pulse_wings",
                            new Node("canopy_star_wings", Wildlife.get("canopy_star_wings"), "canopy_star_wings")))),
                new Node("sew_elytra", Items.ELYTRA, "sew_elytra"))),
        new Node("tech1_tools", Wildlife.get("ironbark_pickaxe"), null,
            new Node("standard_tools", Wildlife.get("flowing_crystal_pickaxe"), null,
                new Node("ironbark_pickaxe", Wildlife.get("ironbark_pickaxe"), "ironbark_pickaxe"),
                new Node("flowing_crystal_pickaxe", Wildlife.get("flowing_crystal_pickaxe"), "flowing_crystal_pickaxe")),
            new Node("fishing", Wildlife.get("ironbark_spinning_rod"), "ironbark_spinning_rod",
                new Node("fishing_bait", Wildlife.get("spinner_bait"), null,
                        SeaFishing.BAITS.stream().map(id->new Node(id,Wildlife.get(id),null)).toArray(Node[]::new)),
                new Node("flowing_crystal_fishing_rod", Wildlife.get("flowing_crystal_fishing_rod"), "flowing_crystal_fishing_rod")),
            new Node("storage_tools", StasisJar.READY.get(), null,
                new Node("stasis_jar", StasisJar.READY.get(), "stasis_jar"),
                new Node("furball_wallet", Wildlife.get("furball_wallet"), "furball_wallet"),
                new Node("remedy_case", Wildlife.get("remedy_case"), "remedy_case")),
            new Node("mobility_tools", Wildlife.get("wake_fins"), null,
                new Node("wake_fins", Wildlife.get("wake_fins"), "wake_fins"),
                new Node("brachiation_grips", Wildlife.get("brachiation_grips"), "brachiation_grips"),
                new Node("snow_skim", Wildlife.get("snow_skim"), "snow_skim"),
                new Node("stone_mooring", Wildlife.get("stone_mooring"), "stone_mooring"),
                new Node("saddle", Items.SADDLE, null)),
            new Node("layout_tools", Wildlife.get("lacquer_line"), null,
                new Node("lacquer_line", Wildlife.get("lacquer_line"), "lacquer_line"),
                new Node("bone_compass", Wildlife.get("bone_compass"), "bone_compass"),
                new Node("spire_divider", Wildlife.get("spire_divider"), "spire_divider")),
            new Node("utility_tools", Wildlife.get("skyprint_slate"), null,
                new Node("skyprint_slate", Wildlife.get("skyprint_slate"), "skyprint_slate"),
                new Node("shoal_gauge", Wildlife.get("shoal_gauge"), "shoal_gauge"),
                new Node("sifting_frame", Wildlife.get("sifting_frame"), "sifting_frame"),
                new Node("beak_ewer", Wildlife.get("beak_ewer"), "beak_ewer"),
                new Node("wing_spanner", Wildlife.get("wing_spanner"), "wing_spanner"),
                new Node("tritube_nozzle", Wildlife.get("tritube_nozzle"), "tritube_nozzle"),
                new Node("tail_feeler", Wildlife.get("tail_feeler"), "tail_feeler"),
                new Node("thaw_caddy", Wildlife.get("thaw_caddy"), "thaw_caddy"),
                new Node("bellhart_pillow", Wildlife.get("bellhart_pillow"), "bellhart_pillow"),
                new Node("needle_lanyard", Wildlife.get("needle_lanyard"), "needle_lanyard"))),
        new Node("tech1_farming", Items.IRON_HOE, null,
            new Node("farm_husbandry", Items.IRON_HOE, null,
                new Node("berry_farming", Wildlife.get("irrigator_violet_berry"), null),
                new Node("vinefruit_seeds", Wildlife.get("vinefruit_seeds"), "vinefruit_seeds"),
                new Node("adhesive_gourd_seeds", Wildlife.get("adhesive_gourd_seeds"), "adhesive_gourd_seeds"),
                new Node("line_leaf_farming", Wildlife.get("line_leaf_grass_seeds"), null),
                new Node("dune_pattern_farming", Wildlife.get("dune_pattern_grass_seeds"), null),
                new Node("resin_farming", Wildlife.get("resin_grass_seeds"), null),
                new Node("bubblecap_farming", Wildlife.get(Bubblecap.FOOD), null),
                new Node("cracklefruit_farming", Wildlife.get(FieldCrackle.SEEDS), null),
                new Node("cloud_bloom_farming", Wildlife.get(BloomSeed.PARASOL), null)),
            new Node("indigo_farming", Wildlife.get("indigo_mat_soil"), null,
                new Node("giant_fruit", Wildlife.get(NativeCrops.GIANT), null)),
            new Node("livestock_milk", Wildlife.get(BeastMilk.SUNBACK), null)),
        CuisineGuide.page(),
        new Node("tech1_brewing", Items.BREWING_STAND, null,
            new Node("bottle_nectar", Items.HONEY_BOTTLE, "bottle_nectar"),
            new Node("hold_vapor", Items.DRAGON_BREATH, "hold_vapor"),
            new Node("gilded_light", Wildlife.get("gilded_lumen"), "gilded_light"),
            new Node("gilded_honey", Wildlife.get("golden_nectar"), "gilded_honey")),
        new Node("tech1_materials", Wildlife.get(Ironbark.INGOT), null,
            new Node("ironbark_blank", Wildlife.get(Ironbark.BLANK), "ironbark_blank",
                new Node("ironbark_ingot", Wildlife.get(Ironbark.INGOT), "ironbark_ingot")),
            new Node("minerals", Items.DIAMOND_ORE, null, minerals()),
            new Node(AlloyGuide.ROOT, Wildlife.get("bronze_ingot"), null, alloys()),
            new Node(AlloyGuide.RARE_ROOT, Wildlife.get("cerium_ingot"), null, specimens(AlloyGuide.RARE_EARTHS)),
            new Node("mineral_sands", Minerals.item("quartz_sand"), null,
                new Node("mineral_quartz_sand", Minerals.item("quartz_sand"), null),
                new Node("mineral_oil_sand", Minerals.item("oil_sand"), null)),
            new Node("natural_fluids", Wildlife.get("crude_oil_bucket"), null,
                new Node("mineral_crude_oil", Wildlife.get("crude_oil_bucket"), null),
                new Node("mineral_natural_gas", Wildlife.get("gas_sandstone"), null),
                new Node("mineral_molten_sulfur", Wildlife.get("molten_sulfur_bucket"), null)),
            new Node("local_materials", Items.ENDER_EYE, null,
                new Node("braided_stems", Items.STRING, "braided_stems"),
                new Node("fold_shell", Items.SHULKER_SHELL, "fold_shell"),
                new Node("inland_shards", Items.PRISMARINE_SHARD, "inland_shards",
                    new Node("tide_heart", Items.HEART_OF_THE_SEA, "tide_heart",
                        new Node("crown_conduit", Items.CONDUIT, "crown_conduit"))),
                new Node("crystal_star", Items.NETHER_STAR, "crystal_star"),
                new Node("porous_sand", Items.SOUL_SAND, null,
                    new Node("compact_soil", Items.SOUL_SOIL, "compact_soil")),
                new Node("deep_strata", Items.ANCIENT_DEBRIS, null,
                    new Node("cave_drips", Items.POINTED_DRIPSTONE, null),
                    new Node("first_upgrade", Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE, "first_upgrade"))),
            new Node("set_glue", Items.SLIME_BALL, "set_glue",
                new Node("woven_web", Items.COBWEB, "woven_web"),
                new Node("press_comb", Items.HONEYCOMB, "press_comb"))),
        new Node("tech1_machines", IronbarkFurnace.ITEM.get(), null,
            new Node("machine_age_wood", MachineGuide.item("wood_mill"), null,
                new Node("machine_age_stone", MachineGuide.item("stone_mill"), null,
                    new Node("machine_age_iron", MachineGuide.item("iron_mill"), null,
                        new Node("machine_age_cnc", MachineGuide.item("cnc_mill"), null,
                            new Node("machine_age_super", MachineGuide.item("super_mill"), null,
                                new Node("machine_age_vein", MachineGuide.item("vein_mill"), null)))))),
            new Node("machine_workshop", MachineGuide.item("metal_crafting_table"), null,
                new Node("ironbark_furnace", IronbarkFurnace.ITEM.get(), "ironbark_furnace"),
                new Node("star_enchanting_table", StarEnchanting.ITEM.get(), "star_enchanting_table"),
                new Node("metal_crafting_table", MachineGuide.item("metal_crafting_table"), "metal_crafting_table"),
                new Node("machine_wrench", MachineGuide.item("super_machine_wrench"), "wood_machine_wrench"),
                new Node("machine_sawmill", MachineGuide.item("super_sawmill"), "wood_sawmill"),
                new Node("machine_assembler", MachineGuide.item("super_assembler"), "iron_assembler")),
            new Node("machine_processing", MachineGuide.item("super_mill"), null,
                new Node("machine_mill", MachineGuide.item("super_mill"), "wood_mill"),
                new Node("machine_kiln", MachineGuide.item("super_kiln"), "wood_kiln"),
                new Node("machine_alloy", MachineGuide.item("super_alloy"), "wood_alloy"),
                new Node("machine_sifter", MachineGuide.item("super_sifter"), "wood_sifter"),
                new Node("machine_press", MachineGuide.item("super_press"), "wood_press")),
            new Node("machine_shaping", MachineGuide.item("super_roller"), null,
                new Node("machine_molder", MachineGuide.item("super_molder"), "stone_molder"),
                new Node("machine_fitter", MachineGuide.item("super_fitter"), "iron_fitter"),
                new Node("machine_roller", MachineGuide.item("super_roller"), "iron_roller"),
                new Node("machine_wiremill", MachineGuide.item("super_wiremill"), "iron_wiremill"),
                new Node("machine_melter", MachineGuide.item("super_melter"), "iron_melter"),
                new Node("machine_caster", MachineGuide.item("super_caster"), "iron_caster")),
            new Node("machine_fluids", MachineGuide.item("super_pump"), null,
                new Node("machine_squeezer", MachineGuide.item("super_squeezer"), "wood_squeezer"),
                new Node("machine_electrolyzer", MachineGuide.item("super_electrolyzer"), "iron_electrolyzer"),
                new Node("machine_filler", MachineGuide.item("super_filler"), "iron_filler"),
                new Node("machine_pump", MachineGuide.item("super_pump"), "iron_pump"),
                new Node("machine_rock_former", MachineGuide.item("super_rock_former"), "iron_rock_former"),
                new Node("machine_freezer", MachineGuide.item("super_freezer"), "iron_freezer"))),
        new Node("tech1_factories", superPart("bed"), null,
            new Node("machine_assembly", superPart("bed"), null,
                factoryPart("bed"),factoryPart("mast"),factoryPart("duct"),factoryPart("coil"),factoryPart("prism")),
            new Node("machine_modules", superPart("drive"), null,
                factoryPart("drive"),factoryPart("return"),factoryPart("catch"),factoryPart("enrich")),
            new Node("factory_ore_lines", superPart("wash"), null,
                factoryPart("wash"),factoryPart("flotation"),factoryPart("sorting"),factoryPart("fraction"),factoryPart("micronizer")),
            new Node("factory_forming_lines", superPart("vacuum"), null,
                factoryPart("lathe"),factoryPart("optics"),factoryPart("vacuum"),factoryPart("evaporation")),
            new Node("factory_microfab_lines", superPart("lithography"), null,
                factoryPart("etch"),factoryPart("lithography"),factoryPart("coating"),factoryPart("deposition")),
            new Node("factory_thermal_lines", superPart("cryo"), null,
                factoryPart("annealing"),factoryPart("cryo"),factoryPart("resonance")),
            new Node("factory_process_lines", superPart("distillation"), null,
                factoryPart("drilling"),factoryPart("distillation"),factoryPart("cracking"),
                factoryPart("polymerization"),factoryPart("compression"),factoryPart("liquefaction"))),
        new Node("tech1_power", MachineGuide.item("super_generator"), null,
            new Node("machine_power", MachineGuide.item("super_generator"), null,
                new Node("machine_generator", MachineGuide.item("super_generator"), "iron_generator"),
                new Node("machine_geothermal_generator", MachineGuide.item("super_geothermal_generator"), "iron_geothermal_generator"),
                new Node("machine_biomass_generator", MachineGuide.item("super_biomass_generator"), "iron_biomass_generator"),
                new Node("machine_solar_generator", MachineGuide.item("super_solar_generator"), "iron_solar_generator"),
                new Node("machine_hand_generator", MachineGuide.item("super_hand_generator"), "iron_hand_generator"),
                new Node("machine_isotope_generator", MachineGuide.item("super_isotope_generator"), "cnc_isotope_generator")),
            new Node("power_storage", MachineGuide.item("super_cell"), null,
                new Node("machine_cell", MachineGuide.item("super_cell"), "iron_cell"),
                new Node("machine_battery", MachineGuide.item("super_battery"), "iron_battery")),
            new Node("power_renewable_stations", superPart("wind"), null,
                factoryPart("wind"),factoryPart("hydro"),factoryPart("geothermal"),factoryPart("solar")),
            new Node("power_thermal_stations", superPart("turbine"), null,
                factoryPart("biomass"),factoryPart("turbine"),factoryPart("gas_turbine"),factoryPart("combined_cycle")),
            new Node("power_nuclear_stations", superPart("fusion"), null,
                factoryPart("fission",new Node("nuclear_accident",Wildlife.get("spent_fuel_rod"),null)),
                factoryPart("fusion"))),
        new Node("tech1_compute", MachineGuide.item("super_server"), null,
            new Node("compute_core", MachineGuide.item("super_server"), null,
                new Node("machine_server", MachineGuide.item("super_server"), "cnc_server")),
            new Node("compute_array", MachineGuide.item("super_cooling_unit"), null,
                new Node("machine_server_rack", MachineGuide.item("super_server_rack"), "cnc_server_rack"),
                new Node("machine_cable_tray", MachineGuide.item("super_cable_tray"), "cnc_cable_tray"),
                new Node("machine_cooling_unit", MachineGuide.item("super_cooling_unit"), "cnc_cooling_unit"))),
        new Node("tech1_logistics", MachineGuide.item("super_item_pipe"), null,
            new Node("machine_pipes", MachineGuide.item("super_item_pipe"), null,
                new Node("machine_item_pipe", MachineGuide.item("super_item_pipe"), "wood_item_pipe"),
                new Node("machine_liquid_pipe", MachineGuide.item("super_liquid_pipe"), "wood_liquid_pipe"),
                new Node("machine_gas_pipe", MachineGuide.item("super_gas_pipe"), "wood_gas_pipe"),
                new Node("machine_energy_pipe", MachineGuide.item("super_energy_pipe"), "iron_energy_pipe"),
                new Node("machine_compute_pipe", MachineGuide.item("super_compute_pipe"), "cnc_compute_pipe"),
                new Node("machine_bundle_pipe", MachineGuide.item("super_bundle_pipe"), "wood_bundle_pipe")),
            new Node("logistics_devices", MachineGuide.item("super_logistics_driver"), null,
                new Node("machine_logistics_driver", MachineGuide.item("super_logistics_driver"), "wood_logistics_driver"),
                new Node("machine_pipe_assembler", MachineGuide.item("super_pipe_assembler"), "wood_pipe_assembler"))),
        new Node("tech1_storage", MachineGuide.item("super_storage_item"), null,
            new Node("machine_storage", MachineGuide.item("liquid_tank_1024"), null,
                new Node("liquid_tank", MachineGuide.item("liquid_tank_1024"), "liquid_tank_wood"),
                new Node("gas_tank", MachineGuide.item("gas_tank_1024"), "gas_tank_wood")),
            new Node("storage_parts", MachineGuide.item("super_storage_shell"), null,
                storage(Storage.Part.SHELL),storage(Storage.Part.PORT)),
            new Node("storage_units", MachineGuide.item("super_storage_power"), null,
                storage(Storage.Part.POWER),storage(Storage.Part.LIQUID),
                storage(Storage.Part.GAS),storage(Storage.Part.ITEM))),
        new Node("tech1_building", SlidingGlass.GLASS.get(), null,
            new Node("sliding_doors", SlidingGlass.GLASS.get(), null,
                new Node("sliding_glass_door", SlidingGlass.GLASS.get(), "sliding_glass_door"),
                new Node("sliding_glass_trapdoor", SlidingGlass.GLASS_HATCH.get(), "sliding_glass_trapdoor"),
                new Node("flowing_crystal_door", SlidingGlass.CRYSTAL.get(), "flowing_crystal_door"),
                new Node("flowing_crystal_trapdoor", SlidingGlass.CRYSTAL_HATCH.get(), "flowing_crystal_trapdoor")),
            new Node("lighting_craft", Miststar.TORCH.get(), null,
                new Node("torch", Miststar.TORCH.get(), "powder_torch"),
                new Node("marker", Miststar.BEACON.get(), "powder_post"),
                new Node("post_bulb", Items.COPPER_BULB, "post_bulb"),
                new Node("petal_torch", Miststar.PETAL_TORCH.get(), "petal_torch"),
                new Node("petal_post", Miststar.PETAL_POST.get(), "petal_post"),
                new Node("crystal_rod", Items.END_ROD, "crystal_rod"),
                new Node("sea_carved_lamp", Miststar.SEA_LAMP.get(), "sea_carved_lamp"),
                new Node("stripe_carved_lamp", Miststar.STRIPE_LAMP.get(), "stripe_carved_lamp"),
                new Node("resin_candle", Items.CANDLE, "resin_candle")),
            new Node("building_blocks", Items.END_STONE, null,
                new Node("pale_stone", Items.END_STONE, "pale_stone",
                    new Node("violet_stone", Items.PURPUR_BLOCK, "violet_stone")),
                new Node("press_rack", Items.NETHERRACK, "press_rack",
                    new Node("red_masonry", Items.RED_NETHER_BRICKS, "red_masonry")),
                new Node("resin_beehive", Items.BEEHIVE, "resin_beehive"),
                new Node("resin_honeycomb_block", Items.HONEYCOMB_BLOCK, "resin_honeycomb_block"),
                new Node("resin_waxed_copper_block", Items.WAXED_COPPER_BLOCK, "resin_waxed_copper_block")),
            new Node("decor_crafts", Items.LOOM, null,
                new Node("petal_frame", Items.GLOW_ITEM_FRAME, "petal_frame"),
                new Node("banner_art", Items.LOOM, "draw_flower"),
                new Node("armor_trims", Items.WILD_ARMOR_TRIM_SMITHING_TEMPLATE, "etch_bolt")),
            new Node("dye_craft", Items.RED_DYE, null,
                new Node("dye_atlas", Items.RED_DYE, "dye_red"),
                new Node("crystal_dyeing", Wildlife.get("tianming_crystal_iris_shard"), "crystal_dye_red"),
                new Node("bloom_dyeing", Wildlife.get("cloud_bloom_flower"), null),
                new Node("dye_blending", Items.CAULDRON, null,
                    new Node("blend_green", Items.GREEN_DYE, "blend_green"),
                    new Node("blend_brown", Items.BROWN_DYE, "blend_brown")),
                new Node("ink_making", Items.INK_SAC, null,
                    new Node("line_leaf_ink_bottle", Wildlife.get(WritingDesk.INK), "line_leaf_ink_bottle"),
                    new Node("resin_grass_book_mould", Wildlife.get(WritingDesk.MOULD), "resin_grass_book_mould",
                        new Node("press_book", Items.BOOK, "press_book")),
                    new Node("carbon_ink", Items.CHARCOAL, "carbon_ink"),
                    new Node("sap_ink", Items.INK_SAC, "sap_ink"),
                    new Node("disc_ink", Items.GLOW_INK_SAC, "disc_ink"),
                    new Node("beaded_ink", Items.GLOW_INK_SAC, "beaded_ink"),
                    new Node("eyespots_ink", Items.GLOW_INK_SAC, "eyespots_ink"),
                    new Node("field_journal", Items.WRITABLE_BOOK, "field_journal")))),
        new Node("tech1_special", Wildlife.get("life_embryo"), null,
            new Node("life_embryo", Wildlife.get("life_embryo"), "life_embryo"),
            new Node("figurine_guide", Figurines.item(Figurines.KEYS.indexOf("furball")), null),
            new Node("record", Miststar.DISC.get(), null),
            new Node("remote_market", Miststar.WHITE_COIN.get(), null)),
        new Node("tech1_aerospace", Miststar.TOWEL.get(), null,
            new Node("lunar_voyage", Miststar.TOWEL.get(), "prismatic_towel",
                lunar("shuanglin"),lunar("gangli"),lunar("qingshang")),
            ExpeditionGuide.rocket(),ExpeditionGuide.lifeSupport()),
        new Node("tech_tier2", null, null,
            new Node("hyperkineton", null, null),
            new Node("negaton", null, null),
            new Node("cohesionon", null, null),
            new Node("baseffecton", null, null),
            new Node("polaron", null, null)),
        ExpeditionGuide.research(),
        new Node("tech_tier3", null, null,
            new Node("void_ring", Wildlife.get("space_rift_ring"), null,
                new Node("spacetime_anchor", Wildlife.get("past_cocoon_anchor"), null,
                    new Node("past_cocoon_anchor", Wildlife.get("past_cocoon_anchor"), null)))),
        new Node("tech_tier4", null, null,
            new Node("omniscient_feather", null, null),
            new Node("myriad_of_beyond", Miststar.COMPASS.get(), null),
            new Node("creative_singularity_generator", MachineGuide.item(CreativeSources.POWER), null),
            new Node("creative_hypermachine", MachineGuide.item(CreativeSources.COMPUTE), null),
            new Node("creative_fluid_tank", MachineGuide.item("creative_fluid_tank"), null),
            new Node("creative_gas_tank", MachineGuide.item("creative_gas_tank"), null))
    );
    static final java.util.Map<String,Integer> REALMS=new java.util.HashMap<>();
    static final java.util.Map<String,java.util.Set<String>> LINKS=new java.util.LinkedHashMap<>();
    static {
        for (int tab=0;tab<4;tab++) classify(MAPS[tab],tab);
        for (var entry:CityAtlas.ENTRIES.values()) {
            if (!entry.parent().isEmpty()) link(entry.id(),entry.parent());
            for (var target:entry.related()) link(entry.id(),target);
        }
        link("star_enchanting_table","cond_enchantments_overview","flowing_crystal");
        link(PhaseTank.LIQUID,PhaseTank.GAS);
        link("alloys","machine_alloy");
        link("machine_press","machine_freezer","machine_molder");
        link("machine_molder","machine_fitter","machine_roller","machine_age_iron","stasis_jar","thornfruit_jet_pack");
        link("machine_fitter","machine_wiremill","stasis_jar","canopy_pulse_wings","canopy_star_wings");
        link("machine_mill","machine_kiln","machine_alloy","mineral_quartz");
        link("machine_kiln","machine_alloy");
        link(MachineGuide.TABLE,"machine_assembler");
        link(MachineGuide.WRENCH,MachineGuide.TABLE,"machine_age_wood","machine_cell","machine_item_pipe");
        link("machine_roller","machine_wiremill","machine_caster");
        link("machine_melter","machine_caster","machine_liquid_pipe");
        link("machine_pump","machine_rock_former","machine_freezer","machine_filler");
        link("machine_modules","machine_assembly","factory_bed");
        link("machine_pipes","logistics_devices","machine_storage","machine_power","power_storage");
        link("compute_core","compute_array","machine_compute_pipe");
        link("machine_server","machine_compute_pipe","machine_energy_pipe","machine_age_cnc");
        for (String kind:MachineGuide.SERVER_PARTS) link("machine_server","machine_"+kind);
        link("machine_server_rack","machine_cable_tray","machine_compute_pipe");
        link("machine_cooling_unit","machine_liquid_pipe","machine_gas_pipe","factory_turbine");
        link("machine_bundle_pipe","machine_pipe_assembler","machine_item_pipe","machine_liquid_pipe",
                "machine_gas_pipe","machine_energy_pipe","machine_compute_pipe",MachineGuide.DRIVER);
        link(MachineGuide.DRIVER,"machine_item_pipe","machine_liquid_pipe","machine_gas_pipe",
                "machine_energy_pipe","storage_port",MachineGuide.WRENCH);
        link("power_storage","machine_power","machine_energy_pipe");
        link("machine_generator","machine_cell","machine_energy_pipe");
        link("machine_geothermal_generator","machine_pump","machine_filler");
        link("machine_biomass_generator","machine_sawmill","machine_squeezer");
        link("machine_hand_generator","machine_cell","machine_energy_pipe");
        link("factory_mast","factory_bed","factory_wind","factory_solar");
        link("machine_solar_generator","machine_cell","factory_solar");
        link("machine_isotope_generator","mineral_uranium","factory_fission");
        link("factory_wind","factory_hydro");
        link("factory_hydro","xun_riverwheel");
        link("factory_fission","mineral_uranium","factory_fusion","factory_liquefaction","factory_turbine");
        link(AccidentGuide.PAGE,"factory_fission","radiation_protection","siphon_algae_chestplate","lead_chestplate");
        link("factory_fusion","alloy_lanthanum_nickel","factory_fraction","factory_cryo","factory_resonance");
        link("factory_etch","factory_wash","factory_flotation","factory_optics","factory_turbine");
        link("factory_sorting","machine_mill","ore_gems_crystals","ore_energy_industrial","mineral_quartz_sand");
        link("factory_enrich","machine_mill","ore_gems_crystals");
        link("factory_vacuum","factory_optics","factory_coil","factory_resonance","factory_combined_cycle");
        link("factory_evaporation","machine_gas_pipe",PhaseTank.GAS,"mineral_cinnabar","factory_coating","factory_deposition");
        link("factory_micronizer","machine_mill","ore_gems_crystals","factory_sorting","factory_coating");
        link("factory_coating","factory_lathe","factory_annealing","factory_lithography");
        link("factory_lithography","factory_etch","factory_evaporation","factory_deposition","machine_server");
        link("factory_annealing","factory_vacuum","factory_cryo","mineral_ancient_debris","alloy_spring_steel","alloy_alnico","rocket_alcu");
        link("mineral_natural_gas","mineral_crude_oil","factory_drilling","factory_distillation");
        link("factory_drilling","mineral_crude_oil","factory_distillation","machine_pump");
        link("factory_distillation","factory_evaporation","factory_cracking","factory_gas_turbine","factory_compression");
        link("factory_cracking","mineral_oil_sand","factory_polymerization","factory_gas_turbine");
        link("factory_polymerization","factory_coating","factory_lithography","factory_liquefaction","machine_gas_pipe");
        link("factory_compression","factory_liquefaction","factory_fraction","factory_fusion");
        link("factory_liquefaction","factory_cryo","factory_fusion","machine_cooling_unit","storage_power","storage_liquid","machine_liquid_pipe",PhaseTank.LIQUID);
        link("factory_gas_turbine","factory_turbine","machine_gas_pipe");
        link("factory_deposition","factory_annealing","factory_cryo","factory_resonance");
        link("machine_cell","machine_energy_pipe","mineral_lithium");
        link("machine_liquid_pipe",PhaseTank.LIQUID,"machine_pump");
        link("machine_gas_pipe",PhaseTank.GAS);
        link("machine_item_pipe","machine_assembler","machine_sawmill");
        link("storage_power","machine_cell","machine_energy_pipe");
        link("storage_liquid",PhaseTank.LIQUID,"machine_liquid_pipe");
        link("storage_gas",PhaseTank.GAS,"machine_gas_pipe");
        link("storage_item","machine_item_pipe","machine_assembler");
        link("storage_shell","storage_port");
        link("storage_port","machine_pipes",MachineGuide.WRENCH);
        for (var kind:Storage.Kind.values()) link(MachineGuide.storagePage(kind),"storage_shell","storage_port");
        for (var root:MAPS) if (MachineGuide.ROOTS.contains(root.key)) {
            for (var group:root.children) if (MachineGuide.GROUPS.contains(group.key)) {
                for (var entry:group.children) link(group.key,entry.key);
            }
        }
        for (var plan:Factories.PLANS) {
            String head="factory_"+plan.id();
            link(head,"machine_"+plan.kind(),"machine_assembly");
            if (plan.supportsFortune()) link(head,"factory_enrich","factory_catch");
            if (ComputeLoad.demand(plan.id(),5)>0) link(head,"machine_server","machine_compute_pipe");
            if (plan.power()) link("machine_power",head);
        }
        link("lacquer_line","lacquer_borer");
        link("bone_compass","shatterbone_squid");
        link("spire_divider","spire_tree");
        link("shoal_gauge","thermocolor_fish");
        link("sifting_frame","sand_filter_mollusk");
        link("beak_ewer","dawn_mist_tree","irrigator_drake");
        link("wing_spanner","groundshield_wing_beast");
        link("tritube_nozzle","triple_tube_fish");
        link("farm_husbandry","berry_farming","vinefruit_seeds","adhesive_gourd_seeds","livestock_milk");
        link("berry_farming","irrigator_drake");
        link("vinefruit_seeds","green_vine_fruit");
        link(Survey.INDIGO_FARMING,Survey.GIANT_FRUIT,"indigo_mat_grass","indigo_mat_soil","farm_husbandry");
        link(Survey.GIANT_FRUIT,"berry_farming","vinefruit_seeds","cracklefruit_farming","adhesive_gourd_seeds");
        for (var field:Survey.CULTIVARS)
            link(field.entry(),field.species(),"farm_husbandry",Survey.INDIGO_FARMING);
        link("cloud_bloom_farming","bloom_dyeing");
        link("bubblecap_farming","leafback");
        link("adhesive_gourd_seeds","adhesive_gourd");
        link("livestock_milk","sunback","bellhart","auk_cake",CuisineGuide.FOOD);
        link("auk_cake","white_auk","nectar_cake");
        link("life_embryo",OriginSpore.ID,"figurine_guide","flowing_crystal_fishing_rod");
        link("remote_market","furball_wallet","coins","terminal");
        link(Bank.ENTRY,Bank.OUTPOST,"coins","remote_market","furball_wallet","ancestral_market","sacred_market","xun_market");
        for (var job:Bank.CLERKS) link(job,Bank.ENTRY,Bank.OUTPOST);
        link("furball_wallet","coins","furball");
        link("dye_atlas","carbon_ink");
        for (String id:StarEnchantments.IDS) link("star_enchanting_table","enchantment_"+id);
        link("enchantment_land_bane","stonehide","steppe_carapace_runner");
        link("enchantment_sea_bane","bipolar_eel","ancient_drill_crab");
        link("enchantment_sky_bane","groundshield_wing_beast","thorn_blowpipe");
        link("enchantment_cosmos_bane","flowing_crystal","celestial_demon");
        link("enchantment_shell_breaker","stonehide","steppe_carapace_runner","ancient_drill_crab","waveblade_insect","status_carapace_ward");
        link("enchantment_wind_glide","ghost_mouse_glider","thornfruit_jet_pack","canopy_pulse_wings","canopy_star_wings","status_gale_poise");
        link("status_gale_poise","ghost_mouse_glider","thornfruit_jet_pack","canopy_pulse_wings","canopy_star_wings");
        link("status_carapace_ward","stonehide","ancient_drill_crab");
        link("enchantment_night_ward","night_cat","status_night_keen");
        link("status_night_keen","night_cat");
        link("enchantment_warm_vein","glacier_shadow_beast","status_frostbite","thaw_caddy");
        link("glacier_shadow_beast","status_frostbite","thaw_caddy");
        link("enchantment_arc_grounding","bipolar_eel","status_electric_shock","status_polar_insulation");
        link("bipolar_eel","status_electric_shock","status_polar_insulation");
        link("enchantment_swift_volley","thorn_blowpipe","bounce_sling","spinner_boomerang");
        link("fishing_bait","fishing","angler_qiyue","angler_xinyu","angler_hengguang");
        link("fishing","fishing_bait","enchantment_heavy_lure","enchantment_rare_lure");
        link("enchantment_heavy_lure","enchantment_rare_lure");
        link("stasis_jar","enchantment_mercy","stasis_tree");
        link("enchantment_mercy","thorn_blowpipe","bounce_sling","spinner_boomerang","flowing_crystal_sword");
        link("sunback_winter_cloak","sunback");
        link(WovenGear.VINE,Heartbind.ID);
        link(WovenGear.FOX,ShadowFox.ID);
        link("crown_helmet","gilded_crown_turtle");
        link("saddle","volt_runner");
        link(PinnacleBird.DROP,"pinnacle_bird");
        link("fishing","flowing_crystal_fishing_rod",Ironbark.ID,"leaper","baitfish","sevenstripe_fish");
        link("ironbark_sword",Ironbark.ID,"ironbark_pickaxe","ironbark_chestplate","ironbark_ingot");
        link("ironbark_pickaxe",Ironbark.ID,"ironbark_chestplate","ironbark_ingot");
        link("ironbark_chestplate",Ironbark.ID);
        link("ironbark_blank",Ironbark.ID);
        link("ironbark_ingot","ironbark_sword","ironbark_pickaxe","ironbark_chestplate","ironbark_furnace");
        link("ironbark_furnace",Ironbark.ID,"ironbark_ingot");
        link("mineral_quartz_sand","mineral_quartz","inland_shards","quartz_edge_butterfly");
        link("mineral_ancient_debris","deep_strata","first_upgrade","factory_wash","factory_flotation","factory_fraction","factory_annealing");
        link("mineral_silicate_bloom","mineral_uranium","nuclear_wasteland","pinnacle_bird");
        link("mineral_banded_ore","mineral_copper","mineral_iron","mineral_zinc","mineral_lead","mineral_silver","mineral_cobalt");
        link("mineral_oil_sand","mineral_crude_oil");
        link("alloys","standard_tools","melee_weapons","minerals","rare_earths");
        link("rare_earths","mineral_monazite","alloys");
        link("mineral_monazite","rare_earth_cerium","rare_earth_lanthanum","rare_earth_samarium");
        link("rare_earth_cerium","mineral_monazite","alloy_aluminum_cerium");
        link("rare_earth_lanthanum","mineral_monazite","alloy_lanthanum_nickel");
        link("rare_earth_samarium","mineral_monazite","alloy_samarium_cobalt");
        link("alloy_aluminum_cerium","rare_earth_cerium","mineral_aluminum");
        link("alloy_lanthanum_nickel","rare_earth_lanthanum","mineral_nickel");
        link("alloy_samarium_cobalt","rare_earth_samarium","mineral_cobalt");
        link("alloy_bronze","mineral_tin","mineral_copper","alloy_aluminum_bronze");
        link("alloy_brass","mineral_zinc","mineral_copper");
        link("alloy_steel","mineral_iron");
        link("alloy_invar","mineral_nickel","mineral_iron");
        link("alloy_silumin","light_platform","mineral_aluminum");
        link("alloy_constantan","mineral_nickel","mineral_copper");
        link("alloy_solder","alloy_hard_lead","alloy_silver_braze");
        link("alloy_electrum","alloy_rose_gold","mineral_gold","mineral_silver");
        link("mineral_molten_sulfur","mineral_sulfur");
        link(MineralGuide.AMBER,StasisTree.ID,"stasis_jar");
        for (var material:java.util.List.of("copper","tin","silver","lead","aluminum","nickel","platinum","cobalt"))
            link("standard_tools","mineral_"+material);
        link("hengguang_split_bodies","race_hengguang","changming","xiaoji");
        link("tech_tier1","tech_tier2","terminal");
        link("siphon_algae_chestplate",SiphonAlgae.ID);
        link("radiation_protection","lead_chestplate","siphon_algae_chestplate","nuclear_wasteland");
        link("machine_electrolyzer","machine_filler","machine_generator","gas_tank","diving_chestplate");
        link("machine_battery","machine_cell","canopy_pulse_wings");
        link("machine_press","sliding_glass_door","sliding_glass_trapdoor");
        link(FlowingCrystal.ID,"flowing_crystal_sword","flowing_crystal_pickaxe","flowing_crystal_chestplate","flowing_crystal_fishing_rod");
        link("flowing_crystal_sword","flowing_crystal_pickaxe","flowing_crystal_chestplate");
        link("flowing_crystal_pickaxe","flowing_crystal_chestplate");
        link("lunar_voyage","lunar_shuanglin","lunar_gangli","lunar_qingshang","lunar_sites","rare_furball","terminal");
        link("rocket_industry","machine_age_super","lunar_voyage","rocket_launchpad","suit_systems","rocket_propellant");
        link("rocket_launchpad","lunar_voyage","rocket_lander");
        link("rocket_lander","lunar_voyage");
        link("rocket_propellant","machine_electrolyzer","factory_compression","factory_liquefaction","storage_liquid","machine_liquid_pipe");
        link("suit_systems","machine_electrolyzer","machine_filler","rocket_launchpad","tech_armor","diving_chestplate");
        link("suit_systems","status_lunar_vacuum","status_hypoxia","status_lunar_heat","lunar_voyage");
        link("status_lunar_vacuum","lunar_shuanglin");
        link("status_lunar_heat","lunar_gangli");
        link("status_hypoxia","eva_oxygen_tank");
        link(MachineGuide.RESEARCH,"machine_age_vein",Research.COLLIDER);
        link(Research.COLLIDER,ExpeditionGuide.ANTIMATTER,Research.DATA,Research.MAGNETIC,Research.GRAVITY,"machine_server",
                "machine_electrolyzer","research_structure","research_pipes","research_modules");
        link(ExpeditionGuide.ANTIMATTER,Research.TRAP,Research.MAGNETIC,Research.GRAVITY);
        link(Research.DATA,"beam_detector");
        link(Research.TRAP,Research.MAGNETIC,Research.GRAVITY,"storage_power","research_structure","research_pipes");
        link(CuisineGuide.FARM,CuisineGuide.BOOK);
        link(CuisineGuide.BOOK,CuisineGuide.FOOD);
        link("golden_confection","enchanted_confection");
        for (var station:Kitchen.STATIONS) {
            var key="kitchen_"+station;
            link(key,CuisineGuide.BOOK,CuisineGuide.FOOD);
            for (var recipe:KitchenBook.of(station).recipes) link(key,recipe.dish().id());
        }
        link("feast_wild_pot","status_amphibious");
        link("feast_eel_club","bipolar_eel","status_electric_shock");
        link("feast_glazed_eel","bipolar_eel");
        link("lunar_shuanglin","shuanglin","glacier_shadow_beast","weather_meteor","mirror_dome","ice_lookout");
        link("lunar_gangli","gangli","geothermal_drake","weather_fire_rain","lava_station","crust_overlook");
        link("lunar_qingshang","qingshang","thunder_shock","weather_moon_storm","lightning_archive","assembly_pit");
        link("lunar_sites","lunar_shuanglin","lunar_gangli","lunar_qingshang");
        link("ghost_mouse_glider","glide_ghost_mouse","thornfruit_jet_pack");
        link("thornfruit_jet_pack",Thornfruit.ID,"canopy_pulse_wings");
        link("canopy_pulse_wings","canopy_star_wings");
        for (var hide:HideArmor.Hide.values())
            link(hide.id(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE),
                    Survey.source(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(hide.leather())));
        link(FieldArchery.SHORT,"arcbamboo","silkbind_spider");
        link(FieldArchery.SEA,"grove","cavitation_eel");
        link(FieldArchery.LONG,"common_moonprayer_tree","forgewire_vine","silk_spider");
        link(FieldArchery.FIRE,"firegod_tree");
        link(FieldArchery.SILK,"silkbind_spider");
        link(FieldArchery.SEEK,"prismcoat_beast");
        link(FieldArchery.ECHO,"echo_basin_whale");
        link(FieldArchery.ARC,"bell_crown_drifter");
        link("sliding_glass_door","sliding_glass_trapdoor","flowing_crystal_door");
        link("sliding_glass_trapdoor","flowing_crystal_trapdoor");
        link("flowing_crystal_door","flowing_crystal_trapdoor",FlowingCrystal.ID);
        link("flowing_crystal_trapdoor",FlowingCrystal.ID);
        link(CreativeSources.POWER,"machine_energy_pipe","machine_cell");
        link(CreativeSources.COMPUTE,"machine_compute_pipe","machine_server");
        link("creative_fluid_tank","machine_liquid_pipe",PhaseTank.LIQUID);
        link("creative_gas_tank","machine_gas_pipe",PhaseTank.GAS);
        if (CompatGuide.ae2()) {
            link("compat_ae2","storage_port","storage_gas","gas_tank");
            link("gas_storage_cell","gas_tank","storage_gas","gas_storage_bus");
            link("gas_import_bus","gas_export_bus","gas_storage_bus","storage_port");
            link("gas_export_bus","gas_storage_bus","storage_port");
            link("gas_storage_bus","storage_port","storage_gas","storage_liquid","storage_item");
        }
        if (CompatGuide.mekanism()) link("compat_mekanism","machine_gas_pipe","storage_gas","gas_tank");
        if (CompatGuide.curios()) link("compat_curios","void_ring","diving_chestplate");
        if (CompatGuide.foodTooltip()) link("compat_appleskin",CuisineGuide.BOOK,CuisineGuide.FOOD);
    }

    private static void classify(Node node,int tab) {
        if (Survey.SCANNABLE.contains(node.key)) REALMS.putIfAbsent(node.key,tab);
        for (var child:node.children) classify(child,tab);
    }

    private static void link(String from,String... targets) {
        for (String to:targets) {
            LINKS.computeIfAbsent(from,k->new java.util.LinkedHashSet<>()).add(to);
            LINKS.computeIfAbsent(to,k->new java.util.LinkedHashSet<>()).add(from);
        }
    }
}

final class PdaScreen extends Screen {
    private final Node[] maps=AtlasTree.MAPS;
    private static final int WHITE = 0xFFEAF2F1;
    private static final int DIM = 0xFFAAC2C9;
    private record TechTier(String key,int firstPage,int pageCount,int color) {}
    private static final int TERMINAL_PAGE = 10;
    private static final int COMPAT_PAGE = CompatGuide.enabled() ? AtlasTree.MAPS.length - 1 : -1;
    private static final int CRAFT_END = COMPAT_PAGE >= 0 ? COMPAT_PAGE : AtlasTree.MAPS.length;
    // 第二类科技保留原来的星图，科研单独成页
    private static final int SECOND_TECH_PAGE=CRAFT_END-4;
    private static final TechTier[] TECH_TIERS = {
        new TechTier("terminal", TERMINAL_PAGE, 1, 0xFF7BE8D0),
        new TechTier("tech_tier1", TERMINAL_PAGE+1, SECOND_TECH_PAGE-TERMINAL_PAGE-1, 0xFFFFBC71),
        new TechTier("tech_tier2", SECOND_TECH_PAGE, 2, 0xFF6EE7FF),
        new TechTier("tech_tier3", SECOND_TECH_PAGE+2, 1, 0xFFFFD86B),
        new TechTier("tech_tier4", SECOND_TECH_PAGE+3, 1, 0xFF9ED4FF)
    };
    private static final int[] COLORS = {
        0xFFB9E578, 0xFF64D9DD, 0xFFADC7FF, 0xFFE6AEFF, 0xFFFFD994, 0xFFD8C6A0,
        0xFFFF8897, 0xFF91CFFF, 0xFF7BE8D0, 0xFFD5B3FF
    };
    private static TechTier techTierOf(int p) {
        for (var tier:TECH_TIERS) if (p>=tier.firstPage && p<tier.firstPage+tier.pageCount) return tier;
        return TECH_TIERS[0];
    }
    private static int techTierIndex(int p) {
        for (int i=0;i<TECH_TIERS.length;i++)
            if (p>=TECH_TIERS[i].firstPage && p<TECH_TIERS[i].firstPage+TECH_TIERS[i].pageCount) return i;
        return 0;
    }
    private static int topTabCount() { return COMPAT_PAGE >= 0 ? 6 : 5; }
    private static int pageColor(int p) { return p<COLORS.length ? COLORS[p] : p==COMPAT_PAGE ? TOP_COLORS[5] : techTierOf(p).color; }
    private static final int[] TOP_COLORS = {0xFFB9E578, 0xFFFF8897, 0xFF7BE8D0, 0xFFD5B3FF, 0xFFFFBC71, 0xFF7CE8B8};
    private static final java.util.Set<String> TECH_GUI_ICONS = java.util.Set.of(
        "tech_tier1", "tech_tier2", "hyperkineton", "negaton", "cohesionon", "baseffecton", "polaron",
        ExpeditionGuide.ANTIMATTER, "tech_tier3", "tech_tier4"
    );
    private record Point(Node node,Point parent,int x,int y,int depth,String group) {}
    private record Cluster(Node branch,int minX,int maxX,int minY,int maxY) {}
    private static final class Chart {
        final java.util.List<Point> points;
        final java.util.List<Cluster> clusters;
        final java.util.Map<String,Cluster> byGroup;
        final java.util.Map<String,Point> byKey;
        // 成组的工单按行串接，导航路径仍指向真实上级。
        private java.util.Map<String,Point> rowLinks=java.util.Map.of();
        double x,y,zoom,tx,ty,tzoom;
        boolean anim;
        int low,high,minY,maxY;

        private record LocalNode(Node node,int parentIdx,int x,int y,int depth) {}
        private record Fan(Node branch,java.util.List<LocalNode> nodes,int minX,int maxX,int minY,int maxY) {}

        // 节点、分组和边界只在排版时写入，每个窗口独立持有当前视角与动画目标
        Chart(Chart layout) {
            points=layout.points;
            clusters=layout.clusters;
            byGroup=layout.byGroup;
            byKey=layout.byKey;
            rowLinks=layout.rowLinks;
            low=layout.low;
            high=layout.high;
            minY=layout.minY;
            maxY=layout.maxY;
        }

        Chart(Node root) {
            points=new java.util.ArrayList<>();
            clusters=new java.util.ArrayList<>();
            byGroup=new java.util.LinkedHashMap<>();
            byKey=new java.util.HashMap<>();
            if (root.key.equals("terminal")) {
                // 岚星调查终端与第一类科技互为独立节点，不拉连线，左右居中排布
                int n=1+root.children.length;
                int gap=110;
                int startX=-(n-1)*gap/2;
                addPoint(new Point(root,null,startX,0,0,root.key));
                for (int i=0;i<root.children.length;i++) {
                    var ch=root.children[i];
                    int cx=startX+(i+1)*gap;
                    addPoint(new Point(ch,null,cx,0,0,ch.key));
                    var cl=new Cluster(ch,cx-36,cx+36,-30,30);
                    clusters.add(cl);
                    byGroup.put(ch.key,cl);
                }
                return;
            }
            var origin=new Point(root,null,0,0,0,root.key);
            addPoint(origin);
            if (root.key.equals("planet")) {
                layoutPlanet(root,origin);
                return;
            }
            if (root.key.equals("subtab4")) {
                layoutCivilization(root,origin);
                return;
            }
            if (root.key.equals(CityAtlas.ROOT)) {
                layoutArchitecture(root,origin);
                return;
            }
            if (root.key.equals("tech1_aerospace")) {
                layoutAerospace(root,origin);
                return;
            }
            if (root.key.equals(CuisineGuide.FARM)) {
                layoutFarming(root,origin);
                return;
            }
            if (root.key.equals(CuisineGuide.BOOK)) {
                layoutCuisine(root,origin);
                return;
            }
            if (root.key.equals("tech1_tools")) {
                layoutTools(root,origin);
                return;
            }
            if (root.key.equals("tech1_building")) {
                layoutBuilding(root,origin);
                return;
            }
            if (root.key.equals("tech1_materials")) {
                layoutMaterials(root,origin);
                return;
            }
            if (root.key.equals("tech1_machines")) {
                layoutMachines(root,origin);
                return;
            }
            if (root.key.equals(MachineGuide.LINES)) {
                layoutFactories(root,origin);
                return;
            }
            if (root.key.equals(MachineGuide.POWER_ROOT)) {
                layoutPower(root,origin);
                return;
            }
            if (root.key.equals(MachineGuide.COMPUTE_ROOT)) {
                layoutCompute(root,origin);
                return;
            }
            if (root.key.equals(MachineGuide.LOGISTICS_ROOT)) {
                layoutLogistics(root,origin);
                return;
            }
            if (root.key.equals(MachineGuide.STORAGE_ROOT)) {
                layoutStorage(root,origin);
                return;
            }
            if (root.key.equals(MachineGuide.RESEARCH)) {
                layoutResearch(root,origin);
                return;
            }
            // 按宽度降序均衡分配上下半区（保持原序展示），避免单页出现极宽单侧或超长拉线
            int n=root.children.length;
            var order=new Integer[n];
            var widths0=new int[n];
            for (int i=0;i<n;i++) {
                order[i]=i;
                widths0[i]=fanWidth(buildFan(root.children[i],-1));
            }
            java.util.Arrays.sort(order,(a,b)->{
                int cmp=Integer.compare(widths0[b],widths0[a]);
                return cmp!=0 ? cmp : Integer.compare(a,b);
            });
            int[] sideOf=new int[n];
            int[] sideW=new int[2];
            for (int idx:order) {
                int s=sideW[0]<=sideW[1] ? 0 : 1;
                sideOf[idx]=s;
                sideW[s]+=(sideW[s]==0 ? 0 : 34)+widths0[idx];
            }
            var upper=new java.util.ArrayList<Fan>();
            var lower=new java.util.ArrayList<Fan>();
            for (int i=0;i<n;i++) {
                int s=sideOf[i];
                (s==0 ? upper : lower).add(buildFan(root.children[i],s==0 ? -1 : 1));
            }
            placeSide(upper,origin,-1);
            placeSide(lower,origin,1);
        }

        private static int fanWidth(Fan fan) {
            return fan.nodes.size()==1 ? 66 : Math.max(76,fan.maxX-fan.minX+56);
        }

        private static int fanGap(Point origin,Fan a,Fan b) {
            // 第四类科技的六件器物分两排，英文长名按 128 像素的列距排版
            if (origin.node.key.equals("tech_tier4")) return 62;
            return a.nodes.size()==1 && b.nodes.size()==1 ? 14 : 34;
        }

        private Fan buildFan(Node branch,int sign) {
            return buildFan(branch,sign,1);
        }

        private static boolean isLocalFan(Node n) {
            if (n.children.length<7) return false;
            for (var c:n.children) if (c.children.length>0) return false;
            return true;
        }

        private Fan buildFan(Node branch,int sign,int startDepth) {
            var list=new java.util.ArrayList<LocalNode>();
            list.add(new LocalNode(branch,-1,0,0,startDepth));
            int[] box={0,0,0,0};
            int count=branch.children.length;
            if (count>0) {
                double baseAngle=sign*Math.PI/2.;
                boolean hasDirectLeaf=false, hasLocalFan=false;
                for (var ch:branch.children) {
                    if (ch.children.length==0) hasDirectLeaf=true;
                    if (isLocalFan(ch)) hasLocalFan=true;
                }
                if (!hasDirectLeaf && count>=2 && hasLocalFan && !branch.key.equals(NpcDirectory.RACES)) {
                    // 纯二级子分支且包含大型自展开扇区（如生物甲、远程武器、矿石、合金）：
                    // 子分支较多时改用双环交错布局，按最大子扇弦宽自动拉开间距，避免相邻子扇相互撞叠
                    double arcSpan=count==2 ? 1.65 : count==3 ? 2.45 : count<=5 ? 2.55 : 2.72;
                    double step=arcSpan/(count-1);
                    if (count>=4) {
                        double maxLat=0.;
                        for (var ch:branch.children) {
                            int cnt=ch.children.length;
                            if (cnt>=7) {
                                double lspan=Math.min(2.05,Math.max(1.45,(cnt-1)*0.175));
                                double lstep=lspan/(cnt-1);
                                double rIn=Math.max(84.,34./Math.sin(Math.min(1.2,lstep)));
                                maxLat=Math.max(maxLat,(rIn+58.)*Math.sin(lspan/2.));
                            } else {
                                double lspan=Math.max(0.95,(cnt-1)*0.55);
                                maxLat=Math.max(maxLat,76.*Math.sin(lspan/2.));
                            }
                        }
                        double rHubIn=Math.max(175.,(maxLat*1.15+34.)/Math.sin(Math.min(1.3,step)));
                        double rHubOut=rHubIn+185.;
                        for (int i=0;i<count;i++) {
                            var ch=branch.children[i];
                            double theta=baseAngle-arcSpan/2.+i*step;
                            double r=i%2==0 ? rHubIn : rHubOut;
                            int hx=(int)Math.round(Math.cos(theta)*r);
                            int hy=(int)Math.round(Math.sin(theta)*r);
                            int idx=list.size();
                            list.add(new LocalNode(ch,0,hx,hy,startDepth+1));
                            expand(box,hx,hy);
                            int cnt=ch.children.length;
                            if (cnt>=7) {
                                double lspan=Math.min(2.05,Math.max(1.45,(cnt-1)*0.175));
                                double lstep=lspan/(cnt-1);
                                double rIn=Math.max(84.,34./Math.sin(Math.min(1.2,lstep)));
                                double rOut=rIn+58.;
                                double start=theta-lspan/2.;
                                for (int j=0;j<cnt;j++) {
                                    double ang=start+j*lstep;
                                    double rr=j%2==0 ? rIn : rOut;
                                    int cx=hx+(int)Math.round(Math.cos(ang)*rr);
                                    int cy=hy+(int)Math.round(Math.sin(ang)*rr);
                                    list.add(new LocalNode(ch.children[j],idx,cx,cy,startDepth+2));
                                    expand(box,cx,cy);
                                }
                            } else if (cnt>0) {
                                double lspan=cnt==1 ? 0. : Math.max(0.95,(cnt-1)*0.55);
                                double lstep=cnt==1 ? 0. : lspan/(cnt-1);
                                double start=theta-lspan/2.;
                                for (int j=0;j<cnt;j++) {
                                    double ang=start+j*lstep;
                                    int cx=hx+(int)Math.round(Math.cos(ang)*76.);
                                    int cy=hy+(int)Math.round(Math.sin(ang)*76.);
                                    list.add(new LocalNode(ch.children[j],idx,cx,cy,startDepth+2));
                                    expand(box,cx,cy);
                                }
                            }
                        }
                    } else {
                        for (int i=0;i<count;i++) {
                            var ch=branch.children[i];
                            double theta=baseAngle-arcSpan/2.+i*step;
                            double r=count==2 ? (isLocalFan(ch)?160.:128.) : (isLocalFan(ch)?155.:132.);
                            double tHalf=step*0.42;
                            addFanSubtree(list,ch,0,theta,r,theta-tHalf,theta+tHalf,startDepth+1,box);
                        }
                    }
                    return new Fan(branch,list,box[0],box[1],box[2],box[3]);
                }
                int totalSlots=0;
                for (var ch:branch.children) totalSlots+=leafSpan(ch);
                int layers=totalSlots<=6 ? 1 : totalSlots<=15 ? 2 : 3;
                // 扇角严格小于 π（≤2.82 rad），避免外缘节点下垂挡住中心到群系的主连线
                double span=totalSlots<=1 ? 0 : totalSlots<=6 ? Math.min(2.15,(totalSlots-1)*.48)
                        : totalSlots<=15 ? Math.min(2.76,(totalSlots-1)*.24) : 2.82;
                double dTheta=totalSlots<=1 ? 0 : span/(totalSlots-1);
                double directDTheta=count>1 ? span/(count-1) : 1.;
                boolean minerals=branch.key.equals("minerals") || AlloyGuide.category(branch.key);
                double rChord=layers*dTheta>.01 ? (minerals?46.:37.)/Math.sin(Math.min(1.4,layers*dTheta/2.)) : 66.;
                double rRay=layers>1 && directDTheta>.01 ? 26./Math.sin(Math.min(1.4,directDTheta)) : 64.;
                double r0=Math.max(66.,Math.max(rChord,rRay));
                // 显字临界缩放下给较长的装备名称保留两侧边距
                boolean gear=branch.key.equals("hide_armor") || branch.key.equals("field_archery")
                        || branch.key.equals("sliding_doors") || branch.key.equals("artisan_gear");
                if (gear) r0=Math.max(r0,205.);
                int slot=0;
                int leafIdx=0;
                for (var ch:branch.children) {
                    int w=leafSpan(ch);
                    double midSlot=slot+(w-1)/2.;
                    double theta=baseAngle+(midSlot-(totalSlots-1)/2.)*dTheta;
                    int layer=ch.children.length>0 ? layers-1 : (leafIdx++%layers);
                    double r=r0+layer*(minerals?90.:gear?78.:56.)+(ch.children.length>=7?64.:0.);
                    double tStart=w==1 ? theta : baseAngle+(slot-0.25-(totalSlots-1)/2.)*dTheta;
                    double tEnd=w==1 ? theta : baseAngle+(slot+w-0.75-(totalSlots-1)/2.)*dTheta;
                    addFanSubtree(list,ch,0,theta,r,tStart,tEnd,startDepth+1,box);
                    slot+=w;
                }
            }
            return new Fan(branch,list,box[0],box[1],box[2],box[3]);
        }

        private void addFanSubtree(java.util.List<LocalNode> list,Node n,int parentIdx,double theta,double r,
                                   double tStart,double tEnd,int depth,int[] box) {
            int x=(int)Math.round(Math.cos(theta)*r);
            int y=(int)Math.round(Math.sin(theta)*r);
            int idx=list.size();
            list.add(new LocalNode(n,parentIdx,x,y,depth));
            expand(box,x,y);
            if (n.children.length==0) return;
            int cnt=n.children.length;
            double stepR=Survey.previousFlight(n.children[0].key).isEmpty() ? (cnt>1?66.:58.) : 80.;
            if (cnt==1) {
                addFanSubtree(list,n.children[0],idx,theta,r+stepR,tStart,tEnd,depth+1,box);
                return;
            }
            boolean allLeaves=true;
            for (var ch:n.children) if (ch.children.length>0) { allLeaves=false; break; }
            if (allLeaves && cnt>=7) {
                // 以当前父节点 (x, y) 自身为圆心做双弧交错扇形展开，外弧连线均从内弧正中空隙穿过、绝不穿心
                double localSpan=Math.min(2.70,Math.max(1.65,(cnt-1)*0.21));
                double step=localSpan/(cnt-1);
                double rInner=Math.max(96.,34./Math.sin(Math.min(1.2,step)));
                double rOuter=rInner+64.;
                double start=theta-localSpan/2.;
                for (int i=0;i<cnt;i++) {
                    double ang=start+i*step;
                    double rr=i%2==0 ? rInner : rOuter;
                    int cx=x+(int)Math.round(Math.cos(ang)*rr);
                    int cy=y+(int)Math.round(Math.sin(ang)*rr);
                    list.add(new LocalNode(n.children[i],idx,cx,cy,depth+1));
                    expand(box,cx,cy);
                }
                return;
            }
            int total=leafSpan(n);
            double nextR=r+stepR;
            double wedge=Math.max(0.,tEnd-tStart);
            double needed=total>1 ? (total-1)*(58./nextR) : 0.;
            if (allLeaves && wedge>0.02 && needed>wedge*1.02) {
                // 生态高密扇区里子叶较多时，在专属夹角内以父节点为圆心径向分层展开，绝不横溢撞击邻近物种
                int subLayers=cnt<=5 ? 2 : 3;
                double rIn=66., rStep=62.;
                double halfChord=(r+rIn)*Math.sin(Math.min(1.2,wedge/2.));
                double maxHalf=halfChord>12. ? Math.asin(Math.min(0.92,halfChord/rIn)) : 0.35;
                double localSpan=Math.min(2.*maxHalf,Math.max(0.38*(cnt-1)/subLayers,Math.min(2.*maxHalf,(cnt-1)*0.42)));
                double step=localSpan/Math.max(1,cnt-1);
                double start=theta-localSpan/2.;
                for (int i=0;i<cnt;i++) {
                    double ang=start+i*step;
                    double rr=rIn+(i%subLayers)*rStep;
                    int cx=x+(int)Math.round(Math.cos(ang)*rr);
                    int cy=y+(int)Math.round(Math.sin(ang)*rr);
                    list.add(new LocalNode(n.children[i],idx,cx,cy,depth+1));
                    expand(box,cx,cy);
                }
                return;
            }
            double span;
            if (!allLeaves && wedge>0.02 && needed>wedge) {
                nextR=Math.max(nextR,(total-1)*58./wedge);
                span=wedge;
            } else if (wedge>0.02 && needed<=wedge*1.08) {
                span=wedge;
            } else {
                span=Math.max(wedge,total*(64./nextR));
            }
            double cur=theta-span/2.;
            for (var ch:n.children) {
                int w=leafSpan(ch);
                double slice=span*w/total;
                double mid=cur+slice/2.;
                addFanSubtree(list,ch,idx,mid,nextR,cur,cur+slice,depth+1,box);
                cur+=slice;
            }
        }

        private void placeSide(java.util.List<Fan> fans,Point origin,int sign) {
            int totalW=0;
            for (int i=0;i<fans.size();i++) {
                if (i>0) totalW+=fanGap(origin,fans.get(i-1),fans.get(i));
                totalW+=fanWidth(fans.get(i));
            }
            int cursor=-totalW/2;
            double halfW=Math.max(1.,totalW/2.);
            // 多分支宽幅星图采用微凸穹顶排布：中心略高、外缘略低，确保中心至外缘的长连线永远从内侧分支下方掠过不穿心
            int domeMax=fans.size()>=3 ? (int)Math.min(220.,Math.max(0.,(totalW-600)*0.08)) : 0;
            for (int f=0;f<fans.size();f++) {
                var fan=fans.get(f);
                if (f>0) cursor+=fanGap(origin,fans.get(f-1),fan);
                int w=fanWidth(fan);
                int hubX=fan.nodes.size()==1 ? cursor+w/2 : cursor+28-fan.minX;
                int dip=sign<0 ? Math.max(0,fan.maxY) : Math.max(0,-fan.minY);
                double u=Math.min(1.,Math.abs(hubX)/halfW);
                int dome=(int)(domeMax*(1.-u*u));
                int hubY=sign*(72+dip+dome);
                var placed=new Point[fan.nodes.size()];
                for (int i=0;i<fan.nodes.size();i++) {
                    var ln=fan.nodes.get(i);
                    var parent=ln.parentIdx<0 ? origin : placed[ln.parentIdx];
                    String group=fan.branch.key;
                    if (group.equals(NpcDirectory.RACES) && ln.depth>=2)
                        group=ln.depth==2 ? ln.node.key : parent.group;
                    placed[i]=new Point(ln.node,parent,hubX+ln.x,hubY+ln.y,ln.depth,group);
                    addPoint(placed[i]);
                }
                var cl=new Cluster(fan.branch,hubX+fan.minX-30,hubX+fan.maxX+30,hubY+fan.minY-26,hubY+fan.maxY+28);
                clusters.add(cl);
                byGroup.put(fan.branch.key,cl);
                cursor+=w;
            }
        }

        private int leafSpan(Node n) {
            if (n.children.length==0) return 1;
            int total=0;
            for (var ch:n.children) total+=leafSpan(ch);
            return Math.max(1,total);
        }

        private void layoutCivilization(Node root,Point origin) {
            // 建筑与银行迁出后按宽屏比例舒展排布，上方四族宽拱留足间距避免重框，下方人物居中对称
            var races=root.children[0];
            var characters=root.children[1];
            var charHub=new Point(characters,origin,0,68,1,characters.key);
            addPoint(charHub);
            int[] charBox={charHub.x,charHub.x,charHub.y,charHub.y};
            int chCount=characters.children.length;
            for (int i=0;i<chCount;i++) {
                double a=Math.PI/2+(i-(chCount-1)*.5)*.76;
                int cx=(int)Math.round(Math.cos(a)*82),cy=charHub.y+(int)Math.round(Math.sin(a)*76);
                addPoint(new Point(characters.children[i],charHub,cx,cy,2,characters.key));
                expand(charBox,cx,cy);
            }
            var charCluster=new Cluster(characters,charBox[0]-33,charBox[1]+33,charBox[2]-26,charBox[3]+28);
            clusters.add(charCluster);
            byGroup.put(characters.key,charCluster);

            var racesHub=new Point(races,origin,0,-62,1,races.key);
            addPoint(racesHub);
            int[] allRaceBox={racesHub.x,racesHub.x,racesHub.y,racesHub.y};
            int[][] offsets={{-410,-14},{-178,-196},{178,-196},{410,-14}};
            double[] dirs={Math.PI,-Math.PI*.58,-Math.PI*.42,0.};
            for (int i=0;i<races.children.length;i++) {
                var race=races.children[i];
                int rx,ry;
                double fdir;
                if (i<offsets.length) {
                    rx=offsets[i][0];
                    ry=racesHub.y+offsets[i][1];
                    fdir=dirs[i];
                } else {
                    fdir=-Math.PI/2+(i-(races.children.length-1)*.5)*.7;
                    rx=(int)Math.round(Math.cos(fdir)*240);
                    ry=racesHub.y+(int)Math.round(Math.sin(fdir)*160);
                }
                var racePt=new Point(race,racesHub,rx,ry,2,race.key);
                addPoint(racePt);
                int[] box={rx,rx,ry,ry};
                int cnt=race.children.length;
                double span=Math.min(2.55,Math.max(1.85,(cnt-1)*.29));
                double step=cnt>1?span/(cnt-1):0.;
                double start=fdir-span/2.;
                double rIn=cnt>=8?104.:96.,rOut=cnt>=8?166.:152.;
                for (int j=0;j<cnt;j++) {
                    var ch=race.children[j];
                    double ang=start+j*step;
                    double rr=ch.children.length>0?156.:(j%2==0?rIn:rOut);
                    int cx=rx+(int)Math.round(Math.cos(ang)*rr);
                    int cy=ry+(int)Math.round(Math.sin(ang)*rr);
                    var chPt=new Point(ch,racePt,cx,cy,3,race.key);
                    addPoint(chPt);
                    expand(box,cx,cy);
                    if (ch.children.length>0) {
                        int scnt=ch.children.length;
                        double sspan=1.65,sstep=scnt>1?sspan/(scnt-1):0.,sstart=ang-sspan/2.;
                        for (int k=0;k<scnt;k++) {
                            double sang=sstart+k*sstep;
                            double srr=k%2==0?72.:108.;
                            int sx=cx+(int)Math.round(Math.cos(sang)*srr);
                            int sy=cy+(int)Math.round(Math.sin(sang)*srr);
                            addPoint(new Point(ch.children[k],chPt,sx,sy,4,race.key));
                            expand(box,sx,sy);
                        }
                    }
                }
                var cluster=new Cluster(race,box[0]-33,box[1]+33,box[2]-26,box[3]+28);
                clusters.add(cluster);
                byGroup.put(race.key,cluster);
                expand(allRaceBox,box[0],box[2]);
                expand(allRaceBox,box[1],box[3]);
            }
            var racesCluster=new Cluster(races,allRaceBox[0]-33,allRaceBox[1]+33,allRaceBox[2]-26,allRaceBox[3]+28);
            clusters.add(racesCluster);
            byGroup.put(races.key,racesCluster);
        }

        private void layoutArchitecture(Node root,Point origin) {
            // 上排四大城邦与下排五支遗迹设施按宽屏展开，地下遗址独立成团避免挤压和卡片溢出
            var hubs=java.util.Map.of(
                    "sacred_city",new int[]{-555,-165},
                    "qiyue_ancestral_land",new int[]{-200,-305},
                    "underground_great_wall",new int[]{200,-305},
                    "xun_city",new int[]{555,-165},
                    "field_settlements",new int[]{-545,175},
                    Bank.ENTRY,new int[]{-245,165},
                    "lunar_sites",new int[]{-30,220},
                    "field_landmarks",new int[]{235,255},
                    "underdeep_ruins",new int[]{560,165});
            int total=root.children.length;
            for (int i=0;i<total;i++) {
                var area=root.children[i];
                var pos=hubs.get(area.key);
                int x,y;
                if (pos!=null) {
                    x=pos[0];
                    y=pos[1];
                } else {
                    double fallback=-Math.PI/2+2*Math.PI*i/total;
                    x=(int)Math.round(520*Math.cos(fallback));
                    y=(int)Math.round(300*Math.sin(fallback));
                }
                double angle=Math.atan2(y,x);
                var center=new Point(area,origin,x,y,1,area.key);
                addPoint(center);
                int[] box={x,x,y,y};
                int count=area.children.length;
                if (count==1) {
                    int cx=x+(int)Math.round(80*Math.cos(angle)),cy=y+(int)Math.round(80*Math.sin(angle));
                    addPoint(new Point(area.children[0],center,cx,cy,2,area.key));
                    expand(box,cx,cy);
                } else if (count<=6) {
                    for (int j=0;j<count;j++) {
                        double a=angle+(j-(count-1)*.5)*2.85/Math.max(1,count-1);
                        int r=j%2==0?84:120;
                        int cx=x+(int)Math.round(r*Math.cos(a)),cy=y+(int)Math.round(r*Math.sin(a));
                        addPoint(new Point(area.children[j],center,cx,cy,2,area.key));
                        expand(box,cx,cy);
                    }
                } else {
                    double span=count>=17?4.95:count>=13?4.65:3.45;
                    int rIn=count>=17?92:count>=13?86:82,rOut=count>=17?146:count>=13?138:126;
                    for (int j=0;j<count;j++) {
                        double a=angle+(j-(count-1)*.5)*span/Math.max(1,count-1);
                        int r=j%2==0?rIn:rOut;
                        int cx=x+(int)Math.round(r*Math.cos(a)),cy=y+(int)Math.round(r*Math.sin(a));
                        addPoint(new Point(area.children[j],center,cx,cy,2,area.key));
                        expand(box,cx,cy);
                    }
                }
                var cl=new Cluster(area,box[0]-33,box[1]+33,box[2]-26,box[3]+28);
                clusters.add(cl);
                byGroup.put(area.key,cl);
            }
        }

        private void layoutFarming(Node root,Point origin) {
            // 左翼舒展作物栽培，右翼上下分置蓝淀土种植与挤取兽奶，整体保持宽屏比例且 0 重叠
            for (var branch:root.children) {
                if (branch.key.equals("farm_husbandry")) {
                    int hx=-115,hy=0;
                    var hub=new Point(branch,origin,hx,hy,1,branch.key);
                    addPoint(hub);
                    int[] box={hx,hx,hy,hy};
                    int n=branch.children.length;
                    for (int j=0;j<n;j++) {
                        double ang=Math.PI+(j-(n-1)*.5)*.28;
                        int r=j%2==0?112:168;
                        int x=hx+(int)Math.round(Math.cos(ang)*r),y=hy+(int)Math.round(Math.sin(ang)*r);
                        addPoint(new Point(branch.children[j],hub,x,y,2,branch.key));
                        expand(box,x,y);
                    }
                    farmingCluster(branch,box);
                } else {
                    boolean soil=branch.key.equals(Survey.INDIGO_FARMING);
                    int hx=125,hy=soil?-58:58;
                    var hub=new Point(branch,origin,hx,hy,1,branch.key);
                    addPoint(hub);
                    int[] box={hx,hx,hy,hy};
                    for (int j=0;j<branch.children.length;j++) {
                        int x=hx+90*(j+1),y=hy;
                        addPoint(new Point(branch.children[j],hub,x,y,2,branch.key));
                        expand(box,x,y);
                    }
                    farmingCluster(branch,box);
                }
            }
        }

        private void layoutCuisine(Node root,Point origin) {
            // 上翼以中轴对称展开烘焙与甜食，下翼并排三列展开煎锅、弧竹蒸笼与陶炖锅桌菜
            var links=new java.util.HashMap<String,Point>();
            int stoveIdx=0;
            for (var branch:root.children) {
                if (branch.key.equals(CuisineGuide.FOOD)) {
                    int hx=0,hy=-82;
                    var hub=new Point(branch,origin,hx,hy,1,branch.key);
                    addPoint(hub);
                    int[] box={hx,hx,hy,hy};
                    int leaves=0,leafIdx=0;
                    for (var child:branch.children) if (child.children.length==0) leaves++;
                    for (var child:branch.children) {
                        boolean spire=child.children.length>0;
                        int x=spire?hx:hx+(int)Math.round((leafIdx++-(leaves-1)*.5)*216);
                        int y=spire?hy-66:hy-36;
                        var food=new Point(child,hub,x,y,2,branch.key);
                        addPoint(food);
                        expand(box,x,y);
                        for (int k=0;k<child.children.length;k++) {
                            int uy=y-66*(k+1);
                            addPoint(new Point(child.children[k],food,x,uy,3,branch.key));
                            expand(box,x,uy);
                        }
                    }
                    farmingCluster(branch,box);
                } else {
                    int sx=(stoveIdx++-1)*268,sy=88;
                    var stove=new Point(branch,origin,sx,sy,1,branch.key);
                    addPoint(stove);
                    int[] area={sx,sx,sy,sy};
                    var columns=new Point[]{stove,stove,stove};
                    for (int j=0;j<branch.children.length;j++) {
                        int col=j%columns.length;
                        var dish=new Point(branch.children[j],stove,sx+(col-1)*82,sy+(j/3+1)*64,2,branch.key);
                        addPoint(dish);
                        links.put(dish.node.key,columns[col]);
                        columns[col]=dish;
                        expand(area,dish.x,dish.y);
                    }
                    farmingCluster(branch,area);
                }
            }
            rowLinks=java.util.Map.copyOf(links);
        }

        private void layoutTools(Node root,Point origin) {
            // 上翼以中轴对称排布收纳器具、探测与辅助、营建量具，下翼对应排布制式工具、位移器具与钓鱼
            for (var branch:root.children) {
                int n=branch.children.length;
                if (branch.key.equals("utility_tools")) {
                    int hx=0,hy=-92;
                    var hub=new Point(branch,origin,hx,hy,1,branch.key);
                    addPoint(hub);
                    int[] box={hx,hx,hy,hy};
                    for (int j=0;j<n;j++) {
                        double ang=-Math.PI/2.+(j-(n-1)*.5)*.27;
                        int r=j%2==0?128:196;
                        int x=hx+(int)Math.round(Math.cos(ang)*r),y=hy+(int)Math.round(Math.sin(ang)*r);
                        addPoint(new Point(branch.children[j],hub,x,y,2,branch.key));
                        expand(box,x,y);
                    }
                    var cl=new Cluster(branch,box[0]-34,box[1]+34,box[2]-26,box[3]+28);
                    clusters.add(cl); byGroup.put(branch.key,cl);
                } else if (branch.key.equals("storage_tools") || branch.key.equals("layout_tools")) {
                    boolean left=branch.key.equals("storage_tools");
                    int hx=left?-330:330,hy=-86;
                    var hub=new Point(branch,origin,hx,hy,1,branch.key);
                    addPoint(hub);
                    int[] box={hx,hx,hy,hy};
                    double base=left?-Math.PI*.55:-Math.PI*.45;
                    for (int j=0;j<n;j++) {
                        double ang=base+(j-(n-1)*.5)*.64;
                        int r=j==1?108:88;
                        int x=hx+(int)Math.round(Math.cos(ang)*r),y=hy+(int)Math.round(Math.sin(ang)*r);
                        addPoint(new Point(branch.children[j],hub,x,y,2,branch.key));
                        expand(box,x,y);
                    }
                    var cl=new Cluster(branch,box[0]-34,box[1]+34,box[2]-26,box[3]+28);
                    clusters.add(cl); byGroup.put(branch.key,cl);
                } else if (branch.key.equals("mobility_tools")) {
                    int hx=0,hy=94;
                    var hub=new Point(branch,origin,hx,hy,1,branch.key);
                    addPoint(hub);
                    int[] box={hx,hx,hy,hy};
                    for (int j=0;j<n;j++) {
                        double ang=Math.PI/2.+(j-(n-1)*.5)*.50;
                        int r=j%2==0?90:124;
                        int x=hx+(int)Math.round(Math.cos(ang)*r),y=hy+(int)Math.round(Math.sin(ang)*r);
                        addPoint(new Point(branch.children[j],hub,x,y,2,branch.key));
                        expand(box,x,y);
                    }
                    var cl=new Cluster(branch,box[0]-34,box[1]+34,box[2]-26,box[3]+28);
                    clusters.add(cl); byGroup.put(branch.key,cl);
                } else if (branch.key.equals("standard_tools")) {
                    int hx=-330,hy=86;
                    var hub=new Point(branch,origin,hx,hy,1,branch.key);
                    addPoint(hub);
                    int[] box={hx,hx,hy,hy};
                    for (int j=0;j<n;j++) {
                        double ang=Math.PI*.52+(j-(n-1)*.5)*.78;
                        int x=hx+(int)Math.round(Math.cos(ang)*90),y=hy+(int)Math.round(Math.sin(ang)*90);
                        addPoint(new Point(branch.children[j],hub,x,y,2,branch.key));
                        expand(box,x,y);
                    }
                    var cl=new Cluster(branch,box[0]-34,box[1]+34,box[2]-26,box[3]+28);
                    clusters.add(cl); byGroup.put(branch.key,cl);
                } else {
                    int hx=330,hy=86;
                    var hub=new Point(branch,origin,hx,hy,1,branch.key);
                    addPoint(hub);
                    int[] box={hx,hx,hy,hy};
                    for (int j=0;j<n;j++) {
                        int x=hx+(int)Math.round((j-(n-1)*.5)*76),y=hy+86;
                        addPoint(new Point(branch.children[j],hub,x,y,2,branch.key));
                        expand(box,x,y);
                    }
                    var cl=new Cluster(branch,box[0]-34,box[1]+34,box[2]-26,box[3]+28);
                    clusters.add(cl); byGroup.put(branch.key,cl);
                }
            }
        }

        private void layoutBuilding(Node root,Point origin) {
            // 上翼三支排布移门、照明灯具与砌筑建材，下翼分置陈设纹饰与染绘制墨，宽屏均衡且 0 重叠
            for (var branch:root.children) {
                if (branch.key.equals("sliding_doors")) {
                    int hx=-250,hy=-95;
                    var hub=new Point(branch,origin,hx,hy,1,branch.key);
                    addPoint(hub);
                    int[] box={hx,hx,hy,hy};
                    int n=branch.children.length;
                    for (int j=0;j<n;j++) {
                        double ang=-Math.PI*.78+(j-(n-1)*.5)*.58;
                        int r=j%2==0?86:118;
                        int x=hx+(int)Math.round(Math.cos(ang)*r),y=hy+(int)Math.round(Math.sin(ang)*r);
                        addPoint(new Point(branch.children[j],hub,x,y,2,branch.key));
                        expand(box,x,y);
                    }
                    var cl=new Cluster(branch,box[0]-34,box[1]+34,box[2]-26,box[3]+28);
                    clusters.add(cl); byGroup.put(branch.key,cl);
                } else if (branch.key.equals("lighting_craft")) {
                    int hx=0,hy=-110;
                    var hub=new Point(branch,origin,hx,hy,1,branch.key);
                    addPoint(hub);
                    int[] box={hx,hx,hy,hy};
                    int n=branch.children.length;
                    for (int j=0;j<n;j++) {
                        double ang=-Math.PI/2.+(j-(n-1)*.5)*.27;
                        int r=j%2==0?104:156;
                        int x=hx+(int)Math.round(Math.cos(ang)*r),y=hy+(int)Math.round(Math.sin(ang)*r);
                        addPoint(new Point(branch.children[j],hub,x,y,2,branch.key));
                        expand(box,x,y);
                    }
                    var cl=new Cluster(branch,box[0]-34,box[1]+34,box[2]-26,box[3]+28);
                    clusters.add(cl); byGroup.put(branch.key,cl);
                } else if (branch.key.equals("building_blocks")) {
                    int hx=250,hy=-95;
                    var hub=new Point(branch,origin,hx,hy,1,branch.key);
                    addPoint(hub);
                    int[] box={hx,hx,hy,hy};
                    int n=branch.children.length;
                    for (int j=0;j<n;j++) {
                        var ch=branch.children[j];
                        double ang=-Math.PI*.22+(j-(n-1)*.5)*.48;
                        int r=j%2==0?88:116;
                        int x=hx+(int)Math.round(Math.cos(ang)*r),y=hy+(int)Math.round(Math.sin(ang)*r);
                        var pt=new Point(ch,hub,x,y,2,branch.key);
                        addPoint(pt);
                        expand(box,x,y);
                        for (int k=0;k<ch.children.length;k++) {
                            int sx=x+(int)Math.round(Math.cos(ang)*64*(k+1)),sy=y+(int)Math.round(Math.sin(ang)*64*(k+1));
                            addPoint(new Point(ch.children[k],pt,sx,sy,3,branch.key));
                            expand(box,sx,sy);
                        }
                    }
                    var cl=new Cluster(branch,box[0]-34,box[1]+34,box[2]-26,box[3]+28);
                    clusters.add(cl); byGroup.put(branch.key,cl);
                } else if (branch.key.equals("decor_crafts")) {
                    int hx=-230,hy=105;
                    var hub=new Point(branch,origin,hx,hy,1,branch.key);
                    addPoint(hub);
                    int[] box={hx,hx,hy,hy};
                    int n=branch.children.length;
                    for (int j=0;j<n;j++) {
                        double ang=Math.PI*.72+(j-(n-1)*.5)*.68;
                        int x=hx+(int)Math.round(Math.cos(ang)*88),y=hy+(int)Math.round(Math.sin(ang)*88);
                        addPoint(new Point(branch.children[j],hub,x,y,2,branch.key));
                        expand(box,x,y);
                    }
                    var cl=new Cluster(branch,box[0]-34,box[1]+34,box[2]-26,box[3]+28);
                    clusters.add(cl); byGroup.put(branch.key,cl);
                } else {
                    int hx=85,hy=105;
                    var hub=new Point(branch,origin,hx,hy,1,branch.key);
                    addPoint(hub);
                    int[] box={hx,hx,hy,hy};
                    int[][] offs={{-85,76},{-35,128},{25,134},{105,100},{195,25}};
                    for (int j=0;j<branch.children.length;j++) {
                        var ch=branch.children[j];
                        int x=hx+(j<offs.length?offs[j][0]:j*60),y=hy+(j<offs.length?offs[j][1]:80);
                        var pt=new Point(ch,hub,x,y,2,branch.key);
                        addPoint(pt);
                        expand(box,x,y);
                        int scnt=ch.children.length;
                        if (scnt==2) {
                            for (int k=0;k<scnt;k++) {
                                double ang=Math.PI*.36+(k-.5)*.82;
                                int sx=x+(int)Math.round(Math.cos(ang)*72),sy=y+(int)Math.round(Math.sin(ang)*72);
                                addPoint(new Point(ch.children[k],pt,sx,sy,3,branch.key));
                                expand(box,sx,sy);
                            }
                        } else if (scnt>0) {
                            for (int k=0;k<scnt;k++) {
                                var sub=ch.children[k];
                                double ang=Math.PI*.08+(k-(scnt-1)*.5)*.30;
                                int rr=k%2==0?96:150;
                                int sx=x+(int)Math.round(Math.cos(ang)*rr),sy=y+(int)Math.round(Math.sin(ang)*rr);
                                var spt=new Point(sub,pt,sx,sy,3,branch.key);
                                addPoint(spt);
                                expand(box,sx,sy);
                                for (int m=0;m<sub.children.length;m++) {
                                    int px=sx+(int)Math.round(Math.cos(ang)*62*(m+1)),py=sy+(int)Math.round(Math.sin(ang)*62*(m+1));
                                    addPoint(new Point(sub.children[m],spt,px,py,4,branch.key));
                                    expand(box,px,py);
                                }
                            }
                        }
                    }
                    var cl=new Cluster(branch,box[0]-34,box[1]+34,box[2]-26,box[3]+28);
                    clusters.add(cl); byGroup.put(branch.key,cl);
                }
            }
        }

        private void farmingCluster(Node branch,int[] bounds) {
            var section=new Cluster(branch,bounds[0]-38,bounds[1]+38,bounds[2]-24,bounds[3]+30);
            clusters.add(section);
            byGroup.put(branch.key,section);
        }

        private void layoutAerospace(Node root,Point origin) {
            // 上翼以舒展三拱排布三颗卫星，下左双列展开火箭工业，下右扇展舱外生存，避免跨区重叠并压平纵高
            var voyage=root.children[0];
            var voyPt=new Point(voyage,origin,0,-88,1,voyage.key);
            addPoint(voyPt);
            int[] box={voyPt.x,voyPt.x,voyPt.y,voyPt.y};
            int[][] offsets={{-225,-45},{0,-135},{225,-45}};
            double[] dirs={Math.PI*1.05,-Math.PI*.5,-Math.PI*.05};
            for (int m=0;m<voyage.children.length;m++) {
                var moon=voyage.children[m];
                int mx=voyPt.x+(m<offsets.length?offsets[m][0]:(m-1)*225);
                int my=voyPt.y+(m<offsets.length?offsets[m][1]:-45);
                double mdir=m<dirs.length?dirs[m]:-Math.PI/2;
                var moonPt=new Point(moon,voyPt,mx,my,2,voyage.key);
                addPoint(moonPt);
                expand(box,mx,my);
                int rcnt=moon.children.length;
                double rspan=1.85,rstep=rcnt>1?rspan/(rcnt-1):0.;
                for (int i=0;i<rcnt;i++) {
                    var reg=moon.children[i];
                    double ra=mdir-rspan/2.+i*rstep;
                    double rr=i==1?104.:94.;
                    int rx=mx+(int)Math.round(Math.cos(ra)*rr);
                    int ry=my+(int)Math.round(Math.sin(ra)*rr);
                    var regPt=new Point(reg,moonPt,rx,ry,3,voyage.key);
                    addPoint(regPt);
                    expand(box,rx,ry);
                    int scnt=reg.children.length;
                    if (scnt==1) {
                        int sx=rx+(int)Math.round(Math.cos(ra)*66),sy=ry+(int)Math.round(Math.sin(ra)*66);
                        addPoint(new Point(reg.children[0],regPt,sx,sy,4,voyage.key));
                        expand(box,sx,sy);
                    } else if (scnt>1) {
                        double sspan=.80*(scnt-1),sstep=sspan/(scnt-1);
                        for (int j=0;j<scnt;j++) {
                            double sa=ra-sspan/2.+j*sstep;
                            double sr=scnt==2?70.:(j==1?90.:70.);
                            int sx=rx+(int)Math.round(Math.cos(sa)*sr);
                            int sy=ry+(int)Math.round(Math.sin(sa)*sr);
                            addPoint(new Point(reg.children[j],regPt,sx,sy,4,voyage.key));
                            expand(box,sx,sy);
                        }
                    }
                }
            }
            var cl=new Cluster(voyage,box[0]-33,box[1]+33,box[2]-26,box[3]+28);
            clusters.add(cl);
            byGroup.put(voyage.key,cl);

            var links=new java.util.HashMap<String,Point>();
            if (root.children.length>1) {
                var rocket=root.children[1];
                int rx0=-115,ry0=126;
                var head=new Point(rocket,origin,rx0,ry0,1,rocket.key);
                addPoint(head);
                int[] span={rx0,rx0,ry0,ry0};
                int split=(rocket.children.length+1)/2;
                for (int col=0;col<2;col++) {
                    int from=col==0?0:split,to=col==0?split:rocket.children.length;
                    int colX=col==0?rx0-52:rx0+52,dx=col==0?-1:1;
                    int y=ry0+62;
                    Point last=head;
                    for (int idx=from;idx<to;idx++) {
                        var child=rocket.children[idx];
                        var pt=new Point(child,head,colX,y,2,rocket.key);
                        links.put(child.key,last);
                        last=pt;
                        addPoint(pt);
                        expand(span,colX,y);
                        Point first=pt,prev=pt;
                        for (int j=0;j<child.children.length;j++) {
                            int x=colX+dx*(70+(j%6)*62),dy=y+j/6*58;
                            var leaf=new Point(child.children[j],pt,x,dy,3,rocket.key);
                            links.put(leaf.node.key,j%6==0?first:prev);
                            if (j%6==0) first=leaf;
                            prev=leaf;
                            addPoint(leaf);
                            expand(span,x,dy);
                        }
                        y+=Math.max(1,(child.children.length+5)/6)*58+14;
                    }
                }
                var section=new Cluster(rocket,span[0]-32,span[1]+32,span[2]-24,span[3]+26);
                clusters.add(section);
                byGroup.put(rocket.key,section);
            }
            if (root.children.length>2) {
                var suit=root.children[2];
                int sx0=430,sy0=145;
                var head=new Point(suit,origin,sx0,sy0,1,suit.key);
                addPoint(head);
                int[] span={sx0,sx0,sy0,sy0};
                int n=suit.children.length;
                double sdir=Math.PI*.32,sspan=2.05;
                for (int j=0;j<n;j++) {
                    double ang=n<=1?sdir:sdir+sspan*(j/(n-1.)-.5);
                    int rr=j%2==0?86:128;
                    int cx=sx0+(int)Math.round(Math.cos(ang)*rr),cy=sy0+(int)Math.round(Math.sin(ang)*rr);
                    addPoint(new Point(suit.children[j],head,cx,cy,2,suit.key));
                    expand(span,cx,cy);
                }
                var section=new Cluster(suit,span[0]-32,span[1]+32,span[2]-24,span[3]+26);
                clusters.add(section);
                byGroup.put(suit.key,section);
            }
            rowLinks=java.util.Map.copyOf(links);
        }

        private void layoutMaterials(Node root,Point origin) {
            // 合金精简至 29 种后，将矿石置左翼、合金置右翼，其余轻量材料分居上下中轴，适配宽屏比例且 0 交叉
            var byBranch=new java.util.LinkedHashMap<String,Node>();
            for (var ch:root.children) byBranch.put(ch.key,ch);

            var minerals=byBranch.get("minerals");
            if (minerals!=null) {
                int mx=-195,my=0;
                var mPt=new Point(minerals,origin,mx,my,1,minerals.key);
                addPoint(mPt);
                int[] mBox={mx,mx,my,my};
                int[][] oOff={{-135,-268},{-360,-172},{-310,12},{-355,210},{-125,248}};
                double[] oDir={-Math.PI*.65,-Math.PI*.84,Math.PI,Math.PI*.80,Math.PI*.62};
                double[] oIn={88.,88.,88.,92.,72.},oOut={136.,136.,136.,144.,72.},oSpan={2.25,2.25,2.25,2.38,1.30};
                for (int i=0;i<minerals.children.length;i++) {
                    var grp=minerals.children[i];
                    int gx=mx+(i<oOff.length?oOff[i][0]:-260),gy=my+(i<oOff.length?oOff[i][1]:(i-2)*110);
                    double fdir=i<oDir.length?oDir[i]:Math.PI;
                    double rin=i<oIn.length?oIn[i]:84.,rout=i<oOut.length?oOut[i]:128.,span=i<oSpan.length?oSpan[i]:1.95;
                    var gPt=new Point(grp,mPt,gx,gy,2,minerals.key);
                    addPoint(gPt);
                    expand(mBox,gx,gy);
                    int cnt=grp.children.length;
                    double step=cnt>1?span/(cnt-1):0.,start=fdir-span/2.;
                    for (int j=0;j<cnt;j++) {
                        double ang=start+j*step,rr=j%2==0?rin:rout;
                        int cx=gx+(int)Math.round(Math.cos(ang)*rr),cy=gy+(int)Math.round(Math.sin(ang)*rr);
                        addPoint(new Point(grp.children[j],gPt,cx,cy,3,minerals.key));
                        expand(mBox,cx,cy);
                    }
                }
                var mCl=new Cluster(minerals,mBox[0]-33,mBox[1]+33,mBox[2]-26,mBox[3]+28);
                clusters.add(mCl);
                byGroup.put(minerals.key,mCl);
            }

            var alloys=byBranch.get(AlloyGuide.ROOT);
            if (alloys!=null) {
                int ax=195,ay=0;
                var aPt=new Point(alloys,origin,ax,ay,1,alloys.key);
                addPoint(aPt);
                int[] aBox={ax,ax,ay,ay};
                int[][] aOff={{125,-268},{310,-210},{420,-90},{245,0},{420,90},{310,210},{125,268}};
                double[] aDir={-Math.PI*.35,-Math.PI*.22,-Math.PI*.08,0.,Math.PI*.08,Math.PI*.22,Math.PI*.35};
                double[] aIn={80.,76.,72.,72.,72.,76.,80.},aOut={122.,110.,72.,72.,72.,110.,122.},aSpan={1.95,1.48,1.25,1.25,1.25,1.48,1.95};
                for (int i=0;i<alloys.children.length;i++) {
                    var grp=alloys.children[i];
                    int gx=ax+(i<aOff.length?aOff[i][0]:260),gy=ay+(i<aOff.length?aOff[i][1]:(i-3)*85);
                    double fdir=i<aDir.length?aDir[i]:0.;
                    double rin=i<aIn.length?aIn[i]:74.,rout=i<aOut.length?aOut[i]:108.,span=i<aSpan.length?aSpan[i]:1.5;
                    var gPt=new Point(grp,aPt,gx,gy,2,alloys.key);
                    addPoint(gPt);
                    expand(aBox,gx,gy);
                    int cnt=grp.children.length;
                    double step=cnt>1?span/(cnt-1):0.,start=fdir-span/2.;
                    for (int j=0;j<cnt;j++) {
                        double ang=start+j*step,rr=j%2==0?rin:rout;
                        int cx=gx+(int)Math.round(Math.cos(ang)*rr),cy=gy+(int)Math.round(Math.sin(ang)*rr);
                        addPoint(new Point(grp.children[j],gPt,cx,cy,3,alloys.key));
                        expand(aBox,cx,cy);
                    }
                }
                var aCl=new Cluster(alloys,aBox[0]-33,aBox[1]+33,aBox[2]-26,aBox[3]+28);
                clusters.add(aCl);
                byGroup.put(alloys.key,aCl);
            }

            placeSmallMaterial(byBranch.get("ironbark_blank"),origin,-118,-105,-Math.PI*.66,68,.82);
            placeSmallMaterial(byBranch.get("mineral_sands"),origin,-10,-122,-Math.PI*.53,76,.78);
            placeSmallMaterial(byBranch.get("natural_fluids"),origin,118,-105,-Math.PI*.32,78,.76);
            placeSmallMaterial(byBranch.get("set_glue"),origin,-140,88,Math.PI*.72,74,.76);
            placeSmallMaterial(byBranch.get(AlloyGuide.RARE_ROOT),origin,140,88,Math.PI*.28,76,.66);

            var local=byBranch.get("local_materials");
            if (local!=null) {
                int lx=0,ly=140;
                var lPt=new Point(local,origin,lx,ly,1,local.key);
                addPoint(lPt);
                int[] lBox={lx,lx,ly,ly};
                int lcnt=local.children.length;
                double lspan=1.85,lstep=lcnt>1?lspan/(lcnt-1):0.;
                for (int j=0;j<lcnt;j++) {
                    var ch=local.children[j];
                    double ang=Math.PI/2-lspan/2+j*lstep;
                    int rr=j%2==0?82:124;
                    int cx=lx+(int)Math.round(Math.cos(ang)*rr),cy=ly+(int)Math.round(Math.sin(ang)*rr);
                    var cPt=new Point(ch,lPt,cx,cy,2,local.key);
                    addPoint(cPt);
                    expand(lBox,cx,cy);
                    if (ch.children.length==1) {
                        var sub=ch.children[0];
                        int sx=cx+(int)Math.round(Math.cos(ang)*62),sy=cy+(int)Math.round(Math.sin(ang)*62);
                        var sPt=new Point(sub,cPt,sx,sy,3,local.key);
                        addPoint(sPt);
                        expand(lBox,sx,sy);
                        if (sub.children.length==1) {
                            int sx2=sx+(int)Math.round(Math.cos(ang)*60),sy2=sy+(int)Math.round(Math.sin(ang)*60);
                            addPoint(new Point(sub.children[0],sPt,sx2,sy2,4,local.key));
                            expand(lBox,sx2,sy2);
                        }
                    } else if (ch.children.length>1) {
                        int scnt=ch.children.length;
                        for (int k=0;k<scnt;k++) {
                            double sang=ang+(k-(scnt-1)*.5)*.72;
                            int sx=cx+(int)Math.round(Math.cos(sang)*68),sy=cy+(int)Math.round(Math.sin(sang)*68);
                            addPoint(new Point(ch.children[k],cPt,sx,sy,3,local.key));
                            expand(lBox,sx,sy);
                        }
                    }
                }
                var lCl=new Cluster(local,lBox[0]-33,lBox[1]+33,lBox[2]-26,lBox[3]+28);
                clusters.add(lCl);
                byGroup.put(local.key,lCl);
            }
        }

        private void placeSmallMaterial(Node branch,Point origin,int bx,int by,double dir,int radius,double step) {
            if (branch==null) return;
            var bPt=new Point(branch,origin,bx,by,1,branch.key);
            addPoint(bPt);
            int[] box={bx,bx,by,by};
            int cnt=branch.children.length;
            for (int j=0;j<cnt;j++) {
                double ang=cnt==1?dir:dir+(j-(cnt-1)*.5)*step;
                int cx=bx+(int)Math.round(Math.cos(ang)*radius),cy=by+(int)Math.round(Math.sin(ang)*radius);
                addPoint(new Point(branch.children[j],bPt,cx,cy,2,branch.key));
                expand(box,cx,cy);
            }
            var cl=new Cluster(branch,box[0]-33,box[1]+33,box[2]-26,box[3]+28);
            clusters.add(cl);
            byGroup.put(branch.key,cl);
        }

        private void layoutMachines(Node root,Point origin) {
            // 时代轴独占上方视野，四组单格加工设备沿左右及下半弧均衡展开
            int ageY=-155;
            var parent=origin;
            for (int i=0;i<MachineGuide.AGES.size();i++) {
                var age=parent.node.children[0];
                int x=-210+i*84;
                parent=new Point(age,parent,x,ageY,parent.depth+1,age.key);
                addPoint(parent);
                var cluster=new Cluster(age,x-37,x+37,ageY-27,ageY+30);
                clusters.add(cluster);
                byGroup.put(age.key,cluster);
            }
            int[][] hubs={{-345,-10},{-155,165},{155,165},{345,-10}};
            double[] dirs={Math.PI*.96,Math.PI*.64,Math.PI*.36,Math.PI*.04};
            double[] spans={138.,118.,132.,138.};
            int[] rIns={88,84,88,88},rOuts={148,138,146,148};
            placeMachineGroups(root,origin,1,hubs,dirs,spans,rIns,rOuts);
        }

        private void layoutFactories(Node root,Point origin) {
            // 左侧安放结构构件与改装模块，上右下依工艺功能环布五类多方块加工产线
            int[][] hubs={{-315,-120},{-295,125},{-20,-215},{275,-155},{330,45},{185,220},{-55,215}};
            double[] dirs={-Math.PI*.85,Math.PI*.82,-Math.PI*.50,-Math.PI*.24,Math.PI*.04,Math.PI*.34,Math.PI*.62};
            double[] spans={130.,106.,130.,106.,106.,86.,136.};
            int[] rIns={86,86,86,86,86,86,92},rOuts={138,130,138,130,130,126,150};
            placeMachineGroups(root,origin,0,hubs,dirs,spans,rIns,rOuts);
        }

        private void layoutPower(Node root,Point origin) {
            // 左侧上下分置单机发电与储电，右侧按自然能、热机与核能展开三类大型发电站
            int[][] hubs={{-250,-75},{-195,135},{210,-165},{275,15},{195,190}};
            double[] dirs={-Math.PI*.92,Math.PI*.76,-Math.PI*.30,0.,Math.PI*.38};
            double[] spans={136.,64.,108.,108.,66.};
            int[] rIns={90,90,86,86,90},rOuts={146,90,134,134,90};
            placeMachineGroups(root,origin,0,hubs,dirs,spans,rIns,rOuts);
        }

        private void layoutCompute(Node root,Point origin) {
            // 计算主机与机房组件左右对开，保证算力分支清晰舒展
            int[][] hubs={{-155,0},{155,0}};
            double[] dirs={Math.PI,0.};
            double[] spans={0.,96.};
            int[] rIns={92,94},rOuts={92,124};
            placeMachineGroups(root,origin,0,hubs,dirs,spans,rIns,rOuts);
        }

        private void layoutLogistics(Node root,Point origin) {
            // 左侧展开六类输送管道，右侧安放物流驱动与管道装配设备
            int[][] hubs={{-185,0},{175,0}};
            double[] dirs={Math.PI,0.};
            double[] spans={140.,70.};
            int[] rIns={96,96},rOuts={148,96};
            placeMachineGroups(root,origin,0,hubs,dirs,spans,rIns,rOuts);
        }

        private void layoutStorage(Node root,Point origin) {
            // 左侧上下分置便携储罐与仓储构件，右侧展开四类大型仓储设备
            int[][] hubs={{-195,-90},{-195,90},{195,0}};
            double[] dirs={-Math.PI*.78,Math.PI*.78,0.};
            double[] spans={66.,66.,120.};
            int[] rIns={90,90,94},rOuts={90,90,140};
            placeMachineGroups(root,origin,0,hubs,dirs,spans,rIns,rOuts);
        }

        private void layoutResearch(Node root,Point origin) {
            // 对撞机向左分为数据和反物质两路，储罐只接反物质一路；管道微向右下错开，避免与对撞机分组框重叠
            for (var branch:root.children) {
                int x,y;
                switch (branch.key) {
                    case Research.COLLIDER -> { x=-145; y=0; }
                    case "research_modules" -> { x=-45; y=-135; }
                    case "research_pipes" -> { x=-25; y=132; }
                    case "research_structure" -> { x=165; y=0; }
                    default -> { x=0; y=180; }
                }
                var hub=new Point(branch,origin,x,y,1,branch.key);
                addPoint(hub);
                int[] box={x,x,y,y};
                int n=branch.children.length;
                if (branch.key.equals(Research.COLLIDER)) {
                    for (var product:branch.children) {
                        int cy=product.key.equals(Research.DATA)?-67:67;
                        var point=new Point(product,hub,x-114,cy,2,branch.key);
                        addPoint(point);
                        expand(box,point.x,point.y);
                        for (var storage:product.children) {
                            addPoint(new Point(storage,point,point.x-114,cy,3,branch.key));
                            expand(box,point.x-114,cy);
                        }
                    }
                } else if (branch.key.equals("research_structure") && n>0) {
                    double span=2.66;
                    for (int j=0;j<n;j++) {
                        double ang=n<=1?0.:-span/2.+span*j/(n-1.);
                        int rr=j%2==0?162:224;
                        int cx=x+(int)Math.round(Math.cos(ang)*rr),cy=y+(int)Math.round(Math.sin(ang)*rr);
                        addPoint(new Point(branch.children[j],hub,cx,cy,2,branch.key));
                        expand(box,cx,cy);
                    }
                } else if (n>0) {
                    for (int j=0;j<n;j++) {
                        double ang=Math.PI/2.+(j-(n-1.)/2.)*1.05;
                        int cx=x+(int)Math.round(Math.cos(ang)*90),cy=y+(int)Math.round(Math.sin(ang)*90);
                        addPoint(new Point(branch.children[j],hub,cx,cy,2,branch.key));
                        expand(box,cx,cy);
                    }
                }
                var cluster=new Cluster(branch,box[0]-34,box[1]+34,box[2]-26,box[3]+28);
                clusters.add(cluster);
                byGroup.put(branch.key,cluster);
            }
        }

        private void placeMachineGroups(Node root,Point origin,int start,int[][] hubs,double[] dirs,double[] spans,int[] rIns,int[] rOuts) {
            for (int i=start;i<root.children.length;i++) {
                var group=root.children[i];
                int slot=i-start;
                int x=slot<hubs.length?hubs[slot][0]:(slot-1)*200;
                int y=slot<hubs.length?hubs[slot][1]:120;
                double fdir=slot<dirs.length?dirs[slot]:0.;
                double span=Math.toRadians(slot<spans.length?spans[slot]:110.);
                int rIn=slot<rIns.length?rIns[slot]:86,rOut=slot<rOuts.length?rOuts[slot]:134;
                var hub=new Point(group,origin,x,y,1,group.key);
                addPoint(hub);
                int[] box={x,x,y,y};
                int n=group.children.length;
                for (int j=0;j<n;j++) {
                    double ang=fdir+(n<=1?0:span*(j/(n-1.)-.5));
                    int rr=j%2==0?rIn:rOut;
                    int cx=x+(int)Math.round(Math.cos(ang)*rr);
                    int cy=y+(int)Math.round(Math.sin(ang)*rr);
                    var machine=new Point(group.children[j],hub,cx,cy,2,group.key);
                    addPoint(machine);
                    expand(box,cx,cy);
                    // 服务器的配线、桥架与换热器从所属设备向外展开，和设备共用分组视野。
                    var parts=machine.node.children;
                    for (int k=0;k<parts.length;k++) {
                        double dir=ang+Math.toRadians(42)*(k-(parts.length-1)*.5);
                        int px=cx+(int)Math.round(Math.cos(dir)*78);
                        int py=cy+(int)Math.round(Math.sin(dir)*78);
                        addPoint(new Point(parts[k],machine,px,py,3,group.key));
                        expand(box,px,py);
                    }
                }
                var cluster=new Cluster(group,box[0]-34,box[1]+34,box[2]-26,box[3]+29);
                clusters.add(cluster);
                byGroup.put(group.key,cluster);
            }
        }
        private static void expand(int[] box,int x,int y) {
            box[0]=Math.min(box[0],x);
            box[1]=Math.max(box[1],x);
            box[2]=Math.min(box[2],y);
            box[3]=Math.max(box[3],y);
        }

        private void layoutPlanet(Node root,Point origin) {
            var topRow=new java.util.ArrayList<Node>();
            var botRow=new java.util.ArrayList<Node>();
            for (var child:root.children) {
                if (Planets.isPlanet(child.key)) botRow.add(child);
                else topRow.add(child);
            }
            placeOrbitRow(topRow,origin,-62);
            placeOrbitRow(botRow,origin,62);
        }

        private void placeOrbitRow(java.util.List<Node> row,Point origin,int y) {
            int n=row.size();
            for (int i=0;i<n;i++) {
                int x=(int)Math.round((i-(n-1)/2.0)*74);
                var node=row.get(i);
                var pt=new Point(node,origin,x,y,1,node.key);
                addPoint(pt);
                var cl=new Cluster(node,x-36,x+36,y-30,y+30);
                clusters.add(cl);
                byGroup.put(node.key,cl);
            }
        }

        private void addPoint(Point p) {
            points.add(p);
            byKey.put(p.node.key,p);
            low=Math.min(low,p.x);
            high=Math.max(high,p.x);
            minY=Math.min(minY,p.y);
            maxY=Math.max(maxY,p.y);
        }
    }

    private record SearchEntry(int page,String groupKey,Node node,int sheetIndex,String sheetKey,
                               AtlasSearch.Index titleIdx,AtlasSearch.Index sheetIdx,AtlasSearch.Index descIdx) {}
    private record SearchHit(SearchEntry entry,int score) {}

    // 只保留与语言、存档和玩家无关的目录顺序及几何数据
    private static final class Catalog {
        static final Chart[] layouts=java.util.Arrays.stream(AtlasTree.MAPS).map(Chart::new).toArray(Chart[]::new);
        static final Node[] civilizationMenu=java.util.Arrays.stream(AtlasTree.MAPS[4].children).flatMap(branch ->
                branch.key.equals(CityAtlas.PEOPLE) ? java.util.stream.Stream.of(branch)
                        : java.util.stream.Stream.concat(java.util.stream.Stream.of(branch),java.util.Arrays.stream(branch.children)))
                .toArray(Node[]::new);
        static final Node[] machineMenu=groups(MachineGuide.ROOT);
        private static Node[] groups(String key) {
            return java.util.Arrays.stream(layouts).filter(c->c.byKey.containsKey(key))
                    .flatMap(c->c.clusters.stream()).map(Cluster::branch).toArray(Node[]::new);
        }
        static final java.util.Map<String,Link> links=destinations(layouts);
    }

    private final Chart[] charts=java.util.Arrays.stream(Catalog.layouts).map(Chart::new).toArray(Chart[]::new);
    private Node[] sideGroups() {
        if (maps[page].key.equals(MachineGuide.ROOT)) return Catalog.machineMenu;
        return page==4?Catalog.civilizationMenu:maps[page].children;
    }
    private Chart chart() { return charts[page]; }
    private int edge,extra;
    private int thirdTabScroll;
    private boolean isEco() { return page < 6; }
    private boolean isCondition() { return page==6 || page==7; }
    private boolean isCraft() { return page >= TERMINAL_PAGE && page < CRAFT_END; }
    private boolean hasSubTabs() { return isEco() || isCondition() || isCraft(); }
    private boolean hasThirdTabs() { return selected==null && !mailOpen && isCraft() && techTierOf(page).pageCount>1; }
    private int subBase() { return isEco()?0:isCondition()?6:TERMINAL_PAGE; }
    private int subCount() { return isEco()?6:isCondition()?2:TECH_TIERS.length; }
    private static int topTab(int index) { return index<6?0:index<8?1:index==COMPAT_PAGE?5:index>=TERMINAL_PAGE?4:index-6; }
    private int viewTop() { return hasThirdTabs() ? 69 : hasSubTabs() ? 55 : 42; }
    private int panelTop() { return top-extra/2; }
    private int sideLeft() { return 8-edge; }
    private int sideW() { return Math.clamp((292+2*edge)/4,104,136); }
    private int sideRight() { return sideLeft()+sideW(); }
    private int graphLeft() { return sidebarOpen ? sideRight()+4 : 8-edge; }
    private int graphRight() { return 300+edge; }
    private int graphW() { return Math.max(80,graphRight()-graphLeft()); }
    private int graphMidX() { return (graphLeft()+graphRight())/2; }
    private int midY() { return (viewTop() + 185 + extra) / 2; }
    private static final int BTN_MAIL=0, BTN_CODEX=1, BTN_SEARCH=2, BTN_RECENT=3;
    private int toggleX() { return 8-edge; }
    private int toggleY() { return 22; }
    private int tabLeft() { return Math.max(8,100-edge); }
    private int tabWidth() { return Math.min(292,300+edge-tabLeft()); }
    private int mailTop() { return viewTop(); }
    private boolean overTool(double x,double y,int slot) {
        int tx=toggleX()+slot*22,ty=toggleY();
        return x>=tx && x<tx+20 && y>=ty && y<ty+20;
    }
    private boolean overAnyTool(double x,double y) {
        for (int i=0;i<4;i++) if (overTool(x,y,i)) return true;
        return false;
    }
    private boolean insideGraph(double x,double y) { return !mailOpen && x>=graphLeft() && x<graphRight() && y>=viewTop() && y<185+extra; }
    private boolean insideSide(double x,double y) { return !mailOpen && sidebarOpen && x>=sideLeft() && x<sideRight() && y>=viewTop()+20 && y<185+extra; }
    private boolean pressing,moved,sidebarOpen;
    private double pressX,pressY;
    private boolean recentOpen,settingsOpen,restoreSearchFocus;
    private int settingFocus=-1;
    private enum MailTab { CONTACTS, MERCHANTS, PLAYERS }
    private MailTab mailTab=MailTab.CONTACTS;
    private final int[] senderOffsets=new int[MailTab.values().length];
    private final PlayerInbox players=new PlayerInbox();
    private boolean mailOpen;
    private final MerchantMail merchants=new MerchantMail();
    private StarMail.Sender mailSender;
    private int mailShown,mailScroll,mailContentH,mailSenderScroll;
    private long mailNextAt,mailLastPopAt;
    private int claimBtnX,claimBtnY,claimBtnW,claimBtnH;
    private int claimSlotX,claimSlotY;
    private boolean claimVisible;
    private int savedSearchScroll;
    private record ScanRow(int page,Point target,int sheetIndex) {}
    private final java.util.List<ScanRow> scans=new java.util.ArrayList<>();
    private java.util.List<String> scanKeys=java.util.List.of();
    private EditBox searchBox;
    private String query="";
    private int sideScroll;
    private String activeGroup="",highlightKey="";
    private long lastFrameNs;
    // 单独持有可复用的搜索结果。资源重载时不必为清空缓存而初始化整棵目录。
    static final class SearchCache {
        private static java.util.List<SearchEntry> index;
        private static Language language;

        static void clear() {
            index=null;
            language=null;
        }
    }

    private static long surveyRevision;
    private Language queryLanguage;
    private long queryRevision;
    private final java.util.List<SearchHit> searchHits=new java.util.ArrayList<>();

    private double fitZoom(Chart c) {
        return Math.min(1.,Math.min((graphW()-24.)/(c.high-c.low+84),(185.+extra-viewTop()-24.)/(c.maxY-c.minY+76)));
    }

    private double minZoom(Chart c) {
        return Math.clamp(Math.min(.16,fitZoom(c)*.75),.05,.16);
    }

    private void fit() {
        var c=chart();
        int left=c.low,right=c.high,top=c.minY,bottom=c.maxY;
        double scale=fitZoom(c);
        // 航天工单向下展开，初次打开先读入口。「全图」仍按整棵树缩放。
        if (maps[page].key.equals("tech1_aerospace")) {
            left=right=top=bottom=0;
            for (var branch:maps[page].children) {
                var entry=c.byKey.get(branch.key);
                left=Math.min(left,entry.x);
                right=Math.max(right,entry.x);
                top=Math.min(top,entry.y);
                bottom=Math.max(bottom,entry.y);
            }
            scale=Math.min(1.,Math.min((graphW()-12.)/(right-left+94),(185.+extra-viewTop()-6.)/(bottom-top+66)));
        }
        c.zoom=c.tzoom=Math.clamp(scale,.06,1.2);
        c.x=c.tx=-(right+left)*c.zoom/2;
        c.y=c.ty=-(bottom+top)*c.zoom/2-4*c.zoom;
        c.anim=false;
    }

    private void fitSmooth() {
        var c=chart();
        c.tzoom=Math.clamp(fitZoom(c),.06,1.2);
        c.tx=-(c.high+c.low)*c.tzoom/2;
        c.ty=-(c.maxY+c.minY)*c.tzoom/2-4*c.tzoom;
        c.anim=true;
        activeGroup="";
        highlightKey="";
    }

    private void focusCluster(Cluster cl) {
        var c=chart();
        double cw=Math.max(96,cl.maxX-cl.minX+24);
        double ch=Math.max(80,cl.maxY-cl.minY+24);
        var pt=c.byKey.get(cl.branch.key);
        boolean wideHub=maps[page].key.equals(CuisineGuide.BOOK)
                || cl.branch.key.equals(NpcDirectory.RACES) || NpcDirectory.isRace(cl.branch.key)
                || cl.branch.key.equals("minerals") || AlloyGuide.category(cl.branch.key) || MachineGuide.GROUPS.contains(cl.branch.key);
        double min=wideHub ? .18 : .78;
        c.tzoom=Math.clamp(Math.min((graphW()-18.)/cw,(185.+extra-viewTop()-18.)/ch),min,1.15);
        c.tx=-(cl.minX+cl.maxX)*c.tzoom/2;
        c.ty=-(cl.minY+cl.maxY)*c.tzoom/2;
        c.anim=true;
        activeGroup=cl.branch.key;
        highlightKey=cl.branch.key;
    }

    private void focusNode(Point pt) {
        var c=chart();
        c.tzoom=1.06;
        c.tx=-pt.x*c.tzoom;
        c.ty=-pt.y*c.tzoom;
        c.anim=true;
        activeGroup=pt.group;
        highlightKey=pt.node.key;
    }

    private void stepCamera() {
        long now=System.nanoTime();
        double dt=lastFrameNs==0 ? 0.016 : Math.clamp((now-lastFrameNs)*1e-9,0.001,0.05);
        lastFrameNs=now;
        var c=chart();
        if (!c.anim) return;
        double f=1-Math.exp(-14*dt);
        c.x+=(c.tx-c.x)*f;
        c.y+=(c.ty-c.y)*f;
        c.zoom+=(c.tzoom-c.zoom)*f;
        if (Math.abs(c.tx-c.x)<.4 && Math.abs(c.ty-c.y)<.4 && Math.abs(c.tzoom-c.zoom)<.002) {
            c.x=c.tx; c.y=c.ty; c.zoom=c.tzoom; c.anim=false;
        }
    }

    private void constrain() {
        var c=chart();
        c.x=Math.clamp(c.x,-c.high*c.zoom-90,-c.low*c.zoom+90);
        c.y=Math.clamp(c.y,-c.maxY*c.zoom-50,-c.minY*c.zoom+50);
    }

    private int page=TERMINAL_PAGE,ecoPage,conditionPage=6,craftPage=TERMINAL_PAGE;
    private final int[] tierPages=java.util.Arrays.stream(TECH_TIERS).mapToInt(TechTier::firstPage).toArray();
    private void setPage(int p) {
        if (p<6) ecoPage=p;
        else if (p<8) conditionPage=p;
        else if (p>=TERMINAL_PAGE && p<CRAFT_END) {
            craftPage=p;
            tierPages[techTierIndex(p)]=p;
        }
        if (page!=p) {
            page=p;
            if (!recentOpen && query.isEmpty()) sideScroll=0;
            activeGroup="";
            highlightKey="";
            ensureThirdTabVisible();
            syncSearchBox();
        }
    }

    private void syncSearchBox() {
        if (searchBox==null) return;
        boolean show=!settingsOpen && selected==null && !mailOpen && sidebarOpen && !recentOpen;
        searchBox.visible=show;
        searchBox.active=show;
        if (!show) {
            searchBox.setFocused(false);
            if (getFocused()==searchBox) setFocused(null);
        }
        int clearW=query.isEmpty() ? 8 : 20;
        searchBox.setPosition(left+sideLeft()+4,panelTop()+viewTop()+5);
        searchBox.setWidth(Math.max(40,sideW()-clearW));
    }

    static void refreshHistory() {
        if (Minecraft.getInstance().screen instanceof PdaScreen screen) {
            screen.scanKeys=java.util.List.of();
            screen.refreshScans();
        }
    }

    // 按服务端扫描与新解锁顺序查找已解锁的图鉴节点
    private void refreshScans() {
        var keys=Survey.recentScans();
        if (scanKeys.equals(keys)) return;
        scanKeys=keys;
        scans.clear();
        for (var key:keys) {
            var link=destinations.get(key);
            if (link!=null && !locked(link.entry))
                scans.add(new ScanRow(link.page,charts[link.page].byKey.get(link.entry.key),link.sheet));
        }
    }

    private void toggleSidebar(boolean open,boolean focusInput) {
        toggleSidebar(open,focusInput,false);
    }

    private void toggleSidebar(boolean open,boolean focusInput,boolean recent) {
        if (recentOpen!=recent) {
            if (recent) {
                savedSearchScroll=sideScroll;
                sideScroll=0;
                refreshScans();
            } else sideScroll=savedSearchScroll;
            recentOpen=recent;
        }
        boolean resized=sidebarOpen!=open;
        sidebarOpen=open;
        syncSearchBox();
        if (open && focusInput && searchBox!=null) { searchBox.setFocused(true); setFocused(searchBox); }
        if (!resized) return;
        if (activeGroup.isEmpty()) fitSmooth();
        else {
            var cl=chart().byGroup.get(activeGroup);
            if (cl!=null) focusCluster(cl);
        }
    }

    // 语言表实例随资源重载替换，匿名人物揭晓或撤回也会作废旧文本
    private void ensureIndex() {
        var language=Language.getInstance();
        if (SearchCache.index!=null && language==SearchCache.language) return;
        var list=new java.util.ArrayList<SearchEntry>();
        for (int p=0;p<maps.length;p++) {
            for (var pt:charts[p].points) {
                var n=pt.node;
                if (pt.depth==0 && p>=8 && p!=COMPAT_PAGE && !n.key.equals("tech_tier4")) continue;
                var titleIdx=AtlasSearch.title(n.key,searchTitle(n));
                var descIdx=AtlasSearch.bilingual(n.key+".desc",text(n.key+".desc").getString());
                list.add(new SearchEntry(p,pt.group,n,0,n.key,titleIdx,null,descIdx));
                for (int s=1;s<n.sheets.size();s++) {
                    var sub=n.sheets.get(s);
                    var subIdx=new AtlasSearch.Index(searchTitle(sub));
                    var subDesc=new AtlasSearch.Index(text(sub.key+".desc").getString());
                    list.add(new SearchEntry(p,pt.group,n,s,sub.key,titleIdx,subIdx,subDesc));
                }
            }
        }
        SearchCache.index=java.util.List.copyOf(list);
        SearchCache.language=language;
    }

    // 单件名称仍可检索，但同一套装备只返回一条记录
    private String searchTitle(Node node) {
        var title=new StringBuilder(text(node.key).getString());
        if (node.key.equals("fishing")) for (String id:AtlasTree.FISHING_ITEMS)
            title.append(' ').append(Wildlife.get(id).getDescription().getString()).append(' ').append(id.replace('_',' '));
        for (var id:Specimen.farmSamples(node.key))
            title.append(' ').append(Wildlife.get(id.getPath()).getDescription().getString());
        for (String id:MachineGuide.models(node.key)) {
            title.append(' ').append(MachineGuide.item(id).getDescription().getString());
            title.append(' ').append(id.replace('_',' '));
        }
        for (String id:java.util.Objects.requireNonNullElse(Survey.recipePages(node.key),java.util.List.<String>of())) {
            String leaf=id.contains("/") ? id.substring(id.lastIndexOf('/')+1) : id;
            var res=leaf.contains(":") ? ResourceLocation.parse(leaf) : ResourceLocation.fromNamespaceAndPath("miststar",leaf);
            var item=net.minecraft.core.registries.BuiltInRegistries.ITEM.get(res);
            if (item!=Items.AIR) title.append(' ').append(item.getDescription().getString());
            if (net.minecraft.client.resources.language.I18n.exists("atlas.miststar."+leaf))
                title.append(' ').append(text(leaf).getString());
            title.append(' ').append(leaf.replace('_',' '));
        }
        return title.toString();
    }

    // 已打开的搜索框保持滚动位置，重载后仍按当前解锁状态重排
    private void refreshSearch() {
        if (query.isEmpty() || queryRevision==surveyRevision && queryLanguage==Language.getInstance()) return;
        int previous=sideScroll;
        updateSearch(query);
        sideScroll=Math.min(previous,sideMaxScroll());
    }

    private void updateSearch(String next) {
        query=next==null ? "" : next.trim();
        sideScroll=0;
        searchHits.clear();
        syncSearchBox();
        if (query.isEmpty()) return;
        ensureIndex();
        queryLanguage=SearchCache.language;
        queryRevision=surveyRevision;
        String qRaw=query.toLowerCase(java.util.Locale.ROOT);
        String qNorm=AtlasSearch.normalize(query);
        if (qNorm.isEmpty()) return;
        var bestByNode=new java.util.LinkedHashMap<String,SearchHit>();
        for (var e:SearchCache.index) {
            if (CityAtlas.CHARACTERS.contains(e.node.key) && locked(e.node)) continue;
            if ("yikong_disc_observation_folio".equals(e.sheetKey) && locked(e.node)) continue;
            int score=0;
            if (e.sheetIndex==0) {
                int t=e.titleIdx.match(qRaw,qNorm);
                if (t>0) score=t;
                else {
                    int d=e.descIdx.match(qRaw,qNorm);
                    if (d>0) score=30+d;
                }
            } else {
                int s=e.sheetIdx.match(qRaw,qNorm);
                if (s>0) score=12+s;
                else {
                    int d=e.descIdx.match(qRaw,qNorm);
                    if (d>0) score=40+d;
                }
            }
            if (score==0) continue;
            String uniq=e.page+":"+e.node.key;
            var prev=bestByNode.get(uniq);
            if (prev==null || score<prev.score) bestByNode.put(uniq,new SearchHit(e,score));
        }
        searchHits.addAll(bestByNode.values());
        searchHits.sort(java.util.Comparator.comparingInt(SearchHit::score)
                .thenComparingInt(h->locked(h.entry.node)?1:0)
                .thenComparingInt(h->h.entry.page));
    }

    private final java.util.Map<Node,int[]> branchCounts=new java.util.IdentityHashMap<>();
    private long countedRevision;

    private int[] countBranch(Node root) {
        if (countedRevision!=surveyRevision) {
            countedRevision=surveyRevision;
            branchCounts.clear();
        }
        var cached=branchCounts.get(root);
        if (cached!=null) return cached;
        int total=0,got=0;
        var seen=new java.util.HashSet<String>();
        var stack=new java.util.ArrayDeque<Node>();
        stack.push(root);
        while (!stack.isEmpty()) {
            var cur=stack.pop();
            if (Survey.KEYS.contains(cur.key) && seen.add(cur.key)) {
                total++;
                if (known.contains(cur.key)) got++;
            }
            for (var ch:cur.children) stack.push(ch);
        }
        var counts=new int[]{got,total};
        branchCounts.put(root,counts);
        return counts;
    }

    private int countLeaves(Node root) {
        if (root.children.length==0) return 0;
        int n=0;
        for (var ch:root.children) n+=1+countLeaves(ch);
        return n;
    }
    private int left;
    private int top;
    private Node selected;
    private final java.util.Set<Node> unreadBranches=new java.util.HashSet<>();
    private final boolean[] unreadTabs=new boolean[TOP_COLORS.length],unreadTiers=new boolean[TECH_TIERS.length];
    private long branchRevision=Long.MIN_VALUE,detailRevision=Long.MIN_VALUE;

    // 分支只汇总提示，打开目录不会连带读掉下属词条或附页
    private boolean collectUnread(Node node) {
        boolean found=false;
        for (var leaf:node.sheets) found|=AtlasUnread.unread(leaf.key);
        for (var child:node.children) found|=collectUnread(child);
        if (found) unreadBranches.add(node);
        return found;
    }

    private void refreshUnread() {
        long revision=AtlasUnread.revision();
        if (branchRevision==revision) return;
        branchRevision=revision;
        unreadBranches.clear();
        java.util.Arrays.fill(unreadTabs,false);
        java.util.Arrays.fill(unreadTiers,false);
        if (!AtlasUnread.any()) return;
        for (int i=0;i<maps.length;i++) if (collectUnread(maps[i])) {
            unreadTabs[topTab(i)]=true;
            if (i>=TERMINAL_PAGE && i<CRAFT_END) unreadTiers[techTierIndex(i)]=true;
        }
    }

    private void readDetail() {
        if (selected==null || settingsOpen || mailOpen || locked(selected) || minecraft.screen!=this) return;
        String key=selected.sheets.get(sheet).key;
        if (AtlasUnread.unread(key)) AtlasUnread.read(key);
        detailRevision=AtlasUnread.revision();
    }

    private static final java.util.Set<String> known=new java.util.HashSet<>();
    private final PdaIcons iconAreas=new PdaIcons();
    private final Specimen preview=new Specimen();
    private final PdaMachinePreview machines=new PdaMachinePreview();
    private int scroll;
    private int sheet;
    private int recipePart,recipeTicks,jarFinish,partOffset;
    private boolean pinned,readingRecipe,layoutReady;
    private record Visit(int page,Node entry,int sheet,int scroll,int linkIndex,int recipePart,boolean pinned,
                         int jarFinish,int partOffset,int recipeTicks,String group,String focus,int sideScroll,int thirdScroll) {}
    private final ItemStack[] recipeSlots=new ItemStack[10];
    private int displayedPart,displayedFinish;
    private Node displayedRecipe;

    private void resetRecipe() {
        recipePart=recipeTicks=jarFinish=partOffset=0;
        if (selected!=null) recipePart=MachineGuide.firstModel(selected.key);
        pinned=readingRecipe=false;
        displayedRecipe=null;
        machines.reset();
    }

    private static java.util.List<String> bookmarkParts(String key) {
        return MachineGuide.machine(key)?MachineGuide.models(key):Survey.recipePages(key);
    }

    private java.util.List<String> recipeParts(String key) {
        if (!StasisJar.ID.equals(key)) return Survey.recipePages(key);
        var material=StasisJar.Metal.values()[jarFinish];
        return material==StasisJar.Metal.NETHERITE
                ? java.util.List.of(material.id,"stasis_transfer")
                : java.util.List.of(material.id,material.spentId,"stasis_transfer");
    }

    @Override public void tick() {
        super.tick();
        // 登录时未读列表可能晚于详情书签到达
        if (selected!=null && detailRevision!=AtlasUnread.revision()) readDetail();
        if (selected==null || settingsOpen || pinned || readingRecipe) return;
        var key=selected.sheets.get(sheet).key;
        var parts=recipeParts(key);
        if (parts!=null && ++recipeTicks>=80) {
            if (key.equals(StasisJar.ID)) {
                jarFinish=(jarFinish+1)%StasisJar.Metal.values().length;
                recipePart=0;
            } else {
                recipePart=(recipePart+1)%parts.size();
                ensurePartVisible(recipePart,parts.size());
            }
            recipeTicks=0;
        }
    }

    private void openEntry(Node node) {
        openEntry(node,0);
    }

    private void openEntry(Node node,int targetSheet) {
        if (locked(node)) return;
        selected=node;
        linkIndex=0;
        sheet=Math.clamp(targetSheet,0,Math.max(0,node.sheets.size()-1));
        resetRecipe();
        scroll=0;
        preview.reset();
        changming.reset();
        portraits.reset();
        xiRelics.reset();
        barkStudy.reset();
        syncSearchBox();
        readDetail();
    }

    private void turn(int index) {
        if (index<0 || index>=selected.sheets.size() || index==sheet) return;
        sheet=index;
        resetRecipe();
        linkIndex=0;
        if (xiPage()) xiRelics.reset();
        if (barkPage()) barkStudy.reset();
        if (sentinelEchoPage()) preview.reset();
        scroll=0;
        readDetail();
    }
    private final java.util.Deque<Visit> history=new java.util.ArrayDeque<>();

    private record Link(int page,Node entry,int sheet) {
        String key() { return entry.sheets.get(sheet).key; }
    }

    // 附页按自身键索引，跳转毛球币时仍由毛球节点管理解锁和翻页
    private final java.util.Map<String,Link> destinations=Catalog.links;
    private static java.util.Map<String,Link> destinations(Chart[] charts) {
        var result=new java.util.HashMap<String,Link>();
        for (int i=0;i<charts.length;i++) for (var point:charts[i].points) {
            var node=point.node;
            for (int j=0;j<node.sheets.size();j++) result.putIfAbsent(node.sheets.get(j).key,new Link(i,node,j));
        }
        return result;
    }

    private int linkIndex;
    private Node linkSource;
    private final java.util.List<Link> links=new java.util.ArrayList<>();

    private Link related() {
        var current=selected.sheets.get(sheet);
        if (linkSource!=current) {
            linkSource=current;
            links.clear();
            var legacy=destinations.get(legacyRelated());
            if (legacy!=null) links.add(legacy);
            for (String id:NpcDirectory.LINKS.getOrDefault(current.key,java.util.Set.of())) {
                var target=destinations.get(id);
                if (target!=null && !links.contains(target)) links.add(target);
            }
            for (String id:AtlasTree.LINKS.getOrDefault(current.key,java.util.Set.of())) {
                var target=destinations.get(id);
                if (target!=null && !links.contains(target)) links.add(target);
            }
        }
        return links.isEmpty()?null:links.get(linkIndex);
    }

    private String legacyRelated() {
        return switch (selected.key) {
            case "thunder_shock" -> "flicker_mist";
            case "flicker_mist" -> "thunder_shock";
            case "canopy_fish" -> "rain_canopy_tree";
            case "rain_canopy_tree" -> "canopy_fish";
            case "cloud_bloom_flower" -> "roost";
            case "roost" -> "white_auk";
            case "white_auk" -> "roost";
            case "leaper" -> "jawreed";
            case "jawreed" -> "leaper";
            case "grove" -> "fish";
            case "fish" -> "grove";
            case "longlight_tree_living" -> "glowdance_insect";
            case "glowdance_insect" -> "longlight_tree_living";
            case "xiankong_halo" -> "starphantom_tree";
            case "starphantom_tree" -> "nightglow_butterfly";
            case "nightglow_butterfly" -> "starphantom_tree";
            case "thawgrove_tree" -> "snow_crystal_rabbit";
            case "snow_crystal_rabbit" -> "thawgrove_tree";
            case "glide_ghost_mouse" -> "cave_scavenger_beetle";
            case "cave_scavenger_beetle" -> "glide_ghost_mouse";
            case "adhesive_gourd" -> "ember_roller";
            case "ember_roller" -> "adhesive_gourd";
            case "sand_sponge" -> "tidal_horseshoe";
            case "tidal_horseshoe" -> "sand_sponge";
            case "common_moonprayer_tree" -> "moonprayer_ancestor";
            case "moonprayer_ancestor" -> "common_moonprayer_tree";
            case "ridgeback_fish" -> "air_sac_jellyfish";
            case "air_sac_jellyfish" -> "white_auk";
            case "clearspace_tree" -> "black_bounce_mimic";
            case "black_bounce_mimic" -> "clearspace_tree";
            case "light_platform" -> "ember_mouse";
            case "ember_mouse" -> "light_platform";
            case "cave_drape_worm" -> "mirage_beast";
            case "mirage_beast" -> "cave_drape_worm";
            case "living_cavern_spire" -> "cave_scavenger_beetle";
            case "glacier_shadow_beast" -> "snowfield_furball";
            case "snowfield_furball" -> "glacier_shadow_beast";
            case "roaming_reef" -> "cleaner_suckerfish";
            case "cleaner_suckerfish" -> "roaming_reef";
            case "porous_tubeworm" -> "fourarm_current_spinner";
            case "fourarm_current_spinner" -> "porous_tubeworm";
            case "heartbind_vine" -> "steppe_carapace_runner";
            case "steppe_carapace_runner" -> "heartbind_vine";
            case "eclipse_bee" -> "eclipse_colony";
            case "eclipse_colony" -> "eclipse_bee";
            case "xiankong_mountain" -> "weather_vortex";
            case "weather_blizzard" -> "glacier_shadow_beast";
            case "weather_vortex" -> "bell_crown_drifter";
            case "weather_canopy_rain" -> "rain_canopy_tree";
            case "weather_radiation" -> "clearspace_tree";
            case "weather_dawn_fog" -> "dawn_mist_tree";
            case "dawn_mist_tree" -> "weather_dawn_fog";
            case "weather_warmth" -> "thawgrove_tree";
            case "weather_cloud_rain" -> "cloud_swallow";
            case "weather_thunderhead" -> "thunder_shock";
            case "weather_meteor" -> "shuanglin";
            case "weather_fire_rain" -> "gangli";
            case "weather_moon_storm" -> "qingshang";
            case "needlewood_tree" -> "needle_tree_parasite";
            case "needle_tree_parasite" -> "needlewood_tree";
            case "ironbark_tree" -> "forgewire_vine";
            case "forgewire_vine" -> "ironbark_tree";
            case "omniscient_feather" -> "hyperkineton";
            case "hyperkineton" -> "omniscient_feather";
            case "void_ring" -> "spacetime_anchor";
            case "spacetime_anchor" -> "past_cocoon_anchor";
            case "past_cocoon_anchor" -> "past_cocoon";
            case "past_cocoon" -> "void_ring";
            case "mist_star_orbit" -> "flowing_crystal";
            case "flowing_crystal" -> "past_cocoon_anchor";
            case "world_tianyuan" -> "tianyuan_nexus";
            case "world_shiji" -> "crowned_refuge_folk";
            case "world_xistar" -> "lingting";
            case "world_tianshuo" -> "ocean_star_folk";
            case "world_watermoon" -> "watermoon_cloud_folk";
            case "world_horizon" -> "silver_crystal_vortex";
            case "world_hong" -> "iridescent_star_folk";
            case "siphon_algae", "dark_lantern" -> "flowing_crystal_fishing_rod";
            case "world_black_mountain" -> "siphon_algae";
            case "world_yuxing" -> "cryogenic_beast";
            case "world_moonclack" -> "star_gatherer";
            case "world_fourth_sector" -> "eversleeper";
            case "world_star_alliances" -> "crystal_whisperer_folk";
            case "world_ultimate_realms" -> "star_elf";
            case "world_galactic_core" -> "origin_spore_drifting_cloud";
            case "myriad_of_beyond" -> "land";
            case "dye_atlas" -> "crystal_dyeing";
            case "crystal_dyeing" -> "tianming_valley";
            case "tianming_valley" -> "crystal_dyeing";
            case "northern_plains" -> "tall_grass";
            case "tall_grass" -> "northern_plains";
            case "dragon_volcano" -> "volcanic_sulfur_grass";
            case "volcanic_sulfur_grass" -> "dragon_volcano";
            case "wailing_gorge" -> "weather_radiation";
            case "bloom_dyeing" -> "cloud_bloom_flower";
            case "dye_blending" -> "dye_atlas";
            case "ink_making" -> "banner_art";
            case "line_leaf_ink_bottle" -> "line_leaf_grass";
            case "resin_grass_book_mould" -> "resin_grass";
            case "press_book" -> "field_journal";
            default -> "";
        };
    }

    private void follow(Link target) {
        follow(target,-1,0);
    }

    private void follow(Link target,int part,int finish) {
        if (locked(target.entry)) return;
        var last=history.peek();
        if (last!=null && last.entry==target.entry && last.sheet==target.sheet
                && (part<0 || last.recipePart==part && last.jarFinish==finish)) { back(); return; }
        if (selected!=null) history.push(new Visit(page,selected,sheet,scroll,linkIndex,recipePart,pinned,
                jarFinish,partOffset,recipeTicks,activeGroup,highlightKey,sideScroll,thirdTabScroll));
        setPage(target.page);
        openEntry(target.entry,target.sheet);
        if (part>=0) {
            jarFinish=finish;
            recipePart=part;
            if (MachineGuide.machine(target.key())) pinned=!PdaMachinePreview.tank(target.key());
            else {
                pinned=true;
                ensurePartVisible(part,recipeParts(target.key()).size());
            }
        }
    }

    private static Component unlockHint(Node node) {
        var gate=ExpeditionGuide.gate(node.key);
        if (gate!=null) return Component.translatable("pda.miststar.craft_machine_age",
                text(gate.equals(MachineGuide.RESEARCH)?"machine_age_vein":"machine_age_super"));
        if (node.key.equals(AccidentGuide.PAGE)) return Component.translatable("pda.miststar.scan_accident");
        if (node.key.equals(Survey.INDIGO_FARMING)) return Component.translatable("pda.miststar.scan_indigo");
        if (node.key.equals(Survey.GIANT_FRUIT)) return Component.translatable("pda.miststar.find_giant_fruit");
        for (var field:Survey.CULTIVARS) if (node.key.equals(field.entry()))
            return Component.translatable("pda.miststar.obtain_cultivar",Wildlife.get(field.seed()).getDescription());
        int age=MachineGuide.AGES.indexOf(node.key);
        if (age>0) return Component.translatable("pda.miststar.craft_machine_age",text(MachineGuide.AGES.get(age-1)));
        if (AlloyGuide.RARE_EARTHS.contains(node.key)) return Component.translatable("pda.miststar.find_rare_earth");
        if (AlloyGuide.KEYS.contains(node.key)) return Component.translatable("pda.miststar.find_alloy");
        if (node.key.equals(MineralGuide.AMBER)) return Component.translatable("pda.miststar.find_amber");
        if (MineralGuide.ENTRIES.containsKey(node.key)) return Component.translatable("pda.miststar.find_mineral");
        if (node.key.equals(Xinglan.ID)) return Component.translatable("pda.miststar.read_xinglan");
        if (node.key.equals(Changming.ID)) return Component.translatable("pda.miststar.read_changming");
        if (NpcDirectory.isRace(node.key)) return Component.translatable("pda.miststar.meet_people");
        if (CityAtlas.CHARACTERS.contains(node.key)) return Component.translatable("pda.miststar.read_name");
        var scene=SiphonSky.sceneFor(node.key);
        if (!scene.isEmpty()) return Component.translatable("atlas.miststar.scan_cocoon_scene",
                Component.translatable("sky.miststar."+scene));
        if (node.key.startsWith("status_")) return text("experience_status");
        if (node.key.startsWith("enchantment_")) return text("obtain_enchantment");
        if (node.key.equals("star_enchanting_table")) return text("obtain_table");
        if (Survey.AEROSPACE.contains(node.key)) return text("obtain_prismatic_fur");
        var previous=Survey.previousFlight(node.key);
        if (!previous.isEmpty()) return Component.translatable("atlas.miststar.craft_previous_wings",text(previous));
        if (LunarJournal.site(node.key)) return Component.translatable("pda.miststar.find_lunar_site");
        if (Underdeep.IDS.contains(node.key)) return Component.translatable("pda.miststar.find_underdeep");
        if (CityAtlas.PLACES.contains(node.key)) return Component.translatable(
                node.key.startsWith("site_") || node.key.startsWith("landmark_")?"pda.miststar.visit_site":"pda.miststar.visit_city");
        if (Survey.PLACES.contains(node.key)) return text(node.key.equals("low_sky")?"visit_low_sky":"visit");
        return text(Survey.SKY.contains(node.key)?"aim_sky":"aim");
    }

    private static boolean locked(Node n) {
        var gate=ExpeditionGuide.gate(n.key);
        if (gate!=null) return !known.contains(gate);
        return Survey.KEYS.contains(n.key) && !known.contains(n.key);
    }

    static void update(boolean replace,java.util.Collection<String> ids) {
        boolean namesChanged=false,changed=replace;
        if (replace) {
            for (String key:CityAtlas.CHARACTERS) if (known.contains(key)!=ids.contains(key)) namesChanged=true;
            known.clear();
        }
        for (String id : ids) if (Survey.KEYS.contains(id)) {
            boolean added=known.add(id);
            if (replace || !added) continue;
            changed=true;
            namesChanged|=CityAtlas.CHARACTERS.contains(id);
            ScannerView.discovered(id);
        }
        if (namesChanged) SearchCache.clear();
        if (changed) surveyRevision++;
        if (Minecraft.getInstance().screen instanceof PdaScreen screen) {
            screen.history.removeIf(v->locked(v.entry));
            screen.refreshSearch();
            if (screen.selected!=null && locked(screen.selected)) {
                screen.history.clear();
                screen.selected=null;
            }
            screen.scanKeys=java.util.List.of();
            screen.refreshScans();
        }
    }

    private PdaScreen() { super(Component.translatable("item.miststar.pda")); }

    // 持久书签随当前存档的玩家数据走，连续开关在本次连接内立即生效
    private static final java.util.Map<Connection,Survey.Bookmark> bookmarks=new java.util.WeakHashMap<>();
    private Connection session;

    private static Connection connection() {
        var listener=Minecraft.getInstance().getConnection();
        return listener==null?null:listener.getConnection();
    }

    static void receiveBookmark(Survey.Bookmark bookmark) {
        var session=connection();
        if (session!=null) bookmarks.putIfAbsent(session,bookmark);
    }

    static void open() {
        var screen=new PdaScreen();
        Minecraft.getInstance().setScreen(screen);
        if (Minecraft.getInstance().screen!=screen) return;
        screen.session=connection();
        var bookmark=bookmarks.get(screen.session);
        if (bookmark!=null && !bookmark.data().getString("page").isEmpty()) screen.restore(bookmark.data());
        else {
            screen.setPage(TERMINAL_PAGE);
            screen.openEntry(screen.maps[TERMINAL_PAGE]);
        }
    }

    static void returnToPlayerMail(java.util.UUID id) {
        open();
        if (Minecraft.getInstance().screen instanceof PdaScreen panel) {
            panel.openMail(true);
            panel.switchMailTab(MailTab.PLAYERS);
            panel.players.select(id);
        }
    }

    @Override public void removed() {
        if (session!=null && session==connection() && session.isConnected()) {
            var bookmark=new Survey.Bookmark(location());
            bookmarks.put(session,bookmark);
            Survey.remember(bookmark);
        }
        super.removed();
    }

    CompoundTag location() {
        var data=new CompoundTag();
        data.putString("page",maps[page].key);
        data.putString("eco",maps[ecoPage].key);
        data.putString("condition",maps[conditionPage].key);
        data.putString("craft",maps[craftPage].key);
        data.putString("group",activeGroup);
        data.putString("focus",highlightKey);
        data.putBoolean("sidebar",sidebarOpen);
        data.putBoolean("recent",recentOpen);
        data.putInt("sideScroll",sideScroll);
        var c=chart();
        data.putDouble("x",c.anim?c.tx:c.x);
        data.putDouble("y",c.anim?c.ty:c.y);
        data.putDouble("zoom",c.anim?c.tzoom:c.zoom);
        if (selected!=null && !locked(selected)) {
            data.putString("entry",selected.key);
            String key=selected.sheets.get(sheet).key;
            data.putString("sheet",key);
            data.putInt("scroll",scroll);
            var parts=bookmarkParts(key);
            if (parts!=null && recipePart<parts.size()) {
                data.putString("part",parts.get(recipePart));
                data.putBoolean("pinned",pinned);
            }
            var target=related();
            if (target!=null) data.putString("link",target.key());
        }
        return data;
    }

    private int pageIndex(String key,int first,int end) {
        if (key.equals("tech1_decor")) key="tech1_building";
        for (int i=first;i<end;i++) if (maps[i].key.equals(key)) return i;
        return first;
    }

    void restore(CompoundTag data) {
        if (data.getString("page").isEmpty()) return;
        selected=null;
        history.clear();
        activeGroup="";
        highlightKey="";
        ecoPage=pageIndex(data.getString("eco"),0,6);
        conditionPage=pageIndex(data.getString("condition"),6,8);
        craftPage=pageIndex(data.getString("craft"),TERMINAL_PAGE,CRAFT_END);
        tierPages[techTierIndex(craftPage)]=craftPage;
        setPage(pageIndex(data.getString("page"),0,maps.length));
        sidebarOpen=data.getBoolean("sidebar");
        recentOpen=sidebarOpen && data.getBoolean("recent");
        if (recentOpen) refreshScans();
        sideScroll=Math.clamp(data.getInt("sideScroll"),0,sideMaxScroll());
        syncSearchBox();
        var c=chart();
        if (c.byGroup.containsKey(data.getString("group"))) activeGroup=data.getString("group");
        if (c.byKey.containsKey(data.getString("focus"))) highlightKey=data.getString("focus");
        var pt=c.byKey.get(data.getString("entry"));
        double x=data.getDouble("x"),y=data.getDouble("y"),zoom=data.getDouble("zoom");
        if (data.getString("page").equals("tech1_decor")) {
            var focus=pt!=null?pt:c.byKey.get(highlightKey);
            if (focus!=null && !locked(focus.node)) focusNode(focus);
            else fit();
        } else if (Double.isFinite(x) && Double.isFinite(y) && zoom>=.05 && zoom<=1.8) {
            c.x=x;
            c.y=y;
            c.zoom=zoom;
            c.anim=false;
            constrain();
            c.tx=c.x;
            c.ty=c.y;
            c.tzoom=c.zoom;
        } else if (c.byGroup.containsKey(activeGroup)) focusCluster(c.byGroup.get(activeGroup));
        else fit();
        if (pt==null || locked(pt.node)) return;
        String key=data.getString("sheet");
        for (int i=0;i<pt.node.sheets.size();i++) if (pt.node.sheets.get(i).key.equals(key)) {
            openEntry(pt.node,i);
            scroll=Math.max(0,data.getInt("scroll"));
            var parts=bookmarkParts(key);
            int part=parts==null?-1:parts.indexOf(data.getString("part"));
            if (part>=0) {
                recipePart=part;
                pinned=data.getBoolean("pinned");
            }
            related();
            for (int j=0;j<links.size();j++)
                if (links.get(j)!=null && links.get(j).key().equals(data.getString("link"))) linkIndex=j;
            return;
        }
    }

    static PdaScreen forAlbum() {
        return Minecraft.getInstance().screen instanceof PdaScreen pda ? pda : new PdaScreen();
    }

    record AlbumEntry(int tab,String branch,String key) {}

    // 图鉴沿用生态页原有的子页和分支，物品注册名仅在这里换算成 PDA 词条
    java.util.Map<String,AlbumEntry> albumEntries() {
        var entries=new java.util.LinkedHashMap<String,AlbumEntry>();
        for (int tab=0;tab<5;tab++) {
            for (var branch:maps[tab].children) collectAlbum(entries,branch,tab,branch.key);
        }
        return entries;
    }

    private static void collectAlbum(java.util.Map<String,AlbumEntry> entries,Node node,int tab,String branch) {
        for (var sheet:node.sheets) {
            String id=sheet.key.equals("fish") ? "flamefish" : sheet.key;
            entries.putIfAbsent(id,new AlbumEntry(tab,branch,sheet.key));
        }
        for (var child:node.children) collectAlbum(entries,child,tab,
                node.key.equals(NpcDirectory.RACES)?child.key:branch);
    }

    @Override
    protected void init() {
        // 装配图和 JEI 都会重新打开同一个屏幕，窗口大小不变时保留图谱视角。
        boolean keepCharts=layoutReady && left==(width-308)/2 && top==(height-230)/2;
        layoutReady=true;
        iconAreas.begin();
        left = (width - 308) / 2;
        top = (height - 230) / 2;
        edge=Math.max(0,left-8);
        extra=2*Math.max(0,top-6);
        if (!keepCharts) {
            int current=page;
            for (page=0;page<maps.length;page++) fit();
            page=current;
        }
        searchBox=new EditBox(font,left+sideLeft()+4,panelTop()+viewTop()+5,Math.max(40,sideW()-8),12,text("search_hint"));
        searchBox.setBordered(false);
        searchBox.setTextColor(WHITE);
        searchBox.setTextColorUneditable(DIM);
        searchBox.setMaxLength(32);
        searchBox.setHint(text("search_hint"));
        searchBox.setValue(query);
        searchBox.setResponder(this::updateSearch);
        addWidget(searchBox);
        players.init(()->mailSenderScroll=0);
        syncSearchBox();
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private static net.minecraft.network.chat.MutableComponent text(String key) {
        if (CityAtlas.CHARACTERS.contains(key) && !known.contains(key))
            return Component.translatable("pda.miststar.unnamed");
        return Component.translatable("atlas.miststar." + key);
    }

    private int topTabAt(double x, double y) {
        if (y < 22 || y >= 38) return -1;
        int tabL=tabLeft(),tabW=tabWidth(),count=topTabCount();
        for (int i=0;i<count;i++) if (x>=tabL+i*tabW/count && x<tabL-1+(i+1)*tabW/count) return i;
        return -1;
    }

    private int subTabAt(double x, double y) {
        if (!hasSubTabs() || y < 40 || y >= 53) return -1;
        int count=subCount(),tabL=tabLeft(),tabW=tabWidth();
        for (int i=0;i<count;i++) if (x>=tabL+i*tabW/count && x<tabL-1+(i+1)*tabW/count) return i;
        return -1;
    }

    private int thirdBarLeft() { return 8-edge; }
    private int thirdBarRight() { return 300+edge; }

    private Component thirdTabName(int tab) {
        return text(tab==SECOND_TECH_PAGE?"hypermacro_particles":maps[tab].key);
    }

    private int[] thirdTabWidths(TechTier tier) {
        int[] widths=new int[tier.pageCount];
        for (int i=0;i<tier.pageCount;i++)
            widths[i]=Math.max(26,font.width(thirdTabName(tier.firstPage+i))+8);
        return widths;
    }

    private int thirdTabsTotal(int[] widths) {
        int sum=0;
        for (int i=0;i<widths.length;i++) sum+=(i==0?0:2)+widths[i];
        return sum;
    }

    private void ensureThirdTabVisible() {
        if (font==null || !isCraft()) return;
        var tier=techTierOf(page);
        if (tier.pageCount<=1) { thirdTabScroll=0; return; }
        var widths=thirdTabWidths(tier);
        int total=thirdTabsTotal(widths);
        int barW=thirdBarRight()-thirdBarLeft();
        if (total<=barW-4) { thirdTabScroll=0; return; }
        int viewW=Math.max(24,barW-26);
        int maxS=Math.max(0,total-viewW);
        int idx=page-tier.firstPage,pos=0;
        for (int i=0;i<idx;i++) pos+=widths[i]+2;
        if (pos<thirdTabScroll) thirdTabScroll=pos;
        else if (pos+widths[idx]>thirdTabScroll+viewW) thirdTabScroll=pos+widths[idx]-viewW;
        thirdTabScroll=Math.clamp(thirdTabScroll,0,maxS);
    }

    private int thirdTabAt(double x,double y) {
        if (!hasThirdTabs() || y<55 || y>=67) return -1;
        int x1=thirdBarLeft(),x2=thirdBarRight();
        if (x<x1 || x>=x2) return -1;
        var tier=techTierOf(page);
        var widths=thirdTabWidths(tier);
        int total=thirdTabsTotal(widths);
        int barW=x2-x1;
        boolean scroll=total>barW-4;
        if (scroll) {
            if (x<x1+12) return -2;
            if (x>=x2-12) return -3;
        }
        int start=scroll ? x1+13-thirdTabScroll : x1+(barW-total)/2;
        int cur=start;
        for (int i=0;i<widths.length;i++) {
            if (x>=cur && x<cur+widths[i]) return i;
            cur+=widths[i]+2;
        }
        return -1;
    }

    private void drawThirdTabs(GuiGraphics g,int mx,int my) {
        if (!hasThirdTabs()) return;
        int x1=thirdBarLeft(),x2=thirdBarRight(),y1=55,y2=67;
        var tier=techTierOf(page);
        var widths=thirdTabWidths(tier);
        int total=thirdTabsTotal(widths);
        int barW=x2-x1;
        boolean scrollable=total>barW-4;
        int viewLeft=scrollable ? x1+13 : x1+2;
        int viewRight=scrollable ? x2-13 : x2-2;
        int maxS=scrollable ? Math.max(0,total-(viewRight-viewLeft)) : 0;
        thirdTabScroll=Math.clamp(thirdTabScroll,0,maxS);
        int hover=thirdTabAt(mx,my);
        g.fill(x1,y1,x2,y2,0xFF0A1B26);
        g.hLine(x1,x2-1,y2,0xFF1D3A4B);
        if (scrollable) {
            boolean canL=thirdTabScroll>0,canR=thirdTabScroll<maxS;
            g.fill(x1,y1,x1+12,y2,hover==-2 && canL ? 0xFF1D3E50 : 0xFF0E2230);
            g.drawCenteredString(font,"<",x1+6,y1+2,canL ? (hover==-2 ? WHITE : tier.color) : 0xFF475C68);
            g.fill(x2-12,y1,x2,y2,hover==-3 && canR ? 0xFF1D3E50 : 0xFF0E2230);
            g.drawCenteredString(font,">",x2-6,y1+2,canR ? (hover==-3 ? WHITE : tier.color) : 0xFF475C68);
        }
        int cur=scrollable ? viewLeft-thirdTabScroll : x1+(barW-total)/2;
        boolean unreadLeft=false,unreadRight=false;
        g.enableScissor(left+viewLeft,panelTop()+y1,left+viewRight,panelTop()+y2);
        for (int i=0;i<widths.length;i++) {
            int w=widths[i];
            int target=tier.firstPage+i;
            boolean active=target==page,hot=hover==i;
            int bg=active ? 0xFF214355 : hot ? 0xFF173545 : 0xFF0F2432;
            g.fill(cur,y1+1,cur+w,y2-1,bg);
            if (active) {
                g.hLine(cur,cur+w-1,y2-1,tier.color);
                g.hLine(cur,cur+w-1,y1+1,0x55000000|(tier.color&0xFFFFFF));
            }
            var label=thirdTabName(target);
            int color=active ? tier.color : hot ? WHITE : DIM;
            if (unreadBranches.contains(maps[target])) {
                float scale=Math.min(1f,(w-11f)/Math.max(1,font.width(label)));
                g.pose().pushPose();
                g.pose().translate(cur+w/2-3,y1+6-4*scale,0);
                g.pose().scale(scale,scale,1);
                g.drawCenteredString(font,label,0,0,color);
                g.pose().popPose();
                drawUnreadDot(g,cur+w-7,y1+2);
                unreadLeft|=cur+w-7<viewLeft;
                unreadRight|=cur+w-1>viewRight;
            } else g.drawCenteredString(font,label,cur+w/2,y1+2,color);
            cur+=w+2;
        }
        g.disableScissor();
        if (scrollable && unreadLeft) atlasDot(g,x1,y1,true);
        if (scrollable && unreadRight) atlasDot(g,x2-4,y1,true);
    }

    private Point pointAt(double x,double y) {
        if (!insideGraph(x,y) || overAnyTool(x,y)) return null;
        var c=chart();
        double px=(x-graphMidX()-c.x)/c.zoom,py=(y-midY()-c.y)/c.zoom;
        Point best=null;
        double bestD=Double.MAX_VALUE;
        for (var point:c.points) {
            double dx=Math.abs(px-point.x),dy=Math.abs(py-point.y);
            if (dy<=19 && dx+dy*.577<=23) {
                double d=dx*dx+dy*dy;
                if (d<bestD) { bestD=d; best=point; }
            }
        }
        return best;
    }

    private Node nodeAt(double x,double y) {
        var pt=pointAt(x,y);
        return pt==null ? null : pt.node;
    }

    private boolean back() {
        if (!history.isEmpty()) {
            var previous=history.pop();
            setPage(previous.page);
            selected=previous.entry;
            sheet=previous.sheet;
            resetRecipe();
            recipePart=previous.recipePart;
            pinned=previous.pinned;
            jarFinish=previous.jarFinish;
            partOffset=previous.partOffset;
            recipeTicks=previous.recipeTicks;
            activeGroup=previous.group;
            highlightKey=previous.focus;
            sideScroll=previous.sideScroll;
            thirdTabScroll=previous.thirdScroll;
            linkIndex=previous.linkIndex;
            scroll=previous.scroll;
            preview.reset();
            xiRelics.reset();
            barkStudy.reset();
            syncSearchBox();
            readDetail();
        } else if (selected != null) {
            selected = null;
            syncSearchBox();
        } else if (mailOpen) {
            mailOpen = false;
            syncSearchBox();
        } else if (recentOpen) toggleSidebar(false,false);
        else return false;
        return true;
    }

    private int sideMaxScroll() {
        int viewH=Math.max(1,185+extra-(viewTop()+20));
        int contentH;
        if (recentOpen) contentH=scans.size()*20;
        else if (!query.isEmpty()) contentH=14+searchHits.size()*23;
        else contentH=18+sideGroups().length*19;
        return Math.max(0,contentH-viewH);
    }

    private void openMail(boolean open) {
        if (mailOpen==open) return;
        mailOpen=open;
        if (open) {
            selected=null;
            sidebarOpen=false;
            recentOpen=false;
            mailSender=null;
            merchants.reset();
            var senders=StarMail.senders();
            players.reset();
            java.util.Arrays.fill(senderOffsets,0);
            mailTab=MailTab.CONTACTS;
            if (senders.stream().noneMatch(StarMail::hasUnread)) {
                if (RemoteTrade.hasUnread()) mailTab=MailTab.MERCHANTS;
                else if (PlayerMail.hasUnread()) mailTab=MailTab.PLAYERS;
                else if (senders.isEmpty() && !RemoteTrade.contacts().isEmpty()) mailTab=MailTab.MERCHANTS;
            }
            if (mailTab==MailTab.PLAYERS) PlayerMail.refresh();
            mailScroll=mailSenderScroll=0;
            mailShown=0;
            mailNextAt=0;
            claimVisible=false;
        }
        syncSearchBox();
    }

    private record MailList(int left,int right,int top,int bottom,int rows,int start) {
        int tabX(int i) { return left+2+(right-left-4)*i/3; }
        MailTab tab(double x) {
            return x<tabX(1)?MailTab.CONTACTS:x<tabX(2)?MailTab.MERCHANTS:MailTab.PLAYERS;
        }
        int height() { return Math.max(1,bottom-start()); }
        int maxScroll() { return Math.max(0,rows*MAIL_CARD_H-height()); }
        int cardRight() { return right-(maxScroll()>0?6:2); }
        boolean overTabs(double x,double y) { return x>=left+2 && x<right-2 && y>=top+20 && y<top+37; }
        boolean overRows(double x,double y) { return x>=left && x<right && y>=start() && y<bottom; }
    }

    private MailList mailList(int senders) {
        int x=8-edge,width=Math.clamp((292+2*edge)/3,98,128);
        int rows=switch (mailTab) {
            case CONTACTS -> senders;
            case MERCHANTS -> RemoteTrade.contacts().size();
            case PLAYERS -> players.contacts().size();
        };
        return new MailList(x,x+width,mailTop(),185+extra-2,rows,mailTop()+(mailTab==MailTab.PLAYERS?56:38));
    }

    private void switchMailTab(MailTab tab) {
        if (mailTab==tab) return;
        // 各页保留自己的选中项和滚动位置，回到通讯录后再计时展开下一封信
        senderOffsets[mailTab.ordinal()]=mailSenderScroll;
        mailTab=tab;
        mailSenderScroll=senderOffsets[tab.ordinal()];
        if (tab==MailTab.PLAYERS) PlayerMail.refresh();
        claimVisible=false;
        mailNextAt=0;
        playMailTick();
    }

    private void selectMailSender(StarMail.Sender sender) {
        var all=StarMail.visibleMessages(sender);
        if (all.isEmpty()) return;
        mailSender=sender;
        claimVisible=false;
        mailLastPopAt=0;
        int already=StarMail.initiallyReadCount(sender);
        long now=System.currentTimeMillis();
        if (already>=all.size()) {
            mailShown=all.size();
            mailNextAt=0;
        } else {
            mailShown=Math.min(all.size(),already+1);
            mailLastPopAt=now;
            mailNextAt=mailShown<all.size() ? now+mailDelay() : 0L;
            playMailTick();
        }
        StarMail.reportProgress(sender,mailShown);
        mailScroll=sender==StarMail.Sender.FENGYU && mailShown==1 ? 0 : Integer.MAX_VALUE;
    }

    // 为全视者的两段长叙述留出阅读时间，仍可点击继续
    private long mailDelay() {
        if (mailSender!=StarMail.Sender.FENGYU) return 1600L;
        return switch (mailShown) {
            case 1 -> 4000L;
            case 2 -> 6000L;
            default -> 3000L;
        };
    }

    private void advanceMailMessage() {
        if (mailSender==null) return;
        var all=StarMail.visibleMessages(mailSender);
        if (mailShown>=all.size()) return;
        long now=System.currentTimeMillis();
        mailShown++;
        mailLastPopAt=now;
        mailNextAt=mailShown<all.size() ? now+mailDelay() : 0L;
        playMailTick();
        StarMail.reportProgress(mailSender,mailShown);
        mailScroll=Integer.MAX_VALUE;
    }

    private void stepMail() {
        if (!mailOpen || mailTab!=MailTab.CONTACTS || mailSender==null) return;
        var all=StarMail.visibleMessages(mailSender);
        if (mailShown>=all.size()) {
            mailNextAt=0;
            return;
        }
        long now=System.currentTimeMillis();
        if (mailNextAt==0) mailNextAt=now+mailDelay();
        if (now>=mailNextAt) advanceMailMessage();
    }

    private void playMailTick() {
        if (minecraft!=null && minecraft.getSoundManager()!=null) {
            minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                    net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(),1.35F,0.28F));
        }
    }

    @Override public boolean mouseClicked(double x,double y,int button) {
        double rx=x-left,ry=y-panelTop();
        if (button==0 && overGear(rx,ry)) {
            toggleSettings();
            return true;
        }
        if (settingsOpen) {
            int slot=settingAt(rx,ry);
            if (button==1) toggleSettings();
            else if (button==0 && slot>=0) {
                settingFocus=-1;
                chooseSetting(slot);
            }
            return true;
        }
        if (button==0 && overReadAll(rx,ry)) {
            if (AtlasUnread.any()) {
                AtlasUnread.readAll();
                playMailTick();
            }
            return true;
        }
        if (button==0 && selected!=null) {
            if (overTool(rx,ry,BTN_MAIL)) {
                selected=null;
                openMail(true);
                return true;
            }
            if (overTool(rx,ry,BTN_CODEX)) {
                FigurineAlbumMenu.open();
                return true;
            }
            if (overTool(rx,ry,BTN_SEARCH)) {
                selected=null;
                toggleSidebar(true,true,false);
                return true;
            }
            if (overTool(rx,ry,BTN_RECENT)) {
                selected=null;
                toggleSidebar(true,false,true);
                return true;
            }
            if (directoryPage()) {
                var destination=districtTarget(rx,ry);
                if (destination!=null && destination.entry!=selected) {
                    follow(destination);
                    return true;
                }
            }
            var entryKey=selected.sheets.get(sheet).key;
            if (ExpeditionGuide.structure(entryKey) && !locked(selected) && rx>=172 && rx<298 && ry>=151 && ry<168) {
                ExpeditionPlanScreen.open(this,entryKey);
                return true;
            }
            if (PdaMachinePreview.structure(entryKey,rx,ry)) {
                if (MachineGuide.serverPlan(entryKey)) {
                    ServerPlanScreen.open(this,recipePart);
                    return true;
                }
                var storage=PdaMachinePreview.storagePlan(entryKey);
                if (storage!=null) {
                    StoragePlanScreen.open(this,storage,recipePart);
                    return true;
                }
                String model=MachineGuide.models(entryKey).get(recipePart);
                int tier=entryKey.startsWith("factory_")?recipePart:MachineGuide.TIERS.indexOf(model.substring(0,model.indexOf('_')));
                FactoryPlansScreen.open(this,PdaMachinePreview.plan(entryKey),Math.max(0,tier),model.startsWith("ice_"));
                return true;
            }
            if (MachineGuide.machine(entryKey)) {
                int part=PdaMachinePreview.partAt(entryKey,rx,ry);
                if (part>=0) {
                    if (part==recipePart) pinned=!pinned;
                    recipePart=part;
                    displayedRecipe=null;
                    return true;
                }
            }
            int cell=recipeSlotAt(rx,ry);
            if (cell>=0) {
                var target=recipeTarget(recipeSlots[cell]);
                if (target!=null) follow(target.link,target.part,target.finish);
                return true;
            }
            if (StasisJar.ID.equals(entryKey)) {
                int finish=jarFinishAt(rx,ry);
                if (finish>=0) {
                    pinned=finish!=jarFinish || !pinned;
                    jarFinish=finish;
                    recipePart=Math.min(recipePart,recipeParts(entryKey).size()-1);
                    recipeTicks=0;
                    return true;
                }
                int mode=jarModeAt(rx,ry,StasisJar.Metal.values()[jarFinish]!=StasisJar.Metal.NETHERITE);
                if (mode>=0) {
                    recipePart=mode;
                    pinned=true;
                    recipeTicks=0;
                    return true;
                }
            } else {
                var parts=recipeParts(entryKey);
                int hit=parts==null?-1:partHitAt(rx,ry,parts.size());
                if (hit==-2) { partOffset=Math.max(0,partOffset-1); return true; }
                if (hit==-3) { partOffset=Math.min(Math.max(0,parts.size()-5),partOffset+1); return true; }
                if (hit>=0) {
                    pinned=hit!=recipePart || !pinned;
                    recipePart=hit;
                    recipeTicks=0;
                    return true;
                }
            }
        }
        pressing=false;
        if (selected==null && button==0) {
            if (overTool(rx,ry,BTN_MAIL)) {
                openMail(!mailOpen);
                return true;
            }
            if (overTool(rx,ry,BTN_CODEX)) {
                FigurineAlbumMenu.open();
                playMailTick();
                return true;
            }
            if (overTool(rx,ry,BTN_RECENT)) {
                if (mailOpen) openMail(false);
                toggleSidebar(!recentOpen,false,!recentOpen);
                return true;
            }
            if (overTool(rx,ry,BTN_SEARCH)) {
                if (mailOpen) openMail(false);
                toggleSidebar(!sidebarOpen || recentOpen,false);
                return true;
            }
        }
        if (selected==null && mailOpen) {
            var senders=StarMail.senders();
            var list=mailList(senders.size());
            int mx2=300+edge,my1=list.top,my2=185+extra,rx1=list.right+4;
            if (button==0 && list.overTabs(rx,ry)) {
                switchMailTab(list.tab(rx));
                return true;
            }
            if (mailTab==MailTab.PLAYERS && players.click(rx,ry,button,list.left,list.right,my1)) {
                if (!players.searching()) playMailTick();
                return true;
            }
            mailSenderScroll=Math.clamp(mailSenderScroll,0,list.maxScroll());
            if (button==0 && list.overRows(rx,ry) && rx>=list.left+2 && rx<list.cardRight()) {
                int row=(int)((ry-list.start()+mailSenderScroll)/MAIL_CARD_H);
                if (row>=list.rows) return true;
                if (mailTab==MailTab.PLAYERS) {
                    players.select(players.contacts().get(row).profile().getId());
                    playMailTick();
                } else if (mailTab==MailTab.MERCHANTS) {
                    merchants.select(RemoteTrade.contacts().get(row));
                    playMailTick();
                } else selectMailSender(senders.get(row));
                return true;
            }
            if (button==0 && mailTab==MailTab.MERCHANTS && merchants.click(rx,ry,mx2,my1)) {
                playMailTick();
                return true;
            }
            if (button==0 && mailTab==MailTab.CONTACTS && claimVisible && rx>=claimBtnX && rx<claimBtnX+claimBtnW && ry>=claimBtnY && ry<claimBtnY+claimBtnH) {
                StarMail.claimRing();
                playMailTick();
                return true;
            }
            if (button==0 && mailTab==MailTab.CONTACTS && mailSender!=null && rx>=rx1 && rx<mx2 && ry>=my1+22 && ry<my2) {
                advanceMailMessage();
                return true;
            }
            if (button==1 || button==0 && rx>=10-edge && rx<106-edge && ry>=188+extra && ry<212+extra) {
                openMail(false);
                return true;
            }
        }
        if (selected==null && !mailOpen && sidebarOpen && !recentOpen && searchBox!=null) {
            int vt=viewTop();
            // 点击搜索框右侧清除按钮
            if (!query.isEmpty() && button==0 && rx>=sideRight()-15 && rx<sideRight() && ry>=vt && ry<vt+18) {
                searchBox.setValue("");
                searchBox.setFocused(true);
                return true;
            }
            if (rx>=sideLeft() && rx<sideRight() && ry>=vt && ry<vt+18) {
                searchBox.setFocused(true);
                setFocused(searchBox);
                return searchBox.mouseClicked(x,y,button);
            } else {
                searchBox.setFocused(false);
                if (getFocused()==searchBox) setFocused(null);
            }
        }
        if (selected==null && insideSide(rx,ry) && button==0) {
            int listTop=viewTop()+20;
            int localY=(int)ry-listTop+sideScroll;
            if (recentOpen) {
                int idx=localY/20;
                if (idx<scans.size()) {
                    var row=scans.get(idx);
                    setPage(row.page);
                    focusNode(row.target);
                    if (!locked(row.target.node)) openEntry(row.target.node,row.sheetIndex);
                }
            } else if (!query.isEmpty()) {
                int idx=(localY-14)/23;
                if (localY>=14 && idx>=0 && idx<searchHits.size()) {
                    var hit=searchHits.get(idx).entry;
                    boolean same=page==hit.page && hit.node.key.equals(highlightKey);
                    setPage(hit.page);
                    var pt=charts[hit.page].byKey.get(hit.node.key);
                    if (same && !locked(hit.node)) openEntry(hit.node,hit.sheetIndex);
                    else if (pt!=null) focusNode(pt);
                    return true;
                }
            } else {
                if (localY>=0 && localY<18) { fitSmooth(); return true; }
                int idx=(localY-18)/19;
                var branches=sideGroups();
                if (idx>=0 && idx<branches.length) {
                    var branch=branches[idx];
                    if (branch.key.equals(activeGroup) && !locked(branch)) openEntry(branch);
                    else {
                        var cl=chart().byGroup.get(branch.key);
                        if (cl!=null) focusCluster(cl);
                    }
                    return true;
                }
            }
            return true;
        }
        x=rx;
        y=ry;
        if (selected==null && insideGraph(x,y)) {
            if (button==2) { fitSmooth(); return true; }
            if (button==0) {
                chart().anim=false;
                pressing=true;
                moved=false;
                pressX=x;
                pressY=y;
                return true;
            }
        }
        if (button==1) return back();
        if (selected!=null && hasPages() && y>=164+extra && y<186+extra) {
            int index=pageAt(x);
            if (index>=0) turn(index);
            return true;
        }
        if (y>=185+extra) {
            y-=extra;
            if (selected==null && button==0 && y>=189 && y<209 && x>=239+edge && x<299+edge) { fitSmooth(); return true; }
        } else if (y>=185) return false;
        if (button==0 && x>=9 && x<106 && y>=188 && y<212) return back();
        if (button!=0) return false;
        if (y>=212 && y<228) {
            if (x>=9 && x<152) {
                onClose();
                ScannerView.enter();
            } else if (x>=155 && x<298) {
                minecraft.player.connection.sendCommand("miststar_travel");
                onClose();
            } else return false;
            return true;
        }
        int topTarget = topTabAt(x,y);
        if (topTarget>=0) {
            history.clear();
            mailOpen=false;
            int dest=topTarget==0 ? ecoPage : topTarget==1 ? conditionPage : topTarget==4 ? craftPage : topTarget==5 ? COMPAT_PAGE : topTarget+6;
            setPage(dest);
            selected=null;
            syncSearchBox();
            return true;
        }
        int subTarget = subTabAt(x,y);
        if (subTarget>=0) {
            history.clear();
            mailOpen=false;
            int dest=isCraft() ? tierPages[subTarget] : subBase()+subTarget;
            setPage(dest);
            selected=null;
            syncSearchBox();
            return true;
        }
        int thirdTarget = thirdTabAt(x,y);
        if (thirdTarget==-2 || thirdTarget==-3) {
            var tier=techTierOf(page);
            int maxS=Math.max(0,thirdTabsTotal(thirdTabWidths(tier))-(thirdBarRight()-thirdBarLeft()-26));
            thirdTabScroll=Math.clamp(thirdTabScroll+(thirdTarget==-2?-64:64),0,maxS);
            return true;
        }
        if (thirdTarget>=0) {
            history.clear();
            mailOpen=false;
            setPage(techTierOf(page).firstPage+thirdTarget);
            selected=null;
            syncSearchBox();
            return true;
        }
        if (selected!=null && x>=108 && x<298 && y>=190 && y<209) {
            var link=related();
            if (links.size()>1 && (x<126 || x>=280))
                linkIndex=Math.floorMod(linkIndex+(x<126?-1:1),links.size());
            else if (link!=null) follow(link);
            return true;
        }
        return true;
    }

    @Override public boolean mouseReleased(double x,double y,int button) {
        if (button!=0 || !pressing) return super.mouseReleased(x,y,button);
        pressing=false;
        if (!moved && selected==null) {
            var node=nodeAt(x-left,y-panelTop());
            if (node!=null && !locked(node)) {
                openEntry(node);
            }
        }
        return true;
    }

    private final XiRelics xiRelics=new XiRelics();
    private boolean xiPage() {
        return selected!=null && Lingting.ID.equals(selected.key) && !locked(selected)
                && XiRelics.PAGE.equals(selected.sheets.get(sheet).key);
    }

    private final BarkStudy barkStudy=new BarkStudy();
    private boolean barkPage() {
        return selected!=null && SilverCrystalVortex.ID.equals(selected.key)
                && BarkStudy.PAGE.equals(selected.sheets.get(sheet).key);
    }

    private boolean sentinelEchoPage() {
        return selected!=null && DormantSentinel.ID.equals(selected.key)
                && SentinelEcho.PAGE.equals(selected.sheets.get(sheet).key);
    }

    private boolean hasPreview() {
        if (machinePreview()) return true;
        if (selected!=null && (MineralGuide.ENTRIES.containsKey(selected.key) || AlloyGuide.KEYS.contains(selected.key)
                || !Specimen.farmSamples(selected.key).isEmpty()))
            return sheet==0 && !locked(selected);
        if (xiPage() || barkPage() || sentinelEchoPage() || characterPage()) return true;
        if (directoryPage() || selected!=null && LunarJournal.site(selected.key)) return false;
        if (selected!=null && (Bank.ENTRY.equals(selected.key) || Bank.OUTPOST.equals(selected.key))) return false;
        if (selected!=null && AccidentGuide.PAGE.equals(selected.key)) return sheet==0 && !locked(selected);
        if (selected!=null && sheet==0 && Specimen.hasNpcPreview(selected.key)) return true;
        return selected!=null && sheet==0 && !Survey.COCOON.contains(selected.key) && !StellarSpot.ID.equals(selected.key) && !Flyby.ID.equals(selected.key)
                && (Survey.SCANNABLE.contains(selected.key) || selected.key.equals("planet"));
    }

    private boolean machinePreview() {
        return selected!=null && sheet==0 && !locked(selected) && PdaMachinePreview.visible(selected.key,pinned);
    }

    private boolean overPreview(double x,double y) {
        int py=panelTop();
        if (machinePreview()) return PdaMachinePreview.viewport(selected.key,x-left,y-py);
        return hasPreview() && x-left>=178 && x-left<297 && y-py>=59 && y-py<(sentinelEchoPage()?164:167);
    }

    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        if (settingsOpen) return true;
        if (pressing && button==0 && selected==null) {
            if (Math.hypot(x-left-pressX,y-panelTop()-pressY)>2) moved=true;
            if (moved) {
                chart().anim=false;
                chart().x+=dx;
                chart().y+=dy;
                constrain();
            }
            return true;
        }
        if (button==0 && overPreview(x,y)) {
            if (machinePreview()) machines.drag(dx,dy);
            else if (xiPage()) xiRelics.rotate(dx,dy);
            else if (changmingPage()) changming.drag(dx,dy);
            else if (characterPage()) portraits.drag(dx,dy);
            else if (barkPage()) barkStudy.rotate(dx,dy); else preview.drag(dx,dy);
            return true;
        }
        return super.mouseDragged(x,y,button,dx,dy);
    }

    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        if (settingsOpen) return true;
        if (selected==null) {
            double rx=x-left,ry=y-panelTop();
            if (hasThirdTabs() && ry>=54 && ry<68 && rx>=thirdBarLeft() && rx<thirdBarRight()) {
                var tier=techTierOf(page);
                int maxS=Math.max(0,thirdTabsTotal(thirdTabWidths(tier))-(thirdBarRight()-thirdBarLeft()-26));
                thirdTabScroll=Math.clamp(thirdTabScroll-(int)Math.signum(dy)*36,0,maxS);
                return true;
            }
            if (overAnyTool(rx,ry)) return true;
            if (mailOpen) {
                var list=mailList(StarMail.senders().size());
                if (list.overRows(rx,ry)) {
                    mailSenderScroll=Math.clamp(mailSenderScroll-(int)Math.signum(dy)*18,0,list.maxScroll());
                    return true;
                }
                if (rx<list.right+4 || rx>=300+edge || ry<list.top+22 || ry>=185+extra) return true;
                if (mailTab==MailTab.PLAYERS) {
                    players.scroll(dy);
                    return true;
                }
                if (mailTab==MailTab.MERCHANTS) {
                    if (merchants.active()!=null) merchants.scroll(dy);
                    return true;
                }
                int viewH=Math.max(1,185+extra-(list.top+24));
                int max=Math.max(0,mailContentH-viewH);
                mailScroll=Math.clamp(mailScroll-(int)Math.signum(dy)*20,0,max);
                return true;
            }
            if (insideSide(rx,ry)) {
                sideScroll=Math.clamp(sideScroll-(int)Math.signum(dy)*(recentOpen?20:22),0,sideMaxScroll());
                return true;
            }
            if (!insideGraph(rx,ry)) return false;
            var c=chart();
            c.anim=false;
            double old=c.zoom;
            c.zoom=Math.clamp(old*Math.pow(1.2,dy),minZoom(c),1.8);
            // 以光标为缩放中心
            c.x+=(rx-graphMidX()-c.x)*(1-c.zoom/old);
            c.y+=(ry-midY()-c.y)*(1-c.zoom/old);
            constrain();
            return true;
        }
        if (overPreview(x,y)) {
            if (machinePreview()) machines.zoom(dy);
            else if (xiPage()) xiRelics.zoom(dy);
            else if (changmingPage()) changming.zoom(dy);
            else if (characterPage()) portraits.zoom(dy);
            else if (barkPage()) barkStudy.zoom(dy); else preview.zoom(dy);
        }
        else if (y-panelTop()>=56 && y-panelTop()<82 && x-left>=166 && x-left<296) {
            var entryKey=selected.sheets.get(sheet).key;
            var parts=recipeParts(entryKey);
            int total=parts==null ? 0 : parts.size();
            if (total>5) partOffset=Math.clamp(partOffset-(int)Math.signum(dy),0,total-5);
        }
        else if (hasPages() && y-panelTop()>=164+extra && y-panelTop()<186+extra) turn(sheet-(int)Math.signum(dy));
        else scroll-=(int)Math.signum(dy);
        return true;
    }

    @Override public boolean charTyped(char codePoint,int modifiers) {
        if (settingsOpen) return true;
        if (mailOpen && mailTab==MailTab.PLAYERS && players.searching()) return players.type(codePoint,modifiers);
        if (selected==null && sidebarOpen && searchBox!=null && searchBox.isFocused())
            return searchBox.charTyped(codePoint,modifiers);
        return super.charTyped(codePoint,modifiers);
    }

    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        if (settingsOpen) {
            switch (key) {
                case GLFW.GLFW_KEY_ESCAPE,GLFW.GLFW_KEY_BACKSPACE -> toggleSettings();
                case GLFW.GLFW_KEY_UP,GLFW.GLFW_KEY_DOWN,GLFW.GLFW_KEY_TAB -> {
                    boolean prev=key==GLFW.GLFW_KEY_UP || key==GLFW.GLFW_KEY_TAB && (modifiers&GLFW.GLFW_MOD_SHIFT)!=0;
                    settingFocus=settingFocus<0 ? (prev?SETTINGS.length:0)
                            : Math.floorMod(settingFocus+(prev?-1:1),SETTINGS.length+1);
                }
                case GLFW.GLFW_KEY_ENTER,GLFW.GLFW_KEY_KP_ENTER,GLFW.GLFW_KEY_SPACE -> {
                    if (settingFocus>=0) chooseSetting(settingFocus);
                }
            }
            return true;
        }
        if (mailOpen && mailTab==MailTab.PLAYERS && players.searching()) {
            players.key(key,scan,modifiers);
            return true;
        }
        if (selected==null && mailOpen && key==GLFW.GLFW_KEY_ESCAPE) {
            openMail(false);
            return true;
        }
        if (selected==null && !mailOpen && searchBox!=null) {
            if ((key==GLFW.GLFW_KEY_SLASH || key==GLFW.GLFW_KEY_F && (modifiers&GLFW.GLFW_MOD_CONTROL)!=0)
                    && (!sidebarOpen || !searchBox.isFocused())) {
                toggleSidebar(true,true);
                return true;
            }
            if (sidebarOpen && searchBox.isFocused()) {
                if (key==GLFW.GLFW_KEY_ESCAPE) {
                    if (!query.isEmpty()) searchBox.setValue("");
                    else toggleSidebar(false,false);
                    return true;
                }
                if (key==GLFW.GLFW_KEY_ENTER || key==GLFW.GLFW_KEY_KP_ENTER) {
                    if (!searchHits.isEmpty()) {
                        var hit=searchHits.getFirst().entry;
                        setPage(hit.page);
                        var pt=charts[hit.page].byKey.get(hit.node.key);
                        if (!locked(hit.node) && hit.node.key.equals(highlightKey)) openEntry(hit.node,hit.sheetIndex);
                        else if (pt!=null) focusNode(pt);
                    }
                    return true;
                }
                if (searchBox.keyPressed(key,scan,modifiers)) return true;
                if (key!=GLFW.GLFW_KEY_TAB) return true;
            }
        }
        if (minecraft.options.keyInventory.matches(key,scan) && (selected!=null || !searchBox.isFocused())) {
            onClose();
            return true;
        }
        if ((key==GLFW.GLFW_KEY_ESCAPE || key==GLFW.GLFW_KEY_BACKSPACE) && back()) return true;
        if (hasPages()) {
            switch (key) {
                case GLFW.GLFW_KEY_LEFT,GLFW.GLFW_KEY_PAGE_UP -> { turn(sheet-1); return true; }
                case GLFW.GLFW_KEY_RIGHT,GLFW.GLFW_KEY_PAGE_DOWN -> { turn(sheet+1); return true; }
                case GLFW.GLFW_KEY_HOME -> { turn(0); return true; }
                case GLFW.GLFW_KEY_END -> { turn(selected.sheets.size()-1); return true; }
            }
        }
        if (key==GLFW.GLFW_KEY_LEFT || key==GLFW.GLFW_KEY_RIGHT) {
            history.clear();
            setPage(Math.floorMod(page+(key==GLFW.GLFW_KEY_LEFT ? -1 : 1),maps.length));
            selected=null;
            syncSearchBox();
            return true;
        }
        return super.keyPressed(key,scan,modifiers);
    }

    static void hex(GuiGraphics g,int x,int y,int r,int color) {
        int h = Math.round(r*.86F);
        for (int dy=-h;dy<=h;dy++) {
            int dx=r-Math.round(Math.abs(dy)*.57735F);
            g.fill(x-dx,y+dy,x+dx+1,y+dy+1,color);
        }
    }

    static int prismColor(double phase,int alpha) {
        float hue=(float)((phase%1.+1.)%1.);
        int rgb=net.minecraft.util.Mth.hsvToRgb(hue,0.68f,1.0f);
        return (alpha<<24)|(rgb&0xFFFFFF);
    }

    static void prismHexBorder(GuiGraphics g,int r,int thickness) {
        int h=Math.round(r*.86F);
        int innerR=r-thickness;
        int innerH=Math.round(innerR*.86F);
        double t=(System.currentTimeMillis()%4200)/4200.0;
        for (int dy=-h;dy<=h;dy++) {
            int dx=r-Math.round(Math.abs(dy)*.57735F);
            boolean cap=Math.abs(dy)>innerH;
            int ix=cap ? -1 : innerR-Math.round(Math.abs(dy)*.57735F);
            for (int px=-dx;px<=dx;px++) {
                if (!cap && Math.abs(px)<=ix) continue;
                double ang=Math.atan2(dy,px)/(Math.PI*2.0);
                g.fill(px,dy,px+1,dy+1,prismColor(ang+t,0xFF));
            }
        }
    }

    PdaIcons.Hit ingredientAt(double x,double y) {
        if (settingsOpen || searchBox!=null && searchBox.visible && searchBox.isFocused()
                || overAnyTool((int)x-left,(int)y-panelTop())) return null;
        return iconAreas.at(x,y);
    }

    // 目录固定，只复用图标的资源名。物品、帧号、模型替换和 JEI 命中仍在绘制时读取。
    private final java.util.IdentityHashMap<Node,ResourceLocation> iconTextures=new java.util.IdentityHashMap<>();
    private final java.util.IdentityHashMap<Node,ResourceLocation> speciesTextures=new java.util.IdentityHashMap<>();

    private ResourceLocation speciesIcon(Node node) {
        return speciesTextures.computeIfAbsent(node,n->Cocoon.id("textures/gui/"+n.key+".png"));
    }

    private static ResourceLocation staticIcon(Node node) {
        var avatar=NpcDirectory.AVATARS.get(node.key);
        if (avatar!=null) return Cocoon.id(avatar);
        if (CityAtlas.CHARACTERS.contains(node.key)) return switch (node.key) {
                case "xinglan" -> XINGLAN_AVATAR;
                case "daoxue" -> DAOXUE_AVATAR;
                case "xiaoji" -> XIAOJI_AVATAR;
                default -> CHANGMING_AVATAR;
            };
        if (node.key.equals(NpcDirectory.RACES) || node.key.equals("omniscient_feather")) return null;
        if (node.key.startsWith("status_"))
            return Cocoon.id("textures/mob_effect/"+node.key.substring("status_".length())+".png");
        if (node.key.startsWith("enchantment_"))
            return Cocoon.id("textures/enchantment/"+node.key.substring("enchantment_".length())+".png");
        if (SentinelEcho.PAGE.equals(node.key) || XiRelics.PAGE.equals(node.key) || BarkStudy.PAGE.equals(node.key) || node.key.equals("mistjaw_fossil_note") || node.key.equals("blackmountain_section_codex") || node.key.equals("yikong_disc_observation_folio") || TECH_GUI_ICONS.contains(node.key) || node.key.equals("silkbind_white_silk_curtain") || node.key.equals(Highforest.ID) || node.key.equals(StarGatherer.ID) || node.key.equals(Inkshade.ID) || node.key.equals(OrondeVillager.ID) || node.key.equals(CranialDome.ID) || node.key.equals(Lingting.ID) || node.key.equals(TianyuanRecord.ID) || node.key.equals(SeaChaffBug.ID) || node.key.equals(IceLittoralGel.ID) || node.key.equals(HoverSeed.ID) || node.key.equals(DullSedge.ID) || node.key.equals(StasisDecomposer.ID) || node.key.equals(QuasarGel.ID) || node.key.equals(Vinefolk.ID) || node.key.equals(Yixing.ID) || node.key.equals(RefugeLink.ID) || node.key.equals(CloudFolk.ID) || node.key.equals(HorizonFolk.ID) || node.key.equals(Endseer.ID) || node.key.equals(OceanStarFolk.ID) || node.key.equals(StarEnvoy.ID) || node.key.equals(StarElf.ID) || node.key.equals(QuartzEdgeButterfly.ID) || node.key.equals(LibrarySpirit.ID) || node.key.equals(CanyonSapling.ID) || node.key.equals(Sluicefish.ID) || node.key.equals(FootmawDrake.ID) || node.key.equals(Darkeye.ID) || node.key.equals(AstralEyestalk.ID) || node.key.equals(WoodlandPlatedBeast.ID) || node.key.equals(ShimmerMoteColony.ID) || node.key.equals(SilkSpider.ID) || node.key.equals(PorcelainFurBeast.ID) || node.key.equals(FlutebeakCrane.ID) || node.key.equals(PulseBeast.ID) || node.key.equals(WheelfaceBeast.ID) || node.key.equals(LivingFlyingDisc.ID) || node.key.equals(SeaJetHunter.ID) || node.key.equals(PrismBeetle.ID) || node.key.equals(SeaCrow.ID) || node.key.equals(PrismDancer.ID) || node.key.equals(StrataWingDrake.ID) || node.key.equals(MistwingLuan.ID) || node.key.equals(CanopyFanbackGiant.ID) || node.key.equals(SkyLightFilter.ID) || node.key.equals(PhantomPlumeQiyi.ID) || node.key.equals(AscendingCloud.ID) || node.key.equals(SilverCrystalVortex.ID) || node.key.equals(SkybridgeFlyer.WEAVER) || node.key.equals(SkybridgeFlyer.GLIDER) || node.key.equals(CryogenicBeast.ID) || node.key.equals(FlagSymbiont.ID) || node.key.equals(NightmareDrake.ID) || node.key.equals(EchoMote.ID) || node.key.equals(FractalDust.ID) || node.key.equals(MistFen.ID) || node.key.equals(GlimmerSheet.ID) || node.key.equals(Abyssfolk.ID) || node.key.equals(MillenniumBi.ID) || node.key.equals(Ringeye.ID) || node.key.equals(Moonclack.ID) || node.key.equals(MeltLink.ID) || node.key.equals(CrystalSoul.ID) || node.key.equals(StringFlash.ID) || node.key.equals(Eraser.ID) || node.key.equals(LightExcavator.ID) || node.key.equals(ImitationVessel.ID) || node.key.equals(Sightwright.ID) || node.key.equals(Trifocal.ID) || node.key.equals(Ironspine.ID) || node.key.equals(IrisRecord.ID) || node.key.equals(RingworldOrb.ID) || node.key.equals(DriftLens.ID) || node.key.equals(WakeRecord.ID) || node.key.equals(BlackMountainFolk.ID) || node.key.equals(Youhai.ID) || node.key.equals(Eversleeper.ID) || node.key.equals(ColdflameMistbird.ID) || node.key.equals(DarkLantern.ID) || node.key.equals(PrimordialOrigin.ID) || node.key.equals(GoldscaleButterfly.ID) || node.key.equals(SeaGlowSwarm.ID) || node.key.equals(GildedCliffBird.ID) || node.key.equals(LongneckRaptor.ID) || node.key.equals(Dragonbird.ID) || node.key.equals(Noctiluca.ID) || node.key.equals(AlgaRaft.ID) || node.key.equals(CrookedTubeGnat.ID) || node.key.equals(GreyRingCrane.ID) || node.key.equals(CavernMantisCrab.ID) || node.key.equals(RotorwingGnat.ID) || node.key.equals(Cocoon.ID) || node.key.equals(StellarSpot.ID) || node.key.equals(Flyby.ID) || Survey.COCOON.contains(node.key))
            return Cocoon.id("textures/gui/"+node.key+".png");
        return null;
    }

    private void icon(GuiGraphics g,Node node,int x,int y) {
        var image=iconTextures.get(node);
        if (image==null && !iconTextures.containsKey(node)) {
            image=staticIcon(node);
            iconTextures.put(node,image);
        }
        if (image!=null) g.blit(image,x,y,0,0,16,16,16,16);
        else if (node.key.equals(NpcDirectory.RACES)) {
            int i=0;
            for (var branch:NpcDirectory.DATA.branches()) {
                g.blit(Cocoon.id(branch.avatar()),x+i%2*8,y+i/2*8,8,8,0,0,16,16,16,16);
                i++;
            }
        } else if (node.key.equals("omniscient_feather")) {
            if (PdaIcons.enabled) net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(Cocoon.id("admin_feather"))
                    .ifPresent(item->iconAreas.mark(g,item.getDefaultInstance(),x,y,16,16));
            int frame=(int)((System.currentTimeMillis()/100)%48);
            g.blit(ResourceLocation.fromNamespaceAndPath("miststar","textures/item/admin_feather.png"),x,y,16,16,0,frame*32,32,32,32,1536);
        } else if (node.key.equals(Starplate.ID)) Specimen.starplateIcon(g,x,y);
        else if (node.key.equals("lunar_shuanglin")) Specimen.sky(g,"shuanglin",x,y,16);
        else if (node.key.equals("lunar_gangli")) Specimen.sky(g,"gangli",x,y,16);
        else if (node.key.equals("lunar_qingshang")) Specimen.sky(g,"qingshang",x,y,16);
        else if (node.icon==null) Specimen.sky(g,node.key,x,y,16);
        else if (node.key.equals("machine_bundle_pipe")) iconAreas.draw(g,PdaMachinePreview.sample(node.key,4),x,y);
        else iconAreas.draw(g,node.icon.asItem().getDefaultInstance(),x,y);
    }

    private void miniIcon(GuiGraphics g,Node node,int x,int y,float scale) {
        g.pose().pushPose();
        g.pose().translate(x,y,0);
        g.pose().scale(scale,scale,1);
        if (locked(node)) g.drawCenteredString(font,"?",8,4,0xff88939d);
        else if (Wildlife.SPECIES.containsKey(node.key))
            g.blit(speciesIcon(node),0,0,0,0,16,16,16,16);
        else icon(g,node,0,0);
        g.pose().popPose();
    }

    private void badgeBase(GuiGraphics g,Point pt,boolean hot,boolean target,int r,int accent) {
        var node=pt.node;
        boolean rootNode=pt.depth==0;
        if (target) {
            int pulse=(int)(120+80*Math.sin(System.currentTimeMillis()*.008));
            hex(g,0,0,r+4,(pulse<<24)|(accent&0xFFFFFF));
        }
        if (hot) hex(g,0,0,r+2,0x704E858C);
        if (rootNode) {
            hex(g,0,0,r-2,hot ? 0xFF29566A : 0xFF0A2032);
            if (node.children.length>0) {
                hex(g,0,0,r-3,0xFF386378);
                hex(g,0,0,r-4,0xFF102E43);
            }
            prismHexBorder(g,r,2);
        } else {
            hex(g,0,0,r,hot || target ? WHITE : accent);
            hex(g,0,0,r-1,hot ? 0xFF29566A : 0xFF0A2032);
            if (node.children.length>0) {
                hex(g,0,0,r-3,0xFF386378);
                hex(g,0,0,r-4,0xFF102E43);
            }
        }
        if (locked(node)) {
            hex(g,0,0,r,0xff485560);
            hex(g,0,0,r-1,0xff202932);
        }
    }

    private record BadgeRow(net.minecraft.util.FormattedCharSequence visual,int halfWidth) {}
    private record BadgeLabel(net.minecraft.util.FormattedCharSequence visual,int width,int halfVisual,BadgeRow[] rows) {}
    private final java.util.IdentityHashMap<Node,BadgeLabel> badgeLabels=new java.util.IdentityHashMap<>();
    private Language labelLanguage;
    private net.minecraft.client.gui.Font labelFont;
    private long labelRevision;
    private boolean labelUnicode,labelJapanese;
    private int questionHalf;

    // 角色身份公开、语言包重载和字体选项都可能改变同一节点的标题或宽度。
    private void checkBadgeFont() {
        var language=Language.getInstance();
        boolean unicode=minecraft.options.forceUnicodeFont().get();
        boolean japanese=minecraft.options.japaneseGlyphVariants().get();
        if (labelLanguage==language && labelFont==font && labelRevision==surveyRevision
                && unicode==labelUnicode && japanese==labelJapanese) return;
        labelLanguage=language;
        labelFont=font;
        labelRevision=surveyRevision;
        labelUnicode=unicode;
        labelJapanese=japanese;
        questionHalf=font.width("?")/2;
        badgeLabels.clear();
    }

    private BadgeLabel badgeLabel(Node node) {
        var label=badgeLabels.get(node);
        if (label==null) {
            var title=text(node.key);
            var visual=title.getVisualOrderText();
            // 背景按组件宽度，居中按排版后的宽度，保留从右到左的文字处理。
            boolean dish=node.key.startsWith("feast_");
            if (dish || maps[page].key.equals("tech_tier4")) {
                var lines=font.split(title,dish?76:104);
                var rows=new BadgeRow[lines.size()];
                int width=0;
                for (int i=0;i<lines.size();i++) {
                    int w=font.width(lines.get(i));
                    rows[i]=new BadgeRow(lines.get(i),w/2);
                    width=Math.max(width,w);
                }
                label=new BadgeLabel(visual,width,font.width(visual)/2,rows);
            } else label=new BadgeLabel(visual,font.width(title),font.width(visual)/2,null);
            badgeLabels.put(node,label);
        }
        return label;
    }

    @SuppressWarnings("deprecation")
    private void badge(GuiGraphics g,GuiGraphics shapes,Point pt,boolean hot,boolean target,float nodeScale) {
        var node=pt.node;
        int r=pt.depth==0 ? 19 : pt.depth==1 ? 16 : 14;
        int accent=pageColor(page);
        shapes.pose().last().pose().set(g.pose().last().pose());
        shapes.drawManaged(()->badgeBase(shapes,pt,hot,target,r,accent));
        if (locked(node)) {
            g.drawString(font,"?",-questionHalf,-4,0xff98a5ad);
        } else if (Wildlife.SPECIES.containsKey(node.key))
            g.blit(speciesIcon(node),-8,-8,0,0,16,16,16,16);
        else icon(g,node,-8,-8);
        boolean cuisine=maps[page].key.equals(CuisineGuide.BOOK);
        boolean major=pt.depth<=1 || NpcDirectory.isRace(node.key) || cuisine && pt.node.key.equals(pt.group);
        boolean showLabel=major || hot || target || chart().zoom>=.52
                || (cuisine || MachineGuide.ROOTS.contains(maps[page].key)) && pt.group.equals(activeGroup);
        if (!showLabel) return;
        var label=badgeLabel(node);
        // 一级群系与选中节点保持清晰屏幕字号，低缩放时也能直接认出群系
        float maxW=major ? 82f : 62f;
        float base=Math.min(1f,maxW/Math.max(1,label.width));
        float scale=major ? Math.max(base,.82f/Math.max(.35f,nodeScale)) : base;
        if (major && cuisine) scale=Math.min(scale,(float)chart().zoom/nodeScale*156f/(label.width+6));
        int h=9;
        // 按图谱坐标限制标题范围，缩小全图时也不盖住中心节点或相邻器物
        if (label.rows!=null) {
            h=10*label.rows.length-1;
            float room=(float)chart().zoom/nodeScale;
            scale=Math.min(1f,room*Math.min((cuisine?78f:104f)/(label.width+6),22f/(h+1)));
        }
        g.pose().pushPose();
        g.pose().translate(0,r+1,0);
        g.pose().scale(scale,scale,1);
        int w=label.width/2+3;
        if (major && node.key.equals(activeGroup)) {
            underlay(g,-w,-1,w,h,0xF00B2233);
            g.fill(-w,h-1,w,h,accent);
        } else g.fill(-w,-1,w,h,major ? 0xF00B2233 : 0xE6091724);
        int color=locked(node) ? 0xff88939d : (hot || target || major) ? accent : WHITE;
        if (label.rows==null) g.drawString(font,label.visual,-label.halfVisual,0,color);
        else for (int i=0;i<label.rows.length;i++) {
            var row=label.rows[i];
            g.drawString(font,row.visual,-row.halfWidth,10*i,color);
        }
        g.pose().popPose();
    }

    private void drawSearchField(GuiGraphics g,int mx,int my,int sx,int se,int vt,int accent) {
        boolean focused=searchBox!=null && searchBox.isFocused();
        g.fill(sx,vt,se,vt+18,0xFF0D2333);
        g.hLine(sx,se-1,vt,focused ? accent : 0xFF2E566A);
        g.hLine(sx,se-1,vt+17,focused ? accent : 0xFF2E566A);
        g.vLine(sx,vt,vt+17,focused ? accent : 0xFF2E566A);
        g.vLine(se-1,vt,vt+17,focused ? accent : 0xFF2E566A);
        if (!query.isEmpty()) {
            boolean hotX=mx>=se-15 && mx<se && my>=vt && my<vt+18;
            g.drawCenteredString(font,"×",se-8,vt+5,hotX ? WHITE : accent);
        }
    }

    private void drawSidebar(GuiGraphics g,int mx,int my) {
        int sx=sideLeft(),sw=sideW(),se=sideRight(),vt=viewTop(),bot=185+extra;
        int accent=pageColor(page);
        g.fill(sx,vt,se,bot,0xE8081826);
        g.vLine(se,vt,bot-1,0xFF284D60);
        if (recentOpen) {
            refreshScans();
            var title=Component.translatable("atlas.miststar.recent_count",scans.size());
            g.fill(sx,vt,se,vt+18,0xFF0D2333);
            g.drawCenteredString(font,title,sx+sw/2,vt+5,accent);
        } else drawSearchField(g,mx,my,sx,se,vt,accent);
        int listTop=vt+20;
        sideScroll=Math.clamp(sideScroll,0,sideMaxScroll());
        g.enableScissor(left+sx,panelTop()+listTop,left+se,panelTop()+bot);
        iconAreas.clip(left+sx,panelTop()+listTop,left+se,panelTop()+bot);
        if (recentOpen) {
            if (scans.isEmpty()) g.drawWordWrap(font,text("recent_empty"),sx+5,listTop+5,sw-10,DIM);
            int y=listTop-sideScroll;
            for (var row:scans) {
                if (y+20>listTop && y<bot) {
                    var node=row.target.node.sheets.get(row.sheetIndex);
                    boolean hot=insideSide(mx,my) && my>=y && my<y+20;
                    if (hot) g.fill(sx+1,y,se-3,y+19,0xFF1F4558);
                    g.fill(sx+1,y+2,sx+3,y+17,pageColor(row.page));
                    miniIcon(g,node,sx+5,y+3,.82f);
                    if (AtlasUnread.unread(node.key)) atlasDot(g,sx+14,y+1,false);
                    var label=text(node.key);
                    float scale=Math.min(1f,(sw-26f)/Math.max(1,font.width(label)));
                    g.pose().pushPose();
                    g.pose().translate(sx+22,y+10-4*scale,0);
                    g.pose().scale(scale,scale,1);
                    g.drawString(font,label,0,0,hot?pageColor(row.page):WHITE,false);
                    g.pose().popPose();
                }
                y+=20;
            }
        } else if (!query.isEmpty()) {
            int y=listTop-sideScroll;
            g.drawString(font,Component.translatable("atlas.miststar.search_count",searchHits.size()),sx+4,y+2,DIM,false);
            y+=14;
            if (searchHits.isEmpty()) {
                g.drawWordWrap(font,text("search_empty"),sx+5,y+6,sw-10,DIM);
            }
            for (var hit:searchHits) {
                var e=hit.entry;
                if (y+22>=listTop && y<bot) {
                    boolean hot=mx>=sx && mx<se && my>=Math.max(listTop,y) && my<Math.min(bot,y+22);
                    boolean active=page==e.page && e.node.key.equals(highlightKey);
                    int rowAccent=pageColor(e.page);
                    if (active || hot) g.fill(sx+1,y,se-3,y+21,active ? 0xFF1F4558 : 0xFF143142);
                    if (active) g.fill(sx+1,y,sx+3,y+21,rowAccent);
                    miniIcon(g,e.node,sx+4,y+4,.75f);
                    if (AtlasUnread.unread(e.sheetKey)) atlasDot(g,sx+12,y+1,false);
                    var mainLabel=e.sheetIndex==0 ? text(e.node.key)
                            : text(e.node.key).append(" · ").append(text(e.sheetKey));
                    float s1=Math.min(.92f,(sw-24f)/Math.max(1,font.width(mainLabel)));
                    g.pose().pushPose();
                    g.pose().translate(sx+19,y+2,0);
                    g.pose().scale(s1,s1,1);
                    g.drawString(font,mainLabel,0,0,locked(e.node) ? 0xff88939d : active ? rowAccent : WHITE,false);
                    g.pose().popPose();
                    var loc=e.page==4 || maps[e.page].key.equals(CuisineGuide.FARM)
                            ? hierarchyPath(e.page,charts[e.page].byKey.get(e.node.key))
                            : e.groupKey.equals(e.node.key) ? pagePath(e.page)
                            : pagePath(e.page).append(" · ").append(text(e.groupKey));
                    float s2=Math.min(.75f,(sw-24f)/Math.max(1,font.width(loc)));
                    g.pose().pushPose();
                    g.pose().translate(sx+19,y+12,0);
                    g.pose().scale(s2,s2,1);
                    g.drawString(font,loc,0,0,DIM,false);
                    g.pose().popPose();
                }
                y+=23;
            }
        } else {
            int y=listTop-sideScroll;
            // 首行：全图总览
            boolean allHot=mx>=sx && mx<se && my>=Math.max(listTop,y) && my<Math.min(bot,y+17);
            boolean allActive=activeGroup.isEmpty();
            if (allActive || allHot) g.fill(sx+1,y,se-3,y+17,allActive ? 0xFF1E4354 : 0xFF143142);
            if (allActive) g.fill(sx+1,y,sx+3,y+17,accent);
            var totalCounts=countBranch(maps[page]);
            String totalStr=totalCounts[1]>0 ? totalCounts[0]+"/"+totalCounts[1] : String.valueOf(countLeaves(maps[page]));
            int tw=font.width(totalStr);
            g.drawString(font,totalStr,se-tw-5,y+4,DIM,false);
            var allLabel=text("all_map");
            float s0=Math.min(.95f,(sw-tw-14f)/Math.max(1,font.width(allLabel)));
            g.pose().pushPose();
            g.pose().translate(sx+6,y+4,0);
            g.pose().scale(s0,s0,1);
            g.drawString(font,allLabel,0,0,allActive ? accent : WHITE,false);
            g.pose().popPose();
            y+=18;
            // 各群系/分类分支列表
            for (var branch:sideGroups()) {
                if (y+18>=listTop && y<bot) {
                    boolean hot=mx>=sx && mx<se && my>=Math.max(listTop,y) && my<Math.min(bot,y+18);
                    boolean active=branch.key.equals(activeGroup);
                    if (active || hot) g.fill(sx+1,y,se-3,y+18,active ? 0xFF214A5E : 0xFF143142);
                    if (active) g.fill(sx+1,y,sx+3,y+18,accent);
                    int indent=page==4 || maps[page].key.equals(CuisineGuide.FARM)
                            ? (chart().byKey.get(branch.key).depth-1)*8 : 0;
                    miniIcon(g,branch,sx+4+indent,y+3,.75f);
                    if (unreadBranches.contains(branch)) atlasDot(g,sx+12+indent,y+1,false);
                    var cnt=countBranch(branch);
                    String badgeStr=cnt[1]>0 ? cnt[0]+"/"+cnt[1] : (branch.children.length>0 ? String.valueOf(countLeaves(branch)) : "");
                    int bw=badgeStr.isEmpty() ? 0 : font.width(badgeStr)+4;
                    if (!badgeStr.isEmpty())
                        g.drawString(font,badgeStr,se-bw-2,y+5,cnt[1]>0 && cnt[0]==cnt[1] ? accent : DIM,false);
                    var name=text(branch.key);
                    float sn=Math.min(.92f,(sw-22f-bw-indent)/Math.max(1,font.width(name)));
                    g.pose().pushPose();
                    g.pose().translate(sx+18+indent,y+5,0);
                    g.pose().scale(sn,sn,1);
                    g.drawString(font,name,0,0,locked(branch) ? 0xff88939d : active ? accent : WHITE,false);
                    g.pose().popPose();
                }
                y+=19;
            }
        }
        g.disableScissor();
        iconAreas.unclip();
        int maxS=sideMaxScroll();
        if (maxS>0) {
            int trackH=bot-listTop;
            int thumbH=Math.max(16,trackH*trackH/(trackH+maxS));
            int thumbY=listTop+(trackH-thumbH)*sideScroll/maxS;
            g.fill(se-2,listTop,se,bot,0xFF132C3C);
            g.fill(se-2,thumbY,se,thumbY+thumbH,accent);
        }
    }

    private net.minecraft.network.chat.MutableComponent pagePath(int tab) {
        if (tab>=TERMINAL_PAGE && tab<CRAFT_END) {
            var tier=techTierOf(tab);
            if (tier.pageCount>1) return text("craft_subtab"+techTierIndex(tab)).append(" · ").append(thirdTabName(tab));
        }
        return text(maps[tab].key);
    }

    private Component hierarchyPath(int tab,Point point) {
        if (maps[tab].key.equals(CuisineGuide.FARM)) {
            var path=text(CuisineGuide.FARM);
            if (point.depth>1) {
                var group=point.parent;
                while (group.depth>1) group=group.parent;
                path.append(" · ").append(text(group.node.key));
                if (point.depth>2) path.append(" · ").append(text(point.parent.node.key));
            }
            return path;
        }
        var path=pagePath(tab);
        Point d1=null,d2=null;
        for (Point cur=point.parent;cur!=null;cur=cur.parent) {
            if (cur.depth==1) d1=cur;
            else if (cur.depth==2) d2=cur;
        }
        if (d1!=null) path.append(" · ").append(text(d1.node.key));
        if (d2!=null) path.append(" · ").append(text(d2.node.key));
        return path;
    }

    private void drawHoverCard(GuiGraphics g,Point pt,int mx,int my) {
        var node=pt.node;
        int accent=pageColor(page);
        var titleComp=text(node.key);
        var subComp=pt.depth==0 ? (page>=TERMINAL_PAGE && page<CRAFT_END && techTierOf(page).pageCount>1 ? text("craft_subtab"+techTierIndex(page)) : text("all_map"))
                : page==4 || maps[page].key.equals(CuisineGuide.FARM) ? hierarchyPath(page,pt)
                : pt.depth==1 ? pagePath(page)
                : pagePath(page).append(" · ").append(text(pt.group));
        Component hintComp;
        if (locked(node)) hintComp=unlockHint(node);
        else if (node.sheets.size()>1) hintComp=Component.translatable("atlas.miststar.click_sheets",node.sheets.size()-1);
        else hintComp=text("click_detail");
        int w=Math.max(110,Math.max(font.width(titleComp)+28,Math.max(font.width(subComp)+14,font.width(hintComp)+14)));
        if (locked(node) && !SiphonSky.sceneFor(node.key).isEmpty())
            w=Math.min(w,Math.max(graphW()-4,font.width(titleComp)+28));
        int h=38;
        int x=mx+12,y=my-h-6;
        if (x+w>graphRight()) x=mx-w-10;
        if (x<graphLeft()) x=graphLeft()+2;
        if (y<viewTop()+2) y=my+12;
        g.flush();
        g.pose().pushPose();
        g.pose().translate(0,0,400);
        g.fill(x,y,x+w,y+h,0xF5081926);
        iconAreas.mark(g,ItemStack.EMPTY,x,y,w,h);
        g.hLine(x,x+w-1,y,accent);
        g.hLine(x,x+w-1,y+h-1,0xFF2B596E);
        g.vLine(x,y,y+h-1,0xFF2B596E);
        g.vLine(x+w-1,y,y+h-1,0xFF2B596E);
        miniIcon(g,node,x+5,y+5,1f);
        g.drawString(font,titleComp,x+24,y+5,locked(node) ? 0xff98a5ad : WHITE,false);
        float ss=Math.min(.82f,(w-28f)/Math.max(1,font.width(subComp)));
        g.pose().pushPose();
        g.pose().translate(x+24,y+16,0);
        g.pose().scale(ss,ss,1);
        g.drawString(font,subComp,0,0,accent,false);
        g.pose().popPose();
        float sh=Math.min(.82f,(w-10f)/Math.max(1,font.width(hintComp)));
        g.pose().pushPose();
        g.pose().translate(x+5,y+27,0);
        g.pose().scale(sh,sh,1);
        g.drawString(font,hintComp,0,0,DIM,false);
        g.pose().popPose();
        g.pose().popPose();
    }

    private static final ResourceLocation MAIL_ICON=ResourceLocation.fromNamespaceAndPath("miststar","textures/gui/pda_mail.png");
    private static final ResourceLocation CODEX_ICON=ResourceLocation.fromNamespaceAndPath("miststar","textures/gui/pda_codex.png");
    private static final ResourceLocation SEARCH_ICON=ResourceLocation.fromNamespaceAndPath("miststar","textures/gui/pda_search.png");
    private static final ResourceLocation RECENT_ICON=ResourceLocation.fromNamespaceAndPath("miststar","textures/gui/pda_recent.png");
    private static final ResourceLocation XINGLAN_AVATAR=ResourceLocation.fromNamespaceAndPath("miststar","textures/gui/avatar_xinglan.png");
    private static final ResourceLocation ARTIST_AVATAR=ResourceLocation.fromNamespaceAndPath("miststar","textures/gui/avatar_furball.png");
    private static final ResourceLocation DAOXUE_AVATAR=Cocoon.id("textures/gui/avatar_daoxue.png");
    private static final ResourceLocation ECHO_AVATAR=Cocoon.id("textures/gui/avatar_coldflame.png");
    private static final ResourceLocation CHANGMING_AVATAR=Cocoon.id("textures/gui/avatar_changming.png");
    private static final ResourceLocation XIAOJI_AVATAR=Cocoon.id("textures/gui/avatar_xiaoji.png");
    private static final ResourceLocation OMNISCIENT_AVATAR=Cocoon.id("textures/gui/avatar_omniscient.png");
    private static final ResourceLocation FENGYU_AVATAR=Cocoon.id("textures/gui/avatar_fengyu.png");
    private static ResourceLocation mailAvatar(StarMail.Sender sender) {
        return switch (sender) {
            case ARTIST -> StarMail.artistPortrait() ? DAOXUE_AVATAR : ARTIST_AVATAR;
            case CHANGMING -> StarMail.changmingPortrait() ? CHANGMING_AVATAR : ECHO_AVATAR;
            case XIAOJI -> XIAOJI_AVATAR;
            case FENGYU -> StarMail.fengyuPortrait() ? FENGYU_AVATAR : OMNISCIENT_AVATAR;
            default -> XINGLAN_AVATAR;
        };
    }

    static final int MAIL_CARD_H = 34;

    // 仅用于紧接下一次同层 fill 的底色。按原顶点序写入，同一小点由最后一块统一提交。
    private static void underlay(GuiGraphics g,int left,int top,int right,int bottom,int color) {
        if (g.getClass()!=GuiGraphics.class) {
            g.fill(left,top,right,bottom,color);
            return;
        }
        var m=g.pose().last().pose();
        var out=g.bufferSource().getBuffer(net.minecraft.client.renderer.RenderType.gui());
        out.addVertex(m,right,bottom,0).setColor(color);
        out.addVertex(m,right,top,0).setColor(color);
        out.addVertex(m,left,top,0).setColor(color);
        out.addVertex(m,left,bottom,0).setColor(color);
    }

    static void drawUnreadDot(GuiGraphics g,int x,int y) {
        underlay(g,x,y+1,x+6,y+5,0xFF7A0D18);
        underlay(g,x+1,y,x+5,y+6,0xFF7A0D18);
        underlay(g,x+1,y+1,x+5,y+5,0xFFFF2B3A);
        g.fill(x+2,y+1,x+3,y+2,0xFFFFB8C0);
    }

    // 红点独立于物品图标的深度和星图缩放，缩到全图时仍留出四像素标记
    private static void atlasDot(GuiGraphics g,int x,int y,boolean small) {
        g.pose().pushPose();
        g.pose().translate(0,0,210);
        if (small) {
            underlay(g,x,y+1,x+4,y+3,0xFF7A0D18);
            underlay(g,x+1,y,x+3,y+4,0xFF7A0D18);
            g.fill(x+1,y+1,x+3,y+3,0xFFFF2B3A);
        } else drawUnreadDot(g,x,y);
        g.pose().popPose();
    }

    private void drawToolButton(GuiGraphics g,int mx,int my,int slot) {
        int tx=toggleX()+slot*22,ty=toggleY();
        int accent=pageColor(page);
        boolean hot=overTool(mx,my,slot);
        boolean active=switch (slot) {
            case BTN_MAIL -> mailOpen;
            case BTN_SEARCH -> !mailOpen && sidebarOpen && !recentOpen;
            case BTN_RECENT -> !mailOpen && sidebarOpen && recentOpen;
            default -> false;
        };
        g.fill(tx,ty,tx+20,ty+20,active ? 0xFF214A5E : hot ? 0xFF1A3A4C : 0xFF132835);
        int border=active || hot ? accent : 0xFF2E566A;
        g.hLine(tx,tx+19,ty,border);
        g.hLine(tx,tx+19,ty+19,border);
        g.vLine(tx,ty,ty+19,border);
        g.vLine(tx+19,ty,ty+19,border);
        if (active) g.fill(tx,ty+18,tx+20,ty+20,accent);
        var icon=switch (slot) {
            case BTN_MAIL -> MAIL_ICON;
            case BTN_CODEX -> CODEX_ICON;
            case BTN_SEARCH -> SEARCH_ICON;
            default -> RECENT_ICON;
        };
        g.blit(icon,tx+2,ty+2,0,0,16,16,16,16);
        if (slot==BTN_MAIL && StarMail.hasUnread()) drawUnreadDot(g,tx+14,ty+1);
    }

    private void drawToolButtons(GuiGraphics g,int mx,int my) {
        for (int i=0;i<4;i++) drawToolButton(g,mx,my,i);
    }

    private static final int MAIL_HEADER = 0xFF8BE2F7;
    private static final int XINGLAN_ACCENT = 0xFF66D4F5;
    private static final int XINGLAN_NAME = 0xFF9CDDF2;
    private static final int ARTIST_ACCENT = 0xFFE3D2F2;
    private static final int ARTIST_NAME = 0xFFD2C4E3;
    private static final int DAOXUE_ACCENT = 0xFFFF9DB4;
    private static final int DAOXUE_NAME = 0xFFFAB8C8;
    private static final int ECHO_ACCENT = 0xFF53A8D8;
    private static final int ECHO_NAME = 0xFF8CCCEB;
    private static final int CHANGMING_ACCENT = 0xFF7CE8D8;
    private static final int CHANGMING_NAME = 0xFFDDF7F5;
    private static final int SKYPLAYER_ACCENT = 0xFF7BA4F0;
    private static final int SKYPLAYER_NAME = 0xFFC4DAFF;
    private static final int XIAOJI_ACCENT = 0xFFB19BFF;
    private static final int XIAOJI_NAME = 0xFFE3D9FF;
    private static final int OMNISCIENT_ACCENT = 0xFF82FFE2;
    private static final int OMNISCIENT_NAME = 0xFFCBFFF2;
    private static final int FENGYU_ACCENT = 0xFF93C7FF;
    private static final int FENGYU_NAME = 0xFFEAF6FF;
    private static final int REVEAL_GOLD = 0xFFF2C86B;

    private record MailCard(int active,int hover,int border,int frame) {}
    private static final MailCard STAR_CARD=new MailCard(0xFF193C50,0xFF143143,0xFF478CA0,0xFF2E5B70);
    private static final MailCard DAOXUE_CARD=new MailCard(0xFF332035,0xFF261A2B,0xFF9C5E77,0xFF6B3E57);
    private static final MailCard CHANGMING_CARD=new MailCard(0xFF14353C,0xFF112A30,0xFF479D96,0xFF2E6B70);
    private static final MailCard SKYPLAYER_CARD=new MailCard(0xFF1A2847,0xFF16213B,0xFF5679BD,0xFF3E5A94);
    private static final MailCard XIAOJI_CARD=new MailCard(0xFF281F44,0xFF201A36,0xFF7D69B8,0xFF5D4C94);
    private static final MailCard OMNISCIENT_CARD=new MailCard(0xFF133B40,0xFF112F36,0xFF4BA9A5,0xFF397E86);
    private static final MailCard FENGYU_CARD=new MailCard(0xFF193750,0xFF142B40,0xFF6196C3,0xFF416D93);

    private static MailCard mailCard(StarMail.Sender sender) {
        return switch (sender) {
            case ARTIST -> StarMail.artistPortrait() ? DAOXUE_CARD : STAR_CARD;
            case CHANGMING -> StarMail.changmingPortrait() ? CHANGMING_CARD : STAR_CARD;
            case XIAOJI -> StarMail.xiaojiPortrait() ? XIAOJI_CARD : SKYPLAYER_CARD;
            case FENGYU -> StarMail.fengyuPortrait() ? FENGYU_CARD : OMNISCIENT_CARD;
            case XINGLAN -> STAR_CARD;
        };
    }

    private static int senderAccent(StarMail.Sender sender) {
        return switch (sender) {
            case ARTIST -> StarMail.artistPortrait() ? DAOXUE_ACCENT : ARTIST_ACCENT;
            case CHANGMING -> StarMail.changmingPortrait() ? CHANGMING_ACCENT : ECHO_ACCENT;
            case XIAOJI -> StarMail.xiaojiPortrait() ? XIAOJI_ACCENT : SKYPLAYER_ACCENT;
            case FENGYU -> StarMail.fengyuPortrait() ? FENGYU_ACCENT : OMNISCIENT_ACCENT;
            default -> XINGLAN_ACCENT;
        };
    }

    private record MailBubble(ResourceLocation avatar,int accent,int name,int frame,int background,int border) {}
    private static final MailBubble STAR_BUBBLE=new MailBubble(XINGLAN_AVATAR,XINGLAN_ACCENT,XINGLAN_NAME,0xFF285266,0xFF132D3F,0xFF28556B);
    private static final MailBubble ARTIST_BUBBLE=new MailBubble(ARTIST_AVATAR,ARTIST_ACCENT,ARTIST_NAME,0xFF474E6B,0xFF192235,0xFF3E4B68);
    private static final MailBubble DAOXUE_BUBBLE=new MailBubble(DAOXUE_AVATAR,DAOXUE_ACCENT,DAOXUE_NAME,0xFF6B3E57,0xFF241B2D,0xFF5D3852);
    private static final MailBubble ECHO_BUBBLE=new MailBubble(ECHO_AVATAR,ECHO_ACCENT,ECHO_NAME,0xFF244F6E,0xFF0D2030,0xFF244C69);
    private static final MailBubble CHANGMING_BUBBLE=new MailBubble(CHANGMING_AVATAR,CHANGMING_ACCENT,CHANGMING_NAME,0xFF2E6B70,0xFF0E2429,0xFF2A616B);
    private static final MailBubble SKYPLAYER_BUBBLE=new MailBubble(XIAOJI_AVATAR,SKYPLAYER_ACCENT,SKYPLAYER_NAME,0xFF3A568C,0xFF131D34,0xFF344F85);
    private static final MailBubble XIAOJI_BUBBLE=new MailBubble(XIAOJI_AVATAR,XIAOJI_ACCENT,XIAOJI_NAME,0xFF5B4A91,0xFF1C1732,0xFF4F4180);
    private static final MailBubble OMNISCIENT_BUBBLE=new MailBubble(OMNISCIENT_AVATAR,OMNISCIENT_ACCENT,OMNISCIENT_NAME,0xFF397E86,0xFF0C2934,0xFF2F6C77);
    private static final MailBubble FENGYU_BUBBLE=new MailBubble(FENGYU_AVATAR,FENGYU_ACCENT,FENGYU_NAME,0xFF416D93,0xFF12283F,0xFF345A7D);

    // 历史气泡按当时的署名着色，联系人改名不会改写先前的头像
    private static MailBubble mailBubble(StarMail.Sender sender, StarMail.Message m, int idx) {
        return switch (sender) {
            case ARTIST -> idx<StarMail.FIGURINE_MESSAGES.size() ? ARTIST_BUBBLE : DAOXUE_BUBBLE;
            case CHANGMING -> m.senderKey().equals("mail.miststar.sender.echo") ? ECHO_BUBBLE : CHANGMING_BUBBLE;
            case XIAOJI -> idx<StarMail.XIAOJI_REVEAL_INDEX ? SKYPLAYER_BUBBLE : XIAOJI_BUBBLE;
            case FENGYU -> m.senderKey().equals(StarMail.SENDER_OMNISCIENT) ? OMNISCIENT_BUBBLE : FENGYU_BUBBLE;
            case XINGLAN -> STAR_BUBBLE;
        };
    }

    private void drawMailTab(GuiGraphics g,MailList list,MailTab tab,boolean unread,int mx,int my) {
        int x=list.tabX(tab.ordinal()),end=list.tabX(tab.ordinal()+1)-1;
        int y=list.top+20;
        boolean selected=mailTab==tab;
        boolean hot=list.overTabs(mx,my) && list.tab(mx)==tab;
        int tint=switch (tab) {
            case CONTACTS -> MAIL_HEADER;
            case MERCHANTS -> 0xFFFFD596;
            case PLAYERS -> PlayerInbox.TINT;
        };
        g.fill(x,y,end,y+17,selected?0xFF234254:hot?0xFF1C3848:0xFF132835);
        if (selected) g.fill(x,y+15,end,y+17,tint);
        var title=Component.translatable("mail.miststar."+switch (tab) {
            case CONTACTS -> "contacts";
            case MERCHANTS -> "merchant.group";
            case PLAYERS -> "player.group";
        });
        int room=end-x-(unread?13:5);
        float scale=Math.min(1f,(float)room/font.width(title));
        g.pose().pushPose();
        g.pose().translate((x+end)/2-(unread?3:0),y+8-4*scale,0);
        g.pose().scale(scale,scale,1);
        g.drawCenteredString(font,title,0,0,selected || hot?tint:DIM);
        g.pose().popPose();
        if (unread) drawUnreadDot(g,end-8,y+4);
    }

    private void drawMailView(GuiGraphics g,int mx,int my) {
        stepMail();
        claimVisible=false;
        int accent=pageColor(page);
        var senders=StarMail.senders();
        var list=mailList(senders.size());
        int mx1=list.left,mx2=300+edge,my1=list.top,my2=185+extra;
        int sx2=list.right,rx1=sx2+4;

        // 左侧发信人栏
        g.fill(mx1,my1,sx2,my2,0xEE0B1B28);
        g.hLine(mx1,sx2-1,my1,0xFF28485B);
        g.hLine(mx1,sx2-1,my2-1,0xFF28485B);
        g.vLine(mx1,my1,my2-1,0xFF28485B);
        g.vLine(sx2-1,my1,my2-1,0xFF28485B);
        g.fill(mx1+1,my1+1,sx2-1,my1+18,0xFF122838);
        g.hLine(mx1+1,sx2-2,my1+18,0xFF234254);
        g.drawString(font,Component.translatable("mail.miststar.inbox"),mx1+6,my1+5,MAIL_HEADER,false);

        drawMailTab(g,list,MailTab.CONTACTS,senders.stream().anyMatch(StarMail::hasUnread),mx,my);
        drawMailTab(g,list,MailTab.MERCHANTS,RemoteTrade.hasUnread(),mx,my);
        drawMailTab(g,list,MailTab.PLAYERS,PlayerMail.hasUnread(),mx,my);
        if (mailTab==MailTab.PLAYERS) players.drawSearch(g,mx1,sx2,my1,mx,my);
        int sTop=list.start(),sBot=list.bottom,sViewH=list.height();
        int sTotalH=list.rows*MAIL_CARD_H,sMax=list.maxScroll();
        mailSenderScroll=Math.clamp(mailSenderScroll,0,sMax);
        int cardRight=list.cardRight();
        g.enableScissor(left+mx1+1,panelTop()+sTop,left+sx2-1,panelTop()+sBot);
        for (int row=0;row<list.rows;row++) {
            int cy=sTop+row*MAIL_CARD_H-mailSenderScroll;
            if (cy+MAIL_CARD_H<=sTop || cy>=sBot) continue;
            boolean hot=mx>=mx1+2 && mx<cardRight && my>=Math.max(sTop,cy) && my<Math.min(sBot,cy+MAIL_CARD_H);
            if (mailTab==MailTab.PLAYERS) {
                players.drawContact(g,players.contacts().get(row),mx1+2,cy,cardRight,hot);
                continue;
            }
            if (mailTab==MailTab.MERCHANTS) {
                merchants.drawContact(g,this,RemoteTrade.contacts().get(row),mx1+2,cy,cardRight,hot);
                continue;
            }
            var sender=senders.get(row);
            boolean active=sender==mailSender,unread=StarMail.hasUnread(sender);
            var card=mailCard(sender);
            int cardBg=active ? card.active : hot ? card.hover : 0xFF0F2433;
            g.fill(mx1+2,cy,cardRight,cy+MAIL_CARD_H,cardBg);
            int cb=active ? senderAccent(sender) : hot ? card.border : 0xFF234152;
            g.hLine(mx1+2,cardRight-1,cy,cb);
            g.hLine(mx1+2,cardRight-1,cy+MAIL_CARD_H-1,cb);
            g.vLine(mx1+2,cy,cy+MAIL_CARD_H-1,cb);
            g.vLine(cardRight-1,cy,cy+MAIL_CARD_H-1,cb);
            int ax=mx1+6,ay=cy+(MAIL_CARD_H-16)/2;
            g.fill(ax-1,ay-1,ax+17,ay+17,card.frame);
            g.fill(ax,ay,ax+16,ay+16,0xFF0B1924);
            g.blit(mailAvatar(sender),ax,ay,0,0,16,16,16,16);
            if (unread) drawUnreadDot(g,ax+12,ay-2);
            String senderName=Component.translatable(StarMail.senderNameKey(sender)).getString();
            int nameX=ax+21,nameW=Math.max(24,cardRight-nameX-3);
            var nameLines=wrapText(senderName,nameW);
            int maxLines=Math.min(2,nameLines.size());
            int nameY=maxLines==1 ? cy+8 : cy+4;
            for (int i=0;i<maxLines;i++) {
                g.drawString(font,nameLines.get(i),nameX,nameY+i*9,active ? WHITE : 0xFFD9EEF5,false);
            }
            var sub=Component.translatable(unread ? "mail.miststar.unread" : "mail.miststar.read");
            g.pose().pushPose();
            g.pose().translate(nameX,cy+MAIL_CARD_H-9,0);
            g.pose().scale(0.8F,0.8F,1F);
            g.drawString(font,sub,0,0,unread ? 0xFFFF8892 : DIM,false);
            g.pose().popPose();
        }
        g.disableScissor();
        if (sMax>0) {
            int barX=sx2-4,thumbH=Math.max(12,sViewH*sViewH/sTotalH);
            int thumbY=sTop+mailSenderScroll*(sViewH-thumbH)/sMax;
            g.fill(barX,sTop,barX+2,sBot,0xFF1A3444);
            g.fill(barX,thumbY,barX+2,thumbY+thumbH,MAIL_HEADER);
        }
        if (list.rows==0) {
            var empty=switch (mailTab) {
                case CONTACTS -> Component.translatable("mail.miststar.empty");
                case MERCHANTS -> Component.translatable("mail.miststar.merchant.empty");
                case PLAYERS -> players.empty();
            };
            g.drawWordWrap(font,empty,mx1+6,sTop+6,sx2-mx1-12,DIM);
        }

        // 右侧消息栏
        g.fill(rx1,my1,mx2,my2,0xEE0B1B28);
        g.hLine(rx1,mx2-1,my1,0xFF28485B);
        g.hLine(rx1,mx2-1,my2-1,0xFF28485B);
        g.vLine(rx1,my1,my2-1,0xFF28485B);
        g.vLine(mx2-1,my1,my2-1,0xFF28485B);
        g.fill(rx1+1,my1+1,mx2-1,my1+21,0xFF122838);
        g.hLine(rx1+1,mx2-2,my1+21,0xFF234254);

        ItemStack hoverItem=ItemStack.EMPTY;
        var contact=mailTab==MailTab.MERCHANTS?merchants.active():null;
        if (mailTab==MailTab.PLAYERS) {
            hoverItem=players.drawConversation(g,mx,my,left,panelTop(),rx1,my1,mx2,my2);
        } else if (contact!=null) {
            hoverItem=merchants.drawConversation(g,this,contact,mx,my,left,panelTop(),rx1,my1,mx2,my2);
        } else if (mailTab==MailTab.MERCHANTS || mailSender==null) {
            String key=mailTab==MailTab.MERCHANTS ? list.rows==0?"merchant.guide":"merchant.pick"
                    : list.rows==0?"empty":"pick_sender";
            var lines=font.split(Component.translatable("mail.miststar."+key),mx2-rx1-20);
            int y=(my1+22+my2-lines.size()*11)/2;
            for (var line:lines) {
                g.drawCenteredString(font,line,(rx1+mx2)/2,y,DIM);
                y+=11;
            }
        } else {
            int chatAccent=senderAccent(mailSender);
            g.blit(mailAvatar(mailSender),rx1+5,my1+3,0,0,16,16,16,16);
            var titleComp=Component.translatable(StarMail.senderNameKey(mailSender));
            g.drawString(font,titleComp,rx1+25,my1+7,chatAccent,false);
            var all=StarMail.visibleMessages(mailSender);
            int shown=Math.min(mailShown,all.size());
            if (shown<all.size()) {
                var typing=Component.translatable("mail.miststar.typing");
                int typingX=rx1+25+font.width(titleComp)+4;
                int availW=mx2-typingX-6;
                if (availW>16) {
                    float s=Math.min(0.88F,(float)availW/Math.max(1,font.width(typing)));
                    g.pose().pushPose();
                    g.pose().translate(typingX,my1+7+(1F-s)*4F,0);
                    g.pose().scale(s,s,1F);
                    g.drawString(font,typing,0,0,0xFF8EA5B3,false);
                    g.pose().popPose();
                }
            }

            int listTop=my1+24,listBot=my2-3,viewH=Math.max(1,listBot-listTop);
            int pad=8,avatarCol=22;
            int bubbleW=Math.max(54,mx2-rx1-pad*2-avatarCol-8);
            int textW=bubbleW-14;
            var bubbles=new java.util.ArrayList<java.util.List<String>>(shown);
            int totalH=4;
            boolean showAttach=false;
            for (int i=0;i<shown;i++) {
                var m=all.get(i);
                if (m.batchStart() && !StarMail.batchTime(m.batch()).isEmpty()) totalH+=15;
                var lines=wrapText(Component.translatable(m.key()).getString(),textW);
                bubbles.add(lines);
                totalH+=10+lines.size()*10+16;
                if (m.attachment()) showAttach=true;
            }
            if (showAttach) totalH+=42;
            mailContentH=totalH;
            int maxScroll=Math.max(0,mailContentH-viewH);
            if (mailScroll>maxScroll) mailScroll=maxScroll;

            g.enableScissor(left+rx1+2,panelTop()+listTop,left+mx2-2,panelTop()+listBot);
            iconAreas.clip(left+rx1+2,panelTop()+listTop,left+mx2-2,panelTop()+listBot);
            int y=listTop+4-mailScroll;
            long now=System.currentTimeMillis();
            for (int i=0;i<shown;i++) {
                var m=all.get(i);
                if (m.batchStart()) {
                    String stamp=StarMail.batchTime(m.batch());
                    if (!stamp.isEmpty()) {
                        if (y+13>=listTop && y<=listBot) {
                            float ts=0.78F;
                            int tw=Math.round(font.width(stamp)*ts);
                            int cx=(rx1+mx2)/2;
                            int pillX=cx-tw/2-5,pillW=tw+10;
                            g.fill(pillX,y+1,pillX+pillW,y+12,0xAA102535);
                            g.pose().pushPose();
                            g.pose().translate(cx-tw/2F,y+3.2F,0);
                            g.pose().scale(ts,ts,1F);
                            g.drawString(font,stamp,0,0,0xFF8DA6B5,false);
                            g.pose().popPose();
                        }
                        y+=15;
                    }
                }
                var lines=bubbles.get(i);
                int bh=lines.size()*10+10;
                int rowH=10+bh;
                int offsetY=0;
                if (i==shown-1 && now-mailLastPopAt<240L) {
                    float t=1F-(now-mailLastPopAt)/240F;
                    offsetY=Math.round(t*6F);
                }
                int ax=rx1+pad,ay=y+offsetY;
                int bx=ax+avatarCol,by=ay+10;
                if (ay+rowH>=listTop && ay<=listBot) {
                    var bubble=mailBubble(mailSender,m,i);
                    int bubbleBorder=bubble.border;
                    g.fill(ax-1,ay,ax+17,ay+18,bubble.frame);
                    g.fill(ax,ay+1,ax+16,ay+17,0xFF0A1722);
                    g.blit(bubble.avatar,ax,ay+1,0,0,16,16,16,16);
                    var senderComp=Component.translatable(m.senderKey());
                    g.pose().pushPose();
                    g.pose().translate(bx,ay+1,0);
                    g.pose().scale(0.82F,0.82F,1F);
                    g.drawString(font,senderComp,0,0,m.revealsName() ? REVEAL_GOLD : bubble.name,false);
                    g.pose().popPose();
                    g.fill(bx,by,bx+bubbleW,by+bh,bubble.background);
                    g.hLine(bx,bx+bubbleW-1,by,bubbleBorder);
                    g.hLine(bx,bx+bubbleW-1,by+bh-1,bubbleBorder);
                    g.vLine(bx,by,by+bh-1,bubbleBorder);
                    g.vLine(bx+bubbleW-1,by,by+bh-1,bubbleBorder);
                    g.fill(bx,by,bx+2,by+bh,m.revealsName() ? REVEAL_GOLD : bubble.accent);
                    for (int li=0;li<lines.size();li++) {
                        g.drawString(font,lines.get(li),bx+7,by+5+li*10,WHITE,false);
                    }
                }
                y+=rowH+6;
            }
            if (showAttach) {
                int bx=rx1+pad+avatarCol,by=y,bh=34;
                if (by+bh>=listTop && by<=listBot) {
                    g.fill(bx,by,bx+bubbleW,by+bh,0xFF183142);
                    g.hLine(bx,bx+bubbleW-1,by,0xFFD8B878);
                    g.hLine(bx,bx+bubbleW-1,by+bh-1,0xFFD8B878);
                    g.vLine(bx,by,by+bh-1,0xFFD8B878);
                    g.vLine(bx+bubbleW-1,by,by+bh-1,0xFFD8B878);
                    ItemStack ringStack=new ItemStack(Wildlife.get(RiftRing.ID));
                    claimSlotX=bx+7;
                    claimSlotY=by+7;
                    slot(g,ringStack,claimSlotX,claimSlotY,0xFFD8B878);
                    if (mx>=claimSlotX && mx<claimSlotX+19 && my>=claimSlotY && my<claimSlotY+19 && my>=listTop && my<listBot)
                        hoverItem=ringStack;
                    g.drawString(font,ringStack.getHoverName(),bx+31,by+7,0xFFFFE9A8,false);
                    var sub=Component.translatable("mail.miststar.attachment_hint");
                    g.pose().pushPose();
                    g.pose().translate(bx+31,by+19,0);
                    g.pose().scale(0.82F,0.82F,1F);
                    g.drawString(font,sub,0,0,0xFF9AD9E8,false);
                    g.pose().popPose();
                    claimBtnW=42;
                    claimBtnH=18;
                    claimBtnX=bx+bubbleW-claimBtnW-7;
                    claimBtnY=by+8;
                    claimVisible=claimBtnY+claimBtnH>=listTop && claimBtnY<=listBot;
                    boolean chot=claimVisible && mx>=claimBtnX && mx<claimBtnX+claimBtnW && my>=claimBtnY && my<claimBtnY+claimBtnH;
                    g.fill(claimBtnX,claimBtnY,claimBtnX+claimBtnW,claimBtnY+claimBtnH,chot ? 0xFF337887 : 0xFF1E5263);
                    g.hLine(claimBtnX,claimBtnX+claimBtnW-1,claimBtnY,0xFFF0D088);
                    g.hLine(claimBtnX,claimBtnX+claimBtnW-1,claimBtnY+claimBtnH-1,0xFFF0D088);
                    g.vLine(claimBtnX,claimBtnY,claimBtnY+claimBtnH-1,0xFFF0D088);
                    g.vLine(claimBtnX+claimBtnW-1,claimBtnY,claimBtnY+claimBtnH-1,0xFFF0D088);
                    g.drawCenteredString(font,Component.translatable("mail.miststar.claim"),claimBtnX+claimBtnW/2,claimBtnY+5,WHITE);
                }
            }
            g.disableScissor();
            iconAreas.unclip();

            if (maxScroll>0) {
                int barX=mx2-5,barH=listBot-listTop;
                int thumbH=Math.max(14,barH*viewH/mailContentH);
                int thumbY=listTop+mailScroll*(barH-thumbH)/maxScroll;
                g.fill(barX,listTop,barX+2,listBot,0xFF1A3444);
                g.fill(barX,thumbY,barX+2,thumbY+thumbH,chatAccent);
            }
        }

        drawToolButtons(g,mx,my);
        int line=196+extra;
        boolean bhot=mx>=10-edge && mx<106-edge && my>=188+extra && my<212+extra;
        g.fill(10-edge,line-6,101-edge,line+12,bhot ? 0xFF28616C : 0xFF244254);
        g.drawCenteredString(font,text("back"),55-edge,line,accent);
        Component tip=mailTab==MailTab.PLAYERS?players.hint():contact!=null ? merchants.hint(contact)
                : Component.translatable("mail.miststar.footer_hint");
        g.drawString(font,tip,112-edge,line,DIM,false);
        if (!hoverItem.isEmpty()) {
            g.pose().pushPose();
            g.pose().translate(-left,-panelTop(),0);
            g.renderTooltip(font,hoverItem,mx+left,my+panelTop());
            g.pose().popPose();
        }
    }

    // 连续同色像素可在裁切后一次提交，保留原始曲线取整。
    private static final class GraphPixels {
        private final GuiGraphics g;
        private final int left,top,right,bottom;
        GraphPixels(GuiGraphics g,int left,int top,int right,int bottom) {
            this.g=g;
            this.left=left;
            this.top=top;
            this.right=right;
            this.bottom=bottom;
        }

        void rect(int x,int y,int endX,int endY,int color) {
            g.fill(x,y,endX,endY,color);
        }

        private void span(boolean horizontal,int start,int end,int fixed,int color) {
            if (horizontal) rect(start,fixed,end,fixed+1,color);
            else rect(fixed,start,fixed+1,end,color);
        }

        void edge(int x,int y,int tx,int ty,boolean curved,int color) {
            int dx=tx-x,dy=ty-y,n=Math.max(Math.abs(dx),Math.abs(dy));
            if (n==0) return;
            // 反推整数插值在副轴上的等值区间。超长连线仍按原来的 int 乘法逐点取样。
            if (!curved && n<=46340) {
                boolean horizontal=Math.abs(dx)==n;
                int major=horizontal?x:y,minor=horizontal?y:x;
                int delta=horizontal?dy:dx,m=Math.abs(delta);
                boolean forward=(horizontal?dx:dy)>0;
                int lo=horizontal?left:top,hi=horizontal?right:bottom;
                int min=horizontal?top:left,max=horizontal?bottom:right;
                int start=Math.max(0,forward?lo-major:major-hi+1);
                int end=Math.min(n,forward?hi-major:major-lo+1);
                for (int i=start;i<end;) {
                    int k=m*i/n;
                    // k=floor(m*i/n)，下段从 ceil((k+1)*n/m) 开始。终点 i=n 不绘制。
                    int next=m==0?end:Math.min(end,((k+1)*n-1)/m+1);
                    int fixed=delta<0?minor-k:minor+k;
                    if (fixed>=min && fixed<max) {
                        int from=forward?major+i:major-next+1;
                        int to=forward?major+next:major-i+1;
                        span(horizontal,from,to,fixed,color);
                    }
                    i=next;
                }
                return;
            }

            // 一级曲线的取整会重复或跳过像素，只合并严格相邻且不重叠的连续采样。
            boolean horizontal=Math.abs(dx)==n;
            int step=(horizontal?dx:dy)>0?1:-1;
            int first=0,last=0,fixed=0;
            boolean open=false;
            for (int i=0;i<n;i++) {
                double t=(double)i/n;
                int px=x+dx*i/n;
                int py=curved?y+(int)Math.round(dy*(t*t*(3-2*t)*.28+.72*t)):y+dy*i/n;
                if (px<left || px>=right || py<top || py>=bottom) continue;
                int a=horizontal?px:py,b=horizontal?py:px;
                if (open && (fixed!=b || a!=last+step)) {
                    span(horizontal,Math.min(first,last),Math.max(first,last)+1,fixed,color);
                    open=false;
                }
                if (!open) {
                    first=a;
                    fixed=b;
                    open=true;
                }
                last=a;
            }
            if (open) span(horizontal,Math.min(first,last),Math.max(first,last)+1,fixed,color);
        }
    }

    private void graphLines(GuiGraphics g,Point hoverPt,int ox,int oy) {
        int accent=pageColor(page);
        Node hover=hoverPt==null ? null : hoverPt.node;
        var c=chart();
        int vt=viewTop(),gl=graphLeft(),gr=graphRight(),bot=185+extra;
        var pixels=new GraphPixels(g,gl,vt,gr,bot);
        for (int y=vt+Math.floorMod(oy-vt,16);y<bot;y+=16)
            for (int x=gl+Math.floorMod(ox-gl+((oy-y)/16%2)*14,28);x<gr;x+=28)
                pixels.rect(x,y,x+1,y+1,0x60567886);
        // 仅在选中或悬停某群系时淡淡浮现其外框，常态保持纯粹星图质感
        if (!maps[page].key.equals("planet")) {
            for (var cl:c.clusters) {
                boolean act=cl.branch.key.equals(activeGroup) || (hoverPt!=null && cl.branch.key.equals(hoverPt.group));
                if (!act) continue;
                int x1=ox+(int)Math.round(cl.minX*c.zoom),x2=ox+(int)Math.round(cl.maxX*c.zoom);
                int y1=oy+(int)Math.round(cl.minY*c.zoom),y2=oy+(int)Math.round(cl.maxY*c.zoom);
                if (x2<gl || x1>gr || y2<vt || y1>bot) continue;
                g.fill(x1,y1,x2,y2,0x24245B73);
                int border=0x77000000|(accent&0xFFFFFF);
                g.hLine(x1,x2-1,y1,border);
                g.hLine(x1,x2-1,y2-1,border);
                g.vLine(x1,y1,y2-1,border);
                g.vLine(x2-1,y1,y2-1,border);
            }
        }
        // 纯斜线星图连线：先画常规连线，再画高亮连线
        for (int pass=0;pass<2;pass++) {
            for (var p:c.points) {
                var q=c.rowLinks.isEmpty()?p.parent:c.rowLinks.getOrDefault(p.node.key,p.parent);
                if (q==null) continue;
                boolean hotLine=hover==p.node || hover==q.node
                        || (p.group.equals(activeGroup) && p.depth<=1);
                if ((pass==1)!=hotLine) continue;
                int x=ox+(int)Math.round(q.x*c.zoom),y=oy+(int)Math.round(q.y*c.zoom);
                int tx=ox+(int)Math.round(p.x*c.zoom),ty=oy+(int)Math.round(p.y*c.zoom);
                int color=hotLine ? accent : locked(p.node)?0xff364955:0xff497788;
                if (Math.max(x,tx)<gl || Math.min(x,tx)>gr || Math.max(y,ty)<vt || Math.min(y,ty)>bot) continue;
                if (!mailOpen) pixels.edge(x,y,tx,ty,p.depth==1,color);
                if (c.zoom>.52) hex(g,(tx+x)/2,(ty+y)/2,2,color);
            }
        }
    }

    // 仅收集无文字、无角标的普通小节点。重叠时先交付上一组，保留原遮挡次序。
    private final Point[] smallNodes=new Point[32];

    private boolean overlapsSmall(Point p,int count,double gap) {
        for (int i=0;i<count;i++) {
            var q=smallNodes[i];
            if (Math.abs(p.x-q.x)<gap && Math.abs(p.y-q.y)<gap) return true;
        }
        return false;
    }

    @SuppressWarnings("deprecation")
    private void drawSmall(GuiGraphics g,GuiGraphics shapes,int ox,int oy,int count,boolean questions,float scale) {
        var base=g.pose().last().pose();
        var matrix=shapes.pose().last().pose();
        double zoom=chart().zoom;
        int accent=pageColor(page);
        shapes.drawManaged(()->{
            for (int i=0;i<count;i++) {
                var p=smallNodes[i];
                matrix.set(base).translate((float)(ox+p.x*zoom),(float)(oy+p.y*zoom),0).scale(scale,scale,1);
                if (questions) {
                    hex(shapes,0,0,14,0xff485560);
                    hex(shapes,0,0,13,0xff202932);
                } else badgeBase(shapes,p,false,false,14,accent);
            }
        });
        shapes.drawManaged(()->{
            for (int i=0;i<count;i++) {
                var p=smallNodes[i];
                matrix.set(base).translate((float)(ox+p.x*zoom),(float)(oy+p.y*zoom),0).scale(scale,scale,1);
                if (questions) shapes.drawString(font,"?",-questionHalf,-4,0xff98a5ad);
                else shapes.blit(speciesIcon(p.node),-8,-8,0,0,16,16,16,16);
            }
        });
    }

    @SuppressWarnings("deprecation")
    private void graph(GuiGraphics g,int mx,int my) {
        stepCamera();
        int accent=pageColor(page);
        Point hoverPt=pointAt(mx,my);
        Node hover=hoverPt==null ? null : hoverPt.node;
        var c=chart();
        int vt=viewTop(),gl=graphLeft(),gr=graphRight(),bot=185+extra;
        if (sidebarOpen) drawSidebar(g,mx,my);
        g.enableScissor(left+gl,panelTop()+vt,left+gr,panelTop()+bot);
        iconAreas.clip(left+gl,panelTop()+vt,left+gr,panelTop()+bot);
        int ox=(int)Math.round(graphMidX()+c.x),oy=(int)Math.round(midY()+c.y);
        // 底纹和连线合批，互不遮挡的小节点可按组绘制。独立画布保留外层托管状态
        var shapes=new GuiGraphics(minecraft,g.bufferSource());
        shapes.pose().last().pose().set(g.pose().last().pose());
        shapes.drawManaged(()->graphLines(shapes,hoverPt,ox,oy));
        // 先画普通节点，最后画一级群系与高亮/悬停节点保证文字不被遮挡
        float size=(float)Math.min(c.zoom*1.32,Math.max(.72,c.zoom));
        checkBadgeFont();
        boolean overview=c.zoom<.52;
        boolean machines=overview && MachineGuide.ROOTS.contains(maps[page].key);
        double gap=overview ? (Math.max(32,font.width("?")+8)*size+1)/c.zoom : 0;
        for (int pass=0;pass<2;pass++) {
            int count=0;
            boolean questions=false;
            for (var p:c.points) {
                boolean topPass=p.depth<=1 || p.node==hover || p.node.key.equals(highlightKey);
                if ((pass==1)!=topPass) continue;
                double x=ox+p.x*c.zoom,y=oy+p.y*c.zoom;
                if (x<gl-90 || x>gr+90 || y<vt-60 || y>bot+60) continue;
                boolean simple=overview && !topPass && !(machines && p.group.equals(activeGroup))
                        && !unreadBranches.contains(p.node) && !NpcDirectory.isRace(p.node.key);
                boolean question=simple && locked(p.node);
                if (simple && !question && !Wildlife.SPECIES.containsKey(p.node.key)) simple=false;
                if (count>0 && (!simple || questions!=question || count==smallNodes.length || overlapsSmall(p,count,gap))) {
                    drawSmall(g,shapes,ox,oy,count,questions,size);
                    count=0;
                }
                if (simple) {
                    questions=question;
                    smallNodes[count++]=p;
                    continue;
                }
                g.pose().pushPose();
                g.pose().translate(x,y,0);
                float scale=size;
                g.pose().scale(scale,scale,1);
                badge(g,shapes,p,p.node==hover,p.node.key.equals(highlightKey),scale);
                g.pose().popPose();
                if (unreadBranches.contains(p.node)) {
                    boolean small=scale<.48f;
                    int d=Math.max(2,Math.round((p.depth==0?14:p.depth==1?12:10)*scale));
                    int half=small?2:3;
                    atlasDot(g,(int)Math.round(x)+d-half,(int)Math.round(y)-d-half,small);
                }
            }
            if (count>0) drawSmall(g,shapes,ox,oy,count,questions,size);
        }
        g.disableScissor();
        iconAreas.unclip();
        drawToolButtons(g,mx,my);
        if (hoverPt!=null) drawHoverCard(g,hoverPt,mx,my);
        int line=196+extra;
        Component caption=text("pan");
        int available=(edge>32?189:223)+2*edge;
        float scale=Math.min(1f,available/(float)Math.max(1,font.width(caption)));
        g.pose().pushPose();
        g.pose().translate(12-edge,line+4*(1-scale),0);
        g.pose().scale(scale,scale,1);
        g.drawString(font,caption,0,0,DIM,false);
        g.pose().popPose();
        boolean hot=mx>=239+edge && mx<299+edge && my>=189+extra && my<209+extra;
        g.fill(239+edge,line-6,299+edge,line+12,hot?0xff28616c:0xff163c50);
        g.drawCenteredString(font,text("fit"),269+edge,line,accent);
        if (edge>32) g.drawString(font,Math.round(c.zoom*100)+"%",205+edge,line,DIM,false);
    }

    private void slot(GuiGraphics g, ItemStack stack, int x, int y, int border) {
        g.fill(x, y, x+19, y+19, border);
        g.fill(x+1, y+1, x+18, y+18, 0xFF091522);
        if (!stack.isEmpty()) {
            iconAreas.draw(g,stack,x+1,y+1);
            g.renderItemDecorations(font, stack, x+1, y+1);
        }
    }

    private boolean hasPages() { return selected!=null && selected.sheets.size()>1; }

    private int firstSheet() {
        return Math.clamp(sheet-4,0,Math.max(0,selected.sheets.size()-10));
    }

    private int stripLeft() { return 132-10*Math.min(10,selected.sheets.size()); }

    private int pageAt(double x) {
        if (x>=12 && x<31) return sheet-1;
        if (x>=277 && x<296) return sheet+1;
        int offset=(int)Math.floor((x-stripLeft())/20);
        return offset>=0 && offset<10 && firstSheet()+offset<selected.sheets.size() ? firstSheet()+offset : -1;
    }

    private void pageStrip(GuiGraphics g,int mx,int my,int accent) {
        int count=selected.sheets.size();
        int py=164+extra;
        int over=my>=py && my<py+22 ? pageAt(mx) : -1;
        g.fill(10,py,298,py+22,0xff081622);
        for (int i=firstSheet();i<Math.min(count,firstSheet()+10);i++) {
            int x=stripLeft()+(i-firstSheet())*20;
            if (i==sheet || i==over) {
                g.fill(x,py+1,x+19,py+21,i==sheet?0xff265165:0xff193a50);
                g.fill(x,py+19,x+19,py+21,i==sheet?accent:DIM);
            }
            var item=selected.sheets.get(i);
            if (i==0 && Wildlife.SPECIES.containsKey(item.key))
                g.blit(ResourceLocation.fromNamespaceAndPath("miststar","textures/gui/"+item.key+".png"),x+1,py+2,0,0,16,16,16,16);
            else icon(g,item,x+1,py+2);
            if (AtlasUnread.unread(item.key)) atlasDot(g,x+13,py+1,false);
        }
        for (int step:new int[]{-1,1}) {
            int x=step<0?12:277;
            boolean enabled=sheet+step>=0 && sheet+step<count;
            g.fill(x,py+2,x+19,py+20,!enabled?0xff101f2b:over==sheet+step?0xff316173:0xff1b3949);
            g.drawCenteredString(font,step<0?"‹":"›",x+9,py+7,enabled?accent:0xff526470);
        }
        g.drawCenteredString(font,(sheet+1)+" / "+count,254,py+7,WHITE);
        if (over>=0 && over<count) {
            var hint=text(over==0?"overview":selected.sheets.get(over).key);
            if (mx<31 || mx>=277) hint=text(mx<31?"prev_sheet":"next_sheet").append(" · ").append(hint);
            g.pose().pushPose();
            g.pose().translate(-left,-panelTop(),0);
            g.renderTooltip(font,hint,mx+left,my+panelTop());
            g.pose().popPose();
        }
    }

    private static boolean isCjkBreakable(char c) {
        return c >= 0x2E80 && c != '\u3000';
    }

    private static boolean isNoLineStart(char c) {
        return "。，、；：？！）》】」』”’·.,;:?!)]}%".indexOf(c) >= 0;
    }

    private static boolean isNoLineEnd(char c) {
        return "（《【「『“‘([".indexOf(c) >= 0;
    }

    java.util.List<String> wrapText(String text,int maxWidth) {
        var out=new java.util.ArrayList<String>();
        for (String para:text.split("\n",-1)) {
            if (para.isEmpty()) { out.add(""); continue; }
            var tokens=new java.util.ArrayList<String>();
            int i=0,n=para.length();
            while (i<n && para.charAt(i)=='\u3000') i++;
            if (i>0) tokens.add(para.substring(0,i));
            while (i<n) {
                char c=para.charAt(i);
                if (c==' ') {
                    int s=i;
                    while (i<n && para.charAt(i)==' ') i++;
                    tokens.add(para.substring(s,i));
                } else if (isCjkBreakable(c)) {
                    int s=i++;
                    if (isNoLineEnd(c) && i<n && para.charAt(i)!=' ') {
                        if (isCjkBreakable(para.charAt(i))) i++;
                        else while (i<n && para.charAt(i)!=' ' && !isCjkBreakable(para.charAt(i))) i++;
                    }
                    while (i<n && isNoLineStart(para.charAt(i))) i++;
                    tokens.add(para.substring(s,i));
                } else {
                    int s=i++;
                    while (i<n && para.charAt(i)!=' ' && !isCjkBreakable(para.charAt(i))) {
                        char nc=para.charAt(i++);
                        if (nc=='\u2014') break;
                    }
                    while (i<n && isNoLineStart(para.charAt(i))) i++;
                    tokens.add(para.substring(s,i));
                }
            }
            var cur=new StringBuilder();
            for (String tok:tokens) {
                boolean isSpace=tok.charAt(0)==' ';
                if (isSpace && cur.isEmpty()) continue;
                if (font.width(cur.toString()+tok)<=maxWidth) {
                    cur.append(tok);
                } else if (!cur.isEmpty()) {
                    out.add(cur.toString().stripTrailing());
                    cur.setLength(0);
                    if (!isSpace) {
                        if (font.width(tok)<=maxWidth) cur.append(tok);
                        else {
                            for (int k=0;k<tok.length();k++) {
                                String ch=String.valueOf(tok.charAt(k));
                                if (!cur.isEmpty() && font.width(cur+ch)>maxWidth) {
                                    out.add(cur.toString());
                                    cur.setLength(0);
                                }
                                cur.append(ch);
                            }
                        }
                    }
                } else {
                    for (int k=0;k<tok.length();k++) {
                        String ch=String.valueOf(tok.charAt(k));
                        if (!cur.isEmpty() && font.width(cur+ch)>maxWidth) {
                            out.add(cur.toString());
                            cur.setLength(0);
                        }
                        cur.append(ch);
                    }
                }
            }
            if (!cur.isEmpty()) out.add(cur.toString().stripTrailing());
        }
        return out;
    }

    private static int jarFinishAt(double x,double y) {
        if (y<58 || y>=77 || x<169 || x>=296) return -1;
        return Math.min(StasisJar.Metal.values().length-1,(int)((x-169)/18));
    }

    private static int jarModeAt(double x,double y,boolean hasReseal) {
        if (y<166 || y>=184) return -1;
        int count=hasReseal?3:2;
        int w=hasReseal?41:62,gap=hasReseal?2:3;
        for (int i=0;i<count;i++) {
            int bx=169+i*(w+gap);
            if (x>=bx && x<bx+w) return i;
        }
        return -1;
    }

    // 静滞罐页顶部并列展示全部七款罐身模型，点击即可切换对应配方
    private void jarStrip(GuiGraphics g,int mx,int my,int accent) {
        var metals=StasisJar.Metal.values();
        int over=jarFinishAt(mx,my);
        for (int i=0;i<metals.length;i++) {
            if (i==jarFinish) continue;
            int x=169+18*i;
            slot(g,new ItemStack(metals[i].ready.get()),x,58,i==over?WHITE:0xff36576a);
        }
        int ax=169+18*jarFinish;
        slot(g,new ItemStack(metals[jarFinish].ready.get()),ax,58,accent);
        int width=pinned?19:19*recipeTicks/80;
        g.fill(ax,78,ax+width,80,pinned?WHITE:accent);
        if (over>=0) {
            var stack=new ItemStack(metals[over].ready.get());
            var tip=new java.util.ArrayList<>(getTooltipFromItem(minecraft,stack));
            tip.add(text(pinned && over==jarFinish?"gear_resume":"gear_hold").withStyle(net.minecraft.ChatFormatting.AQUA));
            g.pose().pushPose();
            g.pose().translate(-left,-panelTop(),0);
            g.renderComponentTooltip(font,tip,mx+left,my+panelTop());
            g.pose().popPose();
        }
    }

    // 静滞罐配方底部切换制罐、重封与换罐示意
    private void jarModeStrip(GuiGraphics g,boolean hasReseal,int mx,int my,int accent) {
        String[] labels=hasReseal?new String[]{"jar_craft","jar_reseal","jar_transfer"}:new String[]{"jar_craft","jar_transfer"};
        int w=hasReseal?41:62,gap=hasReseal?2:3;
        int over=jarModeAt(mx,my,hasReseal);
        for (int i=0;i<labels.length;i++) {
            int bx=169+i*(w+gap);
            boolean active=i==recipePart;
            g.fill(bx,166,bx+w,184,active?0xff245265:i==over?0xff1b3e50:0xff102636);
            int border=active?accent:i==over?WHITE:0xff36576a;
            g.hLine(bx,bx+w-1,166,border);
            g.hLine(bx,bx+w-1,183,border);
            g.vLine(bx,166,183,border);
            g.vLine(bx+w-1,166,183,border);
            g.drawCenteredString(font,text(labels[i]),bx+w/2,171,active?accent:WHITE);
        }
    }

    private void ensurePartVisible(int index,int total) {
        if (total<=5) { partOffset=0; return; }
        if (index<partOffset) partOffset=index;
        else if (index>=partOffset+5) partOffset=index-4;
        partOffset=Math.clamp(partOffset,0,total-5);
    }

    private int partHitAt(double x,double y,int count) {
        if (y<59 || y>=78) return -1;
        if (count<=5) {
            double dx=x-(230-11*count);
            return dx>=0 && dx<22*count && dx%22<19?(int)(dx/22):-1;
        }
        if (x>=168 && x<179) return -2;
        if (x>=283 && x<294) return -3;
        double dx=x-181;
        if (dx>=0 && dx<100 && dx%20<19) {
            int idx=partOffset+(int)(dx/20);
            return idx<count?idx:-1;
        }
        return -1;
    }

    private static ResourceLocation recipeId(String key) {
        return key.contains(":") ? ResourceLocation.parse(key) : ResourceLocation.fromNamespaceAndPath("miststar",key);
    }

    private ItemStack recipeIcon(String key) {
        var id=recipeId(key);
        if (minecraft.level!=null) {
            var holder=minecraft.level.getRecipeManager().byKey(id);
            if (holder.isPresent()) {
                var out=holder.get().value().getResultItem(minecraft.level.registryAccess());
                if (!out.isEmpty()) return out;
            }
        }
        return new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id));
    }

    private record RecipeTarget(Link link,int part,int finish) {}
    private record Product(ItemStack stack,RecipeTarget target) {}
    private java.util.Map<net.minecraft.world.item.Item,java.util.List<Product>> products;
    private java.util.Collection<?> indexedRecipes;

    // 只索引终端实际列出的配方，客户端收到新配方表后重新取成品
    private void indexProducts() {
        var manager=minecraft.level.getRecipeManager();
        var source=manager.getRecipes();
        if (indexedRecipes==source) return;
        products=new java.util.HashMap<>();
        // 不同植物的晾晒附页共用标题键，按各自所属词条保留实际产物
        for (int p=0;p<charts.length;p++) for (var point:charts[p].points) {
            var entry=point.node;
            for (int s=0;s<entry.sheets.size();s++) {
                var node=entry.sheets.get(s);
                if (node.recipe==null || StasisJar.ID.equals(node.key)) continue;
                var parts=Survey.recipePages(node.key);
                var link=new Link(p,entry,s);
                for (int i=0;i<(parts==null?1:parts.size());i++) {
                    var holder=manager.byKey(recipeId(parts==null?node.recipe:parts.get(i)));
                    if (holder.isEmpty()) continue;
                    var out=holder.get().value().getResultItem(minecraft.level.registryAccess());
                    if (out.isEmpty()) continue;
                    var target=new RecipeTarget(link,parts==null?-1:i,0);
                    products.computeIfAbsent(out.getItem(),k->new java.util.ArrayList<>()).add(new Product(out,target));
                }
            }
        }
        indexedRecipes=source;
    }

    private RecipeTarget itemDestination(ItemStack stack) {
        var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id.getNamespace().equals("miststar")) {
            if (SeaFishing.BAITS.contains(id.getPath())) {
                var destination=destinations.get(id.getPath());
                if (destination!=null) return new RecipeTarget(destination,-1,0);
            }
            if (AtlasTree.FISHING_ITEMS.contains(id.getPath())) {
                var destination=destinations.get("fishing");
                if (destination!=null) return new RecipeTarget(destination,-1,0);
            }
            if (ExpeditionGuide.gate(id.getPath())!=null || id.getPath().startsWith("feast_") || id.getPath().startsWith("kitchen_")) {
                var direct=destinations.get(id.getPath());
                if (direct!=null) return new RecipeTarget(direct,-1,0);
            }
            String family=MachineGuide.source(id.getPath());
            if (!family.isEmpty()) {
                var destination=destinations.get(family);
                return destination==null?null:new RecipeTarget(destination,MachineGuide.models(family).indexOf(id.getPath()),0);
            }
        }
        var metal=StasisJar.metal(stack);
        if (metal!=null) {
            int mode=stack.is(metal.filled.get()) ? (metal==StasisJar.Metal.NETHERITE?1:2)
                    : stack.is(metal.spent.get()) && metal!=StasisJar.Metal.NETHERITE ? 1 : 0;
            return new RecipeTarget(destinations.get(StasisJar.ID),mode,metal.ordinal());
        }
        var exact=destinations.get(id.getPath());
        if (exact!=null && !locked(exact.entry)) {
            var node=exact.entry.sheets.get(exact.sheet);
            if (Survey.recipePages(node.key)==null
                    && (id.getNamespace().equals("miststar") || node.icon!=null && stack.is(node.icon.asItem())))
                return new RecipeTarget(exact,-1,0);
        }
        indexProducts();
        for (var product:products.getOrDefault(stack.getItem(),java.util.List.of())) {
            if (!locked(product.target.link.entry) && ItemStack.isSameItemSameComponents(product.stack,stack))
                return product.target;
        }
        if (id.getNamespace().equals("miststar")) for (var field:Survey.CULTIVARS) {
            if (!id.getPath().equals(field.seed()) && !id.getPath().equals(field.sample())) continue;
            var page=destinations.get(field.entry());
            if (page!=null && !locked(page.entry)) return new RecipeTarget(page,-1,0);
        }
        var source=destinations.get(MineralGuide.source(id));
        if (source==null || locked(source.entry)) source=destinations.get(Survey.source(id));
        if (source==null || locked(source.entry)) return null;
        for (int i=1;i<source.entry.sheets.size();i++) {
            var sub=source.entry.sheets.get(i);
            if (sub.recipe==null && (sub.icon!=null && stack.is(sub.icon.asItem())
                    || sub.key.equals("coins") && Wallet.isCoin(stack.getItem())))
                return new RecipeTarget(new Link(source.page,source.entry,i),-1,0);
        }
        return new RecipeTarget(source,-1,0);
    }

    private RecipeTarget recipeTarget(ItemStack stack) {
        if (stack.isEmpty()) return null;
        var target=itemDestination(stack);
        if (target==null || locked(target.link.entry)) return null;
        if (target.link.entry==selected && target.link.sheet==sheet
                && (target.part<0 || target.part==recipePart && target.finish==jarFinish)) return null;
        return target;
    }

    private static int recipeX(int i) { return i==9 ? 266 : 174+i%3*20; }
    private static int recipeY(int i) { return i==9 ? 109 : 89+i/3*20; }

    // 命中沿用上一帧真正画出的材料，轮换边界不重新取样
    private int recipeSlotAt(double x,double y) {
        if (displayedRecipe!=selected.sheets.get(sheet) || displayedPart!=recipePart || displayedFinish!=jarFinish) return -1;
        for (int i=0;i<recipeSlots.length;i++) {
            int sx=recipeX(i),sy=recipeY(i);
            if (x>=sx && x<sx+19 && y>=sy && y<sy+19) return i;
        }
        return -1;
    }

    private Component recipeLabel(String key) {
        if (net.minecraft.client.resources.language.I18n.exists("atlas.miststar."+key)) return text(key);
        var stack=recipeIcon(key);
        return stack.isEmpty() ? Component.literal(key) : stack.getHoverName();
    }

    private void partStrip(GuiGraphics g,java.util.List<String> parts,int activeIndex,int mx,int my,int accent) {
        int count=parts.size();
        partOffset=count<=5 ? 0 : Math.clamp(partOffset,0,count-5);
        int over=partHitAt(mx,my,count);
        if (count<=5) {
            for (int i=0;i<count;i++) {
                int x=230-11*count+22*i;
                slot(g,recipeIcon(parts.get(i)),x,59,i==activeIndex?accent:i==over?WHITE:0xff36576a);
                if (i==activeIndex) {
                    int width=pinned?19:19*recipeTicks/80;
                    g.fill(x,79,x+width,81,pinned?WHITE:accent);
                }
            }
        } else {
            boolean canL=partOffset>0,canR=partOffset+5<count;
            g.fill(168,59,179,78,over==-2 && canL ? 0xff214658 : 0xff102636);
            g.drawCenteredString(font,"<",174,65,canL ? (over==-2 ? WHITE : accent) : 0xff495f6b);
            g.fill(283,59,294,78,over==-3 && canR ? 0xff214658 : 0xff102636);
            g.drawCenteredString(font,">",289,65,canR ? (over==-3 ? WHITE : accent) : 0xff495f6b);
            for (int k=0;k<5 && partOffset+k<count;k++) {
                int i=partOffset+k;
                int x=181+k*20;
                slot(g,recipeIcon(parts.get(i)),x,59,i==activeIndex?accent:i==over?WHITE:0xff36576a);
                if (i==activeIndex) {
                    int width=pinned?19:19*recipeTicks/80;
                    g.fill(x,79,x+width,81,pinned?WHITE:accent);
                }
            }
        }
        if (over>=0) {
            var hint=text(pinned && over==activeIndex?"gear_resume":"gear_hold").withStyle(net.minecraft.ChatFormatting.AQUA);
            g.pose().pushPose();
            g.pose().translate(-left,-panelTop(),0);
            g.renderComponentTooltip(font,java.util.List.of(recipeLabel(parts.get(over)),hint),mx+left,my+panelTop());
            g.pose().popPose();
        }
    }

    private final CityAtlasPortrait changming=new CityAtlasPortrait();
    private final CityPortrait portraits=new CityPortrait();
    private boolean changmingPage() { return selected!=null && CityAtlas.CHANGMING.equals(selected.key); }
    private boolean characterPage() { return selected!=null && CityAtlas.CHARACTERS.contains(selected.key); }
    private boolean directoryPage() {
        return selected!=null && !characterPage() && (selected.key.equals(NpcDirectory.RACES)
                || selected.key.equals("lunar_sites") || LunarJournal.site(selected.key)
                || CityAtlas.ENTRIES.containsKey(selected.key));
    }

    private Node district() {
        if (selected.children.length!=0) return selected;
        if (LunarJournal.site(selected.key)) return destinations.get("lunar_sites").entry;
        return destinations.get(CityAtlas.ENTRIES.get(selected.key).parent()).entry;
    }

    private Link districtTarget(double x,double y) {
        var group=district();
        if (x>=179 && x<296 && y>=59 && y<74) return destinations.get(group.key);
        if (x<185 || x>=290 || y<76 || y>=160) return null;
        int i=group.key.equals(NpcDirectory.RACES) ? (int)((y-76)/21) : (int)((y-76)/21)*5+(int)((x-185)/21);
        return i<group.children.length ? destinations.get(group.children[i].key):null;
    }

    private void districtLabel(GuiGraphics g,Component name,int y,int color) {
        float scale=Math.min(1,108f/Math.max(1,font.width(name)));
        g.pose().pushPose();
        g.pose().translate(237,y,0);
        g.pose().scale(scale,scale,1);
        g.drawCenteredString(font,name,0,0,color);
        g.pose().popPose();
    }

    // 记录按城区归档，选中建筑后仍能从同一列回到上级或查阅已发现的邻项
    private void drawDistrict(GuiGraphics g,int mx,int my,int accent) {
        var group=district();
        var hover=districtTarget(mx,my);
        g.fill(179,59,296,183,0xff0c1c28);
        g.fill(179,59,296,74,0xff23475b);
        districtLabel(g,text(group.key),62,hover!=null && hover.entry==group?WHITE:accent);
        int count=0;
        boolean races=group.key.equals(NpcDirectory.RACES);
        for (int i=0;i<group.children.length;i++) {
            var site=group.children[i];
            int x=races?185:185+i%5*21,y=races?76+i*21:76+i/5*21;
            int width=races?105:20;
            boolean dark=locked(site);
            g.fill(x,y,x+width,y+20,hover!=null && hover.entry==site?WHITE:site==selected?accent:0xff335369);
            g.fill(x+1,y+1,x+width-1,y+19,dark?0xff18242d:0xff162f43);
            if (races) g.drawString(font,text(site.key),x+24,y+6,dark?DIM:WHITE,false);
            if (dark) g.drawCenteredString(font,"?",x+10,y+6,DIM);
            else {
                icon(g,site,x+2,y+2);
                count++;
            }
            if (unreadBranches.contains(site)) atlasDot(g,x+14,y,false);
        }
        if (hover==null) {
            districtLabel(g,Component.translatable("pda.miststar.site_count",count,group.children.length),166,accent);
        } else {
            districtLabel(g,text(hover.key()),161,WHITE);
            if (locked(hover.entry)) districtLabel(g,unlockHint(hover.entry),172,DIM);
        }
    }

    private void detailTitle(GuiGraphics g,Component title,int y,int color,boolean withRecipe) {
        float scale=Math.min(1f,(withRecipe?128f:252f)/Math.max(1,font.width(title)));
        g.pose().pushPose();
        g.pose().translate(39,y+4*(1-scale),0);
        g.pose().scale(scale,scale,1);
        g.drawString(font,title,0,0,color,false);
        g.pose().popPose();
    }

    private void detail(GuiGraphics g, int mx, int my) {
        int accent = pageColor(page);
        var current=selected.sheets.get(sheet);
        boolean paged=hasPages();
        boolean model=hasPreview();
        boolean district=directoryPage();
        var skyPlate=!model && !district && sheet==0 && current.recipe==null && !locked(selected)
                ? preview.skyPlate(current.key) : null;
        String plate=switch (current.key) {
            case Forgewire.ID -> "forgewire_vine";
            case "cloud_bloom_flower" -> "cloud_bloom_indigo_planter";
            case DawnMist.ID -> "dawn_mist_dew";
            default -> null;
        };
        int iconY=paged?60:64;
        if (plate!=null)
            g.blit(ResourceLocation.fromNamespaceAndPath("miststar","textures/gui/field/"+plate+".png"),17,iconY,0,0,16,16,16,16);
        else if (current.key.equals("leafback"))
            g.blit(ResourceLocation.fromNamespaceAndPath("miststar","textures/gui/leafback.png"),17,iconY,0,0,16,16,16,16);
        else if (MachineGuide.machine(current.key))
            iconAreas.draw(g,PdaMachinePreview.sample(current.key,recipePart),17,iconY);
        else icon(g,current,17,iconY);
        var title=text(current.key);
        if (sheet>0) {
            detailTitle(g,text(selected.key),58,DIM,current.recipe!=null);
            detailTitle(g,title,69,accent,current.recipe!=null);
        } else detailTitle(g,title,paged?64:68,accent,current.recipe!=null || district || machinePreview() || MineralGuide.ENTRIES.containsKey(current.key)
                || AlloyGuide.KEYS.contains(current.key));
        int wrap=machinePreview()?144:model || district || skyPlate!=null ? 155 : current.recipe==null ? 267 : 144;
        var bodyText=text(current.key+".desc");
        var description=bodyText.getString().replaceAll("(?m)^(?=\\S)","　　");
        var lines=wrapText(description,wrap);
        int visible=(paged?9:10)+extra/9;
        int textY=paged?81:89;
        scroll=Math.clamp(scroll,0,Math.max(0,lines.size()-visible));
        for (int i=0;i<visible && i+scroll<lines.size();i++)
            g.drawString(font,lines.get(i+scroll),18,textY+i*9,WHITE,false);
        if (lines.size()>visible) {
            int x=21+wrap;
            int height=visible*9;
            g.fill(x,textY,x+2,textY+height,0xff284455);
            g.fill(x,textY+scroll*height/lines.size(),x+2,textY+(scroll+visible)*height/lines.size(),accent);
        }
        int pt=panelTop();
        if (xiPage()) xiRelics.draw(g,left,pt);
        else if (barkPage()) barkStudy.draw(g,left,pt);
        else if (district) drawDistrict(g,mx,my,accent);
        else if (changmingPage()) changming.draw(g,left,pt);
        else if (characterPage()) portraits.draw(g,left,pt,current.key);
        else if (machinePreview()) machines.draw(g,current.key,recipePart,left,pt,iconAreas);
        else if (model) preview.draw(g,current.key,left,pt,iconAreas);
        else if (skyPlate!=null) Specimen.drawSkyPlate(g,skyPlate);
        if (paged) pageStrip(g,mx,my,accent);
        drawToolButtons(g,mx,my);
        int barY=190+extra;
        g.fill(10, barY, 101, barY+19, 0xFF244254);
        g.drawCenteredString(font, text("back"), 55, barY+6, accent);
        var link=related();
        if (link!=null) {
            boolean many=links.size()>1;
            boolean hover=mx>=(many?126:108) && mx<(many?280:298) && my>=barY && my<barY+19;
            boolean blocked=locked(link.entry);
            g.fill(108,barY,298,barY+19,blocked ? 0xff25333d : hover ? 0xff28616c : 0xff164248);
            var label=text(blocked ? "related_locked" : "related").append(text(link.key()));
            if (many) {
                label.append(" "+(linkIndex+1)+"/"+links.size());
                g.drawCenteredString(font,"<",117,barY+6,accent);
                g.drawCenteredString(font,">",289,barY+6,accent);
            }
            boolean unread=!blocked && AtlasUnread.unread(link.key());
            if (unread) drawUnreadDot(g,many?272:290,barY+2);
            float scale=Math.min(1f,((many?150f:186f)-(unread?8:0))/font.width(label));
            g.pose().pushPose();
            g.pose().translate(unread?199:203,barY+10-4*scale,0);
            g.pose().scale(scale,scale,1);
            g.drawCenteredString(font,label,0,0,blocked ? DIM : accent);
            g.pose().popPose();
        }
        if (MachineGuide.machine(current.key))
            PdaMachinePreview.controls(g,font,current.key,recipePart,pinned,mx,my,accent,iconAreas);
        if (current.recipe == null || machinePreview()) return;

        // 用当前世界同步的配方显示实际材料、替代选项和产出数量
        boolean jarPage=StasisJar.ID.equals(current.key);
        var parts=recipeParts(current.key);
        if (parts!=null && recipePart>=parts.size()) recipePart=0;
        readingRecipe=parts!=null && mx>=168 && mx<298 && my>=56 && my<(jarPage?186:171);
        if (jarPage) {
            var material=StasisJar.Metal.values()[jarFinish];
            jarModeStrip(g,material!=StasisJar.Metal.NETHERITE,mx,my,accent);
        } else if (parts!=null) partStrip(g,parts,recipePart,mx,my,accent);
        var recipeKey=MachineGuide.machine(current.key)?MachineGuide.models(current.key).get(recipePart)
                :parts==null?current.recipe:parts.get(recipePart);
        displayedRecipe=null;
        ItemStack output;
        boolean bundled=current.key.equals("machine_bundle_pipe");
        var order=ExpeditionGuide.order(recipeKey);
        var meal=CuisineGuide.find(recipeKey);
        if (ExpeditionGuide.structure(current.key)) {
            boolean hover=mx>=172 && mx<298 && my>=151 && my<168;
            g.fill(172,151,298,168,hover?0xff235163:0xff153644);
            g.drawCenteredString(font,Component.translatable("pda.miststar.build_plan"),235,155,hover?WHITE:accent);
        }
        if (meal!=null) {
            System.arraycopy(meal.slots(),0,recipeSlots,0,10);
            output=recipeSlots[9];
            g.drawCenteredString(font,meal.time(),235,73,accent);
            g.drawCenteredString(font,meal.water(),235,154,DIM);
        } else if (order!=null) {
            java.util.Arrays.fill(recipeSlots,ItemStack.EMPTY);
            var recipe=order.recipe();
            for (int i=0;i<recipe.inputs().size();i++) recipeSlots[i]=recipe.inputs().get(i);
            output=recipe.result();
            var name=Rocket.get(order.machine()).getDescription();
            float size=Math.min(1f,122f/Math.max(1,font.width(name)));
            g.pose().pushPose();
            g.pose().translate(235,73,0);
            g.pose().scale(size,size,1);
            g.drawCenteredString(font,name,0,0,accent);
            g.pose().popPose();
        } else if (bundled) {
            // 展示专机的一种装配示例，输入来自成品本身，不套用工作台配方
            output=PdaMachinePreview.sample(current.key,recipePart);
            java.util.Arrays.fill(recipeSlots,ItemStack.EMPTY);
            var pipes=BundleParts.split(output);
            for (int i=0;i<pipes.size();i++) recipeSlots[i/2*3+i%2]=pipes.get(i);
            recipeSlots[5]=PdaMachinePreview.sample("machine_pipe_assembler",recipePart==6?2:recipePart);
            g.drawCenteredString(font,Component.translatable("pda.miststar.pipe_example"),235,74,DIM);
        } else if (jarPage && "stasis_transfer".equals(recipeKey)) {
            var metals=StasisJar.Metal.values();
            var target=metals[jarFinish];
            var source=metals[(jarFinish+1+(minecraft.player.tickCount/35)%(metals.length-1))%metals.length];
            var empty=target!=StasisJar.Metal.NETHERITE && (minecraft.player.tickCount/35)%2==1
                    ? new ItemStack(target.spent.get()) : new ItemStack(target.ready.get());
            java.util.Arrays.fill(recipeSlots,ItemStack.EMPTY);
            recipeSlots[0]=new ItemStack(source.filled.get());
            recipeSlots[1]=empty;
            output=new ItemStack(target.filled.get());
        } else {
            var holder = minecraft.level.getRecipeManager().byKey(recipeId(recipeKey));
            if (holder.isEmpty()) {
                g.drawWordWrap(font, text("missing"), 176, 99, 114, DIM);
                if (jarPage) jarStrip(g,mx,my,accent);
                return;
            }
            var recipe = holder.get().value();
            int cols = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : 3;
            var ingredients = recipe.getIngredients();
            if (recipe instanceof IndustrialRecipe work) {
                var key=work.line().isEmpty()?"machine_"+work.kind():"factory_"+work.line();
                var name=text(key);
                float scale=Math.min(1f,120f/Math.max(1,font.width(name)));
                g.pose().pushPose();
                g.pose().translate(235,73,0);
                g.pose().scale(scale,scale,1);
                g.drawCenteredString(font,name,0,0,accent);
                g.pose().popPose();
            } else if (parts==null)
                g.drawString(font, text(recipe instanceof net.minecraft.world.item.crafting.AbstractCookingRecipe ? "heat" : recipe instanceof ShapedRecipe ? "shaped" : "mix"), 174, 69, DIM, false);
            for (int i = 0; i < 9; i++) {
                int index = i/3*cols+i%3;
                var stack = ItemStack.EMPTY;
                if (i%3 < cols && index < ingredients.size()) {
                    var choices = PlanetEcology.guideChoices(minecraft.level,ingredients.get(index).getItems());
                    if (choices.length > 0) stack = choices[(minecraft.player.tickCount/35) % choices.length];
                    if (recipe instanceof IndustrialRecipe work && !stack.isEmpty())
                        stack=stack.copyWithCount(index==0?work.firstCount():work.secondCount());
                    if (index==0 && Whiplash.DISC.equals(current.key)) {
                        for (var choice:choices) if (choice.is(Wildlife.get(Whiplash.DISC))) {
                            stack=choice;
                            break;
                        }
                    }
                }
                recipeSlots[i]=stack;
            }
            output = recipe.getResultItem(minecraft.level.registryAccess());
        }
        recipeSlots[9]=output;
        displayedRecipe=current;
        displayedPart=recipePart;
        displayedFinish=jarFinish;
        int hit=recipeSlotAt(mx,my);
        var tooltip=hit<0?ItemStack.EMPTY:recipeSlots[hit];
        var destination=recipeTarget(tooltip);
        for (int i=0;i<recipeSlots.length;i++) {
            if (bundled && recipeSlots[i].isEmpty()) continue;
            slot(g,recipeSlots[i],recipeX(i),recipeY(i),i==hit && destination!=null ? WHITE : i==9 ? accent : 0xFF36576A);
        }
        g.fill(240, 117, 253, 120, accent);
        for (int i = 0; i < 6; i++) g.fill(250+i, 113+i, 251+i, 124-i, accent);
        g.drawCenteredString(font, text("output"), 275, 137, accent);
        if (parts!=null) {
            var caption=Survey.MULTI_RECIPES.containsKey(current.key)
                    ? recipeLabel(recipeKey).getString() : output.getHoverName().getString();
            var name=wrapText(caption,116);
            // Leave space below the third row and above the jar mode buttons.
            float scale=Math.min(1f,(jarPage?14f:18f)/(9*Math.max(1,name.size())));
            g.pose().pushPose();
            g.pose().translate(230,(jarPage?157:160)-name.size()*4.5f*scale,0);
            g.pose().scale(scale,scale,1);
            for (int i=0;i<name.size();i++) g.drawCenteredString(font,name.get(i),0,i*9,WHITE);
            g.pose().popPose();
        }
        if (jarPage) jarStrip(g,mx,my,accent);
        if (!tooltip.isEmpty()) {
            g.pose().pushPose();
            g.pose().translate(-left, -panelTop(), 0);
            if (destination==null) g.renderTooltip(font,tooltip,mx+left,my+panelTop());
            else {
                var tip=new java.util.ArrayList<>(getTooltipFromItem(minecraft,tooltip));
                tip.add(text("click_detail").append(" · ").append(text(destination.link.key()))
                        .withStyle(net.minecraft.ChatFormatting.AQUA));
                g.renderComponentTooltip(font,tip,mx+left,my+panelTop());
            }
            g.pose().popPose();
        }
    }

    // 设置页保留星图、信箱和详情的当前位置，隐藏搜索框，避免输入落在后面的页面
    private void toggleSettings() {
        if (!settingsOpen) restoreSearchFocus=searchBox!=null && searchBox.isFocused();
        settingsOpen=!settingsOpen;
        settingFocus=-1;
        pressing=false;
        syncSearchBox();
        if (!settingsOpen && restoreSearchFocus && searchBox!=null && searchBox.visible) {
            setFocused(searchBox);
            searchBox.setFocused(true);
        }
        playMailTick();
    }

    private record Setting(String name,String hint,java.util.function.BooleanSupplier enabled,Runnable toggle) {}
    private static final Setting[] SETTINGS={
            new Setting("pda.miststar.biome","pda.miststar.environment_hint",()->Miststar.BIOME_HUD.get(),BiomeHud::toggle),
            new Setting("pda.miststar.disable_model_animations","pda.miststar.animations_hint",
                    ()->!ModelPreferences.animated(),ModelPreferences::toggle),
            new Setting("pda.miststar.disable_transparent_pipes","pda.miststar.pipes_hint",
                    ModelPreferences::opaquePipes,ModelPreferences::togglePipes),
            new Setting("pda.miststar.simple_machines","pda.miststar.simple_machines_hint",
                    ModelPreferences::simpleMachines,ModelPreferences::toggleMachines)
    };

    private void chooseSetting(int slot) {
        if (slot==SETTINGS.length) {
            toggleSettings();
            return;
        }
        SETTINGS[slot].toggle.run();
        playMailTick();
    }

    private int gearX() {return 282+edge;}
    private int readAllX() { return gearX()-20; }
    private boolean overReadAll(double x,double y) {
        return !mailOpen && !settingsOpen && x>=readAllX() && x<readAllX()+18 && y>=3 && y<21;
    }

    private void drawReadAll(GuiGraphics g,int mx,int my) {
        int x=readAllX();
        boolean enabled=AtlasUnread.any(),hot=overReadAll(mx,my);
        int tint=enabled?(hot?WHITE:COLORS[1]):0xFF658494;
        int frame=enabled?(hot?0xFFBFE9EE:0xFF4F879A):0xFF425E6D;
        int line=enabled?(hot?0xFF8CD3DC:0xFF3E6F82):0xFF354F5D;
        int bg=enabled?(hot?0xFF287879:0xFF153444):0xFF102735;
        g.fill(x,3,x+18,21,enabled && hot?tint:0xFF2E566A);
        g.fill(x+1,4,x+17,20,bg);
        // 清单卡 + 右下锐利对勾，与设置齿轮保持同样的像素质感与层次
        g.fill(x+3,6,x+12,18,frame);
        g.fill(x+4,7,x+11,17,enabled?0xFF0C2230:0xFF0A1B26);
        g.fill(x+5,9,x+10,10,line);
        g.fill(x+5,11,x+10,12,line);
        g.fill(x+5,13,x+8,14,line);
        g.fill(x+8,14,x+13,18,bg);
        g.fill(x+8,14,x+9,16,tint);
        g.fill(x+9,15,x+10,17,tint);
        g.fill(x+10,16,x+11,18,tint);
        g.fill(x+11,15,x+12,17,tint);
        g.fill(x+12,14,x+13,16,tint);
        g.fill(x+13,13,x+14,15,tint);
        g.fill(x+14,12,x+15,14,tint);
        g.fill(x+15,11,x+16,13,tint);
        if (enabled) drawUnreadDot(g,x+11,4);
    }

    private boolean overGear(double x,double y) {
        return x>=gearX() && x<gearX()+18 && y>=3 && y<21;
    }

    private void drawGear(GuiGraphics g,int mx,int my) {
        int x=gearX();
        boolean hot=overGear(mx,my);
        int tint=hot?WHITE:COLORS[1];
        g.fill(x,3,x+18,21,hot || settingsOpen?tint:0xFF2E566A);
        g.fill(x+1,4,x+17,20,hot?0xFF287879:settingsOpen?0xFF185353:0xFF153444);
        // 八枚轮齿和中空轴孔用整数像素绘制
        g.fill(x+7,5,x+11,19,tint);
        g.fill(x+2,10,x+16,14,tint);
        g.fill(x+4,8,x+14,16,tint);
        g.fill(x+5,7,x+13,17,tint);
        for (int dx=3;dx<=12;dx+=9) {
            g.fill(x+dx,6,x+dx+3,9,tint);
            g.fill(x+dx,15,x+dx+3,18,tint);
        }
        g.fill(x+6,10,x+12,14,0xFF091724);
        g.fill(x+7,9,x+11,15,0xFF091724);
        g.fill(x+8,11,x+10,13,COLORS[1]);
    }

    private static final int SETTING_STEP=38,SETTING_HEIGHT=35;
    private int settingsY() { return 29+extra/2; }
    private int settingTop(int row) { return settingsY()+14+SETTING_STEP*row; }
    private int backTop() { return settingTop(SETTINGS.length)+1; }

    private int settingAt(double x,double y) {
        if (x>=24 && x<284) for (int i=0;i<SETTINGS.length;i++) {
            int top=settingTop(i);
            if (y>=top && y<top+SETTING_HEIGHT) return i;
        }
        return x>=100 && x<208 && y>=backTop() && y<backTop()+20 ? SETTINGS.length : -1;
    }

    private void drawSettings(GuiGraphics g,int mx,int my) {
        int hover=settingAt(mx,my);
        g.drawCenteredString(font,Component.translatable("pda.miststar.settings"),154,settingsY(),COLORS[1]);
        for (int i=0;i<SETTINGS.length;i++) {
            int top=settingTop(i);
            var setting=SETTINGS[i];
            boolean on=setting.enabled.getAsBoolean();
            int accent=on?COLORS[1]:DIM;
            g.fill(24,top,284,top+SETTING_HEIGHT,hover==i?0xFF214A5E:0xFF132E3F);
            g.fill(24,top,26,top+SETTING_HEIGHT,hover==i?WHITE:accent);
            if (settingFocus==i) g.renderOutline(24,top,260,SETTING_HEIGHT,WHITE);
            var name=Component.translatable(setting.name);
            var hint=Component.translatable(setting.hint);
            g.drawString(font,name,35,top+4,WHITE,false);
            g.drawWordWrap(font,hint,35,top+15,238,DIM);
            var value=Component.translatable(on?"options.on":"options.off");
            g.drawString(font,value,242-font.width(value),top+4,accent,false);
            g.fill(248,top+2,274,top+15,on?0xFF21797C:0xFF0B1B28);
            int knob=on?262:250;
            g.fill(knob,top+4,knob+10,top+13,accent);
        }
        int back=backTop();
        g.fill(100,back,208,back+20,hover==SETTINGS.length?0xFF287879:0xFF153444);
        if (settingFocus==SETTINGS.length) g.renderOutline(100,back,108,20,WHITE);
        g.drawCenteredString(font,Component.translatable("gui.back"),154,back+6,hover==SETTINGS.length?WHITE:COLORS[1]);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        iconAreas.begin();
        refreshSearch();
        super.render(g, mouseX, mouseY, delta);
        int mx = mouseX-left;
        int my = mouseY-panelTop();
        int side=edge,more=extra;
        g.pose().pushPose();
        g.pose().translate(left,panelTop(),0);
        g.fill(-side,0,308+side,230+more,0xFF496171);
        g.fill(1-side,1,307+side,229+more,0xFF091724);
        g.fillGradient(8-side,settingsOpen?23:viewTop(),300+side,(settingsOpen?222:185)+more,0xFF112E40,0xFF0A1D2D);
        int tabL=tabLeft(),tabW=tabWidth();
        int titleX=edge>=46 ? tabL+4 : 12-edge;
        g.drawString(font, title, titleX, 9, WHITE, false);
        var credit = Component.literal("——").append(text("source"));
        int start = titleX+font.width(title);
        int titleEnd=mailOpen || settingsOpen?gearX():readAllX();
        float scale = Math.min(.8F,(Math.min(tabL+tabW-4,titleEnd-4)-start)/(float)Math.max(1,font.width(credit)));
        g.pose().pushPose();
        g.pose().translate(start,9+font.lineHeight*(1-scale),0);
        g.pose().scale(scale,scale,1);
        g.drawString(font,credit,0,0,DIM,false);
        g.pose().popPose();
        drawGear(g,mx,my);
        if (settingsOpen) {
            drawSettings(g,mx,my);
            g.pose().popPose();
            return;
        }
        if (!mailOpen) {
            refreshUnread();
            drawReadAll(g,mx,my);
        }
        g.pose().pushPose();
        g.pose().translate(0,more,0);
        my-=more;
        g.hLine(10, 297, 211, 0xFF294757);
        boolean home = Transit.home(minecraft.level);
        String route = home ? "home" : minecraft.level.dimension()==Transit.STAR ? "return" : "depart";
        footer(g,mx,my,9,152,text("scan").append("  "+known.size()+"/"+Survey.KEYS.size()));
        footer(g,mx,my,155,298,text(route));
        g.pose().popPose();
        my+=more;
        int activeTop = topTab(page);
        int topCount = topTabCount();
        for (int i = 0; i < topCount; i++) {
            int x=tabL+i*tabW/topCount, end=tabL-1+(i+1)*tabW/topCount;
            int color = i == 0 ? pageColor(ecoPage) : i == 4 ? pageColor(craftPage) : TOP_COLORS[i];
            boolean active = i == activeTop || topTabAt(mx, my) == i;
            g.fill(x, 22, end, 38, active ? 0xFF244254 : 0xFF132835);
            if (activeTop == i) g.fill(x, 36, end, 38, color);
            var label=text("tab"+i);
            boolean unread=!mailOpen && unreadTabs[i];
            if (unread) drawUnreadDot(g,end-7,23);
            float topScale=Math.min(1f,(end-x-(unread?10f:4f))/Math.max(1,font.width(label)));
            g.pose().pushPose();
            g.pose().translate((x+end)/2f-(unread?3:0),30f-4*topScale,0);
            g.pose().scale(topScale,topScale,1);
            g.drawCenteredString(font, label, 0, 0, active ? color : DIM);
            g.pose().popPose();
        }
        if (hasSubTabs()) {
            int base=subBase();
            int count=subCount();
            String prefix = isEco() ? "subtab" : isCondition() ? "cond_subtab" : "craft_subtab";
            for (int i = 0; i < count; i++) {
                int x=tabL+i*tabW/count, end=tabL-1+(i+1)*tabW/count;
                boolean selectedSub = isCraft() ? techTierIndex(page)==i : base+i==page;
                int tabCol = isCraft() ? TECH_TIERS[i].color : pageColor(base+i);
                boolean active = selectedSub || subTabAt(mx, my) == i;
                g.fill(x, 40, end, 53, active ? 0xFF1C3848 : 0xFF0E202C);
                if (selectedSub) g.fill(x, 52, end, 53, tabCol);
                var label=text(prefix+i);
                boolean unread=!mailOpen && (isCraft()?unreadTiers[i]:unreadBranches.contains(maps[base+i]));
                if (unread) drawUnreadDot(g,end-7,41);
                float subScale=Math.min(1f,(end-x-(unread?10f:4f))/Math.max(1,font.width(label)));
                g.pose().pushPose();
                g.pose().translate((x+end)/2f-(unread?3:0),46.5f-4*subScale,0);
                g.pose().scale(subScale,subScale,1);
                g.drawCenteredString(font, label, 0, 0, active ? tabCol : DIM);
                g.pose().popPose();
            }
        }
        drawThirdTabs(g, mx, my);
        if (maps[page].key.equals("waters") && selected!=null && related()==null) {
            int count = minecraft.player.getInventory().countItem(Miststar.FIBER.get());
            var stock = Component.translatable("pda.miststar.stock", count);
            g.drawString(font, stock, 294-font.width(stock), 196+extra, pageColor(page), false);
        }
        if (selected == null) {
            if (mailOpen) drawMailView(g, mx, my);
            else graph(g, mx, my);
        } else detail(g, mx, my);
        g.pose().popPose();
        if (selected == null && !mailOpen && sidebarOpen && !recentOpen && searchBox != null) searchBox.render(g, mouseX, mouseY, delta);
        if (overAnyTool(mx,my)) {
            var hint=overTool(mx,my,BTN_MAIL) ? "toggle_mail" : overTool(mx,my,BTN_CODEX) ? "toggle_codex"
                    : overTool(mx,my,BTN_SEARCH) ? "toggle_search" : "toggle_recent";
            g.renderTooltip(font,text(hint),mouseX,mouseY);
        } else if (overReadAll(mx,my)) g.renderTooltip(font,
                Component.translatable(AtlasUnread.any()?"pda.miststar.read_all":"pda.miststar.no_unread"),mouseX,mouseY);
        else if (overGear(mx,my)) g.renderTooltip(font,Component.translatable("pda.miststar.settings"),mouseX,mouseY);
        else if (selected!=null && MachineGuide.machine(selected.sheets.get(sheet).key)
                && PdaMachinePreview.partAt(selected.sheets.get(sheet).key,mx,my)==recipePart)
            g.renderTooltip(font,font.split(Component.translatable("pda.miststar.repeat_variant"),145),mouseX,mouseY);
        else if (selected!=null && mx>=10 && mx<101 && my>=190+extra && my<209+extra && !minecraft.options.keyInventory.isUnbound())
            g.renderTooltip(font,Component.translatable("atlas.miststar.bookmark_close",
                    minecraft.options.keyInventory.getTranslatedKeyMessage()),mouseX,mouseY);
    }

    private void footer(GuiGraphics g,int mx,int my,int x,int end,Component label) {
        boolean hot=mx>=x && mx<end && my>=212 && my<228;
        g.fill(x,212,end,228,hot?0xff287879:0xff153444);
        float scale=Math.min(1f,(end-x-6f)/font.width(label));
        g.pose().pushPose();
        g.pose().translate((x+end)/2f,220-4*scale,0);
        g.pose().scale(scale,scale,1);
        g.drawCenteredString(font,label,0,0,hot?WHITE:COLORS[1]);
        g.pose().popPose();
    }
}
