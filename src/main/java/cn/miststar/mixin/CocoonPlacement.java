package cn.miststar.mixin;

import cn.miststar.Cocoon;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
abstract class CocoonPlacement {
    @Inject(method="onBlockStateChange",at=@At("TAIL"),remap=false)
    private void miststar$unstable(BlockPos pos,BlockState before,BlockState after,CallbackInfo info) {
        var level=(ServerLevel)(Object)this;
        if (level.dimension()==Cocoon.KEY && before.getBlock()!=after.getBlock())
            Cocoon.unstable(level,pos,after);
    }
}
