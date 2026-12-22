package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

final class NpcShot {
    private final LanxingNpc npc;
    private final Player target;
    private final float damageMultiplier;
    private final ItemParticleOption trail;
    private final double gravity;
    private Vec3 pos, velocity;
    private int remaining;

    NpcShot(LanxingNpc npc, Player target, float damageMultiplier) {
        this.npc = npc;
        this.target = target;
        this.damageMultiplier = damageMultiplier;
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

    boolean tick() {
        ServerLevel level = (ServerLevel)npc.level();
        Vec3 end = pos.add(velocity);
        if (!level.hasChunkAt(BlockPos.containing(end))) return true;
        // 先截断遮挡，再用这一段弹道与攻击者的实际碰撞箱求交
        var wall = level.clip(new ClipContext(pos, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, npc));
        var box = target.getBoundingBox();
        Vec3 hit = box.contains(pos) ? pos : box.clip(pos, wall.getLocation()).orElse(null);
        Vec3 stop = hit == null ? wall.getLocation() : hit;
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
        var source = npc.damageSources().mobAttack(npc);
        switch (npc.role()) {
            case XIHAI_ATTENDANT -> {
                // 给困难难度的伤害增幅预留余量，残血时只施加麻醉
                float damage = Math.min(2 * damageMultiplier, (target.getHealth() - 1) / 1.5F);
                if (damage > 0) target.hurt(source, damage);
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 1), npc);
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 1), npc);
            }
            case QIYUE_SENTINEL -> target.hurt(source, 7 * damageMultiplier);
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
