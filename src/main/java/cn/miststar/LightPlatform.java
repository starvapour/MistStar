package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.shapes.*;

final class LightPlatform extends Block {
    static final String ID="light_platform", SHELL=ID+"_shell_fragment";
    private static final VoxelShape CAP=Shapes.or(box(0,11.25,0,16,12.8,16),
            box(1,11,2,15,11.25,14),box(3,10.75,4,13,11,12));
    private static final VoxelShape PLANT=Shapes.or(CAP,box(3.5,0,6.5,6.5,5,9),box(5.5,5,6.5,9,11,9));
    LightPlatform() {
        super(Properties.of().strength(1.5f,5).sound(SoundType.AMETHYST).noOcclusion());
    }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        return PLANT;
    }
    @Override protected VoxelShape getCollisionShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        return c instanceof EntityCollisionContext hit && hit.getEntity() instanceof EmberMouse ? CAP : PLANT;
    }
    @Override protected boolean skipRendering(BlockState s,BlockState neighbor,Direction side) {
        return side.getAxis().isHorizontal() && neighbor.is(this) || super.skipRendering(s,neighbor,side);
    }
    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
        var soil=p.below();
        return w.getBlockState(soil).isFaceSturdy(w,soil,Direction.UP);
    }
    @Override protected BlockState updateShape(BlockState s,Direction dir,BlockState other,LevelAccessor w,BlockPos p,BlockPos q) {
        return dir==Direction.DOWN && !s.canSurvive(w,p)?Blocks.AIR.defaultBlockState():s;
    }
    static boolean patch(WorldGenLevel w,BlockPos p,RandomSource random) {
        var plant=Shore.block(ID).defaultBlockState();
        boolean placed=false;
        for (int x=-2;x<=2;x++) for (int z=-2;z<=2;z++) {
            if (x*x+z*z>5 || (x*x+z*z>1 && random.nextBoolean())) continue;
            var at=p.offset(x,0,z);
            if (!w.ensureCanWrite(at) || !w.getBiome(at).is(PlanetEcology.NUCLEAR_WASTELAND) || !w.isEmptyBlock(at)
                    || !plant.canSurvive(w,at) || !w.getFluidState(at.below()).isEmpty()) continue;
            placed|=w.setBlock(at,plant,2);
        }
        return placed;
    }
}
