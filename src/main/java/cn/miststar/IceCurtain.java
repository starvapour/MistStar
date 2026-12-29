package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

final class IceCurtain {
    static final String ID="ice_curtain";
    private static final ResourceLocation FOREST=ResourceLocation.parse("miststar:snow_grove");

    // 湖冰由原版冻结特性铺设，随后只在本区块的北侧崖面和上游槽内覆冰
    static boolean place(WorldGenLevel w,BlockPos origin) {
        var chunk=new ChunkPos(origin);
        var center=GeoDensity.sample(w,chunk.getBlockAt(8,63,8));
        if (center==null || Math.abs(center.x()+3020)>224 || Math.abs(center.z()+4930)>176) return false;
        boolean changed=false;
        for (int x=0;x<16;x++) for (int z=0;z<16;z++) {
            var p=chunk.getBlockAt(x,63,z);
            var sample=GeoDensity.sample(w,p);
            if (sample==null || sample.ice()<=0) continue;
            var bed=w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,p).below();
            if (w.getBlockState(bed).is(Blocks.SNOW)) bed=bed.below();
            if (!w.getBiome(bed).is(FOREST) || !w.ensureCanWrite(bed)) continue;
            changed|=freeze(w,bed,sample);
        }
        return changed;
    }

    private static boolean rock(BlockState state) {
        return state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.DIRT) || state.is(Blocks.GRAVEL)
                || state.is(Blocks.SNOW_BLOCK) || state.is(Blocks.ICE) || state.is(Blocks.PACKED_ICE) || state.is(Blocks.BLUE_ICE);
    }

    static boolean freeze(WorldGenLevel w,BlockPos bed,Geography.Sample sample) {
        if (sample.ice()<=0 || bed.getY()<62 || Math.abs(bed.getY()-sample.height())>14
                || !rock(w.getBlockState(bed))) return false;
        double x=sample.x()+3020;
        double north=-96+6*Math.sin(x/41)-(sample.z()+4810);
        x/=Geography.SCALE;
        north/=Geography.SCALE;
        double fold=.54*Math.sin(x*.62+north*.027)+.29*Math.sin(x*1.15+1.7)+.17*Math.cos(x*.22-north*.1);
        if (sample.ice()<.23+.16*fold) return false;
        // 冰舌沿水流方向连续起伏，纵向裂纹随落差略偏转，横跨区块不重抽随机数
        boolean face=north<14;
        int depth=face?11:2;
        int crest=(int)Math.floor(sample.height()+sample.ice()*(face?1.8*fold:.5*fold));
        int rise=Math.clamp(crest-bed.getY(),0,face?3:1);
        for (int k=1;k<=rise+1;k++) {
            var cover=w.getBlockState(bed.above(k));
            if (!cover.isAir() && !cover.is(Blocks.SNOW)) return false;
        }
        boolean changed=false;
        for (int k=0;k<depth && bed.getY()-k>=61;k++) {
            var q=bed.below(k);
            if (!rock(w.getBlockState(q))) break;
            changed|=w.setBlock(q,layer(x,north,q.getY()),2);
        }
        for (int k=1;k<=rise;k++) {
            var q=bed.above(k);
            changed|=w.setBlock(q,layer(x,north,q.getY()),2);
        }
        var cap=bed.above(rise+1);
        var snow=w.getBlockState(cap);
        if (snow.is(Blocks.SNOW) && !snow.canSurvive(w,cap)) changed|=w.setBlock(cap,Blocks.AIR.defaultBlockState(),2);
        if (fold>.52 && sample.ice()>.6 && north>6) changed|=w.setBlock(cap,Blocks.SNOW_BLOCK.defaultBlockState(),2);
        return changed;
    }

    private static BlockState layer(double x,double north,int y) {
        double vein=Math.sin(x*.37+1.9*Math.sin(x*.14)+.022*north+.06*y);
        return (vein<-.92?Blocks.BLUE_ICE:Blocks.PACKED_ICE).defaultBlockState();
    }
}
