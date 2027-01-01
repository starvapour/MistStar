package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;

final class SettlementBuildings {
    private final WorldGenLevel level;
    private final BlockPos feet;
    private final Rotation rotation;
    private final boolean wet;
    private final Timber wood;
    private final Block plank, log, fence, slab;
    private final List<BlockPos> rails = new ArrayList<>();

    private SettlementBuildings(WorldGenLevel level, BlockPos feet, Settlement site, Rotation rotation) {
        this.level = level;
        this.feet = feet;
        this.rotation = rotation;
        wet = site == Settlement.BERTH || site == Settlement.WATCH;
        String family = switch (site) {
            case BERTH, WATCH -> "sea";
            case MEMORIAL -> "common_moonprayer_tree";
            case ALTAR -> "moonprayer_ancestor";
            case CAMP, TEA, LAB -> "stripe";
            case OUTPOST -> "thawgrove_tree";
            case LOFT -> "thunderwood_tree_living";
            case DOCK -> "sea_salt_tree";
            case CLINIC, FERRY -> "rain_canopy_tree";
            case DYE -> "dawn_mist_tree";
        };
        wood = Timber.ALL.stream().filter(t -> t.name.equals(family)).findFirst().orElseThrow();
        plank = wood.planks.get();
        log = wood.log.get();
        fence = wood.block("fence");
        slab = wet ? Miststar.SLAB.get() : wood.block("slab");
    }

    static BlockPos build(WorldGenLevel level, BlockPos feet, Settlement site, RandomSource random, Rotation rotation) {
        var b = new SettlementBuildings(level, feet, site, rotation);
        b.fill(-site.width/2,-1,-site.depth/2,(site.width-1)/2,-1,(site.depth-1)/2,b.plank);
        var station = switch (site) {
            case BERTH -> b.berth();
            case WATCH -> b.watch(random);
            case MEMORIAL -> b.memorial();
            case ALTAR -> b.altar();
            case CAMP -> b.camp();
            case OUTPOST -> b.outpost();
            case LOFT -> b.loft();
            case DOCK -> b.dock();
            case TEA -> b.tea(random);
            case LAB -> b.lab();
            case CLINIC -> b.clinic();
            case FERRY -> b.ferry();
            case DYE -> b.dye();
        };
        // 围栏闭合后再计算转角与柱间连接
        for (var p : b.rails) {
            var state = level.getBlockState(p);
            if (state.is(b.fence)) level.setBlock(p,Block.updateFromNeighbourShapes(state,level,p),2);
        }
        b.rewards(site);
        return station;
    }

