package cn.miststar;

import net.minecraft.client.renderer.entity.FishingHookRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class CocoonFishClient {
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(CocoonFish.TYPE.get(),FishingHookRenderer::new);
    }

    @SubscribeEvent public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(()->ItemProperties.register(Wildlife.get(CocoonFish.ID),Cocoon.id("cast"),
                (stack,level,entity,seed)->{
                    if (!(entity instanceof Player p) || !(p.fishing instanceof CocoonFish.Bobber)) return 0;
                    return p.getMainHandItem()==stack?1:0;
                }));
    }
}
