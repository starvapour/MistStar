package cn.miststar;

import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

final class CreativeCatalog {
    enum Tab { NATURAL, BUILDING, MATERIALS, MINERALS, MACHINES, INDUSTRIAL_PARTS, FOOD, TOOLS, CREATIVE, MODELS, RECORDS, EGGS }

    private static final List<String> MODEL_ORDER=Figurines.KEYS.stream().map(k->"figurine_"+k).toList();

    private static final List<String> NATURAL_ORDER = List.of(
            "vinefruit_seeds", "adhesive_gourd_seeds",
            "space_lattice",
            "shuanglin_moon_rock","shuanglin_deep_moon_rock","shuanglin_dust","shuanglin_breccia","shuanglin_ice_bearing_rock",
            "gangli_moon_rock","gangli_deep_moon_rock","gangli_dust","gangli_scoria","gangli_lava_breccia","gangli_volcanic_glass",
            "qingshang_moon_rock","qingshang_deep_moon_rock","qingshang_dust","qingshang_scree","qingshang_fault_breccia","qingshang_lightning_fused_rock",
            "tianming_crystal_frost", "tianming_crystal_amber", "tianming_crystal_magenta",
            "tianming_crystal_light_blue", "tianming_crystal_yellow", "tianming_crystal_lime",
            "tianming_crystal_rose", "tianming_crystal_gray", "tianming_crystal_light_gray",
            "tianming_crystal_jade", "tianming_crystal_iris", "tianming_crystal_azure",
            "tianming_crystal_brown", "tianming_crystal_green", "tianming_crystal_red",
            "tianming_crystal_black",
            "stripe_sapling", "stripe_log", "stripe_leaves",
            "cracklefruit_bearing_tree_sapling","chimepipe_tree_sapling","inverted_root_tree_sapling",
            "ironbark_tree_sapling","thawgrove_tree_sapling","vapor_cloud_fruit_tree_sapling",
            "common_moonprayer_tree_seed", "common_moonprayer_tree_log", "common_moonprayer_tree_leaves",
            "longlight_tree_living_sapling", "longlight_tree_living_log", "longlight_tree_living_leaves",
            "moonprayer_ancestor_log", "moonprayer_ancestor_leaves",
            "glimmerstripe_tree_log",
            "starphantom_tree_root", "starphantom_seedling", "starphantom_tree_log", "starphantom_tree_leaves",
            "ironbark_tree_log",
            "inverted_root_tree_heartwood",
            "hostwood_host_canopy_pair_log", "hostwood_host_canopy_pair_host_leaf", "hostwood_host_canopy_pair_guest_leaf",
            "needlewood_tree_sapling", "needlewood_tree_log", "needlewood_tree_leaves", "dream_pollen_tree_sapling", "dream_pollen_tree_log", "dream_pollen_tree_white_leaves", "dream_pollen_tree_gold_leaves",
            "chimepipe_tree_log", "chimepipe_tree_leaves",
            "chimepipe_tree_tubes_amber", "chimepipe_tree_tubes_jade", "chimepipe_tree_tubes_rose",
            "dawn_mist_tree_log", "dawn_mist_tree_leaves", "dawn_mist_tree_sapling",
            "spire_tree_log", "spire_tree_leaves", "spire_tree_sapling", "spire_tree_stormfall_log", "spire_tree_stormfall_char", "spire_tree_stormfall_split", "spire_tree_stormfall_cinder", "stasis_tree_log", "stasis_tree_leaves", "stasis_tree_sapling", "ghostface_tree_living_log", "ghostface_tree_living_leaves", "mountain_bristle_seed", "mountain_bristle_seedling", "ghostface_tree_living_sapling", "firegod_tree_log", "firegod_tree_leaves", "firegod_tree_rooted_seedling_observation", "thawgrove_tree_log", "clearspace_tree_log", "clearspace_tree_leaves", "clearspace_tree_sapling",
            "rain_canopy_root", "rain_canopy_tree_log",
            "sandcastle_tree_foot", "sandcastle_tree_log", "sandcastle_tree_leaves",
            "sea_salt_root_1", "glass_thread_vine", "glass_thread_host_log", "sea_salt_tree_log", "sea_salt_tree_leaves",
            "sea_sapling", "sea_tree", "sea_branch", "silver_sac",
            "curtain_anemone", "tall_grass", "bubblecap_mushroom_patch", "vinefruit_whole", NativeCrops.GIANT, NativeCrops.GIANT_VINE,
            NativeCrops.GIANT_CRACKLE, NativeCrops.GIANT_GOURD, FieldBlooms.RAINBOW, FieldMushrooms.GIANT,
            FieldCrackle.SEEDS, FieldCrackle.TRELLIS, "line_leaf_grass_seeds", "dune_pattern_grass_seeds", "resin_grass_seeds",
            "tall_line_leaf_grass", "tall_dune_pattern_grass", "tall_resin_grass", "line_leaf_grass", "indigo_mat_grass", "indigo_mat_soil", "arcbamboo",
            "cloud_bloom_flower", "adhesive_gourd", "vapor_cloud_fruit", "vapor_cloud_fruit_spent_husk", "vapor_cloud_fruit_tree_log", "vapor_cloud_fruit_tree_leaves",
            "dune_pattern_grass", "beach_edge_shrub", "stone_fissure_moss","snow_membrane","canyon_sideways_sapling_observation","highforest_shell_grove_observation","cliff_shadow_tree",
            "thunderwood_mottled_standing_remains_log","thunderwood_mottled_standing_remains_needles","thunderwood_mottled_standing_remains_chipped_end",
            "thunderwood_tree_living_log","thunderwood_tree_living_leaves","thunderwood_tree_living_split_needle",
            "starplate_plant","salt_crust","light_platform", "cracklefruit", "cracklefruit_bearing_tree_log", "cracklefruit_bearing_tree_leaves", "dull_sedge", "dusk_carpet_colony", "watermoon_surface_mat", "siphon_algae", "magnet_grass", "volcanic_sulfur_grass", "cinder_red_mycelial_felt",
            "jawreed", "dish_bloom", "ribbonweed", "anchorgrass",
            "meadow_seagrass", "resin_grass", "white_tower_coral", "luminous_colony",
            "floating_trileaf", "giant_sphere_alga");

