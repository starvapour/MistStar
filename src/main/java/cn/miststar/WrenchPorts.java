package cn.miststar;

import cn.miststar.PhaseTank.Mode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;

final class WrenchPorts {
    private WrenchPorts() {}

    static boolean rocket(BlockState state) {
        if (state.getBlock() instanceof Rocket.Control control) return !Rocket.LANDER.equals(control.id);
        return state.getBlock() instanceof Rocket.Part && state.is(Rocket.block("rocket_foundation"));
    }

    static boolean cycle(ServerPlayer player,BlockPos pos,Direction face,boolean reverse) {
        var level=player.serverLevel();
        if (face==null || !level.hasChunkAt(pos) || !player.isAlive() || player.isSpectator() || !player.mayBuild()
                || !player.canInteractWithBlock(pos,0) || !level.mayInteract(player,pos)) return false;
        var state=level.getBlockState(pos);
        if (rocket(state)) {
            var port=RocketPorts.port(level,pos,face);
            if (port==null || port.core().isRemoved()) return refuse(player,"rocket_unavailable");
            var core=port.core();
            if (!level.mayInteract(player,core.getBlockPos())) return refuse(player,"protected");
            var options=RocketPorts.options(core.pad);
            int index=port.index(),current=port.mode(),mode=current;
            do mode=options.next(mode,reverse);
            while (mode!=0 && !core.ports.allowed(index,mode));
            if (mode==current) return refuse(player,"factory_occupied");
            if (!core.ports.configure(index,mode)) return refuse(player,"rocket_unavailable");
            var side=index<2?MachinePorts.sideName(core,index):Component.translatable("conduit.miststar."+face.getName());
            return changed(player,pos,side,MachinePortState.describe(mode));
        }
        // 底座没有方块实体。只按实际命中面查归属，额外端口没有核心侧面编号。
        FactoryPorts.Port port=null;
        if (state.getBlock() instanceof Factories.Module) {
            port=FactoryPorts.port(level,pos,face);
            if (port==null) return refuse(player,"factory_unavailable");
            if (!level.mayInteract(player,port.core().getBlockPos())) return refuse(player,"protected");
        }
        var entity=port==null?level.getBlockEntity(pos):port.core();
        if (entity==null || entity.isRemoved()) return refuse(player,"unavailable");
        if (port==null && access(entity,face)==Access.FIXED) return refuse(player,"factory_unavailable");
        Component side,role;
        if (entity instanceof PhaseTank.Vessel tank) {
            if (tank.tier()<2 || face.getAxis()!=Direction.Axis.Y) return refuse(player,"unavailable");
            var mode=next(tank.mode(face),reverse);
            tank.setMode(face,mode);
            MachinePortState.changed(tank,face==Direction.UP?0:1);
            side=Component.translatable("conduit.miststar."+face.getName());
            role=mode.label();
        } else {
            if (!(entity.getBlockState().getBlock() instanceof Machines.Housing housing) || housing.tier<2)
                return refuse(player,"unavailable");
            int index;
            if (port!=null) {
                index=port.index();
                side=Component.translatable("conduit.miststar."+face.getName());
            } else {
                index=MachinePorts.index(entity,face);
                if (index<0) return refuse(player,"unavailable");
                side=MachinePorts.sideName(entity,index);
            }
            boolean signal=port!=null && housing.tier>=3 && housing.tier<=5 && face.getAxis().isHorizontal();
            if (entity instanceof MachineEntity machine) {
                var options=machine.portOptions.withCompute(ComputeNetwork.requires(machine));
                int mode=next(options,machine,port,index,port==null?machine.shownPort(index):port.mode(),reverse,signal);
                if (mode<0) return refuse(player,"factory_occupied");
                if (port==null) machine.setPort(index,mode);
                else FactoryPorts.configure(port,mode);
                role=MachinePortState.describe(mode,machine.pull,machine.push);
            } else if (entity instanceof ComputeServer.Entity server) {
                if (!ComputeServer.usable(server.tier) || !server.exterior(face)) return refuse(player,"unavailable");
                int mode=server.nextPort(index,reverse);
                server.setPort(index,mode);
                role=MachinePortState.describe(mode);
            } else if (entity instanceof PipeAssembler.Entity assembler) {
                if (assembler.tier>5) return refuse(player,"unavailable");
                role=MachinePortState.describe(assembler.cycle(index,reverse));
            } else if (entity instanceof LogisticsDriver.Entity driver) {
                int mode=driver.cycle(index,reverse);
                role=mode==1?LogisticsDriver.label("pipe"):Component.translatable("menu.miststar.machine.port."+mode);
            } else if (entity instanceof GridPowerEntity grid) {
                if (!grid.canHandleFluid()) return refuse(player,"busy");
                var line=Factories.inspect(grid);
                int mode=next(grid.portOptions(line),grid,port,index,port==null?grid.portMode(index,line):port.mode(),reverse,signal);
                if (mode<0) return refuse(player,"factory_occupied");
                if (port==null) grid.setPort(index,mode);
                else FactoryPorts.configure(port,mode);
                role=MachinePortState.describe(grid,line,mode);
            } else return refuse(player,"unavailable");
        }
        return changed(player,pos,side,role);
    }

    private static boolean changed(ServerPlayer player,BlockPos pos,Component side,Component role) {
        player.displayClientMessage(Component.translatable("inspect.miststar.port",side,role),true);
        player.serverLevel().gameEvent(player,GameEvent.BLOCK_CHANGE,pos);
        return true;
    }

    // 成型后只有核心的顶底面仍是原机接口。辅机与核心的水平面不能改动映射到别处的配置。
    enum Access { SINGLE, CORE, FIXED }

    static Access access(BlockEntity machine,Direction face) {
        if (!(machine instanceof MachineEntity || machine instanceof GridPowerEntity) || machine.getLevel()==null
                || !FactoryPorts.member(machine.getLevel(),machine.getBlockPos())) return Access.SINGLE;
        return face!=null && face.getAxis().isVertical() && Factories.workingPlan(machine)!=null?Access.CORE:Access.FIXED;
    }

    private static int next(MachinePortState options,BlockEntity machine,FactoryPorts.Port port,int index,
                            int current,boolean reverse,boolean signal) {
        int mode=current;
        do mode=options.next(mode,reverse,signal);
        while (mode!=0 && !(port==null?FactoryPorts.allowed(machine,index,mode):FactoryPorts.allowed(port,mode)));
        return mode==0 && options.current(current)==0?-1:mode;
    }

    private static boolean refuse(ServerPlayer player,String reason) {
        player.displayClientMessage(Component.translatable("wrench.miststar."+reason),true);
        return false;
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
