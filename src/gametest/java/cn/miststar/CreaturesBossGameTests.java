package cn.miststar;

import java.util.HashMap;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The two boss characters, their return and their rewards. */
@GameTestHolder("miststar")
@PrefixGameTestTemplate(false)
public final class CreaturesBossGameTests {
    private static final String EMPTY = "gametest/empty";
    private static final String CHANGMING_DISC = "frost_gate_disc", XINGLAN_DISC = "silicon_hymn_disc";
    private static final Vec3 COCOON_GUEST = new Vec3(.5, 67, 12.5);

    private CreaturesBossGameTests() {}

    @GameTest(template = EMPTY, timeoutTicks = Arena.LOADING_TICKS)
    public static void creaturesChangmingBattle(GameTestHelper helper) {
        var arena = Arena.onGrass(helper, 0);
        var level = arena.level;
        var visitor = new ServerPlayer[1];
        var first = new Changming[1];
        helper.startSequence()
                .thenWaitUntil(arena::awaitLoaded)
                .thenExecute(() -> {
                    helper.assertTrue(Changming.spawn(level, arena.center), "No room for Changming");
                    first[0] = arena.living(Changming.class).getFirst();
                    helper.assertValueEqual(first[0].getMaxHealth(), 360F, "health");
                    visitor[0] = fighter(level, arena.at(0, 6));
                    strike(first[0], visitor[0], 20);
                    helper.assertTrue(first[0].inCombat() && first[0].fighting(visitor[0]), "No battle");
                    helper.assertValueEqual(first[0].battle().phase(), 1, "phase at the start");
                    first[0].setHealth(230);
                })
                .thenWaitUntil(() -> helper.assertValueEqual(first[0].battle().phase(), 2, "phase below two thirds"))
                .thenExecute(() -> first[0].setHealth(110))
                .thenWaitUntil(() -> helper.assertValueEqual(first[0].battle().phase(), 3, "phase below one third"))
                .thenExecute(() -> CreaturesTestPlayer.move(visitor[0], level, arena.at(0, 60)))
                .thenWaitUntil(() -> helper.assertFalse(first[0].inCombat(), "The battle goes on without players"))
                .thenExecute(() -> {
                    helper.assertValueEqual(first[0].getHealth(), 360F, "health after the battle was given up");
                    CreaturesTestPlayer.move(visitor[0], level, arena.at(0, 6));
                    first[0].setHealth(1);
                    strike(first[0], visitor[0], 1000);
                    helper.assertFalse(first[0].isAlive(), "Changming survived");
                    helper.assertValueEqual(arena.dropped(item("figurine_changming")), 1, "figurines");
                    helper.assertValueEqual(arena.dropped(item(CHANGMING_DISC)), 1, "discs");
                    helper.assertValueEqual(arena.dropped(Miststar.PURPLE_COIN.get()), 1, "purple coins");
                    helper.assertTrue(CreaturesTestPlayer.achieved(visitor[0], "changming_defeated"), "No advancement");
                })
                .thenExecuteAfter(60, () -> {
                    helper.assertTrue(arena.living(Changming.class).isEmpty(), "Changming returned before the visitor left");
                    CreaturesTestPlayer.move(visitor[0], level, arena.at(0, 120));
                })
                .thenExecuteAfter(60, () -> {
                    helper.assertTrue(arena.living(Changming.class).isEmpty(), "Changming returned without a visitor");
                    CreaturesTestPlayer.move(visitor[0], level, arena.at(0, 6));
                })
                .thenWaitUntil(() -> helper.assertValueEqual(arena.living(Changming.class).size(), 1, "Changming after the return"))
                .thenExecute(() -> {
                    var next = arena.living(Changming.class).getFirst();
                    helper.assertValueEqual(next.hall(), arena.center, "hall");
                    helper.assertFalse(next.getUUID().equals(first[0].getUUID()), "The dead one stands there");
                    CreaturesTestPlayer.leave(visitor[0]);
                    arena.close();
                })
                .thenSucceed();
    }

