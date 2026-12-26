package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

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

    // 候选点只占侧墙、舷侧或柜台后方的空位，保留工作站与居民的落脚点
    private void rewards(Settlement site) {
        int[][] slots=switch (site) {
            case BERTH -> new int[][]{{-3,-3},{3,-3},{-4,2},{4,2}};
            case WATCH -> new int[][]{{2,2},{-2,2},{-2,1},{2,1}};
            case MEMORIAL -> new int[][]{{-3,-3},{3,-3},{-3,2},{3,2}};
            case ALTAR -> new int[][]{{-3,-4},{3,-4},{-3,3},{3,3}};
            case CAMP -> new int[][]{{2,-3},{3,-2},{-3,-2}};
            case OUTPOST -> new int[][]{{2,-2},{2,1},{-2,1}};
            case LOFT -> new int[][]{{2,-2},{-2,-2},{2,0}};
            case DOCK -> new int[][]{{-2,-3},{-3,-2},{3,-3},{3,-1}};
            case TEA -> new int[][]{{3,-3},{-3,-2},{3,0}};
            case LAB -> new int[][]{{3,-2},{-3,-2},{3,0}};
            case CLINIC -> new int[][]{{-4,-3},{4,-3},{4,0},{-4,0}};
            case FERRY -> new int[][]{{-2,-2},{2,-2},{2,0}};
            case DYE -> new int[][]{{-3,-3},{3,-3},{3,0}};
        };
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
        for (int i=x;i<=endX;i++) for (int j=y;j<=endY;j++) for (int k=z;k<=endZ;k++) put(i,j,k,block);
    }

    private void frame(int radius,int back,int front,int top) {
        for (int x : new int[]{-radius,radius}) {
            fill(x,0,back,x,top,back,log);
            fill(x,0,front,x,top,front,log);
            fill(x,top,back,x,top,front,plank);
        }
        fill(-radius,top,back,radius,top,back,plank);
        fill(-radius,top,front,radius,top,front,plank);
    }

    private void display(int x,int y,int z,Direction face,String item) {
        var frame = new ItemFrame(level.getLevel(),at(x,y,z),rotation.rotate(face));
        frame.setItem(new ItemStack(Wildlife.get(item)),false);
        level.addFreshEntity(frame);
    }

    private void lamp(int x,int y,int z) {
        put(x,y,z,Miststar.STRIPE_LAMP.get());
        display(x,y,z+1,Direction.SOUTH,GlowdanceInsect.LAMP);
    }

    private void basin(int x,int y,int z) {
        var basin = Shore.block(DishBasin.ID);
        var pos = put(x,y,z,basin.defaultBlockState().setValue(DishBasin.CONTENTS,4));
        level.scheduleTick(pos,basin,DishBloom.INTERVAL);
    }

    private BlockPos berth() {
        frame(5,-4,3,4);
        fill(-6,4,-5,6,4,-2,slab);
        fill(-4,5,-4,4,5,-3,plank);
        fill(-4,0,-4,4,0,-4,plank);
        for (int side : new int[]{-1,1}) {
            fill(side*6,0,-4,side*6,0,4,fence);
            fill(side*5,4,-1,side*5,4,3,slab);
            put(side*5,3,3,Miststar.SEA_LAMP.get());
            put(side*4,0,-3,Blocks.BARREL);
            put(side*3,1,-4,Miststar.TORCH.get());
            put(side*4,0,5,Shore.block("white_tower_coral"));
            put(side*5,0,5,Shore.block("meadow_seagrass"));
            put(side*2,0,5,wood.block("stairs"));
            put(side*3,0,4,Miststar.BEACON.get());
        }
        return put(0,1,-4,Blocks.BARREL);
    }

    private BlockPos watch(RandomSource random) {
        // 北侧留出完整树冠及高低两层侧枝的生长空间
        for (int x : new int[]{-3,3}) {
            SeaTree.grow(level,at(x,0,-3),random.nextBoolean(),null);
            fill(x,0,0,x,0,3,fence);
            fill(x,0,3,x,3,3,log);
            put(x,4,3,Miststar.SEA_LAMP.get());
            put(x,0,4,Shore.block("white_tower_coral"));
            put(x,0,0,plank);
            put(x,1,0,Miststar.BEACON.get());
        }
        fill(-3,4,3,3,4,3,slab);
        put(0,0,-4,plank);
        return put(0,1,-4,Miststar.BEACON.get());
    }

    private BlockPos memorial() {
        fill(-5,-1,-5,5,-1,5,Blocks.STONE_BRICKS);
        fill(-3,-1,-4,3,-1,5,Blocks.POLISHED_ANDESITE);
        frame(4,-4,4,4);
        fill(-5,4,-5,5,4,5,slab);
        fill(-3,5,-3,3,5,3,plank);
        for (int x : new int[]{-4,4}) {
            fill(x,0,-3,x,0,3,fence);
            put(x,2,4,Miststar.STRIPE_LAMP.get());
            put(x,0,5,Miststar.BEACON.get());
            fill(x/2,0,4,x/2,3,4,Blocks.CHISELED_STONE_BRICKS);
            put(x/2,3,4,plank);
        }
        fill(-1,0,-4,1,0,-4,Blocks.POLISHED_ANDESITE);
        var sign = put(-2,1,5,wood.block("wall_sign").defaultBlockState().setValue(WallSignBlock.FACING,Direction.SOUTH));
        if (level.getBlockEntity(sign) instanceof SignBlockEntity plaque)
            CityWorld.inscription(level,plaque,plaque.getFrontText().setMessage(1,Component.translatable("projection.miststar.site_memorial")));
        return put(0,0,-3,Blocks.LECTERN);
    }

    private BlockPos altar() {
        for (int x=-6;x<=6;x++) for (int z=-6;z<=6;z++) {
            int r=x*x+z*z;
            if (r<=38) put(x,-1,z,r>23 ? Blocks.STONE_BRICKS : (x+z)%2==0 ? plank : Miststar.PANEL.get());
        }
        for (int x : new int[]{-4,4}) {
            for (int z : new int[]{-4,4}) {
                put(x,0,z,Blocks.CHISELED_STONE_BRICKS);
                fill(x,1,z,x,4,z,log);
                put(x,5,z,Miststar.STRIPE_LAMP.get());
                put(x,6,z,slab);
            }
            fill(x,-1,-2,x,-1,2,Blocks.DIRT);
            fill(x,0,-2,x,0,2,Shore.block("line_leaf_grass"));
        }
        fill(-2,0,-4,2,0,-4,Blocks.STONE_BRICKS);
        put(0,1,-4,Shore.block(StarLamp.ID));
        return put(0,0,-3,Blocks.LECTERN);
    }

    private BlockPos camp() {
        frame(4,-3,1,3);
        fill(-5,3,-3,5,3,0,plank);
        for (int x=-5;x<=5;x++) put(x,3,1,wood.block("stairs"));
        fill(-5,3,-4,5,3,-4,slab);
        fill(-3,0,-3,-2,0,-3,Block.byItem(Wildlife.get("dried_jawreed_block")));
        fill(3,0,2,4,0,3,Blocks.DIRT);
        fill(3,1,2,4,1,3,Shore.block(Bubblecap.ID));
        put(-3,0,3,Blocks.CAMPFIRE);
        put(3,0,-3,Blocks.BARREL);
        put(3,1,-3,Miststar.STRIPE_LAMP.get());
        return put(0,0,-3,Blocks.CRAFTING_TABLE);
    }

    private BlockPos outpost() {
        fill(-4,-1,-4,4,-1,2,Blocks.COBBLESTONE);
        frame(3,-3,2,3);
        fill(-2,0,-3,2,2,-3,plank);
        for (int x : new int[]{-3,3}) {
            fill(x,0,-2,x,2,1,plank);
            fill(x,1,-1,x,1,0,Blocks.GLASS);
            fill(x,0,3,x,0,4,fence);
            fill(x,0,4,x,1,4,Blocks.BONE_BLOCK);
            put(x,2,4,Blocks.TORCH);
        }
        fill(-4,3,-4,4,3,3,slab);
        fill(-2,4,-3,2,4,2,plank);
        fill(-1,5,-3,1,5,2,slab);
        fill(-2,0,-3,-2,4,-3,Blocks.STONE_BRICKS);
        put(-2,0,-2,Blocks.CAMPFIRE);
        return put(-1,0,-3,Blocks.FURNACE.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.SOUTH));
    }

    private BlockPos loft() {
        frame(3,-3,1,3);
        fill(-4,3,-4,4,3,2,slab);
        fill(-2,4,-3,2,4,1,plank);
        fill(-3,0,-3,3,2,-3,plank);
        fill(-2,1,-3,2,1,-3,Blocks.GLASS);
        for (int x : new int[]{-5,5}) {
            fill(x,0,-4,x,0,4,fence);
            put(x,0,-4,Blocks.COPPER_BLOCK);
            put(x,1,-4,Blocks.LIGHTNING_ROD);
            put(x,0,4,log);
            put(x,1,4,Shore.block(ThunderChime.ID));
        }
        lamp(-3,2,1);
        return put(0,0,-2,Blocks.SMITHING_TABLE);
    }

    private BlockPos dock() {
        fill(-6,-1,1,5,-1,4,Blocks.WATER);
        fill(-2,-1,1,2,-1,1,plank);
        fill(-1,-1,2,1,-1,4,plank);
        frame(4,-3,0,3);
        fill(-5,3,-4,5,3,0,slab);
        fill(-4,0,-4,4,0,-4,fence);
        for (int x : new int[]{-2,2}) {
            fill(x,-1,3,x,0,3,log);
            put(x,1,3,Blocks.LANTERN);
        }
        var boat = Timber.SEA.boats.get("boat").get().create(level.getLevel());
        var mooring = at(-4,0,2);
        boat.moveTo(mooring.getX()+.5,feet.getY()-.12,mooring.getZ()+.5,rotation.rotate(Direction.SOUTH).toYRot(),0);
        level.addFreshEntity(boat);
        put(-3,0,-3,Blocks.BARREL);
        lamp(4,2,0);
        return put(2,0,-3,Blocks.BARREL);
    }

    private BlockPos tea(RandomSource random) {
        frame(4,-4,1,3);
        for (int x=-5;x<=5;x++) for (int z=-5;z<=2;z++) {
            int r=x*x+(z+2)*(z+2);
            if (r<=29) put(x,r<=12?4:3,z,r<=12 || x%2==0 ? Blocks.WHITE_WOOL : Blocks.PINK_WOOL);
        }
        fill(-3,0,-3,2,0,-3,plank);
        display(-1,1,-3,Direction.UP,"syrup_pie");
        put(-3,1,-3,Shore.block(BloomPlanter.ID));
        put(-4,2,1,Miststar.STRIPE_LAMP.get());
        fill(2,0,4,5,0,4,fence);
        fill(5,0,2,5,0,3,fence);
        put(2,0,2,fence);
        put(2,0,3,wood.block("fence_gate").defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,Direction.WEST));
        fill(3,0,2,4,0,2,fence);
        fill(3,-1,3,4,-1,3,Blocks.DIRT);
        // 前院围出独立牧场
        int count=2+random.nextInt(2);
        for (int i=0;i<count;i++) {
            var fur = Miststar.FURBALL.get().create(level.getLevel());
            fur.applyTraits(false,random.nextInt(200)==0);
            fur.moveTo(feet.getX()+3.25+i*.6,feet.getY(),feet.getZ()+3.5,random.nextFloat()*360,0);
            fur.setPersistenceRequired();
            level.addFreshEntity(fur);
        }
        return put(1,0,-3,Blocks.BARREL);
    }

    private BlockPos lab() {
        frame(4,-3,1,3);
        fill(-5,3,-4,5,3,2,slab);
        fill(-3,4,-3,3,4,1,Shore.block("common_moonprayer_tree_planks"));
        for (int x : new int[]{-4,4}) {
            fill(x,0,-2,x,0,0,plank);
            fill(x,1,-2,x,2,0,Blocks.GLASS);
        }
        fill(-3,0,-3,3,2,-3,plank);
        fill(-3,0,-3,-2,2,-3,Blocks.BOOKSHELF);
        fill(-5,-1,3,5,-1,4,Blocks.WATER);
        fill(-1,-1,3,1,-1,4,plank);
        put(3,0,2,Block.byItem(Wildlife.get("dried_jawreed_block")));
        put(2,0,-2,Blocks.BREWING_STAND);
        lamp(-4,2,1);
        return put(0,0,-2,Blocks.CARTOGRAPHY_TABLE);
    }

    private BlockPos clinic() {
        fill(-6,-1,2,6,-1,5,Blocks.STONE_BRICKS);
        fill(-1,-1,-2,1,-1,5,Blocks.POLISHED_ANDESITE);
        frame(5,-4,1,4);
        fill(-6,4,-5,6,4,2,slab);
        fill(-4,4,-4,4,4,1,Block.byItem(Wildlife.get("leaf_bale")));
        fill(-4,0,-4,4,0,-4,Blocks.BARREL);
        put(-3,1,-4,Blocks.FLOWER_POT);
        put(-2,1,-4,Shore.block(DewBranch.ID));
        basin(3,1,-4);
        lamp(5,2,1);
        display(-5,1,2,Direction.SOUTH,"arcbamboo");
        level.scheduleTick(at(-2,1,-4),Shore.block(DewBranch.ID),20);
        return put(0,1,-4,Blocks.BREWING_STAND);
    }

    private BlockPos ferry() {
        frame(3,-3,0,3);
        fill(-4,3,-4,4,3,1,slab);
        fill(-3,0,-3,3,0,-3,fence);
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
        for (int x : new int[]{-3,3}) put(x,-1,1,slab);
        return put(0,0,-3,Blocks.BARREL);
    }

    private BlockPos dye() {
        frame(4,-4,1,3);
        for (int x=-5;x<=5;x++) fill(x,Math.abs(x)<=2?4:3,-5,x,Math.abs(x)<=2?4:3,2,Blocks.WHITE_WOOL);
        fill(-4,-1,3,-2,-1,4,Shore.block("indigo_mat_soil"));
        for (int x=-4;x<=-2;x++) put(x,0,3,Shore.block(BloomPlanter.ID));
        fill(2,-1,3,4,-1,4,Blocks.WATER);
        fill(-3,0,-4,3,0,-4,Miststar.STRIPE_PLANKS.get());
        basin(-2,1,-4);
        put(2,0,-3,Blocks.WATER_CAULDRON.defaultBlockState().setValue(BlockStateProperties.LEVEL_CAULDRON,3));
        lamp(-4,2,1);
        return put(0,0,-3,Blocks.LOOM);
    }
}
