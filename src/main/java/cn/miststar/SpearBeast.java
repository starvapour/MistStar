package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;

import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import java.util.Optional;

final class SpearBeast extends PathfinderMob implements Specimen.Animated {
    static final String ID="prismcoat_beast", TUFT=ID+"_observation";
    static final float WIDTH=.934f,HEIGHT=.65f;
    static final int WATCH=0,READY=1,FLY=2,CLAIM=3,RETURN=4;
    private static final ResourceLocation FOREST=ResourceLocation.parse("miststar:gulong_rainforest");
    private static final EntityDataAccessor<Integer> ACTION=SynchedEntityData.defineId(SpearBeast.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<org.joml.Vector3f> TIP=SynchedEntityData.defineId(SpearBeast.class,EntityDataSerializers.VECTOR3);
    private int time,rest,alarm;
    private Mob quarry;
    private Vec3 tip,travel;
    private float lift,oldLift;
    SpearBeast(EntityType<? extends SpearBeast> type,Level level) {super(type,level);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(ACTION,WATCH);
        b.define(TIP,new org.joml.Vector3f());
    }
    int action(){return entityData.get(ACTION);}
    float lifted(float partial){return Mth.lerp(partial,oldLift,lift);}
    Vec3 relativeTip(){var p=entityData.get(TIP);return new Vec3(p.x,p.y,p.z);}
    void preview(int form) {
        oldLift=lift=form==0?0:1;
        entityData.set(ACTION,form==0?WATCH:form==1?READY:FLY);
        entityData.set(TIP,new org.joml.Vector3f(-.37f,.87f,.04f));
    }
    @Override public void previewTick(int tick) {
        int form=(tick/76)%2;
        entityData.set(ACTION,form==0?WATCH:READY);
        entityData.set(TIP,new org.joml.Vector3f(-.37f,.87f,.04f));
        oldLift=lift;lift=Specimen.approach(lift,form==0?0:1,.11f);
    }
    @Override public AABB getBoundingBoxForCulling(){
        return action()>=FLY?getBoundingBox().expandTowards(relativeTip()).inflate(.9):getBoundingBox().inflate(.4);
    }
    @Override public int getMaxSpawnClusterSize(){return 1;}
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(3,new WaterAvoidingRandomStrollGoal(this,.85,80){
            @Override public boolean canUse(){return action()==WATCH && alarm==0 && super.canUse();}
            @Override public boolean canContinueToUse(){return action()==WATCH && alarm==0 && super.canContinueToUse();}
        });
    }
    private static boolean room(LevelReader w,Vec3 p,Direction d) {
        var dir=Vec3.directionFromRotation(0,d.toYRot());
        var b=new AABB(p.x-.467,p.y,p.z-.467,p.x+.467,p.y+HEIGHT,p.z+.467)
                .expandTowards(dir.scale(.26)).expandTowards(dir.scale(-.33));
        var min=BlockPos.containing(b.minX,b.minY,b.minZ);
        var max=BlockPos.containing(b.maxX,b.maxY,b.maxZ);
        return w.hasChunksAt(min,max) && w.getWorldBorder().isWithinBounds(min)
                && w.getWorldBorder().isWithinBounds(max) && w.noCollision(b) && !w.containsAnyLiquid(b);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {
        if (!super.checkSpawnObstruction(w)) return false;
        for (var d:Direction.Plane.HORIZONTAL) if (room(w,position(),d)) {
            setYRot(d.toYRot());setYBodyRot(getYRot());setYHeadRot(getYRot());yBodyRotO=getYRot();
            return true;
        }
        return false;
    }
    static boolean habitat(EntityType<SpearBeast> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos pos,RandomSource random) {
        if (!w.hasChunkAt(pos) || !w.getBlockState(pos.below()).isFaceSturdy(w,pos.below(),Direction.UP)) return false;
        var body=type.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(pos));
        if (!w.noCollision(body) || w.containsAnyLiquid(body)) return false;
        boolean lane=false;
        for (var d:Direction.Plane.HORIZONTAL) if (room(w,Vec3.atBottomCenterOf(pos),d)) {lane=true;break;}
        if (!lane) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        return (w.getBiome(pos).is(FOREST) || w.getBiome(pos).is(DragonVolcano.BIOME))
                && !w.getBlockState(pos.below()).is(net.minecraft.tags.BlockTags.LEAVES)
                && w.getEntitiesOfClass(SpearBeast.class,body.inflate(32),Entity::isAlive).isEmpty();
    }
    static boolean wild(Mob bird) {
        return (bird instanceof BlueSpineDrake || bird instanceof Drifter && bird.getType()==Wildlife.SONGBIRD.get())
                && bird.isAlive() && !bird.isRemoved() && !bird.hasCustomName() && !bird.isPersistenceRequired()
                && !bird.isLeashed() && !bird.isVehicle() && !bird.isPassenger() && !bird.isNoAi()
                && bird.getTeam()==null && !bird.isInvulnerable() && !bird.isInWater() && bird.getTags().isEmpty();
    }
    static boolean falling(Mob bird,int remaining) {
        if (remaining<=0 || !wild(bird)) return false;
        bird.setDeltaMovement(0,Math.max(-.73,bird.getDeltaMovement().y-.09),0);
        bird.fallDistance=0;
        return true;
    }
    private boolean target(Mob bird) {
        return bird!=null && bird.level()==level() && wild(bird) && !isAlliedTo(bird) && distanceToSqr(bird)<=24*24;
    }
    private void stage(int next) { time=0;entityData.set(ACTION,next); }
    void aim(Mob bird) {
        if (!target(bird)) return;
        quarry=bird;stage(READY);
        getNavigation().stop();
    }
    private void search(ServerLevel w) {
        Mob found=null;
        double score=Double.MAX_VALUE;
        for (var bird:w.getEntitiesOfClass(Mob.class,getBoundingBox().inflate(14,19,14),SpearBeast::wild)) {
            if (bird.onGround() || bird.getY()<getY()+1.35 || !target(bird) || !hasLineOfSight(bird)) continue;
            double cost=distanceToSqr(bird)+(bird instanceof BlueSpineDrake?0:440);
            if (cost<score) {score=cost;found=bird;}
        }
        if (found!=null) aim(found);
    }
    private void reset(int delay) {
        quarry=null;tip=null;travel=null;
        getNavigation().stop();rest=delay;stage(WATCH);
        entityData.set(TIP,new org.joml.Vector3f());
    }
    private Vec3 port(){
        double a=Math.toRadians(yBodyRot);
        return position().add(-.19*Math.cos(a),.42,-.19*Math.sin(a));
    }
    private void updateTip() {
        Vec3 q=tip.subtract(position());
        entityData.set(TIP,new org.joml.Vector3f((float)q.x,(float)q.y,(float)q.z));
    }
    private boolean clear(ServerLevel w,Vec3 a,Vec3 b) {
        return w.hasChunkAt(BlockPos.containing(b)) && w.clip(new ClipContext(a,b,ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,this)).getType()==HitResult.Type.MISS;
    }
    private void recover() {
        quarry=null;
        if (tip==null) { reset(120);return; }
        getNavigation().stop();stage(RETURN);
    }
    private void fly(ServerLevel w) {
        if (!target(quarry) || time>22) {recover();return;}
        Vec3 desired=quarry.getBoundingBox().getCenter().subtract(tip);
        // The fin can turn progressively at range, then close the last step without orbiting a small target
        double reach=1.38;
        double distance=desired.length();
        travel=travel.lerp(desired.normalize(),Mth.clamp(reach/Math.max(distance,reach),.48,1)).normalize();
        Vec3 next=distance<=reach ? tip.add(desired) : tip.add(travel.scale(reach));
        if (!clear(w,tip,next)) {recover();return;}
        var box=quarry.getBoundingBox().inflate(.09);
        Optional<Vec3> hit=box.contains(tip)?Optional.of(tip):box.clip(tip,next);
        tip=hit.orElse(next);
        updateTip();
        if (hit.isEmpty()) return;
        if (quarry instanceof BlueSpineDrake drake) drake.quillTicks=100;
        if (quarry instanceof Drifter bird) bird.quillTicks=100;
        stage(CLAIM);
    }
    private void claim() {
        if (!target(quarry) || time>94) {recover();return;}
        tip=quarry.getBoundingBox().getCenter();
        updateTip();
        if (time%6==0) getNavigation().moveTo(quarry,1.15);
        if (!quarry.onGround() || distanceToSqr(quarry)>2.25 || !hasLineOfSight(quarry)) return;
        if (quarry.hurt(damageSources().mobAttack(this),24)) {
            heal(3);rest=1800;
            playSound(SoundEvents.GENERIC_EAT,.42f,1.18f);
        }
        recover();
    }
    private void crawl(ServerLevel w) {
        Vec3 delta=port().subtract(tip);
        if (delta.length()<.095 || time>160) {reset(Math.max(180,rest));return;}
        Vec3 next=tip.add(delta.normalize().scale(.093));
        if (clear(w,tip,next)) tip=next;
        else if (time>18) { reset(Math.max(220,rest));return; }
        updateTip();
    }
    private void guard(ServerLevel w) {
        if (alarm>0) {alarm--;return;}
        if ((tickCount+getId())%8!=0) return;
        var p=w.getNearestPlayer(this,6);
        if (p==null || p.isCreative() || p.isSpectator() || !hasLineOfSight(p)) return;
        if (p.swinging || p.isSprinting() || distanceToSqr(p)<2.25) {
            getLookControl().setLookAt(p,60,35);
            alarm=24;
            if (action()==WATCH) getNavigation().stop();
            if (action()==RETURN && rest>1450 && distanceToSqr(p)<1.69 && !isAlliedTo(p)
                    && w.getDifficulty()!=Difficulty.PEACEFUL) p.hurt(damageSources().mobAttack(this),2);
        }
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (!level().isClientSide && isAlive() && source.getEntity() instanceof LivingEntity foe) {
            if (action()==READY || action()==FLY) recover();
            alarm=48;
            var away=net.minecraft.world.entity.ai.util.DefaultRandomPos.getPosAway(this,8,3,foe.position());
            if (away!=null) getNavigation().moveTo(away.x,away.y,away.z,1.22);
        }
        return true;
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("SpearRest",Math.max(action()==WATCH?0:180,rest));
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        rest=Mth.clamp(tag.getInt("SpearRest"),0,1800);
    }
    @Override public void aiStep() {
        super.aiStep();
        if (!isAlive()) return;
        if (level() instanceof ServerLevel w) {
            if (rest>0) rest--;
            if (isNoAi() || isInWater()) {
                if (action()!=WATCH) reset(Math.max(120,rest));
            } else {
                if (getTarget()==null) guard(w);
                time++;
                switch (action()) {
                    case WATCH -> {if (getTarget()==null && alarm==0 && rest==0 && (tickCount+getId())%24==0) search(w);}
                    case READY -> {
                        if (!target(quarry) || quarry.onGround() || !hasLineOfSight(quarry)) {reset(60);break;}
                        var dir=quarry.getBoundingBox().getCenter().subtract(position());
                        float yaw=(float)Math.toDegrees(Math.atan2(-dir.x,dir.z))-90;
                        setYRot(yaw);setYBodyRot(yaw);setYHeadRot(yaw);
                        if (time>=36) {
                            tip=port();travel=tip.subtract(position()).normalize();
                            updateTip();stage(FLY);
                            playSound(SoundEvents.ARROW_SHOOT,.45f,1.4f);
                        }
                    }
                    case FLY -> fly(w);
                    case CLAIM -> claim();
                    case RETURN -> crawl(w);
                }
            }
        }
        oldLift=lift;
        lift=Mth.clamp(lift+(action()==READY || action()==FLY?.047f:-.077f),0,1);
    }
}
