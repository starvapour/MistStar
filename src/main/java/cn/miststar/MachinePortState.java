package cn.miststar;

import net.minecraft.world.level.block.entity.BlockEntity;

final class MachinePortState {
    static int encode(int[] sides,boolean pull,boolean push) {
        int bits=(pull?1024:0)|(push?2048:0);
        for (int i=0;i<sides.length;i++) bits|=(sides[i]&3)<<(2*i);
        return bits;
    }

    static void decode(int bits,int[] sides) {
        for (int i=0;i<sides.length;i++) sides[i]=(bits>>>(2*i))&3;
    }

    // 只刷新当前面的已加载导管，不等待外部设备的轮询周期
    static void changed(BlockEntity machine,int index) {
        var level=machine.getLevel();
        if (level==null || level.isClientSide || machine.isRemoved()) return;
        var front=machine.getBlockState().getValue(Machines.FACING);
        var pos=machine.getBlockPos().relative(MachinePorts.side(front,index));
        if (level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof ConduitEntity pipe) {
            pipe.dirty=true;
            pipe.invalidateRoutes();
        }
    }
}
