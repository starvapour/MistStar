package cn.miststar;

import java.util.LinkedHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;

final class CanopyGrowth {
    private static boolean inside(LevelReader w,BlockPos p) {
        return !w.isOutsideBuildHeight(p) && w.getWorldBorder().isWithinBounds(p) && w.hasChunkAt(p);
    }

    // 云烟果在人工环境难活，近水和光照同时满足才允许催长
    static boolean humid(LevelReader w,BlockPos p) {
        if (!inside(w,p.above()) || !inside(w,p.below()) || w.getMaxLocalRawBrightness(p.above())<9
                || !w.getBlockState(p.below()).is(BlockTags.DIRT)) return false;
        for (var q:BlockPos.betweenClosed(p.offset(-2,-1,-2),p.offset(2,0,2))) {
            if (inside(w,q) && w.getFluidState(q).is(FluidTags.WATER)) return true;
        }
        return false;
    }

    static boolean grow(ServerLevel w,BlockPos p,String tree,RandomSource r) {
        var plan=new LinkedHashMap<BlockPos,BlockState>();
        switch (tree) {
            case CrackleCrown.ID -> {
                var below=p.below();
                if (!inside(w,below)) return false;
                var soil=w.getBlockState(below);
                if (!soil.is(BlockTags.DIRT) || !soil.isFaceSturdy(w,below,Direction.UP)) return false;
                CrackleCrown.shape(p,r.nextInt(3),r.nextInt(4),plan::put);
            }
            case VaporTree.ID -> {
                if (!humid(w,p)) return false;
                VaporTree.structure(p,r.nextInt(3),r.nextInt(4),plan::put);
            }
            default -> { return false; }
        }
        return SaplingNursery.place(w,plan);
    }
}
