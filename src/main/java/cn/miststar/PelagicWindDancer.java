package cn.miststar;

import cn.miststar.weather.WeatherKind;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class PelagicWindDancer extends FlyingMob {
    static final String ID="pelagic_wind_dancer",DROP=ID+"_wing_fan";
    static DeferredHolder<EntityType<?>, EntityType<PelagicWindDancer>> TYPE;
    private static final ResourceLocation ABYSS=ResourceLocation.parse("miststar:abyss");
    private static final ResourceLocation SHELF=ResourceLocation.parse("miststar:rainbow_shelf");
    private static final EntityDataAccessor<Boolean> GALE=SynchedEntityData.defineId(PelagicWindDancer.class,EntityDataSerializers.BOOLEAN);
    private Vec3 course=Vec3.ZERO,anchor;
    private int turn,escape,notes,repeat,pass;
    private float lift,prevLift,bank,prevBank;
    static void register() {
        TYPE=Wildlife.animal(ID,PelagicWindDancer::new,.86f,.34f,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,9).add(Attributes.MOVEMENT_SPEED,.32));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    PelagicWindDancer(EntityType<? extends PelagicWindDancer> t,Level w) {
        super(t,w);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(GALE,false);
    }
    static boolean ocean(LevelReader w,BlockPos p) {
        if (!w.hasChunkAt(p)) return false;
        var region=w.getBiome(p);
        return region.is(ABYSS) || region.is(SHELF) || region.is(EclipseColony.ISLES);
    }
    static boolean surface(LevelReader w,BlockPos p) {
        if (!w.hasChunkAt(p)) return false;
        int h=w.getHeight(Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ());
        return Math.abs(h-w.getSeaLevel())<=1 && w.getFluidState(p.atY(h-1)).is(FluidTags.WATER)
                && w.getBlockState(p.atY(h-1)).getCollisionShape(w,p.atY(h-1)).isEmpty();
    }
    static boolean habitat(EntityType<PelagicWindDancer> t,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r) {
        if (!w.hasChunkAt(p)) return false;
        var box=t.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        if (w.containsAnyLiquid(box) || !w.noCollision(box)) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        return p.getY()>=w.getSeaLevel()-1 && p.getY()<=w.getSeaLevel()+18 && w.canSeeSky(p)
                && ocean(w,p) && surface(w,p)
                && w.getEntitiesOfClass(PelagicWindDancer.class,new AABB(p).inflate(36),Entity::isAlive).size()<5;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        return reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION
                || w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,reason,blockPosition(),random);
    }
    @Override public int getMaxSpawnClusterSize() { return 3; }

    // Reuse the actual spell, including its variable end. An active or disabled spell never predicts itself.
    static boolean approaching(WeatherKind k,long now) {
        if (k.period==null || k.at(now)>0 || k.strength()<=0) return false;
        int period=k.period.get();
        int until=period-Math.floorMod(now+k.key.hashCode(),period);
        return until<=200 && k.at(now+until)>0;
    }
    static boolean warning(ServerLevel w,BlockPos p,long now) {
        if (!PlanetEcology.nativeWorld(w) || !ocean(w,p) || !LocalWeather.outdoors(w,p)
                || WeatherControl.area(w,p)!=null) return false;
        if (w.getBiome(p).is(ABYSS) && approaching(WeatherKind.OCEAN_STORM,now)) return true;
        var thunder=WeatherKind.THUNDERHEAD;
        if (!approaching(thunder,now)) return false;
        int radius=thunder.radius.get();
        return !w.getEntitiesOfClass(SkyLife.class,new AABB(p).inflate(radius,128,radius),
                cloud->cloud.isAlive() && cloud.weatherKind()==thunder && cloud.weatherStrength()>0
                        && LocalWeather.cloudEnvelope(cloud,p,radius)>0).isEmpty();
    }
    private void listen(ServerLevel w) {
        if (repeat>0) repeat--;
        if ((tickCount+getId())%20==0) {
            var p=blockPosition();
            boolean alarm=warning(w,p,w.getGameTime());
            var sample=LocalWeather.at(w,p);
            entityData.set(GALE,alarm || sample.get(WeatherKind.OCEAN_STORM)>0 || sample.get(WeatherKind.THUNDERHEAD)>0);
            if (!alarm) notes=0;
            else if (repeat==0 && w.getEntitiesOfClass(PelagicWindDancer.class,getBoundingBox().inflate(16),
                    e->e!=this && e.repeat>60).isEmpty()) {
                notes=9;
                repeat=115;
            }
        }
        if (notes>0 && --notes%4==0) {
            float pitch=notes==8?1.78f:notes==4?1.98f:1.53f;
            playSound(SoundEvents.NOTE_BLOCK_FLUTE.value(),1.9f,pitch);
        }
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        var from=source.getSourcePosition();
        var v=from==null?Vec3.directionFromRotation(0,getYRot()):position().subtract(from).multiply(1,0,1).normalize();
        escape=55;
        course=new Vec3(v.x*.51,.20,v.z*.51);
        turn=0;
        return true;
    }
    boolean fleeing() { return escape>0; }
    private void pick(ServerLevel w) {
        var p=blockPosition();
        if (anchor==null || position().distanceToSqr(anchor)>6400) anchor=position();
        var dir=Vec3.directionFromRotation(0,getYRot()+random.nextFloat()*110-55);
        if (horizontalCollision || verticalCollision) dir=Vec3.directionFromRotation(0,getYRot()+125+random.nextFloat()*110);
        var next=BlockPos.containing(position().add(dir.scale(10)));
        if (!w.hasChunkAt(next) || position().distanceToSqr(anchor)>1024 || (surface(w,p) && !surface(w,next))) {
            var home=anchor.subtract(position()).multiply(1,0,1);
            dir=home.lengthSqr()>4?home.normalize():dir.scale(-1);
        }
        if (pass==0) {
            for (var boat:w.getEntitiesOfClass(Boat.class,getBoundingBox().inflate(14,9,14),
                    b->b.isAlive() && b.isInWater() && hasLineOfSight(b))) {
                var towards=boat.position().subtract(position()).multiply(1,0,1);
                if (towards.lengthSqr()<16) continue;
                dir=towards.normalize();
                pass=220;
                break;
            }
        }
        turn=24+random.nextInt(24);
        double speed=pass>170?.50:entityData.get(GALE)?.42:.29;
        course=dir.scale(speed);
    }
    void glide(Vec3 desired) {
        var motion=getDeltaMovement().lerp(desired,.29);
        setDeltaMovement(motion);
        if (motion.horizontalDistanceSqr()>.0001) {
            setYRot((float)Math.toDegrees(Math.atan2(-motion.x,motion.z)));
            setYHeadRot(getYRot());
            setYBodyRot(getYRot());
            setXRot((float)-Math.toDegrees(Math.atan2(motion.y,motion.horizontalDistance())));
        }
        move(MoverType.SELF,motion);
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!(level() instanceof ServerLevel w) || !isEffectiveAi()) return;
        listen(w);
        if (pass>0) pass--;
        if (escape>0 && !horizontalCollision && !verticalCollision) {
            escape--;
            glide(course);
            return;
        }
        escape=0;
        if (--turn<=0 || horizontalCollision || verticalCollision) pick(w);
        var ahead=BlockPos.containing(position().add(course.scale(7)));
        int floor=w.hasChunkAt(ahead)?w.getHeight(Heightmap.Types.MOTION_BLOCKING,ahead.getX(),ahead.getZ()):getBlockY();
        double h=Math.max(floor,w.getSeaLevel())+(pass>170?2.6:6.4+2.8*Math.sin((tickCount+getId()*27)*.039));
        double climb=isInWater()?.28:Math.clamp((h-getY())*.095,-.18,.24);
        glide(new Vec3(course.x,climb,course.z));
    }
    @Override public void tick() {
        super.tick();
        if (!level().isClientSide) return;
        prevLift=lift;
        prevBank=bank;
        lift=Mth.approach(lift,entityData.get(GALE) || hurtTime>0?1:.45f,.075f);
        bank=Mth.lerp(.22f,bank,Mth.clamp(Mth.wrapDegrees(getYRot()-yRotO)/13,-1,1));
    }
    float spread(float t) { return Mth.lerp(t,prevLift,lift); }
    float bank(float t) { return Mth.lerp(t,prevBank,bank); }
}
