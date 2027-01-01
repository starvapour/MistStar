package cn.miststar;

import java.util.ArrayDeque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.joml.Vector3f;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class ResearchBurstView {
    private static final ArrayDeque<ResearchBurstView> WAVES=new ArrayDeque<>();
    private static final DustParticleOptions CYAN=new DustParticleOptions(new Vector3f(.26f,.96f,.91f),1.8f);
    private static final DustParticleOptions WHITE=new DustParticleOptions(new Vector3f(.83f,1,1),2.2f);
    private final Vec3 center;
    private int age,phase;
    private boolean flashed;

    private ResearchBurstView(BlockPos pos) { center=pos.getCenter(); }
    static void receive(BlockPos pos) { WAVES.addLast(new ResearchBurstView(pos)); }

    @SubscribeEvent public static void clear(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) WAVES.clear();
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (WAVES.isEmpty()) return;
        var game=Minecraft.getInstance();
        var world=game.level;
        if (world==null || game.isPaused() || !world.tickRateManager().runsNormally()) return;
        int budget=switch (game.options.particles().get()) {
            case ALL -> 64;
            case DECREASED -> 32;
            case MINIMAL -> 8;
        };
        for (int i=0;i<budget;i++) {
            var wave=WAVES.removeFirst();
            wave.spark(world);
            WAVES.addLast(wave);
        }
        WAVES.removeIf(wave->++wave.age>29);
    }

    private void spark(ClientLevel world) {
        if (age>=5 && !flashed) {
            flashed=true;
            world.addParticle(ParticleTypes.FLASH,true,center.x,center.y,center.z,0,0,0);
            if (world.dimension()!=Transit.MOONS.get("to_ice"))
                world.playLocalSound(center.x,center.y,center.z,SoundEvents.GENERIC_EXPLODE.value(),SoundSource.BLOCKS,6,.55f,false);
        }
        int n=phase++;
        double angle=n*2.39996323;
        double radius=age<5?2.5-age*.5:(age-4)*1.8;
        double x=radius*Math.cos(angle),z=radius*Math.sin(angle);
        if (age>=5 && n%6==0) {
            double y=2*(n*.754877666%1)-1,r=Math.sqrt(1-y*y)*.56;
            world.addParticle(ParticleTypes.EXPLOSION,true,center.x+x*r,center.y+radius*.56*y,center.z+z*r,0,0,0);
        } else {
            double y=age<5?(n%3-1.0)*radius*.8:(n%2==0?x:-x)*.28;
            world.addParticle(n%3==0?WHITE:CYAN,true,center.x+x,center.y+y,center.z+z,0,0,0);
        }
    }
}
