package cn.miststar;

import io.netty.buffer.ByteBuf;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.joml.Matrix4f;

final class Survey {
    private static final List<String> LEGACY=List.of("grove","stripe","jawreed","arcbamboo","ribbonweed","anchorgrass",
            "fish","leaper","roost","white_auk","sunback","bellhart","volt_runner","leafback","stonehide",
            "white_ridge","night_cat","furball","star_eye","shuanglin","gangli","qingshang","cloud_swallow","thunder_shock","flicker_mist");
    static final Set<String> SKY=Set.of("star_eye","shuanglin","gangli","qingshang","nie","chi","cang","jie","qiong","yu","sun");
    static final Set<String> COCOON=Set.of(Architect.ID,DarkVoice.ID,TianyuanNexus.ID,DormantSentinel.ID,FalseStar.ID,VelocityFold.ID,SoulModulator.ID,Cocoon.LATTICE,Cocoon.ENZYME,"universe_end",PulsarTree.ID,CanopyPassage.ID);
    private static final String MEMORY="cocoon_sky";
    static final Set<String> PLANTS=Set.of(NeuralTree.ID,SeafloorVelvet.ID,Vinefruit.ID,Bubblecap.ID,SpireSkein.ID,StasisTree.ID,TallGrass.ID,HollowVine.ID,PrimordialVine.ID,CurtainAnemone.ID,SpireTree.ID,MountainBristle.ID,Ghostface.ID,Stormlink.ID,Firegod.ID,GlassThread.ID,CanyonSapling.ID,CliffSeedling.ID,Thunderwood.ID,CliffShadowTree.ID,"snow_membrane",TramVine.ID,Forgewire.ID,InvertedRoot.ID,Hostwood.ID,Needlewood.ID,DreamPollen.ID,Chimepipe.ID,DawnMist.ID,Clearspace.ID,Grove.MOON,Grove.LIGHT,Grove.ELDER,Ironbark.ID,ThawTree.ID,CoastalFlora.FELT,"meadow_seagrass",Starplate.ID,"light_platform","cracklefruit","dull_sedge",Highforest.ID,"dusk_carpet_colony","watermoon_surface_mat","siphon_algae","magnet_grass","volcanic_sulfur_grass","beach_edge_shrub",LuminousColony.ID,Frontier.SAND,Frontier.GRASS,Frontier.GLOW,"line_leaf_grass","starphantom_tree","sea_salt_tree","cloud_bloom_flower","adhesive_gourd","white_tower_coral","vapor_cloud_fruit","rain_canopy_tree","resin_grass","indigo_mat_grass","stone_fissure_moss","dish_bloom");
    static final Set<String> KEYS, SCANNABLE, PLACES;
    static final String INDIGO_FARMING="indigo_farming", GIANT_FRUIT="giant_fruit";
    private static final Map<String,String> GIANT_ORIGINS=Map.of(
            NativeCrops.GIANT,IrrigatorDrake.ID,NativeCrops.GIANT_VINE,Vinefruit.ID,
            NativeCrops.GIANT_CRACKLE,"cracklefruit",NativeCrops.GIANT_GOURD,Geocarp.ID);
    record Cultivar(String entry,String species,String seed,String crop,String sample) {}
    static final List<Cultivar> CULTIVARS=List.of(
            new Cultivar("line_leaf_farming","line_leaf_grass","line_leaf_grass_seeds","line_leaf_grass_crop","tall_line_leaf_grass"),
            new Cultivar("dune_pattern_farming",Frontier.GRASS,"dune_pattern_grass_seeds","dune_pattern_grass_crop","tall_dune_pattern_grass"),
            new Cultivar("resin_farming","resin_grass","resin_grass_seeds","resin_grass_crop","tall_resin_grass"),
            new Cultivar("bubblecap_farming",Bubblecap.ID,Bubblecap.FOOD,FieldMushrooms.BED,FieldMushrooms.GIANT),
            new Cultivar("cracklefruit_farming","cracklefruit",FieldCrackle.SEEDS,FieldCrackle.TRELLIS,FieldCrackle.TRELLIS),
            new Cultivar("cloud_bloom_farming","cloud_bloom_flower",BloomSeed.PARASOL,FieldBlooms.CROP,FieldBlooms.RAINBOW));
    private static final Map<String,String> SEED_ENTRIES, CULTIVATED_PLANTS;
    static {
        var seeds=new HashMap<String,String>();
        var plants=new HashMap<String,String>();
        for (var field:CULTIVARS) {
            seeds.put(field.seed,field.entry);
            // 叶衣龙背上也能剪到泡菌株，保留已有的双物种解锁。
            if (!field.seed.equals(Bubblecap.FOOD)) plants.put(field.seed,field.species);
            plants.put(field.crop,field.species);
            plants.put(field.sample,field.species);
        }
        SEED_ENTRIES=Map.copyOf(seeds);
        CULTIVATED_PLANTS=Map.copyOf(plants);
    }
    static final Set<String> FIELD_GEAR=Set.of(
            "thorn_blowpipe", "thorn_dart", "venom_dart", "frost_dart",
            "bounce_sling", "spinner_boomerang", "ghost_mouse_glider", "thornfruit_jet_pack",
            "canopy_pulse_wings", "canopy_star_wings", "bellhart_pillow", "thaw_caddy", "remedy_case",
            "skyprint_slate", "wake_fins", "brachiation_grips", "snow_skim",
            "stone_mooring", "needle_lanyard", "tail_feeler", "stasis_jar",
            "lacquer_line", "bone_compass", "spire_divider", "shoal_gauge", "sifting_frame", "beak_ewer",
            "wing_spanner", "tritube_nozzle",
            FieldArchery.SHORT,FieldArchery.SEA,FieldArchery.LONG,FieldArchery.FIRE,FieldArchery.SILK,
            FieldArchery.SEEK,FieldArchery.ECHO,FieldArchery.ARC,
            "sliding_glass_door","sliding_glass_trapdoor","flowing_crystal_door","flowing_crystal_trapdoor");

    static final List<String> AEROSPACE=List.of("lunar_voyage","lunar_shuanglin","lunar_gangli","lunar_qingshang");
    // 同一组共用一个图鉴标题，工艺图保留每件实物的独立配方
    static final Map<String,List<String>> GEAR_PAGES=gearPages();
    static final Map<String,List<String>> MULTI_RECIPES=multiRecipes();
    private static final List<String> FLIGHT=List.of("ghost_mouse_glider","thornfruit_jet_pack","canopy_pulse_wings","canopy_star_wings");
    private static final Set<String> COMPONENTS=java.util.stream.Stream.concat(
            GEAR_PAGES.values().stream().flatMap(List::stream).filter(k->!k.equals(SiphonAlgae.LAMINATE)),
            java.util.stream.Stream.of("ironbark_sword","flowing_crystal_sword"))
            .collect(java.util.stream.Collectors.toUnmodifiableSet());

    private static Map<String,List<String>> gearPages() {
        var pages=new LinkedHashMap<String,List<String>>();
        for (var hide:HideArmor.Hide.values())
            pages.put(hide.id(net.minecraft.world.item.ArmorItem.Type.CHESTPLATE),SiphonArmor.PIECES.stream().map(hide::id).toList());
        var siphon=new java.util.ArrayList<String>();
        siphon.add(SiphonAlgae.LAMINATE);
        for (var piece:SiphonArmor.PIECES) siphon.add(SiphonArmor.id(piece));
        pages.put("lead_chestplate",SiphonArmor.PIECES.stream().map(t->"lead_"+t.getName()).toList());
        pages.put("siphon_algae_chestplate",List.copyOf(siphon));
        pages.put("diving_chestplate",List.of("diving_helmet","diving_chestplate","diving_leggings","diving_boots","diving_gloves"));
        pages.put("flowing_crystal_chestplate",SiphonArmor.PIECES.stream().map(t->CrystalGear.id(t.getName())).toList());
        pages.put("flowing_crystal_pickaxe",List.of("pickaxe","axe","shovel","hoe").stream().map(CrystalGear::id).toList());
        pages.put("ironbark_pickaxe",Ironbark.TOOLS.stream().filter(t->!t.equals("ironbark_sword")).toList());
        pages.put("ironbark_chestplate",SiphonArmor.PIECES.stream().map(t->"ironbark_"+t.getName()).toList());
        return Map.copyOf(pages);
    }

    private static Map<String,List<String>> multiRecipes() {
        var pages=new LinkedHashMap<String,List<String>>();
        pages.put("dye_atlas",List.of(
                "dye_red","parasite_red","dye_orange","smelt_dye_orange","dye_yellow","smelt_dye_yellow",
                "dye_lime","lotus_lime","dye_green","smelt_dye_green","smelt_dye_cyan","dye_light_blue",
                "dye_blue","smelt_dye_blue","dye_purple","smelt_dye_purple","dye_magenta","dye_pink",
                "dye_brown","cloud_fruit_brown","dye_white","salt_white","dye_light_gray","smelt_dye_light_gray",
                "dye_gray","smelt_dye_gray","smelt_dye_black","taiji_dye"));
        pages.put("crystal_dyeing",List.of(
                "crystal_dye_red","crystal_dye_orange","crystal_dye_yellow","crystal_dye_lime",
                "crystal_dye_green","crystal_dye_cyan","crystal_dye_light_blue","crystal_dye_blue",
                "crystal_dye_purple","crystal_dye_magenta","crystal_dye_pink","crystal_dye_brown",
                "crystal_dye_white","crystal_dye_light_gray","crystal_dye_gray","crystal_dye_black"));
        pages.put("banner_art",List.of(
                "draw_flower","draw_creeper","draw_skull","draw_mojang",
                "draw_globe","draw_piglin","draw_guster","draw_flow"));
        pages.put("armor_trims",List.of(
                "etch_bolt","etch_coast","etch_dune","etch_eye","etch_flow","etch_host",
                "etch_raiser","etch_rib","etch_sentry","etch_shaper","etch_silence","etch_snout",
                "etch_spire","etch_tide","etch_vex","etch_ward","etch_wayfinder","etch_wild"));
        return Map.copyOf(pages);
    }

    static List<String> recipePages(String key) {
        if (key.equals("stasis_jar"))
            return List.of("stasis_jar","iron_stasis_jar","quartz_stasis_jar","gold_stasis_jar",
                    "emerald_stasis_jar","diamond_stasis_jar","netherite_stasis_jar");
        if (key.equals("gas_storage_cell")) return CompatGuide.GAS_CELL_RECIPES;
        var multi=MULTI_RECIPES.get(key);
        return multi!=null?multi:GEAR_PAGES.get(key);
    }

    static String previousFlight(String key) {
        int index=FLIGHT.indexOf(key);
        return index>0?FLIGHT.get(index-1):"";
    }

    static String place(String biome) {
        return switch (biome) {
            case "prairie" -> "meadow";
            case "moonlight_forest" -> "woods";
            case "indigo_glade" -> "wetland";
            case "gulong_rainforest" -> "rainforest";
            case "star_isles" -> "coast";
            case "rainbow_shelf" -> "shelf_sea";
            case "abyss" -> "ocean";
            default -> biome;
        };
    }

