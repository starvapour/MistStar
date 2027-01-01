package cn.miststar;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;

final class NpcFlight {
    private static final int CAPACITY = 4;
    private final LanxingNpc npc;
    private int charge = CAPACITY, recovery, glide;
    private Vec3 away = Vec3.ZERO;
    private boolean flying;

    NpcFlight(LanxingNpc npc) { this.npc = npc; }

    boolean empty() { return charge == 0; }
    boolean flying() { return flying; }

    boolean discharge() {
        // 放电瞬间重新核对树冠与树干，离开供电范围后只能消耗自身储备
        if (npc.role() == NpcRole.XINYU_RESIDENT
                && NpcTravel.nearThunderwood((ServerLevel) npc.level(), npc.blockPosition(), 14)) charge = CAPACITY;
        if (empty()) return false;
        if (--charge == 0) glide = 36;
        return true;
    }

    void tick(Player target) {
        if (!npc.role().race.equals("xinyu")) return;
        flying = glide > 0 || target != null && !empty();
        if (glide > 0) {
            glide--;
            npc.getNavigation().stop();
            npc.fallDistance = 0;
            npc.defense.steer(away.scale(.32).add(0, -.085, 0));
            return;
        }
        if (target == null) {
            if (charge < CAPACITY && ++recovery >= 200) {
                charge++;
                recovery = 0;
            }
            return;
        }
        recovery = 0;
        away = npc.position().subtract(target.position()).multiply(1, 0, 1).normalize();
        if (empty()) return;
        npc.getNavigation().stop();
        npc.fallDistance = 0;
        // 从脚下探测实际地板，避免被树冠或室内屋顶抬高
        Vec3 feet = npc.position();
        var floor = npc.level().clip(new ClipContext(feet.add(0, .1, 0), feet.add(0, -5, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, npc));
        double lift = floor.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? -.085
                : Mth.clamp((floor.getLocation().y + 2.7 - feet.y) * .35, -.19, .3);
        double distance = npc.distanceTo(target);
        double radial = Mth.clamp((8 - distance) * .08, -.23, .26);
        double strafe = Math.sin(npc.tickCount * .07) * .12;
        npc.defense.steer(new Vec3(away.x * radial - away.z * strafe, lift, away.z * radial + away.x * strafe));
    }

    void save(CompoundTag tag) {
        if (!npc.role().race.equals("xinyu")) return;
        tag.putInt("XinyuCharge", charge);
        tag.putInt("XinyuRecovery", recovery);
    }

    void load(CompoundTag tag) {
        if (tag.contains("XinyuCharge")) charge = tag.getInt("XinyuCharge");
        recovery = tag.getInt("XinyuRecovery");
    }
}
