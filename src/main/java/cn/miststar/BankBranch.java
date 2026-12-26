package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import static net.minecraft.world.level.block.Blocks.*;

// 柜台为原点，横向沿门面朝向顺时针转九十度，进深正向通往市集
record BankBranch(CityPlan plan,String profession,int x,int z,Direction facing) {
    private static final int[] SIDES={-1,1};
    private static final String[] FURBALL={
            "..W....",
            ".CWLWC.",
            "CWKWKWC",
            "WCBWBCW",
            "GPWWCPG",
            ".GCCCG.",
            "..P.P.."
    };

    // 单独识别分行，不挤占市场的发现半径、任务地点和战利品配额
    static boolean contains(CityPlan plan,BlockPos pos) {
        int h=pos.getY()-plan.base;
        if (h<0 || h>11) return false;
        int u=plan.city.u(pos.getX(),pos.getZ()),v=plan.city.v(pos.getX(),pos.getZ());
        for (var branch:plan.branches) {
            int dx=u-branch.x,dz=v-branch.z;
            int side=Math.abs(dx*branch.facing.getStepZ()-dz*branch.facing.getStepX());
            int d=dx*branch.facing.getStepX()+dz*branch.facing.getStepZ();
            if (d< -5 || d>4 || side>4) continue;
            if (d==4) return side<=2 && (h==0 || h==5 || h==4 && side==1);
            if (h<5) return side<=3;
            var state=plan.planned(pos);
            return state!=null && !state.isAir() && !state.is(WATER);
        }
        return false;
    }

    private int east(int u,int d) { return x-u*facing.getStepZ()+d*facing.getStepX(); }
    private int south(int u,int d) { return z+u*facing.getStepX()+d*facing.getStepZ(); }
    private void put(int u,int y,int d,Block b) { plan.put(east(u,d),y,south(u,d),b); }
    private void put(int u,int y,int d,BlockState state) { plan.put(east(u,d),y,south(u,d),state); }
    private void fill(int u,int y,int d,int a,int h,int b,Block block) {
        plan.fill(east(u,d),y,south(u,d),east(a,b),h,south(a,b),block);
    }

    private BlockState step(int side,Half half) {
        var up=side<0?facing.getClockWise():facing.getCounterClockWise();
        return QUARTZ_STAIRS.defaultBlockState().setValue(StairBlock.FACING,up).setValue(StairBlock.HALF,half);
    }

    void build() {
        var role=CityResidents.role(profession);
        var trim=switch (role) {
            case QIYUE_FORAGER -> CYAN_TERRACOTTA;
            case XIHAI_WANDERER -> DARK_PRISMARINE;
            case HENGGUANG_TRAVELER -> ORANGE_TERRACOTTA;
            case XINYU_RESIDENT -> BLUE_TERRACOTTA;
            default -> throw new IllegalArgumentException(profession);
        };
        var glass=switch (role) {
            case QIYUE_FORAGER -> LIME_STAINED_GLASS;
            case XIHAI_WANDERER -> CYAN_STAINED_GLASS;
            case HENGGUANG_TRAVELER -> YELLOW_STAINED_GLASS;
            default -> LIGHT_BLUE_STAINED_GLASS;
        };
        var medium=role.aquatic?WATER:AIR;
        // 市集已铺好地基和棚架，按原介质腾出整座分行，圣城的台阶和墙牌由城市计划统一含水
        fill(-4,1,-5,4,7,3,medium);
        fill(-3,0,-5,3,0,3,POLISHED_DIORITE);
        fill(-2,0,4,2,0,4,POLISHED_DIORITE);
        fill(-2,0,-4,2,0,2,SMOOTH_QUARTZ);
        fill(-3,1,-5,3,4,-5,QUARTZ_BRICKS);
        fill(-1,1,-5,1,3,-5,POLISHED_DEEPSLATE);
        put(0,2,-5,CHISELED_TUFF_BRICKS);
        for (int s:SIDES) {
            fill(3*s,1,-4,3*s,4,2,QUARTZ_BRICKS);
            for (int d:new int[]{-4,-1}) {
                fill(3*s,2,d,3*s,3,d+1,glass);
                fill(3*s,4,d,3*s,4,d+1,trim);
            }
            for (int d:new int[]{-5,-2,1}) fill(3*s,1,d,3*s,4,d,QUARTZ_PILLAR);
            fill(2*s,1,-5,2*s,3,-5,trim);
            put(2*s,3,-5,SEA_LANTERN);
            fill(s,0,0,s,0,4,trim);
            put(s,0,3,YELLOW_TERRACOTTA);
            put(2*s,1,0,SEA_LANTERN);
            put(s,1,0,POLISHED_DEEPSLATE);
            put(s,2,0,SMOOTH_QUARTZ_SLAB);
        }
        // 中间半格台面给昕羽行员留出视线，成年汐海人身后与两肩各保留一格水
        put(0,1,0,SMOOTH_QUARTZ_SLAB);
        int back=role.aquatic?-2:-1;
        plan.job(profession,east(0,back),1,south(0,back));
        roof(role,trim,glass,medium);
        portico(role,trim);
        plan.bankSign(east(2,3),2,south(2,3),facing);
    }

