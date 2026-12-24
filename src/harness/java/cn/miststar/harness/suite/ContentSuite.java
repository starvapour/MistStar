package cn.miststar.harness.suite;

import cn.miststar.harness.Check;
import cn.miststar.harness.ClientSpec;
import cn.miststar.harness.GameClient;
import cn.miststar.harness.GameServer;
import cn.miststar.harness.Json;
import cn.miststar.harness.ServerSpec;
import cn.miststar.harness.Stage;
import cn.miststar.harness.Suite;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.stream.IntStream;

/** The mod's content as a player meets it: in the creative inventory, in a jukebox and in the landscape of Mist Star. */
public final class ContentSuite implements Suite {
    private static final String STAR = "miststar:mist_star";
    private static final List<String> TABS = List.of("miststar", "building", "materials", "food", "tools", "models", "records", "spawn_eggs");
    private static final int FLOOR = 199;
    /** One of the heights at which the column of the landscape is read. */
    private static final int CHANGED = 50;
    /** How many chunks around the nearest valley are asked for a landmark. */
    private static final int LANDMARK_REACH = 4;

    @Override
    public String name() {
        return "content";
    }

    @Override
    public void run(Stage stage) {
        var spec = ServerSpec.named("server");
        try (var client = stage.start(ClientSpec.named("client"))) {
            var landmark = new JsonObject[1];
            var terrain = new JsonObject[1];
            try (var server = stage.start(spec)) {
                stage.test("creative_tabs", () -> {
                    client.join(server);
                    openCreativeInventory(server, client);
                });
                stage.test("jukebox_takes_and_returns_a_disc", () -> playDisc(server, client));
                stage.test("star_terrain_reaches_the_client", () -> {
                    seeTerrain(server, client);
                    server.command("execute in " + STAR + " run setblock 8 " + CHANGED + " 8 minecraft:sea_lantern");
                    terrain[0] = seeTerrain(server, client);
                });
                stage.test("landmark_is_built", () -> landmark[0] = buildLandmark(server));
            }
            try (var server = stage.start(spec)) {
                stage.test("star_terrain_survives_a_restart", () -> {
                    client.join(server);
                    Check.equal(terrain[0], seeTerrain(server, client), "terrain after the restart");
                });
                stage.test("landmark_is_discovered_after_a_restart", () -> discoverLandmark(server, client, landmark[0]));
            }
        }
    }

    private static void openCreativeInventory(GameServer server, GameClient client) {
        server.command("gamemode creative " + client.playerName());
        client.press("key.inventory");
        client.await("the creative inventory", "screen", Json.object(),
                screen -> screen.getAsJsonObject().has("class") && screen.getAsJsonObject().get("class").getAsString().equals("CreativeModeInventoryScreen"));
        var tabs = client.driver().call("creativeTabs", Json.object()).getAsJsonObject();
        for (String tab : TABS) {
            Check.that(tabs.has("miststar:" + tab), "No tab " + tab + " in " + tabs.keySet());
            Check.that(tabs.get("miststar:" + tab).getAsInt() > 0, "The tab " + tab + " is empty");
        }
        client.press("key.keyboard.escape");
        client.awaitNoScreen();
    }

    private static void playDisc(GameServer server, GameClient client) {
        String name = client.playerName();
        server.command("forceload add 0 0");
        server.command("fill -2 " + FLOOR + " -2 2 " + FLOOR + " 2 minecraft:stone");
        server.command("setblock 0 " + (FLOOR + 1) + " 1 minecraft:jukebox");
        server.command("gamemode survival " + name);
        server.command("clear " + name);
        server.command("tp " + name + " 0.5 " + (FLOOR + 1) + " -0.5 0 45");
        server.command("item replace entity " + name + " weapon.mainhand with miststar:star_eye_disc");
        client.await("the disc in hand", "world", Json.object(), world -> world.getAsJsonObject().get("mainHand").getAsString().equals("miststar:star_eye_disc"));
        client.awaitBlock("minecraft:jukebox", 0, FLOOR + 1, 1);
        client.press("key.use");
        awaitRecord(client, true);
        server.command("execute if block 0 " + (FLOOR + 1) + " 1 minecraft:jukebox[has_record=true]");
        Check.that(server.player(name).getAsJsonArray("inventory").isEmpty(), "The disc is still in the inventory");
        client.press("key.use");
        awaitRecord(client, false);
        server.await("the disc to come out", "entities", Json.object("type", "minecraft:item", "x", 0, "y", FLOOR + 1, "z", 1, "radius", 4),
                items -> !items.getAsJsonArray().isEmpty());
    }

    private static void awaitRecord(GameClient client, boolean inside) {
        client.await("a jukebox with has_record=" + inside, "block", Json.object("x", 0, "y", FLOOR + 1, "z", 1), block -> block.getAsJsonObject()
                .getAsJsonObject("state").getAsJsonObject("Properties").get("has_record").getAsString().equals(Boolean.toString(inside)));
    }

