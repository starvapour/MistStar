package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;

/** Shallow-water walker. Searches only loaded sand within six blocks. */
final class TridentCrab extends PathfinderMob implements HarvestAnimal.Target {
    @Override public int harvestRemaining(Vec3 hit) { return delay; }

    static final String ID="trident_crab", SHELL=ID+"_shell_fragment";
    private static final EntityDataAccessor<Byte> DIG=SynchedEntityData.defineId(TridentCrab.class,EntityDataSerializers.BYTE);
    private int delay, digging, startled;
    private Vec3 heading=Vec3.ZERO;

    TridentCrab(EntityType<? extends TridentCrab> type,Level level) {
        super(type,level);
        delay=HarvestAnimal.CRAB_MOLT.duration(random);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(DIG,(byte)0);
    }
    @Override protected int decreaseAirSupply(int air) { return air; }
    @Override public int getMaxSpawnClusterSize() { return 4; }
    boolean molting() { return pitStage()>0; }
    int pitStage() { return entityData.get(DIG); }
    int pitStyle() { return getUUID().hashCode() & 3; }

    private void stopDigging() {
        digging=0;
        entityData.set(DIG,(byte)0);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {
        return w.isWaterAt(blockPosition()) ? w.isUnobstructed(this) : super.checkSpawnObstruction(w);
    }

    static boolean habitat(EntityType<TridentCrab> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos pos,RandomSource rng) {
        return w.getBlockState(pos.below()).is(BlockTags.SAND) && Math.abs(pos.getY()-w.getSeaLevel())<=3
                && (w.isEmptyBlock(pos) || w.isWaterAt(pos));
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("MoltDelay",delay);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("MoltDelay")) delay=Math.clamp(tag.getInt("MoltDelay"),0,HarvestAnimal.CRAB_MOLT.max);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        stopDigging();
        startled=18;
        return true;
    }
    private Vec3 coast() {
        BlockPos origin=blockPosition();
        for (int r=1;r<=6;r++) {
            for (int i=0;i<8;i++) {
                var pos=origin.offset((int)Math.round(r*Math.cos(i*Math.PI/4)),0,(int)Math.round(r*Math.sin(i*Math.PI/4)));
                if (!level().hasChunkAt(pos)) continue;
                for (int y=0;y<=2;y++) {
                    var target=pos.above(y);
                    if (level().isEmptyBlock(target) && level().getBlockState(target.below()).is(BlockTags.SAND))
                        return Vec3.atBottomCenterOf(target).subtract(position()).multiply(1,0,1).normalize();
                }
            }
        }
        return Vec3.ZERO;
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (delay>0) delay--;
        boolean beach=!isInWater() && onGround() && getBlockStateOn().is(BlockTags.SAND);
        if (startled>0 || (beach && delay==0)) {
            setDeltaMovement(0,getDeltaMovement().y,0);
            if (startled>0) {
                startled--;
                setYRot(getYRot()+((startled&1)==0?8:-8));
                stopDigging();
                return;
            }
            if (digging%15==0) entityData.set(DIG,(byte)(1+digging/15));
            var server=(ServerLevel)level();
            if (++digging%10==0) {
                server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,getBlockStateOn()),
                        getX(),getY()+.06,getZ(),3,.09,.04,.09,.015);
                if (digging%30==0) playSound(SoundEvents.TURTLE_EGG_CRACK,.24f,1.65f);
            }
            if (digging>=60) {
                stopDigging();
                delay=HarvestAnimal.CRAB_MOLT.duration(random);
                spawnAtLocation(Wildlife.get(SHELL));
                for (var player:server.players())
                    if (distanceToSqr(player)<=36 && player.hasLineOfSight(this)) Wildlife.award(player,"sand_cast");
            }
            return;
        }
        stopDigging();
        if (tickCount%60==1 || horizontalCollision && tickCount%15==0) {
            heading=delay<240 ? coast():Vec3.ZERO;
            if (heading==Vec3.ZERO) heading=Vec3.directionFromRotation(0,random.nextFloat()*360);
        }
        if (!isInWater() && (!onGround() || delay>240 && tickCount%60>24)) return;
        double sway=Math.sin(tickCount*.45)*.17;
        var step=heading.yRot((float)sway);
        setYRot((float)Math.toDegrees(Math.atan2(-step.x,step.z)));
        setYBodyRot(getYRot());
        setDeltaMovement(step.x*.045,getDeltaMovement().y,step.z*.045);
    }
}
