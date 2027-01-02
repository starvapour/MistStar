package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.*;
import net.minecraft.world.food.Foods;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

/** Wild marine bird, chapters 662–669. No sentient avatar behaviour. */
final class SeaCrow extends FlyingMob {
    static final String ID="sea_crow",DROP=ID+"_dark_feather",RAW=ID+"_raw_meat",COOKED="cooked_"+ID;
    static DeferredHolder<EntityType<?>, EntityType<SeaCrow>> TYPE;
    static final int FLIGHT=0,JET=1,ROOST=2;
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(SeaCrow.class,EntityDataSerializers.INT);
    private int fuel=3,rest,thrust,fear,refill,fishDelay;
    private Vec3 course=new Vec3(0,0,1);
    private Roost home;
    final FishSnatch snatch = new FishSnatch();
    private Baitfish prey;
    static void register() {
        TYPE=Wildlife.animal(ID,SeaCrow::new,.925f,.5625f,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,6).add(Attributes.MOVEMENT_SPEED,.25));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
        Wildlife.item(RAW,()->new Item(new Item.Properties().food(Foods.CHICKEN)));
        Wildlife.item(COOKED,()->new Item(new Item.Properties().food(Foods.COOKED_CHICKEN)));
    }
    SeaCrow(EntityType<? extends SeaCrow> type,Level w) {
        super(type,w);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE,FLIGHT);
    }
    int mode() { return entityData.get(MODE); }
    void preview(int form) { if (!isAddedToLevel()) entityData.set(MODE,form); }
    int fuel() { return fuel; }
    @Override public void addAdditionalSaveData(CompoundTag n) {
        super.addAdditionalSaveData(n);
        n.putInt("SeaCrowFuel",fuel);
        n.putInt("SeaCrowRest",rest);
    }
    @Override public void readAdditionalSaveData(CompoundTag n) {
        super.readAdditionalSaveData(n);
        if (n.contains("SeaCrowFuel")) fuel=Math.clamp(n.getInt("SeaCrowFuel"),0,3);
        rest=Math.clamp(n.getInt("SeaCrowRest"),0,200);
    }
    @Override public int getMaxSpawnClusterSize() { return 3; }
    static boolean habitat(EntityType<SeaCrow> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r) {
        if (!w.hasChunkAt(p)) return false;
        var box=type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        if (!w.noCollision(box) || w.containsAnyLiquid(box)) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        return p.getY()>=w.getSeaLevel() && p.getY()<=w.getSeaLevel()+16 && w.canSeeSky(p)
                && PelagicWindDancer.ocean(w,p) && PelagicWindDancer.surface(w,p)
                && w.getEntitiesOfClass(SeaCrow.class,new AABB(p).inflate(40),Entity::isAlive).size()<6;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        return reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION
                || w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,reason,blockPosition(),random);
    }
    private boolean clear(Vec3 v) {
        var area=getBoundingBox().expandTowards(v);
        return level().hasChunksAt(BlockPos.containing(area.minX,area.minY,area.minZ),BlockPos.containing(area.maxX,area.maxY,area.maxZ))
                && level().noCollision(this,area) && (isInWater() || !level().containsAnyLiquid(area));
    }
    private void moveBird(Vec3 step) {
        if (!clear(step)) {
            thrust=0;
            course=course.yRot(1.7f);
            step=new Vec3(0,.16,0);
            if (!clear(step)) return;
        }
        if (step.horizontalDistanceSqr()>.0001) {
            setYRot((float)Math.toDegrees(Math.atan2(-step.x,step.z)));
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
        }
        move(MoverType.SELF,step);
    }
    boolean burst(Vec3 dir) {
        if (fuel<=0 || rest!=0 || dir.horizontalDistanceSqr()<.001) return false;
        Vec3 aim=dir.multiply(1,0,1).normalize().add(0,.09,0);
        if (!clear(aim.scale(3))) return false;
        course=aim;
        fuel--;
        thrust=10;
        rest=180;
        return true;
    }
    void avoid(Vec3 source) {
        fear=80;
        prey=null;
        course=position().subtract(source).multiply(1,0,1).normalize();
        if (course.horizontalDistanceSqr()<.001) course=new Vec3(1,0,0);
        burst(course);
    }
    @Override public boolean hurt(DamageSource damage,float amount) {
        if (!super.hurt(damage,amount)) return false;
        if (isAlive() && !level().isClientSide) avoid(damage.getSourcePosition()==null?position().subtract(course):damage.getSourcePosition());
        return true;
    }
    boolean refuel(Roost island) {
        if (fuel>=3 || !island.isAlive() || island.level()!=level() || position().distanceToSqr(island.deck())>.36) {
            refill=0;
            return false;
        }
        if (++refill<30) return false;
        fuel=3;
        refill=0;
        return true;
    }
    private boolean returnHome(ServerLevel w) {
        if (home!=null && (!home.isAlive() || home.level()!=w || distanceToSqr(home)>80*80)) { home=null; refill=0; }
        if (home==null && (tickCount+getId())%30==0) {
            double best=64*64;
            for (var island:w.getEntitiesOfClass(Roost.class,getBoundingBox().inflate(64,24,64),Entity::isAlive)) {
                double d=distanceToSqr(island);
                if (d<best && hasLineOfSight(island)) { home=island; best=d; }
            }
        }
        if (home==null) return false;
        Vec3 delta=home.deck().add(0,Roost.PAD,0).subtract(position());
        if (delta.lengthSqr()<.20) {
            entityData.set(MODE,ROOST);
            moveBird(delta.scale(.55));
            home.supply(this);
            if (fuel>=3) home=null;
        } else {
            refill=0;
            if (delta.horizontalDistance()>2) delta=delta.add(0,6,0);
            moveBird(delta.normalize().scale(Math.min(.52,delta.length())));
        }
        return true;
    }
    static boolean edible(Baitfish fish) {
        return fish.isAlive() && fish.isInWater() && !fish.hasCustomName() && !fish.fromBucket()
                && !fish.level().isWaterAt(fish.blockPosition().above());
    }
    private boolean hunt(ServerLevel w) {
        if (prey!=null && (!edible(prey) || prey.level()!=w || distanceToSqr(prey)>225 || !hasLineOfSight(prey))) prey=null;
        if (prey==null && fishDelay==0 && (tickCount+getId())%45==0)
            for (var fish:w.getEntitiesOfClass(Baitfish.class,getBoundingBox().inflate(10),SeaCrow::edible))
                if (hasLineOfSight(fish)) { prey=fish; break; }
        if (prey==null) return false;
        var goal=new Vec3(prey.getX(),prey.blockPosition().getY()+1.03,prey.getZ());
        if (position().distanceToSqr(goal)<.25) {
            prey.discard();
            prey=null;
            heal(2);
            fishDelay=1200;
        } else moveBird(goal.subtract(position()).normalize().scale(.27));
        return true;
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        setDeltaMovement(Vec3.ZERO);
        if (!isEffectiveAi()) return;
        var w=(ServerLevel)level();
        if (rest>0) rest--;
        if (fishDelay>0) fishDelay--;
        if (fear>0) fear--;
        if (fear==0 && (getId()+tickCount)%15==0)
            for (var boat:w.getEntitiesOfClass(Boat.class,getBoundingBox().inflate(8,6,8),Entity::isAlive))
                if (hasLineOfSight(boat)) { avoid(boat.position()); break; }
        entityData.set(MODE,thrust>0?JET:FLIGHT);
        if (fear>0 || thrust>0 || isInWater()) refill=0;
        Vec3 dive=snatch.approach(this);
        if (dive!=null) {
            prey=null;
            moveBird(dive);
            return;
        }
        if (thrust>0) { thrust--; moveBird(course.scale(1.12)); return; }
        if (isInWater()) { moveBird(new Vec3(0,.3,0)); return; }
        if (fear>0) { moveBird(course.multiply(.35,0,.35).add(0,.06,0)); return; }
        if (fuel<3 && returnHome(w)) return;
        if (!w.isDay()) {
            prey=null;
            var p=blockPosition();
            if (w.getBlockState(p.below()).isFaceSturdy(w,p.below(),net.minecraft.core.Direction.UP)
                    && getY()-p.getY()<.08) { entityData.set(MODE,ROOST); return; }
            int floor=w.getHeight(Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ());
            if (!w.isWaterAt(p.atY(floor-1)) && floor<=getY()) {
                moveBird(new Vec3(0,Math.max(-.16,floor-getY()),0));
                return;
            }
        } else if (hunt(w)) return;
        if ((tickCount+getId())%90==0) {
            course=course.multiply(1,0,1).normalize().yRot((random.nextFloat()-.5f)*1.8f);
            if (fuel>1 && w.isDay() && random.nextInt(7)==0 && burst(course)) return;
        }
        if ((tickCount+getId())%12==0 && PelagicWindDancer.ocean(w,blockPosition())
                && !PelagicWindDancer.ocean(w,BlockPos.containing(position().add(course.scale(6)))))
            course=course.yRot(2.65f);
        double h=w.getSeaLevel()+(w.isDay()?6:2)+Math.sin((tickCount+getId())*.038);
        moveBird(course.multiply(w.isDay()?.29:.13,0,w.isDay()?.29:.13).add(0,Math.clamp((h-getY())*.1,-.17,.17),0));
    }
}