    static {
        var keys=new HashSet<>(LEGACY);
        keys.addAll(MineralGuide.ENTRIES.keySet());
        keys.addAll(AlloyGuide.KEYS);
        keys.addAll(PLANTS);
        keys.addAll(SKY);
        keys.addAll(COCOON);
        keys.add(StellarSpot.ID);
        keys.add(Flyby.ID);
        keys.add(LivingSpire.ID);
        keys.add(HookedVine.ID);
        keys.addAll(List.of(MirrorSnake.ID,SaltGrinder.ID,SaltFlat.ID));
        keys.add(ColdflameMistbird.ID);
        keys.add(GlowEyeVulture.ID);
        keys.add(SkyPillar.ID);
        keys.add(PrismWisp.ID);
        keys.add(SkyConeSnail.ID);
        keys.add(PinnacleBird.ID);
        keys.add(ShadowFox.ID);
        keys.add(BoatLotus.ID);
        keys.add(RockLizard.ID);
        keys.add(IrrigatorDrake.ID);
        keys.add(BlueSpineDrake.ID);
        keys.add(BonecrackerBird.ID);
        keys.add(Conetooth.ID);
        keys.add(CannonLobeFish.ID);
        keys.add(SpiralHornDrake.ID);
        keys.add(RiffleGrappler.ID);
        keys.add(GreenVineSnake.ID);
        keys.add(ThermocolorFish.ID);
        keys.add(LuminousThreadworm.ID);
        keys.add(CrookedTubeGnat.ID);
        keys.add(GlowdanceInsect.ID);
        keys.add(ShoalSandfish.ID);
        keys.add(FishingBeast.ID);
        keys.add(TwinSawSerpent.ID);
        keys.add(SeaGlowSwarm.ID);
        keys.add(SeaCrow.ID);
        keys.add(SeaJetHunter.ID);
        keys.add(PelagicWindDancer.ID);
        keys.add(RockplateGiantDrake.ID);
        keys.add(HongTurtle.ID);
        keys.add(Drumwing.ID);
        keys.add(Dragonbird.ID);
        keys.add(LongneckRaptor.ID);
        keys.add(GildedCliffBird.ID);
        keys.add(FoliageMimicInsect.ID);
        keys.add(LivingFlyingDisc.ID);
        keys.add(PrismDancer.ID);
        keys.add(WheelfaceBeast.ID);
        keys.add(WhiskerDrake.ID);
        keys.add(RosebandKit.ID);
        keys.add(StrataWingDrake.ID);
        keys.add(PulseBeast.ID);
        keys.add(MistwingLuan.ID);
        keys.add(FlutebeakCrane.ID);
        keys.add(CanopyFanbackGiant.ID);
        keys.add(PorcelainFurBeast.ID);
        keys.add(SilkSpider.ID);
        keys.add(HaloDrift.ID);
        keys.add(ShimmerMoteColony.ID);
        keys.add(SkyLightFilter.ID);
        keys.add(WoodlandPlatedBeast.ID);
        keys.add(AstralEyestalk.ID);
        keys.add(Darkeye.ID);
        keys.add(PhantomPlumeQiyi.ID);
        keys.add(FootmawDrake.ID);
        keys.add(AscendingCloud.ID);
        keys.add(SilverCrystalVortex.ID);
        keys.add(IceLittoralGel.ID);
        keys.add(HoverSeed.ID);
        keys.add(StasisDecomposer.ID);
        keys.add(QuasarGel.ID);
        keys.add(Vinefolk.ID);
        keys.add(Yixing.ID);
        keys.add(RefugeLink.ID);
        keys.add(CloudFolk.ID);
        keys.add(HorizonFolk.ID);
        keys.add(Endseer.ID);
        keys.add(OceanStarFolk.ID);
        keys.add(StarEnvoy.ID);
        keys.add(StarElf.ID);
        keys.add(QuartzEdgeButterfly.ID);
        keys.add(SkybridgeFlyer.WEAVER);
        keys.add(SkybridgeFlyer.GLIDER);
        keys.add(StarGatherer.ID);
        keys.add(Inkshade.ID);
        keys.add(OrondeVillager.ID);
        keys.add(CranialDome.ID);
        keys.add(Lingting.ID);
        keys.add(TianyuanRecord.ID);
        keys.add(SeaChaffBug.ID);
        keys.add(CryogenicBeast.ID);
        keys.add(FlagSymbiont.ID);
        keys.add(NightmareDrake.ID);
        keys.add(EchoMote.ID);
        keys.add(FractalDust.ID);
        keys.add(MistFen.ID);
        keys.add(GlimmerSheet.ID);
        keys.add(Abyssfolk.ID);
        keys.add(MillenniumBi.ID);
        keys.add(Ringeye.ID);
        keys.add(Moonclack.ID);
        keys.add(MeltLink.ID);
        keys.add(CrystalSoul.ID);
        keys.add(StringFlash.ID);
        keys.add(Eraser.ID);
        keys.add(LightExcavator.ID);
        keys.add(ImitationVessel.ID);
        keys.add(Sightwright.ID);
        keys.add(Trifocal.ID);
        keys.add(Ironspine.ID);
        keys.add(IrisRecord.ID);
        keys.add(RingworldOrb.ID);
        keys.add(DriftLens.ID);
        keys.add(WakeRecord.ID);
        keys.add(BlackMountainFolk.ID);
        keys.add(Youhai.ID);
        keys.add(Eversleeper.ID);
        keys.add(PrimordialOrigin.ID);
        keys.add(DarkLantern.ID);
        keys.add(GoldscaleButterfly.ID);
        keys.add(PrismBeetle.ID);
        keys.add(MottledPlainVulture.ID);
        keys.add(LacquerBorer.ID);
        keys.add(BorderlandWisp.ID);
        keys.add(Waveblade.ID);
        keys.add(RotorwingGnat.ID);
        keys.add(CavernMantisCrab.ID);
        keys.add(GreyRingCrane.ID);
        keys.add(JointclawMonkey.ID);
        keys.add(SwellbackWhale.ID);
        keys.add(EchoBasinWhale.ID);
        keys.add(AncientDrillCrab.ID);
        keys.add(SpringDrake.ID);
        keys.add(CliffBubble.ID);
        keys.add(MarineFurball.ID);
        keys.add(Noctiluca.ID);
        keys.add(Baitfish.ID);
        keys.add(AlgaRaft.ID);
        keys.add(Sluicefish.ID);
        keys.add(LibrarySpirit.ID);
        keys.add(Knotfish.ID);
        keys.add(CascadeBarMouth.ID);
        keys.add(PrismaticReefShark.ID);
        keys.add(GreenBeacon.ID);
        keys.add(VineAnemone.ID);
        keys.add(SiltMimic.ID);
        keys.add(SeaWhorlSwarm.ID);
        keys.add(CavitationEel.ID);
        keys.add(SpiralSnail.ID);
        keys.add(Ringfish.ID);
        keys.add(MistjawDrake.ID);
        keys.add(GhostfireAnt.ID);
        keys.add(RainbowDrake.ID);
        keys.add(SpearBeast.ID);
        keys.add(GiantCentipede.ID);
        keys.add(AzureRunner.ID);
        keys.add(BurrowTrap.ID);
        keys.add(Ironwing.ID);
        keys.add(PairedArm.ID);
        keys.add(LivingVine.ID);
        keys.add(LureInsect.ID);
        keys.add(HandInsect.ID);
        keys.add(Branchstreamer.ID);
        keys.add(MercuryWing.ID);
        keys.add(OriginSpore.ID);
        keys.add(Whisperer.ID);
        keys.add(AuroraDrifter.ID);
        keys.add(OceanStock.LIZARD);
        keys.add(OceanStock.BEAST);
        keys.add("stellar_migrant_avian");
        keys.addAll(List.of("hakun_sky_drifter","chaka_creature","shifting_hound","celestial_demon","iceberg_turtle"));
        keys.add(FlowingCrystal.ID);
        keys.addAll(List.of(TridentCrab.ID,TidalHorseshoe.ID,SandSponge.ID,Thornfruit.ID,Ruststone.ID,"polar_gull","fruit_mimic_bug",DuskFirefly.ID,NeedleParasite.ID,ParachuteAnt.ID,"bone_ant","taiji_bird","cave_scavenger_beetle","glide_ghost_mouse","gilded_crown_turtle","wind_tube_knot",TripodMantid.ID,Silkfoot.ID,EmberMouse.ID,BounceMimic.ID,SkyReaper.ID,EclipseBee.ID,EclipseColony.ID,TendrilButterfly.ID,Ridgeback.ID,StormBell.ID,Bladefin.ID,SeaDisc.ID,SandFilter.ID,DrapeWorm.ID,MirageBeast.ID,AmbushAnimal.GEL,AmbushAnimal.NEEDLE,CurrentAnimal.TUBE,CurrentAnimal.SPIN,RadiantScorpion.ID,Timewheel.ID,"triple_tube_fish","bipolar_eel","longbody_twistworm","rockbed_disc_starfish","sevenstripe_fish","cleaner_suckerfish","roaming_reef","aurora_fish","aggregate_jellyfish","steppe_carapace_runner","heartbind_vine","ice_burrower","frostblood_insect","glacier_shadow_beast","snowfield_furball","snowdisc_quadruped","snow_crystal_rabbit","sigh_whale","geothermal_drake","giant_sphere_alga","shatterbone_squid","abyssal_lantern_squid","ember_roller","floating_trileaf","nightglow_butterfly","celestial_songbird","air_sac_jellyfish","canopy_fish","silver_bream","mudstripe_fish"));
        for (var type:Wildlife.UNDERSTORY) keys.add(type.getId().getPath());
        keys.add("rare_furball");
        keys.addAll(NpcDirectory.PARENTS.keySet());
        keys.add(Bank.ENTRY);
        keys.add(Bank.OUTPOST);
        keys.addAll(CityAtlas.CITIES);
        for (var city:CityAtlas.CITIES) keys.addAll(CityAtlas.CHILDREN.get(city));
        keys.add(Changming.ID);
        keys.add(Xinglan.ID);
        keys.addAll(LunarJournal.ROCKS);
        keys.addAll(LunarSurface.MAIN.values());
        keys.addAll(LunarSurface.REMOTE.values());
        keys.addAll(Underdeep.IDS);
        keys.add(AccidentGuide.PAGE);
        SCANNABLE=Set.copyOf(keys);
        var places=new HashSet<String>();
        for (var biome:BiomeCompass.BIOMES) places.add(place(biome));
        places.add(Cocoon.ID);
        places.add("low_sky");
        places.addAll(CityAtlas.PLACES);
        for (var regions:LunarJournal.REGIONS.values()) for (var region:regions) places.add(region.key());
        PLACES=Set.copyOf(places);
        keys.addAll(places);
        keys.addAll(CityAtlas.CHARACTERS);
        keys.addAll(NpcDirectory.PARENTS.values());
        keys.add("figurine_guide");
        keys.add(INDIGO_FARMING);
        keys.add(GIANT_FRUIT);
        keys.addAll(SEED_ENTRIES.values());
        keys.addAll(FLIGHT.subList(1,FLIGHT.size()));
        keys.add("star_enchanting_table");
        keys.addAll(MachineGuide.AGES.subList(1,MachineGuide.AGES.size()));
        keys.add(MachineGuide.RESEARCH);
        keys.addAll(AEROSPACE);
        for (String id:StarEnchantments.IDS) keys.add("enchantment_"+id);
        for (String id:Conditions.IDS) keys.add("status_"+id);
        KEYS=Set.copyOf(keys);
    }
    private static final String TAG="miststar:survey";
    private static final String HISTORY="miststar:recent_scans";
    private static final String BOOKMARK="miststar:pda_bookmark";
    private static final int HISTORY_SIZE=40;
    private static List<String> recentScans=List.of();
    static List<String> recentScans() { return recentScans; }
    private static final Map<ServerPlayer,Map<ResourceLocation,Integer>> counts=new WeakHashMap<>();
    private static final Map<ResourceLocation,String> inventoryPages=new ConcurrentHashMap<>();
    static final int DURATION=5;
    private static final int RANGE=256;
    private record CompassJump() implements CustomPacketPayload {
        static final Type<CompassJump> TYPE = MiststarPayloads.type("survey/compass_jump");
        @Override public Type<CompassJump> type() { return TYPE; }
    }
    static void jumpToBiome() {
        PacketDistributor.sendToServer(new CompassJump());
    }

    private record Selection(InteractionHand hand,ResourceLocation world,int index) implements CustomPacketPayload {
        static final Type<Selection> TYPE = MiststarPayloads.type("survey/selection");
        @Override public Type<Selection> type() { return TYPE; }
    }
    private record Options(InteractionHand hand,ResourceLocation world,List<String> keys) implements CustomPacketPayload {
        static final Type<Options> TYPE = MiststarPayloads.type("survey/options");
        @Override public Type<Options> type() { return TYPE; }
    }

    static void selectBiome(InteractionHand hand,ResourceLocation world,int index) {
        PacketDistributor.sendToServer(new Selection(hand,world,index));
    }

    static void openCompass(ServerPlayer player,InteractionHand hand,List<String> keys) {
        PacketDistributor.sendToPlayer(player, new Options(hand,player.level().dimension().location(),keys));
    }

    private record Hold(boolean active,boolean framed) implements CustomPacketPayload {
        static final Type<Hold> TYPE = MiststarPayloads.type("survey/hold");
        @Override public Type<Hold> type() { return TYPE; }
    }
    record Focus(String key,int entity,long started) {}
    private static final Map<ServerPlayer,Focus> scans=new HashMap<>();

    // 短 ASCII 键的 UTF-8 长度只占一个 VarInt 字节，直接写入包内，省去逐条临时缓冲
    static StreamCodec<ByteBuf,String> keyCodec(int limit) {
        var utf=ByteBufCodecs.stringUtf8(limit);
        return StreamCodec.of((buf,key)->{
            if (key!=null && key.length()<128 && key.length()<=limit && ascii(key)) {
                buf.writeByte(key.length());
                buf.writeCharSequence(key,StandardCharsets.US_ASCII);
            } else utf.encode(buf,key);
        },utf::decode);
    }

    private static boolean ascii(String key) {
        for (int i=0;i<key.length();i++) if (key.charAt(i)>127) return false;
        return true;
    }

    private static final StreamCodec<ByteBuf,String> ENTRY_KEY=keyCodec(32767);
    record Sync(boolean replace,List<String> ids) implements CustomPacketPayload {
        static final Type<Sync> TYPE = MiststarPayloads.type("survey/sync");
        @Override public Type<Sync> type() { return TYPE; }

        void encode(net.minecraft.network.FriendlyByteBuf b) {
            b.writeBoolean(replace);
            b.writeCollection(ids,ENTRY_KEY);
        }
        static Sync decode(net.minecraft.network.FriendlyByteBuf b) {
            return new Sync(b.readBoolean(),b.readList(buf->buf.readUtf()));
        }
    }
    private record Result(boolean success) implements CustomPacketPayload {
        static final Type<Result> TYPE = MiststarPayloads.type("survey/result");
        @Override public Type<Result> type() { return TYPE; }
    }
    private record History(List<String> ids) implements CustomPacketPayload {
        static final Type<History> TYPE = MiststarPayloads.type("survey/history");
        @Override public Type<History> type() { return TYPE; }
    }
    // 只传递固定数量的目录键和视图参数，客户端不能写入调查进度或任意 NBT
    record Bookmark(CompoundTag data) implements CustomPacketPayload {
        static final Type<Bookmark> TYPE = MiststarPayloads.type("survey/bookmark");
        @Override public Type<Bookmark> type() { return TYPE; }

        private static final List<String> KEYS=List.of("page","eco","condition","craft","group","focus","entry","sheet","part","link");
        void encode(FriendlyByteBuf buf) {
            for (String key:KEYS) {
                String id=data.getString(key);
                buf.writeUtf(id.length()<=128?id:"",128);
            }
            buf.writeDouble(data.getDouble("x")).writeDouble(data.getDouble("y")).writeDouble(data.getDouble("zoom"));
            buf.writeInt(data.getInt("scroll")).writeInt(data.getInt("sideScroll"));
            buf.writeBoolean(data.getBoolean("sidebar")).writeBoolean(data.getBoolean("recent")).writeBoolean(data.getBoolean("pinned"));
        }
        static Bookmark decode(FriendlyByteBuf buf) {
            var data=new CompoundTag();
            for (String key:KEYS) data.putString(key,buf.readUtf(128));
            data.putDouble("x",buf.readDouble());
            data.putDouble("y",buf.readDouble());
            data.putDouble("zoom",buf.readDouble());
            data.putInt("scroll",buf.readInt());
            data.putInt("sideScroll",buf.readInt());
            data.putBoolean("sidebar",buf.readBoolean());
            data.putBoolean("recent",buf.readBoolean());
            data.putBoolean("pinned",buf.readBoolean());
            return new Bookmark(data);
        }
    }
    private record Restore(Bookmark bookmark) implements CustomPacketPayload {
        static final Type<Restore> TYPE = MiststarPayloads.type("survey/restore");
        @Override public Type<Restore> type() { return TYPE; }
    }

    static void remember(Bookmark bookmark) {
        PacketDistributor.sendToServer(bookmark);
    }

    static void saveBookmark(ServerPlayer player,Bookmark bookmark) {
        if (player!=null) persisted(player).put(BOOKMARK,bookmark.data.copy());
    }

    static Bookmark bookmark(CompoundTag persisted) {
        return new Bookmark(persisted.getCompound(BOOKMARK).copy());
    }

