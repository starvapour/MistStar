package cn.miststar;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import static net.minecraft.world.level.block.Blocks.*;

final class ShuanglinSites {
    private static final int[] SIDES={-1,1};
    private static final double RADIUS=19.4;

    private ShuanglinSites() {}

    private static BlockState rib(Direction.Axis axis) {
        return LunarMaterials.block("dome_rib").defaultBlockState().setValue(BlockStateProperties.AXIS,axis);
    }

    static void landmark(LunarPlot p) {
        var comet=LunarMaterials.block("comet_ice");
        // 门廊突出圆壳，隔离带连同门廊两侧的斜角一起向外延伸
        for (int x=-25;x<=25;x++) for (int z=-25;z<=25;z++) {
            int r=x*x+z*z,a=Math.abs(x),b=Math.abs(z);
            if (r>25.25*25.25 && (a-19)*(a-19)+Math.max(0,b-2)*Math.max(0,b-2)>36) continue;
            if (r>=19*19) p.put(x,0,z,comet);
            if (r>=100 && r<169 || a>=8 && b<=2) {
                boolean edge=r<169 && r>=144 || b==2 && a>=12;
                p.put(x,0,z,edge?POLISHED_DIORITE:SMOOTH_STONE);
            }
            if (r>=RADIUS*RADIUS) continue;
            // 邻列中离圆心最远的一列最低，玻璃向下补到该列的顶面
            int top=roof(r),bottom=Math.max(1,roof(r+2*Math.max(a,b)+1));
            boolean beam=a==0 || b==0 || a==b || a==b+1;
            for (int y=bottom;y<=top;y++) {
                if (beam || y==12) {
                    var axis=a>b?Direction.Axis.X:Direction.Axis.Z;
                    if (y==12 && !beam) axis=a>b?Direction.Axis.Z:Direction.Axis.X;
                    p.put(x,y,z,rib(y<11?Direction.Axis.Y:axis));
                } else if (y==1) p.put(x,y,z,POLISHED_ANDESITE);
                else p.put(x,y,z,y<=3 || r<=16?LIGHT_BLUE_STAINED_GLASS:GLASS);
            }
        }
        p.put(0,17,0,SEA_LANTERN);
        for (int s:SIDES) {
            vestibule(p,s);
            gallery(p,s);
            p.put(0,0,11*s,SEA_LANTERN);
            for (int t:SIDES) {
                p.put(8*s,0,8*t,SEA_LANTERN);
                p.fill(13*s,1,13*t,13*s,5,13*t,rib(Direction.Axis.Y));
                p.put(13*s,3,13*t,SEA_LANTERN);
                landingLeg(p,s,t);
            }
        }
        lander(p);
    }

    // 冰芯与角砾标本分置环道两侧，中间留出观舱的长凳
    private static void gallery(LunarPlot p,int side) {
        int z=14*side;
        p.fill(-6,0,z-1,6,0,z+1,POLISHED_DIORITE);
        p.fill(-1,1,z,1,1,z,stair(POLISHED_ANDESITE_STAIRS,side<0?Direction.NORTH:Direction.SOUTH));
        for (int hand:SIDES) {
            int x=5*hand;
            var sample=side<0 ? hand<0?LunarMaterials.block("comet_ice"):BLUE_ICE
                    : MoonRocks.block(hand<0?"shuanglin_breccia":"shuanglin_ice_bearing_rock");
            p.put(x,1,z,LunarMaterials.block("lander_panel"));
            p.put(x,2,z,sample);
            p.put(x,3,z,GLASS);
            p.put(x,4,z,SMOOTH_QUARTZ_SLAB);
            p.put(x,0,z-side,SEA_LANTERN);
            p.put(2*hand,1,z,POLISHED_DIORITE_SLAB);
        }
        // 两端标本柜各配一箱采样用品，朝环道开盖，长凳两侧各留一条过道
        p.cache(4*side,1,z,side<0?Direction.SOUTH:Direction.NORTH);
    }

    private static int roof(int distanceSquared) {
        return (int)Math.ceil(17*Math.sqrt(Math.max(0,1-distanceSquared/(RADIUS*RADIUS))));
    }

