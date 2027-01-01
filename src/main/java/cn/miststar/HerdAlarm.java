package cn.miststar;

import java.util.EnumSet;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.phys.Vec3;

// 记住遇险时的位置，脱离危险后不再追踪袭击者。传警只由实际受击者或被捕食者发起
final class HerdAlarm extends Goal {
    private final PathfinderMob animal;
    private final double speed;
    private final int distance;
    private int until, nextPath, quietUntil;
    private Vec3 danger, destination;

    HerdAlarm(PathfinderMob animal, double speed, int distance) {
        this.animal = animal;
        this.speed = speed;
        this.distance = distance;
        setFlags(EnumSet.of(Flag.MOVE));
    }

    boolean alert() { return danger!=null && animal.tickCount < until; }

    void startle(Vec3 from, int duration) {
        if (!animal.isEffectiveAi() || animal.isPassenger() || animal.isVehicle()) return;
        danger = from;
        until = animal.tickCount + duration;
    }

    // 同一轮警戒最多唤起八个同类。邻居不会二次传播，寻路分摊到后续各刻
    void warn(Vec3 from) {
        if (animal.tickCount < quietUntil || animal.isNoAi()) return;
        quietUntil = animal.tickCount + 40;
        startle(from, 65);
        if (animal instanceof Wildlife.Bellhart) return;
        for (var mate : EcologyLink.nearby(animal, animal.getClass(), distance,
                other -> other.getType() == animal.getType() && !other.isNoAi() && !other.isLeashed(), 8)) {
            HerdAlarm other = of(mate);
            if (other == null || other.alert() || !animal.hasLineOfSight(mate)) continue;
            other.startle(from, 48);
            other.nextPath = mate.tickCount + (mate.getId() & 7);
        }
    }

    static HerdAlarm of(Mob mob) {
        return switch (mob) {
            case Wildlife.Sunback grazer -> grazer.alarm;
            case Wildlife.Leafback leaf -> leaf.alarm;
            case Wildlife.Bellhart deer -> deer.alarm;
            case Understory small -> small.alarm;
            case OceanStock stock -> stock.alarm;
            default -> null;
        };
    }

    private boolean fleeing() {
        return alert() && !animal.isOnFire() && !animal.isInWater() && !animal.isLeashed()
                && !animal.isVehicle() && !animal.isPassenger()
                && !(animal instanceof Wildlife.Leafback leaf && leaf.sheltered())
                && animal.distanceToSqr(danger) < distance * distance;
    }

    @Override public boolean canUse() {
        if (!fleeing() || animal.tickCount < nextPath) return false;
        nextPath = animal.tickCount + 14;
        int reach = Math.min(distance, 9);
        var here = animal.blockPosition();
        if (!animal.level().hasChunksAt(here.offset(-reach, 0, -reach), here.offset(reach, 0, reach))) return false;
        destination = LandRandomPos.getPosAway(animal, reach, 3, danger);
        return destination != null && destination.distanceToSqr(danger) > animal.distanceToSqr(danger);
    }

    @Override public void start() {
        animal.getNavigation().moveTo(destination.x, destination.y, destination.z, speed);
    }

    @Override public boolean canContinueToUse() { return fleeing() && !animal.getNavigation().isDone(); }
    @Override public void stop() { animal.getNavigation().stop(); }
}
