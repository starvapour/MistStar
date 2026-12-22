package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

final class SettlementFeature extends Feature<NoneFeatureConfiguration> {
    SettlementFeature() { super(NoneFeatureConfiguration.CODEC); }

    // 同类每行独立错位，步长扣去块内寻址偏移后仍满足间距，异类共用隔块网格避免相交
    static boolean candidate(long seed, ChunkPos chunk, Settlement site) {
        if (((chunk.x | chunk.z) & 1) != 0) return false;
        int step = Math.ceilDiv(site.spacing + 15, 32);
        long salt = RandomSupport.mixStafford13(seed ^ site.id.hashCode());
        if (Math.floorMod(chunk.z / 2, step) != Math.floorMod(salt, step)) return false;
        return Math.floorMod(chunk.x / 2, step) == Math.floorMod(RandomSupport.mixStafford13(salt ^ chunk.z), step);
    }

    private static String biome(WorldGenLevel level, BlockPos p) {
        return Grove.biomeAt(level, p).unwrapKey().map(k -> k.location())
                .filter(id -> id.getNamespace().equals("miststar")).map(id -> id.getPath()).orElse("");
    }

    private static boolean edge(WorldGenLevel level, BlockPos p, String target) {
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++)
            if ((dx != 0 || dz != 0) && biome(level, p.offset(dx * 32, 0, dz * 32)).equals(target)) return true;
        return false;
    }

    private static BlockPos surface(WorldGenLevel level, int x, int z) {
        var p = new BlockPos(x, level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z), z);
        while (p.getY() > level.getMinBuildHeight()) {
            var state = level.getBlockState(p.below());
            if (!state.is(BlockTags.LEAVES) && !state.is(Blocks.SNOW) && !state.isAir()) break;
            p = p.below();
        }
        return p;
    }

    private static boolean nearTree(WorldGenLevel level, BlockPos p, Settlement site, Block log) {
        // 只认建筑用地外的原生树干，避免整地后失去邻树
        for (var q : BlockPos.betweenClosed(p.offset(-14, -2, -14), p.offset(14, 3, 14))) {
            if (Math.abs(q.getX() - p.getX()) <= site.width / 2 && Math.abs(q.getZ() - p.getZ()) <= site.depth / 2) continue;
            if (level.getBlockState(q).is(log) && level.getBlockState(q.above()).is(log)) return true;
        }
        return false;
    }

    private static boolean terrain(WorldGenLevel level, BlockPos p, Settlement site, String region) {
        if (!site.accepts(region) || CityFringe.overlaps(level,p,(site.width+site.depth+1)/2)) return false;
        boolean sea = site.primary.aquatic;
        boolean shore = switch (site) {
            case DOCK, LAB, FERRY, DYE -> true;
            default -> false;
        };
        if (sea) {
            int depth = site == Settlement.BERTH ? 14 : 8;
            for (int i = 0; i < depth; i++) if (!level.getFluidState(p.above(i)).is(FluidTags.WATER)) return false;
        } else if (!level.getFluidState(p).isEmpty()) return false;
        if (shore) {
            // 栈桥朝南，末端外须有开敞水面
            var bank = p.south(site.depth / 2 + 1);
            int waterline = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, bank.getX(), bank.getZ());
            if (waterline > p.getY() || waterline < p.getY() - 3
                    || !level.getFluidState(bank.atY(waterline - 1)).is(FluidTags.WATER)) return false;
        }
        for (int dx : new int[]{-site.width / 2, 0, (site.width - 1) / 2})
            for (int dz : new int[]{-site.depth / 2, 0, (site.depth - 1) / 2}) {
                var q = surface(level, p.getX() + dx, p.getZ() + dz);
                int rise = q.getY() - p.getY();
                if (rise > 2 || rise < (shore && dz > 0 ? -8 : -2)) return false;
                if (!sea && (!shore || dz <= 0) && !level.getFluidState(q).isEmpty()) return false;
                if (sea && !level.getFluidState(q.above(site.height - 1)).is(FluidTags.WATER)) return false;
            }
        // 避免截断穿出屋顶的树干或留下贴着诊疗院的针刺
        for (int x = -site.width / 2; x <= (site.width - 1) / 2; x++)
            for (int z = -site.depth / 2; z <= (site.depth - 1) / 2; z++)
                if (level.getBlockState(p.offset(x, site.height - 1, z)).is(BlockTags.LOGS)) return false;
        if (site == Settlement.CLINIC)
            for (var q : BlockPos.betweenClosed(p.offset(-7, 0, -6), p.offset(7, 2, 6)))
                if ((Math.abs(q.getX() - p.getX()) == 7 || Math.abs(q.getZ() - p.getZ()) == 6)
                        && Needlewood.host(level.getBlockState(q))) return false;
        var climate = level.getLevel().getChunkSource().randomState().sampler().sample(p.getX() >> 2, p.getY() >> 2, p.getZ() >> 2);
        return switch (site) {
            case ALTAR -> climate.humidity() > 800;
            case CAMP -> edge(level, p, region.equals("prairie") ? "moonlight_forest" : "prairie");
            case OUTPOST -> region.equals("snow_grove") ? edge(level, p, "northern_plains")
                    : biome(level, p.north(32)).equals("snow_grove");
            case LOFT -> nearTree(level, p, site, Shore.block(Thunderwood.LOG));
            case FERRY -> region.equals("gulong_rainforest") || edge(level, p, "gulong_rainforest");
            case LAB -> climate.temperature() >= -3500 && climate.temperature() <= 3000;
            default -> true;
        };
    }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var level = context.level();
        if (!Starplate.onStar(level.getLevel())) return false;
        var chunk = new ChunkPos(context.origin());
        for (var site : Settlement.values()) {
            if (!candidate(level.getSeed(), chunk, site)) continue;
            BlockPos fallback = null;
            // 逐列寻找实际干岸，江河群系不一定有水道
            for (int x : new int[]{8, 4, 12, 2, 13}) for (int z = 1; z <= 14; z++) {
                var p = surface(level, chunk.getMinBlockX() + x, chunk.getMinBlockZ() + z);
                if (p.getY() <= level.getMinBuildHeight() || p.getY() + site.height >= level.getMaxBuildHeight()) continue;
                var ground = level.getBlockState(p.below());
                if (ground.is(BlockTags.LOGS) || !ground.isSolidRender(level, p.below())) continue;
                String region = biome(level, p);
                if (!terrain(level, p, site, region)) continue;
                if (site == Settlement.MEMORIAL && !nearTree(level, p, site, Shore.block(Grove.MOON + "_log"))) {
                    fallback = p;
                    continue;
                }
                if (site.place(level, p, context.random())) return true;
            }
            if (fallback != null && site.place(level, fallback, context.random())) return true;
        }
        return false;
    }
}
