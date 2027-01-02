package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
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

    private enum House {
        DORM(Blocks.CARTOGRAPHY_TABLE,AQUA), FAMILY(Blocks.CRAFTING_TABLE,BLUE),
        WEAVER(Blocks.LOOM,Blocks.PRISMARINE_BRICKS), CHARTS(Blocks.CARTOGRAPHY_TABLE,WHITE),
        REPAIR(Blocks.SMITHING_TABLE,RIB), PACKING(Blocks.CRAFTING_TABLE,GOLD),
        RESIN(Blocks.CRAFTING_TABLE,CLAY);

        final Block work,frame;
        House(Block work,Block frame) { this.work=work; this.frame=frame; }

        BlockState station(Direction face) {
            var state=work.defaultBlockState();
            return this==WEAVER?state.setValue(BlockStateProperties.HORIZONTAL_FACING,face):state;
        }
    }

    static void build(CityPlan p) {
        streets(p);
        sun(p);
        entrance(p);
        balance(p);
        library(p);
        stacks(p);
        for (var lamp:LIBRARY_LIGHTS) p.special(LibrarySpirit.ID,lamp.getX(),lamp.getY(),lamp.getZ());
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

    private static BlockState carving(Direction front) {
        return Miststar.SEA_LAMP.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,front);
    }

    private static BlockState net(boolean alongZ) {
        var mesh=Blocks.WHITE_STAINED_GLASS_PANE.defaultBlockState();
        return alongZ?mesh.setValue(BlockStateProperties.NORTH,true).setValue(BlockStateProperties.SOUTH,true)
                :mesh.setValue(BlockStateProperties.EAST,true).setValue(BlockStateProperties.WEST,true);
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
        p.chest(-7,8,5,2,false);
        p.chest(0,15,-6,4,false);
        p.chest(6,21,3,3,false);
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
        p.chest(9,1,136,1,false);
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
        p.chest(5,1,z+4,1,false);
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
        p.site("sacred_library",0,2,z+10,14);
        p.job("scholar",0,1,z+14);
        p.chest(3,9,z-5,3,false);
        p.chest(2,17,z+5,3,false);
        p.chest(7,25,z-4,4,false);
    }

    private static int mx(int n) { return (n%9-4)*6; }
    private static int mz(int n) { return (n/9-4)*6-48; }

    static final List<BlockPos> LIBRARY_LIGHTS=libraryLights();
    private static List<BlockPos> libraryLights() {
        var lights=new ArrayList<BlockPos>();
        for (int x:new int[]{-6,0,6}) lights.add(new BlockPos(x,3,-40));
        for (int y:new int[]{3,11,19}) lights.add(new BlockPos(y/4,y,-48));
        for (int n:new int[]{10,24,38,48,49,50,60,70}) lights.add(new BlockPos(mx(n),-4,mz(n)));
        for (int s:BOTH) lights.add(new BlockPos(2*s,-9,-82));
        return List.copyOf(lights);
    }

    // 图鉴的两个调查点只标入口，馆内还包括晶体楼层、下潜井、书海和密室
    static boolean insideLibrary(CityGrid.City city,BlockPos pos) {
        if (city.kind()!=CityGrid.Kind.SEA) return false;
        int x=city.u(pos.getX(),pos.getZ()),z=city.v(pos.getX(),pos.getZ()),y=pos.getY()-city.kind().base;
        if (y<-11 || y>38) return false;
        if (y<-6) return Math.abs(x)<=10 && z>=-88 && z<=-77 || Math.abs(x)<=1 && z>=-78 && z<=-71;
        if (y<-1) return Math.abs(x)<=26 && Math.abs(z+48)<=26;
        if (y<=5 && (Math.abs(x)<=1 || Math.abs(Math.abs(x)-6)<=1) &&
                (y<=0 ? Math.abs(z+42)<=1 : z>=-46 && z<=-35)) return true;
        int r=y<17?10+y/4:Math.max(0,(38-y)*2/3),d=Math.abs(z+48);
        return y>0 && d<r-1 && Math.abs(x-y/4)<=r-Math.max(0,d-r/2)-2;
    }

    private static boolean fixture(ServerLevel level,BlockPos pos,Block block) {
        return level.hasChunkAt(pos) && level.getBlockState(pos).is(block);
    }

    // 只在仍有原馆设施的水道补充，拆掉门拱、读书台、书墙或密室后不会在空水中重建
    static boolean hasLampStand(ServerLevel level,CityGrid.City city,BlockPos local) {
        int x=local.getX(),y=local.getY(),z=local.getZ();
        if (z==-40) return fixture(level,city.pos(x-2,3,-37),BLUE) && fixture(level,city.pos(x+2,3,-37),BLUE);
        if (y>0) {
            int center=(y+5)/4;
            return fixture(level,city.pos(center-4,y+6,z),BLUE) && fixture(level,city.pos(center+4,y+6,z),BLUE);
        }
        if (y==-4) return fixture(level,city.pos(x-2,-2,z),INSET) && fixture(level,city.pos(x+2,-2,z),INSET);
        return fixture(level,city.pos(x*2,-9,z),CityBlocks.books()) && fixture(level,city.pos(x,-7,z),WHITE);
    }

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
        int[] path=new int[81],choices=new int[4],depth=new int[81];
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
            depth[b]=top;
            link(p,a,b);
            p.route[b]=a;
        }
        // 补几条跨区捷径，三座入馆井都有独立导光框
        for (int i=0;i<18;i++) {
            int n=p.random.nextInt(8)*9+p.random.nextInt(8);
            link(p,n,n+(p.random.nextBoolean()?1:9));
        }
        // 按引路书墙的回程距离，在四个角区分别留一箱，避开三口竖井和已有书室。
        int[] farthest={-1,-1,-1,-1};
        for (int n=0;n<81;n++) {
            int x=mx(n),z=mz(n);
            p.put(x,-1,z,n%3==0?LAMP:GLASS);
            p.fill(x-2,-2,z-2,x-2,-2,z+2,INSET);
            p.fill(x+2,-2,z-2,x+2,-2,z+2,INSET);
            if (n==48 || n==49 || n==50) {
                rim(p,x,-1,z,2,0,LAMP);
                p.fill(x-1,-1,z-1,x+1,0,z+1,WATER);
            } else if (n%15==1) p.chest(x+1,-6,z+1,3,false);
            else if (Math.abs(x)>=12 && Math.abs(z+48)>=12) {
                int corner=(x>0?1:0)+(z>-48?2:0);
                if (farthest[corner]<0 || depth[n]>depth[farthest[corner]]) farthest[corner]=n;
            }
        }
        for (int n:farthest) p.chest(mx(n)-2,-6,mz(n)-2,4,false);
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
        p.site("sacred_stacks",0,-5,-48,21);
        p.special("baisui",0,-10,-81);
        p.chest(6,-11,-86,5,false);
        p.chest(-6,-11,-84,4,false);
        p.chest(2,-11,-79,3,false);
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
            // 靠窗的读图席和成排书盒避开讲堂中轴与两侧出入口
            p.fill(10*s,1,50,10*s,1,54,GREY);
            p.put(10*s,1,52,Blocks.CARTOGRAPHY_TABLE);
            for (int q:new int[]{50,54}) p.put(10*s,2,q,EDGE);
            p.fill(11*s,1,40,11*s,3,44,CityBlocks.books());
            p.fill(11*s,4,40,11*s,4,44,AQUA);
            p.put(11*s,4,42,LAMP);
            p.fill(5*s-1,3,40,5*s+1,4,40,s<0?DARK:IVORY);
            p.put(5*s,4,40,s<0?IVORY:DARK);
        }
        p.site("sacred_school",0,2,47,16);
        p.job("teacher",0,1,42);
        p.npc(XIHAI_CHILD,0,1,49);
        p.chest(-6,1,41,2,true);
        p.chest(9,1,54,1,false);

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
            p.put(x,1,z-3,Blocks.CRAFTING_TABLE);
            p.put(x+s,2,z-3,t<0?EDGE:Miststar.SLAB.get());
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
            p.put(x+s,1,5,s<0?Blocks.SMITHING_TABLE:Blocks.CARTOGRAPHY_TABLE);
            p.fill(x-1,1,9,x+1,2,9,RIB);
            p.fill(x-1,3,9,x+1,3,9,WINDOW);
            p.put(x,2,9,carving(Direction.NORTH));
        }
        p.site("sacred_ward",-48,2,0,16);
        p.npc(XIHAI_PATROL,-47,1,1);
        p.chest(-43,1,6,3,true);
        p.chest(-56,1,7,2,true);
    }

    private static void apartment(CityPlan p,int x,int z,House use,boolean cache) {
        boolean dorm=use==House.DORM;
        int levels=dorm?2+p.random.nextInt(2):1+p.random.nextInt(2);
        int hand=p.random.nextBoolean()?1:-1;
        Block wall=dorm?IVORY:p.random.nextBoolean()?GREY:BLUE;
        Block trim=dorm?AQUA:p.random.nextBoolean()?GOLD:CLAY;
        int variant=dorm?0:p.random.nextInt(3);
        p.fill(x-7,0,z-7,x+7,0,z+7,GREY);
        p.fill(x-6,0,z-6,x+6,0,z+6,use.frame);
        for (int floor=0;floor<levels;floor++) {
            int y=1+floor*6;
            p.fill(x-5,y-1,z-5,x+5,y-1,z+5,Miststar.PLANKS.get());
            // 海床主廊南北对穿，上层外门通水巷，楼板中央保留三格见方的井
            for (int s:BOTH) {
                int edge=x+5*s,door=z+5*s;
                Direction front=s>0?Direction.SOUTH:Direction.NORTH;
                p.fill(x-4,y,door,x+4,y+4,door,wall);
                p.fill(x-1,y,door,x+1,y+3,door,WATER);
                p.fill(x-2,y+4,door,x+2,y+4,door+s,use.frame);
                p.put(x,y+4,door+s,carving(front));
                p.fill(x+2*s,y-1,z-5,x+2*s,y-1,z+5,use.frame);
                p.fill(edge,y,z-4,edge,y+4,z+4,wall);
                p.fill(edge,y+1,z-3,edge,y+3,z+3,GLASS);
                for (int t:BOTH) {
                    p.fill(x+3*t,y+1,door,x+3*t,y+3,door,WINDOW);
                    p.fill(x+2*t,y,door,x+2*t,y+3,door,use.frame);
                    p.put(x+2*t,y+3,door+s,step(Blocks.STONE_BRICK_STAIRS,front.getOpposite())
                            .setValue(BlockStateProperties.HALF,Half.TOP));
                    p.put(x+3*t,y,door+s,Miststar.SLAB.get());
                    p.fill(edge,y,z+5*t,edge,y+4,z+5*t,RIB);
                    p.put(edge,y+3,z+5*t,trim);
                }
                // 织户侧墙敞开挂网，修艇间设外接肋架，装箱间留宽装卸口
                if (floor==0 && (use==House.WEAVER || use==House.REPAIR || use==House.PACKING)) {
                    p.fill(edge,y,z-3,edge,y+3,z+3,WATER);
                    for (int d=-4;d<=4;d+=4) {
                        p.fill(edge+s,y,z+d,edge+s,y+3,z+d,use.frame);
                        p.put(edge+s,y+4,z+d,LAMP);
                        p.put(edge,y+4,z+d,use.frame);
                    }
                    p.fill(edge+s,y+4,z-3,edge+s,y+4,z+3,trim);
                    if (use==House.WEAVER) for (int d:BOTH)
                        p.fill(edge+s,y+1,z+2*d,edge+s,y+3,z+3*d,net(true));
                } else {
                    // 合宿楼用双道竖框，读图宅和家庭向水巷探出带窗的壁龛
                    p.fill(edge,y,z,edge,y+4,z,use.frame);
                    if (dorm) {
                        for (int t:BOTH) p.fill(edge+s,y,z+2*t,edge+s,y+5,z+2*t,IVORY);
                    } else if (s==hand || use==House.CHARTS) {
                        p.fill(edge,y+1,z-2,edge,y+3,z+2,WATER);
                        for (int t:BOTH) p.fill(edge,y+1,z+3*t,edge+s,y+3,z+3*t,use.frame);
                        p.fill(edge+s,y,z-2,edge+s,y+4,z+2,use.frame);
                        p.fill(edge+s,y+1,z-2,edge+s,y+3,z+2,GLASS);
                        p.put(edge+s,y+3,z,LAMP);
                    }
                }
                p.put(x+2*s,y+4,z,LAMP);
            }
            if (floor>0) p.fill(x-1,y-1,z-1,x+1,y-1,z+1,WATER);
            quarters(p,x,y,z,hand,use);
        }
        roof(p,x,levels*6,z,hand,use,trim,variant);
        if (cache) p.chest(x-hand*3,1,z,dorm?1:2,true);
        if (dorm || use==House.FAMILY && levels>1 && !cache)
            p.chest(x-hand*3,1+(levels-1)*6,z,1,true);
    }

    private static void quarters(CityPlan p,int x,int y,int z,int hand,House use) {
        int near=x+3*hand,far=x-3*hand;
        Direction inward=hand>0?Direction.WEST:Direction.EAST;
        var panel=Miststar.PANEL.get();
        var slab=Miststar.SLAB.get();
        // 隔间设在井的另一侧，首层两间之间的私箱位置及箱盖上方始终留空
        for (int s:BOTH) {
            int q=z+3*s;
            p.fill(far-hand,y,q-s,far-hand,y,q+s,slab);
            p.put(far,y,q+s,step(Timber.SEA.block("stairs"),s>0?Direction.SOUTH:Direction.NORTH));
            p.put(far-hand,y+1,q+s,panel);
            p.put(far-hand,y+2,q+s,carving(inward.getOpposite()));
            if (use==House.DORM || y>1) {
                p.fill(far-hand,y,q-s,far-hand,y+2,q-s,panel);
                p.put(far,y+2,q-s,hatch(inward));
            }
        }
        if (y>1) {
            // 楼上靠井是共用阅读席，靠窗是各户的寝架和行李格
            p.fill(far-hand,y,z-1,far-hand,y+2,z+1,panel);
            p.put(far-hand,y+1,z,use==House.DORM?CityBlocks.books():INSET);
            for (int s:BOTH) {
                p.fill(near+hand,y,z+2*s,near+hand,y,z+4*s,slab);
                p.put(near+hand,y+1,z+4*s,panel);
                p.put(near,y,z+2*s,step(Blocks.STONE_BRICK_STAIRS,s>0?Direction.SOUTH:Direction.NORTH));
            }
            p.fill(near,y,z-1,near+hand,y,z+1,GREY);
            p.put(near+hand,y+1,z,CityBlocks.books());
            p.put(near,y+1,z,hatch(inward));
            return;
        }
        p.put(near,y,z,use.station(inward));
        switch (use) {
            case DORM, CHARTS -> {
                // 海图两端用石边压平，宿舍书案旁立黑白双色练习板
                for (int s:BOTH) {
                    p.fill(near,y,z+s,near+hand,y,z+2*s,GREY);
                    p.put(near,y+1,z+2*s,EDGE);
                    p.put(near,y,z+4*s,step(Blocks.STONE_BRICK_STAIRS,s>0?Direction.SOUTH:Direction.NORTH));
                    p.fill(near+hand,y,z+4*s,near+hand,y+2,z+4*s,CityBlocks.books());
                }
                p.fill(near+hand,y+1,z-1,near+hand,y+2,z+1,use==House.DORM?DARK:WINDOW);
                p.put(near+hand,y+2,z,use==House.DORM?IVORY:LAMP);
            }
            case FAMILY -> {
                p.fill(near+hand,y,z-3,near+hand,y,z+3,panel);
                for (int s:BOTH) {
                    p.put(near,y,z+s,slab);
                    p.put(near,y,z+3*s,step(Timber.SEA.block("stairs"),s>0?Direction.SOUTH:Direction.NORTH));
                }
                p.put(near+hand,y+1,z-3,CityBlocks.books());
                p.put(near+hand,y+1,z+3,carving(inward));
            }
            case WEAVER -> {
                for (int s:BOTH) {
                    p.fill(near+hand,y,z+3*s,near+hand,y+3,z+3*s,panel);
                    p.put(near,y,z+3*s,slab);
                }
                p.fill(near+hand,y+3,z-2,near+hand,y+3,z+2,panel);
                p.fill(near+hand,y+1,z-2,near+hand,y+2,z+2,net(true));
                p.put(near+hand,y,z,Blocks.WHITE_TERRACOTTA);
            }
            case REPAIR -> {
                // 空舟的浅色骨肋与暗色壳片分放在修理架上
                for (int s:BOTH) {
                    p.fill(near,y,z+s,near+hand,y,z+3*s,RIB);
                    p.fill(near+hand,y+1,z+2*s,near+hand,y+2,z+2*s,WHITE);
                    p.put(near,y+2,z+2*s,EDGE);
                    p.put(near,y+1,z+3*s,INSET);
                }
                p.fill(near+hand,y+3,z-2,near+hand,y+3,z+2,BLUE);
                p.put(near+hand,y+2,z,carving(inward));
            }
            case PACKING -> {
                for (int s:BOTH) {
                    p.fill(near,y,z+s,near+hand,y,z+4*s,panel);
                    p.fill(near+hand,y+1,z+2*s,near+hand,y+2,z+4*s,DARK);
                    p.put(near+hand,y+1,z+3*s,INSET);
                    p.put(near,y+1,z+2*s,hatch(inward));
                }
            }
            case RESIN -> {
                for (int s:BOTH) {
                    p.fill(near,y,z+s,near+hand,y,z+3*s,CLAY);
                    p.fill(near+hand,y+1,z+2*s,near+hand,y+2,z+2*s,
                            s>0?Blocks.YELLOW_STAINED_GLASS:Blocks.LIME_STAINED_GLASS);
                    p.put(near+hand,y+3,z+2*s,LAMP);
                    p.put(near,y+1,z+3*s,EDGE);
                }
            }
        }
    }

    private static void roof(CityPlan p,int x,int y,int z,int hand,House use,Block trim,int variant) {
        int pitch=2+variant;
        var panel=Miststar.PANEL.get();
        p.fill(x-6,y,z-6,x+6,y,z+6,use.frame);
        p.fill(x-4,y,z-4,x+4,y,z+4,panel);
        switch (use) {
            case DORM, FAMILY -> {
                // 开放的上浮井穿出屋顶，侧廊和座椅围出可停留的小院
                p.fill(x-1,y,z-1,x+1,y,z+1,WATER);
                rim(p,x,y+1,z,6,2,Miststar.SLAB.get());
                for (int s:BOTH) {
                    int edge=x+s*4;
                    p.fill(edge,y+1,z-2,edge,y+1,z+2,step(Timber.SEA.block("stairs"),s>0?Direction.EAST:Direction.WEST));
                    p.put(x+2*s,y,z,LAMP);
                    if (s!=hand && use==House.FAMILY) continue;
                    for (int t:BOTH) p.fill(edge,y+1,z+t*3,edge,y+4,z+t*3,use.frame);
                    p.fill(edge-1,y+5,z-4,edge+1,y+5,z+4,trim);
                    p.fill(edge,y+5,z-3,edge,y+5,z+3,GLASS);
                    p.put(edge,y+4,z,LAMP);
                }
            }
            case CHARTS -> {
                // 八面天窗向读图席偏移，顶端留一圈透光带
                int a=x+hand;
                octagon(p,a,y,z,4,2,WINDOW);
                for (int i=1;i<=4;i++) {
                    int r=5-i;
                    rim(p,a,y+i,z,r,(r+1)/2,GLASS);
                    for (int s:BOTH) {
                        p.put(a+s*r,y+i,z,WHITE);
                        p.put(a,y+i,z+s*r,WHITE);
                    }
                }
                p.put(a,y+4,z,LAMP);
                p.put(a,y+5,z,EDGE);
            }
            case WEAVER -> {
                // 双折棚的两条脊沿织架延伸，中缝以玻璃采光
                for (int d=-6;d<=6;d++) {
                    int h=y+1+3-Math.abs(Math.abs(d)-3);
                    p.fill(x+d,h,z-6,x+d,h,z+6,d==0?GLASS:Math.abs(d)%2==0?IVORY:use.frame);
                    if (Math.abs(d)==3) for (int s:BOTH) {
                        p.fill(x+d,y+1,z+s*5,x+d,h-1,z+s*5,panel);
                        p.put(x+d,h,z+s*6,LAMP);
                    }
                }
            }
            case REPAIR -> {
                // 屋脊立起一段待合拢的空舟骨架，保留未覆壳的端部
                p.fill(x,y+1,z-5,x,y+1,z+5,WHITE);
                for (int s:BOTH) {
                    p.fill(x+s,y+1,z-4,x+s,y+1,z+4,Blocks.BROWN_TERRACOTTA);
                    p.fill(x+3*s,y+3,z-4,x+3*s,y+3,z+4,RIB);
                    for (int d=-4;d<=4;d+=2) {
                        p.put(x+2*s,y+1,z+d,WHITE);
                        p.fill(x+3*s,y+2,z+d,x+3*s,y+4,z+d,WHITE);
                        p.put(x+2*s,y+5,z+d,EDGE);
                    }
                    p.put(x,y+2,z+s*5,LAMP);
                }
            }
            case PACKING, RESIN -> {
                for (int d=-6;d<=6;d++) {
                    int h=y+1+(6-Math.abs(d))*pitch/6;
                    p.fill(x+d,h,z-5,x+d,h,z+5,use==House.RESIN?WINDOW:BLUE);
                    for (int s:BOTH) {
                        p.fill(x+d,y+1,z+s*5,x+d,h,z+s*5,trim);
                        p.put(x+d,h,z+s*5,use.frame);
                    }
                    for (int q=-4;q<=4;q+=4) p.put(x+d,h,z+q,use.frame);
                }
                for (int s:BOTH) p.put(x,y+pitch,z+5*s,LAMP);
            }
        }
    }

    private static void apartments(CityPlan p) {
        // 织户靠海市，读图与合宿楼靠学舍，港池附近留给修艇和装箱
        for (int s:BOTH) for (int t:BOTH) {
            apartment(p,s*26,t*52,House.DORM,true);
            apartment(p,s*52,t*26,s<0?House.WEAVER:House.RESIN,true);
            apartment(p,s*81,t*18,House.FAMILY,true);
            apartment(p,s*(79+p.random.nextInt(5)),t*(40+p.random.nextInt(5)),t<0?House.CHARTS:House.FAMILY,false);
            apartment(p,s*(37+p.random.nextInt(8)),t*116,t<0?House.WEAVER:House.FAMILY,true);
            apartment(p,s*116,t*(36+p.random.nextInt(7)),s>0?House.PACKING:House.WEAVER,false);
            apartment(p,s*58,t*97,t>0?House.PACKING:House.FAMILY,true);
            apartment(p,s*101,t*58,t>0?House.REPAIR:House.FAMILY,false);
            if (t==-1) {
                apartment(p,s*25,-89,House.CHARTS,true);
                apartment(p,s*52,-80,House.FAMILY,false);
            } else {
                apartment(p,s*33,90,House.REPAIR,false);
                stall(p,s*52,68,1,s>0?House.PACKING:House.CHARTS,p.random.nextBoolean());
            }
        }
        p.site("sacred_dorm",-26,2,52,10);
        p.npc(XIHAI_WANDERER,-26,1,51);
        p.npc(XIHAI_CHILD,-26,1,55);
        p.site("sacred_homes",81,2,-18,12);
        p.npc(XIHAI_WANDERER,81,1,-19);
        p.npc(XIHAI_CHILD,81,1,-15);
        p.npc(XIHAI_WANDERER,-52,1,26);
        p.npc(XIHAI_MECHANIC,101,1,58);
        p.job("scholar",25,1,-89);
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
                // 候船席远离航道的一侧分设路线台与封装箱架
                int rear=q+(q<78?-3:3);
                p.fill(x-5,1,rear,x+5,1,rear,Miststar.PANEL.get());
                p.put(x-4*s,1,rear,Blocks.CARTOGRAPHY_TABLE);
                p.fill(x-5*s,2,rear,x-3*s,3,rear,WINDOW);
                p.put(x-4*s,3,rear,LAMP);
                p.fill(x+3*s,2,rear,x+5*s,2,rear,DARK);
                p.put(x+4*s,3,rear,INSET);
            }
            marker(p,x+9*s,78,11);
            p.sign(x+8*s,2,73,Direction.SOUTH,"深潜器泊站","Submersibles");
            p.npc(XIHAI_CONVOY,x,1,69);
            p.chest(x+6*s,1,87,2,true);
            p.chest(x-6*s,1,68,1,false);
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
        var across=net(false);
        var along=net(true);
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
        p.chest(x+7,-4,-5,3,false);
    }

    private static void stall(CityPlan p,int x,int z,int front,House use,boolean east) {
        int counter=z+2*front,back=z-3*front,hand=east?1:-1;
        Direction face=front>0?Direction.SOUTH:Direction.NORTH;
        var panel=Miststar.PANEL.get();
        p.fill(x-4,0,z-4,x+4,0,z+4,GREY);
        p.fill(x-3,0,z-3,x+3,0,z+3,Miststar.PLANKS.get());
        // 摊面朝向横街，两侧留口让客人从柜前绕到柜后
        for (int s:BOTH) {
            int a=x+3*s;
            p.fill(a,1,back,a,5,back,panel);
            p.fill(a,1,z+3*front,a,5,z+3*front,use.frame);
            p.fill(a,5,z-3,a,5,z+3,use.frame);
            p.put(a,4,z+3*front,carving(face));
            p.put(x+s,1,counter,panel);
            p.put(x+2*s,1,counter,Miststar.SLAB.get());
            p.fill(x+2*s,1,back,x+2*s,2,back,panel);
        }
        p.put(x,1,counter,use.station(face));
        // 不同进深的棚面和货架便于从水面高处与海床两侧辨认
        for (int d=-4;d<=4;d++) {
            int y=switch (use) {
                case WEAVER -> 6+Math.abs(d)%2;
                case REPAIR -> 6+(d*hand+4)/3;
                case CHARTS -> 8-Math.abs(d)/2;
                case RESIN -> 6+Math.abs(d)/2;
                default -> 6;
            };
            p.fill(x+d,y,z-4,x+d,y,z+4,d%2==0?use.frame:use==House.CHARTS?GLASS:IVORY);
            if (y>6) p.fill(x+d,6,back,x+d,y-1,back,GLASS);
            if (Math.abs(d)==3) p.fill(x+d,6,z+3*front,x+d,y,z+3*front,use.frame);
        }
        p.fill(x-3,5,back,x+3,5,back,RIB);
        p.fill(x-3,5,z+3*front,x+3,5,z+3*front,use.frame);
        p.put(x,5,z+3*front,LAMP);
        switch (use) {
            case WEAVER -> {
                p.fill(x-2,3,back,x+2,4,back,net(false));
                p.put(x+2*hand,2,back,Blocks.WHITE_TERRACOTTA);
                p.put(x-hand,2,counter,hatch(face));
            }
            case CHARTS -> {
                p.fill(x-1,2,back,x+1,3,back,WINDOW);
                p.put(x,3,back,LAMP);
                p.put(x+hand,2,counter,EDGE);
                p.put(x+2*hand,3,back,CityBlocks.books());
            }
            case PACKING -> {
                p.fill(x-1,1,back,x+1,2,back,DARK);
                p.put(x+hand,3,back,INSET);
                p.put(x-hand,2,counter,hatch(face));
            }
            case REPAIR -> {
                p.fill(x-1,1,back,x+1,1,back,RIB);
                p.put(x,2,back,INSET);
                p.fill(x+hand,2,back,x+hand,3,back,WHITE);
                p.put(x-hand,2,counter,EDGE);
            }
            case RESIN -> {
                p.fill(x-2,3,back,x+2,3,back,CLAY);
                p.put(x+hand,2,counter,Blocks.YELLOW_STAINED_GLASS);
                p.put(x-2*hand,2,back,Blocks.LIME_STAINED_GLASS);
                p.put(x+2*hand,2,back,IVORY);
            }
        }
    }

    private static void market(CityPlan p) {
        int x=-115;
        p.fill(x-19,0,-18,x+19,0,18,GREY);
        House[] north={House.REPAIR,House.WEAVER,House.CHARTS};
        for (int i=-1;i<=1;i++) for (int s:BOTH) {
            int a=x+13*i,z=s*11;
            boolean east=p.random.nextBoolean();
            if (s>0 && i==1) continue;
            if (s>0 && i==-1) reefDiner(p,a,z);
            else stall(p,a,z,-s,s<0?north[i+1]:House.RESIN,east);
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
        p.npc(XIHAI_WANDERER,x,1,-11);
        p.npc(XIHAI_WANDERER,x,1,2);
        p.npc(XIHAI_CONVOY,x+10,1,-2);
    }

    private static void reefDiner(CityPlan p,int x,int z) {
        p.diner("sacred_reef_diner",x,1,z,6);
        // 海底冷食铺的贝顶向海市敞开，东侧备餐间留三格宽的回游空间
        p.fill(x-5,0,z-5,x+5,0,z+5,DARK);
        p.fill(x-4,0,z-4,x+4,0,z+4,Miststar.PLANKS.get());
        for (int s:BOTH) {
            for (int t:BOTH) {
                p.fill(x+4*s,1,z+4*t,x+4*s,6,z+4*t,IVORY);
                p.put(x+4*s,5,z+4*t,LAMP);
            }
            p.fill(x+4*s,6,z-4,x+4*s,6,z+4,RIB);
            p.fill(x-3,6,z+4*s,x+3,6,z+4*s,AQUA);
        }
        for (int i=-5;i<=5;i++) {
            int h=9-Math.abs(i)/2;
            p.fill(x+i,h,z-5,x+i,h,z+5,i%2==0?GLASS:WHITE);
            if (h>7) p.fill(x+i,7,z+4,x+i,h-1,z+4,WINDOW);
        }
        p.fill(x-3,1,z+4,x+3,2,z+4,RIB);
        p.fill(x-3,3,z+4,x+3,5,z+4,WINDOW);
        p.put(x,4,z+4,LAMP);
        p.fill(x+1,1,z-1,x+4,1,z-1,Miststar.PANEL.get());
        p.fill(x+1,1,z+3,x+4,1,z+3,WHITE);
        p.put(x+4,2,z+3,hatch(Direction.NORTH));
        p.job("chef_xihai",x+3,1,z+1);
        p.sign(x+4,3,z-5,Direction.NORTH,"海市鲜切","Reef Cuts");
        p.fill(x-3,1,z-2,x-3,1,z+2,AQUA);
        for (int i:new int[]{-2,0,2}) p.put(x-4,1,z+i,step(Blocks.PRISMARINE_STAIRS,Direction.WEST));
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
