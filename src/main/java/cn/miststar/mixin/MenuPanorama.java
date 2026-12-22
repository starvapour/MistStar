package cn.miststar.mixin;

import cn.miststar.CocoonSky;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
abstract class MenuPanorama {
    @Inject(method="renderPanorama",at=@At("HEAD"),cancellable=true,remap=false)
    private void miststar$submenu(GuiGraphics g,float partial,CallbackInfo info) {
        if (CocoonSky.submenu(g)) info.cancel();
    }
}
