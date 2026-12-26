package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.Fluids;

final class CliffSpring extends Feature<NoneFeatureConfiguration> {
    static final String ID="cliff_spring";
    CliffSpring() { super(NoneFeatureConfiguration.CODEC); }

    private static boolean rock(BlockState s) { return s.is(BlockTags.BASE_STONE_OVERWORLD); }
    private static boolean bank(BlockState s) {
        return rock(s) || s.is(Blocks.DIRT) || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.COARSE_DIRT)
                || s.is(Blocks.SAND) || s.is(Blocks.GRAVEL) || s.is(Blocks.CLAY);
    }
    private static boolean source(BlockState s) { return s.is(Blocks.WATER) && s.getFluidState().isSource(); }
    private static boolean inside(BlockPos p) {
        int x=p.getX()&15,z=p.getZ()&15;
        return x>=2 && x<=13 && z>=2 && z<=13;
    }
    private static int top(int[] heights,BlockPos p) {
        return heights[(p.getZ()&15)*16+(p.getX()&15)];
    }
    private static boolean pool(WorldGenLevel w,BlockPos mouth) {
        if (!source(w.getBlockState(mouth.below()))) return false;
        // 允许从岸边注入，水口自身至少两格深，旁侧连接完整的三乘三深水
        for (int a=-1;a<=1;a++) for (int b=-1;b<=1;b++) {
            if (Math.abs(a)+Math.abs(b)>1) continue;
            var center=mouth.offset(a,0,b);
            boolean wide=true;
            for (var p:BlockPos.betweenClosed(center.offset(-1,-1,-1),center.offset(1,0,1))) {
                if (!source(w.getBlockState(p))) {
                    wide=false;
                    break;
                }
            }
            if (wide) return true;
        }
        return false;
    }
    private static int trace(WorldGenLevel w,int[] heights,BlockPos spring,Direction out) {
        var entry=spring.relative(out);
        if (!inside(entry) || spring.getY()-top(heights,entry)<4) return 0;
        // 第一段下落沿原岩展开，保留崖泡所需的四格动水附着面
        for (int k=1;k<=4;k++) {
            if (!rock(w.getBlockState(spring.below(k))) || !w.getBiome(entry.below(k)).is(Stormlink.HOME)) return 0;
        }
        for (int step=0;step<7;step++) {
            if (!inside(entry)) return 0;
            var landing=entry.atY(top(heights,entry));
            if (landing.getY()>entry.getY()) return 0;
            // 拒绝悬空构件、植被、已有水流和岩壁上的侧洞
            for (int y=entry.getY();y>=landing.getY();y--) {
                var p=entry.atY(y);
                if (!w.getBlockState(p).is(Blocks.AIR)) return 0;
                for (var side:Direction.Plane.HORIZONTAL) {
                    var q=p.relative(side);
                    var s=w.getBlockState(q);
                    if (!bank(s) && !(s.is(Blocks.AIR) && top(heights,q)<=y)) return 0;
                }
            }
            var bed=w.getBlockState(landing.below());
            if (source(bed)) return pool(w,landing.below())?spring.getY()-landing.getY():0;
            if (!bank(bed)) return 0;
            // 落地后只准朝一个严格更低的方向离开，其余三边在当前高度必须封闭
            BlockPos next=null;
            for (var side:Direction.Plane.HORIZONTAL) {
                var q=landing.relative(side);
                int h=top(heights,q);
                if (h>landing.getY()) continue;
                if (h==landing.getY() || next!=null) return 0;
                next=q;
            }
            if (next==null) return 0;
            entry=next;
        }
        return 0;
    }
    static BlockPos find(WorldGenLevel w,BlockPos origin) {
        if (!w.hasChunkAt(origin)) return null;
        var chunk=new ChunkPos(origin);
        var map=w instanceof ServerLevel?Heightmap.Types.WORLD_SURFACE:Heightmap.Types.WORLD_SURFACE_WG;
        int[] heights=new int[256];
        int low=Integer.MAX_VALUE,high=Integer.MIN_VALUE;
        for (int i=0;i<256;i++) {
            var p=chunk.getBlockAt(i&15,0,i>>4);
            int h=w.getHeight(map,p.getX(),p.getZ());
            heights[i]=h;
            high=Math.max(high,h);
            if (!inside(p)) continue;
            var bed=w.getBlockState(p.atY(h-1));
            if (!bed.is(Blocks.WATER)) continue;
            if (!source(bed)) return null;
            low=Math.min(low,h);
        }
        if (low==Integer.MAX_VALUE || high-low<6) return null;
        BlockPos best=null;
        int drop=0;
        // 先按表面高度排除平地，再只检查满足落差的岩层和实际接水路径
        for (int x=2;x<=13;x++) for (int z=2;z<=13;z++) {
            var column=chunk.getBlockAt(x,0,z);
            int ceiling=Math.min(192,top(heights,column)-2);
            if (ceiling<low+4) continue;
            for (var out:Direction.Plane.HORIZONTAL) {
                var front=column.relative(out);
                int min=top(heights,front)+4;
                if (!inside(front) || ceiling<min) continue;
                int max=ceiling;
                for (var side:Direction.Plane.HORIZONTAL)
                    if (side!=out) max=Math.min(max,top(heights,column.relative(side))-1);
                for (int y=max;y>=min && y>=max-5;y--) {
                    var p=column.atY(y);
                    if (!rock(w.getBlockState(p.above())) || !rock(w.getBlockState(p.below()))) continue;
                    boolean sealed=true;
                    for (var side:Direction.Plane.HORIZONTAL)
                        if (side!=out && !rock(w.getBlockState(p.relative(side)))) sealed=false;
                    if (!sealed) continue;
                    var old=w.getBlockState(p);
                    if (source(old)) return null;
                    if (!rock(old) || !w.getBiome(p).is(Stormlink.HOME) || !w.ensureCanWrite(p)) continue;
                    int fall=trace(w,heights,p,out);
                    if (fall>drop) {
                        best=p;
                        drop=fall;
                    }
                    if (fall>0) break;
                }
            }
        }
        return best;
    }
    // 河中先验整片礁脚和落水区，只从原生河床向上填水格，不切岸或覆盖植被
    static boolean reef(WorldGenLevel w,BlockPos p,Direction out,int lift) {
        var mouth=p.relative(out);
        if (!inside(p) || !inside(mouth) || !w.getBiome(p).is(CliffBubble.RIVER)
                || !w.getBiome(mouth.above(lift)).is(CliffBubble.RIVER)) return false;
        for (var q:BlockPos.betweenClosed(mouth.offset(-1,0,-1),mouth.offset(1,0,1))) {
            if (!source(w.getBlockState(q)) || !source(w.getBlockState(q.below()))) return false;
            for (int i=1;i<=lift+1;i++) if (!w.getBlockState(q.above(i)).is(Blocks.AIR)) return false;
        }
        var side=out.getClockWise();
        var rear=p.relative(out.getOpposite());
        BlockPos[] foot={p,rear,p.relative(side),p.relative(side.getOpposite()),
                rear.relative(side),rear.relative(side.getOpposite()),p.relative(side,2)};
        int[] crests={lift+1,lift,lift,lift,Math.max(0,lift-1),0,0};
        int[] depth=new int[foot.length];
        for (int i=0;i<foot.length;i++) {
            var q=foot[i];
            if (!w.ensureCanWrite(q) || !w.getBiome(q).is(CliffBubble.RIVER)) return false;
            for (int y=1;y<=crests[i]+1;y++) if (!w.getBlockState(q.above(y)).is(Blocks.AIR)) return false;
            while (depth[i]<8 && source(w.getBlockState(q.below(depth[i])))) depth[i]++;
            var bed=q.below(depth[i]);
            if (depth[i]==0 || !bank(w.getBlockState(bed)) || !w.ensureCanWrite(bed)) return false;
        }
        // 低礁的侧翼露出水面供据岩停驻，高礁的单面泉口由真实流体刻形成跌水
        for (int i=0;i<foot.length;i++) {
            var stone=i==1 || i==4 || i==6?Blocks.ANDESITE:Blocks.STONE;
            for (int y=1-depth[i];y<=crests[i];y++) w.setBlock(foot[i].above(y),stone.defaultBlockState(),2);
        }
        if (lift>0) {
            var spring=p.above(lift);
            w.setBlock(spring,Blocks.WATER.defaultBlockState(),2);
            w.scheduleTick(spring,Fluids.WATER,Fluids.WATER.getTickDelay(w));
        }
        return true;
    }
    private static boolean river(WorldGenLevel w,BlockPos origin,RandomSource random) {
        if (random.nextInt(4)!=0) return false;
        var chunk=new ChunkPos(origin);
        int lift=random.nextInt(3)==0?0:2+random.nextInt(2);
        for (int i=0;i<8;i++) {
            var p=chunk.getBlockAt(3+random.nextInt(10),w.getSeaLevel()-1,3+random.nextInt(10));
            if (reef(w,p,Direction.Plane.HORIZONTAL.getRandomDirection(random),lift)) return true;
        }
        return false;
    }
    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var w=context.level();
        if (w.getBiome(context.origin()).is(CliffBubble.RIVER)) return river(w,context.origin(),context.random());
        var spring=find(w,context.origin());
        if (spring==null || !w.setBlock(spring,Blocks.WATER.defaultBlockState(),2)) return false;
        w.scheduleTick(spring,Fluids.WATER,Fluids.WATER.getTickDelay(w));
        return true;
    }
}
