package cn.miststar;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.AbstractSchoolingFish;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;

final class Ridgeback extends AbstractSchoolingFish {
    static final String ID="ridgeback_fish",RAW=ID+"_raw",COOKED="cooked_"+ID,BUCKET=ID+"_bucket";
    private static final EntityDataAccessor<Byte> STAGE=SynchedEntityData.defineId(Ridgeback.class,EntityDataSerializers.BYTE);
    static final int AIR=1,FEAST=2;
    private static final net.minecraft.resources.ResourceLocation SHELF=net.minecraft.resources.ResourceLocation.parse("miststar:rainbow_shelf");
    private int growing,broodRest;
    boolean fry() { return entityData.get(FRY); }
    private static final EntityDataAccessor<Boolean> FRY=SynchedEntityData.defineId(Ridgeback.class,EntityDataSerializers.BOOLEAN);
    void ageFish(int ticks) {
        entityData.set(FRY,ticks>0);
        growing=ticks;
        getAttribute(Attributes.SCALE).setBaseValue(fry()?.6:1);
        refreshDimensions();
    }
    private void saveLife(CompoundTag tag) {
        if (growing>0) tag.putInt("FryTime",growing);
        if (broodRest>0) tag.putInt("BroodRest",broodRest);
    }
    private void readLife(CompoundTag tag) {
        if (tag.contains("FryTime")) ageFish(tag.getInt("FryTime"));
        broodRest=tag.getInt("BroodRest");
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) { super.addAdditionalSaveData(tag); saveLife(tag); }
    @Override public void readAdditionalSaveData(CompoundTag tag) { super.readAdditionalSaveData(tag); readLife(tag); }
    @Override public void saveToBucketTag(ItemStack bucket) {
        super.saveToBucketTag(bucket);
        CustomData.update(DataComponents.BUCKET_ENTITY_DATA,bucket,this::saveLife);
    }
    @Override public void loadFromBucketTag(CompoundTag tag) { super.loadFromBucketTag(tag); readLife(tag); }

    // 只在吞食后寻找水下藻丛，群体上限与自然生成共用
    void nursery(ServerLevel w) {
        if (fry() || broodRest>0 || !PlanetEcology.nativeWorld(w) || !isInWater()) return;
        var biome=w.getBiome(blockPosition());
        if (!(biome.is(SHELF) || biome.is(DrapeWorm.ABYSS))) return;
        var group=w.getEntitiesOfClass(Ridgeback.class,new AABB(blockPosition()).inflate(32),Entity::isAlive);
        if (group.size()>=8) return;
        var mate=group.stream().filter(e->e!=this && !e.fry() && e.broodRest==0 && e.isInWater()
                && distanceToSqr(e)<64 && hasLineOfSight(e)).findFirst().orElse(null);
        if (mate==null) return;
        for (var raft:w.getEntitiesOfClass(AlgaRaft.class,getBoundingBox().inflate(5,7,5),AlgaRaft::nursery)) {
            if (hasLineOfSight(raft) && hatch(w,mate,raft.position().add(0,-.75,0))) return;
        }
        var kelp=((net.minecraft.world.item.BlockItem)Wildlife.get("ribbonweed")).getBlock();
        BlockPos tip=null;
        for (var q:BlockPos.withinManhattan(blockPosition(),5,7,5)) {
            if (!w.hasChunkAt(q) || !w.getBlockState(q).is(kelp) || !w.isWaterAt(q.above())) continue;
            if (tip==null) { tip=q.immutable(); continue; }
            if (q.distSqr(tip)>25) continue;
            hatch(w,mate,Vec3.atBottomCenterOf(tip.above()));
            return;
        }
    }

    private boolean hatch(ServerLevel w,Ridgeback mate,Vec3 pos) {
        var child=Wildlife.RIDGEBACK.get().create(w);
        if (child==null || !w.isWaterAt(BlockPos.containing(pos))) return false;
        child.ageFish(24000);
        child.moveTo(pos);
        if (!w.noCollision(child) || !w.addFreshEntity(child)) return false;
        broodRest=mate.broodRest=6000;
        w.sendParticles(ParticleTypes.BUBBLE,child.getX(),child.getY(),child.getZ(),9,.24,.12,.24,.025);
        return true;
    }

    private Drifter target;
    private Vec3 velocity=Vec3.ZERO;
    private int clock,rest,stageStart;

