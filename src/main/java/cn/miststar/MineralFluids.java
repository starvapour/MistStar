package cn.miststar;

import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

final class MineralFluids {
    private static final DeferredRegister<FluidType> TYPES=DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES,"miststar");
    private static final DeferredRegister<Fluid> FLUIDS=DeferredRegister.create(Registries.FLUID,"miststar");
    static final MineralFluids OIL=new MineralFluids("crude_oil",MapColor.COLOR_BLACK,870,300,3000,16);
    static final MineralFluids SULFUR=new MineralFluids("molten_sulfur",MapColor.COLOR_YELLOW,1800,415,6500,24);

    final DeferredHolder<FluidType,FluidType> type;
    final DeferredHolder<Block,LiquidBlock> block;
    private final DeferredHolder<Fluid,BaseFlowingFluid.Source> source;
    private final DeferredHolder<Fluid,BaseFlowingFluid.Flowing> flowing;
    private final String bucket;

    private MineralFluids(String id,MapColor color,int density,int temperature,int viscosity,int ticks) {
        type=TYPES.register(id,()->new FluidType(FluidType.Properties.create()
                .density(density).temperature(temperature).viscosity(viscosity)
                .sound(SoundActions.BUCKET_FILL,SoundEvents.BUCKET_FILL_LAVA)
                .sound(SoundActions.BUCKET_EMPTY,SoundEvents.BUCKET_EMPTY_LAVA)));
        source=FLUIDS.register(id,()->new BaseFlowingFluid.Source(properties(ticks)));
        flowing=FLUIDS.register("flowing_"+id,()->new BaseFlowingFluid.Flowing(properties(ticks)));
        block=Miststar.BLOCKS.register(id,()->new LiquidBlock(source.get(),
                BlockBehaviour.Properties.ofFullCopy(Blocks.WATER).mapColor(color)));
        // 使用原版桶类以便 NeoForge 自动提供容器流体能力
        bucket=id+"_bucket";
        Wildlife.item(bucket,()->new BucketItem(source.get(),
                new Item.Properties().craftRemainder(Items.BUCKET).stacksTo(1)));
    }

    private BaseFlowingFluid.Properties properties(int ticks) {
        return new BaseFlowingFluid.Properties(type,source,flowing).block(block).bucket(()->Wildlife.get(bucket))
                .tickRate(ticks).slopeFindDistance(2).levelDecreasePerBlock(2).explosionResistance(100);
    }

    static void register(IEventBus bus) {
        TYPES.register(bus);
        FLUIDS.register(bus);
    }
}
