package cn.miststar;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.ColorRGBA;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ColoredFallingBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import net.minecraft.world.level.material.MapColor;

final class MoonRocks {
    private MoonRocks() {}

    private static final Map<String, Supplier<Block>> BLOCKS = new LinkedHashMap<>();

    static Block block(String id) { return BLOCKS.get(id).get(); }
    static List<String> ids() { return List.copyOf(BLOCKS.keySet()); }

    private static void add(String id, Supplier<Block> factory) {
        var block = Miststar.BLOCKS.register(id, factory);
        BLOCKS.put(id, block);
        Wildlife.item(id, () -> new BlockItem(block.get(), new Item.Properties()));
    }

    private static void rock(String id, Block stone, MapColor tint) {
        add(id, () -> new Block(BlockBehaviour.Properties.ofFullCopy(stone).mapColor(tint)));
    }

    private static void loose(String id, MapColor tint, int dust) {
        add(id, () -> new ColoredFallingBlock(new ColorRGBA(dust), BlockBehaviour.Properties.ofFullCopy(Blocks.GRAVEL).mapColor(tint)));
    }

    static void register() {
        rock("shuanglin_moon_rock", Blocks.STONE, MapColor.CLAY);
        rock("shuanglin_deep_moon_rock", Blocks.DEEPSLATE, MapColor.TERRACOTTA_CYAN);
        loose("shuanglin_dust", MapColor.COLOR_LIGHT_GRAY, 0xffc5c7cc);
        rock("shuanglin_breccia", Blocks.STONE, MapColor.STONE);
        rock("shuanglin_ice_bearing_rock", Blocks.STONE, MapColor.CLAY);

        rock("gangli_moon_rock", Blocks.SMOOTH_BASALT, MapColor.TERRACOTTA_BROWN);
        rock("gangli_deep_moon_rock", Blocks.DEEPSLATE, MapColor.TERRACOTTA_BLACK);
        loose("gangli_dust", MapColor.TERRACOTTA_LIGHT_GRAY, 0xff9d6d54);
        loose("gangli_scoria", MapColor.TERRACOTTA_RED, 0xff904f3b);
        rock("gangli_lava_breccia", Blocks.SMOOTH_BASALT, MapColor.TERRACOTTA_GRAY);
        rock("gangli_volcanic_glass", Blocks.SMOOTH_BASALT, MapColor.COLOR_BLACK);

        rock("qingshang_moon_rock", Blocks.STONE, MapColor.STONE);
        rock("qingshang_deep_moon_rock", Blocks.DEEPSLATE, MapColor.DEEPSLATE);
        loose("qingshang_dust", MapColor.TERRACOTTA_LIGHT_BLUE, 0xff9f98ac);
        loose("qingshang_scree", MapColor.TERRACOTTA_CYAN, 0xff737d86);
        rock("qingshang_fault_breccia", Blocks.TUFF, MapColor.TERRACOTTA_BLUE);
        rock("qingshang_lightning_fused_rock", Blocks.STONE, MapColor.COLOR_GRAY);
    }

    static SimplexNoise field(WorldGenLevel w, String moon) {
        return new SimplexNoise(RandomSource.create(w.getSeed() ^ moon.hashCode()));
    }

    // 断面随高度横移，地表角砾带与地下伴生矿共用同一条破碎带
    static boolean fault(SimplexNoise field, BlockPos q) {
        return Math.abs(field.getValue((q.getX() + q.getY() * .72) * .063, q.getZ() * .041)) < .12;
    }

    private static boolean reserved(String moon, BlockPos hub, int x, int z) {
        if (x >= 0 && x <= LunarSurface.CENTER && Math.abs(z) <= 3) return true;
        int dx = x - hub.getX(), dz = z - hub.getZ();
        return switch (moon) {
            case "shuanglin" -> dx * dx + dz * dz <= 625;
            case "gangli" -> Math.abs(dx) <= 23 && Math.abs(dz) <= 10;
            case "qingshang" -> dx >= -29 && dx <= 25 && Math.abs(dz) <= 23;
            default -> false;
        };
    }

