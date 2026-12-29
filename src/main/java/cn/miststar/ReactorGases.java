package cn.miststar;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

// 管道和罐内的工质，不参与矿物蒸气的凝结和气团生成
final class ReactorGases {
    private ReactorGases() {}

    private static final DeferredRegister<FluidType> TYPES=DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES,"miststar");
    private static final DeferredRegister<Fluid> FLUIDS=DeferredRegister.create(Registries.FLUID,"miststar");
    private static final boolean MEK=ModList.get().isLoaded("mekanism");
    private static final ResourceLocation MEK_STEAM=ResourceLocation.parse("mekanism:steam");

    record Gas(String id,int tint,Supplier<? extends Fluid> source) {
        Fluid fluid() { return source.get(); }
    }

    private static Gas gas(String id,int tint,int kelvin) {
        var type=TYPES.register(id,()->new FluidType(FluidType.Properties.create()
                .temperature(kelvin).density(-1).viscosity(100).lightLevel(0)
                .canSwim(false).canDrown(false).canHydrate(false).canExtinguish(false).canConvertToSource(false)));
        return new Gas(id,tint,FLUIDS.register(id,()->new MaterialVapor(type)));
    }

    private static final Gas DEUTERIUM=gas("deuterium",0xff51ccff,298);
    private static final Gas TRITIUM=gas("tritium",0xff85e888,298);
    private static final Gas HELIUM=gas("helium",0xffffb85d,298);
    private static final Gas STEAM=gas("steam",0xffe2f2f7,473);
    private static final Gas HYDROGEN=gas("hydrogen",0xfff6b4dc,298);
    private static final Gas OXYGEN=gas("oxygen",0xff779eff,298);
    static final List<Gas> ALL=List.of(DEUTERIUM,TRITIUM,HELIUM,STEAM,HYDROGEN,OXYGEN);

    static void register(IEventBus bus) {
        TYPES.register(bus);
        FLUIDS.register(bus);
    }

    static Fluid deuterium() { return DEUTERIUM.fluid(); }
    static Fluid tritium() { return TRITIUM.fluid(); }
    static Fluid helium() { return HELIUM.fluid(); }
    static Fluid steam() { return STEAM.fluid(); }
    static Fluid hydrogen() { return HYDROGEN.fluid(); }
    static Fluid oxygen() { return OXYGEN.fluid(); }
    static List<Fluid> fluids() { return ALL.stream().map(Gas::fluid).toList(); }

    // Mek 氢氧仅接收气态化学品，不能把同名低温液体直接当作气体
    static Fluid canonical(Fluid fluid) {
        return MEK && fluid!=null && !(fluid instanceof MaterialVapor)
                && MEK_STEAM.equals(BuiltInRegistries.FLUID.getKey(fluid))?steam():fluid;
    }

    static boolean isSteam(FluidStack stack) {
        return stack!=null && !stack.isEmpty() && stack.isComponentsPatchEmpty() && canonical(stack.getFluid())==steam();
    }

    static boolean sealed(Fluid fluid) {
        fluid=canonical(fluid);
        if (!(fluid instanceof MaterialVapor)) return false;
        for (var gas:ALL) if (fluid==gas.fluid()) return true;
        return false;
    }

    static IFluidHandler neighbor(Level level,BlockPos pos,Direction side) {
        if (side==null || !VaporCloud.loaded(level,pos)) return null;
        var nativePort=level.getCapability(Capabilities.FluidHandler.BLOCK,pos,side);
        return MEK?MekGasPort.neighbor(level,pos,side,nativePort):nativePort;
    }

    static int tint(Fluid fluid) {
        fluid=canonical(fluid);
        if (!(fluid instanceof MaterialVapor)) return 0;
        for (var gas:ALL) if (fluid==gas.fluid()) return gas.tint;
        return 0;
    }
}
