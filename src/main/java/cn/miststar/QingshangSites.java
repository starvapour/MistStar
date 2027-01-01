package cn.miststar;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LightningRodBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import static net.minecraft.world.level.block.Blocks.*;

final class QingshangSites {
    private static final int[] SIDES={-1,1};
    static final List<BlockPos> VENTS=List.of(new BlockPos(10,3,-8),new BlockPos(20,3,-8),new BlockPos(10,3,-18));

    private QingshangSites() {}

    private static Block cladding() { return LunarMaterials.block("spire_cladding"); }
    private static Block paving() { return LunarMaterials.block("service_paver"); }

    static void landmark(LunarPlot p) {
        // 从塔基分出两条检修道，西侧玻璃门廊单独引向地下
        p.fill(-28,0,-5,11,0,-3,POLISHED_TUFF);
        p.fill(-28,0,-4,10,0,-4,paving());
        p.fill(-28,0,-3,-26,0,2,POLISHED_TUFF);
        p.fill(6,0,-4,8,0,6,paving());
        p.fill(9,0,-19,11,0,-4,POLISHED_TUFF);
        p.fill(10,0,-9,20,0,-7,POLISHED_TUFF);
        p.fill(10,0,-19,10,0,-4,paving());
        p.fill(10,0,-8,20,0,-8,paving());
        for (int x=-27;x<=5;x+=4) p.put(x,0,-5,SEA_LANTERN);
        for (int x:new int[]{-17,-5,3}) {
            p.fill(x,1,-6,x,3,-6,cladding());
            p.put(x,4,-6,SEA_LANTERN);
            p.fill(x,5,-6,x,5,-5,POLISHED_TUFF_SLAB);
        }
        tower(p,7,8);
        for (var v:VENTS) vent(p,v.getX(),v.getZ());
        cavern(p);
        p.passage();
        descent(p);
        archive(p);
    }

    private static void tower(LunarPlot p,int x,int z) {
        // 银白塔壁逐段收束，四面接闪箍之间只露出一线紫色内芯
        p.fill(x-5,-8,z-5,x+5,0,z+5,TUFF_BRICKS);
        int bottom=1,r=5;
        for (int top:new int[]{9,23,44,66,88,99}) {
            p.fill(x-r,top,z-r,x+r,top,z+r,POLISHED_TUFF);
            p.fill(x,bottom,z,x,top,z,cladding());
            if (r==0) break;
            for (int s:SIDES) {
                for (int i=-r;i<=r;i++) {
                    if (r>2 && Math.abs(i)==r) continue;
                    var panel=i==0?PURPLE_STAINED_GLASS:Math.abs(i)==r-1?WHITE_CONCRETE:cladding();
                    p.fill(x+s*r,bottom,z+i,x+s*r,top-1,z+i,panel);
                    p.fill(x+i,bottom,z+s*r,x+i,top-1,z+s*r,panel);
                }
                for (int y=bottom;y<=top;y+=5) {
                    p.put(x+s*r,y,z,SEA_LANTERN);
                    p.put(x,y,z+s*r,SEA_LANTERN);
                }
                p.put(x+s*r,top,z,CHISELED_TUFF);
                p.put(x,top,z+s*r,CHISELED_TUFF);
                // 中段的窄肋环抱发光芯，四角斜切不露出白色塔心
                if (r>=2) {
                    int belt=top-3;
                    p.fill(x+s*r,belt,z-r+1,x+s*r,belt,z+r-1,POLISHED_DEEPSLATE);
                    p.fill(x-r+1,belt,z+s*r,x+r-1,belt,z+s*r,POLISHED_DEEPSLATE);
                    p.put(x+s*r,belt,z,SEA_LANTERN);
                    p.put(x,belt,z+s*r,SEA_LANTERN);
                    for (int t:SIDES) p.fill(x+s*(r-1),bottom,z+t*(r-1),x+s*(r-1),top-1,z+t*(r-1),cladding());
                }
                for (int i=1;i<=2;i++) {
                    p.fill(x+s*(r+i),bottom-1,z,x+s*(r+i),bottom+5-3*i,z,POLISHED_DIORITE);
                    p.fill(x,bottom-1,z+s*(r+i),x,bottom+5-3*i,z+s*(r+i),POLISHED_DIORITE);
                }
            }
            bottom=top+1;
            r--;
        }
        for (int s:SIDES) for (int i=1;i<=3;i++) {
            int offset=(5+i)*s,h=11-3*i;
            p.fill(x+offset,0,z-1,x+offset,h,z+1,POLISHED_TUFF);
            p.fill(x-1,0,z+offset,x+1,h,z+offset,POLISHED_TUFF);
            p.fill(x+offset,1,z,x+offset,h,z,cladding());
            p.fill(x,1,z+offset,x,h,z+offset,cladding());
            p.put(x+offset,h,z,SEA_LANTERN);
            p.put(x,h,z+offset,SEA_LANTERN);
        }
        // 塔底的四角馈线接入地表汇流座
        for (int a:SIDES) for (int b:SIDES) {
            int xx=x+6*a,zz=z+6*b;
            p.fill(xx-1,0,zz-1,xx+1,1,zz+1,TUFF_BRICKS);
            p.fill(xx,2,zz,xx,5,zz,cladding());
            p.put(xx,3,zz,PURPLE_STAINED_GLASS);
            p.put(xx,6,zz,SEA_LANTERN);
            p.put(xx,7,zz,POLISHED_BLACKSTONE_SLAB);
            p.put(xx-a,5,zz,cladding());
            p.put(xx-a,5,zz-b,cladding());
            p.put(xx-a,5,zz-2*b,cladding());
        }
        p.put(x,100,z,LIGHTNING_ROD.defaultBlockState().setValue(LightningRodBlock.FACING,Direction.UP));
    }

