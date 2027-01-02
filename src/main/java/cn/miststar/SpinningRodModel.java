package cn.miststar;

import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class SpinningRodModel {
    @SubscribeEvent public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(()->ItemProperties.register(Wildlife.get(SeaFishing.ROD),Cocoon.id("cast"),
                (stack,level,entity,seed)->entity instanceof Player player && player.fishing!=null
                        && player.getMainHandItem()==stack?1:0));
    }
}
