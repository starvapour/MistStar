package cn.miststar.mixin;

import cn.miststar.NativeMeadow;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.GrassBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GrassBlock.class)
abstract class GrassFertilizer {
    @Inject(method="performBonemeal",at=@At("HEAD"),cancellable=true,remap=false)
    private void miststar$fertilize(ServerLevel world,RandomSource random,BlockPos pos,BlockState state,CallbackInfo callback) {
        if (NativeMeadow.fertilize(world,pos,random)) callback.cancel();
    }
}
