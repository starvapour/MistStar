package cn.miststar;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;

final class StasisBosses {
    private StasisBosses() {}

    static boolean allowed(LivingEntity mob) {
        return !BossAdmin.active(mob)
                && !(mob instanceof ColdflameMistbird bird && bird.swarm!=null)
                && !(mob instanceof Ruststone rs && rs.combatAvatar())
                && !(mob instanceof Changming cm && cm.isClone());
    }

    // 只改罐内副本，捕获失败不得影响仍在继续的战斗
    static void snapshot(LivingEntity mob,CompoundTag data) {
        if (mob instanceof Changming c) {
            data.remove("InterruptedBattle");
            data.putInt("StasisAction",c.action());
        } else if (mob instanceof Xinglan x) {
            data.remove("InterruptedBattle");
            data.putInt("StasisAction",x.action());
            if (x.formal()) data.putLong("StasisAnchor",x.blockPosition().asLong());
        }
    }

    static void taken(ServerLevel level,LivingEntity mob) {
        if (mob instanceof Changming c) c.captured(level);
        else if (mob instanceof Xinglan x) x.captured(level);
    }

    static void released(ServerLevel level,LivingEntity mob) {
        if (mob instanceof Changming c) c.released();
        else if (mob instanceof Xinglan x) x.released();
    }
}
