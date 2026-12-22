package cn.miststar;

import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

final class DiveCombat {
    private DiveCombat() {}
    private enum Phase { ORBIT, WARN, DIVE, STUN }
    private static final WeakHashMap<Mob,Flight> flights=new WeakHashMap<>();

    private static final class Flight {
        final int target;
        final Vec3 origin;
        Phase phase=Phase.ORBIT;
        int age;
        Vec3 velocity=Vec3.ZERO;
        Flight(LivingEntity prey) {
            target=prey.getId();
            origin=prey.position();
        }
        void start(Phase next,int ticks) { phase=next; age=ticks; }
    }

    static boolean handles(Mob mob) {
        return mob instanceof Ironwing || mob instanceof TaijiBird || mob instanceof SkyReaper
                || mob instanceof Dragonbird || mob instanceof BonecrackerBird;
    }

    static boolean active(Mob mob) { return flights.containsKey(mob); }
    static boolean diving(Mob mob) {
        var f=flights.get(mob);
        return f!=null && f.phase==Phase.DIVE;
    }
    static boolean stunned(Mob mob) {
        var f=flights.get(mob);
        return f!=null && f.phase==Phase.STUN;
    }

    // 盘旋高度不能使领地鸟丢失原目标，也不能把领地随追击无限外移
    static boolean tracking(Mob mob,Player p) {
        if (!handles(mob) || mob.getTarget()!=p) return false;
        var f=flights.get(mob);
        return f!=null && f.target==p.getId() && mob.distanceToSqr(p)<=576
                && (!(mob instanceof TaijiBird || mob instanceof BonecrackerBird) || p.distanceToSqr(f.origin)<=64);
    }

    static boolean interrupt(Mob mob) {
        return interrupt(mob,null);
    }

    static boolean interrupt(Mob mob,Entity attacker) {
        if (!diving(mob)) return false;
        stagger(mob,flights.get(mob),70,Vec3.ZERO);
        if (attacker!=null) FieldAwards.interrupted(mob,attacker);
        return true;
    }

    static void press(LivingEntity target,Entity attacker) {
        // 正在盘旋的猎手会在 travel 中覆写外部速度，短暂接管航线让压低实际生效
        if (target instanceof Mob mob && active(mob)) {
            if (!interrupt(mob,attacker) && !stunned(mob)) stagger(mob,flights.get(mob),8,Vec3.ZERO);
            return;
        }
        var motion=target.getDeltaMovement();
        target.setDeltaMovement(motion.x,Math.min(-.65,motion.y),motion.z);
        target.hurtMarked=true;
    }

    static void carryKnockback(Mob mob) {
        if (stunned(mob)) flights.get(mob).velocity=mob.getDeltaMovement().multiply(1,0,1).add(0,-.85,0);
    }

    private static void stagger(Mob mob,Flight f,int ticks,Vec3 recoil) {
        f.start(Phase.STUN,ticks);
        f.velocity=recoil.add(0,-.85,0);
        mob.setDeltaMovement(f.velocity);
        mob.playSound(SoundEvents.SHIELD_BLOCK,1,.78f);
        ((ServerLevel)mob.level()).sendParticles(ParticleTypes.CRIT,mob.getX(),mob.getEyeY(),mob.getZ(),18,.4,.3,.4,.16);
    }

