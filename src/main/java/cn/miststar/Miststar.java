package cn.miststar;

import java.util.Optional;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.minecraft.world.food.Foods;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.component.CustomModelData;
import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.fml.ModContainer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

@Mod("miststar")
public final class Miststar {
    static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, "miststar");
    static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, "miststar");
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, "miststar");
    static final DeferredHolder<SoundEvent, SoundEvent> PINNACLE_JET=SOUNDS.register("pinnacle_jet",()->
            SoundEvent.createFixedRangeEvent(ResourceLocation.parse("miststar:pinnacle_jet"),320f));
    static final DeferredHolder<SoundEvent, SoundEvent> RUPTURE=SOUNDS.register("cocoon_rupture",()->
            SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("miststar","cocoon_rupture")));
    static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, "miststar");
    static final java.util.Map<String,DeferredHolder<SoundEvent, SoundEvent>> MUSIC = new java.util.LinkedHashMap<>();
    static final java.util.List<DeferredHolder<Item, Item>> RECORDS = new java.util.ArrayList<>();
    private static final ResourceLocation SONG = ResourceLocation.fromNamespaceAndPath("miststar", "star_eye");
    static final DeferredHolder<Block, Block> DIAL=BLOCKS.register("myriad_of_beyond",CompassDial::new);
    static final DeferredHolder<Item, Item> COMPASS = ITEMS.register("myriad_of_beyond", BiomeCompass::new);
    static final DeferredHolder<Item, Item> PDA = ITEMS.register("pda", PdaItem::new);
    static final DeferredHolder<Item, Item> DISC = disc(SONG);

    private static DeferredHolder<Item, Item> disc(ResourceLocation song) {
        var item=ITEMS.register(song.getPath()+"_disc",()->new Item(new Item.Properties().stacksTo(1)
                .jukeboxPlayable(ResourceKey.create(Registries.JUKEBOX_SONG,song))));
        RECORDS.add(item);
        return item;
    }

    static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, "miststar");
    static final DeferredHolder<Block, Block> TREE = BLOCKS.register("sea_tree", () -> new SeaLog(wood()));
    static final DeferredHolder<Block, Block> SAPLING = BLOCKS.register("sea_sapling", SeaSapling::new);
    static final DeferredHolder<Block, Block> BRANCH = BLOCKS.register("sea_branch", SeaPart.Branch::new);
    static final DeferredHolder<Block, Block> POD = BLOCKS.register("silver_sac", SeaPart.Pod::new);
    static final DeferredHolder<Item, Item> SAC = ITEMS.register("silver_sac", () -> new BlockItem(POD.get(), new Item.Properties()));
    static final DeferredHolder<Item, Item> RAW_FISH = ITEMS.register("flamefish", () -> new Item(new Item.Properties().food(Foods.COD)));
    static final DeferredHolder<Item, Item> COOKED_FISH = ITEMS.register("cooked_flamefish", () -> new Item(new Item.Properties().food(Foods.COOKED_COD)));
    static final DeferredHolder<Item, Item> FIBER = ITEMS.register("silver_fiber", () -> new Item(new Item.Properties()));
    static final DeferredHolder<Block, Block> PLANKS = BLOCKS.register("sea_planks", () -> new Block(wood()));
    static final DeferredHolder<Block, Block> SLAB = BLOCKS.register("sea_slab", () -> new SlabBlock(wood()));
    static final DeferredHolder<Block, Block> PANEL = BLOCKS.register("sea_panel", () -> new Block(wood()));
    static final DeferredHolder<Block, Block> TORCH = BLOCKS.register("glow_torch", GlowTorch::new);
    static final DeferredHolder<Block, Block> PETAL_TORCH = BLOCKS.register("petal_torch", GlowTorch::new);
    static final DeferredHolder<Block, Block> SEA_LAMP = BLOCKS.register("sea_carved_lamp", CarvedLamp::new);
    static final DeferredHolder<Block, Block> STRIPE_LAMP = BLOCKS.register("stripe_carved_lamp", CarvedLamp::new);
    static final DeferredHolder<Block, Block> PETAL_POST = BLOCKS.register("petal_post", () -> new Block(
            BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.CALCITE).lightLevel(state -> 13)));
    static final DeferredHolder<Block, Block> BEACON = BLOCKS.register("glow_post", () -> new Block(
            BlockBehaviour.Properties.of().strength(1.5F).sound(SoundType.DEEPSLATE).lightLevel(state -> 13)));

    static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, "miststar");
    static final DeferredHolder<EntityType<?>, EntityType<Flamefish>> FISH = ENTITIES.register("flamefish", () ->
            EntityType.Builder.of(Flamefish::new, MobCategory.WATER_AMBIENT).sized(0.48F, 0.28F)
                    .clientTrackingRange(5).build("miststar:flamefish"));

    static final DeferredHolder<Item, Item> FISH_BUCKET = ITEMS.register("flamefish_bucket", () ->
            new MobBucketItem(FISH.get(), Fluids.WATER, SoundEvents.BUCKET_EMPTY_FISH, new Item.Properties().stacksTo(1)));

    static final DeferredRegister<BlockEntityType<?>> ANCHORS = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, "miststar");
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FissureMoss.Memory>> MOSS_HEART = ANCHORS.register(FissureMoss.ROOT,
            () -> BlockEntityType.Builder.of(FissureMoss.Memory::new,Shore.block(FissureMoss.ROOT)).build(null));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StarLamp.Projection>> PROJECTOR = ANCHORS.register(StarLamp.ID,
            () -> BlockEntityType.Builder.of(StarLamp.Projection::new,Shore.block(StarLamp.ID)).build(null));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<VaporCloud.Flight>> VAPOR_LIFT =
            ANCHORS.register("vapor_lift",()->BlockEntityType.Builder.of(VaporCloud.Flight::new,
                    VaporCloud.all()).build(null));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DishBloom.Anchor>> DISH_ROOT = ANCHORS.register("dish_bloom_root",
            () -> BlockEntityType.Builder.of(DishBloom.Anchor::new,Shore.block(DishBloom.ID)).build(null));
    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SilkAnchor>> SILK = ANCHORS.register("silk_anchor",
            () -> BlockEntityType.Builder.of(SilkAnchor::new, POD.get()).build(null));

    static final ResourceKey<ConfiguredFeature<?, ?>> STRIPE_TREE = ResourceKey.create(
            Registries.CONFIGURED_FEATURE, ResourceLocation.fromNamespaceAndPath("miststar", "stripe_tree"));
    static final DeferredHolder<Block, Block> STRIPE_LOG = BLOCKS.register("stripe_log", () ->
            new RotatedPillarBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LOG)));
    static final DeferredHolder<Block, Block> STRIPE_LEAVES = BLOCKS.register("stripe_leaves", StripeCrown::new);
    static final DeferredHolder<Block, Block> STRIPE_PLANKS = BLOCKS.register("stripe_planks", () ->
            new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)));
    static final DeferredHolder<Block, Block> STRIPE_SAPLING = BLOCKS.register("stripe_sapling", () ->
            new SaplingBlock(new TreeGrower("miststar:stripe_tree", Optional.empty(), Optional.of(STRIPE_TREE),
                    Optional.empty()), BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_SAPLING)));
    static final DeferredHolder<EntityType<?>, EntityType<Furball>> FURBALL = ENTITIES.register("furball", () ->
            EntityType.Builder.of(Furball::new, MobCategory.CREATURE).sized(0.34F, 0.34F)
                    .clientTrackingRange(8).build("miststar:furball"));
    static final DeferredHolder<Item, Item> FUR=ITEMS.register("furball_fur",()->new Item(new Item.Properties()));
    static final DeferredHolder<Item, Item> PRISM_FUR=ITEMS.register("prismatic_furball_fur",()->new Item(new Item.Properties()));
    static final DeferredHolder<Item, Item> TOWEL=ITEMS.register("prismatic_towel",PrismaticTowel::new);
    private static final DeferredRegister<net.minecraft.world.inventory.MenuType<?>> MENUS=DeferredRegister.create(Registries.MENU,"miststar");
    static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>, net.minecraft.world.inventory.MenuType<PlayerLetterMenu>> PLAYER_LETTER_MENU=MENUS.register("player_letter",
            ()->new net.minecraft.world.inventory.MenuType<>(PlayerLetterMenu::new,net.minecraft.world.flag.FeatureFlags.VANILLA_SET));
    static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>, net.minecraft.world.inventory.MenuType<net.minecraft.world.inventory.ChestMenu>> REMEDY_MENU=MENUS.register("remedy_case",
            ()->new net.minecraft.world.inventory.MenuType<>(RemedyMenu::new,net.minecraft.world.flag.FeatureFlags.VANILLA_SET));
    static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>, net.minecraft.world.inventory.MenuType<TowelMenu>> TOWEL_MENU=MENUS.register("prismatic_towel",
            ()->new net.minecraft.world.inventory.MenuType<>(TowelMenu::new,net.minecraft.world.flag.FeatureFlags.VANILLA_SET));
    static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>, net.minecraft.world.inventory.MenuType<FigurineLightMenu>> FIGURINE_LIGHT_MENU=MENUS.register("figurine_light",
            ()->new net.minecraft.world.inventory.MenuType<>(FigurineLightMenu::new,net.minecraft.world.flag.FeatureFlags.VANILLA_SET));
    static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>, net.minecraft.world.inventory.MenuType<TankPortMenu>> TANK_PORT_MENU=MENUS.register("tank_ports",
            ()->new net.minecraft.world.inventory.MenuType<>(TankPortMenu::new,net.minecraft.world.flag.FeatureFlags.VANILLA_SET));
    static final DeferredHolder<Item, Item> PELT = ITEMS.register("furball_hide", () -> new Item(new Item.Properties()));
    static final DeferredHolder<Item, Item> MEAT = ITEMS.register("furball_meat", () -> new Item(new Item.Properties().food(Foods.RABBIT)));
    static final DeferredHolder<Item, Item> ROAST = ITEMS.register("cooked_furball", () -> new Item(new Item.Properties().food(Foods.COOKED_RABBIT)));

    static final DeferredHolder<Item, Item> WHITE_COIN = coin("white");
    static final DeferredHolder<Item, Item> BLUE_COIN = coin("blue");
    static final DeferredHolder<Item, Item> PURPLE_COIN = coin("purple");
    static final DeferredHolder<Item, Item> RED_COIN = coin("red");

    private static DeferredHolder<Item, Item> coin(String color) {
        return ITEMS.register(color+"_coin", () -> new Item(new Item.Properties()) {
            @Override
            public void appendHoverText(net.minecraft.world.item.ItemStack stack, TooltipContext context,
                    java.util.List<Component> lines, net.minecraft.world.item.TooltipFlag flag) {
                lines.add(Component.translatable("tooltip.miststar."+color+"_coin")
                        .withStyle(net.minecraft.ChatFormatting.GRAY));
            }
        });
    }

    private final DeferredHolder<Item, Item> adminFeather;

    private static BlockBehaviour.Properties wood() {
        return BlockBehaviour.Properties.of().strength(2F).sound(SoundType.WOOD);
    }

    private static final net.neoforged.neoforge.common.ModConfigSpec.Builder CLIENT_CONFIG=new net.neoforged.neoforge.common.ModConfigSpec.Builder();
    static final net.neoforged.neoforge.common.ModConfigSpec.BooleanValue BIOME_HUD=CLIENT_CONFIG.define("biomeHud",true);
    static final net.neoforged.neoforge.common.ModConfigSpec.BooleanValue DISABLE_MODEL_ANIMATIONS=CLIENT_CONFIG.define("disableModelAnimations",false);
    static final net.neoforged.neoforge.common.ModConfigSpec.BooleanValue DISABLE_TRANSPARENT_PIPES=CLIENT_CONFIG.define("disableTransparentPipes",false);
    static final net.neoforged.neoforge.common.ModConfigSpec.BooleanValue SIMPLE_MACHINES=CLIENT_CONFIG.define("simpleMachines",false);
    static final net.neoforged.neoforge.common.ModConfigSpec.BooleanValue DISABLE_ALBUM_ANIMATIONS=CLIENT_CONFIG.define("disableAlbumAnimations",false);

    public Miststar(IEventBus bus, ModContainer context) {
        context.registerConfig(net.neoforged.fml.config.ModConfig.Type.SERVER,MachineTuning.SPEC,"miststar-machines.toml");
        // 陨石沿用原生结构、选址和罗盘登记，气体设备随工业设备注册
        if (ModList.get().isLoaded("ae2")) {
            bus.addListener((AddPackFindersEvent event) -> event.addPackFinders(
                    ResourceLocation.fromNamespaceAndPath("miststar", "datapacks/ae2"), PackType.SERVER_DATA,
                    Component.translatable("pack.miststar.ae2"), PackSource.BUILT_IN, true, Pack.Position.TOP));
        }
        NeoForge.EVENT_BUS.addListener(MachineStats::tooltip);
        NpcBubble.register(CLIENT_CONFIG);
        context.registerConfig(net.neoforged.fml.config.ModConfig.Type.CLIENT,CLIENT_CONFIG.build(),"miststar-client.toml");
        FlowingCrystal.register(context);
        CrystalGear.register(bus);
        SkyReaper.register(bus);
        HookedVine.register(bus);
        LocalWeather.register(context);
        Radiation.register(bus);
        MoltenCore.register(bus);
        Conditions.register(bus);
        StarEnchanting.register(bus);
        Survey.register();
        StarMail.register();
        Transit.register();
        SkyPillar.register();
        FEATURES.register(HydrothermalVent.ID,HydrothermalVent::new);
        FEATURES.register("mineral_veins",MineralFeature::new);
        FEATURES.register("native_deposits",NativeDepositsFeature::new);
        FEATURES.register("petroleum",PetroleumFeature::new);
        FEATURES.register("lunar_surface",LunarSurface::new);
        FEATURES.register(NuclearLavaPool.ID,NuclearLavaPool::new);
        FEATURES.register(BlueHole.ID,BlueHole::new);
        FEATURES.register(IceCurtain.ID,()->new Shore(IceCurtain.ID));
        FEATURES.register(CliffSpring.ID,CliffSpring::new);
        FEATURES.register("sea_tree", SeaTree::new);
        FEATURES.register("settlement", SettlementFeature::new);
        FEATURES.register("landmark", ()->new LandmarkFeature(null));
        FEATURES.register("tide_fold", ()->new LandmarkFeature(Landmark.TIDE));
        FEATURES.register("highland_house", ()->new LandmarkFeature(Landmark.HIGHLAND));
        for (var block : java.util.List.of(TREE, SAPLING, BRANCH, PLANKS, SLAB, PANEL, BEACON, TORCH, PETAL_TORCH, PETAL_POST, SEA_LAMP, STRIPE_LAMP,
                STRIPE_LOG, STRIPE_LEAVES, STRIPE_PLANKS, STRIPE_SAPLING)) {
            ITEMS.register(block.getId().getPath(), () -> new BlockItem(block.get(), new Item.Properties()));
        }
        GeoDensity.register(bus);
        CityGrid.configure(FMLPaths.CONFIGDIR.get().resolve("miststar-cities.properties"));
        FEATURES.register("civilization",CityWorld::new);
        CityWorld.register();
        CityLoot.register(bus);
        Underdeep.register(bus);
        CityFerry.register();
        Changming.register();
        Xinglan.register();
        StasisJar.register();
        Cocoon.register(bus);
        if (StartupSettings.adminFeatherEnabled(FMLPaths.CONFIGDIR.get())) {
            adminFeather = ITEMS.register("admin_feather", AdminFeather::new);
            NeoForge.EVENT_BUS.addListener(AdminFeather::commands);
            AdminFeather.registerEvents();
            StarReset.register();
        } else {
            adminFeather = null;
        }
        PlanetLoot.register(bus);
        Wildlife.register(bus);
        CertificateWall.register();
        NativeCrops.register(bus);
        BeastMilk.register();
        LifeEmbryo.register();
        Wallet.register(bus);
        StarBook.register();
        NpcRole.register(bus);
        NpcGadget.register();
        RangedGear.register();
        FieldArchery.register();
        SlidingGlass.register();
        FlightGear.register();
        CampGear.register();
        TravelGear.register();
        SettingOut.register(bus);
        FieldSamples.register(bus);
        BeakEwer.register(bus);
        WingSpanner.register(bus);
        TritubeNozzle.register(bus);
        FieldProbe.register();
        NpcSocial.register();
        Settlement.register();
        NpcTravel.register();
        RiftRing.register(bus);
        Accessories.register(bus);
        RingAppearance.register();
        Figurines.register();
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST,FigurineDrops::death);
        NeoForge.EVENT_BUS.addListener(NaturalRecovery::tick);
        NeoForge.EVENT_BUS.addListener(CityRepopulation::tick);
        FigurineAlbumMenu.register(bus);
        Timber.register();
        bus.addListener(Timber::registerSigns);
        IronbarkFurnace.register(bus);
        Minerals.register();
        MoonRocks.register();
        LunarMaterials.register();
        LunarSurvey.register(bus);
        LunarMinerals.register();
        Alloys.register();
        Wildlife.item("metal_file", MetalFile::new);
        MineralTools.register();
        MineralFluids.register(bus);
        ReactorGases.register(bus);
        ProcessFluids.register(bus);
        Oilfield.register(bus);
        IndustryGoods.register();
        Machines.register(bus);
        MachineAssembler.register(bus);
        Conduits.register(bus);
        Factories.register(bus);
        LogisticsDriver.register(bus);
        ComputeServer.register(bus);
        PipeAssembler.register(bus);
        GridPower.register(bus);
        CreativeSources.register(bus);
        CreativeReservoir.register(bus);
        Storage.register(bus);
        Research.register(bus);
        Rocket.register(bus);
        FeastBlock.register();
        TableFood.register();
        Kitchen.register(bus);
        if (ModList.get().isLoaded("ae2")) AeGas.register(bus);
        CreativeCatalog.register();
        ENTITIES.register(bus);
        bus.addListener(Furball::placements);
        bus.addListener((EntityAttributeCreationEvent event) -> event.put(FURBALL.get(), Furball.attributes()));
        ANCHORS.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) -> event.put(FISH.get(), Flamefish.attributes()));
        bus.addListener((FMLCommonSetupEvent event) -> {
            event.enqueueWork(() -> {
                DispenserBlock.registerBehavior(FISH_BUCKET.get(),DispenserBlock.DISPENSER_REGISTRY.get(Items.COD_BUCKET));
                PlanetEcology.dispensers();
                Timber.setup();
            });
        });
        TABS.register(bus);
        SOUNDS.register("star_eye", () -> SoundEvent.createVariableRangeEvent(SONG));
        SOUNDS.register("mist_music",()->SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath("miststar","mist_music")));
        for (String name : Soundscape.TRACKS) {
            var id=ResourceLocation.fromNamespaceAndPath("miststar","music."+name);
            MUSIC.put(name,SOUNDS.register(id.getPath(),()->SoundEvent.createVariableRangeEvent(id)));
        }
        for (String name : java.util.List.of("genesis","above","memories")) {
            var id=ResourceLocation.fromNamespaceAndPath("miststar",name);
            SOUNDS.register(name,()->SoundEvent.createVariableRangeEvent(id));
            disc(id);
        }
        for (String name : Soundscape.TRACKS) disc(ResourceLocation.fromNamespaceAndPath("miststar",name));
        WildSound.register(SOUNDS);
        SOUNDS.register(bus);
        BLOCKS.register(bus);
        FEATURES.register(bus);
        ITEMS.register(bus);
        ToolHandles.COMPONENTS.register(bus);
        MENUS.register(bus);
    }
}
