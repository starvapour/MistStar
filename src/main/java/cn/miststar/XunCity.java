package cn.miststar;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import static net.minecraft.core.Direction.*;
import static net.minecraft.world.level.block.Blocks.*;
import static cn.miststar.NpcRole.*;

final class XunCity {
    private final CityPlan p;
    private final Timber wood = Timber.STRIPE, sea = Timber.SEA;
    private final Block log = wood.log.get(), board = wood.planks.get(), deck = sea.planks.get();
    private final Block pile = sea.block("stripped_log"), post = wood.block("stripped_log");
    private final Block deckSlab = Miststar.SLAB.get();
    private final Block lamp = Miststar.STRIPE_LAMP.get(), portLight = Miststar.SEA_LAMP.get();
    private final BlockState railX = fence(true), railZ = fence(false);
    private final int tide;
    private final Block accent;

    private XunCity(CityPlan plan) {
        p = plan;
        tide = p.random.nextInt(7) - 3;
        accent = p.random.nextBoolean() ? CYAN_TERRACOTTA : BLUE_TERRACOTTA;
    }

    static void build(CityPlan p) {
        XunCity c = new XunCity(p);
        c.streets();
        c.river();
        c.academy();
        c.observatory();
        c.residences();
        c.market();
        c.farms();
        c.port();
    }

    private BlockState fence(boolean x) {
        return wood.block("fence").defaultBlockState().setValue(BlockStateProperties.EAST, x)
                .setValue(BlockStateProperties.WEST, x).setValue(BlockStateProperties.NORTH, !x)
                .setValue(BlockStateProperties.SOUTH, !x);
    }

    private static BlockState axis(Block b, Direction.Axis a) { return b.defaultBlockState().setValue(RotatedPillarBlock.AXIS, a); }
    private static BlockState stair(Block b, Direction d) { return b.defaultBlockState().setValue(StairBlock.FACING, d); }
    private BlockState step(Direction d) { return stair(wood.block("stairs"), d); }
    private BlockState hatch(Direction d) {
        return wood.block("trapdoor").defaultBlockState().setValue(TrapDoorBlock.FACING, d).setValue(TrapDoorBlock.OPEN, true);
    }

