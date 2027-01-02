package cn.miststar;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

import static cn.miststar.NpcRole.*;
import static net.minecraft.world.level.block.Blocks.*;

final class AncestralCity {
    private final CityPlan p;
    private final int ox,oz;
    private final Rotation turn;
    private static final int[] SIDES={-1,1};

    private AncestralCity(CityPlan p,int ox,int oz,Rotation turn) {
        this.p=p;
        this.ox=ox;
        this.oz=oz;
        this.turn=turn;
    }

    // 各街区的局部正门朝南，坐标、窗扇与楼梯同步绕着门前街道转向
    private int east(int x,int z) {
        return ox+switch (turn) {
            case NONE -> x;
            case CLOCKWISE_90 -> -z;
            case CLOCKWISE_180 -> -x;
            case COUNTERCLOCKWISE_90 -> z;
        };
    }

    private int south(int x,int z) {
        return oz+switch (turn) {
            case NONE -> z;
            case CLOCKWISE_90 -> x;
            case CLOCKWISE_180 -> -z;
            case COUNTERCLOCKWISE_90 -> -x;
        };
    }

    private AncestralCity at(int x,int z,Rotation rotation) {
        return new AncestralCity(p,east(x,z),south(x,z),turn.getRotated(rotation));
    }

    private void fill(int x,int y,int z,int u,int v,int w,Block block) {
        fill(x,y,z,u,v,w,block.defaultBlockState());
    }

    private void fill(int x,int y,int z,int u,int v,int w,BlockState s) {
        int a=east(x,z),b=south(x,z),c=east(u,w),d=south(u,w);
        p.fill(Math.min(a,c),y,Math.min(b,d),Math.max(a,c),v,Math.max(b,d),s.rotate(turn));
    }

    private void put(int x,int y,int z,Block b) {
        p.put(east(x,z),y,south(x,z),b);
    }

    private void put(int x,int y,int z,BlockState s) {
        p.put(east(x,z),y,south(x,z),s.rotate(turn));
    }

    private void site(String id,int x,int z,int r) {
        p.site("ancestral_"+id,east(x,z),1,south(x,z),r);
    }

    private void npc(NpcRole role,int x,int z) {
        p.npc(role,east(x,z),1,south(x,z));
    }

    private void sign(int x,int z,String zh,String en) {
        p.sign(east(x,z),2,south(x,z),turn.rotate(Direction.SOUTH),zh,en);
    }

    private void chest(int x,int z,int level,boolean owned) {
        p.chest(east(x,z),1,south(x,z),level,owned);
    }

    private static Block timber(String part) {
        return BuiltInRegistries.BLOCK.getOptional(Cocoon.id(Grove.MOON+"_"+part)).orElseThrow();
    }

