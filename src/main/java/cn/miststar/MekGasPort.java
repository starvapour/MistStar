package cn.miststar;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import mekanism.api.Action;
import mekanism.api.MekanismAPI;
import mekanism.api.MekanismAPITags;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalBuilder;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.ItemCapability;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.registries.RegisterEvent;

// 气罐、加工机和发电站的化学品视图，仅在安装 Mekanism 时加载，一单位化学品对应一毫桶气体
final class MekGasPort implements IChemicalHandler {
    private static final ResourceLocation HANDLER=ResourceLocation.parse("mekanism:chemical_handler");

    static void register(IEventBus bus) {
        bus.addListener(MekGasPort::chemicals);
        bus.addListener(MekGasPort::capabilities);
    }

    private static ResourceLocation id(String key) {
        return ResourceLocation.fromNamespaceAndPath("miststar",key+"_vapor");
    }

    // 发电子模组拥有氘、氚的注册权，按模块选择，不依赖各自收到注册事件的先后
    static ResourceLocation reactorId(ReactorGases.Gas gas) {
        if (gas.id().equals("steam")) return ResourceLocation.parse("mekanism:steam");
        if (gas.id().equals("hydrogen")) return ResourceLocation.parse("mekanism:hydrogen");
        if (gas.id().equals("oxygen")) return ResourceLocation.parse("mekanism:oxygen");
        boolean generators=(gas.id().equals("deuterium") || gas.id().equals("tritium"))
                && ModList.get().isLoaded("mekanismgenerators");
        return ResourceLocation.fromNamespaceAndPath(generators?"mekanismgenerators":"miststar",gas.id());
    }

    private static void chemicals(RegisterEvent event) {
        event.register(MekanismAPI.CHEMICAL_REGISTRY_NAME,registry->{
            for (String key:MaterialPhases.MATERIALS) {
                int tint=MaterialPhases.color(key)&0xffffff;
                registry.register(id(key),new Chemical(ChemicalBuilder.builder().tint(tint)));
            }
            for (var gas:ReactorGases.ALL) {
                var key=reactorId(gas);
                if (key.getNamespace().equals("miststar"))
                    registry.register(key,new Chemical(ChemicalBuilder.builder().tint(gas.tint()&0xffffff)));
            }
        });
    }

    // 管、罐与机组使用同一映射，重载数据包后仍按当前气态标签复核
    static void forEachMapping(BiConsumer<Fluid,Holder<Chemical>> pair) {
        var registry=MekanismAPI.CHEMICAL_REGISTRY;
        for (String key:MaterialPhases.MATERIALS)
            pair.accept(MaterialPhases.vapor(key),registry.getHolder(id(key)).orElseThrow());
        for (var gas:ReactorGases.ALL)
            registry.getHolder(reactorId(gas)).ifPresent(chemical->pair.accept(gas.fluid(),chemical));
    }

    private static final class Gases {
        final Map<Fluid,Holder<Chemical>> chemicals=new HashMap<>();
        final Map<Holder<Chemical>,Fluid> fluids=new HashMap<>();

        Gases() {
            forEachMapping((fluid,gas)->{
                if (chemicals.put(fluid,gas)!=null || fluids.put(gas,fluid)!=null)
                    throw new IllegalStateException("Duplicate gas mapping: "+gas);
            });
        }

        IChemicalHandler view(IFluidHandler handler) {
            return handler instanceof PhaseTank.Port port && port.gas() && port.active()?new MekGasPort(port,this):null;
        }
    }

    private static final BlockCapability<IChemicalHandler,Direction> BLOCK=BlockCapability.createSided(HANDLER,IChemicalHandler.class);
    private static Gases mappings;