    private static final List<String> BUILDING_ORDER = List.of(
            "magnetic_archive", "sun_housing", "pulsing_nerve",
            "stripe_tree_branch_stone_strings",
            ThunderChime.ID,
            BloomPlanter.ID,DewBranch.ID,
            DishBasin.ID,
            WhiteStoneStatue.PRAYER,WhiteStoneStatue.DESCENT,WhiteStoneStatue.VANGUARD,
            "starplate_projector",
            "sea_wood", "sea_stripped_log", "sea_stripped_wood", "sea_planks",
            "sea_stairs", "sea_slab", "sea_panel", "sea_fence", "sea_fence_gate",
            "sea_door", "sea_trapdoor", "sea_pressure_plate", "sea_button",
            "sea_sign", "sea_hanging_sign",
            "stripe_wood", "stripe_stripped_log", "stripe_stripped_wood", "stripe_planks",
            "stripe_stairs", "stripe_slab", "stripe_fence", "stripe_fence_gate",
            "stripe_door", "stripe_trapdoor", "stripe_pressure_plate", "stripe_button",
            "stripe_sign", "stripe_hanging_sign",
            "ice_bricks","glass_bricks","sand_bricks","red_sand_bricks","soul_bricks","snow_bricks",
            "sliding_glass_door","sliding_glass_trapdoor","flowing_crystal_door","flowing_crystal_trapdoor",
            "common_moonprayer_tree_planks", "longlight_tree_living_planks",
            "moonprayer_ancestor_planks", "moonprayer_ancestor_panel",
            "glimmerstripe_tree_planks", "starphantom_tree_planks", "ironbark_tree_planks",
            "inverted_root_tree_planks", "inverted_root_tree_stairs", "inverted_root_tree_grip",
            "hostwood_host_canopy_pair_planks", "vapor_cloud_fruit_tree_planks",
            "glass_thread_host_planks", "cracklefruit_bearing_tree_planks",
            "needlewood_tree_planks", "dream_pollen_tree_planks", "chimepipe_tree_planks", "dawn_mist_tree_planks", "spire_tree_planks", "stasis_tree_planks", "ghostface_tree_living_planks", "firegod_tree_planks", "thawgrove_tree_planks", "clearspace_tree_planks", "rain_canopy_tree_planks",
            "sandcastle_tree_planks", "sea_salt_tree_planks", "thunderwood_tree_living_planks",
            "glow_post", "glow_torch", "petal_post", "petal_torch",
            "sea_carved_lamp", "stripe_carved_lamp",
            "leaf_bale", "dried_jawreed_block", "dried_ribbonweed_block", "dried_anchorgrass_block");

