package cn.miststar.mixin;

import cn.miststar.LunarSurveyGuard;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// 流体蔓延、燃烧和掉落方块不一定经过玩家放置事件
@Mixin(Level.class)
abstract class LunarSurveyProtection {
    @Inject(method="setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
            at=@At("HEAD"),cancellable=true,remap=false)
    private void miststar$archiveWall(BlockPos pos,BlockState state,int flags,int depth,CallbackInfoReturnable<Boolean> info) {
        if ((Object)this instanceof ServerLevel level && LunarSurveyGuard.denyChange(level,pos,state)) info.setReturnValue(false);
    }

    @Inject(method="destroyBlock(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;I)Z",
            at=@At("HEAD"),cancellable=true,remap=false)
    private void miststar$archiveDrop(BlockPos pos,boolean drops,Entity source,int depth,CallbackInfoReturnable<Boolean> info) {
        if ((Object)this instanceof ServerLevel level && LunarSurveyGuard.protectedAt(level,pos)) info.setReturnValue(false);
    }
}
