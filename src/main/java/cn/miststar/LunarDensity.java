package cn.miststar;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

record LunarDensity(String moon,boolean climate,DensityFunction.NoiseHolder field) implements DensityFunction.SimpleFunction {
    static final MapCodec<LunarDensity> DATA=RecordCodecBuilder.mapCodec(i->i.group(
            Codec.STRING.fieldOf("moon").forGetter(LunarDensity::moon),
            Codec.BOOL.fieldOf("climate").forGetter(LunarDensity::climate),
            NoiseHolder.CODEC.fieldOf("noise").forGetter(LunarDensity::field)
    ).apply(i,LunarDensity::new));
    @Override public KeyDispatchDataCodec<? extends DensityFunction> codec() { return KeyDispatchDataCodec.of(DATA); }
    @Override public DensityFunction mapAll(Visitor visitor) {
        return visitor.apply(new LunarDensity(moon,climate,visitor.visitNoise(field)));
    }
    @Override public double minValue() { return climate?-1:-512; }
    @Override public double maxValue() { return climate?1:512; }

    // 群系、岩床与建筑选址共用同一列，顶层坐标不含熔岩
    record Sample(int ground,int zone,boolean mirror) {
        Sample(int ground,int zone) { this(ground,zone,false); }
    }
    @Override public double compute(FunctionContext ctx) {
        Sample site=column(ctx.blockX(),ctx.blockZ());
        return climate?site.zone-1:site.ground+.5-ctx.blockY();
    }

    @Override public void fillArray(double[] values,ContextProvider provider) {
        // 原版单元从最高层向下按 X、Z 依次填入，每下降一格密度恰好增加一
        if (!climate && values.length==128 && provider.getClass()==NoiseChunk.class) {
            var first=provider.forIndex(0);
            int x=first.blockX(),y=first.blockY(),z=first.blockZ();
            var last=provider.forIndex(127);
            if (last.blockX()==x+3 && last.blockY()==y-7 && last.blockZ()==z+3) {
                var columns=cache();
                int i=0;
                for (int dx=0;dx<4;dx++) for (int dz=0;dz<4;dz++)
                    values[i++]=column(columns,x+dx,z+dz).ground+.5-y;
                for (;i<values.length;i++) values[i]=values[i-16]+1;
                return;
            }
        }
        provider.fillAllDirectly(values,this);
    }

    static Sample sample(RandomState state,int x,int z) {
        return ((LunarDensity)state.sampler().continentalness()).column(x,z);
    }

    static int ground(RandomState state,int x,int z) { return sample(state,x,z).ground; }
    static boolean mirrorLake(RandomState state,int x,int z) { return sample(state,x,z).mirror; }
    static long terrainSeed(RandomState state) { return ((LunarDensity)state.sampler().continentalness()).cache().seed; }

    // 每个工作线程只保留一个噪声场的邻近列，避免在每个高度重复求地貌
    private static final class Columns {
        NormalNoise owner;
        long seed;
        final long[] keys=new long[1024];
        final Sample[] samples=new Sample[1024];
    }
    private static final ThreadLocal<Columns> LOCAL=ThreadLocal.withInitial(Columns::new);

    private Columns cache() {
        var columns=LOCAL.get();
        if (columns.owner!=field.noise()) {
            columns.owner=field.noise();
            columns.seed=Double.doubleToLongBits(field.getValue(37,0,19));
            Arrays.fill(columns.samples,null);
        }
        return columns;
    }

    private Sample column(int x,int z) {
        return column(cache(),x,z);
    }

    private Sample column(Columns columns,int x,int z) {
        int i=(x&31)|((z&31)<<5);
        long key=ChunkPos.asLong(x,z);
        if (columns.samples[i]==null || columns.keys[i]!=key) {
            columns.samples[i]=terrain(x,z,columns.seed);
            columns.keys[i]=key;
        }
        return columns.samples[i];
    }

    private static double ease(double low,double high,double value) {
        double t=Math.clamp((value-low)/(high-low),0,1);
        return t*t*(3-2*t);
    }

    private static double blend(double a,double b,double weight) { return a+(b-a)*weight; }

