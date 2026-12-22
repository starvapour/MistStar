package cn.miststar;

import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;

final class JadeHollow {
    // 每一行依次为南北位置、西边界、东边界，边界内均留给洞室
    private static final int[][] HALL={
            {-10,-3,2},{-9,-5,4},{-8,-6,5},{-7,-6,6},
            {-6,-6,6},{-5,-6,5},{-4,-5,4},{-3,-3,2}};
    private static final int[][] PASSAGE={
            {-2,0,1},{-1,0,1},{0,0,1},{1,-4,1},{2,-4,1},{3,-4,-3},
            {4,-4,-3},{5,-4,1},{6,-4,1},{7,0,1},{8,0,1},{9,0,1}};

    static void design(LandmarkPlan p,RandomSource random) {
        // 先连成封闭外壳，再挖出内室和错开的两道回弯
        for(var row:HALL)
            p.box(row[1]-1,0,row[0]-1,row[2]+1,4,row[0]+1,Blocks.CALCITE);
        for(var row:PASSAGE) {
            int z=row[0];
            p.box(row[1]-1,0,z-1,row[2]+1,4,Math.min(9,z+1),z>=3?Blocks.PACKED_ICE:Blocks.CALCITE);
        }
        vault(p,random);
        passage(p,random);
        entrance(p,random);
        spring(p);
        table(p,random);
    }

    private static BlockState cut(Direction back,Half half) {
        return Blocks.POLISHED_DIORITE_STAIRS.defaultBlockState()
                .setValue(StairBlock.FACING,back).setValue(StairBlock.HALF,half);
    }

    private static void vault(LandmarkPlan p,RandomSource random) {
        int center=random.nextBoolean()?-1:0;
        for(var row:HALL) {
            int z=row[0];
            for(int x=row[1];x<=row[2];x++) {
                int radius=(x-center)*(x-center)+2*(z+6)*(z+6);
                int roof=radius<=12?6:radius<=32?5:4;
                p.clear(x,1,z,x,roof-1,z);
                p.set(x,roof,z,radius<=2 || radius==18?Blocks.POLISHED_DIORITE:Blocks.CALCITE);
                if(x==row[1] || x==row[2]) {
                    var side=x<0?Direction.WEST:Direction.EAST;
                    p.set(x,0,z,Blocks.DIORITE);
                    p.set(x,roof-1,z,cut(side,Half.TOP));
                }
            }
        }
        // 石肋向内收脚，靠背上方的凹面与顶拱相接
        for(int side:new int[]{-1,1}) {
            var back=side<0?Direction.WEST:Direction.EAST;
            int x=side*6;
            for(int z:new int[]{-7,-6}) {
                p.set(x,1,z,cut(back,Half.BOTTOM));
                p.set(x,2,z,Blocks.POLISHED_DIORITE);
                p.set(x,3,z,cut(back,Half.TOP));
            }
            p.set(2*side,1,-10,cut(Direction.NORTH,Half.BOTTOM));
            p.set(2*side,2,-10,Blocks.POLISHED_DIORITE);
            p.set(2*side,3,-10,cut(Direction.NORTH,Half.TOP));
        }
        p.box(-1,1,-10,1,1,-10,Blocks.DIORITE_SLAB);
        p.box(-1,3,-10,1,3,-10,cut(Direction.NORTH,Half.TOP));
    }

