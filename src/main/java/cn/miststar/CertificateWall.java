package cn.miststar;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.registries.DeferredHolder;

final class CertificateWall extends HorizontalDirectionalBlock implements EntityBlock {
    static final String ID = "catch_certificate";
    static final DeferredHolder<Block,CertificateWall> BLOCK = Miststar.BLOCKS.register(ID, () ->
            new CertificateWall(Properties.of().strength(.15F).noCollission().sound(SoundType.WOOD)
                    .pushReaction(PushReaction.DESTROY)));
    static final DeferredHolder<BlockEntityType<?>,BlockEntityType<Frame>> TYPE = Miststar.ANCHORS.register(ID, () ->
            BlockEntityType.Builder.of(Frame::new,BLOCK.get()).build(null));
    private static final MapCodec<CertificateWall> CODEC = simpleCodec(CertificateWall::new);
    private static final VoxelShape NORTH=box(1,3,15,15,13,16), SOUTH=box(1,3,0,15,13,1),
            EAST=box(0,3,1,1,13,15), WEST=box(15,3,1,16,13,15);

    static void register() {}

    private CertificateWall(Properties properties) { super(properties); }
    @Override protected MapCodec<CertificateWall> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FACING); }
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) { return new Frame(pos,state); }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face=context.getClickedFace();
        if (!face.getAxis().isHorizontal() || !context.getLevel().getFluidState(context.getClickedPos()).isEmpty())
            return null;
        return defaultBlockState().setValue(FACING,face);
    }

    @Override protected boolean canSurvive(BlockState state,LevelReader level,BlockPos pos) {
        Direction face=state.getValue(FACING);
        BlockPos wall=pos.relative(face.getOpposite());
        return level.getBlockState(wall).isFaceSturdy(level,wall,face);
    }

    @Override protected BlockState updateShape(BlockState state,Direction side,BlockState neighbor,LevelAccessor level,
                                               BlockPos pos,BlockPos other) {
        if (side==state.getValue(FACING).getOpposite() && !state.canSurvive(level,pos)) return Blocks.AIR.defaultBlockState();
        return super.updateShape(state,side,neighbor,level,pos,other);
    }

    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case NORTH -> NORTH;
            case SOUTH -> SOUTH;
            case EAST -> EAST;
            default -> WEST;
        };
    }

    @Override public void setPlacedBy(Level world,BlockPos pos,BlockState state,LivingEntity placer,ItemStack stack) {
        if (!world.isClientSide && world.getBlockEntity(pos) instanceof Frame frame) {
            frame.paper=stack.copyWithCount(1);
            frame.setChanged();
            world.sendBlockUpdated(pos,state,state,UPDATE_CLIENTS);
        }
    }

    // 直接拆除、失去支撑和爆炸都只走一次原版掉落流程，无额外物品框。
    @Override protected List<ItemStack> getDrops(BlockState state,LootParams.Builder params) {
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof Frame frame && !frame.paper.isEmpty())
            return List.of(frame.paper.copyWithCount(1));
        return List.of();
    }

    static final class Frame extends BlockEntity {
        private ItemStack paper=ItemStack.EMPTY;
        Frame(BlockPos pos,BlockState state) { super(TYPE.get(),pos,state); }
        ItemStack paper() { return paper; }
        @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registry) {
            super.saveAdditional(tag,registry);
            tag.put("Certificate",paper.saveOptional(registry));
        }
        @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registry) {
            super.loadAdditional(tag,registry);
            var stack=ItemStack.parseOptional(registry,tag.getCompound("Certificate"));
            paper=stack.is(BLOCK.get().asItem()) ? stack.copyWithCount(1) : ItemStack.EMPTY;
        }
        @Override public CompoundTag getUpdateTag(HolderLookup.Provider registry) { return saveWithoutMetadata(registry); }
        @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
            return ClientboundBlockEntityDataPacket.create(this);
        }
    }
}
