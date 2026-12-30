package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;

final class MachineRedstone {
    static final int BUTTON=14;

    static boolean supports(MachineLight machine) {
        if (!(machine.getBlockState().getBlock() instanceof Machines.Housing block) || block.tier<3 || block.tier>5)
            return false;
        return machine instanceof MachineEntity || machine instanceof GridPowerEntity grid && grid.generator
                || machine instanceof PipeAssembler.Entity || machine instanceof LogisticsDriver.Entity
                || machine instanceof ComputeServer.Entity server && server.assembled();
    }

    private static boolean available(MachineLight machine) {
        if (!supports(machine)) return false;
        if (machine instanceof MachineEntity || machine instanceof GridPowerEntity)
            return !Factories.auxiliary(machine) && !Factories.displayOnly(machine);
        return true;
    }

    // 同步槽只传模式和是否有独立信号面，客户端不自行推算机组是否成型
    static DataSlot slot(MachineLight machine) {
        if (machine==null || machine.getLevel()==null || machine.getLevel().isClientSide) return DataSlot.standalone();
        return new DataSlot() {
            @Override public int get() {
                return available(machine)?machine.signalOwner().redstoneMode+(machine.signalPort()?3:0):-1;
            }
            @Override public void set(int value) {}
        };
    }

    static boolean cycle(MachineLight machine) {
        if (!available(machine)) return false;
        var owner=machine.signalOwner();
        owner.redstoneMode=(owner.redstoneMode+1)%3;
        owner.setChanged();
        return true;
    }

    static boolean powered(Level level,BlockPos pos,Direction face) {
        var neighbor=pos.relative(face);
        return level.hasChunkAt(neighbor) && level.getSignal(neighbor,face)>0;
    }

    // 只采样所选竖直外壁紧邻的方块，包括贴在该面上的拉杆。
    static boolean powered(MachineLight machine,int[] sides) {
        var front=machine.getBlockState().getValue(Machines.FACING);
        var routes=FactoryPorts.routes(machine,front);
        if (routes==null) return false;
        var level=machine.getLevel();
        for (int i=2;i<routes.count();i++) {
            if (routes.mode(i)!=MachinePortState.REDSTONE) continue;
            var target=routes.neighbor(i);
            return level.hasChunkAt(target.pos()) && level.getSignal(target.pos(),target.face())>0;
        }
        return false;
    }

    static boolean connects(BlockEntity block,Direction face) {
        if (block instanceof Factories.Anchor anchor) {
            var port=FactoryPorts.port(anchor,face);
            return port!=null && port.mode()==MachinePortState.REDSTONE;
        }
        if (!(block instanceof MachineLight machine) || !available(machine)) return false;
        if (!machine.signalPort()) return true;
        if (machine instanceof ComputeServer.Entity server) return server.mode(face)==MachinePortState.REDSTONE;
        return false;
    }

    static void refreshWire(BlockEntity block,Direction face) {
        refreshWire(block.getLevel(),block.getBlockPos(),face);
    }

    static void refreshWire(Level level,BlockPos source,Direction face) {
        var pos=source.relative(face);
        if (level.hasChunkAt(pos) && level.getBlockState(pos).is(Blocks.REDSTONE_WIRE))
            level.neighborShapeChanged(face.getOpposite(),level.getBlockState(source),pos,source,Block.UPDATE_ALL,512);
    }
}
