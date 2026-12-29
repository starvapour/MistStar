package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

final class SettlementFeature extends Feature<NoneFeatureConfiguration> {
    private static final int BUFFER = 4;
    private static final int[] COLUMNS = {8, 4, 12, 2, 13};
    private static final int[] DENSE_COLUMNS = {8, 4, 12, 2, 13, 6, 10, 1, 14, 3, 5, 7, 9, 11};
    private static final Rotation[] TURNS = Rotation.values();
    private static final Rotation[] FIXED = {Rotation.NONE};

    SettlementFeature() { super(NoneFeatureConfiguration.CODEC); }

    // 同类每行独立错位，步长扣去块内寻址偏移后仍满足间距，异类共用隔块网格避免相交
    static boolean candidate(long seed, ChunkPos chunk, Settlement site) {
        if (((chunk.x | chunk.z) & 1) != 0) return false;
        int step = Math.ceilDiv(site.spacing + 15, 32);
        long salt = RandomSupport.mixStafford13(seed ^ site.id.hashCode());
        if (Math.floorMod(chunk.z / 2, step) != Math.floorMod(salt, step)) return false;
        return Math.floorMod(chunk.x / 2, step) == Math.floorMod(RandomSupport.mixStafford13(salt ^ chunk.z), step);
    }

    // 聚落按原有选址顺序优先，随后是野外银行，最后是地标
    static boolean reserved(WorldGenLevel level, ChunkPos chunk, Settlement current) {
        long seed=level.getSeed();
        if (current==Settlement.ALL.getFirst()) return false;
        boolean landmark=(chunk.x & chunk.z & 1)!=0;
        // 只读种子和气候，避免加载邻区块或依赖建筑的生成先后
        for (int dx=1-BUFFER;dx<BUFFER;dx++) for (int dz=1-BUFFER;dz<BUFFER;dz++) {
            if ((((chunk.x+dx) | (chunk.z+dz))&1)!=0 || (dx|dz)==0 || dx*dx+dz*dz>=BUFFER*BUFFER) continue;
            var other=new ChunkPos(chunk.x+dx,chunk.z+dz);
            for (var site:Settlement.ALL) {
                if (site==current) break;
                if (candidate(seed,other,site) && habitat(level,other,site)) return true;
            }
            if (landmark && BankOutpost.candidate(seed,other) && habitat(level,other,null)) return true;
        }
        return false;
    }

    private static boolean habitat(WorldGenLevel level,ChunkPos c,Settlement site) {
        // 与群系罗盘同取地表气候，同时覆盖边界的群系采样偏移
        int x=c.x*4,z=c.z*4;
        for (int i=x-1;i<=x+4;i++) for (int j=z-1;j<=z+4;j++) {
            var id=level.getUncachedNoiseBiome(i,48,j).unwrapKey().orElseThrow().location();
            if (!id.getNamespace().equals("miststar")) continue;
            if (site==null ? BankOutpost.job(id.getPath())!=null : site.accepts(id.getPath())) return true;
        }
        return false;
    }

    private static String biome(WorldGenLevel level, BlockPos p) {
        return Grove.biomeAt(level, p).unwrapKey().map(k -> k.location())
                .filter(id -> id.getNamespace().equals("miststar")).map(id -> id.getPath()).orElse("");
    }

