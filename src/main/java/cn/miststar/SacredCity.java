package cn.miststar;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import static cn.miststar.NpcRole.*;

final class SacredCity {
    private static final Block WHITE=Blocks.CALCITE, IVORY=Blocks.WHITE_CONCRETE;
    private static final Block GREY=Blocks.POLISHED_ANDESITE, CUT=Blocks.STONE_BRICKS;
    private static final Block DARK=Blocks.DEEPSLATE_TILES, RIB=Blocks.POLISHED_DEEPSLATE;
    private static final Block BLUE=Blocks.CYAN_TERRACOTTA, AQUA=Blocks.CYAN_CONCRETE;
    private static final Block GLASS=Blocks.LIGHT_BLUE_STAINED_GLASS, WINDOW=Blocks.CYAN_STAINED_GLASS;
    private static final Block GOLD=Blocks.YELLOW_TERRACOTTA, CLAY=Blocks.ORANGE_TERRACOTTA;
    private static final Block INSET=Blocks.CHISELED_STONE_BRICKS, EDGE=Blocks.SMOOTH_STONE_SLAB;
    private static final Block LAMP=Blocks.SEA_LANTERN, WATER=Blocks.WATER;
    private static final int[] BOTH={-1,1};

    static void build(CityPlan p) {
        streets(p);
        sun(p);
        entrance(p);
        balance(p);
        library(p);
        stacks(p);
        schools(p);
        apartments(p);
        harbor(p);
        garden(p);
        nursery(p);
        market(p);
        wayfinding(p);
    }

