package cn.miststar;

/** Coordinates are already warped and folded into the 24576-block continent tile. */
final class SeaLandmarks {
    static final int SEA = 63;
    record Sample(double weight, double height, double continentalness, double temperature, double erosion) {}
    private static final Sample NONE = new Sample(0, SEA, -.19, 0, 0);

    private SeaLandmarks() {}

    static Sample at(double x, double z, double noise, double detail) {
        if (z < -7530 && z > -10140 && x > -4480 && x < -1290)
            return neck(x + 2400, z + 8600, noise, detail);
        if (x < 5000 || x > 12160) return NONE;
        if (z < -1400 && z > -5500) return wing(x - 9300, z + 3300, noise, detail);
        if (z >= -1400 && z < 1540 && x > 7840)
            return anchors(x - 9700, z, noise, detail);
        return NONE;
    }

    private static double ease(double t) {
        if (t <= 0) return 0;
        return t >= 1 ? 1 : t * t * (3 - 2 * t);
    }

    private static double ellipse(double x, double z, double rx, double rz) {
        double u = x / rx, v = z / rz;
        return Math.min(rx, rz) * (1 - Math.sqrt(u * u + v * v));
    }

    private static double margin(double x, double z, double west, double east, double north, double south) {
        return Math.min(Math.min(x - west, east - x), Math.min(z - north, south - z));
    }

    // 岸线统一落在海平面，深水与浅海的气候随海床平滑过渡
    private static Sample marine(double weight, double d, double n, double f, boolean reef) {
        double height;
        if (d < 0) height = SEA + (36 + 4 * n + 2 * f) * d / ((reef ? 85 : 134) - d);
        else height = SEA + (reef ? 15 + 3 * n + 2 * f : 36 + 11 * n + 5 * f) * d / ((reef ? 40 : 120) + d);
        double c = d < 0 ? -.174 + .61 * d / ((reef ? 130 : 194) - d)
                : -.174 + (reef ? .041 : .44) * d / (reef ? 38 + d : 285 + d);
        return new Sample(weight, height, c, (reef ? .54 : .09) + .10 * n + .035 * f, .13 + .19 * n + .06 * f);
    }

    // 第452章，西侧半岛和一列岛礁把内海分成两个水域，东侧单口通洋
    private static Sample wing(double x, double z, double n, double f) {
        double weight = ease(margin(x, z, -4300, 2860, -2200, 1900) / 290);
        if (weight <= 0) return NONE;
        double u = x + .15 * z + 76 * n + 23 * f + 103 * Math.sin(z / 384) + 30 * Math.sin(z / 108);
        double v = z + 96 * Math.sin(x / 520) + 49 * n - 18 * f + 52 * Math.sin(x / 261) - 23 * Math.sin((x - z) / 93);
        double basin = ellipse(u, v, 1740, 1200);
        double shell = 321 + 73 * Math.sin((x + z) / 371) + 54 * Math.sin((z - 2 * x) / 485) + 42 * n - 19 * f;
        double rim = Math.min(-basin, shell + basin);
        // 将西岸接回宏大陆东北，向海湾收窄
        double join = ellipse(x + 2740, z - 382 + .31 * (x + 2740) + 53 * n, 1570, 588);
        double land = Math.max(rim, Math.min(join, -basin));
        land = Math.max(land, Math.min(-basin, ellipse(u + 1070, v + 1280 - .24 * (u + 1070), 410, 349)));
        land = Math.max(land, Math.min(-basin, ellipse(u - 890, v + 1360 + .35 * (u - 890), 508, 294)));
        land = Math.max(land, Math.min(-basin, ellipse(u + 1045, v - 1167 + .25 * (u + 1045), 405, 258)));
        double axis = z + 130 * Math.sin((x + 470) / 520) - 31 * n + 9 * f;
        double spit = ellipse(x + 870, axis + 23 * Math.sin(x / 112), 1142, 99);
        spit = Math.max(spit, ellipse(x + 905, axis - 62, 421, 114));
        double bar = Math.max(ellipse(x - 647, axis + 42, 235, 94), ellipse(x - 1077, axis - 11, 103, 60));
        land = Math.max(land, Math.max(spit, bar));
        // 通道从内海东南侧接到外缘，中心线不跟随短波噪声漂移
        double channel = Math.max(1180 - x, Math.abs(z - 344 - 73 * Math.sin((x - 1450) / 320)) - 113 + 12 * n + 5 * f);
        return marine(weight, Math.min(land, channel), n, f, false);
    }

