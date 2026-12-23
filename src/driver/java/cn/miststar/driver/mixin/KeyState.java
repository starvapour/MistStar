package cn.miststar.driver.mixin;

import cn.miststar.driver.HeldKeys;
import com.mojang.blaze3d.platform.InputConstants;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Answers from the keys the test holds, where the game would ask GLFW for the state of the real keyboard. */
@Mixin(InputConstants.class)
abstract class KeyState {
    @Inject(method = "isKeyDown", at = @At("HEAD"), cancellable = true, remap = false)
    private static void miststarDriver$held(long window, int key, CallbackInfoReturnable<Boolean> result) {
        result.setReturnValue(HeldKeys.contains(key));
    }
}
