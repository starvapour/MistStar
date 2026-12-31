package cn.miststar;

import java.util.ArrayDeque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

@EventBusSubscriber(modid="miststar",value=Dist.CLIENT)
final class AccidentEffectsView {
    private static final ArrayDeque<AccidentEffectsView> WAVES=new ArrayDeque<>();
    private final Vec3 center;
    private final double phase;
    private int age,index;

    private AccidentEffectsView(BlockPos pos) {
        center=pos.getCenter();
        phase=(pos.hashCode()&1023)*Math.PI/512;
    }

    static void receive(BlockPos pos) { WAVES.addLast(new AccidentEffectsView(pos)); }

    @SubscribeEvent public static void clear(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) WAVES.clear();
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (WAVES.isEmpty()) return;
        var mc=Minecraft.getInstance();
        var level=mc.level;
        if (level==null || mc.isPaused() || !level.tickRateManager().runsNormally()) return;
        var eye=mc.gameRenderer.getMainCamera().getPosition();
        Vec3 sound=null;
        for (var wave:WAVES) {
            if (wave.age!=0 && wave.age!=12) continue;
            if (sound==null || eye.distanceToSqr(wave.center)<eye.distanceToSqr(sound)) sound=wave.center;
        }
        if (sound!=null && level.dimension()!=Transit.MOONS.get("to_ice")) {
            float pitch=(1+(level.random.nextFloat()-level.random.nextFloat())*.2f)*.7f;
            level.playLocalSound(sound.x,sound.y,sound.z,SoundEvents.GENERIC_EXPLODE.value(),SoundSource.BLOCKS,4,pitch,false);
        }

        // 多堆共用一份每刻预算，原版爆炸粒子最多显示十刻，最高同时显示 160 个
        int budget=switch (mc.options.particles().get()) {
            case ALL -> 16;
            case DECREASED -> 8;
            case MINIMAL -> 4;
        };
        for (int i=0;i<budget;i++) {
            var wave=WAVES.removeFirst();
            wave.emit(level);
            WAVES.addLast(wave);
        }
        WAVES.removeIf(wave->++wave.age>=24);
    }

    // 用两条无理数序列均匀采样球面，逐刻扩展至半径二十格，内侧保留少量滞后烟团
    private void emit(ClientLevel level) {
        int n=++index;
        double y=2*(n*.754877666%1)-1;
        double angle=phase+n*3.580412;
        double radius=Math.min(20,age+1)*(1-(n%5)*.05);
        double horizontal=radius*Math.sqrt(1-y*y);
        level.addParticle(ParticleTypes.EXPLOSION,center.x+Math.cos(angle)*horizontal,
                center.y+y*radius,center.z+Math.sin(angle)*horizontal,(n%3)*.25,0,0);
    }
}
