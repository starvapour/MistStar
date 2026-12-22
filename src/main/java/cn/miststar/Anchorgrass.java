package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.BlockGetter;
import java.util.function.Supplier;

/** Ch. 180. Flexible upper stalk. The rooted column, kelp growth and fluid remain vanilla. */
final class Anchorgrass extends KelpBlock {
    static final IntegerProperty LEAN=IntegerProperty.create("lean",0,4);
    private final Supplier<Block> stem;

    Anchorgrass(Supplier<Block> stem) {
        super(Properties.ofFullCopy(Blocks.KELP));
        this.stem=stem;
        registerDefaultState(defaultBlockState().setValue(LEAN,0));
    }
    @Override protected Block getBodyBlock() { return stem.get(); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(LEAN);
    }
    private static final VoxelShape LOWER=box(5.75,0,5.75,10.25,5.5,10.25);
    private static final VoxelShape[] PROFILES={
            Shapes.or(LOWER,box(5.75,5,5.75,10.25,14,10.25),box(.9,13,4,15.1,15.2,12.4)),
            Shapes.or(LOWER,box(5.75,4,2,10.25,14,8.75),box(.9,13,.3,15.1,15.2,8.6)),
            Shapes.or(LOWER,box(7.25,4,5.75,14,14,10.25),box(7.4,13,.9,15.7,15.2,15.1)),
            Shapes.or(LOWER,box(5.75,4,7.25,10.25,14,14),box(.9,13,7.4,15.1,15.2,15.7)),
            Shapes.or(LOWER,box(2,4,5.75,8.75,14,10.25),box(.3,13,.9,8.6,15.2,15.1))
    };
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext ctx) {
        return PROFILES[state.getValue(LEAN)];
    }
    static int tilt(double dx,double dz) {
        if (dx*dx+dz*dz<.0001) return 0;
        return Math.abs(dx)>Math.abs(dz)?(dx>0?2:4):(dz>0?3:1);
    }
    @Override protected void onPlace(BlockState state,Level level,BlockPos pos,BlockState old,boolean moving) {
        super.onPlace(state,level,pos,old,moving);
        if (!level.isClientSide && !old.is(this)) level.scheduleTick(pos,this,1);
    }
    @Override protected BlockState updateShape(BlockState state,Direction side,BlockState other,
            LevelAccessor w,BlockPos pos,BlockPos offset) {
        var next=super.updateShape(state,side,other,w,pos,offset);
        if (next.is(this) && !w.isClientSide() && side.getAxis().isHorizontal()) w.scheduleTick(pos,this,1);
        return next;
    }
    @Override protected void tick(BlockState state,ServerLevel w,BlockPos p,RandomSource rng) {
        super.tick(state,w,p,rng);
        if (w.getBlockState(p)!=state || !w.hasChunksAt(p.offset(-1,0,-1),p.offset(1,0,1))) return;
        var flow=state.getFluidState().getFlow(w,p);
        int lean=tilt(flow.x,flow.z);
        if (lean!=state.getValue(LEAN)) w.setBlock(p,state.setValue(LEAN,lean),Block.UPDATE_CLIENTS);
    }
}
