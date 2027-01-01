package cn.miststar;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtByTargetGoal;
import net.minecraft.world.entity.monster.Monster;

// 只替身边的主人驱赶刚发动袭击的猎手，排除玩家、和平居民、首领和已驯养的同伴
final class NightGuard extends OwnerHurtByTargetGoal {
    private final Wildlife.Night cat;

    NightGuard(Wildlife.Night cat) {
        super(cat);
        this.cat = cat;
    }

    private boolean defending(LivingEntity attacker) {
        if (!(attacker instanceof Mob enemy) || !enemy.isAlive() || enemy.level()!=cat.level()
                || enemy instanceof net.minecraft.world.entity.boss.wither.WitherBoss
                || enemy==cat || enemy.isLeashed() || cat.distanceToSqr(enemy)>100
                || !MiststarAggro.wild(enemy) || cat.isAlliedTo(enemy) || cat.isBaby() || cat.isOrderedToSit()) return false;
        String id=DayNightEcology.id(enemy);
        return enemy instanceof Monster || MiststarAggro.HOSTILE.contains(id)
                || MiststarAggro.NIGHT_HOSTILE.contains(id) || MiststarAggro.TERRITORIAL.contains(id);
    }

    @Override public boolean canUse() {
        if (!super.canUse()) return false;
        var owner=cat.getOwner();
        return owner!=null && owner.tickCount-owner.getLastHurtByMobTimestamp()<60
                && cat.distanceToSqr(owner)<144 && defending(owner.getLastHurtByMob());
    }

    @Override public boolean canContinueToUse() {
        var owner=cat.getOwner();
        return cat.isTame() && owner!=null && owner.isAlive() && cat.distanceToSqr(owner)<144
                && owner.getLastHurtByMob()==cat.getTarget()
                && owner.tickCount-owner.getLastHurtByMobTimestamp()<100
                && defending(cat.getTarget()) && super.canContinueToUse();
    }
}
