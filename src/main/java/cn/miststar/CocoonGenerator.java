package cn.miststar;

import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.*;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.StructureSet;

// 全局坐标决定唯一海岸，无需跨区块写入，也不会在远处重复生成岛屿
final class CocoonGenerator extends ChunkGenerator {
    static final MapCodec<CocoonGenerator> CODEC=Biome.CODEC.fieldOf("biome").xmap(CocoonGenerator::new,g->g.biome);
    private final Holder<Biome> biome;
    CocoonGenerator(Holder<Biome> biome) {
        super(new FixedBiomeSource(biome));
        this.biome=biome;
    }
    @Override protected MapCodec<? extends ChunkGenerator> codec() { return CODEC; }
    @Override public int getMinY() { return 0; }
    @Override public int getGenDepth() { return 256; }
    @Override public int getSeaLevel() { return 64; }
    @Override public int getSpawnHeight(LevelHeightAccessor w) { return 67; }
    @Override public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> registry,RandomState random,long seed) {
        return ChunkGeneratorStructureState.createForFlat(random,seed,biomeSource,java.util.stream.Stream.empty());
    }
    @Override public CompletableFuture<ChunkAccess> fillFromNoise(Blender b,RandomState random,StructureManager structures,ChunkAccess chunk) {
        var floor=chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        var top=chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        var p=new BlockPos.MutableBlockPos();
        for (int x=0;x<16;x++) for (int z=0;z<16;z++) {
            int wx=chunk.getPos().getBlockX(x),wz=chunk.getPos().getBlockZ(z);
            var state=(Cocoon.island(wx,wz)?Cocoon.ROCK.get():Cocoon.LIQUID.get()).defaultBlockState();
            int h=Cocoon.surface(wx,wz);
            for (int y=0;y<h;y++) chunk.setBlockState(p.set(wx,y,wz),state,false);
            top.update(x,h-1,z,state);
            floor.update(x,h-1,z,state);
        }
        return CompletableFuture.completedFuture(chunk);
    }
    @Override public int getBaseHeight(int x,int z,Heightmap.Types type,LevelHeightAccessor w,RandomState random) {
        return Cocoon.island(x,z) || type.isOpaque().test(Cocoon.LIQUID.get().defaultBlockState())?Cocoon.surface(x,z):0;
    }
    @Override public NoiseColumn getBaseColumn(int x,int z,LevelHeightAccessor w,RandomState random) {
        var states=new BlockState[getGenDepth()];
        java.util.Arrays.fill(states,Blocks.AIR.defaultBlockState());
        java.util.Arrays.fill(states,0,Cocoon.surface(x,z),(Cocoon.island(x,z)?Cocoon.ROCK.get():Cocoon.LIQUID.get()).defaultBlockState());
        return new NoiseColumn(0,states);
    }
    @Override public void addDebugScreenInfo(List<String> info,RandomState random,BlockPos p) {}
    @Override public void applyCarvers(WorldGenRegion region,long seed,RandomState random,BiomeManager biome,StructureManager manager,
                                      ChunkAccess chunk,GenerationStep.Carving stage) {}
    @Override public void spawnOriginalMobs(WorldGenRegion region) {}
    @Override public void buildSurface(WorldGenRegion region,StructureManager structures,RandomState random,ChunkAccess chunk) {}
}
