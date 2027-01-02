package cn.miststar;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.enchanting.EnchantedEntityLootEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

// 仅收线这一击借用抢夺，不改玩家装备、断线后的普通战斗或同刻其他死亡的掉落。
@EventBusSubscriber(modid="miststar")
final class LandingLoot extends DamageSource {
    static final int LOOTING=3;
    private final Mob catchMob;
    private boolean died;

    private LandingLoot(ServerPlayer p,Mob m) {
        super(p.damageSources().playerAttack(p).typeHolder(),p);
        catchMob=m;
    }

    static boolean land(ServerPlayer p,Mob m) {
        if (!m.isAlive() || m.isInvulnerable() || m.hasCustomName() || m.isLeashed()
                || m.isPassenger() || m.isVehicle() || m.isBaby() || Husbandry.isYoung(m)
                || m instanceof OwnableEntity pet && pet.getOwnerUUID()!=null
                || !p.serverLevel().mayInteract(p,m.blockPosition())) return false;
        var hit=new LandingLoot(p,m);
        m.hurt(hit,Math.max(100,(m.getMaxHealth()+m.getAbsorptionAmount())*100));
        return hit.died && m.isDeadOrDying();
    }

    boolean landed(Mob m) {
        if (m!=catchMob) return false;
        died=true;
        return true;
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void bonus(EnchantedEntityLootEvent e) {
        if (e.getDamageSource() instanceof LandingLoot hit && hit.catchMob==e.getEntity()
                && e.getEnchantment().is(Enchantments.LOOTING)) e.setEnchantmentLevel(LOOTING);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void collect(LivingDropsEvent e) {
        if (!(e.getSource() instanceof LandingLoot hit) || hit.catchMob!=e.getEntity()
                || !(hit.getEntity() instanceof ServerPlayer p)) return;
        for (var drop:e.getDrops()) deliver(p,drop.getItem());
        e.getDrops().clear();
    }

    static void deliver(ServerPlayer p,ItemStack stack) {
        var inv=p.getInventory();
        while (!stack.isEmpty()) {
            int slot=inv.getSlotWithRemainingSpace(stack);
            if (slot<0) slot=inv.getFreeSlot();
            if (slot<0) break;
            // 创造模式的 add 会吞掉装不下的部分，每次只投递当前槽能容纳的数量。
            int n=Math.min(stack.getCount(),Math.min(inv.getMaxStackSize(),stack.getMaxStackSize())-inv.getItem(slot).getCount());
            if (n<=0) break;
            var part=stack.copyWithCount(n);
            inv.add(slot,part);
            if (part.getCount()>=n) break;
            stack.shrink(n-part.getCount());
        }
        if (stack.isEmpty()) return;
        var overflow=new ItemEntity(p.level(),p.getX(),p.getY(),p.getZ(),stack);
        overflow.setDeltaMovement(Vec3.ZERO);
        p.serverLevel().addFreshEntity(overflow);
    }
}
