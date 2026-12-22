package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class RockplateGiantDrake extends PathfinderMob {
    static final String ID="rockplate_giant_drake", DROP=ID+"_armor_observation";
    static final float WIDTH=2.92f, REST=4.92f, TALL=6.75f;
    static DeferredHolder<EntityType<?>, EntityType<RockplateGiantDrake>> TYPE;
    private static final ResourceLocation RIFT=ResourceLocation.parse("miststar:xundi_rift");
    private static final EntityDataAccessor<Byte> RISE=SynchedEntityData.defineId(RockplateGiantDrake.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> SIP=SynchedEntityData.defineId(RockplateGiantDrake.class,EntityDataSerializers.BOOLEAN);
    private int pause=400, walk, drink, full;
    private float prevRise,prevDrink,lower;
    private BlockPos pool;
    static void register() {
        TYPE=Wildlife.animal(ID,RockplateGiantDrake::new,WIDTH,REST,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,90).add(Attributes.ARMOR,19).add(Attributes.ARMOR_TOUGHNESS,8)
                .add(Attributes.KNOCKBACK_RESISTANCE,1).add(Attributes.MOVEMENT_SPEED,.12).add(Attributes.STEP_HEIGHT,1));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    RockplateGiantDrake(EntityType<? extends RockplateGiantDrake> type,Level w) { super(type,w); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(RISE,(byte)0);
        b.define(SIP,false);
    }
    int lift() { return entityData.get(RISE); }
    boolean drinking() { return entityData.get(SIP); }
    private static float height(int n) {
        float f=n*.05f;
        return REST+(TALL-REST)*f*f*(3-2*f);
    }
    @Override protected EntityDimensions getDefaultDimensions(Pose pose) {
        return EntityDimensions.scalable(WIDTH,height(lift())).withEyeHeight(2.46f+lift()*.147f);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key==RISE) refreshDimensions();
    }
    // 用实际路径中心判断到达，避免宽体在三格通道提前跳过节点
    @Override protected net.minecraft.world.entity.ai.navigation.PathNavigation createNavigation(Level world) {
        return new net.minecraft.world.entity.ai.navigation.GroundPathNavigation(this,world) {
            @Override protected void followThePath() {
                var target=path.getNextEntityPos(mob);
                maxDistanceToWaypoint=.32f;
                if (Math.abs(mob.getY()-target.y)<1
                        && mob.position().subtract(target).horizontalDistanceSqr()<=maxDistanceToWaypoint*maxDistanceToWaypoint)
                    path.advance();
                doStuckDetection(getTempMobPos());
            }
        };
    }
    @Override public boolean isPushable() { return false; }
    @Override public boolean canBeCollidedWith() { return isAlive(); }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(13,1,13); }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("ShellLift",lift());
        tag.putInt("OilReserve",full);
        tag.putInt("Repose",pause);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(RISE,(byte)Math.clamp(tag.getInt("ShellLift"),0,20));
        full=Math.clamp(tag.getInt("OilReserve"),0,2400);
        pause=Math.clamp(tag.getInt("Repose"),0,900);
    }
    static boolean habitat(EntityType<RockplateGiantDrake> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r) {
        if (!w.hasChunksAt(p.offset(-1,0,-1),p.offset(1,4,1))) return false;
        var box=type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        if (w.containsAnyLiquid(box) || !w.noCollision(box) || !w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        if (!w.getBiome(p).is(RIFT) || !w.canSeeSky(p.above(5))) return false;
        int ground=0;
        for (var q:BlockPos.betweenClosed(p.offset(-1,-1,-1),p.offset(1,-1,1)))
            if (w.getBlockState(q).isFaceSturdy(w,q,Direction.UP)) ground++;
        return ground>=5 && w.getEntitiesOfClass(RockplateGiantDrake.class,box.inflate(48),Entity::isAlive).isEmpty();
    }

    boolean raise() {
        if (lift()==20) return true;
        var box=EntityDimensions.scalable(WIDTH,TALL).makeBoundingBox(position());
        var top=new AABB(box.minX,box.minY+getBbHeight()-.01,box.minZ,box.maxX,box.maxY+.14,box.maxZ);
        if (!level().noCollision(this,box) || level().containsAnyLiquid(box)
                || !level().getEntitiesOfClass(LivingEntity.class,top,e->e!=this && e.isAlive() && e.getVehicle()!=this).isEmpty())
            return false;
        entityData.set(RISE,(byte)(lift()+1));
        return true;
    }
    @Override protected boolean canAddPassenger(Entity e) {
        return e instanceof RockLizard && getPassengers().isEmpty();
    }
    @Override protected Vec3 getPassengerAttachmentPoint(Entity rider,EntityDimensions size,float scale) {
        double t=(tickCount+getId())*.041;
        return new Vec3(.28*Math.sin(t),getBbHeight()-.16,.4*Math.sin(.7*t)).add(rider.getVehicleAttachmentPoint(this));
    }
    void clean() {
        if (isVehicle() || lift()!=0 || !onGround() || !level().noCollision(this,getBoundingBox().move(0,.22,0))) return;
        for (var lizard:level().getEntitiesOfClass(RockLizard.class,getBoundingBox().inflate(1.35),
                m->m.isAlive() && !m.isPassenger() && !m.isLeashed() && !m.hasCustomName() && m.getTarget()==null)) {
            if (!hasLineOfSight(lizard)) continue;
            lizard.getNavigation().stop();
            if (lizard.startRiding(this)) return;
        }
    }
    private boolean exposed(BlockPos q) {
        return level().hasChunkAt(q) && level().getFluidState(q).is(FluidTags.WATER)
                && level().getBlockState(q).getCollisionShape(level(),q).isEmpty()
                && level().isEmptyBlock(q.above()) && level().canSeeSky(q.above());
    }
    private BlockPos findPool() {
        if (full>0 || !level().getBiome(blockPosition()).is(RIFT)) return null;
        for (int i=0;i<16;i++) {
            var f=Vec3.directionFromRotation(0,getYRot()+i*22.5f);
            var q=BlockPos.containing(position().add(f.scale(7.1)).add(0,-.5,0));
            if (exposed(q)) return q;
        }
        return null;
    }
    boolean beginDrink(BlockPos q) {
        if (q==null || full>0 || !onGround() || !exposed(q)) return false;
        double d=distanceToSqr(q.getCenter());
        if (d<35 || d>65) return false;
        pool=q.immutable();
        drink=0;
        getNavigation().stop();
        return true;
    }
    private void face(BlockPos q) {
        var v=q.getCenter().subtract(position());
        float angle=(float)Math.toDegrees(Math.atan2(-v.x,v.z));
        float yaw=net.minecraft.util.Mth.approachDegrees(getYRot(),angle,2.1f);
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }
    private void feed(ServerLevel w) {
        face(pool);
        if (!exposed(pool) || distanceToSqr(pool.getCenter())>65 || distanceToSqr(pool.getCenter())<35 || !onGround()) {
            pool=null;
            drink=0;
            entityData.set(SIP,false);
            return;
        }
        if (lift()>0) {
            if (tickCount%3==0) entityData.set(RISE,(byte)(lift()-1));
            return;
        }
        var ahead=position().add(Vec3.directionFromRotation(0,getYRot()).scale(7.1));
        if (ahead.distanceToSqr(pool.getCenter())>2.25) return;
        entityData.set(SIP,true);
        if (++drink>=20 && drink%12==0) {
            var q=pool.getCenter();
            w.sendParticles(ParticleTypes.SQUID_INK,q.x,q.y+.46,q.z,3,.27,.02,.27,.003);
            w.sendParticles(ParticleTypes.SPLASH,q.x,q.y+.52,q.z,5,.16,.04,.16,.025);
            playSound(SoundEvents.GENERIC_DRINK,.8f,.54f);
        }
        if (drink>=80) {
            heal(3);
            full=2400;
            pool=null;
            drink=0;
            pause=480;
            entityData.set(SIP,false);
        }
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (isAlive() && !level().isClientSide) {
            pause=160;
            walk=drink=0;
            pool=null;
            getNavigation().stop();
            entityData.set(SIP,false);
        }
        return true;
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (full>0) full--;
        if (pool!=null) { feed((ServerLevel)level()); return; }
        if (pause>0) {
            if (!getNavigation().isDone()) return;
            pause--;
            if (tickCount%3==0 && lift()>0) entityData.set(RISE,(byte)(lift()-1));
            if (tickCount%100==0) clean();
            return;
        }
        if (walk>0) {
            if (--walk==0 || getNavigation().isDone()) {
                walk=0;
                getNavigation().stop();
                pause=420+random.nextInt(400);
            }
            return;
        }
        if (tickCount%3!=0 || !onGround()) return;
        if (!raise()) { pause=140; return; }
        if (lift()!=20) return;
        if (beginDrink(findPool())) return;
        var destination=net.minecraft.world.entity.ai.util.DefaultRandomPos.getPos(this,8,2);
        if (destination!=null && !level().isWaterAt(BlockPos.containing(destination))
                && getNavigation().moveTo(destination.x,destination.y,destination.z,.78)) walk=180;
        else pause=240;
    }
    @Override public void tick() {
        prevRise=lift()*.05f;
        prevDrink=lower;
        super.tick();
        lower=net.minecraft.util.Mth.approach(lower,drinking()?1:0,.05f);
    }
    private float previewRise=-1,previewSip;
    float previewGait=-1;
    void preview(float rise,float sip,float gait) {
        previewRise=rise;
        previewSip=sip;
        previewGait=gait;
    }
    float rise(float t) { return previewRise>=0?previewRise:net.minecraft.util.Mth.lerp(t,prevRise,lift()*.05f); }
    float sip(float t) { return previewRise>=0?previewSip:net.minecraft.util.Mth.lerp(t,prevDrink,lower); }
}
