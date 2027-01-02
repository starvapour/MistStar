package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;
import static cn.miststar.SluicefishGeometry.*;

/** Chapter 58. Historical marine fauna, with no present-day biome entry. */
final class Sluicefish extends WaterAnimal {
    static final String ID="sluicefish", DROP=ID+"_scute";
    static DeferredHolder<EntityType<?>, EntityType<Sluicefish>> TYPE;
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(Sluicefish.class,EntityDataSerializers.INT);
    private static final int RELOAD=108, BURST=18;
    private int recovery, volley, flee;
    private BlockPos refuge;
    private AuroraFish opponent;
    private Vec3 bearing=Vec3.ZERO,course=Vec3.ZERO;
    static void register() {
        TYPE=Wildlife.animal(ID,Sluicefish::new,.875f,.4375f,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,8).add(Attributes.ARMOR,2));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    Sluicefish(EntityType<? extends Sluicefish> type,Level world) { super(type,world); }
    @Override protected void registerGoals() {}
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MODE,SWIM);
    }
    int mode() { return entityData.get(MODE); }
    void preview(int form) {
        if (!isAddedToLevel()) entityData.set(MODE,switch(form){case 1->FILL;case 2->JET;default->WAIT;});
    }
    static boolean habitat(EntityType<Sluicefish> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (!w.hasChunkAt(p) || !w.isWaterAt(p) || !w.getBlockState(p).getCollisionShape(w,p).isEmpty()) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        return PlanetEcology.nativeWorld(w.getLevel())
                && w.getEntitiesOfClass(Sluicefish.class,new AABB(p).inflate(32),Entity::isAlive).size()<3;
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("SluiceRecovery",recovery);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        recovery=Math.clamp(tag.getInt("SluiceRecovery"),0,RELOAD);
        stopVolley();
        refuge=null;
    }
    private void stopVolley() {
        volley=0;
        opponent=null;
        entityData.set(MODE,SWIM);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (isAlive() && level() instanceof ServerLevel && !(volley>0 && source.getEntity()==opponent)) {
            stopVolley();
            refuge=null;
            flee=36;
            var from=source.getSourcePosition();
            course=from==null?getLookAngle().reverse():position().subtract(from).normalize();
            if (course.lengthSqr()<.01) course=getLookAngle().reverse();
        }
        return true;
    }
    private boolean meadow(BlockPos p) {
        return level().hasChunkAt(p) && level().getBlockState(p).is(Shore.block("meadow_seagrass")) && level().isWaterAt(p);
    }
    private boolean room(Vec3 delta) {
        AABB box=getBoundingBox().move(delta).deflate(.0001);
        for (var q:BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ)))
            if (!level().hasChunkAt(q) || !level().isWaterAt(q)) return false;
        return level().noCollision(this,box);
    }
    // Reject all air gaps, even when the ray only crosses the corner of an empty voxel.
    boolean waterLine(Vec3 from,Vec3 to) {
        if (from.distanceToSqr(to)>49) return false;
        for(var p:BlockPos.betweenClosed(BlockPos.containing(from),BlockPos.containing(to))) {
            if (!level().hasChunkAt(p)) return false;
            if (!level().isWaterAt(p) && new AABB(p).clip(from,to).isPresent()) return false;
        }
        return level().isWaterAt(BlockPos.containing(from)) && level().isWaterAt(BlockPos.containing(to))
                && level().clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()==HitResult.Type.MISS;
    }
    BlockPos seek() {
        var here=blockPosition();
        for(var p:BlockPos.withinManhattan(here,3,2,3)) {
            if (!meadow(p)) continue;
            Vec3 d=Vec3.atBottomCenterOf(p).subtract(position());
            if (room(d) && waterLine(getBoundingBox().getCenter(),getBoundingBox().getCenter().add(d))) return p.immutable();
        }
        return null;
    }
    private void face(Vec3 d) {
        if (d.horizontalDistanceSqr()>.000001) setYRot((float)Math.toDegrees(Math.atan2(-d.x,d.z)));
        yBodyRot=yHeadRot=getYRot();
        setXRot((float)Math.clamp(-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())),-MAX_PITCH,MAX_PITCH));
    }
    private boolean eligible(AuroraFish fish) {
        return fish.isAlive() && fish.level()==level() && fish.isInWater() && !fish.calm() && !fish.hasCustomName() && !isAlliedTo(fish);
    }
    private void listen() {
        var eye=getBoundingBox().getCenter();
        double best=36;
        for (var fish:level().getEntitiesOfClass(AuroraFish.class,getBoundingBox().inflate(6),this::eligible)) {
            if (fish.isInvisible() && fish.getDeltaMovement().lengthSqr()<.0004) continue;
            Vec3 sample=fish.getBoundingBox().getCenter();
            Vec3 d=sample.subtract(eye);
            if (d.lengthSqr()>=best || d.lengthSqr()<1 || Math.abs(d.y)>.21*d.horizontalDistance() || !waterLine(eye,sample)) continue;
            best=d.lengthSqr();
            opponent=fish;
            bearing=d.normalize();
        }
        if (opponent!=null) {
            volley=BURST;
            recovery=RELOAD;
        }
    }
    Vec3 mouth() {
        return getBoundingBox().getCenter().add(Vec3.directionFromRotation(getXRot(),getYRot()).scale(lip(mode())*UNIT*getScale()));
    }
    private void shoot(ServerLevel w) {
        var origin=mouth();
        var end=origin.add(bearing.scale(6));
        LivingEntity first=null;
        double distance=6;
        for (var e:w.getEntitiesOfClass(LivingEntity.class,new AABB(origin,end).inflate(.04),e->e!=this && e.isAlive() && !e.isSpectator())) {
            var b=e.getBoundingBox();
            var hit=b.contains(origin)?origin:b.clip(origin,end).orElse(null);
            if (hit!=null && origin.distanceTo(hit)<distance) {
                first=e;
                distance=origin.distanceTo(hit);
            }
        }
        var stop=origin.add(bearing.scale(distance));
        if (!waterLine(getBoundingBox().getCenter(),stop)) return;
        playSound(SoundEvents.FIRE_EXTINGUISH,.24f,1.7f);
        int steps=Math.max(1,(int)Math.ceil(distance*3));
        for(int i=0;i<=steps;i++) {
            Vec3 q=origin.add(bearing.scale(distance*i/steps));
            w.sendParticles(ParticleTypes.BUBBLE,q.x,q.y,q.z,1,.004,.004,.004,0);
        }
        if (first==opponent && opponent.hurt(damageSources().mobAttack(this),3)) {
            for(var p:w.players()) if (!p.isSpectator() && distanceToSqr(p)<=64 && p.hasLineOfSight(this))
                Wildlife.award(p,"hear_the_hiss");
        }
    }
    private void attack(ServerLevel w) {
        // Hold the original bearing. Moving targets can dodge without breaking invisibility.
        face(bearing);
        setDeltaMovement(Vec3.ZERO);
        int step=(BURST-volley)%6;
        entityData.set(MODE,step<4?FILL:JET);
        if (step==4) shoot(w);
        if (volley>0 && --volley==0) opponent=null;
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isEffectiveAi() || !isInWater() || !(level() instanceof ServerLevel w)) {
            if (!level().isClientSide && !isInWater()) stopVolley();
            super.travel(input);
            return;
        }
        if (recovery>0) recovery--;
        if (volley>0) {
            if (eligible(opponent)) { attack(w); return; }
            stopVolley();
        }
        var p=blockPosition();
        int clock=tickCount+getId();
        if (flee==0 && meadow(p)) refuge=p;
        else if (refuge!=null && !meadow(refuge)) refuge=null;
        if (flee==0 && refuge==null && clock%32==0) refuge=seek();
        Vec3 d=refuge==null?null:Vec3.atBottomCenterOf(refuge).subtract(position());
        if (d!=null && d.lengthSqr()<.0025) {
            setDeltaMovement(Vec3.ZERO);
            entityData.set(MODE,WAIT);
            setXRot(0);
            if (recovery==0 && clock%10==0) listen();
            if (volley>0) attack(w);
            return;
        }
        entityData.set(MODE,SWIM);
        if (d!=null) course=d.normalize();
        else if (flee==0 && (clock%45==0 || course.lengthSqr()<.01))
            course=Vec3.directionFromRotation(random.nextFloat()*32-12,random.nextFloat()*360);
        var v=course.scale(flee>0?.14:.045);
        if (flee>0) flee--;
        if (!room(v)) {
            course=Vec3.directionFromRotation(random.nextFloat()*45-23,random.nextFloat()*360);
            refuge=null;
            setDeltaMovement(Vec3.ZERO);
            return;
        }
        setDeltaMovement(v);
        move(MoverType.SELF,v);
        face(v);
    }
}
