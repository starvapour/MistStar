package cn.miststar;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.world.level.ItemLike;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;

final class AdminFeatherScreen extends Screen {
    private static final int ICE = 0xFFB3EDFF;
    private static final int[] TINTS = {
        0xFF8EE3A4, 0xFFB8E986, 0xFFFFD887, 0xFF7FD2FF,
        0xFF9AC5FF, 0xFFE6AEFF, 0xFFFFB7D5, 0xFF62EFDA, 0xFFFF9C6B
    };

    record Entry(String key,ItemLike icon,FeatherMachines.Plan machine) {
        Entry(String key,ItemLike icon) { this(key,icon,null); }
    }
    record Group(String key,Entry... entries) {}
    record Page(String key,Group... groups) {}
    private record Point(Entry entry,int x,int y,Component first,Component second) {}
    private record Row(int y,int count) {}
    private record Band(String key,int top,int bottom,int rows) {}
    final Page[] pages={
        new Page("trees",
                new Group("temperate_trees",
                        new Entry("stripe", Miststar.STRIPE_SAPLING.get()),
                        new Entry("common_moonprayer_tree", Wildlife.get(Grove.SEED)),
                        new Entry("longlight_tree_living", Wildlife.get(Grove.SAPLING)),
                        new Entry("moonprayer_ancestor", Wildlife.get(Grove.LEAF)),
                        new Entry("stasis_tree", Wildlife.get(StasisTree.SEED)),
                        new Entry("glimmerstripe_tree", Wildlife.get("glimmerstripe_tree_resin")),
                        new Entry("starphantom_tree", Wildlife.get("starphantom_silver_leaf_sample")),
                        new Entry("chimepipe_tree", Wildlife.get(Chimepipe.PIPE)),
                        new Entry("dawn_mist_tree", Wildlife.get(DawnMist.SEED)),
                        new Entry("ironbark_tree", Wildlife.get(Ironbark.CHIP))),
                new Group("special_trees",
                        new Entry("spire_skein_tree", Wildlife.get(SpireSkein.WHOLE)),
                        new Entry("thunderwood_tree_living", Wildlife.get(Thunderwood.LOG)),
                        new Entry("clearspace_tree", Wildlife.get(Clearspace.SEED)),
                        new Entry("firegod_tree", Wildlife.get(Firegod.SHOOT)),
                        new Entry("thawgrove_tree", Wildlife.get(ThawTree.LEAF)),
                        new Entry("inverted_root_tree", Wildlife.get(InvertedRoot.SAMPLE)),
                        new Entry("ancient_inverted_root_tree", Wildlife.get(InvertedRoot.WOOD)),
                        new Entry("hostwood_tree", Wildlife.get(Hostwood.SAMPLE)),
                        new Entry("spire_tree", Wildlife.get(SpireTree.SEED)),
                        new Entry("ghostface_tree_living", Wildlife.get(Ghostface.SEED)),
                        new Entry("needlewood_tree", Wildlife.get(Needlewood.SEED)),
                        new Entry("rain_canopy_tree", Wildlife.get("rain_canopy_root")),
                        new Entry("sandcastle_tree", Wildlife.get("sandcastle_tree_blossom")),
                        new Entry("dream_pollen_tree", Wildlife.get(DreamPollen.SEED)),
                        new Entry("sea_salt_tree", Wildlife.get("sea_salt_tree_crystals"))),
                new Group("grove",
                        new Entry("seed", Miststar.SAPLING.get()),
                        new Entry("shoot", Miststar.BRANCH.get()),
                        new Entry("tree", Miststar.TREE.get()),
                        new Entry("restore", Miststar.SAC.get()),
                        new Entry("forest", Miststar.BRANCH.get()))),
        new Page("flora",
                new Group("meadow_flora",
                        new Entry("forgewire_vine", Wildlife.get(Forgewire.SEGMENT)),
                        new Entry("heartbind_vine", Wildlife.get(Heartbind.SEGMENT)),
                        new Entry("glass_thread_vine", Wildlife.get(GlassThread.SAMPLE)),
                        new Entry("hollow_vine_flower", Wildlife.get(HollowVine.LEAF)),
                        new Entry("tall_grass", Wildlife.get(TallGrass.ID)),
                        new Entry("bubblecap_mushroom_patch", Wildlife.get(Bubblecap.ID)),
                        new Entry("line_leaf_grass", Wildlife.get("line_leaf_grass")),
                        new Entry("indigo_mat_grass", Wildlife.get("indigo_mat_grass")),
                        new Entry("arcbamboo", Wildlife.get("arcbamboo")),
                        new Entry("cloud_bloom_flower", Wildlife.get("cloud_bloom_flower")),
                        new Entry("hollow_gourd", Wildlife.get("hollow_gourd_sap")),
                        new Entry("adhesive_gourd", Wildlife.get("adhesive_gourd")),
                        new Entry("cracklefruit", Wildlife.get("cracklefruit_spice")),
                        new Entry("vapor_cloud_fruit", Wildlife.get("vapor_cloud_fruit_whole"))),
                new Group("polar_flora",
                        new Entry("snow_membrane", Wildlife.get("snow_membrane_mucilage_sample"))),
                new Group("arid_flora",
                        new Entry("mountain_bristle", Wildlife.get(MountainBristle.SEED)),
                        new Entry("canyon_sideways_sapling", Wildlife.get(CanyonSapling.SAMPLE)),
                        new Entry("cliff_shadow_tree", Wildlife.get("cliff_shadow_tree_fiber_sample")),
                        new Entry("tram_vine", Wildlife.get(TramVine.TUFT)),
                        new Entry("green_vine_fruit", Wildlife.get(Vinefruit.WHOLE)),
                        new Entry("dune_hookvine", Wildlife.get(HookedVine.ID)),
                        new Entry("dune_pattern_grass", Wildlife.get("dune_pattern_grass_specimen")),
                        new Entry("beach_edge_shrub", Wildlife.get("beach_edge_shrub_observation")),
                        new Entry("stone_fissure_moss", Wildlife.get("stone_fissure_moss_sprig")),
                        new Entry("starplate_plant", Wildlife.get(Starplate.ID))),
                new Group("nuclear_flora",
                        new Entry("light_platform", Wildlife.get(LightPlatform.ID)),
                        new Entry("volcanic_sulfur_grass", Wildlife.get("volcanic_sulfur_grass_leaf")),
                        new Entry("cinder_red_mycelial_felt", Wildlife.get("cinder_red_mycelial_felt_tuft_observation"))),
                new Group("water_flora",
                        new Entry("curtain_anemone", Wildlife.get(CurtainAnemone.FROND)),
                        new Entry("primordial_vine", Wildlife.get(PrimordialVine.NOTE)),
                        new Entry("cliff_crack_seedling", Wildlife.get(CliffSeedling.SAMPLE)),
                        new Entry("boat_lotus", Wildlife.get("boat_lotus_pad")),
                        new Entry("jawreed", Wildlife.get("jawreed")),
                        new Entry("dish_bloom", Wildlife.get("dish_bloom")),
                        new Entry("ribbonweed", Wildlife.get("ribbonweed")),
                        new Entry("noctiluca_microbe", Wildlife.get(Noctiluca.DROP)),
                        new Entry("anchorgrass", Wildlife.get("anchorgrass")),
                        new Entry("alga_raft_patch", Wildlife.get(AlgaRaft.DROP)),
                        new Entry("meadow_seagrass", Wildlife.get("meadow_seagrass_dry_leaf")),
                        new Entry("resin_grass", Wildlife.get("resin_grass_resin")),
                        new Entry("white_tower_coral", Wildlife.get("white_tower_coral")),
                        new Entry("seafloor_velvet_colony", Wildlife.get(SeafloorVelvet.DROP)),
                        new Entry("luminous_colony", Wildlife.get("luminous_colony_powder"))),
                new Group("sky_flora",
                        new Entry("stormlink_vine", Wildlife.get(Stormlink.SAMPLE)),
                        new Entry("floating_thornfruit", Wildlife.get(Thornfruit.SEED)),
                        new Entry("floating_trileaf", Wildlife.get("floating_trileaf_specimen")),
                        new Entry("giant_sphere_alga", Wildlife.get("giant_sphere_alga_specimen")))),
        new Page("land",
                new Group("feather_meadow",
                        new Entry("footmaw_drake", Wildlife.get(FootmawDrake.DROP)),
                        new Entry("spiral_snail", Wildlife.get(SpiralSnail.PLATE)),
                        new Entry("bellhart", Wildlife.get("bellhart")),
                        new Entry("pulse_beast", Wildlife.get(PulseBeast.DROP)),
                        new Entry("moss_crawler", Wildlife.get("moss_crawler_turf")),
                        new Entry("wind_tube_knot", Wildlife.get("wind_tube_knot_tube")),
                        new Entry("furball", Miststar.PELT.get()),
                        new Entry("giant", Items.SLIME_BLOCK),
                        new Entry("prism", Items.AMETHYST_SHARD),
                        new Entry("giant_prism", Items.NETHER_STAR)),
                new Group("northern_plains",
                        new Entry("sunback", Wildlife.get("sunback")),
                        new Entry("volt_runner", Items.SADDLE),
                        new Entry("iridescent_armored_drake", Wildlife.get(RainbowDrake.STONE)),
                        new Entry("steppe_carapace_runner", Wildlife.get(PlainsHunter.PLATE)),
                        new Entry("mistjaw_drake", Wildlife.get(MistjawDrake.CLAW))),
                new Group("feather_woods",
                        new Entry("leafback", Wildlife.get("bubble_cap")),
                        new Entry("stonehide", Wildlife.get("stonehide")),
                        new Entry("white_ridge", Items.BONE),
                        new Entry("night_cat", Wildlife.get("night_cat_thread")),
                        new Entry("bonecracker_bird", Wildlife.get(BonecrackerBird.DROP)),
                        new Entry("woodland_plated_beast", Wildlife.get(WoodlandPlatedBeast.DROP)),
                        new Entry("paired_arm_primate", Wildlife.get(PairedArm.DROP)),
                        new Entry("forest_mouse", Wildlife.get("forest_mouse_meat")),
                        new Entry("glide_ghost_mouse", Wildlife.get("glide_ghost_mouse_membrane")),
                        new Entry("starlit_whisker_drake", Wildlife.get(WhiskerDrake.DROP)),
                        new Entry("silk_spider", Wildlife.get(SilkSpider.DROP)),
                        new Entry("silkbind_spider", Wildlife.get("silkbind_spider_silk")),
                        new Entry("roundback_lure_insect", Wildlife.get(LureInsect.DROP)),
                        new Entry("parachute_ant", Wildlife.get(ParachuteAnt.SILK)),
                        new Entry("prism_beetle", Wildlife.get(PrismBeetle.DROP)),
                        new Entry("luminous_threadworm", Wildlife.get(LuminousThreadworm.DROP)),
                        new Entry("fruit_mimic_bug", Wildlife.get(FruitMimicBug.MEAT))),
                new Group("feather_wetland",
                        new Entry("porcelain_fur_beast", Wildlife.get(PorcelainFurBeast.DROP)),
                        new Entry("twin_saw_serpent", Wildlife.get(TwinSawSerpent.DROP))),
                new Group("feather_rainforest",
                        new Entry("prismcoat_beast", Wildlife.get(SpearBeast.TUFT)),
                        new Entry("roseband_kit", Wildlife.get(RosebandKit.DROP)),
                        new Entry("astral_eyestalk", Wildlife.get(AstralEyestalk.DROP)),
                        new Entry("wheelface_beast", Wildlife.get(WheelfaceBeast.DROP)),
                        new Entry("giant_centipede", Wildlife.get(GiantCentipede.DROP)),
                        new Entry("azure_crown_runner", Wildlife.get(AzureRunner.DROP)),
                        new Entry("burrow_trap_beast", Wildlife.get(BurrowTrap.DROP)),
                        new Entry("groundshield_wing_beast", Wildlife.get(Ironwing.DROP)),
                        new Entry("living_vine_octopod", Wildlife.get(LivingVine.DROP)),
                        new Entry("tripod_mantid", Wildlife.get(TripodMantid.LEG)),
                        new Entry("dusk_bark_firefly", Wildlife.get(DuskFirefly.SAMPLE)),
                        new Entry("needle_tree_parasite", Wildlife.get(NeedleParasite.SPECIMEN))),
                new Group("arid_fauna",
                        new Entry("shadow_fox", Wildlife.get("shadow_fox_fur")),
                        new Entry("darkeye_vault_runner", Wildlife.get(Darkeye.DROP)),
                        new Entry("green_vine_snake", Wildlife.get(GreenVineSnake.DROP)),
                        new Entry("mirror_snake", Wildlife.get(MirrorSnake.SAMPLE)),
                        new Entry("salt_grinder_bug", Wildlife.get(SaltGrinder.CLAW)),
                        new Entry("rockplate_giant_drake", Wildlife.get(RockplateGiantDrake.DROP)),
                        new Entry("ruststone_creature", Wildlife.get(Ruststone.SHELL)),
                        new Entry("bone_ant", Wildlife.get("bone_ant_nest_aggregate"))),
                new Group("nuclear_fauna",
                        new Entry("borderland_wisp", Wildlife.get(BorderlandWisp.DROP)),
                        new Entry("emerald_glint_ant", Wildlife.get(GhostfireAnt.DROP)),
                        new Entry("ember_mouse", Wildlife.get(EmberMouse.FUR)),
                        new Entry("silkfoot", Wildlife.get(Silkfoot.BEADS)),
                        new Entry("spirit_tendril_butterfly", Wildlife.get(TendrilButterfly.TENDRIL)),
                        new Entry("black_bounce_mimic", Wildlife.get(BounceMimic.SAMPLE)),
                        new Entry("ember_roller", Wildlife.get("ember_roller_scute")),
                        new Entry("geothermal_drake", Wildlife.get("geothermal_drake_observation"))),
                new Group("polar_fauna",
                        new Entry("snowdisc_quadruped", Wildlife.get(Whiplash.HIDE)),
                        new Entry("spiral_horn_drake", Wildlife.get(SpiralHornDrake.DROP)),
                        new Entry("glacier_shadow_beast", Wildlife.get(FrostShade.SCUTE)),
                        new Entry("frostblood_insect", Wildlife.get(Frostblood.SAMPLE)),
                        new Entry("waveblade_insect", Wildlife.get(Waveblade.DROP)),
                        new Entry("ice_littoral_gel", Wildlife.get(IceLittoralGel.FILM)),
                        new Entry("jointclaw_monkey", Wildlife.get(JointclawMonkey.DROP)),
                        new Entry("snow_crystal_rabbit", Wildlife.get("snow_crystal_rabbit_snow_mucus")),
                        new Entry("snowfield_furball", Wildlife.get(SnowPuff.TUFT))),
                new Group("cave_fauna",
                        new Entry("spring_drake", Wildlife.get(SpringDrake.DROP)),
                        new Entry("cavern_mantis_crab", Wildlife.get(CavernMantisCrab.DROP)),
                        new Entry("living_cavern_spire", Wildlife.get(LivingSpire.SAMPLE)),
                        new Entry("cave_scavenger_beetle", Wildlife.get("cave_scavenger_beetle_specimen")))),
        new Page("waters",
                new Group("coast_fauna",
                        new Entry("marine_furball", Wildlife.get(MarineFurball.DROP)),
                        new Entry("shoal_sandfish", Wildlife.get(ShoalSandfish.DROP)),
                        new Entry("sevenstripe_fish", Wildlife.get("sevenstripe_fish")),
                        new Entry("sand_sponge", Wildlife.get(SandSponge.TISSUE)),
                        new Entry("skeletal_hand_insect", Wildlife.get(HandInsect.DROP)),
                        new Entry("rock_lizard", Wildlife.get(RockLizard.DROP)),
                        new Entry("trident_crab", Wildlife.get(TridentCrab.SHELL)),
                        new Entry("tidal_horseshoe", Wildlife.get(TidalHorseshoe.SHELL)),
                        new Entry("cave_drape_worm", Wildlife.get(DrapeWorm.SAMPLE)),
                        new Entry("mirage_beast", Wildlife.get(MirageBeast.SKIN)),
                        new Entry("foliage_mimic_insect", Wildlife.get(FoliageMimicInsect.DROP))),
                new Group("xiankong_fauna",
                        new Entry("lacquer_borer", Wildlife.get(LacquerBorer.DROP)),
                        new Entry("wandering_prism_wisp", Wildlife.get(PrismWisp.DROP))),
                new Group("shelf_fauna",
                        new Entry("roaming_reef", Wildlife.get("roaming_reef_fragment")),
                        new Entry("cleaner_suckerfish", Wildlife.get("cleaner_suckerfish_observation")),
                        new Entry("fish", Miststar.RAW_FISH.get()),
                        new Entry("aggregate_jellyfish", Wildlife.get("aggregate_jellyfish_colony_fragment")),
                        new Entry("green_beacon_colony", Wildlife.get(GreenBeacon.DROP)),
                        new Entry("baitfish", Wildlife.get(Baitfish.DROP)),
                        new Entry("knotfish", Wildlife.get(Knotfish.DROP)),
                        new Entry("sluicefish", Wildlife.get(Sluicefish.DROP)),
                        new Entry("vine_anemone", Wildlife.get(VineAnemone.DROP)),
                        new Entry("thermocolor_fish", Wildlife.get(ThermocolorFish.DROP)),
                        new Entry("cannon_lobe_fish", Wildlife.get(CannonLobeFish.DROP)),
                        new Entry("cavitation_eel", Wildlife.get(CavitationEel.DROP)),
                        new Entry("ridgeback_fish", Wildlife.get(Ridgeback.RAW)),
                        new Entry("air_sac_jellyfish", Wildlife.get("air_sac_jellyfish_fragment")),
                        new Entry("bell_crown_drifter", Wildlife.get(StormBell.THREAD))),
                new Group("deep_sea_fauna",
                        new Entry("roost", Wildlife.get("roost_leather")),
                        new Entry("bladefin_pelagic_fish", Wildlife.get(Bladefin.FINS)),
                        new Entry("silt_disc_animal", Wildlife.get(SeaDisc.LINING)),
                        new Entry("sand_filter_mollusk", Wildlife.get(SandFilter.MEMBRANE)),
                        new Entry("deep_gel_creature", Wildlife.get(AmbushAnimal.FILM)),
                        new Entry("prismatic_reef_shark", Wildlife.get(PrismaticReefShark.DROP)),
                        new Entry("silt_mimic", Wildlife.get(SiltMimic.DROP)),
                        new Entry("sea_whorl_swarm", Wildlife.get(SeaWhorlSwarm.DROP)),
                        new Entry("ancient_drill_crab", Wildlife.get(AncientDrillCrab.DROP)),
                        new Entry("abyssal_needle_swimmer", Wildlife.get(AmbushAnimal.REMAINS)),
                        new Entry("porous_tubeworm", Wildlife.get(CurrentAnimal.TISSUE)),
                        new Entry("fourarm_current_spinner", Wildlife.get(CurrentAnimal.EDGE)),
                        new Entry("radiant_sea_scorpion", Wildlife.get(RadiantScorpion.SHELL)),
                        new Entry("timewheel_colony", Wildlife.get(Timewheel.LIVE)),
                        new Entry("triple_tube_fish", Wildlife.get("triple_tube_fish_specimen")),
                        new Entry("conetooth_cave_fish", Wildlife.get(Conetooth.DROP)),
                        new Entry("bipolar_eel", Wildlife.get("bipolar_eel_small_bones")),
                        new Entry("longbody_twistworm", Wildlife.get("longbody_twistworm_tissue_sample")),
                        new Entry("rockbed_disc_starfish", Wildlife.get("rockbed_disc_starfish_observation")),
                        new Entry("swellback_whale", Wildlife.get(SwellbackWhale.DROP)),
                        new Entry("sigh_whale", Wildlife.get("sigh_whale_observation")),
                        new Entry("abyssal_lantern_squid", Wildlife.get("abyssal_lantern_squid_sucker_sample")),
                        new Entry("shatterbone_squid", Wildlife.get("shatterbone_squid_bone_fragment")),
                        new Entry("ringfish", Wildlife.get(Ringfish.DROP)),
                        new Entry("aurora_fish", Wildlife.get("aurora_fish_specimen"))),
                new Group("polar_sea_fauna",
                        new Entry("echo_basin_whale", Wildlife.get(EchoBasinWhale.DROP)),
                        new Entry("iceberg_turtle", Wildlife.get("iceberg_turtle_shell_sample")),
                        new Entry("ice_burrower", Wildlife.get(IceBurrower.DROP))),
                new Group("river_fauna",
                        new Entry("leaper", Wildlife.get("leaper")),
                        new Entry("cliff_bubble", Wildlife.get(CliffBubble.DROP)),
                        new Entry("hong_turtle", Wildlife.get(HongTurtle.DROP)),
                        new Entry("fishing_beast", Wildlife.get(FishingBeast.DROP)),
                        new Entry("cascade_bar_mouth", Wildlife.get(CascadeBarMouth.DROP)),
                        new Entry("riffle_grappler", Wildlife.get(RiffleGrappler.DROP)),
                        new Entry("silver_bream", Wildlife.get("silver_bream_meat")),
                        new Entry("mudstripe_fish", Wildlife.get("mudstripe_fish_roe_strand")),
                        new Entry("whitestone_clam", Wildlife.get("whitestone_clam_meat")),
                        new Entry("gilded_crown_turtle", Wildlife.get("gilded_crown_turtle_shell")),
                        new Entry("canopy_fish", Wildlife.get("canopy_fish_bucket")))),
        new Page("sky",
                new Group("birds",
                        new Entry("longneck_raptor", Wildlife.get(LongneckRaptor.DROP)),
                        new Entry("irrigator_drake", Wildlife.get(IrrigatorDrake.MEAT)),
                        new Entry("blue_spine_drake", Wildlife.get(BlueSpineDrake.DROP)),
                        new Entry("crimson_ring_dragonbird", Wildlife.get(Dragonbird.DROP)),
                        new Entry("mottled_plain_vulture", Wildlife.get(MottledPlainVulture.DROP)),
                        new Entry("flutebeak_crane", Wildlife.get(FlutebeakCrane.DROP)),
                        new Entry("grey_ring_crane", Wildlife.get(GreyRingCrane.DROP)),
                        new Entry("sea_crow", Wildlife.get(SeaCrow.DROP)),
                        new Entry("white_auk", Wildlife.get("auk_egg")),
                        new Entry("glow_eye_vulture", Wildlife.get(GlowEyeVulture.FEATHER)),
                        new Entry("celestial_songbird", Wildlife.get("celestial_songbird_feather")),
                        new Entry("polar_gull", Wildlife.get("polar_gull_feather")),
                        new Entry("mistwing_luan", Wildlife.get(MistwingLuan.DROP)),
                        new Entry("gilded_cliff_bird", Wildlife.get(GildedCliffBird.DROP)),
                        new Entry("taiji_bird", Wildlife.get("taiji_bird_wing_observation"))),
                new Group("clouds",
                        new Entry("canopy_fanback_giant", Wildlife.get(CanopyFanbackGiant.DROP)),
                        new Entry("living_flying_disc", Wildlife.get(LivingFlyingDisc.DROP)),
                        new Entry("pale_hover_orb", Wildlife.get(SkyReaper.REMAINS)),
                        new Entry("eclipse_bee", Wildlife.get(EclipseBee.SHELL)),
                        new Entry("eclipse_colony", Wildlife.get(EclipseColony.PLATE)),
                        new Entry("cloud_swallow", Wildlife.get("cloud_dew")),
                        new Entry("thunder_shock", Wildlife.get("thunder_shock_condensate")),
                        new Entry("flicker_mist", Wildlife.get("flicker_mist_egg")),
                        new Entry("strata_wing_drake", Wildlife.get(StrataWingDrake.DROP)),
                        new Entry("glowdance_insect", Wildlife.get(GlowdanceInsect.DROP)),
                        new Entry("xiankong_halo", Wildlife.get(HaloDrift.DROP)),
                        new Entry("shimmer_mote_colony", Wildlife.get(ShimmerMoteColony.DROP)),
                        new Entry("sea_glow_swarm", Wildlife.get(SeaGlowSwarm.DROP)),
                        new Entry("pelagic_wind_dancer", Wildlife.get(PelagicWindDancer.DROP)),
                        new Entry("branchstreamer", Wildlife.get(Branchstreamer.DROP)),
                        new Entry("prism_dancer", Wildlife.get(PrismDancer.DROP)),
                        new Entry("goldscale_butterfly", Wildlife.get(GoldscaleButterfly.DROP)),
                        new Entry("drumwing_butterfly", Wildlife.get(Drumwing.DROP)),
                        new Entry("crooked_tube_gnat", Wildlife.get(CrookedTubeGnat.DROP)),
                        new Entry("rotorwing_gnat", Wildlife.get(RotorwingGnat.DROP)),
                        new Entry("nightglow_butterfly", Wildlife.get("nightglow_butterfly_wing"))),
                new Group("cloud_vault_fauna",
                        new Entry("sea_jet_hunter", Wildlife.get(SeaJetHunter.DROP)),
                        new Entry("sky_light_filter_volume", Wildlife.get(SkyLightFilter.DROP)),
                        new Entry("phantom_plume_qiyi", Wildlife.get(PhantomPlumeQiyi.DROP)),
                        new Entry("pinnacle_bird", Wildlife.get(PinnacleBird.DROP)),
                        new Entry("sky_cone_snail", Wildlife.get(SkyConeSnail.DROP)))),
        new Page("cosmos",
                new Group("tianyuan_shiji",
                        new Entry("primordial_origin", Wildlife.get(PrimordialOrigin.DROP)),
                        new Entry("ancient_tianyuan_crystal_folk", Wildlife.get(TianyuanRecord.DROP)),
                        new Entry("tianyuan_common_abyssfolk", Wildlife.get(Abyssfolk.DROP)),
                        new Entry("tianyuan_ringeye_folk", Wildlife.get(Ringeye.DROP)),
                        new Entry("tianyuan_sightwright", Wildlife.get(Sightwright.DROP)),
                        new Entry("tianyuan_star_envoy", Wildlife.get(StarEnvoy.DROP)),
                        new Entry("quartz_edge_butterfly", Wildlife.get(QuartzEdgeButterfly.DROP)),
                        new Entry("crowned_refuge_folk", Wildlife.get(RefugeLink.DROP)),
                        new Entry("dull_sedge", Wildlife.get(DullSedge.ID)),
                        new Entry("magnet_grass", Wildlife.get("magnet_grass_observation")),
                        new Entry("hover_seed", Wildlife.get(HoverSeed.DROP)),
                        new Entry("stasis_decomposer_colony_dome", Wildlife.get(StasisDecomposer.DROP)),
                        new Entry("cloud_weaver", Wildlife.get(SkybridgeFlyer.FILM)),
                        new Entry("jixing_glider", Wildlife.get(SkybridgeFlyer.VANE))),
                new Group("alien_worlds",
                        new Entry("lingting", Wildlife.get(Lingting.DROP)),
                        new Entry("highforest_shell_grove", Wildlife.get(Highforest.BUD)),
                        new Entry("hakun_sky_drifter", Wildlife.get("hakun_sky_drifter_observation")),
                        new Entry("chaka_creature", Wildlife.get("chaka_creature_observation")),
                        new Entry("shifting_hound", Wildlife.get("shifting_hound_observation")),
                        new Entry("glimmer_sheet_folk", Wildlife.get(GlimmerSheet.DROP)),
                        new Entry("ocean_star_folk", Wildlife.get(OceanStarFolk.DROP)),
                        new Entry("dusk_carpet_colony", Wildlife.get(DuskCarpet.ID)),
                        new Entry("sea_chaff_bug", Wildlife.get(SeaChaffBug.DROP)),
                        new Entry("flute_beast", Wildlife.get(OceanStock.PORTION)),
                        new Entry("island_lizard", Wildlife.get(OceanStock.CUT)),
                        new Entry("watermoon_cloud_folk", Wildlife.get(CloudFolk.DROP)),
                        new Entry("watermoon_surface_mat", Wildlife.get(WatermoonMat.ID)),
                        new Entry("mercury_wing_butterfly", Wildlife.get(MercuryWing.DROP)),
                        new Entry("horizon_579", Wildlife.get(HorizonFolk.DROP)),
                        new Entry("silver_crystal_vortex", Wildlife.get(SilverCrystalVortex.DROP)),
                        new Entry("nightmare_drake", Wildlife.get(NightmareDrake.DROP)),
                        new Entry("living_mist_fen", Wildlife.get(MistFen.DROP)),
                        new Entry("iridescent_star_folk", Wildlife.get(IrisRecord.DROP)),
                        new Entry("driftform_soft_ripple_specimen", Wildlife.get(DriftLens.DROP)),
                        new Entry("black_mountain_folk", Wildlife.get(BlackMountainFolk.DROP)),
                        new Entry("siphon_algae", Wildlife.get(SiphonAlgae.ID)),
                        new Entry("cryogenic_beast", Wildlife.get(CryogenicBeast.FUR)),
                        new Entry("cryogenic_flag_symbiont", Wildlife.get(FlagSymbiont.VEIL))),
                new Group("star_civilizations",
                        new Entry("endseer", Wildlife.get(Endseer.DROP)),
                        new Entry("dark_lantern", Wildlife.get(DarkLantern.DROP)),
                        new Entry("yixing_civilian_species", Wildlife.get(Yixing.DROP)),
                        new Entry("eversleeper", Wildlife.get(Eversleeper.DROP)),
                        new Entry("eraser_construct_neutral", Wildlife.get(Eraser.DROP)),
                        new Entry("moonclack_species", Wildlife.get(Moonclack.DROP)),
                        new Entry("star_gatherer", Wildlife.get(StarGatherer.DROP)),
                        new Entry("youhai_folk", Wildlife.get(Youhai.DROP)),
                        new Entry("crystal_whisperer_folk", Wildlife.get(Whisperer.DROP)),
                        new Entry("ironspine", Wildlife.get(Ironspine.DROP)),
                        new Entry("inkshade", Wildlife.get(Inkshade.DROP)),
                        new Entry("cranial_dome_folk", Wildlife.get(CranialDome.DROP)),
                        new Entry("oronde_villager", Wildlife.get(OrondeVillager.DROP)),
                        new Entry("vinefolk", Wildlife.get(Vinefolk.DROP)),
                        new Entry("trifocal_folk", Wildlife.get(Trifocal.DROP)),
                        new Entry("millennium_bi", Wildlife.get(MillenniumBi.DROP)),
                        new Entry("clan_wake_record", Wildlife.get(WakeRecord.DROP)),
                        new Entry("ringworld_orb", Wildlife.get(RingworldOrb.DROP)),
                        new Entry("imitation_vessel", Wildlife.get(ImitationVessel.DROP)),
                        new Entry("star_elf", Wildlife.get(StarElf.DROP)),
                        new Entry("stellar_plasma_folk", Wildlife.get(CrystalSoul.CODEX)),
                        new Entry("quasar_gel_folk", Wildlife.get(QuasarGel.DROP)),
                        new Entry("magnet_melt_folk", Wildlife.get(MeltLink.DROP)),
                        new Entry("light_excavator", Wildlife.get(LightExcavator.DROP))),
                new Group("space_life",
                        new Entry("origin_spore_drifting_cloud", Wildlife.get(OriginSpore.DROP)),
                        new Entry("stellar_migrant_avian", Wildlife.get("stellar_migrant_feather")),
                        new Entry("stellar_aurora_drifter", Wildlife.get(AuroraDrifter.DROP)),
                        new Entry("string_flash_swarm", Wildlife.get(StringFlash.CHART)),
                        new Entry("fractal_veil_dust", Wildlife.get(FractalDust.SILK)),
                        new Entry("stellar_echo_mote", Wildlife.get(EchoMote.DROP)),
                        new Entry("celestial_demon", Wildlife.get("celestial_demon_observation")),
                        new Entry("flowing_crystal", Wildlife.get(FlowingCrystal.SHARD)),
                        new Entry("crystal_fall", Items.NETHER_STAR),
                        new Entry("giant_crystal_fall", Wildlife.get("flowing_crystal_chestplate")))),
        new Page("civilization",
                new Group("boss_trials",
                        new Entry("boss_changming", Figurines.changming()),
                        new Entry("boss_xinglan", Figurines.xinglan())),
                new Group("hengguang_split_bodies",
                        new Entry("library_spirit", Wildlife.get(LibrarySpirit.DROP)),
                        new Entry("coldflame_mistbird", Wildlife.get(ColdflameMistbird.TRACE)),
                        new Entry("neural_helix_tree", Wildlife.get(NeuralTree.SAMPLE)),
                        new Entry("ascending_cloud", Wildlife.get(AscendingCloud.DROP))),
                new Group("npc_roles", npcRoles()),
                new Group("field_settlements", settlements())),
        new Page("machines",machines()),
        new Page("tools",
                new Group("survey",
                        new Entry("unlock_all", Items.KNOWLEDGE_BOOK),
                        new Entry("lock_all", Items.BARRIER),
                        new Entry(AdminFeather.MERCHANT_MAX, Miststar.RED_COIN.get()),
                        new Entry("weather", Items.CLOCK),
                        new Entry("cocoon_sky", Items.ENDER_EYE),
                        new Entry("fill_10_figurines", Figurines.item(9)),
                        new Entry("fill_100_figurines", Figurines.item(99)),
                        new Entry("fill_figurines", Figurines.item(Figurines.KEYS.indexOf("furball"))),
                        new Entry("clear_figurines", Items.ITEM_FRAME)),
                new Group("transit",
                        new Entry("wormhole", Items.END_CRYSTAL),
                        new Entry("truck", Items.MINECART),
                        new Entry("moon_return", Items.COMPASS),
                        new Entry("reset_star", Items.RECOVERY_COMPASS),
                        new Entry("to_ice", Items.PACKED_ICE),
                        new Entry("to_fire", Items.LAVA_BUCKET),
                        new Entry("to_storm", Items.LIGHTNING_ROD),
                        new Entry("to_cocoon", Items.NETHER_STAR))),
    };

