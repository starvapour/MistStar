package cn.miststar;

import java.util.function.ToIntFunction;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@EventBusSubscriber(modid="miststar", value=Dist.CLIENT)
public final class FieldToolsClient {
    @SubscribeEvent public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            SettingOutView.register();
            WingSpannerView.register();
            TritubeNozzleView.register();
            stages("shoal_gauge", FieldSamples::stage);
            stages("sifting_frame", FieldSamples::stage);
            stages("beak_ewer", BeakEwer::stage);
        });
    }

    private static void stages(String id, ToIntFunction<ItemStack> stage) {
        ItemProperties.register(Wildlife.get(id), ResourceLocation.fromNamespaceAndPath("miststar", id+"_stage"),
                (stack, level, holder, seed) -> stage.applyAsInt(stack));
    }
}
