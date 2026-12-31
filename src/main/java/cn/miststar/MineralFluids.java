package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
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
    static final DeferredRegister<FluidType> TYPES=DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES,"miststar");
    static final DeferredRegister<Fluid> FLUIDS=DeferredRegister.create(Registries.FLUID,"miststar");
    static final MineralFluids OIL=new MineralFluids("crude_oil",MapColor.COLOR_BLACK,870,3000);
    static final MineralFluids SULFUR=new MineralFluids("sulfur",MapColor.COLOR_YELLOW,1800,6500);

    final DeferredHolder<FluidType,FluidType> type;
    final DeferredHolder<Block,LiquidBlock> block;
    final DeferredHolder<Fluid,BaseFlowingFluid.Source> source;
    private final DeferredHolder<Fluid,BaseFlowingFluid.Flowing> flowing;
    private final String bucket;

    private final boolean hot;

    MineralFluids(String key,MapColor color,int density,int viscosity) {
        this(MaterialPhases.liquidId(key),color,density,viscosity,MaterialPhases.celsius(key,false),MaterialPhases.light(key,false));
    }

    MineralFluids(String id,MapColor color,int density,int viscosity,int celsius,int light) {
        hot=celsius>=700;
        type=TYPES.register(id,()->new FluidType(FluidType.Properties.create()
                .density(density).temperature(celsius+273).lightLevel(light).viscosity(viscosity)
                .canSwim(!hot).canDrown(!hot).canExtinguish(celsius<100).canConvertToSource(false)
                .motionScale(hot?.007:.014).fallDistanceModifier(hot?.5f:0f)
                .sound(SoundActions.BUCKET_FILL,hot?SoundEvents.BUCKET_FILL_LAVA:SoundEvents.BUCKET_FILL)
                .sound(SoundActions.BUCKET_EMPTY,hot?SoundEvents.BUCKET_EMPTY_LAVA:SoundEvents.BUCKET_EMPTY)));
        source=FLUIDS.register(id,()->new BaseFlowingFluid.Source(properties()));
        flowing=FLUIDS.register("flowing_"+id,()->new BaseFlowingFluid.Flowing(properties()));
        block=Miststar.BLOCKS.register(id,()->new LiquidBlock(source.get(),
                BlockBehaviour.Properties.ofFullCopy(Blocks.WATER).mapColor(color).lightLevel(state->light)) {
            @Override protected void entityInside(BlockState state,Level level,BlockPos pos,Entity entity) {
                if (entity.getBoundingBox().minY<pos.getY()+state.getFluidState().getHeight(level,pos))
                    ThermalContact.apply(entity,celsius,false);
            }

            @Override public void animateTick(BlockState state,Level level,BlockPos pos,RandomSource random) {
                animate(state,level,pos,random,hot);
            }
        });
        // 使用原版桶类以便 NeoForge 自动提供容器流体能力
        bucket=id+"_bucket";
        Wildlife.item(bucket,()->new BucketItem(source.get(),
                new Item.Properties().craftRemainder(Items.BUCKET).stacksTo(1)));
    }

    // 交给原版流体执行环境动画，配对源头和流动状态，不引入原版岩浆的随机点火
    static void animate(BlockState state,Level level,BlockPos pos,RandomSource random,boolean hot) {
        var fluid=state.getFluidState();
        var base=hot?Fluids.LAVA:Fluids.WATER;
        var animation=fluid.isSource()?base.defaultFluidState():
                base.getFlowing(fluid.getAmount(),fluid.getValue(net.minecraft.world.level.material.FlowingFluid.FALLING));
        animation.animateTick(level,pos,random);
    }

    private BaseFlowingFluid.Properties properties() {
        return new BaseFlowingFluid.Properties(type,source,flowing).block(block).bucket(()->Wildlife.get(bucket))
                .tickRate(hot?30:5).slopeFindDistance(hot?2:4).levelDecreasePerBlock(hot?2:1).explosionResistance(100);
    }

    static void register(IEventBus bus) {
        MaterialPhases.register(bus);
        TYPES.register(bus);
        FLUIDS.register(bus);
    }
}
