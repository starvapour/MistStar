package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.shapes.*;

/** 第232、268章。整株仅花头占一格，茎根沿原水柱绘制。 */
final class DishBloom extends WaterlilyBlock implements EntityBlock {
    static final String ID="dish_bloom";
    static final int LIMIT=8,INTERVAL=4;
    static final BooleanProperty DIM=BooleanProperty.create("dim");
    static final IntegerProperty DEPTH=IntegerProperty.create("root_depth",1,LIMIT);
    private static final VoxelShape PICK=box(.9375,-1.9,.9375,15.0625,5,15.0625);

    DishBloom(){
        super(Properties.ofFullCopy(Blocks.LILY_PAD).noCollission().randomTicks().lightLevel(s->s.getValue(DIM)?7:0));
        registerDefaultState(defaultBlockState().setValue(DIM,false).setValue(DEPTH,1));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(DIM,DEPTH);}
    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new Anchor(p,s);}
    @Override protected RenderShape getRenderShape(BlockState s){return RenderShape.INVISIBLE;}
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext ctx){return PICK;}
    @Override protected VoxelShape getCollisionShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext ctx){return Shapes.empty();}

    static final class Anchor extends BlockEntity {
        Anchor(BlockPos p,BlockState s){super(Miststar.DISH_ROOT.get(),p,s);}
    }

    static boolean spaced(WorldGenLevel w,BlockPos p){
        for(var q:BlockPos.betweenClosed(p.offset(-5,0,-5),p.offset(5,0,5))){
            if(p.distSqr(q)>=36)continue;
            if(!w.hasChunkAt(q) || w.getBlockState(q).is(Shore.block(ID)))return false;
        }
        return true;
    }

    // 水深固定在移栽时，撤掉池底后新涌入的水不能让根系延长
    static int depth(LevelReader w,BlockPos p){
        if(w.isOutsideBuildHeight(p) || !w.hasChunkAt(p) || w instanceof Level l && l.dimension()==Cocoon.KEY)return 0;
        var cursor=p.mutable();
        for(int n=0;n<=LIMIT;n++){
            cursor.move(Direction.DOWN);
            if(w.isOutsideBuildHeight(cursor))return 0;
            var state=w.getBlockState(cursor);
            var fluid=state.getFluidState();
            if(state.is(Blocks.WATER) && fluid.isSource())continue;
            return n>0 && fluid.isEmpty() && state.isFaceSturdy(w,cursor,Direction.UP)?n:0;
        }
        return 0;
    }

    static BlockState planted(LevelReader w,BlockPos p){
        int depth=depth(w,p);
        return depth==0 || !w.isEmptyBlock(p)?null:Shore.block(ID).defaultBlockState().setValue(DEPTH,depth);
    }

    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p){return depth(w,p)==s.getValue(DEPTH);}
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx){return planted(ctx.getLevel(),ctx.getClickedPos());}

    @Override protected void onPlace(BlockState s,Level w,BlockPos p,BlockState old,boolean moving){
        if(!w.isClientSide && !old.is(this))w.scheduleTick(p,this,INTERVAL);
    }

    @Override protected void tick(BlockState s,ServerLevel w,BlockPos p,RandomSource random){
        // 仅处理当前花头，拆除、补植或卸载时不凭缓存销毁方块
        if(!w.hasChunkAt(p) || !w.getBlockState(p).equals(s))return;
        if(!s.canSurvive(w,p)){
            w.destroyBlock(p,true);
            return;
        }
        boolean dim=w.getMaxLocalRawBrightness(p)<9;
        if(dim!=s.getValue(DIM))w.setBlock(p,s.setValue(DIM,dim),UPDATE_CLIENTS);
        w.scheduleTick(p,this,INTERVAL);
    }

    @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource r){
        if(!w.getBlockTicks().hasScheduledTick(p,this))tick(s,w,p,r);
    }
}
