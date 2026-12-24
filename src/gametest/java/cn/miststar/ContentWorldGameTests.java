package cn.miststar;

import com.mojang.logging.LogUtils;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

/** Mist Star as a new world generates it: each biome, terrain feature and landmark turns up where its own rules allow it. */
@GameTestHolder("miststar")
@PrefixGameTestTemplate(false)
public final class ContentWorldGameTests {
    /** The spacing of the biome map, below the diameter of the smallest city. */
    private static final int CELL = 128;
    /** Below ground, just under the sea, above the ground of the cities and in the sky. */
    private static final List<Integer> HEIGHTS = List.of(-40, 50, 100, 230);
    /** Each tick generates one chunk, so a search needs as many ticks as it may try candidates. */
    private static final int CANDIDATES = 400;
    /** Shares no factor with the number of chunks in a period, so its multiples visit each of them once. */
    private static final int MAP_STRIDE = 1000003;
    private static final int TICKS = CANDIDATES + 100;

    private static final Map<String, Set<String>> HOMES = Map.of(
            HydrothermalVent.ID, Set.of("abyss"),
            NuclearLavaPool.ID, Set.of("nuclear_wasteland"),
            BlueHole.ID, Set.of("star_isles"),
            IceCurtain.ID, Set.of("snow_grove"),
            CliffSpring.ID, Set.of("xiankong_mountain"),
            "sea_tree", Set.of("abyss"),
            SkyPillar.ID, Set.of("tianzhu_mountain"),
            "tide_fold", Set.of("abyss"),
            "highland_house", Set.of("xiankong_mountain"),
            "landmark", Set.of("snow_grove", "nuclear_wasteland", "qiumo_desert", "tianhuang_barrens", "tianzhu_mountain",
                    "moonlight_forest", "tianming_valley"));

    /** Where the searches end under the fixed seed. A change of the terrain only makes a search longer. */
    private static final Map<String, ChunkPos> KNOWN = Map.ofEntries(
            Map.entry("LODGE", new ChunkPos(-93, -433)),
            Map.entry("DOME", new ChunkPos(673, 173)),
            Map.entry("TIDE", new ChunkPos(-587, -209)),
            Map.entry("JADE", new ChunkPos(57, 729)),
            Map.entry("SHELTER", new ChunkPos(381, -19)),
            Map.entry("VOTIVE", new ChunkPos(145, -275)),
            Map.entry("WALK", new ChunkPos(35, 106)),
            Map.entry("STREAM", new ChunkPos(-141, 61)),
            Map.entry("ARCHIVE", new ChunkPos(383, -83)),
            Map.entry("HIGHLAND", new ChunkPos(303, -181)),
            Map.entry("ice_curtain", new ChunkPos(61, -456)),
            Map.entry("sky_pillar", new ChunkPos(-370, 738)),
            Map.entry("nuclear_lava_pool", new ChunkPos(-712, 199)),
            Map.entry("sea_tree_generates", new ChunkPos(-712, -344)),
            Map.entry("blue_hole", new ChunkPos(646, 255)),
            Map.entry("hydrothermal_vent_generates", new ChunkPos(731, 64)),
            Map.entry("cliff_spring", new ChunkPos(629, -14)));

    private static final Logger LOGGER = LogUtils.getLogger();

    private static Map<String, List<BlockPos>> biomes;

    private ContentWorldGameTests() {}

