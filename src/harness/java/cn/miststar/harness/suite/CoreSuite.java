package cn.miststar.harness.suite;

import cn.miststar.harness.Check;
import cn.miststar.harness.ClientSpec;
import cn.miststar.harness.GameClient;
import cn.miststar.harness.GameServer;
import cn.miststar.harness.Json;
import cn.miststar.harness.ServerSpec;
import cn.miststar.harness.Stage;
import cn.miststar.harness.Suite;

/** That a real client and a real server work together at all, before any system of the mod is looked at. */
public final class CoreSuite implements Suite {
    private static final String CUSTOM_BLOCK = "miststar:sea_planks";
    private static final String VANILLA_REFUSAL = "neoforge.network.negotiation.failure.vanilla.client.not_supported";
    private static final int FLOOR = 199;
    /** Its number in the player's inventory menu. */
    private static final int FIRST_HOTBAR_SLOT = 36;

    @Override
    public String name() {
        return "core";
    }

    @Override
    public void run(Stage stage) {
        try (var client = stage.start(ClientSpec.named("client"))) {
            playOnDefaultConfiguration(stage, client);
            refuseVanillaClient(stage, client);
        }
        useAdminFeather(stage);
        tellPlayersApart(stage);
    }

    private static void playOnDefaultConfiguration(Stage stage, GameClient client) {
        var spec = ServerSpec.named("server");
        try (var server = stage.start(spec)) {
            stage.test("default_configuration_join", () -> {
                client.join(server);
                var player = server.player(client.playerName());
                Check.equal(client.world().get("uuid"), player.get("uuid"), "UUID on both ends");
                Check.equal(client.world().get("dimension"), player.get("dimension"), "dimension on both ends");
                Check.that(!hasAdminFeather(server) && !hasAdminFeather(client), "admin_feather is registered although it is off by default");
            });
            stage.test("custom_block_round_trip", () -> {
                buildFloor(server);
                standLookingAtFloor(server, client, CUSTOM_BLOCK);
                client.press("key.use");
                server.awaitBlock(CUSTOM_BLOCK, 0, FLOOR + 1, 1);
                client.awaitBlock(CUSTOM_BLOCK, 0, FLOOR + 1, 1);
                replaceOnServer(server, client, "minecraft:stone");
                replaceOnServer(server, client, CUSTOM_BLOCK);
                client.press("key.attack");
                server.awaitBlock("minecraft:air", 0, FLOOR + 1, 1);
                client.awaitBlock("minecraft:air", 0, FLOOR + 1, 1);
                replaceOnServer(server, client, "minecraft:stone");
            });
            stage.test("shift_click", () -> {
                String name = client.playerName();
                server.command("gamemode survival " + name);
                server.command("clear " + name);
                server.command("item replace entity " + name + " hotbar.0 with minecraft:stone 5");
                client.await("the stone in hand", "world", Json.object(),
                        world -> world.getAsJsonObject().get("mainHand").getAsString().equals("minecraft:stone"));
                client.press("key.inventory");
                client.hold("key.keyboard.left.shift");
                client.clickSlot(FIRST_HOTBAR_SLOT, 0);
                client.release("key.keyboard.left.shift");
                var moved = Json.object("slot", 9, "count", 5, "id", "minecraft:stone");
                server.await("the stack above the hotbar", "player", Json.object("name", name),
                        player -> player.getAsJsonObject().getAsJsonArray("inventory").contains(moved));
                client.press("key.keyboard.escape");
                client.awaitNoScreen();
            });
            stage.test("restart_and_rejoin", () -> {
                String name = client.playerName();
                server.command("setblock 2 " + (FLOOR + 1) + " 2 " + CUSTOM_BLOCK);
                server.command("item replace entity " + name + " hotbar.4 with " + CUSTOM_BLOCK + " 17");
                var before = server.player(name);
                var planks = Json.object("slot", 4, "count", 17, "id", CUSTOM_BLOCK);
                Check.that(before.getAsJsonArray("inventory").contains(planks), "No " + planks + " in " + before.get("inventory"));
                server.stop();
                try (var restarted = stage.start(spec)) {
                    client.join(restarted);
                    var after = restarted.player(name);
                    Check.equal(before.get("uuid"), after.get("uuid"), "UUID after the restart");
                    Check.equal(before.get("inventory"), after.get("inventory"), "inventory after the restart");
                    restarted.awaitBlock(CUSTOM_BLOCK, 2, FLOOR + 1, 2);
                    client.awaitBlock(CUSTOM_BLOCK, 2, FLOOR + 1, 2);
                    client.leave();
                }
            });
        }
    }

