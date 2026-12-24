package cn.miststar.harness.suite;

import cn.miststar.harness.Check;
import cn.miststar.harness.GameClient;
import cn.miststar.harness.GameServer;
import cn.miststar.harness.Json;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.List;
import java.util.Map;

/** The player of the travel cases: what is prepared for it, what it does itself, and where that leaves it. */
record Traveller(GameServer server, GameClient client, String name) {
    static final String OVERWORLD = "minecraft:overworld";
    static final String STAR = "miststar:mist_star";
    static final String COCOON = "miststar:past_cocoon";
    static final String PDA = "miststar:pda";
    /** Height of the surface of every platform, above all terrain. */
    static final int PLATFORM = 240;

    private static final int GENERATION_TICKS = 3000;
    private static final List<String> HARMFUL_FLOORS = List.of("minecraft:magma_block", "minecraft:cactus", "minecraft:campfire", "minecraft:soul_campfire");
    private static final List<String> HARMFUL_TO_TOUCH = List.of("minecraft:fire", "minecraft:soul_fire", "minecraft:powder_snow", "minecraft:sweet_berry_bush", "minecraft:lava_cauldron");
    private static final String GENERATION = "new terrain is generated first";

    static Traveller join(GameServer server, GameClient client) {
        client.join(server);
        var traveller = new Traveller(server, client, client.playerName());
        for (var rule : Map.of("doMobSpawning", false, "keepInventory", true, "naturalRegeneration", false, "doFireTick", false).entrySet())
            server.observer().call("gamerule", Json.object("name", rule.getKey(), "value", rule.getValue()));
        return traveller;
    }

    /** Loads the chunk at 0, 0 of a level and keeps it loaded, with everything in it as it is. */
    void loadPlatform(String dimension) {
        server.observer().call("keepLoaded", Json.object("dimension", dimension, "chunkX", 0, "chunkZ", 0));
        server.observer().awaitLong("the chunk at 0, 0 of " + dimension, "block", Json.object("dimension", dimension, "x", 0, "y", PLATFORM, "z", 0),
                block -> true, GENERATION_TICKS, GENERATION);
    }

    /** Builds a grass platform over the whole chunk at 0, 0 of a level, with nothing on it, and keeps the chunk loaded. */
    void buildPlatform(String dimension) {
        loadPlatform(dimension);
        String space = "fill 0 " + PLATFORM + " 0 15 " + (PLATFORM + 20) + " 15 ";
        // The command fails when it changes nothing, so the space is filled before it is emptied.
        commandIn(dimension, space + "minecraft:barrier");
        commandIn(dimension, space + "minecraft:air");
        commandIn(dimension, "fill 0 " + PLATFORM + " 0 15 " + PLATFORM + " 15 minecraft:grass_block");
    }

    void commandIn(String dimension, String command) {
        server.command("execute in " + dimension + " run " + command);
    }

    void gameMode(String mode) {
        if (!state().get("gameMode").getAsString().equals(mode)) server.command("gamemode " + mode + " " + name);
    }

    /** Puts an item, with components in square brackets if it needs any, in the main hand. */
    void hold(String item) {
        server.command("item replace entity " + name + " weapon.mainhand with " + item);
        String id = item.split("\\[")[0];
        client.await(id + " in hand", "world", Json.object(), world -> world.getAsJsonObject().get("mainHand").getAsString().equals(id));
    }

    void standAt(String dimension, double x, double y, double z, int yaw, int pitch) {
        commandIn(dimension, "tp " + name + " " + x + " " + y + " " + z + " " + yaw + " " + pitch);
        client.await("the player at " + x + " " + y + " " + z + " of " + dimension, "world", Json.object(), world -> {
            var player = world.getAsJsonObject();
            return player.get("dimension").getAsString().equals(dimension) && distance(player, x, y, z) < 1.5
                    && Math.abs(player.get("xRot").getAsDouble() - pitch) < 1;
        });
        client.awaitNoScreen();
    }

    /** Opens the terminal in hand and clicks its wormhole, whose label names where it leads: depart, return or home. */
    void openWormhole(String route) {
        client.press("key.use");
        client.clickDrawn("atlas.miststar." + route);
        client.awaitNoScreen();
    }

    /** Waits for an arrival where the terrain already exists. */
    void awaitArrival(String dimension) {
        server.await(name + " in " + dimension, "player", Json.object("name", name), player -> isIn(player, dimension));
        awaitClientIn(dimension);
    }

