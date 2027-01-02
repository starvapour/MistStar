package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.shapes.*;

final class CliffSeedling extends Block {
    static final String ID="cliff_crack_seedling", SAMPLE="sea_cliff_sprout";
    static final DirectionProperty FACE=BlockStateProperties.HORIZONTAL_FACING;
    static void register() {
        Shore.parts.put(ID,Miststar.BLOCKS.register(ID,CliffSeedling::new));
        Wildlife.item(SAMPLE,()->new BlockItem(Shore.block(ID),new Item.Properties()));
        Miststar.FEATURES.register(ID,()->new Shore(ID));
    }
    CliffSeedling() {
        super(Properties.ofFullCopy(Blocks.FERN).offsetType(OffsetType.NONE).noOcclusion());
        registerDefaultState(defaultBlockState().setValue(FACE,Direction.EAST));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FACE); }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        return switch(s.getValue(FACE)) {
            case EAST -> box(0,7,5,13,13,11);
            case WEST -> box(3,7,5,16,13,11);
            case SOUTH -> box(5,7,0,11,13,13);
            default -> box(5,7,3,11,13,16);
        };
    }
    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
        var face=s.getValue(FACE);
        var wall=p.relative(face.getOpposite());
        var rock=w.getBlockState(wall);
        return (rock.is(BlockTags.BASE_STONE_OVERWORLD) || rock.is(Blocks.SANDSTONE) || rock.is(Blocks.BASALT))
                && rock.isFaceSturdy(w,wall,face);
    }
    @Override protected BlockState updateShape(BlockState s,Direction d,BlockState other,LevelAccessor w,BlockPos p,BlockPos neighbour) {
        return d==s.getValue(FACE).getOpposite() && !s.canSurvive(w,p)?Blocks.AIR.defaultBlockState():s;
    }
    static BlockState sprout(LevelReader w,BlockPos p,Direction face) {
        if (face.getAxis().isVertical() || !w.isEmptyBlock(p)) return null;
        var bud=Shore.block(ID).defaultBlockState().setValue(FACE,face);
        return bud.canSurvive(w,p)?bud:null;
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return sprout(ctx.getLevel(),ctx.getClickedPos(),ctx.getClickedFace());
    }
    static boolean patch(WorldGenLevel w,BlockPos top) {
        int sea=w.getSeaLevel();
        if (top.getY()<=sea || top.getY()>sea+32) return false;
        for (var face:Direction.Plane.HORIZONTAL) {
            var outside=top.relative(face);
            for (int y=top.getY()-1;y>=Math.max(sea,top.getY()-10);y--) {
                var p=outside.atY(y);
                if (!w.isEmptyBlock(p.below())) continue;
                var bud=sprout(w,p,face);
                if (bud==null || !bud.canSurvive(w,p.below())) continue;
                boolean placed=w.setBlock(p,bud,2);
                for (int i=1;i<=3 && y+i<top.getY();i++) {
                    var q=p.above(i);
                    if (sprout(w,q,face)!=null && w.getRandom().nextBoolean()) placed|=w.setBlock(q,bud,2);
                }
                return placed;
            }
        }
        return false;
    }
}
