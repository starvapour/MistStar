package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class SkybridgeFlyer extends FlyingMob {
    static final String WEAVER="cloud_weaver",GLIDER="jixing_glider",FILM=WEAVER+"_refractive_film",VANE=GLIDER+"_steering_fin";
    static final int TRAVEL=0,SPIRAL=1,SWERVE=2,SLOWED=3;
    static final double MEMBRANE=6,AVOID=11;
    static DeferredHolder<EntityType<?>, EntityType<SkybridgeFlyer>> CLOUD,STAR;
    private static final EntityDataAccessor<Integer> MODE=SynchedEntityData.defineId(SkybridgeFlyer.class,EntityDataSerializers.INT);
    private final boolean weaver;
    private int escape;
    private Vec3 course=Vec3.ZERO;
    private double ceiling;
    private SkybridgeFlyer neighbour;
    private int study=-1;
    private int sweep;
    private final Vec3[] path=new Vec3[24];
    static void register() {
        CLOUD=Wildlife.animal(WEAVER,(type,w)->new SkybridgeFlyer(type,w,true),3.1875f,.75f,
                ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,20).add(Attributes.MOVEMENT_SPEED,.21));
        STAR=Wildlife.animal(GLIDER,(type,w)->new SkybridgeFlyer(type,w,false),2.875f,.625f,
                ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,12).add(Attributes.MOVEMENT_SPEED,.46));
        Wildlife.item(FILM,()->new Item(new Item.Properties()));
        Wildlife.item(VANE,Vane::new);
    }
    SkybridgeFlyer(EntityType<? extends SkybridgeFlyer> type,Level w,boolean weaver) {
        super(type,w);
        this.weaver=weaver;
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE,TRAVEL);
    }
    boolean weaving() { return weaver; }
    int mode() { return entityData.get(MODE); }
    int sweep() { return study>=0?(study==1?8:0):sweep; }
    boolean studyHidden() { return study==1; }
    void preview(int form) {
        if (isAddedToLevel()) return;
        study=form;
        entityData.set(MODE,form!=2?TRAVEL:weaver?SPIRAL:SLOWED);
    }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    static boolean habitat(EntityType<SkybridgeFlyer> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION || w.isOutsideBuildHeight(p)
                || !w.hasChunksAt(p.offset(-2,0,-2),p.offset(2,0,2))) return false;
        var box=type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        return w.noCollision(box) && !w.containsAnyLiquid(box);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        return w instanceof ServerLevelAccessor s && habitat((weaver?CLOUD:STAR).get(),s,reason,blockPosition(),random);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (!level().isClientSide) {
            escape=35;
            var from=source.getSourcePosition();
            if (from!=null) course=position().subtract(from).multiply(1,0,1).normalize();
        }
        return true;
    }
    @Override public void tick() {
        super.tick();
        if (!level().isClientSide) return;
        if (weaver) path[Math.floorMod(tickCount,path.length)]=position();
        else sweep=Math.clamp(sweep+(mode()==TRAVEL?1:-1),0,8);
    }
    Vec3 trail(int ago,float partial) {
        if (!isAddedToLevel()) return new Vec3(.002*ago*ago,.015*ago,.174*ago);
        if (ago==0) return Vec3.ZERO;
        int i=tickCount-ago;
        var a=path[Math.floorMod(i-1,path.length)];
        var b=path[Math.floorMod(i,path.length)];
        if (a==null || b==null || position().distanceToSqr(a)>36) return null;
        return a.lerp(b,partial).subtract(getPosition(partial));
    }
    static SkybridgeFlyer nearest(Entity e,int range) {
        SkybridgeFlyer candidate=null;
        double best=range*range;
        for (var m:e.level().getEntitiesOfClass(SkybridgeFlyer.class,e.getBoundingBox().inflate(range),
                a->a!=e && a.weaver && a.isAlive())) {
            double d=m.distanceToSqr(e);
            if (d<=best && m.hasLineOfSight(e)) { best=d;candidate=m; }
        }
        return candidate;
    }
    // 只模拟原文明确同域的两种来客，不对玩家、抛射物或其他生物施加位移。
    Vec3 choose(SkybridgeFlyer cloud,double climb) {
        double speed=weaver?.18:.63;
        int state=TRAVEL;
        Vec3 forward=course.lengthSqr()>.01?course:Vec3.directionFromRotation(0,getYRot());
        if (escape>0) { escape--;speed*=1.23;climb=.14; }
        if (cloud!=null && cloud!=this && cloud.weaver && cloud.level()==level() && cloud.isAlive()) {
            Vec3 gap=position().subtract(cloud.position());
            double d=gap.length();
            Vec3 away=gap.multiply(1,0,1).normalize();
            if (away.lengthSqr()<.1) away=forward;
            if (!weaver && d<=AVOID) {
                state=d<=MEMBRANE?SLOWED:SWERVE;
                speed=state==SLOWED?.12:.42;
                forward=away.yRot(state==SLOWED?.18f:.55f);
                if (state==SLOWED) climb=Math.clamp(climb,-.04,.04);
            } else if (weaver && d<15 && escape==0) {
                if (d<4) forward=away;
                else if (getId()>cloud.getId()) {
                    var target=cloud.course.lengthSqr()<.01?forward:cloud.course;
                    forward=target.add(away.scale(Math.clamp((5-d)*.09,-.75,.1))).normalize();
                }
                if (d>3.5 && level().getGameTime()%420<95) {
                    state=SPIRAL;
                    forward=forward.yRot(.075f);
                    climb=.073;
                }
            }
        }
        entityData.set(MODE,state);
        course=forward;
        return forward.scale(speed).add(0,climb,0);
    }
    boolean fly(Vec3 v) {
        var box=getBoundingBox().expandTowards(v);
        if (box.minY<level().getMinBuildHeight() || box.maxY>level().getMaxBuildHeight()
                || !level().hasChunksAt(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ))
                || !level().noCollision(this,box) || !isInWater() && level().containsAnyLiquid(box)) return false;
        if (v.horizontalDistanceSqr()>.0001) {
            setYRot((float)Math.toDegrees(Math.atan2(-v.x,v.z)));
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
        }
        move(MoverType.SELF,v);
        return true;
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi() || !(level() instanceof ServerLevel w)) return;
        setDeltaMovement(Vec3.ZERO);
        int age=tickCount+getId();
        if (tickCount==1 || age%24==0 || ceiling==0) {
            int h=w.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,getBlockX(),getBlockZ());
            ceiling=Math.min(w.getMaxBuildHeight()-2,h+(weaver?6:7));
            if (escape==0) course=course.yRot((random.nextFloat()-.5f)*(weaver?.47f:1.62f));
        }
        if (tickCount<=1 || age%5==0) neighbour=nearest(this,weaver?16:15);
        if (neighbour!=null && (neighbour.isRemoved() || neighbour.level()!=w || !hasLineOfSight(neighbour))) neighbour=null;
        if (weaver && (age%168==0 || age%168==31)) playSound(SoundEvents.PARROT_AMBIENT,.7f,age%168==0?.65f:.81f);
        var v=choose(neighbour,Math.clamp((ceiling-getY())*.08,-.105,.105));
        if (w.dimension()==Cocoon.KEY) {
            var p=BlockPos.containing(position().add(v.scale(10)));
            if (!Cocoon.island(p.getX(),p.getZ()) || getX()*getX()+getZ()*getZ()>27*27) {
                course=new Vec3(-getX(),0,-getZ()).normalize();
                v=course.scale(Math.min(v.horizontalDistance(),.32)).add(0,v.y,0);
            }
        }
        if (isInWater()) v=new Vec3(0,.14,0);
        if (!fly(v)) {
            course=course.yRot(2.19f);
            if (!fly(course.scale(.092))) fly(new Vec3(0,.08,0));
        }
    }
    private static final class Vane extends Item {
        Vane() { super(new Item.Properties()); }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player p,InteractionHand hand) {
            if (w instanceof ServerLevel && !p.isSpectator()) {
                var source=nearest(p,16);
                String key=source==null?"clear":source.distanceToSqr(p)<=MEMBRANE*MEMBRANE?"inside":"near";
                p.displayClientMessage(Component.translatable("message.miststar.jixing_"+key),true);
                p.getCooldowns().addCooldown(this,16);
                if (source!=null) Wildlife.award(p,"read_the_wind");
            }
            return InteractionResultHolder.sidedSuccess(p.getItemInHand(hand),w.isClientSide);
        }
    }
}
