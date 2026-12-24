package cn.miststar;

import static cn.miststar.ProgressPlayers.awarded;
import static cn.miststar.ProgressPlayers.obtain;
import static cn.miststar.ProgressPlayers.stack;
import static cn.miststar.ProgressPlayers.with;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The survey, the field tools, the book and the advancements they lead to. */
@GameTestHolder("miststar")
@PrefixGameTestTemplate(false)
public final class ProgressGameTests {
    private static final String EMPTY = "gametest/empty";
    private static final BlockPos FLOOR = new BlockPos(2, 1, 2);
    private static final Vec3 ON_FLOOR = new Vec3(2.5, 2, 2.5);

    private ProgressGameTests() {}

    /** Obtaining an item unlocks the entry of the species it is listed with. */
    @GameTestGenerator
    public static Collection<TestFunction> dropsUnlockSpecies() {
        return ExpectedContent.list("progress_drops").stream().map(line -> line.split(" ")).map(entry ->
                new TestFunction("progress", "progress.drop_unlocks." + entry[0] + "." + entry[1], "miststar:" + EMPTY,
                        Rotation.NONE, 100, 0, true, helper -> with(helper, player -> {
                            helper.assertFalse(Survey.known(player).contains(entry[0]), entry[0] + " is known from the start");
                            obtain(player, entry[1]);
                            helper.assertTrue(Survey.known(player).contains(entry[0]), entry[1] + " did not unlock " + entry[0]);
                        }))).toList();
    }

