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
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.ItemCapability;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.registries.RegisterEvent;

// 气罐的化学品视图。仅在安装 Mekanism 时加载，一单位化学品对应一毫桶蒸气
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
        for (int tier=0;tier<PhaseTank.TIERS;tier++) {
            var tank=(PhaseTankItem)Wildlife.get(PhaseTank.tank(true,tier));
            event.registerItem(item,(stack,ctx)->mappings.view(stack.getCapability(Capabilities.FluidHandler.ITEM)),tank);
            event.registerBlock(BLOCK,(level,pos,state,entity,side)->mappings.view(
                    Capabilities.FluidHandler.BLOCK.getCapability(level,pos,state,entity,side)),tank.getBlock());
        }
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
            var sent=source.extractChemical(tank,amount,Action.EXECUTE);
            if (sent.isEmpty()) continue;
            var rest=target.insertChemical(sent,Action.EXECUTE);
            if (!rest.isEmpty()) source.insertChemical(rest,Action.EXECUTE);
            return (int)(sent.getAmount()-rest.getAmount());
        }
        return 0;
    }

    private final PhaseTank.Port cell;
    private final Gases gases;

    private MekGasPort(PhaseTank.Port cell,Gases gases) {
        this.cell=cell;
        this.gases=gases;
    }

    private boolean active(int tank) {
        return tank==0 && cell.active() && cell.gas();
    }

    private boolean permitted(Action action) {
        return action==Action.SIMULATE || cell.serverSide();
    }

    @Override public int getChemicalTanks() { return 1; }

    @Override public long getChemicalTankCapacity(int tank) {
        return active(tank)?cell.getTankCapacity(0):0;
    }

    private ChemicalStack chemical(FluidStack fluid) {
        // 额外组分无法由 ChemicalStack 表达，保留在原流体槽中
        if (fluid.isEmpty() || !fluid.isComponentsPatchEmpty()) return ChemicalStack.EMPTY;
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
