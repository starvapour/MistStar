package cn.miststar;

import java.util.Comparator;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

final class FishSnatch {
    private ItemEntity target;
    private ServerPlayer angler;
    private int until;

    private static FishSnatch hunt(Mob bird) {
        if (bird instanceof Wildlife.Auk auk) return auk.snatch;
        if (bird instanceof PolarGull gull) return gull.snatch;
        if (bird instanceof SeaCrow crow) return crow.snatch;
        return null;
    }

    private static boolean free(Mob bird) {
        return bird.isAlive() && !bird.isBaby() && !bird.isNoAi() && !bird.isPassenger()
                && !bird.isLeashed() && bird.getMainHandItem().isEmpty() && bird.hurtTime == 0
                && !(bird instanceof Wildlife.Auk auk && auk.jetting());
    }

    static boolean small(ItemStack stack) {
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id.getNamespace().equals("miststar") && switch (id.getPath()) {
            case "leaper", "baitfish_raw", "raw_mudstripe_fillet", "silver_bream", "sevenstripe_fish", "flamefish" -> true;
            default -> false;
        };
    }

    static void offer(ServerPlayer player, ItemEntity drop) {
        if (!small(drop.getItem()) || player.getRandom().nextInt(4) != 0) return;
        // 同一尾鱼只招来一只鸟，鸟群数量不增加抢鱼概率
        var world = player.serverLevel();
        var birds = world.getEntitiesOfClass(Mob.class, drop.getBoundingBox().inflate(10),
                bird -> hunt(bird) != null && hunt(bird).target == null && free(bird)
                        && bird.distanceToSqr(drop) <= 100 && bird.hasLineOfSight(drop));
        birds.stream().min(Comparator.comparingDouble(bird -> bird.distanceToSqr(drop))).ifPresent(bird -> {
            var pursuit = hunt(bird);
            pursuit.target = drop;
            pursuit.angler = player;
            pursuit.until = bird.tickCount + 25;
            drop.setPickUpDelay(10);
        });
    }

    Vec3 approach(Mob bird) {
        if (target == null) return null;
        if (free(bird) && target.isAlive() && target.level() == bird.level() && angler.level() == bird.level()
                && !angler.isRemoved() && bird.tickCount < until && small(target.getItem()) && bird.hasLineOfSight(target)) {
            Vec3 delta = target.position().subtract(bird.position());
            if (delta.lengthSqr() > .56) return delta.normalize().scale(.77);
            // 接触时才转移一份实体物品，装备槽负责保存、同步和死亡掉落
            var stack = target.getItem();
            bird.setItemSlot(EquipmentSlot.MAINHAND, stack.copyWithCount(1));
            bird.setDropChance(EquipmentSlot.MAINHAND, 2F);
            bird.setPersistenceRequired();
            if (stack.getCount() == 1) target.discard();
            else target.setItem(stack.copyWithCount(stack.getCount() - 1));
            Wildlife.award(angler, "fish_snatch");
        }
        target = null;
        angler = null;
        return null;
    }
}
