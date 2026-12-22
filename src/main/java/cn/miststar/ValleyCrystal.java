package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.shapes.*;

final class ValleyCrystal extends Block {
    static final DirectionProperty FACING=BlockStateProperties.FACING;
    static final BooleanProperty NATURAL=BooleanProperty.create("natural");
    static final IntegerProperty SECTION=IntegerProperty.create("section",0,7);
    static final IntegerProperty FORM=IntegerProperty.create("form",0,3);
    static final String[] COLORS={"frost","amber","magenta","light_blue","yellow","lime","rose","gray","light_gray","jade","iris","azure","brown","green","red","black"};
    private static final VoxelShape CORE=box(1,0,1,15,16,15);
    private static final VoxelShape[] TIPS={
            box(3,3,3,13,16,13),box(3,0,3,13,13,13),box(3,3,3,13,13,16),
            box(3,3,0,13,13,13),box(3,3,3,16,13,13),box(0,3,3,13,13,13)
    };

    ValleyCrystal() {
        super(Properties.ofFullCopy(Blocks.AMETHYST_BLOCK).strength(1.8f,4).requiresCorrectToolForDrops()
                .noOcclusion().lightLevel(s->tip(s)?6:2));
        registerDefaultState(defaultBlockState().setValue(FACING,Direction.UP).setValue(SECTION,2).setValue(FORM,0).setValue(NATURAL,false));
    }
    private static boolean tip(BlockState s) { return s.getValue(SECTION)==2 || s.getValue(SECTION)==7; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(FACING,SECTION,FORM,NATURAL);
    }
    private static boolean sameVein(BlockState s,BlockState other) {
        return other.is(s.getBlock()) && other.getValue(NATURAL)
                && other.getValue(FACING)==s.getValue(FACING) && other.getValue(FORM).equals(s.getValue(FORM));
    }
    @Override protected BlockState updateShape(BlockState s,Direction side,BlockState other,LevelAccessor w,BlockPos p,BlockPos n) {
        var face=s.getValue(FACING);
        if (!s.getValue(NATURAL) || side!=face.getOpposite()) return s;
        int part=s.getValue(SECTION);
        if (part==3 || part==6) return s;
        if ((part==0 || part==4) && other.isFaceSturdy(w,n,face)) return s;
        return sameVein(s,other)?s:Blocks.AIR.defaultBlockState();
    }
    // 横晶的第 5 段斜接上方的第 3 或 6 段，普通六面更新到不了下一段
    @Override protected void onRemove(BlockState s,Level w,BlockPos p,BlockState next,boolean moving) {
        super.onRemove(s,w,p,next,moving);
        if (w.isClientSide || !s.getValue(NATURAL) || s.getValue(SECTION)!=5 || next.is(this)) return;
        var q=p.relative(s.getValue(FACING)).above();
        var upper=w.getBlockState(q);
        if (sameVein(s,upper) && (upper.getValue(SECTION)==3 || upper.getValue(SECTION)==6)) w.destroyBlock(q,true);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) {
        return defaultBlockState().setValue(FACING,c.getClickedFace());
    }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        var d=s.getValue(FACING);
        if (tip(s)) return TIPS[d.get3DDataValue()];
        return switch(d.getAxis()) {
            case Y -> CORE;
            case X -> box(0,1,1,16,15,15);
            case Z -> box(1,1,0,15,15,16);
        };
    }
    @Override protected BlockState rotate(BlockState s,Rotation rot) { return s.setValue(FACING,rot.rotate(s.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState s,Mirror mirror) { return rotate(s,mirror.getRotation(s.getValue(FACING))); }
}
