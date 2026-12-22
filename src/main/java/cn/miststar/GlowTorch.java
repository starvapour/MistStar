package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

final class GlowTorch extends SeaPart {
    static final DirectionProperty SUPPORT = BlockStateProperties.FACING_HOPPER;
    private static final VoxelShape STANDING = box(5,0,5,11,13,11);
    private static final VoxelShape NORTH = box(5,2,0,11,15,8);
    private static final VoxelShape SOUTH = box(5,2,8,11,15,16);
    private static final VoxelShape WEST = box(0,2,5,8,15,11);
    private static final VoxelShape EAST = box(8,2,5,16,15,11);

    GlowTorch() {
        super(Properties.of().noCollission().instabreak().sound(SoundType.WOOD).lightLevel(state -> 14));
        registerDefaultState(defaultBlockState().setValue(SUPPORT, Direction.DOWN)
                .setValue(BlockStateProperties.WATERLOGGED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(SUPPORT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = super.getStateForPlacement(context);
        for (var direction : context.getNearestLookingDirections()) {
            if (direction == Direction.UP) continue;
            var candidate = state.setValue(SUPPORT, direction);
            if (candidate.canSurvive(context.getLevel(), context.getClickedPos())) return candidate;
        }
        return null;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        var side = state.getValue(SUPPORT);
        var anchor = pos.relative(side);
        return side == Direction.DOWN ? Block.canSupportCenter(level, anchor, Direction.UP)
                : level.getBlockState(anchor).isFaceSturdy(level, anchor, side.getOpposite());
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbor, LevelAccessor level,
                                     BlockPos pos, BlockPos other) {
        if (side == state.getValue(SUPPORT) && !state.canSurvive(level, pos)) return Blocks.AIR.defaultBlockState();
        return super.updateShape(state, side, neighbor, level, pos, other);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(SUPPORT)) {
            case NORTH -> NORTH;
            case SOUTH -> SOUTH;
            case EAST -> EAST;
            case WEST -> WEST;
            default -> STANDING;
        };
    }
}
