package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.joml.Vector3f;

final class NightmareDrake extends FlyingMob implements Specimen.Animated {
    static final String ID="nightmare_drake",DROP=ID+"_observation";
    static final double RADIUS=18.46875,HEIGHT=18.9375,BASE=9;
    static final int FIRST=88,STEP=26,SLOTS=3;
    static final NightmareDrakeGeometry RIG=new NightmareDrakeGeometry();
    static final DustParticleOptions AZURE=new DustParticleOptions(new Vector3f(.10f,.62f,1),1.45f);
    private static final EntityDataAccessor<Integer> RAISE=SynchedEntityData.defineId(NightmareDrake.class,EntityDataSerializers.INT);
    static DeferredHolder<EntityType<?>, EntityType<NightmareDrake>> TYPE;
    private final Section[] parts=new Section[53];
    private LivingEntity enemy,locked;
    private Vec3 course=Vec3.ZERO,bolt,velocity;
    private int bolts,cooldown,retaliation,fixture=-1;
    private float lastScale=1;
    private double flightLevel;

    static void register() {
        TYPE=Wildlife.animal(ID,NightmareDrake::new,1.875f,2.375f,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,108).add(Attributes.ARMOR,15).add(Attributes.KNOCKBACK_RESISTANCE,1)
                .add(Attributes.MOVEMENT_SPEED,.26));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
        NeoForge.EVENT_BUS.addListener((FinalizeSpawnEvent event)->{
            if (event.getEntity() instanceof NightmareDrake e) {
                var center=e.position().add(0,BASE*e.getScale(),0);
                if (!allowed(event.getSpawnType()) || !room(e.level(),center,e)) event.setSpawnCancelled(true);
                else {
                    e.setPos(center);
                    e.align();
                }
            }
        });
    }
    NightmareDrake(EntityType<? extends NightmareDrake> type,Level w) {
        super(type,w);
        setNoGravity(true);
        int i=0;
        for (var bone:RIG.bones()) {
            if (bone.pair()<0) {
                var box=bone.boxes().getFirst();
                parts[i++]=new Section(this,bone.name(),0,(box.y()+box.h()*.5)/4,(box.z()+box.d()*.5)/4,
                        bone.name().equals("head")?2.47f:Math.max(.82f,box.w()/16f+.29f),box.h()/16f+.31f);
            } else {
                for (var box:bone.boxes()) if (box.finish().startsWith("wing"))
                    parts[i++]=new Section(this,bone.name(),(box.x()+box.w()*.5)/4,(box.y()+box.h()*.5)/4,
                            (box.z()+box.d()*.5)/4,Math.min(2.6f,Math.max(1.7f,box.d()/16f)),.77f);
            }
        }
        if (i!=parts.length) throw new IllegalStateException("Nightmare drake sections "+i);
        setId(ENTITY_COUNTER.getAndAdd(parts.length+1)+1);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {super.defineSynchedData(b);b.define(RAISE,0);}
    @Override public void setId(int id) {
        super.setId(id);
        if (parts!=null) for(int i=0;i<parts.length;i++) if (parts[i]!=null) parts[i].setId(id+i+1);
    }
    @Override public boolean isMultipartEntity() { return true; }
    @Override public Section[] getParts() { return parts; }
    @Override public boolean canBeLeashed(){return false;}
    @Override public boolean isPushable(){return false;}
    @Override public boolean isPushedByFluid(){return false;}
    @Override public boolean isPushedByFluid(net.neoforged.neoforge.fluids.FluidType type){return false;}
    @Override public boolean removeWhenFarAway(double distance){return false;}
    @Override public boolean shouldRenderAtSqrDistance(double d){return d<224*224;}
    @Override public AABB getBoundingBoxForCulling(){return volume(position(),getScale());}
    static final class Section extends PartEntity<NightmareDrake> {
        final int bone;
        final NightmareDrakeGeometry.V local;
        final float width,height;
        Section(NightmareDrake owner,String key,double x,double y,double z,float w,float h) {
            super(owner);bone=RIG.index(key);local=new NightmareDrakeGeometry.V(x,y,z);width=w;height=h;refreshDimensions();
        }
        @Override protected void defineSynchedData(SynchedEntityData.Builder b){}
        @Override protected void addAdditionalSaveData(CompoundTag t){}
        @Override protected void readAdditionalSaveData(CompoundTag t){}
        @Override public EntityDimensions getDimensions(Pose p){
            float k=getParent()==null?1:getParent().getScale();
            return EntityDimensions.scalable(Math.max(.1f,width*k),Math.max(.1f,height*k));
        }
        @Override public boolean isPickable(){return getParent().isAlive();}
        @Override public boolean is(Entity other){return this==other || getParent()==other;}
        @Override public boolean hurt(DamageSource source,float amount){return getParent().hurt(source,amount);}
    }
    void preview(int form) { if(!isAddedToLevel()) fixture=form; }
    @Override public void previewTick(int tick) {
        fixture=-1;
        int cur=entityData.get(RAISE),target=(tick/80)%2==1?32:0;
        entityData.set(RAISE,cur+Integer.signum(target-cur));
    }
    boolean raised() { return entityData.get(RAISE)>4; }
    double charge() { return fixture>=0?(fixture==1?1:0):entityData.get(RAISE)/32.; }
    double cycle(float partial) { return (level().getGameTime()%52+partial)/52.; }
    private Vec3 rotate(NightmareDrakeGeometry.V local) {
        return position().add(new Vec3(local.x(),local.y()-BASE,local.z()).scale(getScale())
                .yRot((180-getYRot())*Mth.DEG_TO_RAD));
    }
    Vec3 tip() { return rotate(RIG.world(RIG.index("back13"),new NightmareDrakeGeometry.V(0,-.65,6.5),RIG.frame(cycle(0),charge()))); }
    void align() {
        var rotations=RIG.frame(cycle(0),charge());
        for (var part:parts) {
            if (lastScale!=getScale()) part.refreshDimensions();
            var p=rotate(RIG.world(part.bone,part.local,rotations));
            part.xo=part.getX();part.yo=part.getY();part.zo=part.getZ();
            part.setPos(p.add(0,-part.getBbHeight()*.5,0));
        }
        lastScale=getScale();
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putDouble("PatrolHeight",flightLevel);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        flightLevel=tag.getDouble("PatrolHeight");
        align();
    }
    @Override public void tick(){super.tick();align();}
    static AABB volume(Vec3 p,double k) {
        double r=RADIUS*k,y=p.y-BASE*k;
        return new AABB(p.x-r,y,p.z-r,p.x+r,y+HEIGHT*k,p.z+r);
    }
    static boolean allowed(MobSpawnType reason) {
        return reason==MobSpawnType.SPAWN_EGG || reason==MobSpawnType.COMMAND || reason==MobSpawnType.DISPENSER;
    }
    static boolean room(LevelReader w,Vec3 p,NightmareDrake e) {
        var box=volume(p,e==null?1:e.getScale());
        return CanopyFanbackGiant.clear(w,box,e) && (!(w instanceof Level level)
                || level.getEntitiesOfClass(NightmareDrake.class,box.inflate(37,19,37),m->m!=e && m.isAlive()
                    && volume(m.position(),m.getScale()).intersects(box)).isEmpty());
    }
    static boolean habitat(EntityType<NightmareDrake> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos pos,RandomSource r){
        return allowed(reason) && room(w,Vec3.atBottomCenterOf(pos).add(0,BASE,0),null);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason){ return allowed(reason); }
    @Override public boolean checkSpawnObstruction(LevelReader w){return room(w,position(),this);}
    // The island's ordinary landing ring and the entrance below stay free. No ticket or immunity.
    boolean takeOff(ServerLevel w,Vec3 hook) {
        if (w.dimension()!=Cocoon.KEY || level()!=w || isAddedToLevel()) return false;
        for(int j=0;j<SLOTS;j++) {
            var p=new Vec3(.5,FIRST+STEP*j,.5);
            var box=volume(p,getScale());
            if (!room(w,p,this) || !w.getEntities(this,box.inflate(.35),Entity::isAlive).isEmpty()) continue;
            moveTo(p,(float)Math.toDegrees(Math.atan2(-hook.x,hook.z)),0);
            flightLevel=p.y;
            align();
            if (!w.addFreshEntity(this)) return false;
            for(int i=0;i<=18;i++){
                var point=hook.lerp(p,i/18.);
                w.sendParticles(AZURE,point.x,point.y,point.z,2,.13,.13,.13,0);
            }
            return true;
        }
        return false;
    }
    static boolean landingHeight(double y) {
        for(int j=0;j<SLOTS;j++) if(y==FIRST+j*STEP)return true;
        return false;
    }

    static boolean fastSignal(Player p) {
        return !p.isCreative() && !p.isSpectator() && p.isAlive() && p.isFallFlying()
                && !p.onGround() && p.getDeltaMovement().lengthSqr()>=1 && p.isHolding(Miststar.PDA.get());
    }
    private boolean eligible(LivingEntity target) {
        if (target==null || target==this || target.level()!=level() || !target.isAlive() || target.isRemoved()
                || target.isSpectator() || target instanceof Player p && p.isCreative() || level().getDifficulty()==Difficulty.PEACEFUL)
            return false;
        return distanceToSqr(target)<60*60 && CanopyFanbackGiant.loaded(level(),new AABB(getEyePosition(),target.getEyePosition())) && hasLineOfSight(target);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (source.getEntity() instanceof LivingEntity attacker && eligible(attacker)) {
            enemy=attacker;
            retaliation=100;
        }
        return true;
    }
    static boolean graze(LivingEntity target,LivingEntity source) {
        if (target.isHolding(Wildlife.get(DROP))) {
            if (target instanceof Player p) Wildlife.award(p,"pulse_guard");
            return false;
        }
        Conditions.shock(target,source,12);
        return true;
    }
    void launch(Vec3 goal) {
        bolt=tip();
        locked=enemy;
        velocity=goal.subtract(bolt).normalize().scale(2.8);
        bolts=28;
        cooldown=100;
        playSound(SoundEvents.TRIDENT_THUNDER.value(),.48f,1.5f);
    }
    private void stopPulse() {bolt=null;locked=null;}
    boolean flyingPulse() {return bolt!=null;}
    Vec3 pulsePoint() {return bolt;}
    void pulse(ServerLevel w) {
        if (bolt==null) return;
        Vec3 end=bolt.add(velocity);
        if (--bolts<0 || w.getDifficulty()==Difficulty.PEACEFUL || !CanopyFanbackGiant.loaded(w,new AABB(bolt,end).inflate(1.1))) {
            stopPulse();
            return;
        }
        var wall=w.clip(new ClipContext(bolt,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this));
        end=wall.getLocation();
        Vec3 stop=end;
        LivingEntity hit=null;
        for(var m:w.getEntitiesOfClass(LivingEntity.class,new AABB(bolt,end).inflate(.15),a->a!=this && a.isAlive()
                && !a.isSpectator() && !(a instanceof Player p && p.isCreative()))) {
            var b=m.getBoundingBox().inflate(.1);
            Vec3 point=b.contains(bolt)?bolt:b.clip(bolt,stop).orElse(null);
            if (point!=null) {stop=point;hit=m;}
        }
        for(int j=0;j<9;j++){
            var p=bolt.lerp(stop,j/9.);
            w.sendParticles(AZURE,p.x,p.y,p.z,1,.045,.045,.045,0);
        }
        if (hit!=null) {
            hit.hurt(damageSources().mobAttack(this),6);
            stopPulse();
            return;
        }
        if (wall.getType()==HitResult.Type.MISS && locked!=null && eligible(locked) && locked.getBoundingBox().inflate(1).clip(bolt,stop).isPresent()
                && locked.getBoundingBox().inflate(.1).clip(bolt,stop.add(velocity)).isEmpty()) {
            graze(locked,this);
            locked=null;
        }
        if (wall.getType()==HitResult.Type.MISS) bolt=end;
        else stopPulse();
    }
    private void hunt(ServerLevel w) {
        pulse(w);
        if (cooldown>0) cooldown--;
        if (retaliation>0) retaliation--;
        if (!eligible(enemy) || retaliation==0 && (!(enemy instanceof Player p) || !fastSignal(p))) enemy=null;
        if (enemy==null && cooldown==0 && tickCount%10==0 && retaliation==0)
            for(var p:w.players()) if(fastSignal(p) && eligible(p)) {enemy=p;break;}
        int lift=entityData.get(RAISE);
        if (enemy!=null && cooldown==0) {
            if (lift==0) playSound(SoundEvents.ENDER_DRAGON_GROWL,.42f,1.5f);
            if (lift==32) launch(enemy.getBoundingBox().getCenter());
            else entityData.set(RAISE,lift+1);
        } else if(lift>0) entityData.set(RAISE,Math.max(0,lift-2));
    }
    boolean fly(Vec3 v) {
        var box=volume(position(),getScale());
        if (!CanopyFanbackGiant.loaded(level(),box.expandTowards(v))) return false;
        AABB slab;
        if(v.y!=0) slab=CanopyFanbackGiant.slab(box,v.y,0);
        else if(v.z!=0) slab=v.z<0?CanopyFanbackGiant.slab(box,0,v.z)
                :new AABB(box.minX,box.minY,box.maxZ,box.maxX,box.maxY,box.maxZ+v.z);
        else slab=v.x>0?new AABB(box.maxX,box.minY,box.minZ,box.maxX+v.x,box.maxY,box.maxZ)
                :new AABB(box.minX+v.x,box.minY,box.minZ,box.minX,box.maxY,box.maxZ);
        if(!CanopyFanbackGiant.clear(level(),slab,this))return false;
        move(MoverType.SELF,v);
        return true;
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi() || !(level() instanceof ServerLevel w))return;
        setDeltaMovement(Vec3.ZERO);
        if (!CanopyFanbackGiant.loaded(w,volume(position(),getScale()))) return;
        hunt(w);
        if (flightLevel==0 || !Double.isFinite(flightLevel) || Math.abs(flightLevel-getY())>1.05)flightLevel=getY();
        if (course.lengthSqr()<.01)course=Vec3.directionFromRotation(0,getYRot());
        boolean island=w.dimension()==Cocoon.KEY;
        if (enemy!=null && cooldown==0) course=enemy.position().subtract(position()).multiply(1,0,1).normalize();
        else if (tickCount%45==0) course=course.yRot((random.nextFloat()-.5f)*1.4f);
        if (island && position().add(course.scale(2)).horizontalDistanceSqr()>9*9)
            course=new Vec3(-getX(),0,-getZ()).normalize().yRot(.65f);
        float yaw=(float)Math.toDegrees(Math.atan2(-course.x,course.z));
        setYRot(Mth.approachDegrees(getYRot(),yaw,4));
        setYBodyRot(getYRot());setYHeadRot(getYRot());
        double dy=Math.clamp(flightLevel+.86*Math.sin((tickCount+getId())*.022)-getY(),-.056,.056);
        if (Math.abs(dy)>.001)fly(new Vec3(0,dy,0));
        if (raised())return;
        Vec3 v=course.scale(island?.18:enemy!=null?.62:.3);
        if (Math.abs(v.x)>.001 && !fly(new Vec3(v.x,0,0)) || Math.abs(v.z)>.001 && !fly(new Vec3(0,0,v.z)))
            course=course.reverse();
    }
}
