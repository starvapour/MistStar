package cn.miststar;

import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;

final class CastawayShelter {
    // 从北向南记录露岩顶面，点位沿用原坡
    private static final String[] RIDGE={
            "...1111....",
            "..1222221..",
            ".122333321.",
            ".2333443221",
            "12334444321",
            "1233344432.",
            ".123444332.",
            ".123443332.",
            ".123433332.",
            "..12333221.",
            "..12..121..",
            "..1....1..."
    };

    static void design(LandmarkPlan p,RandomSource random) {
        outcrop(p,random);
        // 岩口最窄一格，往里放宽并顺台阶下降一格
        for (int z=4;z<=6;z++) for (int x=-1;x<=(z==4?0:1);x++) {
            // 浅石箭头嵌入土路，箭尖朝向背坡上的窄缝
            boolean arrow=x==0 || z==5;
            Block ground=random.nextBoolean()?Blocks.COARSE_DIRT:Blocks.ANDESITE;
            p.floor(x,0,z,arrow ? Blocks.CUT_SANDSTONE : ground,Blocks.STONE);
            p.clear(x,1,z,x,4,z);
        }
        p.clear(0,1,3,0,2,3);
        p.clear(0,1,2,1,2,2);
        p.clear(0,0,1,1,2,1);
        p.box(0,0,1,1,0,1,stair(Blocks.STONE_STAIRS,Direction.SOUTH,Half.BOTTOM));
        p.set(0,3,4,stair(Blocks.ANDESITE_STAIRS,Direction.NORTH,Half.TOP));
        p.set(-1,1,4,stair(Blocks.STONE_STAIRS,Direction.NORTH,Half.BOTTOM));
        p.set(1,1,3,stair(Blocks.ANDESITE_STAIRS,Direction.EAST,Half.BOTTOM));
        p.set(1,2,3,stair(Blocks.TUFF_STAIRS,Direction.EAST,Half.TOP));
        var spar=p.block("stripe_stripped_log").defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.X);
        p.box(-1,1,3,-1,2,3,p.block("stripe_log"));
        p.box(-1,3,3,1,3,3,spar);

