package cn.miststar.harness.suite;

import static cn.miststar.harness.suite.Traveller.COCOON;
import static cn.miststar.harness.suite.Traveller.OVERWORLD;
import static cn.miststar.harness.suite.Traveller.PDA;
import static cn.miststar.harness.suite.Traveller.PLATFORM;

import cn.miststar.harness.Check;
import cn.miststar.harness.Stage;

/** A world of the type miststar:mist_star, whose Overworld is Mist Star itself. */
record StarStart(Stage stage, Traveller traveller) {
    private static final int GROUND = PLATFORM + 1;

    void run() {
        stage.test("start_on_the_star", this::startOnTheStar);
        stage.test("local_wormhole", this::localWormhole);
        stage.test("cocoon_and_home", this::cocoonAndHome);
    }

    private void startOnTheStar() {
        traveller.checkIsIn(OVERWORLD, "after joining");
        traveller.checkStandsSafely();
        Check.that(traveller.matches("nbt={Inventory:[{id:\"" + PDA + "\"}]}"), "A new player has no terminal");
        traveller.buildPlatform(OVERWORLD);
        traveller.commandIn(OVERWORLD, "summon minecraft:cow 8 " + GROUND + " 12");
        Check.equal(0, traveller.entitiesIn(OVERWORLD, "minecraft:cow", 8, GROUND, 12, 5), "cows on Mist Star");
        traveller.commandIn(OVERWORLD, "fill 3 " + GROUND + " 14 6 " + (GROUND + 4) + " 14 minecraft:obsidian");
        traveller.commandIn(OVERWORLD, "fill 4 " + (GROUND + 1) + " 14 5 " + (GROUND + 3) + " 14 minecraft:air");
        traveller.commandIn(OVERWORLD, "setblock 4 " + (GROUND + 1) + " 14 minecraft:fire");
        Check.equal("minecraft:fire", traveller.blockIn(OVERWORLD, 4, GROUND + 1, 14), "fire in an obsidian frame on Mist Star");
    }

    private void localWormhole() {
        traveller.gameMode("survival");
        traveller.server().command("spawnpoint " + traveller.name() + " 12 " + GROUND + " 12");
        traveller.standAt(OVERWORLD, 3.5, GROUND, 3.5, 0, 0);
        traveller.hold(PDA);
        traveller.openWormhole("home");
        traveller.awaitAdvancement("echo");
        traveller.checkIsIn(OVERWORLD, "after the local wormhole");
        traveller.checkIsAt(12.5, GROUND, 12.5, "after the local wormhole");
    }

    private void cocoonAndHome() {
        traveller.hold("miststar:space_rift_ring[minecraft:container=[{slot:0,item:{id:\"miststar:past_cocoon_anchor\",count:1}}]]");
        traveller.client().press("key.use");
        traveller.awaitFirstArrival(COCOON);
        traveller.client().press("key.use");
        traveller.awaitArrival(OVERWORLD);
        traveller.checkStandsSafely();
    }
}
