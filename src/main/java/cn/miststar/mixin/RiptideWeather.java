package cn.miststar.mixin;

import cn.miststar.WeatherControl;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.TridentItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(TridentItem.class)
abstract class RiptideWeather {
    // 激流在蓄力开始和松手时各检查一次，客户端和服务端都需要同样的局地雨判定。
    @Redirect(method={"use","releaseUsing"},at=@At(value="INVOKE",
            target="Lnet/minecraft/world/entity/player/Player;isInWaterOrRain()Z"),remap=false,require=2)
    private boolean miststar$riptide(Player player) {
        return WeatherControl.riptide(player);
    }
}