        // 前后两圈收窄，沿不同岩层留出两道透光口
        p.clear(-2,0,-4,1,1,-4);
        p.clear(-3,0,-3,2,1,-1);
        p.clear(-2,0,0,2,1,0);
        p.clear(-2,2,-3,1,2,0);
        p.clear(-2,2,-2,-2,7,-2);
        p.clear(1,2,0,1,7,0);
        p.set(1,0,0,Blocks.ANDESITE);
        p.set(-2,0,-4,stair(Blocks.TUFF_STAIRS,Direction.WEST,Half.BOTTOM));
        p.set(-2,1,-4,stair(Blocks.STONE_STAIRS,Direction.WEST,Half.TOP));
        p.set(-2,0,0,Blocks.ANDESITE_SLAB);
        p.box(-2,2,-4,1,2,-4,spar);
        remains(p,random);
    }

    private static void outcrop(LandmarkPlan p,RandomSource random) {
        boolean east=random.nextBoolean();
        for (int z=-6;z<=5;z++) for (int x=-5;x<=5;x++) {
            char top=RIDGE[z+6].charAt(x+5);
            if (top=='.') continue;
            int base=z>=2?0:-1;
            int height=top-'0';
            // 风化面一侧凹进，另一侧保留错层的石脊
            if (x==(east?3:-3) && z>=-1 && z<=2) height--;
            if (x==(east?-2:2) && z>=-2 && z<=0) height=4;
            var floor=(x+z)%3==0?Blocks.ANDESITE:Blocks.STONE;
            if (base==0 && z>=3 && x!=0) floor=Blocks.COARSE_DIRT;
            p.floor(x,base,z,floor,Blocks.STONE);
            for (int y=base+1;y<=height;y++) {
                int seam=(east?x:-x)+z;
                Block rock=y==1+(seam>2?1:0)?Blocks.TUFF:Blocks.STONE;
                if (y==0 && seam<0) rock=Blocks.SANDSTONE;
                else if (rock==Blocks.STONE && random.nextInt(3)==0) rock=Blocks.ANDESITE;
                if (y==height && height<=2 && z<0 && random.nextBoolean()) rock=Blocks.COARSE_DIRT;
                p.set(x,y,z,rock);
            }
        }
        // 缺口上沿收成半阶，岩檐与背坡之间留一道斜脊
        p.set(-1,4,-2,stair(Blocks.ANDESITE_STAIRS,Direction.EAST,Half.BOTTOM));
        p.set(1,4,-1,stair(Blocks.STONE_STAIRS,Direction.NORTH,Half.BOTTOM));
        p.set(-1,4,2,Blocks.TUFF_SLAB);
        p.set(0,3,2,stair(Blocks.ANDESITE_STAIRS,Direction.NORTH,Half.BOTTOM));
        if (east) {
            p.set(-2,4,0,stair(Blocks.STONE_STAIRS,Direction.NORTH,Half.BOTTOM));
            p.set(3,1,4,Blocks.ANDESITE_SLAB);
            p.set(2,1,5,stair(Blocks.TUFF_STAIRS,Direction.NORTH,Half.BOTTOM));
            p.set(-3,2,3,stair(Blocks.STONE_STAIRS,Direction.EAST,Half.BOTTOM));
        } else {
            p.set(2,4,-2,stair(Blocks.TUFF_STAIRS,Direction.WEST,Half.BOTTOM));
            p.set(-3,1,5,Blocks.STONE_SLAB);
            p.set(-2,2,4,stair(Blocks.ANDESITE_STAIRS,Direction.NORTH,Half.BOTTOM));
            p.set(3,2,3,stair(Blocks.TUFF_STAIRS,Direction.WEST,Half.BOTTOM));
        }
    }

    private static void remains(LandmarkPlan p,RandomSource random) {
        // 两色页边下的扣件可以单独推动上方的旧封板
        var lid=p.block("stripe_trapdoor").defaultBlockState()
                .setValue(TrapDoorBlock.FACING,Direction.SOUTH).setValue(TrapDoorBlock.HALF,Half.BOTTOM);
        p.set(-3,0,-2,Blocks.CUT_SANDSTONE);
        p.set(-2,0,-2,Blocks.SMOOTH_SANDSTONE);
        p.set(-3,1,-2,lid.setValue(TrapDoorBlock.OPEN,true));
        p.set(-2,1,-2,lid.setValue(TrapDoorBlock.OPEN,false));
        p.set(-3,0,-1,button(p.block("stripe_button"),AttachFace.WALL));
        p.set(-2,0,-1,button(Blocks.STONE_BUTTON,AttachFace.WALL));

        // 工台与冷灶沿东壁排开，残铺朝向采光缝，后墙前仍可自行安床
        p.set(2,0,-3,Blocks.CRAFTING_TABLE);
        p.set(2,0,-2,Blocks.FURNACE.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.WEST));
        p.set(2,1,-2,stair(Blocks.TUFF_STAIRS,Direction.EAST,Half.TOP));
        p.set(2,1,-3,lid.setValue(TrapDoorBlock.HALF,Half.TOP).setValue(TrapDoorBlock.FACING,Direction.WEST));
        p.set(2,0,-1,stair(p.block("stripe_stairs"),Direction.EAST,Half.BOTTOM));
        p.set(1,0,-1,Blocks.SMOOTH_SANDSTONE_SLAB);
        p.set(1,0,random.nextBoolean()?-3:-2,button(p.block("stripe_button"),AttachFace.FLOOR));
        p.set(-3,0,-3,random.nextBoolean()?Blocks.SMOOTH_SANDSTONE_SLAB:Blocks.ANDESITE_SLAB);
    }

    private static BlockState stair(Block block,Direction facing,Half half) {
        return block.defaultBlockState().setValue(StairBlock.FACING,facing).setValue(StairBlock.HALF,half);
    }

    private static BlockState button(Block block,AttachFace face) {
        return block.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE,face)
                .setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.SOUTH);
    }
}
