package cn.miststar;

import cn.miststar.weather.WeatherKind;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

final class PowerStation {
    private PowerStation() {}

    static Item fusionFuel() { return Machines.item("deuterium_pellet"); }
    static Item fissionFuel() { return Machines.item("sealed_uranium_rod"); }

    static int gasYield(Factories.Line line) {
        return line.id().equals("fusion")
                ?PowerTuning.scale(PowerTuning.fuel("deuterium_tritium"),100+line.saving()+line.recovery()):0;
    }

    enum Condition {
        READY,NIGHT,SHADE,DIM,WIND,HYDRO,COOLING,HOT_FLUID,UNLOADED,WATER,DISPLAY_ONLY,REACTOR_FULL,STEAM_FULL,COMPUTE,REDSTONE,ROTOR;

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
        if (stack.isEmpty() || renewable(line,kind) || kind.equals("geothermal_generator") || line.id().equals(GridHydrogen.STATION)
                || line.id().equals("geothermal")) return "";
        if (line.id().equals("fission")) return kind.equals("generator") && stack.is(fissionFuel())?"sealed_uranium_rod":"";
        if (line.id().equals("fusion")) return kind.equals("generator") && stack.is(fusionFuel())?"hydrogen":"";
        return switch (kind) {
            case "generator" -> GridPower.thermalGroup(stack);
            case "biomass_generator" -> biomass(stack);
            case "isotope_generator" -> stack.is(Machines.item("uranium_nugget"))?"uranium_nugget":
                    stack.is(Machines.item("uranium_ingot"))?"isotope_ingot":"";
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
            case "isotope_ingot" -> PowerTuning.scale(PowerTuning.fuel("uranium_nugget"),900);
            case "sealed_uranium_rod","uranium_nugget","hydrogen" -> base;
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
    static Condition sunlight(Level level,BlockPos top) {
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

    // 从装配图取固定的受光面和水道，运行时只做朝向换算。
    private static List<Factories.Cell> members(String id) {
        return Factories.PLANS.stream().filter(plan->plan.id().equals(id)).findFirst().orElseThrow().members();
    }

    private static final List<Factories.Cell> COLLECTORS=members("solar").stream()
            .filter(cell->cell.part().equals("mast") && (cell.y()==1 || cell.y()==4)).toList();
    private static final Factories.Cell TOWER=COLLECTORS.stream().filter(cell->cell.y()==4).findFirst().orElseThrow();
    private static final int CHANNEL=members("hydro").stream().mapToInt(Factories.Cell::x).max().orElseThrow()+1;

    static BlockPos towerTop(BlockPos origin,Direction face) {
        return TOWER.locate(new BlockPos.MutableBlockPos(),origin,face).above();
    }

    // 与装配图同向，镜心和塔冠吸热管均以格为单位。每束光打在塔冠朝向该镜的一侧。
    record Ray(Vec3 mirror,Vec3 receiver) {}

    static Ray reflection(int x,int z) {
        double dx=x-TOWER.x(),dz=z-TOWER.z();
        double rim=.25/Math.max(Math.abs(dx),Math.abs(dz));
        return new Ray(new Vec3(x+.5,54./32,z+.5),
                new Vec3(TOWER.x()+.5+dx*rim,TOWER.y()+20./32,TOWER.z()+.5+dz*rim));
    }

    static final List<Ray> RAYS=COLLECTORS.stream().filter(cell->cell.y()==1)
            .map(cell->reflection(cell.x(),cell.z())).toList();
    private static final List<Factories.Cell> PATHS=paths();

    // 只在初始化时追踪镜心到吸热器的斜线。塔身内是光束终点，镜座正上方单独按直射日照检查。
    private static List<Factories.Cell> paths() {
        var cells=new LinkedHashSet<Factories.Cell>();
        for (var ray:RAYS) {
            BlockGetter.traverseBlocks(ray.mirror,ray.receiver,cells,(seen,pos)->{
                if (pos.getY()>=2 && (pos.getX()!=TOWER.x() || pos.getZ()!=TOWER.z()))
                    seen.add(new Factories.Cell(pos.getX(),pos.getY(),pos.getZ(),""));
                return null;
            },seen->null);
        }
        cells.removeIf(p->COLLECTORS.stream().anyMatch(c->c.x()==p.x() && c.z()==p.z()));
        return List.copyOf(cells);
    }

    // 逐列检查塔和镜阵的受光情况，再检查格间反射光路。控制器自身可装在遮棚下。
    static Condition mirrors(Level level,BlockPos origin,Direction face) {
        var pos=new BlockPos.MutableBlockPos();
        for (var cell:COLLECTORS) {
            cell.locate(pos,origin,face).move(Direction.UP);
            var condition=sunlight(level,pos);
            if (condition!=Condition.READY) return condition;
        }
        for (var cell:PATHS) {
            var state=Factories.loaded(level,cell.locate(pos,origin,face));
            if (state==null) return Condition.UNLOADED;
            if (!state.isAir() && state.getLightBlock(level,pos)>0) return Condition.SHADE;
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
        var inlet=origin.relative(right,CHANNEL);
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
