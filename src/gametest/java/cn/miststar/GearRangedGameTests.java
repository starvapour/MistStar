package cn.miststar;

import static cn.miststar.TestPlayers.holding;
import static cn.miststar.TestPlayers.look;
import static cn.miststar.TestPlayers.survivor;
import static cn.miststar.TestPlayers.tick;
import static cn.miststar.TestPlayers.use;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("miststar")
@PrefixGameTestTemplate(false)
public final class GearRangedGameTests {
    private static final String EMPTY = "gametest/empty";
    private static final int FLIGHT_LIMIT = 80;
    private static final float COW_HEALTH = 10;

    private GearRangedGameTests() {}

    @GameTest(template = EMPTY)
    public static void rangedBlowpipeShootsDarts(GameTestHelper helper) {
        GearArena.floor(helper);
        var pipe = new ItemStack(GearArena.item(RangedGear.PIPE));
        var player = shooter(helper, pipe, GearArena.item(RangedGear.DART), 3);
        var cow = cow(helper, 3.5);
        shoot(player, 7);
        helper.assertTrue(player.getInventory().getItem(9).getCount() == 3 && pipe.getDamageValue() == 0, "Shot before 8 ticks");
        shoot(player, 8);
        land(helper);
        helper.assertTrue(player.getInventory().getItem(9).getCount() == 2 && pipe.getDamageValue() == 1, "One shot costs one dart and one durability");
        helper.assertValueEqual(cow.getHealth(), COW_HEALTH - 5, "health of the cow on the ground");

        var airborne = cow(helper, 2.5);
        airborne.setOnGround(false);
        shoot(player, 8);
        land(helper);
        helper.assertValueEqual(airborne.getHealth(), COW_HEALTH - 6.25f, "health of the cow in the air");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void rangedDartsCarryTheirEffect(GameTestHelper helper) {
        GearArena.floor(helper);
        for (var dart : List.of(RangedGear.VENOM, RangedGear.FROST)) {
            var player = shooter(helper, new ItemStack(GearArena.item(RangedGear.PIPE)), GearArena.item(dart), 1);
            var cow = cow(helper, 3.5);
            shoot(player, 8);
            land(helper);
            helper.assertValueEqual(cow.hasEffect(Conditions.venom()), dart.equals(RangedGear.VENOM), "venom from " + dart);
            helper.assertValueEqual(cow.hasEffect(Conditions.frost()), dart.equals(RangedGear.FROST), "frost from " + dart);
            helper.assertTrue(cow.getActiveEffects().stream().allMatch(effect -> effect.getDuration() == 80), "Not 80 ticks: " + cow.getActiveEffects());
            cow.discard();
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void rangedSlingKnocksBack(GameTestHelper helper) {
        GearArena.floor(helper);
        for (var stone : List.of(Items.COBBLESTONE, Items.GRAVEL, Items.COBBLED_DEEPSLATE)) {
            var player = shooter(helper, new ItemStack(GearArena.item(RangedGear.SLING)), stone, 1);
            var cow = cow(helper, 3.5);
            shoot(player, 12);
            helper.assertTrue(helper.getEntities(RangedGear.TYPE.get()).isEmpty() && player.getInventory().getItem(9).getCount() == 1, "Shot before 13 ticks");
            shoot(player, 13);
            land(helper);
            helper.assertValueEqual(cow.getHealth(), COW_HEALTH - 6.5f, "health after a hit with " + stone);
            helper.assertTrue(cow.getDeltaMovement().x > 0.5, "Hardly pushed: " + cow.getDeltaMovement());
            cow.discard();
        }
        helper.succeed();
    }

    /** It hits two animals at most, and exactly one comes back, even when there is no room for it at first. */
    @GameTest(template = EMPTY)
    public static void rangedBoomerangReturnsOnce(GameTestHelper helper) {
        GearArena.floor(helper);
        var blade = GearArena.item(RangedGear.BLADE);
        var player = holding(survivor(helper, 0.5, 2, 2.5), new ItemStack(blade));
        look(player, Direction.EAST.toYRot(), 10);
        var cows = List.of(cow(helper, 2), cow(helper, 3), cow(helper, 4));
        use(player);
        helper.assertTrue(player.getMainHandItem().isEmpty(), "The thrown boomerang is still in the hand");
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.items.size(); slot++) inventory.setItem(slot, new ItemStack(Items.STONE, 64));
        land(helper);
        helper.assertValueEqual(cows.stream().map(LivingEntity::getHealth).toList(), List.of(2.5f, 2.5f, COW_HEALTH), "health of three cows in a row");
        tick(player, 5);
        helper.assertTrue(inventory.countItem(blade) == 0 && GearArena.dropped(helper, blade) == 0, "The boomerang came back without room");
        inventory.setItem(5, ItemStack.EMPTY);
        tick(player, 5);
        helper.assertTrue(inventory.countItem(blade) == 1 && GearArena.dropped(helper, blade) == 0, "Not exactly one boomerang came back");
        helper.assertValueEqual(inventory.getItem(5).getDamageValue(), 1, "wear of one throw");
        inventory.setItem(6, ItemStack.EMPTY);
        tick(player, 5);
        helper.assertTrue(inventory.countItem(blade) == 1 && GearArena.dropped(helper, blade) == 0, "The boomerang came back again");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void archeryBowsDrawAtTheirPace(GameTestHelper helper) {
        GearArena.floor(helper);
        assertDraw(helper, FieldArchery.SHORT, 14, 3, 1.6);
        assertDraw(helper, FieldArchery.SEA, 20, 3, 2);
        assertDraw(helper, FieldArchery.LONG, 26, 3.6, 2);
        helper.succeed();
    }

    private static void assertDraw(GameTestHelper helper, String id, int ticks, double speed, double damage) {
        var bow = new ItemStack(GearArena.item(id));
        var player = shooter(helper, bow, Items.ARROW, 2);
        var early = loose(helper, player, ticks - 1);
        helper.assertFalse(early.isCritArrow(), id + " is fully drawn before " + ticks + " ticks");
        early.discard();
        var full = loose(helper, player, ticks);
        helper.assertTrue(full.isCritArrow(), id + " is not fully drawn after " + ticks + " ticks");
        double flown = full.getDeltaMovement().length();
        helper.assertTrue(Math.abs(flown - speed) < 0.2, id + " shoots at " + flown + " instead of " + speed);
        helper.assertTrue(Math.abs(full.getBaseDamage() - damage) < 1e-6, id + " has base damage " + full.getBaseDamage());
        helper.assertTrue(bow.getDamageValue() == 2 && player.getInventory().getItem(9).isEmpty(), "Two shots left " + bow.getDamageValue()
                + " damage and " + player.getInventory().getItem(9));
        full.discard();
    }

    @GameTest(template = EMPTY)
    public static void archerySilkbindArrowSlows(GameTestHelper helper) {
        GearArena.floor(helper);
        var player = survivor(helper, 0.5, 2, 0.5);
        for (boolean burning : new boolean[] {false, true}) {
            var cow = cow(helper, 3.5);
            if (burning) cow.igniteForTicks(100);
            fly(arrow(helper, player, FieldArchery.SILK, 1.5));
            helper.assertTrue(cow.getHealth() < COW_HEALTH, "The arrow missed");
            helper.assertValueEqual(cow.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), !burning, "slowness of a cow, burning: " + burning);
            if (!burning) {
                var slowness = cow.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
                helper.assertTrue(slowness.getAmplifier() == 2 && slowness.getDuration() == 60, "Got " + slowness);
            }
            cow.discard();
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void archeryFiregodArrowBurstsWithoutBreaking(GameTestHelper helper) {
        GearArena.floor(helper);
        var player = survivor(helper, 0.5, 2, 0.5);
        var target = cow(helper, 3.5);
        var bystander = helper.spawn(EntityType.COW, 3.5f, 2, 4.4f);
        bystander.setNoAi(true);
        helper.setBlock(new BlockPos(3, 2, 0), Blocks.GLASS);
        var arrow = arrow(helper, player, FieldArchery.FIRE, 1.5);
        helper.assertTrue(Math.abs(arrow.getBaseDamage() - 3.5) < 1e-6, "Base damage " + arrow.getBaseDamage());
        fly(arrow);
        helper.assertTrue(arrow.isRemoved(), "The arrow did not burst");
        helper.assertTrue(target.getHealth() < COW_HEALTH && bystander.getHealth() < COW_HEALTH,
                "Health of the target " + target.getHealth() + ", of the one beside it " + bystander.getHealth());
        helper.assertBlockPresent(Blocks.GLASS, new BlockPos(3, 2, 0));
        helper.assertBlockPresent(Blocks.STONE, new BlockPos(3, 1, 2));
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void archeryBellCrownArrowArcsInWater(GameTestHelper helper) {
        GearArena.floor(helper);
        var player = survivor(helper, 0.5, 2, 0.5);
        for (boolean wet : new boolean[] {false, true}) {
            for (int y = 2; y <= 4; y++) GearArena.layer(helper, y, wet ? Blocks.WATER : Blocks.AIR);
            var target = cow(helper, 2.5);
            var farther = helper.spawn(EntityType.ZOMBIE, 4.5f, 2, 4.5f);
            var nearest = helper.spawn(EntityType.ZOMBIE, 4.5f, 2, 2.5f);
            var enemies = List.of(farther, nearest);
            enemies.forEach(enemy -> enemy.getAttribute(Attributes.ARMOR).setBaseValue(0));
            tick(target, 1);
            enemies.forEach(enemy -> tick(enemy, 1));
            float health = nearest.getHealth();
            helper.assertValueEqual(farther.getHealth(), health, "health of both enemies before the shot");
            fly(arrow(helper, player, FieldArchery.ARC, 1.2));
            helper.assertTrue(target.getHealth() < COW_HEALTH, "The arrow missed");
            helper.assertValueEqual(target.hasEffect(Conditions.shock()), wet, "shock of the target, wet: " + wet);
            helper.assertValueEqual(nearest.hasEffect(Conditions.shock()), wet, "shock of the nearest enemy, wet: " + wet);
            helper.assertValueEqual(nearest.getHealth(), wet ? health - 3 : health, "health of the nearest enemy, wet: " + wet);
            helper.assertFalse(farther.hasEffect(Conditions.shock()), "The arc shocks the farther enemy, wet: " + wet);
            helper.assertValueEqual(farther.getHealth(), health, "health of the farther enemy, wet: " + wet);
            target.discard();
            enemies.forEach(LivingEntity::discard);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void archeryPrismcoatArrowSeeksFlyers(GameTestHelper helper) {
        var player = survivor(helper, 0.5, 2, 0.5);
        var flyer = helper.spawn(EntityType.BAT, 4.5f, 2.6f, 3.1f);
        flyer.setOnGround(false);
        for (var head : List.of(FieldArchery.SILK, FieldArchery.SEEK)) {
            var arrow = arrow(helper, player, head, 1.2);
            tick(arrow, 1);
            double aside = arrow.getDeltaMovement().z;
            helper.assertTrue(head.equals(FieldArchery.SEEK) ? aside > 0.02 : Math.abs(aside) < 1e-6, head + " turned by " + aside);
            arrow.discard();
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void archeryEchoArrowLuresTheWild(GameTestHelper helper) {
        GearArena.floor(helper);
        helper.setBlock(new BlockPos(4, 2, 2), Blocks.STONE);
        var player = survivor(helper, 0.5, 2, 0.5);
        var wild = helper.spawnWithNoFreeWill(EntityType.PIG, 0.7f, 2, 4.3f);
        var named = helper.spawnWithNoFreeWill(EntityType.PIG, 2.5f, 2, 4.3f);
        named.setCustomName(Component.literal("Ham"));
        for (var pig : List.of(wild, named)) pig.setOnGround(true);
        fly(arrow(helper, player, FieldArchery.ECHO, 0.5));
        helper.assertTrue(wild.getNavigation().isInProgress(), "The wild pig does not come");
        helper.assertFalse(named.getNavigation().isInProgress(), "The named pig comes");
        helper.succeed();
    }

    private static ServerPlayer shooter(GameTestHelper helper, ItemStack weapon, Item ammunition, int count) {
        var player = holding(survivor(helper, 0.5, 2, 2.5), weapon);
        look(player, Direction.EAST.toYRot(), 10);
        player.getInventory().setItem(9, new ItemStack(ammunition, count));
        return player;
    }

    private static void shoot(ServerPlayer player, int ticks) {
        tick(player, 2);
        use(player);
        tick(player, ticks);
        player.releaseUsingItem();
    }

    private static AbstractArrow loose(GameTestHelper helper, ServerPlayer player, int ticks) {
        shoot(player, ticks);
        var arrows = helper.getLevel().getEntitiesOfClass(AbstractArrow.class, helper.getBounds());
        if (arrows.size() != 1) throw new IllegalStateException("One shot made " + arrows);
        return arrows.getFirst();
    }

    /** Follows what the gear of this test shot until it is gone. */
    private static void land(GameTestHelper helper) {
        for (var shot : helper.getEntities(RangedGear.TYPE.get())) {
            tick(shot, FLIGHT_LIMIT);
            helper.assertTrue(shot.isRemoved(), "Still in flight after " + FLIGHT_LIMIT + " ticks");
        }
    }

    /** An arrow one block above the floor that flies east past the middle of the test. */
    private static AbstractArrow arrow(GameTestHelper helper, ServerPlayer owner, String head, double speed) {
        var ammunition = (ArrowItem) GearArena.item(head);
        var arrow = ammunition.createArrow(helper.getLevel(), new ItemStack(ammunition), owner, new ItemStack(Items.BOW));
        TestPlayers.place(helper, arrow, 0.6, 2.8, 2.5);
        arrow.shoot(1, 0, 0, (float) speed, 0);
        helper.getLevel().addFreshEntity(arrow);
        return arrow;
    }

    private static void fly(AbstractArrow arrow) {
        tick(arrow, 10);
    }

    private static Cow cow(GameTestHelper helper, double x) {
        var cow = helper.spawn(EntityType.COW, (float) x, 2, 2.5f);
        cow.setNoAi(true);
        cow.setOnGround(true);
        return cow;
    }
}
