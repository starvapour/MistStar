package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;

final class NeuralGrove {
    static final String ID="neural_grove";

    static boolean place(WorldGenLevel world,BlockPos origin,RandomSource random) {
        // Search down one column, only testing dry cavities with a rock floor and room to coil
        int gap=0;
        for (int i=0;i<40 && origin.getY()-i>world.getMinBuildHeight();i++) {
            var floor=origin.below(i);
            if (world.isEmptyBlock(floor)) {
                gap++;
                continue;
            }
            if (gap>=4 && world.getFluidState(floor).isEmpty()) {
                var base=floor.above();
                if (world.getBiome(base).is(GlowEyeVulture.CAVE) && NeuralTree.wild(world,base,random)) return true;
            }
            gap=0;
        }
        return false;
    }

    static void awaken(ServerLevel level,BlockPos root) {
        if (!NeuralTree.live(level.getBlockState(root)) || !level.getBiome(root).is(GlowEyeVulture.CAVE)) return;
        // Start beside the trunk, never through a wall or in a flooded pocket
        for (var p:BlockPos.withinManhattan(root.above(),3,1,3)) {
            if (!level.hasChunkAt(p) || !level.isEmptyBlock(p) || level.canSeeSky(p)
                    || !level.getBiome(p).is(GlowEyeVulture.CAVE)) continue;
            for (var dir:net.minecraft.core.Direction.values()) {
                var next=p.relative(dir);
                if (level.hasChunkAt(next) && NeuralTree.live(level.getBlockState(next))) {
                    ColdflameMistbird.seed(level,p.immutable());
                    return;
                }
            }
        }
    }

    private NeuralGrove() {}
}
