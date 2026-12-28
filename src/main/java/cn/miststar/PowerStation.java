package cn.miststar;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

final class PowerStation {
    private PowerStation() {}

    static Item fusionFuel() { return Machines.item("lanthanum_nickel_ingot"); }

    static boolean accepts(Factories.Line line,ItemStack stack) {
        return line.id().equals("fusion")?!stack.isEmpty() && stack.is(fusionFuel()):GridPower.baseFuel(stack)>0;
    }

    static int rate(Factories.Line line,int tier) {
        return GridPower.rate(tier)*(line.id().isEmpty()?1:8);
    }

    static int production(Factories.Line line,int tier) {
        int base=switch (line.id()) {
            case "turbine" -> 8192;
            case "combined_cycle" -> 65536;
            case "fusion" -> 262144;
            default -> GridPower.production(tier);
        };
        return base*(100+line.speed())/100;
    }

    // 增速仅加快余热释放，燃料收益在扣料时一次结算
    static int yieldFE(Factories.Line line,int tier,ItemStack stack) {
        int base=GridPower.yieldFE(GridPower.baseFuel(stack),tier);
        long heat=switch (line.id()) {
            case "turbine" -> 3L*base;
            case "combined_cycle" -> 6L*base;
            case "fusion" -> accepts(line,stack)?65536000L:0;
            default -> base;
        };
        return (int)(heat*(100+line.saving()+line.recovery())/100);
    }
}
