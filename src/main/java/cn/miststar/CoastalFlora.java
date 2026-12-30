package cn.miststar;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.shapes.*;

final class CoastalFlora extends BushBlock implements BonemealableBlock {
    static final String FELT="cinder_red_mycelial_felt", TUFT=FELT+"_tuft_observation";
    private final boolean felt;
    private static final String SHRUB="beach_edge_shrub", GRASS="volcanic_sulfur_grass", BED="meadow_seagrass";
    static final Map<String,String> SAMPLES=Map.of(SHRUB,SHRUB+"_observation",GRASS,GRASS+"_leaf",BED,BED+"_dry_leaf");
    private final boolean shrub;

    static void register() {
        for (String key:java.util.List.of(SHRUB,GRASS,BED,FELT)) {
            Shore.parts.put(key,Miststar.BLOCKS.register(key,()->key.equals(BED) ? new Meadow() : new CoastalFlora(key)));
            Wildlife.item(key.equals(FELT) ? TUFT : SAMPLES.get(key),()->new Item(new Item.Properties()));
            Miststar.FEATURES.register(key,()->new Shore(key));
        }
    }

    CoastalFlora(String key) {
        super(key.equals(FELT) ? Properties.ofFullCopy(Blocks.DIRT).noOcclusion().strength(.25f)
                : Properties.ofFullCopy(Blocks.FERN).offsetType(OffsetType.NONE));
        shrub=key.equals(SHRUB);
        felt=key.equals(FELT);
    }
    @Override public boolean isValidBonemealTarget(LevelReader w,BlockPos p,BlockState s) { return felt; }
    @Override public boolean isBonemealSuccess(Level w,net.minecraft.util.RandomSource random,BlockPos p,BlockState s) { return felt; }
    @Override public void performBonemeal(net.minecraft.server.level.ServerLevel w,net.minecraft.util.RandomSource random,BlockPos p,BlockState s) {
        if (felt) popResource(w,p,new net.minecraft.world.item.ItemStack(Wildlife.get(TUFT)));
    }
    @Override protected com.mojang.serialization.MapCodec<CoastalFlora> codec() { return com.mojang.serialization.MapCodec.unit(this); }
    @Override protected boolean mayPlaceOn(BlockState s,BlockGetter w,BlockPos p) {
        return s.isFaceSturdy(w,p,Direction.UP);
    }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        if (felt) return box(0,0,0,16,13,16);
        return shrub ? box(0,0,0,16,14,16) : box(2,0,2,14,8,14);
    }

    private static boolean habitat(LevelAccessor w,BlockPos p,String key) {
        var soil=p.below();
        var bed=w.getBlockState(soil);
        if (key.equals(BED)) return w.getBlockState(p).is(Blocks.WATER) && w.isWaterAt(p.above());
        if (!w.isEmptyBlock(p)) return false;
        if (key.equals(FELT)) return bed.is(BlockTags.DIRT);
        if (key.equals(SHRUB)) {
            if (!bed.is(BlockTags.DIRT)) return false;
            for (var side:Direction.Plane.HORIZONTAL)
                if (w.getBlockState(soil.relative(side)).is(BlockTags.SAND)) return true;
            return false;
        }
        if (!bed.is(BlockTags.BASE_STONE_OVERWORLD) && !bed.is(Blocks.BASALT) && !bed.is(Blocks.MAGMA_BLOCK)) return false;
        return BlockPos.findClosestMatch(soil,4,2,q->w.getBlockState(q).is(Blocks.LAVA)).isPresent();
    }

    static boolean patch(LevelAccessor w,BlockPos p,String key) {
        if (key.equals(FELT) && w instanceof WorldGenRegion region) return feltPatch(region,p);
        // 在落点附近找边界，每一株都重新判定基底和水位
        var state=Shore.block(key).defaultBlockState();
        boolean placed=false;
        int attempts=key.equals(SHRUB)?4:key.equals(FELT)?2:16;
        for (int i=0;i<attempts;i++) {
            var q=i==0 ? p : p.offset(w.getRandom().nextInt(7)-3,0,w.getRandom().nextInt(7)-3);
            if (!habitat(w,q,key) || !state.canSurvive(w,q)) continue;
            placed|=w.setBlock(q,state,2);
        }
        return placed;
    }

    // 焦岩间的土斑很小，按实际地表从近到远找一簇，仍最多两格
    static boolean feltPatch(WorldGenLevel w,BlockPos p) {
        var biome=Grove.biomeAt(w,p);
        var surface=w instanceof WorldGenRegion?Heightmap.Types.WORLD_SURFACE_WG:Heightmap.Types.WORLD_SURFACE;
        var state=Shore.block(FELT).defaultBlockState();
        BlockPos first=null;
        for (var column:BlockPos.spiralAround(p,6,Direction.EAST,Direction.SOUTH)) {
            if (!w.hasChunkAt(column) || !w.ensureCanWrite(column)) continue;
            var q=w.getHeightmapPos(surface,column);
            if (first!=null && first.distSqr(q)>9 || !habitat(w,q,FELT) || !state.canSurvive(w,q)) continue;
            if (!biome.equals(Grove.biomeAt(w,q)) || !w.setBlock(q,state,2)) continue;
            // 仅在新区块里成功长出的原生菌毡下铺一格菌丝。放置、催生和事后扩散不改土。
            if (w instanceof WorldGenRegion) w.setBlock(q.below(),Blocks.MYCELIUM.defaultBlockState(),2);
            if (first!=null) return true;
            first=q;
        }
        return first!=null;
    }

    private static final class Meadow extends SeagrassBlock {
        Meadow() { super(Properties.ofFullCopy(Blocks.SEAGRASS).offsetType(OffsetType.NONE)); }
        @Override public boolean isValidBonemealTarget(LevelReader w,BlockPos p,BlockState s) { return false; }
    }
}
