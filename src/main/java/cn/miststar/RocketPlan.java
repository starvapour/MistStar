package cn.miststar;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

final class RocketPlan {
    static final String PAD="rocket_launchpad";
    static final List<String> IDS=List.of("rocket_former","rocket_welder","rocket_engine_assembler","rocket_shipyard",PAD);
    static final List<String> STAGES=List.of("rocket_first_stage","rocket_booster","rocket_booster",
            "rocket_second_stage","rocket_transfer_stage","rocket_lander","rocket_fairing");
    record Part(String id,int x,int y,int z) {}
    private record Shape(int radius,int depth,int height,List<Part> parts) {}
    private static final Map<String,Shape> SHAPES=new LinkedHashMap<>();

    static {
        shape(IDS.get(0),7,5,5);
        shape(IDS.get(1),7,7,5);
        shape(IDS.get(2),5,5,7);
        shape(IDS.get(3),9,9,9);
        shape(PAD,17,17,45);
    }

    private static void put(Map<BlockPos,Part> grid,String id,int x,int y,int z) {
        grid.put(new BlockPos(x,y,z),new Part(id,x,y,z));
    }

    private static void shape(String id,int width,int depth,int height) {
        boolean pad=PAD.equals(id);
        var grid=new LinkedHashMap<BlockPos,Part>();
        int r=width/2,end=depth-1,top=height-1;
        for (int z=0;z<depth;z++) for (int x=-r;x<=r;x++) {
            boolean trench=pad && Math.abs(x)<=2 && Math.abs(z-8)<=2;
            put(grid,trench?"rocket_deflector":"rocket_foundation",x,0,z);
        }
        put(grid,id,0,1,0);
        if (pad) {
            for (int y=1;y<=top;y++) for (int x=6;x<=7;x++) {
                put(grid,"rocket_girder",x,y,7);
                put(grid,"rocket_girder",x,y,9);
                if (y%4==0) put(grid,"rocket_rail",x,y,8);
            }
            for (int y:new int[]{5,16,24}) put(grid,"rocket_umbilical",6,y,8);
            for (int y:new int[]{31,38}) put(grid,"rocket_actuator",6,y,8);
        } else {
            for (int x:new int[]{-r,r}) {
                for (int y=1;y<top;y++) for (int z:new int[]{0,end}) put(grid,"rocket_girder",x,y,z);
                for (int z=0;z<depth;z++) put(grid,"rocket_rail",x,top,z);
            }
            for (int x=1-r;x<r;x++) put(grid,x==0?"rocket_actuator":"rocket_rail",x,top,end/2);
        }
        SHAPES.put(id,new Shape(r,depth,height,List.copyOf(grid.values())));
    }

    static List<Part> parts(String id) { return SHAPES.get(id).parts; }

    static BlockPos at(BlockPos origin,Direction front,int x,int y,int z) {
        return origin.relative(front.getCounterClockWise(),x).relative(front.getOpposite(),z).above(y);
    }

    // 与 at 相同的水平旋转。整次核验复用坐标，只有报告阻挡处时才保留副本
    private static void locate(BlockPos.MutableBlockPos pos,BlockPos origin,Direction front,int x,int y,int z) {
        int dx=front.getStepX(),dz=front.getStepZ();
        pos.set(origin.getX()+dz*x-dx*z,origin.getY()+y,origin.getZ()-dx*x-dz*z);
    }

    static BlockPos obstruction(Level level,BlockPos origin,Direction front,String id) {
        var shape=SHAPES.get(id);
        var pos=new BlockPos.MutableBlockPos();
        for (var part:shape.parts) {
            locate(pos,origin,front,part.x,part.y,part.z);
            if (!level.hasChunkAt(pos) || !level.getBlockState(pos).is(Rocket.block(part.id))) return pos.immutable();
        }
        return clearance(level,origin,front,id);
    }

    // 投影已逐格核对构件，只需补查净空。高度图命中台面托座时仍需检查其下方的空隙
    static BlockPos clearance(Level level,BlockPos origin,Direction front,String id) {
        var pos=new BlockPos.MutableBlockPos();
        if (id.equals(PAD)) {
            for (int z=3;z<=13;z++) for (int x=-5;x<=5;x++) {
                locate(pos,origin,front,x,0,z);
                if (!level.hasChunkAt(pos)) return pos.immutable();
                int top=level.getHeight(Heightmap.Types.WORLD_SURFACE,pos.getX(),pos.getZ())-1;
                for (;top>origin.getY();top--) {
                    pos.setY(top);
                    var state=level.getBlockState(pos);
                    if (!state.isAir() && !RocketShell.belongs(state,pos,origin,front,id)) return pos.immutable();
                }
            }
        } else {
            var shape=SHAPES.get(id);
            for (int z=1;z<shape.depth-1;z++) for (int x=1-shape.radius;x<shape.radius;x++) {
                locate(pos,origin,front,x,0,z);
                if (!level.hasChunkAt(pos)) return pos.immutable();
                for (int y=1;y<shape.height-1;y++) {
                    pos.move(Direction.UP);
                    var state=level.getBlockState(pos);
                    if (!state.isAir() && !RocketShell.belongs(state,pos,origin,front,id)) return pos.immutable();
                }
            }
        }
        return RocketShell.obstruction(level,origin,front,id);
    }

    static void feather(List<FeatherMachines.Plan> plans) {
        for (var id:IDS) plans.add(new FeatherMachines.Plan("aerospace",id,Rocket.block(id),"block.miststar."+id,(out,face)->{
            var shape=SHAPES.get(id);
            for (var cell:RocketShape.cells(id)) out.clear(cell.x(),cell.y(),cell.z());
            for (var part:shape.parts) {
                var block=Rocket.block(part.id).defaultBlockState();
                out.put(part.x,part.y,part.z,part.id.equals(id)?block.setValue(Machines.FACING,face):block);
            }
            if (id.equals(PAD)) {
                for (int y=1;y<shape.height;y++) for (int z=3;z<=13;z++)
                    for (int x=-5;x<=5;x++) out.clear(x,y,z);
            } else {
                for (int y=1;y<shape.height-1;y++) for (int z=1;z<shape.depth-1;z++)
                    for (int x=1-shape.radius;x<shape.radius;x++) out.clear(x,y,z);
            }
        }));
    }
}
