package cn.miststar;

import java.util.function.BiConsumer;
import net.minecraft.core.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.levelgen.RandomSupport;

enum Landmark {
    LODGE("snow_grove",6,HunterLodge::design),
    DOME("nuclear_wasteland",6,StoneDome::design),
    ARCHIVE("qiumo_desert",7,BuriedArchive::design),
    TIDE("abyss",7,TideFold::design),
    SHELTER("tianhuang_barrens",3,CastawayShelter::design),
    JADE("tianzhu_mountain",3,JadeHollow::design),
    HIGHLAND("xiankong_mountain",3,HighlandHouse::design),
    STREAM("moonlight_forest",1,StreamHome::design),
    VOTIVE("moonlight_forest",5,Landmark::wishes),
    WALK("tianming_valley",1,Landmark::walk);

    final String biome;
    final int step;
    private final BiConsumer<LandmarkPlan,RandomSource> builder;

    Landmark(String biome,int step,BiConsumer<LandmarkPlan,RandomSource> builder) {
        this.biome=biome;
        this.step=step;
        this.builder=builder;
    }

    LandmarkPlan design(long seed) {
        var p=new LandmarkPlan(this==TIDE);
        builder.accept(p,RandomSource.create(RandomSupport.mixStafford13(seed^name().hashCode())));
        return p;
    }

    private static void wishes(LandmarkPlan p,RandomSource r) {
        var wood=Timber.ALL.stream().filter(t->t.name.equals(Grove.MOON)).findFirst().orElseThrow();
        Block log=wood.log.get(), fence=wood.block("fence");
        var branch=log.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.X);
        var sign=wood.block("hanging_sign").defaultBlockState();
        for (int z=-3;z<=4;z++) for (int x=-5;x<=5;x++) {
            int d=Math.abs(x)+Math.max(0,Math.abs(z)-1);
            if (d>6 || (d==6 && r.nextBoolean())) continue;
            Block tile=Math.abs(x)<=1 ? Blocks.POLISHED_ANDESITE :
                    r.nextInt(4)==0 ? Blocks.TUFF : Blocks.STONE_BRICKS;
            p.floor(x,0,z,tile,Blocks.ANDESITE);
            p.clear(x,1,z,x,3,z);
        }
        // 低墙两翼不封口，枝架外侧留一格供人绕行
        for (int side:new int[]{-1,1}) {
            for (int x=2;x<=4;x++) {
                p.set(x*side,1,-3,Blocks.TUFF_BRICKS);
                p.set(x*side,2,-3,Blocks.POLISHED_TUFF_SLAB);
            }
            p.set(side*2,1,-3,Blocks.CHISELED_TUFF);
            p.set(side*2,2,-3,Blocks.LANTERN);
            for (int z=1;z<=2;z++) {
                p.set(4*side,1,z,wood.block("stairs").defaultBlockState()
                        .setValue(StairBlock.FACING,side<0 ? Direction.WEST : Direction.EAST));
            }
            int x=side*3, y=side<0?4:3;
            p.set(x,1,0,Blocks.POLISHED_TUFF);
            p.box(x,2,0,x,y,0,log);
            p.box(Math.min(side,x),y,0,Math.max(side,x),y,0,branch);
            p.set(x+side,y+1,0,branch);
            p.set(x,y+1,0,log);
            p.set(x+side,y+2,0,fence);
            p.set(x,y+1,-1,log.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.Z));
            for (int j=1;j<=2;j++) p.set(side*j,y-1,0,sign);
            if (r.nextBoolean()) p.set(x+side,y,0,sign);
        }
    }

    private static void walk(LandmarkPlan p,RandomSource r) {
        // 石路沿谷底的小折线穿行，缺损只出现在路肩
        int bend=r.nextBoolean()?1:-1;
        for (int z=-6;z<=6;z++) {
            int lane=z>2 ? bend : z< -2 ? -bend : 0;
            for (int dx=-1;dx<=1;dx++) {
                if (dx!=0 && r.nextInt(5)==0) continue;
                int x=lane+dx;
                var tile=dx==0 ? (z%4==0 ? Blocks.POLISHED_TUFF : Blocks.STONE_BRICKS)
                        : r.nextBoolean()?Blocks.CRACKED_STONE_BRICKS:Blocks.TUFF_BRICKS;
                p.floor(x,0,z,tile,Blocks.TUFF);
                p.clear(x,1,z,x,2,z);
            }
        }
    }
}
