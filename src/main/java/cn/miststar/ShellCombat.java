package cn.miststar;

import java.util.WeakHashMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
final class ShellCombat {
    private static final double FRONT=Math.cos(Math.toRadians(110));
    private static final WeakHashMap<Mob,ShellCombat> shells=new WeakHashMap<>();
    private int cracked,soft,ready,launch,exposed;
    private Vec3 heading;

    static boolean armored(Mob mob) {
        return mob instanceof Wildlife.Stonehide || mob instanceof PlainsHunter
                || mob instanceof AncientDrillCrab || mob instanceof Waveblade;
    }

    private static ShellCombat state(Mob mob) { return shells.computeIfAbsent(mob,m->new ShellCombat()); }

    static boolean stunned(Mob mob) {
        var s=shells.get(mob);
        return s!=null && mob.tickCount<s.cracked;
    }

    static boolean vulnerable(Mob mob) {
        var s=shells.get(mob);
        return s!=null && mob.tickCount<Math.max(s.cracked,s.exposed);
    }

    static boolean busy(Mob mob) {
        if (!armored(mob) || mob.level().isClientSide) return false;
        var s=shells.get(mob);
        return s!=null && (mob.tickCount<s.cracked || s.heading!=null);
    }

    static boolean crack(Mob mob) {
        if (!armored(mob) || !(mob.level() instanceof ServerLevel w) || !DayNightEcology.active(w)) return false;
        var s=state(mob);
        if (stunned(mob)) return false;
        s.heading=null;
        s.cracked=mob.tickCount+100;
        s.ready=s.cracked+25;
        mob.getNavigation().stop();
        mob.playSound(SoundEvents.TURTLE_EGG_CRACK,1,.7f);
        w.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,Blocks.CALCITE.defaultBlockState()),
                mob.getX(),mob.getY(.65),mob.getZ(),30,mob.getBbWidth()*.36,.35,mob.getBbWidth()*.36,.15);
        return true;
    }

    private static void soften(Wildlife.Stonehide boar) {
        var s=state(boar);
        // 持续淋湿只续软化窗口，避免雨中永久眩晕
        if (boar.tickCount>=s.soft) {
            crack(boar);
            boar.playSound(SoundEvents.FIRE_EXTINGUISH,.65f,1.45f);
            ((ServerLevel)boar.level()).sendParticles(ParticleTypes.SPLASH,boar.getX(),boar.getY(.8),boar.getZ(),18,.4,.25,.4,.1);
        }
        s.soft=boar.tickCount+120;
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void splash(ProjectileImpactEvent event) {
        if (!(event.getProjectile() instanceof ThrownPotion potion) || !(potion.level() instanceof ServerLevel w)
                || !DayNightEcology.active(w) || event.isCanceled()) return;
        var item=potion.getItem();
        if (!item.is(Items.SPLASH_POTION) || !item.getOrDefault(DataComponents.POTION_CONTENTS,PotionContents.EMPTY).is(Potions.WATER)) return;
        var pos=event.getRayTraceResult().getLocation();
        for (var boar:w.getEntitiesOfClass(Wildlife.Stonehide.class,new AABB(pos,pos).inflate(4,2,4)))
            if (boar.distanceToSqr(pos)<16) soften(boar);
    }

    static float hit(Mob mob,DamageSource source,float amount) {
        if (!armored(mob) || !(mob.level() instanceof ServerLevel w) || !DayNightEcology.active(w)) return amount;
        if (mob instanceof Wildlife.Stonehide boar && (boar.isInWater() || LocalWeather.wet(w,boar.blockPosition()))) soften(boar);
        var s=state(mob);
        int breaker=StarEnchantments.level(source,"shell_breaker");
        // 裂甲只打开短暂的易伤窗口，不延长撞击或淋湿造成的硬直
        boolean vulnerable=vulnerable(mob);
        if (breaker>=3) s.exposed=mob.tickCount+40;
        if (vulnerable) return amount*1.35f;
        if (source.is(DamageTypeTags.IS_PROJECTILE) && amount>=8 && crack(mob)) return amount*1.35f;
        if (!CombatCounterplay.melee(source)) return amount;
        var attacker=(LivingEntity)source.getDirectEntity();
        // 巨蟹横向行进，模型前缘与寻路朝向相差九十度
        var front=Vec3.directionFromRotation(0,mob.yBodyRot-(mob instanceof AncientDrillCrab?90:0));
        var dir=attacker.position().subtract(mob.position()).multiply(1,0,1).normalize();
        // 激流可以由副手三叉戟发动，不能借主手斧的破壳效果。
        var weapon=source.getWeaponItem();
        if (front.dot(dir)<FRONT || amount>=7 && weapon!=null && weapon.is(ItemTags.AXES)) {
            crack(mob);
            return amount*1.35f;
        }
        if (mob.tickCount<s.soft || breaker>=3) return amount;
        var point=mob.getBoundingBox().getCenter().add(dir.scale(mob.getBbWidth()*.5));
        mob.playSound(SoundEvents.SHIELD_BLOCK,.78f,1.55f);
        w.sendParticles(ParticleTypes.ELECTRIC_SPARK,point.x,point.y,point.z,12,.14,.18,.14,.12);
        float penetration=breaker==2?.75f:breaker==1?.45f:0;
        return amount*(1-.45f*(1-penetration));
    }

    static void tick(Mob mob) {
        if (!armored(mob)) return;
        if (mob instanceof Wildlife.Stonehide boar && (boar.isInWater() || (mob.tickCount+mob.getId())%10==0
                && LocalWeather.wet((ServerLevel)mob.level(),mob.blockPosition()))) soften(boar);
        var s=state(mob);
        if (stunned(mob)) {
            if (mob.tickCount%8==0) ((ServerLevel)mob.level()).sendParticles(ParticleTypes.CRIT,
                    mob.getX(),mob.getY(1),mob.getZ(),4,.35,.12,.35,.02);
            return;
        }
        // 平原追猎者已有气囊、驯服与冲刺状态机
        if (mob instanceof PlainsHunter || mob.tickCount<s.ready) return;
        var target=mob.getTarget();
        if (!MiststarAggro.wild(mob) || mob.hasEffect(Conditions.shock()) || mob.isVehicle()
                || target==null || !target.isAlive() || target.level()!=mob.level()
                || target instanceof Player p && !MiststarAggro.eligible(mob,p)) {
            s.heading=null;
            return;
        }
        if (s.heading==null) {
            if (mob instanceof AncientDrillCrab crab && (!mob.isInWater() || !target.isInWater() || crab.active() || crab.depth()>0)
                    || mob instanceof Waveblade blade && blade.stance()!=Waveblade.REST) return;
            var dir=target.position().subtract(mob.position());
            if (dir.horizontalDistance()<mob.getBbWidth()*.5+2.2 || dir.horizontalDistance()>12
                    || Math.abs(dir.y)>2 || !mob.hasLineOfSight(target)) return;
            s.heading=dir.multiply(1,0,1).normalize();
            s.launch=mob.tickCount+14;
            mob.playSound(SoundEvents.RAVAGER_ROAR,.55f,1.35f);
        }
        mob.getNavigation().stop();
        if (mob.tickCount<s.launch && mob.tickCount%2==0)
            ((ServerLevel)mob.level()).sendParticles(ParticleTypes.CRIT,mob.getX(),mob.getY(.8),mob.getZ(),5,.35,.2,.35,.05);
    }

    static boolean travel(Mob mob) {
        if (!busy(mob)) return false;
        var s=state(mob);
        var dir=s.heading;
        boolean rush=dir!=null && mob.tickCount>=s.launch;
        if (dir!=null) {
            float yaw=(float)Math.toDegrees(Math.atan2(-dir.x,dir.z))+(mob instanceof AncientDrillCrab?90:0);
            mob.setYRot(yaw);
            mob.yBodyRot=mob.yHeadRot=yaw;
        }
        var step=rush?dir.scale(mob instanceof AncientDrillCrab?.48:.72):Vec3.ZERO;
        mob.move(MoverType.SELF,step.add(0,mob.getDeltaMovement().y,0));
        mob.setDeltaMovement(0,mob.isInWater()?0:(mob.getDeltaMovement().y-.08)*.98,0);
        if (!rush) return true;
        var target=mob.getTarget();
        if (mob.horizontalCollision) crack(mob);
        else if (target!=null && mob.getBoundingBox().inflate(.4).intersects(target.getBoundingBox()) && mob.hasLineOfSight(target)) {
            s.heading=null;
            s.ready=mob.tickCount+70;
            if (target.hurt(mob.damageSources().mobAttack(mob),CombatTiers.damage(mob))) target.knockback(.85,-dir.x,-dir.z);
        } else if (mob.tickCount>=s.launch+16) {
            s.heading=null;
            s.ready=mob.tickCount+55;
        }
        return true;
    }
}