    static void registerPayloads(PayloadRegistrar registrar) {
        registrar.playToClient(Sync.TYPE,StreamCodec.ofMember(Sync::encode,Sync::decode),
                (s,ctx)->PdaScreen.update(s.replace,s.ids));
        registrar.playToClient(Result.TYPE,ByteBufCodecs.BOOL.map(Result::new,Result::success),
                (r,ctx)->ScannerView.result(r.success));
        registrar.playToServer(Hold.TYPE,StreamCodec.composite(
                ByteBufCodecs.BOOL,Hold::active,ByteBufCodecs.BOOL,Hold::framed,Hold::new),
                (s,ctx)->scan((ServerPlayer)ctx.player(),s.active,s.framed));
        registrar.playToServer(Selection.TYPE,StreamCodec.ofMember(
                (s,b)->{ b.writeEnum(s.hand); b.writeResourceLocation(s.world); b.writeVarInt(s.index); },
                b->new Selection(b.readEnum(InteractionHand.class),b.readResourceLocation(),b.readVarInt())),(s,ctx)->{
            var player=(ServerPlayer)ctx.player();
            if (player.level().dimension().location().equals(s.world)) BiomeCompass.choose(player,s.hand,s.index);
        });
        registrar.playToClient(Options.TYPE,StreamCodec.ofMember((s,b)->{
            b.writeEnum(s.hand);
            b.writeResourceLocation(s.world);
            b.writeCollection(s.keys,(buf,key)->buf.writeUtf(key));
        },b->new Options(b.readEnum(InteractionHand.class),b.readResourceLocation(),b.readList(buf->buf.readUtf()))),
                (s,ctx)->CompassScreen.open(s.hand,s.world,s.keys));
        registrar.playToServer(CompassJump.TYPE,StreamCodec.unit(new CompassJump()),
                (s,ctx)->BiomeCompass.jump((ServerPlayer)ctx.player()));
        registrar.playToClient(History.TYPE,StreamCodec.ofMember(
                (s,b)->b.writeCollection(s.ids,ENTRY_KEY),
                b->new History(b.readList(buf->buf.readUtf()))),(s,ctx)->{
                    recentScans=List.copyOf(s.ids);
                    PdaScreen.refreshHistory();
                });
        registrar.playToClient(FieldProbe.MapReading.TYPE,StreamCodec.ofMember(
                (s,b)->b.writeEnum(s.hand()).writeEnum(s.facing()).writeVarIntArray(s.light()),
                b->new FieldProbe.MapReading(b.readEnum(InteractionHand.class),b.readEnum(net.minecraft.core.Direction.class),b.readVarIntArray(9))),
                (s,ctx)->ProbeHud.show(s));
        registrar.playToServer(Bookmark.TYPE,StreamCodec.ofMember(Bookmark::encode,Bookmark::decode),
                (s,ctx)->saveBookmark((ServerPlayer)ctx.player(),s));
        registrar.playToClient(Restore.TYPE,StreamCodec.ofMember(
                (s,b)->s.bookmark.encode(b),b->new Restore(Bookmark.decode(b))),
                (s,ctx)->PdaScreen.receiveBookmark(s.bookmark));
    }

    static void showLight(ServerPlayer player,FieldProbe.MapReading reading) {
        PacketDistributor.sendToPlayer(player, reading);
    }

    static void request(boolean active) {
        PacketDistributor.sendToServer(new Hold(active,active && MistSky.framed));
    }

    static void scan(ServerPlayer player,boolean active,boolean framed) {
        boolean trio=active && framed && player.isHolding(Miststar.PDA.get()) && threeMoons(player);
        if (trio) Wildlife.award(player,"three_moons");
        hold(player,active,trio);
    }

    static void hold(ServerPlayer player,boolean active) {
        hold(player,active,false);
    }

    private static void hold(ServerPlayer player,boolean active,boolean trio) {
        scans.remove(player);
        if (!active || !player.isHolding(Miststar.PDA.get())) return;
        var target=focus(player);
        if (trio && target.key.isEmpty()) player.displayClientMessage(Component.translatable("survey.miststar.three_success"),true);
        else if (target.key.isEmpty()) miss(player);
        else {
            scans.put(player,target);
            if (target.key.equals(EchoMote.ID) && player.serverLevel().getEntity(target.entity) instanceof EchoMote mote)
                mote.begin(player,target.started);
        }
    }

    static boolean canShowEcho(ServerPlayer p) { return !scans.containsKey(p); }
    static void progress(ServerPlayer p) {
        var start=scans.get(p);
        if (start==null) return;
        var now=focus(p);
        boolean aligned=now.key.equals(start.key) && now.entity==start.entity;
        if (!aligned && start.key.equals("flicker_mist")) aligned=trackingMist(p,start.entity);
        if (p.isRemoved() || !p.isAlive() || !p.isHolding(Miststar.PDA.get()) || !aligned) {
            scans.remove(p);
            miss(p);
        } else if (now.started-start.started>=DURATION) {
            scans.remove(p);
            if (start.key.equals(RoamingReef.ID) && p.serverLevel().getEntity(start.entity) instanceof RoamingReef reef
                    && reef.stage()==RoamingReef.FRESH) Wildlife.award(p,"before_the_jets");
            if ((start.key.equals("giant_sphere_alga") || start.key.equals("floating_trileaf"))
                    && SkyRoots.woven(p.serverLevel().getEntity(start.entity)))
                Wildlife.award(p,"roots_in_the_wind");
            if (start.key.equals(LivingFlyingDisc.ID) && p.serverLevel().getEntity(start.entity) instanceof LivingFlyingDisc disc && disc.whistling())
                Wildlife.award(p,"whistling_pass");
            if (start.key.equals(WheelfaceBeast.ID) && p.serverLevel().getEntity(start.entity) instanceof WheelfaceBeast host && host.focus()>=0)
                Wildlife.award(p,"a_second_pair");
            if (start.key.equals(PulseBeast.ID) && p.serverLevel().getEntity(start.entity) instanceof PulseBeast beast && beast.mode()==PulseBeast.SPENT)
                Wildlife.award(p,"second_pulse");
            if (start.key.equals(FlutebeakCrane.ID) && p.serverLevel().getEntity(start.entity) instanceof FlutebeakCrane beast && beast.mode()==FlutebeakCrane.SING)
                Wildlife.award(p,"heard_a_flute");
            if (start.key.equals(MercuryWing.ID) && p.serverLevel().getEntity(start.entity) instanceof MercuryWing wing) wing.signal(p);
            if (start.key.equals(ShimmerMoteColony.ID) && p.serverLevel().getEntity(start.entity) instanceof ShimmerMoteColony motes && motes.circling())
                Wildlife.award(p,"lights_on_the_move");
            if (start.key.equals(SkybridgeFlyer.WEAVER) && p.getOffhandItem().is(Wildlife.get(SkybridgeFlyer.FILM))
                    && p.serverLevel().getEntity(start.entity) instanceof SkybridgeFlyer cloud && cloud.weaving()
                    && p.distanceToSqr(cloud)<=256 && p.hasLineOfSight(cloud)) Wildlife.award(p,"through_the_comb");
            if (start.key.equals(CryogenicBeast.ID) && p.serverLevel().getEntity(start.entity) instanceof CryogenicBeast giant
                    && giant.getFirstPassenger() instanceof FlagSymbiont flag && flag.open()) Wildlife.award(p,"flag_on_fur");
            if (start.key.equals(AstralEyestalk.ID) && p.serverLevel().getEntity(start.entity) instanceof AstralEyestalk beast && beast.mode()==AstralEyestalk.FOCUS)
                Wildlife.award(p,"stars_in_scales");
            if (start.key.equals(FootmawDrake.ID) && p.serverLevel().getEntity(start.entity) instanceof FootmawDrake beast && beast.mode()==FootmawDrake.FEED)
                Wildlife.award(p,"mouths_underfoot");
            if (start.key.equals(IrrigatorDrake.ID) && p.serverLevel().getEntity(start.entity) instanceof IrrigatorDrake drake
                    && (drake.young() || drake.mode()==IrrigatorDrake.FULL || drake.mode()==IrrigatorDrake.POUR))
                Wildlife.award(p,"cliff_farmers");
            if (start.key.equals(Ridgeback.ID) || start.key.equals("air_sac_jellyfish")) {
                var animal=p.serverLevel().getEntity(start.entity);
                var area=animal.getBoundingBox().inflate(16);
                boolean pair=animal instanceof Ridgeback
                        ? !p.level().getEntitiesOfClass(Drifter.class,area,d->d.jelly() && d.isAlive() && animal.distanceToSqr(d)<=256 && p.hasLineOfSight(d)).isEmpty()
                        : !p.level().getEntitiesOfClass(Ridgeback.class,area,f->f.isAlive() && animal.distanceToSqr(f)<=256 && p.hasLineOfSight(f)).isEmpty();
                if (pair) Wildlife.award(p,"lucky_seas");
            }
            if (start.key.equals(DuskFirefly.ID) && p.serverLevel().getEntity(start.entity) instanceof DuskFirefly band
                    && band.attached() && DuskFirefly.glow(p.level().getDayTime(),p.level().getGameTime())>0)
                Wildlife.award(p,"afterglow");
            if (start.key.equals(MistjawDrake.ID) && p.serverLevel().getEntity(start.entity) instanceof MistjawDrake drake
                    && MistjawDrake.prey(drake.getTarget())) Wildlife.award(p,"smoke_in_grass");
            if (start.key.equals(Frostblood.ID) && p.serverLevel().getEntity(start.entity) instanceof Frostblood insects
                    && insects.feeding()) Wildlife.award(p,"cold_table");
            if (start.key.equals(SnowPuff.ID) && p.serverLevel().getEntity(start.entity) instanceof SnowPuff puff
                    && puff.frozen()) Wildlife.award(p,"frozen_puff");
            if (start.key.equals(Whiplash.ID) && p.serverLevel().getEntity(start.entity) instanceof Whiplash beast
                    && beast.mode()==Whiplash.CLIMB) Wildlife.award(p,"ice_anchors");
            if (start.key.equals("sigh_whale") && p.serverLevel().getEntity(start.entity) instanceof SighWhale mother
                    && mother.cradling()) Wildlife.award(p,"gentle_filaments");
            if (start.key.equals(OceanSquid.SHATTER_ID) && p.serverLevel().getEntity(start.entity) instanceof OceanSquid juvenile
                    && juvenile.isBaby() && juvenile.brace()) Wildlife.award(p,"small_frames");
            if(start.key.equals(RiffleGrappler.ID) && p.serverLevel().getEntity(start.entity) instanceof RiffleGrappler grappler
                    && grappler.visiting()) Wildlife.award(p,"beneath_the_roots");
            if (start.key.equals(StormBell.ID) && p.serverLevel().getEntity(start.entity) instanceof StormBell bell
                    && bell.mode()==StormBell.CHARGING) Wildlife.award(p,"storm_supper");
            if (start.key.equals(MirrorSnake.ID) && p.serverLevel().getEntity(start.entity) instanceof MirrorSnake snake
                    && snake.mode()==MirrorSnake.BURIED) Wildlife.award(p,"sky_in_salt");
            if (start.key.equals(GlowEyeVulture.ID) && p.serverLevel().getEntity(start.entity) instanceof GlowEyeVulture bird
                    && bird.showing()) Wildlife.award(p,"false_eyes");
            if (start.key.equals(SpearBeast.ID) && p.serverLevel().getEntity(start.entity) instanceof SpearBeast drake
                    && drake.action()!=SpearBeast.WATCH) Wildlife.award(p,"living_javelin");
            if (start.key.equals(CanopyFanbackGiant.ID) && p.serverLevel().getEntity(start.entity) instanceof CanopyFanbackGiant giant && giant.isFlying()) Wildlife.award(p,"a_thousand_wings");
            if (start.key.equals(AscendingCloud.ID) && p.serverLevel().getEntity(start.entity) instanceof AscendingCloud body && body.reversing()) Wildlife.award(p,"back_from_the_vortex");
            if (start.key.equals(BurrowTrap.ID) && p.serverLevel().getEntity(start.entity) instanceof BurrowTrap drake
                    && !drake.open() && p.isShiftKeyDown()) Wildlife.award(p,"read_the_ground");
            if (start.key.equals(Ironwing.ID) && p.serverLevel().getEntity(start.entity) instanceof Ironwing drake
                    && drake.poseIndex()>=9) Wildlife.award(p,"behind_the_iron");
            if (start.key.equals(PairedArm.ID) && p.serverLevel().getEntity(start.entity) instanceof PairedArm drake
                    && drake.motion()>=0) Wildlife.award(p,"hand_over_hand");
            if (start.key.equals(TendrilButterfly.ID) && p.serverLevel().getEntity(start.entity) instanceof TendrilButterfly butterfly
                    && butterfly.form()!=0) Wildlife.award(p,"violet_tide");
            if (start.key.equals(CavernMantisCrab.ID) && p.serverLevel().getEntity(start.entity) instanceof CavernMantisCrab small
                    && small.isBaby() && p.isUnderWater() && CavernMantisCrab.nursery(p.serverLevel(),small.blockPosition()))
                Wildlife.award(p,"under_the_ledge");
            if (start.key.equals(CavernMantisCrab.ID) && p.serverLevel().getEntity(start.entity) instanceof CavernMantisCrab crab
                    && p.isUnderWater() && !crab.domestic() && p.distanceToSqr(crab)<=16*16) Wildlife.award(p,"six_feelers");
            if (start.key.equals(RainbowDrake.ID) && p.serverLevel().getEntity(start.entity) instanceof RainbowDrake drake
                    && drake.shine()) Wildlife.award(p,"seven_bands");
            if (start.key.equals(EmberMouse.ID) && p.serverLevel().getEntity(start.entity) instanceof EmberMouse mouse
                    && mouse.sheltered()) Wildlife.award(p,"under_the_blue");
            if (start.key.equals(Silkfoot.ID) && p.isShiftKeyDown()
                    && p.serverLevel().getEntity(start.entity) instanceof Silkfoot silk && silk.reeling())
                Wildlife.award(p,"bead_curtain");
            if (start.key.equals(SandFilter.ID) && p.serverLevel().getEntity(start.entity) instanceof SandFilter disc
                    && disc.mode()==SandFilter.LIGHT) Wildlife.award(p,"dinner_light");
            if (start.key.equals(MistFen.ID) && p.serverLevel().getEntity(start.entity) instanceof MistFen fen
                    && fen.mode()==MistFen.PAUSE && fen.joined()) Wildlife.award(p,"fen_standstill");
            if (start.key.equals("gilded_crown_turtle") && p.serverLevel().getEntity(start.entity) instanceof CrownTurtle crown
                    && crown.closeSchool() && crown.isInWater()) Wildlife.award(p,"crowns_together");
            if (start.key.equals(MillenniumBi.ID) && p.serverLevel().getEntity(start.entity) instanceof MillenniumBi bi) bi.acknowledge(p);
            if (start.key.equals(LivingSpire.ID) && p.serverLevel().getEntity(start.entity) instanceof LivingSpire spire
                    && spire.phase()!=LivingSpire.STONE) Wildlife.award(p,"warm_stone");
            if (start.key.equals(EchoMote.ID) && p.serverLevel().getEntity(start.entity) instanceof EchoMote mote)
                mote.respond(p,start.started);
            Component note=start.key.equals(FractalDust.ID) && p.serverLevel().getEntity(start.entity) instanceof FractalDust dust
                    ? dust.observe(p) : null;
            if (start.key.equals(RoamingReef.ID) && start.entity==-1)
                note=Component.translatable("survey.miststar.reef_stratum");
            if (start.key.equals(Lingting.ID) && p.serverLevel().getEntity(start.entity) instanceof Lingting mist) note=mist.observe(p);
            if (start.key.equals(StringFlash.ID) && p.serverLevel().getEntity(start.entity) instanceof StringFlash tube) note=tube.recordChart(p);
            if (start.key.equals(Eraser.ID) && p.serverLevel().getEntity(start.entity) instanceof Eraser unit) note=unit.detect(p);
            if (start.key.equals(WakeRecord.ID) && p.serverLevel().getEntity(start.entity) instanceof WakeRecord wake) note=wake.observe(p);
            if (start.key.equals(IrisRecord.ID) && p.serverLevel().getEntity(start.entity) instanceof IrisRecord past) note=past.observe(p);
            if (start.key.equals(DriftLens.ID) && p.serverLevel().getEntity(start.entity) instanceof DriftLens lens) note=lens.observe(p);
            if (start.key.equals(TianyuanRecord.ID) && p.serverLevel().getEntity(start.entity) instanceof TianyuanRecord window) note=window.observe(p);
            if (start.key.equals(Visitor.CHAKA) && p.serverLevel().getEntity(start.entity) instanceof Visitor chaka) {
                note=Component.translatable("survey.miststar.chaka_creature.joints",chaka.joints());
                if (chaka.deployed()) Wildlife.award(p,"between_four_paws");
            }
            if (start.key.equals("stonehide") && p.serverLevel().getEntity(start.entity) instanceof Wildlife.Stonehide boar
                    && boar.moltPose()>0) Wildlife.award(p,"stonehide_scrub");
            if (Bank.CLERKS.contains(start.key) && p.serverLevel().getEntity(start.entity) instanceof LanxingNpc clerk
                    && clerk.bankOutpost()) unlock(p,Bank.OUTPOST);
            complete(p,start.key,note);
        }
    }

