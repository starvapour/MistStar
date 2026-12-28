package cn.miststar;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

final class Inspect {
    private static final String KEY="miststar:inspection";
    private static final Codec<List<Component>> ROWS=ComponentSerialization.CODEC.listOf();

    record Target(Class<? extends BlockEntity> entity,Class<? extends Block> block) {}

    static List<Target> targets() {
        return List.of(new Target(MachineEntity.class,Machines.Processor.class),
                new Target(PhaseTank.Vessel.class,PhaseTank.class),
                new Target(HyperParticles.Vessel.class,HyperParticles.BLOCK.get().getClass()),
                new Target(MetalTable.Grid.class,MetalTable.class),
                new Target(GridPowerEntity.class,GridPower.Unit.class),
                new Target(ConduitEntity.class,Conduits.Pipe.class));
    }

    // 只发送玩家够得着的设备读数，保留翻译键和数量，不序列化容器或物品组件
    static boolean write(CompoundTag data,Player player,BlockEntity entity,Direction side) {
        if (!(player instanceof ServerPlayer) || entity==null || entity.isRemoved() || entity.getLevel()!=player.level()
                || !player.canInteractWithBlock(entity.getBlockPos(),0)) return false;
        var lines=lines(entity,side);
        if (lines.isEmpty()) return false;
        data.put(KEY,ROWS.encodeStart(NbtOps.INSTANCE,lines).getOrThrow());
        return true;
    }

    // 两个客户端插件分别保留上一份读数，连续渲染同一份响应时只解码一次
    static final class Reader {
        private Tag last;
        private List<Component> lines=List.of();

        List<Component> read(CompoundTag data) {
            var current=data.get(KEY);
            if (!Objects.equals(current,last)) {
                last=current;
                lines=current==null?List.of():ROWS.parse(NbtOps.INSTANCE,current).result().orElse(List.of());
            }
            return lines;
        }
    }

    static List<Component> lines(BlockEntity entity,Direction side) {
        var lines=new ArrayList<Component>();
        if (entity instanceof MachineEntity machine) machine(lines,machine,side);
        else if (entity instanceof GridPowerEntity unit) power(lines,unit,side);
        else if (entity instanceof PhaseTank.Vessel tank) tank(lines,tank);
        else if (entity instanceof HyperParticles.Vessel tank) {
            lines.add(tank.amount()==0?Component.translatable("tooltip.miststar.aggregation_tank.empty",HyperParticles.CAPACITY)
                    :Component.translatable("tooltip.miststar.aggregation_tank",
                    Component.translatable("atlas.miststar."+tank.id()),tank.amount(),HyperParticles.CAPACITY));
        } else if (entity instanceof MetalTable.Grid table) lines.add(grid(table.input,0,table.input.getContainerSize()));
        else if (entity instanceof ConduitEntity pipe) {
            var kind=pipe.pipe().kind;
            lines.add(label("flow",kind.reading(pipe.flow()),kind.reading(pipe.rate())));
            lines.add(label("port",Component.translatable("conduit.miststar."+side.getName()),pipe.mode(side).label()));
        }
        return lines;
    }

    private static MutableComponent label(String key,Object... args) {
        return Component.translatable("inspect.miststar."+key,args);
    }

    private static void stack(List<Component> lines,String key,ItemStack stack) {
        if (!stack.isEmpty()) lines.add(label(key,Component.translatable(stack.getDescriptionId()),stack.getCount()));
    }

    private static Component grid(Container input,int first,int size) {
        int occupied=0;
        for (int i=0;i<size;i++) if (!input.getItem(first+i).isEmpty()) occupied++;
        return label("table",occupied,size);
    }

