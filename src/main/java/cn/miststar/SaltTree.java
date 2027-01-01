package cn.miststar;

import java.util.function.BiConsumer;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

final class SaltTree extends TreePart implements SimpleWaterloggedBlock, HarvestTempo.Growth {
    private static final String ROOT="root_1", STEM="saltstem_1", TOE="wetbranch_1";
    private static final VoxelShape BASE=Shapes.or(
            box(0,4,0,16,16,16),box(0,0,1,16,4,15),box(1,0,0,15,4,16));
    private static final VoxelShape[] ROOTS=new VoxelShape[4];
    static {
        for (var d:Direction.Plane.HORIZONTAL) {
            var shape=Shapes.empty();
            for (int i=0;i<4;i++) {
                int x=8+d.getStepX()*(4*i-6),z=8+d.getStepZ()*(4*i-6);
                int dx=d.getAxis()==Direction.Axis.X?2:7-i;
                int dz=d.getAxis()==Direction.Axis.Z?2:7-i;
                shape=Shapes.or(shape,box(x-dx,0,z-dz,x+dx,16-i*4,z+dz));
            }
            ROOTS[d.get2DDataValue()]=shape;
        }
    }
    private final String part;
    private SaltTree(String id) {
        super(Properties.ofFullCopy(Blocks.OAK_PLANKS).noOcclusion().strength(2).randomTicks());
        part=id;
        registerDefaultState(defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,false).setValue(Grove.MATURE,false));
    }

    static void register() {
        for (var part:java.util.List.of(ROOT,STEM,TOE)) {
            String id="sea_salt_"+part;
            Shore.parts.put(id,Miststar.BLOCKS.register(id,()->new SaltTree(part)));
        }
    }

    private static BlockState piece(String part) { return Shore.block("sea_salt_"+part).defaultBlockState(); }

    static void structure(BlockPos base,BiConsumer<BlockPos,BlockState> place) {
        var tree=new Crown("sea_salt_tree");
        var wind=Direction.from2DDataValue((int)net.minecraft.util.Mth.getSeed(base));
        tree.special(base,piece(ROOT).setValue(Grove.MATURE,true));
        tree.special(base.above(),piece(STEM));
        tree.trunk(base.above(2),3);
        var fork=base.above(4);
        tree.branch(fork,wind,1);
        tree.trunk(fork.relative(wind).above(),1);
        tree.branch(fork.below(),wind.getOpposite(),1);
        // 主冠偏向长枝，低侧枝单独托起一簇叶
        var top=fork.relative(wind).above();
        tree.disc(top.above(2),1,1);
        tree.disc(top.above(),2,1);
        tree.disc(top,2,0);
        tree.disc(top.relative(wind),2,2);
        tree.disc(fork,2,1);
        tree.disc(fork.relative(wind,2),1,1);
        tree.disc(fork.relative(wind.getOpposite(),2),1,0);
        tree.disc(fork.below().relative(wind.getOpposite()),1,1);
        tree.send(place);
        for (var d:Direction.Plane.HORIZONTAL)
            place.accept(base.relative(d),piece(TOE).setValue(BlockStateProperties.HORIZONTAL_FACING,d));
    }

    static void place(LevelAccessor w,BlockPos p,BlockState s) {
        if (s.hasProperty(BlockStateProperties.WATERLOGGED)) s=s.setValue(BlockStateProperties.WATERLOGGED,w.isWaterAt(p));
        w.setBlock(p,s,Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }
    private static boolean wetRoot(LevelAccessor w,BlockPos base) {
        if (w.isWaterAt(base)) return true;
        for (var dir:Direction.Plane.HORIZONTAL) if (w.isWaterAt(base.relative(dir))) return true;
        return false;
    }

    static boolean wild(WorldGenLevel w,BlockPos origin) {
        // 在本区块沿潮线找湿根位置，不把深水或邻近的其他群系改成海岸
        var region=Grove.biomeAt(w,origin);
        if (!region.is(Cocoon.id("star_isles")) && !region.is(Cocoon.id("rainbow_shelf"))) return false;
        var chunk=new ChunkPos(origin);
        var height=w instanceof ServerLevel ? Heightmap.Types.OCEAN_FLOOR : Heightmap.Types.OCEAN_FLOOR_WG;
        for (var column:BlockPos.spiralAround(origin,5,Direction.EAST,Direction.SOUTH)) {
            if ((column.getX()>>4)!=chunk.x || (column.getZ()>>4)!=chunk.z) continue;
            var base=w.getHeightmapPos(height,column);
            if (Math.abs(base.getY()-w.getSeaLevel())>3 || !wetRoot(w,base)) continue;
            if (Grove.biomeAt(w,base).equals(region) && grow(w,base,true)) return true;
        }
        return false;
    }

    static boolean grow(LevelAccessor w,BlockPos base,boolean wild) {
        var bed=w.getBlockState(base.below());
        if (!(bed.is(BlockTags.SAND) || bed.is(Blocks.GRAVEL) || bed.is(BlockTags.BASE_STONE_OVERWORLD))) return false;
        if (wild && (Math.abs(base.getY()-w.getSeaLevel())>3 || !wetRoot(w,base))) return false;
        var plan=new java.util.LinkedHashMap<BlockPos,BlockState>();
        structure(base,plan::put);
        for (var pos:plan.keySet()) {
            if (!wild && pos.equals(base)) continue;
            if (w.isOutsideBuildHeight(pos) || w instanceof WorldGenLevel gen && !gen.ensureCanWrite(pos)) return false;
            var old=w.getBlockState(pos);
            if (pos.getY()==base.getY() && old.is(Blocks.WATER)) continue;
            if (!old.isAir() && !old.is(BlockTags.REPLACEABLE_BY_TREES)) return false;
        }
        plan.forEach((p,s)->place(w,p,s));
        return true;
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {
        b.add(BlockStateProperties.HORIZONTAL_FACING,BlockStateProperties.WATERLOGGED,Grove.MATURE);
    }
    @Override public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
        return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,context.getHorizontalDirection())
                .setValue(BlockStateProperties.WATERLOGGED,context.getLevel().isWaterAt(context.getClickedPos()));
    }
    @Override protected FluidState getFluidState(BlockState s) {
        return s.getValue(BlockStateProperties.WATERLOGGED)?Fluids.WATER.getSource(false):super.getFluidState(s);
    }
    @Override protected BlockState updateShape(BlockState s,Direction d,BlockState neighbor,LevelAccessor w,BlockPos p,BlockPos q) {
        if (s.getValue(BlockStateProperties.WATERLOGGED)) w.scheduleTick(p,Fluids.WATER,Fluids.WATER.getTickDelay(w));
        return super.updateShape(s,d,neighbor,w,p,q);
    }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        if (part.equals(ROOT)) return BASE;
        return part.equals(TOE)?ROOTS[s.getValue(BlockStateProperties.HORIZONTAL_FACING).get2DDataValue()]:Shapes.block();
    }
    @Override protected void randomTick(BlockState s,ServerLevel w,BlockPos p,RandomSource r) {
        if (part.equals(ROOT) && !s.getValue(Grove.MATURE) && w.isEmptyBlock(p.above()) && r.nextInt(3)==0) grow(w,p,false);
    }
    @Override public boolean growBack(ServerLevel w,BlockPos p,BlockState s,int stage) {
        return w.getBlockState(p.below()).is(Shore.block("sea_salt_root_1")) && wetRoot(w,p.below());
    }
    boolean harvestable() { return part.equals(STEM); }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level w,BlockPos p,Player player,BlockHitResult hit) {
        if (!harvestable() || !player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (w instanceof ServerLevel world && !HarvestTempo.waiting(world,p,this,player,"message.miststar.harvest.plant.salt")) {
            if (!w.getBlockState(p.below()).is(Shore.block("sea_salt_root_1"))) return InteractionResult.PASS;
            if (!wetRoot(w,p.below())) return InteractionResult.PASS;
            popResource(w,p,new ItemStack(Wildlife.get("sea_salt_tree_crystals")));
            HarvestTempo.start(world,p,HarvestTempo.Cycle.SOFT);
            Wildlife.award(player,"salt_bark");
        }
        return InteractionResult.sidedSuccess(w.isClientSide);
    }
}
