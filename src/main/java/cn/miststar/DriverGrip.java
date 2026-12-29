package cn.miststar;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import static cn.miststar.Conduits.*;

// 夹爪跨出管心。选中爪尖时应当操作它所属的驱动器连接，不能误切管壁或旁边的支管。
final class DriverGrip {
    private static final Direction[] AXES={Direction.UP,Direction.SOUTH,Direction.EAST};
    private static final AABB[][][] TIPS=new AABB[6][6][4];

    private static int bit(Direction d) { return 1<<d.ordinal(); }

    static Direction opening(int occupied,Direction side) {
        Direction choice=null;
        int best=3;
        for (var dir:AXES) {
            if (dir.getAxis()==side.getAxis()) continue;
            int n=Integer.bitCount(occupied&(bit(dir)|bit(dir.getOpposite())));
            if (n<best) {
                best=n;
                choice=dir;
            }
        }
        return choice;
    }

    static int drivers(ConduitEntity pipe,int mask) {
        if (pipe.mounts==0 || (pipe.mask()&7)==0) return 0;
        int drivers=0;
        var level=pipe.getLevel();
        if (level==null) return 0;
        for (int bits=mask&~pipe.disconnectedMask();bits!=0;bits&=bits-1) {
            int i=Integer.numberOfTrailingZeros(bits);
            if ((pipe.mounts>>(2*i)&3)!=1) continue;
            var pos=pipe.getBlockPos().relative(SIDES[i]);
            if (level.hasChunkAt(pos) && level.getBlockState(pos).getBlock() instanceof LogisticsDriver.Unit)
                drivers|=1<<i;
        }
        return drivers;
    }

    private static AABB tip(Direction side,Direction jaw,int pipes,int drivers) {
        boolean cap=(pipes&~bit(jaw.getOpposite()))==0;
        int index=(cap?2:0)+(Integer.bitCount(drivers)>1?1:0);
        var cache=TIPS[side.ordinal()][jaw.ordinal()];
        if (cache[index]!=null) return cache[index];
        Direction axis=Direction.fromAxisAndDirection(Direction.Axis.values()[3-side.getAxis().ordinal()-jaw.getAxis().ordinal()],Direction.AxisDirection.POSITIVE);
        var center=new Vec3(.5,.5,.5);
        var a=center.relative(side,(index%2==0?-4:3)/32d).relative(jaw,(cap?11:8)/32d).relative(axis,-3/32d);
        var b=center.relative(side,15/32d).relative(jaw,(cap?15:12)/32d).relative(axis,3/32d);
        return cache[index]=new AABB(a,b);
    }

    static VoxelShape shape(VoxelShape shape,ConduitEntity pipe,int mask) {
        int drivers=drivers(pipe,mask),occupied=mask|pipe.disconnectedMask();
        for (int bits=drivers;bits!=0;bits&=bits-1) {
            var side=SIDES[Integer.numberOfTrailingZeros(bits)];
            var jaw=opening(occupied,side);
            for (int i=0;i<2;i++,jaw=jaw.getOpposite()) {
                if ((occupied&bit(jaw))==0)
                    shape=Shapes.or(shape,Shapes.create(tip(side,jaw,mask&~drivers,drivers)));
            }
        }
        return shape;
    }

    static Direction hit(ConduitEntity pipe,BlockState state,Vec3 local) {
        int mask=0;
        for (var side:SIDES) if (state.getValue(LINKS[side.ordinal()])) mask|=bit(side);
        int drivers=drivers(pipe,mask),occupied=mask|pipe.disconnectedMask();
        for (int bits=drivers;bits!=0;bits&=bits-1) {
            var side=SIDES[Integer.numberOfTrailingZeros(bits)];
            var jaw=opening(occupied,side);
            for (int i=0;i<2;i++,jaw=jaw.getOpposite()) {
                if ((occupied&bit(jaw))==0 && tip(side,jaw,mask&~drivers,drivers).inflate(.00001).contains(local))
                    return side;
            }
        }
        return null;
    }
}
