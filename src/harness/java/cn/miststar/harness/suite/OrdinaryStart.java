package cn.miststar.harness.suite;

import static cn.miststar.harness.suite.Traveller.COCOON;
import static cn.miststar.harness.suite.Traveller.OVERWORLD;
import static cn.miststar.harness.suite.Traveller.PDA;
import static cn.miststar.harness.suite.Traveller.PLATFORM;
import static cn.miststar.harness.suite.Traveller.STAR;

import cn.miststar.harness.Check;
import cn.miststar.harness.Json;
import cn.miststar.harness.Stage;
import java.util.List;
import java.util.Map;

/** A survival player whose world is an ordinary Overworld, from which Mist Star is a dimension apart. */
record OrdinaryStart(Stage stage, Traveller traveller) {
    private static final int GROUND = PLATFORM + 1;
    /** The longest flight takes 84 ticks. */
    private static final int LONGER_THAN_ANY_FLIGHT = 120;
    private static final String RING = "miststar:space_rift_ring";
    private static final String RING_WITH_ANCHOR = RING + "[minecraft:container=[{slot:0,item:{id:\"miststar:past_cocoon_anchor\",count:1}}]]";
    private static final String RADIATION = Traveller.effect("miststar:radiation");

    void run() {
        traveller.gameMode("survival");
        traveller.buildPlatform(OVERWORLD);
        stage.test("wormhole_there_and_back", this::wormholeThereAndBack);
        traveller.buildPlatform(STAR);
        stage.test("wormhole_needs_the_terminal", this::wormholeNeedsTheTerminal);
        stage.test("own_spawn_in_each_world", this::ownSpawnInEachWorld);
        stage.test("respawn_on_the_star", this::respawnOnTheStar);
        stage.test("closed_gates", this::closedGates);
        stage.test("earth_species_stay_out", this::earthSpeciesStayOut);
        stage.test("wasteland_radiation", this::wastelandRadiation);
        stage.test("towel_to_the_moons", this::towelToTheMoons);
        stage.test("ring_to_the_cocoon", this::ringToTheCocoon);
        stage.test("cocoon_rejects_the_foreign", this::cocoonRejectsTheForeign);
        stage.test("wake_fins", this::wakeFins);
        stage.test("stone_mooring", this::stoneMooring);
    }

    private void wormholeThereAndBack() {
        traveller.standAt(OVERWORLD, 8.5, GROUND, 8.5, 0, 0);
        traveller.hold(PDA);
        traveller.openWormhole("depart");
        traveller.awaitFirstArrival(STAR);
        traveller.checkStandsSafely();
        Check.that(!traveller.hasAdvancement("echo"), "The way out counts as the way home");
        traveller.openWormhole("return");
        traveller.awaitArrival(OVERWORLD);
        traveller.checkStandsSafely();
        traveller.awaitAdvancement("echo");
    }

    private void wormholeNeedsTheTerminal() {
        traveller.standAt(OVERWORLD, 8.5, GROUND, 8.5, 0, 0);
        traveller.hold(PDA);
        startFlight();
        traveller.hold("minecraft:stick");
        traveller.waitTicks(LONGER_THAN_ANY_FLIGHT);
        traveller.checkIsIn(OVERWORLD, "after putting the terminal away");
    }

    /** Starts the flight by command and fails if it is refused. Forked commands always succeed, so the answer is stored in a score. */
    private void startFlight() {
        var server = traveller.server();
        String player = traveller.name();
        server.command("scoreboard objectives add flight dummy");
        server.command("execute store result score " + player + " flight as " + player + " run miststar_travel");
        server.command("scoreboard players get " + player + " flight");
    }

    /** Vanilla remembers only the last spawn a player has set; the mod has to remember the one in the other world. */
    private void ownSpawnInEachWorld() {
        var server = traveller.server();
        server.command("spawnpoint " + traveller.name() + " 3 " + GROUND + " 3");
        traveller.commandIn(STAR, "spawnpoint " + traveller.name() + " 12 " + GROUND + " 12");
        traveller.hold(PDA);
        traveller.openWormhole("depart");
        traveller.awaitArrival(STAR);
        traveller.checkIsAt(12.5, GROUND, 12.5, "after departing");
        traveller.openWormhole("return");
        traveller.awaitArrival(OVERWORLD);
        traveller.checkIsAt(3.5, GROUND, 3.5, "after returning");
    }

