package cn.miststar;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

record GeoDensity(String axis,List<DensityFunction.NoiseHolder> fields) implements DensityFunction.SimpleFunction {
    private static final int COUNT=8;
    static final MapCodec<GeoDensity> DATA=RecordCodecBuilder.mapCodec(i->i.group(
            Codec.STRING.fieldOf("axis").forGetter(GeoDensity::axis),
            NoiseHolder.CODEC.listOf().fieldOf("fields").forGetter(GeoDensity::fields)
    ).apply(i,GeoDensity::new));
    static void register(IEventBus bus) {
        DeferredRegister<MapCodec<? extends DensityFunction>> types=DeferredRegister.create(Registries.DENSITY_FUNCTION_TYPE,"miststar");
        types.register("geography",()->DATA);
        types.register("lunar",()->LunarDensity.DATA);
        types.register(bus);
    }
    GeoDensity {
        if (fields.size()!=COUNT) throw new IllegalArgumentException("Geography needs eight fields");
        fields=List.copyOf(fields);
    }
    @Override public KeyDispatchDataCodec<? extends DensityFunction> codec(){return KeyDispatchDataCodec.of(DATA);}
    @Override public DensityFunction mapAll(Visitor visitor){
        return visitor.apply(new GeoDensity(axis,fields.stream().map(visitor::visitNoise).toList()));
    }
    @Override public double minValue(){return -512;}
    @Override public double maxValue(){return 512;}

    // 不同气候轴复用同列的地貌。以已绑定的噪声实例区分世界，线程间不共享可变状态。
    private static final class Columns {
        int cellX,cellZ;
        NormalNoise owner,world;
        CityGrid grid;
        final CityGrid.City[] cities=new CityGrid.City[512];
        final double[] grading=new double[512];
        final boolean[] urban=new boolean[512];
        ValleyShape valley;
        final long[] keys=new long[512];
        final Geography.Sample[] samples=new Geography.Sample[512];
        final MountainLandmarks.Karst[] caves=new MountainLandmarks.Karst[512];
        final NormalNoise[] source=new NormalNoise[512];
    }
    private static final ThreadLocal<Columns> LOCAL=ThreadLocal.withInitial(Columns::new);
    @Override public double compute(FunctionContext ctx) {
        int x=ctx.blockX(),z=ctx.blockZ();
        long key=((long)x<<32)^(z&0xffffffffL);
        int i=((x>>2)+31*(z>>2))&511;
        Columns cache=LOCAL.get();
        var noise=fields.getFirst().noise();
        if(cache.samples[i]==null || cache.keys[i]!=key || cache.source[i]!=noise){
            double n=value(2,x,z),f=value(3,x,z);
            var p=Geography.sample(x,z,value(0,x,z),value(1,x,z),n,f,value(4,x,z),value(5,x,z),value(6,x,z),value(7,x,z));
            // 短谷选址及长度按真实方块，原图筛选框在选址区四周另留谷壁和扭曲余量。
            if (noise!=null && p.x()>-7200 && p.x()<-100 && p.z()>100 && p.z()<5800) {
                int cx=Math.floorDiv(x,384),cz=Math.floorDiv(z,384);
                if (cache.owner!=noise || cache.cellX!=cx || cache.cellZ!=cz) {
                    cache.owner=noise;
                    cache.cellX=cx;
                    cache.cellZ=cz;
                    cache.valley=ValleyShape.pick(cx,cz,this::value);
                }
                if (cache.valley!=null) p=cache.valley.apply(x,z,p,f);
            }
            CityGrid.City city=null;
            if(noise!=null) {
                if(cache.world!=noise){cache.world=noise; cache.grid=CityGrid.of(noise);}
                city=cache.grid.at(x,z,this::value);
            }
            cache.cities[i]=city;
            if(city!=null) {
                cache.grading[i]=city.flatten(x,z);
                cache.urban[i]=CityFringe.urban(city,x,z);
            }
            cache.samples[i]=p;
            cache.caves[i]=MountainLandmarks.karst(p.x(),p.z(),n,f,p.height());
            cache.keys[i]=key;
            cache.source[i]=noise;
        }
        var p=cache.samples[i];
        var city=cache.cities[i];
        if(city!=null){
            if(axis.equals("city_climate") && cache.urban[i] && city.layer(ctx.blockY())) return city.kind().climate;
            if(axis.equals("height") || axis.equals("weight")){
                double mix=cache.grading[i];
                double weight=mix+(1-mix)*p.weight();
                if(axis.equals("weight")) return weight;
                if(mix>0) return (mix*city.ground(x,z)+(1-mix)*p.weight()*p.height())/weight;
            }
        }
        return switch(axis) {
            case "temperature","city_climate" -> p.temperature();
            case "vegetation" -> p.humidity();
            case "continents" -> p.continentalness();
            case "erosion" -> p.erosion();
            case "ridges" -> p.ridges();
            case "weight" -> p.weight();
            case "height" -> p.height();
            case "karst" -> Math.min(512,cache.caves[i].limit(ctx.blockY()));
            default -> throw new IllegalArgumentException(axis);
        };
    }
    private double value(int i,int x,int z) {
        return fields.get(i).getValue(Geography.fieldPosition(i,x),0,Geography.fieldPosition(i,z));
    }
    private static double value(net.minecraft.world.level.levelgen.RandomState state,int i,int x,int z) {
        return state.getOrCreateNoise(ResourceKey.create(Registries.NOISE,ResourceLocation.fromNamespaceAndPath("miststar","geo_"+i)))
                .getValue(Geography.fieldPosition(i,x),0,Geography.fieldPosition(i,z));
    }
    static ValleyShape valley(net.minecraft.world.level.levelgen.RandomState state,int x,int z) {
        return ValleyShape.pick(Math.floorDiv(x,384),Math.floorDiv(z,384),(i,u,v)->value(state,i,u,v));
    }
    static Geography.Sample sample(WorldGenLevel w,BlockPos p) {
        var state=w.getLevel().getChunkSource().randomState();
        double[] a=new double[COUNT];
        for(int i=0;i<COUNT;i++) a[i]=value(state,i,p.getX(),p.getZ());
        return Geography.sample(p.getX(),p.getZ(),a[0],a[1],a[2],a[3],a[4],a[5],a[6],a[7]);
    }
    static boolean crater(WorldGenLevel w,BlockPos p) {return sample(w,p).crater();}
}
