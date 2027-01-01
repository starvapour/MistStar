package cn.miststar;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

final class Inspect {
    private static final String KEY="miststar:inspection";
    private static final Codec<List<Component>> ROWS=ComponentSerialization.CODEC.listOf();

    record Target(Class<? extends BlockEntity> entity,Class<? extends Block> block) {}

    static List<Target> targets() {
        return List.of(new Target(MachineEntity.class,Machines.Processor.class),
                new Target(Factories.Anchor.class,Factories.Module.class),
                new Target(RocketCore.class,Rocket.Part.class),
                new Target(ResearchCore.class,Research.Part.class),
                new Target(PhaseTank.Vessel.class,PhaseTank.class),
                new Target(HyperParticles.Vessel.class,HyperParticles.BLOCK.get().getClass()),
                new Target(MetalTable.Grid.class,MetalTable.class),
                new Target(GridPowerEntity.class,GridPower.Unit.class),
                new Target(LogisticsDriver.Entity.class,LogisticsDriver.Unit.class),
                new Target(ComputeServer.Entity.class,ComputeServer.Unit.class),
                new Target(PipeAssembler.Entity.class,PipeAssembler.Unit.class),
                new Target(ConduitEntity.class,Conduits.Pipe.class));
    }

    static List<Class<? extends Block>> extraBlocks() {
        return List.of(Storage.Unit.class,ColliderShell.class,Lander.Shell.class);
    }

    // 每个图标均由注册名重建，按槽标记实际原料，不发送物品数据或流体组件
    static final class Rows extends ArrayList<Component> {
        final ListTag visuals=new ListTag();
        private Component title;
        private ItemStack icon;

        void heading(Component name,ItemStack stack) {
            title=name;
            icon=stack;
        }

        void heading(BlockEntity core) {
            var block=core.getBlockState().getBlock();
            heading(block.getName(),new ItemStack(block));
        }

        void item(ItemStack stack) { item(stack,false); }

        void item(ItemStack stack,boolean input) {
            if (stack.isEmpty()) return;
            icon("item",BuiltInRegistries.ITEM.getKey(stack.getItem()),stack.getCount(),input);
            int channels=BundleParts.mask(stack);
            if (Integer.bitCount(channels)>=2) visuals.getCompound(visuals.size()-1).putInt("Channels",channels);
        }

        void fluid(FluidStack stack) { fluid(stack,false); }

        void fluid(FluidStack stack,boolean input) {
            if (!stack.isEmpty()) icon("fluid",BuiltInRegistries.FLUID.getKey(stack.getFluid()),stack.getAmount(),input);
        }

        private void icon(String type,ResourceLocation id,int count,boolean input) {
            var tag=new CompoundTag();
            tag.putInt("row",size());
            tag.putString(type,id.toString());
            tag.putInt("amount",count);
            if (input) tag.putBoolean("input",true);
            visuals.add(tag);
        }

        void progress(long done,long total) {
            var tag=new CompoundTag();
            tag.putInt("row",size());
            tag.putFloat("progress",Math.clamp((float)done/total,0f,1f));
            visuals.add(tag);
        }
    }

    record Visual(int row,ItemStack item,FluidStack fluid,float progress,int amount,boolean input) {}

    static boolean write(CompoundTag data,Player player,BlockEntity entity,Direction side) {
        return entity!=null && !entity.isRemoved() && entity.getLevel()==player.level()
                && writeAt(data,player,entity.getBlockPos(),side);
    }

    // 触及距离只看实际命中格，服务端从该格反查已成型的机器，不接受客户端指定主控
    static boolean writeAt(CompoundTag data,Player player,BlockPos hit,Direction side) {
        var level=player.level();
        if (!(player instanceof ServerPlayer) || !player.canInteractWithBlock(hit,0) || !VaporCloud.loaded(level,hit)) return false;
        var state=level.getBlockState(hit);
        var block=state.getBlock();
        Rows rows;
        if (block instanceof Storage.Unit) rows=storage(level,hit);
        else if (block instanceof ColliderShell) {
            rows=new Rows();
            var core=ColliderShell.owner(level,hit);
            if (core!=null) research(rows,core,false);
        } else if (block instanceof Lander.Shell || block instanceof Rocket.Part && !(block instanceof Rocket.Control)) {
            rows=new Rows();
            var core=block instanceof Lander.Shell?Lander.owner(level,hit,state)
                    :block instanceof RocketShell?RocketShell.owner(level,hit):RocketPorts.controller(level,hit);
            if (core!=null && (core.lander || core.formed())) rocket(rows,core,hit,side);
        } else if (block instanceof Factories.Module || block instanceof Machines.Processor || block instanceof GridPower.Unit) {
            var plant=InspectFactory.find(level,hit);
            if (plant==null) rows=block instanceof Factories.Module?new Rows():lines(level.getBlockEntity(hit),side);
            else rows=factory(level,hit,side,plant);
        } else rows=lines(level.getBlockEntity(hit),side);
        if (!encode(data,rows)) return false;
        var payload=data.getCompound(KEY);
        payload.putLong("hit",hit.asLong());
        payload.putString("world",level.dimension().location().toString());
        payload.putInt("state",Block.getId(state));
        payload.putByte("side",(byte)side.ordinal());
        return true;
    }

