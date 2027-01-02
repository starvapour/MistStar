package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class Knotfish extends AbstractFish implements Specimen.Animated {
    static final String ID="knotfish", DROP=ID+"_loop", BUCKET=ID+"_bucket";
    static DeferredHolder<EntityType<?>, EntityType<Knotfish>> TYPE;
    private static final ResourceLocation SHELF=ResourceLocation.parse("miststar:rainbow_shelf");
    private static final ResourceLocation ISLES=ResourceLocation.parse("miststar:star_isles");
    private static final EntityDataAccessor<Byte> WRAP=SynchedEntityData.defineId(Knotfish.class,EntityDataSerializers.BYTE);
    private BlockPos aim;
    private Vec3 course=Vec3.ZERO;
    private int flee;
    static void register() {
        TYPE=Wildlife.animal(ID,Knotfish::new,.72f,.12f,AbstractFish::createAttributes);
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    Knotfish(EntityType<? extends Knotfish> type,Level level) { super(type,level); }
    @Override protected void registerGoals() {}
    @Override public int getMaxSpawnClusterSize() { return 2; }
    @Override protected SoundEvent getFlopSound() { return SoundEvents.COD_FLOP; }
    @Override public ItemStack getBucketItemStack() { return new ItemStack(Wildlife.get(BUCKET)); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(WRAP,(byte)0);
    }
    int wrap() { return entityData.get(WRAP); }
    void preview(int form) { if (!isAddedToLevel()) entityData.set(WRAP,(byte)(form==1?12:0)); }
    @Override public void previewTick(int tick) {
        int target=(tick/76)%2==1?12:0;
        entityData.set(WRAP,(byte)(wrap()+Integer.signum(target-wrap())));
    }
    @Override public boolean isPushedByFluid() { return wrap()==0 && super.isPushedByFluid(); }
    @Override public boolean isPushable() { return wrap()==0 && super.isPushable(); }
    static boolean habitat(EntityType<Knotfish> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (!w.hasChunkAt(p) || !w.isWaterAt(p) || !w.getBlockState(p).getCollisionShape(w,p).isEmpty()) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        return (w.getBiome(p).is(SHELF) || w.getBiome(p).is(ISLES)) && w.isWaterAt(p.above())
                && w.getEntitiesOfClass(Knotfish.class,new AABB(p).inflate(12),Entity::isAlive).size()<5;
    }
    private boolean open(BlockPos p) {
        return level().hasChunkAt(p) && level().isWaterAt(p) && level().getBlockState(p).getCollisionShape(level(),p).isEmpty();
    }
    private boolean perch(BlockPos p) {
        return open(p) && level().getBlockState(p.below()).is(BlockTags.BASE_STONE_OVERWORLD)
                && level().noCollision(this,getBoundingBox().move(Vec3.atBottomCenterOf(p).subtract(position())));
    }
    private boolean grass(BlockPos p) {
        return open(p) && level().getBlockState(p).is(Shore.block("meadow_seagrass"));
    }
    BlockPos seek(boolean rest) {
        var p=blockPosition();
        for (var q:BlockPos.withinManhattan(p,3,2,3)) {
            if (!(rest?perch(q):grass(q))) continue;
            var hit=level().clip(new ClipContext(position(),Vec3.atCenterOf(q),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this));
            if (hit.getType()==HitResult.Type.MISS) return q.immutable();
        }
        return null;
    }
    private void alarm(Vec3 source) {
        course=source==null?getLookAngle().reverse():position().subtract(source).normalize();
        if (course.lengthSqr()<.01) course=getLookAngle().reverse();
        flee=44;
        aim=null;
    }
    @Override public boolean hurt(DamageSource hit,float amount) {
        if (!super.hurt(hit,amount)) return false;
        if (isAlive() && level() instanceof ServerLevel) alarm(hit.getSourcePosition());
        return true;
    }
    void swim(boolean rest) {
        int knot=wrap();
        if (flee==0 && (tickCount+getId())%5==0) {
            for (var other:level().getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(2),e->e!=this
                    && !(e instanceof Knotfish) && !e.isSpectator() && e.isInWater() && e.isAlive())) {
                if ((other instanceof AuroraFish || other.getDeltaMovement().lengthSqr()>.012) && hasLineOfSight(other)) {
                    alarm(other.position());
                    break;
                }
            }
        }
        if (knot>0) {
            if (!perch(blockPosition()) || position().distanceToSqr(Vec3.atBottomCenterOf(blockPosition()))>.003) {
                entityData.set(WRAP,(byte)0);
                aim=null;
            } else {
                setDeltaMovement(Vec3.ZERO);
                int n=rest && flee==0?Math.min(12,knot+1):knot-1;
                if (n!=knot) entityData.set(WRAP,(byte)n);
                if (n==12 && knot==11 && level() instanceof ServerLevel w)
                    for (var player:w.players()) if (distanceToSqr(player)<=64 && player.hasLineOfSight(this)) Wildlife.award(player,"sleeping_knot");
                return;
            }
        }
        if (flee==0) {
            if (aim!=null && !(rest?perch(aim):grass(aim))) aim=null;
            if ((tickCount+getId())%40==0) aim=seek(rest);
            if (aim!=null) {
                var target=rest?Vec3.atBottomCenterOf(aim):Vec3.atCenterOf(aim);
                if (distanceToSqr(target)<.0064) {
                    if (rest) {
                        move(MoverType.SELF,target.subtract(position()));
                        if (distanceToSqr(target)<.0001) entityData.set(WRAP,(byte)1);
                    }
                    setDeltaMovement(Vec3.ZERO);
                    return;
                }
                course=target.subtract(position()).normalize();
            } else if (course.lengthSqr()<.01 || (tickCount+getId())%53==0 || horizontalCollision || verticalCollision)
                course=Vec3.directionFromRotation(random.nextFloat()*65-32,random.nextFloat()*360);
        }
        if (!open(BlockPos.containing(position().add(course.scale(.18)))) && (aim==null || flee>0))
            course=course.reverse();
        var v=getDeltaMovement().lerp(course.scale(flee>0?.16:.048),.32);
        if (flee>0) flee--;
        if (!open(BlockPos.containing(position().add(v)))) v=Vec3.ZERO;
        setDeltaMovement(v);
        move(MoverType.SELF,v);
        if (v.horizontalDistanceSqr()>.00001) setYRot((float)Math.toDegrees(Math.atan2(-v.x,v.z)));
        yHeadRot=yBodyRot=getYRot();
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isEffectiveAi() || !isInWater()) {
            if (!isInWater() && !level().isClientSide) entityData.set(WRAP,(byte)0);
            super.travel(input);
            return;
        }
        swim(level().isNight());
    }
}
