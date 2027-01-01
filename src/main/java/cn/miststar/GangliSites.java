package cn.miststar;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

final class GangliSites {
    private static final Block GIRDER=Blocks.POLISHED_BLACKSTONE;
    private static final Block TILE=LunarMaterials.block("kiln_tile");
    private static final Block SHIELD=Blocks.WHITE_TERRACOTTA;
    private static final Block FASTENER=Blocks.ORANGE_TERRACOTTA;
    private static final Block LIGHT=Blocks.OCHRE_FROGLIGHT;

    private GangliSites() {}

    static void landmark(LunarPlot p) {
        // 西侧接登陆步道，暖色导灯沿检修道一直排到观景梯口
        Block rock=MoonRocks.block("gangli_lava_breccia");
        p.fill(-13,0,-9,13,0,9,TILE);
        p.fill(-13,0,-8,13,0,-6,Blocks.POLISHED_BASALT);
        p.fill(-13,0,6,13,0,8,Blocks.POLISHED_BASALT);
        p.fill(-21,0,-2,13,0,2,GIRDER);
        p.clear(-21,1,-2,9,3,2);
        for (int s:new int[]{-1,1}) {
            p.fill(-21,0,2*s,9,0,2*s,Blocks.POLISHED_TUFF);
            for (int x=-20;x<=8;x+=4) p.put(x,0,2*s,LIGHT);
            p.fill(-13,0,9*s,13,0,9*s,LunarMaterials.block("flow_crust"));
            p.fill(-13,1,9*s,13,1,9*s,Blocks.POLISHED_BLACKSTONE_SLAB);
            p.fill(-13,0,5*s,13,0,5*s,rock);
            for (int x:new int[]{-12,-6,0,6,9}) rib(p,x,s);
            p.fill(-13,5,5*s,9,5,5*s,Blocks.DEEPSLATE_TILES);
            p.fill(-13,6,4*s,9,6,4*s,SHIELD);
            p.fill(-13,6,3*s,9,6,3*s,TILE);
            p.fill(-13,7,2*s,9,7,2*s,SHIELD);
            for (int x:new int[]{-11,7}) radiator(p,x,7*s);
            wing(p,s);
        }
        p.fill(-13,7,-1,9,7,1,Blocks.ORANGE_STAINED_GLASS);
        for (int x:new int[]{-12,-6,0,6,9}) p.fill(x,7,-2,x,7,2,GIRDER);
        landingFrame(p);
        vents(p);
        workshop(p);
        balcony(p);
        // 靠散热片布置检修备件，主轴与台阶保持畅通
        p.cache(-10,1,-6,Direction.SOUTH);
    }

    private static void rib(LunarPlot p,int x,int s) {
        p.fill(x,1,5*s,x,5,5*s,GIRDER);
        p.put(x,1,4*s,Blocks.CHISELED_POLISHED_BLACKSTONE);
        p.put(x,3,5*s,LIGHT);
        for (int i=1;i<=3;i++) {
            int z=(5-i)*s;
            p.put(x,i+3,z,i==2?FASTENER:GIRDER);
            p.put(x,i+4,z,GIRDER);
        }
    }

    private static void wing(LunarPlot p,int s) {
        // 两片上扬的隔热罩从入口桁架伸出，留出中线的通风口
        p.fill(-13,1,6*s,-12,5,6*s,GIRDER);
        p.fill(-13,5,6*s,-11,5,6*s,FASTENER);
        for (int i=1;i<=7;i++) {
            int cap=8+Math.clamp(i-2,0,4),z=i*s;
            p.fill(-12,i<5?7:5,z,-11,cap-1,z,i==3 || i==6?GIRDER:TILE);
            p.fill(-13,cap,z,-11,cap,z,Blocks.SMOOTH_QUARTZ);
            if (i>=5) p.put(-13,cap-1,z,FASTENER);
        }
        p.fill(-13,6,5*s,-13,9,5*s,GIRDER);
        p.fill(-13,6,7*s,-13,9,7*s,SHIELD);
        p.put(-13,8,6*s,LIGHT);
    }

