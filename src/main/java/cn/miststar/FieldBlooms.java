package cn.miststar;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.CommonHooks;

final class FieldBlooms {
    static final String CROP="cloud_bloom_crop", RAINBOW="rainbow_cloud_bloom";
    static final BooleanProperty CROSSED=BooleanProperty.create("crossed");

    static void register(IEventBus bus) {
        Shore.parts.put(CROP,Miststar.BLOCKS.register(CROP,FlowerCrop::new));
        Shore.parts.put(RAINBOW,Miststar.BLOCKS.register(RAINBOW,Rainbow::new));
        Wildlife.item(RAINBOW,()->new BlockItem(Shore.block(RAINBOW),new Item.Properties()));
    }

    // 播种时只记已经开花的平邻母株，花圃收获顺序不改变同一批苗的亲本
    static BlockState seedling(ServerLevel level,BlockPos pos) {
        int colors=0;
        for (var d:Direction.Plane.HORIZONTAL) {
            var neighbor=pos.relative(d);
            if (!level.hasChunkAt(neighbor)) continue;
            var state=level.getBlockState(neighbor);
            if (state.getBlock() instanceof Shore.Bloom || state.getBlock() instanceof FlowerCrop crop && crop.isMaxAge(state))
                colors|=1<<state.getValue(Shore.Bloom.TONE);
        }
        int count=Integer.bitCount(colors);
        int tone;
        if (count==0) tone=level.random.nextInt(Shore.Bloom.COLORS);
        else {
            for (int skip=level.random.nextInt(count);skip>0;skip--) colors&=colors-1;
            tone=Integer.numberOfTrailingZeros(colors);
        }
        return Shore.block(CROP).defaultBlockState().setValue(Shore.Bloom.TONE,tone).setValue(CROSSED,count>1);
    }

    static final class FlowerCrop extends NativeCrops.FieldCrop {
        FlowerCrop() {
            super(BloomSeed.PARASOL);
            registerDefaultState(defaultBlockState().setValue(CROSSED,false));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(Shore.Bloom.TONE,CROSSED);
        }

        // 生长只推进年龄，保留播种时的花色和混色花圃标记
        @Override protected void randomTick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
            if (isMaxAge(state) || !level.isAreaLoaded(pos,1) || level.getRawBrightness(pos,0)<9) return;
            int interval=(int)(25/getGrowthSpeed(state,level,pos))+1;
            if (CommonHooks.canCropGrow(level,pos,state,random.nextInt(interval)==0)) {
                level.setBlock(pos,state.setValue(AGE,getAge(state)+1),UPDATE_CLIENTS);
                CommonHooks.fireCropGrowPost(level,pos,state);
            }
        }

        @Override public void growCrops(Level level,BlockPos pos,BlockState state) {
            int next=Math.min(getMaxAge(),getAge(state)+getBonemealAgeIncrease(level));
            level.setBlock(pos,state.setValue(AGE,next),UPDATE_CLIENTS);
        }

        @Override protected List<ItemStack> getDrops(BlockState state,LootParams.Builder params) {
            var drops=super.getDrops(state,params);
            int tone=state.getValue(Shore.Bloom.TONE);
            if (tone!=0) for (var item:drops) if (item.is(Shore.block("cloud_bloom_flower").asItem()))
                item.set(DataComponents.CUSTOM_MODEL_DATA,new CustomModelData(tone));
            return drops;
        }
    }

    private static final class Rainbow extends BushBlock {
        Rainbow() { super(Properties.ofFullCopy(Blocks.POPPY).offsetType(OffsetType.NONE)); }
        @Override protected MapCodec<Rainbow> codec() { return MapCodec.unit(this); }
    }
}
