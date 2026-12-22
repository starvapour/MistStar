package cn.miststar;

import net.minecraft.client.renderer.entity.ArrowRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class FieldArcheryClient extends ArrowRenderer<FieldArcheryArrow> {
    private FieldArcheryClient(EntityRendererProvider.Context context) { super(context); }

    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(FieldArchery.TYPE.get(),FieldArcheryClient::new);
    }

    @SubscribeEvent public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(()->{
            for (var id:FieldArchery.BOWS) {
                var bow=(FieldArchery)Wildlife.get(id);
                ItemProperties.register(bow,ResourceLocation.withDefaultNamespace("pulling"),
                        (stack,world,holder,seed)->holder!=null && holder.getUseItem()==stack?1:0);
                ItemProperties.register(bow,ResourceLocation.withDefaultNamespace("pull"),
                        (stack,world,holder,seed)->holder!=null && holder.getUseItem()==stack?
                                (float)holder.getTicksUsingItem()/bow.drawTicks(stack):0);
            }
        });
    }

    @Override public ResourceLocation getTextureLocation(FieldArcheryArrow arrow) {
        String file="textures/entity/projectiles/"+arrow.head()+".png";
        return arrow.head().equals("arrow")?ResourceLocation.withDefaultNamespace(file):Cocoon.id(file);
    }
}
