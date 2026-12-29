package cn.miststar;

import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

final class HeatFluids {
    private HeatFluids() {}

    static int temperature(FluidStack sample) {
        if (!PhaseTank.accepts(false,sample) || !sample.isComponentsPatchEmpty()) return 0;
        Fluid fluid=sample.getFluid();
        if (fluid instanceof FlowingFluid flowing && flowing.getSource()!=fluid) return 0;
        int degrees=sample.getFluidType().getTemperature(sample)-273;
        if (fluid==Fluids.LAVA) return Math.max(26,degrees);
        var id=BuiltInRegistries.FLUID.getKey(fluid);
        if (id.getNamespace().equals("miststar")) {
            if (!id.getPath().startsWith("molten_")) return 0;
            String key=id.getPath().substring(7);
            if (!MaterialPhases.MATERIALS.contains(key) || MaterialPhases.organic(key)
                    || MaterialPhases.liquid(key)!=fluid) return 0;
            degrees=MaterialPhases.celsius(key,false);
        } else if (!id.getPath().startsWith("molten_") && !id.getPath().startsWith("molten/")
                && fluid.builtInRegistryHolder().tags().noneMatch(tag->tag.location().getNamespace().equals("c")
                && tag.location().getPath().startsWith("molten_"))) return 0;
        return degrees>=PowerTuning.heatMinimum()?degrees:0;
    }

    static List<Fluid> fuels() {
        return BuiltInRegistries.FLUID.stream().filter(f->f!=Fluids.EMPTY && temperature(new FluidStack(f,1))>0).toList();
    }

    // 每桶可用热量按冷却至 25 °C 的温差估计。提高温度只改变续航，不改变机组额定功率。
    static int yieldFE(Factories.Line line,int tier,FluidStack sample) {
        int degrees=temperature(sample);
        if (degrees==0 || tier<2 || tier>5) return 0;
        int reference=Math.max(1,Fluids.LAVA.getFluidType().getTemperature()-273-25);
        int base=Math.clamp((long)PowerTuning.fuel("lava")*(degrees-25)/reference,1,Integer.MAX_VALUE);
        int heat=PowerTuning.scale(GridPower.yieldFE(base,tier),PowerTuning.percent(line.id()));
        return PowerTuning.scale(heat,100+line.saving()+line.recovery());
    }
}
