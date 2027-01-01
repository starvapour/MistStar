package cn.miststar;

import java.util.HashMap;
import java.util.Map;
import mekanism.api.Action;
import mekanism.api.MekanismAPITags;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.ItemCapability;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;

// 两种接口共用同一端口的方向、结构校验、库存与额度。只在安装 Mekanism 时加载
final class StorageMekMedia implements IChemicalHandler {
    private static final ItemCapability<IChemicalHandler,Void> ITEM=ItemCapability.createVoid(
            ResourceLocation.parse("mekanism:chemical_handler"),IChemicalHandler.class);
    private static final Map<Fluid,Holder<Chemical>> TO_CHEMICAL=new HashMap<>();
    private static final Map<Holder<Chemical>,Fluid> TO_FLUID=new HashMap<>();

    static void register(RegisterCapabilitiesEvent event) {
        MekGasPort.forEachMapping((fluid,gas)->{
            TO_CHEMICAL.put(fluid,gas);
            TO_FLUID.put(gas,fluid);
        });
        event.registerBlockEntity(ConduitGas.BLOCK,StoragePort.TYPE.get(),(port,side)->{
            var flow=StorageTransfer.fluid(port,side);
            if (flow==null) return null;
            var core=port.core();
            return core!=null && core.kind==Storage.Kind.GAS?new StorageMekMedia(core,flow):null;
        });
    }

    private static FluidStack fluid(ChemicalStack sample) {
        if (sample.isEmpty()) return FluidStack.EMPTY;
        var id=sample.getChemicalHolder();
        var type=TO_FLUID.get(id);
        return type!=null && id.is(MekanismAPITags.Chemicals.GASEOUS)?
                new FluidStack(type,(int)Math.min(sample.getAmount(),Integer.MAX_VALUE)):FluidStack.EMPTY;
    }

    private static ChemicalStack chemical(FluidStack sample) {
        if (sample.isEmpty() || !sample.isComponentsPatchEmpty()) return ChemicalStack.EMPTY;
        var gas=TO_CHEMICAL.get(ReactorGases.canonical(sample.getFluid()));
        return gas!=null && gas.is(MekanismAPITags.Chemicals.GASEOUS)?
                new ChemicalStack(gas,sample.getAmount()):ChemicalStack.EMPTY;
    }

    private final StorageCore core;
    private final IFluidHandler port;

    private StorageMekMedia(StorageCore core,IFluidHandler port) {
        this.core=core;
        this.port=port;
    }

    @Override public int getChemicalTanks() { return port.getTanks(); }
    @Override public long getChemicalTankCapacity(int tank) {
        return port.getTankCapacity(tank)>0?core.stock.count(tank)+Math.max(0,core.capacity()-core.stock.amount()):0;
    }
    @Override public ChemicalStack getChemicalInTank(int tank) {
        var sample=chemical(port.getFluidInTank(tank));
        return sample.isEmpty()?ChemicalStack.EMPTY:sample.copyWithAmount(core.stock.count(tank));
    }
    @Override public void setChemicalInTank(int tank,ChemicalStack stack) {
        // 不允许直接覆盖共享库存
    }

    // 库存条目会在取空后换位，按槽写入时以该槽此刻的实际样品为准
    private FluidStack incoming(int tank,ChemicalStack stack) {
        if (tank<0 || tank>=getChemicalTanks()) return FluidStack.EMPTY;
        var sample=fluid(stack);
        if (sample.isEmpty()) return sample;
        var held=port.getFluidInTank(tank);
        if (held.isEmpty()) return sample;
        if (!held.isComponentsPatchEmpty() || ReactorGases.canonical(held.getFluid())!=sample.getFluid())
            return FluidStack.EMPTY;
        // 两种蒸汽共享一种化学品，续存时保留该槽原来的流体身份
        return held.copyWithAmount(sample.getAmount());
    }

    @Override public boolean isValid(int tank,ChemicalStack stack) {
        var sample=incoming(tank,stack);
        return !sample.isEmpty() && port.isFluidValid(tank,sample);
    }
    @Override public ChemicalStack insertChemical(ChemicalStack stack,Action action) {
        // Mek 的默认实现只尝试同种槽和空槽。这里的槽是库存目录，新种类与现有条目共享剩余容积。
        var sample=fluid(stack);
        if (sample.isEmpty()) return stack;
        if (sample.getFluid()==ReactorGases.steam()) {
            int tanks=getChemicalTanks();
            for (int i=0;i<tanks;i++) {
                var existing=port.getFluidInTank(i);
                if (ReactorGases.isSteam(existing)) {
                    sample=new FluidStack(existing.getFluid(),sample.getAmount());
                    break;
                }
            }
        }
        return insert(stack,sample,action);
    }
    @Override public ChemicalStack insertChemical(int tank,ChemicalStack stack,Action action) {
        return insert(stack,incoming(tank,stack),action);
    }
    private ChemicalStack insert(ChemicalStack stack,FluidStack sample,Action action) {
        if (sample.isEmpty()) return stack;
        int moved=port.fill(sample,action.toFluidAction());
        return moved>0?stack.copyWithAmount(stack.getAmount()-moved):stack;
    }
    @Override public ChemicalStack extractChemical(int tank,long amount,Action action) {
        if (tank<0 || tank>=getChemicalTanks() || amount<=0) return ChemicalStack.EMPTY;
        var sample=port.getFluidInTank(tank);
        if (chemical(sample).isEmpty()) return ChemicalStack.EMPTY;
        var demand=sample.copyWithAmount((int)Math.min(amount,sample.getAmount()));
        return chemical(port.drain(demand,action.toFluidAction()));
    }

