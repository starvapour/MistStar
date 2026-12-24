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
import java.util.HashSet;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.StreamSupport;

/** What the world remembers of residents and bosses across a restart. */
public final class CreaturesSuite implements Suite {
    private static final String COCOON = "miststar:past_cocoon";
    private static final String STAR = "miststar:mist_star";
    private static final int FLOOR = 199;
    /** Two places on the floor, one used before the restart and one after it. */
    private static final int BEFORE = 0, AFTER = 8;

    @Override
    public String name() {
        return "creatures";
    }

    @Override
    public void run(Stage stage) {
        rememberResidents(stage);
        rememberVisitor(stage);
    }

    /**
     * Records something of each kind, restarts, and records another. The file then holds both only if the server had
     * read the first one back.
     */
    private static void rememberResidents(Stage stage) {
        var spec = ServerSpec.named("server");
        try (var server = stage.start(spec)) {
            buildFloor(server);
            registerAltar(server, BEFORE);
            loseResident(server, BEFORE);
            defeatChangming(server, BEFORE);
            emptyDen(server, BEFORE);
            server.stop();
            try (var restarted = stage.start(spec)) {
                emptyDen(restarted, AFTER);
                registerAltar(restarted, AFTER);
                loseResident(restarted, AFTER);
                defeatChangming(restarted, AFTER);
                restarted.command("save-all flush");
                stage.test("settlements_survive_restart", () -> Check.equal(positions(BEFORE, AFTER),
                        longs(saved(restarted, "minecraft:overworld", "miststar_settlements").get("altar")), "altars on the map"));
                stage.test("vacancies_survive_restart", () -> Check.equal(positions(BEFORE, AFTER),
                        homes(saved(restarted, "minecraft:overworld", "miststar_city_vacancies"), "Vacancies"), "vacant homes"));
                stage.test("changming_return_survives_restart", () -> Check.equal(positions(BEFORE, AFTER),
                        homes(saved(restarted, "minecraft:overworld", "miststar_changming_return"), "Halls"), "halls without Changming"));
                stage.test("dens_survive_restart", () -> Check.equal(positions(BEFORE, AFTER),
                        dens(saved(restarted, "minecraft:overworld", "miststar_wall_dens")), "dens at rest"));
            }
        }
    }

    private static void registerAltar(GameServer server, int x) {
        long home = position(x);
        summon(server, "qiyue_priest", x, "Settlement:\"ALTAR\",HomePos:" + home + "L,Workstation:" + home + "L");
        server.command("kill @e[type=miststar:qiyue_priest]");
    }

    private static void loseResident(GameServer server, int x) {
        long home = position(x);
        summon(server, "qiyue_guard", x, "CityJob:\"resident\",CityLevel:\"minecraft:overworld\",HomePos:" + home + "L,Workstation:" + home + "L");
        server.command("kill @e[type=miststar:qiyue_guard]");
    }

    private static void defeatChangming(GameServer server, int x) {
        summonChangming(server, x);
        server.command("kill @e[type=miststar:changming]");
    }

    /** The game removes the creature of a den once it is outside the Great Wall, and then lets the den rest for a minute. */
    private static void emptyDen(GameServer server, int x) {
        summon(server, "silkfoot", x, "NeoForgeData:{MiststarWallDen:" + position(x) + "L}");
        server.await("the removal of the den's creature", "entities",
                Json.object("type", "miststar:silkfoot", "x", x, "y", FLOOR, "z", 0, "radius", 32), found -> found.getAsJsonArray().isEmpty());
    }

    private static void summonChangming(GameServer server, int x) {
        summon(server, "changming", x, "NeuralHall:" + position(x) + "L,HallDirection:0");
    }

    private static void summon(GameServer server, String type, int x, String data) {
        server.command("summon miststar:" + type + " " + x + ".5 " + (FLOOR + 1) + " 0.5 {" + data + "}");
    }

    /** A player visits Xinglan, leaves a battle just before its end, and finds out after a restart what is still known. */
    private static void rememberVisitor(Stage stage) {
        var spec = ServerSpec.named("visit-server");
        try (var client = stage.start(ClientSpec.named("client")); var server = stage.start(spec)) {
            buildTeaHouse(server);
            client.join(server);
            String player = client.playerName();
            goToIsland(server, client, player);
            int clothes = clothesOnIsland(server);
            leaveBattleBeforeVictory(server, client, player);
            server.stop();
            try (var restarted = stage.start(spec)) {
                client.join(restarted);
                stage.test("victory_survives_restart", () -> restarted.command(
                        "execute if entity @a[name=" + player + ",advancements={miststar:field/changming_defeated=true}]"));
                stage.test("discoveries_survive_restart", () -> discoverTeaHouse(restarted, player));
                stage.test("xinglan_survives_restart", () -> {
                    // Xinglan appears only to visitors who are not spectators, and only then picks clothes if she knows of none.
                    restarted.command("gamemode spectator " + player);
                    goToIsland(restarted, client, player);
                    Check.equal(1 - clothes, savedClothes(restarted), "clothes chosen before Xinglan appears");
                    restarted.command("gamemode survival " + player);
                    Check.equal(1 - clothes, clothesOnIsland(restarted), "clothes on the second visit");
                });
                client.leave();
            }
        }
    }

