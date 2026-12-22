package cn.miststar;

import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

final class HunterLodge {
    private final LandmarkPlan p;
    private final RandomSource random;
    private final Block log, stripped, boards, slab, stairs, hatch;

    static void design(LandmarkPlan p, RandomSource random) {
        HunterLodge lodge = new HunterLodge(p, random);
        lodge.foundation();
        lodge.frame();
        lodge.roof();
        lodge.room();
        lodge.forecourt();
    }

    private HunterLodge(LandmarkPlan p, RandomSource random) {
        this.p = p;
        this.random = random;
        log = p.block("thawgrove_tree_log");
        stripped = p.block("thawgrove_tree_stripped_log");
        boards = p.block("thawgrove_tree_planks");
        slab = p.block("thawgrove_tree_slab");
        stairs = p.block("thawgrove_tree_stairs");
        hatch = p.block("thawgrove_tree_trapdoor");
    }

    private static BlockState beam(Block wood, Direction.Axis axis) {
        return wood.defaultBlockState().setValue(BlockStateProperties.AXIS, axis);
    }

    private static BlockState facing(Block block, Direction facing) {
        return block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
    }

    private BlockState shutter(Direction facing, boolean raised) {
        return facing(hatch, facing).setValue(BlockStateProperties.OPEN, raised);
    }

    private void snow(int x, int y, int z, int layers) {
        p.set(x, y, z, Blocks.SNOW.defaultBlockState().setValue(BlockStateProperties.LAYERS, layers));
    }

    private void foundation() {
        // 石基从屋墙向南收窄，留出处理猎物和通行的两条空带
        for (int z = -5; z <= 8; z++) {
            int left = z == 8 ? -1 : z == 7 ? -4 : -5;
            int right = z == 8 ? 1 : z == 7 ? 4 : 5;
            for (int x = left; x <= right; x++) {
                boolean rim = Math.abs(x) == 5 || z == -5 || z == 3;
                Block top = rim ? Blocks.COBBLESTONE : random.nextInt(4) == 0 ? Blocks.ANDESITE : Blocks.STONE;
                if (z >= 4 && Math.abs(x) <= 1) top = x == 0 ? Blocks.POLISHED_ANDESITE : Blocks.COBBLESTONE;
                if (z == 7 && x <= -2) top = Blocks.SNOW_BLOCK;
                p.floor(x, 0, z, top, Blocks.COBBLESTONE);
            }
            p.clear(left, 1, z, right, z <= 3 ? 4 : 3, z);
        }
    }

    private void frame() {
        for (int side : new int[]{-1, 1}) {
            int x = 5 * side;
            Direction out = side < 0 ? Direction.WEST : Direction.EAST;
            p.box(x, 1, -5, x, 3, 3, boards);
            p.box(x, 1, -1, x, 3, -1, log);
            p.box(x, 4, -6, x, 4, 4, beam(log, Direction.Axis.Z));
            for (int z : new int[]{-3, 1}) {
                p.set(x, 2, z, Blocks.GLASS);
                p.set(6 * side, 2, z, shutter(out, random.nextBoolean()));
            }
        }
        for (int z : new int[]{-5, 3}) {
            p.box(-4, 1, z, 4, 3, z, boards);
            for (int x : new int[]{-5, 5}) p.box(x, 1, z, x, 3, z, log);
            p.box(-4, 4, z, 4, 4, z, beam(stripped, Direction.Axis.X));
            for (int y = 5; y <= 7; y++) {
                int half = 8 - y;
                p.box(-half, y, z, half, y, z, boards);
            }
            p.box(0, 6, z, 0, 7, z, stripped);
            p.set(0, 5, z, Blocks.GLASS);
        }
        for (int x : new int[]{-1, 1}) p.box(x, 1, 3, x, 2, 3, stripped);
        p.box(-1, 3, 3, 1, 3, 3, beam(log, Direction.Axis.X));
        p.door(0, 1, 3, p.block("thawgrove_tree_door"), Direction.NORTH);
        p.set(0, 5, 4, shutter(Direction.SOUTH, random.nextBoolean()));
    }

