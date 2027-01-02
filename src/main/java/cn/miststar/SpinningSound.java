package cn.miststar;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;

/** 仅在持竿者客户端播放短音，鱼线受力取自服务端回传的仪表 */
final class SpinningSound {
    private SpinningPackets.Gauge last;
    private int idle,ratchet,drag,creak;
    private boolean winding;

    void reset() {
        last=null;
        idle=ratchet=drag=creak=0;
        winding=false;
    }

    void tick(LocalPlayer player,boolean wind,SpinningPackets.Gauge gauge,boolean plunge) {
        if (gauge!=last) idle=0;
        else idle++;
        boolean fighting=gauge!=null && gauge.stamina()>=0 && idle<10;
        float force=plunge?1:fighting?gauge.tension()*.01f:0;
        float speed=plunge?1:fighting?gauge.payout()*.01f:0;
        boolean bite=fighting && (last==null || last.stamina()<0);
        boolean surge=fighting && !bite && (gauge.tension()-last.tension()>=4
                || gauge.payout()-last.payout()>=18 || gauge.side()!=last.side() && gauge.side()!=0);
        last=gauge;

        // 手柄转动时发出干脆的棘轮声，负荷越大转得越慢
        if (wind && speed==0) {
            if (!winding) {
                player.playSound(SoundEvents.CROSSBOW_LOADING_END.value(),.19f,1.64f);
                ratchet=0;
            }
            if (ratchet--<=0) {
                player.playSound(SoundEvents.TRIPWIRE_CLICK_ON,.115f,1.65f-.48f*force);
                ratchet=force>.6f?3:2;
            }
        }
        winding=wind && speed==0;

        // 泄力轮只在鱼实际拖出线时发声，松开按键而没有出线时保持安静
        if (speed>0) {
            if (drag--<=0) {
                player.playSound(SoundEvents.FISHING_BOBBER_RETRIEVE,.1f+.22f*speed,.54f+.44f*speed);
                player.playSound(SoundEvents.TRIPWIRE_CLICK_OFF,.07f+.07f*speed,.88f+.98f*speed);
                drag=6-Math.round(speed*4);
            }
        } else drag=0;

        // 咬钩、突然改向与持续的高张力分别触发竿身绷紧的声音
        if (creak>0) creak--;
        if (bite || creak==0 && (surge || force>.78f)) {
            player.playSound(SoundEvents.CROSSBOW_LOADING_MIDDLE.value(),.26f+.33f*force,.82f+force*.65f);
            creak=15-Math.round(force*7);
        }
    }
}
