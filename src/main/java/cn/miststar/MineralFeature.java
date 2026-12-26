package cn.miststar;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import net.minecraft.world.level.levelgen.structure.templatesystem.TagMatchTest;
import net.neoforged.neoforge.common.Tags;

final class MineralFeature extends Feature<NoneFeatureConfiguration> {
    private static final TagKey<Block> DISABLED = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath("miststar", "disabled_mineral_ores"));

    MineralFeature() { super(NoneFeatureConfiguration.CODEC); }

    private static final class Host extends TagMatchTest {
        Host(TagKey<Block> tag) { super(tag); }

        @Override public boolean test(BlockState state, RandomSource random) {
            return super.test(state, random) && !state.hasBlockEntity() && state.getFluidState().isEmpty()
                    && !state.is(Tags.Blocks.ORES);
        }
    }

    private static final Host STONE = new Host(BlockTags.STONE_ORE_REPLACEABLES);
    private static final Host DEEP = new Host(BlockTags.DEEPSLATE_ORE_REPLACEABLES);

    private enum Profile { TRIANGLE, UNIFORM, BELOW_ROCK, SCATTERED, SCATTERED_EXTRA }

    private record Batch(String material, Profile profile, int low, int high, int count,
                         Set<String> regions, OreConfiguration config, long salt) {
        Batch(String material, Profile profile, int low, int high, int count, int size, float discard, String... regions) {
            this(material, profile, low, high, count, Set.of(regions),
                    new OreConfiguration(List.of(
                            OreConfiguration.target(STONE, Minerals.block(material + "_ore").defaultBlockState()),
                            OreConfiguration.target(DEEP, Minerals.block("deepslate_" + material + "_ore").defaultBlockState())),
                            size, discard), RandomSupport.mixStafford13((material + "/" + profile).hashCode()));
        }

        // 数据包可按矿种交给外部提供者，任一宿主停投时两种岩性及所有高度批次一同停投
        boolean disabled() {
            for (var target : config.targetStates) if (target.state.is(DISABLED)) return true;
            return false;
        }

        int height(WorldGenLevel level, BlockPos column, RandomSource random) {
            return switch (profile) {
                case TRIANGLE, SCATTERED -> {
                    int half = (high - low) / 2;
                    yield low + random.nextInt(half + 1) + random.nextInt(half + 1);
                }
                case UNIFORM, SCATTERED_EXTRA -> random.nextIntBetweenInclusive(low, high);
                case BELOW_ROCK -> rock(level, column, random) - random.nextIntBetweenInclusive(low, high);
            };
        }

        boolean enriched(WorldGenLevel level, BlockPos pos, String biome) {
            if (material.equals("cobalt")) return companion(level, pos);
            return regions.contains(biome) || regions.contains(region(level, pos.atY(192)));
        }
    }

    // 首次生成再取已注册的矿石，矿团和散矿共用原版对实际宿主与临空的逐格判定
    private static final class Deposits {
        static final Set<String> NATURAL = BiomeCompass.BIOMES.stream()
                .filter(id -> !id.equals("cloud_vault") && CityGrid.Kind.byId(id) == null).collect(Collectors.toUnmodifiableSet());
        static final List<Batch> BATCHES = List.of(
                new Batch("tin", Profile.TRIANGLE, -32, 64, 4, 8, 0, "indigo_glade", "river", "prairie"),
                new Batch("tin", Profile.BELOW_ROCK, 6, 26, 2, 8, 0),
                new Batch("zinc", Profile.UNIFORM, -56, 60, 4, 9, 0, "xundi_rift", "star_isles"),
                new Batch("zinc", Profile.BELOW_ROCK, 10, 32, 2, 9, 0),
                new Batch("aluminum", Profile.TRIANGLE, -36, 44, 3, 7, 0, "gulong_rainforest", "tianhuang_barrens"),
                new Batch("aluminum", Profile.BELOW_ROCK, 5, 20, 2, 7, 0),
                new Batch("osmium", Profile.TRIANGLE, -48, 44, 4, 8, 0, "tianzhu_mountain", "xiankong_mountain"),
                new Batch("osmium", Profile.BELOW_ROCK, 12, 36, 1, 8, 0),
                new Batch("lead", Profile.TRIANGLE, -56, 32, 4, 7, .25f, "nuclear_wasteland"),
                new Batch("silver", Profile.TRIANGLE, -52, 24, 3, 7, .25f, "abyss", "deep_caverns"),
                new Batch("nickel", Profile.UNIFORM, -56, 16, 3, 6, 0, "dragon_volcano", "abyss"),
                new Batch("uranium", Profile.TRIANGLE, -56, -8, 2, 6, .5f, "nuclear_wasteland"),
                new Batch("fluorite", Profile.TRIANGLE, -56, 8, 2, 8, .35f, "deep_caverns", "tianming_valley"),
                new Batch("apatite", Profile.TRIANGLE, -32, 48, 3, 7, 0, "rainbow_shelf", "moonlight_forest"),
                new Batch("cinnabar", Profile.TRIANGLE, -52, 12, 1, 6, .25f, "dragon_volcano"),
                new Batch("niter", Profile.UNIFORM, -40, 32, 2, 6, 0, "qiumo_desert", "tianhuang_barrens"),
                new Batch("sulfur", Profile.TRIANGLE, -48, 24, 2, 7, 0, "dragon_volcano", "nuclear_wasteland"),
                new Batch("salt", Profile.UNIFORM, -32, 24, 1, 7, 0, "qiumo_desert", "star_isles"),
                new Batch("lignite_coal", Profile.TRIANGLE, -24, 56, 2, 10, 0, "moonlight_forest", "prairie"),
                new Batch("antimony", Profile.TRIANGLE, -40, 32, 2, 6, 0, "tianhuang_barrens"),
                new Batch("tungsten", Profile.TRIANGLE, -56, -4, 1, 6, .25f, "tianzhu_mountain", "dragon_volcano"),
                new Batch("monazite", Profile.UNIFORM, -52, 8, 1, 5, .25f, "abyss", "xundi_rift"),
                new Batch("platinum", Profile.SCATTERED, -32, -16, 1, 3, 1),
                new Batch("platinum", Profile.SCATTERED_EXTRA, -56, -8, 1, 2, 1, "abyss", "xiankong_mountain"),
                new Batch("iridium", Profile.SCATTERED, -44, -28, 1, 3, 1),
                new Batch("iridium", Profile.SCATTERED_EXTRA, -56, -8, 1, 2, 1, "xundi_rift"),
                new Batch("ruby", Profile.TRIANGLE, -44, 20, 1, 5, .25f, "dragon_volcano"),
                new Batch("sapphire", Profile.TRIANGLE, -44, 20, 1, 5, .25f, "polar_ice"),
                new Batch("peridot", Profile.TRIANGLE, -40, 24, 1, 5, .25f, "rainbow_shelf"),
                new Batch("cobalt", Profile.TRIANGLE, -56, 8, 2, 6, .25f),
                new Batch("magnesium", Profile.TRIANGLE, -36, 44, 2, 7, 0, "xundi_rift", "dragon_volcano"),
                new Batch("lithium", Profile.TRIANGLE, -48, 16, 2, 5, .25f, "tianzhu_mountain", "tianhuang_barrens"));
        static final Set<Block> ORES = BATCHES.stream().flatMap(batch -> batch.config.targetStates.stream())
                .map(target -> target.state.getBlock()).collect(Collectors.toUnmodifiableSet());
    }

    static boolean ore(BlockState state) { return Deposits.ORES.contains(state.getBlock()); }

    private static String region(WorldGenLevel level, BlockPos pos) {
        return level.getBiome(pos).unwrapKey().map(key -> key.location()).filter(id -> id.getNamespace().equals("miststar"))
                .map(ResourceLocation::getPath).orElse("");
    }

    private static int rock(WorldGenLevel level, BlockPos column, RandomSource random) {
        var type = level instanceof WorldGenRegion ? Heightmap.Types.OCEAN_FLOOR_WG : Heightmap.Types.OCEAN_FLOOR;
        int top = level.getHeight(type, column.getX(), column.getZ()) - 1;
        var cursor = column.mutable();
        for (int y = top; y > level.getMinBuildHeight(); y--) {
            var state = level.getBlockState(cursor.setY(y));
            if (STONE.test(state, random) || DEEP.test(state, random)) return y;
        }
        return level.getMinBuildHeight();
    }

    // 钴的额外候选仅在同一深层岩段出现铜或镍时生效
    private static boolean companion(WorldGenLevel level, BlockPos pos) {
        var section = level.getChunk(pos).getSection(level.getSectionIndex(pos.getY()));
        var nickel = Minerals.block("nickel_ore");
        var deepNickel = Minerals.block("deepslate_nickel_ore");
        return section.maybeHas(s -> s.is(BlockTags.COPPER_ORES) || s.is(nickel) || s.is(deepNickel));
    }

    // 按最大矿团外缘为城市地基、地下长城和地表入口留出空间
    private static boolean reserved(CityGrid.City city, BlockPos pos) {
        if (city == null) return false;
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        return (city.layer(y - 4) || city.layer(y + 2)) && CityFringe.district(city, x, z) <= 5
                || city.kind() == CityGrid.Kind.WALL && y >= -26 && y <= 92 && CityFringe.surface(city, x, z) <= 5;
    }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var level = context.level();
        if (!Starplate.onStar(level.getLevel())) return false;
        var chunk = new ChunkPos(context.origin());
        var city = CityGrid.lookup(level.getLevel().getChunkSource().randomState()).at(chunk.getMiddleBlockX(), chunk.getMiddleBlockZ());
        long seed = RandomSupport.mixStafford13(level.getSeed()) ^ chunk.toLong();
        var random = RandomSource.create(seed);
        var vein = RandomSource.create(seed);
        boolean placed = false;
        for (var batch : Deposits.BATCHES) {
            if (batch.disabled()) continue;
            // 每个矿种与浅层、副档各自取种，改变一种矿的预算不会移动其他矿的起点
            random.setSeed(RandomSupport.mixStafford13(seed ^ batch.salt));
            boolean scattered = batch.profile == Profile.SCATTERED || batch.profile == Profile.SCATTERED_EXTRA;
            int attempts = batch.count;
            if (!scattered && batch.profile != Profile.BELOW_ROCK)
                attempts += (batch.count + random.nextInt(2)) / 2;
            for (int i = 0; i < attempts; i++) {
                // 临空舍弃和岩性冲突消耗的随机数随地形变化，矿团形状与起点分开取样
                vein.setSeed(random.nextLong());
                var column = chunk.getBlockAt(random.nextInt(16), 0, random.nextInt(16));
                var pos = column.atY(batch.height(level, column, random));
                if (level.isOutsideBuildHeight(pos) || reserved(city, pos)) continue;
                String biome = region(level, pos);
                if (!Deposits.NATURAL.contains(biome)) continue;
                // 富集只影响附加候选，铂铱仅把副档机会从八成升至一次
                if (i >= batch.count || batch.profile == Profile.SCATTERED_EXTRA && random.nextFloat() >= .8f) {
                    if (!batch.enriched(level, pos, biome)) continue;
                }
                var feature = scattered ? Feature.SCATTERED_ORE : Feature.ORE;
                placed |= feature.place(batch.config, level, context.chunkGenerator(), vein, pos);
            }
        }
        return placed;
    }
}