    // 移动准星、切换维度和拆机后不能复用上一个目标的标题、图标或接口
    static boolean matches(CompoundTag data,Level level,BlockPos pos,Direction side) {
        if (!data.contains(KEY)) return false;
        var payload=data.getCompound(KEY);
        return payload.getLong("hit")==pos.asLong() && payload.getByte("side")==side.ordinal()
                && payload.getString("world").equals(level.dimension().location().toString())
                && VaporCloud.loaded(level,pos) && payload.getInt("state")==Block.getId(level.getBlockState(pos));
    }

    static Component title(CompoundTag data) {
        var name=data.getCompound(KEY).get("title");
        return name==null?null:ComponentSerialization.CODEC.parse(NbtOps.INSTANCE,name).result().orElse(null);
    }

    static ItemStack icon(CompoundTag data) {
        var payload=data.getCompound(KEY);
        if (!payload.contains("icon")) return ItemStack.EMPTY;
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(payload.getString("icon"))));
    }

    private static Rows factory(Level level,BlockPos pos,Direction side,InspectFactory plant) {
        var core=plant.core();
        boolean main=pos.equals(core.getBlockPos());
        var rows=lines(core,main?side:null);
        rows.heading(plant.title(),plant.icon());
        if (main) return rows;
        var port=FactoryPorts.port(level,pos,side);
        if (port==null) rows.add(fixed(side));
        else if (core instanceof MachineEntity machine)
            rows.add(adjustable(side,MachinePortState.describe(port.mode(),machine.pull,machine.push)));
        else if (core instanceof GridPowerEntity grid)
            rows.add(adjustable(side,MachinePortState.describe(grid,Factories.inspect(grid),port.mode())));
        return rows;
    }

    private static Component adjustable(Direction side,Component role) {
        return label("port",Component.translatable("conduit.miststar."+side.getName()),label("adjustable",role));
    }

    static boolean encode(CompoundTag data,Rows lines) {
        if (lines.isEmpty() && lines.title==null) return false;
        var payload=new CompoundTag();
        if (lines.title!=null) {
            payload.put("title",ComponentSerialization.CODEC.encodeStart(NbtOps.INSTANCE,lines.title).getOrThrow());
            payload.putString("icon",BuiltInRegistries.ITEM.getKey(lines.icon.getItem()).toString());
        }
        payload.put("lines",ROWS.encodeStart(NbtOps.INSTANCE,lines).getOrThrow());
        if (!lines.visuals.isEmpty()) payload.put("visuals",lines.visuals);
        data.put(KEY,payload);
        return true;
    }

    // 两个客户端插件分别保留上一份读数，连续渲染同一份响应时只解码一次
    static final class Reader {
        private Tag last;
        private record View(List<Component> lines,List<Visual> visuals,int materialsRow) {}
        private View detail=new View(List.of(),List.of(),-1),compact,current=detail;

        List<Visual> visuals() { return current.visuals; }
        int materialsRow() { return current.materialsRow; }

        List<Component> read(CompoundTag data) { return read(data,true); }

        List<Component> read(CompoundTag data,boolean expanded) {
            var payload=data.getCompound(KEY);
            if (!Objects.equals(payload,last)) {
                last=payload;
                var lines=payload.contains("lines")?ROWS.parse(NbtOps.INSTANCE,payload.get("lines")).result().orElse(List.of()):List.<Component>of();
                var tags=payload.getList("visuals",Tag.TAG_COMPOUND);
                var icons=new ArrayList<Visual>();
                boolean hasInputs=false;
                for (int i=0;i<Math.min(tags.size(),32);i++) {
                    var v=tags.getCompound(i);
                    int row=v.getInt("row");
                    if (row<0 || row>=lines.size()) continue;
                    ItemStack item=ItemStack.EMPTY;
                    FluidStack fluid=FluidStack.EMPTY;
                    float progress=-1;
                    int amount=0;
                    if (v.contains("progress")) progress=Math.clamp(v.getFloat("progress"),0f,1f);
                    else {
                        boolean isItem=v.contains("item");
                        var key=ResourceLocation.tryParse(v.getString(isItem?"item":"fluid"));
                        if (key==null) continue;
                        amount=Math.max(1,v.getInt("amount"));
                        if (isItem) {
                            item=new ItemStack(BuiltInRegistries.ITEM.get(key),Math.min(amount,99));
                            if (v.contains("Channels")) BundleParts.appearance(item,BundleParts.mask(v));
                        } else fluid=new FluidStack(BuiltInRegistries.FLUID.get(key),amount);
                    }
                    boolean input=v.getBoolean("input") && (!item.isEmpty() || !fluid.isEmpty());
                    hasInputs|=input;
                    icons.add(new Visual(row,item,fluid,progress,amount,input));
                }
                detail=new View(lines,List.copyOf(icons),-1);
                compact=hasInputs?null:detail;
            }
            if (!expanded && compact==null) compact=collapse(detail);
            current=expanded?detail:compact;
            return current.lines;
        }

        // 进料仓和物品格之间可能夹着出料、故障等读数。仅合并原料行，保留各槽顺序、数量和其余行的图标。
        private static View collapse(View detail) {
            var rows=new ArrayList<Component>();
            var icons=new ArrayList<Visual>();
            int[] map=new int[detail.lines.size()];
            for (var v:detail.visuals) if (v.input) map[v.row]=-1;
            int header=-1;
            for (int i=0;i<map.length;i++) {
                if (map[i]<0) {
                    if (header<0) {
                        header=rows.size();
                        rows.add(label("materials"));
                    }
                    map[i]=header;
                } else {
                    map[i]=rows.size();
                    rows.add(detail.lines.get(i));
                }
            }
            for (var v:detail.visuals) icons.add(new Visual(map[v.row],v.item,v.fluid,v.progress,v.amount,v.input));
            return new View(List.copyOf(rows),List.copyOf(icons),header);
        }
    }

    static Component serverBlocker(int energy,int water,int steam,int tank) {
        return serverBlocker(energy,water,steam,tank,false,false);
    }

    static Component serverBlocker(int energy,int water,int steam,int tank,boolean deep,boolean mixed) {
        if (mixed) return ComputeServer.label("mixed");
        if (energy==0) return ComputeServer.label("empty");
        if (deep && tank>0 && steam>=tank) return ComputeServer.label("gas_full");
        if (deep && tank>0 && water==0) return ComputeServer.label("no_coolant");
        if (tank>0 && steam>=tank) return Component.translatable("menu.miststar.grid.condition.steam_full");
        if (tank>0 && water==0) return ComputeServer.label("no_water");
        return null;
    }

    static Rows lines(BlockEntity entity,Direction side) {
        if (entity instanceof StorageCore || entity instanceof StoragePort)
            return storage(entity.getLevel(),entity.getBlockPos());
        var lines=new Rows();
        if (entity instanceof MachineEntity machine) machine(lines,machine,side);
        else if (entity instanceof RocketCore core) rocket(lines,core,core.getBlockPos(),side);
        else if (entity instanceof ResearchCore core) research(lines,core,false);
        else if (entity instanceof ResearchNode node) {
            var core=node.owner();
            if (core!=null && core.formed() && node.getBlockState().getValue(Research.FORMED))
                research(lines,core,node.dataPort(side));
        } else if (entity instanceof GridPowerEntity unit) power(lines,unit,side);
        else if (entity instanceof LogisticsDriver.Entity driver) driver(lines,driver,side);
        else if (entity instanceof ComputeServer.Entity server) {
            if (!server.assembled() || !server.intact()) return lines;
            if (server.shape!=ComputeServer.Shape.SINGLE)
                lines.heading(server.shape.title(),new ItemStack(Machines.item(ComputeServer.ids().get(server.tier))));
            if (!ComputeServer.usable(server.tier)) lines.add(ComputeServer.label(server.tier==6?"ice":"dummy"));
            else {
                int flow=server.flow(),energy=server.totalStored();
                lines.add(ComputeServer.label("load",flow,server.limit()));
                if (server.limit()==0) lines.add(ComputeServer.label("no_chip"));
                lines.add(label("energy",energy,server.totalCapacity()));
                boolean enabled=server.redstoneAllowed();
                if (!enabled) lines.add(redstoneStop());
                if (server.cooling()) {
                    int water=server.water(),steam=server.steam(),capacity=server.coolantCapacity();
                    var medium=server.medium(true);
                    var blocker=serverBlocker(energy,water,steam,capacity,server.tier>=4,server.mixed());
                    if (enabled && flow==0 && blocker!=null) lines.add(blocker);
                    var liquid=new FluidStack(medium.fluid(true),Math.max(1,water));
                    if (water>0) lines.fluid(liquid);
                    if (server.tier>=4 && !server.mixed()) lines.add(ComputeServer.label("boost",medium.bonus(server.enhanced())));
                    lines.add(server.tier>=4?Component.translatable("machine.miststar.reservoir_in",liquid.getHoverName(),water,capacity)
                            :Component.translatable("menu.miststar.grid.steam_water",water,capacity));
                    var gas=new FluidStack(server.medium(false).fluid(false),Math.max(1,steam));
                    if (steam>0) lines.fluid(gas);
                    lines.add(Component.translatable("machine.miststar.reservoir_out",gas.getHoverName(),steam,capacity));
                }
                int index=MachinePorts.index(server,side);
                lines.add(index<0?label("front"):face(server,index,server.portOptions().labels(server.mode(side),channel->switch (channel) {
                    case 1 -> server.tier>=4?ComputeServer.label(server.pull?"pull_coolant":"coolant_in")
                            :Component.translatable(server.pull?"menu.miststar.grid.pull_water":"menu.miststar.grid.water");
                    case 2 -> server.tier>=4?ComputeServer.label(server.push?"push_gas":"gas_out")
                            :Component.translatable(server.push?"menu.miststar.server.push_steam":"menu.miststar.grid.steam_out");
                    default -> MachinePortState.describe(channel);
                })));
            }
        } else if (entity instanceof PipeAssembler.Entity assembler) {
            if (assembler.progress>0 || assembler.active()) lines.progress(assembler.progress,assembler.duration());
            lines.add(PipeAssembler.label(assembler.split?"split":"assemble"));
            if (!assembler.redstoneAllowed()) lines.add(redstoneStop());
            if (assembler.tier==0) lines.add(Component.translatable("menu.miststar.machine.wear",8-assembler.wear));
            if (assembler.tier==1) fuel(lines,assembler.inventory.getItem(10),true,assembler.burnTime,assembler.burnDuration);
            if (assembler.tier>=2) {
                lines.add(label("energy",assembler.energy,assembler.capacity()));
                int index=MachinePorts.index(assembler,side);
                lines.add(index<0?label("front"):face(assembler,index,MachinePortState.describe(assembler.sides[index],assembler.pull,assembler.push)));
            }
            for (int i=0;i<10;i++) stack(lines,i<5?"input":"output",assembler.inventory.getItem(i));
        } else if (entity instanceof PhaseTank.Vessel tank) tank(lines,tank);
        else if (entity instanceof HyperParticles.Vessel tank) {
            lines.add(tank.amount()==0?Component.translatable("tooltip.miststar.aggregation_tank.empty",HyperParticles.capacity())
                    :Component.translatable("tooltip.miststar.aggregation_tank",
                    Component.translatable("atlas.miststar."+tank.id()),tank.amount(),HyperParticles.capacity()));
        } else if (entity instanceof MetalTable.Grid table) grid(lines,table.input,0,table.input.getContainerSize());
        else if (entity instanceof ConduitEntity pipe) {
            var kind=pipe.pipe().kind;
            if (kind==Conduits.Kind.BUNDLE) {
                for (var channel:Conduits.Kind.values()) {
                    if (channel==kind) continue;
                    var lane=pipe.lane(channel);
                    if (lane!=null) lines.add(label("lane",channel.label(),channel.reading(lane.flow()),channel.reading(lane.rate())));
                }
            } else lines.add(label("flow",kind.reading(pipe.flow()),kind.reading(pipe.rate())));
            var mode=pipe.mode(side);
            var label=(kind.signal() || kind==Conduits.Kind.BUNDLE) && mode==PhaseTank.Mode.BOTH
                    ?Component.translatable("conduit.miststar.connected"):mode.label();
            lines.add(label("port",Component.translatable("conduit.miststar."+side.getName()),label));
        }
        int demand=ComputeNetwork.demand(entity);
        if (demand>0) lines.add(label("compute",ComputeNetwork.received(entity),demand));
        return lines;
    }

    private static void driver(Rows lines,LogisticsDriver.Entity e,Direction side) {
        // 与菜单共用判定，不能把转子停机后的惯性转动计为成功转运。
        boolean electric=e.tier>=2;
        int connected=e.connected(),cost=electric?e.cost():0,energy=electric?e.energy:0;
        lines.add(!e.redstoneAllowed()?redstoneStop():LogisticsDriver.status(e.batches,connected,energy,cost).copy().withStyle(
                e.active()?ChatFormatting.GREEN:connected==0?ChatFormatting.YELLOW:
                        energy<cost?ChatFormatting.RED:ChatFormatting.GRAY));
        if (connected>0) lines.add(LogisticsDriver.label("connected",connected));
        if (e.tier==0) {
            if (connected>0 && !e.turning()) lines.add(label("crank"));
            lines.progress(8-e.wear,8);
            lines.add(LogisticsDriver.label("wear",8-e.wear));
        } else if (e.tier==1) {
            var stack=e.inventory.getItem(0);
            int burn=LogisticsDriver.Entity.burnValue(stack);
            if (connected>0 && !e.turning()
                    && e.burnTime+(long)burn*stack.getCount()<LogisticsDriver.Entity.INTERVAL)
                lines.add(Component.translatable("menu.miststar.machine.stone_drive"));
            fuel(lines,stack,burn>0,e.burnTime,e.burnDuration);
        } else {
            int capacity=e.capacity();
            lines.progress(energy,capacity);
            lines.add(label("energy",energy,capacity));
            lines.add(LogisticsDriver.label("cost",cost));
            stack(lines,"supply",e.inventory.getItem(0));
        }
        int index=MachinePorts.index(e,side);
        if (index<0) lines.add(label("front"));
        else {
            int mode=e.mode(side);
            lines.add(face(e,index,mode==1?LogisticsDriver.label("pipe"):
                    Component.translatable("menu.miststar.machine.port."+mode)));
        }
    }

    private static Rows storage(Level level,BlockPos pos) {
        var lines=new Rows();
        if (level==null || level.isClientSide || !VaporCloud.loaded(level,pos)) return lines;
        var state=level.getBlockState(pos);
        if (!(state.getBlock() instanceof Storage.Unit unit)) return lines;
        var core=state.getValue(Storage.FORMED)?StorageStructure.find(level,pos):null;
        if (core==null || !core.formed || core.tier!=unit.tier || core.workingTier() && !core.operational()) {
            lines.add(StorageMenu.label("unformed"));
            return lines;
        }
        lines=storageView(core,false);
        var part=Storage.Part.valueOf(core.kind.name());
        lines.heading(StorageMenu.kindName(core.kind),new ItemStack(Machines.item(Storage.id(part,core.tier))));
        if (unit.part==Storage.Part.PORT && level.getBlockEntity(pos) instanceof StoragePort port) {
            var mode=switch (port.mode()) {
                case 1 -> port.active?"pull":"in";
                case 2 -> port.active?"push":"out";
                case 3 -> "both";
                default -> "off";
            };
            lines.add(StorageMenu.label("side",StorageMenu.label(mode),
                    Component.translatable("conduit.miststar."+port.outward().getName())));
        }
        return lines;
    }

    // 外观锚点在北墙第二排。偶数宽时从北面看选靠右的一格，需按装配时的方向反推。
    static boolean onStorageWall(StorageCore core,BlockPos hit) {
        var center=core.origin();
        int x=hit.getX()-center.getX()+core.width-1-core.width/2;
        int y=hit.getY()-center.getY()+1, z=hit.getZ()-center.getZ();
        return x>=0 && x<core.width && y>=0 && y<core.height && z>=0 && z<core.depth
                && (x==0 || x==core.width-1 || y==0 || y==core.height-1 || z==0 || z==core.depth-1);
    }

    // 客户端仅使用渲染已同步的首件注册名和总量。服务端也只取有限样品，丢弃自定义名称和组件。
    static Rows storageView(StorageCore core,boolean preview) {
        var lines=new Rows();
        var stock=core.stock;
        lines.add(Component.literal(core.width+"×"+core.depth+"×"+core.height));
        if (!core.workingTier()) {
            lines.add(Storage.text("display"));
            return lines;
        }
        long amount=preview?core.shown:stock.amount(), capacity=core.capacity();
        if (capacity>0) lines.progress(amount,capacity);
        var reading=Component.literal(amount+" / "+capacity);
        var id=preview && !core.medium.isEmpty()?ResourceLocation.tryParse(core.medium):null;
        switch (core.kind) {
            case POWER -> lines.add(label("energy",amount,capacity));
            case LIQUID,GAS -> {
                var sample=preview?FluidStack.EMPTY:core.displayedFluid();
                var fluid=id!=null?BuiltInRegistries.FLUID.get(id):sample.getFluid();
                var plain=new FluidStack(fluid,1);
                if (!plain.isEmpty()) lines.fluid(plain);
                lines.add(reading.append(" mB"));
                int types=preview?core.shownTypes:stock.types();
                if (types>1) lines.add(StorageMenu.label("media_types",types));
                if (!plain.isEmpty()) lines.add(plain.getHoverName());
                else if (amount==0) lines.add(StorageMenu.label("empty"));
            }
            case ITEM -> {
                lines.add(StorageMenu.label("stacks",reading));
                if (!preview) lines.add(StorageMenu.label("types",stock.types(),core.typeLimit()));
                if (id!=null) {
                    var sample=new ItemStack(BuiltInRegistries.ITEM.get(id));
                    if (!sample.isEmpty()) {
                        lines.item(sample);
                        lines.add(Component.translatable(sample.getDescriptionId()));
                    }
                }
                if (!preview) for (int i=0;i<Math.min(3,stock.size());i++) {
                    var sample=new ItemStack(stock.sample(i).getItem());
                    lines.item(sample);
                    lines.add(StorageMenu.label("quantity",Component.translatable(sample.getDescriptionId()),stock.count(i)));
                }
            }
        }
        if (amount>capacity || !preview && stock.overflow())
            lines.add(StorageMenu.label("overflow").copy().withStyle(ChatFormatting.YELLOW));
        return lines;
    }

    private static MutableComponent label(String key,Object... args) {
        return Component.translatable("inspect.miststar."+key,args);
    }

    private static MutableComponent redstoneStop() {
        return Component.translatable("menu.miststar.machine.redstone.stopped").withStyle(ChatFormatting.RED);
    }

    private static void stack(Rows lines,String key,ItemStack stack) {
        lines.item(stack,key.equals("input"));
        if (!stack.isEmpty()) lines.add(label(key,Component.translatable(stack.getDescriptionId()),stack.getCount()));
    }

    private static void fuel(Rows lines,ItemStack fuel,boolean usable,int remaining,int duration) {
        if (remaining>0) {
            if (duration>0) lines.progress(remaining,duration);
            lines.add(Component.translatable("menu.miststar.machine.burn",remaining).withStyle(ChatFormatting.GOLD));
        }
        if (usable) stack(lines,"fuel",fuel);
        else if (!fuel.isEmpty()) {
            lines.item(fuel);
            lines.add(Component.translatable("machine.miststar.byproduct",Component.translatable(fuel.getDescriptionId()),fuel.getCount()));
        }
    }

    private static void grid(Rows lines,Container input,int first,int size) {
        int occupied=0;
        for (int i=0;i<size;i++) {
            var stack=input.getItem(first+i);
            if (!stack.isEmpty()) {
                stack(lines,"input",stack);
                occupied++;
            }
        }
        lines.add(label("table",occupied,size));
    }

    private static void research(Rows lines,ResearchCore core,boolean dataPort) {
        if (!core.formed()) {
            lines.add(ResearchCore.Status.INCOMPLETE.label());
            return;
        }
        lines.heading(core);
        var status=core.status.label();
        if (core.tank()) {
            lines.add(status);
            lines.add(Research.text("stock",core.stock,ResearchCore.STOCK_CAP));
            lines.add(Research.text("supply",core.powered()?ResearchCore.FIELD:0,ResearchCore.FIELD));
            if (core.stock>0) lines.add(Research.text("hazard").withStyle(ChatFormatting.GOLD));
            return;
        }
        int done=core.progress();
        if (done>0) {
            lines.progress(done,ResearchCore.CYCLE);
            lines.add(label("batch",status,done*100/ResearchCore.CYCLE,done,ResearchCore.CYCLE));
        } else lines.add(status);
        if (core.hydrogen>0) lines.fluid(new FluidStack(ReactorGases.hydrogen(),core.hydrogen),true);
        lines.add(Research.text("hydrogen",core.hydrogen,ResearchCore.GAS_CAP));
        if (!core.getLevel().isClientSide) lines.add(Research.text("compute",core.compute,core.requested>0?core.requested:core.demand()));
        stack(lines,"output",core.output.getItem(0));
        if (dataPort) lines.add(face(core,4,MachinePortState.describe(2,false,core.output.active())));
        if (core.lastDelivery!=null && core.lastDelivery!=ResearchCore.Status.COLLECT)
            lines.add(ResearchCore.Status.DISCARD.label().copy().append(" · ").append(core.lastDelivery.label())
                    .withStyle(ChatFormatting.GOLD));
    }

    private static void rocket(Rows lines,RocketCore core,BlockPos hit,Direction side) {
        if (core.formed() || core.lander) lines.heading(core);
        if (core.lander) return;
        int phase=core.formed()?core.data(RocketMenu.PHASE):RocketCore.INCOMPLETE;
        var status=Rocket.text("status."+phase).copy().withStyle(switch (phase) {
            case RocketCore.WORK,RocketCore.ALIGN,RocketCore.READY,RocketCore.FLYING -> ChatFormatting.GREEN;
            case RocketCore.NO_POWER,RocketCore.FULL -> ChatFormatting.RED;
            default -> ChatFormatting.YELLOW;
        });
        int done=core.data(RocketMenu.PROGRESS),total=core.data(RocketMenu.TOTAL);
        if (total>0 && (phase==RocketCore.WORK || phase==RocketCore.ALIGN || done>0
                && (phase==RocketCore.NO_POWER || phase==RocketCore.NO_COMPUTE))) {
            lines.progress(done,total);
            lines.add(label("batch",status,done*100L/total,done,total));
        } else lines.add(status);
        lines.add(label("energy",core.power.getEnergyStored(),core.power.getMaxEnergyStored()));
        if (core.pad) {
            lines.fluid(core.fuel.getFluidInTank(0));
            lines.add(Rocket.text("hydrogen",core.data(RocketMenu.HYDROGEN),RocketCore.HYDROGEN));
            lines.fluid(core.fuel.getFluidInTank(1));
            lines.add(Rocket.text("oxygen",core.data(RocketMenu.OXYGEN),RocketCore.OXYGEN));
        }
        for (int i=0;i<RocketCore.OUTPUT;i++) stack(lines,"input",core.cargo.getItem(i));
        stack(lines,core.pad?"input":"output",core.cargo.getItem(RocketCore.OUTPUT));
        if (side==null || core.getLevel()==null) return;
        var port=RocketPorts.port(core.getLevel(),hit,side);
        if (port!=null) lines.add(adjustable(side,MachinePortState.describe(port.mode())));
        else if (hit.equals(core.getBlockPos())) lines.add(side==core.facing()?label("front"):fixed(side));
    }

    private static void machine(Rows lines,MachineEntity e,Direction side) {
        // 使用工作循环的配方和整批出料判定，换料后不沿用上批耗时
        int work=e.inspectionState();
        boolean freezer=e.kind.equals("freezer");
        boolean stoneFuel=MachineMenu.stoneFuel(e);
        var fuel=stoneFuel?e.getItem(3):ItemStack.EMPTY;
        boolean hasFuel=!fuel.isEmpty() && e.canPlaceItem(3,fuel);
        boolean alloy=e.kind.equals("alloy") && e.tier>=3;
        boolean marked=alloy && e.data.get(14)>=0;
        var locked=marked?e.locked():null;
        String state;
        if (e.parts.percent(e.partLine())==0) state="need_part";
        else if (marked && locked==null) state="missing_lock";
        else if (work==-1) state="blocked";
        else if (work==-2 || work==0 && freezer && e.mode<4 && e.water<1000) state="need_water";
        else if (work<=0) state="need_input";
        else if (e.tier>=2 && !e.sufficientPower()) state="need_power";
        else if (e.active) state="running";
        else if (stoneFuel && (e.burnTime>0 || hasFuel)) state="ready";
        else state=e.tier<2?"crank":"ready";
        var status=stoneFuel && state.equals("crank")?Component.translatable("menu.miststar.machine.stone_drive"):label(state);
        if (!e.redstoneAllowed()) status=redstoneStop();
        else if (state.equals("ready") && ComputeNetwork.requires(e) && ComputeNetwork.received(e)==0)
            status=PowerStation.Condition.COMPUTE.label().copy().withStyle(ChatFormatting.YELLOW);
        else status.withStyle(switch (state) {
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
        if (stoneFuel) fuel(lines,fuel,hasFuel,e.burnTime,e.burnDuration);
        if (e.tier>=2) lines.add(label("energy",e.energy,e.energyCapacity()));
        if (freezer && e.water>0) lines.fluid(new FluidStack(Fluids.WATER,e.water));
        if (freezer) lines.add(label("water",Component.translatable("machine.miststar.mode."+e.mode),e.water,e.fluidCapacity()));
        if (alloy && !marked) lines.add(label("unlocked"));
        if (locked!=null) lines.add(label("locked",Component.translatable(locked.output().getDescriptionId()),
                Component.translatable(switch (e.data.get(15)) {
                    case 1 -> "menu.miststar.machine.premix";
                    case 2 -> Machines.item(Factories.id("vacuum",e.tier)).getDescriptionId();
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
        if (side==null) return;
        var access=WrenchPorts.access(e,side);
        int index=MachinePorts.index(e,side);
        int mode=index<0?0:e.portOptions.withCompute(ComputeNetwork.requires(e)).current(e.shownPort(index));
        machineFace(lines,e,side,access,index,MachinePortState.describe(mode,e.pull,e.push));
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
        // 同一次读数只检查一次结构。已结算的余热须按原站型复工
        var line=e.generator?Factories.inspect(e):Factories.NONE;
        boolean tower=line.id().equals("solar");
        boolean fission=line.id().equals("fission");
        boolean exhaustHeat=line.id().equals(GridHydrogen.STATION);
        if (e.generator) {
            boolean renewable=PowerStation.renewable(line,e.kind);
            boolean steamInput=e.steam!=null && e.steam.acceptsSteam(line);
            boolean steaming=e.steam!=null && e.steam.boiling(line);
            var fuel=e.getItem(0);
            var hot=e.hotFluid();
            boolean station=!line.id().isEmpty();
            if (fission) {
                var core=Component.translatable("menu.miststar.grid.core_temp",e.coreTemperature(),ReactorAccident.MELTDOWN);
                if (e.overheating()) core.append(" · ").append(Component.translatable("menu.miststar.grid.reactor_hot"))
                        .withStyle(ChatFormatting.RED);
                else if (e.coreTemperature()>ReactorAccident.NORMAL)
                    core.append(" · ").append(Component.translatable("menu.miststar.grid.reactor_recover"))
                            .withStyle(ChatFormatting.AQUA);
                lines.add(core);
                lines.add(Component.translatable("menu.miststar.grid.reaction",e.reactionRate()).append(" · ")
                        .append(Component.translatable("menu.miststar.grid.coolant_flow",e.coolingFlow(),e.coolingDemand())));
            }
            if (e.paused(line)) {
                lines.add(Component.translatable("menu.miststar.grid.paused").withStyle(ChatFormatting.YELLOW));
                lines.add(Component.translatable("menu.miststar.grid.rebuild",
                        Machines.item(Factories.id(e.station(),e.tier)).getDescription()));
            } else if (e.condition()==PowerStation.Condition.ROTOR)
                lines.add(Component.translatable("menu.miststar.grid.rotor_needed",e.parts.required(line.id(),0)).withStyle(ChatFormatting.YELLOW));
            else if (!e.condition().available()) lines.add(e.condition().label().copy().withStyle(ChatFormatting.YELLOW));
            else if (e.active()) {
                // 新机组可能正以单机功率释放先前的余热
                if (steaming && e.output()>0) lines.add(label("generating",e.output()));
                else if (!steaming) lines.add(station?label("online"):label("generating",e.output()));
                if (e.condition()==PowerStation.Condition.DIM) lines.add(e.condition().label());
            }
            else if (!steaming && e.energy>=e.capacity()) lines.add(label("full"));
            else if (e.geothermal!=null && e.heat==0 && hot.isEmpty()) lines.add(PowerStation.Condition.HOT_FLUID.label());
            else if (e.geothermal==null && e.heat==0 && !renewable && !PowerStation.accepts(line,e.kind,fuel)
                    && !(steamInput && e.steam.amount()>0)
                    && !(line.id().equals("fusion") && e.nuclear!=null && e.nuclear.gas(0)>=NuclearFuel.BATCH
                    && e.nuclear.gas(1)>=NuclearFuel.BATCH)) {
                lines.add(label("need_fuel"));
                if (line.id().equals("fusion")) lines.add(Component.translatable("menu.miststar.grid.fusion_fuel"));
            } else lines.add(label("ready"));
            if (station) {
                var name=Machines.item(Factories.id(line.id(),e.tier)).getDescription();
                int rated=e.production(line);
                if (fission) rated=ReactorAccident.rated(rated,e.reactionRate());
                if (steaming) {
                    lines.add(name);
                    lines.add(fission?label("vapor_rate",e.steam.output(),rated/ReactorAccident.heatPerUnit(e.steam.coolantIndex()))
                            :label("steam_rate",e.steam.output(),rated/SteamCycle.HEAT));
                } else {
                    lines.add(label("station",name,line.saving()+line.recovery()));
                    lines.add(label("station_rates",fission?ReactorAccident.electric(rated):rated,PowerStation.rate(line,e.tier)));
                }
            }
            if (e.heat>0) lines.add(Component.translatable("menu.miststar.grid.heat",e.heat));
            // 余汽与余水随核心保留，拆站后仍显示存量，但不再把旧机组视为进料端
            if (exhaustHeat) lines.add(label("steam_rate",e.steam.output(),e.production(line)/SteamCycle.RECOVERY));
            if (e.steam!=null && (fission || steamInput || steaming || exhaustHeat || e.steam.amount()>0)) {
                int amount=e.steam.amount();
                var steam=e.steam.gasStack(Math.max(1,amount));
                if (amount>0) lines.fluid(steam);
                lines.add(Component.translatable(steamInput?"machine.miststar.reservoir_in":"machine.miststar.reservoir_out",
                        steam.getHoverName(),amount,e.steam.capacity()));
            }
            if (steamInput || fission || e.steam!=null && e.steam.coolantIndex()!=0 && e.water()>0) {
                var coolant=e.steam.liquidStack(Math.max(1,e.water()));
                if (e.water()>0) lines.fluid(coolant);
                lines.add(Component.translatable(steamInput?"machine.miststar.reservoir_out":"machine.miststar.reservoir_in",
                        coolant.getHoverName(),e.water(),PowerTuning.waterCapacity()));
            } else if (tower || steaming || exhaustHeat || e.water()>0) {
                if (e.water()>0) lines.fluid(new FluidStack(Fluids.WATER,e.water()));
                lines.add(tower || steaming || exhaustHeat
                        ?label("water",Component.translatable("menu.miststar.grid.water"),e.water(),PowerTuning.waterCapacity())
                        :Component.translatable("menu.miststar.grid.water_left",e.water(),PowerTuning.waterCapacity()));
            }
            if (e.geothermal!=null) {
                lines.fluid(hot);
                lines.add(GridPowerMenu.reservoir(hot,PowerTuning.heatCapacity(e.tier)));
                int temperature=hot.isEmpty()?0:HeatFluids.temperature(hot);
                if (temperature>0) lines.add(Component.translatable("menu.miststar.grid.hot_value",
                        temperature,HeatFluids.yieldFE(line,e.tier,hot)));
            } else stack(lines,tower?"input":"fuel",fuel);
            if (e.nuclear!=null) {
                stack(lines,"output",e.getItem(2));
                if (line.id().equals("fusion") || e.nuclear.coolant()>0) {
                    var coolant=new FluidStack(NuclearFuel.liquid(),Math.max(1,e.nuclear.coolant()));
                    if (e.nuclear.coolant()>0) lines.fluid(coolant);
                    lines.add(Component.translatable("machine.miststar.reservoir_in",
                            coolant.getHoverName(),e.nuclear.coolant(),PowerTuning.gasCapacity()));
                    if (line.id().equals("fusion")) {
                        int mode=e.nuclear.cooling();
                        lines.add(Component.translatable("menu.miststar.grid.cooling_rate",100+mode*50,100+mode*20));
                    }
                }
                for (int i=0;i<4;i++) {
                    int amount=e.nuclear.gas(i);
                    if (amount==0) continue;
                    var gas=new FluidStack(NuclearFuel.fluid(i),amount);
                    lines.fluid(gas);
                    lines.add(Component.translatable(i<2?"machine.miststar.reservoir_in":"machine.miststar.reservoir_out",
                            gas.getHoverName(),amount,PowerTuning.gasCapacity()));
                }
            }
        } else lines.add(label(e.active()?"transferring":"standby",e.rate()));
        lines.add(label("energy",e.energy,e.capacity()));
        stack(lines,"charge",e.getItem(1));
        if (side==null) return;
        var access=WrenchPorts.access(e,side);
        int index=MachinePorts.index(e,side);
        machineFace(lines,e,side,access,index,MachinePortState.describe(e,line,index<0?0:e.portMode(index,line)));
    }

    static Component powerInput(GridPowerEntity e,Factories.Line line,boolean pull) {
        if (!e.generator) return label("power_in");
        if (line.id().equals("fission")) return Component.translatable(pull?"menu.miststar.grid.coolant_pull":"menu.miststar.grid.coolant_in");
        if (line.id().equals(GridHydrogen.STATION)) return Component.translatable("menu.miststar.grid.burner_in");
        if (line.id().equals("fusion")) return Component.translatable("menu.miststar.grid.fusion_in");
        if (e.steam!=null && e.steam.acceptsSteam(line)) return label(pull?"steam_pull":"steam_fuel");
        var water=Component.translatable(pull?"menu.miststar.grid.pull_water":"menu.miststar.grid.water");
        if (line.id().equals("solar")) return water;
        var input=e.geothermal!=null
                ?Component.translatable(pull?"inspect.miststar.hot_pull":"menu.miststar.grid.hot_fluid")
                :label(pull?"fuel_pull":"fuel_in");
        if (e.steam!=null && e.steam.boiling(line)) input.append(" / ").append(water);
        return input;
    }

    static Component powerExhaust(GridPowerEntity e,Factories.Line line) {
        if (e.steam==null || !e.steam.exhaust(line)) return Component.translatable("menu.miststar.grid.exhaust");
        if (line.id().equals("fission") || e.steam.coolantIndex()!=0) return Component.translatable("menu.miststar.grid.coolant_out");
        boolean products=e.nuclear!=null && (NuclearFuel.type(line)!=0 || !e.getItem(2).isEmpty()
                || e.nuclear.gas(2)>0 || e.nuclear.gas(3)>0);
        return Component.translatable(products?"menu.miststar.grid.steam_products":"menu.miststar.grid.steam_out");
    }

    private static Component face(BlockEntity machine,int index,Component role) {
        return label("port",MachinePorts.sideName(machine,index),role);
    }

    private static Component fixed(Direction side) {
        return side==null?label("fixed"):label("port",Component.translatable("conduit.miststar."+side.getName()),label("fixed"));
    }

    private static void machineFace(Rows rows,BlockEntity entity,Direction side,WrenchPorts.Access access,int index,Component role) {
        if (index<0) rows.add(label(MachinePorts.solarPanel(entity)?"solar_top":"front"));
        if (access==WrenchPorts.Access.FIXED) rows.add(fixed(side));
        else if (index>=0) rows.add(face(entity,index,access==WrenchPorts.Access.CORE?label("adjustable",role):role));
    }
}