    private static void capabilities(RegisterCapabilitiesEvent event) {
        mappings=new Gases();
        var item=ItemCapability.createVoid(HANDLER,IChemicalHandler.class);
        event.registerBlockEntity(BLOCK,Machines.TYPE.get(),MekGasPort::machineView);
        event.registerBlockEntity(BLOCK,GridPower.TYPE.get(),MekGasPort::machineView);
        event.registerBlockEntity(BLOCK,ComputeServer.TYPE.get(),MekGasPort::machineView);
        event.registerBlockEntity(BLOCK,CreativeReservoir.TYPE.get(),(unit,side)->unit.gas?new MekGasPort(unit,mappings,unit):null);
        event.registerBlockEntity(BLOCK,Factories.TYPE.get(),(anchor,side)->factoryView(FactoryPorts.port(anchor,side)));
        event.registerBlock(BLOCK,(level,pos,state,entity,side)->factoryView(FactoryPorts.port(level,pos,side)),FactoryPorts.beds());
        for (int tier=0;tier<PhaseTank.TIERS;tier++) {
            var tank=(PhaseTankItem)Wildlife.get(PhaseTank.tank(true,tier));
            event.registerItem(item,(stack,ctx)->mappings.view(stack.getCapability(Capabilities.FluidHandler.ITEM)),tank);
            event.registerBlock(BLOCK,(level,pos,state,entity,side)->mappings.view(
                    Capabilities.FluidHandler.BLOCK.getCapability(level,pos,state,entity,side)),tank.getBlock());
        }
    }

    // 只向未通过流体通道收料的外部化学品端口供气，含额外组分的样品保留在流体通道
    static BooleanSupplier outlet(CreativeReservoir.Unit unit,ServerLevel world,BlockPos pos,Direction side,Runnable changed) {
        var cache=BlockCapabilityCache.create(BLOCK,world,pos,side,()->!unit.isRemoved(),changed);
        var source=new MekGasPort(unit,mappings,unit);
        return ()->{
            var other=cache.getCapability();
            if (other==null || other instanceof MekGasPort || other instanceof ConduitGas) return false;
            var gas=source.getChemicalInTank(0);
            if (!gas.isEmpty()) {
                long offered=gas.getAmount();
                if (other.insertChemical(gas,Action.EXECUTE).getAmount()<offered) unit.delivered();
            }
            return true;
        };
    }

    // 保留单机原有蒸汽端口，新增化工气路随有效多方块绑定打开
    private static boolean line(MachineEntity machine) {
        var level=machine.getLevel();
        var binding=level==null?null:FactoryLookup.binding(level,machine.getBlockPos());
        if (binding==null || binding.core()!=machine) return false;
        var id=binding.plan().id();
        return IndustrialFluids.process(id) || id.equals("cryo") || id.equals("evaporation");
    }

    private static boolean supports(MachineEntity machine,int access) {
        return switch (machine.kind) {
            case "filler" -> true;
            case "melter" -> machine.tier>=2 && access==2 || machine.tier>=3 && access==1 && line(machine);
            case "squeezer" -> machine.tier>=3 && (access==1 || access==2 && line(machine));
            case "electrolyzer" -> machine.tier>=2 && access==2;
            case "pump" -> machine.tier>=3 && access==2 && line(machine);
            case "freezer" -> machine.tier>=4 && access==2 && line(machine);
            default -> false;
        };
    }

    // 沿用原生端口的额度和失效检查，冷却水口不暴露化学品
    private static IFluidHandler gasPort(BlockEntity entity,Direction side) {
        if (side==null || entity.isRemoved() || entity.getLevel()==null) return null;
        if (entity instanceof GridPowerEntity core) return core.gasPort(side);
        if (entity instanceof ComputeServer.Entity server)
            return MachinePortState.material(server.mode(side))==2?server.fluid(side):null;
        if (entity instanceof MachineEntity machine) {
            for (int access=1;access<=2;access++)
                if (supports(machine,access) && machine.ports.portOpen(machine,side,access,true))
                    return machine.fluids.port(side,access,false);
        }
        return null;
    }

    private static MekGasPort machineView(BlockEntity entity,Direction side) {
        var port=gasPort(entity,side);
        return port==null?null:new MekGasPort(port,mappings,entity);
    }

    private static MekGasPort factoryView(FactoryPorts.Port port) {
        if (port==null || port.core() instanceof MachineEntity machine
                && !supports(machine,MachinePortState.material(port.mode()))) return null;
        var gas=port.gas();
        return gas==null?null:new MekGasPort(gas,mappings,port.core());
    }

    static IFluidHandler neighbor(Level level,BlockPos pos,Direction side,IFluidHandler fluid) {
        var gas=level.getCapability(BLOCK,pos,side);
        if (gas==null || gas instanceof MekGasPort || gas instanceof ConduitGas) return fluid;
        return new Neighbor(fluid,gas,fluid==null?0:fluid.getTanks());
    }

