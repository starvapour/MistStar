package cn.miststar;

import java.util.ArrayList;
import java.util.Comparator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.neoforged.neoforge.common.Tags;

final class PetroleumFeature extends Feature<NoneFeatureConfiguration> {
    private static final int CELL=12;
    private static final Direction[] SIDES=Direction.values();

    PetroleumFeature() { super(NoneFeatureConfiguration.CODEC); }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var w=context.level();
        if (!Starplate.onStar(w.getLevel())) return false;
        var chunk=new ChunkPos(context.origin());
        var mid=chunk.getBlockAt(8,192,8);
        if (CityGrid.lookup(w.getLevel().getChunkSource().randomState()).at(mid.getX(),mid.getZ())!=null) return false;
        var r=context.random();
        boolean placed=reservoir(w,chunk);
        var climate=w.getBiome(mid);
        if (climate.is(SaltFlat.DESERT) && r.nextInt(5)==0) placed|=sand(w,chunk,r);
        if (climate.is(DragonVolcano.BIOME) && r.nextInt(5)==0) placed|=spring(w,chunk,r);
        return placed;
    }

    private static Heightmap.Types floor(WorldGenLevel w) {
        return w instanceof WorldGenRegion ? Heightmap.Types.OCEAN_FLOOR_WG : Heightmap.Types.OCEAN_FLOOR;
    }

    private static Heightmap.Types surface(WorldGenLevel w) {
        return w instanceof WorldGenRegion ? Heightmap.Types.WORLD_SURFACE_WG : Heightmap.Types.WORLD_SURFACE;
    }

    // 同一片油田各区块共享中心与走向，只改动本区块内的原岩
    static BlockPos oilCenter(long seed,ChunkPos chunk) {
        int x=Math.floorDiv(chunk.x,CELL), z=Math.floorDiv(chunk.z,CELL);
        long key=RandomSupport.mixStafford13(seed^ChunkPos.asLong(x,z)^0xd253b5b173e37213L);
        int span=CELL*16-48;
        return new BlockPos(x*CELL*16+24+Math.floorMod(key,span),-34+Math.floorMod(key>>>48,51),
                z*CELL*16+24+Math.floorMod(key>>>24,span));
    }

    private static boolean reservoir(WorldGenLevel w,ChunkPos chunk) {
        var center=oilCenter(w.getSeed(),chunk);
        if (Math.abs(center.getX()-chunk.getMiddleBlockX())>31 || Math.abs(center.getZ()-chunk.getMiddleBlockZ())>31)
            return false;
        // 用噪声直接取得中心柱气候，不读取远处区块
        var climate=w.getUncachedNoiseBiome(center.getX()>>2,48,center.getZ()>>2);
        boolean rich=switch (climate.unwrapKey().orElseThrow().location().getPath()) {
            case "gulong_rainforest","qiumo_desert","abyss" -> true;
            default -> false;
        };
        var random=RandomSource.create(RandomSupport.mixStafford13(w.getSeed()^center.asLong()));
        if (random.nextFloat()>=(rich?.95f:.55f)) return false;
        double angle=random.nextDouble()*Math.PI;
        double a=Math.cos(angle), b=Math.sin(angle);
        int major=13+random.nextInt(5)+(rich?3:0), minor=8+random.nextInt(4)+(rich?2:0);
        double thickness=2+random.nextDouble()+(rich?.5:0);
        // 整片油藏共用同一次伴生判定，不改变油藏的走向、轮廓和厚度
        boolean gas=random.nextFloat()<(rich?.7f:.4f);
        var oil=MineralFluids.OIL.block.get();
        boolean placed=false;
        for (int x=chunk.getMinBlockX();x<=chunk.getMaxBlockX();x++)
            for (int z=chunk.getMinBlockZ();z<=chunk.getMaxBlockZ();z++) {
                int dx=x-center.getX(), dz=z-center.getZ();
                double u=dx*a+dz*b, v=dz*a-dx*b+1.8*Math.sin(u*.32);
                double h=1-u*u/(major*major)-v*v/(minor*minor)+.085*Math.sin(.72*v+.37*u);
                if (h<=0) continue;
                double half=thickness*Math.sqrt(h), y0=center.getY()+.11*u+.6*Math.sin(.36*v);
                int ceiling=w.getHeight(floor(w),x,z)-8;
                int top=Math.min((int)Math.floor(y0+half),ceiling);
                boolean capped=false;
                for (int y=(int)Math.ceil(y0-half);y<=top;y++) {
                    var p=new BlockPos(x,y,z);
                    var host=w.getBlockState(p);
                    if (host.is(BlockTags.BASE_STONE_OVERWORLD) && !host.is(Tags.Blocks.ORES)
                            && !host.hasBlockEntity() && host.getFluidState().isEmpty() && sealed(w,p,oil,true)
                            && w.setBlock(p,oil.defaultBlockState(),2)) {
                        placed=true;
                        capped=y==top;
                    }
                }
                if (!gas || h<.2 || !capped) continue;
                // 含气孔隙只生成于已有油柱顶上，遇到洞室、矿脉或浅层封盖便提前收束
                int roof=Math.min(Math.min(ceiling,center.getY()+7),top+Math.min(3,1+(int)(h*2.5)));
                for (int y=top+1;y<=roof;y++) {
                    var p=new BlockPos(x,y,z);
                    var host=w.getBlockState(p);
                    if (!host.is(BlockTags.BASE_STONE_OVERWORLD) || host.is(Tags.Blocks.ORES)
                            || host.hasBlockEntity() || !host.getFluidState().isEmpty() || !sealed(w,p,oil,true)) break;
                    w.setBlock(p,Oilfield.GAS.get().defaultBlockState(),2);
                }
            }
        return placed;
    }

    // 逐格让出洞壁和水层的外壳，不用一处空洞否决整片油田
    private static boolean sealed(WorldGenLevel w,BlockPos p,Block liquid,boolean roof) {
        for (var d:SIDES) {
            if (!roof && d==Direction.UP) continue;
            var q=p.relative(d);
            var s=w.getBlockState(q);
            if (s.is(liquid)) continue;
            if (!s.isSolidRender(w,q) || !s.getFluidState().isEmpty() || s.hasBlockEntity()) return false;
        }
        return true;
    }

    // 砂面和岸外一圈都须是裸沙，整片避开水、植被、盐晶和已有建筑
    private static boolean dryBank(WorldGenLevel w,BlockPos p) {
        if (!w.isEmptyBlock(p.above()) || !w.getBiome(p).is(SaltFlat.DESERT)) return false;
        for (var q:BlockPos.betweenClosed(p.offset(-1,0,-1),p.offset(1,0,1))) {
            int rise=w.getHeight(surface(w),q.getX(),q.getZ())-q.getY()-1;
            if (rise<0 || rise>1 || !w.getBlockState(q).is(Blocks.SAND)
                    || rise==1 && !w.getBlockState(q.above()).is(Blocks.SAND)
                    || !w.getBlockState(q.below()).is(Blocks.SAND)) return false;
        }
        return true;
    }

    private static boolean pond(WorldGenLevel w,BlockPos center,Block ore,RandomSource r) {
        if (!dryBank(w,center)) return false;
        var pool=new ArrayList<BlockPos>();
        var bank=new ArrayList<BlockPos>();
        pool.add(center);
        double angle=r.nextDouble()*Math.PI, a=Math.cos(angle), b=Math.sin(angle);
        double major=2.6+r.nextDouble(), minor=1.5+r.nextDouble();
        // 从渗油点沿等高沙面连成弯曲浅塘，只保留与池水面接的岸格
        for (int i=0;i<pool.size();i++) for (var d:Direction.Plane.HORIZONTAL) {
            var q=pool.get(i).relative(d);
            if (pool.contains(q) || bank.contains(q) || !dryBank(w,q)) continue;
            int x=q.getX()-center.getX(), z=q.getZ()-center.getZ();
            double u=x*a+z*b, v=z*a-x*b+.6*Math.sin(u*1.2);
            if (Math.abs(x)<=3 && Math.abs(z)<=3 && u*u/(major*major)+v*v/(minor*minor)<.85+.35*r.nextDouble())
                pool.add(q);
            else bank.add(q);
        }
        if (pool.size()<6 || bank.size()<2 || !sandBed(w,center.below(2),ore,r)) return false;
        // 露头集中在池边一段，不给整个岸线镶边
        var edge=bank.get(r.nextInt(bank.size()));
        bank.sort(Comparator.comparingInt(edge::distManhattan));
        int count=Math.min(bank.size(),2+r.nextInt(5));
        for (int i=0;i<count;i++) w.setBlock(bank.get(i),ore.defaultBlockState(),2);
        for (var p:pool) w.setBlock(p,MineralFluids.OIL.block.get().defaultBlockState(),2);
        return true;
    }

    private static boolean sand(WorldGenLevel w,ChunkPos chunk,RandomSource r) {
        // 地下藏书厅在更晚的阶段施工，先留出入口和相邻地基
        for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++)
            if (LandmarkFeature.candidate(w.getSeed(),new ChunkPos(chunk.x+x,chunk.z+z),Landmark.ARCHIVE)) return false;
        var ore=Minerals.block("oil_sand");
        if (r.nextInt(3)==0) for (int i=0;i<12;i++) {
            var anchor=chunk.getBlockAt(5+r.nextInt(6),0,5+r.nextInt(6));
            var center=w.getHeightmapPos(surface(w),anchor).below();
            if (w.getBlockState(center.below(2)).is(Blocks.SAND) && pond(w,center,ore,r)) return true;
        }
        for (int i=0;i<6;i++) {
            var anchor=chunk.getBlockAt(3+r.nextInt(10),0,3+r.nextInt(10));
            if (sandBed(w,w.getHeightmapPos(floor(w),anchor).below(3),ore,r)) return true;
        }
        return false;
    }

    // 囚漠常见三层沙，油砂在靠近砂岩的一层横向延伸
    private static boolean sandBed(WorldGenLevel w,BlockPos core,Block ore,RandomSource r) {
        if (!w.getBlockState(core).is(Blocks.SAND)) return false;
        boolean placed=false;
        for (int x=-2;x<=2;x++) for (int z=-2;z<=2;z++) {
            if (x*x+z*z>2+r.nextInt(4)) continue;
            var p=core.offset(x,0,z);
            if (!w.getBlockState(p).is(Blocks.SAND) || !w.getBlockState(p.above()).is(Blocks.SAND)
                    || !w.getBlockState(p.above(2)).is(Blocks.SAND) || !w.getBiome(p).is(SaltFlat.DESERT)
                    || !sealed(w,p,ore,true)) continue;
            placed|=w.setBlock(p,ore.defaultBlockState(),2);
        }
        return placed;
    }

    private static boolean hotRock(BlockState state) {
        return Firegod.ash(state) || state.is(Blocks.BLACKSTONE);
    }

    private static boolean spring(WorldGenLevel w,ChunkPos chunk,RandomSource r) {
        var sulfur=MineralFluids.SULFUR.block.get();
        for (int i=0;i<12;i++) {
            var anchor=chunk.getBlockAt(4+r.nextInt(8),0,4+r.nextInt(8));
            var core=w.getHeightmapPos(surface(w),anchor).below();
            if (core.getY()<70 || !hotRock(w.getBlockState(core)) || GeoDensity.crater(w,core)) continue;
            // 从泉眼沿同一岩面扩开，遇到硫草、岩浆或断崖时收口
            var pool=new ArrayList<BlockPos>();
            int size=4+r.nextInt(6);
            for (int attempt=0;attempt<32 && pool.size()<size;attempt++) {
                var p=pool.isEmpty()?core:pool.get(r.nextInt(pool.size())).relative(Direction.Plane.HORIZONTAL.getRandomDirection(r));
                if (pool.contains(p) || p.distManhattan(core)>3 || !hotRock(w.getBlockState(p))
                        || !w.isEmptyBlock(p.above()) || !w.getBiome(p).is(DragonVolcano.BIOME)
                        || !sealed(w,p,sulfur,false)) {
                    if (pool.isEmpty()) break;
                    continue;
                }
                pool.add(p);
            }
            if (pool.size()<2) continue;
            for (var p:pool) w.setBlock(p,sulfur.defaultBlockState(),2);
            return true;
        }
        return false;
    }
}
