package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.entity.PartEntity;

final class GiantCentipede extends PathfinderMob implements Specimen.Animated {
    static final String ID="giant_centipede",DROP=ID+"_green_ichor_sample";
    static final float WIDTH=.9f,LOW=.42f,HIGH=2.72f;
    static final int SEEK=0,RISE=1,STRIKE=2,FEINT=3,HIDE=4,FLEE=5;
    private static final ResourceLocation FOREST=ResourceLocation.parse("miststar:gulong_rainforest");
    private static final ResourceLocation COAST=ResourceLocation.parse("miststar:star_isles");
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(GiantCentipede.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> RAISED=SynchedEntityData.defineId(GiantCentipede.class,EntityDataSerializers.BOOLEAN);
    private final Plate[] plates=new Plate[9];
    private int timer,wounds,quiet,recovery,woundTicks;
    private float lift,oldLift,swim,oldSwim;
    private Vec3 escape;
    GiantCentipede(EntityType<? extends GiantCentipede> type,Level level) {
        super(type,level);
        for(int i=0;i<plates.length;i++) plates[i]=new Plate(this,i*2);
        setId(ENTITY_COUNTER.getAndAdd(plates.length+1)+1);
        setPathfindingMalus(PathType.WATER,0);
    }
    @Override public void setId(int id) {
        super.setId(id);
        if (plates!=null) for(int i=0;i<plates.length;i++) if (plates[i]!=null) plates[i].setId(id+i+1);
    }
    @Override public boolean isMultipartEntity(){return true;}
    @Override public Plate[] getParts(){return plates;}
    static final class Plate extends PartEntity<GiantCentipede> {
        final int index;
        Plate(GiantCentipede owner,int index){super(owner);this.index=index;refreshDimensions();}
        @Override protected void defineSynchedData(SynchedEntityData.Builder b){}
        @Override protected void addAdditionalSaveData(CompoundTag t){}
        @Override protected void readAdditionalSaveData(CompoundTag t){}
        @Override public EntityDimensions getDimensions(Pose p){return EntityDimensions.scalable(.39f,.29f);}
        @Override public boolean isPickable(){return getParent().isAlive();}
        @Override public boolean is(Entity other){return this==other || getParent()==other;}
        @Override public boolean hurt(DamageSource source,float amount){return getParent().strikePlate(source,amount,index);}
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE,SEEK);
        b.define(RAISED,false);
    }
    int mode(){return entityData.get(MODE);}
    float raised(float partial){return Mth.lerp(partial,oldLift,lift);}
    float swimming(float partial){return Mth.lerp(partial,oldSwim,swim);}
    void preview(int form){entityData.set(RAISED,form==1);oldLift=lift=form==1?1:0;oldSwim=swim=form==2?1:0;}
    @Override public void previewTick(int tick){
        int form=(tick/72)%3;
        entityData.set(RAISED,form==1);
        oldLift=lift;lift=Specimen.approach(lift,form==1?1:0,.11f);
        oldSwim=swim;swim=Specimen.approach(swim,form==2?1:0,.11f);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key==RAISED) refreshDimensions();
    }
    @Override public EntityDimensions getDefaultDimensions(Pose pose){
        return entityData.get(RAISED)?EntityDimensions.scalable(WIDTH,HIGH).withEyeHeight(2.25f):super.getDefaultDimensions(pose);
    }
    @Override public AABB getBoundingBoxForCulling(){return getBoundingBox().inflate(2.2,.35,2.2);}
    @Override protected int decreaseAirSupply(int air){return air;}
    @Override public int getMaxSpawnClusterSize(){return 1;}
    @Override protected void registerGoals(){
        goalSelector.addGoal(4,new WaterAvoidingRandomStrollGoal(this,.74,90) {
            @Override public boolean canUse(){return getTarget()==null && mode()==SEEK && super.canUse();}
            @Override public boolean canContinueToUse(){return getTarget()==null && mode()==SEEK && super.canContinueToUse();}
        });
    }
    static boolean room(LevelReader w,Vec3 base,float yaw,boolean rise,Entity self) {
        var d=Vec3.directionFromRotation(0,yaw);
        var box=new AABB(base.x-.45,base.y,base.z-.45,base.x+.45,base.y+(rise?HIGH:LOW),base.z+.45)
                .expandTowards(d.scale(1.47)).expandTowards(d.scale(-1.19));
        var min=BlockPos.containing(box.minX,box.minY,box.minZ);
        var max=BlockPos.containing(box.maxX,box.maxY,box.maxZ);
        return w.hasChunksAt(min,max) && !w.isOutsideBuildHeight(max) && w.getWorldBorder().isWithinBounds(min)
                && w.getWorldBorder().isWithinBounds(max) && w.noCollision(self,box) && (!rise || !w.containsAnyLiquid(box));
    }
    static boolean habitat(EntityType<GiantCentipede> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r) {
        if (!w.hasChunkAt(p) || !w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP) || !w.isEmptyBlock(p)) return false;
        if (reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION) {
            if (w.getDifficulty()==Difficulty.PEACEFUL || !(w.getBiome(p).is(FOREST) || w.getBiome(p).is(COAST))
                    || !w.getEntitiesOfClass(GiantCentipede.class,new AABB(p).inflate(36)).isEmpty()) return false;
        }
        for(var d:Direction.Plane.HORIZONTAL) if(room(w,Vec3.atBottomCenterOf(p),d.toYRot(),false,null)) return true;
        return false;
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {
        if (!super.checkSpawnObstruction(w)) return false;
        for(var d:Direction.Plane.HORIZONTAL) if(room(w,position(),d.toYRot(),false,this)) {
            turn(d.toYRot());yBodyRotO=yBodyRot;
            syncPlates();
            return true;
        }
        return false;
    }
    private void turn(float angle){setYRot(angle);setYHeadRot(angle);setYBodyRot(angle);}
    private void syncPlates(){
        var spine=GiantCentipedeGeometry.centers(tickCount,lift,swim);
        double yaw=Math.toRadians(yBodyRot);
        for(var plate:plates){
            var v=spine.get(plate.index).center();
            double k=GiantCentipedeGeometry.SCALE/16;
            double x=k*(-v.x()*Math.cos(yaw)+v.z()*Math.sin(yaw));
            double z=k*(-v.x()*Math.sin(yaw)-v.z()*Math.cos(yaw));
            double px=plate.getX(),py=plate.getY(),pz=plate.getZ();
            plate.setPos(getX()+x,getY()+Math.max(0,-v.y()*k-.145),getZ()+z);
            plate.xo=px;plate.yo=py;plate.zo=pz;
        }
    }
    private void enter(int state,int ticks) {
        getNavigation().stop();timer=ticks;
        entityData.set(MODE,state);
        if (state==RISE) entityData.set(RAISED,true);
    }
    boolean threaten(){
        if (isInWater() || !room(level(),position(),yBodyRot,true,this)) return false;
        enter(RISE,17);
        playSound(SoundEvents.SPIDER_AMBIENT,1,.56f);
        return true;
    }
    @Override public boolean hurt(DamageSource source,float amount){return strikePlate(source,amount,8);}
    private boolean strikePlate(DamageSource source,float amount,int plate) {
        boolean physical=source.getEntity() instanceof LivingEntity && !source.is(DamageTypeTags.BYPASSES_ARMOR);
        boolean weak=plate==0 || plate>=14;
        if (!super.hurt(source,physical && !weak?amount*.22f:amount)) return false;
        if (level() instanceof ServerLevel w && isAlive() && physical) {
            Vec3 hit=plates[plate/2].getBoundingBox().getCenter();
            if (!weak) {
                w.sendParticles(ParticleTypes.CRIT,hit.x,hit.y,hit.z,3,.11,.06,.11,.015);
                playSound(SoundEvents.SHIELD_BLOCK,.4f,1.4f);
                return true;
            }
            w.sendParticles(ParticleTypes.ITEM_SLIME,hit.x,hit.y,hit.z,10,.09,.07,.09,.11);
            playSound(SoundEvents.FIRE_EXTINGUISH,.48f,1.55f);
            Vec3 from=source.getSourcePosition();
            escape=from==null?getLookAngle():position().subtract(from).multiply(1,0,1).normalize();
            woundTicks=260;
            if (++wounds>=2 || getHealth()<getMaxHealth()*.28) {
                setTarget(null);quiet=380;enter(FLEE,112);
            } else {
                if (source.getEntity() instanceof Player p && huntable(p)) setTarget(p);
                enter(FEINT,32);
            }
        }
        return true;
    }
    boolean huntable(Player p) {
        return p.level()==level() && p.isAlive() && !p.isCreative() && !p.isSpectator() && !isAlliedTo(p)
                && level().getDifficulty()!=Difficulty.PEACEFUL && canAttack(p) && distanceToSqr(p)<400;
    }
    private void retreat(boolean permanent) {
        if (escape==null) escape=Vec3.directionFromRotation(0,getYRot());
        if (isInWater()) {
            setDeltaMovement(escape.scale(permanent?.34:.17).add(0,-.15,0));
        } else if (timer%8==0) {
            var water=BlockPos.findClosestMatch(blockPosition(),6,3,q->level().hasChunkAt(q) && level().isWaterAt(q));
            Vec3 dest=water.map(Vec3::atCenterOf).orElseGet(()->position().add(escape.scale(6)));
            getNavigation().moveTo(dest.x,dest.y,dest.z,1.38);
        }
        if (--timer<=0) enter(permanent?SEEK:HIDE,permanent?0:65);
    }
    private void act(ServerLevel w) {
        if (woundTicks>0 && --woundTicks==0) wounds=0;
        if (quiet>0 && --quiet==0) wounds=0;
        if (recovery>0) recovery--;
        if (mode()==FLEE || mode()==FEINT) {retreat(mode()==FLEE);return;}
        if (mode()==HIDE) {
            if (isInWater()) setDeltaMovement(Vec3.ZERO);
            if (--timer>0 && (getTarget()==null || distanceToSqr(getTarget())>13)) return;
            enter(SEEK,0);
        }
        var target=getTarget();
        if (target!=null && (!(target instanceof Player p) || !huntable(p))) {
            setTarget(null);target=null;enter(SEEK,0);
        }
        if (target==null && quiet==0 && tickCount%14==0) {
            var nearest=w.getNearestPlayer(getX(),getY(),getZ(),13,e->e instanceof Player p && huntable(p) && hasLineOfSight(p));
            if (nearest!=null) setTarget(nearest);
            return;
        }
        if (target==null) return;
        var delta=target.position().subtract(position());
        double dist=delta.length();
        var dir=delta.multiply(1,0,1).normalize();
        if (mode()==RISE) {
            if (!room(w,position(),yBodyRot,true,this)) { enter(SEEK,0);return; }
            if (--timer==0) enter(STRIKE,10);
            return;
        }
        if (mode()==STRIKE) {
            if (timer==9) setDeltaMovement(Vec3.directionFromRotation(0,yBodyRot).scale(.4).add(0,.1,0));
            if (timer<=4 && dist<=2.35 && hasLineOfSight(target) && dir.dot(Vec3.directionFromRotation(0,yBodyRot))>.58) {
                target.hurt(damageSources().mobAttack(this),6);
                enter(SEEK,0);recovery=52;
            } else if (--timer<=0) {enter(SEEK,0);recovery=38;}
            return;
        }
        float angle=(float)Math.toDegrees(Math.atan2(-dir.x,dir.z));
        if (isInWater()) {
            turn(angle);setDeltaMovement(delta.normalize().scale(.29));
            if (dist<1.7 && recovery==0 && hasLineOfSight(target)) {
                target.hurt(damageSources().mobAttack(this),4);recovery=43;
            }
        } else if (dist<3.8 && recovery==0 && hasLineOfSight(target)) {
            turn(angle);
            if (!threaten()) {
                if (dist<1.7) { target.hurt(damageSources().mobAttack(this),4);recovery=46; }
                else getNavigation().moveTo(target,1.1);
            }
        } else if (tickCount%6==0) getNavigation().moveTo(target,1.14);
    }
    @Override public void move(MoverType type,Vec3 delta) {
        if (type==MoverType.SELF && level() instanceof ServerLevel w && delta.horizontalDistanceSqr()>.0001
                && !room(w,position().add(delta.x,0,delta.z),yBodyRot,entityData.get(RAISED),this)
                && (w.noCollision(this,getBoundingBox().move(delta.x,0,delta.z))
                     || !room(w,position().add(delta.x,1,delta.z),yBodyRot,entityData.get(RAISED),this))) {
            getNavigation().stop();
            delta=new Vec3(0,delta.y,0);
        }
        super.move(type,delta);
    }
    @Override public void aiStep() {
        super.aiStep();
        if (!isAlive()) return;
        if (level() instanceof ServerLevel w && !isNoAi()) act(w);
        oldLift=lift;oldSwim=swim;
        lift=Mth.clamp(lift+(mode()==RISE?.1f:-.17f),0,1);
        swim=Mth.clamp(swim+(isInWater()?.16f:-.15f),0,1);
        if (!level().isClientSide && lift==0 && mode()!=RISE) entityData.set(RAISED,false);
        syncPlates();
        if (!level().isClientSide && !isNoAi() && !isInWater() && getDeltaMovement().horizontalDistanceSqr()>.008 && tickCount%12==0)
            playSound(SoundEvents.SPIDER_STEP,.48f,.65f);
    }
    @Override public void addAdditionalSaveData(CompoundTag t){
        super.addAdditionalSaveData(t);t.putInt("Retreat",quiet);t.putInt("JointWounds",wounds);t.putInt("WoundTicks",woundTicks);
    }
    @Override public void readAdditionalSaveData(CompoundTag t){
        super.readAdditionalSaveData(t);quiet=Mth.clamp(t.getInt("Retreat"),0,380);wounds=Mth.clamp(t.getInt("JointWounds"),0,2);woundTicks=Mth.clamp(t.getInt("WoundTicks"),0,260);
    }
}