    static IFluidHandler neighbor(Level level,BlockPos pos,Direction side,IFluidHandler nativePort) {
        var gas=level.getCapability(ConduitGas.BLOCK,pos,side);
        if (gas==null || gas instanceof ConduitGas || gas instanceof MekGasPort || gas instanceof StorageMekMedia)
            return nativePort;
        return new External(nativePort,gas);
    }

    static IFluidHandlerItem container(ItemStack one) {
        var gas=one.getCapability(ITEM);
        return gas==null || gas.getChemicalTanks()<=0?null:new Portable(one,gas);
    }

    private static final class Portable extends External implements IFluidHandlerItem {
        private final ItemStack stack;
        Portable(ItemStack stack,IChemicalHandler gas) {
            super(null,gas);
            this.stack=stack;
        }
        @Override public ItemStack getContainer() { return stack; }
    }

    // 外部机器可能同时带有独立液槽和化学槽。原生接口先行，整笔拒收时才走化学口
    private static class External implements IFluidHandler {
        private final IFluidHandler plain;
        private final IChemicalHandler gas;
        private final int count;
        External(IFluidHandler plain,IChemicalHandler gas) {
            this.plain=plain;
            this.gas=gas;
            count=plain==null?0:plain.getTanks();
        }
        @Override public int getTanks() { return count+gas.getChemicalTanks(); }
        @Override public FluidStack getFluidInTank(int tank) {
            if (tank<0 || tank>=getTanks()) return FluidStack.EMPTY;
            return tank<count?plain.getFluidInTank(tank):fluid(gas.getChemicalInTank(tank-count));
        }
        @Override public int getTankCapacity(int tank) {
            if (tank<0 || tank>=getTanks()) return 0;
            return tank<count?plain.getTankCapacity(tank):(int)Math.min(Integer.MAX_VALUE,gas.getChemicalTankCapacity(tank-count));
        }
        @Override public boolean isFluidValid(int tank,FluidStack sample) {
            if (tank<0 || tank>=getTanks() || !StorageMedia.allowed(Storage.Kind.GAS,sample)) return false;
            if (tank<count) return plain.isFluidValid(tank,sample);
            var packet=chemical(sample);
            return !packet.isEmpty() && gas.isValid(tank-count,packet);
        }
        @Override public int fill(FluidStack sample,FluidAction action) {
            if (!StorageMedia.allowed(Storage.Kind.GAS,sample)) return 0;
            int accepted=plain==null?0:plain.fill(sample,action);
            if (accepted!=0) return accepted;
            var packet=chemical(sample);
            if (packet.isEmpty()) return 0;
            var left=gas.insertChemical(packet,action.execute()?Action.EXECUTE:Action.SIMULATE);
            return Math.clamp(sample.getAmount()-left.getAmount(),0,sample.getAmount());
        }
        @Override public FluidStack drain(FluidStack sample,FluidAction action) {
            if (!StorageMedia.allowed(Storage.Kind.GAS,sample)) return FluidStack.EMPTY;
            if (plain!=null) {
                var moved=plain.drain(sample,action);
                if (!moved.isEmpty()) return moved;
            }
            var packet=chemical(sample);
            if (packet.isEmpty()) return FluidStack.EMPTY;
            var got=gas.extractChemical(packet,action.execute()?Action.EXECUTE:Action.SIMULATE);
            return !got.isEmpty() && ChemicalStack.isSameChemical(packet,got)
                    ?sample.copyWithAmount((int)got.getAmount()):FluidStack.EMPTY;
        }
        @Override public FluidStack drain(int max,FluidAction action) {
            if (max<=0) return FluidStack.EMPTY;
            for (int i=0;i<getTanks();i++) {
                var sample=getFluidInTank(i);
                if (!StorageMedia.allowed(Storage.Kind.GAS,sample)) continue;
                var moved=drain(sample.copyWithAmount(max),action);
                if (!moved.isEmpty()) return moved;
            }
            return FluidStack.EMPTY;
        }
    }
}
