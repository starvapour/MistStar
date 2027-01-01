package cn.miststar;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;

import static cn.miststar.DayNightEcology.id;

@EventBusSubscriber(modid="miststar")
public final class EcologyLink {
    private static final Set<String> BLOOD_HUNTERS=Set.of("prismatic_reef_shark","bladefin_pelagic_fish",
            "abyssal_needle_swimmer","cavitation_eel");
    private static final Set<String> HOSTS=Set.of("ancient_drill_crab","echo_basin_whale","gilded_crown_turtle");

    // 环境型气味只标记水下新伤，不覆盖飞空镰留下的出血
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void wound(LivingDamageEvent.Post event) {
        var victim=event.getEntity();
        if (victim instanceof Mob mob && !mob.level().isClientSide && event.getNewDamage()>0
                && event.getSource().getEntity() instanceof LivingEntity attacker) {
            var alarm=HerdAlarm.of(mob);
            if (alarm!=null) alarm.warn(attacker.position());
        }
        if (!(victim.level() instanceof ServerLevel world) || !DayNightEcology.active(world)
                || event.getNewDamage()<=0 || !victim.isInWater() || victim instanceof LanxingNpc
                || victim.isSpectator() || victim instanceof Player p && p.isCreative()) return;
        var old=victim.getEffect(SkyReaper.scent());
        if (old!=null && !old.isAmbient()) {
            if (!victim.isEyeInFluid(FluidTags.WATER)) return;
            if (victim instanceof Player p) Wildlife.award(p,"washed_away");
            victim.removeEffect(SkyReaper.scent());
        }
        victim.addEffect(new MobEffectInstance(SkyReaper.scent(),100,0,true,false,true));
    }

    static <T extends LivingEntity> List<T> nearby(Mob mob,Class<T> kind,int radius,Predicate<T> filter,int limit) {
        var found=new ArrayList<T>(limit);
        ((ServerLevel)mob.level()).getEntities(EntityTypeTest.forClass(kind),mob.getBoundingBox().inflate(radius),
                e->e!=mob && e.isAlive() && mob.distanceToSqr(e)<=radius*radius && filter.test(e),found,limit);
        return found;
    }

    static <T extends LivingEntity> T nearest(Mob mob,Class<T> kind,int radius,Predicate<T> filter) {
        // 先收齐至多八个候选，再逐个检查视线。同距时保留先遇到的目标。
        var candidates=nearby(mob,kind,radius,filter,8);
        T best=null;
        double range=Double.POSITIVE_INFINITY;
        for (int i=0;i<candidates.size();i++) {
            var candidate=candidates.get(i);
            double distance=mob.distanceToSqr(candidate);
            if (distance>=range || !mob.hasLineOfSight(candidate)) continue;
            range=distance;
            best=candidate;
        }
        return best;
    }

    private static boolean prey(Mob mob,LivingEntity e) {
        if (e instanceof Player p) return MiststarAggro.eligible(mob,p);
        return e instanceof Mob m && !(m instanceof LanxingNpc) && !m.isLeashed() && !m.hasCustomName()
                && !m.isPassenger() && !m.isVehicle() && !mob.isAlliedTo(m)
                && !(m instanceof TamableAnimal pet && pet.isTame()) && !(m instanceof Wildlife.Volt v && v.isTamed());
    }

    // 游动每刻只读已锁定的猎物，搜索仍由错峰调度完成
    static Vec3 swimToward(Mob hunter,double speed) {
        var target=hunter.getTarget();
        if (target==null || !target.isAlive() || !target.isInWater() || target.level()!=hunter.level()
                || !DayNightEcology.active(hunter.level()) || hunter.distanceToSqr(target)>576
                || hunter.hasEffect(Conditions.shock())) return null;
        if (target instanceof Player p) {
            if (!MiststarAggro.eligible(hunter,p)) return null;
        } else if (!target.hasEffect(SkyReaper.scent()) && !target.hasEffect(HookedVine.roots())) return null;
        return target.getBoundingBox().getCenter().subtract(hunter.getBoundingBox().getCenter()).normalize().scale(speed);
    }

