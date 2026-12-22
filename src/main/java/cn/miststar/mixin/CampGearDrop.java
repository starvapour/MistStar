package cn.miststar.mixin;

import cn.miststar.CampGear;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
abstract class CampGearDrop {
    @Inject(method="drop(Z)Z",at=@At("HEAD"),cancellable=true,remap=false)
    private void miststar$tether(boolean all,CallbackInfoReturnable<Boolean> result) {
        if (CampGear.tether((ServerPlayer)(Object)this)) result.setReturnValue(false);
    }
}
