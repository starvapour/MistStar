package cn.miststar;

import cn.miststar.PhaseTank.Mode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.gameevent.GameEvent;

final class WrenchPorts {
    private WrenchPorts() {}

    static boolean cycle(ServerPlayer player,BlockPos pos,Direction face,boolean reverse) {
        var level=player.serverLevel();
        if (face==null || !level.hasChunkAt(pos)) return false;
        var entity=level.getBlockEntity(pos);
        if (entity==null || entity.isRemoved()) return false;
        if (entity instanceof Factories.Anchor anchor) {
            var port=FactoryPorts.port(anchor,face);
            if (port==null || !level.mayInteract(player,port.core().getBlockPos())) return false;
            entity=port.core();
            face=port.side();
        }
        Component side,role;
        if (entity instanceof PhaseTank.Vessel tank) {
            if (tank.tier()<2 || face.getAxis()!=Direction.Axis.Y) return false;
            var mode=next(tank.mode(face),reverse);
            tank.setMode(face,mode);
            MachinePortState.changed(tank,face==Direction.UP?0:1);
            side=Component.translatable("conduit.miststar."+face.getName());
            role=mode.label();
        } else {
            if (!(entity.getBlockState().getBlock() instanceof Machines.Housing housing) || housing.tier<2) return false;
            var front=entity.getBlockState().getValue(Machines.FACING);
            if (face==front) return false;
            int index=0;
            while (MachinePorts.side(front,index)!=face) index++;
            side=Component.translatable("menu.miststar.machine.side."+(9+index));
            if (entity instanceof MachineEntity machine) {
                int mode=machine.portOptions.withCompute(ComputeNetwork.requires(machine)).next(machine.shownPort(index),reverse,index!=2 && machine.signalPort());
                machine.setPort(index,mode);
                role=MachinePortState.describe(mode);
            } else if (entity instanceof ComputeServer.Entity server) {
                if (!ComputeServer.usable(server.tier) || !server.exterior(face)) return false;
                int mode=server.portOptions().next(server.side(index),reverse,server.signalPort());
                server.setPort(index,mode);
                role=MachinePortState.describe(mode);
            } else if (entity instanceof PipeAssembler.Entity assembler) {
                if (assembler.tier>5) return false;
                role=MachinePortState.describe(assembler.cycle(index,reverse));
            } else if (entity instanceof LogisticsDriver.Entity driver) {
                int mode=driver.cycle(index,reverse);
                role=mode==1?LogisticsDriver.label("pipe"):Component.translatable("menu.miststar.machine.port."+mode);
            } else if (entity instanceof GridPowerEntity grid) {
                var line=Factories.inspect(grid);
                int mode=grid.portOptions(line).next(grid.portMode(index,line),reverse,grid.signalFace(index,line));
                grid.setPort(index,mode);
                role=MachinePortState.describe(grid,line,mode);
            } else return false;
        }
        player.displayClientMessage(Component.translatable("inspect.miststar.port",side,role),true);
        level.gameEvent(player,GameEvent.BLOCK_CHANGE,pos);
        return true;
    }

    // 主动收发只在面板设置。扳手以原来的输送方向为起点。
    private static Mode next(Mode mode,boolean reverse) {
        return switch (mode) {
            case OFF -> reverse?Mode.BOTH:Mode.INPUT;
            case INPUT,PULL -> reverse?Mode.OFF:Mode.OUTPUT;
            case OUTPUT,PUSH -> reverse?Mode.INPUT:Mode.BOTH;
            case BOTH -> reverse?Mode.OUTPUT:Mode.OFF;
        };
    }
}
