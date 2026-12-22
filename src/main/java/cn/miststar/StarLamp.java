package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.*;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

final class StarLamp extends Block implements EntityBlock {
    static final String ID="starplate_projector";
    static final BooleanProperty LIT=BlockStateProperties.LIT;
    private static final VoxelShape BODY=Shapes.or(box(1,0,1,15,3,15),box(3,3,3,13,8,13));
    StarLamp() {
        super(Properties.of().strength(1.3f).sound(SoundType.COPPER).noOcclusion().lightLevel(s->s.getValue(LIT)?14:0));
        registerDefaultState(defaultBlockState().setValue(LIT,true));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(LIT); }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c) { return BODY; }
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) { return new Projection(pos,state); }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level w,BlockPos p,Player player,BlockHitResult hit) {
        if (!w.mayInteract(player,p) || player.isSpectator()) return InteractionResult.FAIL;
        if (!w.isClientSide) {
            w.setBlockAndUpdate(p,s.cycle(LIT));
            w.playSound(null,p,SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.BLOCKS,.7f,s.getValue(LIT)?.75f:1.3f);
            if (!s.getValue(LIT)) Wildlife.award(player,"pocket_valley");
        }
        return InteractionResult.sidedSuccess(w.isClientSide);
    }
    static final class Projection extends BlockEntity {
        Projection(BlockPos p,BlockState s) { super(Miststar.PROJECTOR.get(),p,s); }
    }
}
