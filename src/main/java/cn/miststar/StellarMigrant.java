package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.*;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.joml.Vector3f;

final class StellarMigrant extends FlyingMob {
    static final String ID="stellar_migrant_avian";
    static DeferredHolder<EntityType<?>, EntityType<StellarMigrant>> TYPE;
    static void register() {
        TYPE=Wildlife.animal(ID,StellarMigrant::new,5.8f,5.6f,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,84).add(Attributes.ATTACK_DAMAGE,7)
                .add(Attributes.ARMOR,6).add(Attributes.KNOCKBACK_RESISTANCE,.65));
    }

    private static final EntityDataAccessor<Boolean> YOUNG=SynchedEntityData.defineId(StellarMigrant.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(StellarMigrant.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> WING_TICK=SynchedEntityData.defineId(StellarMigrant.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3f> WING_START=SynchedEntityData.defineId(StellarMigrant.class,EntityDataSerializers.VECTOR3);
    private static final byte DRIFT=0,REST=1,THRUST=2;
    private int cycle,course,alert,cooldown;
    private Vec3 heading=Vec3.ZERO;

    private StellarMigrant(EntityType<? extends StellarMigrant> type,Level w) {
        super(type,w);
        setNoGravity(true);
        cycle=240+random.nextInt(180);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(YOUNG,false);
        b.define(MODE,DRIFT);
        b.define(WING_TICK,0);
        b.define(WING_START,new Vector3f());
    }
    boolean juvenile() { return entityData.get(YOUNG); }
    void juvenile(boolean young) { entityData.set(YOUNG,young); }
    boolean resting() { return entityData.get(MODE)==REST; }
    boolean thrust() { return entityData.get(MODE)==THRUST; }
    @Override protected EntityDimensions getDefaultDimensions(Pose pose) {
        return juvenile()?EntityDimensions.scalable(3.2f,3.1f):super.getDefaultDimensions(pose);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key==YOUNG) refreshDimensions();
        if (key==WING_TICK || key==WING_START) restoreWings=true;
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Juvenile",juvenile());
        tag.putBoolean("Dormant",resting());
        tag.putInt("GlideTicks",cycle);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        juvenile(tag.getBoolean("Juvenile"));
        entityData.set(MODE,tag.getBoolean("Dormant")?REST:DRIFT);
        cycle=tag.getInt("GlideTicks");
    }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(juvenile()?1.5:3.2); }
    @Override public boolean checkSpawnRules(LevelAccessor level,MobSpawnType reason) {
        return reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION && super.checkSpawnRules(level,reason);
    }

    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (!level().isClientSide && isAlive()) {
            entityData.set(MODE,THRUST);
            cycle=310;
            course=0;
            if (source.getEntity() instanceof LivingEntity attacker && canAttack(attacker)) {
                setTarget(attacker);
                alert=160;
            }
        }
        return true;
    }

    // 仅在飞行状态改变或重新开始计时时同步相位起点，中途进入视野也能复原扑翼姿态。
    private boolean restoreWings=true;
    private int lastPose=-1,lastTick;
    private float phase,oldPhase,power,oldPower,sleep,oldSleep,roll,oldRoll,step,oldStep,walk,oldWalk;
    float poseTime(float partial) {
        return isAddedToLevel()?(float)(level().getGameTime()%(2000*Math.PI))+partial:tickCount+partial;
    }
    float beat(float partial) { return isAddedToLevel()?Mth.lerp(partial,oldPhase,phase):(tickCount+partial)*.28f; }
    float drive(float partial) { return isAddedToLevel()?Mth.lerp(partial,oldPower,power):.38f; }
    float sleepBlend(float partial) { return Mth.lerp(partial,oldSleep,sleep); }
    float bank(float partial) { return Mth.lerp(partial,oldRoll,roll); }
    float stride(float partial) { return Mth.lerp(partial,oldStep,step); }
    float walking(float partial) { return Mth.lerp(partial,oldWalk,walk); }

    private float rate() { return (juvenile()?.48f:.145f)+(juvenile()?.24f:.23f)*power; }
    private void wings() {
        power=Mth.approach(power,thrust()?1:0,thrust()?.15f:.065f);
        sleep=Mth.approach(sleep,resting()?1:0,.075f);
        phase+=rate();
    }
    private void advancePose() {
        int now=(int)level().getGameTime();
        if (!level().isClientSide) {
            int state=entityData.get(MODE)+(juvenile()?4:0);
            if (state!=lastPose || now!=lastTick+1) {
                entityData.set(WING_TICK,now);
                entityData.set(WING_START,new Vector3f(phase,power,sleep));
                lastPose=state;
            }
        } else if (restoreWings || now!=lastTick+1) {
            restoreWings=false;
            var start=entityData.get(WING_START);
            phase=start.x;
            power=start.y;
            sleep=start.z;
            int elapsed=Math.max(0,now-entityData.get(WING_TICK));
            // 推力和休眠的过渡最长 16 刻，此后直接按稳定速度推进。
            for (int i=0;i<Math.min(16,elapsed);i++) wings();
            phase=(float)((phase+Math.max(0,elapsed-16)*(double)rate())%Mth.TWO_PI);
        }
        lastTick=now;
        oldPhase=phase;
        oldPower=power;
        oldSleep=sleep;
        oldRoll=roll;
        oldStep=step;
        oldWalk=walk;
        wings();
        if (phase>=Mth.TWO_PI) {
            phase-=Mth.TWO_PI;
            oldPhase-=Mth.TWO_PI;
        }
        float turn=Mth.clamp(Mth.wrapDegrees(getYRot()-yRotO)/6,-1,1);
        roll=Mth.lerp(.23f,roll,turn);
        float moved=(float)Math.hypot(getX()-xo,getZ()-zo);
        step+=Math.min(.78f,moved*7);
        walk=Mth.approach(walk,Math.min(1,moved*28),.2f);
    }

    @Override public void tick() {
        super.tick();
        advancePose();
        if (!level().isClientSide) return;
        if (!thrust() || !isAlive() || isInvisible() || tickCount%2!=0) return;
        // 三只脚的中央各有一个喷口，幼鸟只闪短促微光
        var rear=Vec3.directionFromRotation(0,getYRot()).scale(-1);
        var side=new Vec3(-rear.z,0,rear.x);
        boolean young=juvenile();
        for (int i=-1;i<=1;i++) {
            double z=young?(i==0?.166:-.055):(i==0?2.53:2.29);
            double x=i*(young?.099:.485);
            var p=position().add(rear.scale(z)).add(side.scale(x));
            level().addParticle(young?ParticleTypes.END_ROD:ParticleTypes.SOUL_FIRE_FLAME,
                    p.x,p.y+(young?.04:2.06-.131*(.28*Mth.sin(poseTime(0)*.11f)-.48*power*Mth.sin(phase-.52f))),p.z,rear.x*.12,-.039,rear.z*.12);
        }
    }

    private Vec3 steer(Vec3 velocity) {
        // 在岸内提前减速转向，离开小岛的实体仍由维度规则处置
        if (level().dimension()==Cocoon.KEY) {
            var look=BlockPos.containing(position().add(velocity.scale(12)));
            if (!Cocoon.island(look.getX(),look.getZ()) || getX()*getX()+getZ()*getZ()>27*27) {
                course=0;
                return new Vec3(-getX(),0,-getZ()).normalize().scale(.135).add(0,velocity.y,0);
            }
        }
        return velocity;
    }

    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi()) return;
        if (cooldown>0) cooldown--;
        var foe=getTarget();
        if (foe!=null && (--alert<=0 || !canAttack(foe) || distanceToSqr(foe)>28*28 || foe.level()!=level())) {
            setTarget(null);
            foe=null;
            course=0;
        }
        if (--cycle<=0) {
            boolean sleep=!resting() && foe==null;
            entityData.set(MODE,sleep?REST:DRIFT);
            cycle=sleep?125+random.nextInt(120):300+random.nextInt(220);
            course=0;
        }

        // 幼鸟只能短促扑腾，成鸟间歇点火后滑行
        boolean young=juvenile();
        Vec3 direction;
        if (foe!=null) {
            var toward=foe.position().subtract(position());
            direction=toward.multiply(1,0,1).normalize().scale(young?-.095:.23);
            if (!young && cooldown==0 && getBoundingBox().inflate(.9).intersects(foe.getBoundingBox()) && hasLineOfSight(foe)) {
                doHurtTarget(foe);
                cooldown=32;
            }
            entityData.set(MODE,THRUST);
        } else if (resting()) direction=Vec3.ZERO;
        else {
            if (--course<=0 || horizontalCollision) {
                course=80;
                heading=Vec3.directionFromRotation(0,random.nextFloat()*360).scale(young?.036:.11);
            }
            direction=heading;
            entityData.set(MODE,course>65 && !young?THRUST:DRIFT);
        }
        double dy;
        if (young) dy=onGround() && foe!=null && tickCount%25==0?.18:Math.max(-.42,getDeltaMovement().y-.08);
        else if (foe!=null) dy=Math.clamp((foe.getY()-getY())*.12,-.16,.16);
        else dy=!level().isEmptyBlock(blockPosition().below())?.09:
                level().isEmptyBlock(blockPosition().below(3))?-.09:0;
        // 航向改变时逐步卸去原有水平速度，保留越界预判和幼鸟落地重力
        var glide=getDeltaMovement().multiply(1,0,1).lerp(direction,young?.42:thrust()?.23:.14);
        var velocity=steer(glide.add(0,dy,0));
        if (!level().hasChunkAt(BlockPos.containing(position().add(velocity)))) velocity=Vec3.ZERO;
        if (velocity.horizontalDistanceSqr()>.0001) {
            float yaw=(float)Math.toDegrees(Math.atan2(-velocity.x,velocity.z));
            setYRot(net.minecraft.util.Mth.approachDegrees(getYRot(),yaw,young?12:6));
            yHeadRot=yBodyRot=getYRot();
        }
        setDeltaMovement(velocity);
        move(MoverType.SELF,velocity);
    }
}
