package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class SiltMimic extends WaterAnimal {
    static final String ID="silt_mimic", DROP=ID+"_tentacle";
    static DeferredHolder<EntityType<?>, EntityType<SiltMimic>> TYPE;
    private static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(SiltMimic.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> HALF=SynchedEntityData.defineId(SiltMimic.class,EntityDataSerializers.BYTE);
    static final byte FREE=0, OPEN=1, FLEE=2, WALL=3;
    private LivingEntity victim;
    private int holding,waitTicks,regrow,stun;
    private boolean splitUsed,escape;
    static void register() {
        TYPE=Wildlife.animal(ID,SiltMimic::new,.9f,.9f,()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,12));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    SiltMimic(EntityType<? extends SiltMimic> type,Level level) { super(type,level); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE,FREE);
        b.define(HALF,(byte)0);
    }
    byte mode() { return entityData.get(MODE); }
    byte half() { return entityData.get(HALF); }
    void preview(int form) { if (!isAddedToLevel()) entityData.set(MODE,form==1?OPEN:FREE); }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean isPushedByFluid() { return false; }
    @Override protected void pushEntities() {}
    @Override protected SoundEvent getHurtSound(DamageSource hit) { return SoundEvents.SQUID_HURT; }
    @Override protected float getSoundVolume() { return .5f; }
    static boolean wet(LevelReader w,BlockPos p) {
        return w.hasChunkAt(p) && w.isWaterAt(p) && w.getBlockState(p).getCollisionShape(w,p).isEmpty();
    }
    static Direction wall(LevelReader w,BlockPos p) {
        for (var dir:Direction.Plane.HORIZONTAL) {
            var q=p.relative(dir);
            if (w.hasChunkAt(q) && w.getBlockState(q).isFaceSturdy(w,q,dir.getOpposite()) && wet(w,p.relative(dir.getOpposite()))) return dir;
        }
        return null;
    }
    static boolean habitat(EntityType<SiltMimic> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (!wet(w,p)) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        if (p.getY()>w.getSeaLevel()-15 || wall(w,p)==null || !wet(w,p.above()) || !wet(w,p.below())) return false;
        var b=w.getBiome(p);
        if (!b.is(DrapeWorm.ABYSS) && !(b.is(GlowEyeVulture.CAVE) && w.getBiome(p.atY(w.getSeaLevel())).is(DrapeWorm.ABYSS))) return false;
        return w.getEntitiesOfClass(SiltMimic.class,new AABB(p).inflate(16),Entity::isAlive).size()<2;
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("SplitUsed",splitUsed);
        tag.putBoolean("EscapedHalf",escape);
        tag.putInt("Regrow",regrow);
        tag.putInt("Stun",stun);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        escape=tag.getBoolean("EscapedHalf");
        regrow=Math.clamp(tag.getInt("Regrow"),0,600);
        splitUsed=tag.getBoolean("SplitUsed") || escape || regrow>0;
        stun=Math.clamp(tag.getInt("Stun"),0,80);
        refreshHalf();
    }
    private void refreshHalf() {
        entityData.set(HALF,(byte)(regrow==0?0:escape?2:1));
    }
    private void release(int ticks) {
        victim=null;
        holding=0;
        waitTicks=ticks;
        entityData.set(MODE,FREE);
    }
    private void split(ServerLevel w) {
        var other=TYPE.get().create(w);
        if (other==null) return;
        other.moveTo(position());
        other.splitUsed=true;
        other.escape=true;
        other.regrow=600;
        other.refreshHalf();
        other.setHealth(getHealth()*.5f);
        other.setYRot(getYRot()+180);
        if (!w.addFreshEntity(other)) return;
        splitUsed=true;
        regrow=600;
        refreshHalf();
        setHealth(other.getHealth());
        playSound(SoundEvents.SQUID_HURT,.65f,1.95f);
    }
    @Override public boolean hurt(DamageSource hit,float amount) {
        boolean electric=hit.getEntity() instanceof AuroraFish || hit.is(DamageTypes.LIGHTNING_BOLT);
        if (!super.hurt(hit,electric?amount*2:amount)) return false;
        if (level() instanceof ServerLevel w && isAlive()) {
            if (electric) {
                release(80);
                stun=60;
                if (!(hit.getEntity() instanceof AuroraFish)) Conditions.shock(this,this,60);
            } else if (isInWater() && !splitUsed && !stunned() && getHealth()<=getMaxHealth()*.5f && hit.getEntity() instanceof LivingEntity) {
                split(w);
            } else if (victim!=null) release(35);
        }
        return true;
    }
    boolean stunned() { return stun>0 || hasEffect(Conditions.shock()); }
    @Override public void die(DamageSource hit) {
        super.die(hit);
        if (isDeadOrDying() && splitUsed && hit.getEntity() instanceof net.minecraft.server.level.ServerPlayer p && p.isUnderWater())
            Wildlife.award(p,"tear_the_veil");
    }
    boolean exposed(LivingEntity e) {
        if (e==this || !isAlive() || !isInWater() || !e.isAlive() || e.level()!=level() || !e.isUnderWater() || e.isSpectator()
                || e.isPassenger() || distanceToSqr(e)>6.25 || !hasLineOfSight(e)) return false;
        if (e instanceof Player p) return !p.isCreative() && level().getDifficulty()!=Difficulty.PEACEFUL;
        return e instanceof AbstractFish f && !f.fromBucket() && !f.isPersistenceRequired() && !f.hasCustomName() && !f.isLeashed();
    }
    private void swim(Vec3 d) {
        if (d.lengthSqr()>.00001) {
            var next=BlockPos.containing(position().add(d));
            if (!wet(level(),next) || !level().noCollision(this,getBoundingBox().move(d))) return;
            setYRot((float)Math.toDegrees(Math.atan2(-d.x,d.z)));
            setDeltaMovement(d);
            move(MoverType.SELF,d);
        }
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi() || !isInWater()) {
            if (isEffectiveAi()) release(20);
            super.travel(input);
            return;
        }
        setDeltaMovement(Vec3.ZERO);
        if (waitTicks>0) waitTicks--;
        if (regrow>0 && --regrow==0) {
            refreshHalf();
            heal(4);
        }
        if (stunned()) {
            if (stun>0) stun--;
            release(20);
            return;
        }
        if (escape && regrow>500) {
            entityData.set(MODE,FLEE);
            swim(Vec3.directionFromRotation(0,getYRot()).scale(.07).add(0,.105,0));
            return;
        }
        if (victim!=null && !exposed(victim)) release(30);
        if (victim==null && waitTicks==0 && tickCount%5==0 && (wall(level(),blockPosition())!=null || regrow>0)) {
            for (var prey:level().getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(2),this::exposed)) {
                victim=prey;
                holding=0;
                break;
            }
        }
        if (victim!=null) {
            entityData.set(MODE,OPEN);
            var delta=victim.getEyePosition().subtract(getBoundingBox().getCenter());
            swim(delta.scale(Math.min(1,.30/Math.max(.001,delta.length()))));
            holding++;
            if (delta.lengthSqr()<.38 && holding%15==0) {
                if (victim instanceof Player && !victim.hasEffect(net.minecraft.world.effect.MobEffects.WATER_BREATHING))
                    victim.setAirSupply(Math.max(0,victim.getAirSupply()-35));
                victim.hurt(damageSources().mobAttack(this),1.5f);
            }
            if (holding>=75) release(80);
            return;
        }
        var p=blockPosition();
        Direction side=wall(level(),p);
        if (side!=null && getScale()<=1) {
            Vec3 to=Vec3.atBottomCenterOf(p).subtract(position());
            if (to.lengthSqr()>.000001) {
                entityData.set(MODE,FREE);
                swim(to.scale(Math.min(1,.11/to.length())));
            } else {
                setYRot(side.getOpposite().toYRot());
                entityData.set(MODE,WALL);
            }
        } else {
            entityData.set(MODE,FREE);
            if (tickCount%50==0) setYRot(getYRot()+random.nextFloat()*90-45);
            swim(Vec3.directionFromRotation(0,getYRot()).scale(.039).add(0,-.027,0));
        }
    }
}