    private static void vent(LunarPlot p,int x,int z) {
        var rock=LunarMaterials.block("vent_tuff");
        p.fill(x-4,0,z-4,x+4,0,z+4,rock);
        p.fill(x-3,0,z-3,x+3,1,z+3,POLISHED_TUFF);
        p.fill(x-2,-11,z-2,x+2,2,z+2,TUFF_BRICKS);
        p.clear(x-1,-10,z-1,x+1,2,z+1);
        p.fill(x-1,-11,z-1,x+1,-11,z+1,PURPLE_STAINED_GLASS);
        p.put(x,-12,z,SEA_LANTERN);
        p.fill(x-2,3,z-2,x+2,3,z+2,POLISHED_BLACKSTONE);
        p.fill(x-1,3,z-1,x+1,3,z+1,WAXED_WEATHERED_COPPER_GRATE);
        var collar=LunarMaterials.block("vent_collar");
        for (int s:SIDES) {
            p.put(x+s*2,3,z,collar);
            p.put(x,3,z+s*2,collar);
            p.put(x+s*2,2,z,PURPLE_STAINED_GLASS);
            p.put(x,2,z+s*2,PURPLE_STAINED_GLASS);
            p.put(x+s*3,1,z,stair(s<0?Direction.EAST:Direction.WEST));
            p.put(x,1,z+s*3,stair(s<0?Direction.SOUTH:Direction.NORTH));
        }
        for (int a:SIDES) for (int b:SIDES) {
            p.fill(x+a*2,1,z+b*2,x+a*2,4,z+b*2,cladding());
            p.put(x+a*3,1,z+b*3,CHISELED_TUFF);
        }
    }

    private static void cavern(LunarPlot p) {
        // 先封闭岩腔，后嵌入透明梯廊，保留上下空隙和向外观察的视野
        var rock=MoonRocks.block("qingshang_moon_rock");
        p.clear(-13,-54,-15,15,-31,15);
        p.fill(-14,-55,-16,16,-55,16,rock);
        p.fill(-14,-30,-16,16,-30,16,rock);
        p.fill(-14,-54,-15,-14,-31,15,rock);
        p.fill(16,-54,-15,16,-31,15,rock);
        for (int s:SIDES) {
            p.fill(-14,-54,16*s,16,-31,16*s,rock);
            for (int x=-11;x<=13;x+=6) {
                p.fill(x,-54,15*s,x,-31,15*s,POLISHED_DEEPSLATE);
                p.fill(x,-54,14*s,x,-52,14*s,DEEPSLATE_TILES);
                p.put(x,-51,14*s,SEA_LANTERN);
                p.fill(x,-32,14*s,x,-31,14*s,SMOOTH_STONE);
                p.put(x,-33,14*s,SEA_LANTERN);
            }
            p.fill(15,-54,8*s,15,-31,8*s,DEEPSLATE_TILES);
            p.fill(15,-44,8*s,15,-41,8*s,SEA_LANTERN);
            // 舷窗外两条封闭支管沿洞壁上行，留出悬浮舱与基岩之间的空隙
            p.fill(-13,-53,11*s,13,-53,11*s,cladding());
            p.fill(-13,-52,11*s,13,-52,11*s,PURPLE_STAINED_GLASS);
            p.fill(13,-53,11*s,13,-31,11*s,cladding());
            for (int x=-12;x<=12;x+=6) {
                p.fill(x,-54,11*s,x,-51,11*s,POLISHED_DEEPSLATE);
                p.put(x,-52,10*s,SEA_LANTERN);
            }
        }
    }

