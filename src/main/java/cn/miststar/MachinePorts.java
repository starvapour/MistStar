package cn.miststar;

import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

final class MachinePorts {
    private static final int INPUT=1,OUTPUT=2;
    private static final FluidStack WATER=new FluidStack(Fluids.WATER,1);
    private long time=Long.MIN_VALUE;
    private int items,water,energy,cursor;
    private boolean busy;

    static void register(IEventBus bus) {
        bus.addListener((RegisterCapabilitiesEvent event)->{
            FactoryPorts.register(event);
            var type=Machines.TYPE.get();
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,type,(e,side)->items(e,side,null));
            event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,type,
                    (e,side)->MachinePortState.power(configured(e,side)) ? new Power(e,side,null) : null);
            event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,type,(e,side)->fluid(e,side,null));
        });
    }

    static IEnergyStorage factoryPower(FactoryPorts.Port port) {
        return port!=null && port.core() instanceof MachineEntity e && MachinePortState.power(port.mode())
                ?new Power(e,port.side(),port):null;
    }

    static IItemHandler factoryItems(FactoryPorts.Port port) {
        return port!=null && port.core() instanceof MachineEntity e?items(e,port.side(),port):null;
    }

    static IFluidHandler factoryFluid(FactoryPorts.Port port) {
        return port!=null && port.core() instanceof MachineEntity e?fluid(e,port.side(),port):null;
    }

    private static IItemHandler items(MachineEntity e,Direction side,FactoryPorts.Port port) {
        if (e.kind.equals("pump") || e.fluids.electrolyzer) return null;
        int access=MachinePortState.material(port==null?configured(e,side):port.mode());
        if (e.fluids.rockFormer && access==INPUT) return null;
        return access==INPUT || access==OUTPUT?new Cargo(e,side,access,false,port):null;
    }

    private static IFluidHandler fluid(MachineEntity e,Direction side,FactoryPorts.Port port) {
        int access=MachinePortState.material(port==null?configured(e,side):port.mode());
        return e.kind.equals("freezer") && access==INPUT?new Inlet(e,side,null,port)
                :e.fluids.port(side,access,false,port);
    }

    static void invalidate(MachineEntity e) { e.invalidateCapabilities(); }

    // 左右按玩家面对操作面时的位置计算
    static Direction side(Direction front,int index) {
        return switch (index) {
            case 0 -> Direction.UP;
            case 1 -> Direction.DOWN;
            case 2 -> front.getClockWise();
            case 3 -> front.getCounterClockWise();
            case 4 -> front.getOpposite();
            default -> throw new IndexOutOfBoundsException(index);
        };
    }

    // 单机太阳能板把第一口留在正面，成塔后由机头接管五面配置，第一口仍在塔基顶部
    static boolean solarPanel(BlockEntity machine) {
        return machine instanceof GridPowerEntity grid && grid.kind.equals("solar_generator")
                && (grid.getLevel()!=null && grid.getLevel().isClientSide?grid.ambient:grid.standaloneSides==null);
    }

    static Direction side(BlockEntity machine,Direction front,int index) {
        return index==0 && solarPanel(machine)?front:side(front,index);
    }

    static int index(BlockEntity machine,Direction face) {
        var front=machine.getBlockState().getValue(Machines.FACING);
        for (int i=0;i<5;i++) if (side(machine,front,i)==face) return i;
        return -1;
    }

    static Component sideName(BlockEntity machine,int index) {
        if (machine instanceof RocketCore && index<2) return Rocket.text(index==0?"front_left":"front_right");
        return Component.translatable("menu.miststar.machine."+(index==0 && solarPanel(machine)?"front":"side."+(9+index)));
    }

    static boolean compute(BlockEntity e,Direction face) {
        if (face==null || e==null || e.isRemoved() || e.getLevel()==null) return false;
        if (e instanceof RocketCore core) {
            var link=RocketPorts.port(core.getLevel(),core.getBlockPos(),face);
            return link!=null && MachinePortState.compute(link.mode());
        }
        if (e instanceof ComputeServer.Entity server) return MachinePortState.compute(server.mode(face));
        if (e instanceof MachineEntity machine) return machine.tier>=3 && MachinePortState.compute(configured(machine,face));
        if (e instanceof GridPowerEntity grid && grid.generator && grid.tier>=3) {
            int index=index(grid,face);
            return index>=0 && FactoryPorts.direct(grid,face) && MachinePortState.compute(grid.sides[index]);
        }
        return false;
    }

    private static int configured(MachineEntity e,Direction face) {
        if (face==null || e.tier<2 || e.isRemoved() || e.getLevel()==null) return 0;
        var front=e.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
        for (int i=0;i<e.sides.length;i++) if (side(front,i)==face)
            return (i<2 || e.sides[i]!=0) && FactoryPorts.direct(e,face)?e.sides[i]:0;
        return 0;
    }

    // 同一游戏刻内换面、重查能力或切换主动开关都不重置整机余量
    private void refresh(MachineEntity e) {
        long now=e.getLevel().getGameTime();
        if (now==time) return;
        time=now;
        items=ProcessorTuning.itemRate(e.kind,e.tier);
        water=ProcessorTuning.fluidRate(e.kind,e.tier);
        energy=ProcessorTuning.energyRate(e.kind,e.tier);
    }

    boolean portOpen(MachineEntity e,Direction side,int access,boolean internal) {
        return portOpen(e,side,access,internal,null);
    }

    boolean portOpen(MachineEntity e,Direction side,int access,boolean internal,FactoryPorts.Port port) {
        if (!internal && busy) return false;
        // 被动访问已由外层代理复核绑定，主动收发也要在邻机回调后复核原接口。
        if (port!=null && (port.core()!=e || internal && !port.open())) return false;
        return MachinePortState.material(port==null?configured(e,side):port.mode())==access;
    }

    int flow(MachineEntity e,int amount,boolean execute) {
        refresh(e);
        int n=Math.max(0,Math.min(water,amount));
        if (execute) water-=n;
        return n;
    }

    private void commit(Runnable operation) {
        boolean previous=busy;
        busy=true;
        try { operation.run(); }
        finally { busy=previous; }
    }

    static int inputs(MachineEntity e) {
        if (e.assembler!=null) return MachineAssembler.SIZE;
        return switch (e.kind) {
            case "alloy","freezer","squeezer","roller","wiremill","sifter","mill","molder","fitter","melter" -> 2;
            case "pump","electrolyzer","rock_former" -> 0;
            default -> 1;
        };
    }

    static int inputSlot(MachineEntity e,int slot) {
        return e.assembler==null?slot:MachineAssembler.FIRST+slot;
    }

    private static boolean spentBucket(MachineEntity e) {
        return e.kind.equals("freezer") && e.mode<3 && e.getItem(0).is(Items.BUCKET);
    }

    private static boolean hasRoom(MachineEntity e) {
        for (int i=0;i<inputs(e);i++) {
            var stack=e.getItem(inputSlot(e,i));
            if (stack.isEmpty() || stack.getCount()<e.getMaxStackSize(stack)) return true;
        }
        return false;
    }

    private record Cargo(MachineEntity e,Direction face,int access,boolean local,FactoryPorts.Port port) implements IItemHandler {
        private boolean open() { return e.ports.portOpen(e,face,access,local,port); }
        private int physical(int slot) {
            if (access==INPUT) return inputSlot(e,slot);
            if (slot==1 && e.kind.equals("freezer")) return 0;
            if (slot==2 && e.kind.equals("sawmill")) return 5;
            return slot==0?2:slot==1?4:MachineAssembler.FIRST+slot-2;
        }
        private boolean visible(int slot) {
            if (slot<0 || slot>=getSlots()) return false;
            if (access==INPUT) return true;
            if (slot==1 && e.kind.equals("freezer")) return spentBucket(e);
            return slot<2 || e.assembler==null || e.assembler.returned(physical(slot));
        }
        @Override public int getSlots() {
            if (access==INPUT) return inputs(e);
            if (e.kind.equals("sawmill")) return 3;
            return e.assembler!=null?2+MachineAssembler.SIZE:e.hasSecondary() || e.kind.equals("freezer")?2:1;
        }
        @Override public int getSlotLimit(int slot) {
            return open() && slot>=0 && slot<getSlots()?e.getMaxStackSize():0;
        }
        @Override public ItemStack getStackInSlot(int slot) {
            return open() && visible(slot)?e.getItem(physical(slot)).copy():ItemStack.EMPTY;
        }
        @Override public boolean isItemValid(int slot,ItemStack stack) {
            return access==INPUT && open() && slot>=0 && slot<inputs(e) && !stack.isEmpty() && e.canPlaceItem(physical(slot),stack);
        }
        @Override public ItemStack insertItem(int slot,ItemStack stack,boolean simulate) {
            if (!isItemValid(slot,stack) || !simulate && e.getLevel().isClientSide) return stack;
            int index=physical(slot);
            var current=e.getItem(index);
            if (!current.isEmpty() && !ItemStack.isSameItemSameComponents(current,stack)) return stack;
            e.ports.refresh(e);
            int room=Math.min(e.ports.items,Math.min(stack.getCount(),e.getMaxStackSize(stack)-current.getCount()));
            int n=e.assembler==null?room:e.assembler.limit(index,stack,room);
            if (n<=0) return stack;
            if (!simulate) {
                e.ports.items-=n;
                e.ports.commit(()->e.setItem(index,stack.copyWithCount(current.getCount()+n)));
            }
            return stack.copyWithCount(stack.getCount()-n);
        }
        @Override public ItemStack extractItem(int slot,int amount,boolean simulate) {
            if (access!=OUTPUT || !visible(slot) || !open() || amount<=0 || !simulate && e.getLevel().isClientSide)
                return ItemStack.EMPTY;
            int index=physical(slot);
            var current=e.getItem(index);
            e.ports.refresh(e);
            int n=Math.min(e.ports.items,Math.min(current.getCount(),amount));
            if (n<=0) return ItemStack.EMPTY;
            var taken=current.copyWithCount(n);
            if (!simulate) {
                e.ports.items-=n;
                e.ports.commit(()->e.setItem(index,current.copyWithCount(current.getCount()-n)));
            }
            return taken;
        }
    }

    private record Power(MachineEntity e,Direction face,FactoryPorts.Port port) implements IEnergyStorage {
        @Override public boolean canReceive() {
            return !e.ports.busy && MachinePortState.power(port==null?configured(e,face):port.mode());
        }
        @Override public boolean canExtract() { return false; }
        @Override public int getEnergyStored() { return canReceive()?e.energy:0; }
        @Override public int getMaxEnergyStored() { return canReceive()?Math.max(e.energyCapacity(),e.energy):0; }
        @Override public int extractEnergy(int amount,boolean simulate) { return 0; }
        @Override public int receiveEnergy(int amount,boolean simulate) {
            if (!canReceive() || amount<=0 || !simulate && e.getLevel().isClientSide) return 0;
            e.ports.refresh(e);
            int n=Math.min(amount,Math.min(e.ports.energy,e.energyCapacity()-e.energy));
            if (n<=0) return 0;
            if (!simulate) {
                e.ports.energy-=n;
                e.energy+=n;
                e.ports.commit(e::changed);
            }
            return n;
        }
    }

    // 主动抽液时，FluidUtil 在模拟填入后先扣来源。邻机扣液回调即使关闭了面，也要收完
    // 已核准的这一笔。每次收液独立持有，外部能力不发放，下一次模拟重新查面。
    static final class Intake {
        private FluidStack approved=FluidStack.EMPTY;

        void reserve(FluidStack fluid,int amount) {
            approved=fluid.copyWithAmount(amount);
        }

        boolean confirm(FluidStack fluid,IFluidHandler.FluidAction action) {
            var offered=approved;
            approved=FluidStack.EMPTY;
            return action.execute() && !fluid.isEmpty() && fluid.getAmount()<=offered.getAmount()
                    && FluidStack.isSameFluidSameComponents(fluid,offered);
        }
    }

    private record Inlet(MachineEntity e,Direction face,Intake intake,FactoryPorts.Port port,IFluidHandler coolant) implements IFluidHandler {
        private Inlet(MachineEntity e,Direction face,Intake intake,FactoryPorts.Port port) {
            this(e,face,intake,port,e.fluids.port(face,INPUT,intake!=null,port));
        }
        private boolean cryogenic() { return coolant!=null && e.mode==4 && e.standaloneSides!=null; }
        private boolean open() { return e.ports.portOpen(e,face,INPUT,intake!=null,port); }
        @Override public int getTanks() { return 1; }
        @Override public FluidStack getFluidInTank(int tank) {
            if (cryogenic()) return coolant.getFluidInTank(tank);
            return tank==0 && open() && e.water>0?WATER.copyWithAmount(e.water):FluidStack.EMPTY;
        }
        @Override public int getTankCapacity(int tank) {
            if (cryogenic()) return coolant.getTankCapacity(tank);
            return tank==0 && open()?Math.max(e.fluidCapacity(),e.water):0;
        }
        @Override public boolean isFluidValid(int tank,FluidStack fluid) {
            if (cryogenic()) return coolant.isFluidValid(tank,fluid);
            return tank==0 && open() && !fluid.isEmpty() && FluidStack.isSameFluidSameComponents(fluid,WATER);
        }
        @Override public int fill(FluidStack fluid,FluidAction action) {
            boolean confirmed=intake!=null && intake.confirm(fluid,action);
            if (!confirmed && cryogenic()) return coolant.fill(fluid,action);
            if (!confirmed && !isFluidValid(0,fluid)) return 0;
            if (action.execute() && (e.isRemoved() || e.getLevel()==null || e.getLevel().isClientSide)) return 0;
            e.ports.refresh(e);
            int n=Math.min(fluid.getAmount(),Math.min(e.ports.water,e.fluidCapacity()-e.water));
            if (n<=0) return 0;
            if (action.execute()) {
                e.ports.water-=n;
                e.water+=n;
                e.ports.commit(e::changed);
            } else if (intake!=null) intake.reserve(fluid,n);
            return n;
        }
        @Override public FluidStack drain(FluidStack fluid,FluidAction action) { return FluidStack.EMPTY; }
        @Override public FluidStack drain(int amount,FluidAction action) { return FluidStack.EMPTY; }
    }

    static void tick(MachineEntity e) {
        var level=e.getLevel();
        if (level==null || level.isClientSide || e.isRemoved() || e.tier<3 || !e.pull && !e.push || e.ports.busy) return;
        // 机组还有机壳上的附加面，不能只看主控五面
        if (e.standaloneSides==null && !MachinePortState.transfers(e.sides,e.pull,e.push)) return;
        e.ports.refresh(e);
        // 邻机回调只能看到被占用的外部端口，内部操作仍走同样的槽位判定和限额
        e.ports.commit(()->e.ports.transfer(e));
    }

    private void transfer(MachineEntity e) {
        var level=e.getLevel();
        var front=e.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
        var routes=FactoryPorts.routes(e,front);
        int count=routes==null?e.sides.length:routes.count();
        if (count==0) return;
        cursor%=count;
        int first=cursor;
        for (int i=0;i<count;i++) {
            int index=(first+i)%count;
            int access=MachinePortState.material(routes==null?e.sides[index]:routes.mode(index));
            boolean pull=access==INPUT && e.pull;
            if (!pull && (access!=OUTPUT || !e.push)) continue;
            boolean freezer=e.kind.equals("freezer");
            boolean cold=freezer && routes!=null && e.mode==4;
            boolean fill=pull && freezer && !cold && water>0 && e.water<e.fluidCapacity();
            boolean fluid=water>0 && (pull?(!freezer || cold) && e.fluids.inlet && (e.fluids.input.getAmount()<e.fluidCapacity()
                    || e.fluids.rockFormer && e.fluids.output.getAmount()<e.fluidCapacity()):
                    e.fluids.outlet && (!e.fluids.output.isEmpty() || !e.fluids.oxygen.isEmpty()));
            boolean cargo=items>0 && (pull?hasRoom(e):!e.getItem(2).isEmpty() || !e.getItem(4).isEmpty()
                    || e.kind.equals("sawmill") && !e.getItem(5).isEmpty() || spentBucket(e) || e.assembler!=null);
            if (!cargo && !fill && !fluid) continue;
            var neighbor=routes==null?FactoryPorts.neighbor(e,front,index):routes.neighbor(index);
            if (neighbor==null || !level.hasChunkAt(neighbor.pos())) continue;
            var port=routes==null?null:routes.port(index);
            if (routes!=null && index>=2 && port==null) continue;
            var face=port==null?side(front,index):port.side();
            var pos=neighbor.pos();
            var opposite=neighbor.face().getOpposite();
            if (fill) {
                var source=level.getCapability(Capabilities.FluidHandler.BLOCK,pos,opposite);
                if (source!=null) {
                    var moved=FluidUtil.tryFluidTransfer(new Inlet(e,face,new Intake(),port),source,WATER.copyWithAmount(water),true);
                    if (!moved.isEmpty() && cursor==first) cursor=(index+1)%count;
                }
            }
            if (fluid) {
                var target=!pull && e.fluids.electrolyzer?ReactorGases.neighbor(level,pos,opposite)
                        :level.getCapability(Capabilities.FluidHandler.BLOCK,pos,opposite);
                var tank=e.fluids.port(face,access,true,port);
                boolean sent=false;
                if (target!=null) {
                    var moved=!pull?pushFluid(tank,target)
                            :e.fluids.rockFormer?pullRockFeed(e,tank,target)
                            :routes!=null && (e.kind.equals("squeezer") || e.kind.equals("melter") || cold)?pullFeed(e,tank,target)
                            :e.kind.equals("squeezer")?pullSteam(tank,target)
                            :e.kind.equals("melter") || e.fluids.electrolyzer?FluidUtil.tryFluidTransfer(tank,target,WATER.copyWithAmount(water),true)
                            :e.fluids.input.isEmpty()?FluidUtil.tryFluidTransfer(tank,target,water,true)
                            :FluidUtil.tryFluidTransfer(tank,target,e.fluids.input.copyWithAmount(water),true);
                    sent=!moved.isEmpty();
                }
                if (!sent && Conduits.MEK && (e.kind.equals("filler") || e.kind.equals("squeezer")
                        || e.kind.equals("melter") || !pull && (freezer || e.kind.equals("pump"))))
                    sent=MekGasPort.transfer(e,tank,pos,opposite,pull,water)>0;
                if (sent) cursor=(index+1)%count;
            }
            if (!cargo) continue;
            var handler=level.getCapability(Capabilities.ItemHandler.BLOCK,pos,opposite);
            if (handler==null) continue;
            var here=new Cargo(e,face,access,true,port);
            int before=items;
            if (pull) move(e,handler,here);
            else move(e,here,handler);
            if (items<before) cursor=(index+1)%count;
        }
    }

    // 同一管网同时供给两种介质时先补足开工所需的一桶熔岩，避免清水占满每刻流量。
    private FluidStack pullRockFeed(MachineEntity machine,IFluidHandler tank,IFluidHandler source) {
        int lava=machine.fluids.output.getAmount();
        if (lava<1000) {
            var moved=FluidUtil.tryFluidTransfer(tank,source,new FluidStack(Fluids.LAVA,Math.min(water,1000-lava)),true);
            if (!moved.isEmpty()) return moved;
        }
        if (machine.fluids.input.getAmount()<machine.fluidCapacity()) {
            var moved=FluidUtil.tryFluidTransfer(tank,source,WATER.copyWithAmount(water),true);
            if (!moved.isEmpty()) return moved;
        }
        return lava>=1000 && lava<machine.fluidCapacity()
                ?FluidUtil.tryFluidTransfer(tank,source,new FluidStack(Fluids.LAVA,water),true):FluidStack.EMPTY;
    }

    // 多仓上游按介质试取，避免第一仓的液体挡住相邻的气体
    private FluidStack pullFeed(MachineEntity machine,IFluidHandler tank,IFluidHandler source) {
        var held=machine.fluids.input;
        if (!held.isEmpty()) {
            if (ReactorGases.isSteam(held)) return pullSteam(tank,source);
            return FluidUtil.tryFluidTransfer(tank,source,held.copyWithAmount(water),true);
        }
        // 蒸汽耗尽后不主动吸回冷凝水占仓，铜盘管制汽和外部预灌清水照常
        boolean evaporator=false;
        if (machine.kind.equals("melter")) {
            var plan=Factories.workingPlan(machine);
            evaporator=plan!=null && plan.id().equals("evaporation");
            if (evaporator && machine.getItem(0).is(Machines.item("copper_boiler_coil")))
                return FluidUtil.tryFluidTransfer(tank,source,WATER.copyWithAmount(water),true);
        }
        for (int i=0;i<source.getTanks();i++) {
            var feed=source.getFluidInTank(i);
            if (feed.isEmpty() || evaporator && feed.is(Fluids.WATER) || !tank.isFluidValid(0,feed)) continue;
            var moved=FluidUtil.tryFluidTransfer(tank,source,feed.copyWithAmount(water),true);
            if (!moved.isEmpty()) return moved;
        }
        return FluidStack.EMPTY;
    }

    // 各出料仓独立试送，过滤管与已有存料的罐子只收匹配的介质
    private FluidStack pushFluid(IFluidHandler tank,IFluidHandler target) {
        if (tank.getTanks()==1) return FluidUtil.tryFluidTransfer(target,tank,water,true);
        for (int i=0;i<tank.getTanks();i++) {
            var gas=tank.getFluidInTank(i);
            if (gas.isEmpty()) continue;
            var moved=FluidUtil.tryFluidTransfer(target,tank,gas.copyWithAmount(water),true);
            if (!moved.isEmpty()) return moved;
        }
        return FluidStack.EMPTY;
    }

    // 用来源自身的流体种类取汽，进入机组后再归一化
    private FluidStack pullSteam(IFluidHandler tank,IFluidHandler source) {
        var steam=new FluidStack(ReactorGases.steam(),water);
        var moved=FluidUtil.tryFluidTransfer(tank,source,steam,true);
        if (moved.isEmpty() && Conduits.MEK) {
            for (int i=0;i<source.getTanks();i++) {
                var fluid=source.getFluidInTank(i);
                if (!fluid.is(ReactorGases.steam()) && ReactorGases.isSteam(fluid))
                    return FluidUtil.tryFluidTransfer(tank,source,fluid.copyWithAmount(water),true);
            }
        }
        return moved;
    }

    private void move(MachineEntity e,IItemHandler from,IItemHandler to) {
        for (int slot=0;slot<from.getSlots() && items>0;slot++) {
            var offer=from.extractItem(slot,items,true);
            if (offer.isEmpty()) continue;
            int count=offer.getCount()-ItemHandlerHelper.insertItem(to,offer,true).getCount();
            if (count<=0) continue;
            var actual=from.extractItem(slot,count,false);
            if (actual.isEmpty()) continue;
            var rest=ItemHandlerHelper.insertItem(to,actual,false);
            if (rest.isEmpty()) continue;
            // 邻机实际收量少于模拟时先退回原槽，外部只读源无法退回的余量原地落出
            if (from instanceof Cargo source && source.local) {
                items+=rest.getCount();
                int index=source.physical(slot);
                e.setItem(index,rest.copyWithCount(e.getItem(index).getCount()+rest.getCount()));
            } else {
                var remainder=from.insertItem(slot,rest,false);
                var p=e.getBlockPos();
                if (!remainder.isEmpty()) Containers.dropItemStack(e.getLevel(),p.getX(),p.getY(),p.getZ(),remainder);
            }
        }
    }
}
