package cn.miststar;

import java.util.Arrays;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.*;

final class CellShapes {
    static VoxelShape[] rotations(String id,int[][] boxes) {
        var cells=new BitSetDiscreteVoxelShape[4];
        for (int i=0;i<4;i++) cells[i]=new BitSetDiscreteVoxelShape(16,16,16);
        for (var b:boxes) {
            if (b.length!=6) throw new IllegalStateException("Invalid box in "+id);
            for (int i=0;i<3;i++) if (b[i]<0 || b[i]>=b[i+3] || b[i+3]>16)
                throw new IllegalStateException("Out of bounds in "+id);
            int x0=b[0],z0=b[2],x1=b[3],z1=b[5];
            var face=Direction.EAST;
            for (int turn=0;turn<4;turn++) {
                var cell=cells[face.get2DDataValue()];
                for (int x=x0;x<x1;x++) for (int y=b[1];y<b[4];y++) for (int z=z0;z<z1;z++) cell.fill(x,y,z);
                // 绕格心顺时针转 90°，东向样段的 +X 变为南向的 +Z
                int nextX0=16-z1,nextX1=16-z0;
                z0=x0; z1=x1; x0=nextX0; x1=nextX1;
                face=face.getClockWise();
            }
        }
        // 先在整像素网格中求并集，再按原版 optimize 的顺序合并连续区域
        var result=new VoxelShape[4];
        Arrays.fill(result,Shapes.empty());
        for (int i=0;i<4;i++) {
            int side=i;
            cells[i].forAllBoxes((x0,y0,z0,x1,y1,z1)->result[side]=Shapes.joinUnoptimized(
                    result[side],Block.box(x0,y0,z0,x1,y1,z1),BooleanOp.OR),true);
        }
        return result;
    }
}
