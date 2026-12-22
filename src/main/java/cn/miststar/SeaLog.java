package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.util.StringRepresentable;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

final class SeaLog extends RotatedPillarBlock implements SimpleWaterloggedBlock {
    enum Section implements StringRepresentable {
        STEM, ROOT, CROWN;
        public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    static final EnumProperty<Section> SECTION = EnumProperty.create("section", Section.class);
    private static final VoxelShape CROWN = Shapes.or(box(2,0,2,14,6,14), box(4,6,4,12,15,12));
    private static final VoxelShape ROOT = Shapes.or(box(0,0,0,16,4,16), box(2,4,2,14,16,14));
    private static final BooleanProperty WET = BlockStateProperties.WATERLOGGED;
    private static final VoxelShape X = box(0,2,2,16,14,14);
    private static final VoxelShape Y = box(2,0,2,14,16,14);
    private static final VoxelShape Z = box(2,2,0,14,14,16);

    SeaLog(Properties properties) {
        super(properties.noOcclusion());
        registerDefaultState(defaultBlockState().setValue(WET, false).setValue(SECTION, Section.STEM));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(WET, SECTION);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return super.getStateForPlacement(context).setValue(WET,
                context.getLevel().getFluidState(context.getClickedPos()).getType() == Fluids.WATER);
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(WET) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbor, LevelAccessor level,
                                     BlockPos pos, BlockPos other) {
        if (state.getValue(WET)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        return super.updateShape(state, side, neighbor, level, pos, other);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(SECTION) != Section.ROOT || !state.getValue(WET)) return;
        var center = pos.above(3);
        if (!level.hasNearbyAlivePlayer(center.getX(), center.getY(), center.getZ(), 32)) {
            level.scheduleTick(pos, this, 200);
            return;
        }
        if (level.getBlockState(center).is(this)) Flamefish.gather(level, center, false);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        super.onRemove(state, level, pos, next, moving);
        if (!(level instanceof ServerLevel server) || next.is(this)) return;
        SeaPart.breakSac(server, pos.above());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(AXIS)) {
            case X -> X;
            case Y -> switch (state.getValue(SECTION)) {
                case CROWN -> CROWN;
                case ROOT -> ROOT;
                case STEM -> Y;
            };
            case Z -> Z;
        };
    }
}
