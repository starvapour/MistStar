package cn.miststar;

import net.minecraft.world.DifficultyInstance;

import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class TwinSawSerpent extends PathfinderMob {
    static final String ID="twin_saw_serpent", DROP=ID+"_dorsal_scute";
    static DeferredHolder<EntityType<?>, EntityType<TwinSawSerpent>> TYPE;
    private static final ResourceLocation GLADE=ResourceLocation.parse("miststar:indigo_glade");
    private static final ResourceLocation RIVER=ResourceLocation.parse("miststar:river");
    private static final EntityDataAccessor<Boolean> SECOND=SynchedEntityData.defineId(TwinSawSerpent.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Byte> STANCE=SynchedEntityData.defineId(TwinSawSerpent.class,EntityDataSerializers.BYTE);
    static final int IDLE=0, WARN=1, POUNCE=2, GRIP=3, DORMANT=4;
    private UUID mate;
    private boolean pending;
    private int incubation, cooldown, retreat, pursuit, warning, lunge, feeding;
    private Player watched;
    private double initial;
    private float bend,previousBend;
    float curve(float partial) { return previousBend+(bend-previousBend)*partial; }
    @Override public void tick() {
        super.tick();
        if (level().isClientSide) {
            previousBend=bend;
            float target=switch (stance()) {
                case WARN -> -1f;
                case GRIP -> .86f;
                case DORMANT -> 1f;
                default -> 0f;
            };
            bend+=Math.clamp(target-bend,-.19f,.19f);
        }
    }
    static void register() {
        TYPE=Wildlife.animal(ID,TwinSawSerpent::new,.48f,.32f,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,12).add(Attributes.ATTACK_DAMAGE,4)
                .add(Attributes.MOVEMENT_SPEED,.28).add(Attributes.STEP_HEIGHT,1));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    TwinSawSerpent(EntityType<? extends TwinSawSerpent> t,Level w) {
        super(t,w);
        setPathfindingMalus(PathType.WATER,0);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(SECOND,false);
        b.define(STANCE,(byte)IDLE);
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(2,new RandomStrollGoal(this,.76,95) {
            @Override public boolean canUse() { return free() && super.canUse(); }
            @Override public boolean canContinueToUse() { return free() && super.canContinueToUse(); }
        });
    }
    private boolean free() { return (!second() || mate==null) && stance()==IDLE && getTarget()==null && !pending; }
    boolean second() { return entityData.get(SECOND); }
    int stance() { return entityData.get(STANCE); }
    private void stance(int s) { entityData.set(STANCE,(byte)s); }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (mate!=null) tag.putUUID("ClutchMate",mate);
        tag.putBoolean("ClutchSecond",second());
        tag.putBoolean("AwaitingTwin",pending);
        tag.putInt("Incubation",incubation);
        tag.putInt("Feeding",feeding);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        mate=tag.hasUUID("ClutchMate")?tag.getUUID("ClutchMate"):null;
        entityData.set(SECOND,tag.getBoolean("ClutchSecond"));
        incubation=Math.clamp(tag.getInt("Incubation"),0,24000);
        feeding=Math.clamp(tag.getInt("Feeding"),0,1200);
        pending=mate==null && incubation==0 && tag.getBoolean("AwaitingTwin");
        stance(incubation>0?DORMANT:IDLE);
    }
    static boolean nearWater(LevelReader w,BlockPos p) {
        for (var q:BlockPos.withinManhattan(p.below(),3,1,3))
            if (w.hasChunkAt(q) && w.getFluidState(q).is(FluidTags.WATER) && w.getBlockState(q).getCollisionShape(w,q).isEmpty()
                    && w.getBlockState(q.above()).getCollisionShape(w,q.above()).isEmpty()) return true;
        return false;
    }
    private static boolean clear(ServerLevelAccessor w,BlockPos p) {
        if (!w.hasChunkAt(p) || !w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)) return false;
        var box=TYPE.get().getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        return !w.containsAnyLiquid(box) && w.noCollision(box) && w.getEntitiesOfClass(LivingEntity.class,box,Entity::isAlive).isEmpty();
    }
    private static BlockPos space(ServerLevelAccessor w,BlockPos p,BlockPos skip) {
        for (var d:Direction.Plane.HORIZONTAL) {
            var q=p.relative(d);
            if (!q.equals(skip) && clear(w,q)) return q;
        }
        return null;
    }
    static boolean habitat(EntityType<TwinSawSerpent> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r) {
        if (!clear(w,p)) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        return (w.getBiome(p).is(GLADE) || w.getBiome(p).is(RIVER)) && w.canSeeSky(p.above()) && nearWater(w,p)
                && space(w,p,null)!=null && w.getEntitiesOfClass(TwinSawSerpent.class,new AABB(p).inflate(24),Entity::isAlive).size()<4;
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor w,DifficultyInstance diff,MobSpawnType reason,SpawnGroupData group) {
        var result=super.finalizeSpawn(w,diff,reason,group);
        pending=mate==null && incubation==0 && (reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION
                || reason==MobSpawnType.SPAWN_EGG || reason==MobSpawnType.COMMAND);
        return result;
    }
    TwinSawSerpent partner() {
        if (mate==null || !(level() instanceof ServerLevel w)) return null;
        return w.getEntity(mate) instanceof TwinSawSerpent m && m.isAlive() && getUUID().equals(m.mate)?m:null;
    }
    private boolean pair(ServerLevel w,BlockPos pos) {
        if (pos==null || mate!=null) return false;
        var sibling=TYPE.get().create(w);
        if (sibling==null) return false;
        sibling.moveTo(Vec3.atBottomCenterOf(pos));
        sibling.entityData.set(SECOND,true);
        sibling.mate=getUUID();
        if (!w.addFreshEntity(sibling)) return false;
        mate=sibling.getUUID();
        pending=false;
        return true;
    }
    private void hatch(ServerLevel w) {
        incubation=200;
        if (!nearWater(w,blockPosition()) || isInWater() || !onGround() || hasCustomName()
                || w.getEntitiesOfClass(TwinSawSerpent.class,getBoundingBox().inflate(20),Entity::isAlive).size()>4) return;
        var a=space(w,blockPosition(),null);
        if (a==null) return;
        var b=space(w,blockPosition(),a);
        if (b==null) return;
        var first=TYPE.get().create(w);
        if (first==null) return;
        first.moveTo(Vec3.atBottomCenterOf(a));
        if (!w.addFreshEntity(first)) return;
        if (!first.pair(w,b)) { first.discard(); return; }
        incubation=0;
        kill();
    }
    @Override public void die(DamageSource source) {
        if (!level().isClientSide && !dead) {
            var m=partner();
            if (m!=null && distanceToSqr(m)<100) {
                m.stopHunt(0);
                m.mate=null;
                m.incubation=24000;
                m.stance(DORMANT);
            }
        }
        super.die(source);
    }
    private boolean eligible(LivingEntity e) {
        if (e==null || !e.isAlive() || e.level()!=level() || isAlliedTo(e) || e instanceof TwinSawSerpent || e.isSpectator()) return false;
        if (e instanceof Player p) return !p.isCreative() && level().getDifficulty()!=Difficulty.PEACEFUL && MiststarAggro.allows(this,p);
        if (e instanceof RiverFish f) return f.striped() && !f.isInWater() && !f.hasCustomName() && !f.fromBucket() && !f.isPersistenceRequired();
        return true;
    }
    private void stopHunt(int ticks) {
        stance(IDLE);
        getNavigation().stop();
        watched=null;
        setTarget(null);
        retreat=ticks;
        lunge=0;
    }
    private void hunt(LivingEntity e) {
        watched=null;
        stance(IDLE);
        setTarget(e);
        pursuit=140;
        getNavigation().stop();
    }
    void engage(LivingEntity e) {
        if (incubation>0 || !eligible(e)) return;
        hunt(e);
        var m=partner();
        if (m!=null && distanceToSqr(m)<36 && m.eligible(e) && m.hasLineOfSight(e)) {
            m.hunt(e);
            if (distanceToSqr(m)<6.25 && m.distanceToSqr(e)>2 && m.distanceToSqr(e)<36 && m.cooldown==0) {
                var v=e.position().subtract(m.position()).multiply(1,0,1).normalize().scale(.58);
                m.setDeltaMovement(v.x,.26,v.z);
                m.hasImpulse=true;
                m.stance(POUNCE);
                m.lunge=10;
            }
        }
    }
    @Override public boolean hurt(DamageSource source,float damage) {
        if (!super.hurt(source,damage)) return false;
        if (isAlive() && isEffectiveAi() && source.getEntity() instanceof LivingEntity e) engage(e);
        return true;
    }
    private void strike(LivingEntity e) {
        if (!eligible(e) || distanceToSqr(e)>100 || --pursuit<=0) { stopHunt(120); return; }
        getLookControl().setLookAt(e,50,50);
        if (lunge>0 && --lunge==0) stance(IDLE);
        if (stance()==GRIP && cooldown<17) stance(IDLE);
        if (distanceToSqr(e)<1.35 && hasLineOfSight(e)) {
            getNavigation().stop();
            if (cooldown==0) {
                stance(GRIP);
                cooldown=28;
                lunge=0;
                if (doHurtTarget(e)) {
                    if (e.isAlive()) FieldEffects.ambush(e,this,new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,25,1));
                    if (e instanceof RiverFish) {
                        feeding=1200;
                        var m=partner();
                        if (m!=null && m.getTarget()==e) m.feeding=1200;
                    }
                }
            }
        } else if (tickCount%6==0 && lunge==0) getNavigation().moveTo(e,1.22);
    }
    void notice(Player p) {
        if (!eligible(p) || !hasLineOfSight(p) || stance()!=IDLE || getTarget()!=null || retreat>0 || distanceToSqr(p)>25) return;
        watched=p;
        initial=distanceTo(p);
        warning=65;
        stance(WARN);
        getNavigation().stop();
        playSound(SoundEvents.CAT_HISS,.43f,1.47f);
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        var w=(ServerLevel)level();
        if (incubation>0) {
            getNavigation().stop();
            if (--incubation==0) hatch(w);
            return;
        }
        if (pending && (tickCount<=1 || tickCount%40==0)) pair(w,space(w,blockPosition(),null));
        if (cooldown>0) cooldown--;
        if (feeding>0) feeding--;
        if (retreat>0) retreat--;
        if (getTarget()!=null) { strike(getTarget()); return; }
        if (watched!=null) {
            if (!eligible(watched) || !hasLineOfSight(watched) || distanceToSqr(watched)>49 || --warning<=0) {
                stopHunt(180);
                return;
            }
            getLookControl().setLookAt(watched,70,70);
            if (Math.abs(distanceTo(watched)-initial)>.53) engage(watched);
            return;
        }
        if (tickCount%12!=0) return;
        var m=partner();
        if (retreat==0 && feeding==0) {
            for (var f:w.getEntitiesOfClass(RiverFish.class,getBoundingBox().inflate(5,1,5),this::eligible))
                if (hasLineOfSight(f)) { engage(f); return; }
        }
        if (retreat==0 && (!second() || m==null || distanceToSqr(m)>16)) {
            var p=w.getNearestPlayer(getX(),getY(),getZ(),5,true);
            if (p!=null) notice(p);
        }
        if (getTarget()==null && watched==null && second() && m!=null && distanceToSqr(m)>1.56 && distanceToSqr(m)<625)
            getNavigation().moveTo(m,1.15);
    }
}
