package cn.miststar;

import net.minecraft.world.item.alchemy.Potions;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.Foods;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

final class Wildlife {
    // 按预期通道留一个像素，避免整数尺寸使寻路额外检查整层方块
    static final float CLEARANCE=1f/16;
    static final float SINGLE=1-CLEARANCE;

    static final net.minecraft.tags.TagKey<Item> FORAGE=net.minecraft.tags.TagKey.create(
            net.minecraft.core.registries.Registries.ITEM,ResourceLocation.fromNamespaceAndPath("miststar","forage"));
    static final net.minecraft.tags.TagKey<Item> AUK_FOOD=net.minecraft.tags.TagKey.create(
            net.minecraft.core.registries.Registries.ITEM,ResourceLocation.fromNamespaceAndPath("miststar","auk_food"));
    static final Map<String, DeferredHolder<Item, Item>> GOODS = new LinkedHashMap<>();
    static final Map<String, Supplier<? extends EntityType<? extends Mob>>> SPECIES = new LinkedHashMap<>();
    private static final Map<Supplier<? extends EntityType<? extends Mob>>, Supplier<AttributeSupplier.Builder>> STATS = new LinkedHashMap<>();

    static final DeferredHolder<EntityType<?>, EntityType<Sunback>> SUN = animal("sunback", Sunback::new, 1.3F, .65F, Cow::createAttributes);
    static final DeferredHolder<EntityType<?>, EntityType<Leafback>> LEAF = animal("leafback", Leafback::new, 2.7F, 3.1F, Cow::createAttributes);
    static final DeferredHolder<EntityType<?>, EntityType<Stonehide>> BOAR = animal("stonehide", Stonehide::new, 1.18F, 1.1F, () -> Pig.createAttributes().add(Attributes.ARMOR,6).add(Attributes.ATTACK_DAMAGE,4));
    static final DeferredHolder<EntityType<?>, EntityType<Bellhart>> DEER = animal("bellhart", Bellhart::new, SINGLE, 1.7F, Sheep::createAttributes);
    static final DeferredHolder<EntityType<?>, EntityType<Auk>> AUK = animal("white_auk", Auk::new, .45F, .56F, Chicken::createAttributes);
    static final DeferredHolder<EntityType<?>, EntityType<Volt>> VOLT = animal("volt_runner", Volt::new, 1.4F, 1.6F, AbstractHorse::createBaseHorseAttributes);
    static final DeferredHolder<EntityType<?>, EntityType<Ridge>> RIDGE = animal("white_ridge", Ridge::new, .75F, .78F, Wolf::createAttributes);
    static final DeferredHolder<EntityType<?>, EntityType<Night>> NIGHT = animal("night_cat", Night::new, .6F, .7F, Cat::createAttributes);
    static final DeferredHolder<EntityType<?>, EntityType<Roost>> ROOST = animal("roost",Roost::new,Roost.WIDTH-CLEARANCE,Roost.HEIGHT-CLEARANCE,Roost::attributes);
    static final DeferredHolder<EntityType<?>, EntityType<Leaper>> FISH = animal("leaper", Leaper::new, .7F, .4F, AbstractFish::createAttributes);

