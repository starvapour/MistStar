package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.navigation.*;
import net.minecraft.world.level.pathfinder.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.joml.Vector3f;

final class Waveblade extends PathfinderMob {
    static final String ID="waveblade_insect",DROP="woolly_mantid_pile_observation";
    static final float WIDTH=2.85f, HEIGHT=1.87f;
    static DeferredHolder<EntityType<?>, EntityType<Waveblade>> TYPE;
    private static final ResourceLocation NORTH=ResourceLocation.parse("miststar:snow_grove");
    private static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(Waveblade.class,EntityDataSerializers.BYTE);
    static final byte REST=0,CROSS=1,STRIKE=2,LAST=3;
    private static final DustParticleOptions EDGE=new DustParticleOptions(new Vector3f(.43f,.74f,1),.55f);
    private int wait,scan,hunger,timer;
    private Vec3 locked;
    private float cross,oldCross,slash,oldSlash;
    static void register() {
        TYPE=Wildlife.animal(ID,Waveblade::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,78).add(Attributes.ATTACK_DAMAGE,17).add(Attributes.ARMOR,10)
                .add(Attributes.MOVEMENT_SPEED,.265).add(Attributes.STEP_HEIGHT,1)
                .add(Attributes.FOLLOW_RANGE,20).add(Attributes.KNOCKBACK_RESISTANCE,.72));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    Waveblade(EntityType<? extends Waveblade> t,Level w) { super(t,w); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE,REST);
    }
    // 三格宽的寻路节点记录占地西北角，目标坐标给的是中心
    @Override protected PathNavigation createNavigation(Level level) {
        return new NarrowNavigation(this,level) {
            @Override protected PathFinder createPathFinder(int budget) {
                nodeEvaluator=new WalkNodeEvaluator() {
                    @Override public Target getTarget(double x,double y,double z) {
                        int offset=(entityWidth-1)/2;
                        return super.getTarget(x-offset,y,z-offset);
                    }
                    @Override public Node getStart() {
                        Node fallback=super.getStart();
                        int offset=(entityWidth-1)/2;
                        BlockPos corner=new BlockPos(mob.getBlockX()-offset,fallback.y,mob.getBlockZ()-offset);
                        return canStartAt(corner)?getStartNode(corner):fallback;
                    }
                };
                nodeEvaluator.setCanPassDoors(true);
                return new PathFinder(nodeEvaluator,budget);
            }
        };
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(4,new WaterAvoidingRandomStrollGoal(this,.52,100) {
            @Override public boolean canUse() { return getNavigation().isDone() && getTarget()==null && stance()==REST && super.canUse(); }
            @Override public boolean canContinueToUse() { return getTarget()==null && stance()==REST && super.canContinueToUse(); }
        });
    }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    byte stance() { return entityData.get(MODE); }
    private void pose(byte mode,int ticks) { entityData.set(MODE,mode);timer=ticks; }
    float cross(float t) { return Mth.lerp(t,oldCross,cross); }
    float slash(float t) { return Mth.lerp(t,oldSlash,slash); }
    @Override public void tick() {
        super.tick();
        oldCross=cross;oldSlash=slash;
        cross=Mth.approach(cross,stance()==CROSS || stance()==LAST?1:0,.19f);
        slash=Mth.approach(slash,stance()==STRIKE?1:0,.31f);
    }
    @Override public void addAdditionalSaveData(CompoundTag n) {
        super.addAdditionalSaveData(n);
        n.putInt("Sated",hunger);
        if (stance()==LAST && locked!=null) {
            n.putInt("LastCut",timer);
            n.putDouble("AimX",locked.x);n.putDouble("AimY",locked.y);n.putDouble("AimZ",locked.z);
        }
    }
    @Override public void readAdditionalSaveData(CompoundTag n) {
        super.readAdditionalSaveData(n);
        hunger=Math.clamp(n.getInt("Sated"),0,2400);
        if (n.contains("LastCut")) {
            locked=new Vec3(n.getDouble("AimX"),n.getDouble("AimY"),n.getDouble("AimZ"));
            pose(LAST,Math.clamp(n.getInt("LastCut"),1,24));
        }
    }
    static boolean habitat(EntityType<Waveblade> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r) {
        if (!w.hasChunksAt(p.offset(-1,-1,-1),p.offset(1,1,1))) return false;
        var floor=w.getBlockState(p.below());
        if (floor.getCollisionShape(w,p.below()).isEmpty()) return false;
        var box=type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        if (!w.noCollision(box) || w.containsAnyLiquid(box)) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        return w.getBiome(p).is(NORTH) && w.canSeeSky(p.above()) &&
                (floor.is(BlockTags.ICE) || floor.is(BlockTags.DIRT) || floor.is(Blocks.SNOW_BLOCK) || floor.is(Blocks.SNOW))
                && !(w instanceof ServerLevel level && LocalWeather.warm(level,p))
                && w.getEntitiesOfClass(Waveblade.class,new AABB(p).inflate(48),Entity::isAlive).isEmpty();
    }
    private boolean foe(LivingEntity e) {
        return e!=null && e.isAlive() && e!=this && !(e instanceof Waveblade) && e.level()==level()
                && !(e instanceof Player p && (p.isCreative() || level().getDifficulty()==Difficulty.PEACEFUL))
                && !e.isSpectator() && canAttack(e) && !isAlliedTo(e) && distanceToSqr(e)<20*20;
    }
    private boolean prey(SpiralHornDrake d) {
        return !d.hasCustomName() && !d.isLeashed() && !d.isPassenger() && !d.isVehicle() && !d.isPersistenceRequired()
                && foe(d) && hasLineOfSight(d);
    }
    private void face(Vec3 dir) {
        float yaw=(float)Math.toDegrees(Math.atan2(-dir.x,dir.z));
        setYRot(yaw);yHeadRot=yBodyRot=yaw;
    }
    private Vec3 origin() { return position().add(0,.92,0); }
    private void prepare(LivingEntity foe,boolean last) {
        getNavigation().stop();
        locked=foe.getBoundingBox().getCenter().subtract(origin()).normalize();
        face(locked);
        pose(last?LAST:CROSS,last?24:10);
        playSound(SoundEvents.SPIDER_AMBIENT,1,last?1.45f:.68f);
    }
    @Override public boolean hurt(DamageSource src,float n) {
        if (!super.hurt(src,n)) return false;
        if (isEffectiveAi() && isAlive() && stance()!=LAST && src.getEntity() instanceof LivingEntity attacker && foe(attacker)) {
            setTarget(attacker);
            if (getHealth()<=getMaxHealth()*.22f && hasLineOfSight(attacker)) prepare(attacker,true);
        }
        return true;
    }
    private Vec3 limit(Vec3 from,Vec3 end) {
        return level().clip(new ClipContext(from,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getLocation();
    }
    private boolean hits(LivingEntity target,Vec3 from,Vec3 end,double width) {
        var box=target.getBoundingBox().inflate(width);
        return (box.contains(from) || box.clip(from,end).isPresent()) && hasLineOfSight(target);
    }
    void wave(ServerLevel w) {
        Vec3 first=origin();
        Vec3 right=new Vec3(locked.z,0,-locked.x).normalize();
        var targets=w.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(12),this::foe);
        for(int side:new int[]{-1,1}) {
            var from=first.add(right.scale(side*.32));
            var end=limit(from,from.add(locked.scale(11)).add(right.scale(-side*.76)));
            for(int i=1;i<=9;i++) {
                var q=from.lerp(end,i/10.);
                w.sendParticles(EDGE,q.x,q.y,q.z,1,.015,.025,.015,.001);
            }
            for(var e:targets) if (foe(e) && hits(e,from,end,.08)) e.hurt(damageSources().mobAttack(this),18);
        }
        playSound(SoundEvents.PLAYER_ATTACK_SWEEP,1,.76f);
    }
    @Override public void travel(Vec3 input) {
        if (!ShellCombat.travel(this)) super.travel(input);
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (ShellCombat.busy(this)) {
            if (stance()!=REST) pose(REST,0);
            getNavigation().stop();
            return;
        }
        if (hunger>0) hunger--;
        if (wait>0) wait--;
        var enemy=getTarget();
        if (stance()==LAST) {
            getNavigation().stop();
            face(locked);
            setDeltaMovement(0,getDeltaMovement().y,0);
            if (--timer<=0 && isAlive()) {
                wave((ServerLevel)level());
                pose(REST,0);
                kill();
            }
            return;
        }
        if (stance()==STRIKE) {
            if (--timer<=0) {pose(REST,0);wait=22;}
            return;
        }
        if (stance()==CROSS) {
            face(locked);
            if (--timer>0) return;
            pose(STRIKE,5);
            if (foe(enemy) && hits(enemy,origin(),limit(origin(),origin().add(locked.scale(2.88))),.15)) {
                doHurtTarget(enemy);
                if (!enemy.isAlive() && enemy instanceof SpiralHornDrake) {hunger=2400;heal(8);}
            }
            return;
        }
        if (!foe(enemy)) {
            if (enemy!=null) { setTarget(null);getNavigation().stop(); }
            if (hunger>0 || --scan>0) return;
            scan=40+random.nextInt(20);
            for (var d:level().getEntitiesOfClass(SpiralHornDrake.class,getBoundingBox().inflate(13,3,13),this::prey)) {
                if (LocalWeather.warm((ServerLevel)level(),d.blockPosition())) continue;
                setTarget(d);break;
            }
            return;
        }
        if (tickCount%16==0 && (LocalWeather.warm((ServerLevel)level(),blockPosition())
                || LocalWeather.warm((ServerLevel)level(),enemy.blockPosition()))) {
            setTarget(null);getNavigation().stop();return;
        }
        if (wait>0) return;
        double reach=2.65+enemy.getBbWidth()*.5;
        if (distanceToSqr(enemy)<=reach*reach && hasLineOfSight(enemy)) prepare(enemy,false);
        else if (tickCount%10==0) getNavigation().moveTo(enemy,1.18);
    }
}
