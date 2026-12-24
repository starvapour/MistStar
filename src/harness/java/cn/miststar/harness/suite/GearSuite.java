package cn.miststar.harness.suite;

import cn.miststar.harness.Check;
import cn.miststar.harness.ClientSpec;
import cn.miststar.harness.GameClient;
import cn.miststar.harness.GameServer;
import cn.miststar.harness.Json;
import cn.miststar.harness.ServerSpec;
import cn.miststar.harness.Stage;
import cn.miststar.harness.Suite;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** Gear in the hands of a real player. */
public final class GearSuite implements Suite {
    private static final int FLOOR = 199;
    private static final int GROUND = FLOOR + 1;
    private static final String STAR = "miststar:mist_star";
    private static final String GOLEM = "minecraft:iron_golem";

    @Override
    public String name() {
        return "gear";
    }

    @Override
    public void run(Stage stage) {
        try (var server = stage.start(ServerSpec.named("pillow-server"));
                var client = stage.start(ClientSpec.named("pillow-client"))) {
            stage.test("pillow_keeps_spawn", () -> sleepOnPillow(server, client));
        }
        var spec = ServerSpec.named("archive-server");
        try (var client = stage.start(ClientSpec.named("archive-client")); var server = stage.start(spec)) {
            stage.test("stasis_archive_restart", () -> {
                client.join(server);
                String golem = captureGolem(server, client);
                String token = heldToken(server, client);
                client.leave();
                server.stop();
                try (var restarted = stage.start(spec)) {
                    client.join(restarted);
                    release(restarted, client, golem);
                    client.leave();
                }
                try (var restarted = stage.start(spec)) {
                    client.join(restarted);
                    refuseCopy(restarted, client, token);
                    client.leave();
                }
            });
        }
        try (var server = stage.start(ServerSpec.named("serpent-server"));
                var client = stage.start(ClientSpec.named("serpent-client"))) {
            stage.test("twin_saw_serpent_drawn", () -> {
                client.join(server);
                meetSerpent(server, client);
                client.leave();
            });
        }
    }

    /** A bed sets the spawn point, unless the player lies down with the pillow. */
    private static void sleepOnPillow(GameServer server, GameClient client) {
        client.join(server);
        String name = client.playerName();
        server.command("gamerule playersSleepingPercentage 101");
        server.command("time set midnight");
        server.command("gamemode creative " + name);
        buildFloor(server, STAR);
        look(server, client, STAR, 60, "minecraft:red_bed");
        client.press("key.use");
        server.awaitSuccess("execute in " + STAR + " if block 0 " + GROUND + " 2 minecraft:red_bed[part=head]");
        server.command("gamemode survival " + name);
        server.command("execute in " + STAR + " run spawnpoint " + name + " 3 " + GROUND + " 3");

        look(server, client, STAR, 60, "miststar:bellhart_pillow");
        client.press("key.use");
        server.awaitSuccess("execute if data entity " + name + " SleepingX");
        Check.that(spawnsAt(server, name, 3, 3, true), "The spawn point is no longer the one from before the pillow");
        Check.that(server.succeeds(holds(name, "miststar:bellhart_pillow[damage=1]")), "The pillow did not wear");
        client.click("multiplayer.stopSleeping");
        client.awaitNoScreen();

        look(server, client, STAR, 60, "minecraft:stick");
        client.press("key.use");
        server.awaitSuccess("execute if data entity " + name + " SleepingX");
        Check.that(spawnsAt(server, name, 0, 2, false), "Without the pillow the spawn point is not the head of the bed");
        client.click("multiplayer.stopSleeping");
        client.awaitNoScreen();
        client.leave();
    }

    /** @param forced whether the player respawns there without a bed */
    private static boolean spawnsAt(GameServer server, String name, int x, int z, boolean forced) {
        return server.succeeds("execute if data entity " + name + " {SpawnX:" + x + ",SpawnY:" + GROUND + ",SpawnZ:" + z
                + ",SpawnDimension:\"" + STAR + "\",SpawnForced:" + forced + "}");
    }

    private static void buildFloor(GameServer server, String dimension) {
        String in = "execute in " + dimension + " run ";
        load(server, dimension, 1);
        server.command(in + "fill -6 " + FLOOR + " -6 6 " + FLOOR + " 6 minecraft:stone");
        server.tryCommand(in + "fill -6 " + GROUND + " -6 6 " + (GROUND + 5) + " 6 minecraft:air");
    }

    /** Keeps the chunks around the origin loaded and waits until they are. */
    private static void load(GameServer server, String dimension, int radius) {
        int start = -16 * radius;
        int end = 16 * radius - 1;
        server.command("execute in " + dimension + " run forceload add " + start + " " + start + " " + end + " " + end);
        for (int x = start; x < end; x += 16) for (int z = start; z < end; z += 16)
            server.observer().call("block", Json.object("dimension", dimension, "x", x, "y", FLOOR, "z", z));
    }

    /** Leaves the player with two jars that claim to hold the same golem, whose UUID is the answer. */
    private static String captureGolem(GameServer server, GameClient client) {
        String name = client.playerName();
        buildFloor(server, "minecraft:overworld");
        look(server, client, "minecraft:overworld", 0, "miststar:stasis_jar");
        server.command("summon " + GOLEM + " 0.5 " + GROUND + " 2.5 {NoAI:1b,Health:3f,PersistenceRequired:1b}");
        String golem = golems(server).get(0).getAsJsonObject().get("uuid").getAsString();
        String filled = holds(name, "miststar:filled_stasis_jar");
        for (int attempt = 0; attempt < 20 && !server.succeeds(filled); attempt++) client.press("key.use");
        Check.that(server.succeeds(filled), "The golem is not in the jar");
        Check.that(golems(server).isEmpty(), "The captured golem is still there");
        server.command("item replace entity " + name + " hotbar.1 from entity " + name + " weapon.mainhand");
        return golem;
    }

