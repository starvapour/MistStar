package cn.miststar;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/**
 * Logged-in players in survival mode without a client. The game never ticks such a player's body, so a test decides
 * itself how much time passes for it.
 */
public final class TestPlayers {
    private static final int SPAWN_PROTECTION_TICKS = 60;
    /** Too hungry to regenerate, too well fed to starve. */
    private static final int STABLE_FOOD = 10;

    private TestPlayers() {}

    /**
     * A player with an empty inventory who can be hurt, does not regenerate and stands at a position of the test
     * looking east. The player leaves when the test ends. Such a test finishes in the tick it starts in: a player
     * still loading chunks when the last test ends keeps the server from stopping.
     */
    static ServerPlayer survivor(GameTestHelper helper, double x, double y, double z) {
        var level = helper.getLevel();
        var profile = new GameProfile(UUID.randomUUID(), "gear-player");
        var cookie = CommonListenerCookie.createInitial(profile, false);
        var player = new ServerPlayer(level.getServer(), level, profile, cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        helper.testInfo.addListener(new Departure(player));
        player.setGameMode(GameType.SURVIVAL);
        player.getFoodData().setFoodLevel(STABLE_FOOD);
        for (int tick = 0; tick < SPAWN_PROTECTION_TICKS; tick++) player.tick();
        player.getInventory().clearContent();
        place(helper, player, x, y, z);
        look(player, Direction.EAST.toYRot(), 0);
        return player;
    }

    static void place(GameTestHelper helper, Entity entity, double x, double y, double z) {
        entity.moveTo(helper.absoluteVec(new Vec3(x, y, z)));
        entity.setDeltaMovement(Vec3.ZERO);
    }

    static void look(ServerPlayer player, float yaw, float pitch) {
        player.setYRot(yaw);
        player.setYHeadRot(yaw);
        player.setXRot(pitch);
    }

    static void tick(ServerPlayer player, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            player.tickCount++;
            player.tick();
            player.doTick();
        }
    }

    /** Stops early once the entity is gone. */
    static void tick(Entity entity, int ticks) {
        for (int tick = 0; tick < ticks && !entity.isRemoved(); tick++) {
            entity.tickCount++;
            entity.tick();
        }
    }

    static ServerPlayer holding(ServerPlayer player, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        return player;
    }

    static InteractionResult use(ServerPlayer player) {
        return player.gameMode.useItem(player, player.serverLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
    }

    static InteractionResult useOn(GameTestHelper helper, ServerPlayer player, BlockPos relative, Direction face) {
        var position = helper.absolutePos(relative);
        var hit = new BlockHitResult(Vec3.atCenterOf(position).relative(face, 0.5), face, position, false);
        return player.gameMode.useItemOn(player, player.serverLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
    }

    static boolean achieved(ServerPlayer player, String advancement) {
        var entry = player.server.getAdvancements().get(Cocoon.id("field/" + advancement));
        if (entry == null) throw new IllegalStateException("No advancement field/" + advancement);
        return player.getAdvancements().getOrStartProgress(entry).isDone();
    }

    private record Departure(ServerPlayer player) implements GameTestListener {
        @Override
        public void testStructureLoaded(GameTestInfo test) {}

        @Override
        public void testPassed(GameTestInfo test, GameTestRunner runner) {
            player.server.getPlayerList().remove(player);
        }

        @Override
        public void testFailed(GameTestInfo test, GameTestRunner runner) {
            player.server.getPlayerList().remove(player);
        }

        @Override
        public void testAddedForRerun(GameTestInfo original, GameTestInfo rerun, GameTestRunner runner) {}
    }
}
