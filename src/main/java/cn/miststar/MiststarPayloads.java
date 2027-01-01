package cn.miststar;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

@EventBusSubscriber(modid="miststar")
final class MiststarPayloads {
    static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String path) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("miststar",path));
    }

    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar=event.registrar("1");
        BossBattleFx.registerPayloads(registrar);
        CocoonFracture.registerPayloads(registrar);
        CocoonTide.registerPayloads(registrar);
        FigurineAlbumMenu.registerPayloads(registrar);
        FlightGear.registerPayloads(registrar);
        Spaceflight.registerPayloads(registrar);
        PinnacleRide.registerPayloads(registrar);
        LocalWeather.registerPayloads(registrar);
        NpcBubble.registerPayloads(registrar);
        RiftRing.registerPayloads(registrar);
        Accessories.registerPayloads(registrar);
        RingAppearance.registerPayloads(registrar);
        StarMail.registerPayloads(registrar);
        Survey.registerPayloads(registrar);
        AtlasUnread.registerPayloads(registrar);
        Transit.registerPayloads(registrar);
        TravelGear.registerPayloads(registrar);
    }
}