    private static Group[] machines() {
        var groups=new LinkedHashMap<String,List<Entry>>();
        for (var plan:FeatherMachines.PLANS)
            groups.computeIfAbsent(plan.group(),s->new ArrayList<>()).add(
                    new Entry(plan.action(),plan.icon().apply(plan.minimum()),plan));
        return groups.entrySet().stream().map(e->new Group("machine_"+e.getKey(),e.getValue().toArray(Entry[]::new)))
                .toArray(Group[]::new);
    }

    private static Entry[] npcRoles() {
        var entries=new ArrayList<Entry>();
        for (var role:NpcRole.values()) {
            var egg=net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("miststar",role.id+"_spawn_egg");
            entries.add(new Entry("npc_"+role.id,net.minecraft.core.registries.BuiltInRegistries.ITEM.get(egg)));
        }
        return entries.toArray(Entry[]::new);
    }

    private static Entry[] settlements() {
        var entries=new ArrayList<Entry>();
        for (var site:Settlement.values()) entries.add(new Entry("site_"+site.id,switch (site) {
            case BERTH -> Items.BARREL;
            case WATCH -> Items.SPYGLASS;
            case MEMORIAL -> Items.STONE_BRICKS;
            case ALTAR -> Items.LECTERN;
            case CAMP -> Items.CAMPFIRE;
            case OUTPOST -> Items.BONE_BLOCK;
            case LOFT -> Items.LIGHTNING_ROD;
            case DOCK -> Items.CHAIN;
            case TEA -> Items.PINK_WOOL;
            case LAB -> Items.CARTOGRAPHY_TABLE;
            case CLINIC -> Items.BREWING_STAND;
            case FERRY -> Items.LANTERN;
            case DYE -> Items.CAULDRON;
        }));
        entries.add(new Entry(Bank.OUTPOST,Items.QUARTZ_BRICKS));
        return entries.toArray(Entry[]::new);
    }