    /** The StasisToken of the held jar, as the game prints it. */
    private static String heldToken(GameServer server, GameClient client) {
        String answer = server.command("data get entity " + client.playerName() + " SelectedItem.components.\"minecraft:custom_data\".StasisToken")
                .getAsJsonObject().getAsJsonArray("output").get(0).getAsString();
        return answer.substring(answer.indexOf("[I;"));
    }

    private static void release(GameServer server, GameClient client, String golem) {
        String name = client.playerName();
        unlockAndRelease(server, client);
        server.await("the golem from before the restart", "entities", golemsAround(), found -> found.getAsJsonArray().size() == 1
                && found.getAsJsonArray().get(0).getAsJsonObject().get("uuid").getAsString().equals(golem));
        Check.that(server.succeeds("execute if data entity " + golem + " {Health:3f}"), "The golem came back with another health");
        Check.that(server.succeeds(holds(name, "miststar:spent_stasis_jar")), "The jar is not spent");
        server.command("kill " + golem);
        server.await("the golem gone", "entities", golemsAround(), found -> found.getAsJsonArray().isEmpty());
    }

    private static void refuseCopy(GameServer server, GameClient client, String token) {
        String name = client.playerName();
        client.press("key.hotbar.2");
        unlockAndRelease(server, client);
        client.await("the refusal of a jar whose golem is gone", "actionBar", Json.object(),
                message -> message.getAsJsonObject().get("key").getAsString().equals("jar.miststar.missing"));
        Check.that(golems(server).isEmpty(), "The copied jar released a second golem");
        Check.that(server.succeeds(holds(name, "miststar:filled_stasis_jar[custom_data~{StasisToken:" + token + "}]")),
                "The copied jar no longer claims to hold the golem");
    }

    private static void unlockAndRelease(GameServer server, GameClient client) {
        String name = client.playerName();
        String jar = "miststar:filled_stasis_jar";
        turn(server, client, "minecraft:overworld", -90, jar);
        client.hold("key.sneak");
        awaitSneaking(server, name, true);
        client.press("key.use");
        server.awaitSuccess(holds(name, jar + "[custom_data~{StasisUnlocked:1b}]"));
        client.release("key.sneak");
        awaitSneaking(server, name, false);
        turn(server, client, "minecraft:overworld", 35, jar);
        server.await("the jar in the hand usable again", "player", Json.object("name", name),
                player -> !player.getAsJsonObject().get("mainHandCoolingDown").getAsBoolean());
        client.press("key.use");
    }

    /** The two serpents of a pair are separate animals that share one model, of which each shows its own half. */
    private static void meetSerpent(GameServer server, GameClient client) {
        buildFloor(server, "minecraft:overworld");
        look(server, client, "minecraft:overworld", 20, "minecraft:stick");
        server.command("summon miststar:twin_saw_serpent 0.5 " + GROUND + " 3.5 {NoAI:1b}");
        awaitNameTag(client, "miststar:twin_saw_serpent", 0);
    }

    /** The condition that the player has such an item in the main hand. */
    private static String holds(String name, String item) {
        return "execute if items entity " + name + " weapon.mainhand " + item;
    }

    private static void awaitSneaking(GameServer server, String name, boolean sneaking) {
        server.await(name + (sneaking ? " sneaking" : " standing up"), "player", Json.object("name", name),
                player -> player.getAsJsonObject().get("sneaking").getAsBoolean() == sneaking);
    }

    private static void look(GameServer server, GameClient client, String dimension, int pitch, String item) {
        server.command("item replace entity " + client.playerName() + " weapon.mainhand with " + item);
        turn(server, client, dimension, pitch, item);
    }

    private static void turn(GameServer server, GameClient client, String dimension, int pitch, String item) {
        server.command("execute in " + dimension + " run tp " + client.playerName() + " 0.5 " + GROUND + " 0.5 0 " + pitch);
        client.await("the player in " + dimension + " looking " + pitch + " degrees down with " + item, "world", Json.object(), world -> {
            var player = world.getAsJsonObject();
            return player.get("dimension").getAsString().equals(dimension) && player.get("mainHand").getAsString().equals(item)
                    && Math.abs(player.get("xRot").getAsDouble() - pitch) < 0.1 && Math.abs(player.get("y").getAsDouble() - GROUND) < 0.1;
        });
        client.awaitBlock("minecraft:stone", 0, FLOOR, 2);
        client.awaitNoScreen();
    }

    /** How many finished frames had a name tag event of such an entity. */
    private static int nameTagFrames(JsonElement drawn, String entity) {
        var frames = drawn.getAsJsonObject().getAsJsonObject("entities").get(entity);
        return frames == null ? 0 : frames.getAsInt();
    }

    private static void awaitNameTag(GameClient client, String entity, int before) {
        client.await("a finished frame with a name tag event of " + entity, "drawn", Json.object(), drawn -> nameTagFrames(drawn, entity) > before);
    }

    private static JsonObject golemsAround() {
        return Json.object("type", GOLEM, "x", 0, "y", GROUND, "z", 2, "radius", 16);
    }

    private static JsonArray golems(GameServer server) {
        return server.observer().call("entities", golemsAround()).getAsJsonArray();
    }
}
