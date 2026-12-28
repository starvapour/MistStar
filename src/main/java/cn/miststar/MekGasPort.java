package cn.miststar;

import java.util.HashMap;
import java.util.Map;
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
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.ItemCapability;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.registries.RegisterEvent;

// 气罐和灌装机的化学品视图，仅在安装 Mekanism 时加载，一单位化学品对应一毫桶蒸气
final class MekGasPort implements IChemicalHandler {
    private static final ResourceLocation HANDLER=ResourceLocation.parse("mekanism:chemical_handler");

    static void register(IEventBus bus) {
        bus.addListener(MekGasPort::chemicals);
        bus.addListener(MekGasPort::capabilities);
    }

    private static ResourceLocation id(String key) {
        return ResourceLocation.fromNamespaceAndPath("miststar",key+"_vapor");
    }

    private static void chemicals(RegisterEvent event) {
        event.register(MekanismAPI.CHEMICAL_REGISTRY_NAME,registry->{
            for (String key:MaterialPhases.MATERIALS) {
                int tint=MaterialPhases.color(key)&0xffffff;
                registry.register(id(key),new Chemical(ChemicalBuilder.builder().tint(tint)));
            }
        });
    }

    // 只映射本模组已注册的材料，重载数据包后仍按当前气态标签复核
    private static final class Gases {
        final Map<Fluid,Holder<Chemical>> chemicals=new HashMap<>();
        final Map<Holder<Chemical>,Fluid> fluids=new HashMap<>();

        Gases() {
            for (String key:MaterialPhases.MATERIALS) {
                var fluid=MaterialPhases.vapor(key);
                var gas=MekanismAPI.CHEMICAL_REGISTRY.getHolder(id(key)).orElseThrow();
                if (chemicals.put(fluid,gas)!=null || fluids.put(gas,fluid)!=null)
                    throw new IllegalStateException("Duplicate vapor mapping: "+id(key));
            }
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
        event.registerBlockEntity(BLOCK,Machines.TYPE.get(),(machine,side)->{
            if (!machine.kind.equals("filler") || side==null) return null;
            int access=machine.ports.portOpen(machine,side,1,true)?1:2;
            if (!machine.ports.portOpen(machine,side,access,true)) return null;
            return new MekGasPort(machine.fluids.port(side,access,false),mappings,machine);
        });
        for (int tier=0;tier<PhaseTank.TIERS;tier++) {
            var tank=(PhaseTankItem)Wildlife.get(PhaseTank.tank(true,tier));
            event.registerItem(item,(stack,ctx)->mappings.view(stack.getCapability(Capabilities.FluidHandler.ITEM)),tank);
            event.registerBlock(BLOCK,(level,pos,state,entity,side)->mappings.view(
                    Capabilities.FluidHandler.BLOCK.getCapability(level,pos,state,entity,side)),tank.getBlock());
        }
    }

    static int transfer(MachineEntity machine,IFluidHandler port,BlockPos neighbor,Direction side,boolean pull,int limit) {
        int access=pull?1:2;
        if (limit<=0 || port==null || side==null || !machine.kind.equals("filler") || machine.tier<3
                || machine.fluids.busy || !(machine.getLevel() instanceof ServerLevel level)
                || !level.getServer().isSameThread() || !VaporCloud.loaded(level,neighbor)
                || !machine.getBlockPos().equals(neighbor.relative(side)) || port.getTankCapacity(0)==0
                || !machine.ports.portOpen(machine,side.getOpposite(),access,true)) return 0;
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
            if (endpoint==null || endpoint instanceof MekGasPort || !own.active(0) || !own.permitted(Action.EXECUTE)) return 0;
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
            var fluid=new FluidStack(mappings.fluids.get(request.getChemicalHolder()),amount);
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
    private final MachineEntity machine;

    private MekGasPort(PhaseTank.Port cell,Gases gases) {
        this(cell,gases,null);
    }

    private MekGasPort(IFluidHandler cell,Gases gases,MachineEntity machine) {
        this.cell=cell;
        this.gases=gases;
        this.machine=machine;
    }

    private boolean active(int tank) {
        if (tank!=0) return false;
        if (cell instanceof PhaseTank.Port port) return port.active() && port.gas();
        return machine!=null && !machine.isRemoved() && cell.getTankCapacity(0)>0;
    }

    private boolean permitted(Action action) {
        if (cell instanceof PhaseTank.Port port) return action==Action.SIMULATE || port.serverSide();
        return machine.getLevel() instanceof ServerLevel level && level.getServer().isSameThread()
                && VaporCloud.loaded(level,machine.getBlockPos()) && level.getBlockEntity(machine.getBlockPos())==machine;
    }

    @Override public int getChemicalTanks() { return 1; }

    @Override public long getChemicalTankCapacity(int tank) {
        return active(tank)?cell.getTankCapacity(0):0;
    }

    private ChemicalStack chemical(FluidStack fluid) {
        // 额外组分无法由 ChemicalStack 表达，保留在原流体槽中
        if (!PhaseTank.accepts(true,fluid) || !fluid.isComponentsPatchEmpty()) return ChemicalStack.EMPTY;
        var gas=gases.chemicals.get(fluid.getFluid());
        return gas!=null && gas.is(MekanismAPITags.Chemicals.GASEOUS)
                ?new ChemicalStack(gas,fluid.getAmount()):ChemicalStack.EMPTY;
    }

    @Override public ChemicalStack getChemicalInTank(int tank) {
        return active(tank)?chemical(cell.getFluidInTank(0)):ChemicalStack.EMPTY;
    }

    @Override public void setChemicalInTank(int tank,ChemicalStack stack) {
        // 外部请求必须经过插入或提取，直接赋值会绕过库存和容量检查
    }

    @Override public boolean isValid(int tank,ChemicalStack stack) {
        if (stack.isEmpty() || !active(tank)) return false;
        var gas=stack.getChemicalHolder();
        var fluid=gases.fluids.get(gas);
        return fluid!=null && gas.is(MekanismAPITags.Chemicals.GASEOUS) && cell.isFluidValid(0,new FluidStack(fluid,1));
    }

    @Override public ChemicalStack insertChemical(int tank,ChemicalStack stack,Action action) {
        if (!isValid(tank,stack) || !permitted(action)) return stack;
        int amount=(int)Math.min(stack.getAmount(),cell.getTankCapacity(0));
        var offered=new FluidStack(gases.fluids.get(stack.getChemicalHolder()),amount);
        int accepted=cell.fill(offered,action.toFluidAction());
        return accepted==0?stack:stack.copyWithAmount(stack.getAmount()-accepted);
    }

    @Override public ChemicalStack extractChemical(int tank,long amount,Action action) {
        if (amount<=0 || !active(tank) || !permitted(action)) return ChemicalStack.EMPTY;
        var stored=cell.getFluidInTank(0);
        if (chemical(stored).isEmpty()) return ChemicalStack.EMPTY;
        int requested=(int)Math.min(amount,stored.getAmount());
        return chemical(cell.drain(stored.copyWithAmount(requested),action.toFluidAction()));
    }
}
