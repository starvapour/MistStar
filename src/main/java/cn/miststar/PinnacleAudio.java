package cn.miststar;

import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
public final class PinnacleAudio {
    private static Flyby current;

    // 同一听者只跟踪最近的一道喷流，声音独立于相机朝向及实体是否正在绘制。
    @SubscribeEvent public static void listen(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        if (mc.level==null || mc.player==null || current!=null && current.bird.level()!=mc.level) {
            if (current!=null) mc.getSoundManager().stop(current);
            current=null;
            return;
        }
        if (mc.isPaused() || mc.player.tickCount%10!=0) return;
        var manager=mc.getSoundManager();
        if (current!=null && (current.isStopped() || !manager.isActive(current))) current=null;
        var eye=mc.gameRenderer.getMainCamera().getPosition();
        PinnacleBird closest=null;
        double best=320*320;
        for (var entity:mc.level.entitiesForRendering()) {
            if (!(entity instanceof PinnacleBird bird) || !bird.jetting() || bird.isSilent()) continue;
            double d=eye.distanceToSqr(bird.position());
            if (d<best) { best=d; closest=bird; }
        }
        if (closest==null || current!=null && (current.bird==closest ||
                current.bird.jetting() && eye.distanceToSqr(current.bird.position())<best*1.4)) return;
        if (current!=null) mc.getSoundManager().stop(current);
        current=new Flyby(closest);
        manager.play(current);
    }

    private static final class Flyby extends AbstractTickableSoundInstance {
        final PinnacleBird bird;
        private double lastDistance;
        Flyby(PinnacleBird bird) {
            super(Miststar.PINNACLE_JET.get(),SoundSource.NEUTRAL,SoundInstance.createUnseededRandom());
            this.bird=bird;
            looping=true;
            volume=.03f;
            x=bird.getX(); y=bird.getY(); z=bird.getZ();
            lastDistance=Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(bird.position());
        }

        @Override public void tick() {
            var mc=Minecraft.getInstance();
            if (bird.isRemoved() || bird.level()!=mc.level || bird.isSilent()) { stop(); return; }
            x=bird.getX(); y=bird.getY(); z=bird.getZ();
            double distance=mc.gameRenderer.getMainCamera().getPosition().distanceTo(bird.position());
            float approach=(float)Mth.clamp(lastDistance-distance,-1,1);
            lastDistance=distance;
            pitch=Mth.lerp(.14f,pitch,(bird.climbing()?1.09f:.96f)+approach*.095f);
            float target=bird.jetting() && distance<320 ? (bird.climbing()?.92f:.78f) : 0;
            volume=Mth.lerp(target==0?.22f:.1f,volume,target);
            if (volume<.005f) stop();
        }
    }
}
