package cn.miststar;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemNameBlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

final class NativeCrops {
    static final String BERRY = "irrigator_violet_berry_crop", VINE = "vinefruit_crop";
    static final String GIANT = "giant_violet_berry", GIANT_VINE = "giant_vinefruit";
    static final String GIANT_CRACKLE = "giant_cracklefruit", GIANT_GOURD = "giant_adhesive_gourd";
    static final String STEM = "adhesive_gourd_stem", MOUND = "adhesive_gourd_mound";
    static final String VINE_SEEDS = "vinefruit_seeds", GOURD_SEEDS = "adhesive_gourd_seeds";
    private static final DeferredRegister<AttachmentType<?>> DATA =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, "miststar");
    private static final Supplier<AttachmentType<CompoundTag>> GROWERS = DATA.register("berry_growers",
            () -> AttachmentType.builder(() -> new CompoundTag()).serialize(CompoundTag.CODEC, tag -> !tag.isEmpty()).build());

    static void register(IEventBus bus) {
        DATA.register(bus);
        Shore.parts.put(BERRY, Miststar.BLOCKS.register(BERRY, BerryCrop::new));
        Shore.parts.put(VINE, Miststar.BLOCKS.register(VINE, () -> new FieldCrop(VINE_SEEDS)));
        Shore.parts.put(STEM, Miststar.BLOCKS.register(STEM, GourdStem::new));
        Shore.parts.put(MOUND, Miststar.BLOCKS.register(MOUND, Mound::new));
        Shore.parts.put(IndigoFarmland.ID, Miststar.BLOCKS.register(IndigoFarmland.ID, IndigoFarmland::new));
        GiantFruit.register(bus);
        FieldMushrooms.register(bus);
        FieldCrackle.register(bus);
        FieldBlooms.register(bus);
        FieldGrasses.register(bus);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, NativeCrops::harvest);
        Wildlife.item(VINE_SEEDS, () -> new ItemNameBlockItem(Shore.block(VINE), new Item.Properties()));
        Wildlife.item(GOURD_SEEDS, () -> new ItemNameBlockItem(Shore.block(STEM), new Item.Properties()));
    }

    static class FieldCrop extends CropBlock {
        private final String seed;

        FieldCrop(String seed) {
            super(Properties.ofFullCopy(Blocks.CARROTS));
            this.seed = seed;
        }

        @Override public MapCodec<? extends CropBlock> codec() { return MapCodec.unit(this); }
        @Override protected ItemLike getBaseSeedId() { return Wildlife.get(seed); }
    }

    // 掉落表先用原土壤抽取大果，再按成熟采收次数扣除肥力
    private static void harvest(BlockDropsEvent event) {
        var state = event.getState();
        if (state.getBlock() instanceof Mound) Mound.harvest(event);
        if (!(state.getBlock() instanceof CropBlock crop) || crop instanceof GourdStem || !crop.isMaxAge(state)) return;
        var level = event.getLevel();
        var soil = event.getPos().below();
        if (!(level.getBlockState(soil).getBlock() instanceof IndigoFarmland)) return;
        if (crop instanceof FieldCrop && event.getBreaker() instanceof ServerPlayer player) {
            for (var drop : event.getDrops()) {
                if (drop.getItem().is(Wildlife.get(GIANT)) || drop.getItem().is(Wildlife.get(GIANT_VINE))) {
                    Wildlife.award(player, "giant_berry");
                    break;
                }
            }
        }
        IndigoFarmland.spent(level, soil);
    }

    // Only the owning chunk keeps the planter until removal
    static final class BerryCrop extends FieldCrop {
        private static final String SAVED = "miststar:berry_for_spring";

        BerryCrop() { super(DrakeNook.BERRY); }

        @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity entity, ItemStack stack) {
            if (!(entity instanceof ServerPlayer player)) return;
            level.getChunkAt(pos).getData(GROWERS).putUUID(Long.toString(pos.asLong()), player.getUUID());
            if (player.getPersistentData().getBoolean(SAVED)) {
                player.getPersistentData().remove(SAVED);
                Wildlife.award(player, "save_one_for_spring");
            }
        }

        @Override public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player,
                                                     boolean harvest, FluidState fluid) {
            boolean ownCrop = false;
            if (!level.isClientSide && harvest && isMaxAge(state) && state == level.getBlockState(pos)) {
                var chunk = level.getChunkAt(pos);
                var key = Long.toString(pos.asLong());
                ownCrop = chunk.hasData(GROWERS) && chunk.getData(GROWERS).hasUUID(key)
                        && chunk.getData(GROWERS).getUUID(key).equals(player.getUUID());
            }
            boolean removed = super.onDestroyedByPlayer(state, level, pos, player, harvest, fluid);
            if (removed && ownCrop) player.getPersistentData().putBoolean(SAVED, true);
            return removed;
        }

        @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
            if (!level.isClientSide && !next.is(this)) {
                var chunk = level.getChunkAt(pos);
                if (chunk.hasData(GROWERS)) chunk.getData(GROWERS).remove(Long.toString(pos.asLong()));
            }
            super.onRemove(state, level, pos, next, moving);
        }
    }

    static final class GourdStem extends FieldCrop {
        GourdStem() { super(GOURD_SEEDS); }
        @Override protected boolean isRandomlyTicking(BlockState state) { return true; }

        @Override protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (!isMaxAge(state)) {
                super.randomTick(state, level, pos, random);
                return;
            }
            if (!level.isAreaLoaded(pos, 1) || level.getRawBrightness(pos, 0) < 9) return;
            float speed = getGrowthSpeed(state, level, pos);
            if (CommonHooks.canCropGrow(level, pos, state, random.nextInt((int)(25 / speed) + 1) == 0)
                    && setFruit(level, pos, Direction.Plane.HORIZONTAL.getRandomDirection(random))) {
                CommonHooks.fireCropGrowPost(level, pos, state);
            }
        }

        @Override public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState state) {
            super.performBonemeal(level, random, pos, state);
            var grown = level.getBlockState(pos);
            if (grown.is(this) && isMaxAge(grown)) randomTick(grown, level, pos, random);
        }

        // The low mound belongs to the stem it faces. Its real soil is never replaced.
        boolean setFruit(ServerLevel level, BlockPos pos, Direction direction) {
            if (!level.isAreaLoaded(pos, 1) || level.getBlockState(pos) != getStateForAge(MAX_AGE)) return false;
            var mound = Shore.block(MOUND);
            for (var side : Direction.Plane.HORIZONTAL) {
                var neighbor = level.getBlockState(pos.relative(side));
                if (neighbor.is(mound) && neighbor.getValue(BlockStateProperties.HORIZONTAL_FACING) == side.getOpposite()) {
                    return false;
                }
            }
            var target = pos.relative(direction);
            // 先记录结瓜时藤下的土壤，结瓜耗肥和之后换土都不会改变这株瓜的来源
            var fruit = mound.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, direction.getOpposite())
                    .setValue(Mound.INDIGO, level.getBlockState(pos.below()).getBlock() instanceof IndigoFarmland);
            if (!level.getWorldBorder().isWithinBounds(target) || !level.isEmptyBlock(target)
                    || !fruit.canSurvive(level, target) || !level.setBlockAndUpdate(target, fruit)) return false;
            IndigoFarmland.spent(level, pos.below());
            return true;
        }
    }

    static final class Mound extends Block {
        static final BooleanProperty INDIGO = BooleanProperty.create("indigo");
        private static final VoxelShape COVERED = box(1, 0, 1, 15, 4, 15);
        private static final VoxelShape OPEN = box(1, 0, 1, 15, 6, 15);

        Mound() {
            super(Properties.ofFullCopy(Blocks.MOSS_CARPET).noCollission().noOcclusion().sound(SoundType.GRAVEL));
            registerDefaultState(defaultBlockState().setValue(BlockStateProperties.OPEN, false).setValue(INDIGO, false)
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(BlockStateProperties.HORIZONTAL_FACING, BlockStateProperties.OPEN, INDIGO);
        }

        static void harvest(BlockDropsEvent event) {
            if (!event.getState().getValue(INDIGO) || !(event.getBreaker() instanceof ServerPlayer player)
                    || player.isCreative() || player.isSpectator()) return;
            var drops = event.getDrops();
            if (drops.stream().noneMatch(drop -> drop.getItem().is(Wildlife.get(Geocarp.ID))
                    || drop.getItem().is(Wildlife.get("adhesive_gourd_slurry")))) return;
            var level = event.getLevel();
            if (level.random.nextInt(48) != 0) return;
            var p = event.getPos();
            var fruit = new net.minecraft.world.entity.item.ItemEntity(level, p.getX() + .5, p.getY() + .25, p.getZ() + .5,
                    new ItemStack(Wildlife.get(GIANT_GOURD)));
            fruit.setDefaultPickUpDelay();
            drops.add(fruit);
            Wildlife.award(player, "giant_berry");
        }

        @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
            return state.getValue(BlockStateProperties.OPEN) ? OPEN : COVERED;
        }

        @Override protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            var bed = level.getBlockState(pos.below());
            return bed.is(Blocks.DIRT) || bed.is(Blocks.GRASS_BLOCK);
        }

        @Override protected BlockState updateShape(BlockState state, Direction side, BlockState other,
                                                   LevelAccessor level, BlockPos pos, BlockPos neighbor) {
            return side == Direction.DOWN && !state.canSurvive(level, pos) ? Blocks.AIR.defaultBlockState() : state;
        }

        @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                              Player player, BlockHitResult hit) {
            if (state.getValue(BlockStateProperties.OPEN)) return InteractionResult.PASS;
            return Geocarp.uncover(state, state.setValue(BlockStateProperties.OPEN, true), level, pos, player);
        }
    }
}