    private Sample terrain(int x,int z,long seed) {
        double base=field.getValue(x,0,z),crest=field.getValue(x*2.5,373,z*2.5);
        double fine=field.getValue(x*7,-119,z*7),region=field.getValue(x*.28,857,z*.28);
        var hub=LunarSurface.landmark(moon,seed,x,z);
        int dx=x-hub.getX(),dz=z-hub.getZ();
        double pad=0;
        if (Math.abs(dx)<=80 && Math.abs(dz)<=80) {
            int radius=switch (moon) { case "shuanglin" -> 36; case "gangli" -> 26; default -> 38; };
            double shoulder=Math.clamp(10*base+7*crest,-8,11);
            double reach=moon.equals("shuanglin")?12:26+shoulder;
            pad=1-ease(radius,radius+reach,Math.hypot(dx,dz));
        }
        // 只有首降地保留通往原点的步道，远方站点在原有地形上收口
        if (x>=-48 && x<=150 && Math.abs(z)<=48) {
            double shoulder=Math.clamp(10*base+7*crest,-8,11);
            double path=Math.hypot(x-Math.clamp(x,0,LunarSurface.CENTER),z);
            pad=Math.max(pad,1-Math.min(ease(14,36+shoulder,Math.hypot(x,z)),ease(5,26+shoulder,path)));
        }
        return switch (moon) {
            case "shuanglin" -> ice(x,z,seed,base,crest,fine,region,pad);
            case "gangli" -> lava(dx,dz,field.getValue(x*.087,197,z*.087),base,crest,fine,region,pad);
            case "qingshang" -> storm(x,z,seed,base,crest,fine,region,pad);
            default -> throw new IllegalArgumentException(moon);
        };
    }

    // 每个单元内独立错动圆心和半径，影响带在抵达边界前收束
    private static double circle(double x,double z,long seed,int period,int spread,int small,int large) {
        int cx=(int)Math.floor(x/period),cz=(int)Math.floor(z/period);
        long bits=RandomSupport.mixStafford13(seed^ChunkPos.asLong(cx,cz));
        double dx=x-cx*period-period*.5+spread-(bits&65535)%(2*spread+1);
        double dz=z-cz*period-period*.5+spread-((bits>>>16)&65535)%(2*spread+1);
        double radius=small+(large-small)*((bits>>>32)&255)/255d;
        return Math.sqrt(dx*dx+dz*dz)/radius;
    }

    private static double impact(double r) {
        return 5.5*(1-ease(0,.24,Math.abs(r-.88)))-22*(1-ease(.14,.84,r));
    }

    private static Sample ice(int x,int z,long seed,double base,double crest,double fine,double region,double pad) {
        double u=x+7*crest+fine,v=z+10*base-4*crest;
        double main=circle(u,v,seed,72,9,12,23),minor=circle(v+18,u-35,seed+89,47,9,5,10);
        double crater=Math.min(main,minor);
        double ridge=ease(-.01,.64,base+.22*crest+.57*region);
        double calm=1-ease(-.62,-.14,region);
        double y=72+ridge*(18+5*crest)+5*base+3*crest+4*region+fine;
        // 缓坡之间仍有小冰湖，深撞坑则从原有地势下切至露岩
        y=blend(y,72+2*base,.84*calm);
        double large=impact(main),small=.42*impact(minor);
        y+=(large<0 || small<0?Math.min(large,small):Math.max(large,small))*(1-.6*calm);
        int zone=calm>.77?0:crater<1.12?1:ridge>.12 || base>-.2?2:0;
        boolean mirror=false;
        // 湖岸沿褶皱形成高低相间的冰脊，西侧敞开通往首降点的冰道
        if (Math.abs(x-LunarSurface.CENTER)<108 && Math.abs(z)<98) {
            double lake=Math.hypot((x-LunarSurface.CENTER)*.9,z)+Math.clamp(4*crest+2*base+fine,-4,4);
            double peak=58+Math.clamp(9*base+5*crest,-6,9);
            double rim=ease(46,peak,lake)*(1-ease(peak,peak+19,lake));
            double height=6+15*ease(-.45,.55,base-.6*crest)+3*fine;
            y=blend(72,y,ease(46,77,lake))+rim*height;
            mirror=lake<=46;
            if (lake<peak+11) zone=mirror?0:2;
        }
        return new Sample((int)Math.round(blend(y,72,pad)),pad>.4?0:zone,mirror);
    }

