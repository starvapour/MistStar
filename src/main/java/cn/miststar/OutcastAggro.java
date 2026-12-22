package cn.miststar;

import net.neoforged.neoforge.event.tick.LevelTickEvent;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.animal.Pufferfish;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
final class OutcastAggro {
    private static final int RANGE=20;
    private static final Map<Mob,Integer> targets=new WeakHashMap<>();

    // 自行结算扑食、放电、毒刺或受击反击的物种不一定注册了近战属性
    private static final Set<String> SPECIAL=Set.of(
            "volt_runner","leafback","aggregate_jellyfish","aurora_fish","glide_ghost_mouse",
            "air_sac_jellyfish","sigh_whale",AzureRunner.ID,CryogenicBeast.ID,CurrentAnimal.SPIN,
            Drumwing.ID,EclipseBee.ID,EmberMouse.ID,FoliageMimicInsect.ID,GhostfireAnt.ID,
            GiantCentipede.ID,GildedCliffBird.ID,GlowEyeVulture.ID,IceLittoralGel.ID,IrrigatorDrake.ID,
            LivingSpire.ID,LongneckRaptor.ID,LuminousThreadworm.ID,PairedArm.ID,PolarGull.ID,
            PrismWisp.ID,QuartzEdgeButterfly.ID,RockbedAnimal.WORM,SeaDisc.ID,SeaWhorlSwarm.ID,
            SilkSpider.ID,SiltMimic.ID,Sluicefish.ID,StormBell.ID,StrataWingDrake.ID,
            TendrilButterfly.ID,TidalHorseshoe.ID,VineAnemone.ID);

    private static boolean ranked(String id) {
        return MiststarAggro.HOSTILE.contains(id) || MiststarAggro.NIGHT_HOSTILE.contains(id)
                || MiststarAggro.TERRITORIAL.contains(id);
    }

    private static boolean fighter(Mob mob) {
        if (mob instanceof WindKnot || mob instanceof ShadowFox || mob instanceof NightmareDrake) return false;
        if (!mob.isAlive() || !MiststarAggro.wild(mob) || mob.isLeashed() || mob.hasCustomName()
                || mob.isPassenger() || mob.isVehicle() || mob instanceof LanxingNpc
                || mob instanceof AbstractVillager || mob instanceof AbstractGolem
                || mob instanceof OwnableEntity pet && pet.getOwnerUUID()!=null
                || mob instanceof AbstractHorse horse && horse.isTamed()
                || mob instanceof Saddleable mount && mount.isSaddled()) return false;
        var damage=mob.getAttribute(Attributes.ATTACK_DAMAGE);
        if (damage!=null && damage.getValue()>0 || mob instanceof Enemy || mob instanceof Pufferfish
                || mob instanceof RangedAttackMob) return true;
        var id=DayNightEcology.id(mob);
        return ranked(id) || SPECIAL.contains(id);
    }

    private static boolean marked(Player p) {
        return p.isAlive() && !p.isSpectator() && !p.isCreative() && p.hasEffect(Conditions.outcast())
                && p.level().getDifficulty()!=Difficulty.PEACEFUL;
    }

    static boolean eligible(Mob mob,Player p) {
        return marked(p) && mob.level()==p.level() && mob.distanceToSqr(p)<=RANGE*RANGE
                && !mob.isAlliedTo(p) && fighter(mob);
    }

    static boolean tracking(Mob mob) { return targets.containsKey(mob); }

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel w && w.getGameTime()%10==0) hunt(w,w.players());
    }

    static void hunt(ServerLevel w,List<? extends Player> players) {
        Map<Mob,Player> nearest=new HashMap<>();
        // 只搜索携带者周围的已加载实体，多名公敌重叠时只追最近的一人
        for (var p:players) {
            if (!marked(p)) continue;
            for (var mob:w.getEntitiesOfClass(Mob.class,p.getBoundingBox().inflate(RANGE),m->eligible(m,p))) {
                var old=nearest.get(mob);
                if (old==null || mob.distanceToSqr(p)<mob.distanceToSqr(old)) nearest.put(mob,p);
            }
        }
        var it=targets.entrySet().iterator();
        while (it.hasNext()) {
            var entry=it.next();
            var mob=entry.getKey();
            if (mob.level()!=w || nearest.containsKey(mob)) continue;
            int id=entry.getValue();
            it.remove();
            // 不清除已经改追的其他猎物
            if (mob.getTarget()!=null && mob.getTarget().getId()==id) {
                mob.setTarget(null);
                mob.getNavigation().stop();
            }
        }
        for (var entry:nearest.entrySet()) {
            var mob=entry.getKey();
            var p=entry.getValue();
            targets.put(mob,p.getId());
            if (mob.hasEffect(Conditions.shock()) || ShellCombat.stunned(mob) || DiveCombat.stunned(mob)
                    || mob instanceof PlainsHunter hunter
                    && (hunter.mode()==PlainsHunter.DAZED || hunter.mode()==PlainsHunter.HALT)) continue;
            if (mob.getTarget()!=null && mob.getTarget()!=p) mob.setTarget(null);
            if (DayNightEcology.active(w) && ranked(DayNightEcology.id(mob))) {
                if (mob.getTarget()!=p || w.getGameTime()%20==0) MiststarAggro.pursue(mob,p);
            } else chase(mob,p,w);
        }
    }

    private static void chase(Mob mob,Player p,ServerLevel w) {
        if (mob.getTarget()!=p) mob.setTarget(p);
        if (mob.getTarget()!=p) return;
        mob.getLookControl().setLookAt(p,45,45);
        if (mob instanceof Wildlife.Volt volt) volt.herdDefense(w,p);
        if (mob instanceof FlyingMob || mob.isNoGravity() || mob.isInWater()) {
            var dir=p.getBoundingBox().getCenter().subtract(mob.getBoundingBox().getCenter()).normalize();
            mob.setDeltaMovement(mob.getDeltaMovement().lerp(dir.scale(.38),.75));
        } else if (!(mob instanceof WaterAnimal)) mob.getNavigation().moveTo(p,1.15);
        // 原版敌对与远程生物保留原有的起爆、射击和近战节奏
        if (mob instanceof Enemy || mob instanceof RangedAttackMob || w.getGameTime()%20!=0
                || !mob.getBoundingBox().inflate(.6).intersects(p.getBoundingBox()) || !mob.hasLineOfSight(p)) return;
        p.hurt(mob.damageSources().mobAttack(mob),CombatTiers.damage(mob));
    }
}
