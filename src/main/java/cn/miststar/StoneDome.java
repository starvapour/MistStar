package cn.miststar;

import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

final class StoneDome {
    static void design(LandmarkPlan p,RandomSource random) {
        int wind=random.nextBoolean()?1:-1;
        int lean=random.nextInt(3)-1;
        // 穹顶与内腔各自收分，给石围外侧留出两层厚的石壁
        for (int x=-6;x<=6;x++) for (int z=-6;z<=6;z++) {
            int d=x*x+z*z;
            if (d>42) continue;
            int roof=d<=4?6:d<=16?5:d<=26?4:d<=35?3:2;
            int hollow=d<=1?5:d<=8?4:d<=17?3:0;
            p.floor(x,0,z,ground(x,z,d,random),Blocks.SMOOTH_BASALT);
            if (hollow>0) p.clear(x,1,z,x,hollow,z);
            for (int y=hollow+1;y<=roof;y++) {
                int seam=wind*x+lean*z-2*y;
                p.set(x,y,z,stone(y,d,seam,random));
            }
            // 迎风侧的断层更低，向上保留整块封顶石
            if (roof>hollow+1 && (d==4 || d>=14 && d<=16 || d>=24 && d<=26 || d>=32 && d<=35 || d>=40)) {
                boolean worn=x*wind+z*lean>0;
                if (worn || random.nextInt(4)==0)
                    p.set(x,roof,z,roof<=3?Blocks.BLACKSTONE_SLAB:Blocks.TUFF_SLAB);
            }
        }
        entrance(p,wind);
        chamber(p);
        // 东侧窄缝引入少量天光，外口朝向随缺损位置偏移
        int gap=random.nextInt(5)-2;
        p.set(4,3,gap,Blocks.TUFF);
        p.set(4,2,gap,topSlab(Blocks.TUFF_SLAB));
        p.clear(5,2,gap,5,2,gap);
        p.set(6,2,gap,Blocks.BLACKSTONE_SLAB);
        p.set(5,3,gap,Blocks.CRACKED_STONE_BRICKS);
    }

    private static Block ground(int x,int z,int d,RandomSource random) {
        if (z==4 && x==0) return Blocks.ORANGE_TERRACOTTA;
        if (z==-2 && x==-2) return Blocks.CALCITE;
        if (x==-2 && z==-1 || x==-1 && z==-2) return Blocks.DIORITE;
        if (d>17 && (z<4 || Math.abs(x)>1)) return d>30?Blocks.BLACKSTONE:Blocks.SMOOTH_BASALT;
        if (d>8 && random.nextInt(4)==0) return Blocks.COARSE_DIRT;
        return random.nextBoolean()?Blocks.STONE:Blocks.ANDESITE;
    }

    private static Block stone(int y,int d,int seam,RandomSource random) {
        if (y==1 || y==2 && d>=32) return random.nextInt(3)==0?Blocks.BLACKSTONE:Blocks.SMOOTH_BASALT;
        if (seam==-4 || seam==-5) return y<4?Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS:Blocks.CRACKED_STONE_BRICKS;
        if (y==2 && d<=26) return random.nextInt(4)==0?Blocks.CRACKED_STONE_BRICKS:Blocks.TUFF_BRICKS;
        if (y==3 && d>26) return Blocks.BASALT;
        return random.nextInt(4)==0?Blocks.ANDESITE:Blocks.TUFF;
    }

    private static void entrance(LandmarkPlan p,int wind) {
        for (int x=-2;x<=2;x++) {
            p.floor(x,0,7,Math.abs(x)==2?Blocks.BLACKSTONE:Blocks.SMOOTH_BASALT,Blocks.STONE);
            p.floor(x,0,8,x==0?Blocks.STONE:Blocks.COARSE_DIRT,Blocks.STONE);
        }
        p.clear(-1,1,4,1,3,8);
        // 门外最末一排两侧各放宽一格，箱位错开，室内仍然空旷。
        for (int x:new int[]{-2,2}) p.clear(x,1,8,x,2,8);
        // 中轴净高三格，门内顶沿可供丝足倒挂
        p.box(0,4,4,1,4,4,Blocks.DRIPSTONE_BLOCK);
        p.box(-1,4,5,1,4,5,Blocks.TUFF);
        var lintel=Blocks.BASALT.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.X);
        p.box(-2,4,6,2,4,6,lintel);
        for (int side:new int[]{-1,1}) {
            p.box(2*side,1,6,2*side,3,6,Blocks.BASALT);
            p.set(2*side,1,7,stair(Blocks.BLACKSTONE_STAIRS,Direction.NORTH,Half.BOTTOM));
            p.set(side,3,6,stair(Blocks.TUFF_STAIRS,side<0?Direction.WEST:Direction.EAST,Half.TOP));
            p.set(2*side,3,5,Blocks.SMOOTH_BASALT);
        }
        p.set(2*wind,4,6,Blocks.TUFF_SLAB);
        p.set(2*wind,3,6,Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS);
        p.set(-wind,5,5,Blocks.TUFF_SLAB);
        p.set(-2*wind,2,6,Blocks.POLISHED_BASALT);
    }

    private static void chamber(LandmarkPlan p) {
        // 厚石盖错到西沿，剩下的薄盖能向北掀开
        p.set(-3,1,-2,Blocks.POLISHED_TUFF);
        p.set(-3,2,-2,Blocks.POLISHED_TUFF_SLAB);
        p.set(-3,1,-1,stair(Blocks.TUFF_STAIRS,Direction.WEST,Half.BOTTOM));
        p.set(-2,1,-3,Blocks.TUFF_BRICKS);
        p.set(-1,1,-3,Blocks.TUFF_SLAB);
        p.set(-1,1,-2,stair(Blocks.DIORITE_STAIRS,Direction.EAST,Half.BOTTOM));
        p.set(-1,1,-1,Blocks.TUFF_BRICK_SLAB);
        p.set(-2,1,-1,Blocks.TUFF_SLAB);
        p.set(-2,1,-2,p.block("clearspace_tree_trapdoor").defaultBlockState()
                .setValue(TrapDoorBlock.FACING,Direction.SOUTH).setValue(TrapDoorBlock.HALF,Half.TOP));

        // 内壁石皮剥开半格，暗色夹层只在这处断面外露
        p.box(-5,1,-2,-5,2,-1,Blocks.RED_TERRACOTTA);
        p.set(-5,1,-1,Blocks.BLACK_TERRACOTTA);
        p.set(-4,1,-2,Blocks.BROWN_TERRACOTTA);
        p.set(-4,2,-2,Blocks.TUFF_SLAB);
        p.box(-4,1,-1,-4,2,-1,Blocks.CRACKED_STONE_BRICKS);
        p.set(-4,3,-1,Blocks.TUFF);
        p.set(-4,3,-2,Blocks.CRACKED_STONE_BRICKS);
    }

    private static BlockState stair(Block block,Direction facing,Half half) {
        return block.defaultBlockState().setValue(StairBlock.FACING,facing).setValue(StairBlock.HALF,half);
    }

    private static BlockState topSlab(Block block) {
        return block.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP);
    }
}
