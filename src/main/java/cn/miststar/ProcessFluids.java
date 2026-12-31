package cn.miststar;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;

// 油品沿用原油桶，四种深冷液体由满足温区的储液罐直接取放
final class ProcessFluids {
    private ProcessFluids() {}

    // 源和流动态共用温区判定，避免流动态经过外部流体接口绕过绝热限制
    static class Cryogen extends BaseFlowingFluid {
        final int tint,grade;

        private Cryogen(Properties properties,int tint,int grade) {
            super(properties);
            this.tint=tint;
            this.grade=grade;
        }

        @Override public boolean isSource(FluidState state) { return true; }
        @Override public int getAmount(FluidState state) { return 8; }
    }

    private static final class Stream extends Cryogen {
        Stream(Properties properties,int tint,int grade) {
            super(properties,tint,grade);
            registerDefaultState(getStateDefinition().any().setValue(LEVEL,7));
        }

        @Override protected void createFluidStateDefinition(StateDefinition.Builder<Fluid,FluidState> builder) {
            super.createFluidStateDefinition(builder);
            builder.add(LEVEL);
        }

        @Override public boolean isSource(FluidState state) { return false; }
        @Override public int getAmount(FluidState state) { return state.getValue(LEVEL); }
    }

    private static final class ColdPair {
        final Supplier<FluidType> type;
        final Supplier<Cryogen> source,flowing;
        final Supplier<LiquidBlock> block;