    private static void machine(List<Component> lines,MachineEntity e,Direction side) {
        // 使用工作循环的配方和整批出料判定，换料后不沿用上批耗时
        int work=e.inspectionState();
        boolean freezer=e.kind.equals("freezer");
        boolean alloy=e.kind.equals("alloy") && e.tier>=3;
        boolean marked=alloy && e.data.get(14)>=0;
        var locked=marked?e.locked():null;
        String state;
        if (marked && locked==null) state="missing_lock";
        else if (work==-1) state="blocked";
        else if (work==-2 || work==0 && freezer && e.mode<4 && e.water<1000) state="need_water";
        else if (work<=0) state="need_input";
        else if (e.tier>=2 && !e.sufficientPower()) state="need_power";
        else if (e.active) state="running";
        else state=e.tier<2?"crank":"ready";
        var status=label(state).withStyle(switch (state) {
            case "running","ready" -> ChatFormatting.GREEN;
            case "blocked","missing_lock","need_power" -> ChatFormatting.RED;
            default -> ChatFormatting.YELLOW;
        });
        // 输出受阻、断电会暂停当前批次，缺水或缺料时不展示上批残留的工时
        int total=work>0?work:work==-1 && e.progress>0?e.duration:0;
        int progress=e.duration==total?e.progress:0;
        lines.add(total>0?label("batch",status,progress*100L/total,progress,total):status);
        if (e.tier==0) lines.add(Component.translatable("menu.miststar.machine.wear",8-e.wear));
        if (e.tier>=2) lines.add(label("energy",e.energy,MachineEntity.CAPACITY));
        if (freezer) lines.add(label("water",Component.translatable("machine.miststar.mode."+e.mode),e.water,MachineEntity.WATER));
        if (alloy && !marked) lines.add(label("unlocked"));
        if (locked!=null) lines.add(label("locked",Component.translatable(locked.output().getDescriptionId()),
                Component.translatable(switch (e.data.get(15)) {
                    case 1 -> "menu.miststar.machine.premix";
                    case 2 -> "block.miststar.factory_vacuum";
                    default -> "menu.miststar.machine.ratio";
                })));
        e.inspect(lines);
        if (e.assembler!=null) lines.add(grid(e,MachineAssembler.FIRST,MachineAssembler.SIZE));
        else {
            stack(lines,"input",e.getItem(0));
            stack(lines,"input",e.getItem(1));
        }
        stack(lines,"output",e.getItem(2));
        if (e.tier<2) return;
        stack(lines,"supply",e.getItem(3));
        int index=port(e,side);
        if (index<0) lines.add(label("front"));
        else {
            int mode=e.sides[index];
            var role=mode==1 && e.pull?PhaseTank.Mode.PULL.label():mode==2 && e.push?PhaseTank.Mode.PUSH.label()
                    :Component.translatable("menu.miststar.machine.port."+mode);
            lines.add(face(index,role));
        }
    }

    private static void tank(List<Component> lines,PhaseTank.Vessel tank) {
        int tier=tank.tier();
        lines.add(PhaseTank.reading(tank.contents(),tier));
        if (tier<2) lines.add(Component.translatable(tier==0?"hint.miststar.tank_cold":"hint.miststar.tank_manual"));
        else {
            lines.add(label("ends",tank.mode(Direction.UP).label(),tank.mode(Direction.DOWN).label()));
            lines.add(Component.translatable(tier==2?"hint.miststar.tank_passive":"hint.miststar.tank_flow",
                    PhaseTank.rate(tank.gas(),tier)));
        }
    }

    private static void power(List<Component> lines,GridPowerEntity e,Direction side) {
        if (e.generator) {
            // 同一次读数只检查一次结构。已结算的余热须按原站型复工
            var line=Factories.inspect(e);
            var fuel=e.getItem(0);
            boolean station=!line.id().isEmpty();
            if (e.paused(line)) {
                lines.add(Component.translatable("menu.miststar.grid.paused").withStyle(ChatFormatting.YELLOW));
                lines.add(Component.translatable("menu.miststar.grid.rebuild",
                        Component.translatable("block.miststar.factory_"+e.station())));
            } else if (e.active()) lines.add(station?label("online"):label("generating",PowerStation.production(line,e.tier)));
            else if (e.energy>=e.capacity()) lines.add(label("full"));
            else if (e.heat==0 && !PowerStation.accepts(line,fuel)) {
                lines.add(label("need_fuel"));
                if (line.id().equals("fusion")) lines.add(Component.translatable("menu.miststar.grid.fusion_fuel"));
            } else lines.add(label("ready"));
            if (station) {
                lines.add(label("station",Component.translatable("block.miststar.factory_"+line.id()),line.saving()+line.recovery()));
                lines.add(label("station_rates",PowerStation.production(line,e.tier),PowerStation.rate(line,e.tier)));
            }
            if (e.heat>0) lines.add(Component.translatable("menu.miststar.grid.heat",e.heat));
            stack(lines,"fuel",fuel);
        } else lines.add(label(e.active()?"transferring":"standby",e.rate()));
        lines.add(label("energy",e.energy,e.capacity()));
        stack(lines,"charge",e.getItem(1));
        int index=port(e,side);
        if (index<0) lines.add(label("front"));
        else lines.add(face(index,switch (e.sides[index]) {
            case 1 -> e.generator?label(e.pull?"fuel_pull":"fuel_in"):label(e.pull?"power_pull":"power_in");
            case 2 -> e.push?Component.translatable("menu.miststar.grid.direct"):label("power_out");
            default -> PhaseTank.Mode.OFF.label();
        }));
    }

    private static int port(BlockEntity e,Direction side) {
        var front=e.getBlockState().getValue(Machines.FACING);
        for (int i=0;i<5;i++) if (MachinePorts.side(front,i)==side) return i;
        return -1;
    }

    private static Component face(int index,Component role) {
        return label("port",Component.translatable("menu.miststar.machine.side."+(9+index)),role);
    }
}
