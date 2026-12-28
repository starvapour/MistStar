package cn.miststar;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class PinnacleRideClient {
    private static int held,mount=-1;

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        var p=mc.player;
        if (p==null || !(p.getVehicle() instanceof PinnacleBird bird)) {
            mount=-1;
            held=0;
            return;
        }
        var options=mc.options;
        // 在原版上马提示之后，按玩家当前键位分别说明前后座操作
        if (mount!=bird.getId()) {
            mount=bird.getId();
            var exit=options.keyShift.getTranslatedKeyMessage();
            p.displayClientMessage(bird.ownedBy(p)
                    ?Component.translatable("message.miststar.pinnacle.controls",options.keyJump.getTranslatedKeyMessage(),
                            options.keySprint.getTranslatedKeyMessage(),exit)
                    :Component.translatable("message.miststar.pinnacle.passenger",exit),true);
        }
        if (!bird.ownedBy(p)) return;
        int keys=0;
        if (mc.screen==null && mc.isWindowActive() && !mc.isPaused()) {
            if (options.keyJump.isDown()) keys|=PinnacleRide.UP;
            if (options.keySprint.isDown()) keys|=PinnacleRide.DOWN;
            if (options.keyUp.isDown()) keys|=PinnacleRide.FORWARD;
            if (options.keyDown.isDown()) keys|=PinnacleRide.BACK;
            if (options.keyLeft.isDown()) keys|=PinnacleRide.LEFT;
            if (options.keyRight.isDown()) keys|=PinnacleRide.RIGHT;
        }
        if (keys!=held || keys!=0 && p.tickCount%8==0) PacketDistributor.sendToServer(new PinnacleRide(keys));
        held=keys;
    }
}
