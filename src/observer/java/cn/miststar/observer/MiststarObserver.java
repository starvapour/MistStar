package cn.miststar.observer;

import cn.miststar.harness.agent.GameAgent;
import java.io.IOException;
import java.io.UncheckedIOException;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@Mod(value = "miststar_observer", dist = Dist.DEDICATED_SERVER)
public final class MiststarObserver {
    public MiststarObserver() {
        NeoForge.EVENT_BUS.addListener(MiststarObserver::started);
    }

    private static void started(ServerStartedEvent event) {
        try {
            var agent = GameAgent.connect(ServerOperations.of(event.getServer()));
            NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post tick) -> agent.tick());
        } catch (IOException error) {
            throw new UncheckedIOException("Cannot reach the test harness", error);
        }
    }
}
