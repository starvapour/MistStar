package cn.miststar;

import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;

/** The wooden launch on a short canal from west to east. */
@GameTestHolder("miststar")
public final class CityFerryGameTests {
    private static final BlockPos SIZE = new BlockPos(24, 9, 9);
    private static final BlockPos BERTH = new BlockPos(3, 2, 4);
    private static final BlockPos FAR_BERTH = new BlockPos(19, 2, 4);
    private static final BlockPos QUAY = new BlockPos(3, 3, 7);
    /** Seven blocks short of the far berth, on the quay to the right. */
    private static final BlockPos LANDING = new BlockPos(12, 3, 7);

    private CityFerryGameTests() {}

    @GameTestGenerator
    public static Collection<TestFunction> ferry() {
        return List.of(
                test("ferry_crosses_for_one_coin", 200, CityFerryGameTests::crossesForOneCoin),
                test("ferry_keeps_the_fare_when_blocked", 100, CityFerryGameTests::keepsTheFareWhenBlocked),
                test("ferry_waits_for_a_clear_channel", 200, CityFerryGameTests::waitsForAClearChannel),
                test("ferry_berth_is_repaired", 700, CityFerryGameTests::berthIsRepaired));
    }

    private static TestFunction test(String name, int timeout, Consumer<GameTestHelper> body) {
        return new TestFunction("travel", "travel." + name, "miststar:gametest/channel", Rotation.NONE, timeout, 0, true, body);
    }

    private static void crossesForOneCoin(GameTestHelper helper) {
        var berth = channel(helper);
        var player = passenger(helper, Miststar.BLUE_COIN.get());
        berth.interact(player, InteractionHand.MAIN_HAND);
        helper.assertFalse(player.isPassenger(), "A blue coin paid for the wooden launch");
        helper.assertValueEqual(player.getMainHandItem().getCount(), 2, "blue coins left");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Miststar.WHITE_COIN.get(), 2));
        berth.interact(player, InteractionHand.OFF_HAND);
        helper.assertFalse(player.isPassenger(), "The offhand boarded");
        helper.assertValueEqual(berth.interact(player, InteractionHand.MAIN_HAND), InteractionResult.CONSUME, "answer to a white coin");
        helper.assertTrue(player.getVehicle() instanceof CityFerry boat && boat.sailing(), "The passenger is not aboard");
        helper.assertValueEqual(player.getMainHandItem().getCount(), 1, "white coins left");
        helper.runAfterDelay(55, () -> helper.assertTrue(berth.waiting(), "The next boat is there before 60 ticks are over"));
        helper.runAfterDelay(65, () -> {
            helper.assertFalse(player.isPassenger(), "Still aboard at " + player.position());
            var landing = Vec3.atBottomCenterOf(helper.absolutePos(LANDING));
            helper.assertTrue(player.position().distanceTo(landing) < .5, "Landed at " + player.position() + ", not at " + landing);
            var crossing = player.server.getAdvancements().get(Cocoon.id("field/city_crossing"));
            helper.assertTrue(player.getAdvancements().getOrStartProgress(crossing).isDone(), "The crossing was not recorded");
            helper.assertFalse(berth.waiting(), "The berth did not open again");
            helper.assertValueEqual(boats(helper), 1, "boats in the canal");
            TravelTestPlayer.leave(player);
            helper.succeed();
        });
    }

    private static void keepsTheFareWhenBlocked(GameTestHelper helper) {
        var berth = channel(helper);
        helper.setBlock(new BlockPos(6, 2, 4), Blocks.STONE);
        var player = passenger(helper, Miststar.WHITE_COIN.get());
        berth.interact(player, InteractionHand.MAIN_HAND);
        helper.assertFalse(player.isPassenger(), "The boat left into a wall");
        helper.assertValueEqual(player.getMainHandItem().getCount(), 2, "white coins left");
        helper.assertFalse(berth.waiting(), "The berth closed without a departure");
        TravelTestPlayer.leave(player);
        helper.succeed();
    }

    private static void waitsForAClearChannel(GameTestHelper helper) {
        var berth = channel(helper);
        var obstacle = new BlockPos(11, 2, 5);
        helper.setBlock(obstacle, Blocks.STONE);
        var player = passenger(helper, Miststar.WHITE_COIN.get());
        berth.interact(player, InteractionHand.MAIN_HAND);
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(player.getVehicle() instanceof CityFerry, "The passenger did not wait aboard");
            helper.assertTrue(player.getX() < helper.absolutePos(obstacle).getX(), "The boat went through the obstacle");
            helper.setBlock(obstacle, Blocks.AIR);
        });
        helper.runAfterDelay(110, () -> {
            helper.assertFalse(player.isPassenger(), "The boat did not go on, it is at " + player.position());
            TravelTestPlayer.leave(player);
            helper.succeed();
        });
    }

    private static void berthIsRepaired(GameTestHelper helper) {
        var berth = channel(helper);
        var player = passenger(helper, Miststar.WHITE_COIN.get());
        var blow = helper.getLevel().damageSources().playerAttack(player);
        berth.hurt(blow, 11);
        helper.assertFalse(berth.waiting(), "The berth closed after 11 points of damage");
        berth.hurt(blow, 1);
        helper.assertTrue(berth.waiting(), "The berth is open after 12 points of damage");
        TravelTestPlayer.leave(player);
        helper.runAfterDelay(590, () -> helper.assertTrue(berth.waiting(), "Repaired before 600 ticks were over"));
        helper.runAfterDelay(610, () -> {
            helper.assertFalse(berth.waiting(), "Not repaired after 600 ticks");
            helper.succeed();
        });
    }

    private static CityFerry channel(GameTestHelper helper) {
        for (int x = 0; x < SIZE.getX(); x++) for (int z = 0; z < SIZE.getZ(); z++) {
            boolean quay = z < 2 || z > 6;
            boolean end = x == 0 || x == SIZE.getX() - 1;
            helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            helper.setBlock(new BlockPos(x, 1, z), quay || end ? Blocks.STONE : Blocks.WATER);
            if (quay) helper.setBlock(new BlockPos(x, 2, z), Blocks.STONE);
        }
        helper.assertTrue(CityFerry.place(helper.getLevel(), helper.absolutePos(BERTH), helper.absolutePos(FAR_BERTH), false), "No berth was placed");
        return helper.getEntities(CityFerry.TYPE.get(), BERTH, 2).getFirst();
    }

    private static ServerPlayer passenger(GameTestHelper helper, Item coin) {
        var player = TravelTestPlayer.join(helper, QUAY);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(coin, 2));
        return player;
    }

    private static int boats(GameTestHelper helper) {
        var origin = Vec3.atLowerCornerOf(helper.absolutePos(BlockPos.ZERO));
        return helper.getLevel().getEntitiesOfClass(CityFerry.class, new AABB(origin, origin.add(Vec3.atLowerCornerOf(SIZE)))).size();
    }
}
