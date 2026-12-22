package cn.miststar;

import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;

import static net.minecraft.world.level.block.Blocks.*;

final class BuriedArchive {
    static void design(LandmarkPlan p,RandomSource random) {
        chamber(p,random,-6,-4,-1,1);
        chamber(p,random,-1,-8,7,3);
        pool(p);
        passage(p,random);
        library(p,random);
        descent(p);
        ruins(p,random);
    }

    private static BlockState stair(Block block,Direction high,Half half) {
        return block.defaultBlockState().setValue(StairBlock.FACING,high).setValue(StairBlock.HALF,half);
    }

    private static Block brick(RandomSource random) {
        return switch (random.nextInt(12)) {
            case 0 -> MOSSY_STONE_BRICKS;
            case 1,2,3 -> CRACKED_STONE_BRICKS;
            default -> STONE_BRICKS;
        };
    }

    // 池室和藏书厅用同一层石基础，四格净高之上先封顶再覆沙
    private static void chamber(LandmarkPlan p,RandomSource random,int west,int north,int east,int south) {
        p.clear(west+1,-5,north+1,east-1,-2,south-1);
        p.box(west,-1,north,east,-1,south,SANDSTONE);
        p.box(west,0,north,east,0,south,SAND);
        for (int x=west;x<=east;x++) for (int z=north;z<=south;z++) {
            p.set(x,-6,z,brick(random));
            if (x==west || x==east || z==north || z==south)
                for (int y=-5;y<=-2;y++) p.set(x,y,z,brick(random));
        }
    }

    // 破口的四向石格嵌入整圈石边，留日光而不留直坠六格的落井
    private static void vent(LandmarkPlan p,int x,int z) {
        p.set(x,-1,z,AIR);
        p.clear(x,1,z,x,2,z);
        for (var side:Direction.Plane.HORIZONTAL) p.set(x+side.getStepX(),0,z+side.getStepZ(),SANDSTONE);
        p.set(x,0,z,SANDSTONE_WALL.defaultBlockState().setValue(WallBlock.UP,false)
                .setValue(WallBlock.NORTH_WALL,WallSide.LOW).setValue(WallBlock.SOUTH_WALL,WallSide.LOW)
                .setValue(WallBlock.WEST_WALL,WallSide.LOW).setValue(WallBlock.EAST_WALL,WallSide.LOW));
    }

    private static void pool(LandmarkPlan p) {
        p.box(-5,-6,-2,-4,-6,-1,SAND);
        p.box(-5,-6,0,-3,-6,0,CUT_SANDSTONE);
        p.box(-3,-6,-3,-3,-6,-1,CUT_SANDSTONE);
        p.set(-5,-5,-3,SANDSTONE_SLAB);
        p.set(-2,-5,-1,STONE_BRICK_SLAB);
        vent(p,-5,-2);
    }

    private static void passage(LandmarkPlan p,RandomSource random) {
        // 北廊尽头右转穿过塌口，门框和碎石保留在路线两侧
        p.box(-4,-6,-7,-1,-2,-4,STONE_BRICKS);
        p.box(-4,-1,-7,-1,-1,-4,SANDSTONE);
        p.box(-4,0,-7,-1,0,-4,SAND);
        p.clear(-3,-5,-6,-3,-3,-4);
        p.clear(-2,-5,-6,-1,-4,-6);
        for (int y=-5;y<=-3;y++) {
            p.set(-4,y,-4,CUT_SANDSTONE);
            p.set(-2,y,-4,CUT_SANDSTONE);
            p.set(-4,y,-5,brick(random));
            p.set(-3,y,-7,brick(random));
        }
        p.set(-3,-2,-4,CRACKED_STONE_BRICKS);
        p.set(-2,-3,-6,stair(STONE_BRICK_STAIRS,Direction.NORTH,Half.TOP));
        p.set(-1,-3,-6,CRACKED_STONE_BRICKS);
        p.box(-1,-5,-5,-1,-3,-5,SAND);
        p.set(0,-5,-5,SAND);
        p.set(0,-4,-5,SANDSTONE_SLAB);
        p.set(0,-5,-7,stair(STONE_BRICK_STAIRS,Direction.WEST,Half.BOTTOM));
    }

    private static void seal(LandmarkPlan p,int x,int z,Direction front,Block clay) {
        p.set(x,-5,z,STONE_BRICKS);
        p.set(x,-4,z,clay);
        p.set(x,-3,z,SMOOTH_STONE_SLAB);
        p.set(x+front.getStepX(),-4,z+front.getStepZ(),STONE_BUTTON.defaultBlockState()
                .setValue(BlockStateProperties.ATTACH_FACE,AttachFace.WALL)
                .setValue(BlockStateProperties.HORIZONTAL_FACING,front));
    }

