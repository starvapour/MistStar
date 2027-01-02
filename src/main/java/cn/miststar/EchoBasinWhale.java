package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class EchoBasinWhale extends WaterAnimal {
    static final String ID="echo_basin_whale", DROP=ID+"_resonant_membrane";
    static DeferredHolder<EntityType<?>, EntityType<EchoBasinWhale>> TYPE;
    private static final ResourceLocation SEA=ResourceLocation.parse("miststar:polar_sea");
    private Vec3 course=Vec3.ZERO;
    private int flee,rest,calling,growth;
    private static final EntityDataAccessor<Boolean> CALF=SynchedEntityData.defineId(EchoBasinWhale.class,EntityDataSerializers.BOOLEAN);
    private boolean bringCalf;
    private EchoBasinWhale escort;

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(CALF,false);
    }
    @Override public boolean isBaby() { return entityData.get(CALF); }
    void setGrowth(int ticks) {
        growth=ticks;
        if (isBaby()==(ticks>0)) return;
        entityData.set(CALF,ticks>0);
        getAttribute(Attributes.SCALE).setBaseValue(ticks>0?.5:1);
        refreshDimensions();
        if (ticks==0) escort=null;
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor world,DifficultyInstance difficulty,MobSpawnType reason,SpawnGroupData group) {
        var result=super.finalizeSpawn(world,difficulty,reason,group);
        bringCalf=reason==MobSpawnType.COMMAND || reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION;
        return result;
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("CalfTicks",growth);
        tag.putBoolean("BringCalf",bringCalf);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setGrowth(tag.getInt("CalfTicks"));
        bringCalf=tag.getBoolean("BringCalf");
    }
    private static boolean room(ServerLevel world,EchoBasinWhale whale,AABB box) {
        for (var p:BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY,box.minZ),
                BlockPos.containing(Math.nextDown(box.maxX),Math.nextDown(box.maxY),Math.nextDown(box.maxZ))))
            if (!world.hasChunkAt(p) || !world.isWaterAt(p)) return false;
        return world.noCollision(whale,box) && world.getEntitiesOfClass(EchoBasinWhale.class,box,e->e!=whale && e.isAlive()).isEmpty();
    }
    private void accompany(ServerLevel w) {
        bringCalf=false;
        if (isBaby() || w.getEntitiesOfClass(EchoBasinWhale.class,getBoundingBox().inflate(56),Entity::isAlive).size()>=2) return;
        var calf=TYPE.get().create(w);
        calf.setGrowth(72000);
        for (var side:Direction.Plane.HORIZONTAL) {
            var pos=blockPosition().relative(side,5).above();
            calf.moveTo(Vec3.atBottomCenterOf(pos));
            if (!room(w,calf,calf.getBoundingBox())) continue;
            calf.escort=this;
            calf.setYRot(getYRot());
            w.addFreshEntity(calf);
            return;
        }
    }
    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel w) || !isAlive()) return;
        if (bringCalf && isInWater()) accompany(w);
        if (growth<=0) return;
        // 留够成体净空后才切换形态，卸载期间不累加生长时间
        if (growth==1 && !room(w,this,getType().getDimensions().makeBoundingBox(position()))) return;
        setGrowth(growth-1);
    }
    private boolean follow(ServerLevel w) {
        if (escort!=null && (!escort.isAlive() || escort.level()!=w || distanceToSqr(escort)>32*32)) escort=null;
        if (escort==null && tickCount%20==1)
            escort=w.getNearestEntity(w.getEntitiesOfClass(EchoBasinWhale.class,getBoundingBox().inflate(24),e->!e.isBaby() && e.isAlive()),
                    net.minecraft.world.entity.ai.targeting.TargetingConditions.forNonCombat().range(24),this,getX(),getY(),getZ());
        if (escort==null) return false;
        var forward=Vec3.directionFromRotation(0,escort.getYRot());
        var target=escort.position().add(forward.scale(-2)).add(forward.yRot(1.5708f).scale(5)).add(0,.6,0);
        if (!w.hasChunkAt(BlockPos.containing(target)) || !w.isWaterAt(BlockPos.containing(target))) return false;
        var delta=target.subtract(position());
        var v=delta.normalize().scale(Math.min(.19,delta.length()*.12));
        if (!w.noCollision(this,getBoundingBox().move(v))) return false;
        move(MoverType.SELF,v);
        if (v.horizontalDistanceSqr()>.0001) setYRot((float)Math.toDegrees(Math.atan2(-v.x,v.z)));
        else setYRot(escort.getYRot());
        yBodyRot=yHeadRot=getYRot();
        return true;
    }

    static void register() {
        TYPE=Wildlife.animal(ID,EchoBasinWhale::new,3.7f,2.75f,
                ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,96).add(Attributes.KNOCKBACK_RESISTANCE,.85));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    EchoBasinWhale(EntityType<? extends EchoBasinWhale> type,Level level) { super(type,level); }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(7); }
    static boolean habitat(EntityType<EchoBasinWhale> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (!w.hasChunkAt(p) || !w.isWaterAt(p)) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        int depth=w.getSeaLevel()-p.getY();
        if (!w.getBiome(p).is(SEA) || depth<5 || depth>14) return false;
        for (int x=-5;x<=5;x+=5) for (int z=-5;z<=5;z+=5) {
            var q=p.offset(x,0,z);
            if (!w.hasChunkAt(q) || !w.isWaterAt(q.below()) || !w.isWaterAt(q) || !w.isWaterAt(q.above(3))) return false;
        }
        return w.getEntitiesOfClass(EchoBasinWhale.class,new AABB(p).inflate(56),Entity::isAlive).isEmpty();
    }
    boolean fleeing() { return flee>0; }
    void retreat(Vec3 direction) {
        flee=70;
        calling=0;
        rest=160;
        course=direction;
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (level() instanceof ServerLevel w && isInWater() && (amount>=6 || getHealth()<getMaxHealth()*.5)) {
            var from=source.getSourcePosition();
            var direction=from==null?Vec3.ZERO:position().subtract(from).multiply(1,0,1).normalize();
            if (direction.lengthSqr()<.01) direction=Vec3.directionFromRotation(0,getYRot()+150);
            for (var whale:w.getEntitiesOfClass(EchoBasinWhale.class,getBoundingBox().inflate(24),
                    e->e.isAlive() && e.isInWater() && (e==this || hasLineOfSight(e)))) whale.retreat(direction);
        }
        return true;
    }
    private boolean edible(WaterAnimal e) {
        if (!e.isAlive() || !e.isInWater() || e.hasCustomName() || e.isPersistenceRequired() || e.isLeashed() || e.isPassenger()) return false;
        if (!(e instanceof AuroraFish aurora && !aurora.calm() || e instanceof AbstractFish fish && !fish.fromBucket())) return false;
        return distanceToSqr(e)<=18*18 && hasLineOfSight(e);
    }
    Vec3 mouth() { return getBoundingBox().getCenter().add(Vec3.directionFromRotation(0,getYRot()).scale(5.55)); }
    private void pulse(ServerLevel w) {
        var mouth=mouth();
        if (!w.hasChunkAt(BlockPos.containing(mouth)) || !w.isWaterAt(BlockPos.containing(mouth))) { calling=0; return; }
        var fish=w.getEntitiesOfClass(WaterAnimal.class,getBoundingBox().inflate(18),this::edible);
        if (fish.isEmpty()) { calling=0; return; }
        if (calling==0) {
            playSound(SoundEvents.GUARDIAN_AMBIENT,1.3f,.55f);
            calling=72;
        }
        w.sendParticles(ParticleTypes.BUBBLE,mouth.x,mouth.y,mouth.z,14,.55,.2,.55,.025);
        for (var target:fish) {
            var delta=mouth.subtract(target.getBoundingBox().getCenter());
            // 口部伸出碰撞箱，单独核对声源与猎物之间的遮挡
            if (w.clip(new ClipContext(mouth,target.getBoundingBox().getCenter(),ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE,this)).getType()!=HitResult.Type.MISS) continue;
            if (delta.lengthSqr()<1.6 && target.hurt(damageSources().mobAttack(this),12)) {
                heal(3);
                calling=0;
                rest=280;
                for (var player:w.players()) if (distanceToSqr(player)<=24*24 && player.hasLineOfSight(this)) Wildlife.award(player,"echo_feast");
                break;
            }
            target.setDeltaMovement(target.getDeltaMovement().scale(.35).add(delta.normalize().scale(.22)));
        }
    }
    private void steer(ServerLevel w) {
        if (course.lengthSqr()<.01 || horizontalCollision || verticalCollision || !fleeing() && tickCount%100==0) {
            course=Vec3.directionFromRotation(0,random.nextFloat()*360);
            if (!fleeing()) for (var peer:w.getEntitiesOfClass(EchoBasinWhale.class,getBoundingBox().inflate(24),
                    e->e!=this && e.isAlive() && e.isInWater() && hasLineOfSight(e))) {
                var delta=peer.position().subtract(position()).multiply(1,0,1);
                course=delta.lengthSqr()>196?delta.normalize():delta.lengthSqr()<49?delta.normalize().reverse():Vec3.directionFromRotation(0,peer.getYRot());
                break;
            }
        }
        if (!fleeing() && getTarget()!=null && DayNightEcology.active(level()))
            course=getTarget().getBoundingBox().getCenter().subtract(getBoundingBox().getCenter()).normalize();
        var ahead=BlockPos.containing(position().add(course.scale(6)));
        if (!w.hasChunkAt(ahead) || !w.isWaterAt(ahead) || !w.isWaterAt(ahead.above(2))) course=course.reverse();
        int depth=0;
        while (depth<10 && w.isWaterAt(blockPosition().above(depth))) depth++;
        var velocity=course.scale(fleeing()?.29:.085).add(0,(depth-7)*.018,0);
        move(MoverType.SELF,velocity);
        setYRot((float)Math.toDegrees(Math.atan2(-course.x,course.z)));
        yBodyRot=yHeadRot=getYRot();
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi() || !isInWater()) { super.travel(input); return; }
        var w=(ServerLevel)level();
        if (rest>0) rest--;
        if (flee>0) flee--;
        if (tickCount%100==0 && hurtTime==0 && getHealth()<getMaxHealth()) heal(1);
        if (calling>0) calling--;
        if (!isBaby() && rest==0 && (calling>0?calling%4==0:(tickCount+getId())%80==0)) pulse(w);
        if (calling==0 && (!isBaby() || fleeing() || !follow(w))) steer(w);
        setDeltaMovement(Vec3.ZERO);
    }
}