    Ridgeback(EntityType<? extends Ridgeback> type,Level world) { super(type,world); }
    @Override public int getMaxSchoolSize() { return 4; }
    @Override protected SoundEvent getFlopSound() { return SoundEvents.SALMON_FLOP; }
    @Override public ItemStack getBucketItemStack() { return new ItemStack(Wildlife.get(BUCKET)); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(FRY,false);
        b.define(STAGE,(byte)0);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key==STAGE) stageStart=tickCount;
    }
    int stage() { return entityData.get(STAGE); }
    int elapsed() { return tickCount-stageStart; }
    static boolean habitat(EntityType<Ridgeback> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        int depth=w.getSeaLevel()-p.getY();
        return depth>=1 && depth<=6 && w.isWaterAt(p) && w.isWaterAt(p.below())
                && w.canSeeSky(p.atY(w.getSeaLevel())) && w.canSeeSkyFromBelowWater(p)
                && w.getEntitiesOfClass(Ridgeback.class,new AABB(p).inflate(32),Entity::isAlive).size()<8;
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (source.getEntity() instanceof Drifter d && d.jelly()) return false;
        if (!super.hurt(source,amount)) return false;
        if (!level().isClientSide) {
            target=null;
            rest=120;
        }
        return true;
    }
    private void face(Vec3 v) {
        if (v.horizontalDistanceSqr()>.0001) {
            setYRot((float)Math.toDegrees(Math.atan2(-v.x,v.z)));
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
        }
        setXRot((float)-Math.toDegrees(Math.atan2(v.y,v.horizontalDistance())));
    }
    private void search(ServerLevel w) {
        double best=Double.MAX_VALUE;
        for (var jelly:w.getEntitiesOfClass(Drifter.class,getBoundingBox().inflate(13,15,13),Drifter::canPierce)) {
            double d=distanceToSqr(jelly);
            if (d<best && hasLineOfSight(jelly)) {
                best=d;
                target=jelly;
                clock=0;
            }
        }
    }
    private void spray(ServerLevel w) {
        w.sendParticles(ParticleTypes.SPLASH,getX(),getY(),getZ(),5,.1,.12,.1,.025);
        playSound(SoundEvents.FISHING_BOBBER_SPLASH,.32f,1.5f);
    }
    private void swim(Vec3 v) {
        face(v);
        move(MoverType.SELF,v);
        setDeltaMovement(Vec3.ZERO);
    }
    private void leap(ServerLevel w) {
        // 到达顶点附近时由背鳍接触气囊
        swim(velocity);
        if (target!=null && target.canPierce() && getBoundingBox().expandTowards(0,.63,0).inflate(.21,.08,.21)
                .intersects(target.getBoundingBox()) && hasLineOfSight(target)) target.pierce(w,velocity);
        velocity=velocity.add(0,-.105,0);
        if (++clock>30 || horizontalCollision || verticalCollision || (clock>12 && isInWater())) {
            entityData.set(STAGE,(byte)0);
            setXRot(0);
            if (isInWater()) spray(w);
            if (target!=null && !target.leaking()) target=null;
            rest=65;
            clock=0;
        }
    }
    private void follow(ServerLevel w) {
        // 记住同一只水母，先在水面下追踪横向漂移，入水后才吞食
        var delta=target.position().subtract(position());
        if (target.isInWater() && getBoundingBox().inflate(.39).intersects(target.getBoundingBox()) && hasLineOfSight(target)) {
            target.consume();
            target=null;
            heal(2);
            nursery(w);
            entityData.set(STAGE,(byte)FEAST);
            w.sendParticles(ParticleTypes.BUBBLE,getX(),getY(),getZ(),8,.12,.1,.12,.04);
            playSound(SoundEvents.GENERIC_EAT,.55f,1.38f);
            clock=0;
            rest=140;
            return;
        }
        double rise=w.isWaterAt(blockPosition().above())?.18:0;
        swim(delta.multiply(1,0,1).normalize().scale(Math.min(.42,delta.horizontalDistance())).add(0,rise,0));
    }
    private void approach(ServerLevel w) {
        var delta=target.position().subtract(position());
        double distance=delta.horizontalDistance();
        if (!w.isWaterAt(blockPosition().above()) && distance<=9) {
            if (delta.y<1 || delta.y>9.2) { target=null; rest=30; return; }
            // 离散抛物线按目标高度确定上升刻数和水平速度
            double height=delta.y-.53;
            int n=Math.max(4,(int)Math.round(Math.sqrt(2*height/.105)));
            double up=height/n+.105*(n-1)*.5;
            velocity=new Vec3(delta.x/n,up,delta.z/n);
            if (!w.hasChunkAt(BlockPos.containing(position().add(delta.scale(2))))) { target=null; rest=30; return; }
            entityData.set(STAGE,(byte)AIR);
            clock=0;
            spray(w);
            leap(w);
        } else {
            var course=delta.multiply(1,0,1).normalize().scale(distance>9?.37:0);
            swim(course.add(0,w.isWaterAt(blockPosition().above())?.28:0,0));
        }
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isEffectiveAi()) { super.travel(input); return; }
        var w=(ServerLevel)level();
        if (broodRest>0) broodRest--;
        if (growing>0 && --growing==0) ageFish(0);
        if (rest>0) rest--;
        if (stage()==AIR) { leap(w); return; }
        if (stage()==FEAST && elapsed()>=14) entityData.set(STAGE,(byte)0);
        if (target!=null && (!target.isAlive() || target.level()!=w || target.isRemoved() || distanceToSqr(target)>625 || ++clock>105)) {
            if (target.stolen()) playSound(SoundEvents.DOLPHIN_PLAY,.48f,1.95f);
            target=null;
            rest=65;
        }
        if (!isInWater()) { target=null; super.travel(input); return; }
        if (fry() && rest==0 && (tickCount+getId())%24==0) {
            for (var raft:w.getEntitiesOfClass(AlgaRaft.class,getBoundingBox().inflate(5,3,5),AlgaRaft::nursery)) {
                if (!hasLineOfSight(raft)) continue;
                getNavigation().moveTo(raft.getX(),raft.getY()-.75,raft.getZ(),.85);
                break;
            }
        }
        if (!fry() && target==null && rest==0 && (getId()+tickCount)%17==0) search(w);
        if (target==null) { super.travel(input); return; }
        if (target.leaking()) follow(w);
        else if (target.canPierce()) approach(w);
        else { target=null; rest=35; }
    }
}
