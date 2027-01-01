package cn.miststar;

import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LightLayer;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
final class MiststarAggro {
    static final Set<String> NIGHT_HOSTILE=Set.of("white_ridge","silkbind_spider",TwinSawSerpent.ID,
            PrismBeetle.ID,CrookedTubeGnat.ID,JointclawMonkey.ID,FrostShade.ID,WheelfaceBeast.ID,HandInsect.ID,
            OceanSquid.SHATTER_ID,AbyssFish.EEL,Darkeye.ID,"night_cat",BurrowTrap.ID,
            SpearBeast.ID,Silkfoot.ID,"abyssal_lantern_squid",AmbushAnimal.GEL);
    static final Set<String> HOSTILE=Set.of(FootmawDrake.ID,"steppe_carapace_runner",MistjawDrake.ID,
            Ironwing.ID,BlueSpineDrake.ID,SkyReaper.ID,Dragonbird.ID,TripodMantid.ID,GreenVineSnake.ID,
            "ember_roller",MirrorSnake.ID,CavernMantisCrab.ID,AmbushAnimal.NEEDLE,CavitationEel.ID,
            Bladefin.ID,Conetooth.ID,Waveblade.ID);
    static final Set<String> TERRITORIAL=Set.of("stonehide",FishingBeast.ID,"taiji_bird",BonecrackerBird.ID,
            MottledPlainVulture.ID,PrismaticReefShark.ID,AncientDrillCrab.ID,EchoBasinWhale.ID,IceBurrower.ID,
            CascadeBarMouth.ID,RiffleGrappler.ID,RadiantScorpion.ID,CannonLobeFish.ID,Whiplash.ID);

    private static final java.util.Map<Mob,Integer> linked=new java.util.WeakHashMap<>();

    static boolean wild(Mob mob) {
        return !mob.isBaby() && !mob.isNoAi() && !mob.hasControllingPassenger()
                && !(mob instanceof TamableAnimal pet && pet.isTame())
                && !(mob instanceof PlainsHunter hunter && hunter.tame())
                && !(mob instanceof CavernMantisCrab crab && crab.domestic());
    }

    private static boolean retaliation(Mob mob,Player p) {
        return mob.getLastHurtByMob()==p && mob.tickCount-mob.getLastHurtByMobTimestamp()<=100;
    }

    static boolean eligible(Mob mob,Player p) {
        if (OutcastAggro.eligible(mob,p)) return true;
        var level=mob.level();
        if (!DayNightEcology.active(level) || level.getDifficulty()==Difficulty.PEACEFUL || !wild(mob)
                || p.level()!=level || !p.isAlive() || p.isCreative() || p.isSpectator() || mob.isAlliedTo(p)) return false;
        if (DiveCombat.tracking(mob,p) || VolleyCombat.tracking(mob,p)) return true;
        String id=DayNightEcology.id(mob);
        double d=mob.distanceToSqr(p);
        boolean night=DayNightEcology.night(level);
        if (NIGHT_HOSTILE.contains(id)) {
            if (mob instanceof CrookedTubeGnat && CrookedTubeGnat.repels(p)) return false;
            if (d>256) return false;
            if (mob instanceof OceanSquid squid && squid.lantern() || mob instanceof AmbushAnimal a && a.gel()) {
                if (!OceanSquid.waterTarget(p) || !night && !retaliation(mob,p)) return false;
            }
            if (retaliation(mob,p)) return true;
            double radius=16*(1-.15*StarEnchantments.level(p.getMainHandItem(),"night_ward"));
            if (d>radius*radius) return false;
            if (mob instanceof SpearBeast || mob instanceof BurrowTrap)
                return night;
            if (mob instanceof Wildlife.Night)
                return night && (d<=16 || p.getLookAngle().dot(mob.position().subtract(p.position()))<0);
            var pos=mob.blockPosition();
            return night || level.getBrightness(LightLayer.SKY,pos)<6 && level.getBrightness(LightLayer.BLOCK,pos)<8;
        }
        if (HOSTILE.contains(id)) {
            double radius=night?20.8:16;
            return d<=radius*radius || d<=576 && p.isInWater() && p.hasEffect(SkyReaper.scent())
                    && (mob instanceof Bladefin || mob instanceof CavitationEel || mob instanceof AmbushAnimal);
        }
        if (!TERRITORIAL.contains(id)) return false;
        if (mob instanceof PrismaticReefShark && !p.isInWater()) return false;
        if (d<=64 || d<=256 && (retaliation(mob,p) || p.hasEffect(HookedVine.roots()))) return true;
        return p.hasEffect(SkyReaper.scent()) && d<=(mob instanceof PrismaticReefShark?576:256);
    }

