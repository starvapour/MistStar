package cn.miststar;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// 大型实体只需按可见轮廓注册一次，空白部位不抢占射线
interface BodySurface {
    LivingEntity entity();
    AABB extent();
    default boolean active() { return true; }
    default boolean intersects(AABB area) { return extent().intersects(area); }
    Vec3 clip(Vec3 from,Vec3 to,float padding);
    boolean inReach(Player player,double range);
}