    private static final List<String> MATERIALS_ORDER = List.of(
            "core_relic",
            "wood_ingot", "stone_ingot", "ice_ingot", "glass_ingot", "sand_ingot", "red_sand_ingot", "soul_ingot", "snow_ingot",
            "tianming_crystal_frost_shard", "tianming_crystal_amber_shard", "tianming_crystal_magenta_shard",
            "tianming_crystal_light_blue_shard", "tianming_crystal_yellow_shard", "tianming_crystal_lime_shard",
            "tianming_crystal_rose_shard", "tianming_crystal_gray_shard", "tianming_crystal_light_gray_shard",
            "tianming_crystal_jade_shard", "tianming_crystal_iris_shard", "tianming_crystal_azure_shard",
            "tianming_crystal_brown_shard", "tianming_crystal_green_shard", "tianming_crystal_red_shard",
            "tianming_crystal_black_shard",
            "furball_fur", "prismatic_furball_fur", "furball_hide", "sunback_leather", "bellhart_leather", "leafback_leather", "stonehide_molt",
            "volt_runner_leather", "white_ridge_leather", "night_cat_thread",
            "hollow_gourd_sap", "adhesive_gourd_slurry", "moss_crawler_turf",
            "silk_spider_silk_sample", "silkbind_spider_silk", "silkbind_spider_eye", "glide_ghost_mouse_membrane",
            "living_cavern_spire_observation","prismcoat_beast_observation", "giant_centipede_green_ichor_sample", "azure_crown_runner_observation", "burrow_trap_beast_observation", "groundshield_wing_beast_wing_observation", "paired_arm_primate_gray_hair", "roseband_kit_observation","living_vine_octopod_scale_sample", "living_vine_octopod_branch_swing_folio", "roundback_lure_insect_observation", "skeletal_hand_insect_adhesion_trace", "tripod_mantid_leg_fragment","silkfoot_bead_strand","black_bounce_mimic_observation","emerald_glint_ant_observation", "iridescent_armored_drake_memory_stone", "ember_mouse_red_fur","starplate_shell_shard","light_platform_shell_fragment", "rock_lizard_specimen","blue_spine_drake_tail_feather","bonecracker_bird_pecked_bone","bonecracker_bird_egg","conetooth_cave_fish_observation","cannon_lobe_fish_observation","spiral_horn_drake_horn","riffle_grappler_secretion","green_vine_snake_specimen","thermocolor_fish_specimen","curtain_anemone_frond", "luminous_threadworm_observation", "crooked_tube_gnat_specimen","glowdance_resin_fragment","shoal_sandfish_observation","fishing_beast_tail_tip_sample","twin_saw_serpent_dorsal_scute","sea_glow_swarm_observation","sea_crow_dark_feather","sea_jet_hunter_feather","pelagic_wind_dancer_observation","rockplate_giant_drake_armor_observation","hong_turtle_hide","drumwing_toxic_wing","crimson_ring_dragonbird_feather_observation","longneck_raptor_feather","gilded_cliff_bird_feather_observation","foliage_mimic_insect_specimen","living_flying_disc_tissue_fragment","prism_dancer_prismatic_grains","wheelface_beast_observation","starlit_whisker_drake_observation","strata_wing_drake_wing_observation","pulse_beast_spine","mistwing_luan_observation","flutebeak_crane_observation","canopy_fanback_giant_observation","porcelain_fur_beast_observation","xiankong_halo_grains","shimmer_mote_colony_observation","sky_light_filter_gas_disk","sky_light_filter_field_note","woodland_plated_beast_observation","astral_eyestalk_observation","phantom_plume_qiyi_feather_observation","footmaw_drake_venom_sac","ascending_cloud_observation","goldscale_butterfly_observation","prism_beetle_crystal","mottled_plain_vulture_feather_observation","lacquer_borer_specimen","thunderwood_hollow_relic_chip","prismatic_deadthorn_leaf","borderland_wisp_observation","woolly_mantid_pile_observation","rotorwing_gnat_observation","cavern_mantis_crab_shell","grey_ring_crane_observation","jointclaw_monkey_claw_fragment","swellback_whale_observation","echo_basin_whale_observation","ancient_drill_crab_carapace_observation","spring_drake_skin_sample","cliff_bubble_specimen","sluicefish_scute","library_spirit_lamp_strip","knotfish_specimen","cascade_bar_mouth_observation","prismatic_reef_shark_observation","green_beacon_colony_observation","green_beacon_individual_study_folio","vine_anemone_tentacle","silt_mimic_tissue","sea_whorl_swarm_observation","marine_furball_observation","cavitation_eel_fin_web","spiral_snail_brood_plate","branchstreamer_observation","parachute_ant_silk_canopy", "bone_ant_nest_aggregate", "wind_tube_knot_tube",
            "mistjaw_drake_claw", "steppe_carapace_runner_armor_observation", "heartbind_vine_segment",
            "ice_burrower_secretion",
            "frostblood_insect_specimen", "frostblood_crystal",
            "snowfield_furball_tuft", "glacier_shadow_beast_scute",
            "snowdisc_quadruped_leather", "snowdisc_quadruped_disc_bone", "snow_crystal_rabbit_snow_mucus", "ruststone_creature_shell_sample",
            "ember_roller_scute", "geothermal_drake_observation",
            "youhai_luminous_knot", "dark_lantern_gel", "glimmerstripe_tree_resin", "starphantom_silver_leaf_sample",
            Ironbark.CHIP, Ironbark.BLANK, Ironbark.INGOT, Ironbark.STICK, Ironbark.RESIN, Heartbind.RESIN, "forgewire_vine_segment", "inverted_root_tree_wood_sample", "hostwood_tree_branch_sample", "needlewood_tree_needle", "dusk_bark_firefly_observation", "needle_tree_parasite_specimen", "dream_pollen_tree_pollen", "chimepipe_tree_tube", "dawn_mist_tree_dew", "stormlink_vine_segment_sample", "spire_tree_wood_fragment", "spire_tree_stormfall_char_flake", "ghostface_tree_bark", "ghostface_tree_living_sap", "ghostface_tree_living_root", "firegod_tree_observation", "firegod_tree_sap_pigment", "thawgrove_tree_leaf", "moonprayer_tree_leaf",
            "primordial_vine_dried_fragment", "primordial_vine_braided_trunk_reach_field_note", "hollow_vine_flower_leaf","hollow_vine_flower_fruit","hollow_vine_flower_leaf_sap","spire_skein_whole_specimen_study", "spire_skein_rooted_landmark_study", "spire_skein_tree_section_observation", "rain_canopy_nectar", "sandcastle_tree_blossom", "sea_salt_tree_crystals", "glass_thread_vine_filament", "cliff_crack_seedling_observation", "cliff_crack_seedling_harvest",
            "cloud_bloom_pollen", "cloud_bloom_parasol_seed", "cloud_bloom_shell_grains", "arcbamboo_flower", "arcbamboo_harvest", "vapor_cloud_fruit_whole",
            "dune_pattern_grass_specimen", "beach_edge_shrub_observation", "canyon_sideways_sapling_harvest", "indigo_mat_grass_harvest",
            "tram_vine_pappus", "neural_helix_tree_observation", "stone_fissure_moss_sprig", "cracklefruit_spice", "dull_sedge_leaf_contact", "dull_sedge_leaf", "dull_sedge_cleared", "highforest_shell_grove_chitin","siphon_algae_film", "siphon_algae_harvest", "dusk_carpet_colony_harvest", "watermoon_surface_mat_harvest", "magnet_grass_observation", "volcanic_sulfur_grass_leaf",
            "cinder_red_mycelial_felt_tuft_observation", "light_platform_harvest", "dish_bloom_disc",
            "meadow_seagrass_dry_leaf", "resin_grass_resin", "resin_grass_harvest", "ribbonweed_harvest", "anchorgrass_harvest",
            "floating_thornfruit_seed_spine", "alga_raft_patch_observation","ridgeback_fish_algae_nursery_juvenile","floating_trileaf_specimen", "giant_sphere_alga_specimen",
            "silver_fiber", "sea_tree_silver_sac_fragment", "flamefish_rift_fossil", "luminous_colony_fossil_exhibit", "roaming_reef_fossil_fragment", "white_tower_coral_fragment", "seafloor_velvet_colony_droplet_observation", "seafloor_velvet_individual_exhibit_folio", "seafloor_velvet_colony_eroded_reef_section", "luminous_colony_powder", "luminous_colony_harvest",
            "noctiluca_microbe_observation","noctiluca_microbe_littoral_waterscape_observation","roaming_reef_fragment", "bell_crown_drifter_observation","bladefin_pelagic_fish_observation","silt_disc_animal_observation","sand_filter_mollusk_observation","cave_drape_worm_observation","mirage_beast_skin_sample","ice_littoral_gel_film","deep_gel_creature_observation","abyssal_needle_swimmer_observation", "porous_tubeworm_tissue","porous_tubeworm_exuded_fluid","porous_tubeworm_pet_feed","fourarm_current_spinner_observation", "timewheel_colony_observation", "triple_tube_fish_specimen","bipolar_eel_small_bones","longbody_twistworm_tissue_sample","rockbed_disc_starfish_observation",
            "cleaner_suckerfish_observation", "sand_sponge_tissue", "trident_crab_shell_fragment", "tidal_horseshoe_carapace", "gilded_crown_turtle_shell",
            "roost_leather", "sigh_whale_observation",
            "abyssal_lantern_squid_sucker_sample", "shatterbone_squid_bone_fragment",
            "ringfish_egg_ring","aurora_fish_specimen", "aggregate_jellyfish_colony_fragment",
            "air_sac_jellyfish_fragment", "mudstripe_fish_roe_strand",
            "polar_gull_feather", "auk_feather", "auk_egg", "celestial_songbird_feather",
            "taiji_bird_wing_observation", "nightglow_butterfly_wing",
            "dune_hookvine_fragment","mirror_snake_specimen","salt_grinder_bug_observation","coldflame_mistbird_feather","glow_eye_vulture_feather","pale_hover_orb_observation","eclipse_bee_hive_fragment","eclipse_bee_sky_hive_plate","spirit_tendril_butterfly_tendril", "cloud_swallow_tuft", "cloud_dew", "thunder_shock_condensate",
            "flicker_mist_egg", "thunder_shock_cracked_brood_shell", "flicker_mist_motes", "charged_mist",
            "starlight_stem","stellar_migrant_feather",
            "hakun_sky_drifter_observation","chaka_creature_observation","silver_crystal_vortex_observation","hover_seed_observation","hover_seed_mature","hover_seed_lucky","stasis_decomposer_fused_scrap","vinefolk_signal_powder","quartz_edge_butterfly_observation","quartz_edge_butterfly_egg_observation","mercury_wing_butterfly_observation","cloud_weaver_observation","jixing_glider_observation","origin_spore_filament","life_embryo","star_gatherer_observation","inkshade_observation","sea_chaff_bug_observation","cryogenic_beast_observation","cryogenic_flag_symbiont_observation","nightmare_drake_observation","stellar_echo_mote_observation","fractal_veil_dust_observation","living_mist_fen_observation","glimmer_sheet_folk_glint_record","tianyuan_common_abyssfolk_seal","millennium_bi_sea_silk","tianyuan_ringeye_folk_reading","moonclack_species_observation","magnet_melt_folk_pulse","stellar_plasma_folk_link_fragment","stellar_plasma_folk_codex","string_flash_individual_specimen_folio","string_flash_field_note","eraser_construct_neutral_folio","reconstructed_abyss_metal","tianyuan_sightwright_record","stellar_aurora_drifter_observation","shifting_hound_observation","celestial_demon_observation","iceberg_turtle_shell_sample","snow_membrane_mucilage_sample","snow_membrane_harvest",
            "wandering_prism_wisp_observation","sky_cone_snail_shell","darkeye_vault_runner_observation", "shadow_fox_fur","boat_lotus_pad","cliff_shadow_tree_fiber_sample","cliff_shadow_tree_harvest",
            "gilded_lumen", "golden_nectar", "flowing_crystal_reclaimed_shell",
            "moonprayer_heartwood_coin_copper", "moonprayer_heartwood_coin_silver", "moonprayer_heartwood_coin_gold",
            "blue_coin", "white_coin", "purple_coin", "red_coin");

