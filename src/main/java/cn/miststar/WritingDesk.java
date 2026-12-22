package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.*;
import net.minecraft.tags.TagKey;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;

final class WritingDesk extends Block {
    static final String INK="line_leaf_ink_bottle", MOULD="resin_grass_book_mould";
    private static final DirectionProperty FACE=BlockStateProperties.HORIZONTAL_FACING;
    private static final TagKey<Item> QUILL=TagKey.create(Registries.ITEM,ResourceLocation.parse("miststar:quills"));
    private static final TagKey<Item> THREAD=TagKey.create(Registries.ITEM,ResourceLocation.parse("miststar:bindings"));
    private final boolean ink;

    static void register() {
        Shore.parts.put(INK,Miststar.BLOCKS.register(INK,()->new WritingDesk(true)));
        Shore.parts.put(MOULD,Miststar.BLOCKS.register(MOULD,()->new WritingDesk(false)));
        Wildlife.item(INK,()->new BlockItem(Shore.block(INK),new Item.Properties().stacksTo(1).craftRemainder(Items.GLASS_BOTTLE)));
        Wildlife.item(MOULD,Press::new);
    }
    static final class Press extends BlockItem {
        Press() { super(Shore.block(MOULD),new Item.Properties().stacksTo(1)); }
        @Override public boolean hasCraftingRemainingItem(ItemStack stack) { return true; }
        @Override public ItemStack getCraftingRemainingItem(ItemStack stack) { return stack.copyWithCount(1); }
    }
    WritingDesk(boolean ink) {
        super(Properties.of().strength(.2f).sound(ink?SoundType.GLASS:SoundType.WOOD).noOcclusion().noCollission());
        this.ink=ink;
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FACE); }
    @Override protected BlockState rotate(BlockState s,Rotation r) { return s.setValue(FACE,r.rotate(s.getValue(FACE))); }
    @Override protected BlockState mirror(BlockState s,Mirror m) { return rotate(s,m.getRotation(s.getValue(FACE))); }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) {
        double x=ink?5:6.5,z=ink?4.5:5.5;
        if (s.getValue(FACE).getAxis()==Direction.Axis.X) { double tmp=x;x=z;z=tmp; }
        return box(8-x,0,8-z,8+x,ink?7.5:3,8+z);
    }
    @Override protected boolean canSurvive(BlockState s,LevelReader w,BlockPos p) {
        return w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) {
        return c.getLevel().getFluidState(c.getClickedPos()).isEmpty()?defaultBlockState().setValue(FACE,c.getHorizontalDirection().getOpposite()):null;
    }
    @Override protected BlockState updateShape(BlockState s,Direction d,BlockState other,LevelAccessor w,BlockPos p,BlockPos n) {
        return d==Direction.DOWN && !s.canSurvive(w,p)?Blocks.AIR.defaultBlockState():s;
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState s,Level w,BlockPos p,Player player,
                                                         InteractionHand hand,BlockHitResult hit) {
        // 两手互换也只在主手回调结算一次
        if (hand!=InteractionHand.MAIN_HAND) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        var sheets=player.getMainHandItem();
        var material=player.getOffhandItem();
        var paper=ink?Items.BOOK:Items.PAPER;
        if (material.is(paper)) { var tmp=sheets;sheets=material;material=tmp; }
        int count=ink?1:3;
        if (!sheets.is(paper) || sheets.getCount()<count || !material.is(ink?QUILL:THREAD))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (player.isSpectator() || !player.mayBuild() || !w.mayInteract(player,p) || w.getBlockState(p)!=s)
            return ItemInteractionResult.FAIL;
        if (!w.isClientSide) {
            // 先取走满瓶，再返空瓶。支撑失效时由方块掉落表单独处理
            boolean consumeInk=ink && !player.getAbilities().instabuild;
            if (consumeInk && !w.removeBlock(p,false)) return ItemInteractionResult.FAIL;
            sheets.consume(count,player);
            material.consume(1,player);
            player.getInventory().placeItemBackInInventory(new ItemStack(ink?Items.WRITABLE_BOOK:Items.BOOK));
            if (consumeInk) player.getInventory().placeItemBackInInventory(new ItemStack(Items.GLASS_BOTTLE));
            w.playSound(null,p,ink?SoundEvents.BOTTLE_FILL:SoundEvents.BOOK_PAGE_TURN,SoundSource.BLOCKS,.6f,ink?1.25f:.78f);
            Wildlife.award(player,ink?"leaf_to_page":"resin_binding");
        }
        return ItemInteractionResult.sidedSuccess(w.isClientSide);
    }
}
