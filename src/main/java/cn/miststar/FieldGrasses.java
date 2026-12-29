package cn.miststar;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_3;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED;

final class FieldGrasses {
    private static final BooleanProperty FRESH = BooleanProperty.create("fresh");

    private enum Kind {
        LINE("line_leaf_grass", "line_leaf_grass"),
        DUNE("dune_pattern_grass", "dune_pattern_grass_specimen"),
        RESIN("resin_grass", "resin_grass_harvest");

        final String crop, seeds, tall, harvest;

        Kind(String name, String harvest) {
            crop = name + "_crop";
            seeds = name + "_seeds";
            tall = "tall_" + name;
            this.harvest = harvest;
        }

        boolean supported(BlockState bed, BlockGetter level, BlockPos pos, boolean transplant) {
            return switch (this) {
                case LINE -> bed.getBlock() instanceof FarmBlock || transplant && bed.is(BlockTags.DIRT);
                case DUNE -> bed.is(BlockTags.SAND) || bed.is(Blocks.BASALT) || bed.is(Blocks.SMOOTH_BASALT);
                case RESIN -> bed.isFaceSturdy(level, pos, Direction.UP) && !bed.is(Blocks.MAGMA_BLOCK);
            };
        }

        boolean baseClear(LevelReader level, BlockPos pos) {
            return this == RESIN ? waterSource(level, pos) : level.getFluidState(pos).isEmpty();
        }

        boolean topClear(LevelReader level, BlockPos pos) {
            var above = pos.above();
            return !level.isOutsideBuildHeight(above)
                    && (level.isEmptyBlock(above) || this == RESIN && waterSource(level, above));
        }

        private static boolean waterSource(LevelReader level, BlockPos pos) {
            var block = level.getBlockState(pos);
            return block.is(Blocks.WATER) && block.getFluidState().isSource();
        }

        // 沙纹草的蓝淀土埋在旱畦之下，耗肥时保留上层沙土
        BlockPos soil(BlockPos base) {
            return this == DUNE ? base.below(2) : base.below();
        }

        boolean fertile(ServerLevel level, BlockPos base) {
            var soil = level.getBlockState(soil(base));
            return this == LINE ? soil.getBlock() instanceof IndigoFarmland : soil.is(Shore.block("indigo_mat_soil"));
        }

        void spent(ServerLevel level, BlockPos base) {
            if (this == LINE) IndigoFarmland.spent(level, soil(base));
            else if (fertile(level, base) && level.random.nextInt(8) == 0)
                level.setBlockAndUpdate(soil(base), Blocks.DIRT.defaultBlockState());
        }
    }

