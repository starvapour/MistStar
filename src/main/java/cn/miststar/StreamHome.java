package cn.miststar;

import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

final class StreamHome {
    static void design(LandmarkPlan p, RandomSource random) {
        var wood = Timber.STRIPE;
        var post = wood.log.get();
        var board = wood.planks.get();
        var rib = wood.block("stripped_log").defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X);
        boolean repaired = random.nextBoolean();
        foundation(p, random);
        p.clear(-3, 1, -2, 2, 4, 2);

        for (int x : new int[]{-4, 3}) {
            p.box(x, 1, -2, x, 2, 2, board);
            p.box(x, 3, -2, x, 3, 2, post.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z));
        }
        for (int z : new int[]{-3, 3}) {
            p.box(-3, 1, z, 2, 2, z, board);
            p.box(-4, 3, z, 3, 3, z, rib);
            for (int x : new int[]{-4, -1, 3}) p.box(x, 1, z, x, 3, z, post);
            p.box(-2, 4, z, 0, 4, z, board);
            p.set(-1, 4, z, wood.block("slab"));
        }

        // 沿岸走入时先过挑檐，正中走道一直通到水口旁
        p.box(1, 1, -3, 1, 3, -3, post);
        p.door(0, 1, -3, wood.block("door"), Direction.SOUTH);
        p.box(-1, 3, -4, 1, 3, -4, rib);
        p.box(-1, 3, -5, 1, 3, -5, stair(Direction.SOUTH));
        p.set(-1, 2, -4, stair(Direction.SOUTH).setValue(StairBlock.HALF, Half.TOP));
        p.set(1, 2, -4, stair(Direction.SOUTH).setValue(StairBlock.HALF, Half.TOP));
        p.set(-3, 2, -3, shutter(Direction.SOUTH, repaired));
        p.set(-2, 2, -3, shutter(Direction.SOUTH, false));

        // 石盆正西保留一格洞口，两边的木窗可以各自翻下
        p.clear(-5, 2, 0, -4, 2, 0);
        for (int z : new int[]{-1, 1}) p.set(-4, 2, z, shutter(Direction.EAST, z < 0));
        p.set(3, 2, 1, shutter(Direction.WEST, !repaired));
        p.set(3, 2, 2, shutter(Direction.WEST, false));
        p.set(3, 1, 0, repaired ? wood.block("stripped_log") : post);
        p.set(3, 2, 0, post);
        p.set(-3, 2, 3, shutter(Direction.NORTH, random.nextBoolean()));
        p.set(-2, 2, 3, shutter(Direction.NORTH, true));

        // 横板架在水面上方，屋外水源和河床从 z=4 起不动
        p.set(0, 1, 3, post);
        p.set(0, 2, 3, post);
        p.box(1, 1, 3, 2, 1, 3, wood.block("slab").defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        p.box(1, 2, 3, 2, 2, 3, shutter(Direction.NORTH, false));
        roof(p, repaired);

        p.set(-3, 1, 0, p.block(DishBasin.ID).defaultBlockState().setValue(DishBasin.CONTENTS, 2));
        p.set(-3, 1, 2, stair(Direction.WEST));
        p.set(-2, 1, 2, wood.block("slab"));
        p.set(2, 1, -2, stair(Direction.EAST).setValue(StairBlock.HALF, Half.TOP));
        p.set(2, 1, -1, wood.block("slab"));
        p.set(2, 2, -2, shutter(Direction.WEST, true));
    }

    private static void foundation(LandmarkPlan p, RandomSource random) {
        var pad = Miststar.STRIPE_LEAVES.get().defaultBlockState().setValue(LeavesBlock.PERSISTENT, true)
                .setValue(StripeCrown.TIER, 2);
        for (int x = -4; x <= 3; x++) for (int z = -3; z <= 3; z++) {
            if (x >= 1 && x <= 2 && z >= 1) {
                p.floor(x, -1, z, Blocks.ANDESITE, Blocks.STONE);
                p.set(x, 0, z, Blocks.WATER);
            } else if (x == -3 && (z == -1 || z == -2)) {
                p.floor(x, -1, z, Blocks.STONE, Blocks.STONE);
                p.set(x, 0, z, pad);
            } else {
                boolean edge = x == -4 || x == 3 || Math.abs(z) == 3;
                boolean mark = x == -2 && z < 0 || x == -1 && z == -1;
                var rock = edge && random.nextBoolean() ? Blocks.COBBLESTONE : mark ? Blocks.TUFF : Blocks.STONE;
                p.floor(x, 0, z, rock, Blocks.STONE);
            }
        }
        p.clear(-1, 1, -5, 1, 3, -4);
        for (int x = -1; x <= 1; x++) p.floor(x, 0, -4, Blocks.COBBLESTONE, Blocks.STONE);
        p.floor(0, 0, -5, Blocks.ANDESITE, Blocks.STONE);
    }

    private static void roof(LandmarkPlan p, boolean repaired) {
        var wood = Timber.STRIPE;
        var slab = wood.block("slab");
        var spar = wood.log.get().defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z);
        p.box(-4, 3, 0, 3, 3, 0, wood.block("stripped_log").defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
        p.box(-5, 3, -4, -5, 3, 4, stair(Direction.EAST));
        p.box(-4, 4, -4, -4, 4, 4, slab);
        p.box(-3, 4, -4, -3, 4, 4, stair(Direction.EAST));
        p.box(-2, 5, -4, -2, 5, 4, stair(Direction.EAST));
        p.box(-1, 5, -4, -1, 5, 4, spar);
        p.box(-1, 6, -4, -1, 6, 4, slab);
        p.box(0, 5, -4, 0, 5, 4, stair(Direction.WEST));
        p.box(1, 4, -4, 1, 4, 4, stair(Direction.WEST));
        p.box(2, 4, -4, 3, 4, 4, slab);
        p.box(4, 3, -4, 4, 3, 4, stair(Direction.WEST));
        if (repaired) p.box(2, 4, -2, 2, 4, 0, wood.block("stripped_log").defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z));
    }

    private static BlockState stair(Direction facing) {
        return Timber.STRIPE.block("stairs").defaultBlockState().setValue(StairBlock.FACING, facing);
    }

    private static BlockState shutter(Direction facing, boolean raised) {
        return Timber.STRIPE.block("trapdoor").defaultBlockState().setValue(TrapDoorBlock.FACING, facing)
                .setValue(TrapDoorBlock.HALF, Half.TOP).setValue(TrapDoorBlock.OPEN, raised);
    }
}