    /** In a batch of its own, because everyone in the dimension takes part. */
    @GameTest(template = EMPTY, batch = "creatures_cocoon", timeoutTicks = Arena.LOADING_TICKS)
    public static void creaturesXinglanVisits(GameTestHelper helper) {
        var cocoon = helper.getLevel().getServer().getLevel(Cocoon.KEY);
        helper.assertTrue(cocoon != null, "The server has no cocoon");
        Arena.force(cocoon, BlockPos.ZERO, true);
        var home = XinglanHome.get(cocoon);
        var outside = helper.absoluteVec(new Vec3(.5, 1, .5));
        var visitor = new ServerPlayer[1];
        var first = new Xinglan[1];
        int[] skin = new int[1];
        helper.startSequence()
                .thenExecute(() -> visitor[0] = fighter(cocoon, COCOON_GUEST))
                .thenWaitUntil(() -> helper.assertTrue(home.current() != null, "Xinglan is not there"))
                .thenExecute(() -> {
                    first[0] = home.current();
                    skin[0] = first[0].skin();
                    helper.assertValueEqual(first[0].getMaxHealth(), 960F, "health");
                    helper.assertFalse(first[0].shouldBeSaved(), "The visitor of the island would be saved with the chunk");
                    CreaturesTestPlayer.move(visitor[0], helper.getLevel(), outside);
                })
                .thenExecuteAfter(20, () -> CreaturesTestPlayer.move(visitor[0], cocoon, COCOON_GUEST))
                .thenWaitUntil(() -> helper.assertTrue(home.current() != null && home.current().skin() == 1 - skin[0], "No new clothes on the next visit"))
                .thenExecute(() -> {
                    first[0] = home.current();
                    strike(first[0], visitor[0], 20);
                    helper.assertTrue(first[0].inCombat(), "No battle");
                    first[0].setHealth(1);
                    strike(first[0], visitor[0], 1000);
                    helper.assertFalse(first[0].isAlive(), "Xinglan survived");
                    helper.assertValueEqual(droppedOnIsland(cocoon, item("figurine_xinglan")), 1, "figurines");
                    helper.assertValueEqual(droppedOnIsland(cocoon, item(XINGLAN_DISC)), 1, "discs");
                    helper.assertValueEqual(droppedOnIsland(cocoon, Miststar.RED_COIN.get()), 1, "red coins");
                    helper.assertTrue(CreaturesTestPlayer.achieved(visitor[0], "xinglan_defeated"), "No advancement");
                })
                .thenExecuteAfter(60, () -> {
                    helper.assertTrue(home.current() == null, "Xinglan returned before the visitor left");
                    CreaturesTestPlayer.move(visitor[0], helper.getLevel(), outside);
                })
                .thenExecuteAfter(20, () -> CreaturesTestPlayer.move(visitor[0], cocoon, COCOON_GUEST))
                .thenWaitUntil(() -> helper.assertTrue(home.current() != null && home.current().isAlive(), "Xinglan did not return"))
                .thenExecute(() -> {
                    CreaturesTestPlayer.leave(visitor[0]);
                    Arena.force(cocoon, BlockPos.ZERO, false);
                })
                .thenSucceed();
    }

    private static int droppedOnIsland(ServerLevel cocoon, Item item) {
        return Arena.dropped(cocoon, new AABB(new BlockPos(0, 67, 0)).inflate(32), item);
    }

    @GameTest(template = EMPTY)
    public static void creaturesBossLoot(GameTestHelper helper) {
        var random = RandomSource.create(3);
        var source = helper.getLevel().damageSources().generic();
        for (var boss : BossRewards.values()) {
            boolean changming = boss == BossRewards.CHANGMING;
            var disc = item(changming ? CHANGMING_DISC : XINGLAN_DISC);
            var seen = new HashMap<Item, Integer>();
            for (int kill = 0; kill < 500; kill++) {
                var drops = new HashMap<Item, Integer>();
                boss.loot(source, true, random, stack -> drops.merge(stack.getItem(), stack.getCount(), Integer::sum));
                drops.forEach((item, count) -> seen.merge(item, 1, Integer::sum));
                helper.assertValueEqual(drops.get(disc), 1, "discs of " + boss);
                int purple = drops.getOrDefault(Miststar.PURPLE_COIN.get(), 0);
                helper.assertValueEqual(drops.getOrDefault(Miststar.RED_COIN.get(), 0), changming ? 0 : 1, "red coins of " + boss);
                helper.assertTrue(changming ? purple == 1 : purple <= 1, purple + " purple coins of " + boss);
                helper.assertTrue(drops.getOrDefault(Miststar.WHITE_COIN.get(), 0) <= 5, "Too many white coins of " + boss);
                helper.assertTrue(drops.getOrDefault(Miststar.BLUE_COIN.get(), 0) <= 6, "Too many blue coins of " + boss);
            }
            for (var coin : Set.of(Miststar.PURPLE_COIN.get(), Miststar.WHITE_COIN.get(), Miststar.BLUE_COIN.get()))
                helper.assertTrue(seen.getOrDefault(coin, 0) > 0, "500 times no " + coin + " of " + boss);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void creaturesVictoryWaitsForAbsentPlayer(GameTestHelper helper) {
        var level = helper.getLevel();
        var absent = UUID.randomUUID();
        BossRewards.CHANGMING.award(level, Set.of(absent), level.damageSources().generic());
        var place = helper.absoluteVec(new Vec3(.5, 1, .5));
        var stranger = CreaturesTestPlayer.join(level, place);
        var winner = CreaturesTestPlayer.join(level, place, absent);
        helper.assertFalse(CreaturesTestPlayer.achieved(stranger, "changming_defeated"), "A stranger got the victory");
        helper.assertTrue(CreaturesTestPlayer.achieved(winner, "changming_defeated"), "The victory was lost");
        helper.assertFalse(CreaturesTestPlayer.achieved(winner, "xinglan_defeated"), "A victory over the other boss");
        CreaturesTestPlayer.leave(stranger);
        CreaturesTestPlayer.leave(winner);
        helper.succeed();
    }

    private static Item item(String name) {
        return BuiltInRegistries.ITEM.getOptional(Cocoon.id(name)).orElseThrow(() -> new IllegalStateException(name + " is not registered"));
    }

    /** A player whom nothing in the battle can hurt. */
    private static ServerPlayer fighter(ServerLevel level, Vec3 position) {
        var player = CreaturesTestPlayer.join(level, position);
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, MobEffectInstance.INFINITE_DURATION, 4));
        return player;
    }

    private static void strike(LivingEntity target, ServerPlayer player, float amount) {
        target.invulnerableTime = 0;
        target.hurt(player.damageSources().playerAttack(player), amount);
    }
}