    static final List<String> FOOD_ORDER = List.of(
            "sunback_milk_bucket", "bellhart_milk_bucket",
            "fruit_mimic_bug_meat","cooked_fruit_mimic_bug",
            "hong_turtle_meat", "cooked_hong_turtle", "cavern_mantis_crab_meat", "cooked_cavern_mantis_crab",
            "furball_meat", "cooked_furball",
            "sunback", "cooked_sunback",
            "bellhart", "cooked_bellhart",
            "snowfield_furball_meat", "cooked_snowfield_furball",
            "sea_crow_raw_meat","cooked_sea_crow","snowdisc_quadruped_raw_meat", "snowdisc_quadruped_cooked_meat",
            "leafback", "cooked_leafback",
            "stonehide", "cooked_stonehide",
            "radiant_sea_scorpion_shell_fragment", "baitfish_raw","marine_furball_flesh","bipolar_eel_meat","cooked_bipolar_eel", "ridgeback_fish_raw","cooked_ridgeback_fish","sevenstripe_fish", "sevenstripe_slice", "island_lizard_cut","flute_beast_portion","irrigator_drake_meat","cooked_irrigator_drake","irrigator_violet_berry","polar_gull_meat", "cooked_polar_gull",
            "forest_mouse_meat", "cooked_forest_mouse",
            "white_auk", "cooked_white_auk",
            "flamefish", "cooked_flamefish",
            "leaper", "cooked_leaper",
            "canopy_fish_raw", "cooked_canopy_fish",
            "silver_bream_meat", "cooked_silver_bream", "raw_mudstripe_fish_sample", "cooked_mudstripe_fish",
            "whitestone_clam_meat", "cooked_whitestone_clam",
            "cave_scavenger_beetle_specimen",
            "dull_sedge_soup", "leaf_soup", "leaper_chowder", "syrup_pie", "honey_crisp",
            "vinefruit_juice", "golden_confection", "enchanted_confection", "bubble_cap",
            "sea_chaff_bug_egg", "leaf_meal", "dried_jawreed", "dried_ribbonweed", "dried_anchorgrass");

    private static final List<String> CREATIVE_ORDER=List.of("admin_feather","myriad_of_beyond",
            CreativeSources.POWER,CreativeSources.COMPUTE,"creative_fluid_tank","creative_gas_tank");

