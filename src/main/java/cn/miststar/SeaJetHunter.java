package cn.miststar;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import cn.miststar.weather.WeatherKind;
import cn.miststar.weather.WeatherSample;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.DeferredHolder;

@EventBusSubscriber(modid="miststar")
final class SeaJetHunter extends FlyingMob implements Specimen.Animated {
    static final String ID="sea_jet_hunter",DROP=ID+"_feather";
    static DeferredHolder<EntityType<?>, EntityType<SeaJetHunter>> TYPE;
    static final int CRUISE=0,JET=1,CLIMB=2;
    private static final ResourceLocation VAULT=ResourceLocation.parse("miststar:cloud_vault");
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(SeaJetHunter.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> PITCH=SynchedEntityData.defineId(SeaJetHunter.class,EntityDataSerializers.FLOAT);
    private int thrust,rest,aloft,climb;
    private float previous;
    private Vec3 course=Vec3.ZERO;
    static void register() {
        TYPE=Wildlife.animal(ID,SeaJetHunter::new,2.5625f,1.5625f,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,9).add(Attributes.MOVEMENT_SPEED,.36));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    SeaJetHunter(EntityType<? extends SeaJetHunter> type,Level w) {
        super(type,w);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE,CRUISE);
        b.define(PITCH,0f);
    }
    int mode() { return entityData.get(MODE); }
    float pitch(float partial) { return Mth.lerp(partial,previous,entityData.get(PITCH)); }
    @Override public void tick() { previous=entityData.get(PITCH); super.tick(); }
    @Override public boolean removeWhenFarAway(double d) { return climb==0 && aloft==0; }
    @Override public boolean shouldRenderAtSqrDistance(double d) { return d<192*192; }
    void preview(int form) {
        if (!isAddedToLevel()) {
            entityData.set(MODE,form);
            previous=form==CLIMB?86:0;
            entityData.set(PITCH,previous);
        }
    }
    @Override public void previewTick(int tick) {
        boolean climb=(tick/76)%2==1;
        entityData.set(MODE,climb?CLIMB:0);
        previous=entityData.get(PITCH);
        entityData.set(PITCH,Specimen.approach(previous,climb?86:0,5f));
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("JetRest",rest);
        tag.putInt("JetAloft",aloft);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        rest=Math.clamp(tag.getInt("JetRest"),0,240);
        aloft=Math.clamp(tag.getInt("JetAloft"),0,520);
    }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    static boolean habitat(EntityType<SeaJetHunter> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random) {
        if (!w.hasChunksAt(p.offset(-2,0,-2),p.offset(2,0,2))) return false;
        var box=type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        if (!w.noCollision(box) || w.containsAnyLiquid(box)) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        int h=w.getHeight(Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ());
        return (p.getY()>=w.getSeaLevel() && p.getY()<=w.getSeaLevel()+24
                || p.getY()>=Math.max(216,h+120) && p.getY()<w.getMaxBuildHeight()-8 && w.getBiome(p).is(VAULT))
                && PelagicWindDancer.ocean(w,p.atY(h)) && PelagicWindDancer.surface(w,p) && w.canSeeSky(p)
                && w.getEntitiesOfClass(SeaJetHunter.class,new AABB(p).inflate(72,w.getHeight(),72),Entity::isAlive).size()<2;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        return w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,reason,blockPosition(),random);
    }
    // 普通生成不会在云穹空气内选点。只在高空观察者附近尝试一次。
    @SubscribeEvent public static void crossing(PlayerTickEvent.Post event) {
        var player=event.getEntity();
        if (!(player.level() instanceof ServerLevel w) || player.isSpectator() || player.getY()<188
                || player.tickCount%420!=0 || !PlanetEcology.nativeWorld(w)
                || !w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING) || w.random.nextInt(3)!=0) return;
        var p=player.blockPosition().offset(w.random.nextBoolean()?32:-32,0,w.random.nextInt(49)-24);
        if (!w.hasChunkAt(p)) return;
        int h=w.getHeight(Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ());
        int y=Math.max(Math.max(216,h+120)+5,p.getY());
        while (y<w.getMaxBuildHeight()-8 && !w.getBiome(p.atY(y)).is(VAULT)) y+=4;
        if (y>=w.getMaxBuildHeight()-8 || !habitat(TYPE.get(),w,MobSpawnType.NATURAL,p.atY(y),w.random)) return;
        var bird=TYPE.get().create(w);
        bird.moveTo(Vec3.atBottomCenterOf(p.atY(y)),w.random.nextFloat()*360,0);
        bird.cruise();
        w.addFreshEntity(bird);
    }
    void cruise() { aloft=480; }
    static boolean storm(WeatherSample s) {
        return s.get(WeatherKind.STAR_THUNDER)>0 || s.get(WeatherKind.THUNDERHEAD)>0 || s.get(WeatherKind.OCEAN_STORM)>0;
    }
    private boolean clear(Vec3 v) {
        var box=getBoundingBox().expandTowards(v);
        return box.maxY<level().getMaxBuildHeight() && box.minY>level().getMinBuildHeight()
                && level().hasChunksAt(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ))
                && level().noCollision(this,box) && (isInWater() || !level().containsAnyLiquid(box));
    }
    boolean burst(Vec3 dir,boolean rise) {
        if (rest>0 || thrust>0 || climb>0 || dir.horizontalDistanceSqr()<.001) return false;
        var aim=dir.multiply(1,0,1).normalize();
        if (!clear(rise?new Vec3(0,4,0):aim.scale(4))) return false;
        course=aim;
        rest=240;
        if (rise) climb=125;
        else thrust=16;
        playSound(SoundEvents.ELYTRA_FLYING,1.45f,.53f);
        return true;
    }
    @Override public boolean hurt(DamageSource damage,float amount) {
        if (!super.hurt(damage,amount)) return false;
        if (isAlive() && !level().isClientSide) {
            var from=damage.getSourcePosition();
            var away=from==null?Vec3.directionFromRotation(0,getYRot()):position().subtract(from);
            if (away.horizontalDistanceSqr()>.001) course=away.multiply(1,0,1).normalize();
            burst(course,false);
        }
        return true;
    }
    @Override protected net.minecraft.sounds.SoundEvent getDeathSound() { return SoundEvents.PARROT_DEATH; }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        setDeltaMovement(Vec3.ZERO);
        if (!isEffectiveAi()) return;
        var w=(ServerLevel)level();
        if (course.lengthSqr()<.01) course=Vec3.directionFromRotation(0,getYRot());
        int age=tickCount+getId();
        if (rest>0) rest--;
        if (aloft>0) aloft--;
        double top=Math.min(w.getMaxBuildHeight()-12,244);
        var p=blockPosition();
        if (rest==0 && age%24==0 && PlanetEcology.nativeWorld(w) && getY()<top-12 && LocalWeather.outdoors(w,p) && storm(LocalWeather.at(w,p)))
            burst(course,true);
        if (climb>0 && getY()>=top-6) {
            climb=0;
            aloft=480;
            for (var player:w.players()) if (player.distanceToSqr(this)<=64*64 && player.hasLineOfSight(this))
                Wildlife.award(player,"above_the_squall");
        }
        if (climb==0 && thrust==0 && age%36==0) {
            course=course.yRot((random.nextFloat()-.5f)*1.55f);
            var ahead=BlockPos.containing(position().add(course.scale(10))).atY(w.getSeaLevel());
            if (PelagicWindDancer.ocean(w,p.atY(w.getSeaLevel())) && !PelagicWindDancer.ocean(w,ahead))
                course=course.yRot(2.6f);
            if (rest==0 && random.nextInt(6)==0) burst(course,false);
        }
        int mode=climb>0?CLIMB:thrust>0?JET:CRUISE;
        float angle=Mth.approach(entityData.get(PITCH),mode==CLIMB?86f:0f,8f);
        double h=aloft>0?top:w.getSeaLevel()+4.6+1.6*Math.sin(age*.05);
        Vec3 v=course.scale(.37).add(0,Math.clamp((h-getY())*.075,-.82,.31),0);
        if (mode==CLIMB || angle>0) {
            double r=Math.toRadians(angle);
            v=course.scale(Math.cos(r)*1.84).add(0,Math.sin(r)*1.84,0);
            if (climb>0) climb--;
        } else if (mode==JET) {
            thrust--;
            v=course.scale(2.08);
        }
        if (isInWater()) v=new Vec3(0,.38,0);
        if (!clear(v)) {
            thrust=climb=0;
            course=course.yRot(2.37f);
            mode=CRUISE;
            v=new Vec3(0,.2,0);
            if (!clear(v)) v=Vec3.ZERO;
        }
        entityData.set(MODE,mode);
        entityData.set(PITCH,angle);
        setYRot((float)Math.toDegrees(Math.atan2(-course.x,course.z)));
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
        move(MoverType.SELF,v);
    }
}