    static void tick(Mob mob) {
        if (!handles(mob)) return;
        var f=flights.get(mob);
        var world=(ServerLevel)mob.level();
        if (!MiststarAggro.wild(mob)) { flights.remove(mob); return; }
        // 被打断后不依赖原目标存活或仍在索敌范围内
        if (f!=null && f.phase==Phase.STUN) {
            if (--f.age<=0) { flights.remove(mob); return; }
            f.velocity=f.velocity.multiply(.82,0,.82).add(0,-.85,0);
            if (f.age%5==0) world.sendParticles(ParticleTypes.CRIT,mob.getX(),mob.getEyeY(),mob.getZ(),3,.22,.1,.22,.02);
            return;
        }
        var target=mob.getTarget();
        if (target==null || !target.isAlive() || target.level()!=world || mob.distanceToSqr(target)>576
                || mob.hasEffect(Conditions.shock()) || mob.isInWater() || mob.isAlliedTo(target)
                || target instanceof Player p && !MiststarAggro.eligible(mob,p)
                || mob instanceof Ironwing wing && !wing.canDive(target)
                || mob instanceof SkyReaper && target.isEyeInFluid(net.minecraft.tags.FluidTags.WATER)) {
            flights.remove(mob);
            return;
        }
        if (f==null || f.target!=target.getId()) {
            f=new Flight(target);
            flights.put(mob,f);
            mob.getNavigation().stop();
        }
        var delta=target.getBoundingBox().getCenter().subtract(mob.getBoundingBox().getCenter());
        switch (f.phase) {
            case ORBIT -> {
                double a=mob.getId()*1.8+f.age*.09;
                double h=8+Math.floorMod(mob.getId(),6);
                var goal=target.position().add(4*Math.sin(a),h,4*Math.cos(a));
                var turn=goal.subtract(mob.position());
                f.velocity=turn.normalize().scale(Math.min(.68,turn.length()));
                double height=mob.getY()-target.getY();
                if (++f.age>=28 && height>=7 && height<=14 && delta.horizontalDistanceSqr()<36 && mob.hasLineOfSight(target)) {
                    f.start(Phase.WARN,18);
                    f.velocity=Vec3.ZERO;
                    mob.playSound(SoundEvents.PHANTOM_AMBIENT,1.3f,mob instanceof Ironwing?.6f:1.4f);
                }
            }
            case WARN -> {
                if (--f.age==0) {
                    if (!mob.hasLineOfSight(target)) { f.start(Phase.ORBIT,0); return; }
                    // 离开预警姿态时固定航线，让侧移能避开这次掠击
                    f.start(Phase.DIVE,16);
                    f.velocity=delta.normalize().scale(mob instanceof Ironwing?1.32:1.56);
                    mob.playSound(SoundEvents.PHANTOM_SWOOP,1,1.25f);
                }
            }
            case DIVE -> {
                if (--f.age<=0 || mob.horizontalCollision || mob.verticalCollision) f.start(Phase.ORBIT,0);
            }
        }
        if (f.phase==Phase.WARN) world.sendParticles(ParticleTypes.END_ROD,mob.getX(),mob.getEyeY(),mob.getZ(),4,.38,.26,.38,.035);
        var gaze=f.phase==Phase.WARN?delta:f.velocity;
        if (gaze.horizontalDistanceSqr()>.001) {
            mob.setYRot((float)Math.toDegrees(Math.atan2(-gaze.x,gaze.z)));
            mob.yBodyRot=mob.yHeadRot=mob.getYRot();
        }
    }

    // 五种实体原有的 travel 各自覆写速度，统一在实际位移处接管并做扫掠判定
    static boolean travel(Mob mob) {
        var f=flights.get(mob);
        if (f==null) return false;
        var before=mob.getBoundingBox().getCenter();
        mob.fallDistance=0;
        if (!mob.level().hasChunkAt(BlockPos.containing(mob.position().add(f.velocity)))) f.velocity=Vec3.ZERO;
        mob.setDeltaMovement(f.velocity);
        mob.move(MoverType.SELF,f.velocity);
        var target=mob.getTarget();
        if (f.phase!=Phase.DIVE || target==null || target.getId()!=f.target) return true;
        var box=target.getBoundingBox().inflate(mob.getBbWidth()/2+.14,mob.getBbHeight()/2+.14,mob.getBbWidth()/2+.14);
        var after=mob.getBoundingBox().getCenter();
        if ((box.contains(before) || box.clip(before,after).isPresent()) && mob.hasLineOfSight(target)) {
            if (target instanceof Player p && p.isBlocking()) {
                stagger(mob,f,60,f.velocity.multiply(-1,0,-1).normalize().scale(.9));
                FieldAwards.interrupted(mob,p);
            } else {
                f.start(Phase.ORBIT,0);
                float damage=mob instanceof BonecrackerBird?6:CombatTiers.damage(mob);
                if (target.hurt(mob.damageSources().mobAttack(mob),damage) && mob instanceof SkyReaper reaper)
                    reaper.bleed(target);
            }
        }
        return true;
    }
}
