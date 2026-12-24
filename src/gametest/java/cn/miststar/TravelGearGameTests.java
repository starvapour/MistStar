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
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;

/** Travel gear that depends on the exact movement of each tick. The player heads east and follows every push at once. */
@GameTestHolder("miststar")
public final class TravelGearGameTests {
    private static final BlockPos START = new BlockPos(2, 1, 4);
    private static final int LANE = 24;
    private static final Vec3 STEP = new Vec3(.2, 0, 0);
    private static final float EAST = -90;

    private TravelGearGameTests() {}

    @GameTestGenerator
    public static Collection<TestFunction> gear() {
        return List.of(
                test("snow_skim_glides_after_a_run_on_snow", TravelGearGameTests::snowSkim),
                test("brachiation_grips_swing_from_log_to_log", TravelGearGameTests::brachiationGrips));
    }

    private static TestFunction test(String name, Consumer<GameTestHelper> body) {
        return new TestFunction("travel", "travel." + name, "miststar:gametest/channel", Rotation.NONE, 100, 0, true, body);
    }

    private static void snowSkim(GameTestHelper helper) {
        row(helper, 0, Blocks.STONE);
        var player = holder(helper, "snow_skim", 0);
        run(player);
        helper.assertValueEqual(use(player), InteractionResult.FAIL, "answer to a run on stone");

        row(helper, 0, Blocks.SNOW_BLOCK);
        place(helper, player);
        player.doTick();
        player.doTick();
        helper.assertValueEqual(use(player), InteractionResult.FAIL, "answer while standing on snow");

        run(player);
        helper.assertValueEqual(use(player), InteractionResult.CONSUME, "answer to a run on snow");
        double start = player.getX();
        for (int tick = 0; tick < 10; tick++) glide(player);
        double distance = player.getX() - start;
        helper.assertTrue(distance > 3 && distance < 5, "Glided " + distance + " blocks in 10 ticks, expected about 4");
        helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 1, "durability used");
        TravelTestPlayer.leave(player);
        helper.succeed();
    }

    private static void brachiationGrips(GameTestHelper helper) {
        row(helper, 0, Blocks.STONE);
        row(helper, 4, Blocks.OAK_LOG);
        var player = holder(helper, "brachiation_grips", -80);
        double start = player.getX();
        helper.assertValueEqual(use(player), InteractionResult.CONSUME, "answer below a log");
        for (int tick = 0; tick < 33; tick++) glide(player);
        helper.assertTrue(player.getX() - start > 2.5, "Swung only " + (player.getX() - start) + " blocks along five logs");
        helper.assertValueEqual(player.getMainHandItem().getDamageValue(), 5, "durability used on five logs");
        row(helper, 4, Blocks.AIR);
        glide(player);
        helper.assertFalse(player.isUsingItem(), "The player still hangs on after the logs are gone");
        TravelTestPlayer.leave(player);
        helper.succeed();
    }

    private static void row(GameTestHelper helper, int height, Block block) {
        for (int x = 0; x < LANE; x++) helper.setBlock(new BlockPos(x, height, START.getZ()), block);
    }

    private static ServerPlayer holder(GameTestHelper helper, String item, float pitch) {
        var player = TravelTestPlayer.join(helper, START);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Wildlife.get(item)));
        player.setYRot(EAST);
        player.setXRot(pitch);
        place(helper, player);
        return player;
    }

    private static void place(GameTestHelper helper, ServerPlayer player) {
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(START)));
    }

    private static InteractionResult use(ServerPlayer player) {
        return player.gameMode.useItem(player, player.serverLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
    }

    private static void run(ServerPlayer player) {
        player.doTick();
        for (int step = 0; step < 4; step++) {
            player.setPos(player.position().add(STEP));
            player.doTick();
        }
    }

    /** The server moves the player as well, but its client reports where the last push took it from the last report. */
    private static void glide(ServerPlayer player) {
        var reported = player.position();
        player.doTick();
        var push = player.getDeltaMovement();
        player.setPos(reported);
        player.move(MoverType.PLAYER, push);
        player.setDeltaMovement(push);
    }
}