    // 初次必须命中虫体，冲刺时允许原目标在准星周围偏离最多两格
    private static boolean trackingMist(ServerPlayer p,int id) {
        var entity=p.serverLevel().getEntity(id);
        if (!(entity instanceof SkyLife bug) || !bug.young() || !bug.isAlive() || !visible(p,bug.getEyePosition())) return false;
        Vec3 delta=bug.getBoundingBox().getCenter().subtract(p.getEyePosition());
        double along=delta.dot(p.getLookAngle());
        return along>0 && delta.lengthSqr()<=RANGE*RANGE && delta.lengthSqr()-along*along<=4;
    }

    private static void miss(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p, new Result(false));
        p.displayClientMessage(Component.translatable("survey.miststar.miss"),true);
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((TagsUpdatedEvent e)->{
            if (e.getUpdateCause()==TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD) inventoryPages.clear();
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.living.MobEffectEvent.Added e)->{
            if (e.getEntity() instanceof ServerPlayer player) experienced(player,e.getEffectInstance());
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.ItemCraftedEvent e)->{
            if (e.getEntity() instanceof ServerPlayer p) crafted(p,e.getCrafting(),e.getInventory());
        });
        NeoForge.EVENT_BUS.addListener((ItemEntityPickupEvent.Post e)->{
            if (e.getPlayer() instanceof ServerPlayer p) {
                var stack=e.getOriginalStack();
                inscribed(p,stack);
                var item=BuiltInRegistries.ITEM.getKey(stack.getItem());
                obtainedCrop(p,item);
                if (item.getNamespace().equals("miststar") && LunarJournal.ROCKS.contains(item.getPath())) unlock(p,item.getPath());
                String mineral=MineralGuide.source(item);
                if (!mineral.isEmpty()) unlock(p,mineral);
                String alloy=AlloyGuide.source(item);
                if (!alloy.isEmpty()) unlock(p,alloy);
                if (Figurines.index(stack.getItem())>=0) obtainedModel(p);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e)->{
            if (e.getEntity() instanceof ServerPlayer p) {
                BiomeCompass.changedWorld(p);
                visit(p);
                AtlasUnread.sync(p);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e)->{
            if (e.getEntity() instanceof ServerPlayer p) {
                inventory(p);
                sync(p);
                PacketDistributor.sendToPlayer(p, new Restore(bookmark(persisted(p))));
                effects(p);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent e)->{
            if (e.getEntity() instanceof ServerPlayer p) {
                counts.put(p,collect(p));
                sync(p);
            }
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e)->{
            if (!scans.isEmpty()) for (var p : List.copyOf(scans.keySet())) progress(p);
            AtlasUnread.flush();
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e)->{
            scans.remove(e.getEntity());
            counts.remove(e.getEntity());
            if (e.getEntity() instanceof ServerPlayer p) AtlasUnread.logout(p);
        });
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post e)->{
            if (e.getEntity() instanceof ServerPlayer p) {
                visit(p);
                if (p.tickCount%5==0) {
                    if (p.onClimbable() && p.getDeltaMovement().y>0 && p.getInBlockState().is(Shore.block(InvertedRoot.GRIP)))
                        Wildlife.award(p,"root_ascent");
                    inventory(p);
                }
            }
        });
    }

    // 旧记录只能证明取得过装备，不能作为亲手合成飞行器的凭据
    static CompoundTag records(CompoundTag saved) {
        if (!saved.contains(TAG,Tag.TAG_COMPOUND)) {
            int mask=saved.getInt(TAG);
            var entries=new CompoundTag();
            for (int i=0;i<LEGACY.size();i++)
                if ((mask&(1<<i))!=0) entries.putBoolean(LEGACY.get(i),true);
            saved.put(TAG,entries);
        }
        var entries=saved.getCompound(TAG);
        if (!saved.getBoolean("miststar:flight_chain")) {
            FIELD_GEAR.forEach(entries::remove);
            COMPONENTS.forEach(entries::remove);
            saved.putBoolean("miststar:flight_chain",true);
        }
        return entries;
    }

    static CompoundTag persisted(ServerPlayer player) {
        var root=player.getPersistentData();
        var saved=root.getCompound(ServerPlayer.PERSISTED_NBT_TAG);
        if (!root.contains(ServerPlayer.PERSISTED_NBT_TAG)) root.put(ServerPlayer.PERSISTED_NBT_TAG,saved);
        return saved;
    }

    private static CompoundTag records(ServerPlayer player) { return records(persisted(player)); }

    static Set<String> known(ServerPlayer player) { return records(player).getAllKeys(); }

    private static void sync(ServerPlayer player) {
        if (player.connection!=null) PacketDistributor.sendToPlayer(player, new Sync(true,List.copyOf(known(player))));
        AtlasUnread.sync(player);
        sendHistory(player,persisted(player).getList(HISTORY,Tag.TAG_STRING));
    }

    private static void sendHistory(ServerPlayer player,ListTag history) {
        if (player.connection==null) return;
        var ids=new ArrayList<String>(history.size());
        for (int i=0;i<history.size();i++) ids.add(history.getString(i));
        PacketDistributor.sendToPlayer(player, new History(ids));
    }

    // 新解锁词条与重扫词条按最新顺序排在首位，便于快速定位
    private static void recordScan(ServerPlayer player,String key) {
        if (key==null || key.isEmpty()) return;
        var saved=persisted(player);
        var history=saved.getList(HISTORY,Tag.TAG_STRING);
        var entry=StringTag.valueOf(key);
        history.remove(entry);
        history.add(0,entry);
        while (history.size()>HISTORY_SIZE) history.remove(history.size()-1);
        saved.put(HISTORY,history);
        sendHistory(player,history);
    }

    static void visit(ServerPlayer p) {
        var w=p.serverLevel();
        if (!p.isAlive() || p.isSpectator()) return;
        if (Transit.lunar(w)) {
            LunarJournal.visit(p);
            return;
        }
        if (w.dimension()==Cocoon.KEY) {
            unlock(p,Cocoon.ID);
            return;
        }
        if (!PlanetEcology.nativeWorld(w)) return;
        var pos=p.blockPosition();
        if (!w.hasChunkAt(pos)) return;
        CityAtlas.visitUnderdeep(p);
        var id=w.getBiome(pos).unwrapKey().orElseThrow().location();
        if (!id.getNamespace().equals("miststar") || !BiomeCompass.BIOMES.contains(id.getPath())) return;
        // 城市的边界与楼层由实际建筑判定，避免飞越屋顶或地下长城时提前发现
        if (!CityAtlas.CITIES.contains(id.getPath())) unlock(p,place(id.getPath()));
        if (id.getPath().equals("cloud_vault")) {
            StarMail.visitCloudVault(p);
            FieldAwards.cloud(p);
        }
        if (!id.getPath().equals("cloud_vault") && !known(p).contains("low_sky")
                && !p.isUnderWater() && LocalWeather.outdoors(w,net.minecraft.core.BlockPos.containing(p.getEyePosition())))
            unlock(p,"low_sky");
    }

    static void effects(ServerPlayer player) {
        for (var active:player.getActiveEffects()) experienced(player,active);
    }

    private static void experienced(ServerPlayer player,net.minecraft.world.effect.MobEffectInstance active) {
        var id=net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.getKey(active.getEffect().value());
        if (id!=null && id.getNamespace().equals("miststar") && Conditions.IDS.contains(id.getPath()))
            unlock(player,"status_"+id.getPath());
    }

    static void discoverNpc(ServerPlayer player,NpcRole role) {
        unlock(player,role.id);
    }

    private static String identity(LanxingNpc npc) {
        String job=npc.cityJob();
        return Bank.isClerk(npc) || NpcDirectory.JOBS.get(job)==npc.role() ? job : npc.role().id;
    }

    static void discoverNpc(ServerPlayer player,LanxingNpc npc) {
        if (npc.bankOutpost()) unlock(player,Bank.OUTPOST);
        unlock(player,identity(npc));
    }

    static void unlock(ServerPlayer player,String key) {
        if (CityAtlas.CHARACTERS.contains(key) && !CityAtlas.signed(player,key)) return;
        recordEntry(player,key);
    }

    static void meetXinglan(ServerPlayer player) {
        recordEntry(player,Xinglan.ID);
    }

    private static void recordEntry(ServerPlayer player,String key) {
        var parent=NpcDirectory.PARENTS.get(key);
        if (parent==null) parent=CityAtlas.parent(key);
        if (parent!=null) unlock(player,parent);
        if (Bank.CLERKS.contains(key) || key.equals(Bank.OUTPOST)) unlock(player,Bank.ENTRY);
        if (key.equals(MineralGuide.AMBER)) unlock(player,StasisTree.ID);
        if (key.equals("rare_furball")) unlock(player,"furball");
        if (known(player).contains(key)) return;
        records(player).putBoolean(key,true);
        if (KEYS.contains(key)) {
            AtlasUnread.discovered(player,key);
            recordScan(player,key);
        }
        if (key.startsWith("enchantment_")) FieldAwards.inscribed(player);
        if (key.equals(CoastalFlora.FELT)) Wildlife.award(player,"red_velvet");
        if (CoastalFlora.SAMPLES.containsKey(key) && known(player).containsAll(CoastalFlora.SAMPLES.keySet()))
            Wildlife.award(player,"three_shores");
        if (player.connection!=null) PacketDistributor.sendToPlayer(player, new Sync(false,List.of(key)));
    }

    static void obtainedModel(ServerPlayer player) {
        unlock(player,"figurine_guide");
        StarMail.firstFigurine(player);
    }

    private static void obtainedCrop(ServerPlayer player,ResourceLocation item) {
        if (!item.getNamespace().equals("miststar")) return;
        String seed=SEED_ENTRIES.get(item.getPath());
        if (seed!=null) unlock(player,seed);
        String origin=GIANT_ORIGINS.get(item.getPath());
        if (origin!=null) {
            unlock(player,GIANT_FRUIT);
            unlock(player,origin);
        }
    }

    static int admin(ServerPlayer player,boolean all) {
        // 重锁时以现有背包为基线，旧物品不会在下一刻重新开锁
        scans.remove(player);
        counts.put(player,collect(player));
        var entries=records(player);
        var previous=Set.copyOf(entries.getAllKeys());
        for (var id : previous) entries.remove(id);
        if (!all) persisted(player).remove(HISTORY);
        if (all) for (var id : KEYS) entries.putBoolean(id,true);
        AtlasUnread.admin(player,all,previous);
        sync(player);
        player.displayClientMessage(Component.translatable(all ? "survey.miststar.opened" : "survey.miststar.reset"),true);
        return 1;
    }

    static int realm(Entity entity) {
        if (entity instanceof net.neoforged.neoforge.entity.PartEntity<?> part) entity=part.getParent();
        var id=BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if (!id.getNamespace().equals("miststar")) return -1;
        return AtlasTree.REALMS.getOrDefault(id.getPath().equals("flamefish")?"fish":id.getPath(),-1);
    }