    private static BlockState stair(Direction up) {
        return POLISHED_TUFF_STAIRS.defaultBlockState().setValue(StairBlock.FACING,up);
    }

    private static void descent(LunarPlot p) {
        p.fill(-28,0,-2,-20,6,2,GLASS);
        p.clear(-28,1,-1,-21,5,1);
        p.fill(-28,0,-1,-21,0,1,paving());
        p.fill(-27,6,-2,-27,6,2,WHITE_CONCRETE);
        p.fill(-23,0,1,-21,0,1,POLISHED_DIORITE);
        for (int s:SIDES) {
            p.fill(-27,0,2*s,-27,5,2*s,cladding());
            p.put(-27,4,2*s,SEA_LANTERN);
            p.put(-22+s,0,1,SEA_LANTERN);
            p.fill(-28,1,3*s,-28,3,3*s,POLISHED_TUFF);
            p.put(-28,4,3*s,PURPLE_STAINED_GLASS);
            p.put(-28,5,2*s,cladding());
            p.put(-28,5,3*s,cladding());
        }
        // 两次折返各有三格深的平台，首尾两段在同一列错层通过
        flight(p,-22,0,2,1,12);
        landing(p,-12,15);
        flight(p,-16,-12,13,-1,27);
        landing(p,-39,-15);
        // 第二处折返台的检修补给不作图鉴标记，扫描它不能代替进入档案厅
        p.cache(-19,-38,-16,Direction.SOUTH,false);
        flight(p,-22,-39,-13,1,9);
        p.fill(-24,-48,-4,-20,-43,2,GLASS);
        p.clear(-23,-47,-4,-21,-44,1);
        p.fill(-23,-48,-4,-21,-48,1,SMOOTH_STONE);
        p.put(-22,-48,0,SEA_LANTERN);
        // 廊底白边与连续暗扶手夹出步道，玻璃仅在视线高度保留
        p.fill(-20,-48,-2,-8,-43,2,GLASS);
        p.clear(-20,-47,-1,-8,-44,1);
        p.fill(-20,-48,0,-8,-48,0,paving());
        for (int s:SIDES) {
            p.fill(-20,-48,s,-8,-48,s,WHITE_CONCRETE);
            p.fill(-20,-47,2*s,-8,-47,2*s,POLISHED_BLACKSTONE);
            p.fill(-20,-43,2*s,-8,-43,2*s,SMOOTH_STONE);
            for (int x=-20;x<=-8;x+=4) {
                p.put(x,-48,s,SEA_LANTERN);
                p.put(x,-43,2*s,SEA_LANTERN);
            }
            // 门前最后两格向两侧退开，玻璃不能挡住两处触点
            p.fill(-9,-48,2*s,-8,-48,2*s,paving());
            p.clear(-9,-47,2*s,-8,-44,2*s);
            p.fill(-9,-48,3*s,-8,-43,3*s,GLASS);
            p.fill(-9,-47,3*s,-8,-47,3*s,POLISHED_BLACKSTONE);
            p.fill(-9,-43,3*s,-8,-43,3*s,cladding());
        }
    }

    private static void flight(LunarPlot p,int x,int y,int z,int dir,int count) {
        var step=stair(dir>0?Direction.NORTH:Direction.SOUTH);
        for (int i=0;i<count;i++) {
            int h=y-i,d=z+dir*i;
            p.fill(x-1,h-1,d,x+1,h-1,d,TUFF_BRICKS);
            p.fill(x-1,h,d,x+1,h,d,step);
            p.clear(x-1,h+1,d,x+1,h+4,d);
            p.fill(x-1,h+5,d,x+1,h+5,d,GLASS);
            for (int s:SIDES) {
                int a=x+2*s;
                p.fill(a,h-1,d,a,h,d,POLISHED_TUFF);
                p.put(a,h+1,d,i%4==0?SEA_LANTERN:WHITE_CONCRETE);
                p.fill(a,h+2,d,a,h+4,d,GLASS);
                p.put(a,h+5,d,SMOOTH_STONE);
            }
        }
    }

