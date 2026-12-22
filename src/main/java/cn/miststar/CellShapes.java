package cn.miststar;

import java.util.Arrays;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.*;

final class CellShapes {
    static VoxelShape[] rotations(String id,int[][] boxes) {
        var result=new VoxelShape[4];
        Arrays.fill(result,Shapes.empty());
        for (var b:boxes) {
            if (b.length!=6) throw new IllegalStateException("Invalid box in "+id);
            for (int i=0;i<3;i++) if (b[i]<0 || b[i]>=b[i+3] || b[i+3]>16)
                throw new IllegalStateException("Out of bounds in "+id);
            int x0=b[0],z0=b[2],x1=b[3],z1=b[5];
            var face=Direction.EAST;
            for (int turn=0;turn<4;turn++) {
                int index=face.get2DDataValue();
                result[index]=Shapes.joinUnoptimized(result[index],Block.box(x0,b[1],z0,x1,b[4],z1),BooleanOp.OR);
                // 绕格心顺时针转 90°，东向样段的 +X 变为南向的 +Z
                int nextX0=16-z1,nextX1=16-z0;
                z0=x0; z1=x1; x0=nextX0; x1=nextX1;
                face=face.getClockWise();
            }
        }
        for (int i=0;i<4;i++) result[i]=result[i].optimize();
        return result;
    }
}
