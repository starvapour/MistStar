package cn.miststar;

import java.util.Comparator;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.*;
import net.minecraft.util.*;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;

final class PlainsHunter extends PathfinderMob {
    static final String ID="steppe_carapace_runner",PLATE=ID+"_armor_observation";
    static final byte IDLE=0,BRACE=1,RUN=2,SLASH=3,DAZED=4,HALT=5;
    private static final EntityDataAccessor<Byte> STATE=SynchedEntityData.defineId(PlainsHunter.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> SADDLE=SynchedEntityData.defineId(PlainsHunter.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> INJURED=SynchedEntityData.defineId(PlainsHunter.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<java.util.Optional<UUID>> OWNER=SynchedEntityData.defineId(PlainsHunter.class,EntityDataSerializers.OPTIONAL_UUID);
    private int start,recovery,satiety,rest,steps,chase,attackCooldown;
    private UUID trainer;
    private Vec3 heading=Vec3.ZERO;
    private Vec3 previous;

    PlainsHunter(EntityType<? extends PlainsHunter> type,Level level) {
        super(type,level);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(STATE,IDLE);
        b.define(SADDLE,false);
        b.define(INJURED,false);
        b.define(OWNER,java.util.Optional.empty());
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key==STATE) start=tickCount;
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(5,new WaterAvoidingRandomStrollGoal(this,.7) {
            @Override public boolean canUse() {
                return !tame() && getTarget()==null && mode()==IDLE && super.canUse();
            }
            @Override public boolean canContinueToUse() {
                return !tame() && getTarget()==null && mode()==IDLE && super.canContinueToUse();
            }
        });
    }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    static boolean habitat(EntityType<PlainsHunter> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random) {
        if (!w.getBiome(p).is(Habitat.NORTH) || !w.canSeeSky(p.above(2)) || !w.getBlockState(p.below()).is(BlockTags.DIRT)) return false;
        for (var q:BlockPos.betweenClosed(p.offset(-1,0,-1),p.offset(1,2,1))) {
            if (!w.hasChunkAt(q) || !w.getFluidState(q).isEmpty() || !w.getBlockState(q).getCollisionShape(w,q).isEmpty()) return false;
        }
        return w.getEntitiesOfClass(PlainsHunter.class,new AABB(p).inflate(64,24,64),Entity::isAlive).isEmpty();
    }

    byte mode() { return entityData.get(STATE); }
    int age() { return tickCount-start; }
    boolean hurtSacs() { return entityData.get(INJURED); }
    boolean tame() { return entityData.get(OWNER).isPresent(); }
    boolean owned(Player p) { return entityData.get(OWNER).filter(p.getUUID()::equals).isPresent(); }
    boolean saddled() { return entityData.get(SADDLE); }
    private void stage(byte value) {
        entityData.set(STATE,value);
        getNavigation().stop();
    }
    private void stopRun(int delay) {
        stage(IDLE);
        steps=0;
        rest=delay;
        heading=Vec3.ZERO;
    }
    private void setRecovery(int ticks) {
        recovery=ticks;
        entityData.set(INJURED,ticks>0);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        entityData.get(OWNER).ifPresent(id->tag.putUUID("Keeper",id));
        tag.putBoolean("Saddled",saddled());
        tag.putInt("AirSacs",recovery);
        tag.putInt("Satiety",satiety);
        tag.putInt("Rest",rest);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(OWNER,tag.hasUUID("Keeper")?java.util.Optional.of(tag.getUUID("Keeper")):java.util.Optional.empty());
        entityData.set(SADDLE,tame() && tag.getBoolean("Saddled"));
        setRecovery(Math.max(0,tag.getInt("AirSacs")));
        satiety=tag.getInt("Satiety");
        stopRun(Math.max(20,tag.getInt("Rest")));
        trainer=null;
    }
    @Override protected void dropEquipment() {
        super.dropEquipment();
        if (saddled()) {
            spawnAtLocation(Items.SADDLE);
            entityData.set(SADDLE,false);
        }
    }
    private void tell(Player p,String key) {
        if (!level().isClientSide) p.displayClientMessage(Component.translatable("message.miststar."+key),true);
    }
    @Override public InteractionResult mobInteract(Player p,InteractionHand hand) {
        var item=p.getItemInHand(hand);
        boolean client=level().isClientSide;
        if (item.is(Wildlife.get(Heartbind.SEGMENT)) && !tame()) {
            if (mode()==RUN) tell(p,"hunter_rushing");
            else if (!client) {
                if (!Heartbind.Cutting.scented(item,p)) tell(p,"hunter_scent");
                else if (mode()!=DAZED) {
                    trainer=p.getUUID();
                    setTarget(null);
                    stage(DAZED);
                    item.consume(1,p);
                    playSound(SoundEvents.RAVAGER_STUNNED,.6f,.78f);
                    tell(p,"hunter_wait");
                } else if (p.getUUID().equals(trainer) && age()>=35) {
                    entityData.set(OWNER,java.util.Optional.of(trainer));
                    setPersistenceRequired();
                    trainer=null;
                    stopRun(40);
                    item.consume(1,p);
                    ((ServerLevel)level()).sendParticles(net.minecraft.core.particles.ParticleTypes.HEART,
                            getX(),getY()+2.7,getZ(),6,.6,.3,.6,.02);
                    tell(p,"hunter_tame");
                } else tell(p,"hunter_wait");
            }
            return InteractionResult.sidedSuccess(client);
        }
        if (!owned(p)) return super.mobInteract(p,hand);
        if (item.is(Wildlife.get("sunback")) && (hurtSacs() || getHealth()<getMaxHealth())) {
            if (!client) {
                item.consume(1,p);
                heal(6);
                setRecovery(Math.max(0,recovery-300));
                playSound(SoundEvents.GENERIC_EAT,.8f,.75f);
            }
        } else if (item.is(Items.SADDLE) && !saddled()) {
            if (!client) {
                entityData.set(SADDLE,true);
                item.consume(1,p);
                playSound(SoundEvents.HORSE_SADDLE,.8f,.8f);
            }
        } else if (item.isEmpty() && !isVehicle()) {
            if (!saddled()) tell(p,"hunter_saddle");
            else if (!client && p.isShiftKeyDown()) {
                entityData.set(SADDLE,false);
                p.getInventory().placeItemBackInInventory(new ItemStack(Items.SADDLE));
            } else if (!client && !p.isShiftKeyDown()) {
                p.startRiding(this);
            }
        } else return super.mobInteract(p,hand);
        return InteractionResult.sidedSuccess(client);
    }
    @Override public LivingEntity getControllingPassenger() {
        return saddled() && getFirstPassenger() instanceof Player p && owned(p)?p:null;
    }
    @Override protected void tickRidden(Player rider,Vec3 input) {
        super.tickRidden(rider,input);
        setRot(rider.getYRot(),rider.getXRot()*.4f);
        yRotO=getYRot();
        yBodyRot=yHeadRot=getYRot();
        getNavigation().stop();
    }
    @Override protected Vec3 getRiddenInput(Player rider,Vec3 input) {
        return new Vec3(rider.xxa*.42,0,rider.zza<0?rider.zza*.36:rider.zza);
    }
    @Override protected float getRiddenSpeed(Player rider) {
        return hurtSacs()?.13f:mode()==RUN?.68f:.30f;
    }
    private void mounted(Player rider) {
        var movement=previous==null?Vec3.ZERO:position().subtract(previous);
        double travel=movement.horizontalDistanceSqr();
        previous=position();
        if (hurtSacs() || horizontalCollision || !onGround() || travel<.015 || travel>4 || movement.dot(Vec3.directionFromRotation(0,rider.getYRot()))<.1) {
            if (mode()==RUN) stopRun(75);
            steps=0;
        } else if (mode()==RUN) {
            if (age()>=35) stopRun(95);
            else if (age()==5) Wildlife.award(rider,"runner_ride");
        } else if (rest==0 && ++steps>=16) {
            stage(RUN);
            playSound(SoundEvents.RAVAGER_ROAR,.5f,.76f);
        }
    }
    void shocked() {
        setTarget(null);
        satiety=90;
        stage(HALT);
    }
    @Override public boolean hurt(DamageSource src,float amount) {
        if (!super.hurt(src,amount)) return false;
        if (!level().isClientSide && isAlive()) {
            if (src.is(DamageTypeTags.IS_PROJECTILE) || amount>=8) {
                setRecovery(600);
                playSound(SoundEvents.FIRE_EXTINGUISH,.52f,.69f);
                stopRun(80);
            }
            if (!tame() && src.getEntity() instanceof LivingEntity enemy && enemy!=this && attackable(enemy)) {
                trainer=null;
                if (mode()==DAZED) stopRun(50);
                setTarget(enemy);
                chase=0;
            }
        }
        return true;
    }
    private boolean attackable(LivingEntity e) {
        return e.isAlive() && !e.isSpectator() && !(e instanceof Player p && (p.isCreative() || level().getDifficulty()==Difficulty.PEACEFUL))
                && !e.isPassenger() && e.level()==level() && !isAlliedTo(e);
    }
    private boolean food(LivingEntity e) {
        return e instanceof Player p?level().getDifficulty()!=Difficulty.PEACEFUL && MiststarAggro.allows(this,p):(!e.hasCustomName() && !(e instanceof Mob m && m.isLeashed()) &&
                (e instanceof Wildlife.Sunback || e instanceof Wildlife.Volt v && !v.isTamed()));
    }
    private void sense(ServerLevel w) {
        var prey=w.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(24,5,24),
                e->attackable(e) && food(e) && distanceToSqr(e)<=576 && hasLineOfSight(e)).stream()
                .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        if (prey!=null) {
            setTarget(prey);
            chase=0;
        }
    }
    private void face(Vec3 dir) {
        float yaw=(float)(Mth.atan2(-dir.x,dir.z)*Mth.RAD_TO_DEG);
        setYRot(yaw);
        yBodyRot=yHeadRot=yaw;
    }
    private boolean safe(Vec3 dir) {
        var pos=BlockPos.containing(position().add(dir.scale(2.1)));
        return level().hasChunkAt(pos) && !level().getBlockState(pos.below()).getCollisionShape(level(),pos.below()).isEmpty();
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (recovery>0) setRecovery(recovery-1);
        if (satiety>0) satiety--;
        if (rest>0) rest--;
        if (attackCooldown>0) attackCooldown--;
        if (ShellCombat.stunned(this)) {
            if (mode()==RUN || mode()==BRACE) stopRun(75);
            return;
        }
        if (tame()) {
            if (getControllingPassenger() instanceof Player rider) mounted(rider);
            else {
                previous=null;
                steps=0;
                if (mode()==RUN) stopRun(95);
            }
            return;
        }
        if (mode()==DAZED) {
            if (age()>=200) { trainer=null; stopRun(40); }
            return;
        }
        if (mode()==HALT) {
            if (age()>22) stopRun(85);
            return;
        }
        if (mode()==SLASH) {
            if (age()>12) stopRun(Math.max(rest,18));
            return;
        }
        if (getTarget()==null && satiety==0 && tickCount%20==0) sense((ServerLevel)level());
        var prey=getTarget();
        if (prey==null) return;
        if (!attackable(prey) || distanceToSqr(prey)>1600 || ++chase>260) {
            setTarget(null);
            stopRun(50);
            satiety=80;
            return;
        }
        double dist=distanceToSqr(prey);
        boolean clear=hasLineOfSight(prey);
        var delta=prey.position().subtract(position()).multiply(1,0,1).normalize();
        if (dist<10 && clear && Math.abs(prey.getY()-getY())<2.5) {
            if (attackCooldown>0) return;
            face(delta);
            boolean rush=mode()==RUN;
            stage(SLASH);
            attackCooldown=29;
            if (prey.hurt(damageSources().mobAttack(this),rush?18:CombatTiers.damage(this))) {
                prey.knockback(rush?1.2:.45,-delta.x,-delta.z);
                playSound(SoundEvents.RAVAGER_ATTACK,.65f,.8f);
                if (!prey.isAlive()) {
                    heal(5);
                    setTarget(null);
                    satiety=900;
                }
            }
            return;
        }
        if (mode()==BRACE) {
            if (!clear || hurtSacs()) stopRun(45);
            else if (age()>=14) {
                heading=delta;
                stage(RUN);
                face(heading);
            }
        } else if (mode()==RUN) {
            if (age()>=32 || horizontalCollision || !safe(heading) || delta.dot(heading)<.2) {
                stage(HALT);
                playSound(SoundEvents.RAVAGER_STUNNED,.5f,.72f);
            }
        } else if (dist>36 && rest==0 && !hurtSacs() && clear && safe(delta)) {
            stage(BRACE);
            face(delta);
            playSound(SoundEvents.RAVAGER_ROAR,.7f,.84f);
        } else if (tickCount%10==0) getNavigation().moveTo(prey,hurtSacs()?.55:1.1);
    }
    @Override public void travel(Vec3 input) {
        if (ShellCombat.travel(this)) return;
        if (!isVehicle() && !tame() && isEffectiveAi() && mode()!=IDLE) {
            var motion=getDeltaMovement();
            var v=mode()==RUN?heading.scale(.88):Vec3.ZERO;
            setDeltaMovement(v.x,motion.y,v.z);
            move(MoverType.SELF,getDeltaMovement());
            if (mode()==RUN && horizontalCollision && ShellCombat.crack(this)) stage(HALT);
            setDeltaMovement(0,(getDeltaMovement().y-.08)*.98,0);
            return;
        }
        super.travel(input);
    }
}
