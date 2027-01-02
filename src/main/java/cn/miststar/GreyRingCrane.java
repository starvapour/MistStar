package cn.miststar;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class GreyRingCrane extends PathfinderMob {
    static final String ID="grey_ring_crane", DROP=ID+"_plume";
    static final float WIDTH=.9375f, HEIGHT=.9375f;
    static final Vec3 NEST=new Vec3(.375,.75,9.75);
    static DeferredHolder<EntityType<?>, EntityType<GreyRingCrane>> TYPE;
    private static final EntityDataAccessor<Boolean> YOUNG=SynchedEntityData.defineId(GreyRingCrane.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> FLAP=SynchedEntityData.defineId(GreyRingCrane.class,EntityDataSerializers.BOOLEAN);
    private int grow,alarm,stage,timer,exercise,missingHost;
    private UUID home;
    private Vec3 aim;
    static void register() {
        TYPE=Wildlife.animal(ID,GreyRingCrane::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,7).add(Attributes.MOVEMENT_SPEED,.16));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    GreyRingCrane(EntityType<? extends GreyRingCrane> type,Level world) {
        super(type,world);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(YOUNG,false);
        b.define(FLAP,false);
    }
    @Override public boolean isBaby() { return entityData.get(YOUNG); }
    @Override public void setBaby(boolean young) {
        grow=young?24000:0;
        entityData.set(YOUNG,young);
    }
    @Override protected EntityDimensions getDefaultDimensions(Pose pose) {
        return isBaby()?EntityDimensions.scalable(.49f,.47f).withEyeHeight(.34f)
                :EntityDimensions.scalable(WIDTH,HEIGHT).withEyeHeight(.73f);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if(key==YOUNG) refreshDimensions();
    }
    boolean flapping() { return entityData.get(FLAP); }
    boolean startled() { return alarm>0; }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if(home!=null) tag.putUUID("CraneHost",home);
        tag.putInt("CraneGrow",grow);
        tag.putInt("CraneTrip",stage);
        tag.putInt("CraneTime",timer);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        home=tag.hasUUID("CraneHost")?tag.getUUID("CraneHost"):null;
        grow=Mth.clamp(tag.getInt("CraneGrow"),0,24000);
        entityData.set(YOUNG,grow>0);
        stage=Mth.clamp(tag.getInt("CraneTrip"),0,5);
        timer=Mth.clamp(tag.getInt("CraneTime"),0,400);
    }
    @Override public boolean removeWhenFarAway(double distance) { return home==null && distance>16384; }
    static double slopeHeight(Roost host,float partial) {
        double age=host.level().getGameTime()+host.getId()*17.0+partial;
        return host.calling()?NEST.y*(1+.065*Math.sin(age*.73+12*.35)):NEST.y;
    }
    private static Vec3 seat(Roost host) {
        return NEST.add(0,slopeHeight(host,0)-NEST.y+.0625+RoostGeometry.bob(host,0),0);
    }
    static Vec3 local(Roost host,Vec3 off) {
        return host.deck().add(off.yRot((float)Math.toRadians(-host.getYRot())));
    }
    static boolean habitat(EntityType<GreyRingCrane> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random) {
        return reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION && w.isEmptyBlock(p)
                && w.noCollision(type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5));
    }
    // Called once with the roost's existing auk colony. Never top up a harvested colony.
    static void family(ServerLevel w,Roost host) {
        if (!w.isWaterAt(host.blockPosition())) return;
        for(int i=0;i<2;i++) {
            var bird=TYPE.get().create(w);
            bird.home=host.getUUID();
            bird.setBaby(i==1);
            var site=local(host,i==0?new Vec3(1,7,9):seat(host));
            var p=BlockPos.containing(site);
            if(!w.hasChunkAt(p) || !w.isEmptyBlock(p)) continue;
            bird.moveTo(site.x,site.y,site.z,host.getYRot()+180,0);
            if(w.noCollision(bird)) w.addFreshEntity(bird);
        }
    }
    private void flee(Vec3 at) {
        alarm=isBaby()?16:50;
        var away=position().subtract(at).multiply(1,0,1).normalize();
        aim=position().add(away.scale(isBaby()?.45:8)).add(0,isBaby()?.14:4,0);
        exercise=0;
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if(!super.hurt(source,amount))return false;
        if(!level().isClientSide && isAlive()) flee(source.getSourcePosition()==null?position():source.getSourcePosition());
        return true;
    }
    static void herd(ServerLevel w,Vec3 place,Vec3 mouth) {
        if(!w.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) return;
        int n=0;
        for(var fish:w.getEntitiesOfClass(Baitfish.class,AABB.ofSize(place,7,8,7),
                f->f.isAlive() && f.isInWater() && !f.hasCustomName() && !f.fromBucket() && !f.isPersistenceRequired()
                        && !f.isLeashed() && !f.isPassenger() && !f.fleeing())) {
            var d=fish.position().subtract(mouth);
            if(d.lengthSqr()<1)continue;
            fish.scatter(fish.position().add(d));
            if(++n>=6)break;
        }
    }
    private void practice(ServerLevel w,Roost host) {
        var nest=local(host,seat(host));
        if(position().distanceToSqr(nest)>9) { exercise=0;aim=position().add(0,-.3,0);return; }
        if((tickCount+getId())%140==0)exercise=18;
        double hop=exercise>0?.24*Math.sin(Math.PI*exercise/18):0;
        aim=nest.add(0,hop,0);
        if(exercise>0 && --exercise==10) for(var p:w.players())
            if(!p.isSpectator() && p.distanceToSqr(this)<=36 && p.hasLineOfSight(this))Wildlife.award(p,"crane_hop");
    }
    private void voyage(ServerLevel w,Roost host) {
        var mouth=local(host,new Vec3(-26,2.7-Roost.HEIGHT,0));
        var offset=switch(stage) {
            case 0 -> new Vec3(1,8,7);
            case 1 -> new Vec3(-32,8,1);
            case 2 -> new Vec3(-31,-1,0);
            case 3 -> new Vec3(-31,8,0);
            case 4 -> new Vec3(1,8,8);
            default -> new Vec3(1.1,.78,9.8);
        };
        aim=local(host,offset);
        if(stage==2 && tickCount%12==0 && distanceToSqr(aim)<4) herd(w,position(),mouth);
        if(++timer>=400 || distanceToSqr(aim)<.8 && (stage==5?timer>180:stage!=2 || timer>135)) {
            timer=0;
            stage=(stage+1)%6;
        }
        if(host.calling() && (stage==1 || stage==2)) {stage=3;timer=0;}
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        var w=(ServerLevel)level();
        if(grow>0 && --grow==0) {
            var box=TYPE.get().getSpawnAABB(getX(),getY(),getZ());
            if(w.noCollision(this,box))setBaby(false); else grow=100;
        }
        var owner=home==null?null:w.getEntity(home);
        var host=owner instanceof Roost r && r.isAlive()?r:null;
        if(host!=null) missingHost=0;
        else if(home!=null && ++missingHost>200) home=null;
        if(alarm==0 && tickCount%16==0) {
            var stranger=w.getNearestPlayer(this,isBaby()?1.3:3.5);
            if(stranger!=null && !stranger.isShiftKeyDown() && !stranger.isSpectator() && hasLineOfSight(stranger)) flee(stranger.position());
        }
        if(alarm>0)alarm--;
        else if(host!=null) {
            if(isBaby())practice(w,host); else voyage(w,host);
        } else if(isBaby()) aim=position().add(0,-.2,0);
        else if(aim==null || tickCount%45==0 || horizontalCollision || verticalCollision) {
            var p=blockPosition();
            int depth=0;
            while(depth<6 && w.isEmptyBlock(p.below(depth+1)))depth++;
            aim=position().add(random.nextDouble()*8-4,2-depth+random.nextDouble(),random.nextDouble()*8-4);
        }
        entityData.set(FLAP,isBaby()?exercise>0 || startled():aim!=null && distanceToSqr(aim)>.1);
    }
    void flyTo(Vec3 point){ aim=point; }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if(!isEffectiveAi())return;
        var delta=isInWater()?new Vec3(0,.13,0):aim==null?Vec3.ZERO:aim.subtract(position());
        double max=isBaby()?.105:alarm>0?.31:.255;
        if(delta.lengthSqr()>max*max)delta=delta.normalize().scale(max);
        var v=getDeltaMovement().lerp(delta,isBaby()?.76:.39);
        if(!level().hasChunkAt(BlockPos.containing(position().add(v.scale(3))))) v=Vec3.ZERO;
        if(v.horizontalDistanceSqr()>.0001) {
            setYRot(Mth.approachDegrees(getYRot(),(float)Math.toDegrees(Math.atan2(-v.x,v.z)),22));
            yHeadRot=yBodyRot=getYRot();
        }
        setDeltaMovement(v);
        move(MoverType.SELF,v);
    }
}
