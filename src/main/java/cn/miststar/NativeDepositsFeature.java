package cn.miststar;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

final class NativeDepositsFeature extends Feature<NoneFeatureConfiguration> {
    private static final ResourceLocation GORGE=ResourceLocation.parse("miststar:wailing_gorge");

    NativeDepositsFeature() { super(NoneFeatureConfiguration.CODEC); }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var w=context.level();
        var chunk=new ChunkPos(context.origin());
        if (!Starplate.onStar(w.getLevel()) || CityFringe.overlaps(w,chunk.getMiddleBlockPosition(w.getSeaLevel()),12)) return false;
        var field=new Field(w,chunk);
        field.blooms();
        if (field.wet) {
            field.nodules();
            field.quartz();
        }
        field.bands();
        if (field.wet) field.gorgeSand();
        return field.placed;
    }

    private static boolean volcanic(BlockState s) {
        return s.is(Blocks.STONE) || s.is(Blocks.BASALT) || s.is(Blocks.SMOOTH_BASALT) || s.is(Blocks.BLACKSTONE);
    }

    private static boolean rock(BlockState s) {
        return volcanic(s) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.TERRACOTTA)
                || s.is(Blocks.SANDSTONE) || s.is(Blocks.RED_SANDSTONE) || s.is(Blocks.CALCITE);
    }

    private static boolean sediment(BlockState s) {
        return s.is(Blocks.SAND) || s.is(Blocks.GRAVEL) || s.is(Blocks.CLAY) || s.is(BlockTags.DIRT);
    }

    private static boolean water(BlockState s) {
        return s.is(Blocks.WATER) && s.getFluidState().isSource();
    }

    private static int index(BlockPos p) { return (p.getZ()&15)*16+(p.getX()&15); }

    // 各区块独立复算同一矿场的位置和预算，不读写相邻区块的地形
    private record Site(int x,int z,long rank,int amount) {
        // 相邻行错开半格网，随机偏移后再按矿场半径留出间隔
        static final int GRID=42;
        static final int MIN_DISTANCE=38;
        static Site at(long seed,int x,int z) {
            var r=new SplittableRandom(73291L*seed+3141541L*x+92983463L*z);
            if (r.nextDouble()>=.92) return null;
            int centerX=x*GRID+GRID/4+(z&1)*(GRID/2);
            int centerZ=z*GRID+GRID/2;
            return new Site(centerX+r.nextInt(-6,6),centerZ+r.nextInt(-6,6),r.nextLong(),24+r.nextInt(9));
        }

        boolean spaced(long seed,int rx,int rz) {
            for (int i=rx-1;i<=rx+1;i++) for (int j=rz-1;j<=rz+1;j++) {
                if (i==rx && j==rz) continue;
                var other=at(seed,i,j);
                if (other==null || Math.hypot(x-other.x,z-other.z)>=MIN_DISTANCE) continue;
                if (rank<other.rank || rank==other.rank && (i<rx || i==rx && j<rz)) return false;
            }
            return true;
        }

        Set<BlockPos> crystals() {
            // 每条裂缝上长出两丛晶体，旋转并扭曲裂缝，中央留出五格见方的裸岩
            var r=new SplittableRandom(rank);
            int veins=r.nextInt(2,4);
            double angle=r.nextDouble(2*Math.PI);
            Set<BlockPos> points=new LinkedHashSet<>();
            for (int i=0;i<veins;i++) {
                double turn=angle+i*2*Math.PI/veins+r.nextDouble(-.4,.4);
                double cos=Math.cos(turn),sin=Math.sin(turn),bend=r.nextDouble(-2,2);
                for (int j=0;j<2;j++) {
                    int target=amount*(2*i+j+1)/(2*veins);
                    double distance=5+6*j+r.nextDouble(2);
                    for (int n=0;n<48 && points.size()<target;n++) {
                        double along=distance+r.nextDouble(-2.5,2.5);
                        double across=bend*Math.sin(along*.5)+r.nextDouble(-1.3,1.3);
                        int dx=(int)Math.round(cos*along-sin*across),dz=(int)Math.round(sin*along+cos*across);
                        if (Math.max(Math.abs(dx),Math.abs(dz))>2) points.add(new BlockPos(x+dx,0,z+dz));
                    }
                }
            }
            return points;
        }
    }

    private static final class Field {
        final WorldGenLevel w;
        final ChunkPos chunk;
        final BlockPos[] bed=new BlockPos[256];
        final int[] top=new int[256], depth=new int[256];
        final boolean[] occupied=new boolean[256];
        boolean wet,placed;

        Field(WorldGenLevel w,ChunkPos chunk) {
            this.w=w;
            this.chunk=chunk;
            var surface=w instanceof WorldGenRegion?Heightmap.Types.WORLD_SURFACE_WG:Heightmap.Types.WORLD_SURFACE;
            // 跳过林潭上方的树叶，冻结后的凛冰海按冰盖下的连续海水计算深度
            for (int i=0;i<256;i++) {
                var col=chunk.getBlockAt(i&15,0,i>>4);
                top[i]=w.getHeight(surface,col.getX(),col.getZ())-1;
                var p=SettlementFeature.surface(w,col.getX(),col.getZ()).below();
                int line=top[i];
                if (w.getBlockState(p).is(Blocks.ICE) || water(w.getBlockState(p))) {
                    while (w.getBlockState(p).is(Blocks.ICE)) p=p.below();
                    line=p.getY();
                    while (water(w.getBlockState(p))) p=p.below();
                }
                bed[i]=p;
                if (line<=p.getY() || !water(w.getBlockState(p.above())) || !water(w.getBlockState(p.atY(line)))) continue;
                if (HydrothermalVent.interior(p) && w.getBlockState(p).is(Blocks.SMOOTH_BASALT)
                        && w.getBiome(p.above()).is(DrapeWorm.ABYSS)) reserve(p,4);
                depth[i]=line-p.getY();
                wet=true;
            }
            protectSites();
        }

        private void reserve(BlockPos center,int radius) {
            int x=center.getX()-chunk.getMinBlockX(),z=center.getZ()-chunk.getMinBlockZ();
            for (int a=Math.max(0,x-radius);a<=Math.min(15,x+radius);a++)
                for (int b=Math.max(0,z-radius);b<=Math.min(15,z+radius);b++) occupied[b*16+a]=true;
        }

        private void protectSites() {
            // 相邻地标可能跨界，只读种子和群系，不依赖它是否已施工
            for (int x=chunk.x-1;x<=chunk.x+1;x++) for (int z=chunk.z-1;z<=chunk.z+1;z++) {
                var c=new ChunkPos(x,z);
                var center=c.getMiddleBlockPosition(96);
                if ((x&1)==0 && (z&1)==0) {
                    for (var site:Settlement.values()) {
                        if (!SettlementFeature.candidate(w.getSeed(),c,site)) continue;
                        reserve(center,14);
                        break;
                    }
                } else if ((x&z&1)!=0) {
                    var id=Grove.biomeAt(w,center).unwrapKey().orElseThrow().location().getPath();
                    for (var site:Landmark.values()) {
                        if (site==Landmark.WALK || !site.biome.equals(id) || !LandmarkFeature.candidate(w.getSeed(),c,site)) continue;
                        reserve(center,site==Landmark.STREAM?9:15);
                    }
                }
            }
        }

        private SplittableRandom random(String name) {
            return new SplittableRandom(RandomSupport.mixStafford13(w.getSeed()^chunk.toLong()^name.hashCode()));
        }

        private boolean inside(BlockPos p) {
            return (p.getX()>>4)==chunk.x && (p.getZ()>>4)==chunk.z && !occupied[index(p)];
        }

        private void put(BlockPos p,String id) {
            if (w.setBlock(p,Minerals.block(id).defaultBlockState(),2)) {
                occupied[index(p)]=true;
                placed=true;
            }
        }

        void blooms() {
            int x=chunk.getMinBlockX(),z=chunk.getMinBlockZ();
            for (int i=Math.floorDiv(x-20,Site.GRID);i<=Math.floorDiv(x+35,Site.GRID);i++)
                for (int j=Math.floorDiv(z-20,Site.GRID);j<=Math.floorDiv(z+35,Site.GRID);j++) {
                    var site=Site.at(w.getSeed(),i,j);
                    if (site==null || site.x<x-20 || site.x>x+35 || site.z<z-20 || site.z>z+35 || !site.spaced(w.getSeed(),i,j)) continue;
                    if (!Grove.biomeAt(w,new BlockPos(site.x,96,site.z)).is(PlanetEcology.NUCLEAR_WASTELAND)) continue;
                    var eligible=new LinkedHashSet<BlockPos>();
                    for (var point:site.crystals()) {
                        if ((point.getX()>>4)!=chunk.x || (point.getZ()>>4)!=chunk.z) continue;
                        // 遇到树根、水洼或断崖时，沿裂缝附近的裸岩补位，原有预算不跨区块追加
                        BlockPos best=null;
                        int score=Integer.MAX_VALUE;
                        for (int dx=-3;dx<=3;dx++) for (int dz=-3;dz<=3;dz++) {
                            int d=dx*dx+dz*dz;
                            if (d>9 || d>=score) continue;
                            var q=point.offset(dx,0,dz);
                            if (!inside(q) || Math.max(Math.abs(q.getX()-site.x),Math.abs(q.getZ()-site.z))<=2) continue;
                            int k=index(q);
                            var p=bed[k];
                            if (eligible.contains(p) || top[k]!=p.getY() || !volcanic(w.getBlockState(p))
                                    || !w.getBiome(p).is(PlanetEcology.NUCLEAR_WASTELAND) || !free(p)) continue;
                            best=p;
                            score=d;
                        }
                        if (best!=null) eligible.add(best);
                    }
                    // 至少两朵相伴；不同区块即使各自只剩孤点也不制造散落的单株
                    for (var p:eligible) {
                        for (var q:eligible) {
                            if (p.equals(q) || p.distSqr(q)>6) continue;
                            put(p,"silicate_bloom");
                            break;
                        }
                    }
                }
        }

        // 只在同一沉积面上沿四邻扩展，每次随机取一个相连边缘
        private List<BlockPos> patch(SplittableRandom r,Set<BlockPos> allowed,BlockPos center,int length,int width,int max) {
            int rx=r.nextInt(length),rz=r.nextInt(width);
            boolean across=r.nextBoolean();
            var front=new ArrayList<BlockPos>();
            var patch=new ArrayList<BlockPos>();
            front.add(center);
            while (!front.isEmpty() && patch.size()<max) {
                var p=front.remove(r.nextInt(front.size()));
                patch.add(p);
                for (var side:Direction.Plane.HORIZONTAL) {
                    var q=p.relative(side);
                    int dx=q.getX()-center.getX(),dz=q.getZ()-center.getZ();
                    int x=rx+(across?dz:dx),z=rz+(across?dx:dz);
                    if (x<0 || x>=length || z<0 || z>=width) continue;
                    if (allowed.contains(q) && !front.contains(q) && !patch.contains(q)) front.add(q);
                }
            }
            return patch;
        }

        void nodules() {
            var r=random("manganese_nodule");
            double roll=r.nextDouble();
            if (roll>=1./3) return;
            Set<BlockPos> gravel=new HashSet<>();
            var centers=new ArrayList<BlockPos>();
            for (int i=0;i<256;i++) {
                var p=bed[i];
                if (occupied[i] || depth[i]<14 || !w.getBlockState(p).is(Blocks.GRAVEL) || top[i]<w.getSeaLevel()-1) continue;
                int chance=switch (w.getBiome(p.above()).unwrapKey().orElseThrow().location().getPath()) {
                    case "abyss" -> depth[i]>=32?3:depth[i]>=24?6:0;
                    case "polar_sea" -> depth[i]>=24?9:0;
                    case "rainbow_shelf" -> 12;
                    default -> 0;
                };
                if (chance==0 || !openWater(p,depth[i]) || !free(p)) continue;
                gravel.add(p);
                if (roll<1./chance) centers.add(p);
            }
            // 每区块只抽一次，优先完整砾床，不因第一次落在狭窄边缘就截断整片
            int target=r.nextInt(14,23);
            List<BlockPos> best=List.of();
            for (int i=0;i<20 && !centers.isEmpty() && best.size()<target;i++) {
                var p=centers.remove(r.nextInt(centers.size()));
                var spot=patch(r,gravel,p,r.nextInt(7,11),r.nextInt(4,7),target);
                if (spot.size()>best.size()) best=spot;
            }
            if (best.size()>=8) for (var q:best) put(q,"manganese_nodule");
        }

        private boolean openWater(BlockPos p,int depth) {
            var cursor=p.mutable();
            for (int dy=1;dy<=depth;dy++) if (!water(w.getBlockState(cursor.setY(p.getY()+dy)))) return false;
            return true;
        }

        private boolean bank(BlockPos p) {
            if (!w.isEmptyBlock(p.above())) return false;
            for (var side:Direction.Plane.HORIZONTAL) for (int n=1;n<=2;n++) {
                var q=p.relative(side,n);
                if (!inside(q)) break;
                int i=index(q);
                if (depth[i]>0 && Math.abs(bed[i].getY()+depth[i]-p.getY())<=1) return true;
            }
            return false;
        }

        // 只沿鬼哭峡的露天水线替换一层焦岩，保留地表形状、原有水源和沉积矿物
        void gorgeSand() {
            var r=random("soul_sand");
            if (r.nextInt(3)==0) return;
            int line=w.getSeaLevel()-1,start=r.nextInt(256);
            var shore=new LinkedHashSet<BlockPos>();
            for (int k=0;k<256;k++) {
                int i=(start+k*97)&255;
                var p=bed[i];
                if (occupied[i] || depth[i]>10 || top[i]!=p.getY()+depth[i]
                        || top[i]<line || top[i]>line+1) continue;
                if (!volcanic(w.getBlockState(p)) || !w.getBiome(p).is(GORGE)) continue;
                if (depth[i]==0?!bank(p):top[i]!=line || !openWater(p,depth[i])) continue;
                if (rock(w.getBlockState(p.below())) && free(p)) shore.add(p);
            }
            if (shore.size()<2) return;
            var starts=new ArrayList<>(shore);
            starts.sort(Comparator.comparingInt(p->depth[index(p)]));
            // 优先干岸和浅滩，水下按水深限制可能形成的气泡柱总高度
            for (int i=0;i<Math.min(starts.size(),12);i++) {
                var p=starts.get(i);
                int d=depth[index(p)],limit=d==0?10:Math.min(5,24/d);
                var band=patch(r,shore,p,9,3,limit);
                if (band.size()<2) continue;
                for (var q:band) if (w.setBlock(q,Blocks.SOUL_SAND.defaultBlockState(),2)) placed=true;
                return;
            }
        }

        void quartz() {
            var r=random("quartz_sand");
            Set<BlockPos> exposed=new LinkedHashSet<>(),buried=new LinkedHashSet<>();
            int sand=0,gravel=0;
            boolean shallow=false;
            for (int i=0;i<256;i++) {
                if (occupied[i]) continue;
                var p=bed[i];
                var s=w.getBlockState(p);
                if (!sediment(s) && !rock(s) || depth[i]==0 && !bank(p)) continue;
                if (depth[i]<=4) shallow=true;
                if ((s.is(Blocks.SAND) || s.is(Blocks.GRAVEL) || s.is(Blocks.STONE)) && free(p)) {
                    exposed.add(p);
                    if (s.is(Blocks.SAND)) sand++;
                    if (s.is(Blocks.GRAVEL)) gravel++;
                }
                // 保留床顶和下一层，只有下方岩面完整时才嵌入石英砂
                for (int d=1;d<=5;d++) {
                    var q=p.below(d);
                    var state=w.getBlockState(q);
                    if (!rock(state) && !sediment(state)) break;
                    if (d<2 || !state.is(Blocks.STONE) || !rock(w.getBlockState(q.below())) || !free(q)) continue;
                    buried.add(q);
                    break;
                }
            }
            int tries=shallow?32:16, left=shallow?28:14;
            sand/=20;
            gravel/=20;
            // 保留各类沙砾的独立预算，先从真实浅滩取样，再用余量生成薄层
            var starts=new ArrayList<BlockPos>();
            for (var p:exposed) {
                var state=w.getBlockState(p);
                if (sand==0 && state.is(Blocks.SAND) || gravel==0 && state.is(Blocks.GRAVEL)) continue;
                starts.add(p);
                Collections.swap(starts,starts.size()-1,r.nextInt(starts.size()));
            }
            starts.sort(Comparator.comparingInt(p->depth[index(p)]));
            int n=0;
            for (var center:starts) {
                if (n>=tries/2 || left==0) break;
                if (!inside(center)) continue;
                n++;
                for (var q:patch(r,exposed,center,r.nextInt(2,6),1,Math.min(5,left))) {
                    var s=w.getBlockState(q);
                    if (s.is(Blocks.SAND)) {
                        if (sand==0) break;
                        sand--;
                    } else if (s.is(Blocks.GRAVEL)) {
                        if (gravel==0) break;
                        gravel--;
                    }
                    put(q,"quartz_sand");
                    exposed.remove(q);
                    left--;
                }
            }
            buried.removeIf(p->!inside(p));
            while (n++<tries && left>0 && !buried.isEmpty()) {
                var center=new ArrayList<>(buried).get(r.nextInt(buried.size()));
                for (var q:patch(r,buried,center,6,4,Math.min(14,left))) {
                    put(q,"quartz_sand");
                    buried.remove(q);
                    left--;
                }
            }
        }

        // 避开树根、附生植物、人工砌块及液流贴附的岩面
        private boolean free(BlockPos p) {
            for (var side:Direction.Plane.HORIZONTAL) {
                var q=p.relative(side);
                if ((q.getX()>>4)!=chunk.x || (q.getZ()>>4)!=chunk.z) continue;
                var s=w.getBlockState(q);
                if (!s.isAir() && !water(s) && !rock(s) && !sediment(s) && !s.is(BlockTags.ICE) && !s.is(Blocks.SNOW)) return false;
            }
            return true;
        }

        private boolean layer(BlockPos p) {
            if (!inside(p) || depth[index(p)]>0) return false;
            var host=w.getBlockState(p);
            if (!rock(host) || host.hasBlockEntity() || !host.getFluidState().isEmpty()
                    || host.is(net.neoforged.neoforge.common.Tags.Blocks.ORES)) return false;
            var cap=w.getBlockState(p.above());
            if (!rock(cap) && !cap.is(BlockTags.ICE) && !cap.is(Blocks.SNOW_BLOCK)
                    && !cap.is(Blocks.SNOW) && !cap.is(BlockTags.DIRT)) return false;
            for (var side:Direction.Plane.HORIZONTAL) {
                var q=p.relative(side);
                if (!inside(q)) return false;
                var s=w.getBlockState(q);
                if (!s.isAir() && !rock(s) && !sediment(s) && !s.is(BlockTags.ICE)
                        && !s.is(Blocks.SNOW) && !s.is(Blocks.SNOW_BLOCK)) return false;
            }
            return true;
        }

        private boolean face(BlockPos p,Direction out,boolean cave) {
            if (!inside(p)) return false;
            for (int distance=1;distance<=3;distance++) {
                var q=p.relative(out,distance);
                if (!inside(q)) return false;
                var s=w.getBlockState(q);
                // 薄雪不遮住整面矿纹，厚雪、冰和水仍然挡住崖面
                boolean thin=s.is(Blocks.SNOW) && s.getValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS)<=4;
                if (!s.isAir() && !thin) return false;
                if (top[index(q)]<p.getY() || thin && top[index(q)]==p.getY()) return !cave && layer(p);
            }
            return cave && layer(p);
        }

        private boolean ribbon(BlockPos p,Direction out,boolean cave,SplittableRandom r) {
            var front=new ArrayList<BlockPos>();
            var vein=new LinkedHashSet<BlockPos>();
            front.add(p);
            vein.add(p);
            int length=r.nextInt(4,10);
            var side=r.nextBoolean()?out.getClockWise():out.getCounterClockWise();
            var back=out.getOpposite();
            for (var dir:List.of(side,side.getOpposite())) {
                var tail=p;
                while (front.size()<length && vein.size()<16) {
                    var next=tail.relative(dir);
                    if (!face(next,out,cave)) {
                        // 先沿同层绕过一格转角，再尝试升降一格，拐点必须有原岩相接
                        if (vein.size()>14) break;
                        BlockPos joint=null;
                        for (var step:List.of(back,out,Direction.DOWN,Direction.UP)) {
                            var end=next.relative(step);
                            if (!face(end,out,cave)) continue;
                            var bridge=step==back || step==Direction.DOWN?tail.relative(step):next;
                            if (!layer(bridge)) continue;
                            joint=bridge;
                            next=end;
                            break;
                        }
                        if (joint==null) break;
                        vein.add(joint);
                    }
                    front.add(next);
                    vein.add(next);
                    tail=next;
                }
            }
            if (front.size()<4) return false;
            for (var q:front) {
                var inner=q.relative(back);
                if (vein.size()<16 && layer(inner)) vein.add(inner);
            }
            if (vein.size()<6) return false;
            for (var q:vein) put(q,"banded_ore");
            return true;
        }

        void bands() {
            var r=random("banded_ore");
            int roll=r.nextInt(8);
            if (roll>3) return;
            int start=r.nextInt(256);
            // 以剔除浮雪和树冠的实地高差选崖，找不到外露带再探天柱山洞壁
            for (boolean cave:new boolean[]{false,true}) for (int k=0;k<256;k++) {
                int i=(start+97*k)&255;
                var p=bed[i];
                if (occupied[i] || depth[i]>0 || (cave || roll>=2) && !w.getBiome(p).is(SkyPillar.MOUNTAIN)) continue;
                for (var out:Direction.Plane.HORIZONTAL) {
                    int floor=p.getY();
                    if (cave) floor=Math.max(w.getSeaLevel(),p.getY()-64);
                    else for (int d=1;d<=3;d++) {
                        var q=p.relative(out,d);
                        if (!inside(q) || depth[index(q)]>0) break;
                        floor=Math.min(floor,bed[index(q)].getY());
                    }
                    if (p.getY()-floor<3) continue;
                    for (int y=p.getY();y>floor;y--) {
                        var q=p.atY(y);
                        if (face(q,out,cave) && ribbon(q,out,cave,r)) return;
                    }
                }
            }
        }
    }
}
