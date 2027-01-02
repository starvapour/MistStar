package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.util.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class Ringfish extends WaterAnimal {
    static final String ID="ringfish", DROP="ringfish_egg_ring", POD="ringfish_egg_capsule";
    static DeferredHolder<EntityType<?>, EntityType<Ringfish>> TYPE;
    static DeferredHolder<EntityType<?>, EntityType<Capsule>> CAPSULE;
    private static final EntityDataAccessor<Boolean> CONTRACT=SynchedEntityData.defineId(Ringfish.class,EntityDataSerializers.BOOLEAN);
    private int next,course,escape;
    private Vec3 heading=Vec3.ZERO;

    static void register() {
        TYPE=Wildlife.animal(ID,Ringfish::new,2.6f,1.9f,()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,32));
        CAPSULE=Miststar.ENTITIES.register(POD,()->EntityType.Builder.<Capsule>of(Capsule::new,MobCategory.MISC)
                .sized(.7f,.22f).noSummon().noSave().clientTrackingRange(6).updateInterval(2).build("miststar:"+POD));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    Ringfish(EntityType<? extends Ringfish> type,Level world) {
        super(type,world);
        next=240+random.nextInt(480);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CONTRACT,false);
    }
    boolean contracting() { return entityData.get(CONTRACT); }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("UntilCapsule",next);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("UntilCapsule")) next=tag.getInt("UntilCapsule");
    }
    static boolean habitat(EntityType<Ringfish> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random) {
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return w.isWaterAt(p);
        if (p.getY()>w.getSeaLevel()-8 || !w.getBiome(p).is(net.minecraft.resources.ResourceLocation.parse("miststar:abyss"))) return false;
        for (var q:BlockPos.betweenClosed(p.offset(-1,-2,-1),p.offset(1,2,1))) if (!w.isWaterAt(q)) return false;
        return w.getEntitiesOfClass(Ringfish.class,new AABB(p).inflate(24)).isEmpty();
    }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public boolean hurt(DamageSource hit,float amount) {
        if (!super.hurt(hit,amount)) return false;
        escape=40;
        course=0;
        return true;
    }

    // 后环中心位于鱼身中点后方 9.5 模型像素，卵舱从环底脱落
    void brood(ServerLevel world) {
        if (next>0) next--;
        entityData.set(CONTRACT,next<14);
        if (next!=0) return;
        var at=position().subtract(Vec3.directionFromRotation(0,getYRot()).scale(9.5*1.16/16)).add(0,-.18,0);
        var pod=CAPSULE.get().create(world);
        pod.setPos(at);
        if (!world.isWaterAt(pod.blockPosition()) || !world.noCollision(pod) || !world.addFreshEntity(pod)) {
            next=40;
        } else {
            next=800+random.nextInt(800);
            escape=30;
        }
        entityData.set(CONTRACT,false);
    }

    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isInWater()) {
            super.travel(input);
            return;
        }
        if (!isEffectiveAi()) return;
        brood((ServerLevel)level());
        if (--course<=0 || horizontalCollision || verticalCollision) {
            heading=Vec3.directionFromRotation(random.nextFloat()*14-7,random.nextFloat()*360);
            course=100+random.nextInt(120);
        }
        var ahead=BlockPos.containing(position().add(heading.scale(4)).add(0,1,0));
        if (!level().hasChunkAt(ahead) || !level().isWaterAt(ahead) || !level().isWaterAt(ahead.above())) {
            heading=heading.reverse();
            course=30;
        }
        if (escape>0) escape--;
        setYRot(Mth.approachDegrees(getYRot(),(float)Math.toDegrees(Math.atan2(-heading.x,heading.z)),4));
        yBodyRot=yHeadRot=getYRot();
        var forward=Vec3.directionFromRotation(0,getYRot()).add(0,heading.y,0);
        var velocity=getDeltaMovement().lerp(forward.scale(escape>0?.18:.075),.16);
        setDeltaMovement(velocity);
        move(MoverType.SELF,velocity);
    }

    static final class Capsule extends Entity {
        private static final EntityDataAccessor<Boolean> OPEN=SynchedEntityData.defineId(Capsule.class,EntityDataSerializers.BOOLEAN);
        private int linger;
        Capsule(EntityType<? extends Capsule> type,Level level) { super(type,level); }
        @Override protected void defineSynchedData(SynchedEntityData.Builder b) { b.define(OPEN,false); }
        @Override protected void addAdditionalSaveData(CompoundTag tag) {}
        @Override protected void readAdditionalSaveData(CompoundTag tag) {}
        boolean split() { return entityData.get(OPEN); }
        @Override public void tick() {
            super.tick();
            if (!(level() instanceof ServerLevel w)) return;
            if (split()) {
                if (++linger>=16) discard();
                return;
            }
            if (tickCount>600) {
                discard();
                return;
            }
            move(MoverType.SELF,new Vec3(0,-Math.min(.24,tickCount*.02),0));
            if (!verticalCollision && w.getEntitiesOfClass(LivingEntity.class,getBoundingBox(),e->!(e instanceof Ringfish) && e.isAlive()).isEmpty()) return;
            entityData.set(OPEN,true);
            w.sendParticles(ParticleTypes.SNOWFLAKE,getX(),getY(.5),getZ(),48,.28,.1,.28,.19);
            for (var reef:w.getEntitiesOfClass(RoamingReef.class,getBoundingBox().inflate(12))) reef.avoidEggs(position());
        }
    }
}
