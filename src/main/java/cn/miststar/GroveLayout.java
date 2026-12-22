package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

final class GroveLayout {
    record Site(int x, int z) {}

    @FunctionalInterface
    interface Seabed { boolean accept(int x, int z); }

    static List<Site> plan(IntUnaryOperator random, Seabed seabed) {
        var sites = new ArrayList<Site>();
        int target = 5 + random.applyAsInt(4);
        for (int i = 0; i < 40 && sites.size() < target; i++) {
            int x = i == 0 ? 0 : random.applyAsInt(17)-8;
            int z = i == 0 ? 0 : random.applyAsInt(17)-8;
            if (x*x + z*z > 64) continue;
            boolean crowded = false;
            for (var site : sites) {
                int dx = x - site.x, dz = z - site.z;
                if (dx*dx + dz*dz < 16) {
                    crowded = true;
                    break;
                }
            }
            if (!crowded && seabed.accept(x,z)) sites.add(new Site(x,z));
        }
        return sites.size() >= 3 ? sites : List.of();
    }
}
