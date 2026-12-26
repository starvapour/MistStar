package cn.miststar.mixin;

import cn.miststar.TridentChanneling;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.WeatherCheck;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(WeatherCheck.class)
abstract class ChannelingWeather {
    @ModifyExpressionValue(method="test(Lnet/minecraft/world/level/storage/loot/LootContext;)Z",
            at=@At(value="INVOKE",target="Lnet/minecraft/server/level/ServerLevel;isThundering()Z"),remap=false)
    private boolean miststar$localStorm(boolean thunder,LootContext context) {
        return thunder || ((WeatherCheck)(Object)this).isThundering().orElse(false) && TridentChanneling.localStorm(context);
    }
}
