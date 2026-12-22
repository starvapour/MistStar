package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;

final class SighWhale extends WaterAnimal {
    private static final EntityDataAccessor<Integer> ROLL=SynchedEntityData.defineId(SighWhale.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> STAGE=SynchedEntityData.defineId(SighWhale.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> CRADLE=SynchedEntityData.defineId(SighWhale.class,EntityDataSerializers.LONG);
    private java.util.UUID motherId;
    private SighWhale nursing;
    private int nurseRest;
    private boolean preview;

    boolean study() { return preview; }
    void showFamily(boolean pair) { if (!isAddedToLevel()) preview=pair; }
    double fold(float partial) {
        if (preview) return 1;
        long start=entityData.get(CRADLE);
        return start<0?0:SighCradle.tension(level().getGameTime()-start+(double)partial);
    }
    boolean cradling() { return nursing!=null && fold(0)>.95; }
    Vec3 restingSpot(SighWhale calf) {
        double unit=SighWhaleGeometry.SCALE*getScale()/16.;
        var facing=Vec3.directionFromRotation(0,getYRot());
        return position().add(facing.scale(-SighCradle.Z*unit)).add(0,
                getBbHeight()*.5+SighCradle.HEIGHT*unit-calf.getBbHeight()*.5,0);
    }
    private boolean safePair(SighWhale calf,Vec3 spot) {
        if (isBaby() || calf.stage()!=1 || calf.escort!=this || !getUUID().equals(calf.motherId)
                || !isAlive() || !calf.isAlive() || isRemoved() || calf.isRemoved() || calf.level()!=level()
                || isPassenger() || calf.isPassenger() || !isInWater() || !calf.isInWater()
                || roll()!=0 || flee>0 || calf.flee>0 || hurtTime>0 || calf.hurtTime>0
                || Math.abs(getScale()-1)>.001 || Math.abs(calf.getScale()-.1)>.001) return false;
        // 抱合后连鳍与白须的水域。收放期间再检查自由须上方的开敞空间。
        var box=AABB.ofSize(spot.add(0,.26,0),3.17,.52,3.17);
        if (!CanopyFanbackGiant.loaded(level(),box) || !level().noCollision(calf,box)) return false;
        if (nursing==null || fold(0)<1) {
            var loose=AABB.ofSize(position().add(0,4.1,0),4.6,2.7,4.6);
            if (!CanopyFanbackGiant.loaded(level(),loose) || !level().noCollision(calf,loose)) return false;
        }
        for (var q:BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY,box.minZ),
                BlockPos.containing(box.maxX,box.maxY,box.maxZ))) if (!level().isWaterAt(q)) return false;
        return true;
    }
    private void release() {
        if (nursing==null) return;
        nursing=null;
        nurseRest=440;
        entityData.set(CRADLE,-1L);
    }
    private void checkCalf() {
        if (nurseRest>0) nurseRest--;
        if (nursing==null) return;
        var spot=restingSpot(nursing);
        if (level().getGameTime()-entityData.get(CRADLE)>=SighCradle.LENGTH || !safePair(nursing,spot)
                || nursing.position().distanceToSqr(spot)>.08*.08) release();
    }
    private boolean receive(SighWhale calf) {
        if (nurseRest>0 || nursing!=null && nursing!=calf || rest<=0 && nursing==null) return false;
        var spot=restingSpot(calf);
        if (!safePair(calf,spot)) return false;
        var gap=spot.subtract(calf.position());
        if (gap.lengthSqr()>.06*.06) {
            calf.course=gap.normalize().scale(Math.min(.16,gap.length()*.22));
            return true;
        }
        if (nursing==null) {
            nursing=calf;
            entityData.set(CRADLE,level().getGameTime());
            rest=Math.max(rest,SighCradle.LENGTH+2);
            course=Vec3.ZERO;
            calf.playSound(SoundEvents.DOLPHIN_AMBIENT_WATER,.6f,1.38f);
            playSound(SoundEvents.DOLPHIN_AMBIENT_WATER,1.1f,.54f);
        }
        calf.setPos(spot.x,spot.y,spot.z);
        calf.setYRot(getYRot());
        calf.yBodyRot=calf.yHeadRot=getYRot();
        calf.course=Vec3.ZERO;
        return true;
    }