    // 第686章，长轴近南北向，赤道两侧另有散落的小型固定聚合岛
    private static Sample anchors(double x, double z, double n, double f) {
        double weight = ease(margin(x, z, -1860, 2460, -1400, 1540) / 242);
        if (weight <= 0) return NONE;
        double u = x + .053 * z + 16 * n + 9 * f + 13 * Math.sin(z / 97) - 6 * Math.sin(z / 29);
        double v = z - 13 * n + 6 * f + 12 * Math.sin(x / 52) + 4 * Math.sin((x + z) / 27);
        double d = ellipse(u + 37, v + 1010, 67, 102);
        d = Math.max(d, ellipse(u - 66, v + 764, 108, 89));
        d = Math.max(d, ellipse(u - 23, v + 545, 48, 63));
        d = Math.max(d, ellipse(u + 65, v + 302 + .35 * (u + 65), 78, 116));
        d = Math.max(d, ellipse(u + 114, v + 389, 58, 56));
        d = Math.max(d, ellipse(u, v, 140, 114));
        d = Math.max(d, ellipse(u + 108, v + 34, 68, 68));
        d = Math.max(d, ellipse(u - 31, v - 395, 88, 128));
        d = Math.max(d, ellipse(u - 94, v - 422 + .35 * (u - 94), 65, 46));
        d = Math.max(d, ellipse(u - 103, v - 674, 76, 85));
        d = Math.max(d, ellipse(u + 9, v - 915, 53, 71));
        if (u < 0) {
            d = Math.max(d, ellipse(u + 655, v + 389 + .24 * (u + 655), 169, 82));
            d = Math.max(d, ellipse(u + 914, v + 273, 38, 57));
            d = Math.max(d, ellipse(u + 1190, v - 431, 99, 114));
            d = Math.max(d, ellipse(u + 1324, v - 560, 51, 64));
            d = Math.max(d, ellipse(u + 1023, v - 699, 61, 46));
        } else {
            d = Math.max(d, ellipse(u - 624, v - 492 + .39 * (u - 624), 79, 112));
            d = Math.max(d, ellipse(u - 825, v - 375, 44, 31));
            d = Math.max(d, ellipse(u - 1223, v + 241, 79, 109));
            d = Math.max(d, ellipse(u - 1454, v + 340, 48, 86));
            d = Math.max(d, ellipse(u - 1457, v + 532, 109, 55));
        }
        // 第689章岛间通海，保留东西向船路与东侧支路
        d = Math.min(d, Math.abs(z - 192) - 58);
        d = Math.min(d, Math.abs(x - 315) - 54);
        return marine(weight, d, n, f, true);
    }

    // 第646、651章，南来海水绕过西翼，窄颈保留一条东西向的极地干路
    private static Sample neck(double x, double z, double n, double f) {
        double weight = ease(margin(x, z, -2080, 1110, -1540, 1070) / 290);
        if (weight <= 0) return NONE;
        double u = x + 782 + 50 * n + 14 * f;
        double v = z + 95 - .19 * (x + 782) + 42 * Math.sin(x / 173) + 12 * f;
        double west = ellipse(u + 57 * Math.sin(v / 126), v, 621, 524);
        west = Math.max(west, ellipse(u + 174, v + 393 + .44 * (u + 174), 398, 259));
        west = Math.max(west, ellipse(u - 74, v - 341 + .29 * u, 316, 233));
        double shore = x - 293 - 98 * Math.sin(z / 202) + 38 * Math.cos(z / 79) + 42 * n + 15 * f;
        double east = Math.min(shore, 258 - z + .17 * (x - 258) + 61 * n + 64 * Math.sin(x / 117));
        double axis = z - 20 * Math.sin(x / 156) + 5 * n + 2 * f;
        double bridge = Math.min(578 - Math.abs(x), 39 + 176 * ease((Math.abs(x) - 28) / 462) - Math.abs(axis));
        double d = Math.max(Math.max(west, east), bridge);
        double c = -.11 + (d < 0 ? .62 : .51) * d / (147 + Math.abs(d));
        double h = SEA + (d < 0 ? 37 + 6 * n + 2 * f : 26 + 6 * n + 2 * f) * d / (107 + Math.abs(d));
        return new Sample(weight, h, c, -.78 + .054 * n + .025 * f, -.034 + .14 * n);
    }
}