    private void door(int x, int y, int z, Direction d) {
        var state = wood.block("door").defaultBlockState().setValue(DoorBlock.FACING, d);
        p.put(x, y, z, state);
        p.put(x, y + 1, z, state.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
    }

    private void streetlight(int x, int z, int side) {
        p.put(x, 1, z, STONE_BRICKS);
        p.fill(x, 2, z, x, 4, z, wood.block("fence"));
        p.fill(Math.min(x, x + side), 5, z, Math.max(x, x + side), 5, z, axis(log, Direction.Axis.X));
        p.put(x, 6, z, deckSlab);
        p.put(x + side, 4, z, portLight);
    }

    private void avenue(int x, int from, int to, int half) {
        p.fill(x - half, 0, from, x + half, 0, to, STONE_BRICKS);
        p.fill(x - half + 1, 0, from, x + half - 1, 0, to, ANDESITE);
        for (int side : new int[]{-1, 1}) p.fill(x + side * (half - 1), 0, from, x + side * (half - 1), 0, to, POLISHED_ANDESITE);
        for (int z = from + 5; z <= to; z += 9) p.put(x, 0, z, SMOOTH_STONE);
    }

    private void crossroad(int z, int from, int to, int half) {
        p.fill(from, 0, z - half, to, 0, z + half, STONE_BRICKS);
        p.fill(from, 0, z - half + 1, to, 0, z + half - 1, POLISHED_ANDESITE);
        for (int x = from + 6; x <= to; x += 12) p.fill(x, 0, z - half + 1, x, 0, z + half - 1, ANDESITE);
    }

    private void streets() {
        for (int x : new int[]{-202, -131, -34, 58, 126, 202}) avenue(x, -148, 80, x == 58 || x == 126 ? 4 : 2);
        avenue(0, -191, 82, 5);
        avenue(-59, -77, 78, 2);
        for (int z : new int[]{-146,-78,-12,54,76}) crossroad(z, -205, 205, z == -12 || z == 54 ? 4 : 2);
        for (int x : new int[]{-166, 92, 165}) avenue(x, -143, 76, 2);
        for (int z : new int[]{-111,-44,21}) {
            crossroad(z, -202, -132, 2);
            crossroad(z, 6, 202, 2);
        }
        crossroad(-44, -58, 0, 2);
        crossroad(-178, -175, 178, 2);
        for (int x : new int[]{-166, -131, -34, 58, 126, 165}) avenue(x, -178, -146, 2);
        for (int z : new int[]{-158,-127,-90,-59,-32,7,36,66}) {
            for (int x : new int[]{-131, 0, 58, 126}) {
                int r = x == 0 ? 6 : x == -131 ? 3 : 5;
                streetlight(x - r, z, 1);
                streetlight(x + r, z, -1);
            }
        }
        // 在十字路口铺出八方海图，保留贯通广场的平路
        for (int k = -17; k <= 17; k++) {
            int w = Math.min(17, 26 - Math.abs(k));
            p.fill(-w, 0, -12 + k, w, 0, -12 + k, STONE_BRICKS);
            p.fill(1 - w, 0, -12 + k, w - 1, 0, -12 + k, SMOOTH_STONE);
        }
        for (int k = -17; k <= 17; k++) {
            int tip = (17 - Math.abs(k)) / 4;
            p.fill(-tip, 0, -12 + k, tip, 0, -12 + k, accent);
            p.fill(k, 0, -12 - tip, k, 0, -12 + tip, accent);
        }
        for (int k = -10; k <= 10; k++) {
            p.put(k, 0, -12 + k, deck);
            p.put(k, 0, -12 - k, deck);
        }
        p.fill(-1, 0, -13, 1, 0, -11, CALCITE);
        p.put(0, 0, -12, portLight);
        // 两盏路口灯用整木承托路牌，十字广场保持开阔
        p.fill(6, 2, -32, 6, 4, -32, post);
        p.fill(-6, 2, 7, -6, 4, 7, post);
        p.sign(6, 2, -31, SOUTH, "浔城 · 学院街", "Academy Road");
        p.sign(-6, 2, 6, NORTH, "浔城 · 折海港", "Xun Harbour");
    }

    // 连续河槽按行铺设，桥和水轮段固定河心，城郊按种子改变弯道
    private void river() {
        for (int z = -199; z <= 84; z++) {
            int dx = z < -136 ? (int)Math.round((6 + tide) * Math.sin((-136 - z) * .08))
                    : z >= -18 ? (int)Math.round((4 + tide) * Math.sin((z + 18) * .065)) : 0;
            int reach = Math.min(10, (z + 200) * 2);
            int x = -101 + dx;
            p.fill(x - reach - 1, -6, z, x + reach + 1, 0, z, STONE_BRICKS);
            p.fill(x - reach, -5, z, x + reach, -2, z, WATER);
            p.air(x - reach, -1, z, x + reach, 0, z);
            if (z % 11 == 0) p.put(x - reach - 1, 0, z, lamp);
        }
        for (int z : new int[]{-178,-146,-78,-12,54,76}) {
            int w = z == 54 || z == -12 ? 4 : 2;
            p.fill(-121, 0, z - w, -81, 0, z + w, deck);
            for (int s : new int[]{-1,1}) {
                int edge = z + s * w;
                p.fill(-121, 1, edge, -81, 1, edge, railX);
                p.fill(-121, -1, edge, -81, -1, edge, axis(pile, Direction.Axis.X));
                for (int x : new int[]{-121, -108, -94, -81}) {
                    p.fill(x, -5, edge, x, 1, edge, pile);
                    p.put(x, 2, edge, portLight);
                    p.put(x, 3, edge, deckSlab);
                }
            }
        }
    }

    private void stairway(int x, int y, int z, int high, int width, int face) {
        for (int i = 1; i <= high; i++) {
            int row = z + face * (high - i);
            p.fill(x - width, y + i, row, x + width, y + i, row, step(face > 0 ? NORTH : SOUTH));
            if (i > 1) p.fill(x - width, y + i - 1, row, x + width, y + i - 1, row, board);
        }
    }

    // 四角与梁下的支撑给潮湿地面留出一整层可通行空间
    private void stilts(int x, int z, int w, int d, int h) {
        for (int dx : new int[]{-w, 0, w}) for (int dz : new int[]{-d, 0, d}) {
            if (dx == 0 && dz == 0) continue;
            p.put(x + dx, 1, z + dz, STONE_BRICKS);
            p.fill(x + dx, 2, z + dz, x + dx, h - 1, z + dz, log);
        }
        p.fill(x - w - 1, h, z - d - 1, x + w + 1, h, z + d + 1, board);
        for (int sign : new int[]{-1,1}) {
            int edge = z + sign * d;
            p.fill(x - w - 1, h, edge, x + w + 1, h, edge, axis(log, Direction.Axis.X));
            p.fill(x + sign * w, h, z - d, x + sign * w, h, z + d, axis(log, Direction.Axis.Z));
        }
    }

    private void wall(int x, int y, int z, int w, int d, Block plaster, int face) {
        for (int side : new int[]{-1,1}) {
            int row = z + side * d, col = x + side * w;
            p.fill(x - w, y + 1, row, x + w, y + 4, row, plaster);
            p.fill(col, y + 1, z - d, col, y + 4, z + d, plaster);
            for (int a : new int[]{-1,1}) {
                int mid = x + a * (w - 2);
                p.fill(mid - 1, y + 2, row, mid + 1, y + 3, row, LIGHT_BLUE_STAINED_GLASS);
                p.put(mid, y + 2, row, hatch(side > 0 ? NORTH : SOUTH));
                int window = z + a * (d - 2);
                p.fill(col, y + 2, window - 1, col, y + 3, window + 1, GLASS);
                p.fill(col, y + 1, z + a * d, col, y + 4, z + a * d, log);
            }
            p.fill(x - w - 1, y + 4, row, x + w + 1, y + 4, row, axis(post, Direction.Axis.X));
            p.fill(col, y + 1, z, col, y + 4, z, post);
            p.fill(col, y + 4, z - d - 1, col, y + 4, z + d + 1, axis(post, Direction.Axis.Z));
        }
        int front = z + face * d;
        p.air(x - 1, y + 1, front, x + 1, y + 3, front);
        p.put(x, y + 4, front, lamp);
        for (int sign : new int[]{-1,1}) p.fill(x + sign * 2, y + 1, front, x + sign * 2, y + 3, front, post);
    }

    private void roof(int x, int y, int z, int w, int d, int style) {
        if (style == 1) {
            // 货仓和部分老宅用纵脊双坡顶，山墙开缝排潮
            for (int k = 0; k <= w / 2; k++) {
                int dx = w - k * 2;
                p.fill(x - dx, y + k, z - d, x + dx, y + k, z + d, DEEPSLATE_TILES);
                if (dx == 0) break;
                p.fill(x - dx, y + k, z - d, x - dx, y + k, z + d, DEEPSLATE_TILE_SLAB);
                p.fill(x + dx, y + k, z - d, x + dx, y + k, z + d, DEEPSLATE_TILE_SLAB);
                if (k == 0) continue;
                p.air(x - dx + 1, y + k - 1, z - d + 2, x + dx - 1, y + k - 1, z + d - 2);
                for (int face : new int[]{-1,1}) {
                    int end = z + face * (d - 1);
                    p.fill(x - dx + 1, y + k - 1, end, x + dx - 1, y + k - 1, end, board);
                    p.put(x, y + k - 1, end, hatch(face > 0 ? NORTH : SOUTH));
                }
            }
            p.fill(x, y + w / 2 + 1, z - d, x, y + w / 2 + 1, z + d, axis(log,Direction.Axis.Z));
            return;
        }
        Block tile = style == 0 ? deck : DEEPSLATE_TILES;
        Block edge = style == 0 ? deckSlab : DEEPSLATE_TILE_SLAB;
        int n = Math.min(Math.min(w,d), style == 2 ? 2 : 4);
        for (int k = 0; k < n; k++) {
            int dx = w - k * 2, dz = d - k;
            p.fill(x - dx, y + k, z - dz, x + dx, y + k, z + dz, tile);
            for (int side : new int[]{-1,1}) {
                p.fill(x + dx * side, y + k, z - dz, x + dx * side, y + k, z + dz, edge);
                p.fill(x - dx, y + k, z + dz * side, x + dx, y + k, z + dz * side, edge);
            }
            // 四边铺完再垫实翘角，避免后铺的半砖覆盖角下的整瓦。
            for (int side : new int[]{-1,1}) {
                for (int other : new int[]{-1,1}) {
                    p.put(x + side * dx, y + k, z + other * dz, tile);
                    p.put(x + side * dx, y + k + 1, z + other * dz, edge);
                }
            }
        }
        int top = y + n;
        if (style == 2) {
            p.fill(x - 2, top, z - 2, x + 2, top + 1, z + 2, LIGHT_BLUE_STAINED_GLASS);
            p.fill(x - 3, top + 2, z - 3, x + 3, top + 2, z + 3, deck);
            p.fill(x - 1, top + 3, z - 1, x + 1, top + 3, z + 1, deckSlab);
        } else p.fill(x, top, z - d + n - 2, x, top, z + d - n + 2, axis(log, Direction.Axis.Z));
    }

    private enum Home { SAIL, CHART, FISH, HULL, GROWER, HUNTER, FAMILY }

    private void bed(int x, int y, int z, int face, Block color) {
        var state = color.defaultBlockState().setValue(BedBlock.FACING, face > 0 ? NORTH : SOUTH);
        p.put(x, y, z, state.setValue(BedBlock.PART, BedPart.HEAD));
        p.put(x, y, z + face, state.setValue(BedBlock.PART, BedPart.FOOT));
    }

    // 以主层地板为原点，正向朝门外，两侧街坊共用同一套进深和楼梯尺寸
    private final class House {
        final int x, z, w, d, face, h, style;
        final Home home;
        final Direction in, out;
        final BlockState table = wood.block("slab").defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);

        House(int x, int z, int w, int d, int face, Home home) {
            this.x = x;
            this.z = z;
            this.w = w;
            this.d = d;
            this.face = face;
            this.home = home;
            h = 3 + p.random.nextInt(2);
            style = p.random.nextInt(3);
            in = face > 0 ? NORTH : SOUTH;
            out = in.getOpposite();
        }

        int row(int v) { return z + face * v; }
        void put(int u, int y, int v, Block b) { p.put(x + u,h + y,row(v),b); }
        void put(int u, int y, int v, BlockState s) { p.put(x + u,h + y,row(v),s); }
        void box(int u, int y, int v, int a, int b, int c, Block block) {
            p.fill(x + u,h + y,row(v),x + a,h + b,row(c),block);
        }
        void box(int u, int y, int v, int a, int b, int c, BlockState s) {
            p.fill(x + u,h + y,row(v),x + a,h + b,row(c),s);
        }

        void build() {
            stilts(x,z,w,d,h);
            wall(x,h,z,w,d,style == 2 ? WHITE_TERRACOTTA : style == 1 ? board : CALCITE,face);
            box(-1,1,d,1,3,d,board);
            door(x,h + 1,row(d),in);
            stairway(x,0,row(d + 2),h,1,face);
            for (int s : new int[]{-1,1}) {
                int a = s * (w - 1);
                box(2 * s,1,d + 1,a,1,d + 1,railX);
                put(a,2,d + 1,lamp);
                put(s,3,d,style == 0 ? CYAN_STAINED_GLASS : YELLOW_STAINED_GLASS);
            }
            if (home == Home.FAMILY) upstairs();
            else {
                sleepingBay();
                workshop();
            }
            if (p.random.nextInt(4) == 0) p.chest(x - w + 1,h + 1,row(d - 1),1,true);
            // 底层横向可穿行，后梁下晾网，沿侧柱留一处避雨的坐凳
            if (p.random.nextBoolean()) {
                p.fill(x + 1,2,row(-d),x + w - 1,2,row(-d),railX);
                for (int i = 2; i < w; i += 2) p.put(x + i,1,row(-d),hatch(out));
            } else p.fill(x - w + 1,1,z,x - w + 2,1,z,wood.block("slab"));
        }

        private void sleepingBay() {
            int right = w - 1;
            // 卧铺由透光隔扇挡住视线，临街一侧放餐桌，西侧留给各户的手艺
            box(right - 2,1,1 - d,right - 2,3,-2,deck);
            box(right - 2,2,2 - d,right - 2,3,-2,LIGHT_BLUE_STAINED_GLASS);
            put(right - 2,3,-1,lamp);
            bed(x + right,h + 1,row(1 - d),face,style == 1 ? ORANGE_BED : CYAN_BED);
            put(right,1,0,table);
            put(right - 1,1,-1,style == 1 ? ORANGE_CARPET : CYAN_CARPET);
            put(1,1,1 - d,CRAFTING_TABLE);
            box(right - 1,1,d - 2,right,1,d - 2,table);
            put(right - 1,1,d - 3,step(in));
            put(right,1,d - 1,step(out));
            put(right,4,d - 2,lamp);
        }

        private void workshop() {
            int back = 1 - d;
            put(-3,4,0,portLight);
            switch (home) {
                case SAIL -> {
                    roof(x,h + 5,z,w + 2,d + 2,1);
                    // 纵脊下的三角帆片从桁杆垂到挑檐，窗口能看到绷架和织机
                    for (int u : new int[]{-3,3}) box(u,4,d,u,4,d + 2,axis(post,Direction.Axis.Z));
                    box(-4,4,d + 3,4,4,d + 3,axis(post,Direction.Axis.X));
                    box(-3,5,d + 3,-3,8,d + 3,post);
                    for (int i = 0; i < 3; i++) box(-2,5 + i,d + 3,2 - 2 * i,5 + i,d + 3,i == 1 ? CYAN_WOOL : WHITE_WOOL);
                    box(-w + 1,1,back,-2,1,back,deck);
                    box(-w + 1,2,back,-w + 1,3,back,post);
                    box(-2,2,back,-2,3,back,post);
                    box(-w + 1,4,back,-2,4,back,axis(log,Direction.Axis.X));
                    box(-w + 2,2,back,-3,3,back,WHITE_WOOL);
                    put(-3,2,back,style == 1 ? ORANGE_WOOL : CYAN_WOOL);
                    put(-3,1,0,LOOM.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,EAST));
                    box(-3,1,1,-3,1,d - 2,table);
                    put(-3,2,2,WHITE_CARPET);
                    put(-3,2,3,CYAN_CARPET);
                }
                case CHART -> {
                    skylight(false);
                    box(1 - w,1,back,-2,3,back,BOOKSHELF);
                    box(-w,1,back + 1,-w,3,-1,board);
                    box(1 - w,1,back + 1,1 - w,2,-1,BOOKSHELF);
                    put(-3,1,0,CARTOGRAPHY_TABLE);
                    put(-3,1,1,table);
                    put(-3,1,2,step(out));
                    put(-1,1,back,LECTERN.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,out));
                    // 朝街的挑窗带有立柱、底板和外挑的短檐
                    box(-w + 1,1,d + 1,-2,1,d + 1,deck);
                    box(-w + 1,2,d,-3,3,d,AIR);
                    box(-w + 1,2,d + 1,-2,3,d + 1,LIGHT_BLUE_STAINED_GLASS);
                    box(-w + 1,4,d + 1,-2,4,d + 1,step(in));
                    for (int u : new int[]{-w + 1,-2}) box(u,2,d + 1,u,3,d + 1,post);
                }
                case FISH -> {
                    roof(x,h + 5,z,w + 2,d + 2,0);
                    box(1 - w,1,back,-2,1,back,POLISHED_ANDESITE);
                    put(-2,1,back,CAULDRON);
                    put(1 - w,2,back,hatch(out));
                    put(-3,1,0,SMOKER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,EAST));
                    box(-3,2,0,-3,9,0,STONE_BRICKS);
                    put(-3,10,0,POLISHED_DEEPSLATE_WALL);
                    put(-3,11,0,DEEPSLATE_TILE_SLAB);
                    for (int v : new int[]{-1,1}) {
                        put(-3,1,v,SMOOTH_STONE);
                        put(-3,2,v,stair(STONE_BRICK_STAIRS,v > 0 ? in : out));
                    }
                    box(-w + 1,3,d + 1,-2,3,d + 1,axis(post,Direction.Axis.X));
                    for (int u = -w + 2; u <= -2; u += 2) put(u,2,d + 1,hatch(out));
                }
                case HULL -> {
                    roof(x,h + 5,z,w + 2,d + 2,1);
                    // 半成品龙骨沿长墙搁置，门廊一侧的吊链垂到装料台
                    box(1 - w,1,back,1 - w,1,d - 2,axis(pile,Direction.Axis.Z));
                    for (int v = back; v <= d - 2; v += 2) {
                        put(1 - w,2,v,step(WEST));
                        if (w > 5 || v < 0) put(2 - w,2,v,step(EAST));
                    }
                    put(-3,1,0,SMITHING_TABLE);
                    put(-3,1,2,GRINDSTONE);
                    box(-3,4,d - 1,-3,4,d + 3,axis(pile,Direction.Axis.Z));
                    box(-3,1,d + 3,-3,3,d + 3,CHAIN);
                    box(-4,0,d + 1,-2,0,d + 3,deck);
                    box(-4,1,d + 1,-2,1,d + 1,post);
                    p.fill(x - 4,1,row(d + 3),x - 4,h,row(d + 3),pile);
                }
                case GROWER -> {
                    skylight(true);
                    box(1 - w,1,back,-1,1,back,deck);
                    box(1 - w,1,back + 1,1 - w,1,d - 2,board);
                    var basin = Shore.block(DishBasin.ID).defaultBlockState().setValue(DishBasin.CONTENTS,3);
                    put(-2,2,back,basin);
                    put(1 - w,2,2,basin);
                    put(-3,1,0,CAULDRON);
                    box(-w + 1,3,d + 1,-2,3,d + 2,GREEN_WOOL);
                    for (int u = 1 - w; u <= -2; u += 2) box(u,3,d + 1,u,3,d + 2,WHITE_WOOL);
                }
                case HUNTER -> {
                    roof(x,h + 5,z,w + 2,d + 2,1);
                    box(1 - w,1,back,-2,1,back,axis(log,Direction.Axis.X));
                    put(-2,1,back,CAULDRON);
                    put(-4,2,back,GRINDSTONE);
                    box(1 - w,1,-2,1 - w,3,2,board);
                    box(2 - w,3,-2,2 - w,3,2,axis(post,Direction.Axis.Z));
                    for (int v : new int[]{-2,0,2}) box(2 - w,1,v,2 - w,2,v,railZ);
                    put(-3,1,0,FLETCHING_TABLE);
                    box(-3,1,1,-3,1,3,table);
                    for (int s : new int[]{-1,1}) {
                        box(s * 3,1,d + 1,s * 3,4,d + 1,log);
                        box(s * 4,3,d + 1,s * 6,3,d + 2,BROWN_WOOL);
                        put(s * 5,2,d + 2,WHITE_WOOL);
                    }
                }
            }
        }

        // 两翼逐阶起坡，绘图户用高侧窗，栽培户让玻璃直接覆盖花架上方
        private void skylight(boolean garden) {
            for (int s : new int[]{-1,1}) {
                for (int i = 0; i < 2; i++) {
                    int a = w + 2 - 2 * i;
                    box(s * a,5 + i,-d - 2,s * 3,5 + i,d + 2,deck);
                    box(s * a,5 + i,-d - 2,s * a,5 + i,d + 2,deckSlab);
                    if (garden && s < 0) box(-a + 1,5 + i,1 - d,-3,5 + i,d - 1,GLASS);
                }
                box(s * 3,6,-d - 1,s * 3,7,d + 1,axis(post,Direction.Axis.Z));
                box(s * 2,7,-d,s * 2,8,d,garden ? GLASS : LIGHT_BLUE_STAINED_GLASS);
                box(-2,5,s * d,2,6,s * d,board);
                box(-1,7,s * d,1,8,s * d,GLASS);
                for (int end : new int[]{-d,d}) box(s * 2,5,end,s * 2,8,end,log);
            }
            box(-3,9,-d - 1,3,9,d + 1,deckSlab);
            box(-1,9,-d - 1,1,9,d + 1,garden ? GLASS : deck);
            box(0,10,-d - 1,0,10,d + 1,axis(pile,Direction.Axis.Z));
            for (int v : new int[]{-d,0,d}) box(-w,5,v,w,5,v,axis(log,Direction.Axis.X));
        }

        private void upstairs() {
            // 次层向后收两格，临街留下带栏杆的晒台，楼梯上口从卧室背面绕出
            box(-w,5,-d,w,5,d + 1,deck);
            wall(x,h + 5,row(-1),w,d - 1,CALCITE,face);
            box(-1,6,d - 2,1,8,d - 2,board);
            door(x,h + 6,row(d - 2),in);
            box(-w,6,d + 1,w,6,d + 1,railX);
            for (int s : new int[]{-1,1}) {
                box(w * s,6,d - 1,w * s,6,d,railZ);
                box(w * s,1,d + 1,w * s,6,d + 1,post);
                put(w * s,7,d + 1,portLight);
                put((w - 2) * s,6,d,step(out));
            }
            roof(x,h + 10,row(-1),w + 2,d + 1,style == 0 ? 0 : 1);
            box(w - 2,5,-2,w - 1,5,2,AIR);
            for (int u = w - 2; u < w; u++) stairway(x + u,h,row(-2),5,0,face);
            box(w - 3,6,-2,w - 3,6,2,railZ);
            if (d > 5) box(w - 2,6,3,w - 1,6,3,railX);
            bed(x + 1 - w,h + 6,row(1 - d),face,CYAN_BED);
            bed(x + 3 - w,h + 6,row(1 - d),face,style == 0 ? LIGHT_BLUE_BED : ORANGE_BED);
            put(2 - w,6,1 - d,table);
            put(2 - w,7,1 - d,lamp);
            box(1 - w,6,-1,2 - w,8,-1,board);
            box(1 - w,7,-1,2 - w,7,-1,LIGHT_BLUE_STAINED_GLASS);
            box(-1,6,1 - d,1,7,1 - d,BOOKSHELF);
            put(1,9,-1,lamp);
            // 双层住宅将家用储物放在二楼隔板旁，避免占用沿街工坊和楼梯口。
            if (style!=0) p.chest(x + 1 - w,h + 6,row(0),1,true);
            box(1 - w,1,1 - d,1,1,1 - d,deck);
            put(1 - w,1,1 - d,FURNACE.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,out));
            put(-1,1,1 - d,CAULDRON);
            put(-3,1,0,CRAFTING_TABLE);
            box(-3,1,1,-3,1,3,table);
            box(-4,1,1,-4,1,3,step(WEST));
            put(-2,1,2,step(EAST));
            put(-3,4,2,lamp);
            put(0,4,-2,lamp);
        }
    }

    private void shop(int x, int z, int w, int d, int face, Home home, String job) {
        var house = new House(x,z,w,d,face,home);
        house.build();
        p.job(job,x - 2,house.h + 1,z);
    }

    private Home household(int x, int z) {
        // 近田有育苗户，船具沿海，学院北侧与旧街穿插书斋和双层住家
        int choice = Math.floorMod(Math.floorDiv(x,18) + z + tide,4);
        if (choice == 0) return Home.FAMILY;
        if (x > 90 && z < 0) return choice == 2 ? Home.SAIL : Home.GROWER;
        if (z > 0) return choice == 1 ? Home.FISH : choice == 2 ? Home.SAIL : Home.HULL;
        if (x < -120) return choice == 2 ? Home.HUNTER : Home.FISH;
        return choice == 1 ? Home.SAIL : choice == 2 ? Home.CHART : Home.FAMILY;
    }

    private void tree(int x, int z) {
        int height = 4 + p.random.nextInt(3);
        var leaf = Miststar.STRIPE_LEAVES.get().defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        for (int dx = -2; dx <= 2; dx++) {
            int reach = 3 - Math.abs(dx);
            int lower = Math.min(2, reach);
            p.fill(x + dx, height - 1, z - lower, x + dx, height - 1, z + lower, leaf);
            p.fill(x + dx, height, z - reach, x + dx, height, z + reach, leaf);
        }
        p.fill(x - 1, height + 1, z, x + 1, height + 1, z, leaf);
        p.put(x, height + 1, z - 1, leaf);
        p.put(x, height + 1, z + 1, leaf);
        p.fill(x, 1, z, x, height, z, log);
        p.put(x - 1, height - 1, z, axis(log, Direction.Axis.X));
        p.put(x + 1, height - 1, z, axis(log, Direction.Axis.X));
    }

    private void court(int x, int z) {
        p.fill(x - 3, 0, z - 3, x + 3, 0, z + 3, SMOOTH_STONE);
        p.fill(x - 2, 0, z - 2, x + 2, 0, z + 2, WATER);
        p.put(x, 0, z, STONE_BRICKS);
        p.put(x, 1, z, lamp);
        p.put(x, 2, z, deckSlab);
        p.fill(x - 2, 1, z - 5, x + 2, 1, z - 5, step(NORTH));
        tree(x - 6, z);
        tree(x + 6, z);
        p.fill(x - 10, 0, z + 6, x + 10, 0, z + 7, POLISHED_ANDESITE);
    }

    private void suburb(int x, int z, int face) {
        if (p.random.nextInt(7) == 0) {
            court(x,z);
            return;
        }
        int w = 5 + p.random.nextInt(4), d = 5 + p.random.nextInt(2);
        int offset = p.random.nextInt(5) - 2;
        new House(x + offset,z - face * 2,w,d,face,household(x,z)).build();
        int side = offset > 0 ? -1 : 1;
        tree(x + 11 * side, z + 5 * face);
        // 巷口接到正面最近的横街，留出街道本身的石砖边线
        int edge = switch (z) {
            case -127 -> face > 0 ? -114 : -143;
            case -94 -> face > 0 ? -81 : -108;
            case -61 -> face > 0 ? -47 : -75;
            case -28 -> face > 0 ? -17 : x == -72 ? -47 : -41;
            case 4 -> face > 0 ? 18 : -7;
            case 37 -> face > 0 ? 49 : 24;
            default -> -149;
        };
        p.fill(x + offset - 1,0,z - face * 13,x + offset + 1,0,edge,ANDESITE);
    }

    private void residences() {
        // 每个街坊可独立替换成小庭院，窄巷沿主街错开
        for (int x : new int[]{-184,-149,18,42,76,109,146,184}) {
            boolean west = x < 0;
            for (int z : new int[]{-127,-94,-61,-28,4,37}) {
                if (west && (z == -127 || z == -94 || z > 0)) continue;
                if (x > 130 && z < -15 || x > 0 && x < 50 && z >= -28) continue;
                suburb(x, z, p.random.nextBoolean() ? 1 : -1);
            }
        }
        for (int x : new int[]{-72,-46,-18}) {
            for (int z : new int[]{-61,-28}) {
                if (x == -72 && z == -61) continue;
                if (x == -18 && z == -28) continue;
                suburb(x,z,z == -61 ? 1 : -1);
            }
        }
        // 运河东岸留曲折的亲水巷，中间一段开成沿岸的盥洗院
        int pool = p.random.nextInt(3);
        for (int n = 0; n < 3; n++) {
            int z = 22 * n;
            if (n == pool) {
                court(-72,z);
                p.fill(-84,0,z - 2,-76,0,z + 2,deck);
                p.fill(-84,1,z - 3,-77,1,z - 3,railX);
            } else if (n == (pool == 0 ? 1 : 0)) shop(-72,z,6,5,n == 0 ? 1 : -1,Home.FISH,"fisher");
            else shop(-72,z,6,5,-1,Home.HULL,"shipwright");
        }
        p.fill(-73,0,10,-62,0,12,ANDESITE);
        if (pool != 2) p.fill(-73,0,32,-62,0,34,ANDESITE);
        // 裁帆户朝向河边的架空街巷，廊外留给原住户和孩子
        shop(-73,-61,7,6,1,Home.SAIL,"tailor");
        p.fill(-88, 0, -53, -62, 0, -48, ANDESITE);
        p.fill(-90, 0, -52, -86, 0, -49, deck);
        p.fill(-89, 1, -52, -89, 1, -49, railZ);
        tree(-84,-49);
        p.sign(-66,2,-54,SOUTH,"架空街巷","Stilt Quarter");
        p.site("xun_lanes",-73,1,-49,16);
        p.npc(XINYU_RESIDENT,-77,1,-50);
        p.npc(XINYU_CHILD,-75,1,-50);
        shop(-19,-126,7,6,1,Home.CHART,"researcher");
        new House(-19,-98,7,6,1,Home.FAMILY).build();
        for (int z : new int[]{-126,-98}) {
            p.fill(-20,0,z + 8,-18,0,z + 11,ANDESITE);
            p.fill(-31,0,z + 12,-6,0,z + 14,POLISHED_ANDESITE);
        }
        for (int x : new int[]{-150,-75,-47,27,82,120,181}) suburb(x,-162,1);
    }

    private void booth(int x, int z, Block cloth, boolean east) {
        p.fill(x - 3, 0, z - 4, x + 3, 0, z + 4, ANDESITE);
        for (int dx : new int[]{-2,2}) for (int dz : new int[]{-3,3})
            p.fill(x + dx, 1, z + dz, x + dx, 3, z + dz, wood.block("fence"));
        for (int offset = -4; offset <= 4; offset++) {
            Block fabric = offset % 2 == 0 ? WHITE_WOOL : cloth;
            p.fill(x - 3, 4, z + offset, x + 3, 4, z + offset, fabric);
            if (offset % 2 != 0) p.put(x + (east ? 3 : -3), 3, z + offset, fabric);
        }
        p.fill(x - 1, 5, z - 4, x + 1, 5, z + 4, wood.block("slab"));
        int front = x + (east ? 2 : -2), back = x + (east ? -2 : 2);
        p.fill(front, 1, z - 2, front, 1, z + 2,
                wood.block("slab").defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        p.put(x, 3, z - 2, lamp);
        if (cloth == CYAN_WOOL || cloth == BLUE_WOOL) {
            p.put(back,1,z + 2,CAULDRON);
            p.fill(back,3,z - 2,back,3,z + 2,axis(post,Direction.Axis.Z));
            for (int dz : new int[]{-2,0,2}) p.put(back,2,z + dz,hatch(east ? EAST : WEST));
        } else if (cloth == ORANGE_WOOL) {
            p.put(back,1,z + 2,SMOKER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,east ? EAST : WEST));
            p.fill(back,1,z - 2,back,1,z,SMOOTH_STONE);
        } else {
            p.put(back,1,z + 2,cloth == RED_WOOL ? LOOM : CRAFTING_TABLE);
            p.fill(back,1,z - 2,back,2,z - 1,cloth);
            p.put(front,2,z - 1,WHITE_CARPET);
            p.put(front,2,z,cloth == RED_WOOL ? RED_CARPET : LIGHT_BLUE_CARPET);
        }
    }

    private void tradeHouse(int x, int z, boolean inn) {
        int w = 10, d = 9;
        stilts(x,z,w,d,3);
        stairway(x,0,z + d + 2,3,2,1);
        wall(x,3,z,w,d,inn ? WHITE_TERRACOTTA : YELLOW_TERRACOTTA,1);
        p.fill(x - w, 8, z - d, x + w, 8, z + d, board);
        wall(x,8,z,w,d,inn ? CALCITE : WHITE_TERRACOTTA,1);
        p.fill(x - 5, 8, z + d + 1, x + 5, 8, z + d + 2, deck);
        p.fill(x - 5, 9, z + d + 2, x + 5, 9, z + d + 2, railX);
        for (int dx : new int[]{-5,5}) {
            p.fill(x + dx, 1, z + d + 1, x + dx, 12, z + d + 1, log);
            p.put(x + dx, 10, z + d + 2, portLight);
        }
        p.air(x + 6,8,z - 6,x + 8,8,z - 2);
        stairway(x + 7,3,z - 6,5,1,1);
        for (int dx : new int[]{5,9}) p.fill(x + dx,9,z - 6,x + dx,9,z - 2,railZ);
        p.fill(x + 6,9,z - 1,x + 8,9,z - 1,railX);
        roof(x,13,z,w + 2,d + 2,inn ? 2 : 0);
        for (int dx : new int[]{-6,-1,4}) {
            p.fill(x + dx, 4, z + 2, x + dx, 4, z + 4, step(WEST));
            p.fill(x + dx + 1, 4, z + 2, x + dx + 1, 4, z + 4,
                    wood.block("slab").defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
            p.put(x + dx + 1,7,z + 3,lamp);
        }
        p.fill(x - 8, 4, z - 3, x, 4, z - 3, deck);
        p.put(x - 7,4,z - 6,inn ? CARTOGRAPHY_TABLE : CRAFTING_TABLE);
        p.put(x - 6,4,z - 6,CAULDRON);
        if (inn) {
            p.fill(x - 7,4,z - 8,x,6,z - 8,BOOKSHELF);
            p.put(x - 4,5,z - 3,LECTERN.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,SOUTH));
            p.put(x - 1,5,z - 3,lamp);
            for (int dx : new int[]{-6,0}) {
                p.fill(x + dx + 3,9,z - 8,x + dx + 3,11,z,board);
                p.fill(x + dx - 2,9,z,x + dx + 2,11,z,board);
                door(x + dx,9,z,NORTH);
                bed(x + dx - 1,9,z - 6,1,dx < 0 ? CYAN_BED : ORANGE_BED);
                p.fill(x + dx,9,z - 6,x + dx,9,z - 3,dx < 0 ? CYAN_CARPET : ORANGE_CARPET);
                p.put(x + dx + 2,9,z - 2,CRAFTING_TABLE);
                p.put(x + dx + 2,9,z - 3,step(NORTH));
                p.fill(x + dx - 2,9,z - 8,x + dx,9,z - 8,deck);
                p.put(x + dx - 2,10,z - 8,portLight);
                p.put(x + dx,12,z - 5,lamp);
            }
            p.fill(x - 8,9,z + 3,x - 8,9,z + 7,step(WEST));
            p.fill(x - 7,9,z + 4,x - 7,9,z + 6,deckSlab);
            p.put(x - 8,12,z + 5,lamp);
        } else {
            // 烹煮和熏制并排朝南，排烟道沿后墙穿过楼板和瓦顶
            p.fill(x - 8,4,z - 8,x,4,z - 8,POLISHED_ANDESITE);
            p.put(x - 8,4,z - 8,SMOKER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,SOUTH));
            p.put(x - 7,4,z - 8,FURNACE.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,SOUTH));
            p.fill(x - 8,5,z - 8,x - 7,6,z - 8,STONE_BRICKS);
            p.fill(x - 8,7,z - 8,x - 8,17,z - 8,STONE_BRICKS);
            p.put(x - 8,18,z - 8,DEEPSLATE_TILE_SLAB);
            p.fill(x - 5,6,z - 8,x,6,z - 8,axis(post,Direction.Axis.X));
            for (int dx : new int[]{-5,-3,-1}) p.put(x + dx,5,z - 8,hatch(SOUTH));
            p.put(x - 4,7,z - 5,lamp);
            p.put(x - 2,4,z - 8,Kitchen.block("skillet").defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,SOUTH));
            p.put(x - 1,4,z - 8,Kitchen.block("stockpot").defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,SOUTH));
            p.job("chef_xinyu",x - 1,4,z - 4);
            // 二层向港湾一侧的临窗座，两侧通向中间的外廊
            for (int side : new int[]{-1,1}) {
                int a=x+side*4;
                p.fill(a-1,10,z+9,a+1,11,z+9,LIGHT_BLUE_STAINED_GLASS);
                p.fill(a-1,9,z+8,a+1,9,z+8,deck);
                p.put(a-1,9,z+7,step(NORTH));
                p.put(a+1,9,z+7,step(NORTH));
                p.put(a,12,z+8,portLight);
            }
            p.fill(x - 9,9,z - 7,x - 9,10,z + 5,board);
            for (int dz : new int[]{-3,3}) {
                p.fill(x - 6,9,z + dz - 1,x + 2,9,z + dz - 1,step(NORTH));
                p.fill(x - 6,9,z + dz,x + 2,9,z + dz,deck);
                p.fill(x - 6,9,z + dz + 1,x + 2,9,z + dz + 1,step(SOUTH));
                p.put(x - 3,12,z + dz,lamp);
                p.put(x - 9,11,z + dz,CAULDRON);
            }
            p.fill(x - 3,1,z + 11,x + 3,1,z + 11,SMOOTH_STONE);
        }
        p.chest(x - 4,9,z - 6,inn ? 3 : 2,true);
        p.chest(x + 8,4,z + 6,2,false);
        if (inn) p.chest(x + 2,9,z - 6,2,true);
        p.chest(x - 8,4,z + 6,1,false);
        if (inn) {
            p.site("xun_inn",x,4,z + 6,17);
            p.job("innkeeper",x - 4,4,z - 5);
            p.npc(HENGGUANG_TRAVELER,x - 3,4,z + 3);
            p.npc(HENGGUANG_CHILD,x - 3,4,z + 5);
            p.sign(x - 5,2,z + 11,SOUTH,"迎潮客栈","Tide Inn");
        } else {
            p.site("xun_tavern",x,4,z + 6,17);
            p.npc(XINYU_HOST,x - 4,4,z - 5);
            p.sign(x - 5,2,z + 11,SOUTH,"海风食肆","Sea Breeze");
        }
    }

    private void market() {
        int east = p.random.nextBoolean() ? 1 : -1;
        tradeHouse(-east * 38,18,true);
        tradeHouse(east * 38,18,false);
        p.fill(-53,0,33,53,0,48,STONE_BRICKS);
        p.fill(-18,0,5,18,0,48,POLISHED_ANDESITE);
        avenue(0,4,54,5);
        Block[] cloth = {BLUE_WOOL,CYAN_WOOL,ORANGE_WOOL,RED_WOOL,LIGHT_BLUE_WOOL};
        int pick = p.random.nextInt(cloth.length);
        for (int side : new int[]{-1,1}) {
            for (int z : new int[]{11,22,33,44}) booth(side * 12,z,cloth[pick++ % cloth.length],side < 0);
            for (int x : new int[]{26,38,50}) booth(side * x,41,cloth[pick++ % cloth.length],side < 0);
        }
        p.site("xun_market",0,1,26,20);
        p.job("trader",-12,1,22);
        p.job("tailor",12,1,33);
        p.bank("banker_hengguang",-10,33,EAST);
        p.bank("banker_xinyu",10,22,WEST);
        p.npc(QIYUE_FORAGER,12,1,11);
        p.fill(-10,1,47,-10,3,47,post);
        p.sign(-10,2,48,SOUTH,"石板商街","Flagstone Row");
        p.chest(-12,1,45,2,false);
    }

    private void academy() {
        p.fill(-86,0,-137,-40,0,-83,ANDESITE);
        for (int x : new int[]{-86,-40}) {
            p.fill(x,1,-137,x,2,-83,STONE_BRICKS);
            p.fill(x,3,-137,x,3,-83,deckSlab);
        }
        p.fill(-86,1,-137,-40,2,-137,STONE_BRICKS);
        p.fill(-86,1,-83,-40,2,-83,STONE_BRICKS);
        p.air(-64,1,-83,-60,2,-83);
        for (int x : new int[]{-65,-59}) p.fill(x,1,-83,x,5,-83,post);
        p.fill(-66,5,-84,-58,5,-82,deck);
        p.fill(-65,6,-83,-59,6,-83,axis(log,Direction.Axis.X));
        p.put(-62,5,-82,lamp);
        p.sign(-59,2,-82,SOUTH,"浔城科学院","Xun Academy");

        stilts(-62,-117,17,12,3);
        wall(-62,3,-117,17,12,CALCITE,1);
        // 旧宅穿廊两侧嵌色石板，过廊才看见挑空试验大厅
        p.fill(-66,3,-104,-58,3,-89,board);
        for (int x : new int[]{-66,-58}) {
            p.fill(x,1,-103,x,7,-89,post);
            for (int z = -101; z <= -91; z += 4) {
                p.fill(x,5,z - 1,x,6,z + 1,x < -62 ? CYAN_TERRACOTTA : ORANGE_TERRACOTTA);
                p.put(x,5,z,LIGHT_BLUE_GLAZED_TERRACOTTA);
                p.put(x,4,z,lamp);
            }
        }
        p.fill(-67,8,-104,-57,8,-88,deck);
        p.fill(-65,9,-103,-59,9,-89,deckSlab);
        stairway(-62,0,-88,3,2,1);
        p.fill(-79,8,-129,-45,8,-105,board);
        p.air(-69,8,-122,-55,8,-110);
        wall(-62,8,-117,17,12,WHITE_TERRACOTTA,1);
        p.fill(-63,9,-105,-61,11,-105,LIGHT_BLUE_STAINED_GLASS);
        p.fill(-70,9,-123,-54,9,-123,railX);
        p.fill(-70,9,-109,-54,9,-109,railX);
        for (int x : new int[]{-70,-54}) p.fill(x,9,-122,x,9,-110,railZ);
        for (int x : new int[]{-70,-54}) for (int z : new int[]{-123,-109}) p.fill(x,4,z,x,12,z,log);
        p.air(-50,8,-120,-48,8,-116);
        stairway(-49,3,-120,5,1,1);
        roof(-62,13,-117,19,14,2);
        p.fill(-69,13,-121,-55,14,-111,LIGHT_BLUE_STAINED_GLASS);
        for (int x = -68; x <= -56; x += 4) {
            p.fill(x,13,-121,x,13,-111,axis(log,Direction.Axis.Z));
            p.put(x,12,-116,lamp);
        }
        p.fill(-65,9,-119,-59,9,-115,deck);
        p.fill(-64,9,-118,-60,9,-116,SMOOTH_STONE);
        p.fill(-62,10,-117,-62,12,-117,CHAIN);
        // 实验台在楼上回廊，工作区之外不生成可拾取的仪器或成批能源
        for (int z : new int[]{-124,-117,-110}) {
            p.fill(-77,9,z,-74,9,z,SMOOTH_STONE);
            p.put(-77,10,z,lever());
            p.put(-75,10,z,IRON_BARS);
            p.put(-74,10,z,hatch(EAST));
            p.put(-76,12,z,lamp);
        }
        for (int x = -66; x <= -57; x += 3) {
            p.fill(x,4,-128,x + 1,6,-128,BOOKSHELF);
            p.fill(x,4,-126,x + 1,4,-126,step(NORTH));
        }
        for (int z : new int[]{-124,-110}) {
            p.fill(-77,4,z,-73,4,z,board);
            p.fill(-76,5,z,-74,6,z,GLASS);
            p.put(-75,5,z,z == -124 ? AMETHYST_BLOCK : TUFF);
            p.put(-73,5,z,CARTOGRAPHY_TABLE);
            p.put(-75,7,z,lamp);
        }
        p.fill(-53,4,-112,-47,4,-112,deck);
        p.put(-48,5,-112,CAULDRON);
        p.put(-51,5,-112,CRAFTING_TABLE);
        p.fill(-51,4,-127,-49,5,-125,post);
        p.put(-48,4,-126,ANDESITE);
        p.put(-47,4,-126,SMOOTH_STONE);
        p.chest(-49,6,-126,3,false);
        p.chest(-76,9,-126,5,true);
        p.chest(-68,4,-127,2,false);
        p.chest(-47,9,-108,3,true);
        p.chest(-76,4,-113,2,false);
        p.job("researcher",-74,9,-115);
        p.npc(XINYU_FIELD,-65,4,-114);
        p.npc(XINYU_CHILD,-63,4,-114);
        p.site("xun_academy",-62,4,-111,25);
        // 河畔机房从主厅侧门出入，平台下保留河槽
        p.air(-79,4,-118,-79,6,-116);
        p.air(-86,1,-119,-86,3,-115);
        stairway(-83,0,-114,3,1,1);
        p.fill(-86,3,-119,-80,3,-115,deck);
        p.fill(-90,0,-128,-87,0,-98,STONE_BRICKS);
        for (int z = -128; z <= -98; z += 5) p.fill(-91,1,z,-91,4,z,pile);
        p.fill(-91,1,-128,-91,3,-98,railZ);
        wheel(-99,-111,9);
        p.fill(-95,6,-111,-84,6,-111,axis(pile,Direction.Axis.X));
        p.fill(-89,1,-113,-85,3,-109,POLISHED_DEEPSLATE);
        for (int x : new int[]{-89,-87,-85}) {
            p.fill(x,4,-112,x,7,-110,axis(log,Direction.Axis.Z));
            p.put(x,5,-109,accent);
        }
        p.fill(-90,4,-107,-85,4,-107,axis(log,Direction.Axis.X));
        p.fill(-89,1,-107,-89,3,-107,post);
        p.fill(-85,1,-107,-85,3,-107,post);
        p.sign(-89,2,-106,SOUTH,"学院水力工坊","Waterworks");
        p.job("machinist",-88,1,-105);
        p.site("xun_riverwheel",-88,1,-108,14);
        p.chest(-89,1,-115,2,false);
        for (int x : new int[]{-75,-49}) court(x,-94);
    }

    private static BlockState lever() {
        return LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE,
                net.minecraft.world.level.block.state.properties.AttachFace.FLOOR);
    }

    private void wheel(int x, int z, int radius) {
        int y = radius - 3;
        for (int side : new int[]{-1,1}) {
            int dx = x + 2 * side;
            for (int h = -radius; h <= radius; h++) for (int r = -radius; r <= radius; r++) {
                double dist = Math.hypot(h, r);
                if (dist > radius + .4) continue;
                if (dist >= radius - .8) p.put(dx,y + h,z + r,deck);
                else if (r == 0 || h == 0 || Math.abs(h) == Math.abs(r)) p.put(dx,y + h,z + r,post);
            }
            p.fill(x + 4 * side,-9,z,x + 4 * side,y + 1,z,pile);
            p.put(x + 4 * side,y + 2,z,portLight);
        }
        for (int i = 0; i < 16; i++) {
            int h = (int)Math.round(radius * Math.cos(i * Math.PI / 8));
            int r = (int)Math.round(radius * Math.sin(i * Math.PI / 8));
            p.fill(x - 2,y + h,z + r,x + 2,y + h,z + r,axis(log,Direction.Axis.X));
            int dh = Math.abs(h) > Math.abs(r) ? Integer.signum(h) : 0;
            int dr = dh == 0 ? Integer.signum(r) : 0;
            p.fill(x - 1,y + h + dh,z + r + dr,x + 1,y + h + dh,z + r + dr,board);
        }
        p.fill(x - 3,y - 1,z - 1,x + 3,y + 1,z + 1,POLISHED_DEEPSLATE);
        p.fill(x - 5,y,z,x + 5,y,z,axis(pile,Direction.Axis.X));
        p.put(x - 5,y,z,portLight);
    }

    private void observatory() {
        stilts(-121,-46,5,7,3);
        wall(-121,3,-46,5,7,WHITE_TERRACOTTA,1);
        roof(-121,8,-46,7,9,2);
        stairway(-121,0,-37,3,1,1);
        p.air(-116,4,-47,-116,6,-45);
        p.fill(-115,3,-48,-106,3,-44,deck);
        for (int z : new int[]{-48,-44}) {
            p.fill(-115,4,z,-106,4,z,railX);
            p.fill(-107,-5,z,-107,4,z,pile);
            p.put(-107,5,z,portLight);
        }
        p.fill(-125,4,-51,-119,4,-51,board);
        p.put(-121,5,-51,CARTOGRAPHY_TABLE);
        p.put(-124,5,-51,GLASS);
        p.put(-119,5,-51,CAULDRON);
        p.fill(-107,4,-46,-107,4,-45,step(EAST));
        p.chest(-124,4,-42,3,false);
        p.chest(-118,4,-50,2,true);
        p.npc(XINYU_FIELD,-120,4,-47);
        p.npc(QIYUE_FORAGER,-123,4,-47);
        p.npc(QIYUE_APPRENTICE,-122,4,-47);
        p.sign(-119,5,-38,SOUTH,"河畔观测屋","River Lab");
        p.site("xun_observatory",-120,4,-46,17);
    }

    private void shed(int x, int z, int w, int d, boolean marine) {
        Block uprights = marine ? pile : log;
        for (int s : new int[]{-1,1}) {
            for (int i : new int[]{-1,0,1}) p.fill(x + s * w,1,z + i * d,x + s * w,4,z + i * d,uprights);
            p.fill(x - w,4,z + s * d,x + w,4,z + s * d,axis(uprights,Direction.Axis.X));
            p.fill(x + s * w,4,z - d,x + s * w,4,z + d,axis(uprights,Direction.Axis.Z));
            p.put(x,4,z + s * d,marine ? portLight : lamp);
        }
        roof(x,5,z,w + 1,d + 1,marine ? 0 : 1);
    }

    private void farms() {
        // 田间按原生地表种植，粘瓜保留土层，青蔓蛇果长在岩架东西两面
        for (int x : new int[]{146,184}) for (int z : new int[]{-128,-95,-61,-28}) {
            if (x == 146 && z == -61) continue;
            boolean vines = p.random.nextBoolean();
            p.fill(x - 12,0,z - 10,x + 12,0,z + 10,DIRT);
            for (int b : new int[]{-10,-5,0,5,10}) {
                p.fill(x + b,0,z - 9,x + b,0,z + 9,WATER);
                int a = x + b + 2;
                if (vines && b % 2 == 0) {
                    p.fill(a,1,z - 8,a,2,z + 8,ANDESITE);
                    for (int k = -8; k <= 8; k += 2) {
                        p.put(a + 1,1,z + k,Vinefruit.plant(EAST,p.random.nextInt(3)));
                        p.put(a - 1,2,z + k,Vinefruit.plant(WEST,p.random.nextInt(3)));
                    }
                } else {
                    p.fill(a,1,z - 8,a,1,z + 8,Shore.block("line_leaf_grass"));
                    for (int k = -7; k <= 7; k += 3) p.put(a - 1,0,z + k,Geocarp.form(Geocarp.TURF));
                }
            }
            p.fill(x - 12,1,z - 11,x + 12,1,z - 11,railX);
            p.fill(x - 12,1,z + 11,x - 2,1,z + 11,railX);
            p.fill(x + 2,1,z + 11,x + 12,1,z + 11,railX);
        }
        p.fill(134,0,-70,158,0,-49,COARSE_DIRT);
        shed(146,-62,9,6,false);
        p.fill(138,1,-66,153,1,-66,board);
        p.put(152,2,-66,CRAFTING_TABLE);
        p.put(140,2,-66,CAULDRON);
        p.fill(139,1,-60,141,2,-58,post);
        p.chest(152,1,-59,2,false);
        p.chest(139,1,-64,1,false);
        p.job("botanist",146,1,-63);
        p.site("xun_gardens",146,1,-57,21);
        p.sign(155,2,-55,SOUTH,"河湾菜圃","Riverside Plots");
        new House(-182,-128,8,6,1,Home.HUNTER).build();
        shed(-149,-127,8,6,false);
        p.fill(-157,1,-129,-157,3,-125,board);
        p.fill(-156,1,-130,-151,1,-130,log);
        p.put(-156,2,-130,FLETCHING_TABLE);
        p.put(-153,2,-130,CRAFTING_TABLE);
        p.fill(-155,1,-124,-154,2,-122,post);
        p.chest(-151,1,-123,3,true);
        p.chest(-145,1,-129,2,false);
        p.fill(-193,0,-117,-145,0,-115,COARSE_DIRT);
        for (int z = -104; z < -83; z += 6) {
            for (int x = -195; x < -144; x += 8) tree(x,z + p.random.nextInt(3));
        }
        p.site("xun_hunt",-171,1,-119,24);
        p.job("hunter",-176,1,-116);
        p.sign(-174,2,-121,SOUTH,"林缘猎屋","Hunter's Lodge");
    }

    private void wharf(int x1, int z1, int x2, int z2) {
        p.fill(x1,0,z1,x2,0,z2,deck);
        for (int x = x1; x < x2 + 6; x += 6) {
            int col = Math.min(x, x2);
            p.fill(col,-1,z1,col,-1,z2,axis(pile,Direction.Axis.Z));
            for (int z = z1; z < z2 + 6; z += 6) {
                int row = Math.min(z, z2);
                p.fill(col,-9,row,col,-1,row,pile);
            }
        }
    }

    private void ferry(int sign) {
        int x = sign * 106;
        wharf(x - 13,81,x + 13,97);
        shed(x,87,8,4,true);
        p.fill(x - 6,1,86,x - 4,1,86,step(NORTH));
        p.fill(x + 4,1,86,x + 6,1,86,step(NORTH));
        p.sign(x + 8,2,92,SOUTH,sign > 0 ? "折海外港" : "内港船埠",sign > 0 ? "Outer Harbour" : "Inner Ferry");
        // 去程和回程停靠位共用低栈台，水线上一格能直接走上台阶
        int left = sign > 0 ? 99 : -108, right = sign > 0 ? 108 : -99;
        p.fill(left,-1,97,right,-1,97,deck);
        p.air(left,0,97,right,0,97);
        p.fill(left,0,96,right,0,96,step(NORTH));
        p.special("ferry",x,-1,100);
    }

    private void crane(int x, int z) {
        p.fill(x - 1,1,z - 1,x + 1,2,z + 1,POLISHED_DEEPSLATE);
        p.fill(x,3,z,x,12,z,pile);
        p.fill(x,11,z - 3,x,11,z + 9,axis(log,Direction.Axis.Z));
        for (int k = 1; k <= 5; k++) p.put(x,5 + k,z + k,post);
        p.fill(x,9,z - 3,x,10,z - 2,STONE_BRICKS);
        p.fill(x,5,z + 9,x,10,z + 9,CHAIN);
        p.fill(x - 1,3,z + 8,x + 1,4,z + 10,board);
        p.put(x,13,z,portLight);
        p.put(x,1,z - 2,deck);
        p.put(x,2,z - 2,lever());
    }

    private void fishMarket() {
        p.fill(-202,0,59,-134,0,73,SMOOTH_STONE);
        for (int x : new int[]{-197,-181,-164,-148,-138}) booth(x,66,x % 2 == 0 ? CYAN_WOOL : BLUE_WOOL,true);
        wharf(-205,82,-123,92);
        wharf(-186,91,-183,126);
        wharf(-145,91,-142,126);
        wharf(-185,123,-144,126);
        // 两组网围一直下到海床，在水中保留多格深的游动空间
        for (int x : new int[]{-181,-164,-147}) {
            p.fill(x,-9,93,x,-2,122,railZ.setValue(BlockStateProperties.WATERLOGGED,true));
            for (int z = 94; z <= 122; z += 7) {
                p.fill(x,-9,z,x,1,z,pile);
                p.put(x,2,z,deckSlab);
            }
        }
        for (int z : new int[]{93,122}) p.fill(-181,-9,z,-147,-2,z,railX.setValue(BlockStateProperties.WATERLOGGED,true));
        for (int x : new int[]{-174,-153}) {
            shed(x,87,7,3,true);
            p.fill(x - 5,2,86,x + 5,2,86,axis(post,Direction.Axis.X));
            for (int i = -5; i <= 5; i += 2) p.put(x + i,1,86,hatch(SOUTH));
            p.put(x + 5,1,89,CAULDRON);
        }
        p.site("xun_fishmarket",-164,1,82,20);
        p.job("fisher",-163,1,86);
        p.chest(-175,1,89,2,true);
        p.sign(-167,2,83,NORTH,"洄鱼市","Fish Market");
        seaDiner(-196,99);
    }

    private void seaDiner(int x,int z) {
        p.diner("xun_sea_diner",x,1,z+2,11);
        // 从鱼市西缘登上桩基，东侧留出网围作业桥，南侧餐台直接临海
        wharf(x-8,z-7,x+8,z+11);
        wall(x,0,z,7,5,WHITE_TERRACOTTA,-1);
        roof(x,5,z,8,6,0);
        p.air(x-1,1,z+5,x+1,3,z+5);
        p.sign(x-2,2,z-6,NORTH,"海景餐厅","Sea View");
        for (int side : new int[]{-1,1}) {
            int a=x+side*4;
            p.fill(a-1,2,z+5,a+1,3,z+5,LIGHT_BLUE_STAINED_GLASS);
            p.fill(x+side*8,1,z+5,x+side*8,1,z+10,railZ);
            p.put(x+side*8,1,z+11,pile);
            p.put(x+side*8,2,z+11,portLight);
            p.fill(a-2,1,z+10,a+2,1,z+10,deck);
            for (int i=-2;i<=2;i+=2) p.put(a+i,1,z+9,step(NORTH));
            p.put(a,2,z+10,CYAN_CARPET);
        }
        p.fill(x-7,1,z+11,x+7,1,z+11,railX);
        // 靠墙明厨，吧台两头可通行，另一侧是带顶的双排长桌
        p.fill(x-6,1,z-4,x-6,1,z+4,POLISHED_ANDESITE);
        for (int i=0;i<3;i++)
            p.put(x-6,1,z-2+i,Kitchen.block(Kitchen.STATIONS.get(i)).defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING,EAST));
        p.put(x-6,1,z+2,CAULDRON);
        p.fill(x-3,1,z-2,x-3,1,z+2,board);
        p.put(x-3,2,z-2,WHITE_CARPET);
        p.put(x-3,4,z,portLight);
        p.job("chef_hengguang",x-4,1,z);
        for (int dz : new int[]{-2,2}) {
            p.fill(x+2,1,z+dz,x+6,1,z+dz,deck);
            p.fill(x+2,1,z+dz-1,x+6,1,z+dz-1,step(NORTH));
            p.fill(x+2,1,z+dz+1,x+6,1,z+dz+1,step(SOUTH));
            p.put(x+4,4,z+dz,lamp);
        }
    }

    private void warehouses() {
        // 宽货道贯通每间库房的前后门，货堆贴壁分排
        for (int x : new int[]{-184,-149}) for (int z : new int[]{3,36}) {
            p.fill(x - 12,0,z - 10,x + 12,0,z + 10,STONE_BRICKS);
            wall(x,0,z,11,9,board,1);
            p.air(x - 1,1,z - 9,x + 1,3,z - 9);
            roof(x,5,z,13,11,z == 3 ? 1 : 0);
            p.fill(x - 2,0,z - 14,x + 2,0,z + 14,deck);
            for (int s : new int[]{-1,1}) {
                int a = x + 7 * s;
                p.fill(a - 2,5,z - 8,a - 2,5,z + 8,axis(log,Direction.Axis.Z));
                for (int dz : new int[]{-5,0,5}) {
                    p.fill(a - 2,1,z + dz - 1,a + 2,1 + p.random.nextInt(3),z + dz + 1,
                            p.random.nextBoolean() ? axis(post,Direction.Axis.X) : deck.defaultBlockState());
                    p.put(a - 2,4,z + dz,lamp);
                }
            }
            p.chest(x + 4,1,z + 6,3,z == 3);
            if (x == -184) p.chest(x - 4,1,z - 7,2,z == 3);
        }
        p.site("xun_warehouses",-149,1,36,18);
        p.sign(-147,2,46,SOUTH,"转运仓巷","Storehouses");
        p.job("trader",-149,1,40);
    }

    private void shipyard() {
        wharf(170,79,180,130);
        wharf(201,79,211,130);
        wharf(177,118,204,130);
        p.fill(166,0,57,211,0,84,STONE_BRICKS);
        shed(188,68,14,7,true);
        p.fill(177,1,65,199,1,65,board);
        p.put(180,2,65,CRAFTING_TABLE);
        p.put(194,2,65,SMITHING_TABLE);
        p.put(185,2,65,LOOM);
        p.chest(182,1,72,3,true);
        p.chest(197,1,66,2,true);
        p.job("shipwright",188,1,67);
        // 船台上只保留未合拢的船壳、龙骨和横肋，作业桥与出海航路分隔
        for (int z = 86; z <= 115; z += 5) {
            p.fill(180,-1,z,201,-1,z,axis(pile,Direction.Axis.X));
            p.fill(185,-9,z,185,-1,z,pile);
            p.fill(195,-9,z,195,-1,z,pile);
        }
        p.fill(190,0,85,190,0,116,axis(log,Direction.Axis.Z));
        for (int z = 85; z <= 116; z++) {
            int span = Math.min(6, Math.min((z - 85) / 2,(116 - z) / 2));
            p.fill(190 - span,0,z,190 + span,0,z,board);
            for (int s : new int[]{-1,1}) {
                int x = 190 + span * s;
                p.put(x,1,z,deck);
                p.put(x + s,2,z,deck);
                if (z % 4 == 0) p.fill(x + s,2,z,x + s,4,z,log);
                else if (s == -1 || z < 97 || z > 108) p.put(x + s,3,z,board);
            }
        }
        p.fill(172,1,87,175,2,104,axis(log,Direction.Axis.Z));
        p.fill(202,0,104,210,1,108,deck);
        p.fill(190,1,115,190,5,116,log);
        p.chest(186,1,99,2,false);
        p.chest(207,2,106,3,true);
        p.site("xun_shipyard",188,1,74,24);
        p.sign(174,2,60,NORTH,"造船坞","Shipyard");
    }

    private void port() {
        warehouses();
        fishMarket();
        shipyard();
        ferry(-1);
        ferry(1);
        p.site("xun_canal",-106,1,88,17);
        p.site("xun_harbor",112,1,91,21);
        p.npc(XINYU_VOYAGER,111,1,89);
        wharf(120,82,165,94);
        wharf(119,93,133,146);
        wharf(121,135,169,146);
        wharf(146,94,165,129);
        for (int z : new int[]{99,112,126,142}) {
            p.fill(119,1,z,119,2,z,pile);
            p.fill(120,1,z,123,1,z,axis(CHAIN,Direction.Axis.X));
            p.put(119,3,z,portLight);
        }
        crane(127,108);
        crane(158,139);
        shed(141,88,9,4,true);
        p.fill(137,1,86,142,2,87,post);
        p.chest(147,1,89,4,true);
        p.fill(125,1,137,129,3,141,board);
        p.chest(131,1,141,3,false);
        p.chest(124,1,113,2,false);
        p.chest(167,1,136,2,false);
        wheel(139,113,7);
        p.fill(143,4,113,154,4,113,axis(log,Direction.Axis.X));
        shed(156,113,8,11,true);
        for (int z : new int[]{107,113,119}) {
            p.fill(150,1,z,154,3,z,post);
            p.fill(151,2,z,153,2,z,WHITE_WOOL);
            p.put(154,1,z - 1,LOOM);
            p.put(155,1,z,step(EAST));
            p.fill(160,1,z,162,1,z,deck);
            p.put(161,2,z,CYAN_WOOL);
        }
        p.sign(148,2,101,NORTH,"海流织坊","Tidal Mill");
        p.site("xun_weavery",154,1,111,18);
        p.job("machinist",149,1,111);
        p.npc(QIYUE_FORAGER,158,1,111);
    }
}
