package cn.miststar;

import java.util.Comparator;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;

final class Whiplash extends PathfinderMob {
    static final String ID="snowdisc_quadruped",RAW=ID+"_raw_meat",COOKED=ID+"_cooked_meat",HIDE=ID+"_leather",DISC=ID+"_disc_bone";
    static final byte WALK=0,LEAP=1,SLIDE=2,SWEEP=3,RECOIL=4,CLIMB=5;
    private static final EntityDataAccessor<Byte> ACTION=SynchedEntityData.defineId(Whiplash.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> INJURED=SynchedEntityData.defineId(Whiplash.class,EntityDataSerializers.BOOLEAN);
    private static final ResourceLocation ICE=ResourceLocation.parse("miststar:polar_ice"),
            SNOW=ResourceLocation.parse("miststar:snow_grove"), MOUNTAIN=ResourceLocation.parse("miststar:tianzhu_mountain");
    private Direction wall;
    private int started,delay=18,search,retreat,recovery,full,route,unseen;
    private Vec3 heading=Vec3.ZERO;
    private ItemEntity meal;
    Whiplash(EntityType<? extends Whiplash> type,Level w) { super(type,w); }

    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(6,new WaterAvoidingRandomStrollGoal(this,.75) {
            @Override public boolean canUse() { return idle() && super.canUse(); }
            @Override public boolean canContinueToUse() { return idle() && super.canContinueToUse(); }
        });
    }
    private boolean idle() { return mode()==WALK && getTarget()==null && meal==null && retreat==0; }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(ACTION,WALK);
        b.define(INJURED,false);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key==ACTION) started=tickCount;
    }
    byte mode() { return entityData.get(ACTION); }
    int elapsed() { return tickCount-started; }
    boolean injured() { return entityData.get(INJURED); }
    @Override public boolean canFreeze() { return false; }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(1.75); }
    @Override public void addAdditionalSaveData(CompoundTag t) {
        super.addAdditionalSaveData(t);
        t.putBoolean("DamagedDisc",injured());
        t.putInt("Caution",retreat);
        t.putInt("Sated",full);
    }
    @Override public void readAdditionalSaveData(CompoundTag t) {
        super.readAdditionalSaveData(t);
        entityData.set(INJURED,t.getBoolean("DamagedDisc"));
        retreat=t.getInt("Caution");
        full=t.getInt("Sated");
    }
    static boolean habitat(EntityType<Whiplash> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r) {
        if (p.getY()>=w.getSeaLevel()+80 || !w.canSeeSky(p.above()) || !w.getFluidState(p).isEmpty()) return false;
        var b=w.getBiome(p);
        if (!b.is(ICE) && !b.is(SNOW) && !b.is(MOUNTAIN)) return false;
        var under=w.getBlockState(p.below());
        if (!(under.is(BlockTags.DIRT) || under.is(Blocks.SNOW) || under.is(Blocks.SNOW_BLOCK)
                || under.is(BlockTags.ICE) || under.is(Blocks.POWDER_SNOW))) return false;
        return w.getEntitiesOfClass(Whiplash.class,new AABB(p).inflate(48),Entity::isAlive).size()<6;
    }
    private void phase(byte mode) {
        if (mode!=WALK) getNavigation().stop();
        entityData.set(ACTION,mode);
    }
    private boolean prey(LivingEntity e) {
        if (!e.isAlive() || e.level()!=level() || e.isSpectator()) return false;
        if (e instanceof Player p) return !p.isCreative() && level().getDifficulty()!=Difficulty.PEACEFUL && MiststarAggro.allows(this,p);
        if (e instanceof PlainsHunter hunter) {
            if (hunter.tame()) return false;
            if (getTarget()==hunter) return true;
            return !level().getEntitiesOfClass(Whiplash.class,getBoundingBox().inflate(12),w->w!=this && w.isAlive()).isEmpty();
        }
        return e instanceof Animal && !e.hasCustomName() && !e.isBaby() && !(e instanceof TamableAnimal)
                && (e.getBbHeight()>=1.1 || e.getBbWidth()>=1.2);
    }
    private double priority(LivingEntity e) {
        double hunger=e instanceof Player p && p.getFoodData().getFoodLevel()<=6?7:0;
        return distanceTo(e)+7*e.getHealth()/e.getMaxHealth()-hunger;
    }
    private void withdraw(Vec3 from,int time) {
        setTarget(null);
        getNavigation().stop();
        retreat=time;
        heading=position().subtract(from).multiply(1,0,1).normalize();
        if (mode()!=CLIMB) phase(RECOIL);
    }
    private void alarm(Vec3 from) {
        for (var ally:level().getEntitiesOfClass(Whiplash.class,getBoundingBox().inflate(14),Entity::isAlive))
            ally.withdraw(from,130+ally.random.nextInt(41));
    }
    @Override public void die(DamageSource source) {
        if (!level().isClientSide && !dead) alarm(position());
        super.die(source);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        float hp=getHealth();
        if (!super.hurt(source,amount)) return false;
        if (!level().isClientSide && isAlive()) {
            var from=source.getSourcePosition();
            if (!injured() && hp-getHealth()>=8 && source.getEntity() instanceof LivingEntity) {
                entityData.set(INJURED,true);
                if (mode()==CLIMB) detach();
                alarm(from==null?position():from);
                playSound(SoundEvents.WOLF_WHINE,.75f,.86f);
            } else if (from!=null && getHealth()<getMaxHealth()*.35) withdraw(from,95);
        }
        return true;
    }
    private void seek(ServerLevel w) {
        if (full==0 && w.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
            meal=w.getEntitiesOfClass(ItemEntity.class,getBoundingBox().inflate(9,3,9),
                    e->e.isAlive() && e.getOwner()==null && e.getAge()<400 && !e.hasPickUpDelay()
                    && e.getItem().is(Wildlife.get(RAW)) && hasLineOfSight(e)).stream()
                    .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
            if (meal!=null) return;
        }
        if (retreat>0) return;
        var best=w.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(17,9,17),
                e->prey(e) && hasLineOfSight(e)).stream().min(Comparator.comparingDouble(this::priority)).orElse(null);
        if (best!=null) {
            setTarget(best);
            playSound(SoundEvents.WOLF_HOWL,.63f,.79f);
            for (var ally:w.getEntitiesOfClass(Whiplash.class,getBoundingBox().inflate(12),
                    m->m!=this && m.isAlive() && m.idle() && m.hasLineOfSight(best))) ally.setTarget(best);
        }
    }
    private void turn(Vec3 direction) {
        if (direction.horizontalDistanceSqr()<.0001) return;
        setYRot((float)Math.toDegrees(Math.atan2(-direction.x,direction.z)));
        yHeadRot=yBodyRot=getYRot();
    }
    private boolean cold() {
        var b=level().getBlockState(getOnPos());
        return b.is(BlockTags.ICE) || b.is(Blocks.SNOW_BLOCK) || b.is(Blocks.SNOW) || b.is(Blocks.POWDER_SNOW)
                || level().getBlockState(blockPosition()).is(Blocks.SNOW);
    }
    private boolean ice(BlockPos p) {
        return level().hasChunkAt(p) && level().getBlockState(p).is(BlockTags.ICE);
    }
    private boolean grip() {
        if (injured() || recovery>0 || !onGround()) return false;
        for (var d:Direction.Plane.HORIZONTAL) {
            var p=blockPosition().relative(d);
            if (!ice(p) || !ice(p.above()) || !ice(p.above(2))) continue;
            var dir=Vec3.atLowerCornerOf(d.getNormal());
            if (getTarget()!=null && getTarget().position().subtract(position()).dot(dir)<0) continue;
            wall=d;
            turn(dir);
            phase(CLIMB);
            setDeltaMovement(Vec3.ZERO);
            return true;
        }
        return false;
    }
    private void detach() {
        phase(WALK);
        recovery=80;
        wall=null;
    }
    private void ascend(ServerLevel w) {
        var dir=Vec3.atLowerCornerOf(wall.getNormal());
        var p=blockPosition().relative(wall);
        turn(dir);
        if (elapsed()>200 || injured() || verticalCollision && elapsed()>7) {
            detach();
            return;
        }
        if (!ice(p)) {
            if (ice(p.below()) && w.isEmptyBlock(p) && w.isEmptyBlock(p.above())) {
                setDeltaMovement(dir.scale(.26).add(0,.24,0));
                hasImpulse=true;
            }
            detach();
            return;
        }
        fallDistance=0;
        setDeltaMovement(Vec3.ZERO);
        move(MoverType.SELF,dir.scale(.085).add(0,elapsed()<6?0:.085,0));
        if (elapsed()%8==0) w.sendParticles(ParticleTypes.SNOWFLAKE,getX(),getY()+.9,getZ(),3,.25,.18,.25,.025);
    }
    private void bite() {
        var e=meal;
        if (!e.isAlive() || e.level()!=level() || e.getAge()>=400 || e.getOwner()!=null || distanceToSqr(e)>100 || !hasLineOfSight(e)
                || !e.getItem().is(Wildlife.get(RAW)) || !level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
            meal=null;
            return;
        }
        if (distanceToSqr(e)<2.25) {
            var stack=e.getItem().copy();
            stack.shrink(1);
            if (stack.isEmpty()) e.discard(); else e.setItem(stack);
            playSound(SoundEvents.GENERIC_EAT,.72f,.85f);
            heal(4);
            meal=null;
            full=200;
            getNavigation().stop();
        } else if (--route<=0) { route=10; getNavigation().moveTo(e,1.2); }
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (delay>0) delay--;
        if (full>0) full--;
        if (recovery>0) recovery--;
        if (retreat>0) retreat--;
        var w=(ServerLevel)level();
        if (mode()==CLIMB) return;
        var target=getTarget();
        if (target==null || hasLineOfSight(target)) unseen=0;
        else unseen++;
        if (target!=null && (!prey(target) || distanceToSqr(target)>28*28 || unseen>=60)) {
            setTarget(null);
            target=null;
            getNavigation().stop();
        }
        if (mode()==RECOIL) {
            if (elapsed()>=9 || horizontalCollision) phase(WALK);
            return;
        }
        if (mode()==SWEEP) {
            if (elapsed()==4 && target!=null && hasLineOfSight(target) && distanceToSqr(target)<9) {
                float damage=DayNightEcology.active(level())?(injured()?6:CombatTiers.damage(this)):(injured()?3:6);
                target.hurt(damageSources().mobAttack(this),damage);
            }
            if (elapsed()>=10) { heading=heading.reverse(); delay=36; phase(RECOIL); }
            return;
        }
        if ((mode()==LEAP || mode()==SLIDE) && target==null) { phase(WALK); return; }
        if (mode()==LEAP) {
            if (onGround() && elapsed()>1 || elapsed()>16) phase(SLIDE);
            return;
        }
        if (mode()==SLIDE) {
            if (distanceToSqr(target)<=5.3) {
                phase(SWEEP);
                playSound(SoundEvents.PLAYER_ATTACK_SWEEP,.9f,.7f);
            } else if (elapsed()>13 || horizontalCollision) {
                phase(WALK);
                delay=12;
            }
            return;
        }
        if (meal!=null) { bite(); return; }
        if (target==null && --search<=0) {
            search=16;
            seek(w);
            target=getTarget();
            if (meal!=null) return;
        }
        if ((target==null || target.getY()>getY()+1.7) && (tickCount%12==1 || horizontalCollision) && grip()) return;
        if (target==null) return;
        var delta=target.position().subtract(position());
        heading=delta.multiply(1,0,1).normalize();
        double distance=delta.lengthSqr();
        if (delay==0 && onGround() && distance<=81 && hasLineOfSight(target)) {
            turn(heading);
            if (distance>11 && cold()) {
                phase(LEAP);
                setDeltaMovement(heading.scale(.28).add(0,.41,0));
            } else {
                phase(SLIDE);
            }
        } else if (--route<=0) {
            route=10;
            if (distance>81 || !hasLineOfSight(target)) getNavigation().moveTo(target,1.19);
            else {
                var side=new Vec3(-heading.z,0,heading.x).scale(getId()%2==0?2:-2);
                var q=target.position().subtract(heading.scale(4.2)).add(side);
                getNavigation().moveTo(q.x,q.y,q.z,1.0);
            }
        }
    }
    @Override public void travel(Vec3 input) {
        if (isEffectiveAi()) {
            if (mode()==CLIMB) { ascend((ServerLevel)level()); return; }
            if (mode()==SLIDE || mode()==RECOIL || mode()==SWEEP || mode()==LEAP) {
                double speed=switch(mode()) {
                    case SLIDE -> cold()?.57:.29;
                    case RECOIL -> .26;
                    case LEAP -> .24;
                    default -> 0;
                };
                setDeltaMovement(heading.scale(speed).add(0,getDeltaMovement().y,0));
                input=Vec3.ZERO;
            }
        }
        super.travel(input);
    }
}