    // 选择实际侧躯的平直皮肤，避开鳃褶、眼和胸鳍。只用于成年清洁目标。
    Vec3 cleaningPoint(Vec3 fish,float fishHeight) {
        double scale=SighWhaleGeometry.SCALE*getScale()/16.;
        var center=position().add(0,getBbHeight()*.5,0);
        var forward=Vec3.directionFromRotation(0,getYRot());
        var right=new Vec3(-forward.z,0,forward.x);
        var offset=fish.add(0,fishHeight*.5-.010,0).subtract(center);
        double z=Math.clamp(-offset.dot(forward)/scale,-.54,5.46);
        double y=Math.clamp(offset.y/scale,-.44,3.46);
        int side=offset.dot(right)<0?-1:1;
        // side 第六段 x=-11.88..12.12。杯缘朝前约 9.3 像素，取微小压入量。
        double reach=9.12*CleanerSuckerfishGeometry.SCALE/16.;
        return center.add(right.scale((side*12+.12)*scale+side*reach))
                .add(forward.scale(-z*scale)).add(0,y*scale-fishHeight*.5+.010,0);
    }
    float cleaningYaw(Vec3 fish) {
        var forward=Vec3.directionFromRotation(0,getYRot());
        var offset=fish.subtract(position());
        return getYRot()+(offset.z*forward.x-offset.x*forward.z<0?90:-90);
    }

    private int growth;
    private boolean bringCalf;
    private SighWhale escort;
    private Vec3 course=Vec3.ZERO;
    private int flee,rest,cooldown;