    @GameTest(template = EMPTY)
    public static void surveyScanCompletes(GameTestHelper helper) {
        var player = ProgressPlayers.join(helper);
        startScan(helper, player);
        helper.runAfterDelay(Survey.DURATION - 2, () ->
                helper.assertFalse(Survey.known(player).contains("stonehide"), "The scan was over too early"));
        helper.runAfterDelay(Survey.DURATION + 5, () -> {
            helper.assertTrue(Survey.known(player).contains("stonehide"), "The scan did not unlock stonehide");
            helper.assertValueEqual(ProgressPlayers.recentScans(player), List.of("stonehide"), "recent scans");
            ProgressPlayers.leave(player);
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY)
    public static void surveyScanNeedsTheTargetInSight(GameTestHelper helper) {
        var player = ProgressPlayers.join(helper);
        startScan(helper, player);
        helper.runAfterDelay(2, () -> {
            helper.setBlock(new BlockPos(2, 1, 2), Blocks.STONE);
            helper.setBlock(new BlockPos(2, 2, 2), Blocks.STONE);
        });
        helper.runAfterDelay(Survey.DURATION + 5, () -> {
            helper.assertFalse(Survey.known(player).contains("stonehide"), "A target behind a wall was scanned");
            helper.assertValueEqual(ProgressPlayers.recentScans(player), List.of(), "recent scans");
            ProgressPlayers.leave(player);
            helper.succeed();
        });
    }

    private static void startScan(GameTestHelper helper, ServerPlayer player) {
        Entity target = helper.spawn(BuiltInRegistries.ENTITY_TYPE.get(Cocoon.id("stonehide")), new BlockPos(2, 1, 4));
        ((Mob) target).setNoAi(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack("pda"));
        player.lookAt(EntityAnchorArgument.Anchor.EYES, target.getBoundingBox().getCenter());
        Survey.scan(player, true, false);
    }

    @GameTest(template = EMPTY)
    public static void surveyKeepsTheLastTwentyScans(GameTestHelper helper) {
        with(helper, player -> {
            var species = ExpectedContent.list("progress_drops").stream().map(line -> line.split(" ")[0]).distinct().limit(22).toList();
            species.forEach(key -> Survey.complete(player, key));
            helper.assertValueEqual(ProgressPlayers.recentScans(player), species.subList(2, 22).reversed(), "recent scans");
            Survey.complete(player, species.get(10));
            var after = ProgressPlayers.recentScans(player);
            helper.assertValueEqual(after.getFirst(), species.get(10), "newest scan");
            helper.assertValueEqual(after.size(), 20, "number of recent scans");
            helper.assertValueEqual(Set.copyOf(after).size(), 20, "number of different recent scans");
            helper.assertTrue(Survey.known(player).containsAll(species), "A scanned species is not known");
        });
    }

    @GameTest(template = EMPTY)
    public static void surveyIsKeptPerPlayer(GameTestHelper helper) {
        with(helper, first -> {
            var second = ProgressPlayers.join(helper);
            try {
                Survey.complete(first, "stonehide");
                helper.assertFalse(Survey.known(second).contains("stonehide"), "A scan unlocked the entry for someone else");
                helper.assertValueEqual(ProgressPlayers.recentScans(second), List.of(), "recent scans of the other player");
            } finally {
                ProgressPlayers.leave(second);
            }
        });
    }

    /** The oldest saves hold a bit mask in place of the entries. */
    @GameTest(template = EMPTY)
    public static void surveyReadsOldSaves(GameTestHelper helper) {
        var saved = new CompoundTag();
        saved.putInt("miststar:survey", 1 | 1 << 14);
        helper.assertValueEqual(Survey.records(saved).getAllKeys(), Set.of("grove", "stonehide"), "entries of an old save");
        Survey.records(saved).putBoolean("furball", true);
        helper.assertValueEqual(Survey.records(saved).getAllKeys(), Set.of("grove", "stonehide", "furball"), "entries afterwards");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void flightGearUnlocksByCrafting(GameTestHelper helper) {
        with(helper, player -> {
            var tiers = List.of("ghost_mouse_glider", "thornfruit_jet_pack", "canopy_pulse_wings", "canopy_star_wings");
            obtain(player, tiers.get(0));
            helper.assertValueEqual(knownOf(player, tiers), Set.of(), "tiers known from owning a glider");
            craft(player, tiers.get(2));
            helper.assertValueEqual(knownOf(player, tiers), Set.of(), "tiers known from skipping ahead");
            for (int tier = 0; tier < 3; tier++) {
                craft(player, tiers.get(tier));
                helper.assertValueEqual(knownOf(player, tiers), Set.copyOf(tiers.subList(1, tier + 2)), "tiers known after crafting " + tiers.get(tier));
            }
        });
    }

    private static Set<String> knownOf(ServerPlayer player, List<String> keys) {
        return keys.stream().filter(Survey.known(player)::contains).collect(Collectors.toUnmodifiableSet());
    }

    /** Fires the event of crafting whatever the ingredients of the item's own recipe make. */
    private static void craft(ServerPlayer player, String name) {
        var recipes = player.server.getRecipeManager();
        var ingredients = recipes.byKey(Cocoon.id(name)).orElseThrow().value().getIngredients();
        var grid = new TransientCraftingContainer(player.inventoryMenu, 3, 3);
        for (int slot = 0; slot < ingredients.size(); slot++)
            if (!ingredients.get(slot).isEmpty()) grid.setItem(slot, ingredients.get(slot).getItems()[0].copy());
        var input = grid.asCraftInput();
        var result = recipes.getRecipeFor(RecipeType.CRAFTING, input, player.serverLevel()).orElseThrow().value().assemble(input, player.registryAccess());
        EventHooks.firePlayerCraftingEvent(player, result, grid);
    }

    @GameTest(template = EMPTY)
    public static void threeFieldToolsAwardTheKit(GameTestHelper helper) {
        with(helper, player -> {
            obtain(player, "sky_meter");
            obtain(player, "tail_feeler");
            obtain(player, "tail_feeler");
            helper.assertFalse(awarded(player, "field_kit"), "Two different tools were enough");
            player.getInventory().clearContent();
            Survey.inventory(player);
            obtain(player, "remedy_case");
            helper.assertTrue(awarded(player, "field_kit"), "Three different tools did not award the kit");
        });
    }

    @GameTest(template = EMPTY)
    public static void carriedFieldToolsCountTowardsTheKit(GameTestHelper helper) {
        with(helper, player -> {
            Survey.complete(player, "stonehide");
            EventHooks.firePlayerLoggedOut(player);
            List.of("sky_meter", "tail_feeler", "furball_fur").forEach(name -> player.getInventory().add(stack(name)));
            EventHooks.firePlayerLoggedIn(player);
            helper.assertFalse(Survey.known(player).contains("furball"), "A drop carried from before unlocked its species");
            helper.assertFalse(awarded(player, "field_kit"), "Two tools were enough");
            obtain(player, "remedy_case");
            helper.assertTrue(awarded(player, "field_kit"), "The tools carried from before did not count");
        });
    }

    @GameTest(template = EMPTY)
    public static void highFlightNeedsMistStarGear(GameTestHelper helper) {
        with(helper, player -> {
            player.moveTo(player.getX(), 216, player.getZ());
            player.startFallFlying();
            player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
            FieldAwards.cloud(player);
            helper.assertFalse(awarded(player, "cloud_rider"), "An elytra awarded the flight");
            player.setItemSlot(EquipmentSlot.CHEST, stack(FlightGear.GLIDER));
            player.moveTo(player.getX(), 215, player.getZ());
            FieldAwards.cloud(player);
            helper.assertFalse(awarded(player, "cloud_rider"), "A flight below the vault was awarded");
            player.moveTo(player.getX(), 216, player.getZ());
            FieldAwards.cloud(player);
            helper.assertTrue(awarded(player, "cloud_rider"), "The glider did not award the flight");
        });
    }

    @GameTest(template = EMPTY)
    public static void starEnchantmentIsRecorded(GameTestHelper helper) {
        with(helper, player -> {
            var enchantment = helper.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT)
                    .getHolderOrThrow(ResourceKey.create(Registries.ENCHANTMENT, Cocoon.id("shell_breaker")));
            var sword = new ItemStack(Items.IRON_SWORD);
            player.getInventory().add(sword.copy());
            Survey.inventory(player);
            helper.assertFalse(awarded(player, "star_inscribed"), "A plain sword was enough");
            sword.enchant(enchantment, 1);
            player.getInventory().add(sword);
            Survey.inventory(player);
            helper.assertTrue(Survey.known(player).contains("enchantment_shell_breaker"), "The enchantment is not in the survey");
            helper.assertTrue(awarded(player, "star_inscribed"), "The advancement is missing");
        });
    }

    @GameTest(template = EMPTY)
    public static void skyMeterReadsNineColumns(GameTestHelper helper) {
        var player = ProgressPlayers.join(helper);
        buildFloor(helper);
        ProgressPlayers.stand(helper, player, ON_FLOOR);
        helper.setBlock(new BlockPos(3, 2, 3), Blocks.STONE);
        helper.setBlock(new BlockPos(2, 1, 1), Blocks.GLOWSTONE);
        var meter = stack("sky_meter");
        player.setItemInHand(InteractionHand.MAIN_HAND, meter);
        helper.startSequence().thenWaitUntil(() -> helper.assertValueEqual(
                helper.getLevel().getBrightness(LightLayer.BLOCK, helper.absolutePos(new BlockPos(1, 2, 3))), 11, "light in the far corner")).thenExecute(() -> {
            var side = player.gameMode.useItemOn(player, helper.getLevel(), meter, InteractionHand.MAIN_HAND, hit(helper, Direction.NORTH));
            helper.assertFalse(side.consumesAction(), "The meter read the side of a block");
            helper.assertValueEqual(meter.getDamageValue(), 0, "damage before a reading");
            helper.assertTrue(ProgressPlayers.sent(player, FieldProbe.MapReading.class).isEmpty(), "A map was sent without a reading");

            var top = player.gameMode.useItemOn(player, helper.getLevel(), meter, InteractionHand.MAIN_HAND, hit(helper, Direction.UP));
            helper.assertTrue(top.consumesAction(), "The meter did not read the top of a block");
            var maps = ProgressPlayers.sent(player, FieldProbe.MapReading.class);
            helper.assertValueEqual(maps.size(), 1, "maps sent");
            var map = maps.getFirst();
            helper.assertValueEqual(map.hand(), InteractionHand.MAIN_HAND, "hand of the map");
            helper.assertValueEqual(map.facing(), Direction.SOUTH, "direction of the map");
            int day = 15 * 16;
            helper.assertValueEqual(Arrays.stream(map.light()).boxed().toList(),
                    List.of(-1, day + 12, day + 11, day + 12, day + 13, day + 12, day + 13, day + 14, day + 13), "daylight and block light of the columns");
            helper.assertValueEqual(meter.getDamageValue(), 1, "damage after a reading");
            helper.assertTrue(player.getCooldowns().isOnCooldown(meter.getItem()), "No cooldown after a reading");
            ProgressPlayers.leave(player);
        }).thenSucceed();
    }

    private static BlockHitResult hit(GameTestHelper helper, Direction side) {
        var block = helper.absolutePos(FLOOR);
        return new BlockHitResult(Vec3.atCenterOf(block).relative(side, 0.5), side, block, false);
    }

    @GameTest(template = EMPTY)
    public static void tailFeelerFindsTheEdge(GameTestHelper helper) {
        with(helper, player -> {
            buildFloor(helper);
            ProgressPlayers.stand(helper, player, ON_FLOOR);
            helper.assertValueEqual(FieldProbe.footing(player), 0b111, "footing on a whole floor");
            helper.setBlock(new BlockPos(3, 1, 3), Blocks.AIR);
            helper.assertValueEqual(FieldProbe.footing(player), 0b110, "footing with a gap ahead on the left");
            helper.setBlock(new BlockPos(2, 1, 3), Blocks.MAGMA_BLOCK);
            helper.assertValueEqual(FieldProbe.footing(player), -1, "footing with magma ahead");
        });
    }

    private static void buildFloor(GameTestHelper helper) {
        BlockPos.betweenClosed(1, 1, 1, 3, 1, 3).forEach(position -> helper.setBlock(position, Blocks.STONE));
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public static void starBookOpensForItsWholeAnimation(GameTestHelper helper) {
        var player = ProgressPlayers.join(helper);
        var level = helper.getLevel();
        var book = stack(StarBook.ID);
        player.setItemInHand(InteractionHand.MAIN_HAND, book);
        helper.assertValueEqual(StarBook.elapsed(book, level.getGameTime()), -1, "age of a closed book");
        player.gameMode.useItem(player, level, book, InteractionHand.MAIN_HAND);
        long opened = level.getGameTime();
        helper.assertValueEqual(StarBook.elapsed(book, opened), 0, "age when opened");
        helper.assertValueEqual(StarBook.elapsed(book, opened + StarBook.DURATION - 1), StarBook.DURATION - 1, "age on the last tick");
        helper.runAfterDelay(20, () -> {
            player.gameMode.useItem(player, level, book, InteractionHand.MAIN_HAND);
            helper.assertValueEqual(StarBook.elapsed(book, level.getGameTime()), (int) (level.getGameTime() - opened), "age after a second use");
        });
        helper.runAfterDelay(StarBook.DURATION + 5, () -> {
            helper.assertValueEqual(StarBook.elapsed(book, level.getGameTime()), -1, "age afterwards");
            book.getItem().inventoryTick(book, level, player, 0, true);
            var data = book.get(DataComponents.CUSTOM_DATA);
            helper.assertTrue(data == null || data.isEmpty(), "The closed book still holds " + data);
            ProgressPlayers.leave(player);
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY)
    public static void starBookBringsItsLetterOnce(GameTestHelper helper) {
        with(helper, player -> {
            var book = stack(StarBook.ID);
            helper.assertFalse(awarded(player, "omniscient"), "The advancement was there before the book");
            book.getItem().inventoryTick(book, helper.getLevel(), player, 0, false);
            helper.assertTrue(awarded(player, "omniscient"), "The book did not award the advancement");
            var letter = StarMail.readState(player).fengyu();
            helper.assertValueEqual(letter.messages().size(), 6, "messages with the book");
            StarMail.readFengyu(player, 1);
            book.getItem().inventoryTick(book, helper.getLevel(), player, 0, false);
            helper.assertValueEqual(StarMail.readState(player).fengyu(), letter.advance(1), "letter after a second look at the book");
        });
    }
}
