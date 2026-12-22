package cn.miststar;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.*;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.DeferredHolder;

@EventBusSubscriber(modid="miststar")
final class PinnacleBird extends FlyingMob {
    // 翼展约 30.5 格，实体碰撞限定在躯干，翼尖不阻挡降落。
    static final float SIZE=3.5f;
    static final double JET_SIDE=1.16*SIZE,JET_Y=1.88*SIZE;
    static final String ID="pinnacle_bird",DROP=ID+"_feather";
    static final DeferredHolder<EntityType<?>, EntityType<PinnacleBird>> TYPE=Wildlife.animal(ID,PinnacleBird::new,2*SIZE-Wildlife.CLEARANCE,2.45f*SIZE,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,70).add(Attributes.ARMOR,20)
                    .add(Attributes.ARMOR_TOUGHNESS,8).add(Attributes.KNOCKBACK_RESISTANCE,.9));
    private static final ResourceLocation CORE=ResourceLocation.parse("miststar:core_wasteland");
    private static final ResourceLocation VAULT=ResourceLocation.parse("miststar:cloud_vault");
    private static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(PinnacleBird.class,EntityDataSerializers.BYTE);
    private static final byte CRUISE=0,GLIDE=1,FEED=2,STUN=3,CLIMB=4,PREPARE=5;
    private static final int REST=30*20,OPEN=24;
    private static final EntityDataAccessor<Float> LIFT=SynchedEntityData.defineId(PinnacleBird.class,EntityDataSerializers.FLOAT);
    private float lastLift;
    private int launchTick;
    private static final EntityDataAccessor<Integer> LAND_Y=SynchedEntityData.defineId(PinnacleBird.class,EntityDataSerializers.INT);
    private BlockPos home,ledge;
    private Vec3 approachStart,forward;
    private int approachTick,approachLength;
    private int groundedTicks;
    private float brake,oldBrake;
    private int delay=220,remaining,veer;
    private float wings=1,previous=1;
    private Vec3 velocity=Vec3.ZERO;
    // 负数留在矿场巡航，正数倒计时，零沿固定航向飞离
    private int orbitTicks=-1;
    private float bearing;

    private PinnacleBird(EntityType<? extends PinnacleBird> type,Level world) {
        super(type,world);
        setNoGravity(true);
    }
    static void register() { Wildlife.item(DROP,PinnacleFeather::new); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MODE,CRUISE);
        builder.define(LIFT,0f);
        builder.define(LAND_Y,0);
    }
    @Override public boolean canBeLeashed() { return false; }
    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(80); }
    private byte mode() { return entityData.get(MODE); }
    boolean jetting() { return isAlive() && (mode()==CRUISE || mode()==CLIMB); }
    boolean preparing() { return mode()==PREPARE; }
    float liftAngle(float partial) { return Mth.lerp(partial,lastLift,entityData.get(LIFT)); }
    Vec3 exhaust(float partial) {
        float pitch=climbing()?Math.max(82,liftAngle(partial)):liftAngle(partial);
        return Vec3.directionFromRotation(-pitch,getYRot()).reverse();
    }
    Vec3 nozzleCenter(float partial,float yaw) {
        double angle=Math.toRadians(liftAngle(partial));
        double pivot=1.5*SIZE,up=JET_Y-pivot,front=.26*SIZE;
        return getPosition(partial).add(0,pivot+up*Math.cos(angle)+front*Math.sin(angle),0)
                .add(Vec3.directionFromRotation(0,yaw).scale(front*Math.cos(angle)-up*Math.sin(angle)));
    }
    boolean climbing() { return mode()==CLIMB; }
    @Override public boolean shouldRenderAtSqrDistance(double dist) { return dist<320*320; }
    boolean feeding() { return mode()==FEED; }
    float braking(float partial) { return Mth.lerp(partial,oldBrake,brake); }
    float grounded(float partial) { return feeding()?Math.max(0,groundedTicks-1+partial):0; }
    float spread(float partial) { return Mth.lerp(partial,previous,wings); }

    @SubscribeEvent public static void crossing(PlayerTickEvent.Post event) {
        var player=event.getEntity();
        if (!(player.level() instanceof ServerLevel w) || player.isSpectator() || player.tickCount%600!=0
                || !PlanetEcology.nativeWorld(w) || !w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || w.random.nextInt(3)!=0) return;
        var p=player.blockPosition().offset(w.random.nextInt(65)-32,0,w.random.nextInt(65)-32);
        if (!w.hasChunkAt(p)) return;
        var ground=w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,p);
        boolean core=w.getBiome(ground).is(CORE);
        if (!core && w.random.nextInt(10)!=0) return;
        int turns=core ? (w.random.nextInt(5)==0?0:-1) : (w.random.nextInt(4)==0?300+w.random.nextInt(301):0);
        double dx=player.getX()-p.getX()-.5,dz=player.getZ()-p.getZ()-.5;
        float yaw=turns==0 && dx*dx+dz*dz>1
                ? (float)Math.toDegrees(Math.atan2(-dx,dz))+w.random.nextFloat()*30-15 : w.random.nextFloat()*360;
        trySpawn(w,p,turns,yaw);
    }

    static PinnacleBird trySpawn(ServerLevel w,BlockPos p) {
        return trySpawn(w,p,-1,w.random.nextFloat()*360);
    }

    private static PinnacleBird trySpawn(ServerLevel w,BlockPos p,int turns,float yaw) {
        if (!PlanetEcology.nativeWorld(w) || !w.hasChunksAt(p.offset(-16,0,-16),p.offset(16,0,16))) return null;
        int ground=w.getHeight(Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ());
        int y=Math.max(216,ground+120)+6;
        while (y<w.getMaxBuildHeight()-12 && !w.getBiome(p.atY(y)).is(VAULT)) y+=4;
        if (y>=w.getMaxBuildHeight()-12 || !w.getEntitiesOfClass(PinnacleBird.class,new AABB(p.atY(y)).inflate(144,w.getHeight(),144)).isEmpty())
            return null;
        var bird=TYPE.get().create(w);
        bird.home=p.atY(y);
        bird.moveTo(Vec3.atBottomCenterOf(bird.home),yaw,0);
        bird.orbitTicks=turns;
        bird.bearing=yaw;
        if (!w.noCollision(bird,bird.getBoundingBox().inflate(12,1,12))) return null;
        return w.addFreshEntity(bird)?bird:null;
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (home!=null) tag.putLong("Flyway",home.asLong());
        tag.putInt("ForageDelay",delay);
        if (orbitTicks>=0) {
            tag.putInt("OrbitTicks",orbitTicks);
            tag.putFloat("PassageYaw",bearing);
        }
        if (feeding() || preparing()) tag.putInt("GroundTime",feeding()?remaining+OPEN:remaining);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        orbitTicks=tag.contains("OrbitTicks")?tag.getInt("OrbitTicks"):-1;
        bearing=tag.getFloat("PassageYaw");
        if (tag.contains("Flyway")) {
            home=BlockPos.of(tag.getLong("Flyway"));
            int rest=tag.getInt("GroundTime");
            if (rest>0) {
                entityData.set(MODE,rest>OPEN?FEED:PREPARE);
                remaining=rest>OPEN?rest-OPEN:rest;
            } else if (getY()<home.getY()-5) ascend();
        }
        delay=Math.max(delay,tag.getInt("ForageDelay"));
    }

    private void settle() {
        entityData.set(MODE,FEED);
        remaining=REST;
        ledge=null;
        veer=0;
        velocity=Vec3.ZERO;
    }

    private void ascend() {
        launchTick=0;
        entityData.set(MODE,CLIMB);
        ledge=null;
        remaining=12;
        delay=1000+random.nextInt(600);
    }

    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (!level().isClientSide && isAlive() && !feeding() && !preparing()) {
            ascend();
            if (source.is(net.minecraft.world.damagesource.DamageTypes.LIGHTNING_BOLT)) {
                entityData.set(MODE,STUN);
                remaining=14;
            }
        }
        return true;
    }

    // 核大陆的裸岩代表天然矿场，仅在落脚点宽敞时降落
    private boolean mineral(ServerLevel w,BlockPos p) {
        var floor=w.getBlockState(p.below());
        return w.getBiome(p).is(CORE) && (floor.is(BlockTags.BASE_STONE_OVERWORLD) || floor.is(BlockTags.DIRT)
                || floor.is(net.minecraft.world.level.block.Blocks.BASALT) || floor.is(net.minecraft.world.level.block.Blocks.BLACKSTONE));
    }

    private void seekLedge(ServerLevel w) {
        delay=160;
        for (var column:BlockPos.spiralAround(blockPosition(),6,net.minecraft.core.Direction.EAST,net.minecraft.core.Direction.SOUTH)) {
            if (!w.hasChunksAt(column.offset(-4,0,-4),column.offset(4,0,4))) continue;
            var p=w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,column);
            if (!mineral(w,p) || !w.noCollision(this,getBoundingBox().move(Vec3.atBottomCenterOf(p).subtract(position())))) continue;
            ledge=p;
            entityData.set(LAND_Y,p.getY());
            approachStart=position();
            forward=Vec3.directionFromRotation(0,getYRot());
            approachTick=0;
            approachLength=Math.max(90,(int)Math.ceil((getY()-p.getY())*1.65));
            entityData.set(MODE,GLIDE);
            return;
        }
    }

    private Vec3 flight(ServerLevel w) {
        var route=Vec3.atBottomCenterOf(home);
        if (mode()==STUN) {
            if (--remaining>0) return new Vec3(0,-.16,0);
            ascend();
        }
        if (feeding() || preparing()) {
            // 以实际脚下支撑判断，避免天气、着地碰撞或非矿场的调试召唤打断停留。
            if (w.noCollision(this,getBoundingBox().move(0,-.08,0))) ascend();
            else if (feeding()) {
                if (remaining%90==20 && mineral(w,blockPosition())) {
                    playSound(SoundEvents.STONE_BREAK,.8f,.75f);
                    var beak=position().add(Vec3.directionFromRotation(0,getYRot()).scale(5));
                    w.sendParticles(ParticleTypes.POOF,beak.x,getY()+.25,beak.z,12,.8,.2,.8,.05);
                    heal(2);
                }
                if (--remaining==0) {
                    entityData.set(MODE,PREPARE);
                    remaining=OPEN;
                    playSound(SoundEvents.PHANTOM_SWOOP,2,1.6f);
                }
                return Vec3.ZERO;
            } else if (--remaining>0) return Vec3.ZERO;
            else ascend();
        }
        if (tickCount%20==0 && getY()<home.getY()+4 && mode()!=CLIMB && LocalWeather.at(w,blockPosition()).thunder()) ascend();
        if (mode()==CRUISE && orbitTicks<0 && --delay<=0) seekLedge(w);
        if (mode()==GLIDE) {
            if (!w.hasChunkAt(ledge) || !mineral(w,ledge)) ascend();
            else {
                var down=Vec3.atBottomCenterOf(ledge).subtract(position());
                if (down.lengthSqr()<.01 && approachTick>=approachLength-1) {
                    playSound(SoundEvents.IRON_GOLEM_STEP,2,.58f);
                    w.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK,w.getBlockState(ledge.below())),
                            getX(),getY()+.15,getZ(),40,2,.13,1.4,.12);
                    settle();
                    return down;
                }
                // 沿当前航向盘旋一圈下降，末段降低水平和垂直速度，脚爪先接触地面。
                double t=Math.min(1,++approachTick/(double)approachLength);
                double progress=t+t*t-t*t*t;
                double turn=2*Math.PI*progress;
                double radius=Math.min(19,approachLength*.09);
                var goal=approachStart.lerp(Vec3.atBottomCenterOf(ledge),t*t*(3-2*t))
                        .add(forward.scale(radius*Math.sin(turn)))
                        .add(forward.cross(new Vec3(0,1,0)).scale(radius*(1-Math.cos(turn))));
                return goal.subtract(position());
            }
        }
        if (mode()==CLIMB) {
            launchTick++;
            if ((remaining>0 || getY()<home.getY()-1) && getY()<w.getMaxBuildHeight()-12) {
                if (remaining>0) remaining--;
                return new Vec3(0,Math.min(.88,.55+.03*launchTick),0);
            }
            entityData.set(MODE,CRUISE);
        }
        if (orbitTicks>0 && --orbitTicks==0) bearing=getYRot();
        if (orbitTicks==0) {
            double height=Mth.clamp((route.y-getY())*.06,-.3,.3);
            return Vec3.directionFromRotation(0,bearing).scale(1.16).add(0,height,0);
        }
        double phase=(tickCount+getId()*71)*.021;
        var waypoint=route.add(38*Math.cos(phase),3*Math.sin(phase*2),38*Math.sin(phase));
        return waypoint.subtract(position()).normalize().scale(.92);
    }

    @Override public void aiStep() {
        super.aiStep();
        if (!level().isClientSide) return;
        previous=wings;
        lastLift=Mth.lerp(.45f,lastLift,entityData.get(LIFT));
        groundedTicks=feeding()?groundedTicks+1:0;
        oldBrake=brake;
        float target=mode()==GLIDE ? Mth.clamp((float)(24+entityData.get(LAND_Y)-getY())/21,0,1) : 0;
        brake=Mth.lerp(.32f,brake,target);
        wings=Mth.clamp(wings+(feeding() ? (groundedTicks<8?0:-.045f) : mode()==STUN?-.07f:.065f),0,1);
        if (mode()==CLIMB || mode()==CRUISE && tickCount%5==0) {
            var left=Vec3.directionFromRotation(0,getYRot()+90).scale(JET_SIDE);
            var plume=exhaust(1).scale(climbing()?1.15:.17);
            for (int side=-1;side<=1;side+=2) {
                var vent=nozzleCenter(1,getYRot()).add(left.scale(side));
                for (int n=0;n<(climbing()?4:1);n++) {
                    var point=vent.add(plume.scale(n*.8));
                    level().addParticle(ParticleTypes.CLOUD,point.x,point.y,point.z,plume.x,plume.y,plume.z);
                }
            }
        }
    }

    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi()) return;
        var w=(ServerLevel)level();
        if (home==null) {
            int ground=w.getHeight(Heightmap.Types.MOTION_BLOCKING,getBlockX(),getBlockZ());
            home=blockPosition().atY(Math.min(w.getMaxBuildHeight()-12,Math.max(222,ground+126)));
            if (!w.noCollision(this,getBoundingBox().move(0,-.08,0))) {
                settle();
                setDeltaMovement(Vec3.ZERO);
                return;
            }
            else if (getY()<home.getY()-5) ascend();
        }
        if (tickCount%100==0 && !isPersistenceRequired() && !hasCustomName()
                && w.players().stream().noneMatch(p->!p.isSpectator() && position().subtract(p.position()).horizontalDistanceSqr()<144*144)) {
            discard();
            return;
        }
        var aim=flight(w);
        if (veer>0) {
            veer--;
            aim=Vec3.directionFromRotation(0,getYRot()).scale(.24);
        }
        velocity=feeding() || preparing() || mode()==GLIDE || mode()==STUN || climbing()?aim:velocity.lerp(aim,.16);
        // 在模拟边界内离场，避免冻结后反复回到同一片天空
        if (orbitTicks==0 && mode()==CRUISE && !isPersistenceRequired() && !hasCustomName()
                && !w.isPositionEntityTicking(BlockPos.containing(position().add(velocity)))) {
            discard();
            return;
        }
        var box=getBoundingBox().expandTowards(velocity);
        if (!w.hasChunksAt(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ))) {
            velocity=Vec3.ZERO;
            setDeltaMovement(Vec3.ZERO);
            if (orbitTicks==0) return;
            setYRot(getYRot()+180);
            veer=16;
            return;
        }
        move(MoverType.SELF,velocity);
        setDeltaMovement(Vec3.ZERO);
        if (mode()==GLIDE && verticalCollisionBelow && mineral(w,blockPosition())) settle();
        if ((horizontalCollision || verticalCollision) && !feeding() && !preparing()) {
            ascend();
            velocity=Vec3.ZERO;
            setYRot(getYRot()+110);
            veer=12;
        }
        if (velocity.horizontalDistanceSqr()>.001) setYRot((float)Math.toDegrees(Math.atan2(-velocity.x,velocity.z)));
        yBodyRot=yHeadRot=getYRot();
        // 独立同步模型仰角，不依赖会被注视 AI 重置的头部俯仰。
        float angle=entityData.get(LIFT);
        if (climbing()) angle=Math.min(85,angle+5);
        else if (mode()==GLIDE) {
            // 顺盘旋航迹俯冲，在最后 24 格展开双翼并拉平，让爪先着地。
            float glidePitch=(float)Math.toDegrees(Math.atan2(velocity.y,velocity.horizontalDistance()));
            float clearance=Mth.clamp((float)(getY()-ledge.getY()-3)/21,0,1);
            float nose=Mth.clamp(glidePitch,-78,0)*clearance*clearance*(3-2*clearance);
            angle=Mth.approach(angle,nose,4);
        } else angle=Mth.approach(angle,0,3);
        entityData.set(LIFT,angle);
        setXRot(-angle);
    }
}