    static String source(ItemStack stack) {
        if (stack.getItem() instanceof PhaseTankItem) {
            var contents=PhaseTank.contents(stack);
            if (contents.isEmpty()) return "";
            if (contents.getFluid()==ProcessFluids.get("natural_gas")) return "mineral_natural_gas";
            var key=MaterialPhases.key(contents.getFluid());
            return key.isEmpty()?"":source(Cocoon.id(MaterialPhases.liquidId(key)+"_bucket"));
        }
        return source(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    static String source(ResourceLocation id) {
        String mineral=MineralGuide.source(id);
        if (mineral.equals(MineralGuide.AMBER)) return StasisTree.ID;
        if (!mineral.isEmpty()) return mineral;
        String alloy=AlloyGuide.source(id);
        if (!alloy.isEmpty()) return alloy;
        if (!id.getNamespace().equals("miststar")) return "";
        String name=id.getPath();
        String machine=MachineGuide.source(name);
        if (!machine.isEmpty()) return machine;
        if (FIELD_GEAR.contains(name) || COMPONENTS.contains(name)) return "";
        if (name.equals("star_enchanting_table")) return name;
        String harvest=PlantMaterials.source(name);
        if (!harvest.isEmpty()) return harvest;
        if (name.equals(Flyby.ID)) return "";
        if (name.equals(CanopyPassage.ID)) return "";
        if (name.equals(SoulModulator.ID)) return "";
        if (name.equals(VelocityFold.ID)) return "";
        if (name.equals(Architect.ID)) return "";
        if (name.equals(FalseStar.ID)) return "";
        if (name.equals(DormantSentinel.ID)) return "";
        if (name.equals(TianyuanNexus.ID)) return "";
        if (name.equals(DarkVoice.ID)) return "";
        if (name.equals(StellarSpot.ID)) return "";
        if(name.equals(FruitMimicBug.COOKED))return FruitMimicBug.ID;
        if (name.startsWith("cooked_")) name=name.substring(7);
        if (name.equals(StonehideMolt.ITEM)) return "stonehide";
        if (name.equals(WovenGear.VINE)) return Heartbind.ID;
        if (name.equals(WovenGear.FOX)) return ShadowFox.ID;
        if (name.equals(CrystalGear.COAT) || name.equals("sunback_milk_bucket")) return "sunback";
        if (name.equals("bellhart_milk_bucket")) return "bellhart";
        if (name.equals("irrigator_violet_berry_crop")) return IrrigatorDrake.ID;
        if (GIANT_ORIGINS.containsKey(name)) return GIANT_FRUIT;
        String plant=CULTIVATED_PLANTS.get(name);
        if (plant!=null) return plant;
        if (name.equals("vinefruit_crop") || name.equals("vinefruit_seeds")) return Vinefruit.ID;
        if (name.equals("adhesive_gourd_seeds") || name.equals("adhesive_gourd_stem") || name.equals("adhesive_gourd_mound")) return Geocarp.ID;
        if (name.endsWith("_leather")) name=name.substring(0,name.length()-8);
        if (name.equals("hakun_sky_drifter") || name.equals("hakun_sky_drifter_fin")) return "hakun_sky_drifter";
        if (name.equals(RockLizard.ID) || name.equals(RockLizard.DROP)) return RockLizard.ID;
        if (name.equals(IrrigatorDrake.ID) || name.equals(IrrigatorDrake.MEAT) || name.equals(DrakeNook.BERRY)
                || name.startsWith(DrakeNook.ID) || name.equals(DrakeNook.CACHE)) return IrrigatorDrake.ID;
        if (name.equals(BlueSpineDrake.ID) || name.equals(BlueSpineDrake.DROP)) return BlueSpineDrake.ID;
        if (name.equals(BonecrackerBird.ID) || name.equals(BonecrackerBird.DROP) || name.equals(BonecrackerBird.EGG)) return BonecrackerBird.ID;
        if (name.equals(Conetooth.ID) || name.equals(Conetooth.DROP)) return Conetooth.ID;
        if (name.equals(CannonLobeFish.ID) || name.equals(CannonLobeFish.DROP)) return CannonLobeFish.ID;
        if (name.equals(SpiralHornDrake.ID) || name.equals(SpiralHornDrake.DROP)) return SpiralHornDrake.ID;
        if (name.equals(RiffleGrappler.ID) || name.equals(RiffleGrappler.DROP)) return RiffleGrappler.ID;
        if (name.equals(GreenVineSnake.ID) || name.equals(GreenVineSnake.DROP)) return GreenVineSnake.ID;
        if (name.equals(ThermocolorFish.ID) || name.equals(ThermocolorFish.DROP) || name.equals(ThermocolorFish.BUCKET)) return ThermocolorFish.ID;
        if (name.equals(CurtainAnemone.ID) || name.equals(CurtainAnemone.FROND)) return CurtainAnemone.ID;
        if (name.equals(LuminousThreadworm.ID) || name.equals(LuminousThreadworm.DROP)) return LuminousThreadworm.ID;
        if (name.equals(CrookedTubeGnat.ID) || name.equals(CrookedTubeGnat.DROP)) return CrookedTubeGnat.ID;
        if (name.equals(ColdflameMistbird.ID) || name.equals(ColdflameMistbird.DROP) || name.equals(ColdflameMistbird.TRACE)) return ColdflameMistbird.ID;
        if (name.equals(GlowdanceInsect.ID) || name.equals(GlowdanceInsect.DROP) || name.equals(GlowdanceInsect.LAMP)) return GlowdanceInsect.ID;
        if (name.equals(ShoalSandfish.ID) || name.equals(ShoalSandfish.DROP) || name.equals(ShoalSandfish.BUCKET)) return ShoalSandfish.ID;
        if (name.equals(FishingBeast.ID) || name.equals(FishingBeast.DROP)) return FishingBeast.ID;
        if (name.equals(TwinSawSerpent.ID) || name.equals(TwinSawSerpent.DROP)) return TwinSawSerpent.ID;
        if (name.equals(SeaGlowSwarm.ID) || name.equals(SeaGlowSwarm.DROP)) return SeaGlowSwarm.ID;
        if (name.equals(SeaCrow.ID) || name.equals(SeaCrow.DROP) || name.equals(SeaCrow.RAW)) return SeaCrow.ID;
        if (name.equals(SeaJetHunter.ID) || name.equals(SeaJetHunter.DROP)) return SeaJetHunter.ID;
        if (name.equals(PelagicWindDancer.ID) || name.equals(PelagicWindDancer.DROP)) return PelagicWindDancer.ID;
        if (name.equals(RockplateGiantDrake.ID) || name.equals(RockplateGiantDrake.DROP)) return RockplateGiantDrake.ID;
        if (name.equals(HongTurtle.ID) || name.equals(HongTurtle.DROP) || name.equals(HongTurtle.RAW)) return HongTurtle.ID;
        if (name.equals(Drumwing.ID) || name.equals(Drumwing.DROP)) return Drumwing.ID;
        if (name.equals(Dragonbird.ID) || name.equals(Dragonbird.DROP)) return Dragonbird.ID;
        if (name.equals(LongneckRaptor.ID) || name.equals(LongneckRaptor.DROP)) return LongneckRaptor.ID;
        if (name.equals(GildedCliffBird.ID) || name.equals(GildedCliffBird.DROP)) return GildedCliffBird.ID;
        if (name.equals(FoliageMimicInsect.ID) || name.equals(FoliageMimicInsect.DROP)) return FoliageMimicInsect.ID;
        if (name.equals(LivingFlyingDisc.ID) || name.equals(LivingFlyingDisc.DROP)) return LivingFlyingDisc.ID;
        if (name.equals(PrismDancer.ID) || name.equals(PrismDancer.DROP)) return PrismDancer.ID;
        if (name.equals(WheelfaceBeast.ID) || name.equals(WheelfaceBeast.DROP)) return WheelfaceBeast.ID;
        if (name.equals(WhiskerDrake.ID) || name.equals(WhiskerDrake.DROP)) return WhiskerDrake.ID;
        if (name.equals(RosebandKit.ID) || name.equals(RosebandKit.DROP)) return RosebandKit.ID;
        if (name.equals(StrataWingDrake.ID) || name.equals(StrataWingDrake.DROP)) return StrataWingDrake.ID;
        if (name.equals(PulseBeast.ID) || name.equals(PulseBeast.DROP)) return PulseBeast.ID;
        if (name.equals(MistwingLuan.ID) || name.equals(MistwingLuan.DROP)) return MistwingLuan.ID;
        if (name.equals(FlutebeakCrane.ID) || name.equals(FlutebeakCrane.DROP)) return FlutebeakCrane.ID;
        if (name.equals(CanopyFanbackGiant.ID) || name.equals(CanopyFanbackGiant.DROP)) return CanopyFanbackGiant.ID;
        if (name.equals(PorcelainFurBeast.ID) || name.equals(PorcelainFurBeast.DROP)) return PorcelainFurBeast.ID;
        if (name.equals(SilkSpider.ID) || name.equals(SilkSpider.DROP)) return SilkSpider.ID;
        if (name.equals(HaloDrift.ID) || name.equals(HaloDrift.DROP)) return HaloDrift.ID;
        if (name.equals(ShimmerMoteColony.ID) || name.equals(ShimmerMoteColony.DROP)) return ShimmerMoteColony.ID;
        if (name.equals(SkyLightFilter.ID) || name.equals(SkyLightFilter.DROP) || name.equals(SkyLightFilter.NOTE)) return SkyLightFilter.ID;
        if (name.equals(WoodlandPlatedBeast.ID) || name.equals(WoodlandPlatedBeast.DROP)) return WoodlandPlatedBeast.ID;
        if (name.equals(AstralEyestalk.ID) || name.equals(AstralEyestalk.DROP)) return AstralEyestalk.ID;
        if (name.equals(Darkeye.ID) || name.equals(Darkeye.DROP)) return Darkeye.ID;
        if (name.equals(PhantomPlumeQiyi.ID) || name.equals(PhantomPlumeQiyi.DROP)) return PhantomPlumeQiyi.ID;
        if (name.equals(FootmawDrake.ID) || name.equals(FootmawDrake.DROP)) return FootmawDrake.ID;
        if (name.equals(AscendingCloud.ID) || name.equals(AscendingCloud.DROP)) return AscendingCloud.ID;
        if (name.equals(SilverCrystalVortex.ID) || name.equals(SilverCrystalVortex.DROP)) return SilverCrystalVortex.ID;
        if (name.equals(IceLittoralGel.ID) || name.equals(IceLittoralGel.FILM)) return IceLittoralGel.ID;
        if (name.equals(HoverSeed.ID) || name.equals(HoverSeed.DROP) || name.equals(HoverSeed.GRAIN) || name.equals(HoverSeed.LUCKY)) return HoverSeed.ID;
        if (name.equals(StasisDecomposer.ID) || name.equals(StasisDecomposer.DROP)) return StasisDecomposer.ID;
        if (name.equals(QuasarGel.ID) || name.equals(QuasarGel.DROP)) return QuasarGel.ID;
        if (name.equals(Vinefolk.ID) || name.equals(Vinefolk.DROP)) return Vinefolk.ID;
        if (name.equals(Yixing.ID) || name.equals(Yixing.DROP)) return Yixing.ID;
        if (name.equals(RefugeLink.ID) || name.equals(RefugeLink.DROP)) return RefugeLink.ID;
        if (name.equals(CloudFolk.ID) || name.equals(CloudFolk.DROP)) return CloudFolk.ID;
        if (name.equals(HorizonFolk.ID) || name.equals(HorizonFolk.DROP)) return HorizonFolk.ID;
        if (name.equals(Endseer.ID) || name.equals(Endseer.DROP)) return Endseer.ID;
        if (name.equals(OceanStarFolk.ID) || name.equals(OceanStarFolk.DROP)) return OceanStarFolk.ID;
        if (name.equals(StarEnvoy.ID) || name.equals(StarEnvoy.DROP)) return StarEnvoy.ID;
        if (name.equals(StarElf.ID) || name.equals(StarElf.DROP)) return StarElf.ID;
        if (name.equals(QuartzEdgeButterfly.ID) || name.equals(QuartzEdgeButterfly.DROP) || name.equals(QuartzEdgeButterfly.EGG)) return QuartzEdgeButterfly.ID;
        if (name.equals(SkybridgeFlyer.WEAVER) || name.equals(SkybridgeFlyer.FILM)) return SkybridgeFlyer.WEAVER;
        if (name.equals(SkybridgeFlyer.GLIDER) || name.equals(SkybridgeFlyer.VANE)) return SkybridgeFlyer.GLIDER;
        if (name.equals(StarGatherer.ID) || name.equals(StarGatherer.DROP)) return StarGatherer.ID;
        if (name.equals(Inkshade.ID) || name.equals(Inkshade.DROP)) return Inkshade.ID;
        if (name.equals(OrondeVillager.ID) || name.equals(OrondeVillager.DROP)) return OrondeVillager.ID;
        if (name.equals(CranialDome.ID) || name.equals(CranialDome.DROP)) return CranialDome.ID;
        if (name.equals(Lingting.ID) || name.equals(Lingting.DROP)) return Lingting.ID;
        if (name.equals(TianyuanRecord.ID) || name.equals(TianyuanRecord.DROP)) return TianyuanRecord.ID;
        if (name.equals(SeaChaffBug.ID) || name.equals(SeaChaffBug.DROP) || name.equals(SeaChaffBug.EGG)) return SeaChaffBug.ID;
        if (name.equals(CryogenicBeast.ID) || name.equals(CryogenicBeast.FUR)) return CryogenicBeast.ID;
        if (name.equals(FlagSymbiont.ID) || name.equals(FlagSymbiont.VEIL)) return FlagSymbiont.ID;
        if (name.equals(NightmareDrake.ID) || name.equals(NightmareDrake.DROP)) return NightmareDrake.ID;
        if (name.equals(EchoMote.ID) || name.equals(EchoMote.DROP)) return EchoMote.ID;
        if (name.equals(FractalDust.ID) || name.equals(FractalDust.SILK)) return FractalDust.ID;
        if (name.equals(MistFen.ID) || name.equals(MistFen.DROP)) return MistFen.ID;
        if (name.equals(GlimmerSheet.ID) || name.equals(GlimmerSheet.DROP)) return GlimmerSheet.ID;
        if (name.equals(Abyssfolk.ID) || name.equals(Abyssfolk.DROP)) return Abyssfolk.ID;
        if (name.equals(MillenniumBi.ID) || name.equals(MillenniumBi.DROP)) return MillenniumBi.ID;
        if (name.equals(Ringeye.ID) || name.equals(Ringeye.DROP)) return Ringeye.ID;
        if (name.equals(Moonclack.ID) || name.equals(Moonclack.DROP)) return Moonclack.ID;
        if (name.equals(MeltLink.ID) || name.equals(MeltLink.DROP)) return MeltLink.ID;
        if (name.equals(CrystalSoul.ID) || name.equals(CrystalSoul.DROP) || name.equals(CrystalSoul.CODEX)) return CrystalSoul.ID;
        if (name.equals(StringFlash.ID) || name.equals(StringFlash.DROP) || name.equals(StringFlash.CHART)) return StringFlash.ID;
        if (name.equals(Eraser.ID) || name.equals(Eraser.DROP)) return Eraser.ID;
        if (name.equals(LightExcavator.ID) || name.equals(LightExcavator.DROP)) return LightExcavator.ID;
        if (name.equals(ImitationVessel.ID) || name.equals(ImitationVessel.DROP)) return ImitationVessel.ID;
        if (name.equals(Sightwright.ID) || name.equals(Sightwright.DROP)) return Sightwright.ID;
        if (name.equals(Trifocal.ID) || name.equals(Trifocal.DROP)) return Trifocal.ID;
        if (name.equals(Ironspine.ID) || name.equals(Ironspine.DROP)) return Ironspine.ID;
        if (name.equals(IrisRecord.ID) || name.equals(IrisRecord.DROP)) return IrisRecord.ID;
        if (name.equals(RingworldOrb.ID) || name.equals(RingworldOrb.DROP)) return RingworldOrb.ID;
        if (name.equals(DriftLens.ID) || name.equals(DriftLens.DROP)) return DriftLens.ID;
        if (name.equals(WakeRecord.ID) || name.equals(WakeRecord.DROP)) return WakeRecord.ID;
        if (name.equals(BlackMountainFolk.ID) || name.equals(BlackMountainFolk.DROP)) return BlackMountainFolk.ID;
        if (name.equals(Youhai.ID) || name.equals(Youhai.DROP) || name.equals(Youhai.CHART)) return Youhai.ID;
        if (name.equals(Eversleeper.ID) || name.equals(Eversleeper.DROP)) return Eversleeper.ID;
        if (name.equals(PrimordialOrigin.ID) || name.equals(PrimordialOrigin.DROP)) return PrimordialOrigin.ID;
        if (name.equals(DarkLantern.ID) || name.equals(DarkLantern.DROP)) return DarkLantern.ID;
        if (name.equals(GoldscaleButterfly.ID) || name.equals(GoldscaleButterfly.DROP)) return GoldscaleButterfly.ID;
        if (name.equals(PrismBeetle.ID) || name.equals(PrismBeetle.DROP)) return PrismBeetle.ID;
        if (name.equals(MottledPlainVulture.ID) || name.equals(MottledPlainVulture.DROP)) return MottledPlainVulture.ID;
        if (name.equals(LacquerBorer.ID) || name.equals(LacquerBorer.DROP)) return LacquerBorer.ID;
        if (name.equals(BorderlandWisp.ID) || name.equals(BorderlandWisp.DROP)) return BorderlandWisp.ID;
        if (name.equals(Waveblade.ID) || name.equals(Waveblade.DROP)) return Waveblade.ID;
        if (name.equals(RotorwingGnat.ID) || name.equals(RotorwingGnat.DROP)) return RotorwingGnat.ID;
        if (name.equals(CavernMantisCrab.ID) || name.equals(CavernMantisCrab.DROP) || name.equals(CavernMantisCrab.RAW)) return CavernMantisCrab.ID;
        if (name.equals(GreyRingCrane.ID) || name.equals(GreyRingCrane.DROP)) return GreyRingCrane.ID;
        if (name.equals(JointclawMonkey.ID) || name.equals(JointclawMonkey.DROP)) return JointclawMonkey.ID;
        if (name.equals(SwellbackWhale.ID) || name.equals(SwellbackWhale.DROP)) return SwellbackWhale.ID;
        if (name.equals(EchoBasinWhale.ID) || name.equals(EchoBasinWhale.DROP)) return EchoBasinWhale.ID;
        if (name.equals(AncientDrillCrab.ID) || name.equals(AncientDrillCrab.DROP)) return AncientDrillCrab.ID;
        if (name.equals(SpringDrake.ID) || name.equals(SpringDrake.DROP)) return SpringDrake.ID;
        if (name.equals(CliffBubble.ID) || name.equals(CliffBubble.DROP)) return CliffBubble.ID;
        if (name.equals(MarineFurball.ID) || name.equals(MarineFurball.DROP) || name.equals(MarineFurball.FLESH)) return MarineFurball.ID;
        if (name.equals(Noctiluca.ID) || name.equals(Noctiluca.DROP) || name.equals(Noctiluca.FOLIO)) return Noctiluca.ID;
        if (name.equals(Baitfish.ID) || name.equals(Baitfish.DROP) || name.equals(Baitfish.BUCKET)) return Baitfish.ID;
        if (name.equals(Sluicefish.ID) || name.equals(Sluicefish.DROP)) return Sluicefish.ID;
        if (name.equals(LibrarySpirit.ID) || name.equals(LibrarySpirit.DROP)) return LibrarySpirit.ID;
        if (name.equals(Knotfish.ID) || name.equals(Knotfish.DROP) || name.equals(Knotfish.BUCKET)) return Knotfish.ID;
        if (name.equals(CascadeBarMouth.ID) || name.equals(CascadeBarMouth.DROP)) return CascadeBarMouth.ID;
        if (name.equals(PrismaticReefShark.ID) || name.equals(PrismaticReefShark.DROP)) return PrismaticReefShark.ID;
        if (name.equals(GreenBeacon.ID) || name.equals(GreenBeacon.DROP) || name.equals(GreenBeacon.FOLIO)) return GreenBeacon.ID;
        if (name.equals(VineAnemone.ID) || name.equals(VineAnemone.DROP)) return VineAnemone.ID;
        if (name.equals(SiltMimic.ID) || name.equals(SiltMimic.DROP)) return SiltMimic.ID;
        if (name.equals(SeaWhorlSwarm.ID) || name.equals(SeaWhorlSwarm.DROP)) return SeaWhorlSwarm.ID;
        if (name.equals(CavitationEel.ID) || name.equals(CavitationEel.DROP)) return CavitationEel.ID;
        if (name.equals(SpiralSnail.ID) || name.equals(SpiralSnail.PLATE)) return SpiralSnail.ID;
        if (name.equals(Ringfish.ID) || name.equals(Ringfish.DROP) || name.equals(Ringfish.POD)) return Ringfish.ID;
        if (name.equals(Branchstreamer.ID) || name.equals(Branchstreamer.DROP)) return Branchstreamer.ID;
        if (name.equals(MercuryWing.ID) || name.equals(MercuryWing.DROP)) return MercuryWing.ID;
        if (name.equals(OriginSpore.ID) || name.equals(OriginSpore.DROP)) return OriginSpore.ID;
        if (name.equals(Whisperer.ID) || name.equals(Whisperer.DROP)) return Whisperer.ID;
        if (name.equals(AuroraDrifter.ID) || name.equals(AuroraDrifter.DROP)) return AuroraDrifter.ID;
        if (name.equals(OceanStock.LIZARD) || name.equals(OceanStock.CUT)) return OceanStock.LIZARD;
        if (name.equals(OceanStock.BEAST) || name.equals(OceanStock.PORTION)) return OceanStock.BEAST;
        if (name.equals("chaka_creature") || name.equals("chaka_creature_ear_plume")) return "chaka_creature";
        if (name.equals("shifting_hound") || name.equals("shifting_hound_photoscale")) return "shifting_hound";
        if (name.equals("celestial_demon") || name.equals("celestial_demon_carapace_strip")) return "celestial_demon";
        if (name.equals("iceberg_turtle") || name.equals("iceberg_turtle_scute")) return "iceberg_turtle";
        if (name.equals("snow_membrane") || name.equals("snow_membrane_mucilage")) return "snow_membrane";
        if (name.equals(PrismWisp.DROP)) return PrismWisp.ID;
        if (name.equals(PinnacleBird.DROP) || name.equals(PinnacleBird.ID)) return PinnacleBird.ID;
        if (name.startsWith(DeadThunderwood.ID+"_") || name.equals(DeadThunderwood.CHIP) || name.equals(DeadThunderwood.LEAF)) return Thunderwood.ID;
        if (name.startsWith(Thunderwood.ID+"_")) return Thunderwood.ID;
        if (name.equals(ThunderChime.ID) || name.equals(ThunderRation.BRANCH) || name.equals(ThunderRation.SEALED)
                || name.equals(ThunderRation.OPEN) || name.equals(ThunderRation.BATON)) return Thunderwood.ID;
        if (name.startsWith(Clearspace.ID+"_")) return Clearspace.ID;
        if (name.equals(SkyConeSnail.DROP)) return SkyConeSnail.ID;
        if (name.equals(ShadowFox.DROP)) return ShadowFox.ID;
        if (name.equals(BoatLotus.DROP)) return BoatLotus.ID;
        if (name.equals(CliffShadowTree.SAMPLE)) return CliffShadowTree.ID;
        if (name.equals("stellar_migrant_feather") || name.equals("stellar_migrant_avian")) return "stellar_migrant_avian";
        if (name.equals("starlight_stem")) return Starplate.ID;
        if (name.equals(FlowingCrystal.ID) || name.equals(FlowingCrystal.SHARD)) return FlowingCrystal.ID;
        if (name.startsWith(InvertedRoot.ID+"_") || name.startsWith(InvertedRoot.GALLERY+"_")) return InvertedRoot.ID;
        if (name.startsWith("hostwood_")) return Hostwood.ID;
        if (!Grove.source(name).isEmpty()) return Grove.source(name);
        if (name.equals(TramVine.TUFT) || name.equals(TramVine.ID)) return TramVine.ID;
        if (name.equals(SailRaft.ID)) return "arcbamboo";
        if (name.equals(StoneStrings.ID)) return "stripe";
        if (name.startsWith(HeartwoodCoin.BASE)) return Grove.MOON;
        if (name.equals(Forgewire.SEGMENT)) return Forgewire.ID;
        if (name.startsWith(Ironbark.ID+"_") || name.equals("ironbark_shell_door")
                || name.equals(Ironbark.BLANK) || name.equals(Ironbark.INGOT) || name.equals(Ironbark.STICK)) return Ironbark.ID;
        if (name.startsWith(ThawTree.ID+"_")) return ThawTree.ID;
        if (name.equals(GlassThread.ID) || name.equals(GlassThread.CROWN) || name.equals(GlassThread.SAMPLE)
                || name.startsWith(GlassThread.HOST+"_")) return GlassThread.ID;
        if (name.startsWith(CrackleCrown.ID+"_")) return ReactiveFlora.FRUIT;
        if (name.startsWith(SpireTree.ID+"_")) return SpireTree.ID;
        if (name.equals(PrimordialVine.ID) || name.equals(PrimordialVine.DRY) || name.equals(PrimordialVine.NOTE) || name.equals(PrimordialVine.CHIP)) return PrimordialVine.ID;
        if (name.equals(HollowVine.ID) || name.equals(HollowVine.LEAF) || name.equals(HollowVine.FRUIT) || name.equals(HollowVine.SAP)) return HollowVine.ID;
        if (name.equals(TallGrass.ID)) return TallGrass.ID;
        if (name.startsWith(StasisTree.ID+"_")) return StasisTree.ID;
        if (name.equals(SpireSkein.ID) || name.equals(SpireSkein.CUT) || name.equals(SpireSkein.ROOT) || name.equals(SpireSkein.WHOLE)) return SpireSkein.ID;
        if (name.equals(SeafloorVelvet.ID) || name.equals(SeafloorVelvet.DROP) || name.equals(SeafloorVelvet.SECTION) || name.equals(SeafloorVelvet.FOLIO)) return SeafloorVelvet.ID;
        if (name.equals(Bubblecap.ID)) return Bubblecap.ID;
        if (name.equals(Vinefruit.ID) || name.equals(Vinefruit.WHOLE) || name.equals(Vinefruit.JUICE)) return Vinefruit.ID;
        if (name.equals(GhostfireAnt.DROP) || name.equals(GhostfireAnt.NEST)) return GhostfireAnt.ID;
        if (name.equals(RainbowDrake.STONE)) return RainbowDrake.ID;
        if (name.startsWith(VaporTree.ID+"_")) return VaporTree.FRUIT;
        if (name.equals(Ghostface.BARK) || name.startsWith(Ghostface.ID+"_")) return Ghostface.ID;
        if (name.startsWith(Firegod.ID+"_")) return Firegod.ID;
        if (name.equals(Stormlink.SAMPLE) || name.equals(Stormlink.ID)) return Stormlink.ID;
        if (name.equals(MountainBristle.ID) || name.equals(MountainBristle.SEED) || name.equals(MountainBristle.YOUNG)) return MountainBristle.ID;
        if (name.equals(NeuralTree.PIECE) || name.equals(NeuralTree.SAMPLE) || name.equals(NeuralTree.ID)) return NeuralTree.ID;
        if (name.equals(CanyonSapling.ID) || name.equals(CanyonSapling.SAMPLE)) return CanyonSapling.ID;
        if (Highforest.part(name) || name.equals(Highforest.BUD) || name.equals(Highforest.PLATE)) return Highforest.ID;
        if (name.equals(CliffSeedling.SAMPLE)) return CliffSeedling.ID;
        if (name.equals(CoastalFlora.TUFT)) return CoastalFlora.FELT;
        if (name.equals(ReefStratum.BED) || name.equals(ReefStratum.CHIP)) return RoamingReef.ID;
        if (name.equals(LuminousColony.DUST) || name.equals(RiftFossil.COLONY)) return LuminousColony.ID;
        if (name.startsWith(Frontier.SAND)) return Frontier.SAND;
        if (name.startsWith(Frontier.GRASS)) return Frontier.GRASS;
        if (name.startsWith(Frontier.GLOW)) return Frontier.GLOW;
        if (name.startsWith("starphantom_")) return "starphantom_tree";
        if (name.equals("nightglow_butterfly_wing")) return "nightglow_butterfly";
        if (name.startsWith("sea_salt_")) return "sea_salt_tree";
        if (name.startsWith("rain_canopy_")) return "rain_canopy_tree";
        return switch(name) {
            case "hollow_gourd_sap",Wingseed.ID -> "hollow_gourd";
            case "celestial_songbird_feather" -> "celestial_songbird";
            case "air_sac_jellyfish_fragment" -> "air_sac_jellyfish";
            case "forest_mouse_meat","forest_mouse" -> "forest_mouse";
            case "whitestone_clam_meat","whitestone_clam" -> "whitestone_clam";
            case "silkbind_spider_silk","silkbind_spider_eye" -> "silkbind_spider";
            case "moss_crawler_turf" -> "moss_crawler";
            case JawreedArch.ID -> "jawreed";
            case "arcbamboo_flower" -> "arcbamboo";
            case DewBranch.ID -> DawnMist.ID;
            case "cloud_bloom_pollen",BloomPlanter.ID,BloomSeed.PARASOL,BloomSeed.SHELL -> "cloud_bloom_flower";
            case "adhesive_gourd_slurry" -> "adhesive_gourd";
            case "white_tower_coral_fragment" -> "white_tower_coral";
            case "beach_edge_shrub_cutting" -> "beach_edge_shrub";
            case "meadow_seagrass_dry_leaf" -> "meadow_seagrass";
            case "cracklefruit_spice" -> "cracklefruit";
            case DullSedge.FRESH,DullSedge.LEAF,DullSedge.CLEAR,DullSedge.SOUP -> DullSedge.ID;
            case SiphonAlgae.FILM,SiphonAlgae.LAMINATE -> SiphonAlgae.ID;
            case "magnet_grass_fibers" -> "magnet_grass";
            case "volcanic_sulfur_grass_leaf" -> "volcanic_sulfur_grass";
            case "abyssal_lantern_squid_sucker" -> "abyssal_lantern_squid";
            case "shatterbone_squid_bone_fragment" -> "shatterbone_squid";
            case "snow_crystal_rabbit_snow_mucus" -> "snow_crystal_rabbit";
            case "wind_tube_knot_tube" -> "wind_tube_knot";
            case "gilded_crown_turtle_shell" -> "gilded_crown_turtle";
            case "glide_ghost_mouse_membrane" -> "glide_ghost_mouse";
            case "whole_cave_scavenger_beetle" -> "cave_scavenger_beetle";
            case "taiji_bird_feather_pair" -> "taiji_bird";
            case TridentCrab.SHELL -> TridentCrab.ID;
            case TidalHorseshoe.SHELL -> TidalHorseshoe.ID;
            case SandSponge.TISSUE -> SandSponge.ID;
            case Thornfruit.SEED -> Thornfruit.ID;
            case Ruststone.SHELL -> Ruststone.ID;
            case "polar_gull_meat","polar_gull","polar_gull_feather" -> "polar_gull";
            case "fruit_mimic_bug_meat" -> "fruit_mimic_bug";
            case DuskFirefly.SAMPLE -> DuskFirefly.ID;
            case NeedleParasite.SPECIMEN -> NeedleParasite.ID;
            case ParachuteAnt.SILK -> ParachuteAnt.ID;
            case "bone_ant_nest_aggregate" -> "bone_ant";
            case SpearBeast.TUFT -> SpearBeast.ID;
            case GiantCentipede.DROP -> GiantCentipede.ID;
            case AzureRunner.DROP -> AzureRunner.ID;
            case BurrowTrap.DROP -> BurrowTrap.ID;
            case Ironwing.DROP -> Ironwing.ID;
            case PairedArm.DROP -> PairedArm.ID;
            case LivingVine.DROP,LivingVine.FOLIO -> LivingVine.ID;
            case LureInsect.DROP -> LureInsect.ID;
            case HandInsect.DROP -> HandInsect.ID;
            case TripodMantid.LEG -> TripodMantid.ID;
            case Ridgeback.RAW,Ridgeback.ID,Ridgeback.BUCKET,AlgaRaft.STUDY -> Ridgeback.ID;
            case AlgaRaft.ID,AlgaRaft.DROP -> AlgaRaft.ID;
            case StormBell.THREAD -> StormBell.ID;
            case Bladefin.FINS -> Bladefin.ID;
            case SeaDisc.LINING -> SeaDisc.ID;
            case SandFilter.MEMBRANE -> SandFilter.ID;
            case DrapeWorm.SAMPLE -> DrapeWorm.ID;
            case MirageBeast.SKIN -> MirageBeast.ID;
            case LivingSpire.SAMPLE -> LivingSpire.ID;
            case HookedVine.PIECE -> HookedVine.ID;
            case MirrorSnake.SAMPLE -> MirrorSnake.ID;
            case SaltGrinder.CLAW -> SaltGrinder.ID;
            case GlowEyeVulture.FEATHER -> GlowEyeVulture.ID;
            case Heartbind.SEGMENT -> Heartbind.ID;
            case MistjawDrake.CLAW -> MistjawDrake.ID;
            case PlainsHunter.PLATE -> PlainsHunter.ID;
            case IceBurrower.DROP -> IceBurrower.ID;
            case Frostblood.SAMPLE, Frostblood.CRYSTAL -> Frostblood.ID;
            case SnowPuff.TUFT, SnowPuff.RAW, SnowPuff.COOKED -> SnowPuff.ID;
            case FrostShade.SCUTE -> FrostShade.ID;
            case Whiplash.RAW, Whiplash.COOKED, Whiplash.DISC -> Whiplash.ID;
            case SkyReaper.REMAINS -> SkyReaper.ID;
            case EclipseBee.SHELL -> EclipseBee.ID;
            case EclipseColony.PLATE -> EclipseColony.ID;
            case TendrilButterfly.TENDRIL -> TendrilButterfly.ID;
            case BounceMimic.SAMPLE -> BounceMimic.ID;
            case EmberMouse.FUR -> EmberMouse.ID;
            case Starplate.ID,Starplate.SHARD,StarLamp.ID -> Starplate.ID;
            case LightPlatform.ID,LightPlatform.SHELL -> LightPlatform.ID;
            case Silkfoot.BEADS -> Silkfoot.ID;
            case AmbushAnimal.FILM -> AmbushAnimal.GEL;
            case AmbushAnimal.REMAINS -> AmbushAnimal.NEEDLE;
            case CurrentAnimal.TISSUE,CurrentAnimal.FEED,LongTube.FLUID -> CurrentAnimal.TUBE;
            case CurrentAnimal.EDGE -> CurrentAnimal.SPIN;
            case RadiantScorpion.SHELL -> RadiantScorpion.ID;
            case Timewheel.LIVE,Timewheel.SAMPLE -> Timewheel.ID;
            case "triple_tube_fish_sensory_tubes","triple_tube_fish_bucket" -> AbyssFish.TUBE;
            case "bipolar_eel_meat","bipolar_eel_small_bones","bipolar_eel_bucket","bipolar_eel" -> AbyssFish.EEL;
            case "longbody_twistworm_luminous_skin" -> RockbedAnimal.WORM;
            case "rockbed_disc_starfish_lobe" -> RockbedAnimal.DISC;
            case "sevenstripe_fish","sevenstripe_fish_bucket","sevenstripe_slice" -> "sevenstripe_fish";
            case "roaming_reef_fragment" -> "roaming_reef";
            case "cleaner_suckerfish_mouth_disc","cleaner_suckerfish_bucket" -> "cleaner_suckerfish";
            case "aurora_fish_prism_film" -> "aurora_fish";
            case "aggregate_jellyfish_colony_fragment" -> "aggregate_jellyfish";
            case "sigh_whale_filaments" -> "sigh_whale";
            case "geothermal_drake_claw" -> "geothermal_drake";
            case "ember_roller_scute" -> "ember_roller";
            case "giant_sphere_alga_root_net" -> "giant_sphere_alga";
            case "floating_trileaf_plant" -> "floating_trileaf";
            case "vapor_cloud_fruit_whole",Shore.HUSK -> "vapor_cloud_fruit";
            case "canopy_fish_raw","canopy_fish_bucket","canopy_fish" -> "canopy_fish";
            case "silver_bream_meat","silver_bream" -> "silver_bream";
            case "raw_mudstripe_fillet","mudstripe_fish_roe_strand","mudstripe_fish" -> "mudstripe_fish";
            case "resin_grass_resin","resin_grass" -> "resin_grass";
            case WritingDesk.MOULD -> "resin_grass";
            case WritingDesk.INK -> "line_leaf_grass";
            case "indigo_mat_grass","indigo_mat_soil" -> "indigo_mat_grass";
            case FissureMoss.WILD,FissureMoss.ROOT,FissureMoss.SPRIG -> FissureMoss.WILD;
            case "dish_bloom","dish_bloom_disc" -> "dish_bloom";
            case "sea_tree","sea_branch","sea_sapling","silver_sac","silver_fiber",SacFragment.ID -> "grove";
            case "stripe_log","stripe_sapling","stripe_leaves",PlanetLoot.WRECK -> "stripe";
            case "flamefish","flamefish_bucket",RiftFossil.ID -> "fish";
            case "leaper_bucket" -> "leaper";
            case "prismatic_towel","prismatic_furball_fur" -> "rare_furball";
            case "furball_fur","furball_hide","furball_meat","white_coin","red_coin","blue_coin","purple_coin" -> "furball";
            case "cloud_swallow_tuft","cloud_dew","cloud_swallow" -> "cloud_swallow";
            case "flicker_mist_motes","charged_mist","flicker_mist" -> "flicker_mist";
            case "thunder_shock_condensate","flicker_mist_egg",Shore.BroodShell.ID,"thunder_shock" -> "thunder_shock";
            case "auk_egg","auk_feather" -> "white_auk";
            case "bubble_cap" -> "leafback";
            case "night_cat_thread" -> "night_cat";
            case "anchorgrass_stem" -> "anchorgrass";
            case "ribbonweed_stem" -> "ribbonweed";
            default -> SCANNABLE.contains(name) && !SKY.contains(name) && !PulsarTree.ID.equals(name)
                    && !CityAtlas.PLACES.contains(name) ? name : "";
        };
    }

    // 仅复用岚星注册名对应的固定来源，机型页公开，拾取或拆下成品不推进制作记录
    static String inventoryPage(ResourceLocation id) {
        if (!id.getNamespace().equals("miststar")) return source(id);
        return inventoryPages.computeIfAbsent(id,key->MachineGuide.source(key.getPath()).isEmpty()?source(key):"");
    }

    private static Map<ResourceLocation,Integer> collect(ServerPlayer p) {
        var now=new HashMap<ResourceLocation,Integer>();
        var inventory=p.getInventory();
        inscribed(p,p.containerMenu.getCarried());
        if (p.containerMenu instanceof net.minecraft.world.inventory.EnchantmentMenu menu)
            inscribed(p,menu.getSlot(0).getItem());
        for (int i=0;i<inventory.getContainerSize();i++) {
            var stack=inventory.getItem(i);
            if (stack.isEmpty()) continue;
            inscribed(p,stack);
            // 储罐的物品标识不随内容改变，直接按当前所装的物质解锁
            if (stack.getItem() instanceof PhaseTankItem) {
                String page=source(stack);
                if (!page.isEmpty()) unlock(p,page);
                continue;
            }
            var id=BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (!inventoryPage(id).isEmpty()) now.merge(id,stack.getCount(),Integer::sum);
        }
        return now;
    }

    static void inscribed(ServerPlayer player,ItemStack stack) {
        if (stack.isEmpty()) return;
        if (stack.is(StarEnchanting.ITEM.get())) unlock(player,"star_enchanting_table");
        if (stack.is(Miststar.PRISM_FUR.get()) || stack.is(Miststar.TOWEL.get()))
            for (String id:AEROSPACE) unlock(player,id);
        // 附魔不改变物品数量，铁砧结果和附魔书也需独立检查
        if (!stack.isEnchanted() && !stack.has(net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS)) return;
        for (var enchantment:StarEnchantments.recorded(stack).keySet()) {
            var key=enchantment.unwrapKey().orElse(null);
            if (key!=null && key.location().getNamespace().equals("miststar") && StarEnchantments.IDS.contains(key.location().getPath()))
                unlock(player,"enchantment_"+key.location().getPath());
        }
    }

    private static void crafted(ServerPlayer player,ItemStack stack,net.minecraft.world.Container input) {
        inscribed(player,stack);
        MachineGuide.crafted(player,stack,input);
        var id=BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!id.getNamespace().equals("miststar")) return;
        obtainedCrop(player,id);
        String alloy=AlloyGuide.source(id);
        if (!alloy.isEmpty()) unlock(player,alloy);
        int step=FLIGHT.indexOf(id.getPath());
        if (step<0 || step+1>=FLIGHT.size() || step>0 && !known(player).contains(id.getPath())) return;
        // 物品充电及合并修补也会触发制作事件，只有本档制作配方才能解锁下一档
        if (!(input instanceof net.minecraft.world.inventory.CraftingContainer grid)) return;
        var level=player.serverLevel();
        level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING,grid.asCraftInput(),level)
                .filter(recipe->recipe.id().equals(id)).ifPresent(recipe->unlock(player,FLIGHT.get(step+1)));
    }

