package cn.miststar.mixin;

import cn.miststar.PlanetEcology;
import cn.miststar.Transit;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
abstract class StarRespawn {
    // 在创建替身玩家之前决定维度，避免先在主世界生成再传送
    @Inject(method="findRespawnPositionAndUseSpawnBlock",at=@At("HEAD"),cancellable=true,remap=false)
    private void miststar$respawn(boolean keep,DimensionTransition.PostDimensionTransition after,
                                  CallbackInfoReturnable<DimensionTransition> result) {
        var player=(ServerPlayer)(Object)this;
        var level=player.serverLevel();
        if (keep || (!PlanetEcology.nativeWorld(level) && level.dimension()!=cn.miststar.Cocoon.KEY)) return;
        var point=Transit.arrival(player,level);
        result.setReturnValue(point==null ? new DimensionTransition(level,player,after)
                : new DimensionTransition(level,point,Vec3.ZERO,player.getYRot(),0,after));
    }
}