    @GameTestGenerator
    public static Collection<TestFunction> contentWorld() {
        var landmarks = Stream.of(Landmark.values()).map(site -> ContentCases.of("landmark_generates." + site.name().toLowerCase(Locale.ROOT),
                TICKS, helper -> findLandmark(helper, site)));
        return Stream.concat(landmarks, Stream.of(
                ContentCases.sweep("every_biome_has_a_place", ContentWorldGameTests::everyBiome),
                ContentCases.sweep("geography_ignores_the_order_of_sampling", ContentWorldGameTests::geography),
                find("hydrothermal_vent_generates", "abyss", 50, ContentWorldGameTests::hasVent),
                ContentCases.of("nuclear_lava_pool_is_contained", TICKS, ContentWorldGameTests::lavaPool),
                find("sea_tree_generates", "abyss", 50, ContentWorldGameTests::hasSeaTree),
                ContentCases.of("cliff_spring_flows", TICKS, ContentWorldGameTests::cliffSpring),
                ContentCases.sweep("terrain_features_belong_to_their_biomes", ContentWorldGameTests::homes),
                ContentCases.of("blue_hole_generates", TICKS, helper -> search(helper, "blue_hole", chunks(cells(star(helper), "star_isles", 50)),
                        blueHoles(star(helper)), ContentWorldGameTests::hasBlueHole)),
                ContentCases.of("ice_curtain_generates", TICKS, helper -> search(helper, "ice_curtain", chunks(cells(star(helper), "snow_grove", 100)), iceCurtains(star(helper)),
                        chunk -> count(chunk, state -> state.is(Blocks.PACKED_ICE) || state.is(Blocks.BLUE_ICE)) >= 100)),
                ContentCases.of("sky_pillar_generates", TICKS, helper -> search(helper, "sky_pillar", peaks(star(helper)),
                        chunk -> isPeak(star(helper), chunk), ContentWorldGameTests::hasPillar)))).toList();
    }

    private static ServerLevel star(GameTestHelper helper) {
        var level = helper.getLevel().getServer().getLevel(Transit.STAR);
        if (level == null) throw new IllegalStateException("The GameTest server has no " + Transit.STAR.location());
        return level;
    }

    /** Where on a grid over one whole period of the map each biome lies. */
    private static synchronized Map<String, List<BlockPos>> biomes(ServerLevel star) {
        if (biomes != null) return biomes;
        var found = new ConcurrentHashMap<String, List<BlockPos>>();
        int half = Geography.PERIOD / 2;
        IntStream.range(-half / CELL, half / CELL).parallel().forEach(column -> {
            for (int z = -half; z < half; z += CELL) for (int y : HEIGHTS) {
                var position = new BlockPos(column * CELL, y, z);
                found.computeIfAbsent(biome(star, position), id -> new CopyOnWriteArrayList<>()).add(position);
            }
        });
        biomes = Map.copyOf(found);
        return biomes;
    }

    private static String biome(ServerLevel level, BlockPos position) {
        var source = level.getChunkSource();
        return source.getGenerator().getBiomeSource().getNoiseBiome(position.getX() >> 2, position.getY() >> 2, position.getZ() >> 2,
                source.randomState().sampler()).unwrapKey().orElseThrow().location().getPath();
    }

    /** The cells of the map with this biome at this height, in an order that is scattered but always the same. */
    private static Stream<BlockPos> cells(ServerLevel star, String biome, int y) {
        return biomes(star).getOrDefault(biome, List.of()).stream().filter(position -> position.getY() == y)
                .sorted(Comparator.<BlockPos>comparingLong(Mth::getSeed).thenComparing(Comparator.naturalOrder()));
    }

    /** Every chunk of one whole period of the map, in an order that is scattered but always the same. */
    private static Stream<ChunkPos> map() {
        int side = Geography.PERIOD / 16;
        return IntStream.range(0, side * side).mapToObj(i -> {
            int scattered = (int) ((long) i * MAP_STRIDE % (side * side));
            return new ChunkPos(scattered % side - side / 2, scattered / side - side / 2);
        });
    }

    /** All chunks of the given cells of the map. */
    private static Stream<ChunkPos> chunks(Stream<BlockPos> cells) {
        return cells.flatMap(cell -> ChunkPos.rangeClosed(new ChunkPos(cell), new ChunkPos(cell.offset(CELL - 1, 0, CELL - 1))));
    }

