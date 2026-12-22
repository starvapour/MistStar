package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;

/** 第 666 章：常年吸附在千针树侧面的木刺上，腐肉拟态使动物避让。 */
final class NeedleParasite extends PathfinderMob {
    static final String ID="needle_tree_parasite", SPECIMEN=ID+"_specimen";
    private static final ResourceLocation FOREST=ResourceLocation.parse("miststar:gulong_rainforest");
    // 只有水平面可以附着，DOWN 仅表示游离。
    private static final EntityDataAccessor<Direction> SIDE=SynchedEntityData.defineId(NeedleParasite.class,EntityDataSerializers.DIRECTION);
    private boolean falling;

    NeedleParasite(EntityType<? extends NeedleParasite> type,Level world) { super(type,world); }

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(SIDE,Direction.DOWN);
    }

    boolean attached() { return entityData.get(SIDE).getAxis().isHorizontal(); }
    Direction face() { return attached()?entityData.get(SIDE):Direction.SOUTH; }
    BlockPos hostPos() { return attached()?blockPosition().relative(face().getOpposite()):null; }
    @Override public boolean isPushable() { return !attached() && super.isPushable(); }
    @Override public boolean causeFallDamage(float distance,float multiplier,DamageSource source) { return false; }
    @Override public boolean removeWhenFarAway(double distance) { return false; }

    // 只由新树的一段原木触发一次，不为每个木刺建立宿主对象或轮询附近树木。
    static boolean colonize(ServerLevel w,BlockPos log) {
        if (!w.hasChunksAt(log.offset(-3,0,-3),log.offset(3,0,3))
                || !Needlewood.host(w.getBlockState(log)) || !w.getBiome(log).is(FOREST)) return false;
        int count=0;
        for (var e:w.getEntitiesOfClass(NeedleParasite.class,new AABB(log).inflate(15),Entity::isAlive)) {
            var host=e.hostPos();
            if (host!=null && host.getX()==log.getX() && host.getZ()==log.getZ()) return false;
            if (++count>=2) return false;
        }
        var parasite=Wildlife.PARASITE.get().create(w);
        if (parasite==null) return false;
        int start=w.random.nextInt(4);
        for (int i=0;i<4;i++) {
            var side=Direction.from2DDataValue((start+i)%4);
            var at=log.relative(side);
            if (!w.getBiome(at).is(FOREST) || !parasite.free(at)) continue;
            parasite.attach(log,side);
            parasite.setPersistenceRequired();
            return w.addFreshEntity(parasite);
        }
        return false;
    }

    private boolean free(BlockPos at) {
        return level().isEmptyBlock(at) && level().getEntitiesOfClass(NeedleParasite.class,new AABB(at),
                e->e!=this && e.isAlive() && e.attached()).isEmpty();
    }

    private void align(BlockPos log,Direction side) {
        double radius=.5+getBbWidth()*.5;
        double x=log.getX()+.5+side.getStepX()*radius,y=log.getY()+.5-getBbHeight()*.5,z=log.getZ()+.5+side.getStepZ()*radius;
        if (x!=getX() || y!=getY() || z!=getZ()) setPos(x,y,z);
    }

    private void attach(BlockPos log,Direction side) {
        entityData.set(SIDE,side);
        align(log,side);
        setDeltaMovement(Vec3.ZERO);
        resetFallDistance();
    }

    private void seek() {
        var at=blockPosition();
        for (var side:Direction.Plane.HORIZONTAL) {
            var log=at.relative(side.getOpposite());
            if (level().hasChunkAt(log) && Needlewood.host(level().getBlockState(log)) && free(at)) {
                attach(log,side);
                return;
            }
        }
    }

    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor w,DifficultyInstance difficulty,MobSpawnType reason,SpawnGroupData group) {
        var result=super.finalizeSpawn(w,difficulty,reason,group);
        if (w instanceof ServerLevel) seek();
        return result;
    }

    @Override public void travel(Vec3 input) {
        if (!level().isClientSide) {
            if (attached()) {
                var host=hostPos();
                if (level().hasChunkAt(host)) {
                    if (Needlewood.host(level().getBlockState(host)) && level().isEmptyBlock(blockPosition()))
                        align(host,face());
                    else {
                        entityData.set(SIDE,Direction.DOWN);
                        falling=true;
                    }
                }
            } else if (falling && onGround()) falling=false;
            else if (!falling && !isPassenger() && (tickCount<=1 || !onGround() || (tickCount+getId())%10==0)) seek();
        }
        if (attached()) setDeltaMovement(Vec3.ZERO);
        else super.travel(input);
    }

    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (attached() && (tickCount+getId())%40==0) repel();
    }

    private boolean wild(Animal a) {
        return (a instanceof Wildlife.Sunback || a instanceof Wildlife.Leafback || a instanceof Wildlife.Bellhart)
                && a.isAlive() && !a.isBaby() && !a.isNoAi() && !a.isLeashed() && !a.isVehicle() && !a.isPassenger()
                && !a.hasCustomName() && !a.isPersistenceRequired() && !a.isInLove() && !a.isOnFire()
                && a.getTarget()==null && a.getLastHurtByMob()==null && a.distanceToSqr(this)<=25;
    }

    // 驱离距离和频率为玩法推演。一次只让一头看见拟态的野生植食兽自行寻路绕开。
    boolean repel() {
        if (!attached() || !(level() instanceof ServerLevel w)) return false;
        for (var a:w.getEntitiesOfClass(Animal.class,getBoundingBox().inflate(5),this::wild)) {
            var p=a.blockPosition();
            int range=(int)Math.ceil(a.getAttributeValue(Attributes.FOLLOW_RANGE))+9;
            if (!w.hasChunksAt(p.offset(-range,0,-range),p.offset(range,0,range)) || !a.hasLineOfSight(this)) continue;
            var away=DefaultRandomPos.getPosAway(a,6,2,position());
            if (away!=null && away.distanceToSqr(position())>distanceToSqr(a)
                    && a.getNavigation().moveTo(away.x,away.y,away.z,1.16)) return true;
        }
        return false;
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (attached()) tag.putString("NeedleFace",face().getName());
        if (falling) tag.putBoolean("NeedleFalling",true);
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        var side=Direction.byName(tag.getString("NeedleFace"));
        entityData.set(SIDE,side!=null && side.getAxis().isHorizontal()?side:Direction.DOWN);
        falling=!attached() && tag.getBoolean("NeedleFalling");
    }
}
