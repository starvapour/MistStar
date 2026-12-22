package cn.miststar;

import net.minecraft.core.particles.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
public final class CombatCounterplay {
    private CombatCounterplay() {}

    private static boolean active(Entity e) {
        return e.level() instanceof ServerLevel && DayNightEcology.active(e.level());
    }

    public static boolean crackShell(Mob mob) { return active(mob) && ShellCombat.crack(mob); }
    public static boolean interruptDive(Mob mob) { return active(mob) && DiveCombat.interrupt(mob); }
    public static boolean interruptVolley(Mob mob) { return active(mob) && VolleyCombat.interrupt(mob); }
    public static boolean hasElectricResistance(Player p) { return ElectricCombat.resistant(p); }
    public static boolean hasWarmth(Player p) { return FrostCombat.warm(p); }
    public static boolean reveal(Mob mob) { return active(mob) && FrostCombat.reveal(mob); }

    @SubscribeEvent
    public static void tick(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof Mob mob) || !active(mob) || !mob.isAlive()) return;
        if (DiveCombat.handles(mob)) DiveCombat.tick(mob);
        else if (VolleyCombat.handles(mob)) VolleyCombat.tick(mob);
        else if (ElectricCombat.handles(mob)) ElectricCombat.tick(mob);
        else if (mob instanceof FrostShade) FrostCombat.tick(mob);
        else ShellCombat.tick(mob);
    }

    // 雪球等零伤弹丸不一定进入受伤事件
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void impact(ProjectileImpactEvent event) {
        if (!(event.getRayTraceResult() instanceof EntityHitResult hit) || !(hit.getEntity() instanceof Mob mob)
                || !active(mob)) return;
        DiveCombat.interrupt(mob,event.getProjectile().getOwner());
        VolleyCombat.interrupt(mob);
    }

    static boolean melee(DamageSource source) {
        return source.getDirectEntity() instanceof LivingEntity && source.getDirectEntity()==source.getEntity()
                && (source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK)
                || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO));
    }

    @SubscribeEvent
    public static void hurt(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || !active(mob) || event.getAmount()<=0) return;
        var source=event.getSource();
        float amount=event.getAmount();
        boolean ranged=source.getDirectEntity() instanceof Projectile || source.is(DamageTypeTags.IS_PROJECTILE);
        if (ranged) DiveCombat.interrupt(mob,source.getEntity());
        if (ranged || melee(source) && amount>=7) VolleyCombat.interrupt(mob);
        if (DiveCombat.stunned(mob)) amount*=1.3f;
        amount=ShellCombat.hit(mob,source,amount);
        event.setAmount(FrostCombat.hit(mob,source,amount));
    }

    // 在盾牌和护甲结算后施毒，间接伤害与反伤不会再次引发接触
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void contact(LivingDamageEvent.Post event) {
        var victim=event.getEntity();
        if (event.getNewDamage()<=0 || !active(victim) || !melee(event.getSource())) return;
        var attacker=(LivingEntity)event.getSource().getDirectEntity();
        if (victim instanceof FootmawDrake && attacker!=victim && attacker.isAlive()
                && !(attacker instanceof Player p && (p.isCreative() || p.isSpectator() || p.isBlocking()))) {
            attacker.hurt(MistDamage.ABYSSAL_VENOM.source(victim.level()),2);
            poison(attacker,victim,40);
        }
        if (attacker instanceof BlueSpineDrake || attacker instanceof GreenVineSnake
                || attacker instanceof TripodMantid || attacker instanceof AmbushAnimal needle && !needle.gel())
            poison(victim,attacker,attacker instanceof AmbushAnimal?160:60);
    }

    private static void poison(LivingEntity victim,LivingEntity source,int ticks) {
        victim.addEffect(new MobEffectInstance(Conditions.venom(),ticks),source);
        victim.level().playSound(null,victim.blockPosition(),SoundEvents.SPLASH_POTION_BREAK,victim.getSoundSource(),.55f,1.35f);
        var mist=ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT,0xff9f57d0);
        ((ServerLevel)victim.level()).sendParticles(mist,victim.getX(),victim.getY(.6),victim.getZ(),16,.36,.3,.36,.04);
    }
}
