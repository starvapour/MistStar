package cn.miststar.mixin;

import cn.miststar.SkyHits;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
abstract class SkyReach {
    @Inject(method="canInteractWithEntity(Lnet/minecraft/world/phys/AABB;D)Z",
            at=@At("RETURN"),cancellable=true,remap=false)
    private void miststar$surface(AABB target,double extra,CallbackInfoReturnable<Boolean> cir) {
        boolean vanilla=cir.getReturnValueZ();
        boolean result=SkyHits.reach((Player)(Object)this,target,extra,vanilla);
        if (result!=vanilla) cir.setReturnValue(result);
    }
}
