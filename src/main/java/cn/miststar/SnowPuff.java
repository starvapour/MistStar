package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;

final class SnowPuff extends Animal {
    static final String ID="snowfield_furball",TUFT=ID+"_tuft",RAW=ID+"_meat",COOKED="cooked_"+ID;
    private static final EntityDataAccessor<Boolean> ICE=SynchedEntityData.defineId(SnowPuff.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> UMBER=SynchedEntityData.defineId(SnowPuff.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> LIFTED=SynchedEntityData.defineId(SnowPuff.class,EntityDataSerializers.BOOLEAN);
    private int lift;
    float lift(float partial) { return Mth.clamp(lift+(entityData.get(LIFTED)?partial:-partial),0,6)*.038f; }
    void lift(boolean up) { entityData.set(LIFTED,up); }
    private int thaw;
    private boolean raised;
    private FrostShade captor;

    SnowPuff(EntityType<? extends SnowPuff> type,Level level) {
        super(type,level);
        if (!level.isClientSide) entityData.set(UMBER,random.nextInt(5)==0);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(LIFTED,false);
        b.define(ICE,false);
        b.define(UMBER,false);
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.5));
        goalSelector.addGoal(2,new AvoidEntityGoal<>(this,FrostShade.class,3.7f,1.25,1.6));
        goalSelector.addGoal(3,new BreedGoal(this,1));
        goalSelector.addGoal(4,new TemptGoal(this,1.1,this::isFood,false));
        goalSelector.addGoal(5,new FollowParentGoal(this,1.1));
        goalSelector.addGoal(6,new WaterAvoidingRandomStrollGoal(this,.85));
        goalSelector.addGoal(7,new LookAtPlayerGoal(this,Player.class,5));
    }
    @Override public boolean isFood(ItemStack stack) { return stack.is(Wildlife.FORAGE); }
    @Override public SnowPuff getBreedOffspring(ServerLevel w,AgeableMob mate) {
        var young=Wildlife.PUFF.get().create(w);
        young.raised=true;
        young.entityData.set(UMBER,random.nextBoolean()?umber():mate instanceof SnowPuff other && other.umber());
        return young;
    }
    @Override protected SoundEvent getAmbientSound() { return frozen()?null:WildSound.FURBALL.sound(); }
    @Override protected SoundEvent getHurtSound(DamageSource s) { return WildSound.FURBALL_HURT.sound(); }
    @Override protected SoundEvent getDeathSound() { return WildSound.FURBALL_DEATH.sound(); }
    @Override public boolean canFreeze() { return false; }
    boolean umber() { return entityData.get(UMBER); }
    boolean frozen() { return entityData.get(ICE); }
    boolean wild() {
        return isAlive() && !isBaby() && !raised && !hasCustomName() && !isPersistenceRequired()
                && !isLeashed() && !isPassenger() && !isInLove() && !isInWater();
    }
    boolean heldBy(FrostShade shade) { return frozen() && captor==shade; }
    void encase(FrostShade shade) {
        captor=shade;
        thaw=90;
        entityData.set(ICE,true);
        getNavigation().stop();
        setDeltaMovement(Vec3.ZERO);
    }
    void release() {
        captor=null;
        lift(false);
        thaw=0;
        entityData.set(ICE,false);
    }
    @Override protected boolean isImmobile() { return frozen() || super.isImmobile(); }
    @Override public boolean isPushable() { return !frozen() && super.isPushable(); }
    @Override public void tick() {
        super.tick();
        if (level().isClientSide) lift=Mth.clamp(lift+(entityData.get(LIFTED)?1:-1),0,6);
        if (!level().isClientSide && frozen() && (--thaw<=0 || !wild() || captor==null ||
                !captor.isAlive() || captor.level()!=level() || !captor.tracking(this))) release();
    }
    @Override public void addAdditionalSaveData(CompoundTag t) {
        super.addAdditionalSaveData(t);
        t.putBoolean("Umber",umber());
        t.putBoolean("Raised",raised);
    }
    @Override public void readAdditionalSaveData(CompoundTag t) {
        super.readAdditionalSaveData(t);
        entityData.set(UMBER,t.getBoolean("Umber"));
        raised=t.getBoolean("Raised");
        release();
    }
    static boolean habitat(EntityType<SnowPuff> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        return FrostShade.snowfield(w,p) && w.getEntitiesOfClass(SnowPuff.class,new AABB(p).inflate(32),Entity::isAlive).size()<10;
    }
}
