package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.Heightmap;

final class SaltFlat extends Block {
    static final String ID="salt_crust";
    static final ResourceLocation DESERT=ResourceLocation.parse("miststar:qiumo_desert");
    SaltFlat() { super(Properties.of().strength(.65f).sound(SoundType.CALCITE)); }

    static boolean salt(BlockGetter w,BlockPos p) { return w.getBlockState(p).is(Shore.block(ID)); }
    static boolean habitat(ServerLevelAccessor w,BlockPos p,boolean burrow) {
        if (!w.isEmptyBlock(p) || !w.isEmptyBlock(p.above())) return false;
        var biome=w.getBiome(p);
        if (biome.is(DESERT)) return salt(w,p.below());
        return burrow && biome.is(GlowEyeVulture.CAVE) && w.getBiome(p.atY(192)).is(DESERT)
                && w.getRawBrightness(p,0)>0 && w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP);
    }
    static boolean patch(WorldGenLevel w,BlockPos origin,RandomSource rand) {
        var crust=Shore.block(ID).defaultBlockState();
        int rx=6+rand.nextInt(6),rz=6+rand.nextInt(6);
        int cx=(rand.nextBoolean()?1:-1)*(rx-3),cz=rand.nextInt(5)-2;
        int placed=0;
        for (int x=-rx;x<=rx;x++) for (int z=-rz;z<=rz;z++) {
            double r=(double)x*x/(rx*rx)+(double)z*z/(rz*rz);
            if (r>.85+rand.nextFloat()*.23) continue;
            var p=w.getHeightmapPos(Heightmap.Types.WORLD_SURFACE_WG,origin.offset(x,0,z));
            if (Math.abs(p.getY()-origin.getY())>4 || !w.getBiome(p).is(DESERT)) continue;
            var below=p.below();
            var old=w.getBlockState(below);
            if (!old.is(BlockTags.SAND) && !old.is(Blocks.SANDSTONE) && !old.is(Blocks.COARSE_DIRT)) continue;
            if (!w.ensureCanWrite(below)) continue;
            w.setBlock(below,crust,2);
            placed++;
            int mound=(x-cx)*(x-cx)+(z-cz)*(z-cz);
            if (mound<=5 && w.isEmptyBlock(p)) {
                w.setBlock(p,crust,2);
                if (mound<=1 && w.isEmptyBlock(p.above())) w.setBlock(p.above(),crust,2);
            }
        }
        if (placed>0) StripeCrown.margin(w,origin,rand);
        return placed>0;
    }
}
