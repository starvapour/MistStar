package cn.miststar;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.VoxelShape;

// 碰撞取自两档静态整机的实体并集。基准朝北，主控在 (12,0,0)，分格坐标与装配表相同。
final class ColliderShape {
    private static final int WIDTH=25,HEIGHT=5;
    private static final Cell[] GRID=new Cell[WIDTH*WIDTH*HEIGHT];
    private static final List<Cell> CELLS=load();

    static List<Cell> cells() { return CELLS; }

    static Cell cell(int x,int y,int z) {
        return inside(x,y,z)?GRID[slot(x,y,z)]:null;
    }

    static final class Cell {
        private final int x,y,z,index,rotation;
        private final boolean real;
        private final VoxelShape[] faces;

        private Cell(int x,int y,int z,int index,boolean real,VoxelShape[] faces,int rotation) {
            this.x=x;
            this.y=y;
            this.z=z;
            this.index=index;
            this.real=real;
            this.faces=faces;
            this.rotation=rotation;
        }

        int x() { return x; }
        int y() { return y; }
        int z() { return z; }
        int index() { return index; }
        boolean real() { return real; }
        VoxelShape shape() { return shape(Direction.NORTH); }

        VoxelShape shape(Direction front) {
            // CellShapes 以东为原向。再补回导出时为共用形状转过的直角数。
            return faces[(front.get2DDataValue()+1+rotation)&3];
        }
    }

    private static int slot(int x,int y,int z) { return (y*WIDTH+z)*WIDTH+x; }

    private static boolean inside(int x,int y,int z) {
        return x>=0 && y>=0 && z>=0 && x<WIDTH && y<HEIGHT && z<WIDTH
                && (x<5 || x>=20 || z<5 || z>=20);
    }

    // 同格优先，延伸段映射到中心最近的实际部件。主控仅能从自身所在格拆除。
    private static Cell bind(int x,int y,int z,VoxelShape[] faces,int rotation) {
        var parts=ResearchPlan.layout(false);
        int closest=-1,best=Integer.MAX_VALUE;
        for (int i=0;i<parts.size();i++) {
            var part=parts.get(i);
            int dx=part.x()-x,dy=part.y()-y,dz=part.z()-z;
            int distance=dx*dx+dy*dy+dz*dz;
            if (distance>0 && part.core()) continue;
            if (distance<best) {
                best=distance;
                closest=i;
                if (best==0) break;
            }
        }
        return new Cell(x,y,z,closest,best==0,faces,rotation);
    }

    private static List<Cell> load() {
        var resource=ColliderShape.class.getResourceAsStream("/assets/miststar/geometry/collider.bin");
        if (resource==null) throw new IllegalStateException("Missing collider geometry");
        try (var input=new DataInputStream(new BufferedInputStream(resource))) {
            if (input.readInt()!=0x4d534331) throw new IOException("Invalid collider geometry");
            int shapes=input.readUnsignedShort(),count=input.readUnsignedShort();
            if (shapes==0 || shapes>count || count>GRID.length) throw new IOException("Invalid collider counts");
            var library=new VoxelShape[shapes][];
            for (int i=0;i<shapes;i++) {
                int n=input.readUnsignedByte();
                if (n==0) throw new IOException("Empty collider section");
                var boxes=new int[n][6];
                for (var box:boxes) for (int j=0;j<6;j++) box[j]=input.readUnsignedByte();
                library[i]=CellShapes.rotations(Research.COLLIDER,boxes);
            }
            var all=new ArrayList<Cell>(count);
            for (int i=0;i<count;i++) {
                int x=input.readUnsignedByte(),y=input.readUnsignedByte(),z=input.readUnsignedByte();
                int code=input.readUnsignedShort();
                if (!inside(x,y,z) || cell(x,y,z)!=null || (code>>2)>=shapes)
                    throw new IOException("Invalid collider cell");
                var cell=bind(x,y,z,library[code>>2],code&3);
                GRID[slot(x,y,z)]=cell;
                all.add(cell);
            }
            if (input.read()!=-1) throw new IOException("Surplus collider geometry");
            // 装配表新增零件时即使外观尚未覆盖该格，也保留本件的拾取区域。
            for (var part:ResearchPlan.layout(false)) {
                int x=part.x(),y=part.y(),z=part.z();
                if (!inside(x,y,z)) throw new IOException("Collider part outside ring");
                if (cell(x,y,z)!=null) continue;
                var grip=Block.box(4,4,4,12,12,12);
                var cell=bind(x,y,z,new VoxelShape[]{grip,grip,grip,grip},0);
                GRID[slot(x,y,z)]=cell;
                all.add(cell);
            }
            return List.copyOf(all);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