    private final List<Point> points=new ArrayList<>();
    private final List<Row> rows=new ArrayList<>();
    private final List<Band> bands=new ArrayList<>();
    private int page,span,tall;
    private static int grade=FeatherMachines.AUTO;
    private double cx,cy,zoom,downX,downY;
    private boolean pressing,moved;
    private static final int TOP=47;

    private AdminFeatherScreen() { super(Component.translatable("item.miststar.admin_feather")); }
    static void open() { Minecraft.getInstance().setScreen(new AdminFeatherScreen()); }
    @Override public boolean isPauseScreen() { return false; }
    private Component label(String key) { return Component.translatable("projection.miststar."+key); }
    private boolean machinePage() { return pages[page].key.equals("machines"); }
    private int top() { return machinePage()?TOP+21:TOP; }
    private int bottom() { return height-27; }

    @Override protected void init() {
        points.clear();
        rows.clear();
        bands.clear();
        // 按视口比例选择列数，同一分组跨多行时只在左侧显示一次组名
        int columns=1;
        double best=0;
        int longest=0;
        int groupCount=pages[page].groups.length;
        for (var group:pages[page].groups) longest=Math.max(longest,group.entries.length);
        if (machinePage()) columns=Math.clamp((width-102)/68,3,12);
        else for (int n=pages[page].key.equals("tools")?4:1;n<=longest;n++) {
            int lines=0;
            for (var group:pages[page].groups) lines+=Math.ceilDiv(group.entries.length,columns(group,n));
            double totalH=lines*49+Math.max(0,groupCount-1)*10;
            double scale=Math.min(1.25,Math.min((width-26.)/(76+n*68),(bottom()-TOP-6.)/totalH));
            if (scale>=best) { best=scale; columns=n; }
        }
        int y=0;
        span=0;
        for (int g=0;g<groupCount;g++) {
            var group=pages[page].groups[g];
            int startY=y;
            int lineCount=0;
            int perRow=columns(group,columns);
            for (int i=0;i<group.entries.length;i+=perRow) {
                int count=Math.min(perRow,group.entries.length-i);
                rows.add(new Row(y,count));
                for (int j=0;j<count;j++) points.add(point(group.entries[i+j],110+j*68,y));
                span=Math.max(span,76+count*68);
                y+=49;
                lineCount++;
            }
            bands.add(new Band(group.key,startY,y-49,lineCount));
            if (g+1<groupCount) y+=10;
        }
        tall=y+(machinePage()?4:0);
        fit();
    }

