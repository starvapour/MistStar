package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.Heightmap;

final class TianmingValley {
    static final ResourceLocation ID=ResourceLocation.fromNamespaceAndPath("miststar",Starplate.VALLEY);
    private static final String[] VEINS={"frost","azure","azure","iris","iris","rose","amber","jade"};

    private static boolean rock(WorldGenLevel w,BlockPos p) {
        var b=w.getBlockState(p);
        return b.is(BlockTags.BASE_STONE_OVERWORLD) || b.is(Blocks.SMOOTH_BASALT) || b.is(Blocks.CALCITE);
    }

    // 只装饰本区块暴露的岩面，谷底和水道由连续地形场生成
    static boolean place(WorldGenLevel w,BlockPos origin,RandomSource r) {
        var corner=new ChunkPos(origin).getWorldPosition();
        boolean placed=false;
        for (int x=0;x<16;x++) for (int z=0;z<16;z++) {
            var floor=w.getHeightmapPos(Heightmap.Types.OCEAN_FLOOR_WG,corner.offset(x,0,z)).below();
            if (floor.getY()<55 || !w.getBiome(floor).is(ID) || !rock(w,floor) || supportsCrystal(w,floor)) continue;
            var above=floor.above();
            if (floor.getY()<=77 && w.isEmptyBlock(above) && r.nextInt(43)==0) {
                cluster(w,above,Direction.UP,r);
            } else if (w.isEmptyBlock(above) && r.nextInt(9)==0) {
                w.setBlock(floor,Shore.block(FissureMoss.WILD).defaultBlockState(),2);
            } else {
                if (r.nextInt(7)==0) w.setBlock(floor,Blocks.AMETHYST_BLOCK.defaultBlockState(),2);
                if (r.nextInt(w.isWaterAt(above)?9:4)==0) seed(w,above,Direction.UP,r);
            }
            placed=true;
            if (floor.getY()<67) continue;
            // 以相邻露空面判定崖壁朝向，沿谷折线向内伸出长晶柱
            for (var face:Direction.Plane.HORIZONTAL) {
                var edge=floor.relative(face);
                if (!w.isEmptyBlock(edge)) continue;
                for (int n=0;n<16;n++) {
                    var p=edge.below(n);
                    if (p.getY()<64 || !w.isEmptyBlock(p)) break;
                    if (!rock(w,p.relative(face.getOpposite()))) continue;
                    if (p.getY()>=74 && r.nextInt(39)==0) cluster(w,p,face,r);
                    else if (r.nextInt(3)==0) seed(w,p,face,r);
                }
            }
        }
        return placed;
    }

    static boolean supportsCrystal(BlockGetter w,BlockPos p) {
        for (var face:Direction.values()) {
            if (face==Direction.DOWN) continue;
            var s=w.getBlockState(p.relative(face));
            if (s.getBlock() instanceof ValleyCrystal && s.getValue(ValleyCrystal.NATURAL)
                    && s.getValue(ValleyCrystal.FACING)==face) return true;
        }
        return false;
    }

    private static void seed(WorldGenLevel w,BlockPos p,Direction face,RandomSource r) {
        if (!w.getBiome(p).is(ID)) return;
        var leaf=Starplate.leaf(w,p,face,1+r.nextInt(3));
        if (leaf!=null) w.setBlock(p,leaf,2);
    }

    // 同一矿脉沿主晶两侧形成高低错落的伴晶
    private static void cluster(WorldGenLevel w,BlockPos start,Direction face,RandomSource r) {
        boolean vertical=face==Direction.UP;
        var palette=r.nextBoolean()?VEINS:ValleyCrystal.COLORS;
        var color=palette[r.nextInt(palette.length)];
        int form=r.nextInt(4);
        int length=vertical?5+r.nextInt(7):10;
        if (!spire(w,start,face,form==1?length-3:length,color,form)) return;
        var side=vertical?Direction.Plane.HORIZONTAL.getRandomDirection(r):face.getClockWise();
        for (int i=0;i<3;i++) {
            var cross=i==0?side:i==1?side.getOpposite():vertical?side.getClockWise():Direction.DOWN;
            var root=start.relative(cross);
            if (!rock(w,root.relative(face.getOpposite())) || i>0 && r.nextInt(3)==0) continue;
            int size=vertical?2+r.nextInt(length-3):r.nextBoolean()?7:4;
            spire(w,root,face,size,r.nextInt(4)==0?"frost":color,r.nextInt(4));
        }
    }

    // 每三格抬升一格，检查整条路径后再写入，末端留出群系插值的区块余量
    private static boolean spire(WorldGenLevel w,BlockPos start,Direction face,int length,String color,int form) {
        boolean vertical=face==Direction.UP;
        var state=Shore.block("tianming_crystal_"+color).defaultBlockState().setValue(ValleyCrystal.NATURAL,true)
                .setValue(ValleyCrystal.FACING,face).setValue(ValleyCrystal.FORM,form);
        var cells=new BlockPos[length];
        int count=0;
        for (int i=0;i<length;i++) {
            var p=start.relative(face,i).above(vertical?0:(i+1)/3);
            if (!w.ensureCanWrite(p) || !w.isEmptyBlock(p) || !w.getBiome(p).is(ID)) break;
            cells[count++]=p;
        }
        if (!vertical) count-=(count+2)%3;
        if (count<(vertical?2:4)) return false;
        for (int i=0;i<count;i++) {
            int part=vertical?(i==count-1?2:i==0?0:1):(i>=count-2?8+i-count:3+(i+1)%3);
            w.setBlock(cells[i],state.setValue(ValleyCrystal.SECTION,part),2);
        }
        return true;
    }
}
