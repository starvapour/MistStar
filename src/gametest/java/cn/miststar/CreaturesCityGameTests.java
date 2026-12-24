package cn.miststar;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Where cities lie, what stands and lives in them, what their chests hold and who moves in after a death. */
@GameTestHolder("miststar")
@PrefixGameTestTemplate(false)
public final class CreaturesCityGameTests {
    private static final String EMPTY = "gametest/empty";
    private static final BlockPos CENTER = new BlockPos(2, 1, 2);
    private static final int CITY_SPACING = 1536;
    private static final int RESIDENTS_PER_CHUNK = 4;
    private static final int CHESTS_PER_PLACE = 2;
    /** A home stays vacant for a day, and a failed return is tried again half a minute later. */
    private static final int VACANT_TICKS = 24000, RETRY_TICKS = 600;
    /** What this server's chests would hold if it were not banned: two common items and a disc. */
    private static final List<String> BANNED_HERE = List.of("minecraft:flint", "miststar:dried_ribbonweed", "miststar:ice_hymn_disc");
    private static final int PLACES_SEARCHED = 16;
    private static final int CHEST_LIMIT = 18;
    private static final int ITEM_LIMIT = 6;

    private CreaturesCityGameTests() {}

    /** @param resident someone who lives near the point */
    private record Sample(CityGrid.Kind kind, BlockPos point, String resident) {}

    /** The points the documentation of the cities gives for seed 0, which is the seed of this server. */
    private static final List<Sample> SAMPLES = List.of(
            new Sample(CityGrid.Kind.SEA, new BlockPos(-4497, 3, 4713), "xihai_convoy"),
            new Sample(CityGrid.Kind.TREE, new BlockPos(1538, 75, -5521), "qiyue_guard"),
            new Sample(CityGrid.Kind.WALL, new BlockPos(351, -23, -848), "changming"),
            new Sample(CityGrid.Kind.PORT, new BlockPos(-848, 65, 3130), "xinyu_resident"));

    @GameTestGenerator
    public static Collection<TestFunction> cities() {
        var tests = new ArrayList<TestFunction>();
        for (var sample : SAMPLES) {
            tests.add(generated("city_plan." + sample.kind.id, 100, helper -> isPlannedWithinLimits(helper, sample)));
            tests.add(generated("city_world." + sample.kind.id, Arena.LOADING_TICKS, helper -> standsInTheWorld(helper, sample)));
        }
        return tests;
    }

    private static CityGrid.City city(GameTestHelper helper, Sample sample) {
        var city = CityWorld.find(Arena.star(helper), sample.point);
        helper.assertTrue(city != null, "No city at " + sample.point.toShortString());
        helper.assertValueEqual(city.kind(), sample.kind, "city at " + sample.point.toShortString());
        return city;
    }

    private static void isPlannedWithinLimits(GameTestHelper helper, Sample sample) {
        var plan = CityWorld.plan(city(helper, sample));
        int residents = 0;
        var chests = new HashMap<CityPlan.Site, Integer>();
        for (var entry : plan.parts.entrySet()) {
            var people = entry.getValue().points.stream().filter(point -> point.action().equals("person")).count();
            if (people > RESIDENTS_PER_CHUNK) helper.fail(people + " residents in one chunk");
            residents += (int) people;
            entry.getValue().points.stream().filter(point -> point.action().equals("loot"))
                    .forEach(point -> chests.merge(plan.closest(point.pos(), false), 1, Integer::sum));
        }
        int most = switch (sample.kind) {
            case SEA -> 60;
            case TREE -> 72;
            case PORT -> 80;
            case WALL -> 0;
        };
        helper.assertTrue(residents <= most && (residents > 0 || most == 0), residents + " residents, at most " + most);
        helper.assertFalse(chests.isEmpty(), "No chests are planned");
        chests.forEach((site, count) -> helper.assertTrue(count <= CHESTS_PER_PLACE, count + " chests at " + site));
        helper.succeed();
    }

