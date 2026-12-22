package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

final class SilkAnchor extends BlockEntity {
    SilkAnchor(BlockPos pos, BlockState state) { super(Miststar.SILK.get(), pos, state); }

}
