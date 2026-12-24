package cn.miststar;

import static cn.miststar.TestPlayers.holding;
import static cn.miststar.TestPlayers.look;
import static cn.miststar.TestPlayers.survivor;
import static cn.miststar.TestPlayers.tick;
import static cn.miststar.TestPlayers.use;
import static cn.miststar.TestPlayers.useOn;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("miststar")
@PrefixGameTestTemplate(false)
public final class GearBuildingGameTests {
    private static final String EMPTY = "gametest/empty";
    private static final BlockPos FLOOR = new BlockPos(2, 1, 2);
    private static final BlockPos CENTER = FLOOR.above();
    private static final Map<String, Panel> PANELS = Map.of(
            "sliding_glass_door", new Panel(0, 6),
            "sliding_glass_trapdoor", new Panel(0, 6),
            "flowing_crystal_door", new Panel(12, 1200),
            "flowing_crystal_trapdoor", new Panel(12, 1200));
    private static final int INPUT = 0;
    private static final int FUEL = 1;
    private static final int OUTPUT = 2;

    private GearBuildingGameTests() {}

    /** @param light what a panel gives off where it stands */
    private record Panel(int light, float blastResistance) {}

    @GameTestGenerator
    public static Collection<TestFunction> timberFamilies() {
        return ExpectedContent.list("gear_timbers").stream().flatMap(name -> Stream.of(
                GearArena.generated("timber_strips." + name, false, helper -> stripsWithAnAxe(helper, family(name))),
                GearArena.generated("timber_boats." + name, false, helper -> boatsFloatAndDropThemselves(helper, family(name))))).toList();
    }

    @GameTestGenerator
    public static Collection<TestFunction> slidingPanels() {
        return ExpectedContent.list("gear_sliding_panels").stream().flatMap(name -> Stream.of(
                GearArena.generated("panel_slides." + name, false, helper -> slidesByHandAndRedstone(helper, name)),
                GearArena.generated("panel_drops_once." + name, false, helper -> dropsOnce(helper, name)),
                GearArena.generated("panel_blocked." + name, false, helper -> staysShutWithoutRoom(helper, name)))).toList();
    }

    private static Timber family(String name) {
        return Timber.ALL.stream().filter(wood -> wood.name.equals(name)).findFirst()
                .orElseThrow(() -> new IllegalStateException("No timber named " + name));
    }

    private static void stripsWithAnAxe(GameTestHelper helper, Timber wood) {
        GearArena.floor(helper);
        var axe = new ItemStack(Items.IRON_AXE);
        var player = holding(survivor(helper, 0.5, 2, 0.5), axe);
        helper.setBlock(CENTER, wood.log.get());
        useOn(helper, player, CENTER, Direction.UP);
        helper.assertBlockPresent(wood.block("stripped_log"), CENTER);
        helper.setBlock(CENTER, wood.block("wood").defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
        useOn(helper, player, CENTER, Direction.UP);
        helper.assertBlockPresent(wood.block("stripped_wood"), CENTER);
        helper.assertBlockProperty(CENTER, RotatedPillarBlock.AXIS, Direction.Axis.X);
        helper.assertValueEqual(axe.getDamageValue(), 2, "wear of the axe");
        helper.assertValueEqual(player.getInventory().countItem(GearArena.item(Ironbark.CHIP)), wood.name.equals(Ironbark.ID) ? 1 : 0, "bark chips");
        helper.succeed();
    }

    private static void boatsFloatAndDropThemselves(GameTestHelper helper, Timber wood) {
        GearArena.floor(helper);
        var level = helper.getLevel();
        var player = survivor(helper, 0.5, 4, 2.5);
        look(player, Direction.EAST.toYRot(), 60);
        for (var key : List.of("boat", "chest_boat")) {
            GearArena.layer(helper, 2, Blocks.WATER);
            var item = GearArena.item(wood.name + "_" + key);
            use(holding(player, new ItemStack(item)));
            var launched = onlyBoat(helper);
            helper.assertTrue(player.getMainHandItem().isEmpty(), "Launching the " + key + " is free");
            launched.hurt(level.damageSources().playerAttack(player), 100);
            helper.assertTrue(launched.isRemoved() && GearArena.dropped(helper, item) == 1, "The broken " + key + " left " + GearArena.drops(helper));
            GearArena.clearDrops(helper);

            var dispenser = new BlockPos(0, 2, 2);
            helper.setBlock(dispenser, Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, Direction.EAST));
            DispenserBlockEntity container = helper.getBlockEntity(dispenser);
            var stack = new ItemStack(item);
            DispenserBlock.DISPENSER_REGISTRY.get(item).dispense(
                    new BlockSource(level, helper.absolutePos(dispenser), helper.getBlockState(dispenser), container), stack);
            helper.assertTrue(stack.isEmpty(), "The dispenser kept the " + key);
            var dispensed = onlyBoat(helper);
            helper.assertTrue(dispensed.getDropItem() == item, "The dispenser launched " + dispensed.getDropItem() + " for the " + key);
            dispensed.discard();

            GearArena.layer(helper, 2, Blocks.AIR);
            use(holding(player, new ItemStack(item)));
            var wreck = onlyBoat(helper);
            tick(wreck, 2);
            wreck.fallDistance = 4;
            tick(wreck, 1);
            helper.assertTrue(wreck.isRemoved() && GearArena.dropped(helper, wood.planks.get().asItem()) == 3 && GearArena.dropped(helper, Items.STICK) == 2
                    && GearArena.drops(helper).stream().mapToInt(ItemStack::getCount).sum() == 5, "A fall broke the " + key + " into " + GearArena.drops(helper));
            GearArena.clearDrops(helper);
        }
        helper.succeed();
    }

