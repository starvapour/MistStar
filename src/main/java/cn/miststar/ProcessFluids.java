package cn.miststar;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.FluidType;

// 石脑油和燃料油沿用原油的流动及取放逻辑，四种深冷液体只能在密封容器间转移
final class ProcessFluids {
    private ProcessFluids() {}

    static final class Cryogen extends SealedFluid {
        final int tint,grade;

        Cryogen(Supplier<FluidType> type,int tint,int grade) {
            super(type);
            this.tint=tint;
            this.grade=grade;
        }
    }

    static final List<String> OILS=List.of("naphtha","fuel_oil");
    static final List<String> COLD=List.of("liquid_nitrogen","liquid_oxygen","liquid_hydrogen","liquid_helium");
    private static final Map<String,Supplier<? extends Fluid>> MEDIA=new HashMap<>();

    static void register(IEventBus bus) {
        // 与矿物流体共用已挂在总线上的注册器
        for (var gas:ReactorGases.ALL) MEDIA.put(gas.id(),gas.source());
        MEDIA.put("naphtha",new MineralFluids("naphtha",MapColor.SAND,720,680,25,0).source);
        MEDIA.put("fuel_oil",new MineralFluids("fuel_oil",MapColor.COLOR_BROWN,950,3600,25,0).source);
        cold("liquid_nitrogen",77,808,0xffb7d5ff,2);
        cold("liquid_oxygen",90,1141,0xff5299e8,2);
        cold("liquid_hydrogen",20,71,0xffebccf7,3);
        cold("liquid_helium",4,125,0xffffe4ab,3);
    }

    private static void cold(String id,int kelvin,int density,int tint,int grade) {
        var type=MineralFluids.TYPES.register(id,()->new FluidType(FluidType.Properties.create()
                .temperature(kelvin).density(density).viscosity(160).lightLevel(0)
                .canSwim(false).canDrown(false).canHydrate(false).canExtinguish(false).canConvertToSource(false)));
        MEDIA.put(id,MineralFluids.FLUIDS.register(id,()->new Cryogen(type,tint,grade)));
    }

    static Fluid get(String id) {
        var known=MEDIA.get(id);
        return known==null?BuiltInRegistries.FLUID.get(Cocoon.id(id)):known.get();
    }

    static int tint(Fluid fluid) {
        if (fluid instanceof Cryogen cold) return cold.tint;
        if (fluid==null || MEDIA.isEmpty()) return 0;
        if (get("naphtha").isSame(fluid)) return 0xfff7d88b;
        return get("fuel_oil").isSame(fluid)?0xff704639:0;
    }

    // 0 常温、1 耐热、2 液氮和液氧、3 液氢和液氦，管线路径按最弱的一节判定
    static int rating(int tier,boolean jacket) {
        return switch (tier) {
            case 0 -> 0;
            case 4 -> jacket?3:2;
            case 5 -> 3;
            default -> 1;
        };
    }

    static boolean accepts(Fluid fluid,int tier,boolean jacket) {
        return !(fluid instanceof Cryogen cold) || rating(tier,jacket)>=cold.grade;
    }

    static Item jacketItem() {
        return new Item(new Item.Properties()) {
            @Override public InteractionResult useOn(UseOnContext context) {
                return context.isSecondaryUseActive()?Conduits.insulateRun(context):InteractionResult.PASS;
            }
            @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
                lines.add(Component.translatable("hint.miststar.jacket_use").withColor(0x96d9ff));
            }
        };
    }

    static Component insulation(int tier,boolean jacket) {
        return Component.translatable("hint.miststar."+(tier==5?"cryogen_all":jacket?"jacket_installed":"jacket_ready")).withColor(0x96d9ff);
    }
}