    private void respawnOnTheStar() {
        traveller.standAt(STAR, 8.5, GROUND, 8.5, 0, 0);
        traveller.server().command("kill " + traveller.name());
        traveller.respawn();
        traveller.checkIsIn(STAR, "after dying on Mist Star");
        traveller.checkIsAt(12.5, GROUND, 12.5, "after dying on Mist Star");
    }

    private void closedGates() {
        Check.equal("minecraft:nether_portal", lightFrame(OVERWORLD), "fire in an obsidian frame in the Overworld");
        Check.equal("minecraft:fire", lightFrame(STAR), "fire in an obsidian frame on Mist Star");
        fallIntoEndPortal(STAR);
        traveller.waitTicks(LONGER_THAN_ANY_FLIGHT);
        traveller.checkIsIn(STAR, "after falling into an end portal");
        fallIntoEndPortal(OVERWORLD);
        traveller.awaitFirstArrival("minecraft:the_end");
        for (String dimension : List.of(OVERWORLD, STAR)) traveller.buildPlatform(dimension);
        traveller.standAt(OVERWORLD, 8.5, GROUND, 8.5, 0, 0);
    }

    private String lightFrame(String dimension) {
        traveller.commandIn(dimension, "fill 3 " + GROUND + " 14 6 " + (GROUND + 4) + " 14 minecraft:obsidian");
        traveller.commandIn(dimension, "fill 4 " + (GROUND + 1) + " 14 5 " + (GROUND + 3) + " 14 minecraft:air");
        traveller.commandIn(dimension, "setblock 4 " + (GROUND + 1) + " 14 minecraft:fire");
        return traveller.blockIn(dimension, 4, GROUND + 1, 14);
    }

    private void fallIntoEndPortal(String dimension) {
        traveller.commandIn(dimension, "setblock 10 " + GROUND + " 5 minecraft:end_portal");
        traveller.commandIn(dimension, "tp " + traveller.name() + " 10.5 " + (GROUND + 2) + " 5.5");
    }

    private void earthSpeciesStayOut() {
        for (String dimension : List.of(OVERWORLD, STAR))
            traveller.commandIn(dimension, "summon minecraft:cow 8 " + GROUND + " 12");
        Check.equal(1, traveller.entitiesIn(OVERWORLD, "minecraft:cow", 8, GROUND, 12, 5), "cows in the Overworld");
        Check.equal(0, traveller.entitiesIn(STAR, "minecraft:cow", 8, GROUND, 12, 5), "cows on Mist Star");
        traveller.server().command("kill @e[type=minecraft:cow]");
        traveller.commandIn(STAR, "summon miststar:furball 8 " + GROUND + " 12");
        Check.equal(1, traveller.entitiesIn(STAR, "miststar:furball", 8, GROUND, 12, 5), "furballs on Mist Star");
        Check.equal("minecraft:oak_sapling", plant(OVERWORLD, "minecraft:oak_sapling"), "oak sapling planted in the Overworld");
        for (String plant : List.of("minecraft:oak_sapling", "minecraft:big_dripleaf"))
            Check.equal("minecraft:air", plant(STAR, plant), plant + " planted on Mist Star");
        Check.equal("miststar:stripe_sapling", plant(STAR, "miststar:stripe_sapling"), "stripe sapling planted on Mist Star");
    }

    private String plant(String dimension, String item) {
        traveller.standAt(dimension, 8.5, GROUND, 6.5, 0, 60);
        traveller.hold(item);
        traveller.client().press("key.use");
        traveller.waitTicks(20);
        return traveller.blockIn(dimension, 8, GROUND, 7);
    }