    private static void standsInTheWorld(GameTestHelper helper, Sample sample) {
        var star = Arena.star(helper);
        var plan = CityWorld.plan(city(helper, sample));
        helper.assertValueEqual(CityWorld.at(star, sample.point), sample.kind.id, "name of the place");
        var chest = firstChest(star, plan);
        helper.assertValueEqual(CityLoot.metadata(chest).getString("region"), sample.kind.id, "region of the chest");
        helper.assertTrue(chest.getLootTable() != null, "The chest was already opened");
        Arena.force(star, sample.point, true);
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(
                        !star.getEntitiesOfClass(Entity.class, new AABB(sample.point).inflate(40),
                                entity -> BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).equals(Cocoon.id(sample.resident))).isEmpty(),
                        "No " + sample.resident + " near " + sample.point.toShortString()))
                .thenExecute(() -> Arena.force(star, sample.point, false))
                .thenSucceed();
    }

    /** A planned chest stands only with some probability, so this looks at one place after another. */
    private static ChestBlockEntity firstChest(ServerLevel star, CityPlan plan) {
        return plan.parts.values().stream().flatMap(part -> part.points.stream()).filter(point -> point.action().equals("loot"))
                .map(CityPlan.Point::pos).sorted().limit(PLACES_SEARCHED)
                .map(pos -> star.getChunkAt(pos).getBlockEntity(pos))
                .filter(ChestBlockEntity.class::isInstance).map(ChestBlockEntity.class::cast).findFirst()
                .orElseThrow(() -> new GameTestAssertException("No chest at the first " + PLACES_SEARCHED + " planned places"));
    }

    @GameTest(template = EMPTY)
    public static void creaturesCitiesKeepTheirDistance(GameTestHelper helper) {
        var star = Arena.star(helper);
        var settings = ((NoiseBasedChunkGenerator) star.getChunkSource().getGenerator()).generatorSettings().value();
        var noises = star.registryAccess().lookupOrThrow(Registries.NOISE);
        int found = 0;
        for (long seed : new long[] {0, 1, 20261223}) {
            var grid = CityGrid.lookup(RandomState.create(settings, noises, seed));
            var again = CityGrid.lookup(RandomState.create(settings, noises, seed));
            var cities = new ArrayList<CityGrid.City>();
            for (int i = -4; i < 4; i++) for (int j = -4; j < 4; j++) {
                var city = grid.cell(i, j);
                helper.assertTrue(Objects.equals(again.cell(i, j), city), "The same seed gave another city");
                if (city != null) cities.add(city);
            }
            for (var city : cities) {
                helper.assertTrue(Math.hypot(city.x(), city.z()) >= 720, city + " is too close to the origin");
                for (var other : cities) {
                    if (other == city) continue;
                    int least = other.kind() == city.kind() ? spacing(city.kind()) : CITY_SPACING;
                    helper.assertTrue(Math.hypot(city.x() - other.x(), city.z() - other.z()) >= least, city + " is too close to " + other);
                }
            }
            found += cities.size();
        }
        helper.assertTrue(found > 0, "No cities");
        helper.succeed();
    }

    private static int spacing(CityGrid.Kind kind) {
        return switch (kind) {
            case SEA -> 5120;
            case TREE -> 6144;
            case WALL -> 2432;
            case PORT -> 4608;
        };
    }

    @GameTestGenerator
    public static Collection<TestFunction> chests() {
        banMore();
        return ExpectedContent.list("creatures_loot_regions").stream().map(line -> line.split(" ")).map(row ->
                generated("chest." + row[0], 100, helper -> holdsLittle(helper, row[0], Integer.parseInt(row[1]), row[2]))).toList();
    }

    /**
     * Bans what the default pools do contain, as the owner of a server can in the configuration. The game reads that
     * once, before any test code, and settles on its discs when a roll first comes to them, after the tests are registered.
     */
    private static void banMore() {
        try {
            var field = CityLoot.class.getDeclaredField("RULES");
            field.setAccessible(true);
            var rules = field.get(null);
            var banned = rules.getClass().getDeclaredMethod("banned");
            banned.setAccessible(true);
            Collection.class.getMethod("addAll", Collection.class).invoke(banned.invoke(rules), BANNED_HERE);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("The loot rules are kept in another way", error);
        }
    }

    private static void holdsLittle(GameTestHelper helper, String region, int most, String kind) {
        var banned = new HashSet<>(ExpectedContent.list("creatures_loot_banned"));
        banned.addAll(BANNED_HERE);
        var random = RandomSource.create(region.hashCode());
        boolean anything = false, disc = false;
        for (int tier = 1; tier <= 5; tier++) for (int roll = 0; roll < 200; roll++) {
            var counts = new HashMap<String, Integer>();
            CityLoot.roll(region, tier, random, stack ->
                    counts.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getCount(), Integer::sum));
            int total = counts.values().stream().mapToInt(Integer::intValue).sum();
            helper.assertTrue(total <= Math.min(most, CHEST_LIMIT), total + " items in " + region);
            helper.assertTrue(counts.values().stream().allMatch(count -> count <= ITEM_LIMIT), "Too many of one item: " + counts);
            helper.assertTrue(counts.keySet().stream().noneMatch(banned::contains), "A banned item: " + counts);
            anything |= total > 0;
            disc |= counts.keySet().stream().anyMatch(item -> item.endsWith("_disc"));
        }
        helper.assertTrue(anything, "Chests of " + region + " are always empty");
        helper.assertTrue(disc, "Chests of " + region + " never hold a disc");

        CreaturesAnimalGameTests.floor(helper);
        var chest = place(helper, region);
        var data = CityLoot.metadata(chest);
        helper.assertValueEqual(data.getString("region"), region, "region");
        helper.assertValueEqual(data.getString("kind"), kind.equals("city") ? "private" : kind, "ownership");
        helper.succeed();
    }

    /** Tries one seed after another, since a place gets a chest only with some probability. */
    private static ChestBlockEntity place(GameTestHelper helper, String region) {
        return place(helper, region, chest -> true);
    }

    /** A chest that was opened and holds something, which the first ones may by chance not do. */
    private static ChestBlockEntity fill(GameTestHelper helper, String region) {
        return place(helper, region, chest -> {
            helper.assertTrue(chest.getLootTable() != null, "The chest was already opened");
            chest.unpackLootTable(null);
            return !chest.isEmpty();
        });
    }

    private static ChestBlockEntity place(GameTestHelper helper, String region, Predicate<ChestBlockEntity> suitable) {
        var pos = helper.absolutePos(CENTER);
        for (long seed = 0; seed < 1000; seed++) {
            if (!CityLoot.place(helper.getLevel(), pos, region, 3, true, seed)) continue;
            var chest = (ChestBlockEntity) helper.getLevel().getBlockEntity(pos);
            if (suitable.test(chest)) return chest;
            helper.setBlock(CENTER, Blocks.AIR);
        }
        throw new GameTestAssertException("No suitable chest of " + region + " in 1000 seeds");
    }

    @GameTest(template = EMPTY)
    public static void creaturesChestFillsOnce(GameTestHelper helper) {
        CreaturesAnimalGameTests.floor(helper);
        var chest = fill(helper, "sacred_city");
        for (long seed = 0; seed < 200; seed++)
            helper.assertFalse(CityLoot.place(helper.getLevel(), helper.absolutePos(CENTER.east()), "sacred_city", 3, true, seed),
                    "A second chest stands beside the first");
        helper.assertTrue(chest.getLootTable() == null, "The chest can be filled again");
        chest.clearContent();
        chest.unpackLootTable(null);
        helper.assertTrue(chest.isEmpty(), "An emptied chest was filled again");
        helper.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = Arena.LOADING_TICKS)
    public static void creaturesResidentReturns(GameTestHelper helper) {
        var arena = Arena.onStar(helper, 1, "prairie", Blocks.GRASS_BLOCK);
        var level = arena.level;
        var home = arena.center;
        var id = new UUID[1];
        long[] due = new long[1];
        helper.startSequence()
                .thenWaitUntil(arena::awaitLoaded)
                .thenExecute(() -> {
                    helper.assertTrue(CityResidents.spawn(level, home, NpcRole.QIYUE_GUARD, ""), "No room for the resident");
                    var resident = arena.living(LanxingNpc.class).getFirst();
                    id[0] = resident.getUUID();
                    resident.kill();
                    due[0] = level.getGameTime() + VACANT_TICKS;
                    helper.assertTrue(CityRepopulation.data(level).pending(home), "Nobody will replace the resident");
                })
                .thenExecuteAfter(40, () -> {
                    var vacancies = vacancyAt(level, home);
                    helper.assertTrue(vacancies.pending(home), "The vacancy is not saved");
                    var player = CreaturesTestPlayer.join(level, arena.at(30, 0));
                    vacancies.advance(level, due[0] - 1, List.of(player));
                    helper.assertTrue(arena.living(LanxingNpc.class).isEmpty(), "The resident came back early");
                    CreaturesTestPlayer.move(player, level, arena.at(8, 0));
                    vacancies.advance(level, due[0], List.of(player));
                    helper.assertTrue(arena.living(LanxingNpc.class).isEmpty(), "The resident appeared in front of a player");
                    CreaturesTestPlayer.move(player, level, arena.at(30, 0));
                    vacancies.advance(level, due[0] + RETRY_TICKS - 1, List.of(player));
                    helper.assertTrue(arena.living(LanxingNpc.class).isEmpty(), "The next try came early");
                    vacancies.advance(level, due[0] + RETRY_TICKS, List.of(player));
                    var residents = arena.living(LanxingNpc.class);
                    helper.assertValueEqual(residents.size(), 1, "residents after the delay");
                    var resident = residents.getFirst();
                    helper.assertValueEqual(resident.getUUID(), id[0], "UUID of the resident");
                    helper.assertValueEqual(resident.homePos(), home, "home of the resident");
                    helper.assertValueEqual(resident.role(), NpcRole.QIYUE_GUARD, "role of the resident");
                    helper.assertFalse(vacancies.pending(home), "The place is still vacant");
                    CreaturesTestPlayer.leave(player);
                    arena.close();
                })
                .thenSucceed();
    }

    @GameTest(template = EMPTY, timeoutTicks = Arena.LOADING_TICKS)
    public static void creaturesChildReturnsToAdult(GameTestHelper helper) {
        var arena = Arena.onStar(helper, 2, "prairie", Blocks.GRASS_BLOCK);
        var level = arena.level;
        var home = arena.center;
        long[] due = new long[1];
        helper.startSequence()
                .thenWaitUntil(arena::awaitLoaded)
                .thenExecute(() -> {
                    helper.assertTrue(CityResidents.spawn(level, home, NpcRole.XINYU_CHILD, ""), "No room for the child");
                    arena.living(LanxingNpc.class).getFirst().kill();
                    due[0] = level.getGameTime() + VACANT_TICKS;
                })
                .thenExecuteAfter(40, () -> {
                    var vacancies = vacancyAt(level, home);
                    var player = CreaturesTestPlayer.join(level, arena.at(30, 0));
                    vacancies.advance(level, due[0], List.of(player));
                    helper.assertTrue(arena.living(LanxingNpc.class).isEmpty(), "The child came back alone");
                    helper.assertTrue(CityResidents.spawn(level, home.east(4), NpcRole.XINYU_RESIDENT, ""), "No room for the adult");
                    vacancies.advance(level, due[0] + RETRY_TICKS, List.of(player));
                    var family = arena.living(LanxingNpc.class);
                    helper.assertValueEqual(family.size(), 2, "residents after the adult moved in");
                    helper.assertTrue(family.stream().allMatch(npc -> npc.companion() != null), "The child has no guardian");
                    CreaturesTestPlayer.leave(player);
                    arena.close();
                })
                .thenSucceed();
    }

    /** The saved vacancy of one home, read back on its own, so that no other test advances it. */
    private static CityRepopulation vacancyAt(ServerLevel level, BlockPos home) {
        var saved = CityRepopulation.data(level).save(new CompoundTag(), level.registryAccess());
        saved.getList("Vacancies", Tag.TAG_COMPOUND).removeIf(row -> ((CompoundTag) row).getLong("Home") != home.asLong());
        return CityRepopulation.load(saved);
    }

    private static TestFunction generated(String name, int ticks, java.util.function.Consumer<GameTestHelper> body) {
        return new TestFunction("creatures", "creatures." + name, "miststar:" + EMPTY, Rotation.NONE, ticks, 0, true, body);
    }
}
