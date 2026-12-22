package cn.miststar.mixin;

import cn.miststar.Transit;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
abstract class MoonClimate {
    // 客户端收到其他世界的天气同步时，月面仍保持没有原版天气
    @Inject(method={"getRainLevel","getThunderLevel"},at=@At("HEAD"),cancellable=true,remap=false,require=2)
    private void miststar$clearSky(float partial,CallbackInfoReturnable<Float> result) {
        if (Transit.lunar((Level)(Object)this) || cn.miststar.WeatherControl.masked((Level)(Object)this)) result.setReturnValue(0f);
    }
}
