package cn.miststar;

import java.util.Comparator;
import net.minecraft.core.Position;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;

final class FieldArcheryArrow extends AbstractArrow {
    private static final EntityDataAccessor<String> HEAD=SynchedEntityData.defineId(FieldArcheryArrow.class,EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> WATER=SynchedEntityData.defineId(FieldArcheryArrow.class,EntityDataSerializers.BOOLEAN);

    FieldArcheryArrow(EntityType<? extends FieldArcheryArrow> type,Level level) { super(type,level); }

    FieldArcheryArrow(Level level,LivingEntity shooter,ItemStack ammo,ItemStack bow) {
        super(FieldArchery.TYPE.get(),shooter,level,ammo.copyWithCount(1),bow);
        prepare();
    }

    FieldArcheryArrow(Level level,Position pos,ItemStack ammo) {
        super(FieldArchery.TYPE.get(),pos.x(),pos.y(),pos.z(),level,ammo.copyWithCount(1),null);
        pickup=Pickup.ALLOWED;
        prepare();
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(HEAD,"arrow");
        builder.define(WATER,false);
    }

    @Override protected ItemStack getDefaultPickupItem() { return new ItemStack(Items.ARROW); }
    @Override protected float getWaterInertia() { return entityData.get(WATER)?.95f:super.getWaterInertia(); }
    String head() { return entityData.get(HEAD); }

    private void prepare() {
        sync();
        // 爆裂冲击并入本次箭伤，保留护甲、盾牌与慈悲的同一次判定
        if (head().equals(FieldArchery.FIRE)) setBaseDamage(getBaseDamage()+1.5);
    }

    private void sync() {
        entityData.set(HEAD,BuiltInRegistries.ITEM.getKey(getPickupItemStackOrigin().getItem()).getPath());
        var bow=getWeaponItem();
        entityData.set(WATER,bow!=null && bow.is(Wildlife.get(FieldArchery.SEA)));
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        sync();
    }

    @Override protected boolean canHitEntity(Entity target) {
        var owner=getOwner();
        if (owner!=null && (owner.isAlliedTo(target) || target.isAlliedTo(owner)
                || owner instanceof Player player && target instanceof Player other && !player.canHarmPlayer(other))) return false;
        return super.canHitEntity(target);
    }

    private boolean wild(Mob mob) {
        return mob.isAlive() && mob!=getOwner() && MiststarAggro.wild(mob) && !mob.hasCustomName()
                && !mob.isVehicle() && !mob.isPassenger() && !mob.isLeashed() && !(mob instanceof LanxingNpc)
                && !(mob instanceof AbstractVillager) && !(mob instanceof AbstractGolem)
                && !(mob instanceof OwnableEntity pet && pet.getOwnerUUID()!=null)
                && !(mob instanceof Saddleable mount && mount.isSaddled())
                && (getOwner()==null || !mob.isAlliedTo(getOwner()) && !getOwner().isAlliedTo(mob));
    }

    private boolean clear(Vec3 start,Vec3 end) {
        return level().clip(new ClipContext(start,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this))
                .getType()==HitResult.Type.MISS;
    }

    @Override public void tick() {
        if (!level().isClientSide && !inGround && tickCount<10 && head().equals(FieldArchery.SEEK)) steer();
        super.tick();
    }

    // 只修正前方小角度偏差，不改变飞行速度或穿过障碍
    private void steer() {
        var velocity=getDeltaMovement();
        var aim=velocity.normalize();
        var direction=aim;
        double best=.97;
        var area=getBoundingBox().expandTowards(aim.scale(16)).inflate(4);
        for (var mob:level().getEntitiesOfClass(Mob.class,area,this::wild)) {
            if (mob.onGround() || mob.isInWaterOrBubble() || !canHitEntity(mob)) continue;
            var center=mob.getBoundingBox().getCenter();
            var delta=center.subtract(position());
            if (delta.lengthSqr()>256) continue;
            var next=delta.normalize();
            double alignment=aim.dot(next);
            if (alignment>best && clear(position(),center)) {
                direction=next;
                best=alignment;
            }
        }
        if (direction!=aim) {
            setDeltaMovement(aim.lerp(direction,.25).normalize().scale(velocity.length()));
            hasImpulse=true;
        }
    }

    // 直击仍由箭本身处理，防止爆炸再打一次或绕过盾牌、护甲和慈悲。
    private void burst(ServerLevel world,Vec3 at,Entity direct) {
        var blast=new ExplosionDamageCalculator() {
            private boolean affected(Entity target) {
                return target instanceof LivingEntity && target!=direct && target!=getOwner() && canHitEntity(target);
            }
            @Override public boolean shouldDamageEntity(Explosion explosion,Entity target) { return affected(target); }
            @Override public float getKnockbackMultiplier(Entity target) { return affected(target)?.45f:0; }
            @Override public float getEntityDamageAmount(Explosion explosion,Entity target) {
                // 去掉原版保底的一点伤害，完全挡住冲击的墙后不会受伤。
                return Math.max(0,super.getEntityDamageAmount(explosion,target)-1)*.25f;
            }
        };
        // 不破坏地形时原版选用小粒子分支，两条分支都指定 TNT 的爆炸烟团。
        world.explode(this,null,blast,at.x,at.y,at.z,4f,false,Level.ExplosionInteraction.NONE,
                ParticleTypes.EXPLOSION_EMITTER,ParticleTypes.EXPLOSION_EMITTER,SoundEvents.GENERIC_EXPLODE);
        discard();
    }

    @Override protected void onHitEntity(EntityHitResult hit) {
        super.onHitEntity(hit);
        if (level() instanceof ServerLevel world && head().equals(FieldArchery.FIRE))
            burst(world,hit.getLocation(),hit.getEntity());
    }

    @Override protected void onHitBlock(BlockHitResult hit) {
        super.onHitBlock(hit);
        if (level() instanceof ServerLevel server && head().equals(FieldArchery.FIRE)) {
            burst(server,hit.getLocation().relative(hit.getDirection(),.05),null);
            return;
        }
        if (!(level() instanceof ServerLevel world) || !head().equals(FieldArchery.ECHO)) return;
        var at=hit.getLocation().relative(hit.getDirection(),.2);
        playSound(SoundEvents.NOTE_BLOCK_FLUTE.value(),1.1f,.7f);
        world.sendParticles(ParticleTypes.NOTE,at.x,at.y,at.z,5,.4,.2,.4,.1);
        // 只发出一次寻路请求，不替换已有战斗目标或强制移动
        for (var mob:world.getEntitiesOfClass(Mob.class,getBoundingBox().inflate(10),this::wild)) {
            if (mob.getTarget()!=null || mob.distanceToSqr(at)>100 || !clear(at,mob.getEyePosition())) continue;
            mob.getNavigation().moveTo(at.x,at.y,at.z,1);
        }
    }

    @Override protected void doPostHurtEffects(LivingEntity victim) {
        super.doPostHurtEffects(victim);
        if (!(level() instanceof ServerLevel world)) return;
        switch (head()) {
            case FieldArchery.SILK -> {
                if (!victim.isOnFire() && !isOnFire()) {
                    victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,60,2),getOwner());
                    world.sendParticles(ParticleTypes.POOF,victim.getX(),victim.getY(.25),victim.getZ(),8,.24,.12,.24,.015);
                }
            }
            case FieldArchery.ARC -> {
                if (victim.isInWaterOrBubble()) discharge(world,victim);
            }
        }
    }

    private boolean hostile(Mob mob) {
        String id=DayNightEcology.id(mob);
        return mob instanceof Enemy || MiststarAggro.HOSTILE.contains(id) || MiststarAggro.NIGHT_HOSTILE.contains(id)
                || mob.getTarget()!=null && mob.getTarget()==getOwner();
    }

    private void discharge(ServerLevel world,LivingEntity victim) {
        var shooter=getOwner() instanceof LivingEntity living?living:null;
        Conditions.shock(victim,shooter,20);
        var start=victim.getBoundingBox().getCenter();
        world.sendParticles(ParticleTypes.ELECTRIC_SPARK,start.x,start.y,start.z,10,.25,.25,.25,.04);
        // 只传导到最近的一只涉水敌人，跳跃伤害不再触发箭头效果
        var next=world.getEntitiesOfClass(Mob.class,victim.getBoundingBox().inflate(4),m->m!=victim
                && m.isInWaterOrBubble() && victim.distanceToSqr(m)<=16 && wild(m) && hostile(m)
                && clear(start,m.getBoundingBox().getCenter())).stream()
                .min(Comparator.comparingDouble(m->victim.distanceToSqr(m))).orElse(null);
        if (next==null || !next.hurt(damageSources().arrow(this,shooter==null?this:shooter),3)) return;
        Conditions.shock(next,shooter,20);
        for (int i=1;i<=12;i++) {
            var at=start.lerp(next.getBoundingBox().getCenter(),i/12.0);
            world.sendParticles(ParticleTypes.ELECTRIC_SPARK,at.x,at.y,at.z,1,.04,.04,.04,.005);
        }
    }
}
