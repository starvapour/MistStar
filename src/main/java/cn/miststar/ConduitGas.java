package cn.miststar;

import java.util.HashMap;
import java.util.Map;
import mekanism.api.Action;
import mekanism.api.MekanismAPI;
import mekanism.api.MekanismAPITags;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;

import static cn.miststar.ConduitPorts.*;
import static cn.miststar.Conduits.Kind;

// 安装 Mekanism 时才加载，岚星蒸气沿用气罐的双接口，其他气态化学品只经化学品端口
record ConduitGas(ConduitEntity e,Direction side) implements IChemicalHandler {
    static final BlockCapability<IChemicalHandler,Direction> BLOCK=BlockCapability.createSided(
            ResourceLocation.parse("mekanism:chemical_handler"),IChemicalHandler.class);
    private static final Map<Fluid,Holder<Chemical>> GASES=new HashMap<>();
    private static final Map<Holder<Chemical>,Fluid> VAPORS=new HashMap<>();

    static void register(RegisterCapabilitiesEvent event) {
        for (var key:MaterialPhases.MATERIALS) {
            var gas=MekanismAPI.CHEMICAL_REGISTRY.getHolder(Cocoon.id(key+"_vapor")).orElseThrow();
            var fluid=MaterialPhases.vapor(key);
            GASES.put(fluid,gas);
            VAPORS.put(gas,fluid);
        }
        event.registerBlockEntity(BLOCK,Conduits.TYPE.get(),(e,d)->e.open(Kind.GAS,d)?new ConduitGas(e,d):null);
    }

    private static boolean gaseous(Holder<Chemical> gas) {
        return gas!=null && gas.is(MekanismAPITags.Chemicals.GASEOUS);
    }

    private static Parcel parcel(ChemicalStack stack) {
        int n=(int)Math.min(Integer.MAX_VALUE,stack.getAmount());
        var fluid=VAPORS.get(stack.getChemicalHolder());
        return new Parcel(fluid==null?stack:new FluidStack(fluid,n),n);
    }

    private static ChemicalStack chemical(Parcel p) {
        if (p.sample() instanceof ChemicalStack s && gaseous(s.getChemicalHolder())) return s.copyWithAmount(p.amount());
        if (p.sample() instanceof FluidStack f && f.isComponentsPatchEmpty()) {
            var gas=GASES.get(f.getFluid());
            if (gaseous(gas)) return new ChemicalStack(gas,p.amount());
        }
        return ChemicalStack.EMPTY;
    }

    static boolean representable(Parcel p,Object filter) {
        var gas=chemical(p);
        return !gas.isEmpty() && (filter==Kind.GAS || filter instanceof ChemicalStack requested
                && ChemicalStack.isSameChemical(gas,requested));
    }

    static void save(Parcel p,CompoundTag tag,HolderLookup.Provider lookup) {
        tag.put("Gas",chemical(p).save(lookup));
    }

    static Parcel load(CompoundTag tag,HolderLookup.Provider lookup) {
        return tag.contains("Gas")?ChemicalStack.parse(lookup,tag.get("Gas")).map(ConduitGas::parcel).orElse(null):null;
    }

    @Override public int getChemicalTanks() { return 1; }
    @Override public long getChemicalTankCapacity(int tank) { return tank==0?e.rate():0; }
    @Override public ChemicalStack getChemicalInTank(int tank) { return extractChemical(tank,e.rate(),Action.SIMULATE); }
    @Override public void setChemicalInTank(int tank,ChemicalStack stack) {
        // 直通端口没有可单独写入的储存槽
    }
    @Override public boolean isValid(int tank,ChemicalStack stack) {
        return tank==0 && !e.isRemoved() && e.mode(side).input() && e.pipe().tier>0
                && !stack.isEmpty() && gaseous(stack.getChemicalHolder());
    }

    @Override public ChemicalStack insertChemical(int tank,ChemicalStack stack,Action action) {
        if (!isValid(tank,stack)) return stack;
        int sent=ConduitRoutes.put(e,side,parcel(stack),action.simulate());
        return sent==0?stack:stack.copyWithAmount(stack.getAmount()-sent);
    }

    @Override public ChemicalStack extractChemical(int tank,long amount,Action action) {
        if (tank!=0 || amount<=0) return ChemicalStack.EMPTY;
        var p=ConduitRoutes.take(e,side,(int)Math.min(e.rate(),amount),Kind.GAS,action.simulate());
        return p==null?ChemicalStack.EMPTY:chemical(p);
    }

    @Override public ChemicalStack extractChemical(ChemicalStack requested,Action action) {
        if (requested.isEmpty() || !gaseous(requested.getChemicalHolder())) return ChemicalStack.EMPTY;
        var p=ConduitRoutes.take(e,side,(int)Math.min(e.rate(),requested.getAmount()),requested,action.simulate());
        return p==null?ChemicalStack.EMPTY:chemical(p);
    }

    static Terminal terminal(Level level,BlockPos pos,Direction side,Terminal fluid) {
        var gas=level.getCapability(BLOCK,pos,side);
        return gas==null || gas instanceof MekGasPort?fluid:new Dual(gas,fluid,fluid==null?0:fluid.slots());
    }

    private record Dual(IChemicalHandler gas,Terminal fluid,int fluidCount) implements Terminal {
        @Override public int slots() { return fluidCount+gas.getChemicalTanks(); }
        @Override public Parcel preview(int slot,int limit) {
            int index=slot-fluidCount;
            if (index<0) return fluid.preview(slot,limit);
            var s=gas.extractChemical(index,limit,Action.SIMULATE);
            return s.isEmpty() || !gaseous(s.getChemicalHolder())?null:parcel(s);
        }
        @Override public Parcel withdraw(int slot,Parcel quoted) {
            if (slot<fluidCount) return fluid.withdraw(slot,quoted);
            var wanted=chemical(quoted);
            if (wanted.isEmpty()) return null;
            var s=gas.extractChemical(wanted,Action.EXECUTE);
            return s.isEmpty()?null:parcel(s);
        }

        @Override public int put(Parcel p,boolean simulate) {
            var stack=chemical(p);
            if (!stack.isEmpty()) {
                int n=p.amount()-(int)gas.insertChemical(stack,simulate?Action.SIMULATE:Action.EXECUTE).getAmount();
                if (n>0) return n;
            }
            return fluid==null?0:fluid.put(p,simulate);
        }
    }
}
