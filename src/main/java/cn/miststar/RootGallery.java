package cn.miststar;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

/** 第 85、602 章的倒树巨株，以两处桩口和一段可折返的木管表现地下连通。 */
final class RootGallery {
    private static final int SPAN=9;

    static void structure(BlockPos origin,int turns,BiConsumer<BlockPos,BlockState> put) {
        var rotation=Rotation.values()[turns];
        var opposite=rotation.getRotated(Rotation.CLOCKWISE_180);
        var far=origin.offset(new BlockPos(SPAN,0,1).rotate(rotation));
        // 两端错开半圈，深处两个半室合成四格宽的歇脚处
        half().forEach((p,s)->{
            put.accept(origin.offset(p.rotate(rotation)),s.rotate(rotation));
            put.accept(far.offset(p.rotate(opposite)),s.rotate(opposite));
        });
    }

    private static Map<BlockPos,BlockState> half() {
        var parts=new LinkedHashMap<BlockPos,BlockState>();
        var wood=Shore.block(InvertedRoot.WOOD).defaultBlockState();
        var stair=Shore.block(InvertedRoot.STAIRS).defaultBlockState();
        var grip=Shore.block(InvertedRoot.GRIP).defaultBlockState().setValue(LadderBlock.FACING,Direction.EAST);
        var air=Blocks.AIR.defaultBlockState();
        var down=stair.setValue(StairBlock.FACING,Direction.WEST);
        var up=stair.setValue(StairBlock.FACING,Direction.EAST);

        // 桩口外侧的根肩可直接走上去，两列根须都靠完整后壁
        for (int z=0;z<2;z++) {
            parts.put(new BlockPos(-2,-1,z),wood);
            parts.put(new BlockPos(-2,0,z),up);
            for (int y=-3;y<=0;y++) parts.put(new BlockPos(-1,y,z),wood);
            for (int x=-2;x<=0;x++) for (int y=1;y<=2;y++) parts.put(new BlockPos(x,y,z),air);
            parts.put(new BlockPos(0,-1,z),grip);
            parts.put(new BlockPos(0,0,z),grip);
        }

        // 每向内一格，木阶和管顶同时降低一格，管腔自最高踏面向上保留三格
        for (int x=0;x<=3;x++) {
            int step=-2-x, roof=step+4;
            for (int z=0;z<2;z++) {
                parts.put(new BlockPos(x,step-1,z),wood);
                parts.put(new BlockPos(x,step,z),down);
                if (x==0) continue;
                for (int y=step+1;y<roof;y++) parts.put(new BlockPos(x,y,z),air);
                parts.put(new BlockPos(x,roof,z),wood);
            }
            for (int y=step-1;y<=Math.min(1,roof);y++) {
                parts.put(new BlockPos(x,y,-1),wood);
                parts.put(new BlockPos(x,y,2),wood);
            }
        }

        // 偏斜的木唇、断面与向两侧伸出的短根，避开正面的落脚点
        parts.put(new BlockPos(-1,0,-1),wood);
        parts.put(new BlockPos(-1,0,2),up);
        parts.put(new BlockPos(0,1,2),up);
        parts.put(new BlockPos(1,2,-1),stair.setValue(StairBlock.FACING,Direction.SOUTH));
        parts.put(new BlockPos(0,0,-2),stair.setValue(StairBlock.FACING,Direction.SOUTH));
        parts.put(new BlockPos(1,0,3),stair.setValue(StairBlock.FACING,Direction.NORTH));
        parts.put(new BlockPos(2,1,0),down);
        parts.put(new BlockPos(2,1,1),down);
        parts.put(new BlockPos(3,0,1),down);

        for (int z=-2;z<=3;z++) for (int y=-6;y<=-2;y++) {
            boolean shell=z==-2 || z==3 || y==-6 || y==-2;
            parts.put(new BlockPos(4,y,z),shell?wood:air);
        }
        // 剖面原型宽两格，沿中线分为左右壳瓣，中央两列留给完整身高的行者
        for (var piece:InvertedRoot.SECTIONS) {
            int x=piece.pos()[0]-1,y=piece.pos()[1],z=piece.pos()[2]==0?-1:2;
            var cell=Shore.block(piece.block().substring(9)).defaultBlockState();
            parts.put(new BlockPos(x,y,z),cell);
            if (y<0) parts.put(new BlockPos(x,y,z==-1?-2:3),wood);
        }
        return parts;
    }
}
