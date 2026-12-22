package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.*;

final class CompassDial extends Block {
    static final int SPIN=32, IDLE=33;
    static final IntegerProperty BEARING=IntegerProperty.create("bearing",0,IDLE);
    static final DirectionProperty FACING=DirectionProperty.create("facing",d->d!=Direction.DOWN);
    private static final double LO=6.25, HI=9.75, H=4.1/4;
    private static final VoxelShape FLOOR=box(LO,0,LO,HI,H,HI);
    private static final VoxelShape NORTH=box(LO,LO,16-H,HI,HI,16);
    private static final VoxelShape SOUTH=box(LO,LO,0,HI,HI,H);
    private static final VoxelShape WEST=box(16-H,LO,LO,16,HI,HI);
    private static final VoxelShape EAST=box(0,LO,LO,H,HI,HI);

    CompassDial() {
        super(Properties.of().strength(.7f).sound(SoundType.COPPER).noOcclusion());
        registerDefaultState(defaultBlockState().setValue(FACING,Direction.UP).setValue(BEARING,IDLE));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(BEARING,FACING);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var face=context.getClickedFace();
        if (face==Direction.DOWN) return null;
        int frame=BiomeCompass.dialFrame(context.getItemInHand(),context.getLevel(),context.getPlayer(),face==Direction.UP);
        var state=defaultBlockState().setValue(FACING,face).setValue(BEARING,frame);
        return state.canSurvive(context.getLevel(),context.getClickedPos())?state:null;
    }

    @Override protected boolean canSurvive(BlockState s,LevelReader level,BlockPos pos) {
        var face=s.getValue(FACING);
        return Block.canSupportCenter(level,pos.relative(face.getOpposite()),face);
    }

    @Override protected BlockState updateShape(BlockState s,Direction side,BlockState other,LevelAccessor level,BlockPos pos,BlockPos neighbor) {
        return side==s.getValue(FACING).getOpposite() && !s.canSurvive(level,pos)
                ?Blocks.AIR.defaultBlockState():super.updateShape(s,side,other,level,pos,neighbor);
    }

    @Override protected BlockState rotate(BlockState state,Rotation rotation) {
        var face=state.getValue(FACING);
        int frame=state.getValue(BEARING);
        if (face!=Direction.UP) return state.setValue(FACING,rotation.rotate(face));
        return frame<SPIN?state.setValue(BEARING,rotation.rotate(frame,32)):state;
    }

    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case NORTH -> NORTH;
            case SOUTH -> SOUTH;
            case EAST -> EAST;
            case WEST -> WEST;
            default -> FLOOR;
        };
    }
}