        ColdPair(String id,int kelvin,int density,int tint,int grade,MapColor color) {
            type=MineralFluids.TYPES.register(id,()->new FluidType(FluidType.Properties.create()
                    .temperature(kelvin).density(density).viscosity(160).lightLevel(0)
                    .canSwim(false).canDrown(false).canHydrate(false).canExtinguish(false).canConvertToSource(false)
                    .sound(SoundActions.BUCKET_FILL,SoundEvents.BUCKET_FILL)
                    .sound(SoundActions.BUCKET_EMPTY,SoundEvents.BUCKET_EMPTY)));
            source=MineralFluids.FLUIDS.register(id,()->new Cryogen(properties(),tint,grade));
            flowing=MineralFluids.FLUIDS.register("flowing_"+id,()->new Stream(properties(),tint,grade));
            block=Miststar.BLOCKS.register(id,()->new LiquidBlock(source.get(),
                    BlockBehaviour.Properties.ofFullCopy(Blocks.WATER).mapColor(color).noLootTable()) {
                // 原版先移除源再返回桶，无桶流体必须在移除前拒绝
                @Override public ItemStack pickupBlock(Player player,LevelAccessor level,BlockPos pos,BlockState state) {
                    return ItemStack.EMPTY;
                }

                @Override protected void onPlace(BlockState state,Level level,BlockPos pos,BlockState old,boolean moving) {
                    super.onPlace(state,level,pos,old,moving);
                    // 延后一刻，若放置被取消或流体已消失就不留雪
                    if (level instanceof ServerLevel world && !old.is(this)) world.scheduleTick(pos,this,1);
                }

                @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
                    frost(level,pos,random);
                }

                // 只让方块接收随机刻，流体本身保持关闭，避免同一次抽样执行两遍
                @Override protected boolean isRandomlyTicking(BlockState state) { return true; }

                @Override protected void randomTick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
                    frost(level,pos,random);
                }

                @Override public void animateTick(BlockState state,Level level,BlockPos pos,RandomSource random) {
                    MineralFluids.animate(state,level,pos,random,false);
                }
            });
        }

        private BaseFlowingFluid.Properties properties() {
            return new BaseFlowingFluid.Properties(type,source,flowing).block(block).explosionResistance(100);
        }
    }

    // 以液体为中心，半径两格内共十二列，每次抽查三列，最多生成一层薄雪
    private static void frost(ServerLevel level,BlockPos pos,RandomSource random) {
        if (!level.isAreaLoaded(pos,3)) return;
        var snow=Blocks.SNOW.defaultBlockState();
        int start=random.nextInt(12);
        for (int n=0;n<3;n++) {
            int index=(start+5*n)%12;
            var side=Direction.from2DDataValue(index&3);
            var target=pos.relative(side,index<4?2:1);
            if (index>=8) target=target.relative(side.getClockWise());
            if (!level.getBlockState(target).isAir()) target=target.above();
            else if (level.getBlockState(target.below()).isAir()) target=target.below();
            if (!VaporCloud.open(level,target) || level.getBlockState(target.below()).is(Blocks.SNOW)
                    || !snow.canSurvive(level,target) || level.getBrightness(LightLayer.BLOCK,target)>11) continue;
            if (level.setBlock(target,snow,Block.UPDATE_CLIENTS)) return;
        }
    }

    static final List<String> OILS=List.of("naphtha","fuel_oil");
    static final List<String> COLD=List.of("liquid_nitrogen","liquid_oxygen","liquid_hydrogen","liquid_helium");
    private static final Map<String,Supplier<? extends Fluid>> MEDIA=new HashMap<>();

    static void register(IEventBus bus) {
        // 与矿物流体共用已挂在总线上的注册器
        for (var gas:ReactorGases.ALL) MEDIA.put(gas.id(),gas.source());
        MEDIA.put("naphtha",new MineralFluids("naphtha",MapColor.SAND,720,680,25,0).source);
        MEDIA.put("fuel_oil",new MineralFluids("fuel_oil",MapColor.COLOR_BROWN,950,3600,25,0).source);
        cold("liquid_nitrogen",77,808,0xffb7d5ff,2,MapColor.ICE);
        cold("liquid_oxygen",90,1141,0xff5299e8,2,MapColor.COLOR_LIGHT_BLUE);
        cold("liquid_hydrogen",20,71,0xffebccf7,3,MapColor.COLOR_PINK);
        cold("liquid_helium",4,125,0xffffe4ab,3,MapColor.SAND);
    }

    private static void cold(String id,int kelvin,int density,int tint,int grade,MapColor color) {
        var pair=new ColdPair(id,kelvin,density,tint,grade,color);
        MEDIA.put(id,pair.source);
        MEDIA.put("flowing_"+id,pair.flowing);
    }

    static Fluid get(String id) {
        var known=MEDIA.get(id);
        return known==null?BuiltInRegistries.FLUID.get(Cocoon.id(id)):known.get();
    }

    static int tint(Fluid fluid) {
        if (fluid instanceof Cryogen cold) return cold.tint;
        if (fluid==null || MEDIA.isEmpty()) return 0;
        if (get("naphtha").isSame(fluid)) return 0xfff7d88b;
        return get("fuel_oil").isSame(fluid)?0xff704639:0;
    }

    // 0 常温、1 耐热、2 液氮和液氧、3 液氢和液氦，管线路径按最弱的一节判定
    static int rating(int tier,boolean jacket) {
        return switch (tier) {
            case 0 -> 0;
            case 4 -> jacket?3:2;
            case 5 -> 3;
            default -> 1;
        };
    }

    static boolean accepts(Fluid fluid,int tier,boolean jacket) {
        return !(fluid instanceof Cryogen cold) || rating(tier,jacket)>=cold.grade;
    }

    static Item jacketItem() {
        return new Item(new Item.Properties()) {
            @Override public InteractionResult useOn(UseOnContext context) {
                return context.isSecondaryUseActive()?Conduits.insulateRun(context):InteractionResult.PASS;
            }
            @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
                lines.add(Component.translatable("hint.miststar.jacket_use").withColor(0x96d9ff));
            }
        };
    }

    static Component insulation(int tier,boolean jacket) {
        return Component.translatable("hint.miststar."+(tier==5?"cryogen_all":jacket?"jacket_installed":"jacket_ready")).withColor(0x96d9ff);
    }
}
