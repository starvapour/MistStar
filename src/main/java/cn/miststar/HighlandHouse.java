package cn.miststar;

import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

final class HighlandHouse {
    private static BlockState facing(Block block,Direction facing) {
        return block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,facing);
    }

    private static BlockState shutter(Block wood,Direction facing) {
        return facing(wood,facing).setValue(BlockStateProperties.OPEN,true);
    }

    private static BlockState beam(LandmarkPlan p) {
        return p.block(Thunderwood.ID+"_stripped_log").defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.X);
    }

    static void design(LandmarkPlan p,RandomSource random) {
        // 厚石基托起短柱与窗带，四角用雕石收住屋顶平台
        boolean pale=random.nextBoolean();
        Block trim=pale ? Blocks.POLISHED_ANDESITE : Blocks.POLISHED_TUFF;
        Block inset=pale ? Blocks.CHISELED_TUFF : Blocks.CHISELED_TUFF_BRICKS;
        for (int x=-4;x<=3;x++) for (int z=-4;z<=2;z++) {
            boolean end=z==-4 || z==2;
            boolean side=x==-4 || x==3;
            boolean corner=side && end;
            boolean border=side || end;
            p.floor(x,0,z,border ? Blocks.TUFF_BRICKS : Blocks.POLISHED_ANDESITE,Blocks.COBBLESTONE);
            p.clear(x,1,z,x,7,z);
            if (border && !corner) {
                p.set(x,1,z,Blocks.TUFF_BRICKS);
                p.set(x,2,z,random.nextInt(5)==0 ? Blocks.TUFF : Blocks.POLISHED_TUFF);
                p.set(x,3,z,Blocks.TUFF_BRICKS);
                p.set(x,4,z,trim);
            }
            if (corner) {
                p.set(x,1,z,inset);
                p.box(x,2,z,x,3,z,trim);
                p.set(x,4,z,inset);
            }
            p.set(x,5,z,border ? Blocks.TUFF_BRICKS : Blocks.POLISHED_TUFF);
        }

        Block shutters=p.block(Thunderwood.ID+"_trapdoor");
        for (int x:new int[]{-2,2}) {
            p.set(x,2,2,Blocks.LIGHT_BLUE_STAINED_GLASS);
            p.set(x,3,2,Blocks.PURPLE_STAINED_GLASS);
        }
        for (int x:new int[]{-1,1}) {
            p.box(x,1,2,x,3,2,trim);
            p.set(x,2,2,Blocks.CHISELED_TUFF_BRICKS);
        }
        p.box(-2,4,2,2,4,2,beam(p));
        p.set(0,3,2,inset);
        p.door(0,1,2,p.block(Thunderwood.ID+"_door"),Direction.NORTH);
        int west=random.nextBoolean() ? -1 : 0;
        for (int z=west;z<=west+1;z++) {
            p.set(-4,2,z,shutter(shutters,Direction.WEST));
            p.set(-4,3,z,Blocks.LIGHT_BLUE_STAINED_GLASS);
        }
        p.box(-1,2,-4,1,2,-4,Blocks.LIGHT_BLUE_STAINED_GLASS);
        p.box(-1,3,-4,1,3,-4,beam(p));
        p.set(0,3,-4,shutter(shutters,Direction.NORTH));
        room(p);

        // 门前的平台同时接通运石路和外梯，西窗下的灯接收露天风铃的脉冲
        for (int x=-4;x<=4;x++) for (int z=3;z<=4;z++) {
            Block pavement=x==0 || x==-2 && z==3 ? Blocks.POLISHED_TUFF : Blocks.ANDESITE;
            p.floor(x,0,z,pavement,Blocks.COBBLESTONE);
            p.clear(x,1,z,x,4,z);
        }
        p.box(-1,4,3,1,4,3,beam(p));
        p.box(-1,4,4,1,4,4,facing(Blocks.TUFF_BRICK_STAIRS,Direction.NORTH));
        for (int x:new int[]{-1,1})
            p.set(x,3,3,Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING,true));
        p.set(-2,1,2,Blocks.REDSTONE_LAMP);
        p.set(-2,1,3,p.block(ThunderChime.ID));
        p.set(-4,1,3,inset);
        p.box(-4,1,4,-3,1,4,Blocks.POLISHED_TUFF_SLAB);
        p.set(3,1,4,Blocks.TUFF_BRICK_SLAB);
        terrace(p);
        roof(p,inset,random);
        path(p,random);
    }

    private static void room(LandmarkPlan p) {
        // 西墙并排布置工台、炉口和备餐板，烟道穿过屋面，炉前留整格人行道
        var shelf=p.block(Thunderwood.ID+"_slab").defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE,SlabType.TOP);
        p.set(-3,1,-3,Blocks.CRAFTING_TABLE);
        p.set(-3,1,-2,facing(Blocks.FURNACE,Direction.EAST));
        p.set(-3,2,-2,facing(Blocks.TUFF_BRICK_STAIRS,Direction.WEST).setValue(BlockStateProperties.HALF,Half.TOP));
        p.box(-3,3,-2,-3,5,-2,Blocks.TUFF_BRICKS);
        p.set(-3,6,-2,Blocks.TUFF_BRICK_WALL);
        p.set(-3,7,-2,Blocks.POLISHED_TUFF_SLAB);
        p.set(-3,1,-1,shelf);
        p.set(-3,3,-3,shelf);
        p.set(-3,1,1,facing(p.block(Thunderwood.ID+"_stairs"),Direction.SOUTH));

        // 低床靠东，北面留给收纳箱，通往床侧和正门的过道不放家具
        var bed=facing(Blocks.PURPLE_BED,Direction.NORTH);
        p.set(2,1,-1,bed.setValue(BedBlock.PART,BedPart.FOOT));
        p.set(2,1,-2,bed.setValue(BedBlock.PART,BedPart.HEAD));
        p.box(2,3,-2,2,3,-1,shelf);
        p.box(-3,4,0,2,4,0,beam(p));
        p.set(0,3,0,Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING,true));
    }

    private static void terrace(LandmarkPlan p) {
        // 草藓虫贴地逐光，西侧留不受挑檐遮挡的整片泥地
        for (int x=-9;x<=-5;x++) for (int z=0;z<=4;z++) {
            boolean rim=x==-9 || z==0 || z==4;
            p.floor(x,0,z,rim ? Blocks.COARSE_DIRT : Blocks.DIRT,Blocks.COBBLESTONE);
            p.clear(x,1,z,x,3,z);
            if (rim && x<-5) p.set(x,1,z,Blocks.ANDESITE_SLAB);
        }
    }

    private static void roof(LandmarkPlan p,Block inset,RandomSource random) {
        // 梯外侧的压顶始终高出半格，北端留出朝西的登台口
        for (int z=2;z>=-3;z--) {
            int y=Math.min(5,3-z);
            for (int x=4;x<=5;x++) {
                p.floor(x,0,z,Blocks.COBBLESTONE,Blocks.COBBLESTONE);
                p.clear(x,1,z,x,7,z);
                if (y>1) p.box(x,1,z,x,y-1,z,Blocks.TUFF_BRICKS);
            }
            if (z==-3) p.set(4,y,z,Blocks.POLISHED_TUFF);
            else p.set(4,y,z,facing(Blocks.POLISHED_TUFF_STAIRS,Direction.NORTH));
            p.set(5,y,z,z%2==0 ? inset : Blocks.TUFF_BRICKS);
            p.set(5,y+1,z,Blocks.TUFF_BRICK_SLAB);
        }
        p.floor(4,0,-4,Blocks.COBBLESTONE,Blocks.COBBLESTONE);
        p.box(4,1,-4,4,5,-4,Blocks.TUFF_BRICKS);
        p.clear(4,6,-4,4,7,-4);
        p.box(-4,6,-4,4,6,-4,Blocks.POLISHED_TUFF_SLAB);
        p.box(-4,6,-3,-4,6,2,Blocks.POLISHED_TUFF_SLAB);
        p.box(3,6,-2,3,6,2,Blocks.POLISHED_TUFF_SLAB);
        p.box(-3,6,2,2,6,2,Blocks.TUFF_BRICK_SLAB);
        for (int x:new int[]{-4,3}) for (int z:new int[]{-4,2}) {
            p.set(x,6,z,inset);
            if (z==2) p.set(x,7,z,Blocks.LANTERN);
        }
        int bench=random.nextBoolean() ? -2 : 0;
        p.box(bench,6,-3,bench+1,6,-3,facing(p.block(Thunderwood.ID+"_stairs"),Direction.NORTH));
        // 紫色菱窗与屋面齐平，从楼梯口走到平台中央无需跨过窗框
        for (int x=-1;x<=1;x++) {
            p.set(x,5,-1,Math.abs(x)==1 ? Blocks.PURPLE_STAINED_GLASS : Blocks.LIGHT_BLUE_STAINED_GLASS);
            p.set(x,5,-2,Math.abs(x)==1 ? Blocks.CHISELED_TUFF : Blocks.PURPLE_STAINED_GLASS);
        }
        p.box(-1,5,1,0,5,1,Blocks.CHISELED_TUFF);
    }

    private static void path(LandmarkPlan p,RandomSource random) {
        // 路肩向东错开一格，中线在两个缓坡之间留出搬运重物的平段
        int bend=7+random.nextInt(2);
        for (int z=5;z<=10;z++) {
            int y=z<=6 ? 0 : z<=9 ? -1 : -2;
            for (int x=z<=bend ? -1 : 0;x<=(z>=bend ? 2 : 1);x++) {
                p.floor(x,y-1,z,Blocks.COBBLESTONE,Blocks.COBBLESTONE);
                p.clear(x,y+1,z,x,y+4,z);
                if (z==6 || z==9) p.set(x,y,z,facing(Blocks.COBBLESTONE_STAIRS,Direction.NORTH));
                else if (x==0 && z==10) p.set(x,y,z,Blocks.ANDESITE);
                else p.set(x,y,z,x==0 || random.nextBoolean() ? Blocks.GRAVEL : Blocks.ANDESITE);
            }
        }
    }
}
