package cn.miststar;

import java.util.List;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.navigation.*;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class JointclawMonkey extends PathfinderMob {
    static final String ID="jointclaw_monkey", DROP=ID+"_claw_fragment";
    static DeferredHolder<EntityType<?>, EntityType<JointclawMonkey>> TYPE;
    private static final ResourceLocation FOREST=ResourceLocation.parse("miststar:snow_grove");
    private static final EntityDataAccessor<Byte> CLAWS=SynchedEntityData.defineId(JointclawMonkey.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> CLIMB=SynchedEntityData.defineId(JointclawMonkey.class,EntityDataSerializers.BOOLEAN);
    private int hunt, delay, rest, phase, unseen;
    private BlockPos tree;

    static void register() {
        TYPE=Wildlife.animal(ID,JointclawMonkey::new,.74f,.86f,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,14).add(Attributes.ATTACK_DAMAGE,4)
                .add(Attributes.MOVEMENT_SPEED,.29).add(Attributes.STEP_HEIGHT,1));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    JointclawMonkey(EntityType<? extends JointclawMonkey> type,Level w) { super(type,w); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(CLAWS,(byte)0);
        b.define(CLIMB,false);
    }
    @Override protected PathNavigation createNavigation(Level w) { return new WallClimberNavigation(this,w); }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(3,new WaterAvoidingRandomStrollGoal(this,.75,70) {
            @Override public boolean canUse() { return getTarget()==null && rest==0 && super.canUse(); }
            @Override public boolean canContinueToUse() { return getTarget()==null && rest==0 && super.canContinueToUse(); }
        });
        goalSelector.addGoal(4,new RandomLookAroundGoal(this));
    }
    @Override public int getMaxSpawnClusterSize() { return 3; }
    @Override public boolean onClimbable() { return entityData.get(CLIMB); }
    @Override public boolean causeFallDamage(float distance,float multiplier,DamageSource source) {
        return super.causeFallDamage(Math.max(0,distance-5),multiplier,source);
    }
    int claws() { return entityData.get(CLAWS); }
    boolean wary() { return rest>0; }
    private void stage(int n) { entityData.set(CLAWS,(byte)n); phase=0; }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("WaryTicks",rest);
        if (tree!=null) tag.putLong("ThawGrove",tree.asLong());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        rest=Math.clamp(tag.getInt("WaryTicks"),0,200);
        tree=tag.contains("ThawGrove")?BlockPos.of(tag.getLong("ThawGrove")):null;
    }

    private static boolean branch(LevelReader w,BlockPos p) {
        return w.hasChunkAt(p) && w.getBlockState(p).is(Shore.block(ThawTree.ID));
    }
    private static BlockPos nearbyTree(LevelReader w,BlockPos p) {
        if (w instanceof ServerLevel level) {
            // 中心格已有树干时省去区段检查。
            if (branch(w,p)) return p.immutable();
            return AiSearch.nearest(level,p,5,1,Shore.block(ThawTree.ID));
        }
        for (var q:BlockPos.withinManhattan(p,5,1,5)) if (branch(w,q)) return q.immutable();
        return null;
    }
    static boolean habitat(EntityType<JointclawMonkey> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r) {
        if (!w.hasChunkAt(p)) return false;
        var below=w.getBlockState(p.below());
        var box=type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        if (below.getCollisionShape(w,p.below()).isEmpty() || w.containsAnyLiquid(box) || !w.noCollision(box)) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        if (!w.getBiome(p).is(FOREST) || !(below.is(BlockTags.DIRT) || below.is(Blocks.SNOW_BLOCK)
                || below.is(Blocks.SNOW) || branch(w,p.below()))) return false;
        return nearbyTree(w,p)!=null && w.getEntitiesOfClass(JointclawMonkey.class,new AABB(p).inflate(24),Entity::isAlive).size()<6;
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor w,DifficultyInstance diff,MobSpawnType reason,SpawnGroupData group) {
        var result=super.finalizeSpawn(w,diff,reason,group);
        tree=nearbyTree(w,blockPosition());
        return result;
    }
    private List<JointclawMonkey> peers() {
        return level().getEntitiesOfClass(JointclawMonkey.class,getBoundingBox().inflate(9),m->m!=this && m.isAlive());
    }
    boolean visiblePrey(LivingEntity e) {
        if (e==null || !e.isAlive() || e.level()!=level() || e.isSpectator() || isAlliedTo(e)
                || e instanceof JointclawMonkey || e instanceof SnowRabbit || e.isInWater()) return false;
        if (e instanceof Player player && (player.isCreative() || level().getDifficulty()==Difficulty.PEACEFUL || !MiststarAggro.allows(this,player))) return false;
        return distanceToSqr(e)<=196 && hasLineOfSight(e);
    }
    private void join(LivingEntity foe,int delay) {
        if (rest>0 || getTarget()!=null || !visiblePrey(foe)) return;
        getNavigation().stop();
        setTarget(foe);
        hunt=180;
        this.delay=delay;
        unseen=0;
    }
    void alert(LivingEntity foe) {
        if (rest>0 || !visiblePrey(foe)) return;
        join(foe,0);
        for (var peer:peers()) peer.join(foe,10+peer.random.nextInt(13));
    }
    private void withdraw(Vec3 from,int ticks) {
        stage(0);
        setTarget(null);
        getNavigation().stop();
        rest=ticks;
        if (from!=null && !isInWater()) {
            var away=DefaultRandomPos.getPosAway(this,6,3,from);
            if (away!=null) getNavigation().moveTo(away.x,away.y,away.z,1.13);
        }
    }
    @Override public boolean hurt(DamageSource source,float damage) {
        if (!super.hurt(source,damage)) return false;
        if (isAlive() && isEffectiveAi() && source.getEntity() instanceof LivingEntity e) alert(e);
        return true;
    }
    @Override public void die(DamageSource source) {
        if (!level().isClientSide && !dead) {
            var troop=peers();
            if (troop.stream().noneMatch(m->m.getId()<getId()))
                for (var m:troop) m.withdraw(position(),120);
        }
        super.die(source);
    }
    private boolean touchesTree() {
        if (!horizontalCollision) return false;
        for (var d:Direction.Plane.HORIZONTAL) {
            var p=BlockPos.containing(position().relative(d,.47));
            if (branch(level(),p) || branch(level(),p.above())) return true;
        }
        return false;
    }
    private void idle() {
        if (tickCount%15==0 && !isInWater()) {
            var player=level().getNearestPlayer(getX(),getY(),getZ(),9,true);
            if (player!=null) alert(player);
        }
        if (getTarget()!=null || !getNavigation().isDone() || tickCount%90!=0 || !onGround()) return;
        if (tree==null || !branch(level(),tree) || !tree.closerToCenterThan(position(),9)) tree=nearbyTree(level(),blockPosition());
        if (tree==null) return;
        var perch=tree;
        for (int i=0;i<6 && branch(level(),perch.above());i++) perch=perch.above();
        if (perch.getY()>getBlockY()) getNavigation().moveTo(perch.getX()+.5,perch.getY()+1,perch.getZ()+.5,.84);
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        entityData.set(CLIMB,claws()!=3 && touchesTree());
        if (rest>0) { rest--; return; }
        if (getTarget()==null) {
            if (claws()!=0) stage(0);
            idle();
            return;
        }
        var foe=getTarget();
        if (isInWater()) {
            for (var peer:peers()) if (peer.getTarget()==foe) peer.withdraw(position(),110);
            withdraw(null,110);
            return;
        }
        if (--hunt<=0 || foe.isInWater() || !foe.isAlive() || distanceToSqr(foe)>196) { withdraw(null,60); return; }
        if (!visiblePrey(foe)) {
            stage(0);
            getNavigation().stop();
            if (++unseen>=12) withdraw(null,60);
            return;
        }
        unseen=0;
        getLookControl().setLookAt(foe,35,35);
        var delta=foe.position().subtract(position());
        if (claws()==0) {
            if (delay>0) delay--;
            if (delay==0 && delta.horizontalDistanceSqr()<10 && delta.y<1.4 && (onGround() || onClimbable() || delta.y<-.5)) {
                getNavigation().stop();
                stage(1);
                playSound(SoundEvents.SHEEP_SHEAR,.48f,1.4f);
            } else if (hunt%8==0) {
                double spread=delay>0?(getId()%2==0?1.8:-1.8):0;
                var offset=delta.multiply(1,0,1).normalize();
                getNavigation().moveTo(foe.getX()-offset.z*spread,foe.getY(),foe.getZ()+offset.x*spread,1.12);
            }
            return;
        }
        phase++;
        if (claws()==1 && phase>=4) {
            stage(2);
            playSound(SoundEvents.SHEEP_SHEAR,.45f,1.72f);
        } else if (claws()==2 && phase>=4) {
            var leap=delta.multiply(1,0,1).normalize().scale(Math.min(.43,delta.horizontalDistance()*.18));
            setDeltaMovement(leap.x,delta.y<-.6?-.26:.26,leap.z);
            entityData.set(CLIMB,false);
            stage(3);
        } else if (claws()==3) {
            if (distanceToSqr(foe)<1.65 && Math.abs(delta.y)<1.2) {
                doHurtTarget(foe);
                stage(0);
                delay=32;
            } else if (phase>=12 || horizontalCollision) {
                stage(0);
                delay=28;
            }
        }
    }
}
