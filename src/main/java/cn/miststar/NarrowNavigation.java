package cn.miststar;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;

// NeoForge 的到达点按 (宽+1)/2 偏移，狭道中要对齐 Path 实际移动目标
class NarrowNavigation extends GroundPathNavigation {
    NarrowNavigation(Mob mob,Level level) { super(mob,level); }

    @Override protected void followThePath() {
        if (mob.getBbWidth()>=1 && !(mob instanceof Waveblade)) {
            super.followThePath();
            return;
        }
        var target=path.getNextEntityPos(mob);
        maxDistanceToWaypoint=.3f;
        if (Math.abs(mob.getY()-target.y)<1
                && mob.position().subtract(target).horizontalDistanceSqr()<=maxDistanceToWaypoint*maxDistanceToWaypoint)
            path.advance();
        doStuckDetection(getTempMobPos());
    }
}
