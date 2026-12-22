package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.*;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;

final class AzureRunner extends PathfinderMob {
    static final String ID="azure_crown_runner",DROP=ID+"_observation";
    static final float WIDTH=.66f,HEIGHT=.30f;
    private static final ResourceLocation FOREST=ResourceLocation.parse("miststar:gulong_rainforest");
    private static final EntityDataAccessor<Boolean> YOUNG=SynchedEntityData.defineId(AzureRunner.class,EntityDataSerializers.BOOLEAN);
    int touchdown;
    boolean display;
    private int growth,cooldown,rest,anger,leapWait;
    private boolean grounded;
    AzureRunner(EntityType<? extends AzureRunner> type,Level level){super(type,level);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(YOUNG,false);
    }
    boolean young(){return entityData.get(YOUNG);}
    void juvenile(int ticks){growth=Mth.clamp(ticks,0,24000);entityData.set(YOUNG,growth>0);}
    void preview(int form){display=true;juvenile(form==1?24000:0);}
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key){
        super.onSyncedDataUpdated(key);
        if(key==YOUNG) refreshDimensions();
    }
    @Override protected EntityDimensions getDefaultDimensions(Pose pose) {
        return young()?EntityDimensions.scalable(.38f,.20f).withEyeHeight(.123f):super.getDefaultDimensions(pose);
    }
    @Override public int getMaxSpawnClusterSize(){return 1;}
    static boolean habitat(EntityType<AzureRunner> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r) {
        if(!w.hasChunkAt(p) || !w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)
                || !w.getFluidState(p).isEmpty() || !w.noCollision(EntityDimensions.scalable(WIDTH,HEIGHT).makeBoundingBox(Vec3.atBottomCenterOf(p)))) return false;
        if(reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        return w.getBiome(p).is(FOREST) && w.getEntitiesOfClass(AzureRunner.class,new AABB(p).inflate(48),Entity::isAlive).isEmpty();
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor w,DifficultyInstance difficulty,MobSpawnType reason,SpawnGroupData group) {
        if((reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION) && random.nextInt(5)==0) juvenile(24000);
        return super.finalizeSpawn(w,difficulty,reason,group);
    }
    @Override protected void registerGoals(){
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(3,new WaterAvoidingRandomStrollGoal(this,.9,62){
            @Override public boolean canUse(){return getTarget()==null && super.canUse();}
            @Override public boolean canContinueToUse(){return getTarget()==null && super.canContinueToUse();}
        });
        goalSelector.addGoal(4,new RandomLookAroundGoal(this));
    }
    boolean prey(Mob m) {
        return (m.getType()==Wildlife.MOUSE.get() || (!young() && (m.getType()==Wildlife.AUK.get() || m.getType()==Wildlife.SUN.get())))
                && m.isAlive() && !m.hasCustomName() && !m.isBaby() && !m.isPersistenceRequired() && !m.isLeashed()
                && !m.isVehicle() && !m.isPassenger() && !m.isNoAi() && m.getTeam()==null && m.getTags().isEmpty()
                && !m.isInvulnerable() && !m.isInWater() && canAttack(m);
    }
    private boolean enemy(LivingEntity e) {
        if(e instanceof Player p) return anger>0 && !p.isCreative() && !p.isSpectator() && level().getDifficulty()!=Difficulty.PEACEFUL && canAttack(p);
        return e instanceof Mob m && prey(m);
    }
    @Override public boolean hurt(DamageSource s,float amount){
        if(!super.hurt(s,amount)) return false;
        if(!level().isClientSide && isAlive() && s.getEntity() instanceof Player p){
            anger=160;
            if(enemy(p)){setTarget(p);getNavigation().stop();}
        }
        return true;
    }
    private void hunt(ServerLevel w) {
        if(rest>0) rest--;
        if(cooldown>0) cooldown--;
        if(leapWait>0) leapWait--;
        if(anger>0) anger--;
        var target=getTarget();
        if(target!=null && (!enemy(target) || !target.isAlive() || distanceToSqr(target)>324)){
            if(!target.isAlive() && target instanceof Mob) rest=1800;
            setTarget(null);getNavigation().stop();return;
        }
        if(target==null){
            if(rest>0 || tickCount%39!=0) return;
            double best=100;
            for(var m:w.getEntitiesOfClass(Mob.class,getBoundingBox().inflate(10,5,10),this::prey)){
                double d=distanceToSqr(m);
                if(d<best){target=m;best=d;}
            }
            if(target==null) return;
            setTarget(target);
            getNavigation().stop();
        }
        double d=distanceToSqr(target);
        getLookControl().setLookAt(target,50,50);
        if(tickCount%5==0) getNavigation().moveTo(target,young()?1.27:1.52);
        if(onGround() && leapWait==0 && d>4 && d<56 && hasLineOfSight(target)){
            boolean high=target.getY()-getY()>2.0 && !young();
            double rise=high?5.8:1.65;
            Vec3 toward=target.position().subtract(position()).multiply(1,0,1).normalize();
            if(w.noCollision(this,getBoundingBox().expandTowards(toward.scale(1.2).add(0,rise,0)))){
                setDeltaMovement(toward.scale(high?.32:.46).add(0,high?.96:.47,0));
                hasImpulse=true;
            }
            leapWait=32;
        }
        double range=.68+target.getBbWidth()/2;
        if(cooldown==0 && d<range*range && hasLineOfSight(target)){
            target.hurt(damageSources().mobAttack(this),young()?4:7);
            cooldown=14;
            if(!target.isAlive()){setTarget(null);getNavigation().stop();rest=1800;}
        }
    }
    void grow(){
        if(growth<=0) return;
        if(growth>1){growth--;return;}
        var box=EntityDimensions.scalable(WIDTH,HEIGHT).scale(getScale()).makeBoundingBox(position());
        if(level().noCollision(this,box) && !level().containsAnyLiquid(box)) juvenile(0);
    }
    @Override public void aiStep(){
        if(!onGround() && !isInWater() && getDeltaMovement().y<-.21){
            var motion=getDeltaMovement();
            setDeltaMovement(motion.x,-.21,motion.z);
            fallDistance=0;
        }
        super.aiStep();
        if(!grounded && onGround()) touchdown=8;
        else if(touchdown>0) touchdown--;
        grounded=onGround();
        if(level() instanceof ServerLevel w && isAlive() && !isNoAi()){grow();hunt(w);}
    }
    @Override public void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);tag.putInt("Growth",growth);tag.putInt("HuntDelay",rest);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag){
        super.readAdditionalSaveData(tag);juvenile(tag.getInt("Growth"));rest=Mth.clamp(tag.getInt("HuntDelay"),0,1800);
    }
}
