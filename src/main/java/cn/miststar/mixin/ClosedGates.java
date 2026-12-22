package cn.miststar.mixin;

import cn.miststar.PlanetEcology;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EndPortalBlock;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({NetherPortalBlock.class,EndPortalBlock.class})
abstract class ClosedGates {
    // 在传送计时前拦截旧存档的门，避免创建对侧出口
    @Inject(method="entityInside",at=@At("HEAD"),cancellable=true,remap=false)
    private void miststar$stay(BlockState state,Level world,BlockPos pos,Entity entity,CallbackInfo ci) {
        if (PlanetEcology.closedGates(world)) ci.cancel();
    }
}
