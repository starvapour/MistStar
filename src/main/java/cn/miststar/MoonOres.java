package cn.miststar;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ColoredFallingBlock;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

final class MoonOres {
    private static final TagKey<Block> DISABLED=TagKey.create(Registries.BLOCK,Cocoon.id("disabled_mineral_ores"));

    // 每种矿有独立的基础机会，埋深从本列冰盖或熔海下的岩面算起
    enum Ore {
        COAL(Blocks.COAL_ORE,Blocks.DEEPSLATE_COAL_ORE,4,32,.70,7),
        IRON(Blocks.IRON_ORE,Blocks.DEEPSLATE_IRON_ORE,8,64,.80,6),
        COPPER(Blocks.COPPER_ORE,Blocks.DEEPSLATE_COPPER_ORE,5,42,.65,6),
        GOLD(Blocks.GOLD_ORE,Blocks.DEEPSLATE_GOLD_ORE,38,90,.30,4),
        REDSTONE(Blocks.REDSTONE_ORE,Blocks.DEEPSLATE_REDSTONE_ORE,48,94,.55,6),
        LAPIS(Blocks.LAPIS_ORE,Blocks.DEEPSLATE_LAPIS_ORE,20,75,.30,4),
        DIAMOND(Blocks.DIAMOND_ORE,Blocks.DEEPSLATE_DIAMOND_ORE,64,104,.25,4),
        EMERALD(Blocks.EMERALD_ORE,Blocks.DEEPSLATE_EMERALD_ORE,5,32,.22,3),
        TIN(5,42,.55,6), ZINC(8,52,.50,6), ALUMINUM(5,36,.45,5), OSMIUM(12,60,.45,6),
        LEAD(21,72,.40,5), SILVER(28,78,.30,5), NICKEL(26,84,.35,5), URANIUM(48,96,.24,4),
        FLUORITE(35,88,.25,5), APATITE(8,46,.40,5), CINNABAR(32,76,.20,4), NITER(16,62,.30,5),
        SULFUR(14,68,.30,5), SALT(12,50,.25,5), LIGNITE_COAL(4,34,.30,7), ANTIMONY(18,68,.25,4),
        TUNGSTEN(54,96,.20,4), MONAZITE(38,86,.20,4), RUBY(28,70,.18,3), SAPPHIRE(28,70,.18,3),
        PERIDOT(14,58,.18,3), COBALT(40,90,.25,4), MAGNESIUM(10,48,.35,5), LITHIUM(26,80,.27,4),
        PLATINUM(45,61,.60,3), IRIDIUM(57,73,.60,3),
        DEBRIS(Blocks.ANCIENT_DEBRIS,Blocks.ANCIENT_DEBRIS,0,16,.60,3);

        final String material=name().toLowerCase(Locale.ROOT);
        final Block vanilla,vanillaDeep;
        final int min,max,size;
        final double chance;

        Ore(int min,int max,double chance,int size) { this(null,null,min,max,chance,size); }

        Ore(Block normal,Block deep,int min,int max,double chance,int size) {
            vanilla=normal;
            vanillaDeep=deep;
            this.min=min;
            this.max=max;
            this.chance=chance;
            this.size=size;
        }

        String id(String moon,boolean deep) { return moon+(deep?"_deep_":"_")+material+"_ore"; }

        Block source(boolean deep) {
            if (vanilla!=null) return deep?vanillaDeep:vanilla;
            return Minerals.block((deep?"deepslate_":"")+material+"_ore");
        }

        Block hosted(String moon,boolean deep) {
            return this==DEBRIS?Blocks.ANCIENT_DEBRIS:LunarMinerals.block(id(moon,deep));
        }

        // 原矿停投对三月都生效，指定一颗卫星的矿石时只停投当地的两种岩性
        boolean disabled(String moon) {
            return source(false).defaultBlockState().is(DISABLED) || source(true).defaultBlockState().is(DISABLED)
                    || hosted(moon,false).defaultBlockState().is(DISABLED) || hosted(moon,true).defaultBlockState().is(DISABLED);
        }

        boolean scattered() { return this==PLATINUM || this==IRIDIUM || this==DEBRIS; }
    }

