package cn.miststar;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
public final class ElectricCombat {
    private static final Map<Mob,Charge> pulses=new WeakHashMap<>();
    private static final java.util.Set<DamageSource> grounded=new java.util.HashSet<>();
    private static final class Charge {
        int target,windup,cooldown;
    }

    @SubscribeEvent
    public static void meal(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof Player p) || !(p.level() instanceof ServerLevel world)) return;
        var meal=event.getItem();
        if (meal.is(Wildlife.get("cooked_stonehide")) || meal.is(Wildlife.get("cooked_cavern_mantis_crab"))
                || meal.is(Wildlife.get("cooked_hong_turtle"))) p.addEffect(new MobEffectInstance(Conditions.ward(),1200));
        if (!meal.is(Wildlife.get("leaper_chowder"))
                || !meal.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getBoolean("MiststarAurora")) return;
        p.addEffect(new MobEffectInstance(Conditions.polar(),600));
        p.addEffect(new MobEffectInstance(Conditions.keen(),600));
        insulation(world,p);
    }

    static boolean insulated(LivingEntity target) {
        return target.hasEffect(Conditions.polar()) || target.getOffhandItem().is(Wildlife.get(DullSedge.LEAF));
    }

    static boolean resistant(Player p) {
        return insulated(p) || StarEnchantments.armor(p,"arc_grounding")>0;
    }

    private static void insulation(ServerLevel world,Player player) {
        world.sendParticles(ParticleTypes.WAX_OFF,player.getX(),player.getY(.55),player.getZ(),16,.36,.55,.36,.04);
        world.playSound(null,player.blockPosition(),SoundEvents.AMETHYST_BLOCK_CHIME,net.minecraft.sounds.SoundSource.PLAYERS,.9f,1.6f);
    }

    static void warn(Mob mob,Vec3 origin,int left) {
        if (left==15) mob.playSound(SoundEvents.TRIDENT_THUNDER.value(),.25f,1.9f);
        if (left%3!=0) return;
        ((ServerLevel)mob.level()).sendParticles(ParticleTypes.ELECTRIC_SPARK,origin.x,origin.y,origin.z,
                10-left/3,.22,.16,.22,.045);
    }

    // 简单难度先对玩家受到的攻击做非线性修正，抗电在修正后、护甲结算前生效
    @SubscribeEvent
    public static void reduce(LivingIncomingDamageEvent event) {
        var victim=event.getEntity();
        var source=event.getSource();
        if (victim.level().isClientSide || !grounded.contains(source) && !source.is(MistDamage.STORM_CORE.key)
                && !source.is(MistDamage.GLIMMER_BARBS.key) && !(source.getDirectEntity() instanceof AuroraFish)
                && !(source.getDirectEntity() instanceof StormBell) && !(source.getDirectEntity() instanceof Wildlife.Volt)) return;
        int arc=StarEnchantments.armor(victim,"arc_grounding");
        event.setAmount(event.getAmount()*(arc>=2?.2f:insulated(victim)?.25f:arc==1?.55f:1));
    }

    static boolean strike(Mob mob,LivingEntity victim,DamageSource source,float damage,int duration) {
        var world=(ServerLevel)mob.level();
        boolean insulated=victim instanceof Player p && CombatCounterplay.hasElectricResistance(p);
        mob.playSound(WildSound.SHOCK.sound(),.85f,1.15f);
        world.sendParticles(ParticleTypes.ELECTRIC_SPARK,victim.getX(),victim.getY(.55),victim.getZ(),16,.3,.34,.3,.06);
        grounded.add(source);
        try {
            if (!victim.hurt(source,damage)) return false;
        } finally {
            grounded.remove(source);
        }
        if (insulated) insulation(world,(Player)victim);
        Conditions.shock(victim,mob,duration);
        return true;
    }

    static boolean handles(Mob mob) {
        return mob instanceof AbyssFish fish && fish.eel() || mob instanceof HandInsect || mob instanceof MirrorSnake
                || mob instanceof PrismBeetle || mob instanceof WheelfaceBeast || mob instanceof Wildlife.Volt;
    }

    // 镜蛇、电驰兽与两种光束猎手在既有攻击动作中蓄电
    static void tick(Mob mob) {
        if (!(mob instanceof HandInsect || mob instanceof AbyssFish eel && eel.eel())) return;
        var victim=mob.getTarget();
        if (victim==null && !pulses.containsKey(mob)) return;
        var pulse=pulses.computeIfAbsent(mob,m->new Charge());
        if (pulse.cooldown>0) { pulse.cooldown--; return; }
        if (victim==null || !victim.isAlive() || victim.level()!=mob.level() || mob.isAlliedTo(victim)
                || victim instanceof Player p && !MiststarAggro.eligible(mob,p) || mob.hasEffect(Conditions.shock())
                || mob instanceof HandInsect hand && !hand.canPulse() || mob instanceof AbyssFish && !mob.isInWater()) {
            pulses.remove(mob);
            return;
        }
        boolean aquatic=mob instanceof AbyssFish;
        var from=mob.getBoundingBox().getCenter();
        var to=victim.getBoundingBox().getCenter();
        mob.getLookControl().setLookAt(victim,45,45);
        if (mob.distanceToSqr(victim)>(aquatic?25:9) || !mob.hasLineOfSight(victim)) {
            pulse.windup=0;
            if (aquatic) ((AbyssFish)mob).chase(to.subtract(from));
            else if (mob.tickCount%10==0) mob.getNavigation().moveTo(victim,1.2);
            return;
        }
        mob.getNavigation().stop();
        if (pulse.windup==0 || pulse.target!=victim.getId()) {
            pulse.target=victim.getId();
            pulse.windup=15;
        } else if (--pulse.windup==0) {
            for (int i=1;i<10;i++) {
                var point=from.lerp(to,i*.1);
                ((ServerLevel)mob.level()).sendParticles(ParticleTypes.ELECTRIC_SPARK,point.x,point.y,point.z,2,.06,.06,.06,.01);
            }
            strike(mob,victim,mob.damageSources().mobAttack(mob),CombatTiers.damage(mob),30);
            pulse.cooldown=aquatic?45:35;
            return;
        }
        warn(mob,from,pulse.windup);
    }
}
