package cn.miststar;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class ClientExtensions {
    @SubscribeEvent public static void register(RegisterClientExtensionsEvent event) {
        BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("miststar:admin_feather"))
                .ifPresent(feather->event.registerItem(new FeatherMotion(),feather));
        event.registerItem(new TowelMotion(),Miststar.TOWEL.get());
        event.registerItem(StarBookRenderer.EXTENSIONS,Wildlife.get(StarBook.ID));
        for (var metal:StasisJar.Metal.values())
            event.registerItem(StasisJarRenderer.EXTENSIONS,metal.ready.get(),metal.spent.get(),metal.filled.get());
        for (int i=0;i<Figurines.KEYS.size();i++) event.registerItem(FigurineRenderer.EXTENSIONS,Figurines.item(i));

        event.registerFluidType(new IClientFluidTypeExtensions() {
            @Override public ResourceLocation getStillTexture() { return Cocoon.id("block/"+Cocoon.ENZYME); }
            @Override public ResourceLocation getFlowingTexture() { return Cocoon.id("block/"+Cocoon.ENZYME+"_flow"); }
        },Cocoon.TYPE.get());
    }
}