    private static void landing(LunarPlot p,int y,int z) {
        p.fill(-24,y,z-1,-14,y+5,z+1,GLASS);
        p.clear(-23,y+1,z-1,-15,y+4,z+1);
        p.fill(-23,y,z-1,-15,y,z+1,SMOOTH_STONE);
        int end=z+2*Integer.signum(z),inner=z-2*Integer.signum(z);
        p.fill(-24,y,end,-14,y+5,end,TUFF_BRICKS);
        p.fill(-20,y,inner,-18,y+5,inner,SMOOTH_STONE);
        for (int x=-22;x<=-16;x+=3) {
            p.put(x,y,z,SEA_LANTERN);
            p.put(x,y+3,end,SEA_LANTERN);
        }
    }

    private static void archive(LunarPlot p) {
        // 六面先连成暗壳，最后装入门扇、导通纹路和三对灯
        var hull=LunarMaterials.block("module_hull");
        p.fill(-7,-48,-7,7,-48,7,hull);
        p.fill(-7,-37,-7,7,-37,7,hull);
        p.fill(-6,-48,-6,6,-48,6,DEEPSLATE_TILES);
        for (int s:SIDES) {
            p.fill(-7,-47,7*s,7,-38,7*s,hull);
            p.fill(7*s,-47,-6,7*s,-38,6,hull);
            p.fill(-6,-48,s,5,-48,s,paving());
            p.fill(-5,-47,5*s,5,-47,5*s,POLISHED_BLACKSTONE);
            p.fill(-5,-44,5*s,5,-44,5*s,POLISHED_BLACKSTONE);
            for (int x=-4;x<=4;x+=4) p.fill(x-1,-46,5*s,x+1,-45,5*s,BOOKSHELF);
            for (int x=-6;x<=6;x+=4) {
                p.fill(x,-47,5*s,x,-43,5*s,cladding());
                p.fill(x,-42,5*s,x,-39,5*s,POLISHED_DEEPSLATE);
                p.put(x,-41,5*s,PURPLE_STAINED_GLASS);
            }
            p.fill(-6,-38,5*s,6,-38,5*s,POLISHED_BLACKSTONE);
            p.fill(-6,-43,5*s,6,-43,5*s,DEEPSLATE_TILES);
            p.fill(6,-47,2*s,6,-41,2*s,cladding());
            p.put(6,-41,3*s,cladding());
            p.put(6,-41,4*s,cladding());
            p.fill(-2,-47,3*s,2,-47,3*s,POLISHED_TUFF_SLAB);
            p.put(0,-47,3*s,CHISELED_TUFF);
            // 藏书架两端各留一只资料箱，避开通电纹路、掌印和访客的中央通道
            for (int x:new int[]{-4,4}) p.cache(x,-47,4*s,s<0?Direction.SOUTH:Direction.NORTH);
        }
        p.cache(5,-47,0,Direction.WEST);
        LunarSurveyArchive.stage(p);
    }

