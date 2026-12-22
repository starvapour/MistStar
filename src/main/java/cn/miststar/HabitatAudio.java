package cn.miststar;

import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

// One local sound bed per listener. No server broadcasts or per-tree timers.
@EventBusSubscriber(modid = "miststar", value = Dist.CLIENT)
public final class HabitatAudio {
    private static SimpleSoundInstance playing;
    private static WildSound habitat;
    private static int wait, sample;

    @SubscribeEvent
    public static void listen(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        var player = mc.player;
        var level = mc.level;
        if (player == null || level == null) {
            playing = null;
            habitat = null;
            sample = wait = 0;
            return;
        }
        if (mc.isPaused() || --sample > 0) return;
        sample = 40;
        var pos = player.blockPosition();
        var next = Habitat.detect(level,pos,player.isUnderWater());
        if (next != habitat) {
            if (playing != null) mc.getSoundManager().stop(playing);
            playing = null;
            habitat = next;
            wait = 0;
        }
        if (next == null || wait-- > 0) return;
        wait = 6 + level.random.nextInt(5);
        playing = new SimpleSoundInstance(next.sound(),SoundSource.AMBIENT,.47F,
                .96F+level.random.nextFloat()*.08F,level.random,player.getX(),player.getEyeY(),player.getZ());
        mc.getSoundManager().play(playing);
    }
}
