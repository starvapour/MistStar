package cn.miststar;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.*;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;
import net.neoforged.neoforge.registries.DeferredHolder;
import java.util.Optional;
import java.util.UUID;

@EventBusSubscriber(modid="miststar")
final class PinnacleBird extends FlyingMob implements OwnableEntity, IEntityWithComplexSpawn {
    // 翼展约 30.5 格，实体碰撞限定在躯干，翼尖不阻挡降落。
    static final float SIZE=3.5f;
    static final double JET_SIDE=1.16*SIZE,JET_Y=1.88*SIZE;
    static final String ID="pinnacle_bird",DROP=ID+"_feather";
    static final DeferredHolder<EntityType<?>, EntityType<PinnacleBird>> TYPE=Wildlife.animal(ID,PinnacleBird::new,2*SIZE-Wildlife.CLEARANCE,2.45f*SIZE,
            ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,70).add(Attributes.ARMOR,20)
                    .add(Attributes.ARMOR_TOUGHNESS,8).add(Attributes.KNOCKBACK_RESISTANCE,.9));
    private static final ResourceLocation VAULT=ResourceLocation.parse("miststar:cloud_vault");
    private static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(PinnacleBird.class,EntityDataSerializers.BYTE);
    private static final byte CRUISE=0,GLIDE=1,FEED=2,STUN=3,CLIMB=4,PREPARE=5;
    private static final int REST=30*20,OPEN=24,CHEW=20;
    private static final byte BITE_LEFT=70,BITE_RIGHT=71,BOW_LEFT=72,BOW_RIGHT=73;
    private static final double RIDER_SPACE=2.2,HEADROOM=8.6;
    private static final EntityDataAccessor<Float> LIFT=SynchedEntityData.defineId(PinnacleBird.class,EntityDataSerializers.FLOAT);
    private float lastLift;
    private int launchTick;
    private static final EntityDataAccessor<Integer> LAND_Y=SynchedEntityData.defineId(PinnacleBird.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Optional<UUID>> KEEPER=SynchedEntityData.defineId(PinnacleBird.class,EntityDataSerializers.OPTIONAL_UUID);
    private BlockPos home,ledge;
    private Vec3 approachStart,forward;
    private int approachTick,approachLength;
    private boolean lured;
    private int groundedTicks,poseOffset;
    private float brake,oldBrake;
    private int delay=220,remaining,veer;
    private float wings=1,previous=1;
    private Vec3 velocity=Vec3.ZERO;
    // 负数留在矿场巡航，正数倒计时，零沿固定航向飞离
    private int orbitTicks=-1;
    private float bearing;
    private UUID feeder;
    private int meals,trustTicks,chewing;
    private byte mealPose;
    private int poseTicks;
    private int controls,refreshUntil;
    private boolean guestSeat,airborne;
    private double departureY;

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
        builder.define(KEEPER,Optional.empty());
    }
    @Override public boolean canBeLeashed() { return false; }
    // 空矿车会把落地的鸟连同背上的乘客一起接走
    @Override protected boolean canRide(Entity vehicle) { return false; }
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
    float grounded(float partial) { return feeding()?(isVehicle()?20:Math.max(0,groundedTicks-1+partial)):0; }
    float spread(float partial) { return Mth.lerp(partial,previous,wings); }
    float mealAge(float partial) {
        return poseTicks>0 && feeding() && !isVehicle() && isAlive()?CHEW-poseTicks+partial:-1;
    }
    boolean bows() { return mealPose==BOW_LEFT || mealPose==BOW_RIGHT; }
    int mealSide() { return mealPose==BITE_LEFT || mealPose==BOW_LEFT?1:-1; }
    float poseAge(float partial) { return poseOffset+tickCount+partial; }

    // 新进入视距的玩家从当前收翼和啄食进度开始，后续双端按同一套动作推进
    @Override public void writeSpawnData(RegistryFriendlyByteBuf buffer) {
        buffer.writeVarInt(tickCount);
        buffer.writeVarInt(groundedTicks);
        buffer.writeFloat(wings);
        buffer.writeFloat(brake);
        buffer.writeFloat(lastLift);
        buffer.writeByte(mealPose);
        buffer.writeByte(poseTicks);
    }

    @Override public void readSpawnData(RegistryFriendlyByteBuf buffer) {
        poseOffset=buffer.readVarInt()-tickCount;
        groundedTicks=buffer.readVarInt();
        previous=wings=buffer.readFloat();
        oldBrake=brake=buffer.readFloat();
        lastLift=buffer.readFloat();
        mealPose=buffer.readByte();
        poseTicks=buffer.readByte();
    }

    @Override public void handleEntityEvent(byte event) {
        if (event>=BITE_LEFT && event<=BOW_RIGHT) {
            mealPose=event;
            poseTicks=CHEW;
        } else super.handleEntityEvent(event);
    }

    @SubscribeEvent public static void crossing(PlayerTickEvent.Post event) {
        var player=event.getEntity();
        if (!(player.level() instanceof ServerLevel w) || player.isSpectator() || player.tickCount%600!=0
                || !PlanetEcology.nativeWorld(w) || !w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || w.random.nextInt(3)!=0) return;
        var p=player.blockPosition().offset(w.random.nextInt(65)-32,0,w.random.nextInt(65)-32);
        if (!w.hasChunkAt(p)) return;
        var ground=w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,p);
        boolean wasteland=w.getBiome(ground).is(PlanetEcology.NUCLEAR_WASTELAND);
        if (!wasteland && w.random.nextInt(10)!=0) return;
        int turns=wasteland ? (w.random.nextInt(5)==0?0:-1) : (w.random.nextInt(4)==0?300+w.random.nextInt(301):0);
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
        if (y>=w.getMaxBuildHeight()-12 || wildNearby(w,p.atY(y))) return null;
        var bird=TYPE.get().create(w);
        bird.home=p.atY(y);
        bird.moveTo(Vec3.atBottomCenterOf(bird.home),yaw,0);
        bird.orbitTicks=turns;
        bird.bearing=yaw;
        if (!w.noCollision(bird,bird.getBoundingBox().inflate(12,1,12))) return null;
        return w.addFreshEntity(bird)?bird:null;
    }

    static boolean wildNearby(ServerLevel w,BlockPos at) {
        return !w.getEntitiesOfClass(PinnacleBird.class,new AABB(at).inflate(144,w.getHeight(),144),
                bird->bird.isAlive() && bird.getOwnerUUID()==null).isEmpty();
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        entityData.get(KEEPER).ifPresent(id->tag.putUUID("Owner",id));
        if (feeder!=null) {
            tag.putUUID("Trusted",feeder);
            tag.putInt("Meals",meals);
            tag.putInt("TrustTicks",trustTicks);
        }
        if (chewing>0) tag.putInt("Chewing",chewing);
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
        entityData.set(KEEPER,tag.hasUUID("Owner")?Optional.of(tag.getUUID("Owner")):Optional.empty());
        feeder=tag.hasUUID("Trusted")?tag.getUUID("Trusted"):null;
        meals=tag.getInt("Meals");
        trustTicks=tag.getInt("TrustTicks");
        chewing=tag.getInt("Chewing");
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

    @Override public UUID getOwnerUUID() { return entityData.get(KEEPER).orElse(null); }
    boolean ownedBy(Player player) { return player.getUUID().equals(getOwnerUUID()); }
    private static boolean food(ItemStack stack) { return stack.is(Minerals.item("raw_uranium")); }
    private static void tell(Player player,String key,Object... args) {
        player.displayClientMessage(Component.translatable("message.miststar.pinnacle."+key,args),true);
    }

    private void feed(Player player,ItemStack stack) {
        if (chewing>0) return;
        if (getOwnerUUID()!=null && !ownedBy(player) || feeder!=null && !player.getUUID().equals(feeder)) {
            tell(player,"other");
            return;
        }
        if (ownedBy(player) && getHealth()>=getMaxHealth()) {
            tell(player,"full");
            return;
        }
        stack.consume(1,player);
        chewing=CHEW;
        heal(8);
        playSound(SoundEvents.STONE_BREAK,.8f,.75f);
        // 吞咽后向投喂者一侧歪头，第一次认主时再俯身。只在实际消耗后发一次动作。
        if (!ownedBy(player)) meals++;
        var left=Vec3.directionFromRotation(0,getYRot()-90);
        boolean nearLeft=player.position().subtract(position()).dot(left)>=0;
        mealPose=meals>=3?(nearLeft?BOW_LEFT:BOW_RIGHT):(nearLeft?BITE_LEFT:BITE_RIGHT);
        poseTicks=CHEW;
        level().broadcastEntityEvent(this,mealPose);
        if (ownedBy(player)) return;
        // 一次停留期间只认同一位投喂者，逾时重新结识
        feeder=player.getUUID();
        trustTicks=remaining=REST;
        if (meals<3) {
            tell(player,"trust",meals);
            return;
        }
        entityData.set(KEEPER,Optional.of(feeder));
        setPersistenceRequired();
        feeder=null;
        meals=trustTicks=0;
        ((ServerLevel)level()).sendParticles(ParticleTypes.HEART,getX(),getY()+4,getZ(),12,2,1,2,.04);
        tell(player,"tame");
    }

    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        boolean offer=food(stack);
        if (!offer && (!stack.isEmpty() || hand!=InteractionHand.MAIN_HAND || getOwnerUUID()==null
                || food(player.getOffhandItem()) || player.getOffhandItem().getItem() instanceof StasisJar))
            return super.mobInteract(player,hand);
        if (player.isSpectator() || !player.isAlive() || player.isPassenger() || !isAlive()) return InteractionResult.PASS;
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (!player.canInteractWithEntity(this,0) || !player.hasLineOfSight(this)) return InteractionResult.FAIL;
        if (!feeding() || !supported()) tell(player,"wait");
        else if (offer) feed(player,stack);
        else if (player.isSecondaryUseActive() && ownedBy(player)) {
            guestSeat=!guestSeat;
            tell(player,guestSeat?"invite":"alone");
        } else if (!ownedBy(player) && (!guestSeat || !isVehicle())) tell(player,"other");
        else if (!player.startRiding(this)) tell(player,"blocked");
        else if (!ownedBy(player)) guestSeat=false;
        return InteractionResult.CONSUME;
    }

    private boolean supported() {
        var box=getBoundingBox();
        var below=new AABB(box.minX,box.minY-.08,box.minZ,box.maxX,box.minY,box.maxZ);
        return level().getBlockCollisions(this,below).iterator().hasNext() || level().containsAnyLiquid(below);
    }

    @Override protected boolean canAddPassenger(Entity rider) {
        if (!(rider instanceof Player p) || !feeding() || !isAlive() || !p.isAlive() || p.isSpectator() || !supported()) return false;
        if (!isVehicle() ? !ownedBy(p) : !guestSeat || pilot()==null || getPassengers().size()!=1) return false;
        return clearSeats(Vec3.ZERO,Math.max(1.8,p.getBbHeight()));
    }
    @Override public boolean canUsePortal(boolean riders) { return !isVehicle() && super.canUsePortal(riders); }

    @Override public void die(DamageSource source) {
        super.die(source);
        if (!level().isClientSide && !isAlive() && isVehicle()) ejectPassengers();
    }

    @Override protected Vec3 getPassengerAttachmentPoint(Entity rider,EntityDimensions size,float scale) {
        // 背脊在翼根上方，随展翼抬升四个模型像素，俯仰绕同一个躯干支点
        double seat=getFirstPassenger()==rider?1.16:-.55;
        double pivot=1.5*SIZE,unit=SIZE*PinnacleBirdGeometry.SCALE/16;
        double top=(22+10.67+(feeding() || preparing()?0:4))*unit-pivot;
        double pitch=Math.toRadians(entityData.get(LIFT));
        return Vec3.directionFromRotation(0,getYRot()).scale(seat*Math.cos(pitch)-top*Math.sin(pitch))
                .add(0,pivot+top*Math.cos(pitch)+seat*Math.sin(pitch),0);
    }
    @Override public Vec3 getDismountLocationForPassenger(LivingEntity rider) {
        return PinnacleRide.dismount(this,rider);
    }
    @Override protected void removePassenger(Entity rider) {
        super.removePassenger(rider);
        if (level().isClientSide || !(rider instanceof Player player)) return;
        // 原版在载具被收走或身处传送门时会跳过 getDismountLocationForPassenger。
        if (isRemoved() || level().getBlockState(blockPosition()).is(BlockTags.PORTALS)) PinnacleRide.soften(player);
        if (!ownedBy(player)) return;
        guestSeat=airborne=false;
        controls=refreshUntil=0;
        velocity=Vec3.ZERO;
        if (isVehicle()) ejectPassengers();
    }
    private Player pilot() {
        return getFirstPassenger() instanceof Player p && ownedBy(p) && p.isAlive() && !p.isSpectator() && p.level()==level()?p:null;
    }
    void steer(Player player,int input) {
        if (player!=pilot()) return;
        controls=input;
        refreshUntil=tickCount+15;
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
            if (getOwnerUUID()==null) ascend();
            if (source.is(net.minecraft.world.damagesource.DamageTypes.LIGHTNING_BOLT)) {
                entityData.set(MODE,STUN);
                remaining=14;
            }
        }
        return true;
    }

    // 核大陆的裸岩代表天然矿场，仅在落脚点宽敞时降落
    static boolean mineral(ServerLevel w,BlockPos p) {
        var floor=w.getBlockState(p.below());
        return w.getBiome(p).is(PlanetEcology.NUCLEAR_WASTELAND) && (floor.is(BlockTags.BASE_STONE_OVERWORLD) || floor.is(BlockTags.DIRT)
                || floor.is(Minerals.block("silicate_bloom")) || floor.is(net.minecraft.world.level.block.Blocks.BASALT)
                || floor.is(net.minecraft.world.level.block.Blocks.BLACKSTONE));
    }

    private void seekLedge(ServerLevel w,BlockPos center,boolean attracted) {
        delay=160;
        for (var column:BlockPos.spiralAround(center,6,net.minecraft.core.Direction.EAST,net.minecraft.core.Direction.SOUTH)) {
            if (attracted && Math.abs(column.getX()-center.getX())<5 && Math.abs(column.getZ()-center.getZ())<5) continue;
            if (!w.hasChunksAt(column.offset(-4,0,-4),column.offset(4,0,4))) continue;
            var p=w.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,column);
            if (!mineral(w,p)) continue;
            var landing=getBoundingBox().move(Vec3.atBottomCenterOf(p).subtract(position()));
            if (!w.noCollision(this,attracted?landing.expandTowards(0,20,0):landing)) continue;
            ledge=p;
            lured=attracted;
            entityData.set(LAND_Y,p.getY());
            approachStart=position();
            forward=Vec3.directionFromRotation(0,getYRot());
            approachTick=0;
            approachLength=Math.max(90,(int)Math.ceil((getY()-p.getY())*1.65));
            entityData.set(MODE,GLIDE);
            return;
        }
    }

    private void noticeFood(ServerLevel w) {
        // 仅引导已有的云穹个体，原有落脚、群系和滑翔检查照常生效
        Player nearest=null;
        double range=56*56;
        for (var p:w.players()) {
            if (!p.isAlive() || p.isSpectator() || !p.isHolding(PinnacleBird::food)) continue;
            double distance=position().subtract(p.position()).horizontalDistanceSqr();
            if (distance>=range || !w.canSeeSky(p.blockPosition()) || !w.getBiome(p.blockPosition()).is(PlanetEcology.NUCLEAR_WASTELAND)) continue;
            nearest=p;
            range=distance;
        }
        if (nearest!=null) seekLedge(w,nearest.blockPosition(),true);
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
        if (mode()==CRUISE && tickCount%40==0) noticeFood(w);
        if (mode()==CRUISE && orbitTicks<0 && --delay<=0) seekLedge(w,blockPosition(),false);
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
                if (lured) {
                    // 焦原台地常只有一侧平坦，提前收束盘旋，最后一段沿已验净空垂直落脚
                    double close=Mth.clamp((t-.38)/.35,0,1);
                    goal=goal.lerp(new Vec3(ledge.getX()+.5,goal.y,ledge.getZ()+.5),close*close*(3-2*close));
                }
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
        if (poseTicks>0) poseTicks=feeding() && !isVehicle()?poseTicks-1:0;
        previous=wings;
        lastLift=Mth.lerp(.45f,lastLift,entityData.get(LIFT));
        groundedTicks=feeding()?groundedTicks+1:0;
        oldBrake=brake;
        float target=mode()==GLIDE ? Mth.clamp((float)(24+entityData.get(LAND_Y)-getY())/21,0,1) : 0;
        brake=Mth.lerp(.32f,brake,target);
        wings=Mth.clamp(wings+(feeding() ? (groundedTicks<8?0:-.045f) : mode()==STUN?-.07f:.065f),0,1);
        if (!level().isClientSide) return;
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

    private boolean clearSeats(Vec3 delta,double height) {
        // 躯干上方留出前后两席在转向与抬头过程中扫过的净空
        var seats=new AABB(getX()-RIDER_SPACE,getY()+6.5,getZ()-RIDER_SPACE,
                getX()+RIDER_SPACE,getY()+HEADROOM+height,getZ()+RIDER_SPACE).expandTowards(delta);
        return seats.maxY<=level().getMaxBuildHeight() && !level().getBlockCollisions(this,seats).iterator().hasNext();
    }

    private void carry(ServerLevel w) {
        if (!isAlive()) return;
        var rider=pilot();
        if (rider==null && isVehicle()) ejectPassengers();
        else if (getPassengers().size()>1) {
            var guest=getPassengers().get(1);
            if (!guest.isAlive() || guest.isSpectator() || guest.level()!=w) guest.stopRiding();
        }
        int keys=rider!=null && tickCount<=refreshUntil?controls:0;
        boolean down=(keys&PinnacleRide.DOWN)!=0;
        boolean up=!down && (keys&PinnacleRide.UP)!=0;
        setDeltaMovement(Vec3.ZERO);
        if (feeding() || preparing()) {
            if (!supported()) entityData.set(MODE,CRUISE);
            else if (feeding()) {
                if (up) {
                    entityData.set(MODE,PREPARE);
                    remaining=OPEN;
                    playSound(SoundEvents.PHANTOM_SWOOP,2,1.6f);
                }
                return;
            } else if (rider==null || down) {
                settle();
                return;
            } else if (--remaining>0) return;
            else {
                departureY=getY();
                airborne=true;
                velocity=new Vec3(0,.48,0);
                entityData.set(MODE,CLIMB);
            }
        }
        boolean stunned=mode()==STUN && --remaining>0;
        // 控制中断后悬停，失去骑手后收油直降，落在原地等待主人
        if (stunned) velocity=new Vec3(0,-.16,0);
        else if (rider==null) velocity=new Vec3(0,-.48,0);
        else {
            setYRot(Mth.approachDegrees(getYRot(),rider.getYRot(),10));
            yBodyRot=yHeadRot=getYRot();
            var target=PinnacleRide.motion(getYRot(),keys);
            velocity=velocity.lerp(target,target.lengthSqr()==0?.45:.24);
            if (velocity.lengthSqr()<.0001) velocity=Vec3.ZERO;
        }
        // 飞行中的乘员不会把客户端位置发回来，位移和碰撞由服务端逐刻决定
        var swept=getBoundingBox().expandTowards(velocity);
        if (!w.hasChunksAt(BlockPos.containing(swept.minX,swept.minY,swept.minZ),BlockPos.containing(swept.maxX,swept.maxY,swept.maxZ))
                || !w.getWorldBorder().isWithinBounds(swept)) velocity=Vec3.ZERO;
        double height=1.8;
        for (var passenger:getPassengers()) height=Math.max(height,passenger.getBbHeight());
        if (isVehicle() && !clearSeats(velocity,height)) velocity=velocity.y<0?new Vec3(0,velocity.y,0):Vec3.ZERO;
        if (getY()+velocity.y<w.getMinBuildHeight()) velocity=Vec3.ZERO;
        move(MoverType.SELF,velocity);
        if (velocity.y<=0 && supported()) {
            playSound(SoundEvents.IRON_GOLEM_STEP,1,.65f);
            settle();
            airborne=false;
            entityData.set(LIFT,0f);
            setXRot(0);
            return;
        }
        if (horizontalCollision) velocity=new Vec3(0,velocity.y,0);
        if (verticalCollision) velocity=velocity.multiply(1,0,1);
        if (!stunned) entityData.set(MODE,velocity.y>.05?CLIMB:CRUISE);
        float pitch=Mth.approach(entityData.get(LIFT),(float)velocity.y*12,2);
        entityData.set(LIFT,pitch);
        setXRot(-pitch);
        if (airborne && rider!=null && getY()-departureY>=16) {
            Wildlife.award(rider,"silver_passage");
            airborne=false;
        }
    }

    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi()) return;
        var w=(ServerLevel)level();
        if (chewing>0) chewing--;
        if (trustTicks>0 && --trustTicks==0) {
            feeder=null;
            meals=0;
        }
        if (getOwnerUUID()!=null) {
            carry(w);
            return;
        }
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
