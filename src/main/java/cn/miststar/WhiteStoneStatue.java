package cn.miststar;

import com.google.gson.Gson;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

final class WhiteStoneStatue extends Block {
    static final String PRAYER="white_stone_prayer", DESCENT="white_stone_descent", VANGUARD="white_stone_vanguard";
    private static final String[] IDS={PRAYER,DESCENT,VANGUARD};
    static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    static final IntegerProperty PART=IntegerProperty.create("part",0,6);
    private final VoxelShape[][] shapes=new VoxelShape[7][];

    static void register() {
        for (String id:IDS) Shore.parts.put(id,Miststar.BLOCKS.register(id,()->new WhiteStoneStatue(id)));
    }

    private WhiteStoneStatue(String id) {
        super(Properties.ofFullCopy(Blocks.POLISHED_DIORITE).noOcclusion().pushReaction(PushReaction.BLOCK));
        registerDefaultState(defaultBlockState().setValue(FACING,Direction.NORTH).setValue(PART,0));
        // 碰撞与选取同用雕像分格时导出的实心轮廓
        try (var in=WhiteStoneStatue.class.getResourceAsStream("/assets/miststar/assembly/"+id+".json");
             var reader=new InputStreamReader(in,StandardCharsets.UTF_8)) {
            var boxes=new Gson().fromJson(reader,int[][][].class);
            for (int i=0;i<shapes.length;i++) shapes[i]=CellShapes.rotations(id,boxes[i]);
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FACING,PART); }
    @Override protected BlockState rotate(BlockState s,Rotation r) { return s.setValue(FACING,r.rotate(s.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState s,Mirror m) {
        int i=s.getValue(PART);
        int reflected=switch (i%3) { case 1 -> i+1; case 2 -> i-1; default -> i; };
        return m==Mirror.NONE?s:rotate(s,m.getRotation(s.getValue(FACING))).setValue(PART,reflected);
    }

    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos pos,CollisionContext ctx) {
        return shapes[s.getValue(PART)][s.getValue(FACING).get2DDataValue()];
    }

    // 从正面看每层依次为中央、左、右，顶层仅有中央的头部
    private static BlockPos offset(Direction face,int part) {
        int side=switch (part%3) { case 1 -> 1; case 2 -> -1; default -> 0; };
        return BlockPos.ZERO.relative(face.getClockWise(),side).above(part/3);
    }

    static void place(BlockPos foot,Direction face,int form,BiConsumer<BlockPos,BlockState> put) {
        var base=Shore.block(IDS[form]).defaultBlockState().setValue(FACING,face);
        for (int i=0;i<7;i++) put.accept(foot.offset(offset(face,i)),base.setValue(PART,i));
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        var w=ctx.getLevel();
        var foot=ctx.getClickedPos();
        var face=ctx.getHorizontalDirection().getOpposite();
        var base=defaultBlockState().setValue(FACING,face);
        var player=ctx.getPlayer();
        var collision=player==null?CollisionContext.empty():CollisionContext.of(player);
        // 中央脚位由 BlockItem 检查，先保证另外六格都能放下
        for (int i=1;i<shapes.length;i++) {
            var p=foot.offset(offset(face,i));
            if (w.isOutsideBuildHeight(p) || !w.getWorldBorder().isWithinBounds(p) || !w.hasChunkAt(p)
                    || !w.getBlockState(p).canBeReplaced(ctx) || !w.isUnobstructed(base.setValue(PART,i),p,collision)) return null;
            if (player!=null && (!w.mayInteract(player,p) || !player.mayUseItemAt(p,ctx.getClickedFace(),ctx.getItemInHand()))) return null;
        }
        return base;
    }

    @Override public void setPlacedBy(Level w,BlockPos p,BlockState s,LivingEntity entity,ItemStack stack) {
        if (w.isClientSide) return;
        for (int i=1;i<shapes.length;i++)
            w.setBlock(p.offset(offset(s.getValue(FACING),i)),s.setValue(PART,i),UPDATE_ALL);
    }

    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
        if (s.getValue(PART)==0) return w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP);
        var foot=p.subtract(offset(s.getValue(FACING),s.getValue(PART)));
        return w.getBlockState(foot)==s.setValue(PART,0);
    }

    @Override protected BlockState updateShape(BlockState s,Direction d,BlockState other,LevelAccessor w,BlockPos p,BlockPos q) {
        return s.getValue(PART)==0 && d==Direction.DOWN && !canSurvive(s,w,p)?Blocks.AIR.defaultBlockState():s;
    }

    @Override protected void onRemove(BlockState s,Level w,BlockPos p,BlockState next,boolean moving) {
        super.onRemove(s,w,p,next,moving);
        if (w.isClientSide || next.is(this)) return;
        // 仅初始破坏格按正常工具结算，中心脚位移除同一座雕像的其余部分
        var face=s.getValue(FACING);
        int part=s.getValue(PART);
        if (part!=0) {
            var foot=p.subtract(offset(face,part));
            if (w.getBlockState(foot)==s.setValue(PART,0)) w.removeBlock(foot,false);
            return;
        }
        for (int i=1;i<shapes.length;i++) {
            var q=p.offset(offset(face,i));
            if (w.getBlockState(q)==s.setValue(PART,i)) w.removeBlock(q,false);
        }
    }
}
