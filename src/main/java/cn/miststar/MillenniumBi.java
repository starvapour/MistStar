package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

final class MillenniumBi extends FlyingMob implements Specimen.Animated {
    static final String ID="millennium_bi",DROP=ID+"_sea_silk";
    static final double RADIUS=7.4375,HALF=4.9375,BASE=4.0625,LIFT=.875,LAND_Y=72.75,ORBIT=18.5;
    static final int RANGE=24;
    static DeferredHolder<EntityType<?>, EntityType<MillenniumBi>> TYPE;
    private static final EntityDataAccessor<Integer> BOW=SynchedEntityData.defineId(MillenniumBi.class,EntityDataSerializers.INT);
    private final Piece[] parts=new Piece[34];
    private Vec3 course=Vec3.ZERO;
    private int wait,flight,study=-1;
    private float scale=1;
    private double cruise=Double.NaN;
    private boolean woven;

    static void register() {
        TYPE=Wildlife.animal(ID,MillenniumBi::new,2.4375f,1.75f,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,62).add(Attributes.KNOCKBACK_RESISTANCE,1).add(Attributes.MOVEMENT_SPEED,.19));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
        NeoForge.EVENT_BUS.addListener((FinalizeSpawnEvent event)->{
            if (event.getEntity() instanceof MillenniumBi visitor) {
                var p=visitor.position().add(0,BASE*visitor.getScale(),0);
                if (!allowed(event.getSpawnType()) || !room(visitor.level(),p,visitor)) event.setSpawnCancelled(true);
                else {visitor.setPos(p);visitor.align();}
            }
        });
    }
    MillenniumBi(EntityType<? extends MillenniumBi> type,Level w) {
        super(type,w);
        setNoGravity(true);
        int n=0;
        for(double z:new double[]{-6.42,-5.48,-4.46,-3.13,-1.74,1.74,3.17,4.48,5.65,6.55}) {
            float width=absWidth(z);
            parts[n++]=new Piece(this,-1,0,z,width,Math.min(1.92f,width));
        }
        for(int j=0;j<6;j++) for(int s:new int[]{-1,1}) for(int k=0;k<2;k++)
            parts[n++]=new Piece(this,j,s,k==0?.23:.72,j<4?1.48f:1.16f,1.08f);
        setId(ENTITY_COUNTER.getAndAdd(parts.length+1)+1);
    }
    private static float absWidth(double z) {
        return Math.abs(z)>6?.86f:Math.abs(z)>5?1.12f:Math.abs(z)>4?1.82f:2.4f;
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {super.defineSynchedData(b);b.define(BOW,0);}
    @Override public void setId(int id) {
        super.setId(id);
        if (parts!=null) for(int i=0;i<parts.length;i++) if (parts[i]!=null) parts[i].setId(id+i+1);
    }
    @Override public boolean isMultipartEntity() {return true;}
    @Override public Piece[] getParts() {return parts;}
    @Override public boolean canBeLeashed() {return false;}
    @Override public boolean isPushable() {return false;}
    @Override protected void pushEntities() {}
    @Override public boolean removeWhenFarAway(double distance) {return false;}
    @Override public boolean shouldRenderAtSqrDistance(double d) {return d<192*192;}
    @Override public AABB getBoundingBoxForCulling() {return envelope(position(),getScale());}
    static final class Piece extends PartEntity<MillenniumBi> {
        final int pair,side;
        final double reach;
        final float width,height;
        Piece(MillenniumBi m,int j,int s,double r,float w,float h) {
            super(m);pair=j;side=s;reach=r;width=w;height=h;refreshDimensions();
        }
        @Override protected void defineSynchedData(SynchedEntityData.Builder b) {}
        @Override protected void addAdditionalSaveData(CompoundTag t) {}
        @Override protected void readAdditionalSaveData(CompoundTag t) {}
        @Override public EntityDimensions getDimensions(Pose pose) {
            float k=getParent()==null?1:getParent().getScale();
            return EntityDimensions.scalable(Math.max(.1f,width*k),Math.max(.1f,height*k));
        }
        @Override public boolean isPickable() {return getParent().isAlive();}
        @Override public boolean is(Entity other) {return this==other || getParent()==other;}
        @Override public boolean hurt(DamageSource source,float amount) {return getParent().hurt(source,amount);}
    }
    void preview(int form) {if(!isAddedToLevel()) study=form;}
    @Override public void previewTick(int tick) {
        study=-1;
        int cur=entityData.get(BOW),target=(tick/80)%2==1?8:0;
        entityData.set(BOW,cur+Integer.signum(target-cur));
    }
    int phase() {return study>=0?(tickCount/3)&15:(int)((level().getGameTime()/3+getId())&15);}
    int bow() {return study>=0?(study==1?8:0):entityData.get(BOW);}
    Vec3 point(MillenniumBiShape.V p) {
        return position().add(new Vec3(p.x(),p.y()+LIFT,p.z()).scale(getScale()).yRot((180-getYRot())*Mth.DEG_TO_RAD));
    }
    void align() {
        int phase=phase(),angle=bow();
        for(var piece:parts) {
            if (scale!=getScale()) piece.refreshDimensions();
            var at=piece.pair<0?MillenniumBiShape.spine(piece.reach,angle)
                    :MillenniumBiShape.fin(piece.pair,piece.side,piece.reach,phase,angle);
            piece.xo=piece.getX();piece.yo=piece.getY();piece.zo=piece.getZ();
            piece.setPos(point(at).add(0,-piece.getBbHeight()*.5,0));
        }
        scale=getScale();
    }
    @Override public void tick() {super.tick();align();}
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("SilkShared",woven);
        tag.putDouble("Cruise",Double.isFinite(cruise)?cruise:getY());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        woven=tag.getBoolean("SilkShared");
        cruise=tag.getDouble("Cruise");
        align();
    }
    static AABB envelope(Vec3 p,double k) {
        double r=RADIUS*k,y=p.y-BASE*k;
        return new AABB(p.x-r,y,p.z-r,p.x+r,y+2*HALF*k,p.z+r);
    }
    static boolean allowed(MobSpawnType r) {
        return r==MobSpawnType.SPAWN_EGG || r==MobSpawnType.COMMAND || r==MobSpawnType.DISPENSER;
    }
    static boolean room(LevelReader w,Vec3 p,MillenniumBi e) {
        var box=envelope(p,e==null?1:e.getScale());
        return CanopyFanbackGiant.clear(w,box,e)
                && (!(w instanceof Level level) || level.getEntitiesOfClass(MillenniumBi.class,box.inflate(15,10,15),
                a->a!=e && a.isAlive() && envelope(a.position(),a.getScale()).intersects(box)).isEmpty());
    }
    static boolean habitat(EntityType<MillenniumBi> type,ServerLevelAccessor w,MobSpawnType r,BlockPos p,RandomSource random) {
        return allowed(r) && room(w,Vec3.atBottomCenterOf(p).add(0,BASE,0),null);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {return allowed(reason);}
    @Override public boolean checkSpawnObstruction(LevelReader w) {return room(w,position(),this);}

    boolean land(ServerLevel w,Vec3 hook) {
        if (w.dimension()!=Cocoon.KEY || w!=level() || isAddedToLevel()) return false;
        double heading=Math.atan2(hook.z,hook.x);
        // 只在岛面上方试探现有空域，避开岛心和上层的飞行来客
        for (int i=0;i<16;i++) {
            double a=heading+(i%2==0?1:-1)*((i+1)/2)*Math.PI/8;
            var p=new Vec3(ORBIT*Math.cos(a),LAND_Y,ORBIT*Math.sin(a));
            var box=envelope(p,getScale());
            if (!room(w,p,this) || !w.getEntities(this,box,Entity::isAlive).isEmpty()) continue;
            moveTo(p,(float)Math.toDegrees(a),0);
            cruise=p.y;
            align();
            if (!w.addFreshEntity(this)) return false;
            for(int k=1;k<=15;k++) {
                var at=hook.lerp(p,k/15.);
                w.sendParticles(ParticleTypes.END_ROD,at.x,at.y,at.z,1,.02,.03,.02,0);
            }
            return true;
        }
        return false;
    }

    boolean acknowledge(ServerPlayer p) {
        if (p.level()!=level() || !p.isAlive() || p.isSpectator() || !isAlive() || !isAddedToLevel() || flight>0 || wait>0
                || !p.isHolding(Miststar.PDA.get()) || p.distanceToSqr(this)>RANGE*RANGE || Survey.observed(p)!=this) return false;
        var to=p.position().subtract(position());
        if (to.horizontalDistanceSqr()<4) return false;
        course=to.multiply(1,0,1).normalize();
        wait=62;
        if (!woven) {
            woven=true;
            p.getInventory().placeItemBackInInventory(new ItemStack(Wildlife.get(DROP)));
        }
        Wildlife.award(p,"six_pairs");
        return true;
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (!level().isClientSide) {
            wait=0;flight=44;
            var p=source.getSourcePosition();
            if(p!=null)course=position().subtract(p).multiply(1,0,1).normalize();
        }
        return true;
    }
    boolean step(Vec3 move) {
        var box=envelope(position(),getScale());
        if (!CanopyFanbackGiant.loaded(level(),box.expandTowards(move))) return false;
        AABB slab;
        if (move.y!=0) slab=CanopyFanbackGiant.slab(box,move.y,0);
        else if (move.z!=0) slab=move.z<0?CanopyFanbackGiant.slab(box,0,move.z)
                :new AABB(box.minX,box.minY,box.maxZ,box.maxX,box.maxY,box.maxZ+move.z);
        else slab=move.x>0?new AABB(box.maxX,box.minY,box.minZ,box.maxX+move.x,box.maxY,box.maxZ)
                :new AABB(box.minX+move.x,box.minY,box.minZ,box.minX,box.maxY,box.maxZ);
        if (!CanopyFanbackGiant.clear(level(),slab,this)) return false;
        move(MoverType.SELF,move);
        return true;
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi() || !(level() instanceof ServerLevel w))return;
        setDeltaMovement(Vec3.ZERO);
        if (!CanopyFanbackGiant.loaded(w,envelope(position(),getScale()))) return;
        boolean island=w.dimension()==Cocoon.KEY;
        if (!Double.isFinite(cruise) || Math.abs(cruise-getY())>2)cruise=getY();
        if (course.horizontalDistanceSqr()<.001)course=Vec3.directionFromRotation(0,getYRot());
        if (flight>0) flight--;
        if (wait==0 && flight==0) {
            if (island) {
                double a=Math.atan2(getZ(),getX());
                var goal=new Vec3(ORBIT*Math.cos(a+.09),getY(),ORBIT*Math.sin(a+.09));
                course=goal.subtract(position()).normalize();
            } else if (tickCount%59==0) course=course.yRot(random.nextFloat()-.5f);
        }
        if (island && wait==0 && position().add(course.scale(1.2)).horizontalDistanceSqr()>20*20)
            course=new Vec3(-getX(),0,-getZ()).normalize();
        float yaw=(float)Math.toDegrees(Math.atan2(-course.x,course.z));
        setYRot(Mth.approachDegrees(getYRot(),yaw,wait>0?8:4));
        setYBodyRot(getYRot());setYHeadRot(getYRot());
        int angle=bow();
        if (wait>0) {
            wait--;
            if (Math.abs(Mth.wrapDegrees(yaw-getYRot()))<10 && angle<8 && wait>14)
                entityData.set(BOW,angle+1);
            else if (wait<=14 && angle>0) entityData.set(BOW,angle-1);
            return;
        }
        if(angle>0)entityData.set(BOW,angle-1);
        var shift=course.scale(flight>0?.145:.056);
        var next=position().add(shift);
        // A trailing visitor pauses when the one ahead is bowing. Leave room to separate again.
        if (!w.getEntitiesOfClass(MillenniumBi.class,envelope(next,getScale()).inflate(10),peer->{
            if (peer==this || !peer.isAlive()) return false;
            double separation=RADIUS*(getScale()+peer.getScale());
            var gap=next.subtract(peer.position());
            return Math.abs(gap.y)<HALF*(getScale()+peer.getScale()) && gap.horizontalDistanceSqr()<separation*separation
                    && gap.horizontalDistanceSqr()<position().subtract(peer.position()).horizontalDistanceSqr();
        }).isEmpty()) return;
        double dy=Math.clamp(cruise+.09*Math.sin((tickCount+getId())*.046)-getY(),-.018,.018);
        if (Math.abs(dy)>.001) step(new Vec3(0,dy,0));
        if (Math.abs(shift.x)>.001 && !step(new Vec3(shift.x,0,0)) || Math.abs(shift.z)>.001 && !step(new Vec3(0,0,shift.z)))
            course=course.reverse();
    }
}