    // 旧有独立伏击和远程索敌同样遵守岚星节律
    static boolean allows(Mob mob,Player p) {
        return !DayNightEcology.active(mob.level()) || eligible(mob,p);
    }

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void protect(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof Player p) || !(event.getSource().getEntity() instanceof Mob mob)
                || !(mob.level() instanceof ServerLevel level) || !DayNightEcology.active(level)) return;
        String id=DayNightEcology.id(mob);
        if ((NIGHT_HOSTILE.contains(id) || HOSTILE.contains(id) || TERRITORIAL.contains(id))
                && (level.getDifficulty()==Difficulty.PEACEFUL || p.isCreative() || p.isSpectator()
                || NIGHT_HOSTILE.contains(id) && wild(mob) && !eligible(mob,p))) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void tick(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof Mob mob) || !(mob.level() instanceof ServerLevel level)
                || (level.getGameTime()+mob.getId())%20!=0 || !DayNightEcology.active(level)
                || !mob.isAlive() || !wild(mob)) return;
        String id=DayNightEcology.id(mob);
        boolean predator=NIGHT_HOSTILE.contains(id) || HOSTILE.contains(id) || TERRITORIAL.contains(id);
        if (!predator && !id.equals("bellhart") && !id.equals("glide_ghost_mouse") && !id.equals("cleaner_suckerfish")
                && !id.equals("dusk_bark_firefly") && !id.equals("volt_runner")) return;
        if (mob.getTarget() instanceof Player p && !eligible(mob,p)) {
            mob.setTarget(null);
            mob.getNavigation().stop();
        }
        if (mob.hasEffect(Conditions.shock()) || ShellCombat.stunned(mob) || DiveCombat.stunned(mob)
                || mob instanceof PlainsHunter hunter
                && (hunter.mode()==PlainsHunter.DAZED || hunter.mode()==PlainsHunter.HALT)) return;
        if (OutcastAggro.tracking(mob)) return;
        var previous=linked.remove(mob);
        if (EcologyLink.tick(mob,id) || !predator) return;
        if (previous!=null && mob.getTarget()!=null && mob.getTarget().getId()==previous) {
            mob.setTarget(null);
            mob.getNavigation().stop();
        }
        if (level.getDifficulty()==Difficulty.PEACEFUL) return;
        if (mob.getTarget()!=null && !(mob.getTarget() instanceof Player) && mob.getTarget().isAlive()) return;
        var player=EcologyLink.nearest(mob,Player.class,24,p->eligible(mob,p));
        if (player!=null) pursue(mob,player);
    }

    static void pursue(Mob mob,LivingEntity target) {
        if (!DayNightEcology.active(mob.level()) || !wild(mob) || !target.isAlive() || target.level()!=mob.level()
                || mob.isAlliedTo(target) || target instanceof Player p && !eligible(mob,p)) return;
        // 有蓄力、双体配合和围猎计时的物种从各自的状态机入口开始
        if (!(target instanceof Player)) linked.put(mob,target.getId());
        if (mob instanceof JointclawMonkey monkey) {
            if (mob.getTarget()==null) monkey.alert(target);
            return;
        }
        if (mob instanceof TwinSawSerpent snake && mob.distanceToSqr(target)<=100) {
            if (mob.getTarget()==null) snake.engage(target);
            return;
        }
        if (mob instanceof EmberRoller roller) { roller.challenge(target); return; }
        if (mob instanceof BlueSpineDrake drake) { drake.diveAt(target); return; }
        if (mob instanceof Conetooth fish) { fish.chase(target); return; }
        if (mob instanceof CavernMantisCrab crab) {
            if (crab.getTarget()!=target) crab.defend(target);
            return;
        }
        if (mob instanceof FishingBeast beast) { beast.defend(target); return; }
        if (mob instanceof FrostShade shade && shade.mode()!=FrostShade.REST) return;
        if (mob instanceof CrookedTubeGnat gnat && (gnat.fleeing() || gnat.dodging())) return;
        if (mob.getTarget()!=target) mob.setTarget(target);
        if (mob.getTarget()!=target) return;
        // 技能自行控制接敌、朝向和伤害，前摇与换气期间不补咬
        if (mob instanceof BurrowTrap || mob instanceof Silkfoot
                || mob instanceof OceanSquid squid && squid.lantern()) return;
        if (DiveCombat.handles(mob) || VolleyCombat.handles(mob) || ElectricCombat.handles(mob)
                || ShellCombat.busy(mob) || mob instanceof FrostShade && target instanceof Player
                || mob instanceof IceBurrower burrower && burrower.state()!=IceBurrower.FREE) return;
        mob.getLookControl().setLookAt(target,45,45);
        if (mob instanceof PlainsHunter
                || mob instanceof Waveblade || mob instanceof Whiplash || mob instanceof Wildlife.Ridge
                || mob instanceof Wildlife.Night || mob instanceof Understory
                || mob instanceof AmbushAnimal) return;
        if (mob instanceof PrismaticReefShark shark && shark.follow(target)) return;
        // 多种水生和飞行实体自行实现 travel，地面导航无法驱动其转向
        var delta=target.getBoundingBox().getCenter().subtract(mob.getBoundingBox().getCenter());
        if (mob instanceof AbyssFish eel) eel.chase(delta);
        else if (mob instanceof CrookedTubeGnat gnat) gnat.flyTo(target.getEyePosition());
        else if (mob.isInWater() || mob instanceof FlyingMob || mob.isNoGravity()) {
            mob.setDeltaMovement(mob.getDeltaMovement().lerp(delta.normalize().scale(.38),.75));
        } else if (!(mob instanceof WaterAnimal)) mob.getNavigation().moveTo(target,1.15);
        if (!mob.getBoundingBox().inflate(.68).intersects(target.getBoundingBox()) || !mob.hasLineOfSight(target)) return;
        target.hurt(mob.damageSources().mobAttack(mob),CombatTiers.damage(mob));
    }
}
