package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;

final class VolleyCombat {
    private int windup,rest,rounds,aimId,flight,recoil;
    private Vec3 bolt,velocity,swim,retreat;

    private static VolleyCombat state(Mob mob) {
        if (mob instanceof MistjawDrake drake) return drake.volley;
        if (mob instanceof CavitationEel eel) return eel.volley;
        if (mob instanceof CannonLobeFish fish) return fish.volley;
        if (mob instanceof OceanSquid squid && !squid.lantern() && !squid.isBaby()) return squid.volley;
        return null;
    }
    static boolean handles(Mob mob) { return state(mob)!=null; }
    static boolean tracking(Mob mob,Player p) {
        return mob instanceof CannonLobeFish && mob.getTarget()==p && p.isInWater() && mob.distanceToSqr(p)<=144;
    }
    boolean charging() { return windup>0; }
    boolean swimming(Mob mob) {
        if (swim==null) return false;
        mob.setDeltaMovement(swim);
        mob.move(MoverType.SELF,swim);
        return true;
    }
    static boolean interrupt(Mob mob) {
        var v=state(mob);
        if (v==null || !v.charging()) return false;
        v.windup=0;
        v.rest=50;
        var back=Vec3.directionFromRotation(0,mob.getYRot()-(mob instanceof CannonLobeFish?90:0)).scale(-.34);
        mob.getNavigation().stop();
        mob.setDeltaMovement(back.add(0,.09,0));
        if (v.swim!=null) {
            v.recoil=3;
            v.swim=v.retreat=back;
        }
        mob.playSound(SoundEvents.FIRE_EXTINGUISH,.7f,1.6f);
        ((ServerLevel)mob.level()).sendParticles(ParticleTypes.POOF,mob.getX(),mob.getY(.6),mob.getZ(),12,.22,.2,.22,.04);
        return true;
    }
    static void tick(Mob mob) {
        var v=state(mob);
        if (v==null) return;
        var w=(ServerLevel)mob.level();
        // 已离开炮口的弹道独立于后续索敌和受击
        if (v.flight>0) v.advance(w,mob);
        if (v.rest>0) v.rest--;
        v.swim=null;
        if (v.recoil>0) {
            v.recoil--;
            if (mob.isInWater()) v.swim=v.retreat;
            return;
        }
        var target=mob.getTarget();
        if (target==null || !target.isAlive() || target.level()!=w || mob.isAlliedTo(target)
                || mob.distanceToSqr(target)>576 || target instanceof Player p && !MiststarAggro.eligible(mob,p)
                || mob instanceof CannonLobeFish && (!target.isInWater() || target instanceof SighWhale whale && !whale.isBaby())) {
            if (target!=null) mob.setTarget(null);
            v.reset();
            return;
        }
        if (!MiststarAggro.wild(mob) || mob.hasEffect(Conditions.shock())
                || !(mob instanceof MistjawDrake) && !mob.isInWater()
                || mob instanceof CavitationEel eel && eel.mode()!=CavitationEel.CRUISE
                || mob instanceof OceanSquid squid && squid.escaping()
                || mob instanceof MistjawDrake drake && drake.fleeing()) {
            v.reset();
            return;
        }
        if (v.aimId!=target.getId()) {
            v.reset();
            v.aimId=target.getId();
        }
        v.aim(w,mob,target);
    }
    private void reset() {
        if (rounds>0) rest=56;
        rounds=windup=0;
    }
    private void aim(ServerLevel w,Mob mob,LivingEntity target) {
        Vec3 center=mob.getBoundingBox().getCenter(),aim=target.getBoundingBox().getCenter();
        var delta=aim.subtract(center);
        var axis=delta.normalize();
        double distance=delta.length();
        boolean visible=mob.hasLineOfSight(target);
        boolean cannon=mob instanceof CannonLobeFish;
        float yaw=(float)Math.toDegrees(Math.atan2(-axis.x,axis.z))+(cannon?90:0);
        mob.setYRot(yaw);
        mob.setYBodyRot(yaw);
        mob.setYHeadRot(yaw);
        // 看不见猎物时寻找射角，换气期间横移并拉开贴身距离
        double side=((mob.tickCount+mob.getId())/40%2==0?1:-1);
        var lateral=new Vec3(-axis.z,0,axis.x).scale(side);
        if (mob instanceof MistjawDrake) {
            if (charging()) mob.getNavigation().stop();
            else if (mob.tickCount%6==0) {
                var pos=visible?target.position().subtract(axis.scale(8)).add(lateral.scale(3)):target.position();
                mob.getNavigation().moveTo(pos.x,pos.y,pos.z,1.15);
            }
        } else {
            double radial=distance>10?.23:distance<6?-.2:0;
            swim=charging()?Vec3.ZERO:axis.scale(radial).add(lateral.scale(visible?.09:.17));
            var ahead=BlockPos.containing(mob.position().add(swim.scale(3)));
            if (!w.hasChunkAt(ahead) || !w.isWaterAt(ahead)) swim=Vec3.ZERO;
        }
        if (rest>0) return;
        if (rounds>0) {
            // 舰炮鱼每枚钠球独立完成碰撞和反应后再送下一枚
            var fish=(CannonLobeFish)mob;
            if (!fish.readyToShoot()) return;
            if (visible) fire(w,mob,target,axis);
            else reset();
            return;
        }
        if (!charging()) {
            if (!visible || distance>12 || mob instanceof CannonLobeFish fish && !fish.readyToShoot()) return;
            windup=16;
            mob.playSound(SoundEvents.CROSSBOW_LOADING_START.value(),.7f,cannon?1.65f:.8f);
        } else if (--windup==0) {
            rounds=cannon?((CannonLobeFish)mob).availableRounds():1;
            fire(w,mob,target,axis);
            return;
        }
        Vec3 tip=tip(mob,axis);
        w.sendParticles(mob instanceof MistjawDrake?ParticleTypes.ITEM_SLIME:cannon?ParticleTypes.ELECTRIC_SPARK
                :mob instanceof CavitationEel?ParticleTypes.BUBBLE:ParticleTypes.CRIT,
                tip.x,tip.y,tip.z,windup<6?9:4,.12,.1,.12,.025);
    }
    private Vec3 tip(Mob mob,Vec3 axis) {
        if (mob instanceof CannonLobeFish fish) return fish.nozzle(1);
        if (mob instanceof MistjawDrake) return mob.position().add(0,1.06,0).add(axis.multiply(1,0,1).normalize().scale(1.02));
        return mob.getBoundingBox().getCenter().add(axis.scale(mob.getBbWidth()*.5));
    }
    private void fire(ServerLevel w,Mob mob,LivingEntity target,Vec3 axis) {
        if (--rounds==0) rest=56;
        if (mob instanceof MistjawDrake drake) drake.launch(w,target);
        else if (mob instanceof CannonLobeFish fish) {
            fish.shoot(target.getBoundingBox().getCenter(),1);
            mob.playSound(SoundEvents.GENERIC_SPLASH,.6f,1.85f);
        } else {
            var center=mob.getBoundingBox().getCenter();
            bolt=tip(mob,axis);
            if (wall(w,mob,center,bolt).getType()!=HitResult.Type.MISS) return;
            boolean pressure=mob instanceof CavitationEel;
            velocity=axis.scale(pressure?.76:.96);
            flight=23;
            mob.playSound(pressure?SoundEvents.GENERIC_SPLASH:SoundEvents.ARROW_SHOOT,.85f,.75f);
        }
    }
    private HitResult wall(ServerLevel w,Mob mob,Vec3 a,Vec3 b) {
        return w.clip(new ClipContext(a,b,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,mob));
    }
    private void advance(ServerLevel w,Mob mob) {
        var end=bolt.add(velocity);
        if (!w.hasChunkAt(BlockPos.containing(end))) { flight=0; return; }
        var block=wall(w,mob,bolt,end);
        var hit=ProjectileUtil.getEntityHitResult(w,mob,bolt,block.getLocation(),new AABB(bolt,end).inflate(.1),
                e->e!=mob && e instanceof LivingEntity && e.isAlive() && !e.isSpectator() && e.isPickable(),.08f);
        boolean pressure=mob instanceof CavitationEel;
        bolt=hit==null?block.getLocation():hit.getLocation();
        w.sendParticles(pressure?ParticleTypes.BUBBLE:ParticleTypes.CRIT,bolt.x,bolt.y,bolt.z,6,.06,.06,.06,.015);
        if (--flight>0 && hit==null && block.getType()==HitResult.Type.MISS) return;
        flight=0;
        w.sendParticles(pressure?ParticleTypes.SPLASH:ParticleTypes.CRIT,bolt.x,bolt.y,bolt.z,16,.16,.16,.16,.09);
        if (hit!=null && hit.getEntity() instanceof LivingEntity victim && !mob.isAlliedTo(victim)
                && mob.canAttack(victim) && victim.hurt(mob.damageSources().thrown(mob,mob),CombatTiers.damage(mob)) && pressure)
            victim.push(velocity.x*.9,.18,velocity.z*.9);
    }
}
