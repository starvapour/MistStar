package cn.miststar;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

// 正对机组时 X 向右、Z 向后。接口相对于核心保存，不随整机转向或列表排序改变。
final class FactoryFaces {
    private FactoryFaces() {}

    record Face(int x,int y,int z,Direction side,int index) {
        Direction direction(Direction front) {
            return switch (side) {
                case WEST -> front.getClockWise();
                case EAST -> front.getCounterClockWise();
                case NORTH -> front.getOpposite();
                case SOUTH -> front;
                case UP,DOWN -> side;
            };
        }

        BlockPos locate(BlockPos origin,Direction front) {
            int dx=front.getStepX(),dz=front.getStepZ();
            return origin.offset(dz*x-dx*z,y,-dx*x-dz*z);
        }

        // 4 位横坐标、3 位高度、4 位纵深、3 位朝向。零保留给未指定接口。
        int key() {
            return ((x+8)<<10)|(y<<7)|(z<<3)|(side.get3DDataValue()+1);
        }
    }

    // 同一机组的两种装配图可以有不同的外沿，按图纸实例预先展开。
    private static final Map<Factories.Plan,List<Face>> FACES=layouts();

    static List<Face> of(Factories.Plan plan) {
        return FACES.getOrDefault(plan,List.of());
    }

    private static Map<Factories.Plan,List<Face>> layouts() {
        var map=new IdentityHashMap<Factories.Plan,List<Face>>();
        for (var plan:Factories.PLANS) map.put(plan,layout(plan));
        return map;
    }

    private static List<Face> layout(Factories.Plan plan) {
        int radius=0,last=0;
        for (var cell:plan.members()) {
            radius=Math.max(radius,Math.abs(cell.x()));
            last=Math.max(last,cell.z());
        }
        int middle=(last+1)/2;
        int rear=last==0?1:0;
        boolean hydro=plan.id().equals("hydro");
        // 默认五面依次对应核心上下、左右、后方。单排从机头背面出线。
        // 水轮右侧整列是引水和落水通道，将右口折到右后角朝后。
        var faces=new ArrayList<Face>();
        faces.add(new Face(0,0,0,Direction.UP,0));
        faces.add(new Face(0,0,0,Direction.DOWN,1));
        faces.add(new Face(-radius,0,middle,Direction.WEST,2));
        faces.add(new Face(radius,0,middle,hydro?Direction.NORTH:Direction.EAST,3));
        faces.add(new Face(rear,0,last,Direction.NORTH,4));

        // 保留插件插座、上层构件及其承重面。加工线顶面另有敞口料槽、活动刀具或扫描器。
        var covered=new boolean[last+1][2*radius+1];
        for (var cell:plan.members()) if (cell.y()==1) covered[cell.z()][cell.x()+radius]=true;
        for (var cell:plan.sockets()) covered[cell.z()][cell.x()+radius]=true;
        for (var cell:plan.members()) {
            if (cell.y()!=0 || !(cell.part().equals("bed") || cell.part().equals(plan.id()))) continue;
            int x=cell.x(),z=cell.z();
            // 不占正面的投料窗、控制面、风叶或裂变冷却水。底座侧壁只用最外一排。
            if (x==-radius && z!=middle) faces.add(new Face(x,0,z,Direction.WEST,-1));
            if (x==radius && z!=middle && !hydro) faces.add(new Face(x,0,z,Direction.EAST,-1));
            if (z==last && x!=rear && !(hydro && x==radius)) faces.add(new Face(x,0,z,Direction.NORTH,-1));
            faces.add(new Face(x,0,z,Direction.DOWN,-1));
            // 水电后排中央是水尺。其余电站的净空顶板包括镜阵各列间的检修板。
            if (plan.power() && !covered[z][x+radius] && !(hydro && z==last))
                faces.add(new Face(x,0,z,Direction.UP,-1));
        }
        return List.copyOf(faces);
    }
}
