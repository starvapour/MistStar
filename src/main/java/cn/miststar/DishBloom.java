package cn.miststar;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.phys.shapes.*;

/** 第232、268章。整株仅花头占一格，茎根沿原水柱绘制。 */
final class DishBloom extends WaterlilyBlock implements EntityBlock {
    static final String ID="dish_bloom";
    static final int LIMIT=8,INTERVAL=4,BRIGHTNESS=LightEngine.MAX_LEVEL;
    private static final int THRESHOLD=9;
    static final BooleanProperty DIM=BooleanProperty.create("dim");
    static final IntegerProperty DEPTH=IntegerProperty.create("root_depth",1,LIMIT);
    private static final VoxelShape PICK=box(.9375,-1.9,.9375,15.0625,5,15.0625);

    DishBloom(){
        super(Properties.ofFullCopy(Blocks.LILY_PAD).noCollission().randomTicks().lightLevel(s->s.getValue(DIM)?BRIGHTNESS:0));
        registerDefaultState(defaultBlockState().setValue(DIM,false).setValue(DEPTH,1));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(DIM,DEPTH);}
    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new Anchor(p,s);}
    @Override protected RenderShape getRenderShape(BlockState s){return RenderShape.INVISIBLE;}
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext ctx){return PICK;}
    @Override protected VoxelShape getCollisionShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext ctx){return Shapes.empty();}

    static final class Anchor extends BlockEntity {
        Anchor(BlockPos p,BlockState s){super(Miststar.DISH_ROOT.get(),p,s);}

        @Override public void onLoad(){
            super.onLoad();
            if(level instanceof ServerLevel w){
                if(getBlockState().getValue(DIM))w.getChunkSource().getLightEngine().checkBlock(worldPosition);
                if(!w.getBlockTicks().hasScheduledTick(worldPosition,getBlockState().getBlock()))
                    w.scheduleTick(worldPosition,getBlockState().getBlock(),INTERVAL);
            }
        }
    }

    static boolean dim(Level w,BlockPos p){
        if(w.getBrightness(LightLayer.SKY,p)-w.getSkyDarken()>=THRESHOLD)return false;
        return w.getBrightness(LightLayer.BLOCK,p)<THRESHOLD || !LIGHT.get().external(w,p);
    }

    private static final ThreadLocal<LightCheck> LIGHT=ThreadLocal.withInitial(LightCheck::new);
    private static final class LightCheck {
        private static final Direction[] SIDES=Direction.values();
        private final LongArrayList queue=new LongArrayList();
        private final Long2IntOpenHashMap required=new Long2IntOpenHashMap();
        private final BlockPos.MutableBlockPos pos=new BlockPos.MutableBlockPos(),next=new BlockPos.MutableBlockPos();

        // 从花处沿实际透光面反查至多六格，忽略自身和其他花的光，避免花簇反复明灭
        boolean external(Level w,BlockPos p){
            queue.clear();
            required.clear();
            queue.add(p.asLong());
            required.put(p.asLong(),THRESHOLD);
            for(int i=0;i<queue.size();i++){
                long key=queue.getLong(i);
                pos.set(key);
                var here=w.getBlockState(pos);
                int need=required.get(key)+Math.max(1,here.getLightBlock(w,pos));
                if(need>LightEngine.MAX_LEVEL)continue;
                for(var side:SIDES){
                    next.setWithOffset(pos,side);
                    long other=next.asLong();
                    int seen=required.get(other);
                    if(seen!=0 && seen<=need || !w.hasChunkAt(next) || w.getBrightness(LightLayer.BLOCK,next)<need)continue;
                    var s=w.getBlockState(next);
                    if(LightEngine.getLightBlockInto(w,s,next,here,pos,side.getOpposite(),need)>LightEngine.MAX_LEVEL)continue;
                    if(!(s.getBlock() instanceof DishBloom || s.getBlock() instanceof DishBasin) && s.getLightEmission(w,next)>=need)return true;
                    required.put(other,need);
                    if(need<LightEngine.MAX_LEVEL)queue.add(other);
                }
            }
            return false;
        }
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
        boolean dim=dim(w,p);
        if(dim!=s.getValue(DIM))w.setBlock(p,s.setValue(DIM,dim),UPDATE_CLIENTS);
        w.scheduleTick(p,this,INTERVAL);
    }

    @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource r){
        if(!w.getBlockTicks().hasScheduledTick(p,this))tick(s,w,p,r);
    }
}
