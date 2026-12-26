package cn.miststar;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.feature.*;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

final class LandmarkFeature extends Feature<NoneFeatureConfiguration> {
    private final Landmark early;
    LandmarkFeature(Landmark early) {
        super(NoneFeatureConfiguration.CODEC);
        this.early=early;
    }

    // 与聚落的偶数网格错开，行列分别抖动，所有负坐标使用同一种取模方式
    static boolean candidate(long seed,ChunkPos c,Landmark site) {
        if (site==Landmark.WALK) return true;
        if ((c.x & c.z & 1)==0) return false;
        int x=c.x>>1, z=c.z>>1, n=site.step;
        long key=RandomSupport.mixStafford13(seed^site.name().hashCode()^ChunkPos.asLong(Math.floorDiv(x,n),Math.floorDiv(z,n)));
        return Math.floorMod(x,n)==Math.floorMod(key,n) && Math.floorMod(z,n)==Math.floorMod(key>>32,n);
    }

    static boolean reserved(WorldGenLevel w,ChunkPos c) {
        if ((c.x & c.z & 1)==0) return false;
        long seed=w.getSeed();
        for (int dx:new int[]{-1,1}) for (int dz:new int[]{-1,1}) {
            var adjacent=new ChunkPos(c.x+dx,c.z+dz);
            for (var settlement:Settlement.values())
                if (SettlementFeature.candidate(seed,adjacent,settlement) && habitat(w,adjacent,settlement)) return true;
        }
        return false;
    }