    static void inventory(ServerPlayer p) {
        var now=collect(p);
        var old=counts.put(p,now);
        if (old==null && p.getPersistentData().getCompound(ServerPlayer.PERSISTED_NBT_TAG).contains(TAG)) return;
        for (var item : now.entrySet()) {
            if (old!=null && item.getValue()<=old.getOrDefault(item.getKey(),0)) continue;
            String key=inventoryPage(item.getKey());
            obtainedCrop(p,item.getKey());
            if (key.equals(GIANT_FRUIT)) continue;
            if (item.getKey().getPath().equals(Bubblecap.FOOD)) unlock(p,Bubblecap.ID);
            if (key.equals(StasisTree.ID) && item.getKey().getPath().equals(StasisTree.AMBER)) key=MineralGuide.AMBER;
            unlock(p,key);
        }
    }

    private static void showTarget(ServerPlayer p,String key,boolean fresh,Component note) {
        boolean target=key.equals("planet") || key.equals(MEMORY);
        var line=Component.translatable(target?"survey.miststar.target":fresh?"survey.miststar.new":"survey.miststar.known",
                Component.translatable(key.equals(MEMORY)?CocoonTide.get(p.serverLevel()).current(p.serverLevel()):"atlas.miststar."+key));
        if (note!=null) line.append("  ").append(note);
        p.displayClientMessage(line,true);
    }

