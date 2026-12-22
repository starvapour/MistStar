package cn.miststar;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;

final class StasisDisplayBlock extends Block implements EntityBlock {
    enum Contents implements StringRepresentable {
        FILLED,READY,SPENT;
        @Override public String getSerializedName() {return name().toLowerCase(java.util.Locale.ROOT);}
    }
    static final EnumProperty<Contents> CONTENTS=EnumProperty.create("contents",Contents.class);
    private static final VoxelShape BODY=box(2,0,2,14,16,14);

    StasisDisplayBlock() {
        super(Properties.of().strength(.3f).sound(SoundType.GLASS).noOcclusion().noLootTable()
                .lightLevel(s->s.getValue(LIT)?15:0));
        registerDefaultState(defaultBlockState().setValue(HORIZONTAL_FACING,Direction.NORTH)
                .setValue(CONTENTS,Contents.FILLED).setValue(LIT,false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(HORIZONTAL_FACING,CONTENTS,LIT);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var stack=context.getItemInHand();
        var metal=StasisJar.metal(this);
        var contents=stack.is(metal.ready.get())?Contents.READY:stack.is(metal.spent.get())?Contents.SPENT:Contents.FILLED;
        boolean lit=metal==StasisJar.Metal.QUARTZ && context.getLevel().hasNeighborSignal(context.getClickedPos());
        return defaultBlockState().setValue(HORIZONTAL_FACING,context.getHorizontalDirection().getOpposite())
                .setValue(CONTENTS,contents).setValue(LIT,lit);
    }
    @Override protected void neighborChanged(BlockState state,Level level,BlockPos pos,Block block,BlockPos from,boolean moving) {
        if (level.isClientSide || this!=StasisJar.Metal.QUARTZ.block.get()) return;
        boolean powered=level.hasNeighborSignal(pos);
        if (state.getValue(LIT)!=powered) {
            level.setBlock(pos,state.cycle(LIT),UPDATE_CLIENTS);
            if (powered) {
                var near=level.getNearestPlayer(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,16,false);
                if (near!=null && !near.isSpectator()) Wildlife.award(near,"stasis_quartz_lamp");
            }
        }
    }
    @Override protected BlockState rotate(BlockState state,Rotation rotation) {
        return state.setValue(HORIZONTAL_FACING,rotation.rotate(state.getValue(HORIZONTAL_FACING)));
    }
    @Override protected BlockState mirror(BlockState state,Mirror mirror) {
        return rotate(state,mirror.getRotation(state.getValue(HORIZONTAL_FACING)));
    }
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
        return BODY;
    }
    @Override protected RenderShape getRenderShape(BlockState state) {return RenderShape.INVISIBLE;}
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) {
        return new StasisDisplay(pos,state);
    }
    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity placer,ItemStack stack) {
        if (!level.isClientSide) {
            level.sendBlockUpdated(pos,state,state,UPDATE_CLIENTS);
            if (state.getValue(LIT) && placer instanceof Player p && !p.isSpectator()) Wildlife.award(p,"stasis_quartz_lamp");
        }
    }

    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (!player.mayBuild() || player.isSpectator() || !level.mayInteract(player,pos)) return InteractionResult.FAIL;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof StasisDisplay display)) return InteractionResult.FAIL;
        var jar=display.jar().copy();
        if (jar.isEmpty() || !level.removeBlock(pos,false)) return InteractionResult.FAIL;
        player.setItemInHand(InteractionHand.MAIN_HAND,jar);
        // 按住右键收回时，下一次连续使用不能立刻把罐里的生物放出来
        player.getCooldowns().addCooldown(jar.getItem(),8);
        level.playSound(null,pos,SoundEvents.ITEM_PICKUP,SoundSource.BLOCKS,.5f,1f);
        level.gameEvent(player,GameEvent.BLOCK_DESTROY,pos);
        return InteractionResult.CONSUME;
    }

    @Override protected List<ItemStack> getDrops(BlockState state,LootParams.Builder params) {
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof StasisDisplay display
                && !display.jar().isEmpty()) return List.of(display.jar().copy());
        return List.of();
    }

    // 创造破坏不会走生存采掘掉落，参照装有物品的潜影盒取回原罐
    @Override public BlockState playerWillDestroy(Level level,BlockPos pos,BlockState state,Player player) {
        if (!level.isClientSide && player.isCreative() && level.getBlockEntity(pos) instanceof StasisDisplay display)
            popResource(level,pos,display.jar().copy());
        return super.playerWillDestroy(level,pos,state,player);
    }

    @Override public ItemStack getCloneItemStack(LevelReader level,BlockPos pos,BlockState state) {return ItemStack.EMPTY;}
    @Override public ItemStack getCloneItemStack(BlockState state,HitResult target,LevelReader level,BlockPos pos,Player player) {
        return ItemStack.EMPTY;
    }
}
