package cn.miststar;

import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;

final class TideFold {
    private static final Block BRICK=Blocks.STONE_BRICKS;
    private static final Block REEF=Blocks.ANDESITE;
    private static final Block DRESSED=Blocks.POLISHED_ANDESITE;
    private static final Block KNOT=Blocks.CHISELED_STONE_BRICKS;

    static void design(LandmarkPlan p,RandomSource random) {
        store(p,random);
        steps(p);
        roof(p,random);
        lane(p,random);
        fold(p,random);
    }

    private static BlockState stair(Block block,Direction high) {
        return block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,high);
    }

    private static BlockState thread(Block block,boolean across) {
        return block.defaultBlockState()
                .setValue(BlockStateProperties.EAST,across).setValue(BlockStateProperties.WEST,across)
                .setValue(BlockStateProperties.NORTH,!across).setValue(BlockStateProperties.SOUTH,!across);
    }

    private static void store(LandmarkPlan p,RandomSource random) {
        // 直接利用海床围护洞室，四角保留岩肩
        for (int x=-9;x<=-2;x++) for (int z=-6;z<=1;z++) {
            boolean edge=x==-9 || x==-2 || z==-6 || z==1;
            boolean shoulder=(x==-8 || x==-3) && (z==-5 || z==0);
            p.floor(x,-4,z,edge?REEF:BRICK,Blocks.STONE);
            if (edge || shoulder) {
                p.box(x,-3,z,x,0,z,random.nextBoolean()?REEF:Blocks.STONE);
                p.set(x,0,z,shoulder?KNOT:DRESSED);
                if (random.nextInt(3)==0) p.set(x,-2,z,BRICK);
            } else p.clear(x,-3,z,x,0,z);
        }
        p.clear(-6,-3,1,-4,0,1);
        p.set(-5,-1,-6,p.block("glow_post"));
        p.set(-6,-1,-6,KNOT);
        p.box(-7,-3,-5,-4,-3,-5,p.block("sea_slab"));

        // 一边靠墙架起横捆，另一边从檐下垂两道缚索
        boolean west=random.nextBoolean();
        int stack=west?-8:-3,rack=west?-3:-8;
        var stem=p.block("sea_stripped_log").defaultBlockState()
                .setValue(BlockStateProperties.AXIS,Direction.Axis.Z);
        p.box(stack,-3,-4,stack,-3,-1,stem);
        p.box(stack,-2,-4,stack,-2,-3,stem);
        p.set(stack,-3,-2,p.block("sea_panel"));
        p.set(west?-7:-4,-3,-4,p.block("sea_slab"));
        p.box(rack,-3,-4,rack,-3,-1,p.block("sea_slab"));
        p.box(rack,0,-4,rack,0,-1,stem);
        for (int z:new int[]{-4,-1}) {
            p.set(rack,-1,z,Blocks.WHITE_STAINED_GLASS_PANE.defaultBlockState()
                    .setValue(west?BlockStateProperties.EAST:BlockStateProperties.WEST,true)
                    .setValue(z==-4?BlockStateProperties.NORTH:BlockStateProperties.SOUTH,true));
            p.set(rack,-2,z,p.block("sea_panel"));
        }
    }

    private static void roof(LandmarkPlan p,RandomSource random) {
        // 两道条石从海床向内相对抬升，错开各自的脊端与横向压条
        boolean longWest=random.nextBoolean();
        int band=-4+random.nextInt(2);
        for (int x=-9;x<=-2;x++) {
            int strip=(x+9)%4;
            boolean high=strip==1 || strip==2;
            var rise=strip<2?Direction.EAST:Direction.WEST;
            int last=high && ((x<-5)==longWest)?2:1;
            for (int z=-6;z<=last;z++) {
                boolean tie=z==band || z==band+3;
                var cut=tie?Blocks.POLISHED_ANDESITE_STAIRS:Blocks.STONE_BRICK_STAIRS;
                if (high) p.set(x,1,z,z==-6 || z==last?KNOT:tie?DRESSED:BRICK);
                p.set(x,high?2:1,z,stair(cut,rise));
            }
        }
        for (int x:new int[]{-9,-6,-5,-2}) {
            p.set(x,1,-7,Blocks.STONE_BRICK_SLAB);
            p.set(x,1,2,Blocks.STONE_BRICK_SLAB);
        }
    }

    private static void steps(LandmarkPlan p) {
        // 从南向北沉入仓内，阶底封住砂砾，台阶左右保持石质挡边
        for (int z=2;z<=5;z++) for (int x=-7;x<=-3;x++) {
            boolean flank=x==-7 || x==-3;
            int y=flank?0:z-5;
            p.floor(x,-4,z,REEF,Blocks.STONE);
            if (y>-3) p.box(x,-3,z,x,y-1,z,Blocks.STONE);
            if (flank) p.set(x,0,z,z==5?p.block("glow_post"):BRICK);
            else p.set(x,y,z,stair(Blocks.STONE_BRICK_STAIRS,Direction.SOUTH));
            p.clear(x,y+1,z,x,3,z);
        }
        for (int x=-9;x<=-2;x++) p.floor(x,0,-7,REEF,Blocks.STONE);
        for (int x:new int[]{-9,-8,-2}) p.floor(x,0,2,REEF,Blocks.STONE);
    }

    private static void lane(LandmarkPlan p,RandomSource random) {
        // 灯索下方是贯通水道，塘外预留独立回游区
        for (int x=-1;x<=1;x++) for (int z=-3;z<=7;z++)
            p.floor(x,0,z,x==0?BRICK:z%3==0?DRESSED:REEF,Blocks.STONE);
        p.clear(-1,1,-3,1,4,7);
        for (int x=-7;x<=-2;x++) for (int z=6;z<=7;z++)
            p.floor(x,0,z,x==-5?BRICK:REEF,Blocks.STONE);
        p.clear(-7,1,6,-2,3,7);
        for (int z=3;z<=5;z++) p.floor(-2,0,z,REEF,Blocks.STONE);
        p.clear(-2,1,3,-2,4,5);
        for (int x=2;x<=7;x++) for (int z=x==2?3:2;z<=5;z++)
            p.floor(x,0,z,random.nextInt(4)==0?Blocks.STONE:REEF,Blocks.STONE);
        p.clear(2,1,2,7,4,5);
        var shaft=Blocks.STONE_BRICK_WALL.defaultBlockState().setValue(BlockStateProperties.UP,true);
        for (int x:new int[]{-2,2}) {
            p.set(x,1,4,KNOT);
            p.box(x,2,4,x,4,4,shaft);
            p.set(x,5,4,DRESSED);
            p.set(x,6,4,Blocks.STONE_BRICK_SLAB);
            p.set(x/2,5,4,thread(Blocks.WHITE_STAINED_GLASS_PANE,true));
        }
        p.set(0,5,4,p.block("glow_post"));
    }

    private static void fold(LandmarkPlan p,RandomSource random) {
        // 两层共用四角石桩，横网盖住侧网的全厚度，避免边缘留下游出的缝
        boolean brightWest=random.nextBoolean(),sidePosts=random.nextBoolean();
        for (int x=2;x<=8;x++) for (int z=-5;z<=1;z++) {
            boolean side=x==2 || x==8,end=z==-5 || z==1;
            p.floor(x,0,z,side || end?DRESSED:REEF,Blocks.STONE);
            if (side && end) {
                p.box(x,1,z,x,5,z,BRICK);
                p.set(x,3,z,KNOT);
                boolean lamp=(x==2)==brightWest?z==1:z==-5;
                p.set(x,6,z,p.block(lamp?"glow_post":"sea_panel"));
                continue;
            }
            if (side || end) {
                boolean brace=side?z==-2:x==5;
                if (brace && side==sidePosts) p.box(x,1,z,x,5,z,REEF);
                else for (int y:new int[]{1,2,4,5}) {
                    var fibre=(x+z+y)%3==0?Blocks.WHITE_STAINED_GLASS_PANE:Blocks.GLASS_PANE;
                    p.set(x,y,z,thread(fibre,end));
                }
                p.set(x,3,z,brace?KNOT:Blocks.LIGHT_GRAY_STAINED_GLASS);
                p.set(x,6,z,brace?DRESSED:Blocks.WHITE_STAINED_GLASS);
            } else {
                p.clear(x,1,z,x,5,z);
                p.set(x,3,z,Blocks.GLASS);
                p.set(x,6,z,Blocks.GLASS);
            }
        }
        // 双扇投鱼口上下对齐，翻向两侧后可原路上浮
        for (int y:new int[]{3,6}) for (int x=4;x<=5;x++) {
            var hatch=p.block("sea_trapdoor").defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING,x==4?Direction.EAST:Direction.WEST)
                    .setValue(BlockStateProperties.HALF,Half.TOP);
            p.box(x,y,-2,x,y,-1,hatch);
        }
        for (int x:new int[]{2,8}) {
            brace(p,x,-6,Direction.SOUTH);
            brace(p,x,2,Direction.NORTH);
        }
        for (int z:new int[]{-5,1}) brace(p,9,z,Direction.WEST);
    }

    private static void brace(LandmarkPlan p,int x,int z,Direction inward) {
        p.floor(x,0,z,BRICK,Blocks.STONE);
        var step=stair(Blocks.STONE_BRICK_STAIRS,inward);
        p.set(x,1,z,step);
        p.set(x,5,z,step.setValue(BlockStateProperties.HALF,Half.TOP));
    }
}
