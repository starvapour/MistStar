package cn.miststar;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
final class StarCombat {
    private static final String[] BANES={"land_bane","sea_bane","sky_bane","cosmos_bane"};

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void prepare(AttackEntityEvent event) {
        if (event.getTarget() instanceof FlowingCrystal crystal && crystal.level() instanceof ServerLevel)
            crystal.prepareStrike(event.getEntity());
    }

    private static boolean direct(DamageSource source) {
        return CombatCounterplay.melee(source) || source.getDirectEntity() instanceof Projectile;
    }

    @SubscribeEvent(priority=EventPriority.HIGH)
    public static void strike(LivingIncomingDamageEvent event) {
        var target=event.getEntity();
        var source=event.getSource();
        if (!(target.level() instanceof ServerLevel w) || !direct(source) || event.getAmount()<=0) return;
        float amount=event.getAmount();
        // 流晶在受伤入口先用蓄力值判定晶壳，不能在此重复计入四界增伤
        if (!(target instanceof FlowingCrystal)) {
            int realm=Survey.realm(target);
            int bane=realm<0?0:StarEnchantments.level(source,BANES[realm]);
            int sky=realm==2?bane:StarEnchantments.level(source,"sky_bane");
            if (sky>0) {
                if (target instanceof FlyingMob || target.isFallFlying() || target instanceof FlyingAnimal f && f.isFlying()
                        || target instanceof Mob mob && (DiveCombat.handles(mob) || mob.isNoGravity() && !mob.isInWater()))
                    bane=sky;
                if (source.getDirectEntity() instanceof Projectile && !target.onGround() && !target.isInWaterOrBubble()
                        && !target.isInLava() && !target.onClimbable()) DiveCombat.press(target,source.getEntity());
            }
            amount+=2.5f*bane;
        }
        int ward=StarEnchantments.level(source,"night_ward");
        if (ward>0 && (DayNightEcology.night(w) || w.getMaxLocalRawBrightness(target.blockPosition())<=7))
            amount+=2*ward;
        event.setAmount(amount);
    }

    // 护甲结算后按剩余生命计算直接伤害上限，预留下一步由伤害吸收抵扣的部分
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void mercy(LivingDamageEvent.Pre event) {
        var target=event.getEntity();
        if (target.level() instanceof ServerLevel && direct(event.getSource())
                && StarEnchantments.level(event.getSource(),"mercy_edge")>0)
            event.setNewDamage(Math.min(event.getNewDamage(),target.getAbsorptionAmount()+Math.max(0,target.getHealth()-1)));
    }
}