    private static void radiator(LunarPlot p,int x,int z) {
        var fins=LunarMaterials.block("radiator_fin").defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING,z<0?Direction.NORTH:Direction.SOUTH);
        p.fill(x,1,z,x+4,1,z,GIRDER);
        for (int i=0;i<=4;i++) {
            int top=i==2?4:3;
            p.fill(x+i,2,z,x+i,top-1,z,i==0 || i==4?TILE:Blocks.POLISHED_BASALT);
            p.put(x+i,top,z,fins);
        }
    }

    // 橙玻璃采光脊两端抬高，两列陶管的侧口向外开在肋架之上
    private static void vents(LunarPlot p) {
        for (int s:new int[]{-1,1}) {
            int z=3*s;
            p.fill(1,7,z,5,7,z,GIRDER);
            for (int x:new int[]{1,5}) {
                p.put(x,8,z,FASTENER);
                p.put(x,9,z,Blocks.POLISHED_BLACKSTONE_SLAB);
            }
            p.fill(2,8,z,4,8,z,LunarMaterials.block("radiator_fin").defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING,s<0?Direction.NORTH:Direction.SOUTH));
            p.fill(-5,2,5*s,-1,3,5*s,Blocks.ORANGE_STAINED_GLASS);
            p.fill(-5,4,5*s,-1,4,5*s,SHIELD);
            p.fill(-5,1,5*s,-1,1,5*s,GIRDER);
        }
        p.clear(-4,1,5,-2,3,5);
        p.fill(-5,1,-6,-1,1,-6,TILE);
        p.put(-3,2,-6,Blocks.STONECUTTER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.SOUTH));
        p.put(-5,2,-6,LunarMaterials.block("flow_crust"));
        p.put(-1,2,-6,MoonRocks.block("gangli_volcanic_glass"));
    }

    private static void landingFrame(LunarPlot p) {
        // 北侧的着陆残架仅保留脚垫、转轴与架空舱底，腹下可穿行
        for (int x:new int[]{1,5}) for (int z:new int[]{-8,-4}) {
            p.put(x,1,z,GIRDER);
            p.put(x,2,z,FASTENER);
            p.fill(Math.min(x,3),3,z,Math.max(x,3),3,z,SHIELD);
            p.fill(x,3,Math.min(z,-6),x,3,Math.max(z,-6),SHIELD);
        }
        p.fill(2,3,-7,4,3,-5,Blocks.CHISELED_TUFF_BRICKS);
        p.fill(2,4,-7,4,4,-5,GIRDER);
        p.put(3,3,-6,LIGHT);
        for (int x:new int[]{2,4}) p.put(x,5,-6,Blocks.POLISHED_BLACKSTONE_SLAB);
        p.cache(4,1,-7,Direction.SOUTH);
    }

    private static void workshop(LunarPlot p) {
        // 南侧的检修间朝向旧舱架，台前留出三格宽的通道
        p.fill(-6,1,9,0,4,9,TILE);
        p.fill(-6,4,5,0,4,8,SHIELD);
        p.fill(-5,2,9,-1,3,9,Blocks.ORANGE_STAINED_GLASS);
        for (int x:new int[]{-6,0}) {
            p.fill(x,1,6,x,3,8,GIRDER);
            p.fill(x,2,6,x,3,8,Blocks.GLASS);
        }
        for (int x:new int[]{-5,-1}) {
            p.put(x,1,5,TILE);
            p.fill(x,2,5,x,3,5,Blocks.GLASS);
            p.put(x,1,8,Blocks.POLISHED_TUFF_SLAB);
        }
        p.put(-3,4,7,LIGHT);
        p.put(-4,1,8,Blocks.BLAST_FURNACE);
        p.put(-2,1,8,Blocks.CRAFTING_TABLE);
        p.put(-3,1,8,Blocks.SMITHING_TABLE);
        p.fill(-6,5,7,-5,5,8,TILE);
        p.put(-6,6,7,LunarMaterials.block("radiator_fin"));
        p.cache(-3,1,7,Direction.NORTH);
    }

    private static void balcony(LunarPlot p) {
        // 视线越过东侧岛脊，楼梯的高边与上层平台相接
        var step=Blocks.POLISHED_TUFF_STAIRS.defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.EAST);
        for (int x=10;x<=15;x++) {
            int y=x-9;
            if (y>1) p.fill(x,y-1,-1,x,y-1,1,GIRDER);
            p.fill(x,y,-1,x,y,1,step);
            for (int z:new int[]{-2,2}) {
                if (x==12 || x==15) p.fill(x,0,z,x,y-1,z,GIRDER);
                p.put(x,y,z,TILE);
                p.put(x,y+1,z,SHIELD);
            }
        }
        p.fill(16,6,-3,20,6,3,TILE);
        for (int s:new int[]{-1,1}) {
            int z=3*s;
            for (int x:new int[]{16,19}) p.fill(x,0,z,x,4,z,GIRDER);
            p.fill(16,5,z,20,5,z,Blocks.DEEPSLATE_TILES);
            p.fill(16,7,z,20,8,z,Blocks.GLASS);
            p.put(16,7,z,LIGHT);
            p.put(16,7,2*s,SHIELD);
            p.fill(18,9,z,20,9,z,TILE);
            p.put(19,10,z,Blocks.POLISHED_BLACKSTONE_SLAB);
        }
        p.fill(20,6,-2,20,8,2,Blocks.GLASS);
        p.fill(20,9,-2,20,9,2,GIRDER);
        p.put(20,9,0,LIGHT);
        p.cache(19,7,2,Direction.NORTH);
    }

    static void outpost(LunarPlot p) {
        // 西端锚在干岸上，两根下弦梁向东悬挑，收窄的舷侧包到观测窗两角
        Block anchor=MoonRocks.block("gangli_lava_breccia");
        p.clear(-8,1,-1,-7,5,1);
        p.fill(-8,0,-1,-7,0,1,GIRDER);
        for (int x=-8;x<=-7;x++) for (int z=-1;z<=1;z++) p.support(x,z,anchor);
        for (int x=-6;x<=6;x++) {
            int width=Math.min(5,9-x);
            p.clear(x,1,-width,x,5,width);
            p.fill(x,0,-width,x,0,width,TILE);
            if (x<5) p.fill(x,0,-1,x,0,1,GIRDER);
            for (int z:new int[]{-width,width}) {
                p.put(x,1,z,GIRDER);
                p.put(x,2,z,Blocks.POLISHED_BLACKSTONE_SLAB);
            }
        }
        for (int s:new int[]{-1,1}) {
            int z=3*s;
            for (int x:new int[]{-5,-1}) p.support(x,z,anchor);
            p.fill(-6,1,2*s,-6,2,2*s,SHIELD);
            p.fill(-6,1,z,-6,2,z,GIRDER);
            p.fill(-6,-1,z,6,-1,z,GIRDER);
            for (int i=2;i<=4;i++) p.fill(-1,-i,z,4-i,-i,z,GIRDER);
            p.fill(-4,1,z,-4,4,z,GIRDER);
            p.fill(-4,5,z,0,5,z,Blocks.DEEPSLATE_TILES);
            p.fill(-4,6,z,0,6,z,SHIELD);
            p.put(-4,3,z,LIGHT);
            p.put(5,1,4*s,FASTENER);
            p.put(6,2,z,SHIELD);
            radiator(p,-6,4*s);
        }
        for (int x:new int[]{-4,-2,0}) p.fill(x,6,-2,x,6,2,x==-4?GIRDER:TILE);
        // 台口包一圈足高裙边，东侧透窗下可向下看熔岩，中央通道通往两翼
        for (int s:new int[]{-1,1}) {
            p.fill(0,1,3*s,0,5,3*s,GIRDER);
            p.fill(-3,2,3*s,-1,4,3*s,Blocks.ORANGE_STAINED_GLASS);
            p.fill(-3,1,3*s,-1,1,3*s,TILE);
            p.fill(1,1,5*s,4,1,5*s,SHIELD);
            p.put(3,1,5*s,LIGHT);
            p.fill(3,0,2*s,5,0,2*s,Blocks.GLASS);
            p.fill(-4,6,s,-1,6,s,Blocks.ORANGE_STAINED_GLASS);
        }
        p.put(-3,1,2,Blocks.CARTOGRAPHY_TABLE);
        p.put(-2,1,2,Blocks.STONECUTTER);
        p.put(-1,1,2,LunarMaterials.block("flow_crust"));
        p.fill(6,1,-2,6,2,2,Blocks.GLASS);
        p.cache(-3,1,-2,Direction.SOUTH);
        p.cache(4,1,-4,Direction.SOUTH);
    }
}