    // 沿视线逐个检查区块，在首个未加载边界前停下，避免扫描请求生成地形
    private static Vec3 scanEnd(net.minecraft.world.entity.player.Player p,Vec3 from,Vec3 dir) {
        int x=p.getBlockX()>>4,z=p.getBlockZ()>>4;
        int dx=dir.x>0 ? 1 : -1,dz=dir.z>0 ? 1 : -1;
        double nextX=dir.x==0 ? Double.POSITIVE_INFINITY : ((x+(dx>0 ? 1 : 0))*16-from.x)/dir.x;
        double nextZ=dir.z==0 ? Double.POSITIVE_INFINITY : ((z+(dz>0 ? 1 : 0))*16-from.z)/dir.z;
        while (Math.min(nextX,nextZ)<=RANGE) {
            double distance=Math.min(nextX,nextZ);
            if (nextX==distance) {
                x+=dx;
                nextX+=16/Math.abs(dir.x);
            }
            if (nextZ==distance) {
                z+=dz;
                nextZ+=16/Math.abs(dir.z);
            }
            if (!p.level().hasChunk(x,z)) return from.add(dir.scale(Math.max(0,distance-.001)));
        }
        return from.add(dir.scale(RANGE));
    }

    private static boolean visible(ServerPlayer p,Vec3 eye) {
        Vec3 from=p.getEyePosition();
        Vec3 end=scanEnd(p,from,eye.subtract(from).normalize());
        return from.distanceToSqr(eye)<=from.distanceToSqr(end) && p.serverLevel().clip(new ClipContext(from,eye,ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,p)).getType()==HitResult.Type.MISS;
    }

