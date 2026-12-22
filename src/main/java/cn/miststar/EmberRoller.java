package cn.miststar;

import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;

final class EmberRoller extends PathfinderMob {
    static final int IDLE=0,MANTLE=1,TAIL=2,ROLL=3;
    private static final EntityDataAccessor<Integer> STATE=SynchedEntityData.defineId(EmberRoller.class,EntityDataSerializers.INT);
    private int fight,escape,meal;
    private ItemEntity food;

    EmberRoller(EntityType<? extends EmberRoller> type,Level w) { super(type,w); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STATE,IDLE);
    }
    int state() { return entityData.get(STATE); }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(4,new WaterAvoidingRandomStrollGoal(this,.8) {
            @Override public boolean canUse() { return state()==IDLE && food==null && super.canUse(); }
        });
    }
    @Override public boolean fireImmune() { return getHealth()>4; }

    void challenge(LivingEntity foe) {
        if (escape>0 || !canAttack(foe)) return;
        if (getTarget()==foe) return;
        playSound(SoundEvents.FOX_SCREECH,.55f,1.45f);
        setTarget(foe);
        fight=160;
    }

    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (isAlive() && source.getEntity() instanceof LivingEntity foe) {
            if (getHealth()>4) challenge(foe);
            else if (escape==0) {
                // 受创时收火蜷身，沿远离对手的方向滚开
                clearFire();
                setTarget(null);
                food=null;
                escape=64;
                entityData.set(STATE,ROLL);
                var away=position().subtract(foe.position()).multiply(1,0,1).normalize();
                getNavigation().stop();
                setDeltaMovement(away.scale(.7).add(0,.22,0));
                var dest=position().add(away.scale(8));
                getNavigation().moveTo(dest.x,dest.y,dest.z,1.5);
            }
        }
        return true;
    }

    private void forage(ServerLevel w) {
        if (meal>0) { meal--; return; }
        if (food!=null && (!food.isAlive() || !food.getItem().is(Wildlife.get("adhesive_gourd_slurry")) || distanceToSqr(food)>100)) food=null;
        if (food==null && tickCount%10==0) {
            food=w.getEntitiesOfClass(ItemEntity.class,getBoundingBox().inflate(7,2,7),
                    drop->drop.getItem().is(Wildlife.get("adhesive_gourd_slurry")) && hasLineOfSight(drop))
                    .stream().min(java.util.Comparator.comparingDouble(e->distanceToSqr(e))).orElse(null);
        }
        if (food==null) return;
        // 争食只由已露出的浆液触发，不以持有物品的玩家为目标
        if (tickCount%10==0) {
            for (var other:w.getEntitiesOfClass(EmberRoller.class,food.getBoundingBox().inflate(6,2,6),
                    e->e!=this && e.isAlive() && e.escape==0 && e.meal==0 && e.getTarget()==null && e.hasLineOfSight(food))) {
                challenge(other);
                other.challenge(this);
                return;
            }
            getNavigation().moveTo(food,1.1);
        }
        if (distanceToSqr(food)<1.2) {
            var remainder=food.getItem().copy();
            remainder.shrink(1);
            if (remainder.isEmpty()) food.discard();
            else food.setItem(remainder);
            food=null;
            heal(3);
            meal=240;
            playSound(SoundEvents.FOX_EAT,.5f,1.35f);
        }
    }

    @Override public void aiStep() {
        super.aiStep();
        if (!(level() instanceof ServerLevel w) || !isAlive() || isNoAi()) return;
        if (escape>0) {
            escape--;
            if (escape==0) entityData.set(STATE,IDLE);
            return;
        }
        var foe=getTarget();
        if (foe==null || !foe.isAlive() || !canAttack(foe) || distanceToSqr(foe)>144 || --fight<=0
                || foe instanceof EmberRoller rival && rival.escape>0) {
            if (foe!=null) {
                setTarget(null);
                getNavigation().stop();
                if (fight<=0) meal=100;
            }
            entityData.set(STATE,IDLE);
            forage(w);
            return;
        }
        getLookControl().setLookAt(foe,40,35);
        double range=distanceToSqr(foe);
        boolean tail=fight%48<12 && range<9 && hasLineOfSight(foe);
        entityData.set(STATE,tail ? TAIL : MANTLE);
        if (tail) {
            getNavigation().stop();
            setYRot((float)Math.toDegrees(Math.atan2(getZ()-foe.getZ(),getX()-foe.getX()))+90);
            setYBodyRot(getYRot());
            if (fight%48==6 && doHurtTarget(foe)) foe.igniteForSeconds(2);
        } else {
            if (tickCount%5==0) getNavigation().moveTo(foe,1.35);
            if (range<1.6 && fight%20==0 && hasLineOfSight(foe)) doHurtTarget(foe);
        }
    }
}