    private static final List<String> TOOLS_ORDER = List.of(
            "pda",
            "furball_wallet", StarBook.ID,
            "stasis_jar", "iron_stasis_jar", "quartz_stasis_jar", "gold_stasis_jar", "emerald_stasis_jar", "diamond_stasis_jar", "netherite_stasis_jar",
            "spent_stasis_jar", "spent_iron_stasis_jar", "spent_quartz_stasis_jar", "spent_gold_stasis_jar", "spent_emerald_stasis_jar", "spent_diamond_stasis_jar",
            "xihai_gill_rebreather", "qiyue_lunar_mirror", "xinyu_magnet_glider", "hengguang_silk_tether", "furball_whistle_bell",
            ThunderRation.BRANCH,ThunderRation.SEALED,ThunderRation.OPEN,ThunderRation.BATON,
            "prismatic_towel", "glowdance_resin_lamp", RiftRing.ID, RiftRing.COCOON,
            "thorn_blowpipe", "thorn_dart", "venom_dart", "frost_dart",
            "arcbamboo_bow","silverweb_bow","qiyue_longbow","firegod_burst_arrow","silkbind_arrow",
            "prismcoat_arrow","echo_lure_arrow","bell_crown_arrow",
            "bounce_sling", "spinner_boomerang", "ghost_mouse_glider", "thornfruit_jet_pack",
            "canopy_pulse_wings", "canopy_star_wings", "bellhart_pillow", "thaw_caddy", "remedy_case",
            "sky_meter", "wake_fins", "brachiation_grips", "snow_skim",
            "stone_mooring", "needle_lanyard", "tail_feeler",
            "lacquer_line", "bone_compass", "spire_divider", "shoal_gauge", "sifting_frame", "beak_ewer",
            "wing_spanner", "tritube_nozzle",
            WritingDesk.INK, WritingDesk.MOULD,
            "oronde_villager_observation","cranial_dome_folk_observation","lingting_observation","clan_wake_rubbing","iridescent_star_folk_gauge","driftform_soft_ripple_specimen_folio","youhai_sounding_card","ancient_tianyuan_folk_codex","dune_hookvine", "living_timewheel",
            "pinnacle_bird_feather", "ironbark_sword", "ironbark_pickaxe", "ironbark_axe", "ironbark_shovel", "ironbark_hoe",
            "ironbark_helmet", "ironbark_chestplate", "ironbark_leggings", "ironbark_boots",
            "siphon_algae_laminate", "quasar_gel_folk_observation","ironspine_report","black_mountain_mask","primordial_trace","whisperer_signal_crystal", "yixing_greeting_chip","imitation_duet","trifocal_ruler","landing_glint","eversleeper_signal_strip","coldflame_mistbird_observation","refuge_moon_dial","cloud_folk_oxygen_lens","horizon_fin_dust","endseer_chimes","ocean_star_gesture_sheet","star_envoy_sampler","star_elf_palette","flowing_crystal_fishing_rod",
            "flowing_crystal_sword", "flowing_crystal_pickaxe", "flowing_crystal_axe",
            "flowing_crystal_shovel", "flowing_crystal_hoe",
            "heartbind_inner_vine_garment", "shadow_fox_ceremonial_garment",
            "sunback_winter_cloak", "flowing_crystal_helmet", "flowing_crystal_chestplate",
            "flowing_crystal_leggings", "flowing_crystal_boots",
            "lead_helmet", "lead_chestplate", "lead_leggings", "lead_boots",
            "diving_helmet", "diving_chestplate", "diving_leggings", "diving_boots", "diving_gloves",
            "siphon_algae_helmet", "siphon_algae_chestplate", "siphon_algae_leggings", "siphon_algae_boots",
            "triple_tube_fish_bucket","bipolar_eel_bucket", "ridgeback_fish_bucket","thermocolor_fish_bucket","baitfish_bucket","knotfish_bucket","shoal_sandfish_bucket","sevenstripe_fish_bucket", "cleaner_suckerfish_bucket", "flamefish_bucket", "leaper_bucket", "canopy_fish_bucket",
            "sea_boat", "sea_chest_boat", "stripe_boat", "stripe_chest_boat", "forgewire_arcbamboo_raft", PlanetLoot.WRECK);

    private static final List<String> EGG_ORDER = List.of(
            // 南元草原与耀月林
            "furball", "sunback", "iridescent_armored_drake", "bellhart", "volt_runner", "pulse_beast",
            "footmaw_drake", "mistjaw_drake", "steppe_carapace_runner", "spiral_snail", "moss_crawler",
            "hollow_gourd", "wind_tube_knot", "crooked_tube_gnat",
            "leafback", "woodland_plated_beast", "canopy_fanback_giant", "stonehide", "white_ridge", "night_cat",
            "paired_arm_primate", "forest_mouse", "glide_ghost_mouse", "starlit_whisker_drake", "bonecracker_bird",
            "silk_spider", "silkbind_spider", "parachute_ant", "prism_beetle", "fruit_mimic_bug",
            "luminous_threadworm", "roundback_lure_insect", "glowdance_insect",
            // 蓝淀溪谷与古龙渊雨林
            "porcelain_fur_beast", "twin_saw_serpent", "goldscale_butterfly", "drumwing_butterfly",
            "prismcoat_beast", "roseband_kit", "astral_eyestalk", "wheelface_beast", "giant_centipede",
            "azure_crown_runner", "burrow_trap_beast", "groundshield_wing_beast", "living_vine_octopod",
            "tripod_mantid", "dusk_bark_firefly", "needle_tree_parasite", "rotorwing_gnat",
            // 囚漠、天荒古地、旬地大裂谷与核大陆焦原
            "shadow_fox", "mirror_snake", "salt_grinder_bug",
            "dune_hookvine", "darkeye_vault_runner", "green_vine_snake",
            "rockplate_giant_drake", "ruststone_creature", "bone_ant",
            "borderland_wisp", "emerald_glint_ant", "ember_mouse", "silkfoot", "spirit_tendril_butterfly",
            "black_bounce_mimic", "ember_roller", "geothermal_drake",
            // 北元雪林、极大陆冰原与幽窟
            "snowfield_furball", "snowdisc_quadruped", "snow_crystal_rabbit", "jointclaw_monkey",
            "waveblade_insect", "ice_littoral_gel", "spiral_horn_drake", "glacier_shadow_beast", "frostblood_insect",
            "spring_drake", "cavern_mantis_crab", "coldflame_mistbird", "glow_eye_vulture",
            "living_cavern_spire", "cave_scavenger_beetle",
            // 碎星群岛、陷空山、环彩浅海、深海、凛冰海与江河
            "marine_furball", "shoal_sandfish", "sevenstripe_fish", "sand_sponge", "skeletal_hand_insect",
            "rock_lizard", "sea_glow_swarm", "trident_crab", "tidal_horseshoe", "cave_drape_worm",
            "mirage_beast", "foliage_mimic_insect", "branchstreamer",
            "lacquer_borer", "xiankong_halo", "wandering_prism_wisp",
            "alga_raft_patch", "roaming_reef", "cleaner_suckerfish", "aggregate_jellyfish", "green_beacon_colony",
            "baitfish", "knotfish", "sluicefish", "vine_anemone", "thermocolor_fish", "cannon_lobe_fish",
            "cavitation_eel", "ridgeback_fish", "air_sac_jellyfish", "bell_crown_drifter",
            "flamefish", "roost", "bladefin_pelagic_fish", "silt_disc_animal", "sand_filter_mollusk",
            "deep_gel_creature", "prismatic_reef_shark", "silt_mimic", "sea_whorl_swarm", "ancient_drill_crab",
            "noctiluca_microbe", "abyssal_needle_swimmer", "porous_tubeworm", "fourarm_current_spinner",
            "radiant_sea_scorpion", "timewheel_colony", "triple_tube_fish", "conetooth_cave_fish",
            "bipolar_eel", "longbody_twistworm", "rockbed_disc_starfish", "swellback_whale", "sigh_whale",
            "abyssal_lantern_squid", "shatterbone_squid", "ringfish", "aurora_fish",
            "library_spirit", "echo_basin_whale", "iceberg_turtle", "ice_burrower",
            "boat_lotus", "leaper", "cliff_bubble", "cascade_bar_mouth", "riffle_grappler", "hong_turtle",
            "fishing_beast", "silver_bream", "mudstripe_fish", "whitestone_clam", "gilded_crown_turtle", "canopy_fish",
            // 低空与云穹
            "crimson_ring_dragonbird", "mottled_plain_vulture", "pelagic_wind_dancer", "longneck_raptor",
            "irrigator_drake", "blue_spine_drake", "flutebeak_crane", "grey_ring_crane", "sea_crow",
            "white_auk", "celestial_songbird", "polar_gull", "prism_dancer", "strata_wing_drake",
            "mistwing_luan", "gilded_cliff_bird", "taiji_bird", "nightglow_butterfly",
            "floating_thornfruit", "floating_trileaf", "giant_sphere_alga", "living_flying_disc",
            "pale_hover_orb", "shimmer_mote_colony", "eclipse_bee", "eclipse_colony", "ascending_cloud",
            "cloud_swallow", "thunder_shock", "flicker_mist",
            "sea_jet_hunter", "sky_light_filter_volume", "phantom_plume_qiyi", "pinnacle_bird", "sky_cone_snail",
            // 四族居民
            "xinglan", "changming", "xihai_wanderer", "xihai_mechanic", "xihai_convoy", "xihai_attendant", "xihai_patrol", "xihai_child",
            "qiyue_priest", "qiyue_forager", "qiyue_scout", "qiyue_sentinel", "qiyue_guard", "qiyue_apprentice", "qiyue_child",
            "xinyu_resident", "xinyu_field", "xinyu_host", "xinyu_voyager", "xinyu_child",
            "hengguang_traveler", "hengguang_physician", "hengguang_guide", "hengguang_child",
            // 宇宙各星系与星海文明
            "endseer",
            "primordial_origin", "ancient_tianyuan_crystal_folk", "tianyuan_common_abyssfolk",
            "tianyuan_ringeye_folk", "tianyuan_sightwright", "tianyuan_star_envoy", "quartz_edge_butterfly",
            "crowned_refuge_folk", "hover_seed", "stasis_decomposer_colony_dome", "cloud_weaver", "jixing_glider",
            "lingting", "hakun_sky_drifter", "chaka_creature", "shifting_hound",
            "glimmer_sheet_folk", "ocean_star_folk", "sea_chaff_bug", "flute_beast", "island_lizard",
            "watermoon_cloud_folk", "mercury_wing_butterfly",
            "horizon_579", "silver_crystal_vortex", "nightmare_drake", "living_mist_fen",
            "iridescent_star_folk", "driftform_soft_ripple_specimen",
            "black_mountain_folk", "cryogenic_beast", "cryogenic_flag_symbiont",
            "moonclack_species", "star_gatherer",
            "dark_lantern", "celestial_demon", "yixing_civilian_species", "eversleeper", "eraser_construct_neutral",
            "crystal_whisperer_folk", "ironspine", "inkshade", "cranial_dome_folk", "oronde_villager",
            "youhai_folk", "vinefolk", "trifocal_folk", "millennium_bi", "clan_wake_record",
            "ringworld_orb", "imitation_vessel",
            "star_elf", "stellar_plasma_folk", "quasar_gel_folk", "magnet_melt_folk", "light_excavator",
            "origin_spore_drifting_cloud", "stellar_migrant_avian", "stellar_aurora_drifter",
            "string_flash_swarm", "fractal_veil_dust", "stellar_echo_mote", "flowing_crystal");