    // 陆地前廊顺坡落脚，水下建筑和临水栈桥保留原有出入口
    static void frontSteps(WorldGenLevel level,BlockPos feet,Settlement site,Rotation rotation) {
        if (site.primary.aquatic || site==Settlement.DOCK || site==Settlement.LAB
                || site==Settlement.FERRY || site==Settlement.DYE) return;
        var stair=Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,rotation.rotate(Direction.NORTH));
        int length=site==Settlement.LOFT?6:3;
        for (int x=-1;x<=1;x++) {
            for (int i=1;i<=length;i++) {
                var top=feet.offset(new BlockPos(x,-i,(site.depth-1)/2+i).rotate(rotation));
                if (top.getY()<=level.getMinBuildHeight() || !level.hasChunkAt(top)
                        || !Settlement.allowed(Grove.biomeAt(level,top).unwrapKey().orElseThrow().location().getPath())
                        || !level.getBlockState(top.above()).isAir() || !level.getBlockState(top.above(2)).isAir()) break;
                var base=top;
                while (base.getY()>level.getMinBuildHeight() && base.getY()>feet.getY()-length-1) {
                    var s=level.getBlockState(base);
                    if (!s.isAir() && !s.is(Blocks.SNOW)) break;
                    base=base.below();
                }
                var support=level.getBlockState(base);
                if (base.equals(top) || !support.isSolidRender(level,base) || support.hasBlockEntity()
                        || support.is(BlockTags.LOGS)) break;
                for (var q=base.above();q.getY()<top.getY();q=q.above())
                    level.setBlock(q,Blocks.STONE_BRICKS.defaultBlockState(),2);
                level.setBlock(top,stair,2);
            }
        }
    }

    // 以居民落脚点为原点。靠墙、靠舷或檐下备货，避开门口、工作站与水路
    // 不同位置不共边，任何抽取顺序都不会合成双箱或挤掉下一个名额
    static int[][] rewardSlots(Settlement site) {
        return switch (site) {
            case BERTH -> new int[][]{{-3,-3},{3,-3},{-4,-1},{4,-1},{-4,2},{4,2}};
            case WATCH -> new int[][]{{-2,2},{2,2},{-2,0},{2,0}};
            case MEMORIAL -> new int[][]{{-3,-3},{3,-3},{-3,2},{3,2},{-3,4},{3,4}};
            case ALTAR -> new int[][]{{-3,-4},{3,-4},{-3,-2},{3,-2},{-3,3},{3,3}};
            case CAMP -> new int[][]{{-2,-3},{2,-3},{3,-2},{-3,0}};
            case OUTPOST -> new int[][]{{1,-3},{-2,-2},{2,1},{-2,1}};
            case LOFT -> new int[][]{{2,-2},{-2,-2},{-3,2},{3,2}};
            case DOCK -> new int[][]{{-3,-2},{3,-2},{-3,-4},{3,-4}};
            case TEA -> new int[][]{{-3,-2},{3,-2},{-2,2},{-3,-5}};
            case LAB -> new int[][]{{-3,-2},{-3,0},{3,0},{-3,2}};
            case CLINIC -> new int[][]{{-4,-3},{4,-3},{-4,0},{4,0},{-3,3},{3,3}};
            case FERRY -> new int[][]{{-2,-2},{2,-2},{-3,-4},{3,-4}};
            case DYE -> new int[][]{{-3,-3},{3,-3},{3,0},{-2,-2}};
        };
    }

    private void rewards(Settlement site) {
        var slots=rewardSlots(site);
        var positions=new ArrayList<BlockPos>(slots.length);
        for (var slot:slots) positions.add(at(slot[0],0,slot[1]));
        CityLoot.candidates(level,site.id,level.getSeed()^feet.asLong(),positions);
    }

    private BlockPos at(int x,int y,int z) {
        return feet.offset(new BlockPos(x,y,z).rotate(rotation));
    }

    private BlockPos put(int x,int y,int z,Block block) {
        return put(x,y,z,block.defaultBlockState());
    }

    private BlockPos put(int x,int y,int z,BlockState state) {
        var p = at(x,y,z);
        if (wet && state.hasProperty(BlockStateProperties.WATERLOGGED))
            state = state.setValue(BlockStateProperties.WATERLOGGED,true);
        if (state.is(fence)) rails.add(p);
        level.setBlock(p,state.rotate(rotation),2);
        return p;
    }

    private void fill(int x,int y,int z,int endX,int endY,int endZ,Block block) {
        fill(x,y,z,endX,endY,endZ,block.defaultBlockState());
    }

    private void fill(int x,int y,int z,int endX,int endY,int endZ,BlockState state) {
        for (int i=x;i<=endX;i++) for (int j=y;j<=endY;j++) for (int k=z;k<=endZ;k++) put(i,j,k,state);
    }

    private BlockState beam(Direction.Axis axis) {
        return wood.block("stripped_log").defaultBlockState().setValue(RotatedPillarBlock.AXIS,axis);
    }

    private BlockState stair(Direction facing) {
        return wood.block("stairs").defaultBlockState().setValue(StairBlock.FACING,facing);
    }

    private void door(int x,int z,Direction facing,boolean open) {
        var state = wood.block("door").defaultBlockState().setValue(DoorBlock.FACING,facing).setValue(DoorBlock.OPEN,open);
        put(x,0,z,state);
        put(x,1,z,state.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));
    }

    private void bed(int x,int headZ,Block bed) {
        var state = bed.defaultBlockState().setValue(BedBlock.FACING,Direction.NORTH);
        put(x,0,headZ+1,state.setValue(BedBlock.PART,BedPart.FOOT));
        put(x,0,headZ,state.setValue(BedBlock.PART,BedPart.HEAD));
    }

    private void bench(int x,int fromZ,int toZ) {
        fill(x,0,fromZ,x,0,toZ,stair(x<0 ? Direction.WEST : Direction.EAST));
    }

    private void frame(int radius,int back,int front,int top) {
        for (int x : new int[]{-radius,radius}) {
            fill(x,0,back,x,top-1,back,log);
            fill(x,0,front,x,top-1,front,log);
            fill(x,top,back+1,x,top,front-1,beam(Direction.Axis.Z));
        }
        for (int z : new int[]{back,front}) fill(-radius,top,z,radius,top,z,beam(Direction.Axis.X));
    }

    // 前廊的三格宽通道接居民落脚点，门留在后墙或内隔墙上
    private void cabin(int radius,int back,int front,Block glass) {
        frame(radius,back,front,3);
        fill(1-radius,0,back,radius-1,2,back,plank);
        for (int side : new int[]{-1,1}) {
            int x=side*radius;
            fill(x,0,back+1,x,2,front-1,plank);
            fill(x,1,back+1,x,1,front-1,glass);
            fill(side*2,0,front,side*2,2,front,log);
            if (radius>3) {
                put(side*3,0,front,plank);
                put(side*3,1,front,glass);
                put(side*3,2,front,plank);
            }
        }
    }

    // 两坡自檐口向屋脊逐级收进，两端梁上补山墙
    private void pitchedRoof(int radius,int back,int front,int eave,Block ridge) {
        for (int side : new int[]{-1,1}) {
            var slope=stair(side<0 ? Direction.EAST : Direction.WEST);
            int x=side*radius;
            fill(x+side,eave,back,x+side,eave,front,slope);
            fill(x,eave+1,back,x,eave+1,front,slope);
            fill(x-side,eave+1,back,x-side,eave+1,front,plank);
            fill(x-2*side,eave+2,back,x-2*side,eave+2,front,slope);
        }
        fill(3-radius,eave+2,back,radius-3,eave+2,front,ridge);
    }

    private void display(int x,int y,int z,Direction face,String item) {
        var frame = new ItemFrame(level.getLevel(),at(x,y,z),rotation.rotate(face));
        frame.setItem(new ItemStack(Wildlife.get(item)),false);
        level.addFreshEntity(frame);
    }

    private void lamp(int x,int y,int z) {
        put(x,y,z,Miststar.STRIPE_LAMP.get().defaultBlockState().setValue(CarvedLamp.FACING,Direction.SOUTH));
        display(x,y,z+1,Direction.SOUTH,GlowdanceInsect.LAMP);
    }

    private void basin(int x,int y,int z) {
        var basin = Shore.block(DishBasin.ID);
        var pos = put(x,y,z,basin.defaultBlockState().setValue(DishBasin.CONTENTS,4));
        level.scheduleTick(pos,basin,DishBloom.INTERVAL);
    }

    private BlockPos berth() {
        frame(5,-4,3,4);
        // 两副吊臂之间不设横梁，留出五格宽的竖向进坞通道
        fill(-2,4,3,2,4,3,Blocks.WATER);
        // 分装舱的弧形顶只覆后半段，前半段向上敞开供空舟靠泊
        fill(-5,0,-5,5,4,-5,Blocks.STONE_BRICKS);
        fill(-4,1,-5,4,3,-5,Blocks.CYAN_STAINED_GLASS);
        fill(-4,0,-4,4,0,-4,Miststar.PANEL.get());
        fill(-5,4,-1,5,4,-1,beam(Direction.Axis.X));
        fill(-2,5,-5,2,5,-5,Blocks.STONE_BRICKS);
        fill(-2,5,-1,2,5,-1,beam(Direction.Axis.X));
        fill(-2,6,-5,2,6,-1,Blocks.STONE_BRICK_SLAB);
        for (int z=-5;z<=-1;z+=2) fill(-2,6,z,2,6,z,Miststar.PANEL.get());
        for (int z:new int[]{-4,-2}) fill(-2,6,z,2,6,z,Blocks.LIGHT_BLUE_STAINED_GLASS);
        for (int side : new int[]{-1,1}) {
            int x=side*5;
            fill(x,0,-3,x,3,-1,plank);
            fill(x,1,-3,x,2,-2,Blocks.LIGHT_BLUE_STAINED_GLASS);
            fill(x,0,-1,x,3,-1,log);
            fill(x+side,4,-5,x+side,4,-1,slab);
            fill(x,5,-5,x,5,-1,stair(side<0 ? Direction.EAST : Direction.WEST));
            fill(x-side,5,-5,x-side,5,-1,Blocks.STONE_BRICKS);
            fill(side*3,5,-5,side*3,5,-1,Blocks.STONE_BRICKS);
            put(side*3,5,-1,Miststar.SEA_LAMP.get());
            fill(side*6,0,-4,side*6,0,4,fence);
            put(x,3,3,Miststar.SEA_LAMP.get());
            fill(x,0,0,x,0,2,fence);
            put(side*4,0,-3,Blocks.BARREL);
            put(side*3,1,-4,Miststar.TORCH.get());
            put(side*4,0,5,Shore.block("white_tower_coral"));
            put(side*5,0,5,Shore.block("meadow_seagrass"));
            put(side*2,0,5,stair(Direction.NORTH));
            put(side*3,0,4,Miststar.BEACON.get());
            // 坞脚的双导线与悬链对应，两端用菌灯指示泊位
            fill(side*3,-1,-1,side*3,-1,5,Blocks.POLISHED_ANDESITE);
            for (int z:new int[]{-1,2,5}) put(side*3,-1,z,Miststar.SEA_LAMP.get());
            fill(x,4,0,x,4,2,Blocks.CYAN_STAINED_GLASS);
            fill(x,5,-1,x,5,3,beam(Direction.Axis.Z));
            put(side*4,5,3,beam(Direction.Axis.X));
            put(side*3,5,3,Miststar.PANEL.get());
            put(side*4,4,3,stair(side<0 ? Direction.WEST : Direction.EAST).setValue(StairBlock.HALF,Half.TOP));
            put(side*3,4,3,Blocks.CHAIN);
            put(side*3,3,3,Blocks.CHAIN);
            put(side*3,2,3,Miststar.SEA_LAMP.get());
            put(side*5,4,4,Miststar.PANEL.get());
            put(side*5,5,3,log);
        }
        put(-2,0,-4,Blocks.CRAFTING_TABLE);
        put(2,0,-4,Blocks.SMITHING_TABLE);
        return put(0,1,-4,Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING,Direction.SOUTH));
    }

    private BlockPos watch(RandomSource random) {
        // 北侧留出完整树冠及高低两层侧枝的生长空间
        frame(3,0,3,4);
        fill(-3,4,0,3,4,3,plank);
        fill(-2,4,1,2,4,2,Blocks.LIGHT_BLUE_STAINED_GLASS);
        fill(-2,5,3,2,5,3,fence);
        for (int x : new int[]{-3,3}) {
            SeaTree.grow(level,at(x,0,-3),random.nextBoolean(),null);
            fill(x,0,1,x,0,2,plank);
            fill(x,1,1,x,2,2,Blocks.CYAN_STAINED_GLASS);
            fill(x,3,1,x,3,2,beam(Direction.Axis.Z));
            fill(x,5,0,x,5,3,fence);
            put(x,5,3,Miststar.SEA_LAMP.get());
            put(x,0,4,Shore.block("white_tower_coral"));
            put(x,1,0,Miststar.BEACON.get());
            put(x,0,-1,Blocks.BARREL);
        }
        // 玻璃廊底作观察窗，左侧高灯和右侧弧形舷台分开，后方仍能绕入海树林
        fill(-4,0,1,-4,3,2,Blocks.STONE_BRICKS);
        fill(-4,4,1,-2,4,2,Miststar.PANEL.get());
        fill(-4,5,1,-2,5,2,slab);
        fill(-3,4,2,-3,5,2,Miststar.SEA_LAMP.get());
        put(-3,5,1,Miststar.BEACON.get());
        for (int x=-2;x<=2;x++) {
            put(x,4,3,Blocks.CYAN_STAINED_GLASS);
            put(x,4,4,slab);
        }
        for (int x:new int[]{-2,2}) {
            fill(x,1,3,x,2,3,Blocks.LIGHT_BLUE_STAINED_GLASS);
            put(x,3,3,stair(x<0 ? Direction.WEST : Direction.EAST).setValue(StairBlock.HALF,Half.TOP));
            put(x,0,3,Miststar.PANEL.get());
        }
        fill(4,3,1,4,3,2,stair(Direction.WEST));
        fill(4,4,1,4,4,2,slab);
        put(0,5,3,Miststar.SEA_LAMP.get());
        put(0,0,-4,plank);
        return put(0,1,-4,Miststar.BEACON.get());
    }

    private BlockPos memorial() {
        fill(-5,-1,-5,5,-1,5,Blocks.STONE_BRICKS);
        fill(-3,-1,-4,3,-1,5,Blocks.POLISHED_ANDESITE);
        frame(4,-4,4,4);
        pitchedRoof(4,-5,5,4,slab);
        fill(-3,0,-4,3,3,-4,plank);
        fill(-2,0,-5,2,0,-5,Blocks.STONE_BRICKS);
        fill(-2,1,-5,2,1,-5,Blocks.POLISHED_DIORITE);
        fill(-2,1,-4,2,1,-4,Blocks.AIR);
        fill(-2,1,-3,2,1,-3,Blocks.GLASS);
        put(0,1,-5,Miststar.STRIPE_LAMP.get());
        put(0,1,-3,Blocks.AIR);
        put(0,1,-4,Blocks.GLASS);
        fill(-2,2,-4,2,2,-4,beam(Direction.Axis.X));
        fill(-2,2,-3,2,2,-3,Blocks.POLISHED_ANDESITE_SLAB);
        // 两侧凹龛用玻璃封存焦木，中央留给碑记
        for (int x : new int[]{-2,2}) {
            put(x,0,-3,Blocks.CHISELED_STONE_BRICKS);
            put(x/2,0,-3,Blocks.POLISHED_ANDESITE);
            put(x,2,-4,Miststar.STRIPE_LAMP.get());
            var relic=new ItemFrame(level.getLevel(),at(x,1,-4),rotation.rotate(Direction.SOUTH));
            relic.setInvisible(true);
            // 生成时禁止通知比较器，避免工作线程回读尚未生成的区块
            relic.setItem(new ItemStack(Items.CHARCOAL),false);
            level.addFreshEntity(relic);
        }
        for (int z : new int[]{-4,4}) {
            fill(-2,5,z,2,5,z,plank);
            put(0,5,z,Miststar.STRIPE_LAMP.get());
        }
        for (int x : new int[]{-4,4}) {
            fill(x,0,-3,x,0,3,fence);
            fill(x,0,-1,x,3,-1,log);
            fill(x,3,0,x,3,3,beam(Direction.Axis.Z));
            bench(x<0 ? -3 : 3,-1,1);
            put(x,2,4,Miststar.STRIPE_LAMP.get());
            put(x,0,5,Miststar.BEACON.get());
            fill(x/2,0,4,x/2,3,4,Blocks.CHISELED_STONE_BRICKS);
            put(x/2,3,4,stair(x<0 ? Direction.WEST : Direction.EAST).setValue(StairBlock.HALF,Half.TOP));
        }
        fill(-1,0,-4,1,0,-4,Blocks.POLISHED_ANDESITE);
        var sign = put(-2,1,5,wood.block("wall_sign").defaultBlockState().setValue(WallSignBlock.FACING,Direction.SOUTH));
        if (level.getBlockEntity(sign) instanceof SignBlockEntity plaque)
            CityWorld.inscription(level,plaque,plaque.getFrontText().setMessage(1,Component.translatable("projection.miststar.site_memorial")));
        return put(0,0,-3,Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING,Direction.SOUTH));
    }

    private BlockPos altar() {
        for (int x=-6;x<=6;x++) for (int z=-6;z<=6;z++) {
            int r=x*x+z*z;
            if (r<=38) put(x,-1,z,r>23 ? Blocks.STONE_BRICKS : (x+z)%2==0 ? plank : Miststar.PANEL.get());
            if (r<=10 && (x-1)*(x-1)+(z+1)*(z+1)>8) put(x,-1,z,Blocks.POLISHED_DIORITE);
        }
        for (int x : new int[]{-4,4}) {
            for (int z : new int[]{-4,4}) {
                put(x,0,z,Blocks.CHISELED_STONE_BRICKS);
                fill(x,1,z,x,4,z,log);
                put(x,5,z,Miststar.STRIPE_LAMP.get());
                fill(x-1,6,z-1,x+1,6,z+1,slab);
                put(x,6,z,plank);
                put(x,7,z,slab);
            }
            fill(x,4,-3,x,4,3,beam(Direction.Axis.Z));
            fill(x,5,-3,x,5,3,slab);
            fill(x,-1,-2,x,-1,2,Blocks.DIRT);
            fill(x,0,-2,x,0,2,Shore.block("line_leaf_grass"));
            bench(x<0 ? -3 : 3,-1,1);
        }
        fill(-2,0,-4,2,0,-4,Blocks.STONE_BRICKS);
        // 月弧立在台后，石柱之间仍能望见头顶的星空
        fill(-2,0,-5,2,0,-5,Blocks.STONE_BRICKS);
        put(0,1,-5,Blocks.POLISHED_DIORITE_SLAB);
        for (int side : new int[]{-1,1}) {
            var outward=Blocks.POLISHED_DIORITE_STAIRS.defaultBlockState()
                    .setValue(StairBlock.FACING,side<0?Direction.WEST:Direction.EAST);
            put(side,1,-5,outward);
            put(2*side,1,-5,Blocks.POLISHED_DIORITE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP));
            put(2*side,2,-5,outward);
            put(3*side,2,-5,Blocks.POLISHED_DIORITE_STAIRS.defaultBlockState()
                    .setValue(StairBlock.HALF,Half.TOP)
                    .setValue(StairBlock.FACING,side<0?Direction.EAST:Direction.WEST));
            put(3*side,3,-5,Blocks.POLISHED_DIORITE_SLAB);
            for (int z : new int[]{-4,4}) {
                put(3*side,4,z,stair(side<0?Direction.WEST:Direction.EAST).setValue(StairBlock.HALF,Half.TOP));
                put(3*side,5,z,beam(Direction.Axis.X));
                put(5*side,5,z,beam(Direction.Axis.X));
                put(5*side,6,z,stair(side<0?Direction.WEST:Direction.EAST));
            }
        }
        put(0,1,-4,Shore.block(StarLamp.ID));
        return put(0,0,-3,Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING,Direction.SOUTH));
    }

    private BlockPos camp() {
        cabin(4,-4,2,Blocks.GLASS);
        // 低处开敞拣料，隔墙后方收进两格深的宿营间
        fill(-3,0,-1,3,2,-1,plank);
        fill(-3,2,-1,3,2,-1,beam(Direction.Axis.X));
        door(0,-1,Direction.SOUTH,true);
        for (int x : new int[]{-2,2}) {
            put(x,1,-1,wood.block("trapdoor").defaultBlockState().setValue(TrapDoorBlock.OPEN,true));
            put(x,1,-4,Blocks.GLASS);
        }
        fill(-4,3,-3,4,3,-1,plank);
        fill(-4,4,-4,4,4,-2,slab);
        fill(-4,4,-1,4,4,-1,stair(Direction.NORTH));
        fill(-3,3,0,3,3,1,slab);
        fill(-5,3,3,5,3,3,stair(Direction.NORTH));
        for (int x : new int[]{-5,5}) fill(x,3,-4,x,3,2,stair(x<0 ? Direction.EAST : Direction.WEST));
        bed(-3,-3,Blocks.GREEN_BED);
        put(-1,0,-3,Blocks.BARREL);
        put(-1,1,-3,Miststar.STRIPE_LAMP.get());
        put(3,0,-3,Blocks.BARREL);
        put(3,0,1,Block.byItem(Wildlife.get("dried_jawreed_block")));
        put(3,0,0,Blocks.SMOKER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.WEST));
        fill(3,0,3,4,0,4,Blocks.DIRT);
        for (int x=3;x<=4;x++) for (int z=3;z<=4;z++) put(x,1,z,Bubblecap.colony((x+z)%3));
        fill(-4,-1,3,-2,-1,4,Blocks.COBBLESTONE);
        bench(-4,3,4);
        put(-3,0,4,Blocks.CAMPFIRE);
        put(-3,2,2,Miststar.STRIPE_LAMP.get());
        return put(0,0,-3,Blocks.CRAFTING_TABLE);
    }

    private BlockPos outpost() {
        fill(-4,-1,-4,4,-1,2,Blocks.COBBLESTONE);
        cabin(3,-4,2,Blocks.GLASS);
        fill(-2,0,-1,2,2,-1,plank);
        fill(-2,2,-1,2,2,-1,beam(Direction.Axis.X));
        door(0,-1,Direction.SOUTH,true);
        put(1,1,-1,Blocks.GLASS);
        put(-2,1,-1,Miststar.STRIPE_LAMP.get());
        put(0,1,-4,Blocks.GLASS);
        bed(2,-3,Blocks.RED_BED);
        put(-2,0,0,Blocks.BARREL);
        put(2,0,0,Blocks.CARTOGRAPHY_TABLE);
        for (int x : new int[]{-3,3}) {
            fill(x,0,-1,x,2,-1,log);
            put(x,0,3,fence);
            fill(x,0,4,x,1,4,Blocks.BONE_BLOCK);
            put(x,2,4,Blocks.TORCH);
        }
        pitchedRoof(3,-4,3,3,wood.block("stripped_wood"));
        for (int z : new int[]{-4,2}) {
            fill(-1,4,z,1,4,z,plank);
            put(0,4,z,Miststar.STRIPE_LAMP.get());
        }
        // 将烟口抬到屋脊，地面炉前留整格安全落脚处
        fill(-2,0,-3,-2,5,-3,Blocks.STONE_BRICKS);
        put(-2,6,-3,Blocks.CAMPFIRE);
        return put(-1,0,-3,Blocks.FURNACE.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.SOUTH));
    }

    private BlockPos loft() {
        cabin(3,-3,1,Blocks.LIGHT_BLUE_STAINED_GLASS);
        fill(-2,1,-3,2,1,-3,Blocks.LIGHT_BLUE_STAINED_GLASS);
        fill(-2,3,-2,2,3,0,plank);
        fill(-3,4,-3,3,4,-3,fence);
        fill(-2,3,2,2,3,3,plank);
        fill(-2,4,3,2,4,3,fence);
        fill(-1,3,4,1,3,4,slab);
        // 屋顶露台从东侧直梯登临，梯口和前庭的倒置风铃露天
        fill(-3,4,-2,-3,4,0,fence);
        fill(3,4,-2,3,4,-1,fence);
        fill(3,0,0,3,3,0,log);
        fill(4,0,0,4,3,0,Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING,Direction.EAST));
        put(-2,4,-2,Blocks.CARTOGRAPHY_TABLE);
        put(2,4,-2,Blocks.BARREL);
        put(-2,0,0,Blocks.CRAFTING_TABLE);
        put(2,0,-1,stair(Direction.EAST));
        for (int side : new int[]{-1,1}) {
            fill(side*5,0,-4,side*5,0,3,fence);
            // 梁从门柱向外挑，檐下托架收进一格，风铃和梯口上方都留空
            fill(side*2,3,1,side*2,3,3,beam(Direction.Axis.Z));
            put(side*2,2,2,stair(Direction.NORTH).setValue(StairBlock.HALF,Half.TOP));
            fill(side*3,4,1,side*3,4,2,fence);
            put(side*3,3,2,plank);
            put(side*2,4,3,Blocks.CUT_COPPER);
            put(side*2,5,3,Blocks.LANTERN);
            put(side*2,3,4,Blocks.CUT_COPPER_SLAB);
            put(side*3,3,3,stair(side<0?Direction.EAST:Direction.WEST));
            put(side*3,4,-3,Blocks.COPPER_BLOCK);
            put(side*3,5,-3,Blocks.LIGHTNING_ROD);
            put(side*5,0,4,log);
            put(side*5,1,4,Shore.block(ThunderChime.ID));
            fill(side*4,0,3,side*4,0,4,fence);
        }
        lamp(-3,2,1);
        return put(0,0,-2,Blocks.SMITHING_TABLE);
    }

    private BlockPos dock() {
        fill(-6,-1,1,5,-1,4,Blocks.WATER);
        fill(-2,-1,1,2,-1,1,plank);
        fill(-1,-1,2,1,-1,4,plank);
        cabin(4,-3,0,Blocks.CYAN_STAINED_GLASS);
        door(0,-3,Direction.NORTH,false);
        put(-2,1,-3,Blocks.GLASS);
        // 系船廊两端下折，货架夹着从岸边直通栈桥的装卸道
        fill(-3,3,-2,3,3,-1,plank);
        fill(-4,4,-3,4,4,0,slab);
        fill(-5,3,-4,5,3,-4,stair(Direction.SOUTH));
        fill(-5,3,1,5,3,1,stair(Direction.NORTH));
        for (int x : new int[]{-5,5}) {
            fill(x,3,-3,x,3,0,stair(x<0 ? Direction.EAST : Direction.WEST));
            fill(x,0,-3,x,0,0,fence);
        }
        for (int x : new int[]{-2,2}) {
            fill(x,-1,3,x,0,3,log);
            put(x,1,3,Blocks.LANTERN);
            put(x,0,1,log);
            put(x,0,2,Blocks.CHAIN.defaultBlockState().setValue(ChainBlock.AXIS,Direction.Axis.Z));
        }
        // 右舷吊臂越过水面，左舷整段留给小船靠泊
        put(3,-1,1,plank);
        fill(4,-1,1,4,2,1,log);
        fill(4,3,1,4,3,4,beam(Direction.Axis.Z));
        put(4,2,2,stair(Direction.NORTH).setValue(StairBlock.HALF,Half.TOP));
        put(4,4,1,Blocks.GRINDSTONE.defaultBlockState().setValue(GrindstoneBlock.FACING,Direction.SOUTH));
        fill(4,4,2,4,4,3,Blocks.CHAIN.defaultBlockState().setValue(ChainBlock.AXIS,Direction.Axis.Z));
        put(4,4,4,slab);
        put(4,2,4,Blocks.CHAIN);
        put(4,1,4,Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING,Direction.SOUTH));
        var boat = Timber.SEA.boats.get("boat").get().create(level.getLevel());
        var mooring = at(-4,0,2);
        boat.moveTo(mooring.getX()+.5,feet.getY()-.12,mooring.getZ()+.5,rotation.rotate(Direction.SOUTH).toYRot(),0);
        level.addFreshEntity(boat);
        put(-3,0,-3,Blocks.BARREL);
        put(-3,0,-1,Blocks.CRAFTING_TABLE);
        put(3,0,-1,Blocks.CARTOGRAPHY_TABLE);
        lamp(2,2,0);
        return put(2,0,-3,Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING,Direction.SOUTH));
    }

    private BlockPos tea(RandomSource random) {
        cabin(4,-4,1,Blocks.PINK_STAINED_GLASS);
        fill(-2,1,-4,2,2,-4,Blocks.WHITE_STAINED_GLASS);
        // 粉白绒边包住檐角，中央拱起，临窗两组座位面向过道
        for (int x=-5;x<=5;x++) for (int z=-5;z<=2;z++) {
            int corner=Math.abs(x)+Math.min(Math.abs(z+2),Math.abs(z+1));
            if (corner>8) continue;
            boolean rim=Math.abs(x)==5 || z==-5 || z==2 || corner==8;
            if (rim) put(x,3,z,(x+z)%2==0 ? Blocks.WHITE_WOOL : Blocks.PINK_WOOL);
            else {
                put(x,4,z,Blocks.WHITE_WOOL);
                if (corner<4) put(x,5,z,Blocks.WHITE_WOOL);
            }
        }
        for (int x : new int[]{-3,3}) {
            bench(x,-1,0);
            put(x<0 ? -2 : 2,0,-1,slab.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP));
        }
        fill(-3,0,-3,2,0,-3,plank);
        display(-1,1,-3,Direction.UP,"syrup_pie");
        put(-3,1,-3,Shore.block(BloomPlanter.ID));
        put(2,0,-3,Blocks.SMOKER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.SOUTH));
        put(-4,2,1,Miststar.STRIPE_LAMP.get());
        put(4,2,1,Miststar.STRIPE_LAMP.get());
        fill(-4,0,3,-2,0,3,stair(Direction.SOUTH));
        put(-4,0,2,Shore.block(BloomPlanter.ID));
        fill(2,0,4,5,0,4,fence);
        fill(5,0,2,5,0,3,fence);
        put(2,0,2,fence);
        put(2,0,3,wood.block("fence_gate").defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.WEST));
        fill(3,0,2,4,0,2,fence);
        fill(3,-1,3,4,-1,3,Blocks.DIRT);
        // 前院围出独立牧场
        int count=2+random.nextInt(2);
        var pen=at(3,0,3);
        var across=rotation.rotate(Direction.EAST);
        for (int i=0;i<count;i++) {
            var fur = Miststar.FURBALL.get().create(level.getLevel());
            fur.applyTraits(false,random.nextInt(200)==0);
            double offset=i*.6-.25;
            fur.moveTo(pen.getX()+.5+offset*across.getStepX(),pen.getY(),pen.getZ()+.5+offset*across.getStepZ(),
                    random.nextFloat()*360,0);
            fur.setPersistenceRequired();
            level.addFreshEntity(fur);
        }
        return put(1,0,-3,Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING,Direction.SOUTH));
    }

    private BlockPos lab() {
        cabin(4,-3,1,Blocks.GLASS);
        pitchedRoof(4,-4,2,3,Shore.block("common_moonprayer_tree_planks"));
        for (int z : new int[]{-3,1}) fill(-2,4,z,2,4,z,Blocks.GLASS);
        fill(-1,5,-2,1,5,0,Blocks.GLASS);
        for (int x : new int[]{-4,4}) {
            fill(x,2,-2,x,2,0,Blocks.GLASS);
            put(x,0,2,fence);
        }
        fill(-3,0,-3,-2,2,-3,Blocks.BOOKSHELF);
        door(-1,-3,Direction.NORTH,false);
        fill(0,1,-3,2,2,-3,Blocks.GLASS);
        fill(-5,-1,3,5,-1,4,Blocks.WATER);
        fill(-1,-1,3,1,-1,4,plank);
        for (int x : new int[]{-2,2}) {
            fill(x,-1,3,x,0,3,log);
            put(x,1,3,Blocks.LANTERN);
        }
        put(3,0,2,Block.byItem(Wildlife.get("dried_jawreed_block")));
        put(-3,0,-1,Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING,Direction.EAST));
        put(2,0,-2,Blocks.BARREL);
        put(2,1,-2,Blocks.BREWING_STAND);
        put(3,0,-1,Blocks.WATER_CAULDRON.defaultBlockState().setValue(BlockStateProperties.LEVEL_CAULDRON,3));
        lamp(-4,2,1);
        return put(0,0,-2,Blocks.CARTOGRAPHY_TABLE);
    }

    private BlockPos clinic() {
        fill(-6,-1,2,6,-1,5,Blocks.STONE_BRICKS);
        fill(-1,-1,-2,1,-1,5,Blocks.POLISHED_ANDESITE);
        frame(5,-5,1,4);
        // 病床靠两翼，床头有隔断，药柜前留出可贯通两边的配药走道
        fill(-4,0,-5,4,3,-5,plank);
        fill(-3,2,-5,3,2,-5,Blocks.LIME_STAINED_GLASS);
        fill(-6,4,-5,6,4,2,slab);
        fill(-4,4,-4,4,4,1,plank);
        // 屋脊分作覆叶的两翼，正中的透光带照亮调药台与廊道
        for (int x:new int[]{-3,3}) {
            fill(x-1,5,-4,x+1,5,0,Block.byItem(Wildlife.get("leaf_bale")));
            fill(x,5,-5,x,5,1,beam(Direction.Axis.Z));
        }
        fill(-2,4,1,2,4,2,Blocks.WHITE_WOOL);
        fill(-1,5,1,1,5,1,Blocks.WHITE_WOOL);
        fill(-1,4,2,1,4,2,Blocks.GREEN_WOOL);
        put(0,5,2,Blocks.GREEN_WOOL);
        put(0,3,2,Blocks.GREEN_WOOL);
        fill(-1,4,-3,1,5,0,Blocks.LIME_STAINED_GLASS);
        for (int side : new int[]{-1,1}) {
            int x=side*5;
            fill(x,0,-4,x,0,0,plank);
            fill(x,1,-4,x,2,0,Blocks.GREEN_STAINED_GLASS);
            fill(x,3,-4,x,3,0,fence);
            fill(x,0,-2,x,3,-2,log);
            fill(side*2,0,-2,side*2,1,-1,plank);
            put(side*2,2,-2,Miststar.STRIPE_LAMP.get());
            bed(side*3,-2,Blocks.WHITE_BED);
            fill(side*3,0,1,side*3,3,1,log);
            put(side*4,0,1,fence);
            put(side*4,3,1,beam(Direction.Axis.X));
            // 雨季候诊凳藏在挑檐下，檐柱收在长凳外侧
            fill(x,0,4,x,3,4,log);
            fill(x,4,2,x,4,4,beam(Direction.Axis.Z));
            for (int dx=3;dx<=6;dx++) {
                int u=dx*side;
                if (u!=x) fill(u,4,3,u,4,4,dx==6 ? slab : Blocks.WHITE_WOOL);
                put(u,3,5,stair(Direction.NORTH));
            }
            fill(side<0?-6:3,4,5,side<0?-3:6,4,5,slab);
            put(x,1,4,Miststar.STRIPE_LAMP.get());
            put(side*3,3,4,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
            bench(side*5,2,3);
            put(side*5,0,5,Blocks.CHISELED_STONE_BRICKS);
            put(side*5,1,5,Blocks.LANTERN);
        }
        fill(-4,0,-4,4,0,-4,Blocks.BARREL);
        put(-3,1,-4,Blocks.FLOWER_POT);
        put(-2,1,-4,Shore.block(DewBranch.ID));
        put(2,1,-4,Shore.block(BloomPlanter.ID));
        basin(3,1,-4);
        lamp(5,2,1);
        display(-5,1,2,Direction.SOUTH,"arcbamboo");
        level.scheduleTick(at(-2,1,-4),Shore.block(DewBranch.ID),20);
        return put(0,1,-4,Blocks.BREWING_STAND);
    }

    private BlockPos ferry() {
        cabin(3,-3,0,Blocks.LIGHT_BLUE_STAINED_GLASS);
        door(-1,-3,Direction.NORTH,false);
        fill(0,1,-3,2,1,-3,Blocks.LIGHT_BLUE_STAINED_GLASS);
        fill(-2,3,-2,2,3,-1,plank);
        fill(-4,3,-4,4,3,-4,stair(Direction.SOUTH));
        fill(-4,3,1,4,3,1,stair(Direction.NORTH));
        // 舟莲叶盘的缺口对着前方水道，两边以阶梯状檐角收进
        fill(-2,4,-3,2,4,0,slab);
        fill(-1,4,-2,1,4,-1,Blocks.CYAN_STAINED_GLASS);
        for (int side:new int[]{-1,1}) {
            fill(side*3,4,-2,side*3,4,0,slab);
            fill(side*2,4,-2,side*2,4,1,Blocks.CYAN_WOOL);
            put(side,4,0,Blocks.LIGHT_BLUE_WOOL);
            put(side*3,4,1,stair(side<0?Direction.EAST:Direction.WEST));
            // 岸桩留在最外侧，避开三株可下水的舟莲
            int x=side*4;
            fill(x,0,1,x,3,1,log);
            put(x,4,1,Blocks.LANTERN);
            put(side*3,0,1,Blocks.BARREL);
        }
        for (int x : new int[]{-4,4}) {
            fill(x,3,-3,x,3,0,stair(x<0 ? Direction.EAST : Direction.WEST));
            fill(x,0,-3,x,0,0,fence);
        }
        put(-2,0,-1,stair(Direction.WEST));
        put(1,0,-3,Blocks.CRAFTING_TABLE);
        lamp(3,2,0);
        display(-3,1,1,Direction.SOUTH,"arcbamboo");
        fill(-4,-1,2,4,-1,4,Blocks.WATER);
        for (int x : new int[]{-3,0,3}) {
            var lotus = BoatLotus.TYPE.get().create(level.getLevel());
            var pad = at(x,0,3);
            lotus.moveTo(pad.getX()+.5,feet.getY()-.13,pad.getZ()+.5,rotation.rotate(Direction.SOUTH).toYRot(),0);
            lotus.setPersistenceRequired();
            level.addFreshEntity(lotus);
        }
        for (int x : new int[]{-2,2}) put(x,-1,1,stair(Direction.NORTH));
        return put(0,0,-3,Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING,Direction.SOUTH));
    }

    private BlockPos dye() {
        cabin(4,-4,1,Blocks.LIGHT_BLUE_STAINED_GLASS);
        // 蓝白篷沿下晾色样，岸侧门和织机之间留一格宽直路
        fill(-3,4,-5,3,4,2,Blocks.WHITE_WOOL);
        fill(-1,5,-4,1,5,1,slab);
        for (int x : new int[]{-4,4}) {
            fill(x,4,-5,x,4,2,Blocks.LIGHT_BLUE_WOOL);
            int edge=x<0 ? -5 : 5;
            fill(edge,3,-5,edge,3,2,Blocks.WHITE_WOOL);
            put(x,2,-3,Blocks.CYAN_WOOL);
            put(x,2,-2,Blocks.LIGHT_BLUE_WOOL);
            put(x,2,0,Blocks.BLUE_WOOL);
        }
        // 晾布架沿池边挑出，色样按深浅错落，正中直路仍可通水面
        for (int side:new int[]{-1,1}) {
            int edge=side*5;
            fill(edge,0,4,edge,3,4,log);
            fill(edge,3,2,edge,3,4,beam(Direction.Axis.Z));
            fill(side<0?-5:2,3,4,side<0?-2:5,3,4,beam(Direction.Axis.X));
            put(edge,4,4,Blocks.LANTERN);
            put(side*2,2,4,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
            put(side*3,2,4,side<0 ? Blocks.WHITE_WOOL : Blocks.LIGHT_BLUE_WOOL);
            put(side*4,2,4,side<0 ? Blocks.LIGHT_BLUE_WOOL : Blocks.CYAN_WOOL);
            put(side*4,1,4,side<0 ? Blocks.CYAN_WOOL : Blocks.BLUE_WOOL);
        }
        fill(-4,-1,3,-2,-1,4,Shore.block("indigo_mat_soil"));
        for (int x=-4;x<=-2;x++) put(x,0,3,Shore.block(BloomPlanter.ID));
        fill(2,-1,3,4,-1,4,Blocks.WATER);
        fill(-3,0,-4,3,0,-4,Miststar.STRIPE_PLANKS.get());
        door(-1,-4,Direction.NORTH,false);
        put(-3,1,-4,Blocks.GLASS);
        fill(0,1,-4,3,1,-4,Blocks.GLASS);
        basin(-2,1,-4);
        put(2,0,-3,Blocks.WATER_CAULDRON.defaultBlockState().setValue(BlockStateProperties.LEVEL_CAULDRON,3));
        put(3,0,-1,Blocks.BARREL);
        bench(-3,-1,0);
        lamp(-4,2,1);
        return put(0,0,-3,Blocks.LOOM.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.SOUTH));
    }
}
