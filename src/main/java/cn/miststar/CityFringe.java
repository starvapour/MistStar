package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;

// 只用城内坐标，不读取区块，也不在地形噪声线程构造建筑计划
final class CityFringe {
    private CityFringe() {}

    private static double octagon(int x, int z, int w, int d, int cut) {
        int a = Math.abs(x) - w, b = Math.abs(z) - d;
        return Math.max(Math.max(a,b), (a + b + cut) * .7071067811865476);
    }

    // 零线内保留平地。八角城门外的四条引道单独延伸到规划末端
    static double district(CityGrid.City c, int x, int z) {
        int u = c.u(x,z), v = c.v(x,z), a = Math.abs(u), b = Math.abs(v);
        int outer = Math.max(a,b), inner = Math.min(a,b);
        return switch (c.kind()) {
            case TREE -> {
                double ring = octagon(u,v,179,179,72);
                int gate = Math.max(outer - 182, inner - 10);
                int road = Math.max(outer - 192, inner - 5);
                yield Math.min(ring, Math.min(gate,road));
            }
            case SEA -> {
                // 八瓣铺装的半径为 142 + 9 cos(8θ)，由二倍角连续求值
                double rr = (double)u*u + (double)v*v;
                if (rr < 130*130) yield -14;
                double c2 = ((double)u*u - (double)v*v) / rr;
                double c4 = 2*c2*c2 - 1;
                yield Math.sqrt(rr) - 148 - 4*(2*c4*c4 - 1);
            }
            case WALL -> {
                // 最外一圈按四十格间距的厅室、廊道与井口收边，深层判定不延伸到地表
                int gap = Math.min(Math.abs(a % 40 - 20), Math.abs(b % 40 - 20));
                int mesh = Math.max(outer - 173, 10 - Math.max(Math.abs(a % 40 - 20), Math.abs(b % 40 - 20)));
                int rooms = Math.max(outer - 174, 6 - gap);
                yield Math.min(entrance(u,v), Math.min(outer - 149, Math.min(mesh,rooms)));
            }
            case PORT -> {
                // 货道、北侧河湾、造船坞和两组码头分别占地，两埠之间保留整条双向航道
                double land = Math.max(Math.max(a - 206, Math.max(-v - 181, v - 84)), (a - v - 372) * .7071067811865476);
                double river = octagon(u + 101, v + 181, 24,20,6);
                double road = octagon(u, v + 182, 7,10,2);
                double fish = octagon(u + 164, v - 101, 44,27,8);
                double dock = octagon(u - 157, v - 100, 56,50,8);
                double ferry = octagon(u, v - 97, 121,16,5);
                yield Math.min(Math.min(land, Math.min(river,road)), Math.min(ferry,Math.min(fish,dock)));
            }
        };
    }

    private static double entrance(int u, int v) {
        return octagon(u, v - 176, 14,12,5);
    }

    static double surface(CityGrid.City c, int x, int z) {
        return c.kind() == CityGrid.Kind.WALL ? entrance(c.u(x,z),c.v(x,z)) : district(c,x,z);
    }

    // 固定世界坐标的两组长短波只影响外缘，城内的地基和净空始终保持不变
    private static double bend(CityGrid.City c, int x, int z) {
        double phase = (c.seed() & 1023) * .006135923151542565;
        double u = c.u(x,z), v = c.v(x,z);
        return .61 * Math.sin(.072*u + .044*v + phase) + .39 * Math.sin(.184*v - .113*u - phase);
    }

    static boolean urban(CityGrid.City c, int x, int z) {
        double d = district(c,x,z);
        return d <= 1 || d < 7 && d <= 4 + 3*bend(c,x,z);
    }

    static double blend(CityGrid.City c, int x, int z) {
        double d = surface(c,x,z);
        if (d <= 0) return 1;
        if (d >= 70) return 0;
        double k = Math.min(1, d / (54 + 16*bend(c,x,z)));
        return 1 - k*k*(3 - 2*k);
    }

    static int harborFloor(CityGrid.City c, int x, int z) {
        int u = c.u(x,z), v = c.v(x,z);
        if (v <= 78) return 64;
        if (v >= 97) return 54;
        int a = Math.abs(u);
        if (a >= 91 && a <= 213) return v < 85 ? 64 : 54;
        // 码头之间的天然沙湾逐级入海，岸线在双向载客水道之前降到航深
        double reach = Math.min(1., (a < 91 ? 91 - a : a - 213) / 16.);
        double width = 1 + 13 * reach;
        double edge = 85 + reach * (1.5 + 1.5*bend(c,x,z));
        double fraction = Math.clamp((v - edge) / width + .5,0.,1.);
        return 64 - (int)Math.round(10*fraction);
    }

    // 小建筑按实际占地选址，横跨城市引道、码头和倒树井口时整体让位
    static boolean overlaps(WorldGenLevel w, BlockPos center, int reach) {
        var c = CityGrid.lookup(w.getLevel().getChunkSource().randomState()).at(center.getX(),center.getZ());
        return c != null && surface(c,center.getX(),center.getZ()) <= reach + 2;
    }
}
