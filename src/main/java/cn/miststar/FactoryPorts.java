package cn.miststar;

import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;

// 各独立的接线面只转发操作。库存、忙碌锁和本刻余量都由核心唯一的方块实体持有。
final class FactoryPorts {
    private FactoryPorts() {}

    static Block[] beds() {
        var result=new Block[4];
        for (int i=0;i<result.length;i++)
            result[i]=BuiltInRegistries.BLOCK.get(Cocoon.id(Factories.id("bed",i+2)));
        return result;
    }

    static void register(RegisterCapabilitiesEvent event) {
        var type=Factories.TYPE.get();
        var blocks=beds();
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,type,(anchor,face)->items(port(anchor,face)));
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,type,(anchor,face)->fluid(port(anchor,face),false));
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,type,(anchor,face)->power(port(anchor,face)));
        event.registerBlock(Capabilities.ItemHandler.BLOCK,(w,p,s,e,f)->items(port(w,p,f)),blocks);
        event.registerBlock(Capabilities.FluidHandler.BLOCK,(w,p,s,e,f)->fluid(port(w,p,f),false),blocks);
        event.registerBlock(Capabilities.EnergyStorage.BLOCK,(w,p,s,e,f)->power(port(w,p,f)),blocks);
    }

    private static IItemHandler items(Port port) {
        if (port==null || port.mode()==0) return null;
        var inner=port.core() instanceof GridPowerEntity grid?grid.factoryFuel(port):MachinePorts.factoryItems(port);
        return inner==null?null:new Items(port,inner);
    }

    private static IFluidHandler fluid(Port port,boolean gas) {
        if (port==null || port.mode()==0) return null;
        var inner=port.core() instanceof GridPowerEntity grid?(gas?grid.factoryGas(port):grid.factoryFluid(port))
                :MachinePorts.factoryFluid(port);
        return inner==null?null:new Fluids(port,inner);
    }

    private static IEnergyStorage power(Port port) {
        if (port==null || port.mode()==0) return null;
        var inner=port.core() instanceof GridPowerEntity grid?grid.factoryPower(port):MachinePorts.factoryPower(port);
        return inner==null?null:new Energy(port,inner);
    }

    private static BlockEntity loaded(Level level,BlockPos pos) {
        var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        return chunk==null?null:chunk.getBlockEntity(pos);
    }

    static boolean member(Level level,BlockPos pos) { return FactoryLookup.find(level,pos)!=null; }

    // 直连只允许核心的顶底两面。辅机装配后暂停工作，不再收下无法处理的物料。
    static boolean direct(BlockEntity unit,Direction side) {
        if (side==null || unit.getLevel()==null) return true;
        var binding=FactoryLookup.binding(unit.getLevel(),unit.getBlockPos());
        return binding==null || binding.core==unit && side.getAxis().isVertical();
    }

    private static int[] sides(BlockEntity core) {
        return core instanceof MachineEntity m?m.sides:((GridPowerEntity)core).sides;
    }

    record Neighbor(BlockPos pos,Direction face) {}
    record Binding(Factories.Anchor anchor,MachineLight core,Factories.Head head,Direction front,
                   Factories.Plan plan,Routes routes) {}

    // 每次成型只展开五个默认位置和已启用的额外口。空白候选面只在交互时查表。
    static final class Routes {
        private final Binding binding;
        private final Factories.Line line;
        private final List<FactoryFaces.Face> faces;
        private final int[] versions;
        private final int[] extra;
        private final int[] active;
        private int count;
        private boolean compute;
        private final boolean split;
        private int primary=-1,secondary=-1;

        private Routes(Factories.Anchor anchor,MachineLight core,Factories.Head head,Direction front,Factories.Plan plan) {
            binding=new Binding(anchor,core,head,front,plan,this);
            line=new Factories.Line(plan.id(),0,0,0);
            split=IndustrialFluids.paired(plan.id());
            faces=FactoryFaces.of(plan);
            versions=new int[faces.size()];
            extra=new int[faces.size()];
            active=new int[faces.size()];
            readExtra();
        }

        int count() { return count; }
        int mode(int ordinal) { return effective(active[ordinal]); }
        FactoryFaces.Face face(int ordinal) { return faces.get(active[ordinal]); }

        Neighbor neighbor(int ordinal) {
            var face=face(ordinal);
            var outward=face.direction(binding.front);
            return new Neighbor(face.locate(binding.core.getBlockPos(),binding.front).relative(outward),outward);
        }

        Port port(int ordinal) {
            return ordinal<2?null:at(active[ordinal]);
        }

        private Port at(int slot) { return new Port(binding,slot,versions[slot]); }

        private int raw(int slot) { return slot<5?sides(binding.core)[slot]:extra[slot]; }

        private MachinePortState options() {
            if (binding.core instanceof GridPowerEntity grid) return grid.portOptions(line);
            return ((MachineEntity)binding.core).portOptions.withCompute(ComputeLoad.demand(line.id(),binding.head.tier)>0);
        }

        private int effective(int slot) {
            int mode=raw(slot);
            if (mode==0) return 0;
            if (binding.core instanceof GridPowerEntity grid) {
                if (grid.getLevel().isClientSide) return grid.shownMode(mode);
                return grid.portOptions(line).current(mode);
            }
            if (slot<5 && binding.core.getLevel().isClientSide) return ((MachineEntity)binding.core).shownPort(slot);
            return mode;
        }

        private void readExtra() {
            var saved=binding.anchor.customPorts;
            Arrays.fill(extra,0);
            // 只接受当前图纸声明的外壳面。没有保存的面默认关闭。
            for (int item:saved) {
                int key=item>>>4,mode=item&15;
                if (mode==0 || mode>13 || (mode&7)>5 && mode!=MachinePortState.REDSTONE) continue;
                for (int i=5;i<faces.size();i++) if (faces.get(i).key()==key) {
                    extra[i]=mode;
                    break;
                }
            }
            rebuild();
        }

        private void rebuild() {
            count=0;
            compute=false;
            for (int i=0;i<faces.size();i++) if (i<5 || extra[i]!=0) {
                active[count++]=i;
                if (i>=5 && MachinePortState.compute(extra[i])) compute=true;
            }
            outlets();
        }

        // 核心顶面在图纸中序号最小。只开一口时允许通过指定介质从同一出口抽取两仓
        private void outlets() {
            if (!split) return;
            primary=secondary=-1;
            for (int i=0;i<count;i++) {
                int slot=active[i];
                if (MachinePortState.material(raw(slot))!=2) continue;
                if (primary<0) primary=slot;
                else secondary=slot;
            }
        }

        private void saveExtra() {
            int[] packed=new int[count-5];
            for (int i=5;i<count;i++) packed[i-5]=face(i).key()<<4|extra[active[i]];
            binding.anchor.customPorts=packed;
        }

        private int exclusive(int mode) {
            if (mode==MachinePortState.REDSTONE) return 1;
            if (!binding.plan.power()) return MachinePortState.material(mode)==2?2:0;
            // 发电站既能排出副产物，也能送电。复合面同时占用这两种出口。
            return (MachinePortState.gridBase(mode)==3?2:0)|(MachinePortState.gridPower(mode)?4:0);
        }

        private boolean allows(int slot,int mode) {
            if (mode==0) return true;
            if (mode==MachinePortState.REDSTONE && (binding.head.tier<3 || faces.get(slot).side().getAxis().isVertical()))
                return false;
            int kind=exclusive(mode);
            if (kind==2 && split) return secondary<0 || slot==primary || slot==secondary;
            if (kind!=0) for (int i=0;i<count;i++) {
                int j=active[i];
                if (j!=slot && (exclusive(raw(j))&kind)!=0) return false;
            }
            return true;
        }

        private void mount() {
            var anchor=binding.anchor;
            var core=binding.core;
            var local=sides(core);
            if (core.standaloneSides==null) core.standaloneSides=local.clone();
            var options=options();
            if (anchor.panelPorts.length!=5) {
                // 上排气或出料，下接算力，左进料，右低位红石，后接电网。
                int outlet=SteamCycle.produces(line.id()) || line.id().equals("gas_turbine")?3:options.current(binding.plan.power()?3:2);
                anchor.panelPorts=new int[]{outlet,
                        options.current(MachinePortState.COMPUTE),options.current(1),
                        binding.head.tier>=3?MachinePortState.REDSTONE:0,binding.plan.power()?2:3};
                // 机壳后排另设副产仓出口，不占用五个面板口或正面操作窗
                if (split) for (int slot=5;slot<faces.size();slot++) {
                    var face=faces.get(slot);
                    if (face.side()!=Direction.NORTH || face.x()<=0) continue;
                    extra[slot]=2;
                    rebuild();
                    break;
                }
            }
            int used=0,outlets=0;
            for (int i=0;i<count;i++) {
                int slot=active[i];
                int mode=slot<5?anchor.panelPorts[slot]:extra[slot];
                int kind=exclusive(mode);
                boolean duplicate=split && kind==2?outlets>=2:(used&kind)!=0;
                if (duplicate || kind==1 && (binding.head.tier<3 || faces.get(slot).side().getAxis().isVertical())
                        || mode<0 || mode>13 || (mode&7)>5 && kind!=1) mode=0;
                if (mode!=0 && kind==2) outlets++;
                if (slot<5) local[slot]=anchor.panelPorts[slot]=mode;
                else extra[slot]=mode;
                used|=exclusive(mode);
            }
            rebuild();
            saveExtra();
            anchor.setChanged();
        }
    }

    // 手持能力的管道可能跨过整机拆装、朝向改变或单个面的关闭再开启。
    interface Link { boolean open(); }
    record Port(Binding binding,int slot,int version) implements Link {
        MachineLight core() { return binding.core; }
        int index() { return binding.routes.faces.get(slot).index(); }
        int mode() { return binding.routes.effective(slot); }
        Direction side() {
            return index()>=0?MachinePorts.side(binding.front,index())
                    :binding.routes.faces.get(slot).direction(binding.front);
        }
        @Override public boolean open() {
            var anchor=binding.anchor;
            return anchor.ports==binding && binding.routes.versions[slot]==version && refresh(anchor)==binding;
        }
        IFluidHandler gas() { return fluid(this,true); }
    }

    static Port port(Factories.Anchor anchor,Direction face) {
        return anchor.getLevel()==null?null:port(anchor.getLevel(),anchor.getBlockPos(),face);
    }

    static Port port(Level level,BlockPos pos,Direction face) {
        if (face==null) return null;
        var state=Factories.loaded(level,pos);
        if (state==null || !(state.getBlock() instanceof Factories.Module m)
                || !(m instanceof Factories.Head || m.part.equals("bed"))) return null;
        var b=FactoryLookup.binding(level,pos);
        if (b==null) return null;
        var origin=b.core.getBlockPos();
        int dx=pos.getX()-origin.getX(),dz=pos.getZ()-origin.getZ();
        int x=dx*b.front.getStepZ()-dz*b.front.getStepX(),z=-dx*b.front.getStepX()-dz*b.front.getStepZ();
        var faces=b.routes.faces;
        for (int i=2;i<faces.size();i++) {
            var f=faces.get(i);
            if (f.x()==x && f.z()==z && f.y()==pos.getY()-origin.getY() && f.direction(b.front)==face)
                return b.routes.at(i);
        }
        return null;
    }

    private static Binding resolve(Factories.Anchor anchor) {
        var level=anchor.getLevel();
        if (level==null || anchor.isRemoved() || loaded(level,anchor.getBlockPos())!=anchor) return null;
        var state=anchor.getBlockState();
        if (!(state.getBlock() instanceof Factories.Head head) || head.ice || head.tier<head.plan.tier()) return null;
        var front=state.getValue(Machines.FACING);
        var origin=anchor.getBlockPos().relative(front.getClockWise());
        var plan=Factories.formed(level,origin,front,head);
        if (plan==null) return null;
        var core=loaded(level,origin);
        if (!(core instanceof MachineEntity || core instanceof GridPowerEntity) || core.isRemoved()) return null;
        var old=anchor.ports;
        return old!=null && old.core==core && old.head==head && old.front==front && old.plan==plan
                ?old:new Routes(anchor,(MachineLight)core,head,front,plan).binding;
    }

    static void detach(Factories.Anchor anchor) {
        var old=anchor.ports;
        if (old==null) return;
        anchor.ports=null;
        FactoryLookup.changed(old,null);
        var core=old.core;
        if (core.standaloneSides!=null) {
            System.arraycopy(core.standaloneSides,0,sides(core),0,5);
            core.standaloneSides=null;
        }
        anchor.previousPorts=old;
        anchor.portsChanged=true;
    }

    static Binding refresh(Factories.Anchor anchor) {
        var next=resolve(anchor);
        if (next!=anchor.ports) {
            detach(anchor);
            if (next!=null) {
                anchor.ports=next;
                FactoryLookup.changed(null,next);
                if (!anchor.getLevel().isClientSide) next.routes.mount();
                anchor.portsChanged=true;
            }
        }
        return next;
    }

    static void readExtra(Factories.Anchor anchor) {
        if (anchor.ports==null) return;
        // 放回打包机头时，邻居可能已经提前查询并挂上默认配置。让存入物品的配置生效。
        if (!anchor.getLevel().isClientSide) {
            detach(anchor);
            refresh(anchor);
        } else anchor.ports.routes.readExtra();
    }

    private static void notifyFace(Binding b,int slot) {
        var level=b.core.getLevel();
        if (level==null || level.isClientSide) return;
        var face=b.routes.faces.get(slot);
        var pos=face.locate(b.core.getBlockPos(),b.front);
        var dir=face.direction(b.front);
        if (level.hasChunkAt(pos)) {
            level.invalidateCapabilities(pos);
            MachineRedstone.refreshWire(level,pos,dir);
        }
        MachinePortState.dirty(level,pos.relative(dir));
    }

    private static void notifyAllFaces(Binding b) {
        if (b==null || b.core.getLevel()==null || b.core.getLevel().isClientSide) return;
        var level=b.core.getLevel();
        for (int i=2;i<b.routes.count;i++) notifyFace(b,b.routes.active[i]);
        var aux=b.core.getBlockPos().relative(b.front.getClockWise());
        if (level.hasChunkAt(aux)) {
            level.invalidateCapabilities(aux);
            for (var side:Direction.values()) MachinePortState.dirty(level,aux.relative(side));
        }
        if (!b.core.isRemoved() && level.hasChunkAt(b.core.getBlockPos())) {
            b.core.invalidateCapabilities();
            for (var side:Direction.values()) MachinePortState.dirty(level,b.core.getBlockPos().relative(side));
            b.core.updateLight(true);
        }
    }

    // 能力查询只确认绑定。等到服务端刻再通知周围方块，避免在查询回调中重入。
    static void tick(Factories.Anchor anchor) {
        refresh(anchor);
        flush(anchor);
    }

    static void flush(Factories.Anchor anchor) {
        if (!anchor.portsChanged || anchor.getLevel()==null || anchor.getLevel().isClientSide) return;
        anchor.portsChanged=false;
        var previous=anchor.previousPorts;
        anchor.previousPorts=null;
        notifyAllFaces(previous);
        notifyAllFaces(anchor.ports);
        // 新装配的后排出口和用扳手设置的外壳口共用机头同步包
        if (anchor.ports!=null && anchor.ports.routes.split && !anchor.isRemoved()) {
            var state=anchor.getBlockState();
            anchor.getLevel().sendBlockUpdated(anchor.getBlockPos(),state,state,Block.UPDATE_CLIENTS);
        }
        refreshWires(anchor.getLevel(),anchor.getBlockPos(),anchor.getBlockState().getValue(Machines.FACING));
    }

    static void refreshWires(Level level,BlockPos head,Direction front) {
        for (int i=1;i<=2;i++) {
            var unit=loaded(level,head.relative(front.getClockWise(),i));
            if (unit instanceof MachineLight) for (var side:Direction.Plane.HORIZONTAL)
                MachineRedstone.refreshWire(unit,side);
        }
    }

    private static Factories.Anchor head(BlockEntity machine,Direction front) {
        var level=machine.getLevel();
        if (level==null || machine.isRemoved()) return null;
        var pos=machine.getBlockPos().relative(front.getCounterClockWise());
        var state=Factories.loaded(level,pos);
        return state!=null && state.getBlock() instanceof Factories.Head
                && loaded(level,pos) instanceof Factories.Anchor a?a:null;
    }

    static Routes routes(BlockEntity machine,Direction front) {
        var anchor=head(machine,front);
        var binding=anchor==null?null:refresh(anchor);
        return binding!=null && binding.core==machine?binding.routes:null;
    }

    static boolean paired(MachineEntity core) {
        if (core.getLevel()==null || core.standaloneSides==null && !core.getLevel().isClientSide) return false;
        var anchor=head(core,core.getBlockState().getValue(Machines.FACING));
        return anchor!=null && anchor.ports!=null && anchor.ports.core==core && anchor.ports.routes.split;
    }

    // 两个独立橙口只导出各自的介质，换面后原有管道也须按新映射访问
    static int fluidLane(MachineEntity core,Direction side,Port port) {
        if (core.standaloneSides==null || side==null) return -1;
        int slot;
        Routes routes;
        if (port!=null) {
            slot=port.slot;
            routes=port.binding.routes;
        } else {
            var anchor=head(core,core.getBlockState().getValue(Machines.FACING));
            if (anchor==null || anchor.ports==null) return -1;
            routes=anchor.ports.routes;
            slot=side==Direction.UP?0:1;
        }
        if (routes.secondary<0) return -1;
        return slot==routes.secondary?1:slot==routes.primary?0:-1;
    }

    static boolean hasCompute(MachineLight machine) {
        if (machine.getLevel()==null || machine.standaloneSides==null) return false;
        var anchor=head(machine,machine.getBlockState().getValue(Machines.FACING));
        return anchor!=null && anchor.ports!=null && anchor.ports.core==machine && anchor.ports.routes.compute;
    }

    static void refreshModes(BlockEntity machine) {
        if (machine.getLevel()==null || machine.getLevel().isClientSide) return;
        var anchor=head(machine,machine.getBlockState().getValue(Machines.FACING));
        if (anchor==null || anchor.ports==null || anchor.ports.core!=machine) return;
        var r=anchor.ports.routes;
        for (int i=2;i<r.count;i++) r.versions[r.active[i]]++;
        anchor.portsChanged=true;
    }

    static void changed(BlockEntity machine,int index,Direction front) {
        if (!(machine instanceof MachineEntity || machine instanceof GridPowerEntity)) return;
        var r=routes(machine,front);
        if (r==null) return;
        var anchor=r.binding.anchor;
        anchor.panelPorts[index]=sides(machine)[index];
        r.outlets();
        anchor.setChanged();
        if (index>=2) {
            r.versions[index]++;
            notifyFace(r.binding,index);
        }
    }

    static boolean allowed(BlockEntity machine,int index,int mode) {
        if (machine.getLevel()==null || !(machine instanceof MachineEntity || machine instanceof GridPowerEntity)) return true;
        var r=routes(machine,machine.getBlockState().getValue(Machines.FACING));
        return r==null || r.allows(index,mode);
    }

    static boolean allowed(Port port,int mode) {
        var routes=port.binding.routes;
        return routes.allows(port.slot,mode) && routes.options().current(mode)==mode;
    }

    static void configure(Port port,int mode) {
        if (port==null || port.core().getLevel().isClientSide || !port.open() || !allowed(port,mode)) return;
        if (port.index()>=0) {
            if (port.core() instanceof MachineEntity e) e.setPort(port.index(),mode);
            else ((GridPowerEntity)port.core()).setPort(port.index(),mode);
            return;
        }
        var binding=port.binding;
        var anchor=binding.anchor;
        var routes=binding.routes;
        routes.extra[port.slot]=mode;
        routes.versions[port.slot]++;
        routes.rebuild();
        routes.saveExtra();
        anchor.setChanged();
        var level=anchor.getLevel();
        var state=anchor.getBlockState();
        level.sendBlockUpdated(anchor.getBlockPos(),state,state,Block.UPDATE_CLIENTS);
        notifyFace(binding,port.slot);
    }

    static Neighbor neighbor(BlockEntity machine,Direction front,int index) {
        if (index>=2) {
            var routes=routes(machine,front);
            if (routes!=null) return routes.neighbor(index);
            if (Factories.displayOnly(machine)) return null;
        }
        var side=MachinePorts.side(machine,front,index);
        return new Neighbor(machine.getBlockPos().relative(side),side);
    }

    private record Items(Port port,IItemHandler inner) implements IItemHandler {
        @Override public int getSlots() { return port.open()?inner.getSlots():0; }
        @Override public int getSlotLimit(int slot) { return port.open()?inner.getSlotLimit(slot):0; }
        @Override public ItemStack getStackInSlot(int slot) { return port.open()?inner.getStackInSlot(slot):ItemStack.EMPTY; }
        @Override public boolean isItemValid(int slot,ItemStack stack) { return port.open() && inner.isItemValid(slot,stack); }
        @Override public ItemStack insertItem(int slot,ItemStack stack,boolean simulate) {
            return port.open()?inner.insertItem(slot,stack,simulate):stack;
        }
        @Override public ItemStack extractItem(int slot,int amount,boolean simulate) {
            return port.open()?inner.extractItem(slot,amount,simulate):ItemStack.EMPTY;
        }
    }

    record Fluids(Link port,IFluidHandler inner) implements IFluidHandler {
        @Override public int getTanks() { return port.open()?inner.getTanks():0; }
        @Override public int getTankCapacity(int tank) { return port.open()?inner.getTankCapacity(tank):0; }
        @Override public FluidStack getFluidInTank(int tank) {
            return port.open()?inner.getFluidInTank(tank):FluidStack.EMPTY;
        }
        @Override public boolean isFluidValid(int tank,FluidStack stack) { return port.open() && inner.isFluidValid(tank,stack); }
        @Override public int fill(FluidStack stack,FluidAction action) { return port.open()?inner.fill(stack,action):0; }
        @Override public FluidStack drain(int amount,FluidAction action) {
            return port.open()?inner.drain(amount,action):FluidStack.EMPTY;
        }
        @Override public FluidStack drain(FluidStack stack,FluidAction action) {
            return port.open()?inner.drain(stack,action):FluidStack.EMPTY;
        }
    }

    record Energy(Link port,IEnergyStorage inner) implements IEnergyStorage {
        @Override public boolean canReceive() { return port.open() && inner.canReceive(); }
        @Override public boolean canExtract() { return port.open() && inner.canExtract(); }
        @Override public int getEnergyStored() { return port.open()?inner.getEnergyStored():0; }
        @Override public int getMaxEnergyStored() { return port.open()?inner.getMaxEnergyStored():0; }
        @Override public int receiveEnergy(int amount,boolean simulate) { return port.open()?inner.receiveEnergy(amount,simulate):0; }
        @Override public int extractEnergy(int amount,boolean simulate) { return port.open()?inner.extractEnergy(amount,simulate):0; }
    }
}
