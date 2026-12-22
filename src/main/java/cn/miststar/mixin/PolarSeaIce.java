package cn.miststar.mixin;

import cn.miststar.PlanetEcology;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Noises;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Biome.class)
abstract class PolarSeaIce {
    @Unique private static final ResourceLocation miststar$sea=ResourceLocation.parse("miststar:polar_sea");

    // 新区块铺冰和降水时的岸边补冻都经过这个重载
    @Inject(method="shouldFreeze(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Z)Z",
            at=@At("RETURN"),cancellable=true,remap=false)
    private void miststar$openWater(LevelReader world,BlockPos pos,boolean edgeOnly,CallbackInfoReturnable<Boolean> result) {
        if (!result.getReturnValueZ() || pos.getY()!=world.getSeaLevel()-1 || !(world instanceof ServerLevelAccessor region)) return;
        var level=region.getLevel();
        if (!PlanetEcology.nativeWorld(level) || level.registryAccess().registryOrThrow(Registries.BIOME).get(miststar$sea)!=(Object)this) return;

        // 沿零等值线保留冰缝，叠加更大尺度的噪声形成宽窄变化与冰间湖
        var state=level.getChunkSource().randomState();
        double x=pos.getX(),z=pos.getZ();
        double channel=state.getOrCreateNoise(Noises.ICEBERG_SURFACE).getValue(x*.65,0,z*.65);
        double width=state.getOrCreateNoise(Noises.PACKED_ICE).getValue(x*.6,0,z*.6);
        if (Math.abs(channel)<Math.max(.055,.12+.18*width)) result.setReturnValue(false);
    }
}
