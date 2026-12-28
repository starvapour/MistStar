package cn.miststar;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.ListTag;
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

    // 每个图标均由注册名重建。合成格至多九个图标共用一行，不发送物品数据或流体组件。
    static final class Rows extends ArrayList<Component> {
        final ListTag visuals=new ListTag();

        void item(ItemStack stack) {
            if (!stack.isEmpty()) icon("item",BuiltInRegistries.ITEM.getKey(stack.getItem()),stack.getCount());
        }

        void fluid(FluidStack stack) {
            if (!stack.isEmpty()) icon("fluid",BuiltInRegistries.FLUID.getKey(stack.getFluid()),stack.getAmount());
        }

        private void icon(String type,ResourceLocation id,int count) {
            var tag=new CompoundTag();
            tag.putInt("row",size());
            tag.putString(type,id.toString());
            tag.putInt("amount",count);
            visuals.add(tag);
        }

        void progress(int done,int total) {
            var tag=new CompoundTag();
            tag.putInt("row",size());
            tag.putFloat("progress",Math.clamp((float)done/total,0f,1f));
            visuals.add(tag);
        }
    }

    record Visual(int row,ItemStack item,FluidStack fluid,float progress) {}

    // 只发送玩家够得着的设备读数，保留翻译键和数量，不序列化容器或物品组件
    static boolean write(CompoundTag data,Player player,BlockEntity entity,Direction side) {
        if (!(player instanceof ServerPlayer) || entity==null || entity.isRemoved() || entity.getLevel()!=player.level()
                || !player.canInteractWithBlock(entity.getBlockPos(),0)) return false;
        var lines=lines(entity,side);
        if (lines.isEmpty()) return false;
        var payload=new CompoundTag();
        payload.put("lines",ROWS.encodeStart(NbtOps.INSTANCE,lines).getOrThrow());
        if (!lines.visuals.isEmpty()) payload.put("visuals",lines.visuals);
        data.put(KEY,payload);
        return true;
    }

    // 两个客户端插件分别保留上一份读数，连续渲染同一份响应时只解码一次
    static final class Reader {
        private Tag last;
        private List<Component> lines=List.of();

        private List<Visual> visuals=List.of();

        List<Visual> visuals() { return visuals; }

        List<Component> read(CompoundTag data) {
            var current=data.getCompound(KEY);
            if (!Objects.equals(current,last)) {
                last=current;
                lines=current.contains("lines")?ROWS.parse(NbtOps.INSTANCE,current.get("lines")).result().orElse(List.of()):List.of();
                var tags=current.getList("visuals",Tag.TAG_COMPOUND);
                var icons=new ArrayList<Visual>();
                for (int i=0;i<Math.min(tags.size(),32);i++) {
                    var v=tags.getCompound(i);
                    int row=v.getInt("row");
                    if (row<0 || row>=lines.size()) continue;
                    ItemStack item=ItemStack.EMPTY;
                    FluidStack fluid=FluidStack.EMPTY;
                    float progress=-1;
                    if (v.contains("progress")) progress=Math.clamp(v.getFloat("progress"),0f,1f);
                    else {
                        boolean isItem=v.contains("item");
                        var key=ResourceLocation.tryParse(v.getString(isItem?"item":"fluid"));
                        if (key==null) continue;
                        int amount=Math.max(1,v.getInt("amount"));
                        if (isItem) item=new ItemStack(BuiltInRegistries.ITEM.get(key),Math.min(amount,99));
                        else fluid=new FluidStack(BuiltInRegistries.FLUID.get(key),amount);
                    }
                    icons.add(new Visual(row,item,fluid,progress));
                }
                visuals=List.copyOf(icons);
            }
            return lines;
        }
    }

    static Rows lines(BlockEntity entity,Direction side) {
        var lines=new Rows();
        if (entity instanceof MachineEntity machine) machine(lines,machine,side);
        else if (entity instanceof GridPowerEntity unit) power(lines,unit,side);
        else if (entity instanceof PhaseTank.Vessel tank) tank(lines,tank);
        else if (entity instanceof HyperParticles.Vessel tank) {
            lines.add(tank.amount()==0?Component.translatable("tooltip.miststar.aggregation_tank.empty",HyperParticles.capacity())
                    :Component.translatable("tooltip.miststar.aggregation_tank",
                    Component.translatable("atlas.miststar."+tank.id()),tank.amount(),HyperParticles.capacity()));
        } else if (entity instanceof MetalTable.Grid table) grid(lines,table.input,0,table.input.getContainerSize());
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

    private static void stack(Rows lines,String key,ItemStack stack) {
        lines.item(stack);
        if (!stack.isEmpty()) lines.add(label(key,Component.translatable(stack.getDescriptionId()),stack.getCount()));
    }

    private static void grid(Rows lines,Container input,int first,int size) {
        int occupied=0;
        for (int i=0;i<size;i++) {
            var stack=input.getItem(first+i);
            if (!stack.isEmpty()) {
                lines.item(stack);
                occupied++;
            }
        }
        lines.add(label("table",occupied,size));
    }

    private static void machine(Rows lines,MachineEntity e,Direction side) {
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
        if (total>0) lines.progress(progress,total);
        lines.add(total>0?label("batch",status,progress*100L/total,progress,total):status);
        if (e.tier==0) lines.add(Component.translatable("menu.miststar.machine.wear",8-e.wear));
        if (e.tier>=2) lines.add(label("energy",e.energy,e.energyCapacity()));
        if (freezer && e.water>0) lines.fluid(new FluidStack(Fluids.WATER,e.water));
        if (freezer) lines.add(label("water",Component.translatable("machine.miststar.mode."+e.mode),e.water,e.fluidCapacity()));
        if (alloy && !marked) lines.add(label("unlocked"));
        if (locked!=null) lines.add(label("locked",Component.translatable(locked.output().getDescriptionId()),
                Component.translatable(switch (e.data.get(15)) {
                    case 1 -> "menu.miststar.machine.premix";
                    case 2 -> "block.miststar.factory_vacuum";
                    default -> "menu.miststar.machine.ratio";
                })));
        e.inspect(lines);
        if (e.assembler!=null) grid(lines,e,MachineAssembler.FIRST,MachineAssembler.SIZE);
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

    private static void tank(Rows lines,PhaseTank.Vessel tank) {
        int tier=tank.tier();
        lines.fluid(tank.contents());
        lines.add(PhaseTank.reading(tank.contents(),tier));
        if (tier<2) lines.add(Component.translatable(tier==0?"hint.miststar.tank_cold":"hint.miststar.tank_manual"));
        else {
            lines.add(label("ends",tank.mode(Direction.UP).label(),tank.mode(Direction.DOWN).label()));
            lines.add(Component.translatable(tier==2?"hint.miststar.tank_passive":"hint.miststar.tank_flow",
                    PhaseTank.rate(tank.gas(),tier)));
        }
    }

    private static void power(Rows lines,GridPowerEntity e,Direction side) {
        boolean renewable=false,tower=false;
        if (e.generator) {
            // 同一次读数只检查一次结构。已结算的余热须按原站型复工
            var line=Factories.inspect(e);
            renewable=PowerStation.renewable(line,e.kind);
            tower=line.id().equals("solar");
            var fuel=e.getItem(0);
            boolean station=!line.id().isEmpty();
            if (e.paused(line)) {
                lines.add(Component.translatable("menu.miststar.grid.paused").withStyle(ChatFormatting.YELLOW));
                lines.add(Component.translatable("menu.miststar.grid.rebuild",
                        Component.translatable("block.miststar.factory_"+e.station())));
            } else if (!e.condition().available()) lines.add(e.condition().label().copy().withStyle(ChatFormatting.YELLOW));
            else if (e.active()) {
                lines.add(station?label("online"):label("generating",e.output()));
                if (e.condition()==PowerStation.Condition.DIM) lines.add(e.condition().label());
            }
            else if (e.energy>=e.capacity()) lines.add(label("full"));
            else if (e.heat==0 && !PowerStation.renewable(line,e.kind) && !PowerStation.accepts(line,e.kind,fuel)) {
                lines.add(label("need_fuel"));
                if (line.id().equals("fusion")) lines.add(Component.translatable("menu.miststar.grid.fusion_fuel"));
            } else lines.add(label("ready"));
            if (station) {
                lines.add(label("station",Component.translatable("block.miststar.factory_"+line.id()),line.saving()+line.recovery()));
                lines.add(label("station_rates",PowerStation.production(line,e.kind,e.tier),PowerStation.rate(line,e.tier)));
            }
            if (e.heat>0) lines.add(Component.translatable("menu.miststar.grid.heat",e.heat));
            if (tower || e.water()>0) {
                if (e.water()>0) lines.fluid(new FluidStack(Fluids.WATER,e.water()));
                lines.add(label("water",Component.translatable("menu.miststar.grid.water"),e.water(),PowerTuning.waterCapacity()));
            }
            stack(lines,tower?"input":"fuel",fuel);
            if (e.inventory.getContainerSize()>2) stack(lines,"output",e.getItem(2));
        } else lines.add(label(e.active()?"transferring":"standby",e.rate()));
        lines.add(label("energy",e.energy,e.capacity()));
        stack(lines,"charge",e.getItem(1));
        int index=port(e,side);
        if (index<0) lines.add(label("front"));
        else lines.add(face(index,switch (e.sides[index]) {
            case 1 -> tower?Component.translatable("menu.miststar.grid.water"):renewable?label("no_fuel_port"):e.generator?label(e.pull?"fuel_pull":"fuel_in"):label(e.pull?"power_pull":"power_in");
            case 2 -> e.kind.equals("geothermal_generator")?label("bucket_output"):
                    e.push?Component.translatable("menu.miststar.grid.direct"):label("power_out");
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
