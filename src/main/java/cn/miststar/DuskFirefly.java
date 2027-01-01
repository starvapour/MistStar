package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;

/** 第 178 章：一个实体代表树皮上首尾相连的一小群夕光虫。 */
final class DuskFirefly extends PathfinderMob {
    static final String ID="dusk_bark_firefly", SAMPLE=ID+"_observation";
    private static final ResourceLocation FOREST=ResourceLocation.parse("miststar:gulong_rainforest");
    private static final EntityDataAccessor<Direction> FACE=SynchedEntityData.defineId(DuskFirefly.class,EntityDataSerializers.DIRECTION);
    private int startled,returnTime;
    private BlockPos roost;

    DuskFirefly(EntityType<? extends DuskFirefly> type,Level world) { super(type,world); }

    // 日照控制起落，世界时钟控制脉动。固定黄昏或重新载入虫群都不会改变相位。
    static float glow(long dayTime,long gameTime) {
        int day=Math.floorMod(dayTime,24000);
        int edge=Math.min(day-11500,13200-day);
        if (edge<=0) return 0;
        float t=Math.min(1,edge/280f);
        float pulse=.68f+.32f*(float)Math.cos(Math.floorMod(gameTime,48)*Math.PI/24);
        return t*t*(3-2*t)*pulse;
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(FACE,Direction.DOWN);
    }
    boolean attached() { return entityData.get(FACE).getAxis().isHorizontal(); }
    Direction face() { return attached()?entityData.get(FACE):Direction.SOUTH; }
    BlockPos hostPos() { return attached()?blockPosition().relative(face().getOpposite()):null; }
    @Override public boolean isPushable() { return !attached() && super.isPushable(); }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public boolean causeFallDamage(float distance,float multiplier,DamageSource source) { return false; }

    private static boolean bark(BlockState s) {
        return s.is(BlockTags.LOGS) || s.is(Shore.block("rain_canopy_trunk"));
    }

    // 由新树的单次定时刻触发。相邻格的群系采样也必须留在已加载区块中。
    static boolean colonize(ServerLevel w,BlockPos log) {
        if (!w.hasChunksAt(log.offset(-3,0,-3),log.offset(3,0,3))
                || !bark(w.getBlockState(log)) || !w.getBiome(log).is(FOREST)) return false;
        int count=0;
        for (var band:w.getEntitiesOfClass(DuskFirefly.class,new AABB(log).inflate(12),Entity::isAlive)) {
            var host=band.hostPos();
            if (host!=null && host.getX()==log.getX() && host.getZ()==log.getZ()) return false;
            if (++count>=2) return false;
        }
        int start=w.random.nextInt(4);
        for (int i=0;i<4;i++) {
            var side=Direction.from2DDataValue((start+i)%4);
            var at=log.relative(side);
            if (!w.getBiome(at).is(FOREST) || !free(w,at)) continue;
            var band=Wildlife.DUSK.get().create(w);
            if (band==null) return false;
            band.attach(log,side);
            band.setPersistenceRequired();
            return w.addFreshEntity(band);
        }
        return false;
    }

    private static boolean free(Level w,BlockPos p) {
        return w.isEmptyBlock(p) && w.getEntitiesOfClass(DuskFirefly.class,new AABB(p),
                e->e.isAlive() && e.attached()).isEmpty();
    }

    private void align(BlockPos log,Direction side) {
        double offset=.5+getBbWidth()*.5;
        double x=log.getX()+.5+side.getStepX()*offset;
        double y=log.getY()+.5-getBbHeight()*.5;
        double z=log.getZ()+.5+side.getStepZ()*offset;
        if (x!=getX() || y!=getY() || z!=getZ()) setPos(x,y,z);
    }

    private void attach(BlockPos log,Direction side) {
        roost=null;
        entityData.set(FACE,side);
        align(log,side);
        setDeltaMovement(Vec3.ZERO);
        resetFallDistance();
    }

    private void seek() {
        var at=blockPosition();
        for (var side:Direction.Plane.HORIZONTAL) {
            var log=at.relative(side.getOpposite());
            if (level().hasChunkAt(log) && bark(level().getBlockState(log)) && free(level(),at)) {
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

    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (isAlive() && isEffectiveAi() && attached()) {
            var out=face();
            roost=blockPosition();
            returnTime=40;
            entityData.set(FACE,Direction.DOWN);
            startled=14;
            setDeltaMovement(out.getStepX()*.14,.16,out.getStepZ()*.14);
        }
        return true;
    }

    // 惊飞只能折返原栖位附近。原树被砍、航路受阻或位置被占时恢复自然缓降
    private boolean returnToBark() {
        var goal=roost;
        if (returnTime--<=0 || !level().hasChunkAt(goal) || !level().isEmptyBlock(goal)
                || isInWaterOrBubble() || isInLava() || isPassenger() || !isEffectiveAi()) {
            roost=null;
            return false;
        }
        if (blockPosition().equals(goal)) {
            roost=null;
            seek();
            return attached();
        }
        var delta=Vec3.atCenterOf(goal).subtract(position());
        var step=delta.normalize().scale(.12);
        var next=BlockPos.containing(position().add(step));
        if (!level().hasChunkAt(next) || !level().noCollision(this,getBoundingBox().move(step))) {
            roost=null;
            return false;
        }
        move(MoverType.SELF,step);
        setDeltaMovement(Vec3.ZERO);
        return true;
    }

    @Override public void travel(Vec3 input) {
        if (!level().isClientSide) {
            if (startled>0) startled--;
            else if (roost!=null && returnToBark()) return;
            else if (attached()) {
                var host=hostPos();
                if (level().hasChunkAt(host)) {
                    if (bark(level().getBlockState(host)) && level().isEmptyBlock(blockPosition())) align(host,face());
                    else entityData.set(FACE,Direction.DOWN);
                }
            } else if (!isPassenger() && (tickCount<=1 || !onGround() || (tickCount+getId())%10==0)) seek();
        }
        if (attached()) {
            setDeltaMovement(Vec3.ZERO);
            return;
        }
        // 失去树皮后短距离缓降，仍交给原版处理地面碰撞和水流。
        slowFall();
        super.travel(input);
        slowFall();
    }

    private void slowFall() {
        var v=getDeltaMovement();
        if (!onGround() && v.y<-.08 && !isInWaterOrBubble() && !isInLava())
            setDeltaMovement(v.x,-.08,v.z);
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (attached()) tag.putString("BarkFace",face().getName());
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        roost=null;
        startled=returnTime=0;
        var side=Direction.byName(tag.getString("BarkFace"));
        entityData.set(FACE,side!=null && side.getAxis().isHorizontal()?side:Direction.DOWN);
    }
}
