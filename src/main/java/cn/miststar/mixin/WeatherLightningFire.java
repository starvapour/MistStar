package cn.miststar.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.LightningBolt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LightningBolt.class)
abstract class WeatherLightningFire {
    // 只放行原版起火流程，伤害仍由每种气象的独立配置控制。
    @ModifyExpressionValue(method="spawnFire",at=@At(value="FIELD",
            target="Lnet/minecraft/world/entity/LightningBolt;visualOnly:Z"),remap=false)
    private boolean miststar$allowWeatherFire(boolean visualOnly) {
        return visualOnly && !((LightningBolt)(Object)this).getPersistentData().getBoolean("miststar_vanilla_fire");
    }
}
