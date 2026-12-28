package cn.miststar;

import cn.miststar.weather.WeatherKind;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class PowerStation {
    private PowerStation() {}

    static Item fusionFuel() { return Machines.item("lanthanum_nickel_ingot"); }

    enum Condition {
        READY,NIGHT,SHADE,DIM,WIND,HYDRO,COOLING,BUCKETS,UNLOADED,WATER;

        Component label() {
            return Component.translatable("menu.miststar.grid.condition."+name().toLowerCase(Locale.ROOT));
        }

        boolean available() { return this==READY || this==DIM; }
    }

    static boolean renewable(Factories.Line line,String kind) {
        return kind.equals(MachineGuide.HAND) || kind.equals("solar_generator") || switch (line.id()) {
            case "solar","wind","hydro" -> true;
            default -> false;
        };
    }

    private static String biomass(ItemStack stack) {
        var id=BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!id.getNamespace().equals("miststar")) return "";
        return switch (id.getPath()) {
            case "sawdust","ghostface_tree_bark","ironbark_tree_bark_chip" -> "biomass";
            case "press_cake" -> "cake";
            default -> "";
        };
    }

    static String fuelGroup(Factories.Line line,String kind,ItemStack stack) {
        if (stack.isEmpty() || renewable(line,kind)) return "";
        if (line.id().equals("fission")) return stack.is(Machines.item("uranium_ingot"))?"uranium_ingot":"";
        if (line.id().equals("fusion")) return stack.is(fusionFuel())?"hydrogen":"";
        return switch (kind) {
            case "generator" -> GridPower.thermalGroup(stack);
            case "geothermal_generator" -> stack.is(Items.LAVA_BUCKET)?"lava":"";
            case "biomass_generator" -> biomass(stack);
            case "isotope_generator" -> stack.is(Machines.item("uranium_nugget"))?"uranium_nugget":"";
            default -> "";
        };
    }

    static boolean accepts(Factories.Line line,ItemStack stack) {
        return accepts(line,"generator",stack);
    }

    static boolean accepts(Factories.Line line,String kind,ItemStack stack) {
        return !fuelGroup(line,kind,stack).isEmpty();
    }

    static int rate(Factories.Line line,int tier) {
        int rate=GridPower.rate(tier);
        return line.id().isEmpty()?rate:PowerTuning.scale(rate,PowerTuning.percent("transfer"));
    }

    static int production(Factories.Line line,int tier) {
        return production(line,"generator",tier);
    }

    static int production(Factories.Line line,String kind,int tier) {
        if (tier<2 || tier>5) return 0;
        if (kind.equals(MachineGuide.HAND)) return GridPower.production(kind,tier);
        int rated=PowerTuning.scale(PowerTuning.production(line.id(),kind,tier),100+line.speed());
        return renewable(line,kind)?PowerTuning.scale(rated,100+line.saving()+line.recovery()):rated;
    }

    static int yieldFE(Factories.Line line,int tier,ItemStack stack) {
        return yieldFE(line,"generator",tier,stack);
    }

    // 增速仅加快余热释放，燃料收益在扣料时一次结算
    static int yieldFE(Factories.Line line,String kind,int tier,ItemStack stack) {
        if (tier<2 || tier>5 || tier<3 && kind.equals("isotope_generator")) return 0;
        String group=fuelGroup(line,kind,stack);
        int base=PowerTuning.fuel(group);
        int heat=switch (group) {
            case "uranium_nugget","uranium_ingot","hydrogen" -> base;
            default -> PowerTuning.scale(GridPower.yieldFE(base,tier),PowerTuning.percent(line.id()));
        };
        return PowerTuning.scale(heat,100+line.saving()+line.recovery());
    }

    private static BlockState loaded(Level level,BlockPos pos) {
        return VaporCloud.loaded(level,pos)?level.getBlockState(pos):null;
    }

    private static boolean source(BlockState state) {
        return state.is(Blocks.WATER) && state.getFluidState().isSource();
    }

    static Condition cooling(Level level,BlockPos origin,Direction face) {
        var right=face.getCounterClockWise();
        var first=origin.relative(right).relative(face);
        var a=loaded(level,first);
        var b=loaded(level,first.relative(right));
        if (a==null || b==null) return Condition.UNLOADED;
        return source(a) && source(b)?Condition.READY:Condition.COOLING;
    }

    // 区块在方块变化时同步维护直射天空光下界，玻璃和玻璃板不计入遮挡。
    static Condition sunlight(ServerLevel level,BlockPos top) {
        var chunk=level.getChunkSource().getChunkNow(top.getX()>>4,top.getZ()>>4);
        if (chunk==null) return Condition.UNLOADED;
        int bottom=chunk.getSkyLightSources().getLowestSourceY(top.getX()&15,top.getZ()&15);
        return top.getY()>=bottom?Condition.READY:Condition.SHADE;
    }

    static boolean overcast(ServerLevel level,BlockPos top) {
        var sky=LocalWeather.ambient(level,top);
        // 存在降雨时直接减半，其余遮天层与客户端 WeatherSky 的盖云阈值一致。
        return sky.obscure() || sky.get(WeatherKind.SANDSTORM)>.46f || sky.get(WeatherKind.BLIZZARD)>.46f
                || sky.get(WeatherKind.RADIATION)>.46f || Orbits.obscured(Planets.observer(level));
    }

    // 光热塔和八块定日镜分别检查上方日照，控制器可装在遮棚下。
    static Condition mirrors(ServerLevel level,BlockPos origin,Direction face) {
        var pos=new BlockPos.MutableBlockPos();
        for (int x=1;x<=5;x+=2) for (int z=1;z<=5;z+=2) {
            pos.set(origin).move(face.getCounterClockWise(),x).move(face.getOpposite(),z)
                    .move(Direction.UP,x==3 && z==3?5:2);
            var condition=sunlight(level,pos);
            if (condition!=Condition.READY) return condition;
        }
        return Condition.READY;
    }

    // 渲染与运行使用同一旋转范围，水轮断流后可以停在原处
    static boolean clearance(Level level,BlockPos origin,Direction face,String id) {
        return rotor(level,origin,face,id,false)==Condition.READY;
    }

    static Condition rotor(Level level,BlockPos origin,Direction face,String id,boolean running) {
        var right=face.getCounterClockWise();
        if (id.equals("wind")) {
            var head=origin.relative(right);
            var mast=loaded(level,head.above(5));
            if (mast==null) return Condition.UNLOADED;
            if (!mast.isAir()) return Condition.WIND;
            var middle=head.relative(face).above(3);
            var pos=new BlockPos.MutableBlockPos();
            for (int dx=-2;dx<=2;dx++) {
                pos.set(middle).move(right,dx);
                if (!VaporCloud.loaded(level,pos)) return Condition.UNLOADED;
                for (int dy=0;dy<5;dy++) {
                    if (!level.getBlockState(pos).isAir()) return Condition.WIND;
                    pos.move(Direction.UP);
                }
            }
            if (running && level instanceof ServerLevel world && (!world.dimensionType().hasSkyLight()
                    || !LocalWeather.outdoors(world,middle.above(4)))) return Condition.WIND;
            return Condition.READY;
        }
        if (!id.equals("hydro")) return Condition.READY;
        var inlet=origin.relative(right,4);
        var outlet=inlet.relative(face.getOpposite());
        var first=loaded(level,inlet);
        var last=loaded(level,outlet);
        if (first==null || last==null) return Condition.UNLOADED;
        if (!level.getBlockState(inlet.above()).isAir() || !level.getBlockState(outlet.above()).isAir())
            return Condition.HYDRO;
        if (!running) return (first.isAir() || first.is(Blocks.WATER)) && (last.isAir() || last.is(Blocks.WATER))
                ?Condition.READY:Condition.HYDRO;
        var below=level.getBlockState(outlet.below());
        return source(first) && last.is(Blocks.WATER) && !last.getFluidState().isSource()
                && below.is(Blocks.WATER) && below.getFluidState().getValue(FlowingFluid.FALLING)
                ?Condition.READY:Condition.HYDRO;
    }
}
