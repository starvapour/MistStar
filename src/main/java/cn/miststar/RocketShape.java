package cn.miststar;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;

// 两档装配模型的并集，转辊、焊件和吊头按作业行程留出活动范围
final class RocketShape {
    private static final Map<String,List<Cell>> MACHINES=new HashMap<>();
    static final List<Cell> CELLS=load();

    record Cell(String id,int index,int x,int y,int z,int turn,RocketPlan.Part part,VoxelShape[] shapes) {
        VoxelShape shape(Direction front) {
            return shapes[(front.getCounterClockWise().get2DDataValue()+turn)&3];
        }

        BlockPos at(BlockPos root,Direction front) {
            return RocketPlan.at(root,front,x,y-1,z);
        }

        BlockPos root(BlockPos hit,Direction front) {
            return RocketPlan.at(hit,front,-x,1-y,-z);
        }

        BlockPos original(BlockPos hit,Direction front) {
            return RocketPlan.at(hit,front,part.x()-x,part.y()-y,part.z()-z);
        }

        // 只有导焰槽旁的箭体托座随装配升起。空台时让出降落通道
        boolean support() { return id.equals(RocketPlan.PAD) && Math.abs(x)<=5 && z>=3 && z<=13 && y<=3; }
    }

    static List<Cell> cells(String id) { return MACHINES.getOrDefault(id,List.of()); }

    // 同格原件保留自身碰撞，延伸段归最近的结构件，避免隔空拆走带库存的主控
    private static RocketPlan.Part nearest(String id,int x,int y,int z) {
        int distance=Integer.MAX_VALUE;
        RocketPlan.Part target=null;
        for (var part:RocketPlan.parts(id)) {
            int dx=part.x()-x,dy=part.y()-y,dz=part.z()-z;
            int d=dx*dx+dy*dy+dz*dz;
            if (d==0) return null;
            if (d<distance && !id.equals(part.id())) {
                distance=d;
                target=part;
            }
        }
        return target;
    }

    private static List<Cell> load() {
        var stream=RocketShape.class.getResourceAsStream("/assets/miststar/geometry/rocket_machine_shell.bin");
        if (stream==null) throw new IllegalStateException("Missing aerospace geometry");
        try (var input=new DataInputStream(new BufferedInputStream(stream))) {
            if (input.readInt()!=0x4d535232) throw new IOException("Invalid aerospace geometry");
            var all=new ArrayList<Cell>();
            for (var id:RocketPlan.IDS) {
                if (!id.equals(input.readUTF())) throw new IOException("Missing assembly "+id);
                int size=input.readUnsignedShort(),count=input.readUnsignedShort();
                var library=new VoxelShape[size][];
                for (int i=0;i<size;i++) {
                    var boxes=new int[input.readUnsignedByte()][6];
                    for (var box:boxes) for (int j=0;j<6;j++) box[j]=input.readUnsignedByte();
                    library[i]=CellShapes.rotations(id,boxes);
                }
                int first=all.size();
                for (int i=0;i<count;i++) {
                    int x=input.readByte(),y=input.readUnsignedByte(),z=input.readUnsignedByte();
                    int code=input.readUnsignedShort();
                    var target=nearest(id,x,y,z);
                    if (target!=null) all.add(new Cell(id,all.size(),x,y,z,code&3,target,library[code>>2]));
                }
                MACHINES.put(id,List.copyOf(all.subList(first,all.size())));
            }
            if (input.read()!=-1) throw new IOException("Surplus aerospace geometry");
            return List.copyOf(all);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