    private static void everyBiome(GameTestHelper helper, List<String> problems) {
        ContentCases.compare("biome on the map", ExpectedContent.list("content/mist_star_biomes"), biomes(star(helper)).keySet(), problems);
    }

    /** Chunks generate in any order and on several threads, and the climate must not depend on it. */
    private static void geography(GameTestHelper helper, List<String> problems) {
        var sampler = star(helper).getChunkSource().randomState().sampler();
        var positions = IntStream.range(0, 4000).mapToObj(i -> new BlockPos((i * 7919) % 24000 - 12000, 64, (i * 1047) % 24000 - 12000)).toList();
        var forward = positions.stream().map(p -> sampler.sample(p.getX() >> 2, 16, p.getZ() >> 2)).toList();
        var parallel = positions.parallelStream().map(p -> sampler.sample(p.getX() >> 2, 16, p.getZ() >> 2)).toList();
        for (int i = positions.size() - 1; i >= 0; i--) {
            var p = positions.get(i);
            var backward = sampler.sample(p.getX() >> 2, 16, p.getZ() >> 2);
            if (!backward.equals(forward.get(i)) || !parallel.get(i).equals(forward.get(i))) problems.add("the climate at " + p.toShortString() + " changes");
        }
        if (forward.stream().distinct().count() < 1000) problems.add("the climate hardly varies");
    }

    /** Looks for a feature in a few chunks of each cell of its biome. Neighbours share most of the work of generating them. */
    private static TestFunction find(String name, String biome, int y, Predicate<LevelChunk> found) {
        return ContentCases.of(name, TICKS, helper -> search(helper, name, cells(star(helper), biome, y)
                .flatMap(cell -> ChunkPos.rangeClosed(new ChunkPos(cell), new ChunkPos(cell.offset(CELL / 2 - 1, 0, CELL / 2 - 1)))),
                chunk -> isIn(star(helper), chunk, biome, y), found));
    }

    private static boolean isIn(ServerLevel star, ChunkPos chunk, String biome, int y) {
        return biome(star, chunk.getMiddleBlockPosition(y)).equals(biome);
    }

    /** Generates one candidate each tick until one has what is looked for. */
    private static void search(GameTestHelper helper, String what, Stream<ChunkPos> places, Predicate<ChunkPos> eligible, Predicate<LevelChunk> found) {
        var search = new Search(star(helper), what, places, eligible);
        helper.succeedWhen(() -> {
            var chunk = search.next();
            if (!found.test(chunk)) throw search.unfinished();
            search.report(chunk.getPos());
        });
    }

    /** One eligible chunk after another, the place in {@link #KNOWN} first, which the log names when it is no longer the right one. */
    private static final class Search {
        private final ServerLevel star;
        private final String what;
        private final Iterator<ChunkPos> remaining;
        private int tried;

        Search(ServerLevel star, String what, Stream<ChunkPos> places, Predicate<ChunkPos> eligible) {
            this.star = star;
            this.what = what;
            remaining = Stream.concat(Stream.ofNullable(KNOWN.get(what)), places).filter(eligible).limit(CANDIDATES).iterator();
        }

        LevelChunk next() {
            if (!remaining.hasNext()) throw new GameTestAssertException("not in any of " + tried + " candidate chunks");
            var chunk = remaining.next();
            tried++;
            return star.getChunk(chunk.x, chunk.z);
        }

        GameTestAssertException unfinished() {
            return new GameTestAssertException("not in the first " + tried + " candidate chunks");
        }

        void report(ChunkPos place) {
            if (!place.equals(KNOWN.get(what))) LOGGER.warn("Found {} in chunk {} {} after {} others", what, place.x, place.z, tried - 1);
        }
    }

    private static int count(LevelChunk chunk, Predicate<BlockState> wanted) {
        int[] count = {0};
        chunk.findBlocks(wanted, (position, state) -> count[0]++);
        return count[0];
    }