    // 换行只在建页时计算。平衡两行像素宽度，保留同一机型后面的编号。
    private Point point(Entry entry,int x,int y) {
        Component title=entry.machine==null?label(entry.key):entry.machine.label();
        if (entry.machine!=null && font.width(title)>62) {
            String text=title.getString();
            int cut=-1,best=font.width(title);
            for (int i=text.indexOf(' ');i>0;i=text.indexOf(' ',i+1)) {
                if (i+1>=text.length() || Character.isDigit(text.charAt(i+1))) continue;
                int pixels=Math.max(font.width(text.substring(0,i)),font.width(text.substring(i+1)));
                if (pixels<best) { best=pixels; cut=i; }
            }
            if (cut>0) return new Point(entry,x,y,Component.literal(text.substring(0,cut)),
                    Component.literal(text.substring(cut+1)));
        }
        return new Point(entry,x,y,title,null);
    }

    private int columns(Group group,int adaptive) {
        // 保持通用操作、手办收藏和传送的四列布局，居民组随窗口宽度换行
        return group.key.equals("survey") || group.key.equals("transit") ? 4 : adaptive;
    }

    private void fit() {
        zoom=Math.min(1.25,(width-26.)/span);
        if (!machinePage()) zoom=Math.min(zoom,(bottom()-TOP-6.)/tall);
        cx=(width-span*zoom)/2;
        cy=machinePage() && tall*zoom>bottom()-top()?top()+20*zoom:middle();
        pressing=false;
    }

