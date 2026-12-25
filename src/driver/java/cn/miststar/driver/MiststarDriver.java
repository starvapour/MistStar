package cn.miststar.driver;

import cn.miststar.harness.agent.GameAgent;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = "miststar_driver", dist = Dist.CLIENT)
public final class MiststarDriver {
    public MiststarDriver(IEventBus modBus) {
        modBus.addListener((FMLLoadCompleteEvent event) -> event.enqueueWork(MiststarDriver::connect));
    }

    private static void connect() {
        var minecraft = Minecraft.getInstance();
        var input = VirtualInput.replacePhysicalInput(minecraft);
        try {
            var agent = GameAgent.connect(ClientOperations.of(minecraft, input));
            NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post tick) -> agent.tick());
        } catch (IOException error) {
            throw new UncheckedIOException("Cannot reach the test harness", error);
        }
    }
}
