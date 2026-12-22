package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.levelgen.Heightmap;

final class AbyssBed {
    private AbyssBed() {}

    // 只筛露天极深海床，洞内水域与上层海水不受影响
    static boolean poor(LevelReader level,BlockPos water) {
        int y=water.getY();
        if (y>=12 || !level.getBiome(water).is(DrapeWorm.ABYSS)) return false;
        var map=level instanceof net.minecraft.world.level.WorldGenLevel
                ?Heightmap.Types.OCEAN_FLOOR_WG:Heightmap.Types.OCEAN_FLOOR;
        return level.getHeight(map,water.getX(),water.getZ())==y;
    }
}
