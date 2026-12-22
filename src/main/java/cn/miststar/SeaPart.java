package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;

class SeaPart extends Block implements SimpleWaterloggedBlock {
    private static final BooleanProperty WET = BlockStateProperties.WATERLOGGED;
    private static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final VoxelShape SAC = box(2, 0, 2, 14, 15, 14);
    private static final VoxelShape ARM = box(2, 2, 2, 14, 16, 14);

    SeaPart(Properties properties) {
        super(properties.noOcclusion());
        registerDefaultState(defaultBlockState().setValue(WET, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(WET);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var fluid = context.getLevel().getFluidState(context.getClickedPos());
        return defaultBlockState().setValue(WET, fluid.getType() == Fluids.WATER);
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(WET) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbor, LevelAccessor level,
                                     BlockPos pos, BlockPos other) {
        if (state.getValue(WET)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        return super.updateShape(state, side, neighbor, level, pos, other);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.hasProperty(FACING) ? ARM : SAC;
    }

    static void breakSac(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        // 使用空工具的原版破坏流程，保留水源并且只结算一次普通掉落
        if (state.is(Miststar.POD.get()) && level.destroyBlock(pos, true)) Pod.burst(level, pos, state);
    }

    private static boolean supported(net.minecraft.world.level.LevelReader level, BlockPos arm, BlockState branch) {
        var trunk = arm.relative(branch.getValue(FACING).getOpposite());
        for (int dy = 0; dy < 5; dy++) {
            var pos = trunk.below(dy);
            var part = level.getBlockState(pos);
            if (!part.is(Miststar.TREE.get())) return dy > 0 && part.isFaceSturdy(level, pos, Direction.UP);
            if (part.getValue(SeaLog.SECTION) == SeaLog.Section.ROOT) return true;
        }
        return false;
    }

    static boolean regrow(ServerLevel level, BlockPos pos, BlockState state) {
        if (!state.getValue(WET)) return false;
        if (!supported(level, pos, state)) return false;
        var top = level.getBlockState(pos.above());
        if (!top.is(Blocks.WATER) || !top.getFluidState().isSource()) return false;
        return level.setBlockAndUpdate(pos.above(), Miststar.POD.get().defaultBlockState());
    }

    static final class Branch extends SeaPart {
        Branch() { super(Properties.of().strength(1.0F).sound(SoundType.WOOD).randomTicks()); }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(FACING);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            var state=super.getStateForPlacement(context);
            Direction unique=null;
            for (var out:Direction.Plane.HORIZONTAL) {
                if (!supported(context.getLevel(),context.getClickedPos(),state.setValue(FACING,out))) continue;
                if (unique!=null) return state.setValue(FACING,context.getHorizontalDirection().getOpposite());
                unique=out;
            }
            return state.setValue(FACING,unique==null?context.getHorizontalDirection().getOpposite():unique);
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
            super.onRemove(state, level, pos, next, moving);
            if (level instanceof ServerLevel server && !next.is(this)) breakSac(server, pos.above());
        }

        @Override
        protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (state.getValue(WET) && random.nextBoolean() && supported(level, pos, state))
                Flamefish.gather(level, pos, false);
            if (random.nextInt(16) == 0) regrow(level, pos, state);
        }
    }

    static final class Pod extends SeaPart implements EntityBlock {
        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new SilkAnchor(pos, state); }

        Pod() { super(Properties.of().strength(0.35F).sound(SoundType.WET_GRASS)); }

        @Override
        public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state, BlockEntity entity, ItemStack tool) {
            super.playerDestroy(level, player, pos, state, entity, tool);
            if (!(level instanceof ServerLevel server)) return;
            // 精准采集保留完整囊体，普通破裂时逸出墨绿色液滴
            var silk = level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.SILK_TOUCH);
            if (EnchantmentHelper.getItemEnchantmentLevel(silk, tool) > 0) return;
            burst(server, pos, state);
        }

        private static void burst(ServerLevel server, BlockPos pos, BlockState state) {
            if (state.getValue(WET)) Flamefish.alert(server, pos);
            var drops = new DustParticleOptions(new Vector3f(0.08F, 0.36F, 0.16F), 1.2F);
            server.sendParticles(drops, pos.getX()+0.5, pos.getY()+0.5, pos.getZ()+0.5, 16, 0.26, 0.22, 0.26, 0.015);
            if (state.getValue(WET)) {
                server.sendParticles(ParticleTypes.BUBBLE, pos.getX()+0.5, pos.getY()+0.5, pos.getZ()+0.5, 8, 0.2, 0.2, 0.2, 0.04);
                server.playSound(null, pos, SoundEvents.DOLPHIN_AMBIENT_WATER, SoundSource.BLOCKS, 0.6F, 1.6F);
            }
        }
    }
}