    private static boolean hasVent(LevelChunk chunk) {
        boolean[] found = {false};
        chunk.findBlocks(state -> state.is(Blocks.SMOOTH_BASALT), (position, state) -> found[0] |= HydrothermalVent.active(chunk.getLevel(), position.immutable()));
        return found[0];
    }

    /** A trunk with a Silver Sac on one of its branches. */
    private static boolean hasSeaTree(LevelChunk chunk) {
        var level = chunk.getLevel();
        boolean[] bearing = {false};
        chunk.findBlocks(state -> state.is(Miststar.TREE.get()), (log, state) -> bearing[0] |= Direction.Plane.HORIZONTAL.stream().map(log::relative)
                .anyMatch(arm -> level.getBlockState(arm).is(Miststar.BRANCH.get()) && level.getBlockState(arm.above()).is(Miststar.POD.get())));
        return bearing[0] && count(chunk, state -> state.is(Miststar.TREE.get())) >= 5;
    }

    /** The randomness the generator gives a feature in a chunk, which depends on the place of the feature among those of all biomes. */
    private static Function<ChunkPos, RandomSource> decoration(ServerLevel star, String feature) {
        var wanted = star.registryAccess().registryOrThrow(Registries.PLACED_FEATURE).getOrThrow(ResourceKey.create(Registries.PLACED_FEATURE, Cocoon.id(feature)));
        var steps = FeatureSorter.buildFeaturesPerStep(List.copyOf(star.getChunkSource().getGenerator().getBiomeSource().possibleBiomes()),
                biome -> biome.value().getGenerationSettings().features(), true);
        int step = IntStream.range(0, steps.size()).filter(i -> steps.get(i).features().contains(wanted)).findFirst().orElseThrow();
        int index = steps.get(step).indexMapping().applyAsInt(wanted);
        return chunk -> {
            var random = new WorldgenRandom(new XoroshiroRandomSource(0));
            random.setFeatureSeed(random.setDecorationSeed(star.getSeed(), chunk.getMinBlockX(), chunk.getMinBlockZ()), index, step);
            return random;
        };
    }

    /** Vanilla lava lakes generate here too, so only lava at the spot the generator chooses for a pool counts, and it must not be able to run out. */
    private static void lavaPool(GameTestHelper helper) {
        var star = star(helper);
        var middle = poolMiddles(star);
        var search = new Search(star, NuclearLavaPool.ID, chunks(cells(star, "nuclear_wasteland", 100)),
                chunk -> isIn(star, chunk, "nuclear_wasteland", 100) && middle.apply(chunk).filter(column -> isLevel(star, column)).isPresent());
        helper.succeedWhen(() -> {
            var chunk = search.next();
            var pool = middle.apply(chunk.getPos()).map(column -> lavaSheet(star, column)).orElse(Set.of());
            if (pool.isEmpty()) throw search.unfinished();
            search.report(chunk.getPos());
            var problems = leaks(star, pool);
            if (pool.size() < 9) problems.add("only " + pool.size() + " blocks of lava");
            if (!problems.isEmpty()) helper.testInfo.fail(new GameTestAssertException("the pool in chunk " + chunk.getPos() + ": " + String.join("; ", problems)));
        });
    }

    /** Where in a chunk the pool feature looks first for its place, or nothing where it does not look at all. */
    private static Function<ChunkPos, Optional<BlockPos>> poolMiddles(ServerLevel star) {
        var decoration = decoration(star, NuclearLavaPool.ID);
        return chunk -> {
            var random = decoration.apply(chunk);
            return random.nextInt(12) == 0 ? Optional.of(chunk.getBlockAt(5 + random.nextInt(6), 0, 5 + random.nextInt(6))) : Optional.empty();
        };
    }

