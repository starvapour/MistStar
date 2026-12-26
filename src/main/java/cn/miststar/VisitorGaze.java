package cn.miststar;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

final class VisitorGaze {
    private final Mob host;
    private final float pitch;
    private final boolean requireSight;
    private Player visitor;

    VisitorGaze(Mob host,float pitch,boolean requireSight) {
        this.host=host;
        this.pitch=pitch;
        this.requireSight=requireSight;
    }

    void focus(Player player) {visitor=player;}
    void clear() {visitor=null;}

    // 原版注视只保留两刻，寻找访客可以间隔执行，跟随眼睛需要逐刻更新
    boolean tick(int range,boolean search) {
        if (visitor!=null && (!visitor.isAlive() || visitor.isSpectator() || visitor.level()!=host.level()
                || host.distanceToSqr(visitor)>range*range)) clear();
        if (visitor==null && search)
            visitor=host.level().getNearestPlayer(host.getX(),host.getY(),host.getZ(),range,p->p.isAlive() && !p.isSpectator());
        if (visitor==null) return false;
        if (requireSight && !host.hasLineOfSight(visitor)) {
            clear();
            return false;
        }
        host.getLookControl().setLookAt(visitor,30,pitch);
        return true;
    }
}
