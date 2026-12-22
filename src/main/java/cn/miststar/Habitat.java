package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biomes;

final class Habitat {
    static final ResourceLocation NORTH=ResourceLocation.parse("miststar:northern_plains");
    private static final ResourceLocation SOUTH=ResourceLocation.parse("miststar:prairie");
    static boolean grassland(Holder<Biome> biome) { return biome.is(NORTH) || biome.is(SOUTH); }

    // 群生时按每个实际脚位核对当地生成表，避免在林缘、雪线或南北交界落到表外
    static boolean listed(EntityType<?> type,LevelAccessor w,MobSpawnType reason,BlockPos p) {
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        for (var row:w.getBiome(p).value().getMobSettings().getMobs(type.getCategory()).unwrap())
            if (row.type==type) return true;
        return false;
    }
    static boolean herd(EntityType<? extends Animal> type,LevelAccessor w,MobSpawnType reason,BlockPos p,net.minecraft.util.RandomSource random) {
        return Animal.checkAnimalSpawnRules(type,w,reason,p,random) && listed(type,w,reason,p);
    }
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
