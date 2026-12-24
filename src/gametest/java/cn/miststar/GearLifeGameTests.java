package cn.miststar;

import static cn.miststar.TestPlayers.achieved;
import static cn.miststar.TestPlayers.holding;
import static cn.miststar.TestPlayers.survivor;
import static cn.miststar.TestPlayers.tick;
import static cn.miststar.TestPlayers.use;
import static cn.miststar.TestPlayers.useOn;

import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("miststar")
@PrefixGameTestTemplate(false)
public final class GearLifeGameTests {
    private static final String EMPTY = "gametest/empty";
    private static final BlockPos FLOOR = new BlockPos(2, 1, 2);
    private static final BlockPos CENTER = FLOOR.above();
    private static final int MATURE = CropBlock.MAX_AGE;
    private static final int STRIKE_LIMIT = 600;
    private static final Set<String> BOSSES = Set.of("changming", "xinglan");

    private GearLifeGameTests() {}

    @GameTest(template = EMPTY)
    public static void skyReaperWoundBleedsTwice(GameTestHelper helper) {
        GearArena.floor(helper);
        var player = survivor(helper, 2.5, 2, 2.5);
        var reaper = helper.spawn(Wildlife.REAPER.get(), CENTER);
        helper.assertValueEqual(reaper.getAttributeValue(Attributes.MAX_HEALTH), 24.0, "maximum health");
        for (int tick = 0; tick < STRIKE_LIMIT && player.getHealth() == 20; tick++) {
            if (reaper.mode() == SkyReaper.HOVER) TestPlayers.place(helper, reaper, 1.5, 4, 1.5);
            tick(reaper, 1);
        }
        float struck = player.getHealth();
        helper.assertTrue(struck < 20, "The reaper did not strike within " + STRIKE_LIMIT + " ticks");
        helper.assertLivingEntityHasMobEffect(player, SkyReaper.scent(), 0);
        helper.assertValueEqual(player.getEffect(SkyReaper.scent()).getDuration(), 600, "ticks of blood scent");
        tick(player, 40);
        helper.assertValueEqual(player.getHealth(), struck, "health before the first bleeding");
        tick(player, 1);
        helper.assertValueEqual(player.getHealth(), struck - 1, "health after the first bleeding");
        tick(player, 40);
        helper.assertValueEqual(player.getHealth(), struck - 2, "health after the second bleeding");
        tick(player, 519);
        helper.assertValueEqual(player.getHealth(), struck - 2, "health at the end of the scent");
        helper.assertFalse(player.hasEffect(SkyReaper.scent()), "The scent lasts longer than 600 ticks");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void skyReaperScentWashesOff(GameTestHelper helper) {
        GearArena.floor(helper);
        for (int y = 2; y <= 4; y++) GearArena.layer(helper, y, Blocks.WATER);
        var player = survivor(helper, 2.5, 2, 2.5);
        reaper(helper).bleed(player);
        tick(player, 10);
        helper.assertFalse(player.hasEffect(SkyReaper.scent()), "The scent stays under water");
        helper.assertValueEqual(player.getHealth(), 20f, "health");
        helper.assertTrue(achieved(player, "washed_away"), "No advancement for washing the scent off");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void skyReaperSparesTheNamedAndTheCreative(GameTestHelper helper) {
        GearArena.floor(helper);
        var creative = survivor(helper, 2.5, 2, 2.5);
        creative.setGameMode(GameType.CREATIVE);
        helper.assertFalse(hunts(helper), "The reaper goes for a creative player");
        creative.setGameMode(GameType.SURVIVAL);
        helper.assertTrue(hunts(helper), "The reaper spares a survival player");
        creative.setGameMode(GameType.CREATIVE);
        var named = helper.spawnWithNoFreeWill(Wildlife.SUN.get(), 3.5f, 2, 3.5f);
        named.setCustomName(Component.literal("Sunny"));
        helper.assertFalse(hunts(helper), "The reaper goes for a named animal");
        named.setCustomName(null);
        helper.assertTrue(hunts(helper), "The reaper spares an animal without a name");
        named.setCustomName(Component.literal("Sunny"));

        var reaper = reaper(helper);
        reaper.bleed(creative);
        reaper.bleed(named);
        tick(creative, 100);
        tick(named, 100);
        helper.assertFalse(creative.hasEffect(SkyReaper.scent()) || named.hasEffect(SkyReaper.scent()), "The scent stays");
        helper.assertTrue(creative.getHealth() == creative.getMaxHealth() && named.getHealth() == named.getMaxHealth(), "One of them bled");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void skyReaperRisesWhenHurt(GameTestHelper helper) {
        var player = survivor(helper, 0.5, 2, 0.5);
        var reaper = reaper(helper);
        helper.assertValueEqual(reaper.mode(), SkyReaper.HOVER, "mode at first");
        reaper.hurt(helper.getLevel().damageSources().playerAttack(player), 2);
        helper.assertValueEqual(reaper.mode(), SkyReaper.RISE, "mode after a hit");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void hookedVineTravelsInABottle(GameTestHelper helper) {
        GearArena.floor(helper);
        var player = holding(survivor(helper, 0.5, 2, 0.5), new ItemStack(Items.GLASS_BOTTLE));
        var vine = helper.spawnWithNoFreeWill(Wildlife.VINE.get(), 2.5f, 2, 2.5f);
        vine.setCustomName(Component.literal("Tumble"));
        player.interactOn(vine, InteractionHand.MAIN_HAND);
        helper.assertTrue(vine.isRemoved() && player.getMainHandItem().is(GearArena.item(HookedVine.ID)), "The vine is not in the bottle");
        useOn(helper, player, FLOOR, Direction.UP);
        var released = helper.getEntities(Wildlife.VINE.get());
        helper.assertTrue(released.size() == 1 && released.getFirst().getCustomName().getString().equals("Tumble"), "Released " + released);
        helper.assertTrue(player.getMainHandItem().is(Items.GLASS_BOTTLE), "Left with " + player.getMainHandItem());
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void hookedVineRootsHurtAfterHalfTheirTime(GameTestHelper helper) {
        GearArena.floor(helper);
        var player = survivor(helper, 2.5, 2, 2.5);
        var vine = helper.spawn(Wildlife.VINE.get(), 2.5f, 2, 2.5f);
        tick(vine, 4);
        helper.assertLivingEntityHasMobEffect(player, HookedVine.roots(), 0);
        helper.assertValueEqual(player.getEffect(HookedVine.roots()).getDuration(), 320, "ticks of roots");
        vine.discard();
        tick(player, 160);
        helper.assertValueEqual(player.getHealth(), 20f, "health after half the time");
        tick(player, 160);
        helper.assertValueEqual(player.getHealth(), 12f, "health after eight times one damage");
        helper.assertFalse(player.hasEffect(HookedVine.roots()), "The roots last longer than 320 ticks");

        player.setHealth(1.5f);
        player.addEffect(new MobEffectInstance(HookedVine.roots(), 160));
        tick(player, 160);
        helper.assertValueEqual(player.getHealth(), 1f, "health that roots leave a player");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void hookedVineRootsAreCutWithShears(GameTestHelper helper) {
        GearArena.floor(helper);
        var player = holding(survivor(helper, 0.5, 2, 0.5), new ItemStack(Items.SHEARS));
        var sunback = helper.spawnWithNoFreeWill(Wildlife.SUN.get(), 2.5f, 2, 2.5f);
        player.addEffect(new MobEffectInstance(HookedVine.roots(), 320));
        sunback.addEffect(new MobEffectInstance(HookedVine.roots(), 320));
        use(player);
        helper.assertFalse(player.hasEffect(HookedVine.roots()), "The player is still rooted");
        player.interactOn(sunback, InteractionHand.MAIN_HAND);
        helper.assertFalse(sunback.hasEffect(HookedVine.roots()), "The animal is still rooted");
        helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 2, "wear of the shears");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void hookedVineTurnsMeatIntoBoneMeal(GameTestHelper helper) {
        GearArena.floor(helper);
        var sunback = Wildlife.SUN.get().create(helper.getLevel());
        TestPlayers.place(helper, sunback, 2.5, 2, 2.5);
        helper.getLevel().addFreshEntity(sunback);
        sunback.setHealth(5);
        sunback.addEffect(new MobEffectInstance(HookedVine.roots(), 160));
        tick(sunback, 1);
        helper.assertTrue(sunback.isDeadOrDying(), "The rooted animal lives on with health " + sunback.getHealth());
        int meal = GearArena.dropped(helper, Items.BONE_MEAL);
        helper.assertTrue(meal >= 1 && meal <= 3, "The animal left " + meal + " bone meal");
        helper.assertTrue(GearArena.drops(helper).stream().noneMatch(stack -> stack.has(DataComponents.FOOD)), "The animal left food");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void beastMilkFillsBuckets(GameTestHelper helper) {
        GearArena.floor(helper);
        var player = holding(survivor(helper, 0.5, 2, 0.5), new ItemStack(Items.BUCKET, 2));
        var sunback = helper.spawnWithNoFreeWill(Wildlife.SUN.get(), 2.5f, 2, 2.5f);
        var bellhart = helper.spawnWithNoFreeWill(Wildlife.DEER.get(), 3.5f, 2, 3.5f);
        for (var animal : List.of(sunback, bellhart)) {
            animal.setBaby(true);
            player.interactOn(animal, InteractionHand.MAIN_HAND);
            helper.assertTrue(player.getMainHandItem().is(Items.BUCKET), "A baby gave milk");
            animal.setBaby(false);
        }
        player.interactOn(sunback, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.getMainHandItem().is(Items.BUCKET) && player.getMainHandItem().getCount() == 1
                && player.getInventory().countItem(GearArena.item(BeastMilk.SUNBACK)) == 1, "One of two buckets should hold sunback milk");
        helper.assertFalse(achieved(player, "two_milks"), "One kind of milk is enough for two_milks");
        player.interactOn(bellhart, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.getMainHandItem().is(GearArena.item(BeastMilk.BELLHART)), "Left with " + player.getMainHandItem());
        helper.assertTrue(achieved(player, "two_milks"), "No advancement for both kinds of milk");
        player.addEffect(new MobEffectInstance(MobEffects.POISON, 600));
        var drunk = player.getMainHandItem().finishUsingItem(helper.getLevel(), player);
        helper.assertTrue(drunk.is(Items.BUCKET) && player.getActiveEffects().isEmpty(), "The milk did not cure, it left " + drunk);
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void lifeEmbryoHatchesOneMarkedAnimal(GameTestHelper helper) {
        GearArena.floor(helper);
        var player = holding(survivor(helper, 0.5, 2, 0.5), new ItemStack(LifeEmbryo.BLOCK.get()));
        useOn(helper, player, FLOOR, Direction.UP);
        helper.assertTrue(player.getMainHandItem().isEmpty(), "The embryo is still in the hand");
        TestPlayers.place(helper, player, -1.5, 8, -1.5);
        ageEmbryo(helper, 100);
        LifeEmbryo.Hatch half = helper.getBlockEntity(CENTER);
        var position = helper.absolutePos(CENTER);
        var registries = helper.getLevel().registryAccess();
        var loaded = (LifeEmbryo.Hatch) BlockEntity.loadStatic(position, helper.getBlockState(CENTER), half.saveWithFullMetadata(registries), registries);
        helper.assertValueEqual(loaded.elapsedTicks(), 100, "age after saving and loading");
        helper.getLevel().setBlockEntity(loaded);
        ageEmbryo(helper, 99);
        helper.assertBlockPresent(LifeEmbryo.BLOCK.get(), CENTER);
        ageEmbryo(helper, 1);
        helper.assertBlockPresent(Blocks.AIR, CENTER);
        var hatched = GearArena.nearby(helper, Mob.class);
        helper.assertValueEqual(hatched.size(), 1, "number of animals from one embryo");
        var animal = hatched.getFirst();
        String species = EntityType.getKey(animal.getType()).getPath();
        helper.assertTrue(BuiltInRegistries.ITEM.containsKey(Cocoon.id(species + "_spawn_egg")) && !BOSSES.contains(species),
                species + " does not hatch from an embryo");
        helper.assertTrue(LifeEmbryo.firstGeneration(animal) && animal.isPersistenceRequired() && animal.hasCustomName(), species + " is not marked to stay");
        helper.assertTrue(achieved(player, "first_generation"), "No advancement for the first generation");
        helper.succeed();
    }

    /** Without room the embryo is paid back, except to a player who did not pay. */
    @GameTest(template = EMPTY)
    public static void lifeEmbryoComesBackWithoutRoom(GameTestHelper helper) {
        var embryo = LifeEmbryo.BLOCK.get().asItem();
        for (var mode : List.of(GameType.SURVIVAL, GameType.CREATIVE)) {
            for (int y = 1; y <= 3; y++) GearArena.layer(helper, y, Blocks.STONE);
            helper.setBlock(CENTER, Blocks.AIR);
            var player = survivor(helper, 0.5, 4, 0.5);
            player.setGameMode(mode);
            useOn(helper, holding(player, new ItemStack(embryo)), FLOOR, Direction.UP);
            var occupant = helper.spawn(EntityType.ARMOR_STAND, CENTER);
            ageEmbryo(helper, LifeEmbryo.DURATION);
            helper.assertBlockPresent(Blocks.AIR, CENTER);
            helper.assertValueEqual(GearArena.dropped(helper, embryo), mode == GameType.SURVIVAL ? 1 : 0, "embryos returned in " + mode);
            occupant.discard();
            GearArena.clearDrops(helper);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void nativeCropLoot(GameTestHelper helper) {
        for (int round = 0; round < 50; round++) {
            assertYield(helper, crop(NativeCrops.VINE, MATURE), ItemStack.EMPTY, "vinefruit_whole", 2, 3);
            assertYield(helper, crop(NativeCrops.VINE, MATURE - 1), ItemStack.EMPTY, NativeCrops.VINE_SEEDS, 1, 1);
            assertYield(helper, crop(NativeCrops.BERRY, MATURE), ItemStack.EMPTY, DrakeNook.BERRY, 2, 5);
            assertYield(helper, crop(NativeCrops.BERRY, MATURE - 1), ItemStack.EMPTY, DrakeNook.BERRY, 1, 1);
        }
        var mound = Shore.block(NativeCrops.MOUND).defaultBlockState();
        assertYield(helper, mound, new ItemStack(Items.SHEARS), "adhesive_gourd", 1, 1);
        assertYield(helper, mound, ItemStack.EMPTY, "adhesive_gourd_slurry", 1, 1);
        helper.succeed();
    }

    private static void assertYield(GameTestHelper helper, BlockState state, ItemStack tool, String item, int least, int most) {
        var drops = Block.getDrops(state, helper.getLevel(), helper.absolutePos(CENTER), null, null, tool);
        helper.assertTrue(drops.stream().allMatch(stack -> stack.is(GearArena.item(item))), state + " dropped " + drops);
        int count = drops.stream().mapToInt(ItemStack::getCount).sum();
        helper.assertTrue(count >= least && count <= most, state + " dropped " + drops + " instead of " + least + " to " + most);
    }

    @GameTest(template = EMPTY)
    public static void nativeCropsArePlantedOnFarmland(GameTestHelper helper) {
        GearArena.layer(helper, 1, Blocks.FARMLAND);
        var player = survivor(helper, 0.5, 2, 0.5);
        var seeds = Map.of(DrakeNook.BERRY, NativeCrops.BERRY, NativeCrops.VINE_SEEDS, NativeCrops.VINE,
                NativeCrops.GOURD_SEEDS, NativeCrops.STEM);
        seeds.forEach((seed, crop) -> {
            useOn(helper, holding(player, new ItemStack(GearArena.item(seed))), FLOOR, Direction.UP);
            helper.assertBlockPresent(Shore.block(crop), CENTER);
            helper.assertTrue(player.getMainHandItem().isEmpty(), "Planting " + seed + " is free");
            helper.setBlock(CENTER, Blocks.AIR);
            GearArena.clearDrops(helper);
        });
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void nativeGourdStemBearsOneMound(GameTestHelper helper) {
        GearArena.layer(helper, 1, Blocks.DIRT);
        helper.setBlock(FLOOR, Blocks.FARMLAND);
        helper.setBlock(FLOOR.north(), Blocks.STONE);
        var stem = (NativeCrops.GourdStem) Shore.block(NativeCrops.STEM);
        var level = helper.getLevel();
        var position = helper.absolutePos(CENTER);
        helper.setBlock(CENTER, stem.getStateForAge(MATURE - 1));
        helper.assertFalse(stem.setFruit(level, position, Direction.EAST), "A young stem bears fruit");
        helper.setBlock(CENTER, stem.getStateForAge(MATURE));
        helper.assertFalse(stem.setFruit(level, position, Direction.NORTH), "A mound lies on stone");
        helper.assertTrue(stem.setFruit(level, position, Direction.EAST), "A mature stem bears no fruit");
        helper.assertFalse(stem.setFruit(level, position, Direction.SOUTH), "The stem bears a second mound");
        var mound = CENTER.east();
        helper.assertBlockPresent(Shore.block(NativeCrops.MOUND), mound);
        helper.assertBlockProperty(mound, BlockStateProperties.HORIZONTAL_FACING, Direction.WEST);
        helper.assertBlockPresent(Blocks.DIRT, FLOOR.east());

        var player = survivor(helper, 0.5, 2, 0.5);
        useOn(helper, player, mound, Direction.UP);
        helper.assertBlockProperty(mound, BlockStateProperties.OPEN, true);
        helper.setBlock(FLOOR.east(), Blocks.AIR);
        helper.assertBlockPresent(Blocks.AIR, mound);
        helper.succeed();
    }

    /** Harvesting one's own berries and planting again is an advancement; somebody else's berries do not count. */
    @GameTest(template = EMPTY)
    public static void nativeBerryKeptForSpring(GameTestHelper helper) {
        GearArena.layer(helper, 1, Blocks.FARMLAND);
        var farmer = survivor(helper, 0.5, 2, 2.5);
        var visitor = survivor(helper, 0.5, 2, 0.5);
        for (var harvester : List.of(visitor, farmer)) {
            useOn(helper, holding(farmer, new ItemStack(GearArena.item(DrakeNook.BERRY))), FLOOR, Direction.UP);
            helper.setBlock(CENTER, crop(NativeCrops.BERRY, MATURE));
            harvester.gameMode.destroyBlock(helper.absolutePos(CENTER));
            useOn(helper, holding(harvester, new ItemStack(GearArena.item(DrakeNook.BERRY))), FLOOR, Direction.UP);
            helper.assertBlockPresent(Shore.block(NativeCrops.BERRY), CENTER);
            helper.assertValueEqual(achieved(harvester, "save_one_for_spring"), harvester == farmer, "advancement of the harvester");
            helper.setBlock(CENTER, Blocks.AIR);
        }
        helper.succeed();
    }

    private static BlockState crop(String id, int age) {
        return ((CropBlock) Shore.block(id)).getStateForAge(age);
    }

    /** Whether a new reaper that hovers above the test leaves its place to attack. */
    private static boolean hunts(GameTestHelper helper) {
        var reaper = reaper(helper);
        for (int tick = 0; tick < STRIKE_LIMIT && reaper.mode() == SkyReaper.HOVER; tick++) {
            TestPlayers.place(helper, reaper, 1.5, 4, 1.5);
            tick(reaper, 1);
        }
        boolean attacks = reaper.mode() != SkyReaper.HOVER;
        reaper.discard();
        return attacks;
    }

    private static SkyReaper reaper(GameTestHelper helper) {
        return helper.spawnWithNoFreeWill(Wildlife.REAPER.get(), 1.5f, 4, 1.5f);
    }

    private static void ageEmbryo(GameTestHelper helper, int ticks) {
        GearArena.tickBlock(helper, CENTER, LifeEmbryo.TYPE.get(), ticks);
    }
}