    private final WorldGenLevel world;
    private final RandomState terrain;
    private final ChunkPos chunk;
    private final String moon;
    private final int zone,floor;
    private final Block normal,deep;
    private final EnumSet<Ore> disabled=EnumSet.noneOf(Ore.class);
    private final BlockPos vent;
    private final SimplexNoise faults;
    private final int[] heights=new int[256];
    private final long seed;
    private final RandomSource random;
    private boolean placed;

    private MoonOres(WorldGenLevel world,ChunkPos chunk,String moon) {
        this.world=world;
        this.chunk=chunk;
        this.moon=moon;
        terrain=world.getLevel().getChunkSource().randomState();
        zone=LunarDensity.sample(terrain,chunk.getMiddleBlockX(),chunk.getMiddleBlockZ()).zone();
        vent=moon.equals("qingshang")?LunarDetails.nearestVent(terrain,chunk):null;
        faults=moon.equals("qingshang") && zone==2?MoonRocks.field(world,moon):null;
        floor=world.getMinBuildHeight()+8;
        normal=MoonRocks.block(moon+"_moon_rock");
        deep=MoonRocks.block(moon+"_deep_moon_rock");
        Arrays.fill(heights,Integer.MIN_VALUE);
        seed=RandomSupport.mixStafford13(world.getSeed()^moon.hashCode())^RandomSupport.mixStafford13(chunk.toLong());
        random=RandomSource.create(seed);
    }

    static boolean place(WorldGenLevel world,ChunkPos chunk,String moon,RandomSource ignored) {
        var field=new MoonOres(world,chunk,moon);
        field.generate();
        return field.placed;
    }

    private int bed(int x,int z) {
        int i=(x&15)+(z&15)*16;
        if (heights[i]!=Integer.MIN_VALUE) return heights[i];
        // 从地形的天然顶面向下穿过冰盖和松散表层，不把井底当作新的岩面
        int top=LunarDensity.ground(terrain,x,z),y=top;
        var p=new BlockPos.MutableBlockPos();
        while (y>=floor) {
            var state=world.getBlockState(p.set(x,y,z));
            boolean cover=moon.equals("shuanglin") && (LunarDetails.ice(state) || state.isAir());
            if (!cover && !(state.getBlock() instanceof ColoredFallingBlock)) break;
            y--;
        }
        return heights[i]=y;
    }

    private void generate() {
        // 散矿、背景矿及地貌富集分开取种，停投一种矿不改变其他矿脉的起点
        for (var ore:Ore.values()) {
            if (ore.disabled(moon)) {
                disabled.add(ore);
                continue;
            }
            reset(ore,0);
            if (ore.scattered()) {
                scatter(ore,false);
                reset(ore,1);
                boolean crater=moon.equals("shuanglin") && zone==1 && ore!=Ore.DEBRIS;
                if (random.nextDouble()<(crater?.8:ore.chance)) scatter(ore,true);
            } else if (random.nextDouble()<ore.chance) {
                int count=random.nextIntBetweenInclusive(2,ore.size);
                if (random.nextInt(8)==0) contact(ore,count);
                else vein(ore,ore.min,ore.max,count,null,0,false);
            }
        }
        switch (moon) {
            case "shuanglin" -> {
                fragments(0,12,.5,4,1);
                fragments(13,44,zone==0?1:1.5,6,2);
                fragments(45,96,1.0/12,4,3);
            }
            case "gangli" -> {
                layer(Ore.COPPER,4,20,.80*(zone==1?1.75:zone==0?.5:1),3,7);
                layer(Ore.IRON,4,20,.65*(zone==2?1.5:zone==0?.5:1),3,6);
                layer(Ore.COPPER,21,52,.20,2,4);
                layer(Ore.MAGNESIUM,8,36,zone==2?.45:.15,2,4);
                layer(Ore.SULFUR,4,20,zone==1?.40:.18,2,4);
                for (int n=attempts(Ore.IRON,21,.65*(zone==2?1.75:1));n>0;n--)
                    vein(Ore.IRON,21,52,4+random.nextInt(4),Ore.NICKEL,random.nextBoolean()?1+random.nextInt(3):0,false);
                if (attempts(Ore.NICKEL,53,zone==2?.875:.50)>0) {
                    int copper=random.nextInt(3)==0?1+random.nextInt(2):0;
                    vein(Ore.NICKEL,53,92,3+random.nextInt(4),Ore.COPPER,copper,random.nextInt(copper>0?2:8)==0);
                }
            }
            case "qingshang" -> {
                layer(Ore.COPPER,1,18,zone==0?2:1,4,8);
                layer(Ore.ZINC,1,18,zone==0?1.5:.5,3,6);
                layer(Ore.LEAD,16,52,.5+.5*zone,3,6);
                layer(Ore.SILVER,16,52,zone==2?1.25:.25,2,4);
                layer(Ore.LEAD,44,88,.5,2,5);
                layer(Ore.SILVER,44,88,zone==2?1:.5,2,5);
                layer(Ore.FLUORITE,44,88,zone==2?.5:.25,2,4);
                layer(Ore.LITHIUM,32,74,zone==2?.45:.15,2,4);
            }
        }
    }

