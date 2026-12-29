package cn.miststar;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.ItemAbilities;

final class FieldMushrooms {
    static final String BED = "bubblecap_bed", GIANT = "giant_bubblecap";

    static void register(IEventBus bus) {
        Shore.parts.put(BED, Miststar.BLOCKS.register(BED, Bed::new));
        Shore.parts.put(GIANT, Miststar.BLOCKS.register(GIANT, Giant::new));
        Wildlife.item(GIANT, () -> new BlockItem(Shore.block(GIANT), new Item.Properties()));
    }

    static final class Bed extends NativeCrops.FieldCrop {
        Bed() { super(Bubblecap.FOOD); }

        private static boolean damp(LevelReader level, BlockPos pos) {
            var soil = level.getBlockState(pos.below());
            return soil.getBlock() instanceof FarmBlock && soil.getValue(FarmBlock.MOISTURE) > 0;
        }

        @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
            return damp(context.getLevel(), context.getClickedPos()) ? super.getStateForPlacement(context) : null;
        }

        // 菌床耐阴，失水停长，踩回泥土才失去支撑
        @Override protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            return level.getBlockState(pos.below()).getBlock() instanceof FarmBlock;
        }

        @Override protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (isMaxAge(state) || !level.isAreaLoaded(pos, 1) || !damp(level, pos)) return;
            int interval = (int)(25 / getGrowthSpeed(state, level, pos)) + 1;
            if (CommonHooks.canCropGrow(level, pos, state, random.nextInt(interval) == 0)) {
                advance(level, pos, state, getAge(state) + 1, random);
                CommonHooks.fireCropGrowPost(level, pos, state);
            }
        }

        @Override public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state) {
            return !isMaxAge(state) && damp(level, pos);
        }

        @Override public void growCrops(Level level, BlockPos pos, BlockState state) {
            if (level instanceof ServerLevel server && isValidBonemealTarget(level, pos, state))
                advance(server, pos, state, getAge(state) + getBonemealAgeIncrease(level), level.random);
        }

        // 最后一次生长只判定一次，若顶上被占用就照常成熟
        void advance(ServerLevel level, BlockPos pos, BlockState state, int age, RandomSource random) {
            if (level.getBlockState(pos) != state || isMaxAge(state)) return;
            var soil = pos.below();
            if (age >= getMaxAge() && level.getBlockState(soil).getBlock() instanceof IndigoFarmland
                    && !level.isOutsideBuildHeight(pos.above()) && level.isEmptyBlock(pos.above()) && random.nextInt(32) == 0) {
                DoublePlantBlock.placeAt(level, Shore.block(GIANT).defaultBlockState(), pos, UPDATE_ALL);
                // 巨大株替代原菌床，移栽后再剪取不重复消耗肥力
                IndigoFarmland.spent(level, soil);
            } else level.setBlock(pos, getStateForAge(Math.min(age, getMaxAge())), UPDATE_CLIENTS);
        }

        @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!isMaxAge(state) || !player.getMainHandItem().isEmpty() || level.getBlockState(pos) != state)
                return InteractionResult.PASS;
            if (!player.mayBuild() || player.isSpectator() || !level.mayInteract(player, pos)) return InteractionResult.FAIL;
            if (level instanceof ServerLevel server && level.setBlock(pos, getStateForAge(1), UPDATE_CLIENTS)) {
                player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(Bubblecap.FOOD), 2));
                level.playSound(null, pos, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, SoundSource.BLOCKS, .65f, .85f);
                IndigoFarmland.spent(server, pos.below());
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }

    static final class Giant extends DoublePlantBlock {
        private static final VoxelShape BASE = box(1, 0, 1, 15, 16, 15);
        private static final VoxelShape CAP = box(0, 0, 0, 16, 13, 16);

        Giant() {
            super(Properties.of().instabreak().noCollission().noOcclusion().sound(SoundType.FUNGUS)
                    .pushReaction(PushReaction.DESTROY));
        }

        @Override public MapCodec<? extends DoublePlantBlock> codec() { return MapCodec.unit(this); }

        @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return state.getValue(HALF) == DoubleBlockHalf.UPPER ? CAP : BASE;
        }

        @Override protected boolean mayPlaceOn(BlockState soil, BlockGetter level, BlockPos pos) {
            return soil.getBlock() instanceof FarmBlock || soil.isFaceSturdy(level, pos, Direction.UP);
        }

        @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
            var level = context.getLevel();
            var pos = context.getClickedPos();
            var player = context.getPlayer();
            if (!level.getFluidState(pos).isEmpty() || !level.isEmptyBlock(pos.above())
                    || player != null && !level.mayInteract(player, pos.above())) return null;
            return super.getStateForPlacement(context);
        }

        // 主手剪刀右键与正常破坏走同一条双格掉落路径
        @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                                           Player player, InteractionHand hand, BlockHitResult hit) {
            if (hand != InteractionHand.MAIN_HAND || !stack.canPerformAction(ItemAbilities.SHEARS_DIG))
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if (!player.mayBuild() || player.isSpectator() || !level.mayInteract(player, pos) || level.getBlockState(pos) != state)
                return ItemInteractionResult.FAIL;
            if (player instanceof ServerPlayer server && !server.gameMode.destroyBlock(pos)) return ItemInteractionResult.FAIL;
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
    }
}