    private double middle() { return (top()+bottom()-(tall-49)*zoom)/2-5*zoom; }
    private boolean inside(double x,double y) { return x>=9 && x<width-9 && y>=top() && y<bottom(); }
    private Entry hit(double x,double y) {
        if (inside(x,y)) for (var q:points)
            if (Math.abs((x-cx)/zoom-q.x)<33 && (y-cy)/zoom-q.y>-17
                    && (y-cy)/zoom-q.y<(q.second==null?27:32)) return q.entry;
        return null;
    }
    private void change(int index) {
        page=Math.floorMod(index,pages.length);
        init();
    }
    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        if (key==GLFW.GLFW_KEY_LEFT || key==GLFW.GLFW_KEY_RIGHT) {
            change(page+(key==GLFW.GLFW_KEY_LEFT ? -1 : 1));
            return true;
        }
        return super.keyPressed(key,scan,modifiers);
    }
    @Override public boolean mouseClicked(double x,double y,int button) {
        if (button==2) { fit(); return true; }
        if (button==1) { onClose(); return true; }
        if (button!=0) return false;
        if (y>=24 && y<TOP && x>=10 && x<width-10) {
            change((int)((x-10)*pages.length/(width-20)));
            return true;
        }
        if (machinePage() && y>=TOP && y<top() && x>=10 && x<width-10) {
            grade=(int)((x-10)*(FeatherMachines.ICE+2)/(width-20))-1;
            return true;
        }
        pressing=inside(x,y);
        moved=false;
        downX=x;
        downY=y;
        return pressing;
    }
    @Override public boolean mouseDragged(double x,double y,int button,double dx,double dy) {
        if (button!=0 || !pressing) return false;
        if (Math.hypot(x-downX,y-downY)>3) moved=true;
        if (moved) { cx+=dx; cy+=dy; constrain(); }
        return true;
    }
    private void constrain() {
        cx=Math.clamp(cx,30-span*zoom,width-30);
        if (machinePage()) {
            cy=tall*zoom<=bottom()-top()?middle():Math.clamp(cy,bottom()-(tall-20)*zoom,top()+20*zoom);
        } else cy=Math.clamp(cy,TOP+12-(tall-49)*zoom,bottom()-12);
    }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        if (!inside(x,y)) return false;
        if (machinePage() && !hasControlDown()) {
            cy+=dy*49*zoom;
            constrain();
            moved=true;
            return true;
        }
        double old=zoom;
        zoom=Math.clamp(zoom*Math.pow(1.2,dy),Math.min(.25,zoom),2.5);
        cx=x+(cx-x)*zoom/old;
        cy=y+(cy-y)*zoom/old;
        constrain();
        moved=true;
        return true;
    }
    @Override public boolean mouseReleased(double x,double y,int button) {
        if (!pressing || button!=0) return false;
        pressing=false;
        var entry=hit(x,y);
        if (moved || entry==null || entry!=hit(downX,downY)) return true;
        if (entry.machine!=null) {
            int tier=entry.machine.grade(grade);
            minecraft.player.connection.sendCommand(AdminFeather.COMMAND+" "+entry.key+(tier<0?"":" "+tier));
            onClose();
            return true;
        }
        if (entry.key.equals("cocoon_sky")) {
            if (minecraft.level.dimension()==Cocoon.KEY) minecraft.setScreen(new CocoonSkyScreen(this));
            else minecraft.player.displayClientMessage(Component.translatable("admin.miststar.sky_unavailable"),true);
            return true;
        }
        if (entry.key.equals("weather")) {
            minecraft.setScreen(new WeatherScreen(this));
            return true;
        }
        if (entry.key.equals("clear_figurines")) {
            var owner=minecraft.player;
            var dialog=new net.minecraft.client.gui.screens.ConfirmScreen(ok->{
                if (minecraft.player!=owner || minecraft.getConnection()!=owner.connection) return;
                if (ok) owner.connection.sendCommand(AdminFeather.COMMAND+" clear_figurines confirm");
                minecraft.setScreen(ok?null:this);
            },label(entry.key),Component.translatable("admin.miststar.figurines_clear_warning"),
                    label(entry.key),net.minecraft.network.chat.CommonComponents.GUI_CANCEL);
            minecraft.setScreen(dialog);
            dialog.setDelay(10);
            return true;
        }
        if (entry.key.equals("reset_star")) {
            if (minecraft.level.dimension()==Transit.STAR || Transit.home(minecraft.level)) {
                minecraft.player.displayClientMessage(Component.translatable("reset.miststar.outside"),true);
                onClose();
                return true;
            }
            var connection=minecraft.player.connection;
            connection.sendCommand(AdminFeather.COMMAND+" reset_star");
            var dialog=new net.minecraft.client.gui.screens.ConfirmScreen(ok->{
                if (minecraft.getConnection()==connection) connection.sendCommand(AdminFeather.COMMAND+" reset_star "+(ok?"confirm":"cancel"));
                minecraft.setScreen(ok?null:this);
            },Component.translatable("reset.miststar.title"),Component.translatable("reset.miststar.warning"),
                    Component.translatable("reset.miststar.confirm"),net.minecraft.network.chat.CommonComponents.GUI_CANCEL);
            minecraft.setScreen(dialog);
            dialog.setDelay(30);
            return true;
        }
        if(entry.key.equals(SpireSkein.ID) && (hasControlDown() || hasShiftDown())){
            minecraft.player.connection.sendCommand(AdminFeather.COMMAND+" "+entry.key+(hasControlDown()?" full":" section"));
            onClose();
            return true;
        }
        if(entry.key.equals(RoamingReef.ID) && (hasShiftDown() || hasControlDown())){
            minecraft.player.connection.sendCommand(AdminFeather.COMMAND+" "+entry.key+(hasShiftDown()?" fission":" settle"));
            onClose();
            return true;
        }
        if(hasControlDown() && (entry.key.equals(FruitMimicBug.ID) || entry.key.equals(ReactiveFlora.FRUIT))){
            String mode=entry.key.equals(ReactiveFlora.FRUIT)?" tree":hasShiftDown()?" larva":" melon";
            minecraft.player.connection.sendCommand(AdminFeather.COMMAND+" "+entry.key+mode);
            onClose();
            return true;
        }
        boolean young=entry.key.equals(AzureRunner.ID) && hasShiftDown()
                || entry.key.equals(CavernMantisCrab.ID) && hasControlDown() && !hasShiftDown();
        boolean adult=entry.key.equals(CurrentAnimal.TUBE) && hasShiftDown();
        if(entry.key.equals(OceanSquid.SHATTER_ID) && hasControlDown())young=true;
        boolean pair=entry.key.startsWith("npc_") && hasShiftDown();
        minecraft.player.connection.sendCommand(AdminFeather.COMMAND+" "+entry.key+(pair?" pair":adult?" adult":young?" young":""));
        onClose();
        return true;
    }

    private void caption(GuiGraphics g,Component text,int x,int y,int space,int color) {
        float scale=Math.min(1f,(float)space/Math.max(1,font.width(text)));
        g.pose().pushPose();
        g.pose().translate(x,y,0);
        g.pose().scale(scale,scale,1);
        g.drawCenteredString(font,text,0,0,color);
        g.pose().popPose();
    }

    @Override public void renderBackground(GuiGraphics g,int x,int y,float delta) {
        int tint=TINTS[page];
        g.fillGradient(0,0,width,height,0xD0031020,0xF0071425);
        g.renderItem(minecraft.player.getMainHandItem().getItem() instanceof AdminFeather
                ? minecraft.player.getMainHandItem() : minecraft.player.getOffhandItem(),12,4);
        g.drawString(font,title,33,8,ICE);
        g.drawString(font,Math.round(zoom*100)+"%",width-43,8,tint);
        for (int i=0;i<pages.length;i++) {
            int l=10+i*(width-20)/pages.length,r=10+(i+1)*(width-20)/pages.length;
            g.fill(l,24,r-1,44,i==page ? 0xFF24506A : 0xE411293C);
            if (i==page) g.fill(l,42,r-1,44,tint);
            caption(g,label(pages[i].key),(l+r)/2,30,r-l-5,i==page ? tint : ICE);
        }
        if (machinePage()) {
            int count=FeatherMachines.ICE+2;
            for (int i=0;i<count;i++) {
                int l=10+i*(width-20)/count,r=10+(i+1)*(width-20)/count;
                boolean selected=i==grade+1;
                g.fill(l,TOP,r-1,top()-3,selected?0xFF24506A:0xE411293C);
                if (selected) g.fill(l,top()-5,r-1,top()-3,tint);
                var tier=i==0 || i==count-1?FeatherMachines.gradeName(i-1)
                        :label("build_grade_"+MachineGuide.TIERS.get(i-1));
                caption(g,tier,(l+r)/2,TOP+5,r-l-5,selected?tint:ICE);
            }
        }
        g.fill(9,top(),width-9,bottom(),0xE0061725);
        g.enableScissor(9,top(),width-9,bottom());
        var hot=hit(x,y);
        g.pose().pushPose();
        g.pose().translate(cx,cy,0);
        g.pose().scale((float)zoom,(float)zoom,1);
        for (var band:bands) {
            int mid=(band.top+band.bottom)/2;
            // 长产线分组滚动时，在当前可见的几行中间保留一处组名
            if (machinePage() && band.rows>1) {
                int first=Math.max(band.top,(int)Math.ceil((top()-cy)/zoom)+7);
                int last=Math.min(band.bottom,(int)Math.floor((bottom()-cy)/zoom)-7);
                if (first<=last) mid=(first+last)/2;
            }
            caption(g,label(band.key),35,mid-4,66,tint);
            if (band.rows>1) g.vLine(73,band.top,band.bottom,0xFF376278);
        }
        for (var row:rows) g.hLine(73,110+(row.count-1)*68,row.y,0xFF376278);
        for (var q:points) {
            if (cy+(q.y+32)*zoom<top() || cy+(q.y-16)*zoom>bottom()) continue;
            boolean active=hot==q.entry;
            var plan=q.entry.machine;
            boolean display=plan!=null && plan.display(grade);
            PdaScreen.hex(g,q.x,q.y,15,active ? 0xFFFFFFFF : display ? 0xFF78909F : tint);
            PdaScreen.hex(g,q.x,q.y,14,active ? 0xFF326883 : 0xFF122E40);
            var icon=plan==null?q.entry.icon:plan.icon().apply(plan.grade(grade));
            g.renderItem(icon.asItem().getDefaultInstance(),q.x-8,q.y-8);
            int color=active?tint:display?0xFFA4B9C6:ICE;
            caption(g,q.first,q.x,q.y+(q.second==null?15:14),plan==null?65:62,color);
            if (q.second!=null) caption(g,q.second,q.x,q.y+23,62,color);
        }
        g.pose().popPose();
        if (machinePage() && tall*zoom>bottom()-top()) {
            int h=bottom()-top();
            int y1=top()+(int)((top()+20*zoom-cy)*h/(tall*zoom));
            g.fill(width-13,y1,width-10,y1+Math.max(4,(int)(h*h/(tall*zoom))),tint);
        }
        g.disableScissor();
        var hint=hot==null ? label(machinePage()?"machine_navigation":"navigation")
                : hot.machine==null ? Component.translatable("admin.miststar."+hot.key)
                : Component.translatable("admin.miststar.machine_hint",hot.machine.description(grade));
        caption(g,hint,width/2,height-17,width-20,hot==null ? ICE : tint);
    }
}
