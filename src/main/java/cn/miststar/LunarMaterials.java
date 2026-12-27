package cn.miststar;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;

final class LunarMaterials {
    private LunarMaterials() {}

    static final List<String> NATURAL = List.of("comet_ice", "flow_crust", "vent_tuff");
    static final List<String> BUILDING = List.of("dome_rib", "landing_shoe", "lander_panel", "kiln_tile",
            "radiator_fin", "module_hull", "vent_collar", "service_paver", "spire_cladding");
    private static final Map<String, Supplier<Block>> BLOCKS = new HashMap<>();

    static Block block(String id) { return BLOCKS.get(id).get(); }

    private static void add(String id, Supplier<Block> factory) {
        var block = Miststar.BLOCKS.register(id, factory);
        BLOCKS.put(id, block);
        Wildlife.item(id, () -> new BlockItem(block.get(), new Item.Properties()));
    }

    static void register() {
        add("comet_ice", () -> new Block(Properties.ofFullCopy(Blocks.PACKED_ICE)));
        add("flow_crust", () -> new Block(Properties.ofFullCopy(Blocks.SMOOTH_BASALT).requiresCorrectToolForDrops()));
        add("vent_tuff", () -> new Block(Properties.ofFullCopy(Blocks.TUFF).mapColor(MapColor.COLOR_GRAY).requiresCorrectToolForDrops()));
        add("dome_rib", () -> new RotatedPillarBlock(Properties.ofFullCopy(Blocks.IRON_BLOCK)));
        add("landing_shoe", () -> new Mount(true));
        add("lander_panel", () -> new Block(Properties.ofFullCopy(Blocks.IRON_BLOCK).mapColor(MapColor.SNOW)));
        add("kiln_tile", () -> new Block(Properties.ofFullCopy(Blocks.BRICKS).mapColor(MapColor.TERRACOTTA_ORANGE)));
        add("radiator_fin", () -> new Mount(false));
        add("module_hull", Hull::new);
        add("vent_collar", Collar::new);
        add("service_paver", () -> new Block(Properties.ofFullCopy(Blocks.POLISHED_TUFF)));
        add("spire_cladding", () -> new Block(Properties.ofFullCopy(Blocks.IRON_BLOCK)));
    }

    private static final class Hull extends Block {
        Hull() {
            super(Properties.ofFullCopy(Blocks.DEEPSLATE_TILES).mapColor(MapColor.COLOR_BLACK)
                    .lightLevel(state -> state.getValue(LIT) ? 6 : 0));
            registerDefaultState(defaultBlockState().setValue(LIT, false));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(LIT);
        }
    }

    // 支脚转轴和鳍片均沿中线对称，只需在放置时选取两个轴向的预计算轮廓
    private static final class Mount extends Block {
        private final boolean foot;
        private final VoxelShape north, east;

        Mount(boolean foot) {
            super(Properties.ofFullCopy(foot ? Blocks.IRON_BLOCK : Blocks.CUT_COPPER).noOcclusion());
            this.foot = foot;
            north = foot ? Shapes.or(
                    box(1,0,1,15,1,15), box(2,1,2,14,3,14), box(3,3,3,13,4,13),
                    box(4,4,5,12,5,11), box(4,5,5,6,10,11), box(10,5,5,12,10,11),
                    box(3,7,6,13,9,10), box(4,10,6,12,11,10), box(6,5,6,10,16,10))
                    : Shapes.or(box(0,0,0,16,3,16), box(1,3,1,15,5,15),
                    box(1,5,3,3,11,13), box(5,5,1,7,14,15), box(9,5,1,11,14,15),
                    box(13,5,3,15,11,13), box(3,5,6,13,7,10));
            VoxelShape rotated = Shapes.empty();
            for (var part : north.toAabbs()) {
                var box = Shapes.create(1 - part.maxZ, part.minY, part.minX, 1 - part.minZ, part.maxY, part.maxX);
                rotated = Shapes.joinUnoptimized(rotated, box, BooleanOp.OR);
            }
            east = rotated.optimize();
            registerDefaultState(defaultBlockState().setValue(HORIZONTAL_FACING, Direction.NORTH));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(HORIZONTAL_FACING);
        }

        @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(HORIZONTAL_FACING, context.getHorizontalDirection().getOpposite());
        }

        @Override protected BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(HORIZONTAL_FACING, rotation.rotate(state.getValue(HORIZONTAL_FACING)));
        }

        @Override protected BlockState mirror(BlockState state, Mirror mirror) {
            return rotate(state, mirror.getRotation(state.getValue(HORIZONTAL_FACING)));
        }

        @Override protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            return !foot || Block.canSupportCenter(level, pos.below(), Direction.UP);
        }

        @Override protected BlockState updateShape(BlockState state, Direction side, BlockState neighbor,
                                                    LevelAccessor level, BlockPos pos, BlockPos next) {
            if (side == Direction.DOWN && !state.canSurvive(level, pos)) return Blocks.AIR.defaultBlockState();
            return super.updateShape(state, side, neighbor, level, pos, next);
        }

        @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return state.getValue(HORIZONTAL_FACING).getAxis() == Direction.Axis.X ? east : north;
        }
    }

    private static final class Collar extends Block {
        private static final VoxelShape BODY = Shapes.or(
                box(0,0,0,16,3,16), box(1,3,1,15,5,15), box(2,5,2,14,9,14), box(1,9,1,15,10,15),
                box(0,5,0,2,9,2), box(14,5,0,16,9,2), box(0,5,14,2,9,16), box(14,5,14,16,9,16));
        private static final VoxelShape RING = Shapes.join(BODY, box(4,0,4,12,10,12), BooleanOp.ONLY_FIRST);

        Collar() { super(Properties.ofFullCopy(Blocks.POLISHED_TUFF).noOcclusion()); }

        @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return RING;
        }

        // 准星可穿过气孔，脚下按井盖承重，防止窄小生物落井
        @Override protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return BODY;
        }
    }
}