    private static boolean edge(WorldGenLevel level, BlockPos p, Settlement site, String region) {
        // 北元两地之间常隔着一带耀月林，雪林外缘与原野北缘均可驻守
        for (int radius = 32; radius <= 64; radius += 32) {
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                String other = biome(level, p.offset(dx * radius, 0, dz * radius));
                if (!other.equals(region) && site.accepts(other)) return true;
                if (site == Settlement.OUTPOST && other.equals("moonlight_forest")
                        && (region.equals("snow_grove") || dz < 0)) return true;
            }
        }
        return false;
    }

    static BlockPos surface(WorldGenLevel level, int x, int z) {
        var type = level instanceof WorldGenRegion ? Heightmap.Types.OCEAN_FLOOR_WG : Heightmap.Types.OCEAN_FLOOR;
        var p = new BlockPos(x, level.getHeight(type, x, z), z);
        while (p.getY() > level.getMinBuildHeight()) {
            var state = level.getBlockState(p.below());
            if (!state.is(BlockTags.LEAVES) && !state.is(Blocks.SNOW) && !state.isAir()) break;
            p = p.below();
        }
        return p;
    }

    private static boolean nearTree(WorldGenLevel level, BlockPos p, Settlement site, Block log, Rotation rotation) {
        // 只认建筑用地外的原生树干，避免整地后失去邻树
        boolean turned = rotation.rotate(Direction.SOUTH).getAxis() == Direction.Axis.X;
        int rx = (turned ? site.depth : site.width) / 2;
        int rz = (turned ? site.width : site.depth) / 2;
        for (var q : BlockPos.betweenClosed(p.offset(-14, -2, -14), p.offset(14, 3, 14))) {
            if (Math.abs(q.getX() - p.getX()) <= rx && Math.abs(q.getZ() - p.getZ()) <= rz) continue;
            if (level.getBlockState(q).is(log) && level.getBlockState(q.above()).is(log)) return true;
        }
        return false;
    }

    private static int waterline(WorldGenLevel level, BlockPos p) {
        var type = level instanceof WorldGenRegion ? Heightmap.Types.WORLD_SURFACE_WG : Heightmap.Types.WORLD_SURFACE;
        int y = level.getHeight(type, p.getX(), p.getZ());
        return level.getFluidState(p.atY(y - 1)).is(FluidTags.WATER) ? y : level.getMinBuildHeight();
    }

    static boolean terrain(WorldGenLevel level, BlockPos p, Settlement site, Rotation rotation, boolean shore) {
        boolean sea = site.primary.aquatic;
        if (sea) {
            int depth = site == Settlement.BERTH ? 14 : 8;
            for (int i = 0; i < depth; i++) if (!level.getFluidState(p.above(i)).is(FluidTags.WATER)) return false;
        } else if (!level.getFluidState(p).isEmpty()) return false;
        if (shore) {
            // 栈桥伸入开敞水面，背面接陆，允许中段在浅水补墩
            var front = rotation.rotate(Direction.SOUTH);
            int waterline = waterline(level, p.relative(front, site.depth / 2 + 1));
            if (waterline > p.getY() || waterline < p.getY() - 3) return false;
        }
        for (int dx : new int[]{-site.width / 2, 0, (site.width - 1) / 2})
            for (int dz : new int[]{-site.depth / 2, 0, (site.depth - 1) / 2}) {
                var at = p.offset(new BlockPos(dx,0,dz).rotate(rotation));
                var q = surface(level, at.getX(), at.getZ());
                int rise = q.getY() - p.getY();
                if (shore) {
                    if (rise > 2 || rise < (dz > 0 ? -10 : dz == 0 ? -6 : -3)) return false;
                    if (dz < 0 && dx == 0 && !level.getFluidState(q).isEmpty()) return false;
                } else if (site == Settlement.LOFT) {
                    if (rise > 3 || rise < (dz > 0 ? -6 : -3) || !level.getFluidState(q).isEmpty()) return false;
                } else if (Math.abs(rise) > 2 || !sea && !level.getFluidState(q).isEmpty()) return false;
                if (sea && !level.getFluidState(q.above(site.height - 1)).is(FluidTags.WATER)) return false;
            }
        // 避免截断穿出屋顶的树干或留下贴着诊疗院的针刺
        for (int x = -site.width / 2; x <= (site.width - 1) / 2; x++)
            for (int z = -site.depth / 2; z <= (site.depth - 1) / 2; z++)
                if (level.getBlockState(p.offset(new BlockPos(x, site.height - 1, z).rotate(rotation))).is(BlockTags.LOGS)) return false;
        if (site == Settlement.CLINIC)
            for (var q : BlockPos.betweenClosed(p.offset(-7, 0, -6), p.offset(7, 2, 6)))
                if ((Math.abs(q.getX() - p.getX()) == 7 || Math.abs(q.getZ() - p.getZ()) == 6)
                        && Needlewood.host(level.getBlockState(q))) return false;
        return site != Settlement.LOFT || nearTree(level, p, site, Shore.block(Thunderwood.LOG), rotation);
    }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var level = context.level();
        if (!Starplate.onStar(level.getLevel())) return false;
        var chunk = new ChunkPos(context.origin());
        for (var site : Settlement.ALL) {
            if (!candidate(level.getSeed(), chunk, site) || reserved(level,chunk,site)) continue;
            BlockPos fallback = null;
            boolean shore = switch (site) {
                case DOCK, LAB, FERRY, DYE -> true;
                default -> false;
            };
            boolean turn = shore || site == Settlement.LOFT;
            for (int x : turn ? DENSE_COLUMNS : COLUMNS) for (int z = 1; z <= 14; z++) {
                var p = surface(level, chunk.getMinBlockX() + x, chunk.getMinBlockZ() + z);
                if (p.getY() <= level.getMinBuildHeight() || p.getY() + site.height >= level.getMaxBuildHeight()) continue;
                var ground = level.getBlockState(p.below());
                if (ground.is(BlockTags.LOGS) || !ground.isSolidRender(level, p.below())) continue;
                if (shore && level.isWaterAt(p)) {
                    int y = waterline(level, p);
                    if (y <= p.getY() || y > p.getY() + 6) continue;
                    p = p.atY(y);
                }
                String region = biome(level, p);
                if (!site.accepts(region) || CityFringe.overlaps(level,p,(site.width+site.depth+1)/2)) continue;
                if (site == Settlement.ALTAR || site == Settlement.LAB) {
                    var climate = level.getLevel().getChunkSource().randomState().sampler().sample(p.getX() >> 2, p.getY() >> 2, p.getZ() >> 2);
                    if (site == Settlement.ALTAR && climate.humidity() <= 800) continue;
                    if (site == Settlement.LAB && (climate.temperature() < -3500 || climate.temperature() >= 6500)) continue;
                }
                // 织染院自带小水池，找不到开敞岸线时再用溪谷干地
                if (site == Settlement.DYE && fallback == null && terrain(level, p, site, Rotation.NONE, false)) fallback = p;
                for (var rotation : turn ? TURNS : FIXED) {
                    if (!terrain(level, p, site, rotation, shore)) continue;
                    if ((site == Settlement.CAMP || site == Settlement.OUTPOST || site == Settlement.FERRY && region.equals("river"))
                            && !edge(level, p, site, region)) break;
                    if (site == Settlement.MEMORIAL && !nearTree(level, p, site, Shore.block(Grove.MOON + "_log"), rotation)) {
                        fallback = p;
                        continue;
                    }
                    if (site.place(level, p, context.random(), rotation)) return true;
                }
            }
            if (fallback != null && site.place(level, fallback, context.random())) return true;
        }
        return BankOutpost.place(level,chunk);
    }
}
