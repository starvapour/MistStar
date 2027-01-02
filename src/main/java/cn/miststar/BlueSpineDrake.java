package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.util.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class BlueSpineDrake extends FlyingMob {
    static final String ID="blue_spine_drake", DROP=ID+"_tail_feather";
    static DeferredHolder<EntityType<?>, EntityType<BlueSpineDrake>> TYPE;
    private static final EntityDataAccessor<Boolean> LATE=SynchedEntityData.defineId(BlueSpineDrake.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DIVE=SynchedEntityData.defineId(BlueSpineDrake.class,EntityDataSerializers.BOOLEAN);
    final GiantBody.Motion wings=new GiantBody.Motion(BlueSpineDrakeGeometry.CYCLE*2);
    int quillTicks;
    private BlockPos home;
    private int rest,attackTicks;
    private float turn;

    static void register() {
        TYPE=Wildlife.animal(ID,BlueSpineDrake::new,1.2f,1.1f,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,20).add(Attributes.ATTACK_DAMAGE,6));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    BlueSpineDrake(EntityType<? extends BlueSpineDrake> type,Level level) {
        super(type,level);
        setNoGravity(true);
        turn=random.nextFloat()*6.28f;
        if (!level.isClientSide) late(random.nextBoolean());
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(LATE,false);
        b.define(DIVE,false);
    }
    boolean late() { return entityData.get(LATE); }
    void late(boolean value) { entityData.set(LATE,value); }
    boolean diving() { return entityData.get(DIVE); }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key==LATE) refreshDimensions();
    }
    @Override public EntityDimensions getDefaultDimensions(Pose pose) {
        return late()?super.getDefaultDimensions(pose).scale(.45f):super.getDefaultDimensions(pose);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("ShortSpur",late());
        tag.putInt("HuntDelay",rest);
        if (home!=null) tag.putLong("Roost",home.asLong());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        late(tag.getBoolean("ShortSpur"));
        rest=tag.getInt("HuntDelay");
        if (tag.contains("Roost")) home=BlockPos.of(tag.getLong("Roost"));
    }
    static boolean habitat(EntityType<BlueSpineDrake> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        return w.canSeeSky(p) && w.isEmptyBlock(p) && p.getY()<w.getSeaLevel()+70
                && w.getEntitiesOfClass(BlueSpineDrake.class,new AABB(p).inflate(48)).isEmpty();
    }
    private void breakAway(int ticks) {
        rest=ticks;
        setTarget(null);
        entityData.set(DIVE,false);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        breakAway(240);
        turn+=Mth.PI;
        return true;
    }
    boolean prey(Wildlife.Auk bird) {
        return bird.isAlive() && (!late() || bird.isBaby()) && !bird.isInWater()
                && bird.getY()+3<getY() && hasLineOfSight(bird);
    }
    void diveAt(LivingEntity e) {
        if (rest>0 || quillTicks>0 || diving() || e.isInWater()) return;
        setTarget(e);
        if (getTarget()!=e) return;
        entityData.set(DIVE,true);
        attackTicks=80;
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isEffectiveAi()) return;
        if (quillTicks>0) {
            if (SpearBeast.falling(this,quillTicks)) {
                quillTicks--;
                breakAway(120);
                move(MoverType.SELF,getDeltaMovement());
                return;
            }
            quillTicks=0;
        }
        if (home==null) {
            int ground=level().getHeight(Heightmap.Types.MOTION_BLOCKING,getBlockX(),getBlockZ());
            home=blockPosition().atY(Math.min(level().getMaxBuildHeight()-8,Math.max(getBlockY(),ground+18)));
        }
        if (rest>0) rest--;
        if (getTarget()==null && rest==0 && tickCount%40==0) {
            var birds=level().getEntitiesOfClass(Wildlife.Auk.class,getBoundingBox().inflate(24,32,24),this::prey);
            if (!birds.isEmpty()) {
                setTarget(birds.get(random.nextInt(birds.size())));
                entityData.set(DIVE,true);
                attackTicks=80;
            }
        }
        var bird=getTarget();
        if (bird==null && diving()) breakAway(140);
        if (bird!=null) {
            if (--attackTicks<=0 || !bird.isAlive() || bird.isInWater() || !hasLineOfSight(bird) || horizontalCollision) breakAway(140);
            else if (distanceToSqr(bird)<(late()?.65:1.8)) {
                doHurtTarget(bird);
                breakAway(1200);
            }
        }
        // 失手后回到盘旋高度，避免持续贴地追杀
        turn+=late()?.022f:.033f;
        var aim=diving()?bird.getBoundingBox().getCenter():home.getCenter().add(12*Mth.cos(turn),2*Mth.sin(turn*.5f),12*Mth.sin(turn));
        var dir=aim.subtract(getBoundingBox().getCenter()).normalize();
        if (horizontalCollision || isInWater()) dir=new Vec3(dir.x,1,dir.z).normalize();
        var velocity=getDeltaMovement().lerp(dir.scale((late()?.31:.48)*(diving()?1.94:1)),diving()?.42:.18);
        setDeltaMovement(velocity);
        move(MoverType.SELF,velocity);
        setYRot((float)Math.toDegrees(Math.atan2(-velocity.x,velocity.z)));
        yBodyRot=yHeadRot=getYRot();
        setXRot((float)Math.toDegrees(Math.atan2(-velocity.y,velocity.horizontalDistance())));
    }
}