    private static Boat onlyBoat(GameTestHelper helper) {
        var boats = GearArena.nearby(helper, Boat.class);
        if (boats.size() != 1) helper.fail("One launch made " + boats);
        return boats.getFirst();
    }

    @GameTest(template = EMPTY)
    public static void timberBurnsExceptIronbark(GameTestHelper helper) {
        var level = helper.getLevel();
        var position = helper.absolutePos(CENTER);
        for (var name : ExpectedContent.list("gear_timbers")) {
            var wood = family(name);
            var parts = Stream.concat(Stream.of(wood.log.get(), wood.planks.get()),
                    Stream.of("wood", "stripped_log", "stripped_wood", "stairs", "fence", "fence_gate").map(wood::block));
            parts.forEach(block -> helper.assertValueEqual(block.defaultBlockState().isFlammable(level, position, Direction.UP),
                    !name.equals(Ironbark.ID), block + " burns"));
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void ironbarkShellDoorObeysRedstoneOnly(GameTestHelper helper) {
        GearArena.floor(helper);
        var player = holding(survivor(helper, 0.5, 2, 0.5), new ItemStack(GearArena.item("ironbark_shell_door")));
        useOn(helper, player, FLOOR, Direction.UP);
        helper.assertBlockPresent(Timber.SHELL_DOOR.get(), CENTER.above());
        useOn(helper, player, CENTER, Direction.UP);
        helper.assertBlockProperty(CENTER, BlockStateProperties.OPEN, false);
        helper.setBlock(FLOOR, Blocks.REDSTONE_BLOCK);
        helper.assertBlockProperty(CENTER, BlockStateProperties.OPEN, true);
        helper.setBlock(FLOOR, Blocks.STONE);
        helper.assertBlockProperty(CENTER, BlockStateProperties.OPEN, false);
        helper.succeed();
    }

    private static void slidesByHandAndRedstone(GameTestHelper helper, String name) {
        var player = survivor(helper, 0.5, 2, 0.5);
        var panel = (SlidingGlass) placePanel(helper, player, name).getBlock();
        var expected = PANELS.get(name);
        if (expected == null) throw new IllegalStateException("Nothing is known about the panel " + name);
        BiConsumer<Boolean, String> assertOpen = (open, how) -> {
            var state = helper.getBlockState(CENTER);
            helper.assertTrue(state.is(panel) && state.getValue(SlidingGlass.OPEN) == open, (open ? "Not opened " : "Not closed ") + how + ": " + state);
            var parked = helper.getBlockState(SlidingGlass.slot(CENTER, state));
            helper.assertValueEqual(parked.is(panel) && parked.getValue(SlidingGlass.PARKED), open, "a panel in the slot beside, " + how);
            var level = helper.getLevel();
            helper.assertValueEqual(state.getCollisionShape(level, helper.absolutePos(CENTER)).isEmpty(), open, "free passage, " + how);
            helper.assertValueEqual(state.getLightEmission(level, helper.absolutePos(CENTER)), open ? 0 : expected.light(), "light in the frame, " + how);
        };
        assertOpen.accept(false, "at first");
        useOn(helper, player, CENTER, Direction.UP);
        assertOpen.accept(true, "by hand");
        useOn(helper, player, SlidingGlass.slot(CENTER, helper.getBlockState(CENTER)), Direction.UP);
        assertOpen.accept(false, "by hand on the parked panel");
        helper.setBlock(FLOOR, Blocks.REDSTONE_BLOCK);
        assertOpen.accept(true, "by redstone");
        helper.setBlock(FLOOR, Blocks.STONE);
        assertOpen.accept(false, "without redstone");
        helper.assertValueEqual(panel.getExplosionResistance(), expected.blastResistance(), "explosion resistance");
        helper.succeed();
    }

    /** Wherever an open or closed panel is broken, everything goes and one item is left. */
    private static void dropsOnce(GameTestHelper helper, String name) {
        var player = survivor(helper, 0.5, 2, 0.5);
        int height = ((BlockItem) GearArena.item(name)).getBlock().defaultBlockState().hasProperty(SlidingGlass.DOOR) ? 2 : 1;
        for (boolean open : new boolean[] {false, true}) for (boolean parked : open ? new boolean[] {false, true} : new boolean[] {false})
            for (int y = 0; y < height; y++) {
                placePanel(helper, player, name);
                if (open) useOn(helper, player, CENTER, Direction.UP);
                var state = helper.getBlockState(CENTER);
                var broken = (parked ? SlidingGlass.slot(CENTER, state) : CENTER).above(y);
                helper.getLevel().destroyBlock(helper.absolutePos(broken), true);
                String how = "open: " + open + ", parked: " + parked + ", height: " + y;
                helper.assertValueEqual(GearArena.dropped(helper, GearArena.item(name)), 1, "items dropped, " + how);
                for (var position : BlockPos.betweenClosed(0, 2, 0, GearArena.LAST, 4, GearArena.LAST))
                    helper.assertTrue(helper.getBlockState(position).isAir(), "Something is left at " + position + ", " + how);
                GearArena.clearDrops(helper);
            }
        helper.succeed();
    }

    private static void staysShutWithoutRoom(GameTestHelper helper, String name) {
        var player = survivor(helper, 0.5, 2, 0.5);
        var state = placePanel(helper, player, name);
        TestPlayers.place(helper, player, 0.5, 4, 0.5);
        for (int y = 0; y < 2; y++) for (var side : Direction.Plane.HORIZONTAL) helper.setBlock(CENTER.above(y).relative(side), Blocks.STONE);
        if (!state.hasProperty(SlidingGlass.DOOR)) helper.setBlock(CENTER.above(), Blocks.STONE);
        useOn(helper, player, CENTER, Direction.UP);
        helper.setBlock(FLOOR, Blocks.REDSTONE_BLOCK);
        helper.assertValueEqual(helper.getBlockState(CENTER), state, "the walled-in panel");
        helper.succeed();
    }

    private static BlockState placePanel(GameTestHelper helper, ServerPlayer player, String name) {
        GearArena.floor(helper);
        useOn(helper, holding(player, new ItemStack(GearArena.item(name))), FLOOR, Direction.UP);
        helper.assertTrue(player.getMainHandItem().isEmpty(), name + " was not placed");
        return helper.getBlockState(CENTER);
    }

    @GameTest(template = EMPTY)
    public static void ironbarkFurnaceHalvesTimeAndSavesFuel(GameTestHelper helper) {
        var kiln = kiln(helper);
        kiln.setItem(INPUT, new ItemStack(Items.RAW_IRON, 13));
        kiln.setItem(FUEL, new ItemStack(Items.COAL));
        burn(helper, 99);
        helper.assertTrue(kiln.getItem(OUTPUT).isEmpty(), "Smelted before 100 ticks");
        burn(helper, 1);
        helper.assertTrue(kiln.getItem(OUTPUT).is(Items.IRON_INGOT) && kiln.getItem(OUTPUT).getCount() == 1, "Smelted " + kiln.getItem(OUTPUT));
        burn(helper, 1099);
        helper.assertValueEqual(kiln.getItem(OUTPUT).getCount(), 11, "ingots after 1199 ticks");
        burn(helper, 1);
        helper.assertValueEqual(kiln.getItem(OUTPUT).getCount(), 12, "ingots after 1200 ticks");
        helper.assertBlockProperty(CENTER, BlockStateProperties.LIT, true);
        burn(helper, 1);
        helper.assertBlockProperty(CENTER, BlockStateProperties.LIT, false);
        burn(helper, 200);
        helper.assertTrue(kiln.getItem(INPUT).getCount() == 1 && kiln.getItem(OUTPUT).getCount() == 12, "One coal smelted " + kiln.getItem(OUTPUT));
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void ironbarkFurnaceContinuesAfterLoading(GameTestHelper helper) {
        var level = helper.getLevel();
        var kiln = kiln(helper);
        var hopper = level.getCapability(Capabilities.ItemHandler.BLOCK, helper.absolutePos(CENTER), Direction.UP);
        helper.assertTrue(hopper != null && hopper.insertItem(0, new ItemStack(Items.RAW_IRON), false).isEmpty(), "No raw iron goes in from above");
        kiln.setItem(FUEL, new ItemStack(Items.COAL));
        burn(helper, 60);
        var saved = kiln.saveWithFullMetadata(level.registryAccess());
        helper.assertValueEqual(saved.getInt("BurnDuration"), 1200, "saved duration of the fuel");
        level.setBlockEntity(BlockEntity.loadStatic(helper.absolutePos(CENTER), helper.getBlockState(CENTER), saved, level.registryAccess()));
        IronbarkFurnace.Kiln loaded = helper.getBlockEntity(CENTER);
        helper.assertTrue(loaded != kiln, "The furnace was not loaded");
        burn(helper, 39);
        helper.assertTrue(loaded.getItem(OUTPUT).isEmpty(), "Smelted before 100 ticks");
        burn(helper, 1);
        helper.assertTrue(loaded.getItem(OUTPUT).is(Items.IRON_INGOT), "Not smelted after 100 ticks");
        helper.succeed();
    }

    private static IronbarkFurnace.Kiln kiln(GameTestHelper helper) {
        helper.setBlock(CENTER, IronbarkFurnace.BLOCK.get());
        return helper.getBlockEntity(CENTER);
    }

    private static void burn(GameTestHelper helper, int ticks) {
        GearArena.tickBlock(helper, CENTER, IronbarkFurnace.TYPE.get(), ticks);
    }

    @GameTest(template = EMPTY)
    public static void figurinesDropThemselves(GameTestHelper helper) {
        var keys = ExpectedContent.list("gear_figurines");
        helper.assertValueEqual(Figurines.KEYS.size(), keys.size(), "number of figurines");
        var level = helper.getLevel();
        for (var key : keys) {
            var id = Cocoon.id("figurine_" + key);
            var block = BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
            helper.assertTrue(block instanceof Figurines.Plinth plinth && Figurines.KEYS.get(plinth.index).equals(key), id + " is not its own figurine");
            helper.setBlock(CENTER, block);
            var drops = Block.getDrops(block.defaultBlockState(), level, helper.absolutePos(CENTER), level.getBlockEntity(helper.absolutePos(CENTER)));
            helper.assertTrue(drops.size() == 1 && drops.getFirst().is(GearArena.item("figurine_" + key)) && drops.getFirst().getCount() == 1, id + " drops " + drops);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void figurineLightIsSetInItsMenu(GameTestHelper helper) {
        GearArena.floor(helper);
        var player = holding(survivor(helper, 0.5, 2, 2.5), new ItemStack(Figurines.changming()));
        useOn(helper, player, FLOOR, Direction.UP);
        helper.assertBlockProperty(CENTER, BlockStateProperties.HORIZONTAL_FACING, Direction.WEST);
        useOn(helper, player, CENTER, Direction.UP);
        helper.assertTrue(player.containerMenu instanceof FigurineLightMenu, "The figurine opened " + player.containerMenu);
        var menu = player.containerMenu;
        for (int light : new int[] {15, 7, 0, 11}) {
            helper.assertTrue(menu.clickMenuButton(player, light), "Light " + light + " is refused");
            helper.assertValueEqual(helper.getBlockState(CENTER).getLightEmission(helper.getLevel(), helper.absolutePos(CENTER)), light, "light");
        }
        helper.assertFalse(menu.clickMenuButton(player, 16) || menu.clickMenuButton(player, -1), "A light level outside 0 to 15 is accepted");
        helper.setBlock(CENTER, Blocks.AIR);
        helper.assertFalse(menu.stillValid(player), "The menu outlives the figurine");
        helper.succeed();
    }
}
