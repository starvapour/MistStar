package cn.miststar;

import net.minecraft.world.item.component.DyedItemColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class HideArmorClient {
    @SubscribeEvent public static void colors(RegisterColorHandlersEvent.Item event) {
        for (var hide:HideArmor.Hide.values()) for (var type:SiphonArmor.PIECES)
            event.register((stack,layer)->layer==0?DyedItemColor.getOrDefault(stack,DyedItemColor.LEATHER_COLOR):-1,
                    Wildlife.get(hide.id(type)));
    }
}
