package cn.miststar;

import cn.miststar.weather.WeatherKind;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class FlagSymbiont extends PathfinderMob implements Specimen.Animated {
    static final String ID="cryogenic_flag_symbiont",VEIL=ID+"_observation";
    static DeferredHolder<EntityType<?>, EntityType<FlagSymbiont>> TYPE;
    static final float WIDTH=.8125f,HEIGHT=.5625f;
    private static final EntityDataAccessor<Integer> CLIMB=SynchedEntityData.defineId(FlagSymbiont.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> OPEN=SynchedEntityData.defineId(FlagSymbiont.class,EntityDataSerializers.BOOLEAN);
    private CryogenicBeast host;
    private Vec3 heading=Vec3.ZERO;
    private int retreat;
    private float fold;
    private float lastFold;
    private boolean windy;

    static void register() {
        TYPE=Wildlife.animal(ID,FlagSymbiont::new,WIDTH,HEIGHT,
                ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,8).add(Attributes.MOVEMENT_SPEED,.32));
        Wildlife.item(VEIL,()->new Item(new Item.Properties()));
    }
    FlagSymbiont(EntityType<? extends FlagSymbiont> t,Level w) { super(t,w); }
    @Override public boolean canFreeze() { return false; }
    @Override protected boolean canRide(Entity e) { return e instanceof CryogenicBeast && super.canRide(e); }
    @Override public boolean causeFallDamage(float distance,float multiplier,DamageSource source) {
        return super.causeFallDamage(Math.max(0,distance-4),multiplier,source);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(CLIMB,0);
        builder.define(OPEN,false);
    }
    int climb() { return getEntityData().get(CLIMB); }
    boolean open() { return getEntityData().get(OPEN); }
    float fold(float partial) { return lastFold+partial*(fold-lastFold); }
    void preview(int form) { if (!isAddedToLevel()) lastFold=fold=form*.5f; }
    @Override public void previewTick(int tick) {
        lastFold=fold;
        fold=Specimen.approach(fold,((tick/66)%3)*.5f,.08f);
    }
    static boolean habitat(EntityType<FlagSymbiont> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        return CanopyFanbackGiant.allowed(reason) && CryogenicBeast.ground(w,type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5),null);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        return CanopyFanbackGiant.allowed(reason) && CryogenicBeast.ground(w,getBoundingBox(),this);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) { return CryogenicBeast.ground(w,getBoundingBox(),this); }

    @Override public void tick() {
        super.tick();
        if (level() instanceof ServerLevel w && isAlive()) {
            boolean mounted=getVehicle() instanceof CryogenicBeast;
            int progress=mounted?Math.min(100,climb()+1):0;
            if (progress!=climb()) getEntityData().set(CLIMB,progress);
            if ((tickCount+getId())%20==0)
                windy=LocalWeather.outdoors(w,blockPosition()) && LocalWeather.at(w,blockPosition()).get(WeatherKind.BLIZZARD)>.35f;
            boolean spread=mounted ? progress>=56 : windy && retreat==0 && onGround() && heading.lengthSqr()<.001;
            if (spread) spread=w.noCollision(this,getBoundingBox().inflate(.22*getScale(),0,.22*getScale()));
            getEntityData().set(OPEN,spread);
        }
        lastFold=fold;
        fold=Math.max(0,Math.min(1,fold+(open()?.085f:-.125f)));
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (!level().isClientSide) {
            if (isPassenger()) stopRiding();
            var s=source.getSourcePosition();
            heading=s==null?Vec3.directionFromRotation(0,getYRot()+150):position().subtract(s).multiply(1,0,1).normalize();
            retreat=42;
            host=null;
        }
        return true;
    }
    private boolean reachable(CryogenicBeast e) {
        return e!=null && e.isAlive() && e.level()==level() && !e.isVehicle() && distanceToSqr(e)<24*24 && hasLineOfSight(e);
    }
    private void seek() {
        host=null;
        for (var e:level().getEntitiesOfClass(CryogenicBeast.class,getBoundingBox().inflate(20,4,20),this::reachable))
            if (host==null || distanceToSqr(e)<distanceToSqr(host)) host=e;
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (isPassenger() || !isAlive() || !onGround()) return;
        if (retreat>0) retreat--;
        else {
            if ((tickCount+getId())%20==0 || tickCount==1) seek();
            if (host!=null && reachable(host)) {
                var target=host.mouth();
                var d=target.subtract(position());
                if (d.lengthSqr()<.64 && !isLeashed() && startRiding(host)) {
                    setDeltaMovement(Vec3.ZERO);
                    return;
                }
                heading=d.multiply(1,0,1).normalize();
            } else {
                var guide=level().getNearestPlayer(this,10);
                if (guide!=null && guide.isHolding(Wildlife.get(VEIL)) && hasLineOfSight(guide)) {
                    heading=distanceToSqr(guide)<3?Vec3.ZERO:guide.position().subtract(position()).multiply(1,0,1).normalize();
                } else if (windy || tickCount%70>25) heading=Vec3.ZERO;
                else if (tickCount%70==1) heading=Vec3.directionFromRotation(0,random.nextFloat()*360);
            }
        }
        if (level().dimension()==Cocoon.KEY && Math.hypot(getX()-.5,getZ()-.5)>24)
            heading=new Vec3(.5-getX(),0,.5-getZ()).normalize();
        var step=heading.scale(retreat>0?.19:.13);
        if (CryogenicBeast.ground(level(),getBoundingBox().move(step.scale(2)),this)) {
            if (heading.lengthSqr()>.001) {
                setYRot((float)Math.toDegrees(Math.atan2(-heading.x,heading.z)));
                setYHeadRot(getYRot());
                setYBodyRot(getYRot());
            }
            setDeltaMovement(step.x,getDeltaMovement().y,step.z);
        } else heading=Vec3.ZERO;
    }
}