    /** Waits for the first arrival in a level. */
    void awaitFirstArrival(String dimension) {
        server.observer().awaitLong(name + " in " + dimension, "player", Json.object("name", name), player -> isIn(player, dimension),
                GENERATION_TICKS, GENERATION);
        awaitClientIn(dimension);
    }

    private static boolean isIn(JsonElement player, String dimension) {
        return player.getAsJsonObject().get("dimension").getAsString().equals(dimension);
    }

    private void awaitClientIn(String dimension) {
        client.await("the client in " + dimension, "world", Json.object(), world -> isIn(world, dimension));
        client.awaitNoScreen();
    }

    /** Types a command into the chat, as the commands of the admin feather only answer the player who holds it. */
    void type(String command) {
        client.press("key.chat");
        client.fill(0, "/" + command);
        client.press("key.keyboard.enter");
        client.awaitNoScreen();
    }

    void respawn() {
        client.click("deathScreen.respawn");
        client.awaitNoScreen();
    }

    void waitTicks(int ticks) {
        long end = gameTime() + ticks;
        server.await(ticks + " ticks to pass", "command", Json.object("command", "time query gametime"), answer -> result(answer.getAsJsonObject()) >= end);
    }

    private long gameTime() {
        return result(server.command("time query gametime").getAsJsonObject());
    }

    private static long result(JsonObject answer) {
        return answer.get("result").getAsLong();
    }

    JsonObject state() {
        return server.player(name);
    }

    double health() {
        return state().get("health").getAsDouble();
    }

    void checkIsIn(String dimension, String when) {
        Check.equal(dimension, state().get("dimension").getAsString(), "dimension " + when);
    }

    void checkIsAt(double x, double y, double z, String when) {
        var state = state();
        Check.that(distance(state, x, y, z) < .3, "Not at " + x + " " + y + " " + z + " " + when + ": " + state);
    }

    /**
     * Fails unless the player's box has a collision right below it, none within it and no liquid in it, and neither the block
     * below nor those the box touches are on the lists of harmful ones. Other harmful blocks go unnoticed.
     */
    void checkStandsSafely() {
        var footing = server.observer().call("footing", Json.object("name", name)).getAsJsonObject();
        var touched = footing.get("touched").getAsJsonArray();
        boolean safe = footing.get("supported").getAsBoolean() && !footing.get("obstructed").getAsBoolean() && !footing.get("inLiquid").getAsBoolean()
                && !HARMFUL_FLOORS.contains(footing.get("floor").getAsString())
                && HARMFUL_TO_TOUCH.stream().noneMatch(block -> touched.contains(new JsonPrimitive(block)));
        Check.that(safe, "Not a footing the check accepts: " + footing + " at " + state());
    }

    String blockIn(String dimension, int x, int y, int z) {
        return server.observer().call("block", Json.object("dimension", dimension, "x", x, "y", y, "z", z)).getAsJsonObject().get("id").getAsString();
    }

    int entitiesIn(String dimension, String type, int x, int y, int z, int radius) {
        return server.observer().call("entities", Json.object("dimension", dimension, "type", type, "x", x, "y", y, "z", z, "radius", radius))
                .getAsJsonArray().size();
    }

    /** @param conditions options of a target selector, such as nbt={OnGround:1b} */
    boolean matches(String conditions) {
        return server.observer().call("count", selector(conditions)).getAsInt() == 1;
    }

    void awaitMatch(String what, String conditions, boolean expected) {
        server.await(what, "count", selector(conditions), count -> count.getAsInt() == (expected ? 1 : 0));
    }

    private JsonObject selector(String conditions) {
        return Json.object("selector", "@a[name=" + name + "," + conditions + "]");
    }

    boolean hasAdvancement(String id) {
        return matches(advancement(id));
    }

    void awaitAdvancement(String id) {
        awaitMatch("advancement " + id, advancement(id), true);
    }

    private static String advancement(String id) {
        return "advancements={miststar:field/" + id + "=true}";
    }

    static String effect(String id) {
        return "nbt={active_effects:[{id:\"" + id + "\"}]}";
    }

    static String heldItem(String components) {
        return "nbt={SelectedItem:{components:{" + components + "}}}";
    }

    private static double distance(JsonObject position, double x, double y, double z) {
        return Math.hypot(Math.hypot(position.get("x").getAsDouble() - x, position.get("y").getAsDouble() - y), position.get("z").getAsDouble() - z);
    }
}
