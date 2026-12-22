package cn.miststar;

import java.util.*;
import cn.miststar.weather.WeatherSample;
import static cn.miststar.weather.WeatherKind.*;
import net.minecraft.core.*;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.joml.Vector3f;

final class LacquerBorer extends PathfinderMob {
    static final String ID="lacquer_borer", DROP=ID+"_specimen";
    static final float WIDTH=.34f,HEIGHT=.30f;
    static DeferredHolder<EntityType<?>, EntityType<LacquerBorer>> TYPE;
    private static final EntityDataAccessor<Byte> FACE=SynchedEntityData.defineId(LacquerBorer.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> OPEN=SynchedEntityData.defineId(LacquerBorer.class,EntityDataSerializers.BOOLEAN);
    private static final DustParticleOptions[] INK={
            new DustParticleOptions(new Vector3f(.94f,.22f,.43f),.58f),
            new DustParticleOptions(new Vector3f(.18f,.85f,.83f),.55f),
            new DustParticleOptions(new Vector3f(.98f,.67f,.14f),.56f)};
    private BlockPos host;
    private int rest,display,seek;
    private float lip,lastLip;
    static void register() {
        TYPE=Wildlife.animal(ID,LacquerBorer::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,3).add(Attributes.MOVEMENT_SPEED,.1));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    LacquerBorer(EntityType<? extends LacquerBorer> type,Level w) { super(type,w); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(FACE,(byte)-1);
        b.define(OPEN,false);
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(1,new RandomStrollGoal(this,.67,60) {
            @Override public boolean canUse() { return host==null && super.canUse(); }
            @Override public boolean canContinueToUse() { return host==null && super.canContinueToUse(); }
        });
    }
    @Override public float getPickRadius() { return .09f; }
    @Override public boolean removeWhenFarAway(double distance) { return host==null; }
    Direction face() {
        int i=entityData.get(FACE);
        return i<0?null:Direction.from3DDataValue(i);
    }
    boolean showing() { return entityData.get(OPEN); }
    float lip(float t) { return Mth.lerp(t,lastLip,lip); }
    private static boolean wood(LevelReader w,BlockPos p) {
        return w.hasChunkAt(p) && w.getBlockState(p).is(Shore.block(Thunderwood.LOG));
    }
    private static boolean anchor(LevelReader w,BlockPos p) {
        return wood(w,p) || w.hasChunkAt(p) && w.getBlockState(p).is(Shore.block(DeadThunderwood.LOG));
    }
    boolean onDeadwood() {
        return host!=null && level().hasChunkAt(host) && level().getBlockState(host).is(Shore.block(DeadThunderwood.LOG));
    }
    static boolean vacant(ServerLevel w,BlockPos p) {
        return w.getEntitiesOfClass(LacquerBorer.class,new AABB(p).inflate(7),Entity::isAlive).isEmpty();
    }
    static boolean habitat(EntityType<LacquerBorer> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r) {
        return reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION && w.isEmptyBlock(p)
                && w.noCollision(type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5));
    }
    // One occasional roll per live leaf next to wood, never biome-wide spawning.
    static boolean emerge(ServerLevel w,BlockPos crown) {
        var state=w.getBlockState(crown);
        if (!PlanetEcology.nativeWorld(w) || !w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING) || !w.getBiome(crown).is(Stormlink.HOME)
                || !state.is(Shore.block(Thunderwood.LEAVES)) || state.getValue(LeavesBlock.PERSISTENT)
                || state.getValue(LeavesBlock.DISTANCE)!=1 || LocalWeather.ambient(w,crown.above()).thunder()
                || !vacant(w,crown)) return false;
        return fromBranch(w,crown);
    }
    static boolean fromBranch(ServerLevel w,BlockPos crown) {
        for(var d:Direction.values()) {
            var branch=crown.relative(d);
            if (wood(w,branch) && onBranch(w,branch)) return true;
        }
        return false;
    }
    static boolean onBranch(ServerLevel w,BlockPos branch) {
        for(var out:Direction.Plane.HORIZONTAL) {
            var q=branch.relative(out);
            if (!w.hasChunkAt(q) || !w.isEmptyBlock(q)) continue;
            var b=TYPE.get().create(w);
            if (b!=null && b.attach(branch,out)) return w.addFreshEntity(b);
        }
        return false;
    }
    static Vec3 perch(BlockPos log,Direction d) {
        return log.getCenter().add(Vec3.atLowerCornerOf(d.getNormal()).scale(.5+WIDTH*.5+.002)).add(0,-HEIGHT*.5,0);
    }
    boolean attach(BlockPos p,Direction d) {
        if (!d.getAxis().isHorizontal() || !anchor(level(),p) || !level().hasChunkAt(p.relative(d))
                || !level().isEmptyBlock(p.relative(d))) return false;
        var v=perch(p,d);
        if (!level().noCollision(this,getDimensions(getPose()).makeBoundingBox(v.x,v.y,v.z))) return false;
        host=p.immutable();
        entityData.set(FACE,(byte)d.get3DDataValue());
        getNavigation().stop();
        setDeltaMovement(Vec3.ZERO);
        setNoGravity(true);
        setPos(v.x,v.y,v.z);
        return true;
    }
    private void release() {
        host=null;
        entityData.set(FACE,(byte)-1);
        setNoGravity(false);
        seek=60;
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (host!=null) { tag.putLong("Branch",host.asLong());tag.putByte("Side",entityData.get(FACE)); }
        tag.putInt("JetRest",rest);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        rest=Math.clamp(tag.getInt("JetRest"),0,120);
        if (tag.contains("Branch") && tag.getByte("Side")>=2 && tag.getByte("Side")<=5) {
            host=BlockPos.of(tag.getLong("Branch"));
            entityData.set(FACE,tag.getByte("Side"));
            setNoGravity(true);
        } else release();
    }
    // Only logs physically joined to the struck endpoint carry this pulse.
    static void pulse(ServerLevel w,BlockPos source,WeatherSample weather) {
        if (!wood(w,source) || !weather.thunder()) return;
        boolean damage=weather.get(VORTEX)>0 && VORTEX.damageEntities.get()
                || weather.get(THUNDERHEAD)>0 && THUNDERHEAD.damageEntities.get()
                || weather.get(OCEAN_STORM)>0 && OCEAN_STORM.damageEntities.get();
        transmit(w,source,damage);
    }
    static void transmit(ServerLevel w,BlockPos source,boolean damage) {
        if (!wood(w,source)) return;
        var insects=w.getEntitiesOfClass(LacquerBorer.class,new AABB(source).inflate(8),b->b.host!=null && b.isAlive());
        if (insects.isEmpty()) return;
        var seen=new HashSet<BlockPos>();
        var todo=new ArrayDeque<BlockPos>();
        todo.add(source);
        seen.add(source);
        while (!todo.isEmpty() && seen.size()<96) {
            var q=todo.remove();
            for(var d:Direction.values()) {
                var next=q.relative(d);
                if (source.distManhattan(next)<=8 && !seen.contains(next) && wood(w,next)) {
                    seen.add(next);
                    todo.add(next);
                }
            }
        }
        for(var insect:insects) if (seen.contains(insect.host)) {
            w.sendParticles(ParticleTypes.ELECTRIC_SPARK,insect.getX(),insect.getY()+.1,insect.getZ(),4,.08,.09,.08,.01);
            if (damage) insect.hurt(w.damageSources().lightningBolt(),20);
        }
    }
    @Override public boolean hurt(DamageSource src,float amount) {
        if (!super.hurt(src,src.is(DamageTypes.LIGHTNING_BOLT)?Math.max(amount,20):amount)) return false;
        if (isAlive() && !level().isClientSide) {
            if (src.getSourcePosition()!=null) spray(src.getSourcePosition());
            if (host!=null) release();
        }
        return true;
    }
    void spray(Vec3 target) {
        if (rest>0 || !(level() instanceof ServerLevel w)) return;
        var start=getBoundingBox().getCenter();
        var diff=target.subtract(start);
        if (diff.lengthSqr()>9 || diff.lengthSqr()<.001) return;
        if (w.clip(new ClipContext(start,target,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()!=HitResult.Type.MISS) return;
        rest=120;
        display=17;
        entityData.set(OPEN,true);
        for(int i=1;i<=9;i++) {
            var v=start.add(diff.scale(i/10.));
            w.sendParticles(INK[i%3],v.x,v.y,v.z,2,.035,.04,.035,.006);
        }
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (rest>0) rest--;
        if (display>0 && --display==0) entityData.set(OPEN,false);
        if (host!=null) {
            if (!level().hasChunkAt(host)) return;
            if (!anchor(level(),host) || !level().isEmptyBlock(host.relative(face()))
                    || distanceToSqr(perch(host,face()))>.115) release();
            else if ((tickCount+getId())%42==0 && level() instanceof ServerLevel w) {
                var spot=getBoundingBox().getCenter().add(Vec3.atLowerCornerOf(face().getNormal()).scale(-.15));
                w.sendParticles(INK[random.nextInt(3)],spot.x,spot.y,spot.z,3,.04,.12,.04,.001);
            }
        } else if (--seek<=0) {
            seek=32;
            for(var d:Direction.Plane.HORIZONTAL) if (attach(blockPosition().relative(d),d.getOpposite())) break;
        }
        if (rest==0 && (tickCount+getId())%10==0) {
            var visitor=level().getNearestPlayer(this,2.15);
            if (visitor!=null && !visitor.isSpectator() && !visitor.isShiftKeyDown()) spray(visitor.getEyePosition());
        }
    }
    @Override public void travel(Vec3 input) {
        if (face()==null) super.travel(input);
        else {
            setDeltaMovement(Vec3.ZERO);
            if (host!=null && isEffectiveAi() && !showing()) {
                double y=perch(host,face()).y+.23*Math.sin((tickCount+getId()*19.)*.041);
                move(MoverType.SELF,new Vec3(0,Math.clamp(y-getY(),-.012,.012),0));
            }
        }
    }
    @Override public void tick() {
        super.tick();
        if (isAlive() && !level().isClientSide && face()==null && hasEffect(Conditions.shock()))
            hurt(damageSources().lightningBolt(),20);
        lastLip=lip;
        lip=Mth.approach(lip,showing()?1:0,.17f);
    }
}