    // 每个猎手每轮只选一个首要目标，非猎手不参与寄生与血腥气查询
    static boolean tick(Mob mob,String species) {
        var world=(ServerLevel)mob.level();
        boolean night=DayNightEcology.night(world);
        switch (species) {
            case "bellhart" -> { ((Wildlife.Bellhart)mob).watch(); return false; }
            case "volt_runner" -> {
                var runner=(Wildlife.Volt)mob;
                if (runner.ready()) {
                    var foe=nearest(runner,Mob.class,18,e->e.getTarget()==runner && !(e instanceof LanxingNpc));
                    if (foe!=null) runner.herdDefense(world,foe);
                }
                return false;
            }
            case "dusk_bark_firefly" -> { if (night) lure(mob,world); return false; }
            case "glide_ghost_mouse" -> { ((GhostMouse)mob).forage(); return false; }
            case "cleaner_suckerfish" -> {
                if (mob.isInWater()) ((CoastFish)mob).accompany(nearest(mob,Mob.class,14,
                        e->e.isInWater() && HOSTS.contains(id(e))));
                return false;
            }
            case "glacier_shadow_beast" -> reveal(mob,world);
        }
        if (!MiststarAggro.HOSTILE.contains(species) && !MiststarAggro.NIGHT_HOSTILE.contains(species)
                && !MiststarAggro.TERRITORIAL.contains(species)) return false;
        if (mob.hasEffect(Conditions.shock())) return true;
        boolean water=BLOOD_HUNTERS.contains(species) && mob.isInWater();
        var marked=nearest(mob,LivingEntity.class,water?24:16,
                e->(e.hasEffect(HookedVine.roots()) && mob.distanceToSqr(e)<=256
                    || water && e.isInWater() && e.hasEffect(SkyReaper.scent())) && prey(mob,e));
        if (marked!=null) {
            MiststarAggro.pursue(mob,marked);
            return true;
        }
        switch (species) {
            case "steppe_carapace_runner","mistjaw_drake" -> {
                var food=nearest(mob,Mob.class,18,e->(e instanceof Wildlife.Sunback || e instanceof Wildlife.Volt)
                        && prey(mob,e));
                if (food==null) return false;
                MiststarAggro.pursue(mob,food);
                if (food instanceof Wildlife.Sunback grazer && grazer.alarm!=null) grazer.alarm.warn(mob.position());
                if (food instanceof Wildlife.Volt runner) runner.herdDefense(world,mob);
                return true;
            }
            case "white_ridge" -> {
                if (!night || mob.isBaby() || ((Wildlife.Ridge)mob).isTame()) return false;
                var quarry=nearest(mob,Mob.class,16,e->(Wildlife.Ridge.prey(e) || e instanceof SnowPuff
                        || e.getType()==Wildlife.MOUSE.get()) && prey(mob,e));
                if (quarry==null) return false;
                MiststarAggro.pursue(mob,quarry);
                var alarm=HerdAlarm.of(quarry);
                if (alarm!=null) alarm.warn(mob.position());
                for (var mate:nearby(mob,Wildlife.Ridge.class,12,e->!e.isTame() && !e.isBaby() && !e.isNoAi()
                        && !e.isLeashed() && e.hasLineOfSight(quarry),5)) {
                    if (mate.getTarget()!=quarry) MiststarAggro.pursue(mate,quarry);
                }
                return true;
            }
            case "taiji_bird","bonecracker_bird" -> {
                if (mob.onGround() || mob.isInWater()) return false;
                var bird=nearest(mob,Mob.class,10,e->!e.onGround() && !e.isInWater() && !e.isNoAi()
                        && (e.getType()==Wildlife.SONGBIRD.get() || e instanceof SeaCrow));
                if (bird instanceof SeaCrow crow) crow.avoid(mob.position());
                if (bird instanceof Drifter singer) singer.steer(singer.position().subtract(mob.position()).normalize().scale(.28).add(0,.08,0));
            }
        }
        return false;
    }

    private static void reveal(Mob mob,ServerLevel world) {
        var pos=mob.blockPosition();
        boolean warm=cn.miststar.weather.WeatherKind.WARMTH.strength()>0 && LocalWeather.warm(world,pos);
        if (!warm) warm=BlockPos.findClosestMatch(pos,3,2,p->{
            if (!world.hasChunkAt(p)) return false;
            var block=world.getBlockState(p);
            return block.is(BlockTags.FIRE) || block.is(Blocks.LAVA) || CampfireBlock.isLitCampfire(block)
                    || block.is(Blocks.TORCH) || block.is(Blocks.WALL_TORCH);
        }).isPresent();
        if (warm || nearest(mob,Player.class,6,p->!p.isSpectator() && FrostCombat.warm(p))!=null)
            FrostCombat.reveal(mob);
    }

    private static void lure(Mob light,ServerLevel world) {
        var center=light.getBoundingBox().getCenter();
        world.sendParticles(ParticleTypes.GLOW,center.x,center.y,center.z,3,.24,.14,.24,.01);
        for (var m:nearby(light,Mob.class,12,e->!e.isNoAi() && !e.isLeashed() && !e.isPassenger()
                && (e instanceof GlowdanceInsect || e.getType()==Wildlife.BUTTERFLY.get()
                || MiststarAggro.NIGHT_HOSTILE.contains(id(e))),8)) {
            if (!m.hasLineOfSight(light) || m.getTarget()!=null || m.distanceToSqr(light)<2) continue;
            var toward=center.subtract(m.position()).normalize();
            if (m instanceof Drifter moth) moth.steer(toward.scale(.125));
            else if (m instanceof GlowdanceInsect bug) bug.gather(center);
            else if (!(m instanceof TamableAnimal pet && pet.isTame()) && m.getNavigation().isDone()) {
                var goal=m.position().add(toward.scale(3));
                m.getNavigation().moveTo(goal.x,goal.y,goal.z,.75);
            }
        }
    }
}