    private void reset(Ore ore,int batch) {
        random.setSeed(RandomSupport.mixStafford13(seed^((long)ore.name().hashCode()<<32)^batch));
    }

    private int attempts(Ore ore,int min,double mean) {
        reset(ore,100+min);
        return (int)(random.nextDouble()+mean);
    }

    private void layer(Ore ore,int min,int max,double mean,int low,int high) {
        for (int n=attempts(ore,min,mean);n>0;n--)
            vein(ore,min,max,random.nextIntBetweenInclusive(low,high),null,0,false);
    }

    private void fragments(int min,int max,double mean,int size,int nickelChance) {
        for (int n=attempts(Ore.IRON,min,mean);n>0;n--) {
            int total=random.nextIntBetweenInclusive(min==13?3:2,size);
            int nickel=random.nextInt(3)<nickelChance?1:0;
            boolean cobalt=min==13 && nickel>0 && random.nextInt(5)==0;
            vein(Ore.IRON,min,max,total-nickel-(cobalt?1:0),Ore.NICKEL,nickel,cobalt);
        }
    }

    private boolean owns(BlockPos pos) { return ChunkPos.asLong(pos)==chunk.toLong(); }

    // 即使相邻矿团全部采空，向熔海的最短通路也要保留两格完整岩壁
    private boolean closeToLava(BlockPos p) {
        int y=p.getY(),sea=world.getSeaLevel()-1;
        if (y>sea+1) return false;
        for (int dx=-2;dx<=2;dx++) for (int dz=-2;dz<=2;dz++) {
            int reach=2-Math.abs(dx)-Math.abs(dz);
            if (reach<0 || y-reach>sea) continue;
            if (LunarDensity.ground(terrain,p.getX()+dx,p.getZ()+dz)<Math.min(sea,y+reach)) return true;
        }
        return false;
    }

    private BlockPos anchor(Ore ore,int min,int max) {
        boolean fault=faults!=null && (ore==Ore.LEAD || ore==Ore.SILVER || ore==Ore.FLUORITE);
        Block trace=null;
        if (moon.equals("shuanglin") && zone==1 && ore==Ore.IRON && min<=13) trace=MoonRocks.block("shuanglin_breccia");
        if (moon.equals("gangli") && zone==1 && ore==Ore.COPPER && min==4) trace=MoonRocks.block("gangli_lava_breccia");
        // 先按岩性选址，没遇到露头仍保留本区的基础矿脉
        var point=new BlockPos.MutableBlockPos();
        for (int i=fault || trace!=null?8:1;i>0;i--) {
            int x=chunk.getMinBlockX()+random.nextInt(16),z=chunk.getMinBlockZ()+random.nextInt(16);
            int h=bed(x,z);
            point.set(x,h-random.nextIntBetweenInclusive(min,max),z);
            if (fault && MoonRocks.fault(faults,point)) break;
            if (trace!=null && world.getBlockState(point.atY(h)).is(trace)) {
                if (min==0) point.setY(h-2-random.nextInt(3));
                break;
            }
        }
        return point;
    }

    private void vein(Ore ore,int min,int max,int count,Ore companion,int extra,boolean cobalt) {
        veinAt(anchor(ore,min,max),ore,min,max,count,companion,extra,cobalt);
    }