    static boolean threeMoons(ServerPlayer player) {
        var level=player.serverLevel();
        if (!BiomeCompass.active(level) || LocalWeather.obscured(level,player.blockPosition()) || player.isUnderWater()) return false;
        var from=player.getEyePosition();
        double days=level.getDayTime()/24000.;
        float sun=level.getSunAngle(0);
        // 服务端逐个复核地平线、前后遮挡和地形
        for (var moon:Orbits.values()) {
            var pos=moon.at(days,sun);
            var dir=moon.vector(pos).normalize();
            if (pos.elevation()<=0 || pos.phase()==8 || dir.dot(player.getLookAngle())<=0
                    || !sky(dir,days,sun,false).equals(moon.name().toLowerCase(Locale.ROOT))) return false;
            if (level.clip(new ClipContext(from,scanEnd(player,from,dir),ClipContext.Block.VISUAL,
                    ClipContext.Fluid.NONE,player)).getType()!=HitResult.Type.MISS) return false;
        }
        return true;
    }

    static net.minecraft.world.entity.LivingEntity observed(net.minecraft.world.entity.player.Player p) {
        var from=p.getEyePosition();
        var end=scanEnd(p,from,p.getLookAngle());
        var block=scanBlock(p,from,end);
        var hit=entityHit(p,from,block);
        if (hit!=null && VineSight.before(p.level(),from,hit.getLocation())!=null) return null;
        if (hit!=null && hit.getEntity() instanceof WhiskerDrake.Limb limb) return limb.getParent();
        if (hit!=null && hit.getEntity() instanceof NightmareDrake.Section s) return s.getParent();
        if (hit!=null && hit.getEntity() instanceof MillenniumBi.Piece s) return s.getParent();
        if (hit!=null && hit.getEntity() instanceof LongTube.Segment section && section.isPickable()) return section.getParent();
        if (hit!=null && hit.getEntity() instanceof SwellbackWhale.Piece whale && whale.getParent().isAlive()) return whale.getParent();
        return hit!=null && hit.getEntity() instanceof net.minecraft.world.entity.LivingEntity live && live.isAlive()?live:null;
    }

    private static EntityHitResult entityHit(net.minecraft.world.entity.player.Player p,Vec3 from,HitResult block) {
        // 沿用原版射线查询收集居民，避免再次遍历沿途区块
        var residents=new ArrayList<LanxingNpc>();
        var hit=ProjectileUtil.getEntityHitResult(p,from,block.getLocation(),p.getBoundingBox().expandTowards(block.getLocation().subtract(from)).inflate(1),
                e->{
                    if (e.isSpectator() || !e.isPickable()) return false;
                    if (e instanceof LanxingNpc npc && npc.isAlive()) residents.add(npc);
                    return true;
                },from.distanceToSqr(block.getLocation()));
        // 居民肩袖和发饰超出通行碰撞箱，只在最近遮挡前补查可见轮廓
        var end=hit==null?block.getLocation():hit.getLocation();
        for (var npc:residents) {
            var box=npc.getBoundingBox().inflate(.125,0,.125).expandTowards(0,.125,0);
            var point=box.clip(from,end);
            if (point.isEmpty()) continue;
            end=point.get();
            hit=new EntityHitResult(npc,end);
        }
        return hit;
    }

    private static BlockHitResult scanBlock(net.minecraft.world.entity.player.Player p,Vec3 from,Vec3 end) {
        // 星海、原油和液态硫可以直接调查，普通水域仍可透过水面观察海床和生物
        boolean cocoon=p.level().dimension()==Cocoon.KEY;
        return p.level().clip(new ClipContext(from,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.ANY,p) {
            @Override public net.minecraft.world.phys.shapes.VoxelShape getFluidShape(
                    net.minecraft.world.level.material.FluidState state,net.minecraft.world.level.BlockGetter level,
                    net.minecraft.core.BlockPos pos) {
                if (state.isEmpty()) return net.minecraft.world.phys.shapes.Shapes.empty();
                var type=state.getType().getFluidType();
                return cocoon || type==MineralFluids.OIL.type.get() || type==MineralFluids.SULFUR.type.get()
                        ? state.getShape(level,pos) : net.minecraft.world.phys.shapes.Shapes.empty();
            }
        });
    }

    static Focus focus(ServerPlayer p) {
        Vec3 from=p.getEyePosition(),dir=p.getLookAngle();
        var world=p.serverLevel();
        var end=scanEnd(p,from,dir);
        var block=scanBlock(p,from,end);
        var hit=entityHit(p,from,block);
        String vine=VineSight.before(world,from,hit==null?block.getLocation():hit.getLocation());
        if (vine!=null) return new Focus(vine,-1,world.getGameTime());
        String key="";
        if (hit!=null && hit.getEntity() instanceof LanxingNpc npc) key=identity(npc);
        else if (hit!=null && hit.getEntity() instanceof Furball ball && (ball.giant() || ball.prismatic())) key="rare_furball";
        else if (hit!=null) key=source(BuiltInRegistries.ENTITY_TYPE.getKey(hit.getEntity().getType()));
        else if (block.getType()==HitResult.Type.BLOCK) {
            var state=world.getBlockState(block.getBlockPos());
            key=state.is(MoltenCore.BLOCK.get())?AccidentGuide.PAGE:
                    state.is(Shore.block(DishBasin.ID)) && DishBasin.planted(state)?DishBloom.ID:
                    source(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
            if (key.equals(GIANT_FRUIT)) key="";
            // 成形后的外壳对应整座设备，独立机壳和端口仍可查自己的构件页。
            if (state.getBlock() instanceof Storage.Unit unit && unit.part==Storage.Part.SHELL
                    && state.getValue(Storage.FORMED)) {
                var storage=StorageStructure.find(world,block.getBlockPos());
                if (storage!=null) key=MachineGuide.storagePage(storage.kind);
            }
            if (state.getBlock() instanceof StasisTree && state.getValue(StasisTree.PART)==5
                    && state.getValue(StasisTree.CURE)==2) key=MineralGuide.AMBER;
            if (state.is(net.minecraft.world.level.block.Blocks.CHEST) && Transit.lunar(world))
                key=LunarJournal.scan(world,block.getBlockPos());
            else if (state.is(net.minecraft.world.level.block.Blocks.CHEST) && PlanetEcology.nativeWorld(world))
                key=UnderdeepJournal.scan(world,block.getBlockPos());
            // 门牌优先识别营业点，建筑内的其他可调查物仍按本身的来源识别
            if ((key.isEmpty() || state.is(Timber.STRIPE.block("wall_sign"))) && PlanetEcology.nativeWorld(world)) {
                String building=CityWorld.scan(world,block.getBlockPos());
                if (building.equals(Bank.ENTRY) || key.isEmpty() && SCANNABLE.contains(building)) key=building;
                else if (building.isEmpty() && BankOutpost.scan(world,block.getBlockPos())) key=Bank.OUTPOST;
            }
        } else if (world.dimension()==Cocoon.KEY) {
            // 海面在已加载范围外仍有倒影，不能把它当成地平线或天穹
            if (dir.y<0) {
                double distance=(63.89-from.y)/dir.y;
                if (distance>0 && distance*distance>=from.distanceToSqr(end)) {
                    var sea=net.minecraft.core.BlockPos.containing(from.add(dir.scale(distance)));
                    if (!Cocoon.island(sea.getX(),sea.getZ())) key=Cocoon.ENZYME;
                }
            } else if (dir.y<=.24) key="universe_end";
            else return new Focus(MEMORY,-1,world.getGameTime());
        } else if ((BiomeCompass.active(world) && !LocalWeather.obscured(world,p.blockPosition()) || Transit.lunar(world))
                && !p.isUnderWater() && world.clip(new ClipContext(from,end,
                ClipContext.Block.VISUAL,ClipContext.Fluid.NONE,p)).getType()==HitResult.Type.MISS) {
            var site=Planets.observer(world);
            key=sky(dir,world.getDayTime()/24000.,world.getSunAngle(0),
                    site==Orbits.SHUANGLIN || site==null && Math.cos(world.getSunAngle(0))<.225,site);
        }
        if (hit!=null && hit.getEntity() instanceof WheelfaceBeast.Section part) return new Focus(WheelfaceBeast.ID,part.getParent().getId(),world.getGameTime());
        if (hit!=null && hit.getEntity() instanceof NightmareDrake.Section s) return new Focus(NightmareDrake.ID,s.getParent().getId(),world.getGameTime());
        if (hit!=null && hit.getEntity() instanceof MillenniumBi.Piece s) return new Focus(MillenniumBi.ID,s.getParent().getId(),world.getGameTime());
        if (hit!=null && hit.getEntity() instanceof WhiskerDrake.Limb part) return new Focus(WhiskerDrake.ID,part.getParent().getId(),world.getGameTime());
        if (hit!=null && hit.getEntity() instanceof LongTube.Segment section) return new Focus(CurrentAnimal.TUBE,section.getParent().getId(),world.getGameTime());
        if (hit!=null && hit.getEntity() instanceof SwellbackWhale.Piece whale) return new Focus(SwellbackWhale.ID,whale.getParent().getId(),world.getGameTime());
        if (hit!=null && hit.getEntity() instanceof GiantCentipede.Plate plate) return new Focus(GiantCentipede.ID,plate.getParent().getId(),world.getGameTime());
        return new Focus(key,hit==null ? -1 : hit.getEntity().getId(),world.getGameTime());
    }

    static void complete(ServerPlayer p,String key) {
        complete(p,key,null);
    }

    static void complete(ServerPlayer p,String key,Component note) {
        if (key.equals(MEMORY) && p.level().dimension()==Cocoon.KEY && !p.isSpectator() && p.isAlive()) {
            var scene=SiphonSky.current(p.serverLevel());
            if (scene!=null) {
                if (!scene.entry().isEmpty()) {
                    unlock(p,scene.entry());
                    recordScan(p,scene.entry());
                }
                Wildlife.award(p,"cocoon_first_view");
                if (SiphonSky.scannedCount(known(p))>=6) Wildlife.award(p,"cocoon_all_scenes");
            }
        }
        boolean fresh=SCANNABLE.contains(key) && !known(p).contains(key);
        // 扫描本人可以认识角色，信件署名和阅读进度仍由信箱管理
        if (fresh && (key.equals(Changming.ID) || key.equals(Xinglan.ID))) recordEntry(p,key);
        else if (fresh) unlock(p,key);
        // 拾取蓝淀草也能认识物种，种植词条只在主动扫描后开放
        if (key.equals("indigo_mat_grass") || key.equals("indigo_mat_soil")) unlock(p,INDIGO_FARMING);
        // 新解锁已由 recordEntry 记入历史；重扫已知词条与母星提示仍置顶记录
        if (!fresh && (SCANNABLE.contains(key) || key.equals("planet") || MachineGuide.machine(key))) recordScan(p,key);
        if (key.equals(LivingSpire.ID))
            p.displayClientMessage(Component.translatable(fresh?"spire.miststar.new":"spire.miststar.heat"),true);
        else showTarget(p,key,fresh,note);
        PacketDistributor.sendToPlayer(p, new Result(true));
        if (key.equals("ember_roller")) Wildlife.award(p,"watch_roller");
        if (key.equals(PinnacleBird.ID)) Wildlife.award(p,"scan_pinnacle");
        if (key.equals(SkyConeSnail.ID)) Wildlife.award(p,"scan_cone");
        if (key.equals("star_eye")) Wildlife.award(p,"stargazer");
        if (key.equals(NeuralTree.ID) || key.equals(ColdflameMistbird.ID)) StarMail.scanChangming(p,key);
        if (key.equals(PinnacleBird.ID) || key.equals(SkyConeSnail.ID) || key.equals(SkyLightFilter.ID)) StarMail.scanXiaojiRival(p,key);
    }

    static Matrix4f eye(float sun) { return new Matrix4f().rotateY(.13f*net.minecraft.util.Mth.sin(sun)).rotateX(.38f); }

    static Matrix4f orbit(Orbits.Position pos) {
        float turn=-net.minecraft.util.Mth.HALF_PI;
        return new Matrix4f().rotateY(turn).rotateX(pos.angle()).rotateZ(pos.latitude()).rotateY(turn);
    }

    // 反变换到贴图平面，用相同的方月边长和星弧曲线判定准星
    static String sky(Vec3 dir,double days,float sun,boolean stars) {
        return sky(dir,days,sun,stars,null);
    }

    static String sky(Vec3 dir,double days,float sun,boolean stars,Orbits site) {
        if (Orbits.obscured(site)) return "";
        for (var moon : Orbits.values()) {
            if (moon==site) continue;
            var p=Planets.moon(moon,site,days,sun);
            if (p.elevation()<=0 || p.hidden(sun)) continue;
            var local=orbit(p).invert().transformDirection(dir.toVector3f());
            // 擎殇连同缺口和近旁碎块都算一个目标
            float reach=local.y*p.size()*.0075f;
            if (local.y>0 && (moon==Orbits.QINGSHANG ? local.x*local.x+local.z*local.z<=3.24f*reach*reach
                    : Math.max(Math.abs(local.x),Math.abs(local.z))<=reach))
                return moon.name().toLowerCase(Locale.ROOT);
        }
        if (site!=null) {
            var parent=Planets.moon(null,site,days,sun);
            if (parent.elevation()>0 && Planets.hit(dir,parent,parent.size()*.75f)) return "planet";
        }
        // 高山上可以向下看见落日，遮挡由实际视线检测判定
        if (Planets.hit(dir,new Orbits.Position(sun,0,0,0),7.5f)) return "sun";
        if (dir.y<=0) return "";
        for (var planet:Planets.values()) {
            var p=planet.at(days,sun);
            if (p!=null && Planets.hit(dir,p,p.size()*(planet==Planets.CANG ? .5f : .75f))) return planet.key;
        }
        if (stars) {
            var v=eye(sun).invert().transformDirection(dir.toVector3f());
            double scale=112/Math.toRadians(82);
            double x=Math.atan2(v.x,v.y)*scale,y=Math.asin(Math.clamp(v.z,-1f,1f))*scale;
            if (Math.hypot(x,y)<20 || Math.abs(x)<116 && Math.abs(Math.abs(y)-41*(1-x*x/(112*112)))<7)
                return "star_eye";
        }
        return "";
    }
}
