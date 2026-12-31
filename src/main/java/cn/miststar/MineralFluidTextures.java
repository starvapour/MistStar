package cn.miststar;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class MineralFluidTextures {
    @SubscribeEvent public static void register(RegisterClientExtensionsEvent event) {
        for (var fluid:new MineralFluids[]{MineralFluids.OIL,MineralFluids.SULFUR}) {
            var name=fluid.type.getId().withPrefix("block/");
            var still=name.withSuffix("_still");
            var flow=name.withSuffix("_flow");
            bind(event,fluid.type.get(),still,flow,0xffffffff);
        }
        var gas=Cocoon.id("block/vapor_side");
        for (String id:ProcessFluids.OILS) {
            var texture=Cocoon.id("block/phase_organic");
            var oil=ProcessFluids.get(id);
            bind(event,oil.getFluidType(),texture.withSuffix("_still"),texture.withSuffix("_flow"),ProcessFluids.tint(oil));
        }
        var frost=Cocoon.id("block/phase_gem_still");
        var frostFlow=Cocoon.id("block/phase_gem_flow");
        for (String id:ProcessFluids.COLD) {
            var fluid=(ProcessFluids.Cryogen)ProcessFluids.get(id);
            bind(event,fluid.getFluidType(),frost,frostFlow,fluid.tint);
        }
        for (var medium:ReactorGases.ALL) {
            var texture=Cocoon.id("block/reactor_gas_"+medium.id());
            bind(event,medium.fluid().getFluidType(),texture,texture,medium.tint());
        }
        for (String material:MaterialPhases.MATERIALS) {
            int color=MaterialPhases.color(material);
            if (!MaterialPhases.existingLiquid(material)) {
                var texture=Cocoon.id("block/phase_"+MaterialPhases.texture(material));
                bind(event,MaterialPhases.liquid(material).getFluidType(),
                        texture.withSuffix("_still"),texture.withSuffix("_flow"),color);
            }
            bind(event,MaterialPhases.vapor(material).getFluidType(),gas,gas,color);
        }
    }

    private static void bind(RegisterClientExtensionsEvent event,net.neoforged.neoforge.fluids.FluidType type,
                             ResourceLocation still,ResourceLocation flow,int color) {
        event.registerFluidType(new IClientFluidTypeExtensions() {
            @Override public ResourceLocation getStillTexture() { return still; }
            @Override public ResourceLocation getFlowingTexture() { return flow; }
            @Override public int getTintColor() { return color; }
        },type);
    }

    @SubscribeEvent public static void colors(RegisterColorHandlersEvent.Block event) {
        for (var gas:ReactorGases.ALL) event.register((state,level,pos,tint)->gas.tint(),gas.cloud());
        for (String material:MaterialPhases.MATERIALS) {
            int color=MaterialPhases.color(material);
            event.register((state,level,pos,tint)->color,MaterialPhases.cloud(material));
        }
    }
}