    private void wastelandRadiation() {
        traveller.commandIn(STAR, "fillbiome 0 " + (PLATFORM - 8) + " 0 15 " + (PLATFORM + 20) + " 15 miststar:nuclear_wasteland");
        traveller.commandIn(STAR, "fill 6 " + (GROUND + 4) + " 6 10 " + (GROUND + 4) + " 10 minecraft:stone");
        traveller.server().command("effect give " + traveller.name() + " minecraft:instant_health 1 10");
        traveller.standAt(STAR, 8.5, GROUND, 8.5, 0, 0);
        traveller.awaitMatch("radiation under a stone roof", RADIATION, true);
        Check.that(traveller.hasAdvancement("radiation_enjoy"), "Radiation was not recorded");
        double lost = healthLostWithin60Ticks();
        Check.that(lost >= 2 && lost <= 4, "Lost " + lost + " health to three seconds of radiation, expected about 3");

        wearSiphonArmor("miststar:siphon_algae_%s");
        traveller.awaitMatch("no radiation in a full suit", RADIATION, false);
        traveller.awaitAdvancement("radiation_suit_entry");
        Check.equal(0.0, healthLostWithin60Ticks(), "health lost in a full suit");

        wearSiphonArmor("minecraft:air");
        traveller.awaitMatch("radiation without the suit", RADIATION, true);
        traveller.commandIn(STAR, "setblock 11 " + GROUND + " 8 miststar:clearspace_tree_log");
        traveller.commandIn(STAR, "setblock 11 " + (GROUND + 1) + " 8 miststar:clearspace_tree_leaves[tip=up]");
        traveller.awaitMatch("no radiation beside a clearspace tree", RADIATION, false);
        Check.equal(0.0, healthLostWithin60Ticks(), "health lost beside a clearspace tree");
        traveller.standAt(OVERWORLD, 8.5, GROUND, 8.5, 0, 0);
    }

    private double healthLostWithin60Ticks() {
        double before = traveller.health();
        traveller.waitTicks(60);
        return before - traveller.health();
    }

    private void wearSiphonArmor(String item) {
        Map.of("head", "helmet", "chest", "chestplate", "legs", "leggings", "feet", "boots").forEach((slot, piece) ->
                traveller.server().command("item replace entity " + traveller.name() + " armor." + slot + " with " + item.formatted(piece)));
    }

    /** Each cargo has its own moon. From every one of them the terminal leads on to Mist Star. */
    private void towelToTheMoons() {
        for (var moon : List.of(Map.entry("glacier_shadow_beast_scute", "shuanglin"), Map.entry("geothermal_drake_observation", "gangli"),
                Map.entry("thunder_shock_condensate", "qingshang"))) {
            String dimension = "miststar:" + moon.getValue();
            traveller.hold("miststar:prismatic_towel[minecraft:container=[{slot:0,item:{id:\"miststar:" + moon.getKey() + "\",count:1}}]]");
            traveller.client().hold("key.use");
            try {
                traveller.awaitFirstArrival(dimension);
            } finally {
                traveller.client().release("key.use");
            }
            traveller.checkStandsSafely();
            Check.that(traveller.matches(Traveller.heldItem("\"minecraft:custom_data\":{MiststarTowelLocked:1b}")), "The towel is not locked");
            Check.that(traveller.hasAdvancement("hitchhiker"), "The first ride was not recorded");
            traveller.hold(PDA);
            traveller.openWormhole("depart");
            traveller.awaitArrival(STAR);
        }
    }

    private void ringToTheCocoon() {
        traveller.standAt(OVERWORLD, 8.5, GROUND, 8.5, 0, 0);
        traveller.hold(RING_WITH_ANCHOR);
        traveller.client().press("key.use");
        traveller.awaitFirstArrival(COCOON);
        traveller.checkIsAt(.5, 67, .5, "after the first ride of the ring");
        traveller.awaitAdvancement("shatter_void");
        traveller.client().press("key.use");
        traveller.awaitArrival(STAR);
        traveller.client().hold("key.sneak");
        try {
            traveller.client().press("key.use");
            traveller.client().await("the socket of the ring", "screen", Json.object(), screen -> screen.getAsJsonObject().has("class"));
        } finally {
            traveller.client().release("key.sneak");
        }
        traveller.client().clickSlot(0, 0);
        traveller.client().clickSlot(1, 0);
        traveller.awaitMatch("the anchor in the inventory", "nbt={Inventory:[{Slot:9b,id:\"miststar:past_cocoon_anchor\"}]}", true);
        traveller.client().press("key.keyboard.escape");
        traveller.client().awaitNoScreen();
        Check.that(!traveller.matches(Traveller.heldItem("\"minecraft:container\":[{slot:0}]")), "The anchor is still in the ring");
        traveller.standAt(OVERWORLD, 8.5, GROUND, 8.5, 0, 0);
        traveller.client().press("key.use");
        traveller.awaitArrival(STAR);
    }