    static List<String> eggIds() { return EGG_ORDER; }

    private static final List<String> MINERAL_ORDER = mineralOrder();

    private static List<String> mineralOrder() {
        // 原矿保留普通与深层成对的注册顺序，产物按形态分组并沿用矿种顺序
        var ids = new ArrayList<>(Minerals.NATURAL);
        ids.addAll(LunarMinerals.ids());
        var products = new ArrayList<>(Minerals.PRODUCTS);
        products.add(StasisTree.AMBER);
        products.addAll(Machines.MINERAL_GOODS);
        products.add("silicon");
        products.sort(Comparator.comparingInt(CreativeCatalog::productGroup));
        ids.addAll(products);
        ids.addAll(Minerals.STORAGE);
        ids.addAll(List.of("gas_sandstone","depleted_sandstone","naphtha_bucket","fuel_oil_bucket"));
        ids.addAll(Alloys.PRODUCTS);
        for (String material:MaterialPhases.MATERIALS) ids.add(MaterialPhases.liquidId(material)+"_bucket");
        return List.copyOf(ids);
    }

    private static final List<String> MACHINE_ORDER = machineOrder();

    private static List<String> machineOrder() {
        var ids=new ArrayList<String>();
        ids.add("ironbark_furnace");
        ids.add("star_enchanting_table");
        ids.add(MetalTable.ID);
        for (int tier=0;tier<PhaseTank.TIERS;tier++) {
            ids.add(PhaseTank.tank(false,tier));
            ids.add(PhaseTank.tank(true,tier));
        }
        ids.add(HyperParticles.TANK);
        for (String kind:MachineGuide.TYPES)
            for (String tier:MachineGuide.TIERS) ids.add(tier+"_"+kind);
        for (String kind:MachineGuide.TYPES) ids.add("ice_"+kind);
        ids.addAll(List.of("ice_metal_crafting_table","liquid_tank_ice","gas_tank_ice"));
        ids.addAll(Conduits.ids());
        ids.addAll(LogisticsDriver.ids());
        ids.addAll(ComputeServer.ids());
        for (String kind:MachineGuide.SERVER_PARTS) ids.addAll(ComputeServer.ids(kind));
        ids.addAll(PipeAssembler.ids());
        ids.addAll(GridPower.ids());
        ids.addAll(MachineGuide.models("machine_battery"));
        ids.addAll(Factories.ids());
        ids.addAll(Storage.ids());
        ids.addAll(Research.IDS);
        ids.addAll(RocketPlan.IDS);
        ids.addAll(RocketRecipes.BLOCKS);
        for (var station:Kitchen.STATIONS) ids.add("kitchen_"+station);
        if (net.neoforged.fml.ModList.get().isLoaded("ae2")) ids.addAll(AeGas.ids());
        return List.copyOf(ids);
    }

    private static int productGroup(String id) {
        if (id.startsWith("raw_")) return 0;
        if (id.endsWith("_ingot")) return 2;
        if (id.endsWith("_nugget")) return 3;
        if (id.endsWith("_dust")) return 4;
        return 1;
    }

