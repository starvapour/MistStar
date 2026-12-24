package cn.miststar;

import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

final class NuclearLavaPool extends Feature<NoneFeatureConfiguration> {
    static final String ID="nuclear_lava_pool";
    NuclearLavaPool() { super(NoneFeatureConfiguration.CODEC); }

    private static boolean rock(BlockState s) {
        return Firegod.ash(s) || s.is(Blocks.BLACKSTONE) || s.is(Blocks.STONE) || s.is(Blocks.COARSE_DIRT);
    }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var w=context.level();
        var r=context.random();
        if (r.nextInt(12)!=0) return false;
        var corner=new net.minecraft.world.level.ChunkPos(context.origin()).getWorldPosition();
        // 同一区块择一处缓坡。取最低岸高，整圈及池底必须是无水实岩。
        for (int attempt=0;attempt<4;attempt++) {
            var center=corner.offset(5+r.nextInt(6),0,5+r.nextInt(6));
            var pool=new ArrayList<BlockPos>();
            int low=Integer.MAX_VALUE,high=Integer.MIN_VALUE;
            double angle=r.nextDouble()*Math.PI,cs=Math.cos(angle),sn=Math.sin(angle);
            boolean valid=true;
            for (int x=-5;x<=5 && valid;x++) for (int z=-5;z<=5;z++) {
                double a=x*cs+z*sn,b=z*cs-x*sn;
                double edge=Math.hypot(a,1.25*b)-.35*Math.sin(a*1.3+b);
                if (edge>4.7) continue;
                BlockPos p=w.getHeightmapPos(Heightmap.Types.WORLD_SURFACE_WG,center.offset(x,0,z)).below();
                low=Math.min(low,p.getY());
                high=Math.max(high,p.getY());
                if (low<65 || high-low>2 || !w.getBiome(p).is(PlanetEcology.NUCLEAR_WASTELAND)) { valid=false; break; }
                for (int y=0;y<=3;y++) if (!rock(w.getBlockState(p.below(y)))) { valid=false; break; }
                if (!valid) break;
                if (edge<3.1+r.nextDouble()*.55) pool.add(p);
            }
            if (!valid || pool.size()<9) continue;
            for (var p:pool) {
                for (int y=p.getY();y>low;y--) w.setBlock(p.atY(y),Blocks.AIR.defaultBlockState(),2);
                w.setBlock(p.atY(low),Blocks.LAVA.defaultBlockState(),2);
            }
            return true;
        }
        return false;
    }
}
