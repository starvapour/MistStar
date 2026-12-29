package cn.miststar;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Objects;
import mekanism.api.MekanismAPI;
import mekanism.api.MekanismAPITags;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalHandler;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.ItemCapability;
import net.neoforged.neoforge.fluids.FluidStack;
import static cn.miststar.Conduits.Kind;

// 标记只记介质和注册名，不保存容器内容、物品组件或数量
final class DriverFilter {
    static final int SLOTS=9,MAX_NAME=256;
    private final Mark[] marks=new Mark[SLOTS];
    private boolean blacklist;
    private int size;
    private long revision;

    record Mark(Kind kind,ResourceLocation id) {
        ItemStack item() {
            if (kind!=Kind.ITEM) return ItemStack.EMPTY;
            return BuiltInRegistries.ITEM.getOptional(id).map(ItemStack::new).orElse(ItemStack.EMPTY);
        }

        FluidStack fluid() {
            if (kind!=Kind.LIQUID && kind!=Kind.GAS) return FluidStack.EMPTY;
            var value=BuiltInRegistries.FLUID.getOptional(id);
            if (value.isEmpty()) return FluidStack.EMPTY;
            var sample=new FluidStack(value.get(),1000);
            return PhaseTank.accepts(kind==Kind.GAS,sample)?sample:FluidStack.EMPTY;
        }

        Object chemical() { return kind==Kind.GAS && Conduits.MEK?Mek.sample(id):null; }
    }

    static Mark item(ItemStack stack) {
        return stack.isEmpty()?null:new Mark(Kind.ITEM,BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    static Mark fluid(FluidStack stack) {
        if (stack.isEmpty()) return null;
        var medium=ReactorGases.canonical(stack.getFluid());
        var kind=medium.getFluidType().isLighterThanAir()?Kind.GAS:Kind.LIQUID;
        return new Mark(kind,BuiltInRegistries.FLUID.getKey(medium));
    }

    static Mark chemical(Object value) { return Conduits.MEK?Mek.mark(value):null; }

    static Mark content(ItemStack stack) {
        if (stack.isEmpty()) return null;
        var copy=stack.copyWithCount(1);
        if (copy.getItem() instanceof PhaseTankItem) return fluid(PhaseTank.contents(copy));
        var handler=copy.getCapability(Capabilities.FluidHandler.ITEM);
        if (handler!=null) for (int i=0;i<handler.getTanks();i++) {
            var mark=fluid(handler.getFluidInTank(i));
            if (mark!=null) return mark;
        }
        return Conduits.MEK?Mek.content(copy):null;
    }

    // 与气管共用可逆映射，未映射的气态化学品按其自身的注册名匹配
    private static final class Mek {
        private static final ItemCapability<IChemicalHandler,Void> ITEM=
                ItemCapability.createVoid(
                        ResourceLocation.parse("mekanism:chemical_handler"),IChemicalHandler.class);
        private static final HashMap<Holder<Chemical>,Fluid> MAPPING=new HashMap<>();
        static { MekGasPort.forEachMapping((fluid,gas)->MAPPING.put(gas,fluid)); }

        static Object sample(ResourceLocation id) {
            var gas=MekanismAPI.CHEMICAL_REGISTRY.getHolder(id).orElse(null);
            return gas!=null && gas.is(MekanismAPITags.Chemicals.GASEOUS)
                    ?new ChemicalStack(gas,1000):null;
        }

        static Mark mark(Object value) {
            if (!(value instanceof ChemicalStack stack) || stack.isEmpty()) return null;
            var gas=stack.getChemicalHolder();
            if (!gas.is(MekanismAPITags.Chemicals.GASEOUS)) return null;
            var medium=MAPPING.get(gas);
            if (medium!=null) return fluid(new FluidStack(medium,1));
            return gas.unwrapKey().map(k->new Mark(Kind.GAS,k.location())).orElse(null);
        }

        static Mark content(ItemStack copy) {
            var handler=copy.getCapability(ITEM);
            if (handler!=null) for (int i=0;i<handler.getChemicalTanks();i++) {
                var mark=mark(handler.getChemicalInTank(i));
                if (mark!=null) return mark;
            }
            return null;
        }
    }

    static Mark resolve(int type,String key) {
        if (key.isEmpty() || key.length()>MAX_NAME || type<0 || type>=Kind.ENERGY.ordinal()) return null;
        var id=ResourceLocation.tryParse(key);
        if (id==null) return null;
        var mark=new Mark(Kind.values()[type],id);
        if (mark.kind==Kind.ITEM) return item(mark.item());
        var value=fluid(mark.fluid());
        return value==null?chemical(mark.chemical()):value;
    }

    Mark mark(int slot) { return slot>=0 && slot<SLOTS?marks[slot]:null; }
    boolean blacklist() { return blacklist; }
    long revision() { return revision; }

    boolean set(int slot,Mark mark) {
        if (slot<0 || slot>=SLOTS) return false;
        if (mark!=null) {
            if (mark.kind==null || mark.id==null) return false;
            mark=resolve(mark.kind.ordinal(),mark.id.toString());
            if (mark==null) return false;
        }
        if (Objects.equals(marks[slot],mark)) return false;
        if (mark==null) size--;
        else if (marks[slot]==null) size++;
        marks[slot]=mark;
        revision++;
        return true;
    }

    void toggle() { blacklist=!blacklist; revision++; }

    private boolean accepts(Mark mark) {
        if (mark==null) return false;
        for (var listed:marks) if (mark.equals(listed)) return !blacklist;
        return blacklist;
    }

    boolean allows(Object value) {
        if (size==0) return true;
        return accepts(value instanceof ItemStack stack?item(stack):value instanceof FluidStack medium?fluid(medium):chemical(value));
    }

    void save(CompoundTag tag) {
        if (size==0 && !blacklist) return;
        var filters=new CompoundTag();
        filters.putBoolean("Blacklist",blacklist);
        for (int i=0;i<SLOTS;i++) {
            var mark=marks[i];
            if (mark==null) continue;
            filters.putByte("Kind"+i,(byte)mark.kind.ordinal());
            filters.putString("Id"+i,mark.id.toString());
        }
        tag.put("DriverFilter",filters);
    }

    void load(CompoundTag tag) {
        Arrays.fill(marks,null);
        size=0;
        var filters=tag.getCompound("DriverFilter");
        blacklist=filters.getBoolean("Blacklist");
        for (int i=0;i<SLOTS;i++) {
            marks[i]=resolve(filters.getByte("Kind"+i),filters.getString("Id"+i));
            if (marks[i]!=null) size++;
        }
        revision++;
    }
}