    private static void passage(LandmarkPlan p,RandomSource random) {
        for(var row:PASSAGE) {
            int z=row[0];
            p.clear(row[1],1,z,row[2],3,z);
            if(z<3) p.box(row[1],0,z,row[2],0,z,Blocks.CALCITE);
        }
        for(int z=-2;z<=0;z++) {
            p.set(0,3,z,cut(Direction.WEST,Half.TOP));
            p.set(1,3,z,cut(Direction.EAST,Half.TOP));
        }
        // 两段玉石壁在西弯里逐渐被冰层截断
        p.box(-5,1,1,-5,2,2,Blocks.CALCITE);
        p.box(-4,1,0,-2,1,0,Blocks.POLISHED_DIORITE);
        p.box(-4,3,2,-4,3,3,Blocks.PACKED_ICE);
        p.box(-1,2,7,-1,2,8,Blocks.ICE);
        p.set(2,2,8,Blocks.ICE);
        p.set(0,2,4,Blocks.PACKED_ICE);

        // 地面断续的冰釉下衬深色岩石，保留连续的实心落脚面
        int shift=random.nextBoolean()?0:1;
        for(int[] q:new int[][]{{shift,8},{shift,7},{-1,5},{-2,5},{-4,4},{-4,3},{-3,1},{0,0},{0,-2}}) {
            p.set(q[0],-1,q[1],Blocks.ANDESITE);
            p.set(q[0],0,q[1],Blocks.ICE);
        }
    }

    private static void entrance(LandmarkPlan p,RandomSource random) {
        p.clear(0,1,10,1,4,11);
        for(int x=0;x<=1;x++) for(int z=10;z<=11;z++)
            p.floor(x,0,z,Blocks.SNOW_BLOCK,Blocks.STONE);
        int wind=random.nextBoolean()?-1:1;
        for(int side:new int[]{-1,1}) {
            int jamb=side<0?-1:2;
            for(int z=8;z<=10;z++) {
                int x=z==10?jamb:jamb+side;
                int height=10-z+(wind==side?1:0);
                p.floor(x,0,z,Blocks.SNOW_BLOCK,Blocks.STONE);
                if(height>0) p.box(x,1,z,x,height,z,Blocks.SNOW_BLOCK);
                p.set(x,height+1,z,Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS,2+random.nextInt(5)));
            }
            p.floor(jamb,0,9,Blocks.PACKED_ICE,Blocks.STONE);
            p.set(jamb,3,9,Blocks.SNOW_BLOCK);
        }
        p.box(-1,4,9,2,4,9,Blocks.SNOW_BLOCK);
        p.box(wind<0?-1:0,5,8,wind<0?1:2,5,8,Blocks.SNOW_BLOCK);
        p.set(1,1,10,Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS,2));
    }

    private static void spring(LandmarkPlan p) {
        // 池缘与底石均为实心，中央留一座白石芯，花根只穿过一格源水
        p.box(-4,-1,-7,-2,-1,-5,Blocks.CALCITE);
        for(int dx=-2;dx<=2;dx++) for(int dz=-2;dz<=2;dz++) {
            int x=dx-3,z=dz-6;
            int ring=Math.max(Math.abs(dx),Math.abs(dz));
            if(ring==1) p.set(x,0,z,Blocks.WATER);
            else if(ring==0) p.set(x,0,z,Blocks.POLISHED_DIORITE);
            else if(Math.abs(dx)+Math.abs(dz)<4) {
                p.set(x,0,z,Blocks.POLISHED_DIORITE);
                if(dx!=2 || dz!=0) p.set(x,1,z,Blocks.POLISHED_DIORITE_SLAB);
            }
        }
        p.set(-2,1,-6,p.block(DishBloom.ID).defaultBlockState()
                .setValue(DishBloom.DEPTH,1).setValue(DishBloom.DIM,true));
    }

    private static void table(LandmarkPlan p,RandomSource random) {
        p.set(3,1,-6,Blocks.POLISHED_DIORITE);
        p.set(2,1,-6,cut(Direction.EAST,Half.TOP));
        p.set(4,1,-6,cut(Direction.WEST,Half.TOP));
        p.set(3,1,-8,cut(Direction.NORTH,Half.BOTTOM));
        p.set(3,1,-4,cut(Direction.SOUTH,Half.BOTTOM));
        p.set(4,1,random.nextBoolean()?-8:-4,Blocks.DIORITE_SLAB);
    }
}