    private static BlockState step(Block stairs,Direction up) {
        return stairs.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,up);
    }

    private static BlockState hatch(Direction facing) {
        return Timber.SEA.block("trapdoor").defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING,facing)
                .setValue(BlockStateProperties.HALF,Half.TOP);
    }

    private static void row(CityPlan p,int x,int y,int z,int radius,Block block) {
        p.fill(x-radius,y,z,x+radius,y,z,block);
    }

    private static void octagon(CityPlan p,int x,int y,int z,int radius,int bevel,Block block) {
        int straight=radius-bevel;
        p.fill(x-radius,y,z-straight,x+radius,y,z+straight,block);
        for (int i=1;i<=bevel;i++) for (int s:BOTH) row(p,x,y,z+s*(straight+i),radius-i,block);
    }

    private static void rim(CityPlan p,int x,int y,int z,int radius,int bevel,Block block) {
        int straight=radius-bevel;
        for (int s:BOTH) {
            row(p,x,y,z+radius*s,straight,block);
            p.fill(x+radius*s,y,z-straight,x+radius*s,y,z+straight,block);
            for (int i=1;i<bevel;i++) for (int t:BOTH)
                p.put(x+s*(radius-i),y,z+t*(straight+i),block);
        }
    }

    private static void arch(CityPlan p,int x,int z,int width,int y,Block stone) {
        for (int s:BOTH) {
            int foot=x+s*width;
            p.fill(foot,1,z,foot,y,z,stone);
            p.put(foot,y-1,z,LAMP);
            p.put(foot-s,y-1,z,stone);
        }
        row(p,x,y,z,width,stone);
    }

    // 八向花瓣由外缘和内缘之间的石材嵌线描出，环街绕过主楼
    private static void streets(CityPlan p) {
        int radius=Math.min(151,p.radius-2);
        for (int z=-radius;z<=radius;z++) {
            int first=-radius;
            Block old=null;
            for (int x=-radius;x<=radius+1;x++) {
                double d=Math.hypot(x,z);
                double margin=radius-9+9*Math.cos(8*Math.atan2(z,x))-d;
                Block now=margin<0?null:margin<1.4?DARK:margin<3?AQUA:margin<5?GREY:Blocks.ANDESITE;
                if (now!=old) {
                    if (old!=null) p.fill(first,0,z,x-1,0,z,old);
                    old=now;
                    first=x;
                }
            }
        }
        for (int r:new int[]{26,66,99}) {
            for (int k=-4;k<=4;k++) {
                int edge=Math.abs(k);
                rim(p,0,0,0,r+k,(r+k)*3/5,edge==4?DARK:edge==3?AQUA:edge==0?IVORY:GREY);
            }
        }
        for (int i=-5;i<=5;i++) {
            int edge=Math.abs(i);
            var b=edge==5?BLUE:edge==4?WHITE:edge==0?AQUA:GREY;
            p.fill(i,0,-149,i,0,149,b);
            p.fill(-149,0,i,149,0,i,b);
        }
        for (int z=-100;z<=100;z++) for (int s:BOTH) {
            row(p,s*z,0,z,5,BLUE);
            row(p,s*z,0,z,4,GREY);
            p.put(s*z,0,z,WHITE);
        }
        for (int s:BOTH) for (int t:BOTH) for (int r=22;r<=96;r+=9)
            p.put(s*r,0,t*r,LAMP);
        for (int d=-140;d<=140;d+=10) for (int s:BOTH) {
            p.put(d,0,s*4,LAMP);
            p.put(s*4,0,d,LAMP);
        }
        for (int i=0;i<32;i++) {
            double a=Math.PI*i/16;
            int x=(int)Math.round(136*Math.cos(a)),z=(int)Math.round(136*Math.sin(a));
            if (Math.abs(x)<12 || Math.abs(z)<12 || z>=70 && z<=86) continue;
            marker(p,x,z,4+i%3);
        }
    }

    private static void marker(CityPlan p,int x,int z,int height) {
        p.put(x,0,z,DARK);
        p.put(x,1,z,INSET);
        p.fill(x,2,z,x,height-1,z,Blocks.STONE_BRICK_WALL);
        p.put(x,height,z,LAMP);
        p.put(x,height+1,z,EDGE);
    }

    private static void sun(CityPlan p) {
        // 维护楼首层四面开放，八根肋柱向上收束为线缆井
        octagon(p,0,0,0,20,9,RIB);
        octagon(p,0,0,0,18,8,GREY);
        for (int y:new int[]{0,7,14,20}) {
            int r=15-y/4;
            octagon(p,0,y,0,r,r/2,BLUE);
            octagon(p,0,y,0,r-1,r/2,IVORY);
            if (y>0) {
                rim(p,0,y-1,0,r-1,r/2,AQUA);
                for (int s:BOTH) p.fill(s*6-1,y,-1,s*6+1,y,1,WATER);
            }
            for (int s:BOTH) for (int t:BOTH) {
                p.put(s*(r-3),y,3*t,LAMP);
                p.put(3*t,y,s*(r-3),LAMP);
            }
        }
        for (int y=1;y<=25;y++) {
            int r=13-y/4;
            for (int s:BOTH) for (int t:BOTH) {
                var stripe=y%7==0?GOLD:RIB;
                p.fill(r*s-1,y,t*5-1,r*s+1,y,t*5+1,stripe);
                p.fill(t*5-1,y,r*s-1,t*5+1,y,r*s+1,stripe);
                p.put((r+1)*s,y,t*5,y%5==0?LAMP:AQUA);
                p.put(t*5,y,(r+1)*s,y%5==0?LAMP:AQUA);
            }
        }
        for (int s:BOTH) {
            p.fill(s*2,1,-2,s*2,35,2,GLASS);
            p.fill(-1,1,s*2,1,35,s*2,WINDOW);
            for (int t:BOTH) p.fill(s*2,1,t*2,s*2,36,t*2,RIB);
        }
        p.fill(0,0,0,0,38,0,LAMP);
        for (int y:new int[]{5,12,19,24,28,32,35}) {
            int r=y==24?7:y<22?3:4;
            octagon(p,0,y,0,r,2,y==24?RIB:BLUE);
            rim(p,0,y,0,r,2,y==24?GOLD:IVORY);
            p.put(0,y,0,LAMP);
        }
        // 白光包围悬在缆顶的球壳，球外保留水层
        for (int dy=-7;dy<=7;dy++) for (int dz=-7;dz<=7;dz++) {
            int h=dy*dy+dz*dz;
            if (h>55) continue;
            int extent=(int)Math.sqrt(55-h);
            row(p,0,44+dy,dz,extent,Blocks.WHITE_STAINED_GLASS);
            if (h<=43) row(p,0,44+dy,dz,(int)Math.sqrt(43-h),CityBlocks.sun());
        }
        p.put(0,36,0,CityBlocks.sun());
        for (int s:BOTH) {
            p.fill(7*s-1,1,-9,7*s+1,1,-9,BLUE);
            p.put(7*s,2,-9,GLASS);
        }
        p.site("sacred_sun",0,5,8,23);
        p.job("engineer",0,1,8);
        p.npc(XIHAI_PATROL,6,1,17);
        p.chest(4,1,-8,3,true);
        p.chest(0,15,-6,4,false);
    }

    private static void entrance(CityPlan p) {
        // 分节骨梁前后两排错高，内侧弧面保留完整的来客通道
        for (int z:new int[]{133,140}) {
            int extra=z==133?3:0;
            for (int s:BOTH) {
                p.fill(s*12-2,0,z-2,s*12+2,2,z+2,RIB);
                p.fill(s*12-1,3,z-1,s*12+1,5,z+1,WHITE);
                for (int y=6;y<=17+extra;y++) {
                    int i=y-extra;
                    int x=s*(i<9?12:i<12?11:i<14?10:i<16?8:6);
                    p.fill(x-1,y,z-1,x+1,y,z+1,y%4==0?IVORY:WHITE);
                    if (i>=10 && i%2==0) p.put(x-s*2,y-1,z,WHITE);
                }
                p.put(s*12,2,z+2,LAMP);
                for (int i=0;i<5;i++) {
                    int x=s*(5-i);
                    p.fill(x,17+extra+i/2,z-1,x,19+extra+i/2,z+1,WHITE);
                }
            }
            p.fill(-2,19+extra,z-1,2,21+extra,z+1,IVORY);
            p.put(0,20+extra,z+1,LAMP);
        }
        for (int s:BOTH) {
            p.fill(12*s,6,134,12*s,6,139,IVORY);
            for (int z=134;z<=139;z+=2) {
                p.put(12*s,7,z,WHITE);
                p.put(12*s,8,z,WHITE);
            }
            marker(p,7*s,145,6);
        }
        p.site("sacred_gate",0,2,136,16);
        p.npc(XIHAI_WANDERER,-5,1,136);
        p.npc(XIHAI_CHILD,-1,1,136);
    }

    private static void gear(CityPlan p,int x,int y,int z,int r) {
        for (int dy=-r;dy<=r;dy++) for (int dx=-r;dx<=r;dx++) {
            double d=Math.hypot(dx,dy);
            if (d>r+.3 || d<r-1 && dx!=0 && dy!=0 && Math.abs(dx)!=Math.abs(dy)) continue;
            p.put(x+dx,y+dy,z,d<1.6?GOLD:d<=r-1?BLUE:RIB);
        }
        for (int s:BOTH) for (int i=-1;i<=1;i++) {
            p.put(x+i,y+s*(r+1),z,DARK);
            p.put(x+s*(r+1),y+i,z,DARK);
        }
        p.put(x,y,z,LAMP);
    }

    private static void balance(CityPlan p) {
        int z=108;
        p.fill(-24,0,z-11,24,0,z+12,CUT);
        for (int s:BOTH) {
            p.fill(-23,0,z+s*10,23,0,z+s*10,IVORY);
            p.fill(23*s,0,z-10,23*s,0,z+10,IVORY);
            marker(p,21*s,z+8,5);
            marker(p,21*s,z-8,5);
        }
        p.fill(-5,1,z-2,5,6,z+2,RIB);
        p.fill(-4,2,z+2,4,5,z+2,IVORY);
        p.fill(-2,7,z-1,2,18,z+1,DARK);
        p.fill(-16,18,z-1,16,19,z+1,RIB);
        p.fill(-17,19,z,17,19,z,GOLD);
        gear(p,0,16,z+2,5);
        for (int s:BOTH) {
            gear(p,8*s,18,z+2,3);
            int x=14*s;
            octagon(p,x,1,z,6,3,BLUE);
            rim(p,x,2,z,6,3,GOLD);
            for (int t:BOTH) {
                p.fill(x+5*t,2,z,x+5*t,18,z,GREY);
                for (int y=3;y<=18;y++) {
                    int offset=5-(y-3)/3;
                    p.put(x,y,z+t*offset,GREY);
                    if (y%3==0 && offset>0) p.put(x,y,z+t*(offset-1),GREY);
                }
            }
            p.fill(x-5,18,z,x+5,18,z,RIB);
        }
        // 西盘星系和东盘仰望人群共用一条水平衡梁
        for (int y=3;y<=7;y++) octagon(p,-14,y,z,Math.abs(5-y)==2?1:2,1,y%2==0?LAMP:IVORY);
        p.put(-14,2,z,RIB);
        for (int i=0;i<8;i++) {
            double a=i*Math.PI/4;
            int x=-14+(int)Math.round(4*Math.cos(a)),q=z+(int)Math.round(4*Math.sin(a));
            p.fill(x,2,q,x,2+i%3,q,GLASS);
            p.put(x,3+i%3,q,i%2==0?CLAY:AQUA);
        }
        for (int i=-1;i<=1;i++) {
            int x=14+i*3;
            int q=i==0?z+2:z-1;
            int h=i==0?7:6;
            p.fill(x,2,q,x,h-2,q,BLUE);
            p.fill(x-1,h-2,q,x+1,h-2,q,AQUA);
            p.put(x,h-1,q,WHITE);
            p.put(x,h,q-1,WINDOW);
        }
        p.fill(12,2,z+3,12,7,z+3,WHITE);
        for (int i=-15;i<=15;i+=3) p.put(i,20,z,Blocks.GREEN_TERRACOTTA);
        p.sign(0,2,z+3,Direction.SOUTH,"基本法","Basic Law");
        p.site("sacred_balance",0,2,z+5,21);
        p.job("teacher",0,1,z+7);
        p.npc(XIHAI_CHILD,5,1,z+7);
        p.chest(-4,1,z-3,2,false);
    }

    private static void library(CityPlan p) {
        int z=-48;
        octagon(p,0,0,z,17,7,WHITE);
        rim(p,0,0,z,16,7,AQUA);
        // 晶体向东倾，逐层削去四角，外壳保留交错的纵向采光带
        for (int y=1;y<=38;y++) {
            int x=y/4;
            int r=y<17?10+y/4:Math.max(0,(38-y)*2/3);
            for (int d=-r;d<=r;d++) {
                int w=r-Math.max(0,Math.abs(d)-r/2);
                boolean light=(d==0 || Math.abs(d)==r/2) && y>5 && y<33;
                Block shell=light?GLASS:y%8==0?IVORY:WHITE;
                row(p,x,y,z+d,w,shell);
                if (Math.abs(d)<r-1 && w>2) row(p,x,y,z+d,w-2,WATER);
            }
            if (r>=3) for (int s:BOTH) p.put(x,y,z+s*r,y%6==0?LAMP:IVORY);
        }
        for (int y:new int[]{8,16,24}) {
            int x=y/4,r=y==24?7:9;
            octagon(p,x,y,z,r,4,IVORY);
            rim(p,x,y,z,r,4,AQUA);
            p.fill(x-2,y,z-2,x+2,y,z+2,WATER);
            for (int s:BOTH) {
                p.fill(x+4*s,y+1,z-3,x+4*s,y+1,z+3,BLUE);
                p.put(x+4*s,y+2,z-3,LAMP);
                p.put(x+4*s,y+2,z+3,LAMP);
            }
        }
        for (int x:new int[]{-6,0,6}) {
            p.fill(x-1,1,z+2,x+1,5,z+13,WATER);
            arch(p,x,z+11,2,6,BLUE);
            p.fill(x-1,-1,z+5,x+1,0,z+7,WATER);
            for (int s:BOTH) p.fill(x+s*2,0,z+5,x+s*2,0,z+10,s<0?AQUA:BLUE);
        }
        for (int x:new int[]{-6,0,6}) p.special("library_spirit",x,3,z+8);
        for (int y:new int[]{3,11,19}) p.special("library_spirit",y/4,y,z);
        p.site("sacred_library",0,2,z+10,14);
        p.job("scholar",0,1,z+14);
        p.chest(3,9,z-5,3,false);
    }

    private static int mx(int n) { return (n%9-4)*6; }
    private static int mz(int n) { return (n/9-4)*6-48; }

    private static void link(CityPlan p,int a,int b) {
        int x=(mx(a)+mx(b))/2,z=(mz(a)+mz(b))/2;
        int dx=mx(a)==mx(b)?1:0,dz=1-dx;
        p.fill(x-dx,-6,z-dz,x+dx,-3,z+dz,WATER);
        p.put(x,-2,z,LAMP);
        p.put(x,-7,z,AQUA);
    }

    private static void stacks(CityPlan p) {
        // 每六格留一条书墙，格心之间的贯通树保证每一间都可游回入口
        p.fill(-28,-7,-76,28,-1,-20,BLUE);
        p.fill(-26,-6,-74,26,-2,-22,WATER);
        p.fill(-27,-7,-75,27,-7,-21,IVORY);
        for (int i=-27;i<=27;i+=6) {
            p.fill(i,-6,-75,i,-2,-21,CityBlocks.books());
            p.fill(-27,-6,i-48,27,-2,i-48,CityBlocks.books());
            for (int j=-26;j<=26;j+=2) for (int y=-6;y<=-2;y+=2) {
                Block box=p.random.nextBoolean()?GREY:DARK;
                p.put(i,y,j-48,box);
                p.put(j,y,i-48,box);
            }
        }
        int[] path=new int[81],choices=new int[4];
        boolean[] seen=new boolean[81];
        int top=0;
        path[0]=49;
        seen[49]=true;
        while (top>=0) {
            int a=path[top],count=0;
            if (a%9>0 && !seen[a-1]) choices[count++]=a-1;
            if (a%9<8 && !seen[a+1]) choices[count++]=a+1;
            if (a>=9 && !seen[a-9]) choices[count++]=a-9;
            if (a<72 && !seen[a+9]) choices[count++]=a+9;
            if (count==0) { top--; continue; }
            int b=choices[p.random.nextInt(count)];
            seen[b]=true;
            path[++top]=b;
            link(p,a,b);
            p.route[b]=a;
        }
        // 补几条跨区捷径，三座入馆井都有独立导光框
        for (int i=0;i<18;i++) {
            int n=p.random.nextInt(8)*9+p.random.nextInt(8);
            link(p,n,n+(p.random.nextBoolean()?1:9));
        }
        for (int n=0;n<81;n++) {
            int x=mx(n),z=mz(n);
            p.put(x,-1,z,n%3==0?LAMP:GLASS);
            p.fill(x-2,-2,z-2,x-2,-2,z+2,INSET);
            p.fill(x+2,-2,z-2,x+2,-2,z+2,INSET);
            if (n==48 || n==49 || n==50) {
                rim(p,x,-1,z,2,0,LAMP);
                p.fill(x-1,-1,z-1,x+1,0,z+1,WATER);
            } else if (n%15==1) p.chest(x+1,-6,z+1,3,false);
        }
        // 密室藏在北端书墙下，错开的石梯从开启的翻板引入第二层
        p.fill(-11,-12,-89,11,-7,-76,WHITE);
        p.fill(-10,-11,-88,10,-8,-77,WATER);
        p.fill(-2,-12,-78,2,-7,-70,RIB);
        p.fill(-1,-11,-78,1,-7,-71,WATER);
        for (int i=0;i<5;i++) {
            int z=-72-i,y=-7-i;
            p.fill(-1,-12,z,1,y-1,z,WHITE);
            p.fill(-1,y,z,1,y,z,step(Blocks.STONE_BRICK_STAIRS,Direction.SOUTH));
        }
        p.fill(-1,-6,-73,1,-6,-73,hatch(Direction.SOUTH));
        p.fill(-1,-6,-72,1,-6,-72,hatch(Direction.NORTH));
        p.fill(-1,-6,-74,1,-6,-74,CityBlocks.books());
        for (int s:BOTH) {
            for (int x:new int[]{4,8}) for (int z=-87;z<=-80;z++) {
                p.fill(x*s,-11,z,x*s,-9,z,z%2==0?CityBlocks.books():BLUE);
                if (z%3==0) p.put(x*s,-8,z,LAMP);
            }
            p.fill(s*7,-11,-78,s*7,-10,-78,INSET);
            p.put(s*7,-9,-78,LAMP);
        }
        p.fill(-2,-11,-87,2,-11,-87,RIB);
        p.put(0,-10,-87,LAMP);
        p.fill(-1,-11,-83,1,-11,-83,BLUE);
        p.fill(-1,-10,-83,1,-10,-83,CityBlocks.books());
        p.put(0,-9,-83,LAMP);
        for (int n:new int[]{10,24,38,48,49,50,60,70}) p.special("library_spirit",mx(n),-4,mz(n));
        p.special("library_spirit",-4,-9,-82);
        p.special("library_spirit",4,-9,-82);
        p.site("sacred_stacks",0,-5,-48,21);
        p.special("baisui",0,-10,-81);
        p.chest(6,-11,-86,5,false);
    }

    private static void schools(CityPlan p) {
        // 三座公共大厅都可从外环进入，室内另留面向内环的通道
        for (int side=-1;side<=1;side++) {
            int x=side*48,z=side==0?47:0;
            var trim=side==0?AQUA:side>0?CLAY:RIB;
            octagon(p,x,0,z,15,6,trim);
            octagon(p,x,0,z,14,6,GREY);
            for (int s:BOTH) {
                p.fill(x-8,1,z+12*s,x+8,9,z+12*s,GLASS);
                p.fill(x+12*s,1,z-8,x+12*s,9,z+8,GLASS);
                p.fill(x-2,1,z+12*s,x+2,6,z+12*s,WATER);
                p.fill(x+12*s,1,z-2,x+12*s,6,z+2,WATER);
                arch(p,x,z+13*s,4,8,trim);
                for (int t:BOTH) {
                    p.fill(x+8*s,1,z+8*t,x+8*s,10,z+8*t,trim);
                    for (int i=0;i<5;i++) {
                        int a=x+(12-i)*s,b=z+(8+i)*t;
                        p.fill(a,1,b,a,9,b,i%2==0?trim:WINDOW);
                        if (i%2==0) p.put(a,5,b,LAMP);
                    }
                }
            }
            for (int y=10;y<=14;y++) {
                int r=14-(y-10)*2;
                octagon(p,x,y,z,r,r/2,y%2==0?trim:IVORY);
                octagon(p,x,y,z,r-2,r/2,WATER);
                rim(p,x,y,z,r-2,r/2,GLASS);
            }
            octagon(p,x,14,z,4,2,WINDOW);
            p.put(x,14,z,LAMP);
        }
        // 讲堂南北朝向，座阶从中央通道两边逐行抬高
        for (int s:BOTH) {
            for (int t=0;t<4;t++) {
                int z=46+t*2;
                p.fill(s*5-2,1,z,s*5+2,1+t/2,z,BLUE);
                p.fill(s*5-2,2+t/2,z,s*5+2,2+t/2,z,step(Blocks.STONE_BRICK_STAIRS,Direction.SOUTH));
            }
            p.fill(s*5-2,1,40,s*5+2,1,40,RIB);
            p.fill(s*5-2,2,40,s*5+2,5,40,WINDOW);
            p.put(s*5,6,40,LAMP);
        }
        p.site("sacred_school",0,2,47,16);
        p.job("teacher",0,1,42);
        p.npc(XIHAI_CHILD,0,1,49);
        p.chest(-6,1,41,2,true);

        // 胶草试样罐由彩色观察带和高低两组输送管连接
        for (int s:BOTH) for (int t:BOTH) {
            int x=48+6*s,z=6*t;
            p.fill(x-1,1,z-1,x+1,1,z+1,CLAY);
            p.fill(x-1,2,z-1,x+1,6,z+1,Blocks.YELLOW_STAINED_GLASS);
            p.fill(x,2,z,x,5,z,t>0?GOLD:Blocks.GREEN_TERRACOTTA);
            p.put(x,6,z,LAMP);
            p.fill(x-1,7,z-1,x+1,7,z+1,RIB);
            p.fill(x,8,z,x,9,z,BLUE);
            p.fill(x,9,-6,x,9,6,BLUE);
            p.fill(x-1,1,z-3,x+1,1,z-3,GREY);
        }
        p.site("sacred_lab",48,2,0,15);
        p.job("engineer",48,1,0);
        p.chest(45,1,6,3,true);
        p.chest(52,1,-8,2,false);

        // 值守区双瞭望台可由水中竖井上升
        for (int s:BOTH) {
            int x=-48+6*s;
            p.fill(x-2,1,-8,x+2,5,-5,RIB);
            p.fill(x-1,1,-6,x+1,18,-5,WATER);
            for (int t:BOTH) p.fill(x+2*t,6,-8,x+2*t,19,-5,BLUE);
            p.fill(x-2,15,-8,x+2,19,-8,WINDOW);
            p.fill(x-2,15,-5,x+2,19,-5,GLASS);
            p.fill(x-3,20,-9,x+3,20,-4,RIB);
            p.fill(x-2,21,-8,x+2,21,-5,EDGE);
            p.fill(x-1,1,-7,x+1,19,-6,WATER);
            p.fill(x-1,1,-5,x+1,4,-5,WATER);
            p.put(x,20,-7,LAMP);
            p.fill(x-2,1,5,x+2,1,5,DARK);
            p.put(x,2,5,INSET);
        }
        p.site("sacred_ward",-48,2,0,16);
        p.npc(XIHAI_PATROL,-47,1,1);
        p.chest(-43,1,6,3,true);
    }

    private static void apartment(CityPlan p,int x,int z,boolean dorm,boolean cache) {
        int levels=dorm?2+p.random.nextInt(2):1+p.random.nextInt(2);
        boolean east=p.random.nextBoolean();
        Block wall=dorm?IVORY:p.random.nextBoolean()?GREY:BLUE;
        Block trim=dorm?AQUA:p.random.nextBoolean()?GOLD:CLAY;
        var wood=Miststar.PLANKS.get();
        p.fill(x-7,0,z-7,x+7,0,z+7,GREY);
        p.fill(x-6,0,z-6,x+6,0,z+6,BLUE);
        for (int floor=0;floor<levels;floor++) {
            int y=1+floor*6;
            p.fill(x-5,y-1,z-5,x+5,y-1,z+5,wood);
            for (int s:BOTH) {
                p.fill(x-5,y,z+5*s,x+5,y+4,z+5*s,wall);
                p.fill(x+5*s,y,z-4,x+5*s,y+4,z+4,wall);
                p.fill(x+5*s,y+1,z-3,x+5*s,y+3,z+3,GLASS);
                p.fill(x+5*s,y,z,x+5*s,y+4,z,trim);
                p.fill(x-1,y,z+5*s,x+1,y+3,z+5*s,WATER);
                p.fill(x-2,y+4,z+6*s,x+2,y+4,z+6*s,trim);
                p.put(x,y+4,z+5*s,LAMP);
                for (int t:BOTH) {
                    int a=x+4*t,q=z+3*s;
                    p.fill(a,y,q-1,a,y,q+1,Miststar.SLAB.get());
                    p.put(a,y+1,q,Miststar.PANEL.get());
                    p.fill(x+5*t,y,z+5*s,x+5*t,y+4,z+5*s,RIB);
                    p.put(x+3*t,y+2,z+5*s,WINDOW);
                }
            }
            if (floor!=0) p.fill(x-1,y-1,z-1,x+1,y-1,z+1,WATER);
            int shelf=x+(east?3:-3);
            p.fill(shelf,y,z-1,shelf,y,z+1,BLUE);
            p.put(shelf,y+1,z,INSET);
            p.put(x+3,y+4,z,LAMP);
        }
        int top=levels*6;
        int crest=dorm?0:p.random.nextInt(3);
        p.fill(x-6,top,z-6,x+6,top,z+6,trim);
        if (crest==0) {
            octagon(p,x,top+1,z,5,3,wall);
            octagon(p,x,top+2,z,3,2,WINDOW);
            p.put(x,top+2,z,LAMP);
        } else if (crest==1) {
            for (int i=-4;i<=4;i++) {
                int h=top+3-Math.abs(i)/2;
                p.fill(x+i,h,z-5,x+i,h,z+5,i%2==0?wall:GLASS);
                p.put(x+i,h,z+5,i==0?LAMP:trim);
            }
            for (int s:BOTH) p.fill(x+s*3,top+1,z-4,x+s*3,top+2,z+4,RIB);
        } else {
            for (int s:BOTH) {
                p.fill(x+s*4,top+1,z-4,x+s*4,top+1,z+4,EDGE);
                p.fill(x-3,top+1,z+s*4,x+3,top+1,z+s*4,EDGE);
            }
            int a=x+(east?2:-2);
            p.fill(a-1,top+1,z-1,a+1,top+3,z+1,WINDOW);
            p.fill(a,top+1,z,a,top+3,z,LAMP);
            row(p,a,top+4,z,2,wall);
        }
        for (int s:BOTH) {
            p.fill(x+6*s,1,z-2,x+6*s,top+1,z+2,BLUE);
            p.fill(x+6*s,2,z-1,x+6*s,top,z+1,GLASS);
            p.put(x+6*s,top+2,z,EDGE);
        }
        if (cache) p.chest(x+(east?-3:3),1,z,dorm?1:2,true);
    }

    private static void apartments(CityPlan p) {
        // 四组近学舍的宿舍和外圈高低错落的民宅，屋间留出贯穿至环街的水巷
        for (int s:BOTH) for (int t:BOTH) {
            apartment(p,s*26,t*52,true,true);
            apartment(p,s*52,t*26,false,true);
            apartment(p,s*81,t*18,false,true);
            apartment(p,s*(79+p.random.nextInt(5)),t*(40+p.random.nextInt(5)),false,false);
            apartment(p,s*(37+p.random.nextInt(8)),t*116,false,true);
            apartment(p,s*116,t*(36+p.random.nextInt(7)),false,false);
            apartment(p,s*58,t*97,false,true);
            apartment(p,s*101,t*58,false,false);
            if (t==-1) {
                apartment(p,s*25,-89,false,true);
                apartment(p,s*52,-80,false,false);
            } else {
                // 南岸两组候船人家后退，让开深潜器的靠泊曲线
                apartment(p,s*33,90,false,false);
                stall(p,s*52,68,p.random.nextBoolean());
            }
        }
        p.site("sacred_dorm",-26,2,52,10);
        p.npc(XIHAI_WANDERER,-26,1,51);
        p.npc(XIHAI_CHILD,-26,1,55);
        p.site("sacred_homes",81,2,-18,12);
        p.npc(XIHAI_WANDERER,81,1,-19);
        p.npc(XIHAI_CHILD,81,1,-15);
    }

    private static void harbor(CityPlan p) {
        // 一条直通的九格宽水道，码头和候船棚只落在两侧
        for (int z=74;z<=82;z++) {
            int offset=Math.abs(z-78);
            p.fill(-101,0,z,101,0,z,offset==4?IVORY:offset==3?DARK:BLUE);
            for (int x=-96;x<=96;x+=12) if (offset==3) p.put(x,0,z,LAMP);
        }
        for (int s:BOTH) {
            int x=s*94;
            for (int q:new int[]{69,87}) {
                p.fill(x-9,0,q-4,x+9,0,q+4,GREY);
                p.fill(x-8,0,q-3,x+8,0,q+3,IVORY);
                for (int d:new int[]{-8,8}) for (int t:BOTH) {
                    p.fill(x+d,1,q+t*3,x+d,6,q+t*3,RIB);
                    p.put(x+d,4,q+t*3,LAMP);
                }
                for (int k=-4;k<=4;k++) {
                    int y=9-Math.abs(k)/2;
                    p.fill(x-9,y,q+k,x+9,y,q+k,k%2==0?AQUA:GLASS);
                }
                for (int t:BOTH) p.fill(x+4*t-1,1,q,x+4*t+1,1,q,Miststar.SLAB.get());
            }
            marker(p,x+9*s,78,11);
            p.sign(x+8*s,2,73,Direction.SOUTH,"深潜器泊站","Submersibles");
            p.npc(XIHAI_CONVOY,x,1,69);
            p.chest(x+6*s,1,87,2,true);
            p.special("ferry",x,2,78);
        }
        p.site("sacred_harbor",94,2,78,17);
    }

    private static void seaTree(CityPlan p,int x,int z) {
        // 海树枝端、丝囊和树根必须采用同一株的海树状态
        p.put(x,0,z,Blocks.GRAVEL);
        var log=Miststar.TREE.get().defaultBlockState();
        p.put(x,1,z,log.setValue(SeaLog.SECTION,SeaLog.Section.ROOT));
        p.fill(x,2,z,x,4,z,log);
        p.put(x,5,z,log.setValue(SeaLog.SECTION,SeaLog.Section.CROWN));
        boolean east=p.random.nextBoolean();
        for (var d:Direction.Plane.HORIZONTAL) {
            int a=x+d.getStepX(),b=z+d.getStepZ();
            int h=(d.getAxis()==Direction.Axis.X)==east?4:3;
            p.put(a,h,b,Miststar.BRANCH.get().defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING,d));
            p.put(a,h+1,b,Miststar.POD.get());
        }
    }

    private static void garden(CityPlan p) {
        int z=-118;
        octagon(p,0,0,z,21,10,GREY);
        rim(p,0,0,z,20,10,AQUA);
        for (int s:BOTH) for (int t:BOTH) {
            int x=10*s,q=z+10*t;
            octagon(p,x,0,q,6,3,Blocks.CLAY);
            rim(p,x,1,q,6,3,EDGE);
            for (int a:BOTH) for (int b:BOTH) {
                if (a==s && b==t && p.random.nextBoolean()) continue;
                seaTree(p,x+a*3,q+b*3);
            }
            marker(p,x,q,7);
        }
        octagon(p,0,0,z,5,2,IVORY);
        for (int s:BOTH) {
            arch(p,0,z+6*s,4,7,BLUE);
            p.fill(4*s,7,z-6,4*s,7,z+6,BLUE);
            p.fill(4*s,1,z-2,4*s,1,z+2,Miststar.SLAB.get());
        }
        p.site("sacred_garden",0,1,z,20);
        p.npc(XIHAI_WANDERER,0,1,z);
        p.chest(-3,1,z-3,2,false);
    }

    private static void nursery(CityPlan p) {
        // 南北两处养殖网塘，一道沿中轴下沉的公仓
        int x=118;
        var pane=Blocks.WHITE_STAINED_GLASS_PANE.defaultBlockState();
        var across=pane.setValue(BlockStateProperties.EAST,true).setValue(BlockStateProperties.WEST,true);
        var along=pane.setValue(BlockStateProperties.NORTH,true).setValue(BlockStateProperties.SOUTH,true);
        for (int s:BOTH) {
            int z=15*s;
            p.fill(x-9,0,z-5,x+9,0,z+5,BLUE);
            for (int t:BOTH) {
                p.fill(x-8,1,z+4*t,x+8,8,z+4*t,across);
                p.fill(x+8*t,1,z-4,x+8*t,8,z+4,along);
            }
            p.fill(x-7,9,z-3,x+7,9,z+3,Blocks.WHITE_STAINED_GLASS);
            p.fill(x-7,5,z-3,x+7,5,z+3,GLASS);
            for (int h:new int[]{5,9}) {
                for (int t:BOTH) {
                    p.fill(x-8,h,z+t*4,x+8,h,z+t*4,AQUA);
                    p.fill(x+t*8,h,z-4,x+t*8,h,z+4,AQUA);
                }
                p.fill(x-1,h,z-1,x-1,h,z+1,hatch(Direction.EAST));
                p.fill(x,h,z-1,x,h,z+1,hatch(Direction.WEST));
            }
            for (int i=-8;i<=8;i+=4) for (int t:BOTH) {
                int q=z+4*t;
                p.fill(x+i,1,q,x+i,9,q,RIB);
                p.put(x+i,5,q,INSET);
                p.put(x+i,9,q,i%8==0?LAMP:IVORY);
                p.put(x+i,10,q,EDGE);
            }
            for (int t:BOTH) {
                p.fill(x+8*t,1,z,x+8*t,9,z,RIB);
                p.put(x+8*t,9,z,LAMP);
            }
        }
        p.fill(x-9,-5,-7,x+9,0,7,CUT);
        p.fill(x-8,-4,-6,x+8,0,6,WATER);
        p.fill(x-14,-5,-2,x-8,0,2,WATER);
        for (int i=0;i<5;i++) {
            int a=x-14+i;
            p.fill(a,-5,-2,a,-i-1,2,RIB);
            p.fill(a,-i,-2,a,-i,2,step(Blocks.STONE_BRICK_STAIRS,Direction.WEST));
        }
        p.fill(x-9,-5,-2,x-8,-5,2,RIB);
        for (int z=-7;z<=7;z++) {
            int wave=(z+7)%4,h=wave==1 || wave==2?2:1;
            if (h==2) p.fill(x-9,1,z,x+9,1,z,GREY);
            p.fill(x-9,h,z,x+9,h,z,step(Blocks.STONE_BRICK_STAIRS,wave<2?Direction.SOUTH:Direction.NORTH));
        }
        for (int s:BOTH) for (int a=x-6;a<=x+6;a+=4) {
            p.fill(a,-4,4*s,a+1,-4,4*s,Miststar.PLANKS.get());
            p.fill(a,-3,4*s,a+1,-3,4*s,Miststar.PANEL.get());
            p.put(a,0,4*s,LAMP);
        }
        p.site("sacred_fold",x,0,0,22);
        p.npc(XIHAI_MECHANIC,x,-4,0);
        p.chest(x+5,-4,2,2,true);
        p.chest(x-5,-4,-2,2,true);
    }

    private static void stall(CityPlan p,int x,int z,boolean food) {
        var trim=food?GOLD:AQUA;
        p.fill(x-4,0,z-4,x+4,0,z+4,GREY);
        for (int s:BOTH) for (int t:BOTH) {
            p.fill(x+3*s,1,z+3*t,x+3*s,5,z+3*t,BLUE);
            p.put(x+3*s,5,z+3*t,LAMP);
        }
        for (int k=-4;k<=4;k++) {
            int y=7-Math.abs(k)/2;
            p.fill(x+k,y,z-4,x+k,y,z+4,k%2==0?trim:IVORY);
        }
        p.fill(x-2,1,z-1,x+2,1,z-1,Miststar.PANEL.get());
        p.put(x-2,2,z-1,food?Blocks.YELLOW_STAINED_GLASS:INSET);
        p.put(x+2,2,z-1,Miststar.SLAB.get());
    }

    private static void market(CityPlan p) {
        int x=-115;
        p.fill(x-19,0,-18,x+19,0,18,GREY);
        for (int i=-1;i<=1;i++) for (int s:BOTH) {
            int a=x+13*i,z=s*11;
            stall(p,a,z,p.random.nextBoolean());
            if (i==0) p.chest(a,1,z-3,2,true);
        }
        for (int s:BOTH) {
            p.fill(x-20,0,s*5,x+20,0,s*5,DARK);
            p.fill(x+20*s,1,-6,x+20*s,6,-6,IVORY);
            p.fill(x+20*s,1,6,x+20*s,6,6,IVORY);
            p.fill(x+20*s,7,-6,x+20*s,7,6,BLUE);
            p.put(x+20*s,7,0,LAMP);
        }
        p.site("sacred_market",x,1,0,20);
        p.bank("banker_xihai",x+13,10,Direction.NORTH);
        p.npc(XIHAI_WANDERER,x,1,2);
        p.npc(XIHAI_CONVOY,x+10,1,-2);
    }

    private static void wayfinding(CityPlan p) {
        p.sign(10,2,143,Direction.SOUTH,"圣城","Sacred City");
        p.sign(-86,2,83,Direction.NORTH,"深潜器泊站","Submersibles");
        p.sign(-4,2,61,Direction.SOUTH,"圣城学舍","Academy");
        p.sign(-24,2,58,Direction.SOUTH,"学生宿舍","Dormitories");
        p.sign(4,2,15,Direction.SOUTH,"人造太阳","Sun Tower");
        p.sign(-2,2,-36,Direction.SOUTH,"白石图书馆","Library");
        p.sign(-4,2,-111,Direction.SOUTH,"海树庭院","Sea Garden");
        p.sign(-35,2,8,Direction.EAST,"执法队驻地","City Guard");
        p.sign(-94,2,-6,Direction.EAST,"海市","Sea Market");
        p.sign(35,2,8,Direction.WEST,"胶草工坊","Resin Lab");
        p.sign(109,2,-11,Direction.WEST,"银丝网塘公仓","Fish Stores");
    }
}
