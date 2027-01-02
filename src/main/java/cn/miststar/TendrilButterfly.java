package cn.miststar;

import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import org.joml.Vector3f;

final class TendrilButterfly extends FlyingMob {
    static final String ID="spirit_tendril_butterfly", TENDRIL=ID+"_tendril";
    private static final EntityDataAccessor<Byte> STAGE=SynchedEntityData.defineId(TendrilButterfly.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> FORM=SynchedEntityData.defineId(TendrilButterfly.class,EntityDataSerializers.BYTE);
    static final DustParticleOptions LILAC=new DustParticleOptions(new Vector3f(.75f,.42f,1),.84f);
    private UUID target;
    private int age,fright,watch,delay,formation,rest;
    private Vec3 drift=Vec3.ZERO;
    TendrilButterfly(EntityType<? extends TendrilButterfly> type,Level w) { super(type,w); setNoGravity(true); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(STAGE,(byte)0);
        b.define(FORM,(byte)0);
    }
    @Override public float getPickRadius() { return form()==0?.12f:1.7f; }
    @Override public boolean isPushable() { return false; }
    @Override protected void pushEntities() {}
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(form()==0?1:8); }
    float opening() { return entityData.get(STAGE)/20f; }
    int form() { return entityData.get(FORM); }
    static boolean habitat(EntityType<TendrilButterfly> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random) {
        return w.isEmptyBlock(p) && w.isEmptyBlock(p.above()) && LocalWeather.nuclearRegion(w.getBiome(p.atY(192)))
                && w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        if (reason==MobSpawnType.NATURAL && w instanceof ServerLevel level && nearby(level,blockPosition())>=4) return false;
        return super.checkSpawnRules(w,reason);
    }
    static int nearby(ServerLevel w,BlockPos p) {
        return w.getEntitiesOfClass(TendrilButterfly.class,new AABB(p).inflate(26,32,26),Entity::isAlive).size();
    }
    static int emerge(ServerLevel w,BlockPos p) {
        if (!PlanetEcology.nativeWorld(w) || !w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)) return 0;
        int limit=4-nearby(w,p),n=0;
        if (limit<=0) return 0;
        var type=Wildlife.TENDRIL.get();
        for (var q:BlockPos.withinManhattan(p,4,2,4)) {
            if (!w.hasChunkAt(q) || !habitat(type,w,MobSpawnType.EVENT,q,w.random)) continue;
            var butterfly=type.create(w);
            butterfly.moveTo(Vec3.atBottomCenterOf(q));
            if (!w.noCollision(butterfly) || !w.isUnobstructed(butterfly)) continue;
            butterfly.age=-8*n;
            if (w.addFreshEntity(butterfly)) {
                w.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,w.getBlockState(q.below())),
                        q.getX()+.5,q.getY()+.12,q.getZ()+.5,8,.25,.12,.25,.04);
                if (++n>=limit) break;
            }
        }
        if (n>0) w.playSound(null,p,SoundEvents.STONE_BREAK,net.minecraft.sounds.SoundSource.NEUTRAL,.8f,.6f);
        return n;
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Open",Math.min(90,age));
        tag.putInt("Rest",rest);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        age=Math.clamp(tag.getInt("Open"),-32,90);
        rest=Math.clamp(tag.getInt("Rest"),0,480);
    }
    @Override public boolean hurt(DamageSource src,float amount) {
        if (!super.hurt(src,amount)) return false;
        if (isAlive() && !level().isClientSide && !(src.getEntity() instanceof EclipseBee)) {
            fright=40;
            target=null;
            formation=0;
            entityData.set(FORM,(byte)0);
            var origin=src.getSourcePosition();
            drift=origin==null?new Vec3(0,.16,0):position().subtract(origin).normalize().scale(.22).add(0,.08,0);
        }
        return true;
    }
    private boolean prey(LivingEntity e) {
        return e!=null && e.level()==level() && e.isAlive() && !e.isRemoved()
                && !e.hasCustomName() && e instanceof Mob mob && !mob.isLeashed() && !e.isPassenger()
                && (e instanceof EclipseBee bee && !bee.sheltered() || e instanceof EclipseColony hive && !hive.falling())
                && distanceToSqr(e)<36*36;
    }
    private void seek(ServerLevel w) {
        watch=12+random.nextInt(10);
        target=null;
        double best=Double.MAX_VALUE;
        for (var e:w.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(24,32,24),this::prey)) {
            var d=distanceToSqr(e)+(e instanceof EclipseColony?400:0);
            if (d>=best || !hasLineOfSight(e)) continue;
            best=d;
            target=e.getUUID();
        }
    }
    private Vec3 targetPoint(LivingEntity enemy) {
        // 巢底到中心已经有十四格，按近侧实心巢面判程，避免触须隔着巢壁瞄准中心
        if (enemy instanceof EclipseColony hive) return hive.contact(getEyePosition());
        return enemy.getBoundingBox().getCenter();
    }
    private void cast(ServerLevel w,LivingEntity enemy,Vec3 end) {
        var from=getEyePosition();
        for (int i=0;i<12;i++) {
            var v=from.lerp(end,i/12.);
            w.sendParticles(LILAC,v.x,v.y,v.z,1,.03,.04,.03,.01);
        }
        playSound(SoundEvents.TRIDENT_THROW.value(),.42f,1.6f);
        if (enemy.hurt(damageSources().mobAttack(this),enemy instanceof EclipseColony?form()==2?14:2:4)
                && !enemy.isAlive()) heal(4);
        delay=32;
    }
    private void gather(ServerLevel w) {
        if (rest!=0 || formation!=0 || !w.canSeeSky(blockPosition())) return;
        var group=w.getEntitiesOfClass(TendrilButterfly.class,getBoundingBox().inflate(16),
                other->other.isAlive() && other.opening()>.8 && other.fright==0 && hasLineOfSight(other));
        if (group.size()<3 || group.stream().anyMatch(other->other.rest>0)) return;
        for (var other:group) other.rest=480;
        formation=130;
        entityData.set(FORM,(byte)1);
        playSound(SoundEvents.AMETHYST_BLOCK_RESONATE,1,.62f);
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isEffectiveAi()) return;
        var w=(ServerLevel)level();
        if (age<90) age++;
        entityData.set(STAGE,(byte)Math.clamp((age-16)/2,0,20));
        if (delay>0) delay--;
        if (rest>0) rest--;
        if (formation>0) formation--;
        entityData.set(FORM,(byte)(formation>84?1:formation>0?2:0));
        if (age<15) { setDeltaMovement(Vec3.ZERO); return; }
        var v=Vec3.ZERO;
        if (fright>0) { fright--; v=drift; }
        else {
            if (--watch<=0) seek(w);
            var foe=target==null?null:w.getEntity(target);
            if (foe instanceof LivingEntity e && prey(e) && hasLineOfSight(e)) {
                if (watch%12==0 && age>60) gather(w);
                var point=targetPoint(e);
                var delta=point.subtract(getBoundingBox().getCenter());
                if (opening()>.8 && delay==0 && delta.lengthSqr()<14*14) cast(w,e,point);
                if (opening()==1 && form()!=1) v=delta.normalize().scale(delta.lengthSqr()>49?.18:-.05);
                else if (form()==1) v=new Vec3(0,.045,0);
            } else {
                if (age<65) v=new Vec3(0,.055*opening(),0);
                else {
                    if (horizontalCollision || verticalCollision || tickCount%54==1 || drift.lengthSqr()==0)
                        drift=Vec3.directionFromRotation(random.nextFloat()*50-25,random.nextFloat()*360).scale(.065);
                    v=drift;
                    if (!w.isEmptyBlock(blockPosition().below())) v=v.add(0,.045,0);
                    else if (w.isEmptyBlock(blockPosition().below(4))) v=v.add(0,-.03,0);
                }
            }
        }
        if (form()==2 && formation%24==0) {
            for (var bee:w.getEntitiesOfClass(EclipseBee.class,getBoundingBox().inflate(8))) {
                if (!prey(bee) || !hasLineOfSight(bee)) continue;
                var push=bee.position().subtract(position()).normalize().scale(.6);
                bee.gust(push.add(0,.12,0));
            }
            playSound(SoundEvents.ELYTRA_FLYING,.38f,.8f);
        }
        if (!w.hasChunkAt(BlockPos.containing(position().add(v)))) v=Vec3.ZERO;
        setDeltaMovement(v);
        move(MoverType.SELF,v);
        if (v.horizontalDistanceSqr()>.001) setYRot((float)Math.toDegrees(Math.atan2(-v.x,v.z)));
    }
}
