package cn.miststar;

import java.util.*;
import java.util.function.*;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.feature.*;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

// 第48、49、686章，古老游礁聚合岛的封顶水厅与双向水道
final class BlueHole extends Feature<NoneFeatureConfiguration> {
    static final String ID="blue_hole";
    private static final ResourceLocation ISLES=ResourceLocation.parse("miststar:star_isles");
    private static final ResourceLocation SHELF=ResourceLocation.parse("miststar:rainbow_shelf");
    static final int EDGE=20;
    BlueHole() { super(NoneFeatureConfiguration.CODEC); }

    // 候选点至少相隔三个区块，两处礁体的读写范围不会相交
    static boolean site(long seed,ChunkPos chunk) {
        long shift=RandomSupport.mixStafford13(seed+31083134L);
        int x=chunk.x+(int)(shift&3),z=chunk.z+(int)(shift>>>32&3);
        long pick=RandomSupport.mixStafford13(seed+ChunkPos.asLong(x>>2,z>>2)*30659093L);
        return (x&3)==1+(pick&1) && (z&3)==1+(pick>>>32&1);
    }

    static boolean natural(BlockState s) {
        return s.is(Blocks.STONE) || s.is(Blocks.GRANITE) || s.is(Blocks.ANDESITE) || s.is(Blocks.DIORITE)
                || s.is(Blocks.SAND) || s.is(Blocks.SANDSTONE) || s.is(Blocks.GRAVEL) || s.is(Blocks.CLAY)
                || s.is(Blocks.DIRT) || s.is(Blocks.COARSE_DIRT);
    }
    private static boolean source(BlockState s) {
        return s.is(Blocks.WATER) && s.getFluidState().isSource();
    }
    // 只读取真实海床和当前方块，先拼成一份完整的替换表
    record Bed(Function<BlockPos,BlockState> blocks,ToIntFunction<BlockPos> heights,
               Predicate<BlockPos> islands,Predicate<BlockPos> coasts) {
        BlockState block(BlockPos p) { return blocks.apply(p); }
        int height(BlockPos p) { return heights.applyAsInt(p); }
        boolean island(BlockPos p) { return islands.test(p); }
        boolean coast(BlockPos p) { return coasts.test(p); }
    }

    // 外端三格宽，连续三排从洞底到海面都必须已有源水
    record Arm(Direction direction,int bend) {
        int skew(int t) { return Integer.signum(bend)*Math.min(Math.abs(bend),Math.max(0,(t-4)/2)); }
        int rise(int t) { return Math.clamp((t-5)/3,0,5); }
        BlockPos at(BlockPos c,int t,int side) {
            return c.relative(direction,t).relative(direction.getClockWise(),skew(t)+side)
                    .above(rise(t));
        }
        boolean reaches(Bed w,BlockPos c) {
            for (int t=EDGE+1;t<=EDGE+3;t++) for (int side=-1;side<=1;side++) {
                var p=at(c,t,side);
                if (!w.coast(p) || !w.block(p.above(4)).isAir()) return false;
                for (int h=-1;h<=3;h++) if (!source(w.block(p.above(h)))) return false;
            }
            // 不贯穿另一块出水陆地或在别的陆地群系打洞
            for (int t=7;t<=EDGE;t++) for (int side=-2;side<=2;side++) {
                var p=at(c,t,side);
                if (!w.coast(p) || t>=15 && w.height(p)>c.getY()+9) return false;
            }
            return true;
        }
    }

    record Plan(BlockPos center,Arm first,Arm second,Map<BlockPos,BlockState> changes) {}

    // 一片岩壳按立柱取样，每列只保留连续的洞腔与所需包层
    static final class Column {
        int bottom=99,ceiling=-99,cap=-99,base=99,roof=-99;
        void shell(int low,int high) {
            base=Math.min(base,low);
            roof=Math.max(roof,high);
            cap=Math.max(cap,high);
        }
        void tube(int low,int high,int roof) {
            bottom=Math.min(bottom,low);
            ceiling=Math.max(ceiling,high);
            shell(low-1,high+roof);
        }
        boolean wet() { return bottom<=ceiling; }
    }
    static Column shape(int x,int z,Arm a,Arm b,long variant) {
        var col=new Column();
        // 三团相接的老礁错开外缘，让一侧呈短崖而另一侧缓降至礁盘
        int u=(variant&1)==0?x:-x,v=(variant&2)==0?z:-z;
        double core=u*u/64.+v*v/49.;
        double shelf=Math.min((u*u+v*v*1.26)/310.,Math.min(
                ((u-8)*(u-8)+(v-6)*(v-6)*.84)/106.,((u+7)*(u+7)*.90+(v+8)*(v+8))/94.));
        if (shelf<=1.) {
            double wave=.70*Math.sin(u*.62+v*.31)+.58*Math.cos(v*.86-u*.22);
            col.cap=(int)Math.floor(13.8-20*shelf+wave);
        }
        if (core<=1. && Math.abs(x)<8 && Math.abs(z)<7) {
            int h=(int)Math.floor(4.2*Math.sqrt(1.-core));
            col.tube(-h,h,4);
        }
        for (var arm:List.of(a,b)) {
            var d=arm.direction();
            int t=x*d.getStepX()+z*d.getStepZ();
            if (t<3 || t>EDGE) continue;
            int side=Math.abs(x*d.getClockWise().getStepX()+z*d.getClockWise().getStepZ()-arm.skew(t));
            if (side>2) continue;
            int y=arm.rise(t);
            // 弯折时相邻排最多横移或升高一格，保留至少二乘二的重合水面
            if (side<=1) col.tube(y-1,y+1,t<=11?4:2);
            else col.cap=Math.max(col.cap,y+3);
        }
        return col;
    }

