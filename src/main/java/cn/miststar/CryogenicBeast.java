package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class CryogenicBeast extends PathfinderMob {
    static final String ID="cryogenic_beast",FUR=ID+"_observation";
    static final float WIDTH=4.6875f,HEIGHT=3.625f;
    static DeferredHolder<EntityType<?>, EntityType<CryogenicBeast>> TYPE;
    private float heading;
    private int wary;
    private int study=-1;
    private static final EntityDataAccessor<Integer> EPOCH=SynchedEntityData.defineId(CryogenicBeast.class,EntityDataSerializers.INT);

    static void register() {
        TYPE=Wildlife.animal(ID,CryogenicBeast::new,WIDTH,HEIGHT,
                ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,84).add(Attributes.KNOCKBACK_RESISTANCE,1)
                    .add(Attributes.STEP_HEIGHT,.25).add(Attributes.MOVEMENT_SPEED,.012));
        Wildlife.item(FUR,()->new Item(new Item.Properties()));
        FlagSymbiont.register();
    }
    CryogenicBeast(EntityType<? extends CryogenicBeast> t,Level w) { super(t,w); }

    @Override public boolean canFreeze() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override protected boolean canRide(Entity e) { return false; }
    @Override public AABB getBoundingBoxForCulling() { return space(position(),getScale(),isVehicle()); }
    void preview(int form) { if (!isAddedToLevel()) study=form; }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(EPOCH,0);
    }
    @Override public void onAddedToLevel() {
        super.onAddedToLevel();
        if (!level().isClientSide) entityData.set(EPOCH,(int)level().getGameTime()-tickCount);
    }
    double phase(float partial) {
        if (study>=0) return study*120;
        int age=level().isClientSide && isAddedToLevel()?(int)level().getGameTime()-entityData.get(EPOCH):tickCount;
        return age+partial;
    }

    // 普通碰撞按躯干宽，安置和转向验算全部姿态的水平外接圆
    static AABB space(Vec3 foot,float scale,boolean riding) {
        double r=(riding?4.5:3.875)*scale;
        return new AABB(foot.x-r,foot.y,foot.z-r,foot.x+r,foot.y+(riding?4.25:HEIGHT)*scale,foot.z+r);
    }
    static boolean ground(LevelReader w,AABB box,Entity self) {
        if (!CanopyFanbackGiant.clear(w,box,self)) return false;
        var lo=BlockPos.containing(box.minX,box.minY-.01,box.minZ);
        var hi=BlockPos.containing(Math.nextDown(box.maxX),box.minY-.01,Math.nextDown(box.maxZ));
        for (var q:BlockPos.betweenClosed(lo,hi))
            if (!w.getBlockState(q).isFaceSturdy(w,q,Direction.UP)) return false;
        return true;
    }
    static boolean habitat(EntityType<CryogenicBeast> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        return CanopyFanbackGiant.allowed(reason) && ground(w,space(Vec3.atBottomCenterOf(p),1,false),null);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        return CanopyFanbackGiant.allowed(reason) && ground(w,space(position(),getScale(),false),this);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) { return ground(w,space(position(),getScale(),false),this); }
    static boolean berth(ServerLevel w,Mob mob) {
        boolean host=mob instanceof CryogenicBeast;
        if (!host && !(mob instanceof FlagSymbiont)) return true;
        var box=host ? space(mob.position(),mob.getScale(),false) : mob.getBoundingBox();
        if (box.intersects(-7,65,-7,8,72,8) || !ground(w,box,mob)) return false;
        return w.getEntitiesOfClass(LivingEntity.class,box.inflate(1.5),LivingEntity::isAlive).isEmpty();
    }

    static boolean warm(LivingEntity e) {
        if (!e.isAlive() || e.isSpectator() || e instanceof CryogenicBeast || e instanceof FlagSymbiont) return false;
        if (e instanceof Player p) return !p.isCreative() && !p.getOffhandItem().is(Wildlife.get(FUR));
        return e.isOnFire() || e.canFreeze() && e.getBbWidth()>=1.7 && e.getBbHeight()>=1.5;
    }
    // 根据实际蠕动的各段判断近身接触，保留面洞和毛裙空隙
    boolean touches(LivingEntity other) {
        var f=Vec3.directionFromRotation(0,getYRot());
        double dx=other.getX()-getX(),dz=other.getZ()-getZ(),s=getScale();
        double x=(f.x*dz-f.z*dx)/s,z=-(dx*f.x+dz*f.z)/s;
        double r=(other.getBbWidth()*.5+.035)/s,y=(other.getY()-getY())/s;
        for (var b:CryogenicBeastGeometry.pose(phase(0)))
            if (y<b.y1() && y+other.getBbHeight()/s>b.y0()
                    && Mth.square(x-Mth.clamp(x,b.x0(),b.x1()))+Mth.square(z-Mth.clamp(z,b.z0(),b.z1()))<r*r) return true;
        return false;
    }
    private void avoid(Vec3 p,int ticks) {
        heading=(float)Math.toDegrees(Math.atan2(p.x-getX(),getZ()-p.z));
        wary=ticks;
    }
    void sense(ServerLevel w) {
        LivingEntity nearest=null;
        LivingEntity contact=null;
        for (var e:w.getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(6,1,6),CryogenicBeast::warm)) {
            if (!hasLineOfSight(e)) continue;
            if (nearest==null || distanceToSqr(e)<distanceToSqr(nearest)) nearest=e;
            if (tickCount>=100 && distanceToSqr(e)<=49 && (contact==null || distanceToSqr(e)<distanceToSqr(contact))
                    && touches(e)) contact=e;
        }
        if (nearest!=null) {
            avoid(nearest.position(),60);
            w.sendParticles(ParticleTypes.SNOWFLAKE,getX(),getY()+getBbHeight(),getZ(),6,1.35,.14,1.35,.015);
        }
        if (contact!=null) exchange(contact);
    }
    void exchange(LivingEntity e) {
        if (e.canFreeze()) {
            Conditions.chill(e,this,60);
            e.hurt(damageSources().freeze(),2);
        }
        if (!hasEffect(MobEffects.FIRE_RESISTANCE) && !fireImmune()) hurt(damageSources().inFire(),2);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (source.getSourcePosition()!=null) avoid(source.getSourcePosition(),100);
        return true;
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        var w=(ServerLevel)level();
        if (tickCount==1) heading=getYRot();
        if ((tickCount+getId())%20==0) sense(w);
        if (!onGround() || !isAlive()) return;
        if (w.dimension()==Cocoon.KEY) {
            double radius=Math.hypot(getX()-.5,getZ()-.5);
            if (radius>22) { heading=(float)Math.toDegrees(Math.atan2(getX()-.5,.5-getZ())); wary=70; }
            if (radius<15) avoid(new Vec3(.5,getY(),.5),60);
        }
        if (wary>0) wary--;
        else if ((tickCount+getId())%420==0) heading+=random.nextFloat()*100-50;
        float yaw=Mth.approachDegrees(getYRot(),heading,wary>0?.65f:.17f);
        setYRot(yaw);
        setYHeadRot(yaw);
        setYBodyRot(yaw);
        if (Math.abs(Mth.wrapDegrees(heading-yaw))>65 || !isVehicle() && wary==0 && tickCount%480>335) return;
        // 每四刻积累一次位移，以免原版的极小速度阈值抹去慢行
        if (tickCount%4!=0) return;
        var step=Vec3.directionFromRotation(0,yaw).scale((wary>0?.010:.005)*(1+.35*Math.sin(tickCount*Math.PI/240)));
        var next=position().add(step);
        if (ground(w,space(next,getScale(),isVehicle()),this)) move(MoverType.SELF,step);
        else heading=yaw+130;
    }

    Vec3 mouth() { return position().add(Vec3.directionFromRotation(0,getYRot()).scale(3.85*getScale())); }
    @Override protected boolean canAddPassenger(Entity e) {
        return e instanceof FlagSymbiont sym && getPassengers().isEmpty() && sym.getScale()<=getScale()
                && CanopyFanbackGiant.clear(level(),space(position(),getScale(),true),this);
    }
    @Override protected Vec3 getPassengerAttachmentPoint(Entity rider,EntityDimensions size,float scale) {
        if (!(rider instanceof FlagSymbiont sym)) return super.getPassengerAttachmentPoint(rider,size,scale);
        var seat=CryogenicBeastGeometry.seat(phase(0),sym.climb());
        return Vec3.directionFromRotation(0,getYRot()).scale(seat[0]*getScale())
                .add(0,seat[1]*getScale(),0).add(rider.getVehicleAttachmentPoint(this));
    }
}