    /** Whether the untouched land around a column is as high and flat as a pool needs it. */
    private static boolean isLevel(ServerLevel star, BlockPos column) {
        var heights = Stream.of(column, column.north(4), column.south(4), column.west(4), column.east(4))
                .mapToInt(near -> ground(star, near).getY()).summaryStatistics();
        return heights.getMin() >= 65 && heights.getMax() - heights.getMin() <= 2;
    }

    /** The connected lava at the height of the surface of a column. */
    private static Set<BlockPos> lavaSheet(ServerLevel star, BlockPos column) {
        var open = new ArrayDeque<BlockPos>();
        open.add(column.atY(star.getHeight(Heightmap.Types.WORLD_SURFACE, column.getX(), column.getZ()) - 1));
        var sheet = new LinkedHashSet<BlockPos>();
        while (!open.isEmpty()) {
            var position = open.remove();
            if (star.getBlockState(position).is(Blocks.LAVA) && sheet.add(position))
                for (var side : Direction.Plane.HORIZONTAL) open.add(position.relative(side));
        }
        return sheet;
    }

    private static List<String> leaks(ServerLevel star, Set<BlockPos> pool) {
        var leaks = new ArrayList<String>();
        for (var position : pool) for (var side : Direction.values()) {
            var neighbor = position.relative(side);
            if (side != Direction.UP && !pool.contains(neighbor) && !star.getBlockState(neighbor).isSolidRender(star, neighbor))
                leaks.add(position.toShortString() + " leaks to the " + side);
        }
        return leaks;
    }

    /** Finds a spring the generator has opened in a cliff and waits for its water to fall. */
    private static void cliffSpring(GameTestHelper helper) {
        var star = star(helper);
        var decoration = decoration(star, CliffSpring.ID);
        var search = new Search(star, CliffSpring.ID, map(), chunk -> decoration.apply(chunk).nextFloat() < .5F
                && isIn(star, chunk, "xiankong_mountain", 80) && isShore(star, chunk, 6));
        var spring = new BlockPos[1];
        helper.startSequence().thenWaitUntil(() -> {
            var chunk = search.next();
            spring[0] = naturalSpring(chunk).orElseThrow(search::unfinished);
            search.report(chunk.getPos());
            ChunkPos.rangeClosed(chunk.getPos(), 2).forEach(near -> star.getChunk(near.x, near.z));
            star.setChunkForced(chunk.getPos().x, chunk.getPos().z, true);
        }).thenWaitUntil(() -> {
            boolean falling = Direction.Plane.HORIZONTAL.stream().map(spring[0]::relative)
                    .anyMatch(side -> star.getFluidState(side).is(FluidTags.WATER) && star.getFluidState(side.below(3)).is(FluidTags.WATER));
            if (!falling) throw new GameTestAssertException("no water falls from the spring at " + spring[0]);
        }).thenExecute(() -> star.setChunkForced(spring[0].getX() >> 4, spring[0].getZ() >> 4, false)).thenSucceed();
    }

    /** Vanilla springs generate here too, so only water at the very spot the feature chooses in this chunk counts. */
    private static Optional<BlockPos> naturalSpring(LevelChunk chunk) {
        var sources = new ArrayList<BlockPos>();
        chunk.findBlocks(state -> state.is(Blocks.WATER) && state.getFluidState().isSource(), (position, state) -> {
            if (chunk.getBlockState(position.above()).is(BlockTags.BASE_STONE_OVERWORLD)) sources.add(position.immutable());
        });
        return sources.stream().filter(source -> source.equals(siteBehind(chunk, source))).findFirst();
    }

    /** The spot the feature chooses while there is rock instead of {@code source}. Writing to the section itself schedules no flow of water. */
    private static BlockPos siteBehind(LevelChunk chunk, BlockPos source) {
        var section = chunk.getSection(chunk.getSectionIndex(source.getY()));
        int x = source.getX() & 15;
        int y = source.getY() & 15;
        int z = source.getZ() & 15;
        var water = section.setBlockState(x, y, z, Blocks.STONE.defaultBlockState(), false);
        try {
            return CliffSpring.find((ServerLevel) chunk.getLevel(), source);
        } finally {
            section.setBlockState(x, y, z, water, false);
        }
    }

