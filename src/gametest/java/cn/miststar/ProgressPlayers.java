package cn.miststar;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Survival players whose client accepts every payload of the mod. The server does not run their player tick. */
final class ProgressPlayers {
    private ProgressPlayers() {}

    /** A new player with an empty inventory at the north edge of the test, looking south. */
    static ServerPlayer join(GameTestHelper helper) {
        var level = helper.getLevel();
        var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "progress-player"), false);
        var player = new ServerPlayer(level.getServer(), level, cookie.gameProfile(), cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        stand(helper, player, new Vec3(2.5, 1, 0.5));
        return player;
    }

    static void leave(ServerPlayer player) {
        player.server.getPlayerList().remove(player);
    }

    /** Runs a test that needs one player and no time. */
    static void with(GameTestHelper helper, Consumer<ServerPlayer> test) {
        var player = join(helper);
        try {
            test.accept(player);
        } finally {
            leave(player);
        }
        helper.succeed();
    }

    static void stand(GameTestHelper helper, ServerPlayer player, Vec3 position) {
        var absolute = helper.absoluteVec(position);
        player.moveTo(absolute.x, absolute.y, absolute.z, 0, 0);
        player.setOnGround(true);
    }

    static ItemStack stack(String name) {
        return stack(name, 1);
    }

    static ItemStack stack(String name, int count) {
        var id = Cocoon.id(name);
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(id).orElseThrow(() -> new IllegalStateException(id + " is not registered")), count);
    }

    /** Puts the item into the inventory and lets the survey notice it. */
    static void obtain(ServerPlayer player, String name) {
        player.getInventory().add(stack(name));
        Survey.inventory(player);
    }

    /** The payloads of a kind that were sent to the player so far. */
    static <T extends CustomPacketPayload> List<T> sent(ServerPlayer player, Class<T> kind) {
        var connection = player.connection.getConnection();
        connection.flushChannel();
        return ((EmbeddedChannel) connection.channel()).outboundMessages().stream()
                .filter(ClientboundCustomPayloadPacket.class::isInstance).map(ClientboundCustomPayloadPacket.class::cast)
                .map(ClientboundCustomPayloadPacket::payload).filter(kind::isInstance).map(kind::cast).toList();
    }

    static List<String> recentScans(ServerPlayer player) {
        return persisted(player).getList("miststar:recent_scans", Tag.TAG_STRING).stream().map(Tag::getAsString).toList();
    }

    static CompoundTag persisted(ServerPlayer player) {
        return player.getPersistentData().getCompound(ServerPlayer.PERSISTED_NBT_TAG);
    }

    static boolean awarded(ServerPlayer player, String name) {
        var advancement = player.server.getAdvancements().get(Cocoon.id("field/" + name));
        if (advancement == null) throw new IllegalStateException("No advancement field/" + name);
        return player.getAdvancements().getOrStartProgress(advancement).isDone();
    }
}
