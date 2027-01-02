package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class LongneckRaptor extends FlyingMob {
    static final String ID="longneck_raptor",DROP=ID+"_feather";
    static DeferredHolder<EntityType<?>, EntityType<LongneckRaptor>> TYPE;
    static final int PATROL=0,AIM=1,ESCAPE=2,FEED=3;
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(LongneckRaptor.class,EntityDataSerializers.INT);
    private IrrigatorDrake prey;
    private int hunt,rest;
    private Vec3 destination;
    private float focus,previous,wings=1,oldWings=1;
    private boolean narrow;
    float wings(float partial){return Mth.lerp(partial,oldWings,wings);}
    static void register(){
        TYPE=Wildlife.animal(ID,LongneckRaptor::new,.9375f,.9375f,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,22).add(Attributes.MOVEMENT_SPEED,.32));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    LongneckRaptor(EntityType<? extends LongneckRaptor> type,Level w){
        super(type,w);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){
        super.defineSynchedData(b);b.define(MODE,PATROL);
    }
    int mode(){return entityData.get(MODE);}
    private void mode(int value){entityData.set(MODE,value);}
    float focus(float partial){return Mth.lerp(partial,previous,focus);}
    @Override public void aiStep(){
        super.aiStep();previous=focus;
        if(level().isClientSide){
            oldWings=wings;
            narrow=!level().noCollision(this,getBoundingBox().expandTowards(getDeltaMovement().scale(3)).inflate(1.15,0,1.15));
            if(narrow)oldWings=wings=0;else wings=Math.min(1,wings+.15f);
        }
        focus=Mth.clamp(focus+(mode()==AIM?.12f:-.1f),0,1);
    }
    @Override public void addAdditionalSaveData(CompoundTag t){
        super.addAdditionalSaveData(t);t.putInt("HuntRest",rest);
    }
    @Override public void readAdditionalSaveData(CompoundTag t){
        super.readAdditionalSaveData(t);rest=Mth.clamp(t.getInt("HuntRest"),0,4800);
    }
    @Override public int getMaxSpawnClusterSize(){return 1;}
    static boolean shore(ServerLevelAccessor w,BlockPos p){
        return w.hasChunkAt(p) && w.getBiome(p).is(DrakeNook.ISLES)
            && p.getY()>=w.getSeaLevel() && p.getY()<=w.getSeaLevel()+38 && DrakeNook.coast(w,p);
    }
    static boolean habitat(EntityType<LongneckRaptor> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random){
        if(!w.hasChunkAt(p) || !w.isEmptyBlock(p))return false;
        if(reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION)return true;
        return shore(w,p) && w.canSeeSky(p) && w.getEntitiesOfClass(LongneckRaptor.class,new AABB(p).inflate(48),Entity::isAlive).isEmpty();
    }
    static boolean wild(IrrigatorDrake d){
        return d.isAlive() && !d.young() && !d.hasCustomName() && !d.isLeashed() && !d.isPassenger() && !d.isVehicle() && !d.isPersistenceRequired() && !d.isNoAi();
    }
    boolean surplus(ServerLevel w,IrrigatorDrake d){
        return wild(d) && w.getEntitiesOfClass(IrrigatorDrake.class,d.getBoundingBox().inflate(18),LongneckRaptor::wild).size()>2;
    }
    private void retreat(Vec3 from,int ticks){
        rest=Math.max(rest,ticks);prey=null;hunt=0;mode(ESCAPE);
        Vec3 away=position().subtract(from).multiply(1,0,1);
        if(away.lengthSqr()<.01)away=Vec3.directionFromRotation(0,getYRot());
        destination=position().add(away.normalize().scale(14)).add(0,4,0);
    }
    @Override public boolean hurt(DamageSource source,float damage){
        if(!super.hurt(source,damage))return false;
        if(level() instanceof ServerLevel && source.getEntity() instanceof LivingEntity enemy && mode()!=ESCAPE)
            retreat(enemy.position(),Math.max(rest,900));
        return true;
    }
    void flyTo(Vec3 point,double speed){
        var delta=point.subtract(position());
        if(horizontalCollision || isInWater())delta=delta.add(0,Math.abs(delta.y)+3,0);
        Vec3 v=getDeltaMovement().lerp(delta.normalize().scale(Math.min(delta.length(),speed)),.42);
        if(!level().hasChunkAt(BlockPos.containing(position().add(v))))v=Vec3.ZERO;
        if(v.horizontalDistanceSqr()>.00001){
            setYRot((float)Math.toDegrees(Math.atan2(-v.x,v.z)));setYBodyRot(getYRot());setYHeadRot(getYRot());
        }
        setDeltaMovement(v);move(MoverType.SELF,v);
    }
    void seek(ServerLevel w){
        if(!w.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING))return;
        double nearest=225;
        for(var d:w.getEntitiesOfClass(IrrigatorDrake.class,getBoundingBox().inflate(15),e->e.isAlive()&&!e.hasCustomName())){
            double dist=distanceToSqr(d);
            if((dist>=nearest && !d.young()) || !hasLineOfSight(d))continue;
            if(d.young() && dist<=25){
                int defenders=d.warnRaptor(w,this);
                if(defenders>=2){
                    retreat(d.position(),1200);
                    for(var player:w.players())if(!player.isSpectator() && player.distanceToSqr(this)<400 && player.hasLineOfSight(this))
                        Wildlife.award(player,"nook_guard");
                    return;
                }
                continue;
            }
            if(dist<nearest && wild(d) && shore(w,d.blockPosition())){prey=d;nearest=dist;}
        }
        if(prey!=null && surplus(w,prey)){hunt=80;mode(AIM);}else prey=null;
    }
    boolean strike(ServerLevel w,IrrigatorDrake d,boolean rain){
        if(rest>0 || !w.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING) || !surplus(w,d) || !hasLineOfSight(d))return false;
        double distance=distanceToSqr(d);
        if(distance>(rain?1.8:64))return false;
        Vec3 start=getEyePosition(),end=d.getEyePosition();
        if(w.getEntities(this,new AABB(start,end).inflate(.08),e->e instanceof LivingEntity && e!=d
                && e.getBoundingBox().inflate(.08).clip(start,end).isPresent()).size()>0)return false;
        if(!rain && distance>1.2){
            Vec3 muzzle=position().add(Vec3.directionFromRotation(0,getYRot()).scale(.99)).add(0,.73,0);
            if(w.clip(new ClipContext(start,muzzle,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()!=HitResult.Type.MISS
                    || w.clip(new ClipContext(muzzle,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()!=HitResult.Type.MISS)return false;
            for(int i=0;i<13;i++){
                var p=muzzle.lerp(end,i/13.);
                w.sendParticles(ParticleTypes.END_ROD,p.x,p.y,p.z,1,0,0,0,0);
            }
        }
        if(!d.hurt(w.damageSources().mobAttack(this),rain?7:4))return false;
        if(d.isAlive())d.addEffect(new MobEffectInstance(MobEffects.POISON,65,0),this);
        rest=4800;prey=null;hunt=0;
        if(!d.isAlive() && !d.isInWater() && d.onGround()){destination=d.position();mode(FEED);}
        else mode(PATROL);
        return true;
    }
    @Override public void travel(Vec3 input){
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if(!isEffectiveAi() || !(level() instanceof ServerLevel w))return;
        if(rest>0)rest--;
        if(mode()==ESCAPE || mode()==FEED){
            if(destination!=null && ++hunt<65){
                if(distanceToSqr(destination)>.5){flyTo(destination,mode()==ESCAPE?.45:.22);return;}
                if(mode()==FEED){setDeltaMovement(Vec3.ZERO);if(hunt==64)heal(2);return;}
            }
            mode(PATROL);hunt=0;
        }
        if(prey==null && rest==0 && (tickCount+getId())%40==0 && w.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)
                && shore(w,blockPosition()))seek(w);
        if(prey!=null){
            if(--hunt<=0 || prey.level()!=w || !wild(prey) || distanceToSqr(prey)>324 || !hasLineOfSight(prey)
                    || !w.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)
                    || (!shore(w,blockPosition()) || !shore(w,prey.blockPosition()))){
                retreat(prey.position(),240);return;
            }
            flyTo(prey.position(),.34);
            if(hunt<=69 && hunt%3==0 && shore(w,blockPosition()) && shore(w,prey.blockPosition()))
                strike(w,prey,LocalWeather.at(w,blockPosition()).rain() && LocalWeather.outdoors(w,blockPosition()));
            return;
        }
        double a=(tickCount+getId()*31)*.023;
        flyTo(position().add(7*Math.cos(a),Mth.clamp(w.getSeaLevel()+8-getY(),-3,3)+Math.sin(a),7*Math.sin(a)),.18);
    }
}