    // 机组主动访问外设时优先走原生流体接口，拒收后才查询化学口，不分拆同一笔
    private record Neighbor(IFluidHandler fluid,IChemicalHandler gas,int count) implements IFluidHandler {
        private FluidStack medium(ChemicalStack sample) {
            if (sample.isEmpty()) return FluidStack.EMPTY;
            var holder=sample.getChemicalHolder();
            var type=mappings.fluids.get(holder);
            return ReactorGases.sealed(type) && holder.is(MekanismAPITags.Chemicals.GASEOUS)?
                    new FluidStack(type,(int)Math.min(Integer.MAX_VALUE,sample.getAmount())):FluidStack.EMPTY;
        }
        private ChemicalStack packet(FluidStack sample) {
            if (sample.isEmpty() || !sample.isComponentsPatchEmpty() || !ReactorGases.sealed(sample.getFluid()))
                return ChemicalStack.EMPTY;
            var holder=mappings.chemicals.get(ReactorGases.canonical(sample.getFluid()));
            return holder!=null && holder.is(MekanismAPITags.Chemicals.GASEOUS)?
                    new ChemicalStack(holder,sample.getAmount()):ChemicalStack.EMPTY;
        }
        @Override public int getTanks() { return count+gas.getChemicalTanks(); }
        @Override public FluidStack getFluidInTank(int tank) {
            if (tank<0 || tank>=getTanks()) return FluidStack.EMPTY;
            return tank<count?fluid.getFluidInTank(tank):medium(gas.getChemicalInTank(tank-count));
        }
        @Override public int getTankCapacity(int tank) {
            if (tank<0 || tank>=getTanks()) return 0;
            return tank<count?fluid.getTankCapacity(tank):(int)Math.min(Integer.MAX_VALUE,gas.getChemicalTankCapacity(tank-count));
        }
        @Override public boolean isFluidValid(int tank,FluidStack sample) {
            if (tank<0 || tank>=getTanks()) return false;
            if (tank<count) return fluid.isFluidValid(tank,sample);
            var chemical=packet(sample);
            return !chemical.isEmpty() && gas.isValid(tank-count,chemical);
        }
        @Override public int fill(FluidStack sample,FluidAction action) {
            int moved=fluid==null?0:fluid.fill(sample,action);
            if (moved!=0) return moved;
            var chemical=packet(sample);
            if (chemical.isEmpty()) return 0;
            var excess=gas.insertChemical(chemical,action.execute()?Action.EXECUTE:Action.SIMULATE);
            return Math.clamp(sample.getAmount()-excess.getAmount(),0,sample.getAmount());
        }
        @Override public FluidStack drain(FluidStack sample,FluidAction action) {
            var moved=fluid==null?FluidStack.EMPTY:fluid.drain(sample,action);
            if (!moved.isEmpty()) return moved;
            var chemical=packet(sample);
            if (chemical.isEmpty()) return FluidStack.EMPTY;
            var got=gas.extractChemical(chemical,action.execute()?Action.EXECUTE:Action.SIMULATE);
            return !got.isEmpty() && ChemicalStack.isSameChemical(chemical,got)
                    ?sample.copyWithAmount((int)got.getAmount()):FluidStack.EMPTY;
        }
        @Override public FluidStack drain(int amount,FluidAction action) {
            if (amount<=0) return FluidStack.EMPTY;
            var moved=fluid==null?FluidStack.EMPTY:fluid.drain(amount,action);
            if (!moved.isEmpty()) return moved;
            for (int i=0;i<gas.getChemicalTanks();i++) {
                var offer=medium(gas.getChemicalInTank(i));
                if (offer.isEmpty()) continue;
                var got=medium(gas.extractChemical(i,amount,action.execute()?Action.EXECUTE:Action.SIMULATE));
                if (!got.isEmpty()) return got;
            }
            return FluidStack.EMPTY;
        }
    }

    private static boolean connected(MachineEntity machine,BlockPos neighbor,Direction side,int access) {
        var front=machine.getBlockState().getValue(Machines.FACING);
        var routes=FactoryPorts.routes(machine,front);
        int count=routes==null?machine.sides.length:routes.count();
        for (int i=0;i<count;i++) {
            if (MachinePortState.material(routes==null?machine.sides[i]:routes.mode(i))!=access) continue;
            var end=routes==null?FactoryPorts.neighbor(machine,front,i):routes.neighbor(i);
            if (end==null || end.face()!=side.getOpposite() || !end.pos().equals(neighbor)) continue;
            var port=routes==null?null:routes.port(i);
            if (routes!=null && i>=2 && port==null) continue;
            var face=port==null?MachinePorts.side(front,i):port.side();
            return machine.ports.portOpen(machine,face,access,true,port);
        }
        return false;
    }

