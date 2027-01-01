package cn.miststar;

import cn.miststar.weather.WeatherKind;
import net.minecraft.core.*;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.joml.Vector3f;

final class PrismBeetle extends PathfinderMob {
    static final String ID="prism_beetle",DROP=ID+"_crystal";
    static final float WIDTH=.203125f,HEIGHT=.125f,PERCHED=.203125f;
    static final int WINDUP=14,LOCKED=9,REST=640;
    static final ResourceKey<DamageType> BEAM_TYPE=ResourceKey.create(Registries.DAMAGE_TYPE,ResourceLocation.parse("miststar:prism_beam"));
    static DeferredHolder<EntityType<?>, EntityType<PrismBeetle>> TYPE;
    private static final ResourceLocation FOREST=ResourceLocation.parse("miststar:moonlight_forest"),
        RAINFOREST=ResourceLocation.parse("miststar:gulong_rainforest"),ISLES=ResourceLocation.parse("miststar:star_isles");
    private static final EntityDataAccessor<Direction> NORMAL=SynchedEntityData.defineId(PrismBeetle.class,EntityDataSerializers.DIRECTION);
    private static final EntityDataAccessor<Boolean> FOCUS=SynchedEntityData.defineId(PrismBeetle.class,EntityDataSerializers.BOOLEAN);
    private static final DustParticleOptions GLINT=new DustParticleOptions(new Vector3f(.32f,1f,.53f),.4f);
    private static final DustParticleOptions BEAM=new DustParticleOptions(new Vector3f(.015f,.95f,.32f),.25f);
    private int cooling,charge,thermal;
    private Vec3 bearing;
    private LivingEntity prey;
    private BlockPos bark;
    static void register(){
        TYPE=Wildlife.animal(ID,PrismBeetle::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
            .add(Attributes.MAX_HEALTH,1).add(Attributes.MOVEMENT_SPEED,.08));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    PrismBeetle(EntityType<? extends PrismBeetle> type,Level w){super(type,w);}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){
        super.defineSynchedData(b);b.define(NORMAL,Direction.UP);b.define(FOCUS,false);
    }
    Direction normal(){return entityData.get(NORMAL);}
    boolean focusing(){return entityData.get(FOCUS);}
    @Override protected EntityDimensions getDefaultDimensions(Pose pose){
        return normal()==Direction.UP ? super.getDefaultDimensions(pose)
                : EntityDimensions.scalable(WIDTH,PERCHED).withEyeHeight(PERCHED*.5f);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key){
        super.onSyncedDataUpdated(key);
        if(key==NORMAL)refreshDimensions();
    }
    boolean resting(){return cooling>0;}
    @Override public int getMaxSpawnClusterSize(){return 1;}
    @Override public float getPickRadius(){return .085f*getScale();}
    @Override public boolean removeWhenFarAway(double distance){return true;}
    @Override public void addAdditionalSaveData(CompoundTag t){
        super.addAdditionalSaveData(t);t.putInt("CrystalRest",cooling);
        if(bark!=null){t.putLong("BarkAnchor",bark.asLong());t.putInt("Face",normal().get3DDataValue());}
    }
    @Override public void readAdditionalSaveData(CompoundTag t){
        super.readAdditionalSaveData(t);
        cooling=Mth.clamp(t.getInt("CrystalRest"),0,REST);
        cancelAim();
        bark=null;
        entityData.set(NORMAL,Direction.UP);
        if(t.contains("BarkAnchor")){
            bark=BlockPos.of(t.getLong("BarkAnchor"));
            Direction facing=Direction.from3DDataValue(t.getInt("Face"));
            if(facing.getAxis().isHorizontal())entityData.set(NORMAL,facing);else bark=null;
        }
    }
    static boolean wood(LevelReader w,BlockPos log){
        return w.hasChunkAt(log) && w.getBlockState(log).is(BlockTags.LOGS);
    }
    static boolean habitat(EntityType<PrismBeetle> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r){
        if(!w.hasChunkAt(p) || !w.isEmptyBlock(p) || !w.noCollision(type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5)))return false;
        if(reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION)return true;
        var biome=w.getBiome(p);
        return (biome.is(FOREST)||biome.is(RAINFOREST)||biome.is(ISLES)) && p.getY()>=w.getSeaLevel()-3
            && w.getEntitiesOfClass(PrismBeetle.class,new AABB(p).inflate(22),Entity::isAlive).isEmpty()
            && BlockPos.findClosestMatch(p,4,4,q->wood(w,q)).isPresent();
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason){
        return reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION
            || w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,reason,blockPosition(),random);
    }
    private Vec3 perch(BlockPos trunk,Direction outward){
        return trunk.getCenter().add(Vec3.atLowerCornerOf(outward.getNormal()).scale(.5+getBbWidth()*.5+.001)).add(0,-PERCHED*getScale()*.5,0);
    }
    boolean grip(ServerLevel w,BlockPos trunk,Direction outward){
        if(!outward.getAxis().isHorizontal() || !wood(w,trunk) || !w.hasChunkAt(trunk.relative(outward))
                || !w.isEmptyBlock(trunk.relative(outward)))return false;
        var goal=perch(trunk,outward);
        var space=EntityDimensions.scalable(WIDTH,PERCHED).scale(getScale()).makeBoundingBox(goal);
        if(distanceToSqr(goal)>36 || !w.noCollision(this,space)
                || w.clip(new ClipContext(getEyePosition(),space.getCenter(),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()!=HitResult.Type.MISS)return false;
        cancelAim();
        bark=trunk.immutable();entityData.set(NORMAL,outward);setNoGravity(true);
        setPos(goal.x,goal.y,goal.z);setDeltaMovement(Vec3.ZERO);
        return true;
    }
    private void seek(ServerLevel w){
        for(BlockPos q:BlockPos.withinManhattan(blockPosition().above(),4,2,4)){
            if(!wood(w,q))continue;
            for(var dir:Direction.Plane.HORIZONTAL)if(grip(w,q,dir))return;
        }
    }
    Vec3 lens(){
        // 晶尖的偏心量也要随趴地和四种攀树朝向转动
        var tip=PrismBeetleGeometry.TIP;
        double unit=PrismBeetleGeometry.FIELD_SCALE*getScale()/16;
        if(normal()==Direction.UP){
            var forward=Vec3.directionFromRotation(0,getYRot());
            return position().add(forward.scale(-tip.z()*unit)).add(tip.x()*unit*forward.z,-tip.y()*unit,-tip.x()*unit*forward.x);
        }
        var out=Vec3.atLowerCornerOf(normal().getNormal());
        return getBoundingBox().getCenter().add(out.scale(-getBbWidth()*.5-tip.y()*unit))
                .add(-tip.x()*unit*out.z,-tip.z()*unit,tip.x()*unit*out.x);
    }
    private boolean huntable(LivingEntity e){
        if(!e.isAlive() || e==this || e instanceof PrismBeetle || e instanceof WheelfaceBeast || e.isSpectator() || e.level()!=level() || isAlliedTo(e)
                || level().getDifficulty()==Difficulty.PEACEFUL)return false;
        if(e instanceof Player p)return !p.isCreative() && MiststarAggro.allows(this,p);
        return e instanceof Mob m && !m.isBaby() && !m.isPassenger() && !m.isLeashed() && !m.hasCustomName()
            && !(m instanceof TamableAnimal) && !m.isPersistenceRequired() && m.getBbWidth()>=.23f
            && level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
    }
    static float power(double distance){return (float)Mth.clamp(15-1.2*distance,0,14);}
    static Vec3 limit(ServerLevel w,Entity source,Vec3 start,Vec3 end){
        Vec3 v=end.subtract(start);
        int steps=Math.max(1,(int)Math.ceil(v.length()*5));
        for(int i=0;i<=steps;i++)if(!w.hasChunkAt(BlockPos.containing(start.lerp(end,(double)i/steps))))
            return start.lerp(end,(double)Math.max(0,i-1)/steps);
        Vec3 dir=v.normalize(),p=start;
        for(int i=0;i<=3;i++){
            var hit=w.clip(new ClipContext(p,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,source));
            if(hit.getType()==HitResult.Type.MISS)return end;
            if(i==3 || !wood(w,hit.getBlockPos()))return hit.getLocation();
            var box=new AABB(hit.getBlockPos());
            var exit=box.clip(end,hit.getLocation().add(dir.scale(.00001)));
            if(exit.isEmpty())return hit.getLocation();
            p=exit.get().add(dir.scale(.0001));
            if(p.subtract(end).dot(dir)>=0)return end;
        }
        return p;
    }
    private void cancelAim(){
        prey=null;bearing=null;charge=0;entityData.set(FOCUS,false);
    }
    @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource source,float amount){
        if(!super.hurt(source,amount))return false;
        if(isEffectiveAi() && isAlive() && focusing()){
            cancelAim();
            cooling=Math.max(cooling,30);
        }
        return true;
    }
    private Vec3 aimAt(ServerLevel w,LivingEntity target,Vec3 start){
        var goal=target.position().add(0,target.getBbHeight()*.67,0);
        var ray=goal.subtract(start);
        if(ray.lengthSqr()>100 || ray.lengthSqr()<.00001)return null;
        if(normal()!=Direction.UP && ray.dot(Vec3.atLowerCornerOf(normal().getNormal()))<=0)return null;
        if(w.clip(new ClipContext(start,goal,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()!=HitResult.Type.MISS)return null;
        return ray;
    }
    private void lock(ServerLevel w){
        if(prey!=null || cooling>0)return;
        if(w.getDifficulty()==Difficulty.PEACEFUL)return;
        double best=Double.POSITIVE_INFINITY;
        Vec3 start=lens();
        for(var e:w.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(10),this::huntable)){
            if(prey instanceof Player && !(e instanceof Player))continue;
            var ray=aimAt(w,e,start);
            if(ray==null || (prey instanceof Player)==(e instanceof Player) && ray.lengthSqr()>=best)continue;
            prey=e;best=ray.lengthSqr();bearing=ray.normalize();charge=WINDUP;
        }
        if(prey!=null){
            entityData.set(FOCUS,true);
            playSound(SoundEvents.AMETHYST_BLOCK_CHIME,.8f,1.65f);
        }
    }
    boolean fire(ServerLevel w,Vec3 direction){
        if(cooling>0 || w.getDifficulty()==Difficulty.PEACEFUL || direction.lengthSqr()<.00001)return false;
        Vec3 start=lens(),end=limit(w,this,start,start.add(direction.normalize().scale(10)));
        LivingEntity target=null;
        for(var e:w.getEntitiesOfClass(LivingEntity.class,new AABB(start,end).inflate(.05),q->q!=this && q.isAlive() && !q.isSpectator())){
            var box=e.getBoundingBox();
            var pt=box.contains(start)?java.util.Optional.of(start):box.clip(start,end);
            if(pt.isPresent() && (target==null || start.distanceToSqr(pt.get())<start.distanceToSqr(end))){
                target=e;end=pt.get();
            }
        }
        cooling=REST;
        boolean hit=target!=null && huntable(target);
        if(hit){
            DamageSource source=new DamageSource(w.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                    .getHolderOrThrow(BEAM_TYPE),this);
            if(DayNightEcology.active(w)) ElectricCombat.strike(this,target,source,
                    Math.clamp(power(start.distanceTo(end)),3f,CombatTiers.damage(this)),25);
            else target.hurt(source,power(start.distanceTo(end)));
        }
        int points=Mth.ceil(start.distanceTo(end)*10);
        for(int i=0;i<=points;i++){
            var p=start.lerp(end,i/(double)Math.max(1,points));
            w.sendParticles(BEAM,p.x,p.y,p.z,1,0,0,0,0);
        }
        if(!hit && prey instanceof ServerPlayer player && huntable(player) && distanceToSqr(player)<144)
            Wildlife.award(player,"green_thread");
        cancelAim();
        return true;
    }
    @Override public void travel(Vec3 input){
        if(!isEffectiveAi() || !(level() instanceof ServerLevel w))return;
        if(cooling>0){
            if((tickCount+getId())%40==0){
                var weather=LocalWeather.at(w,blockPosition());
                thermal=weather.get(WeatherKind.TORNADO)>0 || weather.get(WeatherKind.VORTEX)>0?1:0;
            }
            cooling=Math.max(0,cooling-1-thermal);
        }
        if(bark!=null && (!wood(w,bark) || !w.hasChunkAt(bark.relative(normal())) || !w.isEmptyBlock(bark.relative(normal()))
                || distanceToSqr(perch(bark,normal()))>.0001)){
            bark=null;entityData.set(NORMAL,Direction.UP);setNoGravity(false);cancelAim();
        }
        if(bark==null && prey==null && (tickCount==1 || (tickCount+getId())%40==0))seek(w);
        if(bark!=null)setDeltaMovement(Vec3.ZERO);
        else{
            setNoGravity(false);
            super.travel(input);
            if(!onGround() || isInWaterOrBubble() || isPassenger()){
                if(prey!=null)cancelAim();
                return;
            }
        }
        if(cooling>0)return;
        if(prey==null && (tickCount==1 || (tickCount+getId())%4==0)){
            lock(w);
            if(prey!=null && DayNightEcology.active(w)){
                charge=15;
                ElectricCombat.warn(this,lens(),charge);
                return;
            }
        }
        if(prey==null)return;
        if(!huntable(prey)){cancelAim();return;}
        // 聚焦初段修正方向，晶体闪过后不再跟踪，保留横移避让的时间
        if(charge>LOCKED){
            var ray=aimAt(w,prey,lens());
            if(ray==null){cancelAim();return;}
            bearing=ray.normalize();
        }
        if(--charge==0)fire(w,bearing);
        else if(charge==LOCKED || charge%4==1){
            Vec3 p=lens();w.sendParticles(GLINT,p.x,p.y,p.z,charge==LOCKED?5:2,.018,.018,.018,0);
        }
        if(charge>0 && DayNightEcology.active(w))ElectricCombat.warn(this,lens(),charge);
    }
}