    private static final Map<String, Tab> EXPLICIT = new HashMap<>();
    static {
        NATURAL_ORDER.forEach(id -> EXPLICIT.put(id, Tab.NATURAL));
        BUILDING_ORDER.forEach(id -> EXPLICIT.put(id, Tab.BUILDING));
        MATERIALS_ORDER.forEach(id -> EXPLICIT.put(id, Tab.MATERIALS));
        FOOD_ORDER.forEach(id -> EXPLICIT.put(id, Tab.FOOD));
        Cuisine.DISHES.forEach(dish->EXPLICIT.put(dish.id(),Tab.FOOD));
        MODEL_ORDER.forEach(id -> EXPLICIT.put(id, Tab.MODELS));
        TOOLS_ORDER.forEach(id -> EXPLICIT.put(id, Tab.TOOLS));
        CREATIVE_ORDER.forEach(id -> EXPLICIT.put(id, Tab.CREATIVE));
        Suit.IDS.forEach(id -> EXPLICIT.put(id, Tab.TOOLS));
        MACHINE_ORDER.forEach(id -> EXPLICIT.put(id, Tab.MACHINES));
        IndustryGoods.IDS.forEach(id -> EXPLICIT.put(id, Tab.INDUSTRIAL_PARTS));
        RocketRecipes.ITEMS.forEach(id -> EXPLICIT.put(id, Tab.INDUSTRIAL_PARTS));
        EXPLICIT.put(Research.DATA, Tab.INDUSTRIAL_PARTS);
        MINERAL_ORDER.forEach(id -> EXPLICIT.put(id, Tab.MINERALS));
        LunarMaterials.NATURAL.forEach(id -> EXPLICIT.put(id, Tab.NATURAL));
        LunarMaterials.BUILDING.forEach(id -> EXPLICIT.put(id, Tab.BUILDING));
        LunarSurvey.TOOLS.forEach(id -> EXPLICIT.put(id, Tab.TOOLS));
        EXPLICIT.put("metal_file", Tab.TOOLS);
        EXPLICIT.put("geological_scanner", Tab.TOOLS);
        MachineGuide.WRENCHES.forEach(id -> EXPLICIT.put(id, Tab.TOOLS));
        MineralTools.ids().forEach(id -> EXPLICIT.put(id, Tab.TOOLS));
        EGG_ORDER.forEach(id -> EXPLICIT.put(id + "_spawn_egg", Tab.EGGS));
    }

    private static Tab classify(String id, Item item) {
        var mapped = EXPLICIT.get(id);
        if (mapped != null) return mapped;
        if (id.endsWith("_spawn_egg") || item instanceof SpawnEggItem) return Tab.EGGS;
        if (id.endsWith("_planks") || id.endsWith("_stairs") || id.endsWith("_slab")
                || id.endsWith("_fence") || id.endsWith("_fence_gate") || id.endsWith("_door")
                || id.endsWith("_trapdoor") || id.endsWith("_button") || id.endsWith("_pressure_plate")
                || id.endsWith("_sign") || id.endsWith("_wood") || id.endsWith("_stripped_log")
                || id.endsWith("_panel") || id.endsWith("_lamp") || id.endsWith("_torch")
                || id.endsWith("_post") || id.endsWith("_block") || id.equals("leaf_bale"))
            return Tab.BUILDING;
        if (id.startsWith("cooked_") || id.endsWith("_meat") || id.endsWith("_raw")
                || id.endsWith("_soup") || id.endsWith("_pie") || id.endsWith("_chowder")
                || id.endsWith("_confection") || id.endsWith("_crisp") || item.components().has(DataComponents.FOOD))
            return Tab.FOOD;
        if (item.components().has(DataComponents.JUKEBOX_PLAYABLE)) return Tab.RECORDS;
        if (id.endsWith("_bucket") || id.endsWith("_boat")
                || item instanceof TieredItem || item instanceof ArmorItem)
            return Tab.TOOLS;
        if (item instanceof BlockItem) return Tab.NATURAL;
        return Tab.MATERIALS;
    }

    private static List<String> buildingOrder() {
        var ids=new LinkedHashSet<String>();
        for (String id:BUILDING_ORDER) {
            ids.add(id);
            if (!id.endsWith("_planks")) continue;
            for (var family:Timber.ALL) {
                if (family==Timber.SEA || family==Timber.STRIPE || !id.equals(family.name+"_planks")) continue;
                for (String part:family.items.keySet()) {
                    if (!part.endsWith("boat")) ids.add(family.name+"_"+part);
                    if (part.equals("door") && family.name.equals(Ironbark.ID)) ids.add("ironbark_shell_door");
                }
            }
        }
        ids.addAll(LunarMaterials.BUILDING);
        return List.copyOf(ids);
    }

    private static List<String> orderFor(Tab tab) {
        return switch (tab) {
            case NATURAL -> {
                var natural = new ArrayList<>(NATURAL_ORDER);
                natural.addAll(LunarMaterials.NATURAL);
                yield natural;
            }
            case BUILDING -> buildingOrder();
            case MATERIALS -> MATERIALS_ORDER;
            case MINERALS -> MINERAL_ORDER;
            case MACHINES -> MACHINE_ORDER;
            case INDUSTRIAL_PARTS -> {
                var parts=new ArrayList<>(IndustryGoods.IDS);
                parts.addAll(RocketRecipes.ITEMS);
                parts.add(Research.DATA);
                yield parts;
            }
            case FOOD -> {
                var food=new java.util.ArrayList<>(FOOD_ORDER);
                Cuisine.DISHES.forEach(dish->food.add(dish.id()));
                yield food;
            }
            case TOOLS -> {
                var tools=new ArrayList<>(TOOLS_ORDER);
                tools.addAll(Suit.IDS);
                tools.add("metal_file");
                tools.add("geological_scanner");
                tools.addAll(MachineGuide.WRENCHES);
                tools.addAll(LunarSurvey.TOOLS);
                tools.addAll(MineralTools.ids());
                for (var hide:HideArmor.Hide.values())
                    for (var type:SiphonArmor.PIECES) tools.add(hide.id(type));
                yield tools;
            }
            case CREATIVE -> CREATIVE_ORDER;
            case MODELS -> MODEL_ORDER;
            case RECORDS -> Miststar.RECORDS.stream().map(entry -> entry.getId().getPath()).toList();
            case EGGS -> EGG_ORDER.stream().map(id -> id + "_spawn_egg").toList();
        };
    }

