package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacementType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;

final class Habitat {
    static final ResourceLocation NORTH=ResourceLocation.parse("miststar:northern_plains");
    private static final ResourceLocation SOUTH=ResourceLocation.parse("miststar:prairie");
    static final ResourceLocation GROVE=ResourceLocation.parse("miststar:gulong_rainforest");
    static final ResourceLocation BARRENS=ResourceLocation.parse("miststar:tianhuang_barrens");
    static final ResourceLocation VALLEY=ResourceLocation.parse("miststar:tianming_valley");
    static boolean grassland(Holder<Biome> biome) { return biome.is(NORTH) || biome.is(SOUTH); }

    // 群生时按每个实际脚位核对当地生成表，避免在林缘、雪线或南北交界落到表外
    static boolean listed(EntityType<?> type,LevelAccessor w,MobSpawnType reason,BlockPos p) {
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        for (var row:w.getBiome(p).value().getMobSettings().getMobs(type.getCategory()).unwrap())
            if (row.type==type) return true;
        return false;
    }
    static boolean herd(EntityType<? extends Animal> type,LevelAccessor w,MobSpawnType reason,BlockPos p,net.minecraft.util.RandomSource random) {
        if (!listed(type,w,reason,p)) return false;
        if (Animal.checkAnimalSpawnRules(type,w,reason,p,random)) return true;
        return (MobSpawnType.ignoresLightRequirements(reason) || w.getRawBrightness(p,0)>8)
                && herdGround(type,w,p);
    }

    private static boolean herdGround(EntityType<?> type,LevelReader w,BlockPos p) {
        if (type==Wildlife.LEAF.get()) {
            var floor=w.getBlockState(p.below());
            return w.getBiome(p).is(GROVE) && (floor.is(Blocks.PODZOL) || floor.is(Blocks.DIRT));
        }
        return (type==Wildlife.SUN.get() || type==Wildlife.VOLT.get() || type==Wildlife.DEER.get())
                && barrensGround(w,p);
    }

    // 非草地的原版寻路评分在树荫下也可能为负，二次检查沿用当地底材和亮度门槛
    static boolean localHerd(Animal animal,LevelAccessor w,MobSpawnType reason) {
        var p=animal.blockPosition();
        return (reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION)
                && w.getMaxLocalRawBrightness(p)>8 && herdGround(animal.getType(),w,p);
    }

    // 天荒的兽群沿露天砂土和沙砾地活动，岩窟和其他群系不因地表相同而放开
    static boolean barrensGround(LevelReader w,BlockPos p) {
        var floor=w.getBlockState(p.below());
        return (floor.is(Blocks.COARSE_DIRT) || floor.is(Blocks.SAND) || floor.is(Blocks.GRAVEL))
                && w.getBiome(p).is(BARRENS) && w.canSeeSky(p);
    }

    static boolean valleyLedge(LevelReader w,BlockPos p) {
        var floor=w.getBlockState(p.below());
        return (floor.is(Blocks.CALCITE) || floor.is(Blocks.TUFF)
                || floor.is(Blocks.DEEPSLATE) || floor.is(Blocks.SMOOTH_BASALT))
                && w.getBiome(p).is(VALLEY) && w.canSeeSky(p);
    }

    // 从脚位向上量水深，水面须露天，不能把深海水柱中的任意一格当成潮滩
    static boolean tidalSand(LevelReader w,BlockPos p) {
        if (!w.isWaterAt(p) || !w.getBlockState(p.below()).is(BlockTags.SAND)) return false;
        for (int depth=1;depth<=3;depth++) {
            var top=p.above(depth);
            if (!w.isWaterAt(top)) return w.isEmptyBlock(top) && w.canSeeSky(top);
        }
        return false;
    }

    static final SpawnPlacementType TIDAL_SHORE=(w,p,type)->{
        if (!w.getBiome(p).is(DrakeNook.ISLES)) return false;
        if (!w.isWaterAt(p)) return SpawnPlacementTypes.ON_GROUND.isSpawnPositionOk(w,p,type);
        return SpawnPlacementTypes.IN_WATER.isSpawnPositionOk(w,p,type) && tidalSand(w,p)
                && w.getBlockState(p.below()).isValidSpawn(w,p.below(),type);
    };
    private static net.minecraft.tags.TagKey<net.minecraft.world.level.biome.Biome> tag(String name) {
        return net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BIOME,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("miststar",name));
    }
    static final net.minecraft.tags.TagKey<net.minecraft.world.level.biome.Biome> IS_OCEAN=tag("is_ocean"),
            IS_DEEP_OCEAN=tag("is_deep_ocean"), IS_BEACH=tag("is_beach");
    static WildSound detect(Level level, BlockPos pos, boolean submerged) {
        int matches = 0;
        boolean water = false;
        var biome = level.getBiome(pos);
        boolean coast = (biome.is(BiomeTags.IS_BEACH) || biome.is(Habitat.IS_BEACH)) || (biome.is(BiomeTags.IS_OCEAN) || biome.is(Habitat.IS_OCEAN));
        for (var p : BlockPos.betweenClosed(pos.offset(-6,-4,-6),pos.offset(6,8,6))) {
            if (!level.hasChunkAt(p)) continue;
            var block = level.getBlockState(p);
            if (submerged) {
                if (block.is(Miststar.POD.get()) || block.is(Miststar.TREE.get()) && ++matches >= 3)
                    return WildSound.GROVE;
            } else {
                if (block.is(Miststar.STRIPE_LEAVES.get()) && ++matches >= 8) return WildSound.CANOPY;
                if (coast && block.is(net.minecraft.world.level.block.Blocks.WATER)) water = true;
            }
        }
        if (submerged || !level.canSeeSky(pos.above())) return null;
        if (water) return WildSound.SHORE;
        if (level.isNight() && !level.isRaining() && (biome.is(Biomes.PLAINS)
                || grassland(biome)
                || biome.is(Biomes.SUNFLOWER_PLAINS) || biome.is(Biomes.MEADOW)
                || biome.is(BiomeTags.IS_SAVANNA))) return WildSound.MEADOW;
        return null;
    }
}
