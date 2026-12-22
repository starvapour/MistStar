package cn.miststar;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

final class EclipseBee extends FlyingMob {
    static final String ID="eclipse_bee", SHELL=ID+"_hive_fragment";
    private static final EntityDataAccessor<Boolean> SHELTER=SynchedEntityData.defineId(EclipseBee.class,EntityDataSerializers.BOOLEAN);
    private UUID colony,enemy;
    private int wing,anger,search,sting,buzz;
    private Vec3 drift=Vec3.ZERO;
    EclipseBee(EntityType<? extends EclipseBee> type,Level level) { super(type,level); setNoGravity(true); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(SHELTER,false);
    }
    boolean sheltered() { return entityData.get(SHELTER); }
    @Override public boolean isPickable() { return !sheltered() && super.isPickable(); }
    @Override public boolean isPushable() { return false; }
    @Override protected void pushEntities() {}
    @Override public net.minecraft.world.phys.AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(2); }
    void bind(EclipseColony hive,int seat) { colony=hive.getUUID(); wing=seat; }
    boolean belongsTo(EclipseColony hive) { return hive.getUUID().equals(colony); }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (colony!=null) tag.putUUID("Queen",colony);
        tag.putInt("Station",wing);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        colony=tag.hasUUID("Queen")?tag.getUUID("Queen"):null;
        wing=tag.getInt("Station");
    }
    void provoke(LivingEntity e) {
        if (e instanceof EclipseBee || e instanceof EclipseColony || !eligible(e)) return;
        enemy=e.getUUID();
        anger=180;
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (level() instanceof ServerLevel w && source.getEntity() instanceof LivingEntity threat) {
            provoke(threat);
            int n=0;
            for (var bee:w.getEntitiesOfClass(EclipseBee.class,getBoundingBox().inflate(14),b->b!=this && b.isAlive())) {
                bee.provoke(threat);
                if (++n==3) break;
            }
        }
        return true;
    }
    private boolean eligible(LivingEntity e) {
        if (!e.isAlive() || e.isSpectator() || e.level()!=level() || e.isRemoved()) return false;
        if (e instanceof Player p) return !p.isCreative() && level().getDifficulty()!=Difficulty.PEACEFUL;
        return e instanceof TendrilButterfly || (!e.hasCustomName() && e instanceof Mob m
                && !m.isPersistenceRequired() && !m.isLeashed() && !m.isBaby() && !m.isPassenger()
                && !(m instanceof TamableAnimal pet && pet.isTame())
                && (m instanceof GlowEyeVulture || m instanceof net.minecraft.world.entity.animal.FlyingAnimal flying && flying.isFlying()));
    }
    private boolean protectedByMist(LivingEntity e) {
        return e instanceof Player p && (p.isHolding(Wildlife.get("charged_mist")) || p.getVehicle() instanceof EclipseColony);
    }
    private void select(ServerLevel w,boolean cold) {
        search=9+random.nextInt(6);
        if (anger>0 || cold) return;
        enemy=null;
        double best=w.getMaxLocalRawBrightness(blockPosition())<5?9:100;
        for (var near:w.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(10),this::eligible)) {
            double d=distanceToSqr(near);
            if (d>=best || protectedByMist(near) || !hasLineOfSight(near)) continue;
            enemy=near.getUUID();
            best=d;
        }
    }
    boolean angry() { return anger>0; }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi()) return;
        var w=(ServerLevel)level();
        if (anger>0 && --anger==0) { enemy=null; search=0; }
        if (sting>0) sting--;
        EclipseColony hive=colony!=null && w.getEntity(colony) instanceof EclipseColony h && h.isAlive()?h:null;
        boolean cold=hive!=null && (hive.getY()>176 || w.getBiome(hive.blockPosition()).value().coldEnoughToSnow(hive.blockPosition()));
        var pos=position();
        if (cold) enemy=null;
        if (--search<=0) select(w,cold);
        var target=enemy==null?null:w.getEntity(enemy);
        var direction=Vec3.ZERO;
        if (target instanceof LivingEntity victim && eligible(victim) && (angry() || !protectedByMist(victim))
                && distanceToSqr(victim)<22*22 && hasLineOfSight(victim)) {
            var toward=victim.getBoundingBox().getCenter().subtract(pos);
            direction=toward.normalize().scale(.24);
            if (toward.lengthSqr()<1.55 && sting==0) {
                if (victim.hurt(damageSources().mobAttack(this),2)) {
                    playSound(SoundEvents.BEE_STING,.45f,.77f);
                    if (!victim.isAlive()) heal(2);
                }
                sting=22;
            }
        } else {
            if (target!=null || !angry()) enemy=null;
            if (hive!=null) {
                double t=(w.getGameTime()%960)*Math.PI/480+wing*2.0944;
                var goal=cold?hive.position().add(0,5,0):hive.position().add(22*Math.cos(t),4.5+2.8*Math.sin(3*t),22*Math.sin(t));
                var offset=goal.subtract(pos);
                direction=offset.normalize().scale(Math.min(.26,offset.length()*.115));
            } else {
                if (tickCount%36==1 || horizontalCollision || drift.lengthSqr()==0)
                    drift=Vec3.directionFromRotation(random.nextFloat()*34-17,random.nextFloat()*360).scale(.082);
                direction=drift;
                if (onGround() || !w.isEmptyBlock(blockPosition().below())) direction=direction.add(0,.12,0);
            }
        }
        entityData.set(SHELTER,cold && distanceToSqr(hive.position().add(0,5,0))<9);
        if (!sheltered() && --buzz<=0) {
            buzz=48+random.nextInt(31);
            playSound(angry()?SoundEvents.BEE_LOOP_AGGRESSIVE:SoundEvents.BEE_LOOP,.25f,1.18f+random.nextFloat()*.22f);
        }
        if (gust.lengthSqr()>.001) {
            direction=direction.add(gust);
            gust=gust.scale(.72);
        }
        fly(direction);
    }
    private Vec3 gust=Vec3.ZERO;
    void gust(Vec3 impulse) { gust=impulse; }
    private void fly(Vec3 v) {
        if (!level().hasChunkAt(BlockPos.containing(position().add(v)))) v=Vec3.ZERO;
        setDeltaMovement(v);
        move(MoverType.SELF,v);
        if (v.horizontalDistanceSqr()>.0001) setYRot((float)Math.toDegrees(Math.atan2(-v.x,v.z)));
    }
}
