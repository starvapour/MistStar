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
                boolean inlet=MachinePorts.inputs(machine)>0 || machine.fluids.inlet;
                int mode=next(machine.sides[index],4,inlet,reverse);
                machine.setPort(index,mode);
                role=Component.translatable("menu.miststar.machine.port."+mode);
            } else if (entity instanceof GridPowerEntity grid) {
                var line=Factories.inspect(grid);
                boolean water=line.id().equals("solar");
                boolean inlet=!grid.generator || water || !PowerStation.renewable(line,grid.kind);
                int mode=next(grid.sides[index],3,inlet,reverse);
                grid.setPort(index,mode);
                role=switch (mode) {
                    case 1 -> water?Component.translatable("menu.miststar.grid.water"):
                            Component.translatable(grid.generator?"inspect.miststar.fuel_in":"inspect.miststar.power_in");
                    case 2 -> Component.translatable(grid.kind.equals("geothermal_generator")
                            ?"inspect.miststar.bucket_output":"inspect.miststar.power_out");
                    default -> Mode.OFF.label();
                };
            } else return false;
        }
        player.displayClientMessage(Component.translatable("inspect.miststar.port",side,role),true);
        level.gameEvent(player,GameEvent.BLOCK_CHANGE,pos);
        return true;
    }

    private static int next(int mode,int count,boolean inlet,boolean reverse) {
        int step=reverse?-1:1;
        int next=Math.floorMod(mode+step,count);
        return next==1 && !inlet?next+step:next;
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