    static final DeferredHolder<EntityType<?>, EntityType<Drifter>> BUTTERFLY=animal("nightglow_butterfly",Drifter::new,.29f,.18f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,2));
    static final DeferredHolder<EntityType<?>, EntityType<Drifter>> SONGBIRD=animal("celestial_songbird",Drifter::new,.26f,.24f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,3));
    static final DeferredHolder<EntityType<?>, EntityType<Drifter>> JELLY=animal("air_sac_jellyfish",Drifter::new,.42f,.58f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,4));
    static final java.util.List<DeferredHolder<EntityType<?>, EntityType<Drifter>>> DRIFTERS=java.util.List.of(SONGBIRD,JELLY,BUTTERFLY);
    static final DeferredHolder<EntityType<?>, EntityType<Understory>> GOURD=under("hollow_gourd",3.2f,4.46f,14,0);
    static final DeferredHolder<EntityType<?>, EntityType<Understory>> SPIDER=under("silkbind_spider",.44f,.21f,6,.23);
    static final DeferredHolder<EntityType<?>, EntityType<Understory>> MOUSE=under("forest_mouse",.36f,.26f,4,.29);
    static final DeferredHolder<EntityType<?>, EntityType<Understory>> CLAM=under("whitestone_clam",.48f,.24f,3,0);
    static final DeferredHolder<EntityType<?>, EntityType<Understory>> CRAWLER=under("moss_crawler",2.55f,.68f,10,.07);
    static final java.util.List<DeferredHolder<EntityType<?>, EntityType<Understory>>> UNDERSTORY=java.util.List.of(GOURD,SPIDER,MOUSE,CLAM,CRAWLER);

    private static DeferredHolder<EntityType<?>, EntityType<Understory>> under(String id,float width,float height,int health,double speed) {
        return animal(id,Understory::new,width,height,()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,health)
                .add(Attributes.MOVEMENT_SPEED,speed).add(Attributes.ATTACK_DAMAGE,id.equals("silkbind_spider")?2:0));
    }

    static final DeferredHolder<EntityType<?>, EntityType<CaveBeetle>> BEETLE=animal("cave_scavenger_beetle",CaveBeetle::new,.28f,.15f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,3));
    static final DeferredHolder<EntityType<?>, EntityType<CrownTurtle>> CROWN=animal("gilded_crown_turtle",CrownTurtle::new,1.08f,.56f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,24));
    static final DeferredHolder<EntityType<?>, EntityType<SpearBeast>> SPEAR_BEAST=animal(SpearBeast.ID,SpearBeast::new,SpearBeast.WIDTH,SpearBeast.HEIGHT,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,18).add(Attributes.ARMOR,3)
                    .add(Attributes.STEP_HEIGHT,.9).add(Attributes.MOVEMENT_SPEED,.29));
    static final DeferredHolder<EntityType<?>, EntityType<GiantCentipede>> CENTIPEDE=animal(GiantCentipede.ID,GiantCentipede::new,GiantCentipede.WIDTH,GiantCentipede.LOW,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,31).add(Attributes.ARMOR,2)
                    .add(Attributes.STEP_HEIGHT,1.05).add(Attributes.MOVEMENT_SPEED,.29));
    static final DeferredHolder<EntityType<?>, EntityType<AzureRunner>> AZURE_RUNNER=animal(AzureRunner.ID,AzureRunner::new,AzureRunner.WIDTH,AzureRunner.HEIGHT,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,14).add(Attributes.ARMOR,2)
                    .add(Attributes.STEP_HEIGHT,1.05).add(Attributes.MOVEMENT_SPEED,.36));
    static final DeferredHolder<EntityType<?>, EntityType<BurrowTrap>> BURROW_TRAP=animal(BurrowTrap.ID,BurrowTrap::new,BurrowTrap.WIDTH,BurrowTrap.HEIGHT,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,12).add(Attributes.KNOCKBACK_RESISTANCE,1)
                    .add(Attributes.MOVEMENT_SPEED,0));
    static final DeferredHolder<EntityType<?>, EntityType<Ironwing>> IRONWING=animal(Ironwing.ID,Ironwing::new,Ironwing.WIDTH,Ironwing.HEIGHT,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,54).add(Attributes.ARMOR,3).add(Attributes.KNOCKBACK_RESISTANCE,.65)
                    .add(Attributes.STEP_HEIGHT,1.05).add(Attributes.MOVEMENT_SPEED,.285));
    static final DeferredHolder<EntityType<?>, EntityType<PairedArm>> PAIRED_ARM=animal(PairedArm.ID,PairedArm::new,PairedArm.WIDTH,PairedArm.HEIGHT,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,9)
                    .add(Attributes.STEP_HEIGHT,1.05).add(Attributes.MOVEMENT_SPEED,.26));
    static final DeferredHolder<EntityType<?>, EntityType<LivingVine>> LIVING_VINE=animal(LivingVine.ID,LivingVine::new,LivingVine.WIDTH,LivingVine.HEIGHT,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,7)
                    .add(Attributes.STEP_HEIGHT,.6).add(Attributes.MOVEMENT_SPEED,.22));
    static final DeferredHolder<EntityType<?>, EntityType<LureInsect>> LURE_INSECT=animal(LureInsect.ID,LureInsect::new,LureInsect.WIDTH,LureInsect.HEIGHT,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,24)
                    .add(Attributes.ARMOR,5).add(Attributes.STEP_HEIGHT,1.05).add(Attributes.MOVEMENT_SPEED,.185));
    static final DeferredHolder<EntityType<?>, EntityType<HandInsect>> HAND_INSECT=animal(HandInsect.ID,HandInsect::new,HandInsect.WIDTH,HandInsect.HEIGHT,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,5)
                    .add(Attributes.STEP_HEIGHT,.58).add(Attributes.MOVEMENT_SPEED,.24));
    static final DeferredHolder<EntityType<?>, EntityType<TripodMantid>> TRIPOD=animal(TripodMantid.ID,TripodMantid::new,1.15f,2-CLEARANCE,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,14).add(Attributes.MOVEMENT_SPEED,.36));
    static final DeferredHolder<EntityType<?>, EntityType<StormBell>> STORM_BELL=animal(StormBell.ID,StormBell::new,8.8f,11.4f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,118).add(Attributes.KNOCKBACK_RESISTANCE,1));
    static final DeferredHolder<EntityType<?>, EntityType<Bladefin>> BLADEFIN=animal(Bladefin.ID,Bladefin::new,4.2f,2.4f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,72).add(Attributes.KNOCKBACK_RESISTANCE,.85));
    static final DeferredHolder<EntityType<?>, EntityType<SeaDisc>> SEA_DISC=animal(SeaDisc.ID,SeaDisc::new,SeaDisc.WIDTH,.48f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,88).add(Attributes.KNOCKBACK_RESISTANCE,1));
    static final DeferredHolder<EntityType<?>, EntityType<SandFilter>> FILTER=animal(SandFilter.ID,SandFilter::new,1.8f,.58f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,16).add(Attributes.KNOCKBACK_RESISTANCE,.65));
    static final DeferredHolder<EntityType<?>, EntityType<DrapeWorm>> DRAPE=animal(DrapeWorm.ID,DrapeWorm::new,.4f,.9f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,4).add(Attributes.KNOCKBACK_RESISTANCE,1));
    static final DeferredHolder<EntityType<?>, EntityType<MirageBeast>> MIRAGE=animal(MirageBeast.ID,MirageBeast::new,.18f,.13f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,3));
    static final DeferredHolder<EntityType<?>, EntityType<LivingSpire>> SPIRE=animal(LivingSpire.ID,LivingSpire::new,.8f,1,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,10).add(Attributes.KNOCKBACK_RESISTANCE,1));
    static final DeferredHolder<EntityType<?>, EntityType<HookedVine>> VINE=animal(HookedVine.ID,HookedVine::new,.54f,.54f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,5));
    static final DeferredHolder<EntityType<?>, EntityType<MirrorSnake>> MIRROR=animal(MirrorSnake.ID,MirrorSnake::new,.76f,.26f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,12));
    static final DeferredHolder<EntityType<?>, EntityType<SaltGrinder>> GRINDER=animal(SaltGrinder.ID,SaltGrinder::new,.25f,.14f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,4));
    static final DeferredHolder<EntityType<?>, EntityType<GlowEyeVulture>> VULTURE=animal(GlowEyeVulture.ID,GlowEyeVulture::new,.32f,.24f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,6));
    static final DeferredHolder<EntityType<?>, EntityType<SkyReaper>> REAPER=animal(SkyReaper.ID,SkyReaper::new,.18f,.19f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,5).add(Attributes.MOVEMENT_SPEED,.35));
    static final DeferredHolder<EntityType<?>, EntityType<EclipseBee>> ECLIPSE=animal(EclipseBee.ID,EclipseBee::new,.72f,.60f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,12));
    static final DeferredHolder<EntityType<?>, EntityType<EclipseColony>> HIVE=animal(EclipseColony.ID,EclipseColony::new,EclipseColony.WIDTH-CLEARANCE,EclipseColony.HEIGHT-CLEARANCE,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,96).add(Attributes.KNOCKBACK_RESISTANCE,1));
    static final DeferredHolder<EntityType<?>, EntityType<TendrilButterfly>> TENDRIL=animal(TendrilButterfly.ID,TendrilButterfly::new,.68f,.43f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,16));
    static final DeferredHolder<EntityType<?>, EntityType<BounceMimic>> BOUNCE=animal(BounceMimic.ID,BounceMimic::new,.70f,.70f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,8));
    static final DeferredHolder<EntityType<?>, EntityType<EmberMouse>> EMBER_MOUSE=animal(EmberMouse.ID,EmberMouse::new,.28f,.24f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,6).add(Attributes.MOVEMENT_SPEED,.31));
    static final DeferredHolder<EntityType<?>, EntityType<Silkfoot>> SILKFOOT=animal(Silkfoot.ID,Silkfoot::new,.175f,.17f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,2));
    static final DeferredHolder<EntityType<?>, EntityType<AmbushAnimal>> GEL=animal(AmbushAnimal.GEL,AmbushAnimal::new,2.9f,2.65f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,22));
    static final DeferredHolder<EntityType<?>, EntityType<AmbushAnimal>> NEEDLE=animal(AmbushAnimal.NEEDLE,AmbushAnimal::new,.16f,.10f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,3));
    static final DeferredHolder<EntityType<?>, EntityType<CurrentAnimal>> POROUS=animal(CurrentAnimal.TUBE,CurrentAnimal::new,2.4f,1.8f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,30));
    static final DeferredHolder<EntityType<?>, EntityType<CurrentAnimal>> SPINNER=animal(CurrentAnimal.SPIN,CurrentAnimal::new,SINGLE,.28f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,10));
    static final DeferredHolder<EntityType<?>, EntityType<RadiantScorpion>> SCORPION=animal(RadiantScorpion.ID,RadiantScorpion::new,.55f,.26f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,8));
    static final DeferredHolder<EntityType<?>, EntityType<Timewheel>> WHEEL=animal(Timewheel.ID,Timewheel::new,.55f,.12f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,3));
    static final DeferredHolder<EntityType<?>, EntityType<AbyssFish>> TUBE=animal(AbyssFish.TUBE,AbyssFish::new,.68f,.36f,AbstractFish::createAttributes);
    static final DeferredHolder<EntityType<?>, EntityType<AbyssFish>> EEL=animal(AbyssFish.EEL,AbyssFish::new,1.4f,.39f,AbstractFish::createAttributes);
    static final DeferredHolder<EntityType<?>, EntityType<RockbedAnimal>> WORM=animal(RockbedAnimal.WORM,RockbedAnimal::new,.2f,.09f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,4));
    static final DeferredHolder<EntityType<?>, EntityType<RockbedAnimal>> DISC=animal(RockbedAnimal.DISC,RockbedAnimal::new,.2f,.078125f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,6));
    static final DeferredHolder<EntityType<?>, EntityType<Ridgeback>> RIDGEBACK=animal(Ridgeback.ID,Ridgeback::new,.86f,.55f,AbstractFish::createAttributes);
    static final DeferredHolder<EntityType<?>, EntityType<CoastFish>> STRIPE_FISH=animal("sevenstripe_fish",CoastFish::new,.7f,.33f,AbstractFish::createAttributes);
    static final DeferredHolder<EntityType<?>, EntityType<CoastFish>> CLEANER=animal("cleaner_suckerfish",CoastFish::new,.3f,.16f,AbstractFish::createAttributes);
    static final DeferredHolder<EntityType<?>, EntityType<RoamingReef>> REEF=animal("roaming_reef",RoamingReef::new,SINGLE,.85f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,18));
    static final DeferredHolder<EntityType<?>, EntityType<AuroraFish>> AURORA=animal("aurora_fish",AuroraFish::new,.64f,.28f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,8));
    static final DeferredHolder<EntityType<?>, EntityType<AggregateJelly>> COLONY=animal("aggregate_jellyfish",AggregateJelly::new,3.2f,1.75f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,26));
    static final DeferredHolder<EntityType<?>, EntityType<SighWhale>> WHALE=animal("sigh_whale",SighWhale::new,3.7f,2.75f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,96).add(Attributes.KNOCKBACK_RESISTANCE,.85));
    static final DeferredHolder<EntityType<?>, EntityType<OceanSquid>> LANTERN=animal("abyssal_lantern_squid",OceanSquid::new,.48f,.36f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,10));
    static final DeferredHolder<EntityType<?>, EntityType<OceanSquid>> SHATTER=animal("shatterbone_squid",OceanSquid::new,2.25f,1.45f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,60));
    static final DeferredHolder<EntityType<?>, EntityType<GeothermalDrake>> DRAKE=animal("geothermal_drake",GeothermalDrake::new,2.8f,1.85f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,72).add(Attributes.MOVEMENT_SPEED,.23).add(Attributes.ATTACK_DAMAGE,6));
    static final DeferredHolder<EntityType<?>, EntityType<PolarGull>> GULL=animal("polar_gull",PolarGull::new,.38f,.43f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,6).add(Attributes.MOVEMENT_SPEED,.26));
    static final DeferredHolder<EntityType<?>, EntityType<TaijiBird>> TAIJI=animal("taiji_bird",TaijiBird::new,.58f,.76f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,12).add(Attributes.ATTACK_DAMAGE,7));
    static final DeferredHolder<EntityType<?>, EntityType<TridentCrab>> TRIDENT_CRAB=animal(TridentCrab.ID,TridentCrab::new,.26f,.12f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,4).add(Attributes.MOVEMENT_SPEED,.16).add(Attributes.STEP_HEIGHT,1));
    static final DeferredHolder<EntityType<?>, EntityType<TidalHorseshoe>> TIDAL=animal(TidalHorseshoe.ID,TidalHorseshoe::new,.33f,.15f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,6).add(Attributes.MOVEMENT_SPEED,.16));
    static final DeferredHolder<EntityType<?>, EntityType<SandSponge>> SAND_SPONGE=animal(SandSponge.ID,SandSponge::new,.55f,.16f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,8).add(Attributes.MOVEMENT_SPEED,.042));
    static final DeferredHolder<EntityType<?>, EntityType<Thornfruit>> THORNFRUIT=animal(Thornfruit.ID,Thornfruit::new,.72f,.72f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,3));
    static final DeferredHolder<EntityType<?>, EntityType<Ruststone>> RUST=animal(Ruststone.ID,Ruststone::new,1.2f,.9f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,26).add(Attributes.ARMOR,16)
                    .add(Attributes.KNOCKBACK_RESISTANCE,.85).add(Attributes.MOVEMENT_SPEED,.075));
    static final DeferredHolder<EntityType<?>, EntityType<FruitMimicBug>> FRUIT_BUG=animal("fruit_mimic_bug",FruitMimicBug::new,.52f,.65f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,5).add(Attributes.ATTACK_DAMAGE,3).add(Attributes.MOVEMENT_SPEED,.2));
    static final DeferredHolder<EntityType<?>, EntityType<DuskFirefly>> DUSK=animal(DuskFirefly.ID,DuskFirefly::new,.66f,.38f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,4).add(Attributes.MOVEMENT_SPEED,0));
    static final DeferredHolder<EntityType<?>, EntityType<NeedleParasite>> PARASITE=animal(NeedleParasite.ID,NeedleParasite::new,.42f,.52f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,8).add(Attributes.MOVEMENT_SPEED,0));
    static final DeferredHolder<EntityType<?>, EntityType<ParachuteAnt>> PARACHUTE=animal(ParachuteAnt.ID,ParachuteAnt::new,.26f,.115f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,3).add(Attributes.MOVEMENT_SPEED,.2));
    static final DeferredHolder<EntityType<?>, EntityType<GhostfireAnt>> GHOSTFIRE=animal(GhostfireAnt.ID,GhostfireAnt::new,.17f,.08f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,3).add(Attributes.MOVEMENT_SPEED,.21));
    static final DeferredHolder<EntityType<?>, EntityType<RainbowDrake>> RAINBOW_DRAKE=animal(RainbowDrake.ID,RainbowDrake::new,RainbowDrake.WIDTH,RainbowDrake.HEIGHT,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,70).add(Attributes.ARMOR,15).add(Attributes.KNOCKBACK_RESISTANCE,.8)
                    .add(Attributes.STEP_HEIGHT,1.05).add(Attributes.MOVEMENT_SPEED,.185));
    static final DeferredHolder<EntityType<?>, EntityType<BoneAnt>> ANT=animal("bone_ant",BoneAnt::new,.25f,.13f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,3).add(Attributes.MOVEMENT_SPEED,.18));
    static final DeferredHolder<EntityType<?>, EntityType<GhostMouse>> GHOST=animal("glide_ghost_mouse",GhostMouse::new,.36f,.29f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,6).add(Attributes.MOVEMENT_SPEED,.19));
    static final DeferredHolder<EntityType<?>, EntityType<WindKnot>> KNOT=animal("wind_tube_knot",WindKnot::new,1.18f,1.1f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,8).add(Attributes.MOVEMENT_SPEED,.19));
    static final DeferredHolder<EntityType<?>, EntityType<MistjawDrake>> MISTJAW=animal(MistjawDrake.ID,MistjawDrake::new,MistjawDrake.WIDTH,MistjawDrake.HEIGHT,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,28).add(Attributes.ARMOR,3)
                    .add(Attributes.STEP_HEIGHT,1.05).add(Attributes.MOVEMENT_SPEED,.29));
    static final DeferredHolder<EntityType<?>, EntityType<PlainsHunter>> HUNTER=animal(PlainsHunter.ID,PlainsHunter::new,2.45f,2.42f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,60).add(Attributes.ARMOR,9)
                    .add(Attributes.MOVEMENT_SPEED,.27).add(Attributes.FOLLOW_RANGE,30)
                    .add(Attributes.STEP_HEIGHT,1.1).add(Attributes.KNOCKBACK_RESISTANCE,.8));
    static final DeferredHolder<EntityType<?>, EntityType<IceBurrower>> BURROWER=animal(IceBurrower.ID,IceBurrower::new,.42f,.24f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,9).add(Attributes.ATTACK_DAMAGE,5)
                    .add(Attributes.MOVEMENT_SPEED,.22).add(Attributes.FOLLOW_RANGE,7));
    static final DeferredHolder<EntityType<?>, EntityType<Frostblood>> FROSTBLOOD=animal(Frostblood.ID,Frostblood::new,.57f,.18f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,5)
                    .add(Attributes.MOVEMENT_SPEED,.17).add(Attributes.FOLLOW_RANGE,9));
    static final DeferredHolder<EntityType<?>, EntityType<SnowPuff>> PUFF=animal(SnowPuff.ID,SnowPuff::new,.54f,.5f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,6)
                    .add(Attributes.MOVEMENT_SPEED,.205).add(Attributes.FOLLOW_RANGE,18));
    static final DeferredHolder<EntityType<?>, EntityType<FrostShade>> SHADE=animal(FrostShade.ID,FrostShade::new,SINGLE,1.36f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,18).add(Attributes.MOVEMENT_SPEED,.27)
                    .add(Attributes.FOLLOW_RANGE,20));
    static final DeferredHolder<EntityType<?>, EntityType<Whiplash>> WHIPLASH=animal(Whiplash.ID,Whiplash::new,SINGLE,1.1f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,22).add(Attributes.MOVEMENT_SPEED,.295)
                    .add(Attributes.FOLLOW_RANGE,28).add(Attributes.ATTACK_DAMAGE,6));
    static final DeferredHolder<EntityType<?>, EntityType<SnowRabbit>> SNOW_RABBIT=animal("snow_crystal_rabbit",SnowRabbit::new,.34f,.38f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,6).add(Attributes.MOVEMENT_SPEED,.23));
    static final DeferredHolder<EntityType<?>, EntityType<EmberRoller>> ROLLER=animal("ember_roller",EmberRoller::new,.72f,.51f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,12).add(Attributes.MOVEMENT_SPEED,.28).add(Attributes.ATTACK_DAMAGE,2));
    static final DeferredHolder<EntityType<?>, EntityType<SphereAlga>> SPHERE=animal("giant_sphere_alga",SphereAlga::new,SINGLE,.9f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,5));
    static final DeferredHolder<EntityType<?>, EntityType<Trileaf>> TRILEAF=animal("floating_trileaf",Trileaf::new,SINGLE,SINGLE,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,4));
    static final DeferredHolder<EntityType<?>, EntityType<RiverFish>> GOLD=animal("canopy_fish",RiverFish::new,.34f,.17f,AbstractFish::createAttributes);
    static final DeferredHolder<EntityType<?>, EntityType<RiverFish>> SILVER=animal("silver_bream",RiverFish::new,.65f,.34f,AbstractFish::createAttributes);
    static final DeferredHolder<EntityType<?>, EntityType<RiverFish>> MUD=animal("mudstripe_fish",RiverFish::new,.62f,.3f,AbstractFish::createAttributes);
    static final DeferredHolder<EntityType<?>, EntityType<FlowingCrystal>> CRYSTAL=animal("flowing_crystal",FlowingCrystal::new,SINGLE,1.04f,FlowingCrystal::attributes);
    static final DeferredHolder<EntityType<?>, EntityType<SkyLife>> CLOUD = sky("cloud_swallow", 14*SkyLife.CLOUD_SCALE-CLEARANCE, 8*SkyLife.CLOUD_SCALE-CLEARANCE, 100);
    static final DeferredHolder<EntityType<?>, EntityType<SkyLife>> STORM = sky("thunder_shock", 12*SkyLife.STORM_SCALE-CLEARANCE, 16*SkyLife.STORM_SCALE-CLEARANCE, 80);
    static final DeferredHolder<EntityType<?>, EntityType<SkyLife>> MIST = sky("flicker_mist", .86F, .72F, 8);

    private static DeferredHolder<EntityType<?>, EntityType<SkyLife>> sky(String name, float width, float height, int health) {
        var entry = Miststar.ENTITIES.register(name, () -> EntityType.Builder.of(SkyLife::new, MobCategory.AMBIENT)
                .sized(width,height).clientTrackingRange(10).updateInterval(1).build("miststar:"+name));
        SPECIES.put(name,entry);
        STATS.put(entry,() -> Mob.createMobAttributes().add(Attributes.MAX_HEALTH,health));
        return entry;
    }

    static <T extends Mob> DeferredHolder<EntityType<?>, EntityType<T>> animal(String name, EntityType.EntityFactory<T> factory,
            float width, float height, Supplier<AttributeSupplier.Builder> stats) {
        var category = name.equals(ColdflameMistbird.ID) || name.equals(SkyLightFilter.ID) || name.equals(LivingFlyingDisc.ID) || name.equals(GhostfireAnt.ID) || name.equals(BorderlandWisp.ID) || name.equals(PrismWisp.ID) || name.equals(PinnacleBird.ID) || name.equals(SkyConeSnail.ID) || name.equals(Thornfruit.ID) || name.equals(IceBurrower.ID) || name.equals(Frostblood.ID) || name.equals(FrostShade.ID) || name.equals(SkyReaper.ID) || name.equals(LivingSpire.ID) || name.equals(HookedVine.ID) || name.equals(MirrorSnake.ID) || name.equals(SaltGrinder.ID) || name.equals(Darkeye.ID) || name.equals(GlowEyeVulture.ID) || name.equals(Silkfoot.ID) || name.equals(TendrilButterfly.ID) || name.equals(EclipseBee.ID) || name.equals(HaloDrift.ID) || name.equals(MercuryWing.ID) || name.equals(OriginSpore.ID) || name.equals(Lingting.ID) || name.equals(DriftLens.ID) || name.equals(TianyuanRecord.ID) || name.equals(WakeRecord.ID) || name.equals(IrisRecord.ID) || name.equals(ShimmerMoteColony.ID) || name.equals(EclipseColony.ID) ? MobCategory.AMBIENT
                : name.equals(SpringDrake.ID) || name.equals(SiltMimic.ID) || name.equals(DrapeWorm.ID) || name.equals("cave_scavenger_beetle") ? MobCategory.UNDERGROUND_WATER_CREATURE
                : name.equals(CliffBubble.ID) || name.equals(RiffleGrappler.ID) || name.equals(BoatLotus.ID) || name.equals(IcebergTurtle.ID) || name.equals(StormBell.ID) || name.equals(Bladefin.ID) || name.equals(SeaDisc.ID) || name.equals(SandFilter.ID) || name.equals(IceLittoralGel.ID) || name.equals(AmbushAnimal.GEL) || name.equals(CurrentAnimal.TUBE) || name.equals("roost") || name.endsWith("_squid") || name.equals("roaming_reef") || name.equals(Conetooth.ID) || name.equals(CavernMantisCrab.ID) || name.equals(CannonLobeFish.ID) || name.equals(CascadeBarMouth.ID) || name.equals(PrismaticReefShark.ID) || name.equals(VineAnemone.ID) || name.equals(SeaWhorlSwarm.ID) || name.equals(CavitationEel.ID) || name.equals(Ringfish.ID) || name.equals(SwellbackWhale.ID) || name.equals(EchoBasinWhale.ID) || name.equals(AncientDrillCrab.ID) || name.equals("sigh_whale") || name.equals("aggregate_jellyfish") || name.equals("gilded_crown_turtle") ? MobCategory.WATER_CREATURE : name.equals(MarineFurball.ID) || name.equals(GreenBeacon.ID) || name.equals(Noctiluca.ID) || name.equals(Baitfish.ID) || name.equals(AlgaRaft.ID) || name.equals(Sluicefish.ID) || name.equals(LibrarySpirit.ID) || name.equals(Knotfish.ID) || name.equals(MirageBeast.ID) || isFish(name) || name.equals(ShoalSandfish.ID) || name.equals(ThermocolorFish.ID) || name.equals(Ridgeback.ID) || name.equals("sevenstripe_fish") || name.equals("cleaner_suckerfish") || name.equals(AmbushAnimal.NEEDLE) || name.equals(CurrentAnimal.SPIN) || name.equals(RadiantScorpion.ID) || name.equals(AbyssFish.TUBE) || name.equals(AbyssFish.EEL) || name.equals(RockbedAnimal.WORM) || name.equals(RockbedAnimal.DISC) || name.equals("aurora_fish") || name.equals("leaper") ? MobCategory.WATER_AMBIENT : MobCategory.CREATURE;
        var entry = Miststar.ENTITIES.register(name, () -> {
            var builder=EntityType.Builder.of(factory,category).sized(width,height).clientTrackingRange(8);
            if (name.equals(CavernMantisCrab.ID)) builder.spawnDimensionsScale(.1875f);
            if (name.equals(LivingFlyingDisc.ID)) builder.eyeHeight(LivingFlyingDisc.LIFT).updateInterval(1);
            if (name.equals(PrismDancer.ID)) builder.eyeHeight(.17f).updateInterval(1);
            if (name.equals(WheelfaceBeast.ID)) builder.eyeHeight(1.06f).updateInterval(2);
            if (name.equals(WhiskerDrake.ID)) builder.eyeHeight(1.84f).updateInterval(2);
            if (name.equals(SwellbackWhale.ID)) builder.eyeHeight(1.99f).updateInterval(2);
            if (name.equals(RosebandKit.ID)) builder.eyeHeight(.23f).updateInterval(1);
            if (name.equals(Sluicefish.ID)) builder.eyeHeight(.254f).updateInterval(1);
            if (name.equals(LibrarySpirit.ID)) builder.eyeHeight(LibrarySpirit.LIFT).updateInterval(2);
            if (name.equals(IceLittoralGel.ID)) builder.eyeHeight(.75f).updateInterval(3);
            if (name.equals(HoverSeed.ID)) builder.eyeHeight(.66f).updateInterval(3);
            if (name.equals(StasisDecomposer.ID)) builder.eyeHeight(.824f).updateInterval(2);
            if (name.equals(QuasarGel.ID)) builder.eyeHeight(QuasarGel.CENTER).updateInterval(2);
            if (name.equals(Vinefolk.ID)) builder.eyeHeight(1.31f).updateInterval(2);
            if (name.equals(Yixing.ID)) builder.eyeHeight(1.53f).updateInterval(2);
            if (name.equals(RefugeLink.ID)) builder.eyeHeight(1.05f).updateInterval(2);
            if (name.equals(CloudFolk.ID)) builder.eyeHeight(.49f).updateInterval(2);
            if (name.equals(HorizonFolk.ID)) builder.eyeHeight(.28f).updateInterval(2);
            if (name.equals(Endseer.ID)) builder.eyeHeight(.55f).updateInterval(2);
            if (name.equals(OceanStarFolk.ID)) builder.eyeHeight(1.31f).updateInterval(2);
            if (name.equals(StarEnvoy.ID)) builder.eyeHeight(.80f).updateInterval(2);
            if (name.equals(StarElf.ID)) builder.eyeHeight(1.60f).updateInterval(2);
            if (name.equals(QuartzEdgeButterfly.ID)) builder.eyeHeight(QuartzEdgeButterfly.LIFT).updateInterval(1);
            if (name.equals(StarGatherer.ID)) builder.eyeHeight(.4375f).clientTrackingRange(6).updateInterval(2);
            if (name.equals(Inkshade.ID)) builder.eyeHeight(Inkshade.EYE).clientTrackingRange(6).updateInterval(2);
            if (name.equals(OrondeVillager.ID)) builder.eyeHeight(OrondeVillager.EYE).clientTrackingRange(6).updateInterval(2);
            if (name.equals(CranialDome.ID)) builder.eyeHeight(CranialDome.EYE).clientTrackingRange(6).updateInterval(2);
            if (name.equals(Lingting.ID)) builder.eyeHeight(Lingting.EYE).clientTrackingRange(6).updateInterval(2);
            if (name.equals(TianyuanRecord.ID)) builder.eyeHeight(TianyuanRecord.EYE).clientTrackingRange(6).updateInterval(2);
            if (name.equals(SeaChaffBug.ID)) builder.eyeHeight(SeaChaffBug.EYE).updateInterval(2);
            if (name.equals(CurrentAnimal.TUBE)) builder.clientTrackingRange(12);
            if (name.equals(StrataWingDrake.ID)) builder.eyeHeight(.275f).updateInterval(1);
            if (name.equals(PulseBeast.ID)) builder.eyeHeight(.46f).updateInterval(1);
            if (name.equals(MistwingLuan.ID)) builder.eyeHeight(.37f).updateInterval(1);
            if (name.equals(FlutebeakCrane.ID)) builder.eyeHeight(1.01f).updateInterval(1);
            if (name.equals(CanopyFanbackGiant.ID)) builder.eyeHeight(2.96f).clientTrackingRange(14).updateInterval(2);
            if (name.equals(PorcelainFurBeast.ID)) builder.eyeHeight(2.665f).updateInterval(1);
            if (name.equals(SilkSpider.ID)) builder.eyeHeight(.074f).updateInterval(1);
            if (name.equals(HaloDrift.ID)) builder.eyeHeight(.388f).updateInterval(1);
            if (name.equals(MercuryWing.ID)) builder.eyeHeight(.035f).updateInterval(1);
            if (name.equals(OriginSpore.ID)) builder.eyeHeight(.32f).updateInterval(1);
            if (name.equals(Whisperer.ID)) builder.eyeHeight(Whisperer.EYE).updateInterval(2);
            if (name.equals(ShimmerMoteColony.ID)) builder.eyeHeight(.34375f).updateInterval(2);
            if (name.equals(SkyLightFilter.ID)) builder.eyeHeight(.93f).clientTrackingRange(16).updateInterval(3);
            if (name.equals(WoodlandPlatedBeast.ID)) builder.eyeHeight(2.8f).updateInterval(2);
            if (name.equals(AstralEyestalk.ID)) builder.eyeHeight(.19f).updateInterval(1);
            if (name.equals(Darkeye.ID)) builder.eyeHeight(.211f).updateInterval(1);
            if (name.equals(PhantomPlumeQiyi.ID)) builder.eyeHeight(1f).clientTrackingRange(10).updateInterval(2);
            if (name.equals(FootmawDrake.ID)) builder.eyeHeight(2.56f).updateInterval(1);
            if (name.equals(AscendingCloud.ID)) builder.eyeHeight(2.12f).clientTrackingRange(12).updateInterval(2);
            if (name.equals(SilverCrystalVortex.ID)) builder.eyeHeight(.17f).updateInterval(1);
            if (name.equals(SkybridgeFlyer.WEAVER)) builder.eyeHeight(.36f).clientTrackingRange(10).updateInterval(1);
            if (name.equals(SkybridgeFlyer.GLIDER)) builder.eyeHeight(.28f).clientTrackingRange(10).updateInterval(1);
            if (name.equals(CryogenicBeast.ID)) builder.eyeHeight(2.97f).clientTrackingRange(10).updateInterval(1);
            if (name.equals(FlagSymbiont.ID)) builder.eyeHeight(.24f).clientTrackingRange(10).updateInterval(1);
            if (name.equals(NightmareDrake.ID)) builder.eyeHeight(1.25f).clientTrackingRange(16).updateInterval(1);
            if (name.equals(EchoMote.ID)) builder.eyeHeight(.16f).clientTrackingRange(8).updateInterval(1);
            if (name.equals(FractalDust.ID)) builder.eyeHeight(.9375f).clientTrackingRange(10).updateInterval(1);
            if (name.equals(MistFen.ID)) builder.eyeHeight(1.62f).clientTrackingRange(8).updateInterval(1);
            if (name.equals(GlimmerSheet.ID)) builder.eyeHeight(.84375f).clientTrackingRange(8).updateInterval(1);
            if (name.equals(Abyssfolk.ID)) builder.eyeHeight(.875f).clientTrackingRange(8).updateInterval(2);
            if (name.equals(MillenniumBi.ID)) builder.eyeHeight(0.875f).clientTrackingRange(16).updateInterval(1);
            if (name.equals(Ringeye.ID)) builder.eyeHeight(1.509375f).clientTrackingRange(8).updateInterval(2);
            if (name.equals(Moonclack.ID)) builder.eyeHeight(.71875f).clientTrackingRange(8).updateInterval(1);
            if (name.equals(MeltLink.ID)) builder.eyeHeight(.4375f).clientTrackingRange(8).updateInterval(2);
            if (name.equals(CrystalSoul.ID)) builder.eyeHeight(.46875f).clientTrackingRange(8).updateInterval(1);
            if (name.equals(StringFlash.ID)) builder.eyeHeight(.5f).clientTrackingRange(8).updateInterval(1);
            if (name.equals(Eraser.ID)) builder.eyeHeight(1.625f).clientTrackingRange(8).updateInterval(1);
            if (name.equals(LightExcavator.ID)) builder.eyeHeight(3.84f).clientTrackingRange(8).updateInterval(2);
            if (name.equals(ImitationVessel.ID)) builder.eyeHeight(1.40f).clientTrackingRange(8).updateInterval(3);
            if (name.equals(Sightwright.ID)) builder.eyeHeight(1.174f).clientTrackingRange(8).updateInterval(2);
            if (name.equals(Trifocal.ID)) builder.eyeHeight(1.59f).clientTrackingRange(8).updateInterval(3);
            if (name.equals(Ironspine.ID)) builder.eyeHeight(1.43f).clientTrackingRange(8).updateInterval(2);
            if (name.equals(IrisRecord.ID)) builder.eyeHeight(IrisRecord.EYE).clientTrackingRange(6).updateInterval(2);
            if (name.equals(RingworldOrb.ID)) builder.eyeHeight(.96f).clientTrackingRange(8).updateInterval(3);
            if (name.equals(DriftLens.ID)) builder.eyeHeight(DriftLens.EYE).clientTrackingRange(6).updateInterval(2);
            if (name.equals(WakeRecord.ID)) builder.eyeHeight(WakeRecord.EYE).clientTrackingRange(6).updateInterval(2);
            if (name.equals(BlackMountainFolk.ID)) builder.eyeHeight(2.02f).clientTrackingRange(8).updateInterval(2);
            if (name.equals(Youhai.ID)) builder.eyeHeight(Youhai.EYE).clientTrackingRange(6).updateInterval(2);
            if (name.equals(Eversleeper.ID)) builder.eyeHeight(4.55f).clientTrackingRange(8).updateInterval(3);
            if (name.equals(ColdflameMistbird.ID)) builder.eyeHeight(.346f).clientTrackingRange(5).updateInterval(2);
            if (name.equals(PrimordialOrigin.ID)) builder.eyeHeight(.62f).clientTrackingRange(8).updateInterval(2);
            if (name.equals(DarkLantern.ID)) builder.eyeHeight(DarkLantern.HEIGHT*.5f).updateInterval(2);
            if (name.equals(SpearBeast.ID)) builder.eyeHeight(.44f).updateInterval(2);
            if (name.equals(GiantCentipede.ID)) builder.eyeHeight(.17f).updateInterval(2);
            if (name.equals(AzureRunner.ID)) builder.eyeHeight(.17f).updateInterval(2);
            if (name.equals(BurrowTrap.ID)) builder.eyeHeight(.08f).updateInterval(2);
            if (name.equals(Ironwing.ID)) builder.eyeHeight(1.44f).updateInterval(2);
            if (name.equals(PairedArm.ID)) builder.eyeHeight(.49f).updateInterval(1);
            if (name.equals(LureInsect.ID)) builder.eyeHeight(.81f).updateInterval(1);
            if (name.equals(HandInsect.ID)) builder.eyeHeight(.066f).updateInterval(1);
            if (name.equals(LivingVine.ID)) builder.eyeHeight(.20f).updateInterval(1);
            if (name.equals(SeaJetHunter.ID) || name.equals(SkyConeSnail.ID) || name.equals(PinnacleBird.ID)) builder.clientTrackingRange(12).updateInterval(1);
            if (name.equals(SeaWhorlSwarm.ID)) builder.clientTrackingRange(14);
            if (name.equals(EclipseColony.ID)) builder.passengerAttachments(EclipseColony.HEIGHT+.05f).clientTrackingRange(14).updateInterval(1);
            if (name.equals(GhostfireAnt.ID)) builder.eyeHeight(.022f).updateInterval(1).clientTrackingRange(5);
            if (name.equals(RainbowDrake.ID)) builder.eyeHeight(1.74f).updateInterval(2);
            if (name.equals(IrrigatorDrake.ID)) builder.eyeHeight(.29f).updateInterval(2);
            if (name.equals(ParachuteAnt.ID)) builder.updateInterval(2).clientTrackingRange(5);
            if (name.equals("roost")) builder.clientTrackingRange(14).updateInterval(1);
            if (name.equals(IceBurrower.ID) || name.equals(Whiplash.ID) || name.equals(SkyReaper.ID) || name.equals(Ridgeback.ID) || name.equals(CascadeBarMouth.ID) || name.equals(PrismaticReefShark.ID) || name.equals(SiltMimic.ID) || name.equals(SeaWhorlSwarm.ID) || name.equals(CavitationEel.ID) || name.equals(Bladefin.ID) || name.equals(BounceMimic.ID)) builder.updateInterval(1);
            if (name.equals(MistjawDrake.ID)) builder.eyeHeight(1.05f).updateInterval(2);
            if (name.equals(FrostShade.ID)) builder.eyeHeight(1.04f);
            if (name.equals("geothermal_drake")) builder.fireImmune();
            if (name.equals(FlowingCrystal.ID)) builder.fireImmune().updateInterval(1).clientTrackingRange(10);
            if (name.equals(Ruststone.ID)) builder.passengerAttachments(.89f);
            return builder.build("miststar:"+name);
        });
        SPECIES.put(name, entry);
        STATS.put(entry, () -> CombatTiers.apply(name,stats.get()));
        return entry;
    }

    static void item(String id, Supplier<Item> factory) { GOODS.put(id, Miststar.ITEMS.register(id, factory)); }
    static Item get(String id) { return GOODS.get(id).get(); }
    static Item egg(String name) { return EGGS.get(name).get(); }
    private static final java.util.Map<String, DeferredHolder<Item, Item>> EGGS = new java.util.LinkedHashMap<>();

    static boolean isFish(String name) {
        return name.equals("silver_bream") || name.equals("mudstripe_fish") || name.equals("canopy_fish");
    }

    static void register(IEventBus bus) {
        SeaFishing.register();
        CertificateBag.register(bus);
        PlantMaterials.register();
        SailRaft.register();
        StellarMigrant.register();
        Visitor.register();
        OceanStock.registerFood();
        MercuryWing.register();
        OriginSpore.register();
        Wingseed.register();
        Whisperer.register();
        AuroraDrifter.register();
        Branchstreamer.register();
        MudstripeRoe.register();
        Ringfish.register();
        SpiralSnail.register();
        SwellbackWhale.register();
        EchoBasinWhale.register();
        AncientDrillCrab.register();
        SpringDrake.register();
        CliffBubble.register();
        MarineFurball.register();
        GreenBeacon.register();
        Noctiluca.register();
        Baitfish.register();
        AlgaRaft.register();
        Sluicefish.register();
        LibrarySpirit.register();
        Knotfish.register();
        CascadeBarMouth.register();
        PrismaticReefShark.register();
        VineAnemone.register();
        SiltMimic.register();
        SeaWhorlSwarm.register();
        CavitationEel.register();
        FishingBeast.register();
        TwinSawSerpent.register();
        SeaGlowSwarm.register();
        SeaCrow.register();
        SeaJetHunter.register();
        PelagicWindDancer.register();
        RockplateGiantDrake.register();
        HongTurtle.register();
        Drumwing.register();
        Dragonbird.register();
        LongneckRaptor.register();
        GildedCliffBird.register();
        FoliageMimicInsect.register();
        LivingFlyingDisc.register();
        PrismDancer.register();
        WheelfaceBeast.register();
        WhiskerDrake.register();
        RosebandKit.register();
        StrataWingDrake.register();
        PulseBeast.register();
        MistwingLuan.register();
        FlutebeakCrane.register();
        CanopyFanbackGiant.register();
        PorcelainFurBeast.register();
        SilkSpider.register();
        HaloDrift.register();
        ShimmerMoteColony.register();
        SkyLightFilter.register();
        WoodlandPlatedBeast.register();
        AstralEyestalk.register();
        Darkeye.register();
        PhantomPlumeQiyi.register();
        FootmawDrake.register();
        AscendingCloud.register();
        SilverCrystalVortex.register();
        IceLittoralGel.register();
        HoverSeed.register();
        StasisDecomposer.register();
        QuasarGel.register();
        Vinefolk.register();
        Yixing.register();
        RefugeLink.register();
        CloudFolk.register();
        HorizonFolk.register();
        Endseer.register();
        OceanStarFolk.register();
        StarEnvoy.register();
        StarElf.register();
        QuartzEdgeButterfly.register();
        SkybridgeFlyer.register();
        StarGatherer.register();
        Inkshade.register();
        OrondeVillager.register();
        CranialDome.register();
        Lingting.register();
        TianyuanRecord.register();
        SeaChaffBug.register();
        CryogenicBeast.register();
        NightmareDrake.register();
        EchoMote.register();
        FractalDust.register();
        MistFen.register();
        GlimmerSheet.register();
        Abyssfolk.register();
        MillenniumBi.register();
        Ringeye.register();
        Moonclack.register();
        MeltLink.register();
        CrystalSoul.register();
        StringFlash.register();
        Eraser.register();
        LightExcavator.register();
        ImitationVessel.register();
        Sightwright.register();
        Trifocal.register();
        Ironspine.register();
        IrisRecord.register();
        RingworldOrb.register();
        DriftLens.register();
        WakeRecord.register();
        BlackMountainFolk.register();
        Youhai.register();
        Eversleeper.register();
        ColdflameMistbird.register();
        PrimordialOrigin.register();
        DarkLantern.register(bus);
        GoldscaleButterfly.register();
        PrismBeetle.register();
        MottledPlainVulture.register();
        LacquerBorer.register();
        BorderlandWisp.register();
        Waveblade.register();
        RotorwingGnat.register();
        CavernMantisCrab.register();
        GreyRingCrane.register();
        JointclawMonkey.register();
        ShoalSandfish.register();
        LuminousThreadworm.register();
        CrookedTubeGnat.register();
        GlowdanceInsect.register();
        ThermocolorFish.register();
        GreenVineSnake.register();
        RiffleGrappler.register();
        SpiralHornDrake.register();
        CannonLobeFish.register();
        Conetooth.register();
        BonecrackerBird.register();
        IrrigatorDrake.register();
        BlueSpineDrake.register();
        RockLizard.register();
        IcebergTurtle.register();
        PrismWisp.register();
        SkyConeSnail.register();
        PinnacleBird.register();
        ShadowFox.register();
        BoatLotus.register();
        Shore.register();
        item("abyssal_lantern_squid_sucker",()->new Item(new Item.Properties()));
        item("whole_cave_scavenger_beetle",()->new Item(new Item.Properties().food(
                new net.minecraft.world.food.FoodProperties.Builder().nutrition(1).saturationModifier(.1f).build())));
        item("gilded_crown_turtle_shell",()->new Item(new Item.Properties()));
        item("aurora_fish_prism_film",()->new Item(new Item.Properties()));
        item("aggregate_jellyfish_colony_fragment",()->new Item(new Item.Properties()));
        item("sigh_whale_filaments",()->new Item(new Item.Properties()));
        item("shatterbone_squid_bone_fragment",()->new Item(new Item.Properties()));
        item("giant_sphere_alga",SphereAlga.Live::new);
        item("giant_sphere_alga_root_net",()->new Item(new Item.Properties()));
        item("geothermal_drake_claw",()->new Item(new Item.Properties().fireResistant()));
        item("taiji_bird_feather_pair",()->new Item(new Item.Properties()));
        item("syrup_pie",()->new Item(new Item.Properties().food(Foods.PUMPKIN_PIE)));
        item("leaf_soup",()->new Item(new Item.Properties().stacksTo(1).food(Foods.BEETROOT_SOUP)));
        item("leaper_chowder",()->new Item(new Item.Properties().stacksTo(1).food(Foods.RABBIT_STEW)));
        item("honey_crisp",()->new Item(new Item.Properties().food(Foods.COOKIE)));
        item("golden_confection",()->new Item(new Item.Properties().food(Foods.GOLDEN_APPLE)
                .rarity(net.minecraft.world.item.Rarity.RARE)));
        item("enchanted_confection",()->new Item(new Item.Properties().food(Foods.ENCHANTED_GOLDEN_APPLE)
                .rarity(net.minecraft.world.item.Rarity.EPIC)
                .component(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE,true)));
        for (String material:java.util.List.of("leaf_meal","gilded_lumen","golden_nectar"))
            item(material,()->new Item(new Item.Properties()));
        for (String dry:java.util.List.of("dried_ribbonweed","dried_anchorgrass","dried_jawreed")) {
            item(dry,()->new Item(new Item.Properties().food(Foods.DRIED_KELP)));
            var bundle=Miststar.BLOCKS.register(dry+"_block",()->new net.minecraft.world.level.block.Block(
                    net.minecraft.world.level.block.state.BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.DRIED_KELP_BLOCK)));
            item(dry+"_block",()->new net.minecraft.world.item.BlockItem(bundle.get(),new Item.Properties()) {
                @Override public int getBurnTime(ItemStack stack,net.minecraft.world.item.crafting.RecipeType<?> type) {
                    return Items.DRIED_KELP_BLOCK.getDefaultInstance().getBurnTime(type);
                }
            });
        }
        var bale=Miststar.BLOCKS.register("leaf_bale",()->new net.minecraft.world.level.block.HayBlock(
                net.minecraft.world.level.block.state.BlockBehaviour.Properties.ofFullCopy(net.minecraft.world.level.block.Blocks.HAY_BLOCK)));
        item("leaf_bale",()->new net.minecraft.world.item.BlockItem(bale.get(),new Item.Properties()));
        item(TridentCrab.SHELL,()->new Item(new Item.Properties()));
        item(TidalHorseshoe.SHELL,()->new Item(new Item.Properties()));
        item(SandSponge.TISSUE,()->new Item(new Item.Properties()));
        item(Thornfruit.SEED,()->new Item(new Item.Properties()));
        item(Ruststone.SHELL,()->new Item(new Item.Properties()));
        item(FruitMimicBug.COOKED,()->new Item(new Item.Properties().food(Foods.COOKED_MUTTON)));
        item(FruitMimicBug.MEAT,()->new Item(new Item.Properties().food(
                new net.minecraft.world.food.FoodProperties.Builder().nutrition(5).saturationModifier(.6f).build())));
        item(DuskFirefly.SAMPLE,()->new Item(new Item.Properties()));
        item(NeedleParasite.SPECIMEN,()->new Item(new Item.Properties()));
        item(ParachuteAnt.SILK,SilkCanopy::new);
        item("bone_ant_nest_aggregate",()->new Item(new Item.Properties()));
        item(StormBell.THREAD,()->new Item(new Item.Properties()));
        item(Bladefin.FINS,()->new Item(new Item.Properties()));
        item(SeaDisc.LINING,()->new Item(new Item.Properties()));
        item(SandFilter.MEMBRANE,SandFilter.Membrane::new);
        item(DrapeWorm.SAMPLE,DrapeWorm.Ribbon::new);
        item(MirageBeast.SKIN,MirageBeast.Skin::new);
        item(LivingSpire.SAMPLE,LivingSpire.Skin::new);
        item(HookedVine.PIECE,()->new Item(new Item.Properties()));
        item(HookedVine.ID,HookedVine.Bottle::new);
        item(MirrorSnake.SAMPLE,()->new Item(new Item.Properties()));
        item(SaltGrinder.CLAW,()->new Item(new Item.Properties()));
        item(GlowEyeVulture.FEATHER,()->new Item(new Item.Properties()));
        item("glide_ghost_mouse_membrane",()->new Item(new Item.Properties()));
        item("wind_tube_knot_tube",()->new Item(new Item.Properties()));
        item(MistjawDrake.CLAW,()->new Item(new Item.Properties()));
        item(PlainsHunter.PLATE,()->new Item(new Item.Properties()));
        item(IceBurrower.DROP,()->new Item(new Item.Properties()));
        item(Frostblood.SAMPLE,()->new Item(new Item.Properties()));
        item(Frostblood.CRYSTAL,()->new Item(new Item.Properties()));
        item(SnowPuff.RAW,()->new Item(new Item.Properties().food(Foods.RABBIT)));
        item(SnowPuff.COOKED,()->new Item(new Item.Properties().food(Foods.COOKED_RABBIT)));
        item(SnowPuff.TUFT,()->new Item(new Item.Properties()));
        item(FrostShade.SCUTE,()->new Item(new Item.Properties()));
        item(Whiplash.RAW,()->new Item(new Item.Properties().food(Foods.MUTTON)));
        item(Whiplash.COOKED,()->new Item(new Item.Properties().food(Foods.COOKED_MUTTON)));
        item(Whiplash.HIDE,()->new Item(new Item.Properties()));
        item(Whiplash.DISC,()->new Item(new Item.Properties()));
        item(SacFragment.ID,SacFragment::new);
        item("snow_crystal_rabbit_snow_mucus",()->new Item(new Item.Properties()));
        item("ember_roller_scute",()->new Item(new Item.Properties()));
        for (String id : java.util.List.of("silkbind_spider_silk","moss_crawler_turf"))
            item(id,()->new Item(new Item.Properties()));
        item("hollow_gourd_sap",()->new Item(new Item.Properties().food(Foods.SWEET_BERRIES)));
        item("silkbind_spider_eye",()->new Item(new Item.Properties()));
        item(SpearBeast.TUFT,()->new Item(new Item.Properties()));
        item(GiantCentipede.DROP,()->new Item(new Item.Properties()));
        item(AzureRunner.DROP,()->new Item(new Item.Properties()));
        item(BurrowTrap.DROP,()->new Item(new Item.Properties()));
        item(Ironwing.DROP,()->new Item(new Item.Properties()));
        item(PairedArm.DROP,()->new Item(new Item.Properties()));
        item(LivingVine.DROP,()->new Item(new Item.Properties()));
        item(LivingVine.FOLIO,()->new Item(new Item.Properties()));
        item(LureInsect.DROP,()->new Item(new Item.Properties()));
        item(HandInsect.DROP,()->new Item(new Item.Properties()));
        item(TripodMantid.LEG,()->new Item(new Item.Properties()));
        for (var id:java.util.List.of(SkyReaper.REMAINS,EclipseBee.SHELL,EclipseColony.PLATE,TendrilButterfly.TENDRIL))
            item(id,()->new Item(new Item.Properties()));
        item(BounceMimic.SAMPLE,()->new Item(new Item.Properties()));
        item(GhostfireAnt.DROP,()->new Item(new Item.Properties()));
        item(RainbowDrake.STONE,()->new Item(new Item.Properties()));
        item(EmberMouse.FUR,()->new Item(new Item.Properties()));
        item(LightPlatform.SHELL,()->new Item(new Item.Properties()));
        item(Silkfoot.BEADS,()->new Item(new Item.Properties()));
        item(AmbushAnimal.FILM,AmbushAnimal.Film::new);
        item(AmbushAnimal.REMAINS,()->new Item(new Item.Properties()));
        item(LongTube.FLUID,LongTube.Electrolyte::new);
        item(CurrentAnimal.FEED,()->new Item(new Item.Properties()));
        item(CurrentAnimal.TISSUE,()->new Item(new Item.Properties()));
        item(CurrentAnimal.EDGE,()->new Item(new Item.Properties()));
        item(RadiantScorpion.SHELL,RadiantScorpion.Shell::new);
        item(Timewheel.LIVE,Timewheel.LivingDisc::new);
        item(Timewheel.SAMPLE,()->new Item(new Item.Properties()));
        item("bipolar_eel_meat",()->new Item(new Item.Properties().food(Foods.COD)));
        item("cooked_bipolar_eel",()->new Item(new Item.Properties().food(Foods.COOKED_COD)));
        for (var fish:java.util.List.of(TUBE,EEL))
            item(fish.getId().getPath()+"_bucket",()->new MobBucketItem(fish.get(),Fluids.WATER,
                    SoundEvents.BUCKET_EMPTY_FISH,new Item.Properties().stacksTo(1)));
        item(Ridgeback.RAW,()->new Item(new Item.Properties().food(Foods.SALMON)));
        item(Ridgeback.COOKED,()->new Item(new Item.Properties().food(Foods.COOKED_SALMON)));
        item("sevenstripe_fish",()->new Item(new Item.Properties().food(Foods.COD)));
        item("sevenstripe_slice",()->new Item(new Item.Properties().food(Foods.SALMON)));
        for (String key:java.util.List.of("triple_tube_fish_sensory_tubes","bipolar_eel_small_bones","longbody_twistworm_luminous_skin","rockbed_disc_starfish_lobe","cleaner_suckerfish_mouth_disc"))
            item(key,()->new Item(new Item.Properties()));
        item(RoamingReef.FRAGMENT,RoamingReef.Fragment::new);
        for (var fish:java.util.List.of(RIDGEBACK,STRIPE_FISH,CLEANER,Baitfish.TYPE,Knotfish.TYPE,ShoalSandfish.TYPE,ThermocolorFish.TYPE))
            item(fish.getId().getPath()+"_bucket",()->new MobBucketItem(fish.get(),Fluids.WATER,
                    SoundEvents.BUCKET_EMPTY_FISH,new Item.Properties().stacksTo(1)));
        item("polar_gull_meat",()->new Item(new Item.Properties().food(Foods.RABBIT)));
        item("cooked_polar_gull",()->new Item(new Item.Properties().food(Foods.COOKED_CHICKEN)));
        item("polar_gull_feather",()->new Item(new Item.Properties()));
        item("forest_mouse_meat",()->new Item(new Item.Properties().food(Foods.RABBIT)));
        item("whitestone_clam_meat",()->new Item(new Item.Properties().food(Foods.COD)));
        item("canopy_fish_bucket", () -> new MobBucketItem(GOLD.get(),Fluids.WATER,
                    SoundEvents.BUCKET_EMPTY_FISH, new Item.Properties().stacksTo(1)));
        for (String id : java.util.List.of("canopy_fish_raw","silver_bream_meat","raw_mudstripe_fillet"))
            item(id,()->new Item(new Item.Properties().food(Foods.COD)));
        item("mudstripe_fish_roe_strand",()->new Item(new Item.Properties()));
        for (String id : java.util.List.of("cooked_canopy_fish","cooked_silver_bream","cooked_mudstripe_fish","cooked_whitestone_clam"))
            item(id,()->new Item(new Item.Properties().food(Foods.COOKED_COD)));
        item("cooked_forest_mouse",()->new Item(new Item.Properties().food(Foods.COOKED_RABBIT)));
        food("sunback", Foods.BEEF, Foods.COOKED_BEEF);
        item(PlanetLoot.WRECK,()->new Item(new Item.Properties().stacksTo(1)));
        food("leafback", Foods.BEEF, Foods.COOKED_BEEF);
        item(StonehideMolt.ITEM,()->new Item(new Item.Properties()));
        food("stonehide", Foods.PORKCHOP, Foods.COOKED_PORKCHOP);
        food("bellhart", Foods.MUTTON, Foods.COOKED_MUTTON);
        food("white_auk", Foods.CHICKEN, Foods.COOKED_CHICKEN);
        food("leaper", Foods.SALMON, Foods.COOKED_SALMON);
        item("bubble_cap", () -> new ItemNameBlockItem(Shore.block(FieldMushrooms.BED), new Item.Properties().food(Foods.BEETROOT)));
        for (String key : java.util.List.of("sunback","leafback","bellhart","volt_runner","white_ridge","roost"))
            item(key+"_leather", () -> new Item(new Item.Properties()));
        item("night_cat_thread", () -> new Item(new Item.Properties()));
        item("celestial_songbird_feather",()->new Item(new Item.Properties()));
        item("air_sac_jellyfish_fragment",()->new Item(new Item.Properties()));
        item("auk_feather", () -> new Item(new Item.Properties()));
        item("cloud_dew", () -> new Item(new Item.Properties().craftRemainder(Items.GLASS_BOTTLE)));
        item("charged_mist", () -> new Item(new Item.Properties().craftRemainder(Items.GLASS_BOTTLE)));
        item("flicker_mist_egg", SkyLife.WhiteEgg::new);
        for (String id : java.util.List.of("cloud_swallow_tuft","thunder_shock_condensate","flicker_mist_motes"))
            item(id, () -> new Item(new Item.Properties()));
        FieldRecipes.register(bus);
        EquipmentEnergy.register(bus);
        AukEgg.register();
        item("leaper_bucket", () -> new MobBucketItem(FISH.get(),Fluids.WATER,
                    SoundEvents.BUCKET_EMPTY_FISH, new Item.Properties().stacksTo(1)));
        WildPlants.register();
        var types = new LinkedHashMap<>(SPECIES);
        types.put("furball", Miststar.FURBALL);
        types.put("flamefish", Miststar.FISH);
        types.forEach((name,type) -> {
            int[] tint = switch (name) {
                case "roost" -> new int[]{0xB18B50,0x205766};
                case "sunback" -> new int[]{0xEF8740,0xBE3216};
                case "leafback" -> new int[]{0x55753A,0xC897E0};
                case "stonehide" -> new int[]{0xCBC4AE,0x6A544C};
                case "bellhart" -> new int[]{0x21478B,0x94E1FF};
                case "cloud_swallow" -> new int[]{0x99A6AD,0xE2FBFF};
                case "thunder_shock" -> new int[]{0x363752,0xAD9DF7};
                case "flicker_mist" -> new int[]{0xD3F5FF,0x589CE7};
                case "white_auk" -> new int[]{0xEFF6FA,0xF1AE43};
                case "volt_runner" -> new int[]{0x764437,0x5FF4F1};
                case "white_ridge" -> new int[]{0x455B38,0xFFFDE7};
                case "night_cat" -> new int[]{0x211D33,0xACDE89};
                case "hollow_gourd" -> new int[]{0x90743d,0xc7bc79};
                case "silkbind_spider" -> new int[]{0x97897d,0xe7e1d4};
                case "nightglow_butterfly" -> new int[]{0x28344b,0xb4f5ff};
                case "celestial_songbird" -> new int[]{0x28b7bc,0xf7b848};
                case "air_sac_jellyfish" -> new int[]{0xd2ecff,0xc998d2};
                case "forest_mouse" -> new int[]{0x716863,0xd29b94};
                case "whitestone_clam" -> new int[]{0xebe5d8,0x978f7a};
                case "moss_crawler" -> new int[]{0x624a30,0x829747};
                case "silver_bream" -> new int[]{0xb2ccd7,0x435e74};
                case "mudstripe_fish" -> new int[]{0xbd8f46,0x31241b};
                case "abyssal_lantern_squid" -> new int[]{0x282743,0x49cfcf};
                case "cave_scavenger_beetle" -> new int[]{0x857740,0x50341d};
                case "gilded_crown_turtle" -> new int[]{0xc59139,0x695338};
                case "triple_tube_fish" -> new int[]{0x467a84,0xc7eae8};
                case "bipolar_eel" -> new int[]{0xac8340,0x204942};
                case "longbody_twistworm" -> new int[]{0xce6a31,0xffde7a};
                case "rockbed_disc_starfish" -> new int[]{0x868481,0xd3cfc4};
                case Ridgeback.ID -> new int[]{0x496166,0xd6d5b1};
                case "sevenstripe_fish" -> new int[]{0x477381,0xe7bd74};
                case "cleaner_suckerfish" -> new int[]{0x388ea2,0xff9b4d};
                case "roaming_reef" -> new int[]{0xad6985,0x66bbae};
                case "aurora_fish" -> new int[]{0x78bac7,0xe2a5ef};
                case "aggregate_jellyfish" -> new int[]{0x93bbcd,0xe2f5f6};
                case "sigh_whale" -> new int[]{0x173659,0xe0ecef};
                case "shatterbone_squid" -> new int[]{0x737987,0xe2dfce};
                case "geothermal_drake" -> new int[]{0x211e25,0xe62c22};
                case "polar_gull" -> new int[]{0xe2e5d8,0x75827f};
                case "taiji_bird" -> new int[]{0x262831,0xefeee8};
                case SpearBeast.ID -> new int[]{0xe6dfcd,0x65b2aa};
                case GiantCentipede.ID -> new int[]{0x25292b,0x59903c};
                case AzureRunner.ID -> new int[]{0x265a87,0xf3bf61};
                case BurrowTrap.ID -> new int[]{0x784839,0xc86c76};
                case Ironwing.ID -> new int[]{0x363e49,0xce9c47};
                case PairedArm.ID -> new int[]{0x757984,0xceb093};
                case LivingVine.ID -> new int[]{0x267d4f,0xd6ad3b};
                case LureInsect.ID -> new int[]{0xe8861d,0x562e24};
                case HandInsect.ID -> new int[]{0x785f49,0xa6ae49};
                case TripodMantid.ID -> new int[]{0x603c2a,0xc99359};
                case StormBell.ID -> new int[]{0x40585c,0x92e4fb};
                case Bladefin.ID -> new int[]{0x415960,0xb5c4bf};
                case SeaDisc.ID -> new int[]{0x46574e,0xabb39e};
                case SandFilter.ID -> new int[]{0x203361,0x7194b1};
                case DrapeWorm.ID -> new int[]{0x617e80,0xcebea4};
                case MirageBeast.ID -> new int[]{0xd0dce5,0x74dfeb};
                case LivingSpire.ID -> new int[]{0x656e60,0xb3b6a1};
                case HookedVine.ID -> new int[]{0x375725,0x94d643};
                case MirrorSnake.ID -> new int[]{0xc7e6ef,0x6388ac};
                case SaltGrinder.ID -> new int[]{0x292123,0xad7243};
                case GlowEyeVulture.ID -> new int[]{0x2d303a,0x77e986};
                case Visitor.HAKUN -> new int[]{0x17182b,0x8795b0};
                case Visitor.CHAKA -> new int[]{0xda7643,0x68dcc4};
                case RockLizard.ID -> new int[]{0x585149,0xd19959};
                case IrrigatorDrake.ID -> new int[]{0x655246,0x8bb8b5};
                case BlueSpineDrake.ID -> new int[]{0x76634b,0x2168b1};
                case BonecrackerBird.ID -> new int[]{0x272532,0x716459};
                case Conetooth.ID -> new int[]{0x344b54,0xc4b998};
                case CannonLobeFish.ID -> new int[]{0x234363,0x9a5c42};
                case SpiralHornDrake.ID -> new int[]{0x857668,0xeed7ad};
                case RiffleGrappler.ID -> new int[]{0x564438,0xcf9359};
                case GreenVineSnake.ID -> new int[]{0x355134,0xaed56c};
                case ThermocolorFish.ID -> new int[]{0x3f8391,0xffbc75};
                case LuminousThreadworm.ID -> new int[]{0x495847,0xeeb7c7};
                case CrookedTubeGnat.ID -> new int[]{0x49362e,0x78968d};
                case GlowdanceInsect.ID -> new int[]{0x514832,0xffce67};
                case ShoalSandfish.ID -> new int[]{0xc7b995,0x786c54};
                case FishingBeast.ID -> new int[]{0x564436,0xcaa876};
                case TwinSawSerpent.ID -> new int[]{0x597c30,0xc6ca75};
                case SeaGlowSwarm.ID -> new int[]{0x294053,0xcbfb95};
                case SeaCrow.ID -> new int[]{0x1e2d42,0xe0e5dc};
                case SeaJetHunter.ID -> new int[]{0x264263,0x79d0c3};
                case PelagicWindDancer.ID -> new int[]{0x708d8e,0x654e87};
                case RockplateGiantDrake.ID -> new int[]{0xa17c48,0xecd070};
                case HongTurtle.ID -> new int[]{0x776745,0xafbd82};
                case Drumwing.ID -> new int[]{0x145775,0x69e1ce};
                case Dragonbird.ID -> new int[]{0x9e192f,0xf58132};
                case LongneckRaptor.ID -> new int[]{0x395966,0xd09171};
                case GildedCliffBird.ID -> new int[]{0xbc7721,0xffdf72};
                case FoliageMimicInsect.ID -> new int[]{0x789846,0x263721};
                case LivingFlyingDisc.ID -> new int[]{0x748044,0xaa7843};
                case PrismDancer.ID -> new int[]{0x345564,0xd7cee8};
                case WheelfaceBeast.ID -> new int[]{0x785c68,0xd89954};
                case WhiskerDrake.ID -> new int[]{0x40594f,0xc1d4b8};
                case RosebandKit.ID -> new int[]{0xf6e9df,0xe898aa};
                case StrataWingDrake.ID -> new int[]{0x466353,0xc8bd94};
                case PulseBeast.ID -> new int[]{0x795c44,0xe9d2a1};
                case MistwingLuan.ID -> new int[]{0xe6f1ef,0xd7404f};
                case FlutebeakCrane.ID -> new int[]{0xebe9d6,0x536c7a};
                case CanopyFanbackGiant.ID -> new int[]{0x647446,0xd6a052};
                case PorcelainFurBeast.ID -> new int[]{0xdbe9e1,0x8ba6a7};
                case SilkSpider.ID -> new int[]{0x36574d,0xf0ad48};
                case HaloDrift.ID -> new int[]{0x8373b6,0xffe6a9};
                case ShimmerMoteColony.ID -> new int[]{0x34594e,0xc8f695};
                case SkyLightFilter.ID -> new int[]{0x679aa9,0xddd59b};
                case WoodlandPlatedBeast.ID -> new int[]{0x66523f,0x9caa72};
                case AstralEyestalk.ID -> new int[]{0x48685c,0xd6d8b4};
                case Darkeye.ID -> new int[]{0x935e43,0xf4bf5e};
                case PhantomPlumeQiyi.ID -> new int[]{0xe7f9ff,0x316cb0};
                case FootmawDrake.ID -> new int[]{0x78ad40,0x543463};
                case AscendingCloud.ID -> new int[]{0xb6813d,0x813d2c};
                case SilverCrystalVortex.ID -> new int[]{0x181922,0xc6d5ec};
                case IceLittoralGel.ID -> new int[]{0x36677b,0xcde8e4};
                case HoverSeed.ID -> new int[]{0x201e2c,0xcbc5c1};
                case StasisDecomposer.ID -> new int[]{0x632337,0xa37654};
                case QuasarGel.ID -> new int[]{0x343768,0x77e5dd};
                case Vinefolk.ID -> new int[]{0x245938,0xaade56};
                case Yixing.ID -> new int[]{0x26515b,0xf7d895};
                case RefugeLink.ID -> new int[]{0x436689,0xbfe2cc};
                case CloudFolk.ID -> new int[]{0x519ca2,0xf8c871};
                case HorizonFolk.ID -> new int[]{0x556b89,0xf7bd62};
                case Endseer.ID -> new int[]{0x79574d,0x62caba};
                case OceanStarFolk.ID -> new int[]{0x42434f,0xe0a25d};
                case StarEnvoy.ID -> new int[]{0x894d44,0xcddd51};
                case StarElf.ID -> new int[]{0x236576,0xd6b9ef};
                case QuartzEdgeButterfly.ID -> new int[]{0x596789,0xaee6f9};
                case SkybridgeFlyer.WEAVER -> new int[]{0x305e7b,0xb6e0d1};
                case SkybridgeFlyer.GLIDER -> new int[]{0x88493c,0xffcd78};
                case StarGatherer.ID -> new int[]{0x744650,0xfdd091};
                case Inkshade.ID -> new int[]{0x536c88,0xf6a931};
                case OrondeVillager.ID -> new int[]{0x355951,0xd79b4b};
                case CranialDome.ID -> new int[]{0xdcd6e6,0x6eb2c3};
                case Lingting.ID -> new int[]{0xe2a356,0xffedb1};
                case TianyuanRecord.ID -> new int[]{0xd58fa8,0x70d2d8};
                case SeaChaffBug.ID -> new int[]{0x7c3434,0xffbc53};
                case CryogenicBeast.ID -> new int[]{0x686e7b,0x2e3543};
                case FlagSymbiont.ID -> new int[]{0x333849,0xde9768};
                case NightmareDrake.ID -> new int[]{0xd8d8cc,0x1c425b};
                case EchoMote.ID -> new int[]{0x66516e,0xf09360};
                case FractalDust.ID -> new int[]{0x3f4979,0xa9e9ff};
                case MistFen.ID -> new int[]{0x202433,0xd6d0bb};
                case GlimmerSheet.ID -> new int[]{0x385676,0x8bd9d5};
                case Abyssfolk.ID -> new int[]{0xc77a5f,0x76ad9f};
                case MillenniumBi.ID -> new int[]{0x1a2936,0xdaa03c};
                case Ringeye.ID -> new int[]{0xd28c66,0x87e5c2};
                case Moonclack.ID -> new int[]{0x705584,0xffbe93};
                case MeltLink.ID -> new int[]{0x23304b,0xffb263};
                case CrystalSoul.ID -> new int[]{0x414660,0xffbc4f};
                case StringFlash.ID -> new int[]{0x286266,0xe7f6fa};
                case Eraser.ID -> new int[]{0xdfe5e9,0x617885};
                case LightExcavator.ID -> new int[]{0x697e82,0xf9f4d8};
                case ImitationVessel.ID -> new int[]{0x725766,0xc4d9ca};
                case Sightwright.ID -> new int[]{0x27617d,0x7bdbca};
                case Trifocal.ID -> new int[]{0x824733,0xf3c14c};
                case Ironspine.ID -> new int[]{0x302d3a,0xf3953a};
                case IrisRecord.ID -> new int[]{0x245391,0x97dfff};
                case RingworldOrb.ID -> new int[]{0xede8b2,0x48ab68};
                case DriftLens.ID -> new int[]{0x315963,0xb4c5a4};
                case WakeRecord.ID -> new int[]{0x435e65,0xeeb96c};
                case BlackMountainFolk.ID -> new int[]{0xcb855f,0x29353e};
                case Youhai.ID -> new int[]{0x186882,0xf6bb5c};
                case Eversleeper.ID -> new int[]{0x1c2946,0x94f8ed};
                case ColdflameMistbird.ID -> new int[]{0x235487,0x8edbf6};
                case PrimordialOrigin.ID -> new int[]{0x966e80,0xe5cba2};
                case DarkLantern.ID -> new int[]{0x654584,0x9cdbe6};
                case GoldscaleButterfly.ID -> new int[]{0xba732d,0xffdf78};
                case PrismBeetle.ID -> new int[]{0x4a5944,0xa4cedb};
                case MottledPlainVulture.ID -> new int[]{0x282934,0xcecfc4};
                case LacquerBorer.ID -> new int[]{0x862247,0x57c4c2};
                case BorderlandWisp.ID -> new int[]{0x27304a,0x97c7ca};
                case Waveblade.ID -> new int[]{0x643d2c,0x80afd6};
                case RotorwingGnat.ID -> new int[]{0x514045,0xa1ada5};
                case CavernMantisCrab.ID -> new int[]{0x422e29,0xb1946c};
                case GreyRingCrane.ID -> new int[]{0xc3c5ba,0x535459};
                case JointclawMonkey.ID -> new int[]{0x54443e,0xd5cbb6};
                case SwellbackWhale.ID -> new int[]{0x43504c,0xada98e};
                case EchoBasinWhale.ID -> new int[]{0x466a69,0xaeb6a1};
                case AncientDrillCrab.ID -> new int[]{0x746d5e,0xc7ae81};
                case SpringDrake.ID -> new int[]{0x27363b,0x667d80};
                case CliffBubble.ID -> new int[]{0x8f9d95,0xcedcd5};
                case MarineFurball.ID -> new int[]{0x3f8c91,0xf3af57};
                case GreenBeacon.ID -> new int[]{0x687353,0x7fe889};
                case Noctiluca.ID -> new int[]{0x61324f,0xd275ac};
                case Baitfish.ID -> new int[]{0x526e83,0xe2f0ed};
                case AlgaRaft.ID -> new int[]{0x36522b,0x90b959};
                case Sluicefish.ID -> new int[]{0x4c6861,0xcc995c};
                case LibrarySpirit.ID -> new int[]{0xd2e6e3,0x43bcb2};
                case Knotfish.ID -> new int[]{0x8cabb5,0x354960};
                case CascadeBarMouth.ID -> new int[]{0x37495d,0xbc82e5};
                case PrismaticReefShark.ID -> new int[]{0x34495a,0xd53b49};
                case VineAnemone.ID -> new int[]{0x196b62,0x74c78b};
                case SiltMimic.ID -> new int[]{0x768486,0xb8999b};
                case SeaWhorlSwarm.ID -> new int[]{0x514943,0xbca686};
                case CavitationEel.ID -> new int[]{0x20495b,0xc7e5cb};
                case SpiralSnail.ID -> new int[]{0x675543,0xd7ba84};
                case Ringfish.ID -> new int[]{0x244356,0x85ecca};
                case Branchstreamer.ID -> new int[]{0x315f37,0xb4cf54};
                case MercuryWing.ID -> new int[]{0xc5dcee,0x445e79};
                case OriginSpore.ID -> new int[]{0x8298af,0xf7fcfc};
                case Whisperer.ID -> new int[]{0x197791,0xf2b25d};
                case AuroraDrifter.ID -> new int[]{0x182752,0x72c6da};
                case OceanStock.LIZARD -> new int[]{0x406957,0xdca64b};
                case OceanStock.BEAST -> new int[]{0x71384a,0x8ccfb4};
                case Visitor.HOUND -> new int[]{0x53436d,0xe7b16d};
                case Visitor.DEMON -> new int[]{0x362d33,0xafa692};
                case PrismWisp.ID -> new int[]{0x9ecad5,0xc393c6};
                case PinnacleBird.ID -> new int[]{0xf5f8ff,0x808ba4};
                case SkyConeSnail.ID -> new int[]{0xabaeb1,0x383a48};
                case ShadowFox.ID -> new int[]{0x39324b,0xb0929e};
                case BoatLotus.ID -> new int[]{0x277556,0xaddb72};
                case IcebergTurtle.ID -> new int[]{0x364758,0xb5d0d6};
                case StellarMigrant.ID -> new int[]{0x14233d,0xeedda1};
                case SkyReaper.ID -> new int[]{0xe1e1d7,0x848c82};
                case EclipseBee.ID -> new int[]{0x201d25,0x746050};
                case EclipseColony.ID -> new int[]{0x183c32,0x958363};
                case TendrilButterfly.ID -> new int[]{0x6b4998,0xeacbff};
                case BounceMimic.ID -> new int[]{0x201e2a,0x50475c};
                case GhostfireAnt.ID -> new int[]{0x99bcbd,0x83eb54};
                case RainbowDrake.ID -> new int[]{0x645b51,0x53baa8};
                case EmberMouse.ID -> new int[]{0xb02516,0xff8834};
                case Silkfoot.ID -> new int[]{0x713c23,0xffb453};
                case AmbushAnimal.GEL -> new int[]{0x6e9caa,0xc0e5e1};
                case AmbushAnimal.NEEDLE -> new int[]{0x40474a,0x888e85};
                case CurrentAnimal.TUBE -> new int[]{0x163960,0x68cde4};
                case CurrentAnimal.SPIN -> new int[]{0x383e48,0xd7dbcc};
                case RadiantScorpion.ID -> new int[]{0x728692,0xe5f9f7};
                case Timewheel.ID -> new int[]{0x8e8c81,0x302e2b};
                case TridentCrab.ID -> new int[]{0x96928a,0x695043};
                case TidalHorseshoe.ID -> new int[]{0x24252c,0x847464};
                case SandSponge.ID -> new int[]{0xc4a568,0x795236};
                case Thornfruit.ID -> new int[]{0xe9e4d5,0x8d9aad};
                case Ruststone.ID -> new int[]{0x874937,0x96ab77};
                case "fruit_mimic_bug" -> new int[]{0xb56627,0x412732};
                case DuskFirefly.ID -> new int[]{0x553727,0xffcd66};
                case NeedleParasite.ID -> new int[]{0x5d302b,0xbd7554};
                case ParachuteAnt.ID -> new int[]{0x292739,0xf5f6ed};
                case "bone_ant" -> new int[]{0x684537,0xd4be96};
                case "glide_ghost_mouse" -> new int[]{0x55545b,0xaba1a8};
                case "wind_tube_knot" -> new int[]{0xcab888,0x695235};
                case MistjawDrake.ID -> new int[]{0x49513e,0xe2a249};
                case PlainsHunter.ID -> new int[]{0x4f4634,0xa5a484};
                case IceBurrower.ID -> new int[]{0x506875,0xb4cace};
                case Frostblood.ID -> new int[]{0x14283b,0x44668a};
                case SnowPuff.ID -> new int[]{0xe1e8ee,0xa38b78};
                case FrostShade.ID -> new int[]{0x1e2d41,0x70b3bd};
                case Whiplash.ID -> new int[]{0x859299,0xf3e9c8};
                case "snow_crystal_rabbit" -> new int[]{0xeaf5ff,0xb32539};
                case "ember_roller" -> new int[]{0x823c2b,0xf6ae47};
                case "giant_sphere_alga" -> new int[]{0x6aab41,0xc0e8ad};
                case FlowingCrystal.ID -> new int[]{0x392354,0xd6a1ff};
                case "floating_trileaf" -> new int[]{0x577937,0xd1e797};
                case "canopy_fish" -> new int[]{0xf7ce48,0x984b16};
                case "leaper" -> new int[]{0x85C9CD,0x394E6E};
                case "furball" -> new int[]{0xFAF5E9,0xD29394};
                default -> new int[]{0xB12622,0xFFBB38};
            };
            EGGS.put(name,Miststar.ITEMS.register(name+"_spawn_egg", () ->
                    new net.neoforged.neoforge.common.DeferredSpawnEggItem(type,tint[0],tint[1],new Item.Properties())));
        });
        bus.addListener((EntityAttributeCreationEvent event) ->
                STATS.forEach((type, stats) -> event.put(type.get(), stats.get().build())));
        bus.addListener(Wildlife::placements);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                (net.neoforged.neoforge.event.brewing.RegisterBrewingRecipesEvent event)->{
                    var builder=event.getBuilder();
                    for (String id:java.util.List.of(CoastalFlora.TUFT,LuminousColony.DUST,PlantMaterials.material(LuminousColony.ID)))
                        builder.addMix(Potions.WATER,get(id),Potions.AWKWARD);
                    for (String id:java.util.List.of("snow_crystal_rabbit_snow_mucus","leaper"))
                        builder.addStartMix(get(id),Potions.LEAPING);
                    for (String id:java.util.List.of("bubble_cap","aggregate_jellyfish_colony_fragment"))
                        builder.addMix(Potions.AWKWARD,get(id),Potions.WATER_BREATHING);
                    builder.addMix(Potions.AWKWARD,get(FootmawDrake.DROP),Potions.SLOWNESS);
                    builder.addMix(Potions.AWKWARD,get("gilded_lumen"),Potions.NIGHT_VISION);
                    builder.addStartMix(get(SeaChaffBug.DROP),Potions.POISON);
                    builder.addStartMix(get("golden_nectar"),Potions.HEALING);
                    for (String id:java.util.List.of("silkbind_spider_eye","air_sac_jellyfish_fragment",AmbushAnimal.REMAINS,Noctiluca.DROP))
                        builder.addStartMix(get(id),Potions.POISON);
                });
        bus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() -> {
            DispenserBlock.registerBehavior(get("canopy_fish_bucket"), DispenserBlock.DISPENSER_REGISTRY.get(Items.SALMON_BUCKET));
            for (String id:java.util.List.of(Baitfish.BUCKET,Knotfish.BUCKET,ShoalSandfish.BUCKET,ThermocolorFish.BUCKET,Ridgeback.BUCKET,"triple_tube_fish_bucket","bipolar_eel_bucket","sevenstripe_fish_bucket","cleaner_suckerfish_bucket"))
                DispenserBlock.registerBehavior(get(id), DispenserBlock.DISPENSER_REGISTRY.get(Items.SALMON_BUCKET));
            DispenserBlock.registerBehavior(get("leaper_bucket"), DispenserBlock.DISPENSER_REGISTRY.get(Items.SALMON_BUCKET));
            DispenserBlock.registerProjectileBehavior(get("auk_egg"));
        }));
    }

    private static void food(String id, net.minecraft.world.food.FoodProperties raw, net.minecraft.world.food.FoodProperties cooked) {
        item(id, () -> new Item(new Item.Properties().food(raw)));
        item("cooked_"+id, () -> new Item(new Item.Properties().food(cooked)));
    }

    private static void placements(RegisterSpawnPlacementsEvent event) {
        var height = Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
        var replace = RegisterSpawnPlacementsEvent.Operation.REPLACE;
        event.register(SUN.get(),SpawnPlacementTypes.ON_GROUND,height,Habitat::herd,replace);
        event.register(VOLT.get(),SpawnPlacementTypes.ON_GROUND,height,Habitat::herd,replace);
        event.register(LEAF.get(),SpawnPlacementTypes.ON_GROUND,height,Habitat::herd,replace);
        for (var type : java.util.List.of(BOAR, RIDGE))
            event.register(type.get(), SpawnPlacementTypes.ON_GROUND, height, Animal::checkAnimalSpawnRules, replace);
        event.register(NIGHT.get(),SpawnPlacementTypes.ON_GROUND,height,Night::habitat,replace);
        event.register(DEER.get(),SpawnPlacementTypes.ON_GROUND,height,Bellhart::habitat,replace);
        event.register(GULL.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,PolarGull::habitat,replace);
        event.register(TAIJI.get(),SpawnPlacementTypes.ON_GROUND,height,TaijiBird::habitat,replace);
        event.register(TRIDENT_CRAB.get(),Habitat.TIDAL_SHORE,Heightmap.Types.OCEAN_FLOOR,TridentCrab::habitat,replace);
        event.register(TIDAL.get(),Habitat.TIDAL_SHORE,Heightmap.Types.OCEAN_FLOOR,TidalHorseshoe::habitat,replace);
        event.register(SAND_SPONGE.get(),Habitat.TIDAL_SHORE,Heightmap.Types.OCEAN_FLOOR,SandSponge::habitat,replace);
        event.register(THORNFRUIT.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,Thornfruit::habitat,replace);
        event.register(RUST.get(),SpawnPlacementTypes.ON_GROUND,height,Ruststone::habitat,replace);
        event.register(FRUIT_BUG.get(),SpawnPlacementTypes.ON_GROUND,height,FruitMimicBug::habitat,replace);
        event.register(Branchstreamer.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,Branchstreamer::habitat,replace);
        event.register(PARACHUTE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,ParachuteAnt::habitat,replace);
        event.register(ANT.get(),SpawnPlacementTypes.ON_GROUND,height,BoneAnt::habitat,replace);
        event.register(GHOST.get(),SpawnPlacementTypes.ON_GROUND,height,GhostMouse::habitat,replace);
        event.register(KNOT.get(),SpawnPlacementTypes.ON_GROUND,height,WindKnot::habitat,replace);
        event.register(MISTJAW.get(),SpawnPlacementTypes.ON_GROUND,height,MistjawDrake::habitat,replace);
        event.register(HUNTER.get(),SpawnPlacementTypes.ON_GROUND,height,PlainsHunter::habitat,replace);
        event.register(BURROWER.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,IceBurrower::habitat,replace);
        event.register(FROSTBLOOD.get(),SpawnPlacementTypes.ON_GROUND,height,Frostblood::habitat,replace);
        event.register(PUFF.get(),SpawnPlacementTypes.ON_GROUND,height,SnowPuff::habitat,replace);
        event.register(SHADE.get(),SpawnPlacementTypes.ON_GROUND,height,FrostShade::habitat,replace);
        event.register(WHIPLASH.get(),SpawnPlacementTypes.ON_GROUND,height,Whiplash::habitat,replace);
        event.register(SNOW_RABBIT.get(),SpawnPlacementTypes.ON_GROUND,height,SnowRabbit::habitat,replace);
        event.register(ROLLER.get(),SpawnPlacementTypes.ON_GROUND,height,
                (type,w,reason,pos,rng)->w.getBlockState(pos.below()).is(net.minecraft.tags.BlockTags.DIRT)
                        && w.getRawBrightness(pos,0)>8,replace);
        for (var type:DRIFTERS)
            event.register(type.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,Drifter::habitat,replace);
        for (var type:UNDERSTORY)
            event.register(type.get(),SpawnPlacementTypes.ON_GROUND,height,Understory::habitat,replace);
        event.register(AUK.get(), SpawnPlacementTypes.ON_GROUND, height, (type, level, reason, pos, rng) ->
                level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP)
                        && level.getRawBrightness(pos, 0) > 8, replace);
        event.register(ROOST.get(),SpawnPlacementTypes.IN_WATER,height,
                (type,world,reason,pos,rng) -> Roost.natural(world,pos),replace);
        event.register(Miststar.FISH.get(), SpawnPlacementTypes.IN_WATER, height, WaterAnimal::checkSurfaceWaterAnimalSpawnRules, replace);
        event.register(BEETLE.get(),SpawnPlacementTypes.IN_WATER,height,CaveBeetle::habitat,replace);
        event.register(CROWN.get(),SpawnPlacementTypes.IN_WATER,height,CrownTurtle::habitat,replace);
        event.register(SPEAR_BEAST.get(),SpawnPlacementTypes.ON_GROUND,height,SpearBeast::habitat,replace);
        event.register(CENTIPEDE.get(),SpawnPlacementTypes.ON_GROUND,height,GiantCentipede::habitat,replace);
        event.register(AZURE_RUNNER.get(),SpawnPlacementTypes.ON_GROUND,height,AzureRunner::habitat,replace);
        event.register(BURROW_TRAP.get(),SpawnPlacementTypes.ON_GROUND,height,BurrowTrap::habitat,replace);
        event.register(IRONWING.get(),SpawnPlacementTypes.ON_GROUND,height,Ironwing::habitat,replace);
        event.register(PAIRED_ARM.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,PairedArm::habitat,replace);
        event.register(LIVING_VINE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,LivingVine::habitat,replace);
        event.register(LURE_INSECT.get(),SpawnPlacementTypes.ON_GROUND,height,LureInsect::habitat,replace);
        event.register(HAND_INSECT.get(),SpawnPlacementTypes.ON_GROUND,height,HandInsect::habitat,replace);
        event.register(TRIPOD.get(),SpawnPlacementTypes.ON_GROUND,height,TripodMantid::habitat,replace);
        event.register(GHOSTFIRE.get(),SpawnPlacementTypes.ON_GROUND,height,GhostfireAnt::habitat,replace);
        event.register(RAINBOW_DRAKE.get(),SpawnPlacementTypes.ON_GROUND,height,RainbowDrake::habitat,replace);
        event.register(EMBER_MOUSE.get(),SpawnPlacementTypes.ON_GROUND,height,EmberMouse::habitat,replace);
        event.register(STORM_BELL.get(),SpawnPlacementTypes.IN_WATER,height,StormBell::habitat,replace);
        event.register(BLADEFIN.get(),SpawnPlacementTypes.IN_WATER,height,Bladefin::habitat,replace);
        event.register(SEA_DISC.get(),SpawnPlacementTypes.IN_WATER,height,SeaDisc::habitat,replace);
        event.register(FILTER.get(),SpawnPlacementTypes.IN_WATER,height,SandFilter::habitat,replace);
        event.register(DRAPE.get(),SpawnPlacementTypes.IN_WATER,height,DrapeWorm::habitat,replace);
        event.register(MIRAGE.get(),SpawnPlacementTypes.IN_WATER,height,MirageBeast::habitat,replace);
        event.register(SPIRE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,LivingSpire::habitat,replace);
        event.register(VINE.get(),SpawnPlacementTypes.ON_GROUND,height,HookedVine::habitat,replace);
        event.register(MIRROR.get(),SpawnPlacementTypes.ON_GROUND,height,MirrorSnake::habitat,replace);
        event.register(GRINDER.get(),SpawnPlacementTypes.ON_GROUND,height,SaltGrinder::habitat,replace);
        event.register(VULTURE.get(),SpawnPlacementTypes.ON_GROUND,height,GlowEyeVulture::habitat,replace);
        event.register(REAPER.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,SkyReaper::habitat,replace);
        event.register(TENDRIL.get(),SpawnPlacementTypes.ON_GROUND,height,TendrilButterfly::habitat,replace);
        event.register(SILKFOOT.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,Silkfoot::habitat,replace);
        event.register(GEL.get(),SpawnPlacementTypes.IN_WATER,height,AmbushAnimal::habitat,replace);
        event.register(NEEDLE.get(),SpawnPlacementTypes.IN_WATER,height,AmbushAnimal::habitat,replace);
        event.register(POROUS.get(),SpawnPlacementTypes.IN_WATER,height,CurrentAnimal::habitat,replace);
        event.register(SPINNER.get(),SpawnPlacementTypes.IN_WATER,height,CurrentAnimal::habitat,replace);
        event.register(SCORPION.get(),SpawnPlacementTypes.IN_WATER,height,RadiantScorpion::habitat,replace);
        for (var fish:java.util.List.of(TUBE,EEL))
            event.register(fish.get(),SpawnPlacementTypes.IN_WATER,height,AbyssFish::habitat,replace);
        for (var animal:java.util.List.of(DISC,WORM))
            event.register(animal.get(),SpawnPlacementTypes.IN_WATER,height,RockbedAnimal::habitat,replace);
        event.register(RIDGEBACK.get(),SpawnPlacementTypes.IN_WATER,height,Ridgeback::habitat,replace);
        event.register(STRIPE_FISH.get(),SpawnPlacementTypes.IN_WATER,height,CoastFish::habitat,replace);
        event.register(REEF.get(),SpawnPlacementTypes.IN_WATER,height,RoamingReef::habitat,replace);
        event.register(RockLizard.TYPE.get(),SpawnPlacementTypes.ON_GROUND,height,RockLizard::habitat,replace);
        event.register(IrrigatorDrake.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,IrrigatorDrake::habitat,replace);
        event.register(BlueSpineDrake.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,BlueSpineDrake::habitat,replace);
        event.register(BonecrackerBird.TYPE.get(),SpawnPlacementTypes.ON_GROUND,height,Animal::checkAnimalSpawnRules,replace);
        event.register(Conetooth.TYPE.get(),SpawnPlacementTypes.IN_WATER,height,Conetooth::habitat,replace);
        event.register(CannonLobeFish.TYPE.get(),SpawnPlacementTypes.IN_WATER,height,CannonLobeFish::habitat,replace);
        event.register(SpiralHornDrake.TYPE.get(),SpawnPlacementTypes.ON_GROUND,height,SpiralHornDrake::habitat,replace);
        event.register(RiffleGrappler.TYPE.get(),SpawnPlacementTypes.IN_WATER,height,RiffleGrappler::habitat,replace);
        event.register(GreenVineSnake.TYPE.get(),SpawnPlacementTypes.ON_GROUND,height,GreenVineSnake::habitat,replace);
        event.register(ThermocolorFish.TYPE.get(),SpawnPlacementTypes.IN_WATER,height,ThermocolorFish::habitat,replace);
        event.register(CrookedTubeGnat.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,CrookedTubeGnat::habitat,replace);
        event.register(GlowdanceInsect.TYPE.get(),SpawnPlacementTypes.ON_GROUND,height,GlowdanceInsect::habitat,replace);
        event.register(ShoalSandfish.TYPE.get(),SpawnPlacementTypes.IN_WATER,height,ShoalSandfish::habitat,replace);
        event.register(FishingBeast.TYPE.get(),SpawnPlacementTypes.ON_GROUND,height,FishingBeast::habitat,replace);
        event.register(TwinSawSerpent.TYPE.get(),SpawnPlacementTypes.ON_GROUND,height,TwinSawSerpent::habitat,replace);
        event.register(SeaGlowSwarm.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,SeaGlowSwarm::habitat,replace);
        event.register(SeaCrow.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,SeaCrow::habitat,replace);
        event.register(SeaJetHunter.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,SeaJetHunter::habitat,replace);
        event.register(PelagicWindDancer.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,PelagicWindDancer::habitat,replace);
        event.register(RockplateGiantDrake.TYPE.get(),SpawnPlacementTypes.ON_GROUND,height,RockplateGiantDrake::habitat,replace);
        event.register(HongTurtle.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,HongTurtle::habitat,replace);
        event.register(Drumwing.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,Drumwing::habitat,replace);
        event.register(Dragonbird.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,Dragonbird::habitat,replace);
        event.register(LongneckRaptor.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,LongneckRaptor::habitat,replace);
        event.register(GildedCliffBird.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,GildedCliffBird::habitat,replace);
        event.register(FoliageMimicInsect.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,FoliageMimicInsect::habitat,replace);
        event.register(LivingFlyingDisc.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,LivingFlyingDisc::habitat,replace);
        event.register(PrismDancer.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,PrismDancer::habitat,replace);
        event.register(WheelfaceBeast.TYPE.get(),SpawnPlacementTypes.ON_GROUND,height,WheelfaceBeast::habitat,replace);
        event.register(WhiskerDrake.TYPE.get(),SpawnPlacementTypes.ON_GROUND,height,WhiskerDrake::habitat,replace);
        event.register(RosebandKit.TYPE.get(),SpawnPlacementTypes.ON_GROUND,height,RosebandKit::habitat,replace);
        event.register(StrataWingDrake.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,StrataWingDrake::habitat,replace);
        event.register(PulseBeast.TYPE.get(),SpawnPlacementTypes.ON_GROUND,height,PulseBeast::habitat,replace);
        event.register(MistwingLuan.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,MistwingLuan::habitat,replace);
        event.register(FlutebeakCrane.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,FlutebeakCrane::habitat,replace);
        event.register(CanopyFanbackGiant.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,CanopyFanbackGiant::habitat,replace);
        event.register(PorcelainFurBeast.TYPE.get(),SpawnPlacementTypes.ON_GROUND,height,PorcelainFurBeast::habitat,replace);
        event.register(SilkSpider.TYPE.get(),SpawnPlacementTypes.ON_GROUND,height,SilkSpider::habitat,replace);
        event.register(HaloDrift.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,HaloDrift::habitat,replace);
        event.register(MercuryWing.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,MercuryWing::habitat,replace);
        event.register(OriginSpore.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,OriginSpore::habitat,replace);
        event.register(Whisperer.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,Whisperer::habitat,replace);
        event.register(ShimmerMoteColony.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,ShimmerMoteColony::habitat,replace);
        event.register(SkyLightFilter.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,SkyLightFilter::habitat,replace);
        event.register(WoodlandPlatedBeast.TYPE.get(),SpawnPlacementTypes.ON_GROUND,height,WoodlandPlatedBeast::habitat,replace);
        event.register(AstralEyestalk.TYPE.get(),SpawnPlacementTypes.ON_GROUND,height,AstralEyestalk::habitat,replace);
        event.register(Darkeye.TYPE.get(),SpawnPlacementTypes.ON_GROUND,height,Darkeye::habitat,replace);
        event.register(PhantomPlumeQiyi.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,PhantomPlumeQiyi::habitat,replace);
        event.register(FootmawDrake.TYPE.get(),SpawnPlacementTypes.ON_GROUND,height,FootmawDrake::habitat,replace);
        event.register(AscendingCloud.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,AscendingCloud::habitat,replace);
        event.register(SilverCrystalVortex.TYPE.get(),SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING,SilverCrystalVortex::habitat,replace);
        event.register(IceLittoralGel.TYPE.get(),SpawnPlacementTypes.IN_WATER,height,IceLittoralGel::habitat,replace);
        event.register(HoverSeed.TYPE.get(),SpawnPlacementTypes.ON_GROUND,height,HoverSeed::habitat,replace);
        event.register(StasisDecomposer.TYPE.get(),SpawnPlacementTypes.ON_GROUND,height,StasisDecomposer::habitat,replace);
        event.register(QuasarGel.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,QuasarGel::habitat,replace);
        event.register(Vinefolk.TYPE.get(),SpawnPlacementTypes.ON_GROUND,height,Vinefolk::habitat,replace);
        event.register(Yixing.TYPE.get(),SpawnPlacementTypes.ON_GROUND,height,Yixing::habitat,replace);
        event.register(RefugeLink.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,RefugeLink::habitat,replace);
        event.register(CloudFolk.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,CloudFolk::habitat,replace);
        event.register(HorizonFolk.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,HorizonFolk::habitat,replace);
        event.register(Endseer.TYPE.get(),SpawnPlacementTypes.ON_GROUND,height,Endseer::habitat,replace);
        event.register(OceanStarFolk.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,OceanStarFolk::habitat,replace);
        event.register(StarEnvoy.TYPE.get(),SpawnPlacementTypes.ON_GROUND,height,StarEnvoy::habitat,replace);
        event.register(StarElf.TYPE.get(),SpawnPlacementTypes.ON_GROUND,height,StarElf::habitat,replace);
        event.register(QuartzEdgeButterfly.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,QuartzEdgeButterfly::habitat,replace);
        event.register(SkybridgeFlyer.CLOUD.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,SkybridgeFlyer::habitat,replace);
        event.register(SkybridgeFlyer.STAR.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,SkybridgeFlyer::habitat,replace);
        event.register(StarGatherer.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,StarGatherer::habitat,replace);
        event.register(Inkshade.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,Inkshade::habitat,replace);
        event.register(OrondeVillager.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,OrondeVillager::habitat,replace);
        event.register(CranialDome.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,CranialDome::habitat,replace);
        event.register(Lingting.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,Lingting::habitat,replace);
        event.register(TianyuanRecord.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,TianyuanRecord::habitat,replace);
        event.register(SeaChaffBug.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,SeaChaffBug::habitat,replace);
        event.register(CryogenicBeast.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,CryogenicBeast::habitat,replace);
        event.register(FlagSymbiont.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,FlagSymbiont::habitat,replace);
        event.register(NightmareDrake.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,NightmareDrake::habitat,replace);
        event.register(EchoMote.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,EchoMote::habitat,replace);
        event.register(FractalDust.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,FractalDust::habitat,replace);
        event.register(MistFen.TYPE.get(),SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING,MistFen::habitat,replace);
        event.register(GlimmerSheet.TYPE.get(),SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING,GlimmerSheet::habitat,replace);
        event.register(Abyssfolk.TYPE.get(),SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING,Abyssfolk::habitat,replace);
        event.register(MillenniumBi.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,MillenniumBi::habitat,replace);
        event.register(Ringeye.TYPE.get(),SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING,Ringeye::habitat,replace);
        event.register(Moonclack.TYPE.get(),SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING,Moonclack::habitat,replace);
        event.register(MeltLink.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,MeltLink::habitat,replace);
        event.register(CrystalSoul.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,CrystalSoul::habitat,replace);
        event.register(StringFlash.TYPE.get(),SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING,StringFlash::habitat,replace);
        event.register(Eraser.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,Eraser::habitat,replace);
        event.register(LightExcavator.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,LightExcavator::habitat,replace);
        event.register(ImitationVessel.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,ImitationVessel::habitat,replace);
        event.register(Sightwright.TYPE.get(),SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING,Sightwright::habitat,replace);
        event.register(Trifocal.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,Trifocal::habitat,replace);
        event.register(Ironspine.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,Ironspine::habitat,replace);
        event.register(IrisRecord.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,IrisRecord::habitat,replace);
        event.register(RingworldOrb.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,RingworldOrb::habitat,replace);
        event.register(DriftLens.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,DriftLens::habitat,replace);
        event.register(WakeRecord.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,WakeRecord::habitat,replace);
        event.register(BlackMountainFolk.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,BlackMountainFolk::habitat,replace);
        event.register(Youhai.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,Youhai::habitat,replace);
        event.register(Eversleeper.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,Eversleeper::habitat,replace);
        event.register(ColdflameMistbird.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,Heightmap.Types.MOTION_BLOCKING,ColdflameMistbird::habitat,replace);
        event.register(PrimordialOrigin.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,PrimordialOrigin::habitat,replace);
        event.register(GoldscaleButterfly.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,GoldscaleButterfly::habitat,replace);
        event.register(PrismBeetle.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,PrismBeetle::habitat,replace);
        event.register(MottledPlainVulture.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,MottledPlainVulture::habitat,replace);
        event.register(LacquerBorer.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,LacquerBorer::habitat,replace);
        event.register(BorderlandWisp.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,BorderlandWisp::habitat,replace);
        event.register(Waveblade.TYPE.get(),SpawnPlacementTypes.ON_GROUND,height,Waveblade::habitat,replace);
        event.register(RotorwingGnat.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,RotorwingGnat::habitat,replace);
        event.register(CavernMantisCrab.TYPE.get(),SpawnPlacementTypes.IN_WATER,height,CavernMantisCrab::habitat,replace);
        event.register(GreyRingCrane.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,GreyRingCrane::habitat,replace);
        event.register(JointclawMonkey.TYPE.get(),SpawnPlacementTypes.ON_GROUND,height,JointclawMonkey::habitat,replace);
        event.register(SwellbackWhale.TYPE.get(),SpawnPlacementTypes.IN_WATER,height,SwellbackWhale::habitat,replace);
        event.register(EchoBasinWhale.TYPE.get(),SpawnPlacementTypes.IN_WATER,height,EchoBasinWhale::habitat,replace);
        event.register(AncientDrillCrab.TYPE.get(),SpawnPlacementTypes.IN_WATER,height,AncientDrillCrab::habitat,replace);
        event.register(SpringDrake.TYPE.get(),SpawnPlacementTypes.IN_WATER,height,SpringDrake::habitat,replace);
        event.register(CliffBubble.TYPE.get(),SpawnPlacementTypes.IN_WATER,height,CliffBubble::habitat,replace);
        event.register(MarineFurball.TYPE.get(),SpawnPlacementTypes.IN_WATER,height,MarineFurball::habitat,replace);
        event.register(GreenBeacon.TYPE.get(),SpawnPlacementTypes.IN_WATER,height,GreenBeacon::habitat,replace);
        event.register(Noctiluca.TYPE.get(),SpawnPlacementTypes.IN_WATER,height,Noctiluca::habitat,replace);
        event.register(Baitfish.TYPE.get(),SpawnPlacementTypes.IN_WATER,height,Baitfish::habitat,replace);
        event.register(AlgaRaft.TYPE.get(),SpawnPlacementTypes.IN_WATER,height,AlgaRaft::habitat,replace);
        event.register(Sluicefish.TYPE.get(),SpawnPlacementTypes.IN_WATER,height,Sluicefish::habitat,replace);
        event.register(LibrarySpirit.TYPE.get(),SpawnPlacementTypes.NO_RESTRICTIONS,height,LibrarySpirit::habitat,replace);
        event.register(Knotfish.TYPE.get(),SpawnPlacementTypes.IN_WATER,height,Knotfish::habitat,replace);
        event.register(CascadeBarMouth.TYPE.get(),SpawnPlacementTypes.IN_WATER,height,CascadeBarMouth::habitat,replace);
        event.register(PrismaticReefShark.TYPE.get(),SpawnPlacementTypes.IN_WATER,height,PrismaticReefShark::habitat,replace);
        event.register(VineAnemone.TYPE.get(),SpawnPlacementTypes.IN_WATER,height,VineAnemone::habitat,replace);
        event.register(SiltMimic.TYPE.get(),SpawnPlacementTypes.IN_WATER,height,SiltMimic::habitat,replace);
        event.register(SeaWhorlSwarm.TYPE.get(),SpawnPlacementTypes.IN_WATER,height,SeaWhorlSwarm::habitat,replace);
        event.register(CavitationEel.TYPE.get(),SpawnPlacementTypes.IN_WATER,height,CavitationEel::habitat,replace);
        event.register(SpiralSnail.TYPE.get(),SpawnPlacementTypes.ON_GROUND,height,SpiralSnail::habitat,replace);
        event.register(Ringfish.TYPE.get(),SpawnPlacementTypes.IN_WATER,height,Ringfish::habitat,replace);
        event.register(AURORA.get(),SpawnPlacementTypes.IN_WATER,height,AuroraFish::habitat,replace);
        event.register(COLONY.get(),SpawnPlacementTypes.IN_WATER,height,AggregateJelly::habitat,replace);
        event.register(WHALE.get(),SpawnPlacementTypes.IN_WATER,height,SighWhale::habitat,replace);
        for (var squid:java.util.List.of(LANTERN,SHATTER))
            event.register(squid.get(),SpawnPlacementTypes.IN_WATER,height,OceanSquid::habitat,replace);
        for (var fish : java.util.List.of(SILVER,MUD))
            event.register(fish.get(),SpawnPlacementTypes.IN_WATER,height,WaterAnimal::checkSurfaceWaterAnimalSpawnRules,replace);
        event.register(FISH.get(), SpawnPlacementTypes.IN_WATER, height, WaterAnimal::checkSurfaceWaterAnimalSpawnRules, replace);
    }

    static boolean aquatic(String action) {
        var type=SPECIES.get(action);
        return type==SwellbackWhale.TYPE || type==BoatLotus.TYPE || type==IcebergTurtle.TYPE || type==STORM_BELL || type==ThermocolorFish.TYPE || type==ShoalSandfish.TYPE || type==RIDGEBACK || type==BLADEFIN || type==SEA_DISC || type==FILTER || type==SpringDrake.TYPE || type==CliffBubble.TYPE || type==DRAPE || type==MarineFurball.TYPE || type==GreenBeacon.TYPE || type==Noctiluca.TYPE || type==Baitfish.TYPE || type==AlgaRaft.TYPE || type==Sluicefish.TYPE || type==LibrarySpirit.TYPE || type==Knotfish.TYPE || type==CascadeBarMouth.TYPE || type==PrismaticReefShark.TYPE || type==VineAnemone.TYPE || type==SiltMimic.TYPE || type==SeaWhorlSwarm.TYPE || type==MIRAGE || type==BEETLE || type==CROWN || type==IceLittoralGel.TYPE || type==GEL || type==NEEDLE || type==POROUS || type==SPINNER || type==SCORPION || type==TUBE || type==EEL || type==WORM || type==DISC || type==STRIPE_FISH || type==CLEANER || type==REEF || type==Conetooth.TYPE || type==CavernMantisCrab.TYPE || type==CannonLobeFish.TYPE || type==EchoBasinWhale.TYPE || type==AncientDrillCrab.TYPE || type==CavitationEel.TYPE || type==Ringfish.TYPE || type==AURORA || type==COLONY || type==WHALE || type==LANTERN || type==SHATTER || type==FISH || type==GOLD || type==MUD || type==SILVER;
    }

    static boolean summon(ServerPlayer player, BlockPos base, String action) {
        return summonAdmin(player,base,action,false)==1;
    }

    static int summonAdmin(ServerPlayer player, BlockPos base, String action,boolean young) {
        var type=SPECIES.get(action);
        var world=player.serverLevel();
        boolean water=world.isWaterAt(base);
        boolean amphibious=type==OrondeVillager.TYPE || type==BURROWER || type==SPIRE || type==WHEEL || type==SAND_SPONGE || type==TIDAL || type==TRIDENT_CRAB || type==RiffleGrappler.TYPE || type==HongTurtle.TYPE;
        if (type==LibrarySpirit.TYPE) {
            if (!world.hasChunkAt(base) || !world.mayInteract(player,base))
                return AdminFeather.fail(player,"protected_fail",base.toShortString());
            if (!LibrarySpirit.habitat(LibrarySpirit.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
                return AdminFeather.fail(player,action+"_fail");
            if (!water && !world.mayInteract(player,base.above()))
                return AdminFeather.fail(player,"protected_fail",base.above().toShortString());
            var light=LibrarySpirit.TYPE.get().create(world);
            if (light==null || !light.placeForAdmin(base) || !world.addFreshEntity(light))
                return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==NightmareDrake.TYPE) {
            if (!world.hasChunkAt(base) || !world.mayInteract(player,base))
                return AdminFeather.fail(player,"protected_fail",base.toShortString());
            var drake=NightmareDrake.TYPE.get().create(world);
            var center=net.minecraft.world.phys.Vec3.atBottomCenterOf(base).add(0,NightmareDrake.BASE,0);
            if (drake==null || !NightmareDrake.room(world,center,drake)) return AdminFeather.fail(player,action+"_fail");
            drake.moveTo(center,180,0);
            drake.align();
            if (!world.addFreshEntity(drake)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==MillenniumBi.TYPE) {
            if (!world.hasChunkAt(base) || !world.mayInteract(player,base))
                return AdminFeather.fail(player,"protected_fail",base.toShortString());
            var bi=MillenniumBi.TYPE.get().create(world);
            var center=net.minecraft.world.phys.Vec3.atBottomCenterOf(base).add(0,MillenniumBi.BASE,0);
            if (bi==null || !MillenniumBi.room(world,center,bi)) return AdminFeather.fail(player,action+"_fail");
            bi.moveTo(center,180,0);
            bi.align();
            if (!world.addFreshEntity(bi)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==CanopyFanbackGiant.TYPE) {
            if (!world.mayInteract(player,base)) return AdminFeather.fail(player,"protected_fail",base.toShortString());
            var giant=CanopyFanbackGiant.TYPE.get().create(world);
            var spot=giant==null ? null : CanopyFanbackGiant.findRoom(world,net.minecraft.world.phys.Vec3.atBottomCenterOf(base),giant);
            if (spot==null) return AdminFeather.fail(player,action+"_fail");
            giant.moveTo(spot,180,0);
            if (!world.addFreshEntity(giant)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==Whisperer.TYPE && !Whisperer.habitat(Whisperer.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==StarGatherer.TYPE && !StarGatherer.habitat(StarGatherer.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==Inkshade.TYPE && !Inkshade.habitat(Inkshade.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==OrondeVillager.TYPE && !OrondeVillager.habitat(OrondeVillager.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==CranialDome.TYPE && !CranialDome.habitat(CranialDome.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==Lingting.TYPE && !Lingting.habitat(Lingting.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==TianyuanRecord.TYPE && !TianyuanRecord.habitat(TianyuanRecord.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==SeaChaffBug.TYPE && !SeaChaffBug.habitat(SeaChaffBug.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==SkyLightFilter.TYPE && !SkyLightFilter.habitat(SkyLightFilter.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==PhantomPlumeQiyi.TYPE && !PhantomPlumeQiyi.habitat(PhantomPlumeQiyi.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==AscendingCloud.TYPE && !AscendingCloud.habitat(AscendingCloud.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==SilverCrystalVortex.TYPE && !SilverCrystalVortex.habitat(SilverCrystalVortex.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==SkybridgeFlyer.CLOUD && !SkybridgeFlyer.habitat(SkybridgeFlyer.CLOUD.get(),world,MobSpawnType.COMMAND,base,world.random)
                || type==SkybridgeFlyer.STAR && !SkybridgeFlyer.habitat(SkybridgeFlyer.STAR.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==CryogenicBeast.TYPE && !CryogenicBeast.habitat(CryogenicBeast.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random)
                || type==FlagSymbiont.TYPE && !FlagSymbiont.habitat(FlagSymbiont.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==EchoMote.TYPE && !EchoMote.habitat(EchoMote.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==FractalDust.TYPE && !FractalDust.habitat(FractalDust.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==MistFen.TYPE && !MistFen.habitat(MistFen.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==GlimmerSheet.TYPE && !GlimmerSheet.habitat(GlimmerSheet.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==Abyssfolk.TYPE && !Abyssfolk.habitat(Abyssfolk.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==Ringeye.TYPE && !Ringeye.habitat(Ringeye.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==Moonclack.TYPE && !Moonclack.habitat(Moonclack.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==MeltLink.TYPE && !MeltLink.habitat(MeltLink.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==CrystalSoul.TYPE && !CrystalSoul.habitat(CrystalSoul.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==StringFlash.TYPE && !StringFlash.habitat(StringFlash.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==Eraser.TYPE && !Eraser.habitat(Eraser.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==LightExcavator.TYPE && !LightExcavator.habitat(LightExcavator.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==ImitationVessel.TYPE && !ImitationVessel.habitat(ImitationVessel.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==Sightwright.TYPE && !Sightwright.habitat(Sightwright.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==Trifocal.TYPE && !Trifocal.habitat(Trifocal.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==Ironspine.TYPE && !Ironspine.habitat(Ironspine.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==IrisRecord.TYPE && !IrisRecord.habitat(IrisRecord.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==RingworldOrb.TYPE && !RingworldOrb.habitat(RingworldOrb.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==DriftLens.TYPE && !DriftLens.habitat(DriftLens.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==WakeRecord.TYPE && !WakeRecord.habitat(WakeRecord.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==SHATTER && young) return OceanSquid.invite(player,base);
        if (type==BlackMountainFolk.TYPE && !BlackMountainFolk.habitat(BlackMountainFolk.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==Youhai.TYPE && !Youhai.habitat(Youhai.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==Eversleeper.TYPE) {
            if (!Eversleeper.habitat(Eversleeper.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
                return AdminFeather.fail(player,action+"_fail");
            for (var cell:BlockPos.betweenClosed(base.offset(-5,0,-5),base.offset(5,9,5)))
                if (!world.mayInteract(player,cell)) return AdminFeather.fail(player,"protected_fail",cell.toShortString());
        }
        if (type==ColdflameMistbird.TYPE && !ColdflameMistbird.habitat(ColdflameMistbird.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==PrimordialOrigin.TYPE && !PrimordialOrigin.habitat(PrimordialOrigin.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==DarkLantern.TYPE && !DarkLantern.habitat(DarkLantern.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==AlgaRaft.TYPE && !AlgaRaft.clear(world,base)) return AdminFeather.fail(player,"raft_surface");
        if (type==STORM_BELL) {
            base=StormBell.surface(world,base);
            if (base==null) return AdminFeather.fail(player,"bell_space");
        }
        if (type==GreenBeacon.TYPE && !GreenBeacon.clear(world,base)) return AdminFeather.fail(player,"beacon_surface");
        if (type==Noctiluca.TYPE && !Noctiluca.clear(world,base)) return AdminFeather.fail(player,"noctiluca_water");
        if (type==SEA_DISC && water) {
            for (int x=-7;x<=7;x++) for(int z=-7;z<=7;z++) {
                var at=base.offset(x,0,z);
                if (!world.hasChunkAt(at) || !world.isWaterAt(at)) return AdminFeather.fail(player,"disc_space");
            }
        }
        if (type==CliffBubble.TYPE && (CliffBubble.support(world,base)==null
                || !world.getEntitiesOfClass(CliffBubble.class,new net.minecraft.world.phys.AABB(base),Entity::isAlive).isEmpty()))
            return AdminFeather.fail(player,"bubble_wall");
        if (type==MISTJAW) {
            if (!MistjawDrake.habitat(MISTJAW.get(),world,MobSpawnType.COMMAND,base,world.random)) return AdminFeather.fail(player,action+"_fail");
            var drake=MISTJAW.get().create(world);
            if (drake==null) return AdminFeather.fail(player,action+"_fail");
            drake.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            for (var q:net.minecraft.core.BlockPos.betweenClosed(base.offset(-1,0,-1),base.offset(1,1,1)))
                if (!world.mayInteract(player,q)) return AdminFeather.fail(player,"protected_fail",q.toShortString());
            if (!drake.checkSpawnObstruction(world) || !world.addFreshEntity(drake))
                return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==SilkSpider.TYPE && !SilkSpider.habitat(SilkSpider.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==Darkeye.TYPE && !Darkeye.habitat(Darkeye.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==IrrigatorDrake.TYPE && !world.isEmptyBlock(base)) return AdminFeather.fail(player,action+"_fail");
        if (type==WheelfaceBeast.TYPE) {
            if (!WheelfaceBeast.habitat(WheelfaceBeast.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
                return AdminFeather.fail(player,action+"_fail");
            var beast=WheelfaceBeast.TYPE.get().create(world);
            beast.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!beast.checkSpawnObstruction(world)) return AdminFeather.fail(player,action+"_fail");
            var air=WheelfaceBeast.space(beast.position(),beast.yBodyRot,false);
            for (var q:BlockPos.betweenClosed(BlockPos.containing(air.minX,air.minY,air.minZ),BlockPos.containing(air.maxX,air.maxY,air.maxZ)))
                if (!world.mayInteract(player,q)) return AdminFeather.fail(player,"protected_fail",q.toShortString());
            if (!world.addFreshEntity(beast)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==PulseBeast.TYPE) {
            if (!PulseBeast.habitat(PulseBeast.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
                return AdminFeather.fail(player,action+"_fail");
            var beast=PulseBeast.TYPE.get().create(world);
            if (beast==null) return AdminFeather.fail(player,action+"_fail");
            beast.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!beast.checkSpawnObstruction(world)) return AdminFeather.fail(player,action+"_fail");
            var air=beast.room(beast.position(),beast.yBodyRot);
            for (var q:BlockPos.betweenClosed(BlockPos.containing(air.minX,air.minY,air.minZ),BlockPos.containing(air.maxX,air.maxY,air.maxZ)))
                if (!world.mayInteract(player,q)) return AdminFeather.fail(player,"protected_fail",q.toShortString());
            if (!world.addFreshEntity(beast)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==FlutebeakCrane.TYPE) {
            if (!FlutebeakCrane.habitat(FlutebeakCrane.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
                return AdminFeather.fail(player,action+"_fail");
            var beast=FlutebeakCrane.TYPE.get().create(world);
            if (beast==null) return AdminFeather.fail(player,action+"_fail");
            beast.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!beast.checkSpawnObstruction(world)) return AdminFeather.fail(player,action+"_fail");
            var air=FlutebeakCrane.air(beast.position(),beast.getScale());
            for (var q:BlockPos.betweenClosed(BlockPos.containing(air.minX,air.minY,air.minZ),BlockPos.containing(air.maxX,air.maxY,air.maxZ)))
                if (!world.mayInteract(player,q)) return AdminFeather.fail(player,"protected_fail",q.toShortString());
            if (!world.addFreshEntity(beast)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==PorcelainFurBeast.TYPE) {
            if (!PorcelainFurBeast.habitat(PorcelainFurBeast.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
                return AdminFeather.fail(player,action+"_fail");
            var beast=PorcelainFurBeast.TYPE.get().create(world);
            if (beast==null) return AdminFeather.fail(player,action+"_fail");
            beast.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!beast.checkSpawnObstruction(world)) return AdminFeather.fail(player,action+"_fail");
            var air=PorcelainFurBeast.room(beast.position(),beast.yBodyRot,beast.getScale());
            for (var q:BlockPos.betweenClosed(BlockPos.containing(air.minX,air.minY,air.minZ),BlockPos.containing(air.maxX,air.maxY,air.maxZ)))
                if (!world.mayInteract(player,q)) return AdminFeather.fail(player,"protected_fail",q.toShortString());
            if (!world.addFreshEntity(beast)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==WoodlandPlatedBeast.TYPE) {
            if (!WoodlandPlatedBeast.habitat(WoodlandPlatedBeast.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
                return AdminFeather.fail(player,action+"_fail");
            var beast=WoodlandPlatedBeast.TYPE.get().create(world);
            if (beast==null) return AdminFeather.fail(player,action+"_fail");
            beast.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!beast.checkSpawnObstruction(world)) return AdminFeather.fail(player,action+"_fail");
            var air=WoodlandPlatedBeast.room(beast.position(),beast.getScale());
            for (var q:BlockPos.betweenClosed(BlockPos.containing(air.minX,air.minY,air.minZ),BlockPos.containing(air.maxX,air.maxY,air.maxZ)))
                if (!world.mayInteract(player,q)) return AdminFeather.fail(player,"protected_fail",q.toShortString());
            if (!world.addFreshEntity(beast)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==AstralEyestalk.TYPE) {
            if (!AstralEyestalk.habitat(AstralEyestalk.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
                return AdminFeather.fail(player,action+"_fail");
            var beast=AstralEyestalk.TYPE.get().create(world);
            if (beast==null) return AdminFeather.fail(player,action+"_fail");
            beast.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!beast.checkSpawnObstruction(world)) return AdminFeather.fail(player,action+"_fail");
            var air=AstralEyestalk.room(beast.position(),beast.yBodyRot,beast.getScale());
            for (var q:BlockPos.betweenClosed(BlockPos.containing(air.minX,air.minY,air.minZ),BlockPos.containing(air.maxX,air.maxY,air.maxZ)))
                if (!world.mayInteract(player,q)) return AdminFeather.fail(player,"protected_fail",q.toShortString());
            if (!world.addFreshEntity(beast)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==FootmawDrake.TYPE) {
            if (!FootmawDrake.habitat(FootmawDrake.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
                return AdminFeather.fail(player,action+"_fail");
            var beast=FootmawDrake.TYPE.get().create(world);
            if (beast==null) return AdminFeather.fail(player,action+"_fail");
            var spot=FootmawDrake.adminSite(world,base);
            if (spot==null) return AdminFeather.fail(player,action+"_fail");
            beast.moveTo(spot);
            if (!beast.checkSpawnObstruction(world)) return AdminFeather.fail(player,action+"_fail");
            var air=FootmawDrake.room(beast.position(),beast.yBodyRot,beast.getScale(),false);
            for (var q:BlockPos.betweenClosed(BlockPos.containing(air.minX,air.minY,air.minZ),BlockPos.containing(air.maxX,air.maxY,air.maxZ)))
                if (!world.mayInteract(player,q)) return AdminFeather.fail(player,"protected_fail",q.toShortString());
            if (!world.addFreshEntity(beast)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==CENTIPEDE) {
            if (!GiantCentipede.habitat(CENTIPEDE.get(),world,MobSpawnType.COMMAND,base,world.random)) return AdminFeather.fail(player,action+"_fail");
            if (!world.mayInteract(player,base)) return AdminFeather.fail(player,"protected_fail",base.toShortString());
            var beast=CENTIPEDE.get().create(world);
            if (beast==null) return AdminFeather.fail(player,action+"_fail");
            beast.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!beast.checkSpawnObstruction(world)) return AdminFeather.fail(player,action+"_fail");
            var heading=net.minecraft.core.Direction.fromYRot(beast.yBodyRot);
            for (int i=-2;i<=2;i++) {
                var q=base.relative(heading,i);
                if (!world.mayInteract(player,q)) return AdminFeather.fail(player,"protected_fail",q.toShortString());
            }
            if (!world.addFreshEntity(beast)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==AZURE_RUNNER) {
            if (!AzureRunner.habitat(AZURE_RUNNER.get(),world,MobSpawnType.COMMAND,base,world.random)) return AdminFeather.fail(player,action+"_fail");
            if (!world.mayInteract(player,base)) return AdminFeather.fail(player,"protected_fail",base.toShortString());
            var beast=AZURE_RUNNER.get().create(world);
            if (beast==null) return AdminFeather.fail(player,action+"_fail");
            if (young || player.isShiftKeyDown()) beast.juvenile(24000);
            beast.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!beast.checkSpawnObstruction(world)) return AdminFeather.fail(player,action+"_fail");
            if (!world.addFreshEntity(beast)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==HaloDrift.TYPE) {
            if (!HaloDrift.habitat(HaloDrift.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random)) return AdminFeather.fail(player,action+"_fail");
            if (!world.mayInteract(player,base)) return AdminFeather.fail(player,"protected_fail",base.toShortString());
            var halo=HaloDrift.TYPE.get().create(world);
            if (halo==null) return AdminFeather.fail(player,action+"_fail");
            halo.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!halo.checkSpawnObstruction(world) || !world.addFreshEntity(halo)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==IceLittoralGel.TYPE) {
            if (!IceLittoralGel.habitat(IceLittoralGel.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random)) return AdminFeather.fail(player,action+"_fail");
            for (var q:BlockPos.betweenClosed(base.offset(-1,0,-1),base.offset(1,0,1)))
                if (!world.mayInteract(player,q)) return AdminFeather.fail(player,"protected_fail",q.toShortString());
            var gel=IceLittoralGel.TYPE.get().create(world);
            gel.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!world.noCollision(gel,gel.getBoundingBox()) || !world.addFreshEntity(gel)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==HoverSeed.TYPE) {
            if (!HoverSeed.habitat(HoverSeed.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random)) return AdminFeather.fail(player,action+"_fail");
            if (!world.mayInteract(player,base)) return AdminFeather.fail(player,"protected_fail",base.toShortString());
            var sprout=HoverSeed.TYPE.get().create(world);
            sprout.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!world.addFreshEntity(sprout)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==StasisDecomposer.TYPE) {
            if (!StasisDecomposer.habitat(StasisDecomposer.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random)) return AdminFeather.fail(player,action+"_fail");
            if (!world.mayInteract(player,base)) return AdminFeather.fail(player,"protected_fail",base.toShortString());
            if (!world.mayInteract(player,base.above())) return AdminFeather.fail(player,"protected_fail",base.above().toShortString());
            var colony=StasisDecomposer.TYPE.get().create(world);
            if (colony==null) return AdminFeather.fail(player,action+"_fail");
            colony.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!world.addFreshEntity(colony)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==QuasarGel.TYPE) {
            if (!QuasarGel.habitat(QuasarGel.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random)) return AdminFeather.fail(player,action+"_fail");
            for (var cell:net.minecraft.core.BlockPos.betweenClosed(base.offset(-1,0,-1),base.offset(1,1,1)))
                if (!world.mayInteract(player,cell)) return AdminFeather.fail(player,"protected_fail",cell.toShortString());
            var visitor=QuasarGel.TYPE.get().create(world);
            if (visitor==null) return AdminFeather.fail(player,action+"_fail");
            visitor.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!world.addFreshEntity(visitor)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==Vinefolk.TYPE) {
            if (!Vinefolk.habitat(Vinefolk.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random)) return AdminFeather.fail(player,action+"_fail");
            for (var cell:net.minecraft.core.BlockPos.betweenClosed(base.offset(-1,0,-1),base.offset(1,1,1)))
                if (!world.mayInteract(player,cell)) return AdminFeather.fail(player,"protected_fail",cell.toShortString());
            var visitor=Vinefolk.TYPE.get().create(world);
            if (visitor==null) return AdminFeather.fail(player,action+"_fail");
            visitor.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!world.addFreshEntity(visitor)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==Yixing.TYPE) {
            if (!Yixing.habitat(Yixing.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random)) return AdminFeather.fail(player,action+"_fail");
            for (var cell:net.minecraft.core.BlockPos.betweenClosed(base.offset(-1,0,-1),base.offset(1,1,1)))
                if (!world.mayInteract(player,cell)) return AdminFeather.fail(player,"protected_fail",cell.toShortString());
            var visitor=Yixing.TYPE.get().create(world);
            if (visitor==null) return AdminFeather.fail(player,action+"_fail");
            visitor.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!world.addFreshEntity(visitor)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==RefugeLink.TYPE) {
            if (!RefugeLink.habitat(RefugeLink.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random)) return AdminFeather.fail(player,action+"_fail");
            for (var cell:net.minecraft.core.BlockPos.betweenClosed(base.offset(-1,0,-1),base.offset(1,1,1)))
                if (!world.mayInteract(player,cell)) return AdminFeather.fail(player,"protected_fail",cell.toShortString());
            var visitor=RefugeLink.TYPE.get().create(world);
            if (visitor==null) return AdminFeather.fail(player,action+"_fail");
            visitor.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!world.addFreshEntity(visitor)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==CloudFolk.TYPE) {
            if (!CloudFolk.habitat(CloudFolk.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random)) return AdminFeather.fail(player,action+"_fail");
            for (var cell:net.minecraft.core.BlockPos.betweenClosed(base.offset(-1,0,-1),base.offset(1,0,1)))
                if (!world.mayInteract(player,cell)) return AdminFeather.fail(player,"protected_fail",cell.toShortString());
            var visitor=CloudFolk.TYPE.get().create(world);
            if (visitor==null) return AdminFeather.fail(player,action+"_fail");
            visitor.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!world.addFreshEntity(visitor)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==HorizonFolk.TYPE) {
            if (!HorizonFolk.habitat(HorizonFolk.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random)) return AdminFeather.fail(player,action+"_fail");
            if (!world.mayInteract(player,base)) return AdminFeather.fail(player,"protected_fail",base.toShortString());
            var visitor=HorizonFolk.TYPE.get().create(world);
            if (visitor==null) return AdminFeather.fail(player,action+"_fail");
            visitor.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!world.addFreshEntity(visitor)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==Endseer.TYPE) {
            if (!Endseer.habitat(Endseer.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random)) return AdminFeather.fail(player,action+"_fail");
            if (!world.mayInteract(player,base)) return AdminFeather.fail(player,"protected_fail",base.toShortString());
            var visitor=Endseer.TYPE.get().create(world);
            if (visitor==null) return AdminFeather.fail(player,action+"_fail");
            visitor.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!world.addFreshEntity(visitor)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==OceanStarFolk.TYPE) {
            if (!OceanStarFolk.habitat(OceanStarFolk.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random)) return AdminFeather.fail(player,action+"_fail");
            for (var cell:net.minecraft.core.BlockPos.betweenClosed(base.offset(-1,0,-1),base.offset(1,1,1)))
                if (!world.mayInteract(player,cell)) return AdminFeather.fail(player,"protected_fail",cell.toShortString());
            var visitor=OceanStarFolk.TYPE.get().create(world);
            if (visitor==null) return AdminFeather.fail(player,action+"_fail");
            visitor.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!world.addFreshEntity(visitor)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==StarEnvoy.TYPE) {
            if (!StarEnvoy.habitat(StarEnvoy.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random)) return AdminFeather.fail(player,action+"_fail");
            for (var cell:net.minecraft.core.BlockPos.betweenClosed(base.offset(-1,-1,-1),base.offset(1,1,1)))
                if (!world.mayInteract(player,cell)) return AdminFeather.fail(player,"protected_fail",cell.toShortString());
            var visitor=StarEnvoy.TYPE.get().create(world);
            if (visitor==null) return AdminFeather.fail(player,action+"_fail");
            visitor.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!world.addFreshEntity(visitor)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==StarElf.TYPE) {
            if (!StarElf.habitat(StarElf.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random)) return AdminFeather.fail(player,action+"_fail");
            for (var cell:net.minecraft.core.BlockPos.betweenClosed(base.below(),base.above()))
                if (!world.mayInteract(player,cell)) return AdminFeather.fail(player,"protected_fail",cell.toShortString());
            var visitor=StarElf.TYPE.get().create(world);
            if (visitor==null) return AdminFeather.fail(player,action+"_fail");
            visitor.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!world.addFreshEntity(visitor)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==MercuryWing.TYPE) {
            if (!MercuryWing.habitat(MercuryWing.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random)) return AdminFeather.fail(player,action+"_fail");
            if (!world.mayInteract(player,base)) return AdminFeather.fail(player,"protected_fail",base.toShortString());
            var wing=MercuryWing.TYPE.get().create(world);
            if (wing==null) return AdminFeather.fail(player,action+"_fail");
            wing.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!world.noCollision(wing,wing.getBoundingBox()) || !world.addFreshEntity(wing)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==OriginSpore.TYPE) {
            if (!OriginSpore.habitat(OriginSpore.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random)) return AdminFeather.fail(player,action+"_fail");
            if (!world.mayInteract(player,base)) return AdminFeather.fail(player,"protected_fail",base.toShortString());
            var cloud=OriginSpore.TYPE.get().create(world);
            if (cloud==null) return AdminFeather.fail(player,action+"_fail");
            cloud.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!world.noCollision(cloud,cloud.getBoundingBox()) || !world.addFreshEntity(cloud)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==ShimmerMoteColony.TYPE && !ShimmerMoteColony.habitat(ShimmerMoteColony.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random))
            return AdminFeather.fail(player,action+"_fail");
        if (type==SeaGlowSwarm.TYPE && !SeaGlowSwarm.clear(world,base)) return AdminFeather.fail(player,"sea_swarm_clear");
        if (type==BURROW_TRAP) {
            if (!BurrowTrap.habitat(BURROW_TRAP.get(),world,MobSpawnType.COMMAND,base,world.random)) return AdminFeather.fail(player,action+"_fail");
            if (!world.mayInteract(player,base)) return AdminFeather.fail(player,"protected_fail",base.toShortString());
            var beast=BURROW_TRAP.get().create(world);
            if (beast==null) return AdminFeather.fail(player,action+"_fail");
            beast.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!beast.checkSpawnObstruction(world)) return AdminFeather.fail(player,action+"_fail");
            if (!world.addFreshEntity(beast)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==IRONWING) {
            if (!Ironwing.habitat(IRONWING.get(),world,MobSpawnType.COMMAND,base,world.random)) return AdminFeather.fail(player,action+"_fail");
            for(var q:net.minecraft.core.BlockPos.betweenClosed(base.offset(-1,0,-1),base.offset(1,1,1)))
                if (!world.mayInteract(player,q)) return AdminFeather.fail(player,"protected_fail",q.toShortString());
            var beast=IRONWING.get().create(world);
            if (beast==null) return AdminFeather.fail(player,action+"_fail");
            beast.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!beast.checkSpawnObstruction(world)) return AdminFeather.fail(player,action+"_fail");
            if (!world.addFreshEntity(beast)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==PAIRED_ARM) {
            var branch=PairedArm.branch(world,base,true);
            if (branch==null) return AdminFeather.fail(player,action+"_fail");
            if (!world.mayInteract(player,branch) || !world.mayInteract(player,branch.below()))
                return AdminFeather.fail(player,"protected_fail",branch.toShortString());
            var beast=PAIRED_ARM.get().create(world);
            if (beast==null) return AdminFeather.fail(player,action+"_fail");
            beast.attach(branch);
            if (!beast.checkSpawnObstruction(world)) return AdminFeather.fail(player,action+"_fail");
            if (!world.addFreshEntity(beast)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==LIVING_VINE) {
            if (!LivingVine.habitat(LIVING_VINE.get(),world,MobSpawnType.COMMAND,base,world.random)) return AdminFeather.fail(player,action+"_fail");
            boolean hanging=LivingVine.grip(world,base.above());
            for(var q:java.util.List.of(base,hanging?base.above():base.below()))
                if (!world.mayInteract(player,q)) return AdminFeather.fail(player,"protected_fail",q.toShortString());
            var beast=LIVING_VINE.get().create(world);
            if (beast==null) return AdminFeather.fail(player,action+"_fail");
            if (hanging) beast.hang(base.above());
            else beast.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!beast.checkSpawnObstruction(world)) return AdminFeather.fail(player,action+"_fail");
            if (!world.addFreshEntity(beast)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==LURE_INSECT) {
            var point=LureInsect.adminSite(world,base);
            if (point==null) return AdminFeather.fail(player,action+"_fail");
            var box=LURE_INSECT.get().getDimensions().makeBoundingBox(point);
            for(var q:net.minecraft.core.BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ)))
                if (!world.mayInteract(player,q)) return AdminFeather.fail(player,"protected_fail",q.toShortString());
            var beast=LURE_INSECT.get().create(world);
            if (beast==null) return AdminFeather.fail(player,action+"_fail");
            beast.moveTo(point);
            if (!beast.checkSpawnObstruction(world)) return AdminFeather.fail(player,action+"_fail");
            if (!world.addFreshEntity(beast)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==HAND_INSECT) {
            if (!HandInsect.habitat(HAND_INSECT.get(),world,MobSpawnType.COMMAND,base,world.random)) return AdminFeather.fail(player,action+"_fail");
            if (!world.mayInteract(player,base)) return AdminFeather.fail(player,"protected_fail",base.toShortString());
            var point=net.minecraft.world.phys.Vec3.atBottomCenterOf(base);
            var beast=HAND_INSECT.get().create(world);
            if (beast==null) return AdminFeather.fail(player,action+"_fail");
            beast.moveTo(point);
            if (!beast.checkSpawnObstruction(world)) return AdminFeather.fail(player,action+"_fail");
            if (!world.addFreshEntity(beast)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==WhiskerDrake.TYPE) {
            if (!WhiskerDrake.habitat(WhiskerDrake.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random)) return AdminFeather.fail(player,action+"_fail");
            var beast=WhiskerDrake.TYPE.get().create(world);
            if (beast==null) return AdminFeather.fail(player,action+"_fail");
            beast.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!beast.checkSpawnObstruction(world)) return AdminFeather.fail(player,action+"_fail");
            var box=WhiskerDrake.space(beast.position(),beast.yBodyRot,beast.getScale());
            for (var q:BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ)))
                if (!world.mayInteract(player,q)) return AdminFeather.fail(player,"protected_fail",q.toShortString());
            if (!world.addFreshEntity(beast)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==SwellbackWhale.TYPE) {
            if (!water) return AdminFeather.fail(player,action+"_fail");
            for (int offset=0;offset<4 && !world.isWaterAt(base.above(3)) && world.isWaterAt(base.below());offset++) base=base.below();
            var beast=SwellbackWhale.TYPE.get().create(world);
            if (beast==null) return AdminFeather.fail(player,action+"_fail");
            beast.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!beast.checkSpawnObstruction(world)) return AdminFeather.fail(player,action+"_fail");
            for (var box:SwellbackWhale.space(beast.position(),beast.yBodyRot,beast.getScale(),false))
                for (var q:BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ)))
                    if (!world.mayInteract(player,q)) return AdminFeather.fail(player,"protected_fail",q.toShortString());
            if (!world.addFreshEntity(beast)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==RosebandKit.TYPE) {
            if (!RosebandKit.habitat(RosebandKit.TYPE.get(),world,MobSpawnType.COMMAND,base,world.random)) return AdminFeather.fail(player,action+"_fail");
            if (!world.mayInteract(player,base)) return AdminFeather.fail(player,"protected_fail",base.toShortString());
            var beast=RosebandKit.TYPE.get().create(world);
            if (beast==null) return AdminFeather.fail(player,action+"_fail");
            beast.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!beast.checkSpawnObstruction(world) || !world.addFreshEntity(beast)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==GHOSTFIRE && !world.getBlockState(base.below()).isFaceSturdy(world,base.below(),net.minecraft.core.Direction.UP)) return AdminFeather.fail(player,action+"_fail");
        if (type==RAINBOW_DRAKE) return RainbowDrake.admin(player,base)?1:AdminFeather.fail(player,action+"_fail");
        if (type==DRAPE && (DrapeWorm.support(world,base)==null
                || !world.getEntitiesOfClass(DrapeWorm.class,new net.minecraft.world.phys.AABB(base)).isEmpty()))
            return AdminFeather.fail(player,"drape_wall");
        if (type==SPEAR_BEAST) {
            if (!SpearBeast.habitat(SPEAR_BEAST.get(),world,MobSpawnType.COMMAND,base,world.random)) return AdminFeather.fail(player,action+"_fail");
            if (!world.mayInteract(player,base)) return AdminFeather.fail(player,"protected_fail",base.toShortString());
            var beast=SPEAR_BEAST.get().create(world);
            if (beast==null) return AdminFeather.fail(player,action+"_fail");
            beast.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base));
            if (!beast.checkSpawnObstruction(world) || !world.addFreshEntity(beast)) return AdminFeather.fail(player,action+"_fail");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
            return 1;
        }
        if (type==SPIRE && (!LivingSpire.support(world,base)
                || !world.getEntitiesOfClass(LivingSpire.class,new net.minecraft.world.phys.AABB(base)).isEmpty()))
            return AdminFeather.fail(player,"spire_floor");
        if (type==SILKFOOT && !Silkfoot.support(world,base))
            return AdminFeather.fail(player,"silk_anchor");
        if (type==POROUS && (young || player.isShiftKeyDown())) return LongTube.summon(player,base);
        if (type==WHEEL && (!Timewheel.support(world,base)
                || !world.getEntitiesOfClass(Timewheel.class,new net.minecraft.world.phys.AABB(base)).isEmpty()))
            return AdminFeather.fail(player,"wheel_floor");
        if (aquatic(action) && !water) return AdminFeather.fail(player,"aim_water");
        if (!aquatic(action) && !(amphibious && water) && !world.getFluidState(base).isEmpty())
            return AdminFeather.fail(player,"dry_fail",base.toShortString());
        if ((type==EchoBasinWhale.TYPE || type==AncientDrillCrab.TYPE || type==CascadeBarMouth.TYPE || type==PrismaticReefShark.TYPE || type==SiltMimic.TYPE || type==SeaWhorlSwarm.TYPE || type==CavitationEel.TYPE || type==Conetooth.TYPE || type==BLADEFIN || type==WHALE || type==COLONY || type==GEL) && world.isWaterAt(base.below(2))) base=base.below(2);
        if (type==CLOUD || type==STORM || type==HIVE) base=base.above(type==CLOUD?38:type==STORM?32:15);
        if (type==HIVE && !EclipseColony.loaded(world,base))
            return AdminFeather.fail(player,action+"_fail",base.toShortString(),EclipseColony.WIDTH,EclipseColony.WIDTH,EclipseColony.HEIGHT);
        if (type==FRUIT_BUG && player.isShiftKeyDown()) {
            var bug=FRUIT_BUG.get().create(world);
            if (bug==null || !world.hasChunkAt(base) || world.isOutsideBuildHeight(base) || !world.mayInteract(player,base)) return 0;
            bug.hollow();
            bug.moveTo(base,player.getYRot(),0);
            if (!world.noCollision(bug) || !world.addFreshEntity(bug)) return AdminFeather.fail(player,action+"_fail",base.toShortString(),1,1,1);
            return 1;
        }
        boolean small=type==CavernMantisCrab.TYPE && young;
        boolean domestic=type==CavernMantisCrab.TYPE && !small && player.isShiftKeyDown();
        if(type==CavernMantisCrab.TYPE) {
            int top=small?1:domestic?6:9;
            for(int i=0;i<top && !world.isWaterAt(base.above(top)) && world.isWaterAt(base.below());i++) base=base.below();
            if(!CavernMantisCrab.clearWater(world,base,small?1:domestic?4:6,top)) return AdminFeather.fail(player,"cavern_mantis_crab_space");
        }
        var box=type==CavernMantisCrab.TYPE?(small?CavernMantisCrab.SMALL:domestic?CavernMantisCrab.DOMESTIC_SIZE:CavernMantisCrab.WILD)
                .makeBoundingBox(net.minecraft.world.phys.Vec3.atBottomCenterOf(base))
                :type.get().getSpawnAABB(base.getX()+.5,base.getY(),base.getZ()+.5);
        if (type==POROUS) box=CurrentAnimal.extendTube(box);
        boolean giant=type==RUST && player.getOffhandItem().is(get(Ruststone.SHELL));
        if (giant) {
            if (!world.hasChunksAt(base.offset(-3,0,-3),base.offset(3,6,3)))
                return AdminFeather.fail(player,action+"_fail",base.toShortString(),7,7,6);
            box=Ruststone.MASS.makeBoundingBox(base.getX()+.5,base.getY(),base.getZ()+.5);
        }
        var min=BlockPos.containing(box.minX,box.minY,box.minZ);
        var max=BlockPos.containing(Math.nextDown(box.maxX),Math.nextDown(box.maxY),Math.nextDown(box.maxZ));
        for (var p:BlockPos.betweenClosed(min,max)) {
            if ((type==EchoBasinWhale.TYPE || type==AncientDrillCrab.TYPE || type==CascadeBarMouth.TYPE || type==PrismaticReefShark.TYPE || type==SiltMimic.TYPE || type==SeaWhorlSwarm.TYPE || type==CavitationEel.TYPE || type==BLADEFIN || type==Conetooth.TYPE) && (!world.hasChunkAt(p) || !world.isWaterAt(p))) return AdminFeather.fail(player,"fin_space");
            if (world.isOutsideBuildHeight(p)) return AdminFeather.fail(player,"height_fail",max.getY()-min.getY()+1,world.getMaxBuildHeight()-base.getY());
            if (!world.mayInteract(player,p)) return AdminFeather.fail(player,"protected_fail",p.toShortString());
        }
        if (domestic || small) {
            var crab=CavernMantisCrab.TYPE.get().create(world);
            if (crab==null) return 0;
            if(small) crab.juvenile(24000); else crab.domesticForm();
            crab.moveTo(base,player.getYRot(),0);
            if (!world.noCollision(crab) || !world.addFreshEntity(crab)) return AdminFeather.fail(player,"cavern_mantis_crab_space");
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(small?"specimen.miststar.cavern_mantis_crab.2":"specimen.miststar.cavern_mantis_crab.1"),true);
            return 1;
        }
        if (!world.noCollision(box) || (giant ? world.containsAnyLiquid(box) || !Ruststone.summonGiant(world,base)
                : type.get().spawn(world,base,MobSpawnType.COMMAND)==null))
            return AdminFeather.fail(player,action+"_fail",base.toShortString(),max.getX()-min.getX()+1,max.getZ()-min.getZ()+1,max.getY()-min.getY()+1);
        player.displayClientMessage(net.minecraft.network.chat.Component.translatable("admin.miststar."+action),true);
        return 1;
    }

    static void award(Player player, String name) {
        if (player instanceof ServerPlayer server) {
            var entry = server.server.getAdvancements().get(ResourceLocation.fromNamespaceAndPath("miststar","field/"+name));
            if (entry != null) server.getAdvancements().award(entry,"discover");
        }
    }

    private static void nightRoaming(Animal mob, net.minecraft.world.entity.ai.goal.GoalSelector goals, int priority) {
        goals.removeAllGoals(goal -> goal instanceof RandomStrollGoal);
        goals.addGoal(priority,new WaterAvoidingRandomStrollGoal(mob,1) {
            @Override public boolean canUse() { return mob.level().isNight() && super.canUse(); }
            @Override public boolean canContinueToUse() { return mob.level().isNight() && super.canContinueToUse(); }
        });
    }

    static class Sunback extends Cow {
        HerdAlarm alarm;
        @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
            return super.checkSpawnRules(w,reason) || Habitat.localHerd(this,w,reason);
        }
        @Override public boolean isFood(ItemStack stack) { return stack.is(FORAGE); }
        Sunback(EntityType<? extends Sunback> type, Level level) { super(type, level); }
        @Override public int getAmbientSoundInterval() { return 180; }
        @Override protected SoundEvent getAmbientSound() { return WildSound.SUNBACK.sound(); }
        @Override protected SoundEvent getHurtSound(DamageSource source) { return WildSound.SUNBACK_HURT.sound(); }
        @Override protected SoundEvent getDeathSound() { return WildSound.SUNBACK_DEATH.sound(); }

        @Override protected void registerGoals() {
            goalSelector.addGoal(1,alarm=new HerdAlarm(this,1.65,18));
            super.registerGoals();
            goalSelector.addGoal(3,new TemptGoal(this,1.1,stack->stack.is(FORAGE),false));
            goalSelector.addGoal(2,new AvoidEntityGoal<>(this,Ridge.class,
                    other -> other instanceof Ridge hunter && !hunter.isTame(), 8,1.1,1.55,other -> true));
        }
        @Override public Cow getBreedOffspring(ServerLevel level, AgeableMob mate) { return SUN.get().create(level); }
        @Override public InteractionResult mobInteract(Player player, InteractionHand hand) {
            if (!isBaby() && player.getItemInHand(hand).is(Items.BUCKET)) return BeastMilk.fill(player,hand,BeastMilk.SUNBACK);
            return super.mobInteract(player, hand);
        }
    }

    static final class Leafback extends HarvestAnimal.Grazer {
        HerdAlarm alarm;
        @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
            return super.checkSpawnRules(w,reason) || Habitat.localHerd(this,w,reason);
        }
        private static final EntityDataAccessor<Boolean> DOWN=SynchedEntityData.defineId(Leafback.class,EntityDataSerializers.BOOLEAN);
        private int shelterUntil;
        private float previousFold,fold;

        @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
            super.defineSynchedData(data);
            data.define(DOWN,false);
        }

        boolean sheltered() { return entityData.get(DOWN); }
        float fold(float partial) { return net.minecraft.util.Mth.lerp(partial,previousFold,fold); }

        @Override public void tick() {
            super.tick();
            // 收颈时两端按同一速度过渡，受击部位随头部移动。
            previousFold=fold;
            fold=net.minecraft.util.Mth.approach(fold,sheltered()?1:0,.075f);
        }

        void shelter(cn.miststar.weather.WeatherSample sample) {
            if (sample.get(cn.miststar.weather.WeatherKind.TORNADO)>0) shelterUntil=tickCount+60;
            entityData.set(DOWN,tickCount<shelterUntil);
            if (sheltered()) getNavigation().stop();
        }

        @Override public boolean isFood(ItemStack stack) { return stack.is(FORAGE); }
        @Override protected void registerGoals() {
            goalSelector.addGoal(1,alarm=new HerdAlarm(this,1.32,14));
            super.registerGoals();
            goalSelector.addGoal(1,new Goal() {
                { setFlags(java.util.EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP)); }
                @Override public boolean canUse() { return sheltered(); }
            });
            goalSelector.addGoal(2,new AvoidEntityGoal<>(this,TripodMantid.class,9,1.12,1.35) {
                @Override public boolean canUse() { return TripodMantid.wild(Leafback.this) && !isOnFire() && super.canUse() && toAvoid.hunting(); }
                @Override public boolean canContinueToUse() { return !isOnFire() && toAvoid!=null && toAvoid.hunting() && super.canContinueToUse(); }
            });
            goalSelector.addGoal(3,new TemptGoal(this,1.1,stack->stack.is(FORAGE),false));
        }
        private TripodMantid attacker;
        private int charge;
        private net.minecraft.world.phys.Vec3 bearing;
        void backFire(TripodMantid hunter) {
            attacker=hunter;
            charge=32;
            bearing=hunter.position().subtract(position()).multiply(1,0,1).normalize();
            igniteForSeconds(14);
            // 背火来自点燃而非一次直接伤害，被点燃者回撞，其余叶衣龙才离开
            if (alarm!=null && isEffectiveAi()) alarm.warn(hunter.position());
        }
        @Override protected void customServerAiStep() {
            super.customServerAiStep();
            if (!onGround() || isInWater() || isOnFire() || hurtTime>0) {
                shelterUntil=0;
                entityData.set(DOWN,false);
            } else if ((tickCount+getId())%20==0) {
                shelter(LocalWeather.at((ServerLevel)level(),blockPosition()));
            }
            if (attacker==null) return;
            if (!isOnFire() || isInWaterRainOrBubble() || !TripodMantid.wild(this)) {
                attacker=null;
                return;
            }
            if (charge>0) {
                if (charge-- > 14 && !horizontalCollision) {
                    getNavigation().stop();
                    setDeltaMovement(bearing.x*.36,getDeltaMovement().y,bearing.z*.36);
                }
                if (charge%6==0) {
                    for (var bug:level().getEntitiesOfClass(TripodMantid.class,getBoundingBox().inflate(.55),
                            e->e.isAlive() && !e.hasCustomName() && !e.isLeashed())) {
                        if (!hasLineOfSight(bug)) continue;
                        bug.hurt(damageSources().mobAttack(this),6);
                        bug.knockback(1.05,getX()-bug.getX(),getZ()-bug.getZ());
                    }
                }
            }
            if (tickCount%20==0) {
                ((ServerLevel)level()).sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE,
                        getX(),getY()+getBbHeight(),getZ(),5,.48,.15,.48,.028);
                if (attacker.isAlive() && attacker.level()==level() && distanceToSqr(attacker)<32*32)
                    hurt(damageSources().mobAttack(attacker),2);
                else attacker=null;
            }
        }
        Leafback(EntityType<? extends Leafback> type, Level level) { super(type,level,HarvestAnimal.CAPS); }
        @Override public int getAmbientSoundInterval() { return 240; }
        @Override protected SoundEvent getAmbientSound() { return sheltered()?null:WildSound.LEAFBACK.sound(); }
        @Override protected SoundEvent getHurtSound(DamageSource source) { return WildSound.LEAFBACK_HURT.sound(); }
        @Override protected SoundEvent getDeathSound() { return WildSound.LEAFBACK_DEATH.sound(); }

        @Override public Sheep getBreedOffspring(ServerLevel level, AgeableMob mate) {
            var child=LEAF.get().create(level);
            if (child!=null) child.setPersistenceRequired();
            return child;
        }
        @Override public net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> getDefaultLootTable() {
            return getType().getDefaultLootTable();
        }
        @Override public java.util.List<ItemStack> onSheared(Player player, ItemStack tool, Level level, BlockPos pos) {
            if (level.isClientSide || !readyForShearing()) return java.util.List.of();
            harvested();
            playSound(SoundEvents.MOOSHROOM_SHEAR);
            return java.util.List.of(new ItemStack(get("bubble_cap"),5));
        }
        @Override public void shear(net.minecraft.sounds.SoundSource source) {
            onSheared(null, ItemStack.EMPTY, level(), blockPosition()).forEach(stack -> spawnAtLocation(stack));
        }
        @Override public InteractionResult mobInteract(Player player, InteractionHand hand) {
            var held = player.getItemInHand(hand);
            if (held.is(Items.BOWL) && readyForShearing()) {
                if (!level().isClientSide) {
                    harvested();
                    player.setItemInHand(hand, ItemUtils.createFilledResult(held, player, new ItemStack(Items.MUSHROOM_STEW)));
                    playSound(SoundEvents.MOOSHROOM_MILK);
                    award(player,"soup");
                }
                return InteractionResult.sidedSuccess(level().isClientSide);
            }
            if (held.getItem() instanceof DyeItem) return InteractionResult.PASS;
            return super.mobInteract(player, hand);
        }
    }

    static final class Stonehide extends Pig {
        private static final EntityDataAccessor<Integer> WEAR=SynchedEntityData.defineId(Stonehide.class,EntityDataSerializers.INT);
        StonehideMolt molt;
        private float before,current;
        @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
            super.defineSynchedData(data);
            data.define(WEAR,0);
        }
        void moltPose(int phase) { entityData.set(WEAR,phase); }
        int moltPose() { return entityData.get(WEAR); }
        float coat(float partial) { return net.minecraft.util.Mth.lerp(partial,before,current); }
        @Override public void tick() {
            super.tick();
            if (level().isClientSide) {
                float target=moltPose();
                before=current;
                if (target==0 || target*current<=0 || Math.abs(target-current)>9) before=current=target;
                else current=net.minecraft.util.Mth.approach(current,target,1);
            } else if (molt!=null && isAlive()) molt.recover();
        }
        @Override public void addAdditionalSaveData(CompoundTag tag) {
            super.addAdditionalSaveData(tag);
            if (molt!=null) molt.save(tag);
        }
        @Override public void readAdditionalSaveData(CompoundTag tag) {
            super.readAdditionalSaveData(tag);
            if (molt!=null) molt.load(tag);
        }
        void previewMolt(int form,int frame) {
            if (!isAddedToLevel()) before=current=form==1?1+Math.floorMod(frame,100):form==2?-145:0;
        }
        Stonehide(EntityType<? extends Stonehide> type, Level level) { super(type, level); }
        @Override public void travel(Vec3 input) {
            if (!ShellCombat.travel(this)) super.travel(input);
        }
        @Override public boolean doHurtTarget(Entity target) {
            return !ShellCombat.busy(this) && super.doHurtTarget(target);
        }
        @Override public int getAmbientSoundInterval() { return 180; }
        @Override protected SoundEvent getAmbientSound() { return WildSound.STONEHIDE.sound(); }
        @Override protected SoundEvent getHurtSound(DamageSource source) { return WildSound.STONEHIDE_HURT.sound(); }
        @Override protected SoundEvent getDeathSound() { return WildSound.STONEHIDE_DEATH.sound(); }

        @Override protected void registerGoals() {
            super.registerGoals();
            goalSelector.removeAllGoals(goal -> goal instanceof PanicGoal || goal instanceof TemptGoal);
            goalSelector.addGoal(3,new TemptGoal(this,1.2,this::isFood,false));
            goalSelector.addGoal(1,new PanicGoal(this,1.4) {
                @Override public boolean canUse() { return (isBaby() || isOnFire()) && super.canUse(); }
            });
            targetSelector.addGoal(1,new HurtByTargetGoal(this) {
                @Override public boolean canUse() {
                    return !isBaby() && !isVehicle() && !isSaddled() && super.canUse();
                }
                @Override public boolean canContinueToUse() {
                    var foe = getTarget();
                    return foe != null && !isSaddled() && distanceToSqr(foe) < 100
                            && tickCount-getLastHurtByMobTimestamp() < 160 && super.canContinueToUse();
                }
            });
            goalSelector.addGoal(2,new MeleeAttackGoal(this,1.25,false));
            goalSelector.addGoal(4,molt=new StonehideMolt(this));
        }
        @Override public net.minecraft.world.entity.LivingEntity getControllingPassenger() {
            if (isSaddled() && getFirstPassenger() instanceof Player rider && rider.isHolding(get("bubble_cap")))
                return rider;
            return null;
        }
        @Override public Pig getBreedOffspring(ServerLevel level, AgeableMob mate) { return BOAR.get().create(level); }
        @Override public boolean isFood(ItemStack food) { return food.is(get("bubble_cap")); }
    }

    static final class Bellhart extends Sheep {
        private static final EntityDataAccessor<Boolean> DIM=SynchedEntityData.defineId(Bellhart.class,EntityDataSerializers.BOOLEAN);
        HerdAlarm alarm;

        @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
            super.defineSynchedData(builder);
            builder.define(DIM,false);
        }

        boolean dimmed() { return entityData.get(DIM); }

        void watch() {
            if (alarm.alert() || isLeashed() || hasCustomName() || isPersistenceRequired() || isInLove()) return;
            var approaching=EcologyLink.nearest(this,Player.class,8,p->!p.isSpectator() && !p.isCreative()
                    && !p.isShiftKeyDown() && !p.isHolding(this::isFood));
            if (approaching!=null) alarm.startle(approaching.position(),48);
        }

        @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
            return super.checkSpawnRules(w,reason) || Habitat.localHerd(this,w,reason);
        }
        static boolean habitat(EntityType<? extends Bellhart> type,net.minecraft.world.level.LevelAccessor level,
                               MobSpawnType reason,BlockPos pos,net.minecraft.util.RandomSource random) {
            return Animal.checkAnimalSpawnRules(type,level,reason,pos,random)
                    || (level.getBlockState(pos.below()).is(Shore.block("indigo_mat_soil"))
                        || Habitat.barrensGround(level,pos)
                        || level.getBiome(pos).is(DragonVolcano.BIOME) && level.getBlockState(pos.below()).isFaceSturdy(level,pos.below(),net.minecraft.core.Direction.UP))
                        && isBrightEnoughToSpawn(level,pos);
        }

        @Override public boolean isFood(ItemStack stack) { return stack.is(FORAGE); }
        Bellhart(EntityType<? extends Bellhart> type, Level level) { super(type,level); }
        @Override public InteractionResult mobInteract(Player player, InteractionHand hand) {
            if (!isBaby() && player.getItemInHand(hand).is(Items.BUCKET)) return BeastMilk.fill(player,hand,BeastMilk.BELLHART);
            if (!isBaby() && isSheared() && player.getItemInHand(hand).is(Items.SHEARS))
                HarvestAnimal.notice(player,"message.miststar.harvest.animal.down");
            return super.mobInteract(player,hand);
        }
        @Override public int getAmbientSoundInterval() { return 240; }
        @Override public void aiStep() {
            super.aiStep();
            if (!level().isClientSide && alarm!=null && dimmed()!=alarm.alert()) entityData.set(DIM,alarm.alert());
            if ((tickCount+getId())%80==0 && level() instanceof ServerLevel w) ShimmerMoteColony.dusk(w,this);
        }
        @Override protected SoundEvent getAmbientSound() { return level().isNight() ? WildSound.BELLHART.sound() : null; }
        @Override protected SoundEvent getHurtSound(DamageSource source) { return WildSound.BELLHART_HURT.sound(); }
        @Override protected SoundEvent getDeathSound() { return WildSound.BELLHART_DEATH.sound(); }

        @Override protected void registerGoals() {
            goalSelector.addGoal(1,alarm=new HerdAlarm(this,1.8,12));
            super.registerGoals();
            goalSelector.removeAllGoals(goal->goal instanceof EatBlockGoal);
            goalSelector.addGoal(5,new HarvestAnimal.BellhartGrazing(this));
            goalSelector.addGoal(3,new TemptGoal(this,1.1,stack->stack.is(FORAGE),false));
            nightRoaming(this,goalSelector,6);
            goalSelector.addGoal(7,new LookAtPlayerGoal(this,Player.class,10,.12F));
        }
        @Override public Sheep getBreedOffspring(ServerLevel level, AgeableMob mate) {
            var child = DEER.get().create(level);
            child.setColor(super.getBreedOffspring(level,mate).getColor());
            return child;
        }
        @Override public net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> getDefaultLootTable() {
            return isSheared() ? getType().getDefaultLootTable() : net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.LOOT_TABLE,
                    ResourceLocation.fromNamespaceAndPath("miststar","entities/bellhart/"+getColor().getName()));
        }
    }

    static final class Auk extends Chicken implements HarvestAnimal.Target {
        @Override public int harvestRemaining(Vec3 hit) { return isBaby() || isChickenJockey()?0:eggTime; }

        final FishSnatch snatch = new FishSnatch();
        private int flight;
        @Override public boolean isFood(ItemStack stack) { return stack.is(AUK_FOOD) && (!PlanetEcology.nativeWorld(level()) || nativeFood(stack)); }
        @Override protected void registerGoals() {
            super.registerGoals();
            goalSelector.addGoal(3,new TemptGoal(this,1.1,this::isFood,false));
        }
        Auk(EntityType<? extends Auk> type, Level level) {
            super(type,level);
            eggTime=HarvestAnimal.AUK_EGG.duration(random);
        }
        @Override public int getAmbientSoundInterval() { return 180; }
        @Override protected SoundEvent getAmbientSound() { return WildSound.WHITE_AUK.sound(); }
        @Override protected SoundEvent getHurtSound(DamageSource source) { return WildSound.WHITE_AUK_HURT.sound(); }
        @Override protected SoundEvent getDeathSound() { return WildSound.WHITE_AUK_DEATH.sound(); }

        @Override public Chicken getBreedOffspring(ServerLevel level, AgeableMob mate) { return AUK.get().create(level); }
        @Override public ItemEntity spawnAtLocation(ItemLike drop) {
            return super.spawnAtLocation(drop == Items.EGG ? get("auk_egg") : drop);
        }
        private static final EntityDataAccessor<Boolean> JET =
                SynchedEntityData.defineId(Auk.class,EntityDataSerializers.BOOLEAN);
        private int fuel = 2;
        private Roost haven;
        private int refillTicks;
        private java.util.UUID colonyId;
        private double orbit;
        private int slot;

        void circle(Roost island,double phase,int index) {
            colonyId=island.getUUID();
            orbit=phase;
            slot=index;
        }

        private boolean patrol(ServerLevel world) {
            if (colonyId==null || jetting() || hurtTime>0 || flight>0 || fuel<2) return false;
            if (!(world.getEntity(colonyId) instanceof Roost island) || !island.isAlive()
                    || distanceToSqr(island)>48*48) return false;
            orbit+=.013+slot*.001;
            double radius=23+slot*1.3;
            var goal=island.deck().add(radius*Math.cos(orbit),7.4+slot*.6+.55*Math.sin(orbit*2),radius*Math.sin(orbit));
            var motion=goal.subtract(position()).scale(.32);
            if (motion.lengthSqr()>.25) motion=motion.normalize().scale(.5);
            if (!clear(motion)) return false;
            getNavigation().stop();
            faceFlight(motion);
            setDeltaMovement(motion);
            hasImpulse=true;
            if (tickCount>200 && recovery==0 && random.nextInt(1800)==0) takeOff(true);
            return true;
        }

        boolean replenish() {
            if (fuel>=2 || ++refillTicks<30) return false;
            refillTicks=0;
            fuel=2;
            recovery=0;
            haven=null;
            return true;
        }

        private void faceFlight(Vec3 course) {
            if (course.horizontalDistanceSqr()<1.0e-5) return;
            setYRot((float)Math.toDegrees(Math.atan2(-course.x,course.z)));
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
        }

        private boolean returnHome(ServerLevel world) {
            if (fuel>=2 || hurtTime>0 || jetting()) return false;
            if (haven!=null && (!haven.isAlive() || haven.level()!=world || distanceToSqr(haven)>80*80)) {
                haven=null;
                refillTicks=0;
            }
            if (haven==null && (tickCount+getId())%20==0) {
                double best=64*64;
                for (var candidate : world.getEntitiesOfClass(Roost.class,getBoundingBox().inflate(64,22,64))) {
                    double d=distanceToSqr(candidate);
                    if (candidate.isAlive() && d<best && hasLineOfSight(candidate)) {
                        best=d;
                        haven=candidate;
                    }
                }
            }
            if (haven==null) return false;
            var delta=haven.deck().subtract(position());
            // Orient during the initial climb, then hold the last heading over the tube.
            if (delta.horizontalDistanceSqr()>.04) faceFlight(delta);
            getNavigation().stop();
            flight=0;
            if (delta.horizontalDistanceSqr()<.36 && Math.abs(delta.y)<.21) {
                setDeltaMovement(delta.scale(.4));
                haven.supply(this);
            } else {
                refillTicks=0;
                double y = delta.y + (delta.horizontalDistanceSqr()>4 ? 6.8 : 0);
                var horizontal = delta.y>.2 && delta.horizontalDistanceSqr()>4
                        ? Vec3.ZERO : delta.multiply(1,0,1).normalize().scale(Math.min(.56,delta.horizontalDistance()*.28));
                setDeltaMovement(horizontal.add(0,Math.clamp(y*.36,-.36,.48),0));
            }
            hasImpulse=true;
            return true;
        }

        private void ignite() {
            fuel--;
            recovery=160;
            thrust=10;
            entityData.set(JET,true);
            playSound(WildSound.JET.sound(),1.2F,1);
        }

        void takeOff(boolean tryJet) {
            if (isBaby() || isLeashed() || isPassenger() || isNoAi() || jetting() || !isAlive()) return;
            heading=Vec3.directionFromRotation(0,getYRot());
            flight=36+random.nextInt(45);
            if (tryJet && fuel>1 && recovery==0 && clear(heading.scale(4).add(0,.65,0))) ignite();
            setDeltaMovement(heading.scale(jetting() ? 1.1 : .37).add(0,.37,0));
            hasImpulse=true;
        }
        private int recovery;
        private int thrust;
        private Vec3 heading = Vec3.ZERO;

        @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
            super.defineSynchedData(builder);
            builder.define(JET,false);
        }
        boolean jetting() { return entityData.get(JET); }

        @Override public void addAdditionalSaveData(CompoundTag tag) {
            super.addAdditionalSaveData(tag);
            if (colonyId!=null) {
                tag.putUUID("AukColony",colonyId);
                tag.putDouble("AukOrbit",orbit);
                tag.putInt("AukSlot",slot);
            }
            tag.putInt("AukFuel",fuel);
            tag.putInt("AukRecovery",recovery);
        }
        @Override public void readAdditionalSaveData(CompoundTag tag) {
            super.readAdditionalSaveData(tag);
            colonyId=tag.hasUUID("AukColony") ? tag.getUUID("AukColony") : null;
            orbit=tag.getDouble("AukOrbit");
            slot=Math.clamp(tag.getInt("AukSlot"),0,2);
            if (tag.contains("AukFuel")) fuel = Math.clamp(tag.getInt("AukFuel"),0,2);
            recovery = Math.clamp(tag.getInt("AukRecovery"),0,160);
        }

        @Override public boolean hurt(DamageSource source,float amount) {
            if (!super.hurt(source,amount)) return false;
            if (level() instanceof ServerLevel && isAlive() && source.getEntity() instanceof LivingEntity foe
                    && foe!=this && !isBaby() && !isPassenger() && !isLeashed() && !isNoAi() && !jetting()) {
                heading = position().subtract(foe.position()).multiply(1,0,1).normalize();
                if (heading.lengthSqr()<.01) heading = Vec3.directionFromRotation(0,getYRot());
                flight = 42;
                if (fuel>0 && recovery==0 && clear(heading.scale(1.5).add(0,.35,0))) {
                    ignite();
                }
                setDeltaMovement(heading.scale(jetting() ? 1.1 : .42).add(0,.36,0));
                hasImpulse=true;
            }
            return true;
        }

        private boolean clear(Vec3 motion) {
            var path = getBoundingBox().expandTowards(motion);
            return level().hasChunkAt(BlockPos.containing(position().add(motion))) && level().noCollision(this,path);
        }

        private void stopJet() {
            thrust=0;
            entityData.set(JET,false);
        }

        @Override public void travel(Vec3 input) {
            if (level().isClientSide || !SeaFishing.busy(this)) super.travel(input);
        }

        @Override public void aiStep() {
            int previousEggTime=eggTime;
            super.aiStep();
            if (!(level() instanceof ServerLevel world)) return;
            if (eggTime>previousEggTime) eggTime=HarvestAnimal.AUK_EGG.duration(random);
            if (!level().isClientSide && SeaFishing.busy(this)) return;
            if (recovery>0) recovery--;
            if (!isAlive() || isBaby() || isPassenger() || isLeashed() || isNoAi()) {
                if (jetting()) stopJet();
                flight=0;
                return;
            }
            Vec3 dive = snatch.approach(this);
            if (dive != null) {
                getNavigation().stop();
                faceFlight(dive);
                setDeltaMovement(dive);
                hasImpulse=true;
                return;
            }
            if (returnHome(world) || patrol(world)) return;
            if (jetting()) {
                double speed = Math.min(2.4,1.3+(10-thrust)*.38);
                var motion = heading.scale(speed).add(0,.115,0);
                if (horizontalCollision || !clear(motion)) {
                    stopJet();
                    flight=0;
                    setDeltaMovement(Vec3.ZERO);
                    return;
                }
                getNavigation().stop();
                faceFlight(heading);
                setDeltaMovement(motion);
                hasImpulse=true;
                for (double side : new double[]{-.43,.43}) {
                    var exhaust = position().add(heading.z*side,.35,-heading.x*side).subtract(heading.scale(.24));
                    world.sendParticles(ParticleTypes.SMALL_FLAME,exhaust.x,exhaust.y,exhaust.z,1,.02,.02,.02,0);
                    world.sendParticles(ParticleTypes.CLOUD,exhaust.x,exhaust.y,exhaust.z,0,-heading.x,0,-heading.z,.16);
                }
                if (--thrust==0) stopJet();
            } else if (flight>0) {
                flight--;
                if (horizontalCollision || onGround()) flight=0;
                else {
                    var glide = getDeltaMovement().multiply(1,0,1);
                    double speed = Math.max(.27,glide.length()*.82);
                    setDeltaMovement(glide.normalize().scale(speed).add(0,
                            Math.max(getDeltaMovement().y,.023*Math.sin(flight*.29)),0));
                }
            } else if (hurtTime==0 && (onGround() || isInWater()) && random.nextInt(180)==0) {
                takeOff(random.nextInt(8)==0);
            }
        }
    }

    static final class Volt extends Horse {
        @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
            return super.checkSpawnRules(w,reason) || Habitat.localHerd(this,w,reason);
        }
        Volt(EntityType<? extends Volt> type, Level level) { super(type, level); }
        @Override public int getAmbientSoundInterval() { return 180; }
        @Override protected SoundEvent getAmbientSound() { return isTamed() ? WildSound.VOLT_RUNNER.sound() : null; }
        @Override protected SoundEvent getHurtSound(DamageSource source) { return WildSound.VOLT_RUNNER_HURT.sound(); }
        @Override protected SoundEvent getDeathSound() { return WildSound.VOLT_RUNNER_DEATH.sound(); }

        private LivingEntity attacker;
        private Volt ally;
        private int guard, recharge;
        private int chargeTicks;
        private LivingEntity chargeTarget;
        private java.util.List<Volt> conductors;
        private boolean lead;
        boolean defending() { return guard>0; }

        private int cooldown;
        private int fleeTicks;
        private net.minecraft.world.phys.Vec3 danger;

        @Override protected void registerGoals() {
            super.registerGoals();
            goalSelector.addGoal(0,new Goal() {
                { setFlags(java.util.EnumSet.of(Flag.MOVE,Flag.LOOK)); }
                @Override public boolean canUse() { return defending(); }
                @Override public boolean requiresUpdateEveryTick() { return true; }
                @Override public void tick() {
                    if (!defending()) return;
                    getLookControl().setLookAt(attacker,40,40);
                    if (distanceToSqr(attacker)>25 || distanceToSqr(ally)>36) getNavigation().moveTo(attacker,1.15);
                    else getNavigation().stop();
                }
                @Override public void stop() { getNavigation().stop(); }
            });
            goalSelector.addGoal(0,new Goal() {
                { setFlags(java.util.EnumSet.of(Flag.MOVE)); }
                @Override public boolean canUse() { return fleeTicks > 0 && !isVehicle() && !isLeashed(); }
                @Override public boolean requiresUpdateEveryTick() { return true; }
                @Override public void tick() {
                    if (!getNavigation().isDone() && fleeTicks%10!=0) return;
                    var dest = net.minecraft.world.entity.ai.util.DefaultRandomPos.getPosAway(Volt.this,9,4,danger);
                    if (dest != null) getNavigation().moveTo(dest.x,dest.y,dest.z,1.55);
                }
                @Override public void stop() { getNavigation().stop(); }
            });
        }

        private void breakPair() {
            if (guardingWith!=null) {
                if (guardingWith.partner==this) guardingWith.breakPair();
                guardingWith=null;
            }
            if (partner!=null && partner.guardingWith==this) partner.guardingWith=null;
            warning=0;
            intruder=null;
            partner=null;
        }

        void herdDefense(ServerLevel world, LivingEntity foe) {
            if (!wildAdult() || recharge>0 || !opponent(foe) || foe instanceof LanxingNpc
                    || distanceToSqr(foe)>324 || !hasLineOfSight(foe)) return;
            var herd=EcologyLink.nearby(this,Volt.class,10,v->v.wildAdult() && v.recharge==0 && v.hasLineOfSight(foe),5);
            if (herd.isEmpty()) return;
            breakPair();
            for (var mate:herd) mate.breakPair();
            charge(herd,foe);
        }

        private void charge(java.util.List<Volt> herd,LivingEntity foe) {
            if (recharge>0) return;
            conductors=herd;
            chargeTarget=foe;
            chargeTicks=15;
            recharge=55;
            cooldown=215;
            for (var mate:herd) {
                mate.recharge=55;
                mate.cooldown=215;
            }
            ElectricCombat.warn(this,getEyePosition(),chargeTicks);
        }

        private void pulse(ServerLevel world) {
            if (--chargeTicks>0) {
                ElectricCombat.warn(this,getEyePosition(),chargeTicks);
                for (var mate:conductors) if (mate.wildAdult() && mate.level()==world)
                    ElectricCombat.warn(mate,mate.getEyePosition(),chargeTicks);
                return;
            }
            // 出手前重新核对同伴、距离和遮挡，整群只结算一次
            var foe=chargeTarget;
            var herd=conductors;
            chargeTarget=null;
            conductors=null;
            if (!wildAdult() || !opponent(foe) || hasEffect(Conditions.shock())
                    || distanceToSqr(foe)>324 || !hasLineOfSight(foe)) return;
            boolean paired=false;
            for (var mate:herd) if (mate.wildAdult() && mate.level()==world && distanceToSqr(mate)<=100
                    && !mate.hasEffect(Conditions.shock()) && mate.hasLineOfSight(foe)) {
                paired=true;
                mate.arc(world,foe);
            }
            if (!paired) return;
            arc(world,foe);
            if (ElectricCombat.strike(this,foe,damageSources().mobAttack(this),foe instanceof MistjawDrake?36:3,35)) {
                if (foe instanceof PlainsHunter hunter) hunter.shocked();
                foe.knockback(.85,getX()-foe.getX(),getZ()-foe.getZ());
            }
        }

        private void arc(ServerLevel world, LivingEntity foe) {
            var from=getEyePosition();
            var delta=foe.getBoundingBox().getCenter().subtract(from);
            for (int i=0;i<12;i++) {
                var at=from.add(delta.scale(i/12.0));
                world.sendParticles(ParticleTypes.ELECTRIC_SPARK,at.x,at.y,at.z,2,.06,.06,.06,.01);
            }
        }

        private void discharge(ServerLevel world, Volt other, LivingEntity foe) {
            if (DayNightEcology.active(world)) {
                charge(java.util.List.of(other),foe);
                return;
            }
            cooldown=other.cooldown=200;
            recharge=other.recharge=40;
            arc(world,foe);
            other.arc(world,foe);
            playSound(WildSound.SHOCK.sound(),1,1);
            world.sendParticles(ParticleTypes.ELECTRIC_SPARK,foe.getX(),foe.getY(.55),
                    foe.getZ(),20,.45,.45,.45,.07);
            if (foe.hurt(damageSources().mobAttack(this),foe instanceof MistjawDrake ? 36 : 3)) {
                Conditions.shock(foe,this,35);
                if (foe instanceof PlainsHunter hunter) hunter.shocked();
            }
        }

        private void flee(LivingEntity foe) {
            if (isVehicle() || isLeashed() || isNoAi()) return;
            danger=foe.position();
            fleeTicks=60;
            getNavigation().stop();
            var away = position().subtract(danger).multiply(1,0,1).normalize();
            if (away.lengthSqr()<.01) away = getLookAngle().multiply(1,0,1).normalize();
            setDeltaMovement(away.scale(.55).add(0,onGround() ? .22 : getDeltaMovement().y,0));
            hasImpulse=true;
        }

        private boolean wildAdult() {
            return isAlive() && !isBaby() && !isTamed() && !isVehicle() && !isLeashed() && !isNoAi() && !isInWater();
        }

        private void standWith(Volt other,LivingEntity foe,boolean leader) {
            breakPair();
            fleeTicks=0;
            getNavigation().stop();
            ally=other;
            attacker=foe;
            lead=leader;
            guard=110;
        }

        private void endGuard() {
            guard=0;
            ally=null;
            attacker=null;
            getNavigation().stop();
        }

        private boolean opponent(LivingEntity foe) {
            if (!foe.isAlive() || foe.level()!=level() || foe instanceof Volt || isAlliedTo(foe)) return false;
            return !(foe instanceof Player player) || !player.isCreative() && !player.isSpectator()
                    && level().getDifficulty()!=net.minecraft.world.Difficulty.PEACEFUL;
        }

        private Volt nearby(ServerLevel world,LivingEntity foe) {
            Volt best=null;
            double score=Double.POSITIVE_INFINITY;
            for (var v:world.getEntitiesOfClass(Volt.class,getBoundingBox().inflate(8))) {
                double d=distanceToSqr(v);
                boolean regroup=defending() && v.defending() && v.attacker==foe;
                if (v==this || !v.wildAdult() || d>(regroup?64:36)) continue;
                // 优先选择能够看清袭击者且已经蓄好电的同伴
                if (v.distanceToSqr(foe)>49 || !v.hasLineOfSight(foe)) d+=100;
                if (v.recharge>0) d+=50;
                if (d<score) {
                    best=v;
                    score=d;
                }
            }
            return best;
        }

        private void counter(ServerLevel world) {
            if (recharge>0 || ally.recharge>0 || distanceToSqr(ally)>36 || distanceToSqr(attacker)>25
                    || ally.distanceToSqr(attacker)>49 || !hasLineOfSight(attacker) || !ally.hasLineOfSight(attacker)) return;
            discharge(world,ally,attacker);
            lead=false;
        }

        private void defend(ServerLevel world) {
            if (!wildAdult() || !opponent(attacker) || distanceToSqr(attacker)>256 || --guard==0) {
                endGuard();
                return;
            }
            // 击退可以暂时拉开队形，八格外才解散，实际放电仍限六格
            if (!ally.wildAdult() || ally.level()!=level() || distanceToSqr(ally)>64) {
                var other=nearby(world,attacker);
                if (other==null) {
                    var foe=attacker;
                    endGuard();
                    flee(foe);
                    return;
                }
                ally=other;
                if (!other.defending()) other.standWith(this,attacker,false);
            }
            if (lead) counter(world);
        }

        @Override public boolean hurt(DamageSource source, float amount) {
            if (!super.hurt(source,amount)) return false;
            if (!(level() instanceof ServerLevel world) || !isAlive()
                    || !(source.getEntity() instanceof LivingEntity foe) || foe==this) return true;
            breakPair();
            if (DayNightEcology.active(world)) herdDefense(world,foe);
            if (wildAdult() && opponent(foe)) {
                var mate=nearby(world,foe);
                if (mate!=null) {
                    standWith(mate,foe,true);
                    mate.standWith(this,foe,false);
                    counter(world);
                    return true;
                }
            }
            if (!defending()) flee(foe);
            return true;
        }

        private int warning;
        private Volt guardingWith;
        private Player intruder;
        private Volt partner;

        @Override protected void playStepSound(BlockPos pos, BlockState state) {
            if (!state.liquid()) playSound(WildSound.HOOVES.sound(),.24F,.92F+random.nextFloat()*.16F);
        }

        boolean ready() {
            return wildAdult() && cooldown==0 && fleeTicks==0 && !defending();
        }

        boolean threatened(Player player) {
            return player.isAlive() && player.level()==level() && !player.isCreative() && !player.isSpectator()
                    && !player.isShiftKeyDown() && !player.isPassenger() && hasLineOfSight(player)
                    && distanceToSqr(player) <= 49 && level().getDifficulty()!=net.minecraft.world.Difficulty.PEACEFUL;
        }

        private void watchPair(ServerLevel world) {
            if (warning==0 && cooldown==0 && guardingWith==null && (tickCount%10!=0 || !ready())) return;
            Player nearest = warning==0 && cooldown==0 && guardingWith==null
                    ? world.getNearestPlayer(getX(),getY(),getZ(),7,
                        entity -> entity instanceof Player candidate && threatened(candidate)) : null;
            watchPair(world,nearest);
        }

        void watchPair(ServerLevel world, Player player) {
            if (guardingWith != null) {
                if (guardingWith.isAlive() && guardingWith.level()==world && guardingWith.partner==this
                        && guardingWith.warning>0 && distanceToSqr(guardingWith)<=36) return;
                guardingWith=null;
            }
            if (cooldown > 0) { cooldown--; return; }
            if (warning==0) {
                if (player == null || !ready() || !threatened(player)) return;
                for (var other : world.getEntitiesOfClass(Volt.class,getBoundingBox().inflate(6))) {
                    if (other.getId() <= getId() || !other.ready() || other.warning!=0 || other.guardingWith!=null
                            || distanceToSqr(other)>36 || !other.threatened(player)) continue;
                    warning = 50;
                    partner = other;
                    other.guardingWith=this;
                    intruder = player;
                    playSound(WildSound.VOLT_RUNNER.sound(),1,1);
                    break;
                }
                return;
            }
            if (partner.guardingWith!=this || !ready() || !partner.ready() || partner.level()!=world || distanceToSqr(partner)>36
                    || !threatened(intruder) || !partner.threatened(intruder)) {
                cooldown=60;
            } else {
                getLookControl().setLookAt(intruder,30,30);
                partner.getLookControl().setLookAt(intruder,30,30);
                if (--warning>0) return;
                if (distanceToSqr(intruder)<=12.25 && partner.distanceToSqr(intruder)<=12.25) {
                    discharge(world,partner,intruder);
                } else cooldown=20;
            }
            breakPair();
        }

        @Override public boolean isFood(ItemStack stack) { return stack.is(get("golden_nectar")); }
        @Override protected boolean handleEating(Player player, ItemStack stack) {
            if (!isFood(stack)) return false;
            boolean baby=isBaby();
            boolean heal=getHealth()<getMaxHealth();
            boolean breed=isTamed() && getAge()==0 && canFallInLove();
            if (!level().isClientSide) {
                if (heal) heal(4);
                if (breed) setInLove(player);
                if (isBaby()) ageUp(60);
            }
            return heal || breed || baby;
        }
        @Override public boolean canMate(Animal mate) { return mate instanceof Volt && super.canMate(mate); }
        @Override public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob mate) {
            var child = VOLT.get().create(level);
            setOffspringAttributes(mate,child);
            return child;
        }
        @Override public void aiStep() {
            super.aiStep();
            if (level() instanceof ServerLevel server) {
                if (fleeTicks>0) fleeTicks--;
                if (recharge>0) recharge--;
                if (chargeTicks>0) pulse(server);
                if (defending()) defend(server);
                watchPair(server);
            }
            if (isTamed() && getControllingPassenger() instanceof ServerPlayer rider && tickCount % 20 == 0)
                award(rider,"ride");
            if (level().isClientSide && isVehicle() && getDeltaMovement().horizontalDistanceSqr() > .04)
                level().addParticle(ParticleTypes.ELECTRIC_SPARK,getRandomX(.7),getY(.55),getRandomZ(.7),0,.02,0);
        }
    }

    private static <T extends TamableAnimal> T inherit(T parent, T child) {
        if (parent.getOwnerUUID() != null) {
            child.setOwnerUUID(parent.getOwnerUUID());
            child.setTame(true,true);
        }
        return child;
    }

    private static boolean nativeFood(ItemStack stack) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals("miststar");
    }

    static final class Ridge extends Wolf {
        Ridge(EntityType<? extends Ridge> type, Level level) { super(type, level); }
        @Override public int getAmbientSoundInterval() { return 240; }
        @Override protected SoundEvent getAmbientSound() { return getTarget() == null ? WildSound.WHITE_RIDGE.sound() : null; }
        @Override protected SoundEvent getHurtSound(DamageSource source) { return WildSound.WHITE_RIDGE_HURT.sound(); }
        @Override protected SoundEvent getDeathSound() { return WildSound.WHITE_RIDGE_DEATH.sound(); }
        @Override protected void playStepSound(BlockPos pos, BlockState state) {}

        @Override protected void registerGoals() {
            super.registerGoals();
            // Keep defence and owner assistance, remove inherited skeleton and livestock prey.
            targetSelector.removeAllGoals(goal -> goal instanceof NearestAttackableTargetGoal<?>);
            targetSelector.addGoal(5,new NonTameRandomTargetGoal<>(this,Furball.class,true,Ridge::prey) {
                @Override public boolean canUse() {
                    if (isBaby() || isTame()) return false;
                    if ((tickCount+getId())%5==0) {
                        for (var mate : level().getEntitiesOfClass(Ridge.class,getBoundingBox().inflate(10))) {
                            var quarry = mate.getTarget();
                            if (mate != Ridge.this && !mate.isTame() && prey(quarry)
                                    && targetConditions.test(Ridge.this,quarry)) {
                                target = quarry;
                                return true;
                            }
                        }
                    }
                    return super.canUse();
                }
                @Override public boolean canContinueToUse() { return !isTame() && super.canContinueToUse(); }
            });
        }
        static boolean prey(LivingEntity candidate) {
            return candidate instanceof Furball ball && !ball.giant() && !ball.hasCustomName() && !ball.isLeashed();
        }
        @Override public boolean isFood(ItemStack stack) {
            return super.isFood(stack) && (!PlanetEcology.nativeWorld(level()) || nativeFood(stack));
        }
        @Override public boolean canMate(Animal mate) { return mate instanceof Ridge && super.canMate(mate); }
        @Override public Wolf getBreedOffspring(ServerLevel level, AgeableMob mate) { return inherit(this,RIDGE.get().create(level)); }
    }

    static final class Night extends Cat {
        Night(EntityType<? extends Night> type, Level level) { super(type, level); }
        private static boolean valleyFloor(LevelAccessor w,BlockPos p) {
            return w.getBlockState(p.below()).is(net.minecraft.tags.BlockTags.DIRT) || Habitat.valleyLedge(w,p);
        }
        @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
            // 夜猫在谷地不依赖原版草方块的寻路加分，首轮抽签和密度上限只检查一次
            if ((reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION)
                    && w instanceof ServerLevelAccessor server && w.getBiome(blockPosition()).is(Habitat.VALLEY))
                return DayNightEcology.active(server.getLevel()) && DayNightEcology.night(server.getLevel())
                        && valleyFloor(w,blockPosition());
            return super.checkSpawnRules(w,reason);
        }
        static boolean habitat(EntityType<Night> type,ServerLevelAccessor w,
                               MobSpawnType reason,BlockPos p,net.minecraft.util.RandomSource random) {
            boolean night=DayNightEcology.active(w.getLevel()) && DayNightEcology.night(w.getLevel());
            if (w.getBiome(p).is(Habitat.VALLEY))
                return night && random.nextInt(6)==0 && valleyFloor(w,p)
                        && w.getEntitiesOfClass(Night.class,new net.minecraft.world.phys.AABB(p).inflate(48),Entity::isAlive).isEmpty();
            return night && w.getBlockState(p.below()).is(net.minecraft.tags.BlockTags.ANIMALS_SPAWNABLE_ON)
                    || Animal.checkAnimalSpawnRules(type,w,reason,p,random);
        }
        @Override public int getAmbientSoundInterval() { return 180; }
        @Override protected SoundEvent getAmbientSound() { return getTarget() == null && isTame() ? WildSound.NIGHT_CAT.sound() : null; }
        @Override protected SoundEvent getHurtSound(DamageSource source) { return WildSound.NIGHT_CAT_HURT.sound(); }
        @Override protected SoundEvent getDeathSound() { return WildSound.NIGHT_CAT_DEATH.sound(); }
        @Override protected void playStepSound(BlockPos pos, BlockState state) {}

        @Override protected void registerGoals() {
            super.registerGoals();
            nightRoaming(this,goalSelector,11);
            targetSelector.removeAllGoals(goal -> goal instanceof NonTameRandomTargetGoal<?>);
            targetSelector.addGoal(1,new NightGuard(this));
            targetSelector.addGoal(1,new NonTameRandomTargetGoal<>(this,Furball.class,true,Ridge::prey) {
                @Override public boolean canUse() { return !isBaby() && level().isNight() && super.canUse(); }
                @Override public boolean canContinueToUse() { return !isTame() && level().isNight() && super.canContinueToUse(); }
            });
        }
        @Override public boolean isFood(ItemStack stack) {
            return stack.is(get("cooked_stonehide")) || super.isFood(stack) && (!PlanetEcology.nativeWorld(level()) || nativeFood(stack));
        }
        @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
            var stack=player.getItemInHand(hand);
            if (!stack.is(get(CurrentAnimal.FEED))) return super.mobInteract(player,hand);
            if (!isOwnedBy(player) || !isAlive() || getHealth()>=getMaxHealth() || player.isSpectator()) return InteractionResult.PASS;
            if (!level().isClientSide) {
                heal(4);
                stack.consume(1,player);
                playSound(net.minecraft.sounds.SoundEvents.CAT_EAT,1,1);
                award(player,"cat_supper");
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        @Override public boolean canMate(Animal mate) { return mate instanceof Night && super.canMate(mate); }
        @Override public Cat getBreedOffspring(ServerLevel level, AgeableMob mate) { return inherit(this,NIGHT.get().create(level)); }
    }

    static final class Leaper extends Salmon {
        Leaper(EntityType<? extends Leaper> type, Level level) { super(type, level); }
        @Override public ItemStack getBucketItemStack() { return new ItemStack(get("leaper_bucket")); }
        @Override public void saveToBucketTag(ItemStack bucket) {
            super.saveToBucketTag(bucket);
            FishNursery.save(this,bucket);
        }
        @Override public void loadFromBucketTag(CompoundTag tag) {
            super.loadFromBucketTag(tag);
            FishNursery.load(this,tag);
        }
        private Vec3 landing;
        private int jumpTicks;

        void leap(BlockPos water,BlockPos flower) {
            // 在原水柱中心落水，朝花转身，窄池不再把鱼发射到岸上
            getNavigation().stop();
            landing=water.getCenter();
            jumpTicks=24;
            face(flower.getCenter().subtract(position()));
            setDeltaMovement(0,.54,0);
            hasImpulse=true;
        }

        private void face(Vec3 delta) {
            float yaw=(float)Math.toDegrees(Math.atan2(-delta.x,delta.z));
            setYRot(yaw);
            setYBodyRot(yaw);
            setYHeadRot(yaw);
        }

        Vec3 nearestWater() {
            var center=blockPosition();
            // 岸上只枚举可能含水的区段。未加载或自定义区块回退到逐格判断，等距时保留首个落点。
            long sections=level() instanceof ServerLevel server
                    ?AiSearch.sections(server,center,8,3,s->s.getFluidState().is(net.minecraft.tags.FluidTags.WATER)):-1L;
            if (sections==0) return null;
            Vec3 best=null;
            double distance=Double.MAX_VALUE;
            for (var pos : BlockPos.betweenClosed(center.offset(-8,-3,-8),center.offset(8,2,8))) {
                if (!AiSearch.contains(sections,pos)) continue;
                double d=pos.distToCenterSqr(position());
                if (d>=distance || !level().hasChunkAt(pos) || !level().isWaterAt(pos)) continue;
                var above=pos.above();
                if (level().isWaterAt(above) || !level().getBlockState(pos).getCollisionShape(level(),pos).isEmpty()
                        || !level().getBlockState(above).getCollisionShape(level(),above).isEmpty()) continue;
                distance=d;
                best=pos.getCenter();
            }
            return best;
        }

        @Override public void aiStep() {
            boolean server=!level().isClientSide;
            if (server && !isInWater() && onGround() && verticalCollision) {
                var pool=nearestWater();
                if (pool!=null) {
                    // 在原版随机扑腾之前接管这次起跳，保留离水呼吸机制
                    getNavigation().stop();
                    landing=pool;
                    jumpTicks=14;
                    var delta=pool.subtract(position());
                    face(delta);
                    setOnGround(false);
                    setDeltaMovement(0,.4,0);
                    hasImpulse=true;
                    playSound(getFlopSound(),1,1);
                }
            }
            if (server && jumpTicks>0) {
                var delta=landing.subtract(position()).multiply(1,0,1);
                double speed=Math.min(.26,delta.length()*.22);
                setDeltaMovement(delta.normalize().scale(speed).add(0,getDeltaMovement().y,0));
                if (--jumpTicks==0 || isInWater() && getDeltaMovement().y<=0) jumpTicks=0;
            }
            super.aiStep();
            if (level() instanceof ServerLevel world && jumpTicks==0 && isInWater()
                    && !level().isWaterAt(blockPosition().above()) && tickCount%24==0) WildPlants.visit(this,world);
        }
    }
}
