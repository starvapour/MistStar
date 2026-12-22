package cn.miststar.mixin;

import cn.miststar.PlanetEcology;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BaseFireBlock.class)
abstract class StarPortal {
    // 直开预设也使用主世界维度键，必须按岚星类型识别
    @Inject(method="inPortalDimension",at=@At("HEAD"),cancellable=true,remap=false)
    private static void miststar$portal(Level level,CallbackInfoReturnable<Boolean> result) {
        if (PlanetEcology.closedGates(level)) result.setReturnValue(false);
    }
}
