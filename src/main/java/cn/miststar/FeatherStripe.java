package cn.miststar;

import java.util.*;
import java.util.function.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer;
import net.minecraft.world.level.material.*;

// 仅羽毛使用。让原版枝干和树冠生成器在空场地上排布，最后只写入真实树形。
final class FeatherStripe implements LevelReader, LevelSimulatedReader, FoliagePlacer.FoliageSetter {
    private final ServerLevel world;
    FeatherStripe(ServerLevel world) { this.world=world; }
    public BlockState getBlockState(BlockPos p) { return parts.getOrDefault(p,Blocks.AIR.defaultBlockState()); }
    public FluidState getFluidState(BlockPos p) { return getBlockState(p).getFluidState(); }
    public BlockEntity getBlockEntity(BlockPos p) { return null; }
    public ChunkAccess getChunk(int x,int z,ChunkStatus status,boolean force) { return world.getChunk(x,z,status,force); }
    public boolean hasChunk(int x,int z) { return world.hasChunk(x,z); }
    public int getHeight(Heightmap.Types type,int x,int z) { return world.getHeight(type,x,z); }
    public int getSkyDarken() { return world.getSkyDarken(); }
    public BiomeManager getBiomeManager() { return world.getBiomeManager(); }
    public net.minecraft.core.Holder<Biome> getUncachedNoiseBiome(int x,int y,int z) { return world.getUncachedNoiseBiome(x,y,z); }
    public boolean isClientSide() { return false; }
    public int getSeaLevel() { return world.getSeaLevel(); }
    public net.minecraft.world.level.dimension.DimensionType dimensionType() { return world.dimensionType(); }
    public net.minecraft.core.RegistryAccess registryAccess() { return world.registryAccess(); }
    public net.minecraft.world.flag.FeatureFlagSet enabledFeatures() { return world.enabledFeatures(); }
    public net.minecraft.world.level.border.WorldBorder getWorldBorder() { return world.getWorldBorder(); }
    public List<VoxelShape> getEntityCollisions(net.minecraft.world.entity.Entity e,AABB box) { return List.of(); }
    public net.minecraft.world.level.lighting.LevelLightEngine getLightEngine() { return world.getLightEngine(); }
    public float getShade(net.minecraft.core.Direction d,boolean shade) { return world.getShade(d,shade); }

    private final Map<BlockPos,BlockState> parts=new LinkedHashMap<>();
    public boolean isStateAtPosition(BlockPos p,Predicate<BlockState> test) {
        return test.test(parts.getOrDefault(p,Blocks.AIR.defaultBlockState()));
    }
    public boolean isFluidAtPosition(BlockPos p,Predicate<FluidState> test) {
        return test.test(Fluids.EMPTY.defaultFluidState());
    }
    public <T extends BlockEntity> Optional<T> getBlockEntity(BlockPos p,BlockEntityType<T> type) { return Optional.empty(); }
    public BlockPos getHeightmapPos(Heightmap.Types type,BlockPos p) { return p; }
    public void set(BlockPos p,BlockState state) { parts.put(p.immutable(),state); }
    public boolean isSet(BlockPos p) { return parts.containsKey(p); }

    void plan(BlockPos root,BiConsumer<BlockPos,BlockState> put) {
        var w=world;
        parts.put(root.below(),w.getBlockState(root.below()));
        var cfg=(TreeConfiguration)w.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.CONFIGURED_FEATURE)
                .getOrThrow(Miststar.STRIPE_TREE).config();
        var rng=w.random;
        int height=cfg.trunkPlacer.getTreeHeight(rng);
        int depth=cfg.foliagePlacer.foliageHeight(rng,height,cfg);
        int radius=cfg.foliagePlacer.foliageRadius(rng,height-depth);
        var tips=cfg.trunkPlacer.placeTrunk(this,this::set,rng,height,root,cfg);
        for (var tip:tips) cfg.foliagePlacer.createFoliage(this,this,rng,cfg,height,tip,depth,radius);
        var tree=new Crown(Miststar.STRIPE_LOG.get().defaultBlockState(),Miststar.STRIPE_LEAVES.get().defaultBlockState());
        parts.forEach((q,s)->{
            if (s.is(Miststar.STRIPE_LOG.get())) tree.special(q,s);
            else if (s.is(Miststar.STRIPE_LEAVES.get())) tree.foliage(q);
        });
        tree.send(put);
    }
}
