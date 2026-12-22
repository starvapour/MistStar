package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

final class HydrothermalVent extends Feature<NoneFeatureConfiguration> {
    static final String ID="hydrothermal_vent";
    private static final int DEPTH=12;
    HydrothermalVent() { super(NoneFeatureConfiguration.CODEC); }

    private static boolean natural(BlockState bed) {
        return bed.is(Blocks.GRAVEL) || bed.is(Blocks.CLAY) || bed.is(Blocks.STONE)
                || bed.is(Blocks.ANDESITE) || bed.is(Blocks.DIORITE) || bed.is(Blocks.GRANITE)
                || bed.is(Blocks.DEEPSLATE) || bed.is(Blocks.TUFF);
    }
    private static boolean source(BlockState s) {
        return s.is(Blocks.WATER) && s.getFluidState().isSource();
    }
    static boolean interior(BlockPos p) {
        int x=p.getX()&15,z=p.getZ()&15;
        return x>=4 && x<=11 && z>=4 && z<=11;
    }
    static Heightmap.Types floor(LevelAccessor w) {
        return w instanceof ServerLevel?Heightmap.Types.OCEAN_FLOOR:Heightmap.Types.OCEAN_FLOOR_WG;
    }
    private static boolean open(LevelAccessor w,BlockPos p) {
        var surface=w instanceof ServerLevel?Heightmap.Types.WORLD_SURFACE:Heightmap.Types.WORLD_SURFACE_WG;
        int top=w.getHeight(surface,p.getX(),p.getZ());
        if (top-p.getY()-1<DEPTH || w.getHeight(floor(w),p.getX(),p.getZ())!=p.getY()+1) return false;
        // 生成阶段还未计算光照，沿水柱逐格确认没有洞顶或夹层
        var cursor=p.mutable();
        for (int y=p.getY()+1;y<top;y++)
            if (!source(w.getBlockState(cursor.setY(y)))) return false;
        return true;
    }
    private static BlockState spoke(Direction side) {
        return Blocks.BASALT.defaultBlockState().setValue(RotatedPillarBlock.AXIS,side.getAxis());
    }
    static boolean active(LevelAccessor w,BlockPos p) {
        if (!interior(p) || !w.hasChunkAt(p) || !w.getBlockState(p).is(Blocks.SMOOTH_BASALT)) return false;
        for (var side:Direction.Plane.HORIZONTAL)
            if (w.getBlockState(p.relative(side))!=spoke(side)) return false;
        return w.getBiome(p.above()).is(DrapeWorm.ABYSS) && open(w,p);
    }
    static boolean fits(WorldGenLevel w,BlockPos p) {
        if (!interior(p) || !w.hasChunkAt(p) || !w.getBiome(p.above()).is(DrapeWorm.ABYSS) || !open(w,p)
                || AbyssBed.poor(w,p.above())) return false;
        // 十字中心保持齐平，外围允许一格起伏，砂地和已有水下资源整体避让
        for (int x=-2;x<=2;x++) for (int z=-2;z<=2;z++) {
            var q=p.offset(x,0,z);
            boolean footprint=Math.abs(x)+Math.abs(z)<=1;
            if (footprint && (!w.ensureCanWrite(q) || !w.getBiome(q.above()).is(DrapeWorm.ABYSS))) return false;
            var bed=w.getHeightmapPos(floor(w),q).below();
            if (Math.abs(bed.getY()-p.getY())>(footprint?0:1)) return false;
            if (!natural(w.getBlockState(bed)) || !natural(w.getBlockState(bed.below()))) return false;
            for (int dy=1;dy<=5;dy++)
                if (!source(w.getBlockState(bed.above(dy)))) return false;
        }
        return true;
    }
    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var w=context.level();
        var origin=context.origin();
        var chunk=new ChunkPos(origin);
        var map=floor(w);
        // 检查区块内部所有可用中心，同一区块重复装饰只保留一个泉口
        for (int x=4;x<=11;x++) for (int z=4;z<=11;z++) {
            var column=chunk.getBlockAt(x,0,z);
            if (w.getBlockState(w.getHeightmapPos(map,column).below()).is(Blocks.SMOOTH_BASALT)) return false;
        }
        var r=context.random();
        for (int i=0;i<5;i++) {
            int x=i==0?4+((origin.getX()-4)&7):4+r.nextInt(8);
            int z=i==0?4+((origin.getZ()-4)&7):4+r.nextInt(8);
            var p=w.getHeightmapPos(map,chunk.getBlockAt(x,0,z)).below();
            if (!fits(w,p)) continue;
            for (var side:Direction.Plane.HORIZONTAL) w.setBlock(p.relative(side),spoke(side),2);
            return w.setBlock(p,Blocks.SMOOTH_BASALT.defaultBlockState(),2);
        }
        return false;
    }
}