    private void cocoonRejectsTheForeign() {
        traveller.commandIn(COCOON, "tp " + traveller.name() + " 0.5 67 0.5");
        traveller.awaitArrival(COCOON);
        traveller.commandIn(COCOON, "setblock 12 67 0 minecraft:chest{Items:[{Slot:0b,id:\"minecraft:diamond\",count:3}]}");
        var site = Json.object("dimension", COCOON, "x", 12, "y", 67, "z", 0, "radius", 3);
        traveller.server().await("items where the chest was", "dropped", site, items -> !items.getAsJsonObject().isEmpty());
        Check.equal(Json.object("minecraft:chest", 1, "minecraft:diamond", 3), traveller.server().observer().call("dropped", site), "items of the chest");
        Check.equal("minecraft:air", traveller.blockIn(COCOON, 12, 67, 0), "block left of the chest");
        traveller.commandIn(COCOON, "setblock 12 67 5 miststar:space_lattice");
        traveller.commandIn(COCOON, "summon minecraft:pig 0 67 10");
        traveller.commandIn(COCOON, "summon minecraft:pig 50 70 0");
        traveller.waitTicks(40);
        Check.equal("miststar:space_lattice", traveller.blockIn(COCOON, 12, 67, 5), "lattice on the island");
        Check.equal(1, traveller.entitiesIn(COCOON, "minecraft:pig", 0, 67, 10, 12), "pigs on the island");
        Check.equal(0, traveller.entitiesIn(COCOON, "minecraft:pig", 50, 67, 0, 10), "pigs over the sea");
        traveller.commandIn(COCOON, "tp " + traveller.name() + " 45.5 70 0.5");
        traveller.respawn();
        traveller.checkIsIn(COCOON, "after dying over its sea");
        traveller.checkIsAt(.5, 67, .5, "after dying over the sea");
    }

    private void wakeFins() {
        traveller.buildPlatform(OVERWORLD);
        var server = traveller.server();
        server.command("fill 2 " + GROUND + " 2 14 " + (GROUND + 7) + " 14 minecraft:glass");
        server.command("fill 3 " + GROUND + " 3 13 " + (GROUND + 7) + " 13 minecraft:water");
        traveller.standAt(OVERWORLD, 8.5, GROUND + 3, 8.5, 0, 0);
        traveller.hold("miststar:wake_fins");
        var client = traveller.client();
        client.hold("key.jump");
        try {
            server.await("the surface near", "player", Json.object("name", traveller.name()),
                    player -> player.getAsJsonObject().get("y").getAsDouble() > GROUND + 5.5);
            client.hold("key.use");
            // Jumping alone neither lifts the feet out of the water nor moves the player ahead.
            server.await("a leap out of the water", "player", Json.object("name", traveller.name()), player -> {
                var position = player.getAsJsonObject();
                return position.get("y").getAsDouble() > GROUND + 8 && position.get("z").getAsDouble() > 9.5;
            });
            awaitDurabilityUsed(1);
        } finally {
            client.release("key.use");
            client.release("key.jump");
        }
        server.command("fill 2 " + GROUND + " 2 14 " + (GROUND + 7) + " 14 minecraft:air");
    }

    /** Casting costs durability, hauling in does not. */
    private void stoneMooring() {
        traveller.buildPlatform(OVERWORLD);
        var server = traveller.server();
        server.command("fill 2 " + GROUND + " 2 14 " + (GROUND + 4) + " 14 minecraft:glass");
        server.command("fill 3 " + GROUND + " 3 13 " + (GROUND + 4) + " 13 minecraft:water");
        server.command("summon minecraft:boat 8.5 " + (GROUND + 5) + " 8.5");
        traveller.standAt(OVERWORLD, 8.5, GROUND + 5, 8.5, 0, 0);
        server.command("ride " + traveller.name() + " mount @e[type=minecraft:boat,limit=1]");
        traveller.hold("miststar:stone_mooring");
        traveller.waitTicks(40);
        traveller.client().press("key.use");
        awaitDurabilityUsed(1);
        traveller.waitTicks(10);
        traveller.client().press("key.use");
        traveller.waitTicks(10);
        awaitDurabilityUsed(1);
        traveller.client().press("key.use");
        awaitDurabilityUsed(2);
        server.command("kill @e[type=minecraft:boat]");
    }

    private void awaitDurabilityUsed(int damage) {
        traveller.awaitMatch("durability used: " + damage, Traveller.heldItem("\"minecraft:damage\":" + damage), true);
    }
}