    static void outpost(LunarPlot p) {
        // 桩基撑住外缘，西侧平台两端分别接上坡和下坡
        p.clear(-14,1,-14,14,4,14);
        p.clear(-15,1,-5,-15,4,5);
        for (int x=-15;x<=14;x++) for (int z=-14;z<=14;z++) {
            if (Math.max(Math.abs(x),Math.abs(z))<=12 || x==-15 && Math.abs(z)>5) continue;
            p.support(x,z,TUFF);
            p.put(x,0,z,Math.abs(x)==13 || Math.abs(z)==13?paving():TUFF);
        }
        for (int i=1;i<=3;i++) {
            p.fill(-15,0,-1-i,-13,i-1,-1-i,TUFF_BRICKS);
            p.fill(-15,i,-1-i,-13,i,-1-i,stair(Direction.NORTH));
            if (i>1) p.clear(-15,2-i,i+1,-13,0,i+1);
            p.fill(-15,-i,i+1,-13,-i,i+1,TUFF_BRICKS);
            p.fill(-15,1-i,i+1,-13,1-i,i+1,stair(Direction.NORTH));
        }
        p.fill(-15,0,-5,-13,3,-5,TUFF_BRICKS);
        p.clear(-15,-2,5,-13,0,5);
        p.fill(-15,-3,5,-13,-3,5,TUFF_BRICKS);
        for (int s:SIDES) {
            p.fill(-12,-7,12*s,12,1,12*s,TUFF_BRICKS);
            p.fill(12*s,-7,-11,12*s,1,11,TUFF_BRICKS);
            p.fill(-12,2,12*s,12,2,12*s,POLISHED_TUFF_SLAB);
            p.fill(12*s,2,-11,12*s,2,11,POLISHED_TUFF_SLAB);
        }
        p.clear(-11,-6,-11,11,0,11);
        p.clear(-12,1,-1,-12,2,1);
        p.fill(-11,-7,-11,11,-7,11,POLISHED_TUFF);
        p.fill(-4,-7,-1,10,-7,1,POLISHED_BLACKSTONE);
        p.fill(0,-7,-1,1,-7,1,MoonRocks.block("qingshang_fault_breccia"));
        for (int i=0;i<7;i++) {
            int x=i-11;
            if (i<6) p.fill(x,-6,-1,x,-1-i,1,TUFF_BRICKS);
            p.fill(x,-i,-1,x,-i,1,stair(Direction.WEST));
            for (int s:SIDES) {
                p.fill(x,-6,2*s,x,1-i,2*s,POLISHED_TUFF);
                p.put(x,1-i,2*s,i%3==0?SEA_LANTERN:SMOOTH_STONE);
            }
        }
        for (int s:SIDES) {
            p.fill(-10,-7,8*s,10,-7,8*s,paving());
            p.fill(-4,-7,2*s,10,-7,2*s,paving());
            for (int a:SIDES) pier(p,10*a,10*s);
            for (int x:new int[]{-2,4,8}) clamp(p,x,s);
        }
        gantry(p);
        p.cache(9,-6,0,Direction.WEST);
        p.cache(5,-6,-7,Direction.NORTH);
    }

    private static void gantry(LunarPlot p) {
        // 沿四个角桩搭两条行车轨，吊架停在东侧，西侧留下连续的露天井口
        for (int s:SIDES) {
            p.fill(-10,4,10*s,10,4,10*s,POLISHED_DEEPSLATE);
            p.fill(-10,5,10*s,10,5,10*s,cladding());
            for (int x:new int[]{-8,-2,4,8}) p.put(x,4,10*s,SEA_LANTERN);
            p.fill(4,6,10*s,6,6,10*s,cladding());
            p.fill(4,6,9*s,6,6,9*s,POLISHED_BLACKSTONE);
            p.fill(4,7,10*s,6,7,10*s,POLISHED_TUFF_SLAB);
            p.fill(-9,-6,5*s,-7,-6,5*s,cladding());
            p.put(-8,-5,5*s,s<0?SMITHING_TABLE:STONECUTTER);
            p.cache(-6,-6,5*s,Direction.EAST);
        }
        p.fill(5,6,-8,5,6,8,POLISHED_BLACKSTONE);
        p.fill(5,7,-9,5,7,9,cladding());
        p.fill(4,5,-4,6,6,-2,cladding());
        p.put(5,5,-2,SEA_LANTERN);
        for (int x:new int[]{4,6}) {
            p.fill(x,2,-3,x,4,-3,CHAIN);
            p.put(x,1,-3,CHISELED_TUFF_BRICKS);
        }
        p.put(5,1,-3,POLISHED_DEEPSLATE);
    }

    private static void pier(LunarPlot p,int x,int z) {
        p.fill(x-1,-6,z-1,x+1,3,z+1,POLISHED_TUFF);
        for (int a:SIDES) for (int b:SIDES) p.fill(x+a,-5,z+b,x+a,2,z+b,cladding());
        p.fill(x,-5,z-1,x,2,z+1,POLISHED_BLACKSTONE);
        p.fill(x-1,3,z-1,x+1,3,z+1,CHISELED_TUFF);
        p.put(x,3,z,SEA_LANTERN);
    }

    private static void clamp(LunarPlot p,int x,int side) {
        int z=side*5;
        p.fill(x-1,-6,z-1,x+1,-4,z+1,TUFF_BRICKS);
        p.fill(x-1,-3,z-1,x+1,-3,z+1,cladding());
        p.fill(x,-6,z-side,x,-4,z-side,POLISHED_BLACKSTONE);
        p.put(x,-5,z-side,SEA_LANTERN);
        p.fill(x,-2,z-1,x,-2,z+1,POLISHED_DIORITE);
        p.put(x,-2,side*3,cladding());
        p.put(x,-1,side*3,CHISELED_TUFF_BRICKS);
    }
}
