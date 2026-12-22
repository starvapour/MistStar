package cn.miststar.mixin;

import cn.miststar.CocoonSky;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
abstract class CocoonPanorama {
    @Shadow(remap=false) private float panoramaFade;
    @Unique private final int miststar$scene=CocoonSky.randomScene();

    @Inject(method="renderPanorama",at=@At("HEAD"),cancellable=true,remap=false)
    private void miststar$panorama(GuiGraphics g,float partial,CallbackInfo info) {
        if (CocoonSky.panorama(g,miststar$scene,panoramaFade)) info.cancel();
    }
}