    private static void homes(GameTestHelper helper, List<String> problems) {
        var access = helper.getLevel().registryAccess();
        var placed = access.registryOrThrow(Registries.PLACED_FEATURE);
        HOMES.forEach((feature, expected) -> {
            var wanted = placed.getOrThrow(ResourceKey.create(Registries.PLACED_FEATURE, Cocoon.id(feature)));
            var actual = access.registryOrThrow(Registries.BIOME).entrySet().stream().filter(entry -> entry.getValue().getGenerationSettings().hasFeature(wanted))
                    .map(entry -> entry.getKey().location().getPath()).toList();
            ContentCases.compare("home of " + feature, expected, actual, problems);
        });
    }

    private static Predicate<ChunkPos> blueHoles(ServerLevel star) {
        return chunk -> BlueHole.site(star.getSeed(), chunk) && isIn(star, chunk, "star_isles", star.getSeaLevel() - 9);
    }

    /** The covered hall in the middle is flooded and lies under a vault of pale rock. */
    private static boolean hasBlueHole(LevelChunk chunk) {
        var center = chunk.getPos().getBlockAt(8, chunk.getLevel().getSeaLevel() - 9, 8);
        return chunk.getBlockState(center).is(Blocks.WATER) && !chunk.getBlockState(center.above(6)).is(Blocks.WATER)
                && count(chunk, state -> state.is(Blocks.CALCITE)) >= 100;
    }

    private static Predicate<ChunkPos> iceCurtains(ServerLevel star) {
        return chunk -> {
            var sample = GeoDensity.sample(star, chunk.getBlockAt(8, 63, 8));
            return isIn(star, chunk, "snow_grove", 100) && Math.abs(sample.x() + 3020) <= 224 && Math.abs(sample.z() + 4930) <= 176 && sample.ice() > .6;
        };
    }

    private static Stream<ChunkPos> peaks(ServerLevel star) {
        return cells(star, "tianzhu_mountain", 100).map(position -> new ChunkPos(position.getX() >> 9, position.getZ() >> 9)).distinct()
                .flatMap(region -> SkyPillar.peak(star, region.x, region.z).stream()).map(ChunkPos::new);
    }

    private static boolean isPeak(ServerLevel star, ChunkPos chunk) {
        return SkyPillar.peak(star, chunk.x >> 5, chunk.z >> 5).filter(peak -> new ChunkPos(peak).equals(chunk) && SkyPillar.prominent(star, peak)).isPresent();
    }

    private static boolean hasPillar(LevelChunk chunk) {
        boolean[] found = {false};
        chunk.findBlocks(state -> state.is(SkyPillar.STONE.get()) && state.getValue(SkyPillar.SECTION) == 0, (foot, state) ->
                found[0] = IntStream.range(0, 5).allMatch(section -> {
                    var part = chunk.getBlockState(foot.immutable().above(section));
                    return part.is(SkyPillar.STONE.get()) && part.getValue(SkyPillar.SECTION) == section;
                }));
        return found[0];
    }

    /** The mod records a finished landmark once the chunk is done, so each tick first reads the record and then generates a chunk. */
    private static void findLandmark(GameTestHelper helper, Landmark site) {
        var star = star(helper);
        long seed = star.getSeed();
        int height = site == Landmark.TIDE ? 50 : 100;
        var search = new Search(star, site.name(), map(),
                chunk -> LandmarkFeature.candidate(seed, chunk, site) && !LandmarkFeature.reserved(seed, chunk)
                        && isIn(star, chunk, site.biome, height)
                        && (site != Landmark.STREAM || isShore(star, chunk, 0)) && biome(star, ground(star, chunk)).equals(site.biome));
        helper.succeedWhen(() -> {
            var places = discovered(star, site);
            if (places.length == 0) {
                search.next();
                throw search.unfinished();
            }
            search.report(new ChunkPos(BlockPos.of(places[0])));
            var missing = LongStream.of(places).mapToObj(BlockPos::of).filter(place -> !stands(star, site, place)).map(BlockPos::toShortString).toList();
            if (!missing.isEmpty()) helper.testInfo.fail(new GameTestAssertException("recorded but not built at " + String.join(" and ", missing)));
        });
    }