    // 小尺度地形用来判定崖面，较宽的剖面让积尘深度随整个坡面连续变化
    private static int depth(RandomState terrain, BlockPos p, double deposit) {
        int x = p.getX(), z = p.getZ(), y = p.getY();
        int west = LunarDensity.ground(terrain, x - 3, z), east = LunarDensity.ground(terrain, x + 3, z);
        int north = LunarDensity.ground(terrain, x, z - 3), south = LunarDensity.ground(terrain, x, z + 3);
        int low = Math.min(y, Math.min(Math.min(west, east), Math.min(north, south)));
        int high = Math.max(y, Math.max(Math.max(west, east), Math.max(north, south)));
        int slope = high - low;
        if (slope > 8 || deposit > .84 - .06 * slope) return 0;
        if (LunarDensity.ground(terrain, x - 1, z) < y - 1 || LunarDensity.ground(terrain, x + 1, z) < y - 1
                || LunarDensity.ground(terrain, x, z - 1) < y - 1 || LunarDensity.ground(terrain, x, z + 1) < y - 1) return 0;
        if (slope >= 4 || deposit > .23) return 1;
        return slope <= 2 && deposit < -.24 ? 3 : 2;
    }

    // 只向下替换本区块的天然实心柱，矿脉、冰腔和建筑都在地表稳定后放置
    static boolean decorate(WorldGenLevel w, ChunkPos chunk, String moon, RandomSource random) {
        var floor = w instanceof WorldGenRegion ? Heightmap.Types.OCEAN_FLOOR_WG : Heightmap.Types.OCEAN_FLOOR;
        var field = field(w, moon);
        var stone = block(moon + "_moon_rock");
        var dust = block(moon + "_dust");
        var terrain = w.getLevel().getChunkSource().randomState();
        var hub = LunarSurface.landmark(w.getLevel(), chunk.getMiddleBlockX(), chunk.getMiddleBlockZ());
        var vent = moon.equals("qingshang") ? LunarDetails.nearestVent(terrain, chunk) : null;
        boolean changed = false;
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                if (reserved(moon, hub, x, z) || moon.equals("shuanglin") && LunarDensity.mirrorLake(terrain, x, z)) continue;
                int y = w.getHeight(floor, x, z) - 1;
                var p = new BlockPos(x, y, z);
                if (!w.isEmptyBlock(p.above())) continue;
                int zone = LunarDensity.sample(terrain, x, z).zone();
                double grain = field.getValue(x * .036, z * .031);
                double deposit = field.getValue(x * .009, z * .011) + .14 * grain;
                int thickness = depth(terrain, p, deposit);
                changed |= switch (moon) {
                    case "shuanglin" -> ice(w, p, stone, dust, zone, grain, thickness, field);
                    case "gangli" -> lava(w, p, stone, dust, grain, thickness, field);
                    case "qingshang" -> storm(w, p, stone, dust, zone, grain, thickness, field, vent);
                    default -> false;
                };
            }
        }
        return changed;
    }

    private static boolean seam(WorldGenLevel w, BlockPos top, Block stone, Block cap, Block material, int thickness) {
        boolean changed = false;
        for (int i = 0; i < thickness; i++) {
            var p = top.below(i);
            var host = w.getBlockState(p);
            if (!host.is(stone) && !host.is(cap)) break;
            if (!host.is(material)) changed |= w.setBlock(p, material.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        return changed;
    }

    private static boolean cover(WorldGenLevel w, BlockPos p, Block stone, Block cap, Block dust, int thickness) {
        if (thickness == 0) return seam(w, p, stone, cap, stone, 1);
        return seam(w, p, stone, cap, dust, thickness);
    }

    private static boolean ice(WorldGenLevel w, BlockPos p, Block stone, Block dust, int zone, double grain, int thickness, SimplexNoise field) {
        var top = w.getBlockState(p);
        if (top.is(Blocks.PACKED_ICE)) {
            boolean changed = false;
            // 冰盖与岩床的交界处凝成斜向冰脉，普通湖面保留陨击所需的浮冰
            if (grain > .36) {
                var base = p;
                for (int i = 0; i < 28 && w.getBlockState(base).is(Blocks.PACKED_ICE); i++) base = base.below();
                changed = seam(w, base, stone, stone, block("shuanglin_ice_bearing_rock"), grain > .75 ? 3 : grain > .54 ? 2 : 1);
            }
            double line = field.getValue(p.getX() * .019 + 83, p.getZ() * .024 - 23) + .15 * grain;
            if (Math.abs(line) < .10)
                changed |= seam(w, p, Blocks.PACKED_ICE, Blocks.PACKED_ICE, LunarMaterials.block("comet_ice"), 2);
            return changed;
        }
        if (!top.is(stone)) return false;
        if (zone == 1 && p.getY() >= 60 && thickness == 0 && grain < -.27)
            return seam(w, p, stone, stone, block("shuanglin_breccia"), 2);
        if (zone == 2 && p.getY() > 84 && thickness == 0 && grain > .56)
            return seam(w, p, stone, stone, block("shuanglin_ice_bearing_rock"), 2);
        return cover(w, p, stone, stone, dust, thickness);
    }

    private static boolean lava(WorldGenLevel w, BlockPos p, Block stone, Block dust, double grain, int thickness, SimplexNoise field) {
        var cap = Blocks.SMOOTH_BASALT;
        var top = w.getBlockState(p);
        int y = p.getY();
        if (y < 63 || !top.is(cap) && !top.is(stone)) return false;
        // 在海岸上保留冷壳，玻璃与角砾沿熔流前缘向陆地内部延伸
        double flow = field.getValue(p.getX() * .019, p.getZ() * .043) + .13 * grain;
        if (y <= 68 && flow > .11 + .10 * (y - 63))
            return seam(w, p, stone, cap, LunarMaterials.block("flow_crust"), 1);
        if (y <= 65 && flow < -.62) return seam(w, p, stone, cap, block("gangli_volcanic_glass"), 1);
        if (y <= 75 && flow < -.49 && thickness <= 1) return seam(w, p, stone, cap, block("gangli_lava_breccia"), 2);
        if (y >= 75 && grain > .74 && thickness > 0) return seam(w, p, stone, cap, block("gangli_scoria"), 1);
        if (thickness == 0 && flow > .48) return false;
        boolean changed = cover(w, p, stone, cap, dust, thickness);
        if (flow < -.50) changed |= seam(w, p.below(5 + (int) Math.round(grain)), stone, cap, block("gangli_volcanic_glass"), 1);
        return changed;
    }

    private static boolean storm(WorldGenLevel w, BlockPos p, Block stone, Block dust, int zone, double grain, int thickness,
                                 SimplexNoise field, BlockPos vent) {
        var top = w.getBlockState(p);
        if (!top.is(Blocks.TUFF) && !top.is(stone)) return false;
        if (vent != null) {
            int dx = p.getX() - vent.getX(), dz = p.getZ() - vent.getZ();
            if (dx * dx + dz * dz <= 16) return false;
            if (Math.hypot(dx, dz) < 8 + 3 * grain)
                return seam(w, p, stone, Blocks.TUFF, LunarMaterials.block("vent_tuff"), 2);
        }
        // 碎屑沉积在井盆或崖脚，雷击熔痕只见于高亢的裸岩
        if (zone != 0 && thickness > 0 && p.getY() < (zone == 2 ? 96 : 74) && grain < -.72)
            return seam(w, p, stone, Blocks.TUFF, block("qingshang_scree"), 1);
        if (thickness == 0 && p.getY() >= 95 && grain > .78)
            return seam(w, p, stone, Blocks.TUFF, block("qingshang_lightning_fused_rock"), 1);
        boolean changed = false;
        if (zone == 2) {
            for (int i = thickness; i < 13; i++) {
                var q = p.below(i);
                if (fault(field, q)) changed |= seam(w, q, stone, Blocks.TUFF, block("qingshang_fault_breccia"), 1);
            }
        }
        if (thickness == 0 && top.is(Blocks.TUFF) && grain < -.32) return changed;
        changed |= cover(w, p, stone, Blocks.TUFF, dust, thickness);
        return changed;
    }
}