    SighWhale(EntityType<? extends SighWhale> type,Level world) { super(type,world); }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CRADLE,-1L);
        builder.define(ROLL,0);
        builder.define(STAGE,0);
    }
    int roll() { return entityData.get(ROLL); }

    int stage() { return entityData.get(STAGE); }
    @Override public boolean isBaby() { return stage()!=0; }

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor world,DifficultyInstance difficulty,MobSpawnType reason,SpawnGroupData group) {
        var result=super.finalizeSpawn(world,difficulty,reason,group);
        bringCalf=reason==MobSpawnType.COMMAND || (reason==MobSpawnType.NATURAL && random.nextInt(4)==0);
        return result;
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (motherId!=null && stage()!=0) tag.putUUID("SighDam",motherId);
        tag.putInt("CalfTicks",growth);
        tag.putBoolean("BringCalf",bringCalf);
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        bringCalf=tag.getBoolean("BringCalf");
        release();
        escort=null;
        nurseRest=0;
        entityData.set(CRADLE,-1L);
        motherId=tag.hasUUID("SighDam")?tag.getUUID("SighDam"):null;
        setGrowth(tag.getInt("CalfTicks"));
    }

    private void setGrowth(int ticks) {
        growth=ticks;
        int next=ticks>48000?1:ticks>24000?2:ticks>0?3:0;
        if (stage()==next) return;
        entityData.set(STAGE,next);
        getAttribute(Attributes.SCALE).setBaseValue(next==1?.10:next==2?.20:next==3?.48:1);
        refreshDimensions();
        if (next!=1 && escort!=null && escort.nursing==this) escort.release();
        if (next==0) { escort=null; motherId=null; }
    }

    // 仅在成鲸成功入水后尝试一次，避免出生检查失败留下孤立幼鲸
    private void spawnCalf(ServerLevel world) {
        bringCalf=false;
        var calf=Wildlife.WHALE.get().create(world);
        calf.setGrowth(72000);
        for (var side:Direction.Plane.HORIZONTAL) {
            var pos=blockPosition().relative(side,3).above();
            if (!world.hasChunkAt(pos) || !world.isWaterAt(pos)) continue;
            calf.moveTo(Vec3.atBottomCenterOf(pos));
            if (!world.noCollision(calf)) continue;
            calf.escort=this;
            calf.motherId=getUUID();
            if (world.addFreshEntity(calf)) rest=Math.max(rest,100);
            return;
        }
    }

    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel world)) return;
        if (bringCalf && isInWater()) spawnCalf(world);
        if (!isBaby()) checkCalf();
        if (growth==0) return;
        // 长大前检查扩大的碰撞箱，狭窄处留在原阶段
        if (growth==1 || growth==24001 || growth==48001) {
            float scale=growth==1?1:growth==24001?.48f:.20f;
            if (!world.noCollision(this,getType().getDimensions().scale(scale).makeBoundingBox(position()))) return;
        }
        setGrowth(growth-1);
    }

    private boolean followAdult() {
        if (escort!=null && (!escort.isAlive() || escort.level()!=level() || distanceToSqr(escort)>32*32)) escort=null;
        if (motherId!=null && (escort==null || tickCount%40==1) && level() instanceof ServerLevel world
                && world.getEntity(motherId) instanceof SighWhale dam && dam.isAlive() && !dam.isBaby()
                && distanceToSqr(dam)<=32*32) escort=dam;
        if (escort==null && tickCount%40==1)
            escort=level().getNearestEntity(level().getEntitiesOfClass(SighWhale.class,getBoundingBox().inflate(24),
                    w->!w.isBaby() && w.isAlive()),net.minecraft.world.entity.ai.targeting.TargetingConditions.forNonCombat().range(24),this,getX(),getY(),getZ());
        if (escort==null) return false;
        if (stage()==1 && motherId!=null && escort.receive(this)) return true;
        var target=escort.position().add(0,escort.getBbHeight()+.15,0);
        if (!level().isWaterAt(BlockPos.containing(target))) target=escort.position().add(0,1,0);
        var delta=target.subtract(position());
        course=delta.normalize().scale(Math.min(.16,delta.length()*.09));
        return true;
    }

    static boolean habitat(EntityType<SighWhale> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        int depth=w.getSeaLevel()-p.getY();
        return depth>=4 && depth<=12 && w.isWaterAt(p.below()) && w.isWaterAt(p) && w.isWaterAt(p.above())
                && w.isWaterAt(p.above(2)) && w.getEntitiesOfClass(SighWhale.class,new AABB(p).inflate(40)).isEmpty();
    }

    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        release();
        if (escort!=null && escort.nursing==this) escort.release();
        if (isAlive() && isInWater() && source.getEntity()!=null) {
            rest=0;
            if (!isBaby() && source.getEntity() instanceof OceanSquid squid && !squid.lantern()) defend(squid);
            else {
                flee=45;
                course=position().subtract(source.getEntity().position()).normalize().scale(.21);
            }
        }
        return true;
    }

    private void defend(OceanSquid squid) {
        if (cooldown>0 || !(level() instanceof ServerLevel w)) return;
        release();
        cooldown=90;
        rest=0;
        entityData.set(ROLL,24);
        playSound(SoundEvents.DOLPHIN_HURT,1.4f,.52f);
        w.sendParticles(ParticleTypes.BUBBLE,getX(),getY()+1,getZ(),64,2,.8,2,.16);
        squid.hurt(damageSources().mobAttack(this),18);
    }

    private int lastClean=-600;
    boolean acceptCleaning() {
        if (flee>0 || roll()>0 || tickCount-lastClean<600) return false;
        lastClean=tickCount;
        rest=nursing==null?65:Math.max(rest,65);
        removeEffect(net.minecraft.world.effect.MobEffects.POISON);
        heal(2);
        return true;
    }

    @Override public void travel(Vec3 input) {
        if (!isInWater()) {
            super.travel(input);
            return;
        }
        if (!isEffectiveAi()) return;
        if (cooldown>0) cooldown--;
        if (roll()>0) entityData.set(ROLL,roll()-1);
        if (!isBaby() && cooldown==0 && tickCount%5==0) {
            for (var squid:level().getEntitiesOfClass(OceanSquid.class,getBoundingBox().inflate(1.6),
                    s->s.isAlive() && s.isInWater() && s.attacking(this) && hasLineOfSight(s))) {
                defend(squid);
                break;
            }
        }
        // 巡游时偶尔停下，只取口前经过的野生小鱼
        if (flee>0) flee--;
        else if (rest>0 && (escort==null || escort.nursing!=this)) {
            rest--;
            course=Vec3.ZERO;
        } else if ((!isBaby() || !followAdult()) && (horizontalCollision || verticalCollision || course.lengthSqr()<.0001 || tickCount%120==1)) {
            double angle=random.nextDouble()*Math.PI*2;
            int depth=level().getSeaLevel()-blockPosition().getY();
            double lift=verticalCollision?.045:Math.clamp((depth-6)*.009,-.05,.05);
            course=new Vec3(Math.sin(angle)*.09,lift,Math.cos(angle)*.09);
            if (tickCount%120==1 && random.nextInt(5)==0) {
                rest=55;
                playSound(SoundEvents.DOLPHIN_AMBIENT_WATER,1.2f,.5f);
            }
        }
        if (course.horizontalDistanceSqr()>1e-6) {
            setYRot((float)Math.toDegrees(Math.atan2(-course.x,course.z)));
            yBodyRot=yHeadRot=getYRot();
        }
        if (!isBaby() && tickCount%100==0 && roll()==0 && flee==0) {
            var mouth=getBoundingBox().getCenter().add(getLookAngle().scale(4));
            for (var fish:level().getEntitiesOfClass(AbstractFish.class,AABB.ofSize(mouth,1.8,1,1.5),
                    f->f.isAlive() && f.isInWater() && f.getBbWidth()<.75f && f.getType()!=Wildlife.CLEANER.get() && !f.fromBucket() && !f.hasCustomName() && hasLineOfSight(f))) {
                if (fish.hurt(damageSources().mobAttack(this),5)) heal(1);
                break;
            }
        }
        var velocity=roll()>0?Vec3.ZERO:course;
        setDeltaMovement(velocity);
        move(MoverType.SELF,velocity);
    }
}