    static int transfer(MachineEntity machine,IFluidHandler port,BlockPos neighbor,Direction side,boolean pull,int limit) {
        int access=pull?1:2;
        if (limit<=0 || port==null || side==null || !supports(machine,access) || machine.tier<3
                || machine.fluids.busy || !(machine.getLevel() instanceof ServerLevel level)
                || !level.getServer().isSameThread() || !VaporCloud.loaded(level,neighbor)
                || port.getTankCapacity(0)==0 || !connected(machine,neighbor,side,access)) return 0;
        var other=level.getCapability(BLOCK,neighbor,side);
        if (other==null || other instanceof MekGasPort) return 0;
        var own=new MekGasPort(port,mappings,machine);
        var source=pull?other:own;
        var target=pull?own:other;
        for (int tank=0;tank<source.getChemicalTanks();tank++) {
            var offer=source.extractChemical(tank,limit,Action.SIMULATE);
            if (offer.isEmpty() || !mappings.fluids.containsKey(offer.getChemicalHolder())) continue;
            long n=offer.getAmount()-target.insertChemical(offer,Action.SIMULATE).getAmount();
            if (n<=0 || !own.active(0)) continue;
            var request=offer.copyWithAmount(n);
            var endpoint=level.getCapability(BLOCK,neighbor,side);
            if (endpoint==null || endpoint instanceof MekGasPort || !own.active(0) || !own.permitted(Action.EXECUTE)
                    || !connected(machine,neighbor,side,access)) return 0;
            // 预留本端已通过模拟的仓位，在外设执行回调结束后按实际量扣账
            ChemicalStack moved;
            machine.fluids.busy=true;
            try {
                if (pull) moved=endpoint.extractChemical(request,Action.EXECUTE);
                else moved=request.copyWithAmount(n-endpoint.insertChemical(request,Action.EXECUTE).getAmount());
            } finally { machine.fluids.busy=false; }
            if (moved.isEmpty() || !ChemicalStack.isSameChemical(request,moved)) return 0;
            if (!own.permitted(Action.EXECUTE)) {
                if (pull) endpoint.insertChemical(moved,Action.EXECUTE);
                return 0;
            }
            int amount=(int)moved.getAmount();
            if (!own.active(0)) {
                // 执行回调中关闭了面，已获准的这一笔仍归原仓，旧面不再对外开放
                port=machine.fluids.port(null,access,true);
                amount=machine.ports.flow(machine,amount,true);
            }
            var fluid=new FluidStack(medium(port,pull?0:tank,mappings.fluids.get(request.getChemicalHolder())),amount);
            var execute=IFluidHandler.FluidAction.EXECUTE;
            return pull?port.fill(fluid,execute):port.drain(fluid,execute).getAmount();
        }
        return 0;
    }

    // 邻机只提供化学品接口时也能主动输送，按目标实际可接收的数量取出
    static int transfer(PhaseTank.Vessel vessel,BlockPos neighbor,Direction side,boolean pull,int limit) {
        var other=vessel.getLevel().getCapability(BLOCK,neighbor,side);
        if (other==null || other instanceof MekGasPort) return 0;
        var own=new MekGasPort(vessel,mappings);
        IChemicalHandler source=pull?other:own;
        IChemicalHandler target=pull?own:other;
        for (int tank=0;tank<source.getChemicalTanks();tank++) {
            var offered=source.extractChemical(tank,limit,Action.SIMULATE);
            if (offered.isEmpty()) continue;
            long amount=offered.getAmount()-target.insertChemical(offered,Action.SIMULATE).getAmount();
            if (amount<=0) continue;
            if (!pull) {
                var sample=vessel.contents();
                if (!ChemicalStack.isSameChemical(own.chemical(sample),offered)) return 0;
                return vessel.push(sample,(int)amount,fluid->{
                    var sent=own.chemical(fluid);
                    return (int)(sent.getAmount()-target.insertChemical(sent,Action.EXECUTE).getAmount());
                });
            }
            var sent=source.extractChemical(tank,amount,Action.EXECUTE);
            if (sent.isEmpty()) continue;
            var rest=target.insertChemical(sent,Action.EXECUTE);
            if (!rest.isEmpty()) source.insertChemical(rest,Action.EXECUTE);
            return (int)(sent.getAmount()-rest.getAmount());
        }
        return 0;
    }

