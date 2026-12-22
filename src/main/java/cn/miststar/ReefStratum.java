package cn.miststar;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

/** Chapter 92. Small eroded pieces on ash beside the dead island. No living reef enters this path. */
final class ReefStratum extends Block implements SimpleWaterloggedBlock {
    static final String BED="roaming_reef_ash_bed", CHIP="roaming_reef_fossil_fragment";
    static final ResourceLocation ABYSS=ResourceLocation.parse("miststar:abyss");
    static final DirectionProperty FACE=BlockStateProperties.HORIZONTAL_FACING;
    static final BooleanProperty WET=BlockStateProperties.WATERLOGGED;
    private static final VoxelShape SHAPE=Shapes.or(box(.5,0,.5,15.5,2,15.5),box(2,2,2,14,7.5,14));

    static void register() {
        Shore.parts.put(BED,Miststar.BLOCKS.register(BED,ReefStratum::new));
        Wildlife.item(CHIP,Sample::new);
        Miststar.FEATURES.register(BED,()->new Shore(BED));
    }
    private ReefStratum() {
        super(Properties.of().strength(.55f).sound(SoundType.GRAVEL).noOcclusion()
                .pushReaction(PushReaction.DESTROY).noLootTable());
        registerDefaultState(defaultBlockState().setValue(FACE,Direction.NORTH).setValue(WET,true));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) {b.add(FACE,WET);}
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {return SHAPE;}
    @Override protected BlockState rotate(BlockState s,Rotation r) {return s.setValue(FACE,r.rotate(s.getValue(FACE)));}
    @Override protected BlockState mirror(BlockState s,Mirror m) {return rotate(s,m.getRotation(s.getValue(FACE)));}
    @Override protected FluidState getFluidState(BlockState s) {return s.getValue(WET)?Fluids.WATER.getSource(false):super.getFluidState(s);}
    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
        return w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP);
    }
    @Override protected BlockState updateShape(BlockState state,Direction d,BlockState other,LevelAccessor w,BlockPos p,BlockPos q) {
        if(state.getValue(WET))w.scheduleTick(p,Fluids.WATER,Fluids.WATER.getTickDelay(w));
        if(d==Direction.DOWN && !state.canSurvive(w,p))return Blocks.AIR.defaultBlockState();
        return state;
    }
    private static boolean stone(BlockState s) {
        return s.is(Blocks.CLAY) || s.is(Blocks.GRAVEL) || s.is(BlockTags.BASE_STONE_OVERWORLD);
    }
    // Inspect a short ledge inside this chunk only. Never rewrite the host rock, waterlogged flora or neighboring fossils.
    static boolean ledge(LevelAccessor w,BlockPos p) {
        for(var d:Direction.Plane.HORIZONTAL) {
            var edge=p.relative(d,3);
            if((p.getX()>>4)!=(edge.getX()>>4) || (p.getZ()>>4)!=(edge.getZ()>>4))continue;
            if(stone(w.getBlockState(edge)) || w.getBlockState(edge.below()).is(Blocks.WATER))return true;
        }
        return false;
    }
    static boolean settle(LevelAccessor w,BlockPos p,Direction face) {
        if(p.getY()>w.getSeaLevel()-18 || !stone(w.getBlockState(p.below())))return false;
        for(int dy=0;dy<3;dy++) {
            var q=p.above(dy);
            if(!w.getBlockState(q).is(Blocks.WATER) || !w.getFluidState(q).isSource())return false;
        }
        if(!ledge(w,p))return false;
        var s=Shore.block(BED).defaultBlockState().setValue(FACE,face);
        return s.canSurvive(w,p) && w.setBlock(p,s,2);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos p,
                                                        Player player,InteractionHand hand,BlockHitResult hit) {
        if(!stack.is(Items.BRUSH))return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if(!player.mayBuild() || player.isSpectator() || !level.mayInteract(player,p)
                || !player.mayUseItemAt(p,hit.getDirection(),stack))return ItemInteractionResult.FAIL;
        if(level instanceof ServerLevel w) {
            if(w.getBlockState(p)!=state || !state.canSurvive(w,p) || !w.removeBlock(p,false))return ItemInteractionResult.FAIL;
            stack.hurtAndBreak(1,player,hand==InteractionHand.MAIN_HAND?EquipmentSlot.MAINHAND:EquipmentSlot.OFFHAND);
            w.playSound(null,p,SoundEvents.BRUSH_GRAVEL,SoundSource.BLOCKS,.8f,.83f);
            player.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(CHIP)));
            Wildlife.award(player,"ash_of_the_reef");
            player.displayClientMessage(Component.translatable("message.miststar.reef_stratum.sample"),true);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
    private static final class Sample extends Item {
        Sample(){super(new Properties());}
        @Override public void appendHoverText(ItemStack stack,TooltipContext ctx,List<Component> lines,TooltipFlag flag) {
            super.appendHoverText(stack,ctx,lines,flag);
            lines.add(Component.translatable("message.miststar.reef_stratum.tip").withStyle(ChatFormatting.GRAY));
        }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player player,InteractionHand hand) {
            var stack=player.getItemInHand(hand);
            if(!w.isClientSide && !player.isSpectator()) {
                var key=player.getItemInHand(hand==InteractionHand.MAIN_HAND?InteractionHand.OFF_HAND:InteractionHand.MAIN_HAND)
                        .is(Wildlife.get(RoamingReef.FRAGMENT))?"compare":"age";
                player.displayClientMessage(Component.translatable("message.miststar.reef_stratum."+key),true);
            }
            return InteractionResultHolder.sidedSuccess(stack,w.isClientSide);
        }
    }
}