    static void register(IEventBus bus) {
        for (var kind : Kind.values()) {
            Shore.parts.put(kind.crop, Miststar.BLOCKS.register(kind.crop,
                    () -> kind == Kind.RESIN ? new WaterCrop() : new Crop(kind)));
            Shore.parts.put(kind.tall, Miststar.BLOCKS.register(kind.tall,
                    () -> kind == Kind.RESIN ? new WaterTall() : new Tall(kind)));
            Wildlife.item(kind.seeds, () -> new ItemNameBlockItem(Shore.block(kind.crop), new Item.Properties()));
            Wildlife.item(kind.tall, () -> new BlockItem(Shore.block(kind.tall), new Item.Properties()));
        }
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, FieldGrasses::harvest);
    }

    private static void harvest(BlockDropsEvent event) {
        var state = event.getState();
        var level = event.getLevel();
        var pos = event.getPos();
        if (state.getBlock() instanceof Crop crop && state.getValue(AGE_3) == 3
                && level.getBlockState(pos) != state && !event.getDrops().isEmpty()) {
            crop.kind.spent(level, pos);
        } else if (state.getBlock() instanceof Tall tall && state.getValue(FRESH)
                && event.getDrops().stream().anyMatch(drop -> drop.getItem().is(tall.asItem()))) {
            // 双格植物只在剪下完整植株的那一半结算，移栽不带 fresh
            tall.kind.spent(level, state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos);
        }
    }

    private static class Crop extends BushBlock implements BonemealableBlock {
        private static final VoxelShape[] SHAPES = {
                box(3, 0, 3, 13, 4, 13), box(2, 0, 2, 14, 8, 14),
                box(1, 0, 1, 15, 12, 15), box(1, 0, 1, 15, 16, 15)
        };
        final Kind kind;

        Crop(Kind kind) {
            super(Properties.ofFullCopy(Blocks.CARROTS));
            this.kind = kind;
            registerDefaultState(defaultBlockState().setValue(AGE_3, 0));
        }

        @Override protected MapCodec<? extends BushBlock> codec() { return MapCodec.unit(this); }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(AGE_3);
        }

        @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPES[state.getValue(AGE_3)];
        }

        @Override protected boolean mayPlaceOn(BlockState bed, BlockGetter level, BlockPos pos) {
            return kind.supported(bed, level, pos, false);
        }

        @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
            return kind.baseClear(context.getLevel(), context.getClickedPos()) ? super.getStateForPlacement(context) : null;
        }

        @Override protected boolean isRandomlyTicking(BlockState state) { return state.getValue(AGE_3) < 3; }

        @Override protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (!isRandomlyTicking(state) || !level.isAreaLoaded(pos, 1) || level.getRawBrightness(pos, 0) < 9) return;
            boolean dry = kind == Kind.LINE && level.getBlockState(pos.below()).getOptionalValue(FarmBlock.MOISTURE).orElse(0) == 0;
            int interval = dry ? 12 : 6;
            if (CommonHooks.canCropGrow(level, pos, state, random.nextInt(interval) == 0)) {
                performBonemeal(level, random, pos, state);
                CommonHooks.fireCropGrowPost(level, pos, state);
            }
        }

        @Override public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state) {
            return isRandomlyTicking(state);
        }

        @Override public boolean isBonemealSuccess(Level level, RandomSource random, BlockPos pos, BlockState state) {
            return true;
        }

        @Override public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState state) {
            if (level.getBlockState(pos) != state || !isRandomlyTicking(state) || !state.canSurvive(level, pos)) return;
            int age = state.getValue(AGE_3) + 1;
            if (age == 3 && kind.fertile(level, pos) && kind.topClear(level, pos) && random.nextInt(64) == 0) {
                DoublePlantBlock.placeAt(level, Shore.block(kind.tall).defaultBlockState().setValue(FRESH, true), pos, UPDATE_ALL);
            } else level.setBlock(pos, state.setValue(AGE_3, age), UPDATE_CLIENTS);
        }

        @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                            Player player, InteractionHand hand, BlockHitResult hit) {
            if (state.getValue(AGE_3) != 3 || !stack.canPerformAction(ItemAbilities.SHEARS_DIG))
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if (!player.mayBuild() || player.isSpectator() || !level.mayInteract(player, pos) || level.getBlockState(pos) != state)
                return ItemInteractionResult.FAIL;
            if (level instanceof ServerLevel server && level.setBlock(pos, state.setValue(AGE_3, 1), UPDATE_CLIENTS)) {
                popResource(level, pos, new ItemStack(Wildlife.get(kind.harvest)));
                kind.spent(server, pos);
                // 田地退化时茬根自行掉种
                if (kind == Kind.LINE && level.getBlockState(pos).is(this))
                    popResource(level, pos, new ItemStack(Wildlife.get(kind.seeds)));
                stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
                level.playSound(null, pos, SoundEvents.SHEEP_SHEAR, SoundSource.BLOCKS, .7f, 1.1f);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    private static final class WaterCrop extends Crop implements LiquidBlockContainer {
        WaterCrop() { super(Kind.RESIN); }

        @Override protected FluidState getFluidState(BlockState state) { return Fluids.WATER.getSource(false); }

        @Override protected BlockState updateShape(BlockState state, Direction side, BlockState other,
                                                   LevelAccessor level, BlockPos pos, BlockPos neighbor) {
            level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
            return super.updateShape(state, side, other, level, pos, neighbor);
        }

        @Override public boolean canPlaceLiquid(Player player, BlockGetter level, BlockPos pos, BlockState state, Fluid fluid) {
            return false;
        }

        @Override public boolean placeLiquid(LevelAccessor level, BlockPos pos, BlockState state, FluidState fluid) {
            return false;
        }
    }

    private static class Tall extends DoublePlantBlock {
        private static final VoxelShape SHAPE = box(1, 0, 1, 15, 16, 15);
        final Kind kind;

        Tall(Kind kind) {
            super(Properties.of().noCollission().instabreak().sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY));
            this.kind = kind;
            registerDefaultState(defaultBlockState().setValue(FRESH, false));
        }

        @Override public MapCodec<? extends DoublePlantBlock> codec() { return MapCodec.unit(this); }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(FRESH);
        }

        @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override protected boolean mayPlaceOn(BlockState bed, BlockGetter level, BlockPos pos) {
            return kind.supported(bed, level, pos, true);
        }

        @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
            var level = context.getLevel();
            var pos = context.getClickedPos();
            if (!kind.baseClear(level, pos) || !kind.topClear(level, pos)
                    || context.getPlayer() != null && !level.mayInteract(context.getPlayer(), pos.above())) return null;
            return super.getStateForPlacement(context);
        }

        @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                            Player player, InteractionHand hand, BlockHitResult hit) {
            if (hand != InteractionHand.MAIN_HAND || !stack.is(Items.SHEARS))
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if (!player.mayBuild() || player.isSpectator() || !level.mayInteract(player, pos) || level.getBlockState(pos) != state)
                return ItemInteractionResult.FAIL;
            if (player instanceof ServerPlayer server && !server.gameMode.destroyBlock(pos)) return ItemInteractionResult.FAIL;
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    private static final class WaterTall extends Tall implements SimpleWaterloggedBlock {
        WaterTall() {
            super(Kind.RESIN);
            registerDefaultState(defaultBlockState().setValue(WATERLOGGED, true));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(WATERLOGGED);
        }

        @Override protected FluidState getFluidState(BlockState state) {
            return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
        }

        @Override protected BlockState updateShape(BlockState state, Direction side, BlockState other,
                                                   LevelAccessor level, BlockPos pos, BlockPos neighbor) {
            if (state.getValue(WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
            return super.updateShape(state, side, other, level, pos, neighbor);
        }

        @Override public ItemStack pickupBlock(Player player, LevelAccessor level, BlockPos pos, BlockState state) {
            if (state.getValue(HALF) == DoubleBlockHalf.LOWER) return ItemStack.EMPTY;
            return SimpleWaterloggedBlock.super.pickupBlock(player, level, pos, state);
        }
    }
}
