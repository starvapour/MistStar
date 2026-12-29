package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;

final class IndigoFarmland extends FarmBlock {
    static final String ID="indigo_farmland";

    IndigoFarmland() { super(Properties.ofFullCopy(Blocks.FARMLAND)); }

    @Override public ItemStack getCloneItemStack(LevelReader level,BlockPos pos,BlockState state) {
        return new ItemStack(Shore.block("indigo_mat_soil"));
    }

    @Override protected void randomTick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
        var above=pos.above();
        if (PlanetEcology.nativeWorld(level) && LocalWeather.wet(level,above)) {
            if (state.getValue(MOISTURE)<MAX_MOISTURE)
                level.setBlock(pos,state.setValue(MOISTURE,MAX_MOISTURE),UPDATE_CLIENTS);
        } else super.randomTick(state,level,pos,random);

        // 水分更新后只催长正上方的作物，光照和成熟条件仍由植株判断
        var soil=level.getBlockState(pos);
        if (!soil.is(this) || soil.getValue(MOISTURE)==0) return;
        var crop=level.getBlockState(above);
        if (crop.is(BlockTags.CROPS) && crop.isRandomlyTicking()) crop.randomTick(level,above,random);
    }

    static void spent(ServerLevel level,BlockPos soilPos) {
        var soil=level.getBlockState(soilPos);
        if (soil.getBlock() instanceof IndigoFarmland && level.random.nextInt(8)==0)
            turnToDirt(null,soil,level,soilPos);
    }
}
