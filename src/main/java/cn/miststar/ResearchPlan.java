package cn.miststar;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

// 以朝北的前沿为 z=0。中心十五格见方不属于环体，允许另建房间
final class ResearchPlan {
    record Part(int x,int y,int z,String id,Direction port) {
        boolean core() { return id.equals(Research.COLLIDER) || id.equals(Research.TRAP); }
    }

    static final Part DATA_PORT=new Part(12,1,4,"beam_synchronizer",Direction.SOUTH);
    private static final List<Part> COLLIDER=collider(),TRAP=trap();

    static List<Part> layout(boolean tank) { return tank?TRAP:COLLIDER; }
    static int half(boolean tank) { return tank?2:12; }

    static Direction turn(Direction north,Direction face) {
        if (north==null || north.getAxis().isVertical()) return north;
        return switch (face) {
            case EAST -> north.getClockWise();
            case SOUTH -> north.getOpposite();
            case WEST -> north.getCounterClockWise();
            default -> north;
        };
    }

    static BlockPos pos(BlockPos origin,Direction facing,boolean tank,Part part) {
        return relative(origin,facing,part.x-half(tank),part.y,part.z);
    }

    static BlockPos relative(BlockPos origin,Direction facing,int x,int y,int z) {
        return origin.relative(facing.getClockWise(),x).relative(facing.getOpposite(),z).above(y);
    }

    static BlockState state(Part part,Direction facing) {
        return Research.get(part.id).defaultBlockState().setValue(Research.FACING,facing);
    }

    private final List<Part> parts=new ArrayList<>();
    private final HashSet<BlockPos> occupied=new HashSet<>();

    private void add(int x,int y,int z,String id) { add(x,y,z,id,null); }

    private void add(int x,int y,int z,String id,Direction side) { add(new Part(x,y,z,id,side)); }

    private void add(Part part) {
        var pos=new BlockPos(part.x,part.y,part.z);
        if (!occupied.add(pos)) throw new IllegalArgumentException("Overlapping research parts at "+pos);
        parts.add(part);
    }

    private void straight(int side,int x,int y,int z,String id) {
        switch (side) {
            case 0 -> add(x,y,z,id);
            case 1 -> add(24-z,y,x,id);
            case 2 -> add(24-x,y,24-z,id);
            case 3 -> add(z,y,24-x,id);
        }
    }

    private static List<Part> collider() {
        var p=new ResearchPlan();
        p.add(12,0,0,Research.COLLIDER);
        p.add(12,1,0,"vacuum_beam_tube",Direction.NORTH);
        p.add(12,1,24,"beam_injector",Direction.SOUTH);
        p.add(0,1,12,"pulse_power_supply",Direction.WEST);
        p.add(24,1,12,"pulse_power_supply",Direction.EAST);
        for (int side=0;side<4;side++) {
            // 直段以共用真空束管串接两组聚焦磁体。两侧是射频站，前后分别是对撞室和注入站
            for (int x=5;x<=19;x++) {
                p.straight(side,x,2,2,"vacuum_beam_tube");
                if (x%3==0) {
                    p.straight(side,x,0,2,"research_support");
                    p.straight(side,x,1,2,x==12?"vacuum_pump_set":"research_support");
                }
                if (x==7 || x==17) {
                    p.straight(side,x,1,2,"quadrupole_magnet");
                    p.straight(side,x,3,2,"thermal_shield");
                }
            }
            p.straight(side,12,1,1,"vacuum_feedthrough");
            p.straight(side,12,3,2,side==0?"beam_detector":"radiofrequency_cavity");
            p.straight(side,12,1,3,"beam_synchronizer");
        }
        for (int x:new int[]{11,13}) {
            p.add(x,1,0,"vacuum_feedthrough");
            p.add(x,2,1,"beam_detector");
            p.add(x,2,3,"quadrupole_magnet");
        }
        p.add(12,4,2,"beam_detector");
        p.add(DATA_PORT);
        p.add(12,0,4,"research_support");
        // 弯区各自接入一条算力支路。外侧冷头与弧形真空管之间用冷屏相接
        for (boolean west:new boolean[]{true,false}) for (boolean north:new boolean[]{true,false}) {
            int a=west?1:23,b=north?1:23,x=west?1:-1,z=north?1:-1;
            p.add(a,0,north?0:24,"beam_synchronizer",north?Direction.NORTH:Direction.SOUTH);
            p.add(a,0,b,"research_support");
            p.add(a,1,b,"research_support");
            p.add(a,2,b,"cryogenic_head");
            p.add(a,3,b,"thermal_shield");
            p.add(a+x,2,b,"thermal_shield");
            p.add(a+x,2,b+z,"dipole_magnet");
            p.add(a+x,2,b+2*z,"vacuum_beam_tube");
            p.add(a+x,2,b+3*z,"vacuum_beam_tube");
            p.add(a+2*x,2,b+z,"vacuum_beam_tube");
            p.add(a+3*x,2,b+z,"vacuum_beam_tube");
            p.add(a+x,0,b+z,"research_support");
            p.add(a+x,1,b+z,"research_support");
        }
        return List.copyOf(p.parts);
    }

    private static List<Part> trap() {
        var p=new ResearchPlan();
        p.add(2,0,0,Research.TRAP);
        p.add(2,1,0,"beam_synchronizer");
        p.add(2,1,4,"vacuum_beam_tube",Direction.SOUTH);
        p.add(0,1,2,"vacuum_feedthrough",Direction.WEST);
        p.add(4,1,2,"vacuum_feedthrough",Direction.EAST);
        p.add(2,0,2,"vacuum_pump_set");
        p.add(2,1,2,"trap_coil");
        p.add(2,1,3,"vacuum_beam_tube");
        p.add(2,1,1,"vacuum_feedthrough");
        p.add(2,2,2,"trap_electrode");
        p.add(2,3,2,"vacuum_beam_tube");
        p.add(2,4,2,"trap_electrode");
        p.add(2,5,2,"trap_coil");
        p.add(2,6,2,"cryogenic_head");
        for (int x:new int[]{1,3}) for (int z:new int[]{1,3}) {
            p.add(x,0,z,"research_support");
            p.add(x,1,z,"research_support");
            p.add(x,2,z,"research_support");
            p.add(x,3,z,"research_support");
            p.add(x,4,z,"research_support");
            p.add(x,5,z,"thermal_shield");
        }
        for (int a:new int[]{1,3}) {
            p.add(a,1,2,"thermal_shield");
            p.add(a,5,2,"vacuum_feedthrough");
        }
        return List.copyOf(p.parts);
    }
}
