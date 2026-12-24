package cn.miststar;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Logged-in survival players without a client. The game does not tick their bodies; {@link #pass} does. */
final class CreaturesTestPlayer {
    private static final int SPAWN_PROTECTION_TICKS = 60;

    private CreaturesTestPlayer() {}

    static ServerPlayer join(ServerLevel level, Vec3 position) {
        return join(level, position, UUID.randomUUID());
    }

    static ServerPlayer join(ServerLevel level, Vec3 position, UUID id) {
        var profile = new GameProfile(id, "c" + id.toString().substring(0, 8));
        var cookie = CommonListenerCookie.createInitial(profile, false);
        var player = new ServerPlayer(level.getServer(), level.getServer().overworld(), profile, cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        for (int tick = 0; tick < SPAWN_PROTECTION_TICKS; tick++) player.tick();
        move(player, level, position);
        return player;
    }

    static void move(ServerPlayer player, ServerLevel level, Vec3 position) {
        player.teleportTo(level, position.x, position.y, position.z, 0, 0);
        player.hasChangedDimension();
    }

    static void leave(ServerPlayer player) {
        player.server.getPlayerList().remove(player);
    }

    static void pass(ServerPlayer player, int ticks) {
        for (int tick = 0; tick < ticks; tick++) {
            player.tickCount++;
            player.doTick();
        }
    }

    static ItemStack hold(ServerPlayer player, Item item, int count) {
        var stack = new ItemStack(item, count);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        return stack;
    }

    static boolean achieved(ServerPlayer player, String advancement) {
        var entry = player.server.getAdvancements().get(Cocoon.id("field/" + advancement));
        if (entry == null) throw new IllegalStateException("No advancement field/" + advancement);
        return player.getAdvancements().getOrStartProgress(entry).isDone();
    }
}
