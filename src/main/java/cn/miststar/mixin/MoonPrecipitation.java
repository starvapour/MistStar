package cn.miststar.mixin;

import cn.miststar.Transit;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
abstract class MoonPrecipitation {
    // 阻止月面沿用主世界天气计时及低温积雪结冰，不改主世界规则
    @Inject(method={"advanceWeatherCycle","tickPrecipitation"},at=@At("HEAD"),cancellable=true,remap=false,require=2)
    private void miststar$skipWeather(CallbackInfo info) {
        if (Transit.lunar((ServerLevel)(Object)this)) info.cancel();
    }
}