    private static void refuseVanillaClient(Stage stage, GameClient client) {
        try (var server = stage.start(ServerSpec.named("plain-server").withoutObserver())) {
            stage.test("vanilla_client_refused", () -> {
                long pid = server.pid();
                var output = stage.joinWithVanillaClient(server);
                Check.that(output.stream().anyMatch(line -> line.strip().endsWith(" " + VANILLA_REFUSAL)),
                        "The vanilla client was not refused with " + VANILLA_REFUSAL + ": " + output);
                client.join(server);
                String joined = client.playerName() + " joined the game";
                server.awaitConsole("the message that " + joined, line -> line.contains(joined));
                Check.that(!server.printed(line -> line.contains(Stage.VANILLA_USERNAME + " joined the game")),
                        "The vanilla client was let in before it was disconnected");
                Check.that(ProcessHandle.of(pid).isPresent(), "The server process was replaced");
                client.leave();
            });
        }
    }

    private static void useAdminFeather(Stage stage) {
        try (var server = stage.start(ServerSpec.named("admin-server").withAdminFeather());
                var client = stage.start(ClientSpec.named("admin-client").withAdminFeather())) {
            stage.test("admin_feather", () -> {
                client.join(server);
                String name = client.playerName();
                buildFloor(server);
                standLookingAtFloor(server, client, "miststar:admin_feather");
                client.press("key.use");
                client.clickDrawn("projection.miststar.land");
                client.clickDrawn("projection.miststar.furball");
                client.awaitNoScreen();
                server.await("a furball on the floor", "entities",
                        Json.object("type", "miststar:furball", "x", 0, "y", FLOOR + 1, "z", 1, "radius", 6),
                        furballs -> !furballs.getAsJsonArray().isEmpty());
                server.command("clear " + name + " miststar:admin_feather");
                server.await("the command to need the feather", "canUse",
                        Json.object("player", name, "command", "miststar_admin furball"), usable -> !usable.getAsBoolean());
                client.leave();
            });
        }
    }

    /** One client after another, each with its own username and game directory. */
    private static void tellPlayersApart(Stage stage) {
        try (var server = stage.start(ServerSpec.named("shared-server").inDevelopment())) {
            stage.test("players_told_apart", () -> {
                String first = visit(stage, server, "Alice");
                String other = visit(stage, server, "Bob");
                String again = visit(stage, server, "Alice");
                Check.that(!first.equals(other), "Alice and Bob share the UUID " + first);
                Check.equal(first, again, "UUID of Alice on her return");
            });
        }
    }

    private static String visit(Stage stage, GameServer server, String username) {
        try (var client = stage.start(ClientSpec.named("client-" + username.toLowerCase()).playing(username))) {
            client.join(server);
            Check.equal(username, client.playerName(), "username");
            String uuid = server.player(username).get("uuid").getAsString();
            client.leave();
            return uuid;
        }
    }

    private static boolean hasAdminFeather(GameServer server) {
        return server.observer().call("registered", Json.object("registry", "minecraft:item", "id", "miststar:admin_feather")).getAsBoolean();
    }

    private static boolean hasAdminFeather(GameClient client) {
        return client.driver().call("registered", Json.object("registry", "minecraft:item", "id", "miststar:admin_feather")).getAsBoolean();
    }

    private static void buildFloor(GameServer server) {
        server.command("forceload add 0 0");
        server.command("fill -6 " + FLOOR + " -6 6 " + FLOOR + " 6 minecraft:grass_block");
    }

    /** Has the server change the block the client just worked on, which the client cannot have predicted. */
    private static void replaceOnServer(GameServer server, GameClient client, String block) {
        server.command("setblock 0 " + (FLOOR + 1) + " 1 " + block);
        client.awaitBlock(block, 0, FLOOR + 1, 1);
    }

    /** Puts the player in creative mode with the item in hand, looking at the floor one block to the south. */
    private static void standLookingAtFloor(GameServer server, GameClient client, String item) {
        String name = client.playerName();
        server.command("gamemode creative " + name);
        server.command("tp " + name + " 0.5 " + (FLOOR + 1) + " 0.5 0 60");
        server.command("item replace entity " + name + " weapon.mainhand with " + item);
        client.await("the player at its place with " + item, "world", Json.object(), world -> {
            var player = world.getAsJsonObject();
            return player.get("mainHand").getAsString().equals(item) && Math.abs(player.get("xRot").getAsDouble() - 60) < 0.1
                    && Math.abs(player.get("y").getAsDouble() - FLOOR - 1) < 0.1;
        });
        client.awaitBlock("minecraft:grass_block", 0, FLOOR, 1);
    }
}
