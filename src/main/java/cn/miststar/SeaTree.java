package cn.miststar;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

final class SeaTree extends Feature<NoneFeatureConfiguration> {
    SeaTree() { super(NoneFeatureConfiguration.CODEC); }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        return forest(context.level(), context.origin(), context.random(), null);
    }

    static boolean naturalBed(LevelAccessor level,BlockPos base) {
        var floor=level.getBlockState(base.below());
        return !floor.is(Miststar.BEACON.get()) && !floor.is(Blocks.COBBLESTONE_WALL) && !floor.is(Miststar.TREE.get());
    }

    static boolean deepWater(LevelAccessor level,BlockPos root) {
        for (int i=0;i<=10;i++) {
            var water=level.getFluidState(root.above(i));
            if (!water.is(net.minecraft.tags.FluidTags.WATER) || !water.isSource()) return false;
        }
        return true;
    }

    static boolean forest(LevelAccessor level, BlockPos origin, RandomSource random, ServerPlayer player) {
        Map<BlockPos, BlockState> grove = new LinkedHashMap<>();
        // 先规划整片林，邻树按各自海床高度落根，空间不足时不留下孤树
        var sites = GroveLayout.plan(random::nextInt, (x,z) -> {
            var column = origin.offset(x,0,z);
            for (int dy = 3; dy >= -3; dy--) {
                var base = column.above(dy);
                if (!level.getBlockState(base).is(Blocks.WATER)) continue;
                if (player == null && (AbyssBed.poor(level,base) || !naturalBed(level,base) || !(level.getBiome(base).is(BiomeTags.IS_DEEP_OCEAN) || level.getBiome(base).is(Habitat.IS_DEEP_OCEAN)) || !deepWater(level,base))) continue;
                if (plan(level, base, random.nextBoolean(), player, grove)) return true;
            }
            return false;
        });
        if (sites.isEmpty()) return false;
        var first = grove.keySet().iterator().next();
        marker(level, first, grove, player);
        grove.forEach((pos, state) -> level.setBlock(pos, state, 3));
        // 世界生成线程只写入计划刻，实体创建留给服务端区块开始运转之后
        level.scheduleTick(first, Miststar.TREE.get(), 20);
        return true;
    }

    private static void marker(LevelAccessor level, BlockPos first, Map<BlockPos, BlockState> grove, ServerPlayer player) {
        var pillar = Blocks.COBBLESTONE_WALL.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true);
        // 选树旁空地，七个位置全部可用才放置整座路标
        for (int radius = 3; radius <= 5; radius++) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                for (int dy = 1; dy >= -2; dy--) {
                    var base = first.relative(side, radius).above(dy);
                    if (!level.getBlockState(base.below()).isFaceSturdy(level, base.below(), Direction.UP)) continue;
                    var top = base.above(2);
                    Map<BlockPos, BlockState> parts = new LinkedHashMap<>();
                    parts.put(base, pillar);
                    parts.put(base.above(), pillar);
                    parts.put(top, Miststar.BEACON.get().defaultBlockState());
                    for (Direction face : Direction.Plane.HORIZONTAL) {
                        parts.put(top.relative(face), Miststar.TORCH.get().defaultBlockState()
                                .setValue(GlowTorch.SUPPORT, face.getOpposite())
                                .setValue(BlockStateProperties.WATERLOGGED, true));
                    }
                    boolean clear = true;
                    for (var pos : parts.keySet()) {
                        var state = level.getBlockState(pos);
                        if (grove.containsKey(pos) || !state.is(Blocks.WATER) || !state.getFluidState().isSource()
                                || player != null && !player.serverLevel().mayInteract(player, pos)) {
                            clear = false;
                            break;
                        }
                    }
                    if (clear) {
                        grove.putAll(parts);
                        return;
                    }
                }
            }
        }
    }

    static boolean grow(LevelAccessor level, BlockPos base, boolean eastHigh, ServerPlayer player) {
        Map<BlockPos, BlockState> tree = new LinkedHashMap<>();
        if (!plan(level, base, eastHigh, player, tree)) return false;
        tree.forEach((pos, state) -> level.setBlock(pos, state, 3));
        return true;
    }

    static boolean fits(net.minecraft.world.level.LevelReader level,BlockPos base) {
        return plan(level,base,true,null,null) || plan(level,base,false,null,null);
    }

    private static boolean plan(net.minecraft.world.level.LevelReader level, BlockPos base, boolean eastHigh, ServerPlayer player,
                                Map<BlockPos, BlockState> result) {
        if (!level.getBlockState(base.below()).isFaceSturdy(level, base.below(), Direction.UP)) return false;
        Map<BlockPos, BlockState> parts = new LinkedHashMap<>();
        // 高低两对枝条交错伸出，每个枝端独立承载一枚丝囊
        var log = Miststar.TREE.get().defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true);
        for (int y = 0; y < 5; y++) {
            var section = switch (y) {
                case 0 -> SeaLog.Section.ROOT;
                case 4 -> SeaLog.Section.CROWN;
                default -> SeaLog.Section.STEM;
            };
            parts.put(base.above(y), log.setValue(SeaLog.SECTION, section));
        }
        for (Direction side : Direction.Plane.HORIZONTAL) {
            int height = (side.getAxis() == Direction.Axis.X) == eastHigh ? 3 : 2;
            BlockPos arm = base.above(height).relative(side);
            parts.put(arm, Miststar.BRANCH.get().defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, side));
            parts.put(arm.above(), Miststar.POD.get().defaultBlockState());
        }

        // 写入前检查所有位置，避免覆盖建筑或只留下半棵树
        for (BlockPos pos : parts.keySet()) {
            if (player != null) {
                if (level.isOutsideBuildHeight(pos) || !level.hasChunkAt(pos) || !player.serverLevel().mayInteract(player,pos)) return false;
                if (!pos.equals(base)) continue;
            }
            BlockState old = level.getBlockState(pos);
            if (pos.equals(base) && old.is(Miststar.SAPLING.get()) && old.getValue(BlockStateProperties.WATERLOGGED)) continue;
            if (!old.is(Blocks.WATER) || !old.getFluidState().isSource()) return false;
        }
        if (result!=null) result.putAll(parts);
        return true;
    }

    static boolean restore(ServerPlayer player, BlockPos hit) {
        var level = player.serverLevel();
        var state = level.getBlockState(hit);
        if (state.is(Miststar.POD.get())) hit = hit.below();
        var branch = level.getBlockState(hit);
        if (branch.is(Miststar.BRANCH.get())) {
            hit = hit.relative(branch.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite());
        }
        if (!level.getBlockState(hit).is(Miststar.TREE.get())) return false;
        boolean restored = false;
        for (int y = -4; y <= 4; y++) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                var arm = hit.above(y).relative(side);
                var candidate = level.getBlockState(arm);
                if (candidate.is(Miststar.BRANCH.get()) && candidate.getValue(BlockStateProperties.HORIZONTAL_FACING) == side
                        && level.mayInteract(player, arm.above())) {
                    restored |= SeaPart.regrow(level, arm, candidate);
                }
            }
        }
        return restored;
    }
}