    private static BlockState rock(BlockPos p,long variant) {
        // 沿同一小片礁壁保留连续的浅色骨质纹带
        long key=RandomSupport.mixStafford13(variant+BlockPos.asLong(p.getX()>>2,(p.getY()+(p.getX()>>2))>>1,p.getZ()>>2));
        return ((key&7)<2?Blocks.DIORITE:(key&7)==2?Blocks.SANDSTONE:Blocks.CALCITE).defaultBlockState();
    }

    private static boolean buildColumn(Bed w,BlockPos p,Column col,Map<BlockPos,BlockState> plan,long variant) {
        int floor=w.height(p)-p.getY()-1;
        int cap=col.cap;
        // 保留原岛露出水面的完整表层，只在被海水覆盖的礁坡补岩
        if (floor>=9) cap=Math.min(cap,floor);
        boolean raise=cap>floor;
        if (!raise && col.base>col.roof) return true;
        if (floor< -15 || !w.coast(p)) return false;
        var ground=w.block(p.above(floor));
        if (raise && !natural(ground)) return false;
        int low=Math.min(col.base,floor+1);
        int high=raise?cap:col.roof;
        if (floor>=9 && high>=floor) return false;
        for (int h=low;h<=high;h++) {
            var q=p.above(h);
            var s=w.block(q);
            boolean hollow=col.wet() && h>=col.bottom && h<=col.ceiling;
            if (h<=floor && !natural(s)) return false;
            if (h>floor && !(h<9?source(s):s.isAir())) return false;
            if (!w.coast(q)) return false;
            if (hollow) {
                if (!source(s)) plan.put(q,Blocks.WATER.defaultBlockState());
            } else if (h>floor || h>=col.base && h<=col.roof) {
                BlockState state=rock(q,variant);
                if (h>=9 && h==cap) state=(h>=12?Blocks.COARSE_DIRT:Blocks.SANDSTONE).defaultBlockState();
                if (s!=state) plan.put(q,state);
            }
        }
        return true;
    }

    static Plan plan(Bed w,BlockPos c,long variant) {
        if (!w.island(c) || !w.island(c.above(9))) return null;
        int rooted=0;
        for (int x=-5;x<=5;x+=5) for (int z=-5;z<=5;z+=5) {
            var cell=c.offset(x,0,z);
            if (!w.island(cell)) return null;
            int height=w.height(cell);
            if (height>=c.getY()+3) rooted++;
        }
        if (rooted<5) return null;
        Arm first=null,second=null;
        for (int i=0;i<4;i++) {
            var d=Direction.from2DDataValue(((int)(variant>>>5)+i)&3);
            for (int bend:new int[]{8,-8,4,-4,0}) {
                var arm=new Arm(d,(variant&4)==0?bend:-bend);
                if (!arm.reaches(w,c)) continue;
                if (first==null) first=arm;
                else second=arm;
                break;
            }
            if (second!=null) break;
        }
        if (second==null) return null;
        var shape=new Column[2*EDGE+1][2*EDGE+1];
        for (int x=-EDGE;x<=EDGE;x++) for (int z=-EDGE;z<=EDGE;z++) {
            var col=shape(x,z,first,second,variant);
            if (col.wet() && x*x*49+z*z*64<=3136 && !w.island(c.offset(x,0,z))) return null;
            shape[x+EDGE][z+EDGE]=col;
        }
        // 每一排水柱的四面补齐岩壁，只有通向海水的两处外端不封口
        for (int x=0;x<shape.length;x++) for (int z=0;z<shape.length;z++) {
            var col=shape[x][z];
            if (!col.wet()) continue;
            for (var d:Direction.Plane.HORIZONTAL) {
                int i=x+d.getStepX(),j=z+d.getStepZ();
                if (i>=0 && j>=0 && i<shape.length && j<shape.length)
                    shape[i][j].shell(col.bottom,col.ceiling);
            }
        }
        var changes=new LinkedHashMap<BlockPos,BlockState>();
        for (int x=-EDGE;x<=EDGE;x++) for (int z=-EDGE;z<=EDGE;z++) {
            var col=shape[x+EDGE][z+EDGE];
            if (col.cap!=-99 && !buildColumn(w,c.offset(x,0,z),col,changes,variant)) return null;
        }
        return new Plan(c,first,second,changes);
    }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var w=context.level();
        var chunk=new ChunkPos(context.origin());
        if (!site(w.getSeed(),chunk)) return false;
        var c=chunk.getBlockAt(8,w.getSeaLevel()-9,8);
        var climate=w.getLevel().getChunkSource().randomState().sampler().sample(c.getX()>>2,c.getY()>>2,c.getZ()>>2);
        if (climate.temperature()<1500 || climate.erosion()<=-2200) return false;
        var bed=new Bed(w::getBlockState,p->w.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,p.getX(),p.getZ()),
                p->Grove.biomeAt(w,p).is(ISLES),p->{
                    var biome=Grove.biomeAt(w,p);
                    return biome.is(ISLES) || biome.is(SHELF);
                });
        var plan=plan(bed,c,RandomSupport.mixStafford13(w.getSeed()^c.asLong()));
        if (plan==null || plan.changes().isEmpty()) return false;
        for (var p:plan.changes().keySet()) if (!w.ensureCanWrite(p)) return false;
        plan.changes().forEach((p,state)->w.setBlock(p,state,Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
        return true;
    }
}
