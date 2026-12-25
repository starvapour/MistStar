package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;

final class MistjawDrake extends PathfinderMob implements Specimen.Animated {
    static final String ID="mistjaw_drake",CLAW=ID+"_claw";
    static final float WIDTH=1.18f,HEIGHT=1.42f;
    private static final EntityDataAccessor<Boolean> AIM=SynchedEntityData.defineId(MistjawDrake.class,EntityDataSerializers.BOOLEAN);
    private float open,previous;
    private int circling,windup,rest,bite,fear,full,flight;
    private Vec3 bolt,velocity;
    private LivingEntity aggressor;
    final VolleyCombat volley=new VolleyCombat();
    boolean fleeing() { return fear>0; }
    MistjawDrake(EntityType<? extends MistjawDrake> type,Level w) { super(type,w); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(AIM,false);
    }
    void preview(int form) { previous=open=form==1?1:0; }
    @Override public void previewTick(int tick) {
        previous=open;
        open=Specimen.approach(open,(tick/72)%2==1?1:0,.12f);
    }
    float gape(float partial) { return Mth.lerp(partial,previous,open); }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(1.3,.1,1.3); }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(4,new WaterAvoidingRandomStrollGoal(this,.75,90) {
            @Override public boolean canUse() { return getTarget()==null && fear==0 && super.canUse(); }
            @Override public boolean canContinueToUse() { return getTarget()==null && fear==0 && super.canContinueToUse(); }
        });
    }
    static boolean clear(LevelReader w,Vec3 pos,float yaw) {
        var dir=Vec3.directionFromRotation(0,yaw);
        var box=new AABB(pos.x-.59,pos.y,pos.z-.59,pos.x+.59,pos.y+HEIGHT,pos.z+.59)
                .expandTowards(dir.scale(.54)).expandTowards(dir.scale(-1.23));
        var a=BlockPos.containing(box.minX,box.minY,box.minZ);
        var b=BlockPos.containing(box.maxX,box.maxY,box.maxZ);
        return w.hasChunksAt(a,b) && !w.isOutsideBuildHeight(b) && w.getWorldBorder().isWithinBounds(a)
                && w.getWorldBorder().isWithinBounds(b) && w.noCollision(box) && !w.containsAnyLiquid(box);
    }
    static boolean habitat(EntityType<MistjawDrake> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random) {
        if (!w.hasChunkAt(p) || !w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)) return false;
        if ((reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION)
                && (!w.getBiome(p).is(Habitat.NORTH) || !w.canSeeSky(p)
                || !w.getEntitiesOfClass(MistjawDrake.class,new AABB(p).inflate(44),Entity::isAlive).isEmpty())) return false;
        for (var d:Direction.Plane.HORIZONTAL) if (clear(w,Vec3.atBottomCenterOf(p),d.toYRot())) return true;
        return false;
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {
        if (!super.checkSpawnObstruction(w)) return false;
        for (var d:Direction.Plane.HORIZONTAL) if (clear(w,position(),d.toYRot())) {
            setYRot(d.toYRot());setYHeadRot(getYRot());setYBodyRot(getYRot());yBodyRotO=getYRot();
            return true;
        }
        return false;
    }
    static boolean prey(LivingEntity e) {
        return e instanceof Wildlife.Volt v && v.isAlive() && !v.isTamed() && !v.isVehicle() && !v.isLeashed() && !v.hasCustomName() && (!v.isPersistenceRequired() || DayNightEcology.active(v.level()));
    }
    static boolean exposed(Player p,Difficulty difficulty) {
        return difficulty!=Difficulty.PEACEFUL && !p.isCreative() && !p.isSpectator();
    }
    private boolean legal(LivingEntity e) {
        if (e==null || !e.isAlive() || e.level()!=level() || isAlliedTo(e) || !canAttack(e)) return false;
        if (e instanceof Player p) return exposed(p,level().getDifficulty());
        return !(e instanceof MistjawDrake) && (!(e instanceof Wildlife.Volt) || prey(e));
    }
    private void hunt(ServerLevel w) {
        Wildlife.Volt choice=null;
        double score=Double.MAX_VALUE;
        for (var v:w.getEntitiesOfClass(Wildlife.Volt.class,getBoundingBox().inflate(20,5,20),MistjawDrake::prey)) {
            if (!legal(v) || !hasLineOfSight(v)) continue;
            double cost=distanceToSqr(v)+v.getHealth()*2-(v.hasEffect(Conditions.shock())?220:0);
            if (cost<score) { score=cost;choice=v; }
        }
        if (choice!=null) {
            setTarget(choice);
            circling=32;
            getNavigation().stop();
            playSound(SoundEvents.RAVAGER_ROAR,.55f,1.3f);
        }
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (!level().isClientSide && isAlive() && source.getEntity() instanceof LivingEntity foe && legal(foe)) {
            aggressor=foe;
            circling=0;
            if (getHealth()<getMaxHealth()*.28f) {
                fear=70;windup=0;setTarget(null);
            } else {
                setTarget(foe);
                fear=0;
            }
        }
        return true;
    }
    private void drip(ServerLevel w) {
        Vec3 f=Vec3.directionFromRotation(0,yBodyRot);
        double side=(tickCount/28%2==0?.26:-.26);
        var tip=position().add(f.scale(.87)).add(-f.z*side,.18,f.x*side);
        if (!w.hasChunkAt(BlockPos.containing(tip))) return;
        var ground=wall(w,tip,tip.add(0,-.42,0));
        w.sendParticles(ParticleTypes.FALLING_WATER,tip.x,tip.y,tip.z,1,0,0,0,0);
        if (ground.getType()==HitResult.Type.BLOCK) {
            var q=ground.getLocation();
            w.sendParticles(ParticleTypes.SMOKE,q.x,q.y+.02,q.z,1,0,0,0,.007);
        }
    }
    private void smoke(ServerLevel w,Vec3 at) {
        w.sendParticles(ParticleTypes.SMOKE,at.x,at.y,at.z,4,.08,.08,.08,.02);
        playSound(SoundEvents.FIRE_EXTINGUISH,.18f,1.8f);
    }
    private HitResult wall(ServerLevel w,Vec3 from,Vec3 to) {
        return w.clip(new ClipContext(from,to,ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,this));
    }
    void launch(ServerLevel w,LivingEntity target) {
        Vec3 start=position().add(0,1.06,0);
        var delta=target.getBoundingBox().getCenter().subtract(start);
        if (delta.lengthSqr()<.01) return;
        var mouth=start.add(delta.multiply(1,0,1).normalize().scale(1.02));
        if (wall(w,start,mouth).getType()!=HitResult.Type.MISS) return;
        bolt=mouth;
        velocity=target.getBoundingBox().getCenter().subtract(mouth).normalize().scale(.80).add(0,.066,0);
        flight=17;
        playSound(SoundEvents.LLAMA_SPIT,.6f,.75f);
    }
    void advance(ServerLevel w) {
        if (flight<=0) return;
        flight--;
        Vec3 to=bolt.add(velocity);
        if (!w.hasChunkAt(BlockPos.containing(to))) { flight=0;return; }
        HitResult block=wall(w,bolt,to);
        Vec3 end=block.getLocation();
        LivingEntity hit=null;
        double closest=bolt.distanceToSqr(end);
        for (var e:w.getEntitiesOfClass(LivingEntity.class,new AABB(bolt,end).inflate(.15),e->e!=this && e.isAlive() && !e.isSpectator())) {
            var bounds=e.getBoundingBox().inflate(.13);
            var at=bounds.contains(bolt)?bolt:bounds.clip(bolt,end).orElse(null);
            if (at!=null && bolt.distanceToSqr(at)<closest) {
                hit=e;closest=bolt.distanceToSqr(at);end=at;
            }
        }
        w.sendParticles(ParticleTypes.ITEM_SLIME,end.x,end.y,end.z,6,.07,.07,.07,.01);
        if (hit!=null || block.getType()!=HitResult.Type.MISS || flight==0) {
            if (hit!=null && legal(hit)) {
                if (DayNightEcology.active(w)) {
                    if (hit.hurt(damageSources().thrown(this,this),CombatTiers.damage(this))) {
                        FieldEffects.ambush(hit,this,new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,60));
                        if (!hit.isAlive() && hit instanceof Wildlife.Volt) { full=1200; heal(3); }
                    }
                } else if (hit==aggressor || prey(hit) || hit instanceof Player) hit.hurt(damageSources().mobAttack(this),7);
            }
            smoke(w,end);flight=0;
        } else {
            bolt=to;
            velocity=velocity.scale(.988).add(0,-.015,0);
        }
    }
    private void act(ServerLevel w) {
        if (rest>0) rest--;
        if (bite>0) bite--;
        if (full>0) full--;
        if (hasEffect(Conditions.shock())) {windup=0;getNavigation().stop();return;}
        if (fear>0) {
            if (--fear%10==0 && legal(aggressor)) {
                var dest=net.minecraft.world.entity.ai.util.DefaultRandomPos.getPosAway(this,9,3,aggressor.position());
                if (dest!=null) getNavigation().moveTo(dest.x,dest.y,dest.z,1.32);
            }
            return;
        }
        LivingEntity target=getTarget();
        if (target==null) {
            windup=0;aggressor=null;
            if (full==0 && tickCount%20==0) hunt(w);
            return;
        }
        if (DayNightEcology.active(w)) return;
        double d=distanceToSqr(target);
        if (!legal(target) || d>26*26 || (!prey(target) && target!=aggressor)
                || tickCount%30==0 && !hasLineOfSight(target)) {
            windup=0;setTarget(null);getNavigation().stop();aggressor=null;return;
        }
        getLookControl().setLookAt(target,30,30);
        var axis=target.position().subtract(position()).multiply(1,0,1).normalize();
        if (windup>0) {
            getNavigation().stop();
            float yaw=(float)Math.toDegrees(Math.atan2(-axis.x,axis.z));
            setYRot(yaw);setYBodyRot(yaw);setYHeadRot(yaw);
            if (--windup==0 && hasLineOfSight(target)) launch(w,target);
            return;
        }
        if (circling>0) {
            if (--circling%8==0) {
                var to=target.position().subtract(axis.scale(4)).add(-axis.z*2,0,axis.x*2);
                getNavigation().moveTo(to.x,to.y,to.z,1.08);
            }
        } else if (d<=4 && hasLineOfSight(target)) {
            if (bite==0) {
                bite=26;
                target.hurt(damageSources().mobAttack(this),6);
                if (!target.isAlive() && target instanceof Wildlife.Volt) {full=1200;heal(3);}
            }
        } else if (target==aggressor && rest==0 && d>=6.25 && d<110 && hasLineOfSight(target)) {
            windup=13;rest=105;
        } else if (tickCount%6==0) {
            getNavigation().moveTo(target,1.18);
            if (onGround() && d<12 && d>4 && hasLineOfSight(target) && bite==0)
                setDeltaMovement(axis.scale(.37).add(0,.21,0));
        }
    }

    @Override public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("MistjawRest",rest);
        tag.putInt("MistjawFull",full);
    }
    @Override public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        rest=Mth.clamp(tag.getInt("MistjawRest"),0,105);
        full=Mth.clamp(tag.getInt("MistjawFull"),0,1200);
    }
    @Override public void aiStep() {
        super.aiStep();
        if (!isAlive()) return;
        if (level() instanceof ServerLevel w) {
            advance(w);
            if (onGround() && !isInWater() && windup==0 && tickCount%28==0) drip(w);
            if (!isNoAi()) act(w);
            else windup=0;
            entityData.set(AIM,windup>0 || volley.charging() || bite>19);
        }
        previous=open;
        open=Mth.clamp(open+(entityData.get(AIM)?.1f:-.15f),0,1);
    }
}
