package cn.miststar;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

// 只从同一组世界噪声取样，选址不读区块，罗盘、地形与建筑使用同一坐标
final class CityGrid {
    enum Kind {
        SEA("sacred_city",160,8,5120,1.55),
        TREE("qiyue_ancestral_land",192,74,6144,1.69),
        WALL("underground_great_wall",192,-24,2432,1.83),
        PORT("xun_city",224,64,4608,1.97);
        final String id;
        final int radius,base,gap;
        final double climate;
        Kind(String id,int r,int base,int gap,double t) {
            this.id=id; radius=r; this.base=base; this.gap=gap; climate=t;
        }
        static Kind byId(String id) {
            for(var k:values()) if(k.id.equals(id)) return k;
            return null;
        }
    }
    record City(Kind kind,int x,int z,int turn,long seed) {
        Rotation rotation() {return Rotation.values()[turn];}
        int u(int bx,int bz) {return switch(turn){case 1->bz-z;case 2->x-bx-1;case 3->z-bz-1;default->bx-x;};}
        int v(int bx,int bz) {return switch(turn){case 1->x-bx-1;case 2->z-bz-1;case 3->bx-x;default->bz-z;};}
        BlockPos pos(int u,int h,int v) {
            return switch(turn){
                case 1 -> new BlockPos(x-v-1,kind.base+h,z+u);
                case 2 -> new BlockPos(x-u-1,kind.base+h,z-v-1);
                case 3 -> new BlockPos(x+v,kind.base+h,z-u-1);
                default -> new BlockPos(x+u,kind.base+h,z+v);
            };
        }
        // 方形边界仅用于规划分片和快速排除远处的列
        int edge(int bx,int bz) {return Math.max(Math.max(bx-x,x-1-bx),Math.max(bz-z,z-1-bz))-kind.radius+1;}
        boolean layer(int y) {
            return switch(kind){
                case WALL -> y>=-56 && y<=24;
                case SEA -> y>=-5 && y<=60;
                case TREE,PORT -> y>=40 && y<216;
            };
        }
        int ground(int bx,int bz) {
            if(kind==Kind.WALL) return 74;
            return kind==Kind.PORT ? CityFringe.harborFloor(this,bx,bz) : kind.base;
        }
        double flatten(int bx,int bz) {
            return CityFringe.blend(this,bx,bz);
        }
    }
    interface Field {double get(int index,int x,int z);}
    private static final Map<NormalNoise,CityGrid> WORLDS=new WeakHashMap<>();
    static synchronized CityGrid of(NormalNoise source) {
        return WORLDS.computeIfAbsent(source,n->new CityGrid());
    }
    static final class Lookup {
        final NormalNoise[] fields=new NormalNoise[8];
        final CityGrid grid;
        Lookup(RandomState state) {
            for(int i=0;i<8;i++) fields[i]=state.getOrCreateNoise(ResourceKey.create(Registries.NOISE,
                    ResourceLocation.fromNamespaceAndPath("miststar","geo_"+i)));
            grid=of(fields[0]);
        }
        double noise(int i,int x,int z){return fields[i].getValue(x,0,z);}
        City at(int x,int z){return grid.at(x,z,this::noise);}
        City cell(int i,int j){return grid.choose(i,j,this::noise);}
    }
    private static final Map<RandomState,Lookup> LOOKUPS=new WeakHashMap<>();
    static synchronized Lookup lookup(RandomState state){return LOOKUPS.computeIfAbsent(state,Lookup::new);}
    static final int STEP=2048;
    static double spacing=1;
    static void configure(java.nio.file.Path path) {
        var settings=new Properties();
        try {
            if(java.nio.file.Files.notExists(path)) java.nio.file.Files.writeString(path,"# dense, standard, sparse, rare\ndensity=standard\n");
            try(var reader=java.nio.file.Files.newBufferedReader(path)){settings.load(reader);}
            spacing=switch(settings.getProperty("density","standard").trim()){
                case "dense" -> .65; case "sparse" -> 1.75; case "rare" -> 3.; default -> 1.;
            };
        } catch(java.io.IOException ex){throw new java.io.UncheckedIOException(ex);}
    }
    static int step(){return (int)Math.round(STEP*spacing/16)*16;}
    private static final City EMPTY=new City(null,0,0,0,0);
    private final ConcurrentHashMap<Long,City> plots=new ConcurrentHashMap<>(), winners=new ConcurrentHashMap<>();
    private static long key(int x,int z){return ((long)x<<32)^(z&0xffffffffL);}
    static int index(int b){return Math.floorDiv(b,step());}
    City at(int x,int z,Field f) {
        int i=index(x),j=index(z);
        City city=choose(i,j,f);
        return city!=null && city.edge(x,z)<=72 ? city : null;
    }
    City choose(int i,int j,Field f) {
        long k=key(i,j);
        City selected=winners.get(k);
        if(selected==null){
            selected=pick(i,j,f);
            if(winners.size()>4096) winners.clear();
            winners.put(k,selected);
        }
        return selected==EMPTY ? null : selected;
    }
    private City pick(int i,int j,Field f) {
        City c=raw(i,j,f);
        if(c==EMPTY) return EMPTY;
        // 优先级只取原始候选，不递归加载相邻城市
        int n=(int)Math.ceil(c.kind.gap*spacing/step());
        for(int dx=-n;dx<=n;dx++) for(int dz=-n;dz<=n;dz++){
            if(dx==0 && dz==0) continue;
            City other=raw(i+dx,j+dz,f);
            if(other==EMPTY || other.seed<c.seed || other.seed==c.seed && key(i+dx,j+dz)<key(i,j)) continue;
            double dist=spacing*(c.kind==other.kind?c.kind.gap:1536);
            if(Math.hypot(other.x-c.x,other.z-c.z)<dist) return EMPTY;
        }
        return c;
    }
    private City raw(int i,int j,Field f){
        long k=key(i,j);
        City cached=plots.get(k);
        if(cached!=null) return cached;
        int pitch=step(),a=i*pitch,b=j*pitch;
        long seed=RandomSupport.mixStafford13(Double.doubleToLongBits(f.get(3,a+37,b+19))^k);
        Random rng=new Random(seed);
        City result=EMPTY;
        int best=-1;
        for(int t=0;t<24;t++) {
            int x=a+320+16*rng.nextInt((pitch-640)/16),z=b+320+16*rng.nextInt((pitch-640)/16);
            if(Math.hypot(x,z)<720) continue;
            var s=sample(f,x,z);
            if(s.crater() || s.temperature()<-.54 || s.temperature()>.65) continue;
            double land=s.continentalness();
            Kind type=null;
            int turn=rng.nextInt(4),rank=0;
            if(land<-.525 && s.temperature()>-.43) {
                type=Kind.SEA;
            } else if(land>-.09 && land<.19 && s.temperature()>-.35 && s.temperature()<.52){
                for(int r=0;r<4;r++){
                    int angle=(turn+r)&3;
                    int dx=angle==1?-1:angle==3?1:0,dz=angle==0?1:angle==2?-1:0;
                    if(sample(f,x+dx*230,z+dz*230).continentalness()<-.19 &&
                       sample(f,x-dx*210,z-dz*210).continentalness()>.04) {
                        type=Kind.PORT; turn=angle; rank=3; break;
                    }
                }
            } else if(land>.12 && s.weight()<.25 && Math.abs(s.ridges())>.1){
                if(s.temperature()>=-.35 && s.temperature()<.30 && s.humidity()>-.1 && s.humidity()<.42 && (seed&1)!=0) {
                    type=Kind.TREE; rank=2;
                } else {type=Kind.WALL; rank=(seed&3)==2?4:1;}
            }
            if(type!=null && rank>best) {
                result=new City(type,x,z,turn,seed);
                best=rank;
                if(rank==4 || rank==3 && (seed&3)!=2 || rank==2 && (seed&4)==0) break;
            }
        }
        if(plots.size()>8192) plots.clear();
        plots.put(k,result);
        return result;
    }
    private static Geography.Sample sample(Field f,int x,int z) {
        return Geography.sample(x,z,f.get(0,x,z),f.get(1,x,z),f.get(2,x,z),f.get(3,x,z),
                f.get(4,x,z),f.get(5,x,z),f.get(6,x,z),f.get(7,x,z));
    }
}
