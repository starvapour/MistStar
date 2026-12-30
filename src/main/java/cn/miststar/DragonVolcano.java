package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.*;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

final class DragonVolcano extends Feature<NoneFeatureConfiguration> {
    static final String ID="dragon_volcano";
    static final ResourceLocation BIOME=ResourceLocation.parse("miststar:"+ID);
    DragonVolcano() { super(NoneFeatureConfiguration.CODEC); }

    private static BlockPos floor(WorldGenLevel w,BlockPos p) {
        return w.getHeightmapPos(Heightmap.Types.WORLD_SURFACE_WG,p).below();
    }

    private static boolean rock(BlockState s) {
        return Firegod.ash(s) || s.is(Blocks.BLACKSTONE) || s.is(Blocks.STONE) || s.is(Blocks.COARSE_DIRT);
    }

    static final int SURFACE=121;
    private record Cone(int x,int z) {}
    private static final Cone[] CONES={new Cone(-5350,-3560),new Cone(-2600,-6640),new Cone(-1600,5330)};

    // 与 Geography 的火山内圈使用相同的距离计算顺序，边界仍归坑底
    static boolean inside(GeoDensity.MapPoint point) {
        for (var cone:CONES) {
            double dx=point.x()-cone.x,dz=point.z()-cone.z;
            if (Math.sqrt(dx*dx+dz*dz)/Geography.SCALE<=20) return true;
        }
        return false;
    }

    // 同一地理周期中至少各有一座大湖和小池火山，跨区块不重新抽签
    static boolean large(long seed,int index) {
        long mix=seed^(seed>>>31);
        int small=Math.floorMod(mix,CONES.length);
        return small!=index && ((mix&4)==0 || index==(small+1)%CONES.length);
    }

    static int depth(long seed,double x,double z) {
        for (int i=0;i<CONES.length;i++) {
            double dx=(x-CONES[i].x())/Geography.SCALE,dz=(z-CONES[i].z())/Geography.SCALE;
            if (Math.abs(dx)>20 || Math.abs(dz)>20) continue;
            double angle=((seed>>>8)&255)*Math.PI/128+i*2.1;
            double u=dx*Math.cos(angle)+dz*Math.sin(angle),v=dz*Math.cos(angle)-dx*Math.sin(angle);
            if (large(seed,i)) {
                double inlet=1.2*Math.sin(.41*u+.13*v)+.9*Math.cos(.27*v-.12*u);
                double bank=17+inlet-Math.hypot(u,.99*v);
                return bank<=0?0:bank<2?1:bank<5?2:3;
            }
            // 中央热眼和四个偏心小池，彼此留出岩脊
            if (u*u+v*v<10 || Math.hypot(u-9,v+3)<2.6 || Math.hypot(u+6,v-8)<2.4
                    || Math.hypot(u+11,v+5)<2.2 || Math.hypot(u-5,v-12)<2.1) return 1;
        }
        return 0;
    }

    private static void seal(WorldGenLevel w,BlockPos p) {
        var s=w.getBlockState(p);
        if (!s.is(Blocks.LAVA) && (!s.isSolidRender(w,p) || !s.getFluidState().isEmpty()))
            w.setBlock(p,Blocks.SMOOTH_BASALT.defaultBlockState(),2);
    }

    // 每个区块只负责自己的熔岩列，先封底和四壁，邻块未装饰时也不会留下流出口
    private static boolean crater(WorldGenLevel w,BlockPos corner) {
        boolean placed=false;
        var fields=CityGrid.lookup(w.getLevel().getChunkSource().randomState());
        for (int x=0;x<16;x++) for (int z=0;z<16;z++) {
            var p=corner.offset(x,SURFACE,z);
            var geo=GeoDensity.project(fields,p);
            if (!inside(geo) || !w.getBiome(p).is(BIOME)) continue;
            int depth=depth(w.getSeed(),geo.x(),geo.z());
            if (depth==0) continue;
            w.setBlock(p.below(depth),Blocks.SMOOTH_BASALT.defaultBlockState(),2);
            for (int y=0;y<depth;y++) for (var d:Direction.Plane.HORIZONTAL) seal(w,p.below(y).relative(d));
            int top=floor(w,p).getY();
            for (int y=top;y>SURFACE;y--) w.setBlock(p.atY(y),Blocks.AIR.defaultBlockState(),2);
            for (int y=depth-1;y>=0;y--) w.setBlock(p.below(y),Blocks.LAVA.defaultBlockState(),2);
            placed=true;
        }
        return placed;
    }

    private static boolean grove(WorldGenLevel w,BlockPos corner,RandomSource r) {
        if (r.nextInt(7)!=0) return false;
        for (int i=0;i<7;i++) {
            var p=floor(w,corner.offset(r.nextInt(16),0,r.nextInt(16)));
            if (p.getY()<68 || p.getY()>101 || !Firegod.ash(w.getBlockState(p)) || !w.getBiome(p).is(BIOME)) continue;
            if (BlockPos.findClosestMatch(p,7,4,q->w.getFluidState(q).is(FluidTags.LAVA)).isPresent()) continue;
            if (Firegod.grow(w,p.above(),r.nextInt(3),r.nextInt(4),true)) return true;
        }
        return false;
    }

    private static boolean grass(WorldGenLevel w,BlockPos corner,RandomSource r) {
        var sulfur=Shore.block("volcanic_sulfur_grass").defaultBlockState();
        boolean placed=false;
        for (int i=0;i<5;i++) {
            var root=corner.offset(2+r.nextInt(12),0,2+r.nextInt(12));
            var p=floor(w,root);
            if (p.getY()<63 || p.getY()>108 || !rock(w.getBlockState(p)) || p.getY()>80 && r.nextBoolean()) continue;
            var d=Direction.Plane.HORIZONTAL.getRandomDirection(r);
            if (floor(w,p.relative(d)).getY()==p.getY() && !Firegod.ash(w.getBlockState(p))) continue;
            for (int j=0;j<3;j++) {
                var q=j==0?p:floor(w,p.offset(r.nextInt(5)-2,0,r.nextInt(5)-2));
                var above=q.above();
                if (Math.abs(q.getY()-p.getY())>1 || !rock(w.getBlockState(q)) || q.getY()<63 || q.getY()>108
                        || !w.getBiome(above).is(BIOME) || !sulfur.canSurvive(w,above)) continue;
                placed|=w.setBlock(above,sulfur,2);
            }
        }
        return placed;
    }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var w=context.level();
        var r=context.random();
        var corner=new ChunkPos(context.origin()).getWorldPosition();
        boolean placed=crater(w,corner);
        placed|=grove(w,corner,r);
        placed|=grass(w,corner,r);
        return placed;
    }
}
