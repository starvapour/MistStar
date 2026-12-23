package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

/** One harvestable block for the entire fruit and shoot. Removing the cover never grants an item. */
final class Geocarp extends Block {
    static final String ID="adhesive_gourd";
    static final IntegerProperty FORM=IntegerProperty.create("cover",0,2);
    static final int LOOSE=0,TURF=1,OPEN=2;
    private static final VoxelShape BED=Block.box(0,0,0,16,7,16);
    private static final VoxelShape EXPOSED=Shapes.or(BED,Block.box(5,7,6,11,10,11));
    Geocarp() {
        super(BlockBehaviour.Properties.ofFullCopy(Blocks.MOSS_BLOCK).noOcclusion().dynamicShape());
        registerDefaultState(stateDefinition.any().setValue(FORM,LOOSE));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FORM); }
    @Override protected VoxelShape getShape(BlockState state,BlockGetter w,BlockPos p,CollisionContext c) {
        return state.getValue(FORM)==OPEN?EXPOSED:Shapes.block();
    }
    @Override protected VoxelShape getCollisionShape(BlockState state,BlockGetter w,BlockPos p,CollisionContext c) {
        return switch(state.getValue(FORM)) { case LOOSE->Shapes.empty(); case OPEN->BED; default->Shapes.block(); };
    }
    static BlockState form(int value) { return Shore.block(ID).defaultBlockState().setValue(FORM,value); }
    static boolean wild(WorldGenLevel w,BlockPos surface) {
        var soil=surface.below();
        if (!w.ensureCanWrite(soil) || !w.isEmptyBlock(surface)) return false;
        var bed=w.getBlockState(soil);
        return (bed.is(Blocks.GRASS_BLOCK) || bed.is(Blocks.DIRT)) && w.getBlockState(soil.below()).is(Blocks.DIRT)
                && w.setBlock(soil,form(TURF),2);
    }
    @Override protected InteractionResult useWithoutItem(BlockState state,Level w,BlockPos p,Player player,BlockHitResult hit) {
        if (state.getValue(FORM)!=TURF) return InteractionResult.PASS;
        return uncover(state,form(OPEN),w,p,player);
    }
    static InteractionResult uncover(BlockState state,BlockState opened,Level w,BlockPos p,Player player) {
        if (!player.getMainHandItem().isEmpty() || !player.mayBuild()
                || !w.mayInteract(player,p) || !w.getBlockState(p).equals(state)) return InteractionResult.PASS;
        if (!w.isClientSide && w.setBlockAndUpdate(p,opened)) {
            w.playSound(null,p,net.minecraft.sounds.SoundEvents.GRAVEL_BREAK,net.minecraft.sounds.SoundSource.BLOCKS,.65f,.91f);
            Wildlife.award(player,"a_stem_below");
        }
        return InteractionResult.sidedSuccess(w.isClientSide);
    }
}
