package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.*;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.*;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class GelPool extends Block implements SimpleWaterloggedBlock {
    static final String BED="gel_pool_grit",ID="north_gel_pool";
    static final ResourceLocation NORTH=ResourceLocation.parse("miststar:snow_grove");
    static final BooleanProperty WET=BlockStateProperties.WATERLOGGED;
    static DeferredHolder<Block, Block> EDGE;
    static void register() {
        EDGE=Miststar.BLOCKS.register(BED,GelPool::new);
        Miststar.FEATURES.register(ID,Pool::new);
    }
    GelPool() {
        super(Properties.of().strength(.2f).noCollission().noOcclusion().sound(SoundType.GRAVEL).noLootTable());
        registerDefaultState(defaultBlockState().setValue(WET,true));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(WET); }
    @Override protected FluidState getFluidState(BlockState state) {
        return state.getValue(WET)?Fluids.WATER.getSource(false):super.getFluidState(state);
    }
    @Override protected boolean canSurvive(BlockState state,LevelReader level,BlockPos p) {
        return level.getBlockState(p.below()).isFaceSturdy(level,p.below(),Direction.UP);
    }
    @Override protected BlockState updateShape(BlockState state,Direction d,BlockState near,LevelAccessor w,BlockPos p,BlockPos q) {
        if (d==Direction.DOWN && !canSurvive(state,w,p)) return state.getFluidState().createLegacyBlock();
        if (state.getValue(WET)) w.scheduleTick(p,Fluids.WATER,Fluids.WATER.getTickDelay(w));
        return state;
    }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) { return box(0,0,0,16,1,16); }
    private static boolean soil(BlockState s) {
        return s.is(BlockTags.DIRT) || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.GRAVEL) || s.is(Blocks.STONE);
    }
    static boolean fits(LevelReader w,BlockPos p) {
        if ((p.getX()&15)<2 || (p.getX()&15)>13 || (p.getZ()&15)<2 || (p.getZ()&15)>13
                || p.getY()<=w.getSeaLevel() || w.isOutsideBuildHeight(p.above(2))) return false;
        for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) {
            if (Math.abs(x)==2 && Math.abs(z)==2) continue;
            var q=p.offset(x,0,z);
            var ground=w.getBlockState(q);
            if (!soil(ground) || !ground.isFaceSturdy(w,q,Direction.UP) || !w.getBiome(q).is(NORTH)) return false;
            if (Math.abs(x)==2 || Math.abs(z)==2) continue;
            var lower=w.getBlockState(q.below());
            var top=w.getBlockState(q.above());
            if (!soil(lower) || !lower.isFaceSturdy(w,q.below(),Direction.UP) || !top.isAir() && !top.is(Blocks.SNOW)
                    || !w.getBlockState(q.above(2)).isAir()) return false;
        }
        return true;
    }
    static boolean make(WorldGenLevel w,BlockPos p) {
        return make(w,p,w::addFreshEntity);
    }
    static boolean make(WorldGenLevel w,BlockPos p,java.util.function.Predicate<IceLittoralGel> spawn) {
        if (!fits(w,p)) return false;
        var gel=IceLittoralGel.TYPE.get().create(w.getLevel());
        if (gel==null) return false;
        gel.moveTo(Vec3.atBottomCenterOf(p));
        // Keep the original soil and snow if a placement or an entity join is denied.
        var saved=new java.util.LinkedHashMap<BlockPos,BlockState>(24);
        boolean placed=false;
        try {
            for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++) {
                var q=p.offset(x,0,z);
                var top=w.getBlockState(q.above());
                saved.put(q,w.getBlockState(q));
                if (top.is(Blocks.SNOW)) {
                    saved.put(q.above(),top);
                    if (!w.setBlock(q.above(),Blocks.AIR.defaultBlockState(),2)) return false;
                }
                var tile=x==0 && z==0?Blocks.WATER:EDGE.get();
                if (!w.setBlock(q,tile.defaultBlockState(),2)) return false;
            }
            placed=spawn.test(gel);
            return placed;
        } finally {
            if (!placed) saved.forEach((pos,state)->w.setBlock(pos,state,2));
        }
    }
    static final class Pool extends Feature<NoneFeatureConfiguration> {
        Pool() { super(NoneFeatureConfiguration.CODEC); }
        @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
            var w=ctx.level();
            var origin=ctx.origin();
            var rng=ctx.random();
            for(int i=0;i<16;i++) {
                int x=(origin.getX()&~15)+2+rng.nextInt(12);
                int z=(origin.getZ()&~15)+2+rng.nextInt(12);
                var p=w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,new BlockPos(x,0,z)).below();
                if (w.getBlockState(p).is(Blocks.SNOW)) p=p.below();
                if (make(w,p)) return true;
            }
            return false;
        }
    }
}