    private static void fill(Tab tab, CreativeModeTab.Output output) {
        var byId = new LinkedHashMap<String, Item>();
        for (var entry : Miststar.ITEMS.getEntries()) {
            if (entry.get() instanceof TreePart.PieceItem || StasisJar.filled(entry.get()) || entry.get()==StasisJar.Metal.NETHERITE.spent.get()) continue;
            byId.put(entry.getId().getPath(), entry.get());
        }
        var emitted = new HashSet<String>();
        for (String id : orderFor(tab)) {
            var item = byId.get(id);
            if (item == null || !emitted.add(id)) continue;
            if (item instanceof BlockItem block && block.getBlock() instanceof Conduits.Pipe pipe
                    && pipe.kind==Conduits.Kind.BUNDLE) {
                output.accept(BundleParts.example(pipe.tier));
            } else if (id.equals("cloud_bloom_flower")) {
                for (int tone=0;tone<Shore.Bloom.COLORS;tone++) output.accept(Shore.Bloom.flower(tone));
            } else {
                output.accept(item);
                // 可工作的储电箱空满相邻，陈列外壳、发电机和便携电池仍只展示原物品
                if (tab==Tab.MACHINES && item instanceof BlockItem cell
                        && cell.getBlock() instanceof GridPower.Unit unit && !unit.generator) {
                    var full=item.getDefaultInstance();
                    EquipmentEnergy.set(full,EquipmentEnergy.max(full));
                    output.accept(full);
                }
            }
        }
        if (tab==Tab.MACHINES) {
            // 超宏族粒子使用独立的聚集形储罐，五种样本保留在机器页
            for (String particle:HyperParticles.ids())
                output.accept(HyperParticles.filled(particle,HyperParticles.capacity()));
        }
        // 新接入且尚未写入显式排序表的物品自动按类型归位，避免漏出创造栏
        byId.entrySet().stream()
                .filter(e -> !emitted.contains(e.getKey()) && classify(e.getKey(), e.getValue()) == tab)
                .sorted(Map.Entry.comparingByKey())
                .forEach(e -> output.accept(e.getValue()));
    }

    private static ItemStack fullTank(Fluid fluid) {
        return PhaseTank.filled(new FluidStack(fluid,PhaseTank.capacity(5)),5);
    }

    // 这里只列源流体的满罐，空罐按原物品顺序留在机器页
    private static void fillFluids(CreativeModeTab.Output output) {
        output.accept(fullTank(Fluids.WATER));
        output.accept(fullTank(Fluids.LAVA));
        for (var oil:ProcessFluids.OILS) output.accept(fullTank(ProcessFluids.get(oil)));
        for (var cold:ProcessFluids.COLD) output.accept(fullTank(ProcessFluids.get(cold)));
        for (var key:MaterialPhases.MATERIALS) output.accept(fullTank(MaterialPhases.liquid(key)));
        for (var gas:ReactorGases.ALL) output.accept(fullTank(gas.fluid()));
        for (var key:MaterialPhases.MATERIALS) output.accept(fullTank(MaterialPhases.vapor(key)));
    }

    static void register() {
        Miststar.TABS.register("miststar", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.miststar"))
                .icon(() -> {
                    // 仅主分页图标使用星之眸模型
                    var icon = Miststar.PDA.get().getDefaultInstance();
                    icon.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(1));
                    return icon;
                })
                .displayItems((p, out) -> fill(Tab.NATURAL, out)).build());
        Miststar.TABS.register("building", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.miststar.building"))
                .icon(() -> Miststar.PANEL.get().asItem().getDefaultInstance())
                .displayItems((p, out) -> fill(Tab.BUILDING, out)).build());
        Miststar.TABS.register("materials", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.miststar.materials"))
                .icon(() -> Miststar.FIBER.get().getDefaultInstance())
                .displayItems((p, out) -> fill(Tab.MATERIALS, out)).build());
        Miststar.TABS.register("minerals", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.miststar.minerals"))
                .icon(() -> Minerals.item("cobalt_ore").getDefaultInstance())
                .displayItems((p, out) -> fill(Tab.MINERALS, out)).build());
        Miststar.TABS.register("machines", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.miststar.machines"))
                .icon(() -> new ItemStack(Wildlife.get(PhaseTank.tank(false,3))))
                .displayItems((p, out) -> fill(Tab.MACHINES, out)).build());
        Miststar.TABS.register("fluids", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.miststar.fluids"))
                .icon(() -> fullTank(Fluids.WATER))
                .displayItems((p, out) -> fillFluids(out)).build());
        Miststar.TABS.register("industrial_parts", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.miststar.industrial_parts"))
                .icon(() -> MachineGuide.item("bronze_gear").getDefaultInstance())
                .displayItems((p, out) -> fill(Tab.INDUSTRIAL_PARTS, out)).build());
        Miststar.TABS.register("food", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.miststar.food"))
                .icon(() -> Wildlife.get("golden_confection").getDefaultInstance())
                .displayItems((p, out) -> fill(Tab.FOOD, out)).build());
        Miststar.TABS.register("tools", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.miststar.tools"))
                .icon(() -> Miststar.PDA.get().getDefaultInstance())
                .displayItems((p, out) -> fill(Tab.TOOLS, out)).build());
        Miststar.TABS.register("creative", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.miststar.creative"))
                .icon(() -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(Cocoon.id("admin_feather"))
                        .orElseGet(Miststar.COMPASS).getDefaultInstance())
                .displayItems((p, out) -> fill(Tab.CREATIVE, out)).build());
        Miststar.TABS.register("models", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.miststar.models"))
                .icon(() -> new ItemStack(Figurines.item(Figurines.KEYS.indexOf("furball"))))
                .displayItems((p, out) -> fill(Tab.MODELS, out)).build());
        Miststar.TABS.register("records", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.miststar.records"))
                .icon(() -> Miststar.DISC.get().getDefaultInstance())
                .displayItems((p, out) -> fill(Tab.RECORDS, out)).build());
        Miststar.TABS.register("spawn_eggs", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.miststar.eggs"))
                .icon(() -> Wildlife.egg("white_auk").getDefaultInstance())
                .displayItems((p, out) -> fill(Tab.EGGS, out)).build());
    }
}
