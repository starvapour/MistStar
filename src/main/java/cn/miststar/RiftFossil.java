package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

final class RiftFossil extends Block implements SimpleWaterloggedBlock {
    static final String ID="flamefish_rift_fossil";
    static final DirectionProperty FACE=BlockStateProperties.HORIZONTAL_FACING;
    static final BooleanProperty WET=BlockStateProperties.WATERLOGGED;
    private static final VoxelShape[] SHAPES={
        box(1.25,0,0,14.75,13,4.75),box(11.25,0,1.25,16,13,14.75),
        box(1.25,0,11.25,14.75,13,16),box(0,0,1.25,4.75,13,14.75)
    };

    static final String COLONY="luminous_colony_fossil_exhibit";
    private static final VoxelShape[] ROCK=rockShapes();
    private final boolean floor;

    private static VoxelShape[] rockShapes() {
        // 方块模型朝南，岩肩和晶面随四个朝向旋转
        var shapes=new VoxelShape[4];
        shapes[0]=Shapes.or(box(3.5,0,4.5,13,1.5,13.5),box(2.5,1.5,3,13.5,8,14.5),
                box(3.5,8,4.5,12.5,10.5,12.5),box(4,10.5,8,11.5,12,11.5));
        for (int i=1;i<4;i++) {
            var turned=Shapes.empty();
            for (var b:shapes[i-1].toAabbs())
                turned=Shapes.or(turned,Shapes.box(1-b.maxZ,b.minY,b.minX,1-b.minZ,b.maxY,b.maxX));
            shapes[i]=turned;
        }
        return shapes;
    }

    private static Properties properties(boolean floor) {
        var rock=Properties.of().strength(1.2f).sound(SoundType.STONE).noOcclusion();
        return floor?rock:rock.noCollission();
    }

    RiftFossil() { this(false); }

    RiftFossil(boolean floor) {
        super(properties(floor));
        this.floor=floor;
        registerDefaultState(defaultBlockState().setValue(FACE,Direction.NORTH).setValue(WET,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) { builder.add(FACE,WET); }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        return (floor?ROCK:SHAPES)[s.getValue(FACE).get2DDataValue()];
    }
    @Override protected boolean canSurvive(BlockState state,LevelReader level,BlockPos pos) {
        var face=floor?Direction.UP:state.getValue(FACE);
        var wall=pos.relative(face.getOpposite());
        return level.getBlockState(wall).isFaceSturdy(level,wall,face);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var face=context.getClickedFace();
        if (floor) face=context.getHorizontalDirection().getOpposite();
        else if (face.getAxis().isVertical()) return null;
        return defaultBlockState().setValue(FACE,face).setValue(WET,context.getLevel().isWaterAt(context.getClickedPos()));
    }
    @Override protected FluidState getFluidState(BlockState state) {
        return state.getValue(WET)?Fluids.WATER.getSource(false):super.getFluidState(state);
    }
    @Override protected BlockState updateShape(BlockState state,Direction dir,BlockState other,LevelAccessor level,BlockPos pos,BlockPos neighbor) {
        if (state.getValue(WET)) level.scheduleTick(pos,Fluids.WATER,Fluids.WATER.getTickDelay(level));
        // 返回空气使原版走破坏流程，由旧状态的流体还原水源并只掉落一次
        if (dir==(floor?Direction.DOWN:state.getValue(FACE).getOpposite()) && !state.canSurvive(level,pos)) return Blocks.AIR.defaultBlockState();
        return state;
    }

    // 断面上的晶粒是残骸，落在深海底部，不参与活菌扩散
    static boolean settle(LevelAccessor level,BlockPos pos,Direction face) {
        if (pos.getY()>level.getSeaLevel()-18 || !level.getBlockState(pos).is(Blocks.WATER)
                || !level.getFluidState(pos).isSource()) return false;
        var bed=level.getBlockState(pos.below());
        if (!bed.is(BlockTags.BASE_STONE_OVERWORLD) && !bed.is(Blocks.GRAVEL) && !bed.is(BlockTags.SAND)
                && !bed.is(Blocks.CLAY)) return false;
        var state=Shore.block(COLONY).defaultBlockState().setValue(FACE,face).setValue(WET,true);
        return state.canSurvive(level,pos) && level.setBlock(pos,state,2);
    }

    // 从深海海床向上检查岩壁，不替换基岩或水下生物
    static boolean attach(LevelAccessor level,BlockPos origin) {
        if (origin.getY()>level.getSeaLevel()-18) return false;
        for (int i=0;i<4;i++) {
            var pos=origin.above(i);
            if (!level.getBlockState(pos).is(Blocks.WATER) || !level.getFluidState(pos).isSource()) continue;
            for (var dir:Direction.Plane.HORIZONTAL) {
                var wall=pos.relative(dir);
                if (!level.getBlockState(wall).is(BlockTags.BASE_STONE_OVERWORLD)) continue;
                var state=Shore.block(ID).defaultBlockState().setValue(FACE,dir.getOpposite()).setValue(WET,true);
                if (state.canSurvive(level,pos)) return level.setBlock(pos,state,2);
            }
        }
        return false;
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState s,Level w,BlockPos p,Player player,InteractionHand hand,BlockHitResult hit) {
        if (!stack.is(Items.BRUSH)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!player.mayBuild() || !w.mayInteract(player,p) || player.isSpectator()) return ItemInteractionResult.FAIL;
        if (w instanceof ServerLevel server && server.removeBlock(p,false)) {
            stack.hurtAndBreak(1,player,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
            player.getInventory().placeItemBackInInventory(new ItemStack(this));
            server.playSound(null,p,SoundEvents.BRUSH_GRAVEL,SoundSource.BLOCKS,.8f,1);
            Wildlife.award(player,floor?"stone_sparks":"ancient_net");
        }
        return ItemInteractionResult.sidedSuccess(w.isClientSide);
    }
}