    /** Reads one column of the landscape at both ends. */
    private static JsonObject seeTerrain(GameServer server, GameClient client) {
        String name = client.playerName();
        if (!server.player(name).get("gameMode").getAsString().equals("spectator")) server.command("gamemode spectator " + name);
        server.command("execute in " + STAR + " run tp " + name + " 8.5 150 8.5");
        client.await("Mist Star", "world", Json.object(), world -> world.getAsJsonObject().get("dimension").getAsString().equals(STAR));
        var column = new JsonObject();
        IntStream.rangeClosed(0, 12).map(step -> 20 + 5 * step).forEach(y -> {
            var position = Json.object("x", 8, "y", y, "z", 8, "dimension", STAR);
            var block = server.observer().call("block", position);
            client.await("the block of the server at height " + y, "block", position, block::equals);
            column.add(Integer.toString(y), block);
        });
        Check.that(column.entrySet().stream().map(entry -> entry.getValue().getAsJsonObject().get("id").getAsString()).distinct().count() > 1,
                "The column is all the same: " + column);
        return column;
    }

    /** Lays the old stone path through the nearest valley, while no player is near enough to discover it, and answers with one of its stones. */
    private static JsonObject buildLandmark(GameServer server) {
        var located = server.command("execute in " + STAR + " positioned 8 64 8 run locate biome miststar:tianming_valley").getAsJsonObject();
        var valley = position(located.getAsJsonArray("output").toString());
        for (int x = -LANDMARK_REACH; x <= LANDMARK_REACH; x++) for (int z = -LANDMARK_REACH; z <= LANDMARK_REACH; z++) {
            int blockX = valley[0] + 16 * x;
            int blockZ = valley[1] + 16 * z;
            String area = (blockX - 16) + " " + (blockZ - 16) + " " + (blockX + 16) + " " + (blockZ + 16);
            server.command("execute in " + STAR + " run forceload add " + area);
            for (int side = -16; side <= 16; side += 32)
                server.observer().call("block", Json.object("x", blockX + side, "y", 64, "z", blockZ + side, "dimension", STAR));
            server.observer().call("attempt", Json.object("command",
                    "execute in " + STAR + " run place feature miststar:landmark " + blockX + " 64 " + blockZ,
                    "refusal", "commands.place.feature.failed"));
            var stone = server.observer().call("nearestBlock",
                    Json.object("id", "minecraft:polished_tuff", "x", blockX, "y", 67, "z", blockZ, "radius", 16, "dimension", STAR));
            server.command("execute in " + STAR + " run forceload remove " + area);
            if (!stone.isJsonObject()) continue;
            server.command("save-all flush");
            var record = server.observer().call("savedData", Json.object("name", "miststar_discoveries", "dimension", STAR)).getAsJsonObject();
            Check.that(hasPathNear(record, stone.getAsJsonObject()), "No path is recorded near " + stone + ": " + record);
            return stone.getAsJsonObject();
        }
        throw new AssertionError("No stone path within " + LANDMARK_REACH + " chunks of " + valley[0] + " " + valley[1]);
    }

    /** Whether the mod has recorded a finished path whose middle is close to the stone. A place is one number, as BlockPos packs it. */
    private static boolean hasPathNear(JsonObject record, JsonObject stone) {
        return record.has("lWALK") && record.getAsJsonArray("lWALK").asList().stream().mapToLong(JsonElement::getAsLong)
                .anyMatch(place -> Math.abs((place >> 38) - stone.get("x").getAsLong()) <= 8 && Math.abs((place << 26 >> 38) - stone.get("z").getAsLong()) <= 8);
    }

    /** The x and z in the answer of /locate, which writes the place as [x, y, z]. */
    private static int[] position(String answer) {
        int start = answer.lastIndexOf("[", answer.length() - 2) + 1;
        String[] parts = answer.substring(start, answer.indexOf(']', start)).split(", ");
        return new int[] {Integer.parseInt(parts[0]), Integer.parseInt(parts[2])};
    }

    private static void discoverLandmark(GameServer server, GameClient client, JsonObject stone) {
        String name = client.playerName();
        var discoveries = Json.object("command", "data get entity " + name + " NeoForgeData");
        Check.that(!server.observer().call("command", discoveries).toString().contains("landmark_walk"), "The landmark was discovered from afar");
        server.command("gamemode creative " + name);
        server.command("execute in " + STAR + " run tp " + name + " " + stone.get("x") + ".5 " + (stone.get("y").getAsInt() + 1) + " " + stone.get("z") + ".5");
        server.await("the discovery of the path", "command", discoveries, answer -> answer.toString().contains("landmark_walk"));
    }
}
