package cn.miststar;

import cn.miststar.weather.WeatherKind;
import net.minecraft.core.*;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class BorderlandWisp extends FlyingMob {
    static final String ID="borderland_wisp", DROP=ID+"_observation";
    static final float WIDTH=1.88f,HEIGHT=1.62f;
    static DeferredHolder<EntityType<?>, EntityType<BorderlandWisp>> TYPE;
    private static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(BorderlandWisp.class,EntityDataSerializers.BYTE);
    private Vec3 home,aim;
    private int turn,dispersed,quiet;
    private float model,previous;
    static void register() {
        TYPE=Wildlife.animal(ID,BorderlandWisp::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,5).add(Attributes.MOVEMENT_SPEED,.08).add(Attributes.KNOCKBACK_RESISTANCE,1));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    BorderlandWisp(EntityType<? extends BorderlandWisp> t,Level w) {
        super(t,w);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE,(byte)0);
    }
    @Override public int getMaxSpawnClusterSize() { return 3; }
    @Override public boolean isPushable() { return false; }
    @Override public void push(Entity other) {}
    @Override public boolean removeWhenFarAway(double distance) { return true; }
    @Override protected int decreaseAirSupply(int air) { return air; }
    @Override public boolean isPushedByFluid() { return false; }
    boolean imitating() { return entityData.get(MODE)==1; }
    boolean scattered() { return entityData.get(MODE)==2; }
    float shape(float t) { return Mth.lerp(t,previous,model); }
    static boolean boundary(LevelReader w,BlockPos p) {
        if (!LocalWeather.nuclearRegion(w.getBiome(p))) return false;
        for(var dir:Direction.Plane.HORIZONTAL) {
            var q=p.relative(dir,16);
            if (w.hasChunkAt(q) && !LocalWeather.nuclearRegion(w.getBiome(q))) return true;
        }
        return false;
    }
    static boolean habitat(EntityType<BorderlandWisp> t,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r) {
        var box=t.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        if (!w.hasChunksAt(p.offset(-1,0,-1),p.offset(1,1,1)) || !w.noCollision(box) || w.containsAnyLiquid(box)) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        if (!PlanetEcology.nativeWorld(w.getLevel()) || WeatherKind.RADIATION.strength()<=0 || !w.canSeeSky(p)
                || p.getY()-w.getHeight(Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ())>14 || !boundary(w,p)) return false;
        if (w instanceof ServerLevel s && Clearspace.sheltered(s,p)) return false;
        return w.getEntitiesOfClass(BorderlandWisp.class,new AABB(p).inflate(24),Entity::isAlive).size()<5;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        return reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION
                || w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,reason,blockPosition(),random);
    }
    static boolean filters(ServerLevel w,BlockPos p) {
        var point=p.getCenter();
        for(var cloud:w.getEntitiesOfClass(BorderlandWisp.class,new AABB(p).inflate(3),e->e.isAlive() && !e.scattered())) {
            var center=cloud.getBoundingBox().getCenter();
            if (center.distanceToSqr(point)<=9 && w.clip(new ClipContext(center,point,ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE,cloud)).getType()==HitResult.Type.MISS) return true;
        }
        return false;
    }
    void scatter(Vec3 source,boolean blast) {
        var away=position().subtract(source).multiply(1,0,1);
        if (away.horizontalDistanceSqr()<.01) away=Vec3.directionFromRotation(0,getYRot());
        aim=position().add(away.normalize().scale(blast?6:1.5)).add(0,blast?4:.6,0);
        dispersed=blast?54:26;
        quiet=dispersed+28;
        entityData.set(MODE,(byte)2);
    }
    @Override public boolean hurt(DamageSource src,float amount) {
        if (!super.hurt(src,amount)) return false;
        if (!level().isClientSide && isAlive())
            scatter(src.getSourcePosition()==null?position():src.getSourcePosition(),src.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION));
        return true;
    }
    private boolean open(Vec3 q) {
        var p=BlockPos.containing(q);
        if (!level().hasChunkAt(p) || level().isOutsideBuildHeight(p.above())) return false;
        var box=getBoundingBox().move(q.subtract(position()));
        return level().noCollision(this,box) && !level().containsAnyLiquid(box);
    }
    void flyTo(Vec3 q) { aim=q; }
    private void drift() {
        turn=55+random.nextInt(61);
        for(int i=0;i<5;i++) {
            var q=home.add(random.nextDouble()*11-5.5,random.nextDouble()*5-2,random.nextDouble()*11-5.5);
            if (random.nextInt(7)==0) q=q.add(0,7,0);
            if (!open(q)) continue;
            if (PlanetEcology.nativeWorld(level()) && level().hasChunkAt(BlockPos.containing(home)) && LocalWeather.nuclearRegion(level().getBiome(BlockPos.containing(home)))
                    && !LocalWeather.nuclearRegion(level().getBiome(BlockPos.containing(q)))) continue;
            flyTo(q);
            return;
        }
        aim=home;
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (home==null || distanceToSqr(home)>24*24) home=position();
        if (quiet>0) quiet--;
        if (dispersed>0) {
            if (--dispersed>0) return;
            entityData.set(MODE,(byte)0);
            turn=0;
        }
        if ((tickCount+getId())%8==0 || turn<=0) {
            Player p=level().getNearestPlayer(this,9);
            if (p!=null && !p.isSpectator() && hasLineOfSight(p)) {
                if (quiet==0 && distanceToSqr(p)<3 && (p.isSprinting() || p.swinging)) {
                    scatter(p.position(),false);
                    return;
                }
                entityData.set(MODE,(byte)1);
                if (p.distanceToSqr(home)<11*11 && !horizontalCollision) {
                    var q=p.position().add(0,.12,0);
                    if (open(q)) { aim=q;turn=12; }
                }
            } else if (imitating()) {
                entityData.set(MODE,(byte)0);
                turn=0;
            }
        }
        if (--turn<=0 || (horizontalCollision || verticalCollision) && (tickCount+getId())%8==0) drift();
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi() || aim==null) return;
        var m=aim.subtract(position());
        double speed=scattered()?.128:imitating()?.059:.041;
        if (m.lengthSqr()>speed*speed) m=m.normalize().scale(speed);
        var v=getDeltaMovement().lerp(m,.2);
        if (v.horizontalDistanceSqr()>.0001) {
            float yaw=(float)Math.toDegrees(Math.atan2(-v.x,v.z));
            setYRot(Mth.approachDegrees(getYRot(),yaw,8));
            yHeadRot=yBodyRot=getYRot();
        }
        setDeltaMovement(v);
        move(MoverType.SELF,v);
    }
    @Override public void tick() {
        super.tick();
        previous=model;
        model=Mth.approach(model,imitating()?1:0,scattered()?.25f:.055f);
    }
}
