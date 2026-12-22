package cn.miststar;

import net.minecraft.client.renderer.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class CocoonClient {
    @SubscribeEvent public static void layers(FMLClientSetupEvent event) {
        event.enqueueWork(()->{
            ItemBlockRenderTypes.setRenderLayer(Cocoon.ROCK.get(),RenderType.translucent());
            ItemBlockRenderTypes.setRenderLayer(Cocoon.SOURCE.get(),RenderType.translucent());
            ItemBlockRenderTypes.setRenderLayer(Cocoon.FLOW.get(),RenderType.translucent());
        });
    }
}