    private void roof(NpcRole role,Block trim,Block glass,Block medium) {
        fill(-4,5,-5,4,5,3,SMOOTH_QUARTZ);
        fill(-2,5,-4,2,5,1,medium);
        // 祈月折脊、汐海拱顶、恒洸逐级收台、昕羽两翼抬升，中部留采光井
        for (int u=-3;u<=3;u++) {
            int r=Math.abs(u);
            int h=switch (role) {
                case QIYUE_FORAGER -> 9-r;
                case XIHAI_WANDERER -> 8-r*r/4;
                case HENGGUANG_TRAVELER -> 8-(r+1)/2;
                default -> 7+Math.max(0,r-1);
            };
            if (h>6) {
                fill(u,6,-5,u,h-1,-5,QUARTZ_BRICKS);
                if (r==3) fill(u,6,-4,u,h-1,1,QUARTZ_BRICKS);
                else if (r==2) fill(u,6,-4,u,h-1,1,glass);
            }
            fill(u,h,-5,u,h,2,r%2==0?trim:SMOOTH_QUARTZ);
            if (r<=1) fill(u,h,-3,u,h,-1,glass);
        }
        for (int s:SIDES) {
            fill(2*s,5,-4,2*s,5,1,SMOOTH_QUARTZ);
            for (int d:new int[]{-3,0}) put(2*s,5,d,SEA_LANTERN);
        }
    }

    private void portico(NpcRole role,Block trim) {
        // 门洞和两边立柱之间留三格通道，长门楣与内外两排柱头相接
        fill(-2,5,4,2,5,4,SMOOTH_QUARTZ_SLAB);
        fill(-3,4,2,3,4,3,QUARTZ_BRICKS);
        put(0,4,3,CHISELED_QUARTZ_BLOCK);
        for (int s:SIDES) {
            fill(2*s,1,2,3*s,3,2,QUARTZ_BRICKS);
            put(2*s,3,2,SEA_LANTERN);
            put(3*s,1,3,CHISELED_QUARTZ_BLOCK);
            fill(3*s,2,3,3*s,4,3,QUARTZ_PILLAR);
            put(3*s,5,3,CHISELED_QUARTZ_BLOCK);
            put(s,4,4,step(s,Half.TOP));
            switch (role) {
                case QIYUE_FORAGER -> {
                    var hedge=Shore.block(Grove.MOON+"_leaves").defaultBlockState().setValue(LeavesBlock.PERSISTENT,true);
                    for (int d=1;d<=3;d++) put(4*s,6,d,hedge);
                    put(4*s,7,3,Miststar.STRIPE_LAMP.get());
                    put(4*s,8,3,hedge);
                }
                case XIHAI_WANDERER -> {
                    put(4*s,6,3,PRISMARINE_BRICKS);
                    put(4*s,7,3,SEA_LANTERN);
                    put(4*s,8,3,step(s,Half.BOTTOM));
                }
                case HENGGUANG_TRAVELER -> {
                    fill(4*s,6,3,4*s,8,3,trim);
                    put(4*s,9,3,SEA_LANTERN);
                    put(4*s,10,3,SMOOTH_QUARTZ_SLAB);
                }
                case XINYU_RESIDENT -> {
                    put(4*s,6,3,step(s,Half.TOP));
                    put(4*s,7,3,trim);
                    put(4*s,8,3,SEA_LANTERN);
                    put(4*s,9,3,step(-s,Half.BOTTOM));
                }
                default -> throw new IllegalArgumentException(profession);
            }
        }
        // 白毛球的顶毛和双足突出轮廓，眼睛上棕下黑，脸颊与腹部逐层压暗
        fill(-3,6,2,3,9,2,QUARTZ_BRICKS);
        fill(-2,10,2,2,10,2,QUARTZ_BRICKS);
        fill(-2,5,3,2,5,3,trim);
        fill(-3,6,3,3,9,3,trim);
        fill(-2,10,3,2,10,3,trim);
        for (int s:SIDES) put(3*s,10,3,step(s,Half.BOTTOM));
        fill(-2,11,2,2,11,3,POLISHED_DEEPSLATE_SLAB);
        for (int row=0;row<FURBALL.length;row++) for (int u=-3;u<=3;u++) {
            char pixel=FURBALL[row].charAt(u+3);
            if (pixel=='.') continue;
            put(u,11-row,3,switch (pixel) {
                case 'W' -> SMOOTH_QUARTZ;
                case 'L' -> SEA_LANTERN;
                case 'C' -> CALCITE;
                case 'G' -> LIGHT_GRAY_CONCRETE;
                case 'K' -> BROWN_TERRACOTTA;
                case 'B' -> BLACK_CONCRETE;
                case 'P' -> WHITE_TERRACOTTA;
                default -> throw new IllegalArgumentException(FURBALL[row]);
            });
        }
    }
}
