package cn.miststar;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
final class FieldEffects {
    private static final String EVADED="MiststarAmbushEvaded";

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !p.isAlive()) return;
        // 细雪每刻增加一点冻结，一级温脉只退回隔刻新增的那一点
        if (p.getTicksFrozen()>0) {
            int warmth=StarEnchantments.armor(p,"warm_vein");
            if (warmth>=2) p.setTicksFrozen(0);
            else if (warmth==1 && p.isInPowderSnow && p.tickCount%2==0) p.setTicksFrozen(p.getTicksFrozen()-1);
        }
        if (p.tickCount%10!=0) return;
        if (p.getOffhandItem().is(Wildlife.get(DullSedge.LEAF)))
            p.addEffect(new MobEffectInstance(Conditions.polar(),30,0,false,false,true));
        if (DayNightEcology.active(p.level()) && p.getArmorValue()>=15 || SiphonArmor.complete(p))
            p.addEffect(new MobEffectInstance(Conditions.ward(),30,0,false,false,true));
    }

    @SubscribeEvent
    public static void defend(LivingIncomingDamageEvent event) {
        var target=event.getEntity();
        var source=event.getSource();
        if (target.level().isClientSide || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || source.is(MoltenCore.RADIATION)) return;
        float amount=event.getAmount();
        if (amount>6 && target.hasEffect(Conditions.ward())) amount*=.55f;
        if (source.is(DamageTypeTags.IS_FALL) && target.hasEffect(Conditions.gale())) amount*=.5f;
        if (source.is(DamageTypes.FREEZE) || source.is(MistDamage.WISP_CHILL.key)
                || source.getDirectEntity() instanceof FrostShade) {
            int warmth=StarEnchantments.armor(target,"warm_vein");
            if (warmth>=2 && !(source.getDirectEntity() instanceof FrostShade)) amount=0;
            else if (warmth>0) amount*=.5f;
        }
        event.setAmount(amount);
    }

    @SubscribeEvent
    public static void resist(MobEffectEvent.Applicable event) {
        var effect=event.getEffectInstance().getEffect();
        var target=event.getEntity();
        if (effect.equals(Conditions.frost()) && StarEnchantments.armor(target,"warm_vein")>=2
                || effect.equals(Conditions.shock()) && (ElectricCombat.insulated(target)
                || StarEnchantments.armor(target,"arc_grounding")>=2)) event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
    }

    @SubscribeEvent
    public static void alert(MobEffectEvent.Added event) {
        if (event.getEffectInstance().getEffect().equals(Conditions.keen()) && event.getOldEffectInstance()==null)
            event.getEntity().getPersistentData().remove(EVADED);
    }

    @SubscribeEvent
    public static void hunt(LivingDeathEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer p && event.getEntity() instanceof Mob mob
                && MiststarAggro.NIGHT_HOSTILE.contains(DayNightEcology.id(mob))
                && StarEnchantments.level(event.getSource(),"night_ward")>0)
            p.addEffect(new MobEffectInstance(Conditions.keen(),600));
    }

    static void ambush(LivingEntity victim,LivingEntity hunter,MobEffectInstance slow) {
        if (victim.hasEffect(Conditions.keen()) && !victim.getPersistentData().getBoolean(EVADED)) {
            victim.getPersistentData().putBoolean(EVADED,true);
            return;
        }
        victim.addEffect(slow,hunter);
    }

    static boolean predator(Player viewer,Mob mob) {
        if (mob.distanceToSqr(viewer)>400 || !mob.isAlive() || mob.isAlliedTo(viewer) || !MiststarAggro.wild(mob)) return false;
        String id=DayNightEcology.id(mob);
        return MiststarAggro.HOSTILE.contains(id) || MiststarAggro.NIGHT_HOSTILE.contains(id)
                || MiststarAggro.TERRITORIAL.contains(id) && mob.getTarget()==viewer;
    }
}