    private static void vestibule(LunarPlot p,int side) {
        // 双向敞廊与内侧环道相接，冰面上可由两端直行出入
        for (int i=16;i<=19;i++) {
            int x=i*side;
            boolean arch=i==16 || i==19;
            p.clear(x,1,-1,x,3,1);
            p.fill(x,4,-2,x,4,2,arch?rib(Direction.Axis.Z):LIGHT_BLUE_STAINED_GLASS.defaultBlockState());
            for (int s:SIDES) {
                p.fill(x,1,s*2,x,3,s*2,arch?rib(Direction.Axis.Y):LIGHT_BLUE_STAINED_GLASS.defaultBlockState());
                if (arch) p.put(x,1,s*2,POLISHED_ANDESITE);
            }
        }
        p.fill(19*side,5,-1,19*side,5,1,POLISHED_DIORITE_SLAB);
        p.put(19*side,4,0,SEA_LANTERN);
        for (int s:SIDES) {
            p.put(19*side,2,3*s,CYAN_CONCRETE);
            for (int i=10;i<=22;i+=4) p.put(i*side,0,s*2,i==22?SEA_LANTERN:CYAN_CONCRETE);
        }
    }

    private static void landingLeg(LunarPlot p,int sx,int sz) {
        // 十字缓冲垫与两根收向舱底的斜撑
        int x=6*sx,z=6*sz;
        p.fill(x-1,1,z,x+1,1,z,POLISHED_DEEPSLATE_SLAB);
        p.fill(x,1,z-1,x,1,z+1,POLISHED_DEEPSLATE_SLAB);
        p.put(x,1,z,POLISHED_DEEPSLATE);
        p.put(x,2,z,LunarMaterials.block("landing_shoe").defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING,sx<0?Direction.EAST:Direction.WEST));
        p.put(x,3,z,rib(Direction.Axis.Y));
        for (int i=0;i<3;i++) {
            int a=sx*(6-i),b=sz*(6-i),y=i+2;
            p.put(a-sx,y+1,b,rib(Direction.Axis.X));
            p.put(a,y+1,b-sz,rib(Direction.Axis.Z));
            p.put(a-sx,y+1,b-sz,i==1?CHISELED_TUFF:LunarMaterials.block("lander_panel"));
            if (i<2) p.put(a-sx,y+2,b-sz,POLISHED_DIORITE);
        }
    }

    private static BlockState stair(Block block,Direction facing) {
        return block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,facing);
    }

    private static void lander(LunarPlot p) {
        var panel=LunarMaterials.block("lander_panel");
        // 悬空喷口、隔热底盘与削角舱体
        p.fill(-1,2,-1,1,2,1,POLISHED_BLACKSTONE);
        p.put(0,2,0,CHISELED_POLISHED_BLACKSTONE);
        p.fill(-1,3,-1,1,3,1,POLISHED_BASALT);
        for (int x=-3;x<=3;x++) for (int z=-3;z<=3;z++) {
            int a=Math.abs(x),b=Math.abs(z);
            if (a+b>5) continue;
            boolean wall=a==3 || b==3;
            p.put(x,4,z,wall?POLISHED_DEEPSLATE:panel);
            if (wall) {
                p.fill(x,5,z,x,7,z,panel);
                if (a+b<=4) p.put(x,6,z,CYAN_STAINED_GLASS);
                else p.put(x,5,z,ORANGE_TERRACOTTA);
            }
            p.put(x,8,z,wall?LIGHT_GRAY_CONCRETE:panel);
            if (a+b<=3 && a<=2 && b<=2) p.put(x,9,z,a+b<=1?LIGHT_BLUE_STAINED_GLASS:WHITE_CONCRETE);
        }
        p.put(0,8,0,SEA_LANTERN);
        for (int s:SIDES) {
            // 两侧储罐和外露的箍带
            p.fill(-1,5,4*s,1,7,4*s,POLISHED_DIORITE);
            p.fill(-1,6,4*s,1,6,4*s,ORANGE_TERRACOTTA);
            p.fill(-1,8,4*s,1,8,4*s,SMOOTH_QUARTZ_SLAB);
            for (int t:SIDES) {
                p.put(3*t,4,3*s,panel);
                p.put(3*t,5,3*s,rib(Direction.Axis.Y));
            }
            p.put(0,5,s,stair(POLISHED_DEEPSLATE_STAIRS,Direction.WEST));
            p.put(2,5,s,stair(POLISHED_ANDESITE_STAIRS,Direction.EAST));
            p.put(3,7,s,CYAN_STAINED_GLASS);
        }
        p.put(3,7,0,CYAN_STAINED_GLASS);
        p.put(2,5,0,CHISELED_TUFF_BRICKS);
        p.put(2,6,0,LIGHT_BLUE_STAINED_GLASS_PANE.defaultBlockState()
                .setValue(BlockStateProperties.NORTH,true).setValue(BlockStateProperties.SOUTH,true));
        p.put(2,5,2,POLISHED_DEEPSLATE);
        p.put(2,6,2,CARTOGRAPHY_TABLE);
        p.put(1,10,0,CHISELED_TUFF);
        p.put(1,11,0,LIGHTNING_ROD);
        p.cache(2,5,-2,Direction.WEST);
        p.cache(-2,5,2,Direction.NORTH);

        // 西舱口的踏步升至舱底面，扶手留在三格通道以外
        p.clear(-3,5,-1,-3,7,1);
        p.fill(-4,4,-2,-4,4,2,POLISHED_ANDESITE);
        for (int i=0;i<4;i++) {
            int x=i-8;
            if (i>0) p.fill(x,i,-1,x,i,1,POLISHED_ANDESITE);
            p.fill(x,i+1,-1,x,i+1,1,stair(POLISHED_ANDESITE_STAIRS,Direction.EAST));
            for (int s:SIDES) {
                if (i>0) p.put(x,i,2*s,POLISHED_ANDESITE);
                p.put(x,i+1,2*s,POLISHED_DIORITE);
                p.put(x,i+2,2*s,SMOOTH_QUARTZ_SLAB);
            }
        }
    }

    static void outpost(LunarPlot p) {
        Block iceRock=MoonRocks.block("shuanglin_ice_bearing_rock");
        var panel=LunarMaterials.block("lander_panel");
        // 用原地高程包住舱缘和西侧入口，东面第十五格仍留给冰层取样
        for (int x=-16;x<=14;x++) for (int z=-12;z<=12;z++) {
            int a=Math.max(0,Math.abs(x)-8),b=Math.max(0,Math.abs(z)-6);
            if (a*a+b*b<=33 || x<=-10 && (x+10)*(x+10)+Math.max(0,Math.abs(z)-2)*Math.max(0,Math.abs(z)-2)<=33) p.shieldIce(x,z);
        }
        // 后舱升高两层，前舱的低窗对着东侧的天然冰盖
        for (int x=-8;x<=8;x++) for (int z=-6;z<=6;z++) {
            int a=Math.abs(x),b=Math.abs(z);
            if (a+b>12) continue;
            boolean rim=a==8 || b==6 || a+b==12;
            boolean frame=x==-6 || x==-2 || x==2 || x==6;
            int h=5+(x<=0 && b<=4?1:0)+(x<0 && b<=3?1:0);
            p.clear(x,1,z,x,h-1,z);
            p.put(x,0,z,rim?iceRock:SMOOTH_STONE);
            if (rim || frame && b==4) p.support(x,z,iceRock);
            if (rim) {
                p.fill(x,1,z,x,h-1,z,frame?panel:WHITE_CONCRETE);
                if (!frame && b!=4) p.fill(x,2,z,x,3,z,LIGHT_BLUE_STAINED_GLASS);
            }
            p.put(x,h,z,frame?rib(Direction.Axis.Z):panel.defaultBlockState());
            if (h==6) p.put(x,5,z,CYAN_STAINED_GLASS);
            if (h==7 && (x==-1 || b==3)) p.put(x,6,z,CYAN_STAINED_GLASS);
        }
        p.clear(-8,1,-1,-8,3,1);
        p.fill(-8,4,-2,-8,4,2,rib(Direction.Axis.Z));
        p.put(-8,4,0,SEA_LANTERN);
        for (int s:SIDES) {
            p.fill(-8,1,2*s,-8,3,2*s,rib(Direction.Axis.Y));
            for (int x=-6;x<=6;x+=4) {
                p.fill(x,1,5*s,x,4,5*s,rib(Direction.Axis.Y));
                p.put(x,1,5*s,POLISHED_ANDESITE);
                p.put(x,0,2*s,x==-2 || x==6?SEA_LANTERN:CYAN_CONCRETE);
            }
            p.fill(-2,1,3*s,-2,3,3*s,POLISHED_ANDESITE);
            p.put(-2,4,3*s,SEA_LANTERN);
            p.fill(-2,5,3*s,-2,6,3*s,panel);
            p.fill(3,1,3*s,5,1,3*s,POLISHED_ANDESITE);
            p.put(4,2,3*s,stair(POLISHED_DEEPSLATE_STAIRS,s<0?Direction.NORTH:Direction.SOUTH));
            p.fill(-1,0,4*s,5,0,4*s,LIGHT_BLUE_STAINED_GLASS);
            p.fill(1,4,4*s,4,4,4*s,SMOOTH_QUARTZ_SLAB.defaultBlockState()
                    .setValue(BlockStateProperties.SLAB_TYPE,SlabType.TOP));
            p.put(-4,4,4*s,SEA_LANTERN);
            p.put(-4,5,4*s,SMOOTH_QUARTZ_SLAB);
        }
        p.fill(7,2,-2,8,3,2,LIGHT_BLUE_STAINED_GLASS);
        p.fill(7,1,-2,7,1,2,POLISHED_DIORITE);
        p.fill(7,4,-2,7,4,2,POLISHED_ANDESITE);
        // 进门右侧是制图台，样品和背光观察窗排成一条横带
        p.put(-5,1,3,CRAFTING_TABLE);
        p.put(-4,1,3,CARTOGRAPHY_TABLE);
        p.put(-3,1,3,POLISHED_DIORITE);
        p.put(-3,2,3,LunarMaterials.block("comet_ice"));
        p.fill(-6,1,-4,-3,1,-4,panel);
        p.put(-5,2,-4,MoonRocks.block("shuanglin_breccia"));
        p.put(-3,2,-4,MoonRocks.block("shuanglin_ice_bearing_rock"));
        p.fill(-6,3,-4,-3,3,-4,POLISHED_DIORITE_SLAB);
        receiver(p);
        p.cache(-4,1,-3,Direction.SOUTH);
        p.cache(2,1,3,Direction.NORTH);

        // 门外保留平直的主道，侧缘分别接入较高和较低的冰面
        for (int x=-10;x<=-9;x++) for (int z=-2;z<=2;z++) {
            int y=x==-10 && z==2?-1:x==-10 && z==-2?1:0;
            p.clear(x,y+1,z,x,3,z);
            p.support(x,z,iceRock);
            if (y==1) p.put(x,0,z,iceRock);
            p.put(x,y,z,Math.abs(z)==2?POLISHED_DIORITE:SMOOTH_STONE);
        }
    }

    private static void receiver(LunarPlot p) {
        // 观测站的碟面随观察窗朝东，接收头探出舱顶
        p.put(-4,8,0,rib(Direction.Axis.Y));
        p.fill(-5,9,-1,-5,11,1,POLISHED_DIORITE);
        p.fill(-4,9,-1,-4,9,1,LunarMaterials.block("lander_panel"));
        p.fill(-4,11,-1,-4,11,1,SMOOTH_QUARTZ_SLAB);
        for (int s:SIDES) {
            p.put(-4,10,s,WHITE_CONCRETE);
            p.put(-4,10,2*s,SMOOTH_QUARTZ_SLAB);
        }
        p.put(-4,10,0,CYAN_CONCRETE);
        p.put(-3,10,0,LIGHTNING_ROD.defaultBlockState().setValue(BlockStateProperties.FACING,Direction.EAST));
    }
}
