package cn.miststar;

import cn.miststar.weather.WeatherKind;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

@EventBusSubscriber(modid="miststar")
final class StrataWingDrake extends FlyingMob implements FlyingAnimal {
    static final String ID="strata_wing_drake",DROP=ID+"_double_membrane";
    static final float LIFT=.25f;
    static final int CRUISE=0,CHASE=1,DIVE=2;
    static DeferredHolder<EntityType<?>, EntityType<StrataWingDrake>> TYPE;
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(StrataWingDrake.class,EntityDataSerializers.INT);
    private static final ResourceLocation ICE=ResourceLocation.parse("miststar:polar_ice");
    private static final ResourceLocation NORTH=ResourceLocation.parse("miststar:snow_grove");
    private static final ResourceLocation PEAK=ResourceLocation.parse("miststar:tianzhu_mountain");
    private Mob quarry;
    private int hunger,escape,rest,chase,turn;
    private Vec3 course=Vec3.ZERO;
    private double height;
    static void register() {
        TYPE=Wildlife.animal(ID,StrataWingDrake::new,.9375f,.5625f,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,7).add(Attributes.MOVEMENT_SPEED,.28));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    StrataWingDrake(EntityType<? extends StrataWingDrake> type,Level level) {
        super(type,level);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE,CRUISE);
    }
    @Override public boolean isFlying() { return !onGround() && !isInWater(); }
    int mode() { return entityData.get(MODE); }
    void preview(int form) {
        if (!isAddedToLevel()) {
            entityData.set(MODE,form);
            setXRot(form==DIVE?-33:0);
        }
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("WithoutFood",hunger);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        hunger=tag.getInt("WithoutFood");
    }
    static boolean habitat(EntityType<StrataWingDrake> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random) {
        if (!w.hasChunkAt(p) || w.isOutsideBuildHeight(p)) return false;
        var box=type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        if (!w.noCollision(box) || w.containsAnyLiquid(box)) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        int above=p.getY()-w.getHeight(Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ());
        return PlanetEcology.nativeWorld(w.getLevel()) && above>=8 && above<=28 && w.canSeeSky(p)
                && w.getEntitiesOfClass(StrataWingDrake.class,new AABB(p).inflate(72),Entity::isAlive).size()<2;
    }
    @SubscribeEvent public static void patrol(PlayerTickEvent.Post event) {
        var player=event.getEntity();
        if (!(player.level() instanceof ServerLevel w) || player.isSpectator() || player.tickCount%480!=0
                || !PlanetEcology.nativeWorld(w) || !w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || !w.canSeeSky(player.blockPosition())) return;
        if (w.getEntitiesOfClass(StrataWingDrake.class,player.getBoundingBox().inflate(80),Entity::isAlive).size()>=2) return;
        boolean discNear=!w.getEntitiesOfClass(LivingFlyingDisc.class,player.getBoundingBox().inflate(48),Entity::isAlive).isEmpty();
        if (w.random.nextInt(discNear?2:4)!=0) return;
        float yaw=w.random.nextFloat()*360;
        var offset=Vec3.directionFromRotation(0,yaw).scale(26+w.random.nextInt(14));
        var spot=BlockPos.containing(player.position().add(offset));
        if (!w.hasChunkAt(spot) || !w.getWorldBorder().isWithinBounds(spot)) return;
        var p=w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,spot).above(10+w.random.nextInt(8));
        if (!habitat(TYPE.get(),w,MobSpawnType.NATURAL,p,w.random)
                || w.hasNearbyAlivePlayer(p.getX()+.5,p.getY(),p.getZ()+.5,20)) return;
        var drake=TYPE.get().create(w);
        if (drake==null) return;
        drake.moveTo(Vec3.atBottomCenterOf(p),w.random.nextFloat()*360,0);
        w.addFreshEntity(drake);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        return w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,reason,blockPosition(),random);
    }
    private void disengage() {
        quarry=null;
        rest=100;
        chase=0;
        entityData.set(MODE,CRUISE);
    }
    @Override public boolean hurt(DamageSource source,float damage) {
        if (!super.hurt(source,damage)) return false;
        if (isAlive() && !level().isClientSide) {
            var from=source.getSourcePosition();
            if (from!=null) course=position().subtract(from).multiply(1,0,1).normalize();
            disengage();
            escape=38;
            playSound(SoundEvents.PARROT_AMBIENT,.82f,1.46f);
        }
        return true;
    }
    boolean eligible(Mob m) {
        if (!m.isAlive() || m.level()!=level() || m.isRemoved() || m.hasCustomName() || m.isPassenger()
                || m.isLeashed() || m.isPersistenceRequired() || distanceToSqr(m)>28*28) return false;
        if (m instanceof LivingFlyingDisc) return !m.isInWater();
        if (m instanceof Baitfish fish) return Dragonbird.wildFish(fish) && !level().isWaterAt(fish.blockPosition().above());
        return hunger>=2400 && m instanceof RotorwingGnat;
    }
    void findQuarry(ServerLevel w) {
        double best=Double.MAX_VALUE;
        for (var m:w.getEntitiesOfClass(Mob.class,getBoundingBox().inflate(18),this::eligible)) {
            double score=distanceToSqr(m)+(m instanceof Baitfish?0:m instanceof LivingFlyingDisc?16:32);
            if (score<best && hasLineOfSight(m)) {
                best=score;
                quarry=m;
            }
        }
    }
    // 涸海只观察到追逐飞盘，不视为已证实的猎食对象
    private Vec3 pursue(ServerLevel w) {
        var delta=quarry.position().subtract(position());
        if (quarry instanceof LivingFlyingDisc disc) {
            entityData.set(MODE,CHASE);
            if (delta.lengthSqr()<=2.25) {
                disc.breakAway(delta);
                for (var p:w.players()) if (!p.isSpectator() && p.distanceToSqr(this)<=32*32
                        && p.hasLineOfSight(this) && p.hasLineOfSight(disc)) Wildlife.award(p,"catch_the_whistle");
                disengage();
                return course.yRot(1.2f).scale(.38).add(0,.21,0);
            }
            return delta.add(disc.getDeltaMovement().scale(1.5)).normalize().scale(.79);
        }
        entityData.set(MODE,DIVE);
        if (quarry instanceof Baitfish) delta=new Vec3(delta.x,quarry.getBlockY()+1.06-getY(),delta.z);
        if (delta.lengthSqr()<.64 && distanceToSqr(quarry)<1.8) {
            if (quarry.hurt(damageSources().mobAttack(this),5) && !quarry.isAlive()) {
                hunger=0;
                heal(1);
            }
            disengage();
            return course.scale(.16).add(0,.29,0);
        }
        return delta.normalize().scale(.43);
    }
    private static boolean frozen(Level w,BlockPos p) {
        var biome=w.getBiome(p);
        return biome.is(ICE) || biome.is(NORTH) || biome.is(PEAK);
    }
    private void redirect(ServerLevel w) {
        turn=25+random.nextInt(14);
        course=course.yRot((random.nextFloat()-.5f)*1.46f);
        BlockPos p=blockPosition();
        boolean cold=frozen(w,p);
        var ahead=BlockPos.containing(position().add(course.scale(10)));
        if (w.hasChunkAt(ahead) && !cold && frozen(w,ahead)) course=course.reverse();
        boolean snow=PlanetEcology.nativeWorld(w) && LocalWeather.outdoors(w,p)
                && LocalWeather.at(w,p).get(WeatherKind.BLIZZARD)>0;
        if (cold) for (int j=0;j<4;j++) {
            var v=course.yRot(j*1.57f);
            var q=BlockPos.containing(position().add(v.scale(14)));
            if (w.hasChunkAt(q) && !frozen(w,q)) {
                course=v;
                break;
            }
        }
        height=w.getHeight(Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ())+(snow?5:7+random.nextInt(4));
    }
    boolean fly(Vec3 v) {
        var box=getBoundingBox().expandTowards(v);
        if (box.maxY>=level().getMaxBuildHeight() || box.minY<level().getMinBuildHeight()
                || !level().hasChunksAt(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ))
                || !level().noCollision(this,box) || !isInWater() && level().containsAnyLiquid(box)) return false;
        if (v.horizontalDistanceSqr()>.0001) {
            course=v.multiply(1,0,1).normalize();
            setYRot((float)Math.toDegrees(Math.atan2(-course.x,course.z)));
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
        }
        setXRot((float)Math.clamp(Math.toDegrees(Math.atan2(v.y,v.horizontalDistance())),-33,33));
        move(MoverType.SELF,v);
        return true;
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isEffectiveAi() || !(level() instanceof ServerLevel w)) return;
        setDeltaMovement(Vec3.ZERO);
        if (course.lengthSqr()<.01) course=Vec3.directionFromRotation(0,getYRot());
        if (rest>0) rest--;
        if (escape>0) escape--;
        if (hunger<2400) hunger++;
        int age=tickCount+getId();
        if (quarry!=null && (isLeashed() || ++chase>110 || !eligible(quarry) || !hasLineOfSight(quarry))) disengage();
        if (quarry==null && rest==0 && age%16==0 && !isLeashed()) findQuarry(w);
        if (age%460==0 && random.nextBoolean()) playSound(SoundEvents.PARROT_AMBIENT,.72f,1.23f);
        Vec3 v;
        if (isInWater()) v=new Vec3(0,.22,0);
        else if (quarry!=null) v=pursue(w);
        else if (escape>0) v=course.scale(.53).add(0,.18,0);
        else {
            if (--turn<=0) redirect(w);
            v=course.scale(.29).add(0,Math.clamp((height-getY())*.11,-.18,.18),0);
        }
        if (isLeashed() && getLeashHolder()!=null) v=getLeashHolder().position().add(0,2,0).subtract(position()).scale(.1);
        if (!fly(v)) {
            if (quarry!=null) disengage();
            var side=course.yRot(1.57f).scale(.27);
            if (!fly(side) && !fly(side.reverse()) && !fly(course.scale(-.24))) fly(new Vec3(0,.22,0));
        }
    }
}