    private static BlockState facing(Block b,Direction direction) {
        return b.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,direction);
    }

    private static BlockState hedge() {
        return Shore.block(Grove.MOON+"_leaves").defaultBlockState().setValue(LeavesBlock.PERSISTENT,true);
    }

    private static Block lamp() {
        return Miststar.STRIPE_LAMP.get();
    }

    static void build(CityPlan p) {
        var city=new AncestralCity(p,0,0,Rotation.NONE);
        var districts=new ArrayList<>(List.of(0,1,2,3));
        Collections.shuffle(districts,p.random);
        for (Rotation side:Rotation.values()) {
            var street=city.at(0,0,side);
            street.ring(178,106,3);
            street.ring(144,86,0);
            street.ring(112,70,2);
            street.ring(70,44,0);
            street.ring(58,38,1);
            street.ring(31,17,0);
            int edge=side==Rotation.NONE || side==Rotation.COUNTERCLOCKWISE_90 ? p.radius-1 : p.radius;
            street.fill(-4,0,13,4,0,edge,STONE_BRICKS);
            street.fill(-3,0,13,3,0,edge,POLISHED_DIORITE);
            street.gate(178,9);
            street.gate(112,7);
            street.gate(58,5);
            street.homes(side==Rotation.NONE);
            street.middle(districts.get(side.ordinal()));
        }
        city.procession();
        city.sanctuary();
        for (Rotation side:Rotation.values()) city.at(0,0,side).courtLights();
        city.ancestor();
    }

    // 玻璃与原路面齐平，保留两侧雕塑、居中石道和所有门洞的净空
    private void inset(int x,int z,Block glass) {
        put(x,-1,z,lamp());
        put(x,0,z,glass);
    }

    private void pillar(int x,int z) {
        put(x,1,z,CHISELED_STONE_BRICKS);
        put(x,2,z,facing(lamp(),Direction.NORTH));
        put(x,3,z,x<0 ? CYAN_STAINED_GLASS : LIGHT_BLUE_STAINED_GLASS);
        put(x,4,z,POLISHED_DIORITE_SLAB);
    }

    // 草地里的灯窗带一道向祖树敞开的白石弧边
    private void gardenLight(int x,int z) {
        inset(x,z,LIGHT_BLUE_STAINED_GLASS);
        put(x-1,0,z,POLISHED_DIORITE);
        put(x+1,0,z,POLISHED_DIORITE);
        put(x,0,z+1,CALCITE);
    }

    private void courtLights() {
        // 每个街区负责一个直角扇面，斜线上的同一灯位只在右半边铺一次
        pillar(14,14);
        inset(24,24,WHITE_STAINED_GLASS);
        gardenLight(29,29);
        gardenLight(39,39);
        // 两侧板根的跨度分别为五十一格与四十五格，灯位随落地处错开
        pillar(-13,44);
        pillar(13,53);
        for (int s:SIDES) {
            inset(s*8,15,LIGHT_BLUE_STAINED_GLASS);
            pillar(s*19,21);
            inset(s*9,27,LIGHT_BLUE_STAINED_GLASS);
            inset(s*11,31,WHITE_STAINED_GLASS);
            inset(s*20,28,WHITE_STAINED_GLASS);
            pillar(s*25,35);
            gardenLight(s*7,40);
            gardenLight(s*18,39);
            gardenLight(s*7,50);
            gardenLight(s*19,50);
            gardenLight(s*25,46);
            pillar(s*33,41);
            gardenLight(s*34,53);
            gardenLight(s*43,48);

            for (int z=17;z<=187;z+=10) inset(s*2,z,WHITE_STAINED_GLASS);
            for (int x=10;x<=58;x+=10) inset(s*x,77,WHITE_STAINED_GLASS);
            for (int x=50;x<=56;x+=6) inset(s*x,114-x,WHITE_STAINED_GLASS);
            for (int x=92;x<=110;x+=6) {
                var surface=p.planned(p.city.pos(east(s*x,230-x),0,south(s*x,230-x)));
                if (surface!=null && surface.is(POLISHED_DIORITE)) inset(s*x,230-x,WHITE_STAINED_GLASS);
            }
            if (turn==Rotation.NONE) {
                for (int z:new int[]{90,94,104,108,117,127,136,145,154,163,171})
                    inset(s*7,z,LIGHT_BLUE_STAINED_GLASS);
            }
        }
    }

    // 八边形转角按一格一阶收束，两相邻街区在对角线共用最后一排
    private void ring(int r,int edge,int height) {
        for (int side:SIDES) {
            edge(side*5,side*edge,r,height);
            for (int x=edge+1;x<=(r+edge)/2;x++) edge(side*x,side*x,r+edge-x,height);
            for (int x=12;x<edge;x+=16) {
                int z=height==0 ? r+4 : r;
                put(side*x,1,z,CHISELED_STONE_BRICKS);
                fill(side*x,2,z,side*x,3,z,POLISHED_TUFF);
                put(side*x,4,z,lamp());
                put(side*x,5,z,POLISHED_DIORITE_SLAB);
            }
        }
    }

    private void edge(int a,int b,int z,int height) {
        if (height==0) {
            fill(a,0,z-3,b,0,z+3,POLISHED_ANDESITE);
            fill(a,0,z-2,b,0,z+2,STONE_BRICKS);
            fill(a,0,z,b,0,z,POLISHED_DIORITE);
        } else {
            fill(a,1,z-1,b,height,z,STONE_BRICKS);
            fill(a,height+1,z-1,b,height+1,z,POLISHED_DIORITE_SLAB);
        }
    }

    private void gate(int z,int h) {
        for (int s:SIDES) {
            fill(5*s,1,z-2,8*s,h-1,z+2,STONE_BRICKS);
            fill(5*s,1,z-3,5*s,h,z+3,POLISHED_DIORITE);
            fill(6*s,h,z-3,9*s,h,z+3,CHISELED_STONE_BRICKS);
            put(5*s,h,z+3,lamp());
            put(7*s,h-3,z+3,lamp());
            fill(4*s,1,z-1,4*s,h-1,z+1,POLISHED_ANDESITE);
        }
        fill(-5,h-1,z-1,5,h,z+1,POLISHED_DIORITE);
        fill(-8,h+1,z-2,8,h+1,z+2,STONE_BRICK_SLAB);
        fill(-2,h+1,z-1,2,h+1,z+1,POLISHED_TUFF);
        put(0,h+2,z,CHISELED_STONE_BRICKS);
        put(0,h-1,z+1,lamp());
    }

    private enum House { GARDEN, WEAVER, LODGING, CARVER, KITCHEN, MAPS, FAMILY, WISHES }

    private void homes(boolean main) {
        // 外街与内街交错排铺，门前最近的三间是有人值守的作坊和客房
        var uses=House.values();
        for (int s:SIDES) {
            int first=Math.floorMod(p.seed+turn.ordinal()*2+(s<0 ? 4 : 0),uses.length);
            for (int i=1;i<=5;i++) {
                int x=s*20*i;
                if (i==1 && main) continue;
                fill(x-1,0,128,x+1,0,161,POLISHED_ANDESITE);
                int z=159+p.random.nextInt(4);
                var outer=at(x,z,Rotation.CLOCKWISE_180);
                if (i==1 && s>0) {
                    var use=switch (turn) {
                        case CLOCKWISE_90 -> House.WEAVER;
                        case CLOCKWISE_180 -> House.LODGING;
                        default -> House.GARDEN;
                    };
                    int depth=outer.home(use,true);
                    if (use==House.GARDEN) outer.npc(QIYUE_FORAGER,0,1);
                    else p.job(use==House.WEAVER?"tailor":"innkeeper",outer.east(0,1),1,outer.south(0,1));
                    switch (use) {
                        case WEAVER -> outer.sign(-1,depth+1,"祭衣铺","Robe Shop");
                        case LODGING -> outer.sign(-1,depth+1,"行客小舍","Wayside Inn");
                        case GARDEN -> outer.sign(-1,depth+1,"盏碟花房","Bloom House");
                    }
                } else outer.home(uses[(first+i-1)%uses.length],i==1 || i==4 && s<0);
                if (i<=4) at(x,127+p.random.nextInt(4),Rotation.NONE).home(uses[(first+i+3)%uses.length],false);
            }
            fill(s*107,0,121,s*110,0,148,STONE_BRICKS);
            at(s*109,140,Rotation.CLOCKWISE_180).home(uses[(first+6)%uses.length],false);
            if (s>0) {
                fill(98,0,107,100,0,129,POLISHED_ANDESITE);
                at(99,102,Rotation.NONE).home(House.MAPS,false);
            }
            for (int i=main?1:0;i<4;i++) tree(s*(30+i*20),p.random.nextBoolean()?170:119);
            if (!main) {
                at(s*10,139,Rotation.NONE).stall(s>0);
                if (s>0) npc(QIYUE_FORAGER,10,142);
            }
        }
        npc(QIYUE_GUARD,3,176);
        if (!main) npc(QIYUE_CHILD,10,144);
    }

    private int home(House use,boolean stores) {
        int w=5+p.random.nextInt(3),d=5+p.random.nextInt(2),h=5+p.random.nextInt(3);
        shell(w,d,h);
        int hand=p.random.nextBoolean() ? 1 : -1;
        int variation=p.random.nextInt(3);
        // 床头靠后窗，矮屏与横梁隔开寝处，另一侧的墙角留给原有私箱
        bed(hand*(w-2),-d+1,switch(variation) {
            case 0 -> CYAN_BED;
            case 1 -> LIGHT_BLUE_BED;
            default -> WHITE_BED;
        });
        put(hand*(w-1),1,-d+1,CRAFTING_TABLE);
        fill(hand*(w-1),1,-d+3,hand*(w-1),h-1,-d+3,timber("stripped_log"));
        fill(hand*2,h-1,-d+3,hand*(w-2),h-1,-d+3,beam());
        fill(hand*2,1,-d+3,hand*(w-2),1,-d+3,timber("planks"));
        fill(hand*2,2,-d+3,hand*(w-2),2,-d+3,screen(Direction.NORTH));
        put(hand*2,h-2,-d+3,lamp());
        fill(-1,0,-d+1,1,0,d-1,POLISHED_DIORITE);
        fill(0,0,-d+1,0,0,d-1,SMOOTH_STONE);
        roofLadder(w,h,hand);
        if (stores) chest(-hand*(w-2),-d+1,1,true);
        else put(-hand*(w-2),1,-d+1,timber("planks"));
        switch (use) {
            case WEAVER -> weaver(w,d,h,-hand,variation);
            case GARDEN -> garden(w,d,h,-hand);
            case CARVER -> carver(w,d,h,-hand);
            case KITCHEN -> kitchen(w,d,h,-hand);
            case LODGING, FAMILY -> bedrooms(w,d,h,-hand,use==House.LODGING);
            case MAPS, WISHES -> study(w,d,h,-hand,use==House.MAPS);
        }
        return d;
    }

    private static BlockState beam() {
        return timber("stripped_log").defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.X);
    }

    private static BlockState screen(Direction face) {
        return facing(timber("trapdoor"),face).setValue(BlockStateProperties.OPEN,true);
    }

    private static BlockState counter() {
        return timber("slab").defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE,SlabType.TOP);
    }

    private static BlockState waterTub() {
        return WATER_CAULDRON.defaultBlockState().setValue(BlockStateProperties.LEVEL_CAULDRON,3);
    }

    private void bed(int x,int z,Block colour) {
        bed(x,1,z,colour);
    }

    private void bed(int x,int y,int z,Block colour) {
        var state=facing(colour,Direction.NORTH);
        put(x,y,z,state.setValue(BedBlock.PART,BedPart.HEAD));
        put(x,y,z+1,state.setValue(BedBlock.PART,BedPart.FOOT));
    }

    private void roofLadder(int w,int h,int s) {
        int x=s*(w-1);
        fill(s*w,1,1,s*w,h,1,POLISHED_TUFF);
        fill(x,1,1,x,h,1,facing(LADDER,s>0?Direction.WEST:Direction.EAST));
        fill(x,h+1,1,0,h+1,1,AIR);
        fill(x-s,h,1,0,h,1,timber("planks"));
    }

    private void weaver(int w,int d,int h,int s,int variation) {
        // 一匹帛从梁上垂到织机旁，卷料架、染缸与临街量衣台分开布置
        int x=s*(w-1);
        Block dye=switch(variation) {
            case 0 -> BLUE_WOOL;
            case 1 -> PURPLE_WOOL;
            default -> CYAN_WOOL;
        };
        fill(x,1,-3,x,1,-1,timber("planks"));
        fill(x,2,-3,x,h-2,-3,dye);
        fill(x,3,-2,x,h-2,-2,WHITE_WOOL);
        fill(x,2,-1,x,h-2,-1,LIGHT_BLUE_WOOL);
        fill(x,h-1,-3,x,h-1,-1,timber("stripped_wood"));
        put(x-s,1,-2,facing(LOOM,Direction.SOUTH));
        put(x,1,0,waterTub());
        fill(s*2,1,2,x,1,2,counter());
        put(x,2,2,dye);
        fill(-s*2,1,3,-s*3,1,3,facing(timber("stairs"),Direction.SOUTH));
        // 布檐向外低垂一层，两端以木柱挑出
        for (int t:SIDES) fill(t*(w-1),1,d+2,t*(w-1),3,d+2,timber("log"));
        for (int a=1-w;a<w;a++) {
            Block cloth=(a&1)==0 ? dye : WHITE_WOOL;
            fill(a,4,d+1,a,4,d+2,cloth);
            if ((a&1)==0) put(a,3,d+2,cloth);
        }
        for (int t:SIDES) fill(t*2,h+1,-1,t*2,h+3,-1,timber("log"));
        fill(-2,h+4,-1,2,h+4,-1,beam());
        fill(-1,h+2,-1,-1,h+3,-1,dye);
        fill(0,h+3,-1,1,h+3,-1,WHITE_WOOL);
    }

    private void garden(int w,int d,int h,int s) {
        // 挑空采光井下有高低两排水盆，工具沿侧窗放置
        int x=s*(w-1);
        put(s*2,1,-2,COMPOSTER);
        put(x,1,-2,waterTub());
        fill(x,1,0,x,1,3,CHISELED_TUFF_BRICKS);
        for (int z:new int[]{0,2,3}) put(x,2,z,basin());
        fill(-s*2,1,3,-s*(w-1),1,3,counter());
        put(-s*2,2,3,basin());
        put(-s*3,2,3,Shore.block(DishBasin.ID));
        fill(-2,h,-2,2,h,0,LIGHT_BLUE_STAINED_GLASS);
        for (int t:SIDES) {
            fill(t*(w-1),1,d+1,t*(w-1),h,d+1,timber("log"));
            fill(t*(w-1),3,d+2,t*(w-1),h,d+2,hedge());
            fill(t*2,1,d+1,t*(w-2),1,d+1,POLISHED_DIORITE);
            put(t*2,2,d+1,basin());
            fill(t*2,h+1,-2,t*2,h+3,-2,timber("stripped_log"));
            fill(t*2,h+1,2,t*2,h+3,2,timber("stripped_log"));
            fill(t*2,h+4,-2,t*2,h+4,2,hedge());
            put(t,h+1,-2,basin());
        }
        fill(-w+1,h,d+1,w-1,h,d+1,beam());
        fill(-w+1,h+1,d,w-1,h+1,d+1,hedge());
        for (int z=-2;z<=2;z+=2) fill(-2,h+4,z,2,h+4,z,timber("slab"));
    }

    private void carver(int w,int d,int h,int s) {
        int x=s*(w-1);
        fill(x,1,-3,x,1,0,POLISHED_ANDESITE);
        put(x,2,-3,CHISELED_TUFF);
        put(x,2,-2,CALCITE);
        put(x,2,0,CHISELED_STONE_BRICKS);
        put(s*2,1,-2,facing(STONECUTTER,Direction.SOUTH));
        put(s*2,1,0,facing(GRINDSTONE,Direction.SOUTH)
                .setValue(BlockStateProperties.ATTACH_FACE,AttachFace.FLOOR));
        fill(-s*2,1,3,-s*3,1,3,POLISHED_TUFF);
        put(-s*3,2,3,CALCITE);
        fill(s*2,1,3,x,1,3,POLISHED_DIORITE_SLAB);
        // 三层石门套和透空齿饰框住雕石铺，窗下展出未完工的白石
        for (int t:SIDES) {
            fill(t*3,1,d+1,t*3,h,d+2,POLISHED_DIORITE);
            put(t*3,1,d+2,CHISELED_TUFF_BRICKS);
            put(t*3,h-1,d+2,CHISELED_TUFF);
            put(t*2,h-1,d+2,facing(POLISHED_DIORITE_STAIRS,t>0 ? Direction.EAST : Direction.WEST)
                    .setValue(BlockStateProperties.HALF,Half.TOP));
            put(t*2,h+1,d+1,CHISELED_TUFF_BRICKS);
            put(t*4,1,d+1,POLISHED_TUFF);
            put(t*4,2,d+1,t<0 ? CALCITE : POLISHED_DIORITE_SLAB);
        }
        fill(-3,h,d+1,3,h,d+2,TUFF_BRICKS);
        fill(-1,h+1,d+1,1,h+1,d+1,CALCITE);
        put(0,h+2,d+1,POLISHED_DIORITE_SLAB);
    }

    private void kitchen(int w,int d,int h,int s) {
        int x=s*(w-1);
        // 烟道从灶上穿出天台，临街的一扇窗改作取餐口
        put(x,1,-2,facing(SMOKER,s>0 ? Direction.WEST : Direction.EAST));
        fill(x,2,-2,x,h+2,-2,BRICKS);
        fill(x,2,-3,x,2,-1,CHISELED_TUFF_BRICKS);
        put(x,h+3,-2,STONE_BRICK_SLAB);
        put(x,1,-1,counter());
        put(x,1,0,waterTub());
        fill(s*2,2,d,s*(w-2),3,d,AIR);
        fill(s*2,1,d,s*(w-2),1,d+1,counter());
        fill(s*2,4,d+1,x,4,d+2,timber("slab"));
        fill(x,1,d+2,x,3,d+2,timber("log"));
        fill(-s*2,1,2,-s*2,1,d-1,counter());
        fill(-s*3,1,2,-s*3,1,d-1,facing(timber("stairs"),s>0 ? Direction.WEST : Direction.EAST));
        put(-s*2,2,d-1,basin());
        fill(s*2,1,2,x,1,2,timber("planks"));
        put(x,2,2,WHITE_CARPET);
    }

    private void bedrooms(int w,int d,int h,int s,boolean guests) {
        // 后窗两间卧榻之间的过道直通正门，客舍前窗另给同行者一张床
        bed(s*2,-d+1,WHITE_BED);
        if (guests) {
            bed(-s*2,2,BLUE_BED);
            fill(s*2,1,-d+3,s*(w-1),2,-d+3,timber("planks"));
            fill(s*(w-2),1,-d+3,s*(w-2),2,-d+3,AIR);
            put(s*(w-1),1,0,waterTub());
            fill(s*2,1,2,s*(w-1),1,2,counter());
            put(s*2,2,2,basin());
        } else {
            fill(s*2,1,-1,s*2,1,2,counter());
            for (int z:new int[]{-1,2}) put(s*3,1,z,facing(timber("stairs"),s>0?Direction.EAST:Direction.WEST));
            put(s*2,2,0,basin());
            put(s*(w-1),1,d-1,BOOKSHELF);
            put(s*(w-1),2,d-1,lamp());
        }
        fill(-s*(guests?3:2),1,3,-s*(w-1),1,3,facing(timber("stairs"),Direction.SOUTH));
        if (guests) {
            // 深廊两边各设一席，屋上有朝向树冠的露台
            for (int t:SIDES) {
                fill(t*(w-1),1,d+2,t*(w-1),3,d+2,CHISELED_TUFF_BRICKS);
                fill(t*2,1,d+1,t*(w-2),1,d+1,facing(timber("stairs"),Direction.NORTH));
                put(t*3,3,d+2,lamp());
            }
            fill(-w,4,d+1,w,4,d+2,POLISHED_DIORITE_SLAB);
            fill(-w+1,4,d+2,w-1,4,d+2,beam());
            fill(-2,h+1,-1,2,h+1,-1,facing(timber("stairs"),Direction.NORTH));
            fill(-1,h+1,0,1,h+1,0,counter());
        } else {
            for (int t:SIDES) {
                fill(t*2,1,d+1,t*(w-2),1,d+1,timber("planks"));
                fill(t*2,2,d+1,t*(w-2),2,d+1,hedge());
                fill(t*(w-1),2,d+1,t*(w-1),3,d+1,screen(Direction.NORTH));
            }
            fill(-2,h,-2,2,h,-1,timber("planks"));
            fill(-2,h+1,-2,2,h+1,-2,facing(timber("stairs"),Direction.NORTH));
            put(0,h+1,0,basin());
        }
    }

    private void study(int w,int d,int h,int s,boolean maps) {
        int x=s*(w-1);
        if (maps) {
            fill(x,1,-3,x,2,-1,BOOKSHELF);
            put(s*2,1,-2,CARTOGRAPHY_TABLE);
            put(s*2,1,0,facing(LECTERN,Direction.SOUTH));
            fill(-s*2,1,3,-s*(w-1),1,3,counter());
            put(-s*2,1,2,facing(timber("stairs"),Direction.NORTH));
            // 登上四面开敞的小阁可在檐下展开地图
            fill(-3,h,-2,3,h,2,timber("planks"));
            fill(-3,h+1,-2,3,h+1,2,AIR);
            for (int t:SIDES) for (int u:SIDES)
                fill(t*3,h+1,u*2,t*3,h+3,u*2,timber("log"));
            fill(-4,h+4,-3,4,h+4,3,timber("slab"));
            fill(-3,h+4,-2,3,h+4,2,timber("planks"));
            fill(-2,h+5,-1,2,h+5,1,POLISHED_DIORITE_SLAB);
            put(0,h+3,0,lamp());
            put(0,h+1,-1,CARTOGRAPHY_TABLE);
            fill(-1,h+1,-2,1,h+1,-2,screen(Direction.SOUTH));
        } else {
            // 制牌铺从带皮木料到素牌分列，檐下实挂一块空牌
            fill(x,1,-3,x,1,-1,timber("log"));
            fill(x,2,-3,x,2,-2,timber("stripped_log"));
            fill(s*2,1,-1,s*2,1,1,counter());
            put(s*2,1,0,CRAFTING_TABLE);
            fill(-s*2,1,3,-s*(w-1),1,3,timber("planks"));
            fill(-s*2,2,3,-s*(w-1),2,3,screen(Direction.NORTH));
            for (int t:SIDES) {
                fill(t*3,1,d+2,t*3,4,d+2,timber("stripped_log"));
                put(t*2,3,d+2,CHAIN);
                put(t*2,2,d+2,screen(Direction.SOUTH));
            }
            fill(-4,4,d+2,4,4,d+2,beam());
            fill(-3,5,d+1,3,5,d+2,timber("slab"));
            put(0,3,d+2,timber("hanging_sign"));
        }
    }

    private void shell(int w,int d,int h) {
        Block wall=switch(p.random.nextInt(3)) {
            case 0 -> POLISHED_DIORITE;
            case 1 -> TUFF_BRICKS;
            default -> STONE_BRICKS;
        };
        fill(-w,0,-d,w,0,d,POLISHED_ANDESITE);
        fill(-w+1,0,-d+1,w-1,0,d-1,timber("planks"));
        for (int s:SIDES) {
            fill(-w+1,1,s*d,w-1,h-1,s*d,wall);
            fill(s*w,1,-d+1,s*w,h-1,d-1,wall);
            fill(s*w,2,-1,s*w,3,1,LIGHT_BLUE_STAINED_GLASS);
            for (int t:SIDES) {
                fill(s*w,1,t*d,s*w,h,t*d,POLISHED_TUFF);
                put(s*w,h-1,t*d,CHISELED_TUFF);
                fill(s*2,2,t*d,s*(w-2),3,t*d,WHITE_STAINED_GLASS);
                fill(s*2,1,t*(d+1),s*(w-2),1,t*(d+1),STONE_BRICK_SLAB);
                put(s*(w-1),3,t*d,CHISELED_STONE_BRICKS);
            }
        }
        var door=facing(timber("door"),Direction.NORTH);
        put(0,1,d,door);
        put(0,2,d,door.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,DoubleBlockHalf.UPPER));
        put(0,3,d,lamp());
        fill(-1,4,d+1,1,4,d+1,STONE_BRICK_SLAB);
        fill(-w,h,-d,w,h,d,SMOOTH_STONE);
        fill(-w+1,h,-d+1,w-1,h,d-1,DIRT);
        for (int s:SIDES) {
            fill(-w,h+1,s*d,w,h+1,s*d,POLISHED_TUFF_SLAB);
            fill(s*w,h+1,-d+1,s*w,h+1,d-1,POLISHED_TUFF_SLAB);
            fill(s*(w-2),h+1,-d+2,s*(w-2),h+1,d-2,Shore.block("line_leaf_grass"));
            int z=s*(d-2);
            fill(-w+1,h+1,z,w-1,h+1,z,hedge());
            fill(s*w,h+1,z,s*(w+1),h+1,z,hedge());
            fill(s*(w+1),2+p.random.nextInt(h-2),z,s*(w+1),h,z,hedge());
        }
        put(0,h-1,0,lamp());
    }

    private void stall(boolean cloth) {
        fill(-3,0,-2,3,0,2,POLISHED_ANDESITE);
        for (int s:SIDES) for (int t:SIDES) fill(s*3,1,t*2,s*3,4,t*2,timber("log"));
        fill(-3,1,2,1,1,2,timber("planks"));
        for (int i=-3;i<=3;i++) {
            Block canopy=i%2==0 ? WHITE_TERRACOTTA : cloth ? CYAN_TERRACOTTA : BLUE_TERRACOTTA;
            fill(i,5,-2,i,5,2,canopy);
            put(i,4,3,canopy);
        }
        put(2,4,1,lamp());
        put(-2,1,-1,cloth ? facing(LOOM,Direction.SOUTH) : CRAFTING_TABLE.defaultBlockState());
        if (cloth) {
            fill(-1,2,-2,-1,4,-2,CYAN_WOOL);
            fill(0,3,-2,0,4,-2,WHITE_WOOL);
            fill(1,2,-2,1,4,-2,BLUE_WOOL);
            put(-2,2,2,LIGHT_BLUE_CARPET);
            put(-1,2,2,WHITE_CARPET);
            put(0,2,2,CYAN_CARPET);
        } else {
            put(2,1,-1,waterTub());
            put(-2,2,2,basin());
            put(0,2,2,Shore.block(DishBasin.ID));
            fill(-1,1,-2,1,1,-2,timber("planks"));
            fill(-1,2,-2,1,2,-2,screen(Direction.NORTH));
        }
    }

    private void procession() {
        site("gate",0,178,12);
        site("procession",0,151,16);
        site("wishes",0,117,13);
        site("square",0,98,11);
        sign(-5,182,"祈月祖地","Ancestral City");
        sign(5,116,"祈愿门","Wish Gate");
        fill(-9,0,86,9,0,172,POLISHED_DIORITE);
        fill(-2,0,86,2,0,172,SMOOTH_STONE);
        for (int s:SIDES) {
            fill(s*4,0,86,s*4,0,172,POLISHED_TUFF);
            var inward=s<0 ? Direction.EAST : Direction.WEST;
            // 序列起于枝上仰望的主祭司，末座为在任者留空
            int[] forms=s<0 ? new int[]{0,1,2,0,1} : new int[]{1,2,0,2,-1};
            for (int n=0;n<forms.length;n++) statue(s*7,168-n*9,inward,forms[n]);
            statue(s*8,99,inward,s==1?1:2);
            fill(s*6,1,97,s*10,1,97,POLISHED_ANDESITE_SLAB);
            fill(s*6,1,101,s*10,1,101,POLISHED_ANDESITE_SLAB);
        }
        put(-6,2,168,basin());
        statue(-14,91,Direction.SOUTH,0);
        p.job("pilgrim",-3,1,161);
        npc(QIYUE_GUARD,-3,114);
        fill(-23,0,145,-21,0,151,POLISHED_ANDESITE);
        at(-22,160,Rotation.CLOCKWISE_180).inn();
        for (int s:SIDES) fill(s*23,0,132,s*25,0,141,POLISHED_ANDESITE);
        int depth=at(24,129,Rotation.NONE).home(House.GARDEN,true);
        site("roof",24,130,9);
        npc(QIYUE_FORAGER,24,131);
        sign(23,130+depth,"花园石屋","Garden House");
        at(-24,128,Rotation.NONE).home(House.CARVER,false);
        site("market",22,158,12);
        fill(13,0,149,31,0,168,STONE_BRICKS);
        for (int x:new int[]{18,27}) at(x,164,Rotation.CLOCKWISE_180).stall(x==18);
        at(27,153,Rotation.NONE).stall(true);
        p.job("tailor",18,1,164);
        // 门廊沿北侧环街开口，台阶前的石路接到街沿，南侧留给市集通行
        fill(16,0,148,20,0,148,POLISHED_DIORITE);
        p.bank("banker_qiyue",18,153,Direction.NORTH);
        sign(24,156,"祭服市集","Vestment Market");
        chest(28,164,2,true);
        wishTree(-11,120);
        pool(11,120,3);
    }

    private void inn() {
        site("inn",0,4,12);
        p.diner("ancestral_moon_court",east(-5,1),1,south(-5,1),4);
        shell(9,8,7);
        sign(-1,9,"朝圣客舍","Pilgrims' Inn");
        sign(1,9,"月庭食堂","Moon Court");
        fill(-3,6,-2,3,7,3,AIR);
        fill(-3,0,-2,3,0,3,POLISHED_DIORITE);
        fill(-1,0,4,1,0,7,POLISHED_DIORITE);
        fill(-7,1,-2,-2,1,-2,timber("planks"));
        put(-6,2,-2,basin());
        put(-2,2,-2,WHITE_CARPET);
        put(-8,1,-4,facing(SMOKER,Direction.EAST));
        put(-8,1,-3,waterTub());
        // 西厢的蒸笼和汤锅共用石案，出餐窗与客舍柜台分居廊柱两边
        put(-8,1,-2,facing(Kitchen.block("steamer"),Direction.EAST));
        put(-8,1,-1,facing(Kitchen.block("stockpot"),Direction.EAST));
        fill(-8,1,0,-6,1,0,counter());
        fill(-8,3,0,-6,3,0,beam());
        put(-7,3,0,lamp());
        p.job("chef_qiyue",east(-7,-1),1,south(-7,-1));
        put(8,1,-3,CRAFTING_TABLE);
        fill(-1,1,-7,-1,4,-3,POLISHED_TUFF);
        // 后廊连通两翼卧房，天井边有栏杆，挑檐下的长桌供旅客共餐
        fill(-4,4,-7,4,4,-3,timber("planks"));
        fill(-3,5,-3,3,5,-3,screen(Direction.NORTH));
        put(0,3,-3,lamp());
        for (int s:SIDES) {
            put(s*3,1,0,basin());
            bed(s*5,-6,CYAN_BED);
            bed(s*3,-6,WHITE_BED);
            put(s*4,1,-6,timber("planks"));
            put(s*4,2,-6,lamp());
            fill(s*4,4,-7,s*8,4,7,timber("planks"));
            fill(s*4,5,-2,s*4,5,7,screen(s<0 ? Direction.WEST : Direction.EAST));
            bed(s*6,5,-6,LIGHT_BLUE_BED);
            put(s*7,5,-6,BOOKSHELF);
            put(s*7,6,-6,lamp());
            for (int z:new int[]{-2,5}) {
                int x=s*(z<0 ? 5 : 4);
                fill(x,1,z,x,3,z,timber("stripped_log"));
                put(x,3,z,lamp());
            }
            fill(s*5,1,2,s*5,1,4,facing(timber("stairs"),s<0 ? Direction.WEST : Direction.EAST));
            fill(s*3,1,2,s*3,1,4,counter());
            put(s*3,2,3,WHITE_CARPET);
            fill(s*4,1,10,s*4,3,10,POLISHED_TUFF);
            fill(s*4,4,10,s*4,5,10,CHISELED_TUFF_BRICKS);
            put(s*3,4,10,lamp());
        }
        fill(-5,6,9,5,6,10,POLISHED_DIORITE_SLAB);
        fill(-4,5,10,4,5,10,beam());
        fill(-2,6,10,2,6,10,hedge());
        fill(-7,5,1,-7,5,5,facing(timber("stairs"),Direction.WEST));
        fill(-5,5,1,-5,5,5,counter());
        put(-5,6,3,basin());
        // 楼梯升四格，最上一级以北保留两格转身处
        fill(6,4,2,7,4,4,AIR);
        for (int i=1;i<=4;i++) {
            if (i>1) fill(6,1,5-i,7,i-1,5-i,POLISHED_TUFF);
            fill(6,i,5-i,7,i,5-i,facing(timber("stairs"),Direction.NORTH));
        }
        roofLadder(9,7,1);
        fill(0,7,1,3,7,1,AIR);
        p.job("innkeeper",east(-4,-3),1,south(-4,-3));
        p.job("pilgrim",east(3,-3),1,south(3,-3));
        chest(7,-5,2,true);
        chest(-7,5,1,false);
        // 二楼客房床边的行李和楼梯对面共用的茶水间分开。
        p.chest(east(8,-4),5,south(8,-4),2,true);
        p.chest(east(-8,0),5,south(-8,0),1,false);
    }

    private void statue(int x,int z,Direction face,int form) {
        fill(x-1,1,z-1,x+1,1,z+1,POLISHED_TUFF);
        put(x+face.getStepX(),1,z+face.getStepZ(),CHISELED_TUFF_BRICKS);
        if (form<0) return;
        WhiteStoneStatue.place(new BlockPos(x,2,z),face,form,(q,state)->put(q.getX(),q.getY(),q.getZ(),state));
    }

    private void wishTree(int x,int z) {
        fill(x-1,0,z-1,x+1,0,z+1,POLISHED_TUFF);
        fill(x,1,z,x,5,z,timber("log"));
        var cross=timber("log").defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.X);
        for (int s:SIDES) {
            int y=s<0 ? 4 : 5;
            fill(x,y,z,x+s*4,y,z,cross);
            put(x+s*3,y+1,z,timber("log"));
            fill(x+s*3,y+2,z,x+s*5,y+2,z,hedge());
            for (int n=1;n<=4;n++) {
                int a=x+s*n;
                if (n%2==1) put(a,y-1,z,timber("hanging_sign"));
                else {
                    put(a,y-1,z,CHAIN);
                    put(a,y-2,z,facing(timber("trapdoor"),Direction.SOUTH).setValue(BlockStateProperties.OPEN,true));
                }
            }
        }
    }

    // 同一城有上百株普通祈月树，三种天然树形只求解一次枝叶距离
    private record Row(int x,int y,int z,int end,BlockState state) {}
    private static final class Young {
        static final List<List<Row>> FORMS=List.of(rows(0),rows(1),rows(2));
        private static List<Row> rows(int form) {
            var blocks=new HashMap<BlockPos,BlockState>();
            Grove.structure(Grove.MOON,form,BlockPos.ZERO.above(),blocks::put);
            var result=new ArrayList<Row>();
            blocks.forEach((pos,state)->{
                if (blocks.get(pos.west())==state) return;
                var end=pos;
                while (blocks.get(end.east())==state) end=end.east();
                result.add(new Row(pos.getX(),pos.getY(),pos.getZ(),end.getX(),state));
            });
            return List.copyOf(result);
        }
    }

    private void tree(int x,int z) {
        put(x,0,z,DIRT);
        for (var row:Young.FORMS.get(p.random.nextInt(3))) {
            fill(x+row.x,row.y,z+row.z,x+row.end,row.y,z+row.z,row.state);
        }
    }

    private void pool(int x,int z,int r) {
        for (int t=-r;t<=r;t++) {
            int a=r-Math.max(0,Math.abs(t)-r/2);
            fill(x-a,-1,z+t,x+a,0,z+t,POLISHED_ANDESITE);
            if (Math.abs(t)<r) fill(x-a+1,0,z+t,x+a-1,0,z+t,WATER);
        }
        put(x,1,z,Shore.block(DishBloom.ID));
    }

    private void middle(int district) {
        for (int s:SIDES) {
            fill(s*38,0,72,s*42,0,82,STONE_BRICKS);
            fill(s*57,0,56,s*59,0,108,STONE_BRICKS);
            fill(s*6,0,76,s*59,0,78,POLISHED_ANDESITE);
            for (int x=18;x<=42;x+=8) tree(s*x,63);
            for (int i=0;i<4;i++) {
                int x=s*(24+6*i);
                int z=65+p.random.nextInt(2);
                var grass=TallGrass.stem(Direction.SOUTH);
                fill(x,0,z,x+2,0,z,GRASS_BLOCK);
                fill(x,1,z,x+2,1,z,grass);
                fill(x,2,z,x+2,2,z,grass.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF,DoubleBlockHalf.UPPER));
            }
        }
        // 四角的林池将内外两带窄巷分开，专门建筑按街区整对换向
        pool(72,72,6);
        for (int x=63;x<=81;x+=9) for (int z:new int[]{63,81}) tree(x,z);
        int offset=p.random.nextBoolean() ? 40 : -40;
        var left=at(-offset,92,Rotation.CLOCKWISE_180);
        var right=at(offset,92,Rotation.CLOCKWISE_180);
        switch (district) {
            case 0 -> { left.court(); right.residence(); }
            case 1 -> { left.hall(); right.watch(); }
            case 2 -> { left.memorial(); right.ruin(); }
            case 3 -> { left.tombs(); right.nursery(); }
        }
        if (turn==Rotation.CLOCKWISE_90) reserve();
        else if (turn!=Rotation.NONE) {
            for (int z:new int[]{83,96,106}) for (int s:SIDES) tree(s*13,z);
            if (turn==Rotation.COUNTERCLOCKWISE_90) npc(QIYUE_SCOUT,3,98);
        }
    }

    private void reserve() {
        site("reserve",0,92,14);
        sign(14,99,"祈福石路","Blessing Walk");
        fill(-5,0,78,5,0,108,STONE_BRICKS);
        for (int s:SIDES) {
            for (int z=81;z<=105;z+=8) {
                tree(s*7,z);
                put(s*6,1,z+2,basin());
                put(s*7,2,z+1,facing(timber("trapdoor"),Direction.NORTH)
                        .setValue(BlockStateProperties.OPEN,true));
            }
            for (int z:new int[]{84,98}) {
                fill(s*11,0,z,s*20,0,z+7,CRACKED_STONE_BRICKS);
                fill(s*14,1,z,s*20,2,z,STONE_BRICKS);
                fill(s*18,1,z,s*20,4,z,CHISELED_STONE_BRICKS);
                fill(s*20,1,z,s*20,1,z+4,POLISHED_DIORITE);
                var rail=timber("fence").defaultBlockState().setValue(BlockStateProperties.NORTH,true)
                        .setValue(BlockStateProperties.SOUTH,true);
                fill(s*11,1,z+1,s*11,1,z+6,rail);
                put(s*11,1,z,CHISELED_TUFF);
                put(s*11,1,z+7,CHISELED_TUFF);
                put(s*15,1,z+4,Shore.block(FissureMoss.WILD));
            }
        }
    }

    private static BlockState basin() {
        return Shore.block(DishBasin.ID).defaultBlockState().setValue(DishBasin.CONTENTS,3);
    }

    private void yard(String id,String zh,String en) {
        site(id,-2,10,16);
        fill(-13,0,-12,13,0,12,POLISHED_ANDESITE);
        fill(-12,0,-11,12,0,11,STONE_BRICKS);
        fill(-2,0,-11,2,0,12,POLISHED_DIORITE);
        sign(-3,13,zh,en);
        for (int s:SIDES) {
            fill(s*13,1,-12,s*13,1,12,POLISHED_TUFF);
            fill(s*3,1,12,s*12,1,12,POLISHED_TUFF);
            fill(s*3,1,12,s*3,3,12,CHISELED_STONE_BRICKS);
            put(s*3,4,12,lamp());
            put(s*3,5,12,STONE_BRICK_SLAB);
        }
        fill(-12,1,-12,12,1,-12,POLISHED_TUFF);
    }

    private void court() {
        yard("court","祭司庭院","Priests' Court");
        at(0,-5,Rotation.NONE).shell(9,5,6);
        pool(0,6,3);
        fill(-10,5,9,10,5,11,timber("slab"));
        fill(-10,5,1,10,5,2,timber("slab"));
        for (int s:SIDES) {
            tree(s*6,6);
            fill(s*3,1,10,s*3,4,10,timber("log"));
            for (int z=-9;z<=9;z+=6) {
                fill(s*11,1,z,s*11,4,z,timber("log"));
                put(s*11,4,z,lamp());
            }
            fill(s*10,5,-10,s*12,5,10,timber("slab"));
            fill(s*10,1,1,s*10,1,7,facing(timber("stairs"),s<0?Direction.WEST:Direction.EAST));
            put(s*2,1,1,basin());
            bed(s*7,-9,WHITE_BED);
            fill(s*6,1,-7,s*8,2,-7,timber("planks"));
            fill(s*6,1,-5,s*6,1,-3,counter());
            put(s*6,2,-5,basin());
            put(s*5,1,-4,facing(timber("stairs"),s>0 ? Direction.WEST : Direction.EAST));
            fill(s*4,1,-8,s*4,2,-8,CHISELED_TUFF_BRICKS);
            put(s*4,3,-8,lamp());
            fill(s*2,1,-9,s*3,2,-9,BOOKSHELF);
        }
        fill(-2,1,-6,2,1,-6,POLISHED_TUFF_SLAB);
        put(0,1,-8,facing(LECTERN,Direction.SOUTH));
        fill(-1,6,-6,1,6,-5,LIGHT_BLUE_STAINED_GLASS);
        npc(QIYUE_PRIEST,0,-4);
        chest(7,-2,4,true);
        chest(-8,-8,2,true);
    }

    private void residence() {
        yard("residence","神选祭司住处遗址","High Priest's Hall");
        for (int s:SIDES) {
            fill(s*11,1,-10,s*11,5,10,POLISHED_DIORITE);
            fill(s*11,2,-7,s*11,3,7,WHITE_STAINED_GLASS);
            fill(s*5,1,-5,s*5,5,5,CHISELED_TUFF_BRICKS);
            fill(s*5,2,-4,s*5,4,4,GLASS);
            fill(s*5,6,-10,s*11,6,10,STONE_BRICKS);
            fill(s*4,1,10,s*11,5,10,POLISHED_TUFF);
            fill(s*6,1,10,s*8,3,10,AIR);
            fill(s*6,4,10,s*8,4,10,CHISELED_STONE_BRICKS);
            put(s*7,5,10,lamp());
            for (int z:new int[]{-4,0,4}) display(s*9,z,z==0 ? CHISELED_TUFF : POLISHED_DIORITE_SLAB);
            fill(-5,1,s*5,5,5,s*5,GLASS);
        }
        fill(-10,1,-10,10,5,-10,POLISHED_DIORITE);
        fill(-5,6,-10,5,6,-5,STONE_BRICKS);
        fill(-5,6,5,5,6,10,STONE_BRICKS);
        fill(-4,0,-4,4,0,4,DIRT);
        fill(-4,1,-4,4,1,4,Shore.block("line_leaf_grass"));
        tree(0,0);
        display(0,-8,POLISHED_ANDESITE_SLAB);
        display(9,7,CHISELED_STONE_BRICKS);
        fill(-1,1,9,1,2,9,POLISHED_ANDESITE);
        put(0,2,10,CHISELED_STONE_BRICKS);
    }

    private void display(int x,int z,Block artifact) {
        fill(x-1,1,z-1,x+1,1,z+1,POLISHED_TUFF);
        fill(x-1,2,z-1,x+1,3,z+1,GLASS);
        put(x,2,z,artifact);
        put(x,3,z,lamp());
    }

    private void hall() {
        yard("hall","祭祀大殿","Ritual Hall");
        fill(-11,1,-10,11,1,7,POLISHED_DIORITE);
        fill(-6,1,8,6,1,8,facing(POLISHED_DIORITE_STAIRS,Direction.NORTH));
        fill(-10,2,-10,10,8,-10,STONE_BRICKS);
        for (int s:SIDES) {
            fill(s*10,2,-9,s*10,8,3,TUFF_BRICKS);
            fill(s*10,4,-8,s*10,6,2,CYAN_STAINED_GLASS);
            for (int z:new int[]{-9,-4,1,6}) {
                fill(s*7,2,z,s*7,8,z,POLISHED_DIORITE);
                put(s*7,2,z,CHISELED_TUFF_BRICKS);
                put(s*7,8,z,lamp());
            }
            for (int z:new int[]{-2,1,4}) fill(s*2,2,z,s*5,2,z,facing(timber("stairs"),Direction.SOUTH));
            fill(s*2,2,-8,s*2,6,-8,POLISHED_DIORITE);
            put(s*2,7,-8,lamp());
        }
        fill(-12,9,-11,12,9,8,STONE_BRICKS);
        fill(-9,10,-10,9,10,6,POLISHED_TUFF);
        fill(-7,11,-8,7,11,5,POLISHED_DIORITE_SLAB);
        fill(-3,9,-6,3,11,2,LIGHT_BLUE_STAINED_GLASS);
        fill(-2,2,-6,2,2,-6,CHISELED_STONE_BRICKS);
        fill(-1,3,-6,1,3,-6,timber("slab"));
        p.npc(QIYUE_PRIEST,east(0,-4),2,south(0,-4));
        p.chest(east(8,-6),2,south(8,-6),5,true);
        p.chest(east(-9,-7),2,south(-9,-7),3,true);
        p.chest(east(-8,6),2,south(-8,6),2,false);
    }

    private void watch() {
        yard("watch","守卫院","Watch Court");
        for (int s:SIDES) {
            var lodge=at(s*8,-4,s<0?Rotation.COUNTERCLOCKWISE_90:Rotation.CLOCKWISE_90);
            lodge.shell(5,4,5);
            lodge.bed(-3,-3,BLUE_BED);
            lodge.fill(-4,1,0,-2,1,0,counter());
            lodge.put(-4,2,0,lamp());
            lodge.put(-2,1,2,facing(timber("stairs"),Direction.SOUTH));
            if (s<0) {
                lodge.bed(3,-3,WHITE_BED);
                lodge.fill(3,1,0,4,2,0,BOOKSHELF);
                lodge.put(2,1,1,CARTOGRAPHY_TABLE);
                lodge.chest(-4,-2,2,true);
            } else {
                lodge.put(2,1,1,facing(GRINDSTONE,Direction.SOUTH)
                        .setValue(BlockStateProperties.ATTACH_FACE,AttachFace.FLOOR));
                lodge.put(4,1,1,SMITHING_TABLE);
                lodge.put(4,1,2,CRAFTING_TABLE);
            }
            fill(s*13,1,2,s*13,1,4,AIR);
            fill(s*10,0,2,s*18,0,4,POLISHED_ANDESITE);
            fill(s*5,1,6,s*10,1,6,POLISHED_TUFF_SLAB);
            fill(s*8,1,4,s*8,4,4,timber("log"));
            put(s*8,5,4,lamp());
        }
        fill(-3,1,-10,3,1,-10,POLISHED_DIORITE);
        fill(-2,2,-10,2,3,-10,CHISELED_TUFF_BRICKS);
        npc(QIYUE_GUARD,-2,3);
        npc(QIYUE_GUARD,2,6);
        chest(10,-2,3,true);
        chest(-7,5,2,false);
    }

    private void memorial() {
        yard("memorial","祈月树遗址纪念馆","Old Tree Memorial");
        fill(-11,1,-10,11,10,-10,POLISHED_TUFF);
        fill(-11,1,10,11,10,10,POLISHED_DIORITE);
        fill(-8,3,10,8,8,10,LIGHT_BLUE_STAINED_GLASS);
        fill(-2,1,10,2,4,10,AIR);
        for (int s:SIDES) {
            fill(s*11,1,-9,s*11,10,9,STONE_BRICKS);
            fill(s*11,3,-6,s*11,8,6,WHITE_STAINED_GLASS);
            fill(s*5,5,-9,s*10,5,9,timber("planks"));
            fill(s*5,6,-5,s*5,6,5,GLASS);
            fill(s*7,6,-3,s*7,6,3,facing(timber("stairs"),s<0?Direction.WEST:Direction.EAST));
            fill(s*10,6,-1,s*10,6,1,timber("slab"));
            display(s*5,6,timber("stripped_log"));
            display(s*5,-5,timber("log"));
            put(s*3,4,10,lamp());
            put(s*7,10,0,lamp());
        }
        fill(-5,5,-9,5,5,-6,timber("planks"));
        fill(-5,6,-6,5,6,-6,GLASS);
        fill(-12,11,-11,12,11,11,STONE_BRICKS);
        fill(-6,11,-6,6,11,6,GLASS);
        // 按每格升一级沿西墙登上二楼，在后廊转向东侧席位
        fill(-10,5,-2,-9,5,3,AIR);
        for (int i=1;i<=5;i++) {
            if (i>1) fill(-10,1,2-i,-9,i-1,2-i,POLISHED_ANDESITE);
            fill(-10,i,2-i,-9,i,2-i,facing(POLISHED_ANDESITE_STAIRS,Direction.NORTH));
        }
        fill(-3,1,-3,3,1,3,POLISHED_TUFF);
        fill(0,2,0,0,6,0,Shore.block(Grove.ELDER+"_log"));
        for (int s:SIDES) {
            fill(s*2,2,0,s*2,3,0,Shore.block(Grove.ELDER+"_log"));
            fill(s,4,0,s*2,4,0,Shore.block(Grove.ELDER+"_log"));
        }
        fill(-2,6,-2,2,6,2,hedge());
        fill(-1,7,-1,1,7,1,hedge());
        npc(XIHAI_ATTENDANT,2,14);
        p.job("pilgrim",east(2,7),1,south(2,7));
        p.chest(east(9,-8),6,south(9,-8),3,false);
    }

    private void ruin() {
        yard("ruin","祖地白石残墙","Old White Wall");
        for (int s:SIDES) {
            fill(s*5,1,0,s*12,2,1,CALCITE);
            fill(s*8,3,0,s*12,4,1,POLISHED_DIORITE);
            fill(s*11,5,0,s*12,5,1,CALCITE);
            put(s*8,4,1,Shore.block(FissureMoss.WILD));
            fill(s*10,1,-7,s*11,1,-1,CRACKED_STONE_BRICKS);
            put(s*6,1,-3,POLISHED_DIORITE_SLAB);
            for (int z:new int[]{-7,6}) {
                int x=s<0 ? -9 : 6;
                put(x,0,z,DIRT);
                put(x+3,0,z,DIRT);
                StasisTree.arch(new BlockPos(x,1,z),Direction.EAST,1,
                        (q,state)->put(q.getX(),q.getY(),q.getZ(),state));
            }
        }
        chest(9,-5,2,false);
        // 残墙背面的旧物资避开墓园、纪念物和玻璃陈列。
        chest(-9,-4,3,false);
        chest(-6,2,2,false);
    }

    private void tombs() {
        yard("tombs","神选祭司墓园","Priests' Garden");
        for (int s:SIDES) {
            statue(s*5,9,Direction.SOUTH,s<0?0:1);
            put(s*3,1,8,basin());
            fill(s*11,1,-10,s*11,2,8,hedge());
            for (int i=0;i<4;i++) {
                int z=5-i*4;
                fill(s*7,1,z-1,s*7,2,z+1,POLISHED_DIORITE);
                put(s*7,2,z,CHISELED_STONE_BRICKS);
                if ((s+i)%3!=0) fill(s*4,1,z,s*6,1,z,SMOOTH_STONE_SLAB);
                put(s*8,1,z,Shore.block(FissureMoss.WILD));
            }
        }
        fill(-1,1,-9,1,3,-9,POLISHED_TUFF);
        put(0,2,-9,CHISELED_TUFF);
        put(0,1,-8,basin());
        fill(-12,2,-12,12,4,-12,POLISHED_DEEPSLATE);
        fill(-2,1,-12,2,3,-12,CHISELED_STONE_BRICKS);
    }

    private void nursery() {
        yard("nursery","祈月幼林","Young Moonprayers");
        for (int s:SIDES) {
            fill(s*3,0,-10,s*12,0,10,DIRT);
            fill(s*4,0,-9,s*4,0,9,WATER);
            for (int z:new int[]{-7,1,8}) {
                tree(s*9,z);
                put(s*6,1,z,Shore.block(Grove.MOON+"_sapling"));
            }
            put(s*3,1,9,basin());
        }
        npc(QIYUE_FORAGER,1,-4);
        npc(QIYUE_CHILD,-1,-3);
        chest(-2,8,2,false);
        chest(9,-6,1,false);
    }

    private void sanctuary() {
        site("tree",0,13,17);
        site("altar",0,22,8);
        site("pools",16,9,10);
        fill(-9,0,15,9,0,27,POLISHED_DIORITE);
        fill(-7,0,16,7,0,26,timber("planks"));
        fill(-1,0,17,1,0,26,POLISHED_ANDESITE);
        fill(-5,0,20,5,0,22,POLISHED_ANDESITE);
        put(0,0,21,Shore.block(Grove.ELDER+"_panel"));
        for (int s:SIDES) for (int t:SIDES) {
            int x=s*6,z=21+t*4;
            fill(x,1,z,x,2,z,CHISELED_STONE_BRICKS);
            fill(x,4,z,x,5,z,s==t ? CYAN_STAINED_GLASS : LIGHT_BLUE_STAINED_GLASS);
            put(x,3,z,lamp());
            put(x,6,z,CALCITE);
            put(x,7,z,POLISHED_DIORITE_SLAB);
        }
        npc(QIYUE_PRIEST,-2,20);
        sign(-6,26,"树下祭台","Root Altar");
        chest(7,22,4,false);
        pool(21,9,5);
        pool(-22,-9,5);
        pool(-15,19,4);
        pool(13,-20,4);
        for (int s:SIDES) for (int t:SIDES) {
            tree(s*38,t*30);
            tree(s*30,t*38);
            tree(s*34,t*24);
        }
    }

    private static int round(double n) { return (int)Math.round(n); }

    private void ancestor() {
        Block bark=Shore.block(Grove.ELDER+"_log");
        var leaf=Shore.block(Grove.ELDER+"_leaves").defaultBlockState().setValue(LeavesBlock.DISTANCE,6);
        int[] reaches={43,51,48,42,35,26,16};
        double sweep=p.random.nextDouble()*Math.PI*2;
        // 先铺云状叶团，后落托枝，避免交叠的叶冠截断原木
        for (int pass=0;pass<2;pass++) {
            for (int tier=0;tier<reaches.length;tier++) {
                int count=14-tier;
                for (int arm=0;arm<count;arm++) {
                    double angle=arm*2*Math.PI/count+tier*.72+sweep;
                    int y=68+tier*14+arm%3*2;
                    limb(pass==0,angle,y,reaches[tier]-arm%4,arm,bark,leaf);
                }
            }
            if (pass==0) tuft(0,170,0,leaf);
        }
        // 主干逐段收束，近地层起伏的板根合入十二道斜向落地的无叶支撑
        for (int y=0;y<=170;y++) {
            int r=1+round(7.6*(170-y)/170)+Math.max(0,12-y)/4;
            for (int z=-r;z<=r;z++) {
                int w=round(Math.sqrt(r*r-z*z));
                fill(-w,y,z,w,y,z,bark);
            }
        }
        for (int arm=0;arm<12;arm++) {
            double angle=(arm+.5)*Math.PI/6;
            double dx=Math.cos(angle),dz=Math.sin(angle);
            int reach=51-arm%3*3;
            int height=60+arm%4*3;
            for (int y=0;y<=height;y++) {
                double r=reach-(reach-2)*Math.pow((double)y/height,1.75);
                int x=round(dx*r),z=round(dz*r);
                int w=y<5 || y>height-8 ? 3 : 2;
                fill(x-w,y,z-1,x+w,y,z+1,bark);
                fill(x-1,y,z-w,x+1,y,z+w,bark);
            }
            for (int n=8;n<=16;n++) {
                int x=round(n*dx),z=round(n*dz);
                fill(x-1,0,z-1,x+1,17-n,z+1,bark);
            }
        }
    }

    private void limb(boolean foliage,double angle,int y,int length,int arm,Block bark,BlockState leaf) {
        int x=0,z=0,h=y;
        for (int i=1;i<=length;i++) {
            double t=(double)i/length;
            double a=angle+.12*Math.sin(4*t+arm);
            int u=round(i*Math.cos(a)),v=round(i*Math.sin(a)),k=y+round(i*(.69-.32*t));
            if (!foliage) {
                int w=t<.26 ? 2 : t<.60 ? 1 : 0;
                var axis=Math.abs(u-x)>Math.abs(v-z)?Direction.Axis.X:Direction.Axis.Z;
                fill(Math.min(x,u)-w,h-w,Math.min(z,v)-w,Math.max(x,u)+w,k+w,Math.max(z,v)+w,
                        bark.defaultBlockState().setValue(BlockStateProperties.AXIS,axis));
            }
            x=u;
            z=v;
            h=k;
            if (i<length/3 || i%5!=0 && i!=length) continue;
            for (int s:SIDES) {
                int d=s*(3+(arm+i)%4);
                int aX=x-round(d*Math.sin(a)),aZ=z+round(d*Math.cos(a));
                int top=h+2+(s+1)/2;
                if (foliage) tuft(aX,top,aZ,leaf);
                else {
                    fill(x,h,z,aX,h,z,bark.defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.X));
                    fill(aX,h,z,aX,h,aZ,bark.defaultBlockState().setValue(BlockStateProperties.AXIS,Direction.Axis.Z));
                    fill(aX,h,aZ,aX,top,aZ,bark);
                }
            }
        }
    }

    // 每簇叶片都在中心实木六格之内，保留砍断托枝后的自然消叶
    private void tuft(int x,int y,int z,BlockState leaf) {
        for (int dy=-2;dy<=2;dy++) {
            int r=4-Math.abs(dy);
            fill(x-r,y+dy,z-2,x+r,y+dy,z+2,leaf);
            fill(x-2,y+dy,z-r,x+2,y+dy,z+r,leaf);
        }
    }
}
