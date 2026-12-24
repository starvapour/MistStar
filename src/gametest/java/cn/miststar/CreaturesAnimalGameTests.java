package cn.miststar;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Wildlife, furballs, flamefish, natural recovery and what animals and waters give. */
@GameTestHolder("miststar")
@PrefixGameTestTemplate(false)
public final class CreaturesAnimalGameTests {
    private static final String EMPTY = "gametest/empty";
    private static final BlockPos CENTER = new BlockPos(2, 1, 2);

    private CreaturesAnimalGameTests() {}

    @GameTestGenerator
    public static Collection<TestFunction> combatValues() {
        return ExpectedContent.list("creatures_combat").stream().map(line -> line.split(" ")).map(row ->
                generated("combat." + row[0], helper -> hasCombatValues(helper, row))).toList();
    }

    /** @param row species, health, attack or a dash for none, armor and speed */
    private static void hasCombatValues(GameTestHelper helper, String[] row) {
        var animal = (LivingEntity) type(row[0]).create(helper.getLevel());
        assertAttribute(helper, animal, Attributes.MAX_HEALTH, row[1]);
        if (row[2].equals("-")) helper.assertFalse(animal.getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE), row[0] + " attacks");
        else assertAttribute(helper, animal, Attributes.ATTACK_DAMAGE, row[2]);
        assertAttribute(helper, animal, Attributes.ARMOR, row[3]);
        assertAttribute(helper, animal, Attributes.MOVEMENT_SPEED, row[4]);
        helper.succeed();
    }

    private static void assertAttribute(GameTestHelper helper, LivingEntity animal, Holder<Attribute> attribute, String expected) {
        double actual = animal.getAttributeBaseValue(attribute);
        helper.assertTrue(Math.abs(actual - Double.parseDouble(expected)) < 1e-6,
                attribute.getRegisteredName() + " of " + animal.getType() + ": expected " + expected + ", got " + actual);
    }

    /** Two adults given their food have one young, take one item each and then need rest. */
    @GameTestGenerator
    public static Collection<TestFunction> feeding() {
        return ExpectedContent.list("creatures_feeds").stream().map(line -> line.split(" ")).map(row ->
                generated("feeding." + row[0], helper -> breeds(helper, type(row[0]), row[1], row[2]))).toList();
    }

    private static void breeds(GameTestHelper helper, EntityType<?> type, String food, String medium) {
        floor(helper);
        // The framework's barriers around the structure would leave no room for the young of a large animal.
        fill(helper, -2, 1, -2, 6, 3, 6, Blocks.AIR);
        switch (medium) {
            case "land" -> {}
            case "water" -> pool(helper);
            case "bank" -> helper.setBlock(new BlockPos(2, 0, 3), Blocks.WATER);
            default -> throw new GameTestAssertException("Unknown medium: " + medium);
        }
        var first = helper.spawn(type, new BlockPos(1, 1, 2));
        var second = helper.spawn(type, new BlockPos(3, 1, 2));
        var player = CreaturesTestPlayer.join(helper.getLevel(), helper.absoluteVec(new Vec3(2.5, 1, 0.5)));
        var stack = CreaturesTestPlayer.hold(player, Wildlife.get(food), 8);
        player.interactOn(first, InteractionHand.MAIN_HAND);
        helper.assertValueEqual(stack.getCount(), 7, "food left after the first");
        player.interactOn(second, InteractionHand.MAIN_HAND);
        helper.assertValueEqual(stack.getCount(), 6, "food left after the pair");
        player.interactOn(first, InteractionHand.MAIN_HAND);
        helper.assertValueEqual(stack.getCount(), 6, "food left after feeding a resting parent");
        CreaturesTestPlayer.leave(player);
        var family = helper.getLevel().getEntitiesOfClass(Mob.class, helper.getBounds().inflate(2),
                animal -> animal.isAlive() && animal.getType() == type);
        helper.assertValueEqual(family.size(), 3, "animals after breeding");
        helper.assertValueEqual(family.stream().filter(Husbandry::isYoung).count(), 1L, "young among them");
        family.forEach(Mob::discard);
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void creaturesLeafbackGivesFungi(GameTestHelper helper) {
        floor(helper);
        var leafback = helper.spawnWithNoFreeWill(Wildlife.LEAF.get(), CENTER);
        var player = CreaturesTestPlayer.join(helper.getLevel(), helper.absoluteVec(new Vec3(0.5, 1, 0.5)));
        CreaturesTestPlayer.hold(player, Items.BOWL, 1);
        player.interactOn(leafback, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.getMainHandItem().is(Items.MUSHROOM_STEW), "A bowl was not filled");
        CreaturesTestPlayer.hold(player, Items.SHEARS, 1);
        player.interactOn(leafback, InteractionHand.MAIN_HAND);
        helper.assertTrue(leafback.isSheared(), "Shears did nothing");
        helper.assertValueEqual(dropped(helper, Wildlife.get("bubble_cap")), 5, "fungi");
        CreaturesTestPlayer.hold(player, Items.BOWL, 1);
        player.interactOn(leafback, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.getMainHandItem().is(Items.BOWL), "A sheared leafback still filled a bowl");
        CreaturesTestPlayer.leave(player);
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void creaturesFurballTraits(GameTestHelper helper) {
        floor(helper);
        var level = helper.getLevel();
        helper.assertTrue(Furball.summon(level, helper.absolutePos(CENTER), true, true), "No room for a giant furball");
        var giant = helper.findOneEntity(Miststar.FURBALL.get());
        helper.assertValueEqual(giant.getMaxHealth(), 30F, "health of a giant");
        helper.assertValueEqual(giant.getAttributeValue(Attributes.ATTACK_DAMAGE), 4.0, "attack of a giant");
        helper.assertValueEqual(FigurineMobs.key(giant), "rare_furball", "figurine of a giant");
        var saved = giant.saveWithoutId(new CompoundTag());
        giant.discard();
        var loaded = helper.spawnWithNoFreeWill(Miststar.FURBALL.get(), CENTER);
        loaded.load(saved);
        helper.assertTrue(loaded.giant() && loaded.prismatic(), "The traits were not saved");
        helper.assertValueEqual(loaded.getHealth(), 30F, "saved health");
        loaded.hurt(level.damageSources().generic(), 1000);
        int fur = dropped(helper, Miststar.PRISM_FUR.get());
        int pelts = dropped(helper, Miststar.PELT.get());
        helper.assertTrue(fur >= 3 && fur <= 5, "A prismatic giant dropped " + fur + " fur");
        helper.assertTrue(pelts >= 2 && pelts <= 4, "A giant dropped " + pelts + " hides");
        helper.assertValueEqual(dropped(helper, Miststar.FUR.get()), 0, "plain fur of a prismatic furball");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void creaturesFurballGrowsWithRoom(GameTestHelper helper) {
        floor(helper);
        var ceiling = CENTER.above();
        helper.setBlock(ceiling, Blocks.STONE);
        var furball = helper.spawnWithNoFreeWill(Miststar.FURBALL.get(), CENTER);
        var data = furball.saveWithoutId(new CompoundTag());
        data.putBoolean("PendingGiant", true);
        furball.load(data);
        helper.startSequence()
                .thenExecuteAfter(45, () -> helper.assertFalse(furball.giant(), "It grew into the ceiling"))
                .thenExecute(() -> helper.setBlock(ceiling, Blocks.AIR))
                .thenWaitUntil(() -> helper.assertTrue(furball.giant(), "It did not grow"))
                .thenExecute(() -> helper.assertValueEqual(furball.getMaxHealth(), 30F, "health of a grown giant"))
                .thenSucceed();
    }

    /** In a batch of its own, because the fish of a neighbouring test would count too. */
    @GameTest(template = EMPTY, batch = "creatures_flamefish")
    public static void creaturesFlamefishGather(GameTestHelper helper) {
        pool(helper);
        var level = helper.getLevel();
        var branch = helper.absolutePos(new BlockPos(2, 2, 2));
        var player = CreaturesTestPlayer.join(level, helper.absoluteVec(new Vec3(.5, 4, .5)));
        withMobSpawning(level, () -> helper.assertValueEqual(Flamefish.gather(level, branch, false), 0,
                "flamefish that came by themselves away from Mist Star"));
        CreaturesTestPlayer.leave(player);
        int first = Flamefish.gather(level, branch, true);
        helper.assertTrue(first >= 1 && first <= 5, first + " flamefish came at once");
        int total = first;
        for (int call = 0; call < 100 && total < 6; call++) total += Flamefish.gather(level, branch, true);
        helper.assertValueEqual(total, 6, "flamefish of one tree");
        helper.assertValueEqual(Flamefish.gather(level, branch, true), 0, "flamefish beyond the limit");
        helper.assertValueEqual(helper.getEntities(Miststar.FISH.get()).size(), 6, "flamefish in the water");
        helper.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public static void creaturesFlamefishMist(GameTestHelper helper) {
        pool(helper);
        var middle = new BlockPos(2, 2, 2);
        helper.spawn(Miststar.FISH.get(), middle);
        var player = CreaturesTestPlayer.join(helper.getLevel(), helper.absoluteVec(new Vec3(2.5, 1, 2.5)));
        Flamefish.alert(helper.getLevel(), helper.absolutePos(middle));
        helper.startSequence()
                .thenExecuteFor(35, () -> {
                    CreaturesTestPlayer.pass(player, 1);
                    helper.assertFalse(player.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "The mist came without a warning");
                })
                .thenWaitUntil(() -> {
                    CreaturesTestPlayer.pass(player, 1);
                    helper.assertTrue(player.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "The mist did not slow the player");
                })
                .thenExecute(() -> CreaturesTestPlayer.leave(player))
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = Arena.LOADING_TICKS)
    public static void creaturesNaturalRecovery(GameTestHelper helper) {
        var arena = Arena.onStar(helper, 0, "prairie", Blocks.GRASS_BLOCK);
        var level = arena.level;
        helper.startSequence()
                .thenWaitUntil(arena::awaitLoaded)
                .thenExecuteAfter(20, () -> {
                    var random = RandomSource.create(1);
                    helper.assertTrue(NaturalRecovery.recover(level, arena.center, MobCategory.CREATURE, random) == null,
                            "An animal came although mob spawning is off");
                    withMobSpawning(level, () -> {
                        for (int attempt = 0; attempt < 600; attempt++) {
                            var place = arena.center.offset(random.nextInt(25) - 12, 0, random.nextInt(25) - 12);
                            NaturalRecovery.recover(level, place, MobCategory.CREATURE, random);
                        }
                    });
                    var animals = arena.living(Mob.class);
                    helper.assertTrue(!animals.isEmpty() && animals.size() <= 8, animals.size() + " animals came back");
                    var residents = creaturesOf("prairie");
                    for (var animal : animals) {
                        helper.assertTrue(residents.contains(BuiltInRegistries.ENTITY_TYPE.getKey(animal.getType()).toString()),
                                animal.getType() + " does not live in the prairie");
                        helper.assertTrue(animals.stream().filter(other -> other.getType() == animal.getType()).count() <= 2,
                                "More than two " + animal.getType());
                    }
                })
                .thenExecute(() -> {
                    helper.assertFalse(NaturalRecovery.inRange(level, arena.center), "Animals return without a player");
                    var player = CreaturesTestPlayer.join(level, arena.at(10, 0));
                    helper.assertFalse(NaturalRecovery.inRange(level, arena.center), "Animals return ten blocks from a player");
                    CreaturesTestPlayer.move(player, level, arena.at(48, 0));
                    helper.assertTrue(NaturalRecovery.inRange(level, arena.center), "Animals do not return near a player");
                    CreaturesTestPlayer.move(player, level, arena.at(110, 0));
                    helper.assertFalse(NaturalRecovery.inRange(level, arena.center), "Animals return far from any player");
                    CreaturesTestPlayer.leave(player);
                    arena.close();
                })
                .thenSucceed();
    }

    /** Nothing else runs in between, so that no other test sees the rule. */
    private static void withMobSpawning(ServerLevel level, Runnable action) {
        var rule = level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING);
        rule.set(true, null);
        try {
            action.run();
        } finally {
            rule.set(false, null);
        }
    }

    private static Set<String> creaturesOf(String biome) {
        String file = "/data/miststar/worldgen/biome/" + biome + ".json";
        try (var reader = new InputStreamReader(Miststar.class.getResourceAsStream(file), StandardCharsets.UTF_8)) {
            var types = new HashSet<String>();
            JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("spawners").getAsJsonArray("creature")
                    .forEach(row -> types.add(row.getAsJsonObject().get("type").getAsString()));
            return types;
        } catch (IOException error) {
            throw new IllegalStateException(file, error);
        }
    }

    @GameTest(template = EMPTY)
    public static void creaturesFishingOnMistStar(GameTestHelper helper) {
        var foreign = Set.of(Items.COD, Items.SALMON, Items.TROPICAL_FISH, Items.PUFFERFISH, Items.NAUTILUS_SHELL, Items.BAMBOO, Items.LILY_PAD);
        var star = Arena.star(helper);
        var catches = fish(star);
        for (var stack : catches) helper.assertFalse(foreign.contains(stack.getItem()), stack + " was fished on Mist Star");
        for (var local : List.of("leaper", "gilded_crown_turtle_shell"))
            helper.assertTrue(catches.stream().anyMatch(stack -> stack.is(Wildlife.get(local))), "Nobody caught a " + local);
        var elsewhere = fish(star.getServer().overworld());
        for (var usual : List.of(Items.COD, Items.NAUTILUS_SHELL))
            helper.assertTrue(elsewhere.stream().anyMatch(stack -> stack.is(usual)), "The Overworld has no " + usual + " any more");
        helper.succeed();
    }

    /** Always the same 2000 draws, with a hook in open water, without which there is no treasure. */
    private static Collection<ItemStack> fish(ServerLevel level) {
        var hook = new FishingHook(EntityType.FISHING_BOBBER, level);
        var params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.ZERO)
                .withParameter(LootContextParams.THIS_ENTITY, hook)
                .withParameter(LootContextParams.TOOL, new ItemStack(Items.FISHING_ROD)).create(LootContextParamSets.FISHING);
        var table = level.getServer().reloadableRegistries().getLootTable(BuiltInLootTables.FISHING);
        var random = RandomSource.create(11);
        var caught = new ArrayList<ItemStack>();
        for (int i = 0; i < 2000; i++) caught.addAll(table.getRandomItems(params, random));
        return caught;
    }

    @GameTest(template = EMPTY)
    public static void creaturesFigurineDrops(GameTestHelper helper) {
        var random = RandomSource.create(7);
        var others = new HashSet<Integer>();
        for (int i = 0; i < 2000; i++) {
            helper.assertValueEqual(FigurineDrops.choose(3, 10, 1, random), 3, "figurine that always matches");
            others.add(FigurineDrops.choose(3, 10, 0, random));
        }
        helper.assertValueEqual(others, Set.of(0, 1, 2, 4, 5, 6, 7, 8, 9), "figurines that never match");
        helper.assertValueEqual(FigurineDrops.chance(.9, 3), 1.0, "capped chance");
        helper.assertTrue(FigurineDrops.chance(.01, 3) > FigurineDrops.chance(.01, 0), "Looting does not help");

        var furball = helper.spawnWithNoFreeWill(Miststar.FURBALL.get(), CENTER);
        var resident = helper.spawnWithNoFreeWill(NpcRole.QIYUE_PRIEST.type.get(), CENTER);
        var source = helper.getLevel().damageSources().generic();
        var strangers = new HashSet<String>();
        for (int death = 0; death < 2_000_000; death++) {
            long seed = random.nextLong();
            // The draws the drop is about to make: whether there is one, and whether it matches the victim.
            furball.getRandom().setSeed(seed);
            boolean drops = furball.getRandom().nextDouble() < .01;
            boolean matches = furball.getRandom().nextDouble() < 2.0 / 3;
            if (!drops && death >= 1000) continue;
            furball.getRandom().setSeed(seed);
            var figurine = FigurineDrops.roll(furball, true, source);
            helper.assertValueEqual(figurine.isEmpty(), !drops, "death without a figurine");
            if (!drops) continue;
            String name = BuiltInRegistries.ITEM.getKey(figurine.getItem()).toString();
            helper.assertValueEqual(name.equals("miststar:figurine_furball"), matches, "furball figurine, not " + name);
            if (!matches) strangers.add(name);
            resident.getRandom().setSeed(seed);
            helper.assertTrue(FigurineDrops.roll(resident, true, source).isEmpty(), "A resident dropped a figurine");
        }
        var expected = new HashSet<String>();
        for (var key : Figurines.KEYS)
            if (!key.startsWith("race_") && !Set.of("changming", "xinglan", "furball").contains(key)) expected.add("miststar:figurine_" + key);
        helper.assertValueEqual(strangers, expected, "figurines of others that a furball can drop");
        helper.succeed();
    }

    private static TestFunction generated(String name, java.util.function.Consumer<GameTestHelper> body) {
        return new TestFunction("creatures", "creatures." + name, "miststar:" + EMPTY, Rotation.NONE, 100, 0, true, body);
    }

    private static EntityType<?> type(String name) {
        return BuiltInRegistries.ENTITY_TYPE.getOptional(Cocoon.id(name))
                .orElseThrow(() -> new IllegalStateException(name + " is not registered"));
    }

    private static int dropped(GameTestHelper helper, net.minecraft.world.item.Item item) {
        return Arena.dropped(helper.getLevel(), helper.getBounds().inflate(3), item);
    }

    /** Reaches two blocks beyond the structure, which still leaves a gap to the next one. */
    static void floor(GameTestHelper helper) {
        fill(helper, -2, 0, -2, 6, 0, 6, Blocks.STONE);
    }

    /** Three by three by three blocks of water in glass, open at the top. */
    static void pool(GameTestHelper helper) {
        fill(helper, 0, 0, 0, 4, 3, 4, Blocks.GLASS);
        fill(helper, 1, 1, 1, 3, 3, 3, Blocks.WATER);
    }

    private static void fill(GameTestHelper helper, int x0, int y0, int z0, int x1, int y1, int z1, Block block) {
        BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1).forEach(pos -> helper.setBlock(pos, block));
    }
}
