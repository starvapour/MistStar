package cn.miststar;

import java.util.function.BiConsumer;
import net.minecraft.core.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.levelgen.Heightmap;

final class StripeCrown extends LeavesBlock {
    static final IntegerProperty TIER=IntegerProperty.create("tier",0,2);
    private static final Direction.Axis[] AXES={Direction.Axis.X,Direction.Axis.Y,Direction.Axis.Z};

    StripeCrown() {
        super(Properties.ofFullCopy(Blocks.OAK_LEAVES));
        registerDefaultState(defaultBlockState().setValue(TIER,0));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(TIER);
    }

    static void structure(BlockPos base,boolean tall,BiConsumer<BlockPos,BlockState> put) {
        var log=Miststar.STRIPE_LOG.get().defaultBlockState();
        var leaf=Miststar.STRIPE_LEAVES.get().defaultBlockState();
        for (var cell:tall?StripeLayout.TALL_OFFSET:StripeLayout.BROAD_LOW) {
            int kind=cell[3];
            var state=kind<3?log.setValue(RotatedPillarBlock.AXIS,AXES[kind])
                    :leaf.setValue(TIER,kind-2).setValue(DISTANCE,cell[4]);
            put.accept(base.offset(cell[0],cell[1],cell[2]),state);
        }
    }

    // 盐斑只在外缘寻找一处三足都有支撑的树位，不覆盖盐晶丘或已有植被
    static void margin(WorldGenLevel w,BlockPos origin,RandomSource random) {
        if (random.nextInt(3)!=0) return;
        boolean tall=random.nextBoolean();
        var dir=Direction.from2DDataValue(random.nextInt(4));
        for (int side=0;side<4;side++,dir=dir.getClockWise()) {
            for (int i=4;i<=13;i++) {
                var col=origin.relative(dir,i);
                if (!w.ensureCanWrite(col)) break;
                var base=w.getHeightmapPos(Heightmap.Types.WORLD_SURFACE_WG,col);
                if (!SaltFlat.salt(w,base.below().relative(dir.getOpposite())) || SaltFlat.salt(w,base.below())) continue;
                if (grow(w,base,tall)) return;
            }
        }
    }

    static boolean grow(WorldGenLevel w,BlockPos base,boolean tall) {
        for (var cell:tall?StripeLayout.TALL_OFFSET:StripeLayout.BROAD_LOW) {
            var p=base.offset(cell[0],cell[1],cell[2]);
            if (w.isOutsideBuildHeight(p) || !w.ensureCanWrite(p) || !w.isEmptyBlock(p)) return false;
            if (cell[1]!=0) continue;
            var soil=w.getBlockState(p.below());
            if (!w.getBiome(p).is(SaltFlat.DESERT) || !(soil.is(BlockTags.DIRT) || soil.is(BlockTags.SAND)
                    || soil.is(Blocks.SANDSTONE) || soil.is(Shore.block(SaltFlat.ID)))) return false;
        }
        structure(base,tall,(p,state)->w.setBlock(p,state,2));
        return true;
    }
}