    private static boolean habitat(WorldGenLevel w,ChunkPos c,Settlement settlement) {
        // 与群系罗盘同取 Y=192 的地表气候，向外多查一圈覆盖群系边缘的偏移采样
        int x=c.x*4,z=c.z*4;
        for (int i=x-1;i<=x+4;i++) for (int j=z-1;j<=z+4;j++)
            if (settlement.accepts(region(w.getUncachedNoiseBiome(i,48,j)))) return true;
        return false;
    }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var w=context.level();
        if (!Starplate.onStar(w.getLevel())) return false;
        var c=new ChunkPos(context.origin());
        long seed=w.getSeed();
        var mid=c.getBlockAt(8,w.getSeaLevel(),8);
        String biome=region(w,mid.atY(surface(w,mid)));
        for (var site:Landmark.values()) {
            if ((site==Landmark.TIDE || site==Landmark.HIGHLAND ? site : null)!=early) continue;
            if (!site.biome.equals(biome) || !candidate(seed,c,site) || reserved(w,c)) continue;
            long variant=RandomSupport.mixStafford13(seed^c.toLong()^site.name().hashCode());
            var plan=site.design(variant);
            int first=(int)variant&3;
            if (site==Landmark.STREAM && !shoreline(w,mid)) continue;
            var offsets=switch(site) {
                case WALK -> PATH;
                case HIGHLAND,STREAM -> SLOPE;
                default -> SEARCH;
            };
            for (var offset:offsets) for (int i=0;i<4;i++) {
                var rotation=Rotation.values()[(i+first)&3];
                var center=mid.offset(offset);
                var plot=new Plot(w,center,rotation,site);
                if (plot.suitable() && plot.build(plan,variant)) return true;
            }
        }
        return false;
    }

    private static final List<BlockPos> SEARCH=List.of(BlockPos.ZERO,new BlockPos(-4,0,-4),new BlockPos(3,0,3),
            new BlockPos(-4,0,3),new BlockPos(3,0,-4),new BlockPos(-4,0,0),new BlockPos(3,0,0),
            new BlockPos(0,0,-4),new BlockPos(0,0,3));
    private static final List<BlockPos> PATH=List.of(BlockPos.ZERO,new BlockPos(-2,0,-2),new BlockPos(1,0,1),
            new BlockPos(-2,0,1),new BlockPos(1,0,-2));
    private static final List<BlockPos> SLOPE=BlockPos.betweenClosedStream(-4,0,-4,3,0,3).map(BlockPos::immutable).toList();

    private static boolean shoreline(WorldGenLevel w,BlockPos middle) {
        for (var p:BlockPos.betweenClosed(middle.offset(-8,-1,-8),middle.offset(7,-1,7)))
            if (w.getBlockState(p).is(Blocks.WATER)) return true;
        return false;
    }

    private static String region(WorldGenLevel w,BlockPos p) {
        return region(Grove.biomeAt(w,p));
    }

    private static String region(Holder<Biome> biome) {
        return biome.unwrapKey().map(key->key.location())
                .filter(id->id.getNamespace().equals("miststar")).map(id->id.getPath()).orElse("");
    }

    static int surface(WorldGenLevel w,BlockPos p) {
        var type=w instanceof WorldGenRegion ? Heightmap.Types.OCEAN_FLOOR_WG : Heightmap.Types.OCEAN_FLOOR;
        var q=p.atY(w.getHeight(type,p.getX(),p.getZ())-1);
        while (q.getY()>w.getMinBuildHeight()) {
            var s=w.getBlockState(q);
            if (!s.is(BlockTags.LEAVES) && !s.is(Blocks.SNOW) && !s.isAir()
                    && !(s.getBlock() instanceof ValleyCrystal) && !(s.getBlock() instanceof Starplate)) break;
            q=q.below();
        }
        return q.getY();
    }

    private static boolean earth(BlockState s) {
        return s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.DIRT) || s.is(Blocks.CLAY)
                || s.is(Blocks.SAND) || s.is(Blocks.SANDSTONE) || s.is(Blocks.GRAVEL)
                || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.ICE) || s.is(Blocks.PACKED_ICE)
                || s.is(Blocks.CALCITE) || s.is(Blocks.BASALT) || s.is(Blocks.SMOOTH_BASALT)
                || s.is(Blocks.BLACKSTONE) || s.is(Blocks.TUFF) || s.is(Shore.block(FissureMoss.WILD))
                || s.is(BlockTags.COAL_ORES) || s.is(BlockTags.IRON_ORES) || s.is(BlockTags.COPPER_ORES)
                || MineralFeature.ore(s);
    }

    static final class Plot {
        final WorldGenLevel w;
        final BlockPos origin;
        final Rotation rot;
        final Landmark site;

        Plot(WorldGenLevel w,BlockPos center,Rotation rot,Landmark site) {
            this.w=w;
            this.rot=rot;
            this.site=site;
            int y=switch (site) {
                case JADE -> surface(w,center.offset(new BlockPos(0,0,10).rotate(rot)));
                case STREAM -> w.getSeaLevel()-1;
                default -> surface(w,center);
            };
            origin=center.atY(y);
        }

        BlockPos at(int x,int y,int z) { return origin.offset(new BlockPos(x,y,z).rotate(rot)); }
        private int rise(int x,int z) { return surface(w,at(x,0,z))-origin.getY(); }
        private boolean water(int x,int z) {
            var p=at(x,0,z);
            return w.getBlockState(p).is(Blocks.WATER) && w.getFluidState(p).isSource();
        }

        boolean suitable() {
            int y=origin.getY();
            if (y<w.getMinBuildHeight()+10 || y>w.getMaxBuildHeight()-15 || !site.biome.equals(region(w,origin))) return false;
            if (site!=Landmark.TIDE && w.isWaterAt(origin.above())) return false;
            if (site!=Landmark.WALK && !earth(w.getBlockState(origin))) return false;
            return switch (site) {
                case LODGE -> Math.abs(rise(0,8))<=1;
                case DOME -> y>=w.getSeaLevel()+3 && Math.abs(rise(0,8))<=1 && cool();
                case TIDE -> y<=w.getSeaLevel()-14 && w.isWaterAt(origin.above(8));
                case HIGHLAND -> y>=w.getSeaLevel()+12 && rise(0,-4)>=-1 && rise(0,10)<=-1 && rise(0,10)>=-5;
                case SHELTER -> Math.abs(rise(0,6))<=1 && rise(0,-6)>=2 && Math.max(rise(-2,-5),rise(2,-5))>=1
                        && rise(-2,-2)<=6;
                case JADE -> y>=110 && Math.abs(rise(0,11))<=1 && Math.abs(rise(1,10))<=2
                        && rise(0,5)>=3 && rise(-4,4)>=4 && rise(0,0)>=5
                        && rise(0,-6)>=7 && rise(-4,-5)>=6 && rise(4,-5)>=6;
                case STREAM -> (water(1,4) || water(2,4)) && rise(0,-5)>=0 && rise(0,-5)<=2
                        && !w.isWaterAt(at(0,0,-5)) && rise(0,0)>=0 && rise(0,0)<=2;
                case ARCHIVE -> w.getBlockState(origin).is(Blocks.SAND) && buried();
                case VOTIVE -> Math.abs(rise(0,4))<=1 && grove();
                case WALK -> y>=55 && y<=80 && overhead();
            };
        }

        private boolean cool() {
            for (var q:BlockPos.betweenClosed(origin.offset(-7,-1,-7),origin.offset(7,2,9)))
                if (w.getBlockState(q).is(Blocks.LAVA)) return false;
            return true;
        }

        private boolean grove() {
            var moon=Shore.block(Grove.MOON+"_log");
            for (var q:BlockPos.betweenClosed(origin.offset(-12,-1,-12),origin.offset(12,4,12)))
                if (w.getBlockState(q).is(moon) && w.getBlockState(q.above()).is(moon)) return true;
            return false;
        }

        private boolean overhead() {
            for (var q:BlockPos.betweenClosed(origin.offset(-2,4,-5),origin.offset(2,32,5))) {
                var s=w.getBlockState(q);
                if (s.getBlock() instanceof ValleyCrystal && s.getValue(ValleyCrystal.NATURAL)
                        && s.getValue(ValleyCrystal.FACING).getAxis().isHorizontal()) return true;
            }
            return false;
        }

        private boolean buried() {
            for (int x=-7;x<=7;x++) for (int z=-8;z<=9;z++) {
                int h=rise(x,z);
                if (h< -1 || h>2) return false;
                for (int dy=-7;dy<=h;dy++) if (!earth(w.getBlockState(at(x,dy,z)))) return false;
            }
            return true;
        }

        private boolean allowed(BlockPos p) {
            var s=w.getBlockState(p);
            if (s.hasBlockEntity() || s.is(BlockTags.LOGS)) return false;
            if (s.is(Blocks.WATER)) return site==Landmark.TIDE || site==Landmark.STREAM && p.getY()<=origin.getY();
            if (site==Landmark.TIDE && (s.getBlock() instanceof KelpBlock || s.getBlock() instanceof KelpPlantBlock
                    || s.getBlock() instanceof SeafloorVelvet)) return true;
            if (site==Landmark.TIDE && s.isAir()) return false;
            if (site==Landmark.WALK && TianmingValley.supportsCrystal(w,p)) return false;
            return earth(s) || s.isAir() || s.is(Blocks.SNOW) || s.is(BlockTags.LEAVES) || s.getBlock() instanceof NativeMeadow.Grass
                    || s.getBlock() instanceof Frontier.DuneGrass || s.getBlock() instanceof TallGrass
                    || s.is(Blocks.SHORT_GRASS) || s.is(Blocks.TALL_GRASS);
        }

        // 晶柱和星盘附着的原生表面留作缺口，只在相连的可走岩地上嵌砖
        private boolean paving(LandmarkPlan plan,Map<BlockPos,BlockState> changes) {
            for (var q:plan.piers.keySet()) if (w.getBlockState(origin.offset(q.rotate(rot))).hasBlockEntity()) return false;
            int rows=0, consecutive=0, longest=0;
            for (int z=-6;z<=6;z++) {
                boolean laid=false;
                for (int x=-2;x<=2;x++) {
                    var tile=plan.blocks.get(new BlockPos(x,0,z));
                    if (tile==null) continue;
                    int h=rise(x,z);
                    if (Math.abs(h)>1) continue;
                    var p=at(x,h,z);
                    if (!earth(w.getBlockState(p)) || !w.isEmptyBlock(p.above()) || !w.isEmptyBlock(p.above(2))
                            || !site.biome.equals(region(w,p)) || !allowed(p)) continue;
                    changes.put(p,tile);
                    laid=true;
                }
                if (laid) { rows++; longest=Math.max(longest,++consecutive); }
                else consecutive=0;
            }
            return rows>=8 && longest>=6;
        }

        // 只压实实际承重柱，保留洞外坡面和水下地形
        private boolean foundations(LandmarkPlan plan,Map<BlockPos,BlockState> changes) {
            for (var pier:plan.piers.values()) {
                var pos=origin.offset(pier.top().rotate(rot));
                int height=surface(w,pos)-pos.getY();
                if (site!=Landmark.JADE && site!=Landmark.SHELTER && height>(site==Landmark.TIDE?5:3)) return false;
                for (int i=1;i<=5;i++) {
                    var q=pos.below(i);
                    if (earth(w.getBlockState(q))) break;
                    if (i==5 || !allowed(q)) return false;
                    changes.put(q,pier.fill().defaultBlockState());
                }
            }
            return true;
        }

        private boolean structure(LandmarkPlan plan,Map<BlockPos,BlockState> changes) {
            if (!foundations(plan,changes)) return false;
            var columns=new HashSet<BlockPos>();
            for (var entry:plan.blocks.entrySet()) {
                var pos=origin.offset(entry.getKey().rotate(rot));
                if (!allowed(pos)) return false;
                var column=pos.atY(origin.getY());
                if (columns.add(column)) {
                    String habitat=region(w,column);
                    if (!site.biome.equals(habitat) && !(site==Landmark.STREAM && habitat.equals("river"))) return false;
                    if (site==Landmark.TIDE && !w.isWaterAt(column.above(8))) return false;
                }
                changes.put(pos,entry.getValue().rotate(rot));
            }
            if (site==Landmark.TIDE) {
                // 避免截去茎部后留下悬浮的藻尖
                for (var column:columns) {
                    for (int h=1;h<=w.getSeaLevel()-origin.getY();h++) {
                        var q=column.above(h);
                        var b=w.getBlockState(q).getBlock();
                        if ((b instanceof KelpBlock || b instanceof KelpPlantBlock) && changes.containsKey(q.below()))
                            changes.putIfAbsent(q,Blocks.WATER.defaultBlockState());
                    }
                }
            }
            return true;
        }

        boolean build(LandmarkPlan plan,long seed) {
            var changes=new LinkedHashMap<BlockPos,BlockState>();
            if (!(site==Landmark.WALK ? paving(plan,changes) : structure(plan,changes))) return false;
            int reach=0;
            for(var pos:changes.keySet()) reach=Math.max(reach,Math.abs(pos.getX()-origin.getX())+Math.abs(pos.getZ()-origin.getZ()));
            if (CityFringe.overlaps(w,origin,reach)) return false;
            // 先检查整个写入窗口，旋转或跨区块不能留下半座遗址
            for (var pos:changes.keySet()) if (!w.ensureCanWrite(pos)) return false;
            for (var entry:changes.entrySet()) {
                var pos=entry.getKey();
                var state=entry.getValue();
                if (w.getBlockState(pos)==state) continue;
                w.setBlock(pos,state,2);
                if (state.getBlock() instanceof DishBloom || state.getBlock() instanceof DishBasin)
                    w.scheduleTick(pos,state.getBlock(),DishBloom.INTERVAL);
            }
            plan.rewards(this,changes,seed);
            LandmarkLife.populate(this,seed);
            CityDiscoveries.mark(w,origin,site,null);
            return true;
        }
    }
}