    /** Whether the design that belongs to the chunk is built around {@code origin}, turned in any direction. */
    private static boolean stands(ServerLevel star, Landmark site, BlockPos origin) {
        var plan = site.design(RandomSupport.mixStafford13(star.getSeed() ^ new ChunkPos(origin).toLong() ^ site.name().hashCode()));
        return Stream.of(Rotation.values()).anyMatch(rotation -> site == Landmark.WALK ? isPaved(star, plan, origin, rotation) : isBuilt(star, plan, origin, rotation));
    }

    /** Rewards, inhabitants and later features may take the place of a few blocks. */
    private static boolean isBuilt(ServerLevel star, LandmarkPlan plan, BlockPos origin, Rotation rotation) {
        var blocks = plan.blocks.entrySet().stream().filter(entry -> !entry.getValue().isAir() && !entry.getValue().is(Blocks.WATER)).toList();
        long built = blocks.stream().filter(entry -> star.getBlockState(origin.offset(entry.getKey().rotate(rotation))).is(entry.getValue().getBlock())).count();
        return !blocks.isEmpty() && built >= .9 * blocks.size();
    }

    /** A path follows the ground and skips stones, but the mod only lays one with at least eight rows. */
    private static boolean isPaved(ServerLevel star, LandmarkPlan plan, BlockPos origin, Rotation rotation) {
        return plan.blocks.entrySet().stream().filter(entry -> !entry.getValue().isAir())
                .filter(entry -> IntStream.rangeClosed(-1, 1).anyMatch(rise ->
                        star.getBlockState(origin.offset(entry.getKey().rotate(rotation)).above(rise)).is(entry.getValue().getBlock())))
                .mapToInt(entry -> entry.getKey().getZ()).distinct().count() >= 8;
    }

    /** Whether the untouched land within the chunk goes from below the water to at least {@code height} blocks above it. */
    private static boolean isShore(ServerLevel star, ChunkPos chunk, int height) {
        var heights = Stream.of(chunk.getBlockAt(2, 0, 2), chunk.getBlockAt(13, 0, 2), chunk.getBlockAt(2, 0, 13), chunk.getBlockAt(13, 0, 13))
                .mapToInt(column -> ground(star, column).getY()).summaryStatistics();
        return heights.getMin() < star.getSeaLevel() - 2 && heights.getMax() >= star.getSeaLevel() + height;
    }

    private static BlockPos ground(ServerLevel star, ChunkPos chunk) {
        return ground(star, chunk.getBlockAt(8, 0, 8));
    }

    private static BlockPos ground(ServerLevel star, BlockPos column) {
        var source = star.getChunkSource();
        return column.atY(source.getGenerator().getBaseHeight(column.getX(), column.getZ(), Heightmap.Types.OCEAN_FLOOR_WG, star, source.randomState()) - 1);
    }

    /** Where the mod has recorded finished landmarks of this kind, which is what lets a visitor discover them. */
    private static long[] discovered(ServerLevel star, Landmark site) {
        var records = star.getDataStorage().get(new SavedData.Factory<SavedData>(() -> {
            throw new IllegalStateException("Only read");
        }, (tag, provider) -> {
            throw new IllegalStateException("Nothing is saved in a fresh world");
        }), "miststar_discoveries");
        return records == null ? new long[0] : records.save(new CompoundTag(), star.registryAccess()).getLongArray("l" + site.name());
    }
}