    private final IFluidHandler cell;
    private final Gases gases;
    private final BlockEntity owner;

    private MekGasPort(PhaseTank.Port cell,Gases gases) {
        this(cell,gases,null);
    }

    private MekGasPort(IFluidHandler cell,Gases gases,BlockEntity owner) {
        this.cell=cell;
        this.gases=gases;
        this.owner=owner;
    }

    private boolean active(int tank) {
        if (tank<0 || tank>=cell.getTanks()) return false;
        if (cell instanceof PhaseTank.Port port) return port.active() && port.gas();
        return owner!=null && !owner.isRemoved() && cell.getTankCapacity(tank)>0;
    }

    private boolean permitted(Action action) {
        if (cell instanceof PhaseTank.Port port) return action==Action.SIMULATE || port.serverSide();
        return owner.getLevel() instanceof ServerLevel level && level.getServer().isSameThread()
                && VaporCloud.loaded(level,owner.getBlockPos()) && level.getBlockEntity(owner.getBlockPos())==owner;
    }

    @Override public int getChemicalTanks() { return cell.getTanks(); }

    @Override public long getChemicalTankCapacity(int tank) {
        return active(tank)?cell.getTankCapacity(tank):0;
    }

    private ChemicalStack chemical(FluidStack fluid) {
        // 额外组分无法由 ChemicalStack 表达，保留在原流体槽中
        if (!PhaseTank.accepts(true,fluid) || !fluid.isComponentsPatchEmpty()) return ChemicalStack.EMPTY;
        var gas=gases.chemicals.get(ReactorGases.canonical(fluid.getFluid()));
        return gas!=null && gas.is(MekanismAPITags.Chemicals.GASEOUS)
                ?new ChemicalStack(gas,fluid.getAmount()):ChemicalStack.EMPTY;
    }

    @Override public ChemicalStack getChemicalInTank(int tank) {
        return active(tank)?chemical(cell.getFluidInTank(tank)):ChemicalStack.EMPTY;
    }

    @Override public void setChemicalInTank(int tank,ChemicalStack stack) {
        // 外部请求必须经过插入或提取，直接赋值会绕过库存和容量检查
    }

    // 已储存 Mek 原生流体时沿用该槽的源 ID；空槽写入岚星的标准工质。
    static Fluid medium(IFluidHandler cell,int tank,Fluid fluid) {
        if (fluid!=ReactorGases.steam()) return fluid;
        var held=cell.getFluidInTank(tank);
        return ReactorGases.isSteam(held)?held.getFluid():fluid;
    }

    @Override public boolean isValid(int tank,ChemicalStack stack) {
        if (stack.isEmpty() || !active(tank)) return false;
        var gas=stack.getChemicalHolder();
        var fluid=gases.fluids.get(gas);
        return fluid!=null && gas.is(MekanismAPITags.Chemicals.GASEOUS)
                && cell.isFluidValid(tank,new FluidStack(medium(cell,tank,fluid),1));
    }

    @Override public ChemicalStack insertChemical(int tank,ChemicalStack stack,Action action) {
        if (!isValid(tank,stack) || !permitted(action)) return stack;
        int amount=(int)Math.min(stack.getAmount(),cell.getTankCapacity(tank));
        var offered=new FluidStack(medium(cell,tank,gases.fluids.get(stack.getChemicalHolder())),amount);
        int accepted=cell.fill(offered,action.toFluidAction());
        return accepted==0?stack:stack.copyWithAmount(stack.getAmount()-accepted);
    }

    @Override public ChemicalStack extractChemical(int tank,long amount,Action action) {
        if (amount<=0 || !active(tank) || !permitted(action)) return ChemicalStack.EMPTY;
        var stored=cell.getFluidInTank(tank);
        if (chemical(stored).isEmpty()) return ChemicalStack.EMPTY;
        int requested=(int)Math.min(amount,stored.getAmount());
        return chemical(cell.drain(stored.copyWithAmount(requested),action.toFluidAction()));
    }
}
