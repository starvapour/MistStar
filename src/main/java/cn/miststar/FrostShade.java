package cn.miststar;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import java.util.Comparator;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
public final class FrostShade extends PathfinderMob {
    static final String ID="glacier_shadow_beast",SCUTE=ID+"_scute";
    static final byte REST=0,STALK=1,BREATH=2,FEED=3,FLEE=4;
    private boolean weatherAllows=true;
    private static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(FrostShade.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> SLATE=SynchedEntityData.defineId(FrostShade.class,EntityDataSerializers.BOOLEAN);
    private static final ResourceLocation ICE=ResourceLocation.parse("miststar:polar_ice"),
            FOREST=ResourceLocation.parse("miststar:snow_grove"), MOUNTAIN=ResourceLocation.parse("miststar:tianzhu_mountain");
    private int started,rest=15,repath,clear;
    int thawUntil,ambushUntil;
    BlockPos lastQuarryPos;
    private boolean wild;
    private SnowPuff meal;

    FrostShade(EntityType<? extends FrostShade> type,Level w) {
        super(type,w);
        if (!w.isClientSide) entityData.set(SLATE,random.nextInt(4)==0);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE,REST);
        b.define(SLATE,false);
    }
    @Override protected NarrowNavigation createNavigation(Level level) {
        return new NarrowNavigation(this,level);
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(5,new WaterAvoidingRandomStrollGoal(this,.66) {
            @Override public boolean canUse() { return mode()==REST && super.canUse(); }
            @Override public boolean canContinueToUse() { return mode()==REST && super.canContinueToUse(); }
        });
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key==MODE) started=tickCount;
    }
    byte mode() { return entityData.get(MODE); }
    boolean slate() { return entityData.get(SLATE); }
    int age() { return tickCount-started; }
    boolean tracking(SnowPuff puff) { return meal==puff && mode()==FEED; }
    @Override public boolean canFreeze() { return false; }
    @Override protected MovementEmission getMovementEmission() { return MovementEmission.NONE; }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor w,DifficultyInstance difficulty,MobSpawnType reason,SpawnGroupData group) {
        wild=reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION;
        return super.finalizeSpawn(w,difficulty,reason,group);
    }
    @Override public void addAdditionalSaveData(CompoundTag t) {
        super.addAdditionalSaveData(t);
        t.putBoolean("Wild",wild);
        t.putBoolean("Slate",slate());
        t.putInt("Satiety",rest);
    }
    @Override public void readAdditionalSaveData(CompoundTag t) {
        super.readAdditionalSaveData(t);
        wild=t.getBoolean("Wild");
        entityData.set(SLATE,t.getBoolean("Slate"));
        stop(Math.max(15,t.getInt("Satiety")));
    }
    static boolean snowfield(ServerLevelAccessor w,BlockPos p) {
        if (!w.hasChunkAt(p) || !w.canSeeSky(p.above())
                || !w.getFluidState(p).isEmpty() || !w.isEmptyBlock(p.above())) return false;
        var b=w.getBiome(p);
        if (!b.is(MOUNTAIN) && (p.getY()>=w.getSeaLevel()+72 || !b.is(ICE) && !b.is(FOREST))) return false;
        var floor=w.getBlockState(p.below());
        return b.is(MOUNTAIN) && floor.is(Blocks.STONE) || floor.is(Blocks.SNOW_BLOCK) || floor.is(Blocks.SNOW) || floor.is(Blocks.POWDER_SNOW)
                || floor.is(BlockTags.DIRT) || floor.is(BlockTags.ICE);
    }
    static boolean storm(ServerLevel w,BlockPos p) {
        if (!LocalWeather.outdoors(w,p.above())
                || w.getBiome(p).value().getPrecipitationAt(p)!=Biome.Precipitation.SNOW) return false;
        if (w.getRainLevel(1)>=.85f) return true;
        return w.getBiome(p).is(MOUNTAIN) && LocalWeather.at(w,p.above()).get(cn.miststar.weather.WeatherKind.BLIZZARD)>.55f;
    }
    private static boolean nightHunt(ServerLevel w) {
        return DayNightEcology.active(w) && DayNightEcology.night(w);
    }
    static boolean habitat(EntityType<FrostShade> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        return w instanceof ServerLevel world && snowfield(w,p) && (storm(world,p) || nightHunt(world))
                && w.getEntitiesOfClass(FrostShade.class,new AABB(p).inflate(64),Entity::isAlive).isEmpty();
    }
    // 只追踪活跃雪原和山坡上的猎物
    @SubscribeEvent public static void snowstorm(PlayerTickEvent.Post event) {
        var player=event.getEntity();
        if (!(player.level() instanceof ServerLevel w) || player.isSpectator() || !player.isAlive()
                || (player.tickCount+player.getId())%400!=0 || !PlanetEcology.nativeWorld(w)
                || !w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING) || !storm(w,player.blockPosition())) return;
        for (var puff:w.getEntitiesOfClass(SnowPuff.class,player.getBoundingBox().inflate(45,16,45),
                e->e.wild() && e.distanceToSqr(player)>900)) {
            var base=puff.blockPosition();
            for (var dir:Direction.Plane.HORIZONTAL) {
                var point=base.relative(dir,6);
                if (!w.hasChunkAt(point)) continue;
                var p=w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,point);
                if (Math.abs(p.getY()-base.getY())<=3 && appear(w,p)) return;
            }
            break;
        }
    }
    static boolean appear(ServerLevel w,BlockPos p) {
        var type=Wildlife.SHADE.get();
        if (!PlanetEcology.nativeWorld(w) || !w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || !w.isPositionEntityTicking(p) || !habitat(type,w,MobSpawnType.NATURAL,p,w.random)
                || w.hasNearbyAlivePlayer(p.getX()+.5,p.getY(),p.getZ()+.5,24)
                || !w.noCollision(type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5))) return false;
        return type.spawn(w,p,MobSpawnType.NATURAL)!=null;
    }
    private void stop(int delay) {
        if (meal!=null && meal.heldBy(this)) meal.release();
        meal=null;
        entityData.set(MODE,REST);
        getNavigation().stop();
        rest=delay;
    }
    private void evade(Vec3 source) {
        stop(Math.max(rest,70));
        entityData.set(MODE,FLEE);
        var away=position().subtract(source).multiply(1,0,1).normalize();
        var p=position().add(away.scale(9));
        getNavigation().moveTo(p.x,p.y,p.z,1.35);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (!level().isClientSide) evade(source.getSourcePosition()==null?position():source.getSourcePosition());
        return true;
    }
    private boolean clearPath(LivingEntity target) {
        // 低处气流不能穿过方块，黑暗、隐身和朝向不影响感知。
        return level().clip(new ClipContext(getBoundingBox().getCenter(),target.getBoundingBox().getCenter(),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()==HitResult.Type.MISS;
    }
    private void breathe(ServerLevel w,Vec3 end) {
        var from=getEyePosition();
        for (int i=1;i<=6;i++) {
            var q=from.lerp(end,i/6.);
            w.sendParticles(ParticleTypes.SNOWFLAKE,q.x,q.y,q.z,2,.06,.05,.06,.014);
        }
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        var w=(ServerLevel)level();
        if (wild && (tickCount==1 || tickCount%10==0)) weatherAllows=nightHunt(w) || storm(w,blockPosition());
        if (wild && !weatherAllows) {
            if (meal!=null) stop(50);
            if (++clear>=120 && !isPersistenceRequired() && !hasCustomName() && !isLeashed() && !isPassenger()) discard();
            return;
        }
        clear=0;
        if (rest>0) rest--;
        if (mode()==FLEE) {
            if (age()>=55) entityData.set(MODE,REST);
            return;
        }
        if (meal==null && getTarget() instanceof Player player && MiststarAggro.eligible(this,player)) return;
        if (tickCount%5==0) {
            for (var p:w.getEntitiesOfClass(Player.class,getBoundingBox().inflate(11))) {
                if (meal==null && MiststarAggro.eligible(this,p)) continue;
                if (p.isAlive() && !p.isSpectator() && !p.isCreative()
                        && distanceToSqr(p)<(p.isShiftKeyDown()?6.25:p.isSprinting()?121:49) && clearPath(p)) {
                    if (meal!=null && meal.heldBy(this)) Wildlife.award(p,"puff_rescue");
                    evade(p.position());
                    return;
                }
            }
        }
        if (meal==null) {
            if (rest>0 || tickCount%15!=0) return;
            meal=w.getEntitiesOfClass(SnowPuff.class,getBoundingBox().inflate(12,4,12),
                    m->m.wild() && !m.frozen() && clearPath(m)).stream()
                    .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
            if (meal==null) return;
            entityData.set(MODE,STALK);
            repath=0;
        }
        if (!meal.wild() || meal.level()!=w || distanceToSqr(meal)>225 || !clearPath(meal) ||
                meal.frozen() && !meal.heldBy(this)) { stop(36); return; }
        getLookControl().setLookAt(meal,50,40);
        double range=distanceToSqr(meal);
        if (mode()==STALK) {
            if (age()>150) { stop(60); return; }
            if (range>20.25) {
                if (--repath<=0) { getNavigation().moveTo(meal,1.03); repath=10; }
            } else {
                getNavigation().stop();
                entityData.set(MODE,BREATH);
            }
        } else if (mode()==BREATH) {
            if (range>36) { stop(42); return; }
            if (age()%4==0) breathe(w,meal.getBoundingBox().getCenter());
            if (age()>=24) {
                entityData.set(MODE,FEED);
                meal.encase(this);
                playSound(SoundEvents.GLASS_PLACE,.35f,.6f);
                repath=0;
            }
        } else if (mode()==FEED) {
            if (!meal.heldBy(this) || age()>75) { stop(60); return; }
            meal.lift(range<=1.82);
            if (range>1.82) {
                if (--repath<=0) { getNavigation().moveTo(meal,1.2); repath=6; }
            } else {
                getNavigation().stop();
                if (age()>=40) {
                    playSound(SoundEvents.GLASS_BREAK,.42f,.71f);
                    w.sendParticles(ParticleTypes.ITEM_SNOWBALL,meal.getX(),meal.getY()+.26,meal.getZ(),18,.2,.17,.2,.08);
                    meal.discard();
                    heal(4);
                    stop(500);
                }
            }
        }
    }
}
