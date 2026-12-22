package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class SpiralHornDrake extends PathfinderMob {
    static final String ID="spiral_horn_drake", DROP=ID+"_horn";
    static DeferredHolder<EntityType<?>, EntityType<SpiralHornDrake>> TYPE;
    private static final ResourceLocation GROVE=ResourceLocation.parse("miststar:snow_grove");
    private static final ResourceLocation ICE=ResourceLocation.parse("miststar:polar_ice");
    private static final EntityDataAccessor<Byte> STANCE=SynchedEntityData.defineId(SpiralHornDrake.class,EntityDataSerializers.BYTE);
    static final byte REST=0, FACE=1, BRACE=2, CHARGE=3, BRAKE=4;
    private int elapsed;
    private Vec3 heading=Vec3.ZERO;
    private float oldBrace,brace;

    static void register() {
        TYPE=Wildlife.animal(ID,SpiralHornDrake::new,1.8f,2.6f,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,56).add(Attributes.ATTACK_DAMAGE,10)
                .add(Attributes.MOVEMENT_SPEED,.19).add(Attributes.KNOCKBACK_RESISTANCE,.82)
                .add(Attributes.STEP_HEIGHT,1));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    SpiralHornDrake(EntityType<? extends SpiralHornDrake> type,Level w) { super(type,w); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(STANCE,REST);
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(2,new WaterAvoidingRandomStrollGoal(this,.7,90) {
            @Override public boolean canUse() { return stance()==REST && super.canUse(); }
            @Override public boolean canContinueToUse() { return stance()==REST && super.canContinueToUse(); }
        });
        goalSelector.addGoal(3,new LookAtPlayerGoal(this,Player.class,7));
        goalSelector.addGoal(4,new RandomLookAroundGoal(this));
    }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(2.2); }
    @Override public int getMaxSpawnClusterSize() { return 1; }

    static boolean habitat(EntityType<SpiralHornDrake> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (!w.hasChunksAt(p.offset(-1,-1,-1),p.offset(1,2,1))) return false;
        var floor=w.getBlockState(p.below());
        if (floor.getCollisionShape(w,p.below()).isEmpty()) return false;
        var box=type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        if (!w.noCollision(box) || w.containsAnyLiquid(box)) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        var biome=w.getBiome(p);
        if ((!biome.is(ICE) && !biome.is(GROVE)) || !w.canSeeSky(p.above()) || p.getY()>=w.getSeaLevel()+72) return false;
        if (!(floor.is(BlockTags.ICE) || floor.is(Blocks.SNOW_BLOCK) || floor.is(Blocks.SNOW)
                || biome.is(GROVE) && floor.is(BlockTags.DIRT))) return false;
        return w.getEntitiesOfClass(SpiralHornDrake.class,new AABB(p).inflate(48),Entity::isAlive).size()<2;
    }

    byte stance() { return entityData.get(STANCE); }
    private void enter(byte mode) {
        entityData.set(STANCE,mode);
        elapsed=0;
        if (mode==BRAKE) setTarget(null);
    }
    @Override public void tick() {
        super.tick();
        oldBrace=brace;
        float goal=stance()==BRACE?1:stance()==CHARGE?.62f:0;
        brace=Mth.approach(brace,goal,.12f);
    }
    float brace(float partial) { return Mth.lerp(partial,oldBrace,brace); }
    private boolean threat(LivingEntity e) {
        if (e==null || !e.isAlive() || e.level()!=level() || e==this || isAlliedTo(e) || e.isSpectator()) return false;
        if (e instanceof Player p && (p.isCreative() || level().getDifficulty()==Difficulty.PEACEFUL)) return false;
        return canAttack(e) && distanceToSqr(e)<=144 && Math.abs(e.getY()-getY())<2.5;
    }
    @Override public boolean hurt(DamageSource hit,float amount) {
        if (!super.hurt(hit,amount)) return false;
        if (isAlive() && isEffectiveAi() && stance()==REST && hit.getEntity() instanceof LivingEntity attacker && threat(attacker)) {
            getNavigation().stop();
            setTarget(attacker);
            enter(FACE);
        }
        return true;
    }
    private void face(float yaw) {
        setYRot(yaw);
        yBodyRot=yHeadRot=yaw;
    }
    private boolean safeAhead() {
        var pos=BlockPos.containing(position().add(heading.scale(1.38)));
        if (!level().hasChunkAt(pos) || !level().getFluidState(pos).isEmpty()) return false;
        var below=pos.below();
        return !level().getBlockState(below).getCollisionShape(level(),below).isEmpty();
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        byte mode=stance();
        if (mode==REST) return;
        elapsed++;
        if (mode==BRAKE) {
            if (elapsed>=35) enter(REST);
            return;
        }
        var foe=getTarget();
        if (!threat(foe) || isInWater() || !hasLineOfSight(foe)) {
            enter(BRAKE);
            return;
        }
        Vec3 delta=foe.position().subtract(position()).multiply(1,0,1);
        float yaw=(float)(Mth.atan2(-delta.x,delta.z)*Mth.RAD_TO_DEG);
        if (mode==FACE) {
            face(Mth.approachDegrees(getYRot(),yaw,8));
            if (elapsed>36) enter(BRAKE);
            else if (onGround() && Math.abs(Mth.wrapDegrees(yaw-getYRot()))<6) {
                playSound(SoundEvents.RAVAGER_ROAR,.7f,.78f);
                enter(BRACE);
            }
            return;
        }
        if (mode==BRACE) {
            face(Mth.approachDegrees(getYRot(),yaw,3));
            if (!onGround() || Math.abs(Mth.wrapDegrees(yaw-getYRot()))>70) enter(BRAKE);
            else if (elapsed>=12) {
                heading=Vec3.directionFromRotation(0,getYRot());
                enter(safeAhead()?CHARGE:BRAKE);
            }
            return;
        }
        // 蓄势结束后锁定方向，侧移可躲开，撞击只结算一次
        face((float)(Mth.atan2(-heading.x,heading.z)*Mth.RAD_TO_DEG));
        double along=delta.dot(heading);
        double half=foe.getBbWidth()*.5;
        if (along<=0 || elapsed>24 || horizontalCollision || !onGround()) {
            enter(BRAKE);
        } else if (along<=2.08+half && Math.abs(delta.x*heading.z-delta.z*heading.x)<=.82+half
                && foe.getBoundingBox().maxY>getY()+.45 && foe.getY()<getY()+2.15) {
            if (doHurtTarget(foe)) {
                foe.knockback(1.18,-heading.x,-heading.z);
                playSound(SoundEvents.RAVAGER_ATTACK,.78f,.8f);
            }
            enter(BRAKE);
        } else if (!safeAhead()) enter(BRAKE);
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi() || stance()==REST || isInWater()) {
            super.travel(input);
            return;
        }
        var v=getDeltaMovement();
        double speed=stance()==CHARGE?Math.min(.54,.19+.055*elapsed):0;
        setDeltaMovement(heading.x*speed,v.y,heading.z*speed);
        super.travel(Vec3.ZERO);
    }
}
