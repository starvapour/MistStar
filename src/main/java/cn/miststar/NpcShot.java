package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class NpcShot {
    private final LanxingNpc npc;
    private final Player target;
    private final float damageMultiplier;
    private final ParticleOptions trail;
    private final double gravity;
    private Vec3 pos, velocity;
    private int remaining;

    NpcShot(LanxingNpc npc, Player target, float damageMultiplier) {
        this.npc = npc;
        this.target = target;
        this.damageMultiplier = damageMultiplier;
        if (npc.role().cityGuard()) {
            boolean launcher = npc.role() == NpcRole.XIHAI_PATROL;
            trail = launcher ? ParticleTypes.BUBBLE : ParticleTypes.CRIT;
            gravity = 0;
            var start = shoulder(npc, target);
            var center = target.getBoundingBox().getCenter();
            var delta = center.subtract(start);
            // 贴身发射时起点留在目标前方，弹丸出膛后不再跟踪
            pos = start.add(delta.normalize().scale(Math.min(launcher ? .8 : .82, delta.length() * .5)));
            delta = center.subtract(pos);
            remaining = Math.max(1, (int)Math.ceil(delta.length() / (launcher ? 3.5 : 5)));
            velocity = delta.scale(1.0 / remaining);
            var level = (ServerLevel)npc.level();
            if (launcher) {
                npc.playSound(SoundEvents.TRIDENT_THROW.value(), .7F, 1.6F);
                level.sendParticles(ParticleTypes.BUBBLE, pos.x, pos.y, pos.z, 7, .06, .06, .06, .045);
            } else {
                npc.playSound(SoundEvents.FIREWORK_ROCKET_BLAST, 1.3F, 1.6F);
                level.sendParticles(ParticleTypes.SMALL_FLAME, pos.x, pos.y, pos.z, 6, .05, .05, .05, .025);
                level.sendParticles(ParticleTypes.SMOKE, pos.x, pos.y, pos.z, 10, .08, .08, .08, .045);
            }
            return;
        }
        trail = new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(switch (npc.role()) {
            case XIHAI_ATTENDANT -> Items.IRON_NUGGET;
            case QIYUE_SENTINEL, QIYUE_SCOUT -> Items.BONE;
            case QIYUE_FORAGER -> Items.SNOWBALL;
            case HENGGUANG_PHYSICIAN -> Items.GLASS_BOTTLE;
            default -> throw new IllegalArgumentException(npc.role().id);
        }));
        double speed = switch (npc.role()) {
            case XIHAI_ATTENDANT -> 3.5;
            case QIYUE_SENTINEL, QIYUE_SCOUT -> 2;
            default -> 1.4;
        };
        // 只在出手时按预计飞行时间补偿下坠，目标可以侧移躲避
        pos = npc.getEyePosition();
        Vec3 delta = target.getBoundingBox().getCenter().subtract(pos);
        remaining = Math.max(1, (int)Math.ceil(delta.length() / speed));
        gravity = speed < 2 ? .07 : .03;
        velocity = delta.scale(1.0 / remaining).add(0, gravity * (remaining - 1) / 2, 0);
    }

    private static Vec3 shoulder(LanxingNpc npc, Player target) {
        var right = target.position().subtract(npc.position()).cross(new Vec3(0, 1, 0)).normalize();
        if (npc.role() == NpcRole.XIHAI_PATROL) return npc.getEyePosition().add(0, -.42, 0).add(right.scale(.48));
        return npc.getEyePosition().add(0, -.16, 0).add(right.scale(.13));
    }

    static boolean clearLane(LanxingNpc npc, Player target) {
        var from = shoulder(npc, target);
        var to = target.getBoundingBox().getCenter();
        // 从握点起算，避免武器前端越过窗台或近身行人
        return npc.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, npc))
                .getType() == HitResult.Type.MISS && !bystander(npc, target, from, to);
    }

    private static boolean bystander(LanxingNpc npc, Player target, Vec3 from, Vec3 to) {
        // 昕羽悬浮时头部高于通行碰撞箱，守卫也要避让
        var area = new AABB(from, to).inflate(.05).expandTowards(0, -LanxingNpc.HOVER_BASE - .08, 0);
        for (var other : npc.level().getEntitiesOfClass(LivingEntity.class, area,
                e -> e != npc && e != target && e.isAlive() && !e.isSpectator())) {
            var box = other.getBoundingBox().inflate(.05);
            if (other instanceof LanxingNpc resident && resident.role().race.equals("xinyu"))
                box = box.expandTowards(0, resident.hoverHeight(1), 0);
            if (box.contains(from) || box.clip(from, to).isPresent()) return true;
        }
        return false;
    }

    boolean tick() {
        ServerLevel level = (ServerLevel)npc.level();
        Vec3 end = pos.add(velocity);
        if (!level.hasChunkAt(BlockPos.containing(end))) return true;
        // 先截断遮挡，再用这一段弹道与攻击者的实际碰撞箱求交
        var wall = level.clip(new ClipContext(pos, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, npc));
        var box = target.getBoundingBox();
        Vec3 hit = box.contains(pos) ? pos : box.clip(pos, wall.getLocation()).orElse(null);
        Vec3 stop = hit == null ? wall.getLocation() : hit;
        if (npc.role().cityGuard() && bystander(npc, target, pos, stop)) return true;
        for (int i = 1; i <= 3; i++) {
            Vec3 p = pos.lerp(stop, i / 3.0);
            level.sendParticles(trail, p.x, p.y, p.z, 1, .01, .01, .01, 0);
        }
        if (hit != null) {
            impact();
            return true;
        }
        pos = end;
        velocity = velocity.add(0, -gravity, 0);
        return wall.getType() != HitResult.Type.MISS || --remaining == 0;
    }

    private void impact() {
        if (npc.role() == NpcRole.XIHAI_PATROL) {
            // 水下弹射器仅在命中处放电，沿用电击状态的绝缘与稳流判定
            var level = (ServerLevel)npc.level();
            level.playSound(null, target.blockPosition(), WildSound.SHOCK.sound(), npc.getSoundSource(), .7F, 1.3F);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getY(.5), target.getZ(), 12, .22, .32, .22, .06);
            Conditions.shock(target, npc, 30);
            return;
        }
        var source = npc.role() == NpcRole.QIYUE_GUARD ? npc.damageSources().mobProjectile(npc, npc)
                : npc.damageSources().mobAttack(npc);
        switch (npc.role()) {
            case XIHAI_ATTENDANT -> {
                // 给困难难度的伤害增幅预留余量，残血时只施加麻醉
                float damage = Math.min(2 * damageMultiplier, (target.getHealth() - 1) / 1.5F);
                if (damage > 0) target.hurt(source, damage);
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 1), npc);
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 1), npc);
            }
            case QIYUE_GUARD, QIYUE_SENTINEL -> target.hurt(source, 7 * damageMultiplier);
            case QIYUE_SCOUT -> target.hurt(source, 5 * damageMultiplier);
            case QIYUE_FORAGER -> {
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 2), npc);
                target.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 100, 0), npc);
            }
            case HENGGUANG_PHYSICIAN -> {
                target.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 1), npc);
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 1), npc);
                target.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 100, 0), npc);
            }
        }
    }
}