    private static Sample lava(int x,int z,double plate,double base,double crest,double fine,double region,double pad) {
        // 长波先定海盆和岛群，短波只塑造海岸。海盆内不再按固定网格抬出小岛
        double shelf=plate+.51*region+.24*base;
        double y=56+42*shelf+3*crest+.6*fine;
        y+=ease(.28,.72,shelf)*(9+6*crest);
        // 岛上的熔河切至海面以下，流入海盆时河道消失在更低的海床中
        double river=Math.abs(region+.21*base+.045*crest);
        y=Math.min(y,54+4*base+3*crest+64*ease(.012,.17,river));
        y=blend(Math.clamp(y,37,112),74,pad);
        // 从科考站向东看，河弯向海盆展开，保留西侧陆桥和检修廊地基
        if (x>-36 && x<540 && Math.abs(z)<320) {
            double bend=56+18*Math.sin(z/48d)+6*crest;
            double channel=Math.max(ease(27,70,Math.abs(x-bend)),ease(111,225,Math.abs(z)));
            double bay=ease(155,263,Math.hypot((x-221)*.92,z-41)+18*region+8*base);
            double weight=ease(26,42,Math.hypot(x,z))*ease(8,34,x);
            double bottom=46+5*region+3*base+2*crest;
            y=blend(y,Math.min(y,bottom+80*Math.min(channel,bay)),weight);
        }
        int floor=(int)Math.round(y);
        // 紧邻熔海的低岸也属熔海，指南针可定位到岸边的干地
        return new Sample(floor==62?61:floor,floor<=64?0:floor<73?1:2);
    }

    static final int VENT_SPACING=144;

    static BlockPos vent(RandomState state,int cellX,int cellZ) {
        LunarDensity density=(LunarDensity)state.sampler().continentalness();
        return well(density.cache().seed,cellX,cellZ);
    }

    private static BlockPos well(long seed,int cellX,int cellZ) {
        long group=ChunkPos.asLong(Math.floorDiv(cellX,3),Math.floorDiv(cellZ,3));
        if ((RandomSupport.mixStafford13(seed+group)&3)==0) return null;
        long bits=RandomSupport.mixStafford13(seed^ChunkPos.asLong(cellX,cellZ));
        int x=cellX*VENT_SPACING+VENT_SPACING/2+(int)(bits&0xffff)%61-30;
        int z=cellZ*VENT_SPACING+VENT_SPACING/2+(int)((bits>>>16)&0xffff)%61-30;
        if (Math.abs(z)<64 && x>-64 && x<LunarSurface.CENTER+85) return null;
        var hub=LunarSurface.landmark("qingshang",seed,x,z);
        if (Math.abs(x-hub.getX())<90 && Math.abs(z-hub.getZ())<90) return null;
        return new BlockPos(x,55+(int)((bits>>>32)&15),z);
    }

    private Sample storm(int x,int z,long seed,double base,double crest,double fine,double region,double pad) {
        // 拉长斜向断层，碎屑沉积不改变断崖走向
        double fault=field.getValue(.29*x+.09*z,636,.83*z-.26*x);
        double bluff=ease(.03,.18,fault+.16*base+.22*region);
        double y=76+bluff*(23+5*region)+5*base+crest*2.5+fine*.6+region*9;
        int zone=bluff>.18?2:0;
        // 旧井口保留支承面，外圈洼地沿断层倾斜延伸，在单元边界前接回原坡
        BlockPos center=well(seed,Math.floorDiv(x,VENT_SPACING),Math.floorDiv(z,VENT_SPACING));
        if (center!=null) {
            int dx=x-center.getX(),dz=z-center.getZ();
            double d=Math.hypot(dx,dz);
            double along=.95*dx+.31*dz,across=.95*dz-.31*dx;
            double edge=Math.hypot(.78*along,1.22*across)+.11*along+3*base+2*crest;
            double r=blend(d,edge,ease(4,13,d));
            double slope=Math.max(ease(4,23,r),ease(27,36,d));
            y=blend(center.getY(),y,slope);
            if (r<24 && d<35) zone=1;
        }
        return new Sample((int)Math.round(blend(y,82,pad)),pad>.4?0:zone);
    }
}