    private static void library(LandmarkPlan p,RandomSource random) {
        for (int z=-7;z<=0;z++) {
            p.set(3,-6,z,z%3==0?CUT_SANDSTONE:SMOOTH_STONE);
            p.set(0,-2,z,stair(STONE_BRICK_STAIRS,Direction.WEST,Half.TOP));
            p.set(6,-2,z,stair(STONE_BRICK_STAIRS,Direction.EAST,Half.TOP));
        }
        // 裂缝沿过道向深处延伸，留出中路、两条侧路和书架两端的回转空间
        for (int z=-6;z<=-2;z+=2) vent(p,3,z);
        for (int x:new int[]{1,5}) {
            var front=x==1?Direction.EAST:Direction.WEST;
            p.box(x,-5,-4,x,-3,-4,STONE_BRICKS);
            p.box(x,-5,-1,x,-3,-1,CRACKED_STONE_BRICKS);
            seal(p,x,-3,front,x==1?TERRACOTTA:YELLOW_TERRACOTTA);
            if (x==1 || random.nextBoolean()) {
                seal(p,x,-2,front,random.nextBoolean()?LIGHT_GRAY_TERRACOTTA:ORANGE_TERRACOTTA);
            } else {
                p.set(x,-5,-2,stair(STONE_BRICK_STAIRS,front.getOpposite(),Half.BOTTOM));
                p.set(x,-3,-1,AIR);
                p.set(x+1,-5,0,STONE_BRICK_SLAB);
            }
        }
        seal(p,5,-7,Direction.SOUTH,TERRACOTTA);
        p.set(4,-5,-7,CRACKED_STONE_BRICKS);
        p.set(6,-5,-7,STONE_BRICK_SLAB);

        // 原有木门已腐朽，石框之后只留一小段被沙土封住的暗道
        for (int x=1;x<=5;x+=2) p.box(x,-5,1,x,-2,2,STONE_BRICKS);
        for (int x:new int[]{2,4}) {
            p.box(x,-2,1,x,-2,2,CRACKED_STONE_BRICKS);
            p.set(x,-3,1,stair(STONE_BRICK_STAIRS,Direction.SOUTH,Half.TOP));
            p.box(x,-5,3,x,-3,3,BROWN_TERRACOTTA);
            p.set(x,-5,2,x==2?SAND:STONE_BRICK_SLAB);
        }
    }

    private static void descent(LandmarkPlan p) {
        // 从北侧最低一级起往南抬升，前三格带顶，阶上始终有至少三格净空
        for (int z=1;z<=6;z++) {
            int y=z-7;
            p.box(-5,Math.max(-6,y-1),z,-2,0,z,SANDSTONE);
            p.clear(-4,y+1,z,-3,z<=3?y+3:2,z);
            p.box(-4,y,z,-3,y,z,stair(SANDSTONE_STAIRS,Direction.SOUTH,Half.BOTTOM));
            if (z>=4) for (int x:new int[]{-5,-2}) p.set(x,1,z,CUT_SANDSTONE_SLAB);
        }
        p.box(-6,0,7,0,0,8,CUT_SANDSTONE);
        p.box(-4,0,9,-3,0,9,SANDSTONE);
        p.clear(-5,1,7,-1,4,8);
        p.clear(-4,1,9,-3,3,9);
    }

    private static void ruins(LandmarkPlan p,RandomSource random) {
        // 拱顶中央断开，两侧剩余的拱肩高低互换，残墩和地基仍可辨认
        int tall=random.nextBoolean()?-6:0;
        for (int x:new int[]{-6,0}) {
            int step=x==-6?1:-1;
            var outside=x==-6?Direction.WEST:Direction.EAST;
            p.box(x,1,7,x,2,7,CUT_SANDSTONE);
            p.set(x,3,7,SANDSTONE);
            p.set(x,1,8,stair(SANDSTONE_STAIRS,Direction.NORTH,Half.BOTTOM));
            p.set(x+step,3,7,stair(SANDSTONE_STAIRS,outside,Half.TOP));
            p.set(x,4,7,SMOOTH_SANDSTONE);
            p.set(x+step,4,7,CUT_SANDSTONE);
            if (x==tall) {
                p.set(x+step*2,4,7,stair(SMOOTH_SANDSTONE_STAIRS,outside,Half.TOP));
                p.set(x+step,5,7,SANDSTONE_SLAB);
                p.set(x+step*2,5,7,CUT_SANDSTONE_SLAB);
            }
        }
        p.box(-7,0,6,-6,0,7,SANDSTONE);
        p.set(-7,1,7,stair(SANDSTONE_STAIRS,Direction.EAST,Half.BOTTOM));
        p.set(-6,1,6,SAND);
        p.box(1,0,6,4,0,7,SANDSTONE);
        p.box(1,1,7,3,1,7,CUT_SANDSTONE);
        p.set(2,2,7,SANDSTONE_SLAB);
        p.set(4,1,7,stair(SANDSTONE_STAIRS,Direction.WEST,Half.BOTTOM));
        p.set(3,1,6,SAND);

        // 远端的残墙露出沙面，积沙偏向一侧，不复建整片街区
        int end=random.nextBoolean()?2:6;
        p.box(1,0,-7,7,0,-7,CUT_SANDSTONE);
        for (int x=1;x<=7;x++) {
            int h=Math.max(0,3-Math.abs(x-end));
            if (h>0) p.box(x,1,-7,x,h,-7,SANDSTONE);
            if (x==end) p.set(x,h,-7,CUT_SANDSTONE);
            else if (h>0 || random.nextBoolean()) p.set(x,h+1,-7,SANDSTONE_SLAB);
        }
        p.box(7,1,-6,7,1,-5,SAND);
        p.set(6,1,-5,stair(SANDSTONE_STAIRS,Direction.EAST,Half.BOTTOM));
        p.set(7,1,-4,CUT_SANDSTONE_SLAB);
    }
}
