package cn.miststar;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class MineralFluidTextures {
    @SubscribeEvent public static void register(RegisterClientExtensionsEvent event) {
        for (var fluid:new MineralFluids[]{MineralFluids.OIL,MineralFluids.SULFUR}) {
            var name=fluid.type.getId().withPrefix("block/");
            var still=name.withSuffix("_still");
            var flow=name.withSuffix("_flow");
            event.registerFluidType(new IClientFluidTypeExtensions() {
                @Override public ResourceLocation getStillTexture() { return still; }
                @Override public ResourceLocation getFlowingTexture() { return flow; }
            },fluid.type.get());
        }
    }
}
