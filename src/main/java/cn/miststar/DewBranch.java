package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.*;

final class DewBranch extends Block {
    static final String ID="dawn_mist_dew_leaf_branch";
    private static final BooleanProperty WET=BooleanProperty.create("wet");
    private static final VoxelShape BASE=box(2,0,3,10,2,11);
    private static final VoxelShape SHAPE=Shapes.or(BASE,box(4,1,6,8,13,10),box(0,7,4,15,14,13));

    DewBranch() {
        super(Properties.ofFullCopy(Blocks.OAK_PLANKS).strength(.5f).noOcclusion());
        registerDefaultState(defaultBlockState().setValue(WET,false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(WET); }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) { return SHAPE; }
    @Override protected VoxelShape getCollisionShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) { return BASE; }
    @Override protected boolean hasAnalogOutputSignal(BlockState s) { return true; }
    @Override protected int getAnalogOutputSignal(BlockState s,Level w,BlockPos p) { return s.getValue(WET)?15:0; }

    // 只读采露时间，不搜索树冠，也不参与晨雾强度计算
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(WET,DawnFog.time(ctx.getLevel().getDayTime())>0);
    }

    @Override protected void onPlace(BlockState s,Level w,BlockPos p,BlockState old,boolean moving) {
        if (!w.isClientSide && !old.is(this)) w.scheduleTick(p,this,20);
    }

    @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
        boolean wet=DawnFog.time(w.getDayTime())>0;
        if (wet!=s.getValue(WET)) w.setBlockAndUpdate(p,s.setValue(WET,wet));
        w.scheduleTick(p,this,20);
    }
}