    /**
     * Has the world generator's own feature build a tea house on a platform high above Mist Star. With the seed of the
     * test servers, the chunk is one where a tea house may stand, and no other kind of settlement.
     */
    private static void buildTeaHouse(GameServer server) {
        String onStar = "execute in " + STAR + " run ";
        server.command(onStar + "forceload add -40 20 -9 50");
        server.command(onStar + "fill -40 249 20 -9 250 50 minecraft:stone");
        server.command(onStar + "fillbiome -40 246 20 -9 262 50 miststar:prairie");
        server.command(onStar + "place feature miststar:settlement -24 251 40");
    }

    private static void discoverTeaHouse(GameServer server, String player) {
        String atlas = "entity " + player + " NeoForgeData.PlayerPersisted.\"miststar:survey\"";
        server.command("execute unless data " + atlas + ".site_tea");
        server.command("execute in " + STAR + " run tp " + player + " -23.5 258 33.5");
        server.await("the discovery of the tea house", "command", Json.object("command", "data get " + atlas),
                answer -> answer.getAsJsonObject().get("output").toString().contains("site_tea"));
    }

    private static void goToIsland(GameServer server, GameClient client, String player) {
        server.command("execute in " + COCOON + " run tp " + player + " 0.5 67 12.5");
        awaitDimension(client, COCOON);
    }

    private static void awaitDimension(GameClient client, String dimension) {
        client.await("arrival in " + dimension, "world", Json.object(),
                world -> world.getAsJsonObject().get("dimension").getAsString().equals(dimension));
        client.awaitNoScreen();
    }

    /** Time stands still while the player leaves, since Changming gives up a battle without players within five ticks. */
    private static void leaveBattleBeforeVictory(GameServer server, GameClient client, String player) {
        buildFloor(server);
        server.command("effect give " + player + " minecraft:resistance infinite 4");
        server.command("execute in minecraft:overworld run tp " + player + " 5.5 " + (FLOOR + 1) + " 3.5");
        awaitDimension(client, "minecraft:overworld");
        summonChangming(server, BEFORE);
        String hit = "damage @e[type=miststar:changming,limit=1] ";
        server.command(hit + "40 minecraft:player_attack by " + player);
        server.command("tick freeze");
        client.leave();
        server.await("the server without " + player, "entities",
                Json.object("type", "minecraft:player", "x", 0, "y", FLOOR, "z", 0, "radius", 16), found -> found.getAsJsonArray().isEmpty());
        server.command(hit + "100000 minecraft:generic");
    }

    private static int clothesOnIsland(GameServer server) {
        server.await("Xinglan alone on the island", "entities",
                Json.object("dimension", COCOON, "type", "miststar:xinglan", "x", 0, "y", 67, "z", 0, "radius", 32),
                found -> found.getAsJsonArray().size() == 1);
        return savedClothes(server);
    }

    private static int savedClothes(GameServer server) {
        server.command("save-all flush");
        return saved(server, COCOON, "miststar_xinglan").get("Skin").getAsInt();
    }

    private static void buildFloor(GameServer server) {
        server.command("forceload add -16 -16 16 16");
        server.command("fill -12 " + FLOOR + " -12 12 " + FLOOR + " 12 minecraft:stone");
    }

    private static JsonObject saved(GameServer server, String dimension, String name) {
        return server.observer().call("savedData", Json.object("dimension", dimension, "name", name)).getAsJsonObject();
    }

    private static Set<Long> homes(JsonObject data, String list) {
        return numbers(data.get(list), row -> row.getAsJsonObject().get("Home").getAsLong());
    }

    /** Every den is followed by the time its rest ends. */
    private static Set<Long> dens(JsonObject data) {
        var slots = data.getAsJsonArray("Slots");
        return new HashSet<>(IntStream.range(0, slots.size() / 2).mapToObj(den -> slots.get(2 * den).getAsLong()).toList());
    }

    private static Set<Long> longs(JsonElement array) {
        return numbers(array, JsonElement::getAsLong);
    }

    private static Set<Long> numbers(JsonElement array, Function<JsonElement, Long> read) {
        return new HashSet<>(StreamSupport.stream(array.getAsJsonArray().spliterator(), false).map(read).toList());
    }

    private static Set<Long> positions(int... xs) {
        return new HashSet<>(LongStream.of(position(xs[0]), position(xs[1])).boxed().toList());
    }

    /** The block above the floor at x and z 0, packed as the game packs it: 26 bits x, 26 bits z, 12 bits y. */
    private static long position(int x) {
        return (long) x << 38 | FLOOR + 1;
    }
}