    private void roof() {
        // 两坡的内缘用倒阶收口，檐外的正阶和两端山墙不承托雪层
        int lee = random.nextBoolean() ? 1 : -1;
        for (int side : new int[]{-1, 1}) {
            Direction up = side < 0 ? Direction.EAST : Direction.WEST;
            p.box(6 * side, 4, -6, 6 * side, 4, 4, facing(stairs, up));
            for (int d = 1; d <= 4; d++) {
                int x = side * d, y = 9 - d;
                if (y > 5) p.clear(x, 5, -4, x, y - 1, 2);
                p.box(x, y - 1, -4, x, y - 1, 2, facing(stairs, up).setValue(BlockStateProperties.HALF, Half.TOP));
                for (int z : new int[]{-6, 4}) p.set(x, y, z, facing(stairs, up));
                for (int z = -5; z <= 3; z++) {
                    p.set(x, y, z, z == -3 || z == 1 ? stripped : boards);
                    snow(x, y + 1, z, (side == lee ? 3 : 1) + random.nextInt(2));
                }
            }
        }
        p.clear(0, 5, -4, 0, 7, 2);
        p.box(0, 8, -6, 0, 8, 4, beam(log, Direction.Axis.Z));
        for (int z = -5; z <= 3; z++) snow(0, 9, z, 1 + random.nextInt(2));
    }

    private void room() {
        // 阁板在后墙留梯口，梯背四格都与实墙贴合
        p.box(-3, 4, -4, 3, 4, -2, boards);
        p.box(-4, 4, -2, 4, 4, -2, beam(log, Direction.Axis.X));
        p.box(1, 1, -4, 1, 4, -4, facing(Blocks.LADDER, Direction.SOUTH));
        p.box(-2, 5, -2, 2, 5, -2, shutter(Direction.NORTH, true));
        p.box(-2, 5, -4, -2, 5, -3, slab);

        // 背风角留一张低铺和一张拼板矮桌
        p.set(-4, 1, -4, facing(stairs, Direction.NORTH));
        p.set(-4, 1, -3, slab);
        p.box(-2, 1, -4, -1, 1, -4, slab.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP));
        p.set(-2, 1, -3, facing(stairs, Direction.SOUTH));

        // 石围火塘留在主通道西边，两侧可席地围坐
        p.box(-3, 1, -1, -1, 1, 1, Blocks.COBBLESTONE_SLAB);
        p.set(-2, 1, 0, Blocks.TORCH);
        for (int z : new int[]{-2, 2}) p.box(4, 1, z, 4, 3, z, stripped);
        p.box(4, 1, -1, 4, 1, 1, slab.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP));
        p.box(4, 3, -1, 4, 3, 1, beam(log, Direction.Axis.Z));
        for (int z : new int[]{-1, 1}) p.set(4, 2, z, shutter(Direction.WEST, random.nextBoolean()));

        // 角笼借两面墙作背板，盖板可以向北掀开
        p.set(4, 1, -4, p.block("thawgrove_tree_fence").defaultBlockState()
                .setValue(BlockStateProperties.NORTH, true).setValue(BlockStateProperties.EAST, true));
        p.set(4, 2, -4, shutter(Direction.SOUTH, false));
    }

    private void forecourt() {
        for (int x : new int[]{-2, 2}) {
            p.box(x, 1, 5, x, 2, 5, log);
            p.box(x, 3, 4, x, 3, 5, beam(stripped, Direction.Axis.Z));
        }
        p.box(-2, 3, 5, 2, 3, 5, beam(log, Direction.Axis.X));
        p.box(-2, 4, 4, 2, 4, 5, boards);
        p.box(-2, 4, 6, 2, 4, 6, facing(stairs, Direction.NORTH));
        for (int x = -2; x <= 2; x++) snow(x, 5, 5, 1 + random.nextInt(3));

        // 西侧垛柴，东侧留岩台与晾架之间的操作位
        BlockState billet = beam(log, Direction.Axis.Z);
        p.box(-5, 1, 4, -3, 1, 5, billet);
        int end = random.nextBoolean() ? -4 : -3;
        p.box(-5, 2, 4, end, 2, 5, billet);
        for (int x = -5; x <= end; x++) snow(x, 3, 5, 1 + random.nextInt(3));
        p.box(3, 1, 6, 4, 1, 6, Blocks.POLISHED_ANDESITE);
        for (int z : new int[]{4, 6}) p.box(5, 1, z, 5, 2, z, stripped);
        p.box(5, 3, 4, 5, 3, 6, beam(log, Direction.Axis.Z));
        p.set(5, 2, 5, shutter(Direction.WEST, true));
        snow(5, 4, 6, 2);
    }
}
