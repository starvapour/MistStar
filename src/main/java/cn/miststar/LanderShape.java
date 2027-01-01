package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;

// 与着陆外观共用底格中心为原点，像素计量，舱门沿 +Z。只给有实体轮廓的格子创建碰撞。
final class LanderShape {
    static final int RADIUS=2,HEIGHT=4;
    static final List<Cell> CELLS=build();

    private LanderShape() {}

    record Cell(int x,int y,int z,VoxelShape[] shapes) {
        BlockPos offset(Direction front) {
            return BlockPos.ZERO.relative(front.getCounterClockWise(),x).relative(front,z).above(y);
        }
        VoxelShape shape(Direction front) {
            // CellShapes 的原稿以东为正面，本稿以南为正面。
            return shapes[front.getCounterClockWise().get2DDataValue()];
        }
    }

    private static List<Cell> build() {
        var boxes=new ArrayList<int[]>();
        boxes.add(new int[]{-8,4,-8,8,15,8});
        for (int x:new int[]{-1,1}) for (int z:new int[]{-1,1}) {
            foot(boxes,30*x,30*z,0,3,6);
            for (int i=0;i<6;i++) {
                int r=29-i*5/2;
                foot(boxes,r*x,r*z,3+i*4,Math.min(25,7+i*4),3);
            }
        }
        body(boxes,13,18,22,8);
        body(boxes,18,50,24,9);
        body(boxes,50,56,19,7);
        body(boxes,56,59,13,5);
        boxes.add(new int[]{-8,59,-8,8,64,8});
        boxes.add(new int[]{-10,18,18,10,50,26});
        boxes.add(new int[]{-7,1,27,7,26,30});
        boxes.add(new int[]{-15,14,-24,15,43,-14});

        var cells=new ArrayList<Cell>();
        for (int y=0;y<HEIGHT;y++) for (int z=-RADIUS;z<=RADIUS;z++) for (int x=-RADIUS;x<=RADIUS;x++) {
            var clipped=new ArrayList<int[]>();
            int ox=x*16-8,oy=y*16,oz=z*16-8;
            for (var box:boxes) {
                int a=Math.max(0,box[0]-ox),b=Math.max(0,box[1]-oy),c=Math.max(0,box[2]-oz);
                int d=Math.min(16,box[3]-ox),e=Math.min(16,box[4]-oy),f=Math.min(16,box[5]-oz);
                if (a<d && b<e && c<f) clipped.add(new int[]{a,b,c,d,e,f});
            }
            if (clipped.isEmpty()) continue;
            var cell=new Cell(x,y,z,CellShapes.rotations(Rocket.LANDER,clipped.toArray(int[][]::new)));
            if (x==0 && y==0 && z==0) cells.addFirst(cell);
            else cells.add(cell);
        }
        return List.copyOf(cells);
    }

    private static void foot(List<int[]> boxes,int x,int z,int y,int top,int radius) {
        boxes.add(new int[]{x-radius,y,z-radius,x+radius,top,z+radius});
    }

    private static void body(List<int[]> boxes,int bottom,int top,int radius,int bevel) {
        int flat=radius-bevel;
        boxes.add(new int[]{-radius,bottom,-flat,radius,top,flat});
        boxes.add(new int[]{-flat,bottom,-radius,flat,top,radius});
        int mid=radius-bevel/2;
        boxes.add(new int[]{-mid,bottom,-mid,mid,top,mid});
    }
}
