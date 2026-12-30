package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;

final class StormBell extends WaterAnimal {
    static final String ID="bell_crown_drifter",THREAD=ID+"_observation";
    static final int QUIET=0,WARNING=1,PULSE=2,CHARGING=3;
    static final int REACH=12;
    private static final ResourceLocation MOUNTAIN=ResourceLocation.parse("miststar:xiankong_mountain");
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(StormBell.class,EntityDataSerializers.INT);
    private int reserve=6,delay=38,timer,animation,depart;
    private int lastMode=QUIET,releasedAt=-100;
    private int lastBolt=-20;
    private Vec3 course=Vec3.ZERO;

    StormBell(EntityType<? extends StormBell> type,Level level) {
        super(type,level);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE,QUIET);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key==MODE) {
            if (lastMode==CHARGING) releasedAt=tickCount;
            lastMode=mode();
            animation=tickCount;
        }
    }
    int mode() { return entityData.get(MODE); }
    int elapsed() { return tickCount-animation; }
    // 以实体的充能切换时刻为准，离开视野期间腕足也会完成回落。
    float lift(float partial) {
        return mode()==CHARGING?Mth.clamp((elapsed()+partial)/24,0,1)
                :Mth.clamp(1-(tickCount-releasedAt+partial)/24,0,1);
    }
    int charge() { return reserve; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public boolean isPushedByFluid(net.neoforged.neoforge.fluids.FluidType f) { return false; }
    @Override protected void pushEntities() {}
    @Override protected void handleAirSupply(int air) { setAirSupply(getMaxAirSupply()); }
    @Override public boolean canBeLeashed() { return false; }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(6,4,6).expandTowards(0,-REACH,0); }
    @Override public void addAdditionalSaveData(CompoundTag t) {
        super.addAdditionalSaveData(t);
        t.putInt("Reserve",reserve);
        t.putInt("Departure",depart);
        t.putInt("PulseDelay",delay);
    }
    @Override public void readAdditionalSaveData(CompoundTag t) {
        super.readAdditionalSaveData(t);
        if (t.contains("Reserve")) reserve=Math.clamp(t.getInt("Reserve"),0,6);
        depart=t.getInt("Departure");
        delay=Math.max(38,t.getInt("PulseDelay"));
    }
    static boolean pool(LevelReader w,BlockPos base) {
        for (int x=-4;x<=4;x+=2) for (int z=-4;z<=4;z+=2) {
            var p=base.offset(x,0,z);
            if (!w.hasChunkAt(p) || !w.isWaterAt(p) || !w.isWaterAt(p.above()) || !w.isWaterAt(p.below())
                    || !w.isEmptyBlock(p.above(2))) return false;
        }
        return true;
    }
    static boolean habitat(EntityType<StormBell> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        return p.getY()==w.getSeaLevel()-2 && w.canSeeSky(p.above(2)) && pool(w,p)
                && w.getEntitiesOfClass(StormBell.class,new AABB(p).inflate(96),Entity::isAlive).isEmpty();
    }
    static BlockPos surface(LevelReader w,BlockPos water) {
        if (!w.isWaterAt(water)) return null;
        int y=w.getHeight(Heightmap.Types.WORLD_SURFACE,water.getX(),water.getZ());
        var base=water.atY(y-2);
        return pool(w,base)?base:null;
    }
    @Override public boolean isInvulnerableTo(DamageSource source) {
        return source.is(DamageTypes.LIGHTNING_BOLT) || super.isInvulnerableTo(source);
    }
    @Override public void thunderHit(ServerLevel w,LightningBolt bolt) {
        if (reserve<6 && tickCount-lastBolt>10) { lastBolt=tickCount; replenish(w); }
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (!level().isClientSide && source.getSourcePosition()!=null)
            course=position().subtract(source.getSourcePosition()).multiply(1,0,1).normalize();
        return true;
    }
    private void phase(int next,int ticks) {
        timer=ticks;
        entityData.set(MODE,next);
    }
    private void replenish(ServerLevel w) {
        reserve++;
        w.sendParticles(ParticleTypes.ELECTRIC_SPARK,getX(),getY()+9,getZ(),18,1.5,1,1.5,.14);
        if (reserve==6) {
            phase(QUIET,0);
            depart=220;
            delay=120;
            course=course.reverse();
        }
    }
    private void attract(ServerLevel w) {
        // 同一束可视闪电只结算一次补能，不连带点燃附近方块
        var bolt=EntityType.LIGHTNING_BOLT.create(w);
        var hit=position().add(5.2,12.4,0);
        bolt.moveTo(hit);
        LunarWeather.visual(bolt);
        if (w.addFreshEntity(bolt)) { lastBolt=tickCount; replenish(w); }
    }
    private boolean storm(ServerLevel w) {
        if (!w.canSeeSky(blockPosition().above(2))) return false;
        if (w.isThundering() && w.isRainingAt(blockPosition().above(2))
                || LocalWeather.at(w,blockPosition().above(2)).thunder()) return true;
        if (cn.miststar.weather.WeatherKind.VORTEX.at(w.getGameTime())==0) return false;
        for (var dir:Direction.Plane.HORIZONTAL) {
            for (int i=0;i<=32;i+=16) {
                var p=blockPosition().relative(dir,i);
                if (w.hasChunkAt(p) && w.getBiome(p).is(MOUNTAIN)) return true;
            }
        }
        return false;
    }
    private boolean shore(ServerLevel w) {
        // 在附近已加载的海岸中找最近的一处，留出足够的水面转身
        for (int radius=6;radius<=30;radius+=4) for (int k=0;k<8;k++) {
            var toward=Vec3.directionFromRotation(0,45*k);
            var at=BlockPos.containing(position().add(toward.scale(radius)));
            if (w.hasChunkAt(at) && w.getBlockState(at.above()).isSolidRender(w,at.above())) {
                course=toward;
                return radius<=10;
            }
        }
        return false;
    }
    private boolean connected(LivingEntity e) {
        if (!e.isAlive() || !e.isInWater() || e.isSpectator() || e.isPassenger()) return false;
        if (e instanceof Player p) {
            if (p.isCreative() || level().getDifficulty()==Difficulty.PEACEFUL) return false;
        } else if (!(e instanceof WaterAnimal a) || a.getBbWidth()>1.25f || a.getBbHeight()>1.3f ||
                a.hasCustomName() || a.isPersistenceRequired() || a.isLeashed() || a instanceof Bucketable b && b.fromBucket()) return false;
        double below=getY()+2-e.getY();
        if (below<0 || below>REACH || e.position().subtract(position()).horizontalDistanceSqr()>100) return false;
        // 从主干下端向目标检查水体，陆堤和封闭鱼池能隔断电场
        Vec3 from=position().add(0,1,0),to=e.position();
        int length=(int)Math.ceil(from.distanceTo(to)*1.5);
        for (int i=0;i<length;i++) {
            var p=BlockPos.containing(from.lerp(to,i/(double)length));
            if (!level().hasChunkAt(p) || !level().isWaterAt(p)) return false;
        }
        return true;
    }
    private java.util.List<LivingEntity> nearby(ServerLevel w) {
        return w.getEntitiesOfClass(LivingEntity.class,new AABB(getX()-10,getY()+2-REACH,getZ()-10,
                getX()+10,getY()+2,getZ()+10),this::connected);
    }
    private void warn(ServerLevel w) {
        var fish=nearby(w);
        if (fish.isEmpty()) { delay=32; return; }
        phase(WARNING,40);
        playSound(SoundEvents.BEACON_POWER_SELECT,.85f,.5f);
        int count=0;
        for (var e:fish) {
            if (!(e instanceof Player) && count++>=12) continue;
            var pos=e.position();
            w.sendParticles(ParticleTypes.ELECTRIC_SPARK,pos.x,pos.y+.2,pos.z,5,.25,.18,.25,.04);
            if (e instanceof Player p) p.displayClientMessage(Component.translatable("bell.miststar.warning"),true);
            else e.setDeltaMovement(pos.subtract(position()).multiply(1,0,1).normalize().scale(.36));
        }
    }
    private void discharge(ServerLevel w) {
        reserve--;
        phase(PULSE,16);
        playSound(SoundEvents.TRIDENT_THUNDER.value(),.62f,1.55f);
        int victims=0;
        for (var e:nearby(w)) {
            if (!(e instanceof Player) && victims++>=12) continue;
            var p=e.position();
            w.sendParticles(ParticleTypes.ELECTRIC_SPARK,p.x,p.y+.25,p.z,9,.34,.3,.34,.12);
            boolean player=e instanceof Player;
            if (!player) e.setDeltaMovement(position().subtract(p).normalize().scale(.38));
            if (e.hurt(damageSources().mobAttack(this),player?4:8)) {
                Conditions.shock(e,this,38);
                if (!player && !e.isAlive()) heal(2);
            }
        }
        if (!w.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) return;
        var ribbon=((net.minecraft.world.item.BlockItem)Wildlife.get("ribbonweed")).getBlock();
        var anchor=((net.minecraft.world.item.BlockItem)Wildlife.get("anchorgrass")).getBlock();
        for (var q:BlockPos.withinManhattan(blockPosition(),3,4,3)) {
            if (!w.hasChunkAt(q)) continue;
            var block=w.getBlockState(q);
            if (block.is(ribbon) || block.is(anchor) || (block.is(Shore.block(SeafloorVelvet.ID))
                    && SeafloorVelvet.conductive(w,blockPosition(),q))) {
                w.destroyBlock(q.immutable(),false,this);
                break;
            }
        }
    }
    @Override protected void customServerAiStep() {
        if (!isInWater() || level().isWaterAt(blockPosition().above(2))) return;
        var w=(ServerLevel)level();
        if (delay>0) delay--;
        if (depart>0) depart--;
        if (timer>0) timer--;
        if (mode()==WARNING) {
            if (timer==0) discharge(w);
        } else if (mode()==PULSE) {
            if (timer==0) { phase(QUIET,0); delay=80; }
        } else if (mode()==CHARGING) {
            if (timer%35==0) {
                if (storm(w)) attract(w);
                else phase(QUIET,0);
            }
        } else if (reserve<=1 && depart==0 && tickCount%24==0 && shore(w) && storm(w)) {
            phase(CHARGING,210);
        } else if (reserve>0 && delay==0) warn(w);
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi() || mode()==CHARGING) return;
        // 水下放生的个体先上浮到水面
        if (level().isWaterAt(blockPosition().above(2))) {
            move(MoverType.SELF,new Vec3(0,.125,0));
            return;
        }
        if (!isInWater() || !level().isWaterAt(blockPosition().above())) {
            move(MoverType.SELF,new Vec3(0,-.13,0));
            return;
        }
        if (course.lengthSqr()<.01 || horizontalCollision || (tickCount%260==0 && reserve>1 && depart==0))
            course=Vec3.directionFromRotation(0,random.nextFloat()*360);
        var next=BlockPos.containing(position().add(course.scale(5)));
        if (!level().hasChunkAt(next) || !level().isWaterAt(next) || !level().isWaterAt(next.above())) {
            if (depart>0 || reserve>1) course=course.reverse();
            return;
        }
        var speed=mode()==WARNING?.018:depart>0?.11:.061;
        move(MoverType.SELF,course.scale(speed));
        setDeltaMovement(Vec3.ZERO);
    }
}
