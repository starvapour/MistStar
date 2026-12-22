package cn.miststar;

import cn.miststar.HideArmor.Hide;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
public final class HideArmorEffects {
    @SubscribeEvent public static void defend(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var source=event.getSource();
        if (source.is(DamageTypeTags.BYPASSES_ARMOR) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (source.is(DamageTypeTags.IS_PROJECTILE) && Hide.STONEHIDE.complete(player))
            event.setAmount(event.getAmount()*.75f);
        else if (player.isInWater() && (source.is(DamageTypes.MOB_ATTACK) || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO)
                || source.is(DamageTypes.PLAYER_ATTACK)) && Hide.SWELLBACK_WHALE.complete(player))
            event.setAmount(event.getAmount()*.8f);
    }

    @SubscribeEvent public static void resist(MobEffectEvent.Applicable event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getEffectInstance().getEffect().equals(Conditions.shock())
                && Hide.VOLT_RUNNER.complete(player)) event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
    }

    @SubscribeEvent public static void brace(LivingKnockBackEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && player.isShiftKeyDown() && Hide.HONG_TURTLE.complete(player))
            event.setStrength(event.getStrength()*.65f);
    }

    @SubscribeEvent public static void breathe(LivingBreatheEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !event.canBreathe()
                || event.getRefillAirAmount()<=0 || player.isEyeInFluid(FluidTags.WATER)) return;
        int missing=player.getMaxAirSupply()-player.getAirSupply();
        if (missing>event.getRefillAirAmount() && Hide.ROOST.complete(player))
            event.setRefillAirAmount(Math.min(missing,event.getRefillAirAmount()+2));
    }

    @SubscribeEvent public static void conceal(LivingEvent.LivingVisibilityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getLookingEntity() instanceof Mob observer)
                || observer.getTarget()!=null || observer.getLastHurtByMob()==player || player.isSpectator() || player.isPassenger()
                || !player.onGround() || !player.isShiftKeyDown() || !Hide.BURROW_TRAP.complete(player)) return;
        // 潜入高草后只使用高草本身的更强隐蔽
        if (observer.distanceToSqr(player)>36 && PlanetEcology.nativeWorld(player.level()) && TallGrass.concealed(player)) return;
        event.modifyVisibility(.75);
    }
}
