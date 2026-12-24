package cn.miststar.harness.suite;

import static cn.miststar.harness.suite.Traveller.COCOON;
import static cn.miststar.harness.suite.Traveller.OVERWORLD;
import static cn.miststar.harness.suite.Traveller.PDA;
import static cn.miststar.harness.suite.Traveller.PLATFORM;
import static cn.miststar.harness.suite.Traveller.STAR;

import cn.miststar.harness.Check;
import cn.miststar.harness.GameClient;
import cn.miststar.harness.GameServer;
import cn.miststar.harness.Json;
import cn.miststar.harness.ServerSpec;
import cn.miststar.harness.Stage;
import com.google.gson.JsonObject;

/** What only the holder of the admin feather can set off, and what of it a restart has to keep. */
record AdminVoyages(Stage stage, GameClient client) {
    private static final String FEATHER = "miststar:admin_feather";
    private static final int GROUND = PLATFORM + 1;
    private static final int LAST_SCENE = 23;
    private static final int TICKS_PER_SCENE = 6000;
    private static final String MARKER = "minecraft:gold_block";

    void run() {
        var spec = ServerSpec.named("admin-server").withAdminFeather().withProperty("difficulty", "peaceful");
        try (var server = stage.start(spec)) {
            var traveller = prepare(server);
            stage.test("weather_needs_the_open_sky", () -> weatherNeedsTheOpenSky(traveller));
            stage.test("truck", () -> truck(traveller));
            stage.test("cocoon_tide_and_moon_origin_survive_a_restart", () -> {
                leaveFromTheOverworld(traveller);
                var before = tide(traveller);
                server.stop();
                try (var restarted = stage.start(spec)) {
                    checkAfterRestart(Traveller.join(restarted, client), before);
                    client.leave();
                }
            });
        }
        try (var server = stage.start(spec)) {
            var traveller = prepare(server);
            stage.test("star_reset", () -> {
                requestReset(traveller);
                server.stop();
                try (var restarted = stage.start(spec)) {
                    checkReset(Traveller.join(restarted, client));
                    client.leave();
                }
            });
        }
    }

    private Traveller prepare(GameServer server) {
        var traveller = Traveller.join(server, client);
        traveller.buildPlatform(OVERWORLD);
        traveller.gameMode("creative");
        traveller.standAt(OVERWORLD, 8.5, GROUND, 8.5, 0, 0);
        traveller.hold(FEATHER);
        return traveller;
    }

    private static void weatherNeedsTheOpenSky(Traveller traveller) {
        traveller.commandIn(OVERWORLD, "fill 6 " + (GROUND + 4) + " 6 10 " + (GROUND + 4) + " 10 minecraft:stone");
        traveller.type("miststar_admin weather vortex");
        traveller.waitTicks(40);
        Check.that(!traveller.hasAdvancement("extreme_weather"), "The storm reached a player under a roof");
        traveller.commandIn(OVERWORLD, "fill 6 " + (GROUND + 4) + " 6 10 " + (GROUND + 4) + " 10 minecraft:air");
        traveller.awaitAdvancement("extreme_weather");
        traveller.type("miststar_admin weather auto");
    }

    private static void truck(Traveller traveller) {
        traveller.type("miststar_admin truck");
        traveller.awaitFirstArrival(STAR);
        traveller.checkStandsSafely();
        traveller.awaitAdvancement("truck");
        traveller.standAt(OVERWORLD, 8.5, GROUND, 8.5, 0, 0);
    }

    /** By way of a moon to the cocoon, where the sky is set to its last scene. */
    private static void leaveFromTheOverworld(Traveller traveller) {
        traveller.type("miststar_admin to_ice");
        traveller.awaitFirstArrival("miststar:shuanglin");
        traveller.type("miststar_admin to_cocoon");
        traveller.awaitFirstArrival(COCOON);
        traveller.type("miststar_admin cocoon_sky watermoon_orbit");
        traveller.waitTicks(200);
    }

    private static void checkAfterRestart(Traveller traveller, JsonObject before) {
        Check.equal(LAST_SCENE, before.get("Target").getAsInt(), "scene that was chosen");
        traveller.checkIsIn(COCOON, "after the restart");
        traveller.type("miststar_admin cocoon_sky station");
        int from = tide(traveller).get("From").getAsInt();
        Check.equal(LAST_SCENE, from / TICKS_PER_SCENE, "scene the next storm started from, at " + from);
        traveller.type("miststar_admin moon_return");
        traveller.awaitArrival(OVERWORLD);
        traveller.checkIsAt(8.5, GROUND, 8.5, "after the moon and the cocoon");
    }

    private static JsonObject tide(Traveller traveller) {
        traveller.server().command("save-all flush");
        return traveller.server().observer().call("savedData", Json.object("dimension", COCOON, "name", "miststar_cocoon_tide")).getAsJsonObject();
    }

    private static void requestReset(Traveller traveller) {
        traveller.buildPlatform(STAR);
        for (String dimension : new String[] {OVERWORLD, STAR}) traveller.commandIn(dimension, "setblock 2 " + GROUND + " 2 " + MARKER);
        Check.that(traveller.hasAdvancement("truck"), "There is no advancement to reset");
        traveller.server().command("op " + traveller.name());
        traveller.type("miststar_admin reset_star");
        traveller.type("miststar_admin reset_star confirm");
        traveller.hold(PDA);
        traveller.openWormhole("depart");
        traveller.waitTicks(120);
        traveller.checkIsIn(OVERWORLD, "with a reset pending");
    }

    private static void checkReset(Traveller traveller) {
        Check.equal(MARKER, traveller.blockIn(OVERWORLD, 2, GROUND, 2), "marker in the Overworld");
        Check.that(!traveller.hasAdvancement("truck"), "The advancement survived the reset");
        traveller.loadPlatform(STAR);
        Check.equal("minecraft:air", traveller.blockIn(STAR, 2, GROUND, 2), "marker on Mist Star");
    }
}
