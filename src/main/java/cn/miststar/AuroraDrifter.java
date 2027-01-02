package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;

final class AuroraDrifter extends PathfinderMob {
    static final String ID="stellar_aurora_drifter", DROP=ID+"_magnetic_sail";
    static DeferredHolder<EntityType<?>, EntityType<AuroraDrifter>> TYPE;
    private static final EntityDataAccessor<Boolean> YOUNG=SynchedEntityData.defineId(AuroraDrifter.class,EntityDataSerializers.BOOLEAN);
    private boolean densePreview;
    private Vec3 heading=Vec3.ZERO;
    private int course,pulse;

    static void register() {
        TYPE=Wildlife.animal(ID,AuroraDrifter::new,2.2f,1.28f,()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,36));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }

    private AuroraDrifter(EntityType<? extends AuroraDrifter> type,Level level) {
        super(type,level);
        setNoGravity(true);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(YOUNG,false);
    }
    @Override public boolean isBaby() { return entityData.get(YOUNG); }
    @Override public void setBaby(boolean young) { entityData.set(YOUNG,young); }
    @Override protected EntityDimensions getDefaultDimensions(Pose pose) {
        return isBaby()?EntityDimensions.scalable(1.1f,.64f):super.getDefaultDimensions(pose);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key==YOUNG) refreshDimensions();
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Juvenile",isBaby());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setBaby(tag.getBoolean("Juvenile"));
    }
    @Override public boolean checkSpawnRules(LevelAccessor level,MobSpawnType reason) {
        return reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION && super.checkSpawnRules(level,reason);
    }

    // 仅图鉴模拟近星高能粒子环境，普通天空亮度不触发电离
    void preview(int form) {
        setBaby(form==1);
        densePreview=form==2;
    }
    boolean ionized() { return densePreview && !isBaby() && !isAddedToLevel(); }

    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi()) return;
        if (--course<=0 || horizontalCollision || verticalCollision) {
            course=100+random.nextInt(80);
            heading=Vec3.directionFromRotation(0,random.nextFloat()*360).scale(isBaby()?.04:.075);
        }
        // 用间歇校正幼体的漂流方向表现成体磁脉冲
        if (isBaby() && --pulse<=0) {
            pulse=30;
            double range=16*16;
            AuroraDrifter nearest=null;
            for (var adult:level().getEntitiesOfClass(AuroraDrifter.class,getBoundingBox().inflate(16),a->!a.isBaby() && a.isAlive())) {
                double dist=distanceToSqr(adult);
                if (dist<range) {
                    nearest=adult;
                    range=dist;
                }
            }
            if (nearest!=null) {
                var drift=nearest.getDeltaMovement();
                heading=range>9?nearest.position().subtract(position()).normalize().scale(.115):drift;
                course=35;
            }
        }
        var velocity=getDeltaMovement().lerp(heading,.12).add(0,.0015*Math.sin(tickCount*.06),0);
        if (!level().hasChunkAt(BlockPos.containing(position().add(velocity)))) velocity=Vec3.ZERO;
        setYRot(Mth.approachDegrees(getYRot(),(float)Math.toDegrees(Math.atan2(-velocity.x,velocity.z)),6));
        yBodyRot=yHeadRot=getYRot();
        setDeltaMovement(velocity);
        move(MoverType.SELF,velocity);
    }
}