    private void veinAt(BlockPos center,Ore ore,int min,int max,int count,Ore companion,int extra,boolean cobalt) {
        boolean fault=faults!=null && min>=16;
        boolean lava=moon.equals("gangli") && ore==Ore.COPPER;
        var along=fault?Direction.WEST:Direction.Plane.HORIZONTAL.getRandomDirection(random);
        var across=along.getClockWise();
        int total=count+extra+(cobalt?1:0);
        // 冷却层内横向铺展，断崖矿团沿倾斜的裂面错开，伴矿只出现在矿团侧缘
        for (int i=0;i<total;i++) {
            int step=i/2-total/4;
            var pos=center.above(fault?step:0).relative(along,step);
            if (i%2!=0) {
                var side=random.nextBoolean()?across:across.getOpposite();
                if (!lava && random.nextBoolean()) side=random.nextBoolean()?Direction.UP:Direction.DOWN;
                pos=pos.relative(fault?Direction.UP:side);
            }
            if (!owns(pos) || pos.getY()<floor) continue;
            int depth=bed(pos.getX(),pos.getZ())-pos.getY();
            if (depth<min || depth>max) continue;
            Ore target=i<count?ore:i<count+extra?companion:Ore.COBALT;
            if (!disabled.contains(target)) put(target,pos,false);
        }
    }

    private int deepTop(int x,int z,int top) {
        var p=new BlockPos.MutableBlockPos();
        while (top>=floor && !world.getBlockState(p.set(x,top,z)).is(deep)) top--;
        return top;
    }

    // 从背景矿脉中抽一部分沿两种月岩的接触带分布，不增加矿团数
    private void contact(Ore ore,int count) {
        int x=chunk.getMinBlockX()+random.nextInt(16),z=chunk.getMinBlockZ()+random.nextInt(16);
        int h=bed(x,z);
        int top=deepTop(x,z,h-4);
        if (top<floor) return;
        int y=top+(random.nextBoolean()?2+random.nextInt(4):-1-random.nextInt(4));
        veinAt(new BlockPos(x,y,z),ore,4,h-floor,count,null,0,false);
    }

    private void scatter(Ore ore,boolean extra) {
        int x=chunk.getMinBlockX()+random.nextInt(16),z=chunk.getMinBlockZ()+random.nextInt(16);
        // 铂铱主峰相隔十二格，副档可进入深埋的普通月岩，残骸仍仅见于深层
        boolean deepOnly=!extra || ore==Ore.DEBRIS;
        int top=bed(x,z)-45;
        if (deepOnly) top=deepTop(x,z,top);
        if (top<floor) return;
        int half=(ore.max-ore.min)/2;
        int y=extra?random.nextIntBetweenInclusive(floor,top):
                (ore==Ore.DEBRIS?floor:top-(ore.max-45))+random.nextInt(half+1)+random.nextInt(half+1);
        int count=random.nextInt(extra?3:ore.size+1);
        for (int i=0;i<count;i++) {
            var pos=new BlockPos(x+spread(i),y+spread(i),z+spread(i));
            if (!owns(pos) || pos.getY()<floor || bed(pos.getX(),pos.getZ())-pos.getY()<45) continue;
            put(ore,pos,deepOnly);
        }
    }

    private int spread(int radius) { return Math.round((random.nextFloat()-random.nextFloat())*radius); }

    private void put(Ore ore,BlockPos pos,boolean deepOnly) {
        var state=world.getBlockState(pos);
        if (!state.is(deep) && (deepOnly || !state.is(normal))) return;
        int x=pos.getX(),z=pos.getZ();
        if (Math.abs(x)<=8 && Math.abs(z)<=8 || x>=-12 && x<=LunarSurface.CENTER && Math.abs(z)<=5) return;
        if (vent!=null && pos.getY()>=vent.getY()-LunarDetails.WELL_DEPTH &&
                Math.abs(x-vent.getX())<=4 && Math.abs(z-vent.getZ())<=4) return;
        if (moon.equals("gangli") && closeToLava(pos)) return;
        if (ore.scattered()) for (var direction:Direction.values()) {
            var neighbor=pos.relative(direction);
            if (owns(neighbor) && world.isEmptyBlock(neighbor)) return;
        }
        placed|=world.setBlock(pos,ore.hosted(moon,state.is(deep)).defaultBlockState(),Block.UPDATE_CLIENTS);
    }
}
