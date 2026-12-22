package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.Foods;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class HongTurtle extends PathfinderMob {
    static final String ID="hong_turtle",DROP=ID+"_hide",RAW=ID+"_meat",COOKED="cooked_"+ID;
    static final float WIDTH=1.92f,HEIGHT=.78f;
    private static final ResourceLocation RIVER=ResourceLocation.parse("miststar:river");
    private static final ResourceLocation FOREST=ResourceLocation.parse("miststar:gulong_rainforest");
    static DeferredHolder<EntityType<?>, EntityType<HongTurtle>> TYPE;
    private int turn,alarm,impact;
    private Vec3 course=Vec3.ZERO;
    private float swim,oldSwim;
    static void register() {
        TYPE=Wildlife.animal(ID,HongTurtle::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,36).add(Attributes.ARMOR,12).add(Attributes.KNOCKBACK_RESISTANCE,.62)
                .add(Attributes.MOVEMENT_SPEED,.16).add(Attributes.STEP_HEIGHT,1));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
        Wildlife.item(RAW,()->new Item(new Item.Properties().food(Foods.PORKCHOP)));
        Wildlife.item(COOKED,()->new Item(new Item.Properties().food(Foods.COOKED_PORKCHOP)));
    }
    HongTurtle(EntityType<? extends HongTurtle> t,Level w) { super(t,w); }
    @Override protected void registerGoals() {
        goalSelector.addGoal(2,new RandomStrollGoal(this,.8,110) {
            @Override public boolean canUse() { return !isVehicle() && !isInWater() && super.canUse(); }
            @Override public boolean canContinueToUse() { return !isVehicle() && !isInWater() && super.canContinueToUse(); }
        });
    }
    @Override public boolean dismountsUnderwater() { return false; }
    @Override protected int decreaseAirSupply(int air) { return air; }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public boolean checkSpawnObstruction(LevelReader w) { return w.isUnobstructed(this); }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    static boolean nearBank(LevelReader w,BlockPos p) {
        for (var q:BlockPos.withinManhattan(p,4,1,4))
            if (w.hasChunkAt(q) && w.isWaterAt(q) && w.getBlockState(q).getCollisionShape(w,q).isEmpty()
                    && w.isEmptyBlock(q.above()) && w.canSeeSky(q.above())) return true;
        return false;
    }
    static boolean habitat(EntityType<HongTurtle> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r) {
        if (!w.hasChunksAt(p.offset(-1,0,-1),p.offset(1,1,1))) return false;
        var box=type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        if (!w.noCollision(box) || !w.getFluidState(p).isEmpty() && !w.isWaterAt(p)) return false;
        if (!w.isWaterAt(p) && !w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        return (w.getBiome(p).is(RIVER) || w.getBiome(p).is(FOREST)) && w.canSeeSky(p.above())
                && !w.isWaterAt(p.above()) && nearBank(w,p)
                && w.getEntitiesOfClass(HongTurtle.class,new AABB(p).inflate(30),Entity::isAlive).size()<3;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        return reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION
                || w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,reason,blockPosition(),random);
    }
    private boolean clearance(Vec3 delta,double h) {
        double x=getX()+delta.x,y=getY()+Math.max(0,delta.y),z=getZ()+delta.z;
        var box=new AABB(x-.73,getY()+.69,z-.73,x+.73,y+.71+h,z+.73);
        return level().hasChunksAt(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ))
                && !level().getBlockCollisions(this,box).iterator().hasNext();
    }
    @Override protected boolean canAddPassenger(Entity rider) {
        return !Husbandry.isYoung(this) && rider instanceof Player && rider.getBbWidth()<=.69f && getPassengers().size()<2
                && !level().isWaterAt(blockPosition().above()) && clearance(Vec3.ZERO,Math.max(1.8,rider.getBbHeight()));
    }
    @Override protected Vec3 getPassengerAttachmentPoint(Entity rider,EntityDimensions size,float scale) {
        double seat=getFirstPassenger()==rider?.35:-.35;
        return Vec3.directionFromRotation(0,getYRot()).scale(seat).add(0,.71,0).add(rider.getVehicleAttachmentPoint(this));
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        if (!player.getItemInHand(hand).isEmpty() || player.isSecondaryUseActive()) return super.mobInteract(player,hand);
        if (!canAddPassenger(player)) return InteractionResult.PASS;
        if (!level().isClientSide) {
            getNavigation().stop();
            if (!player.startRiding(this)) return InteractionResult.PASS;
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (isAlive() && !level().isClientSide) {
            var from=source.getSourcePosition();
            course=from==null?Vec3.directionFromRotation(0,getYRot()):position().subtract(from).multiply(1,0,1).normalize();
            if (course.lengthSqr()<.01) course=Vec3.directionFromRotation(0,getYRot());
            alarm=60;
            if (!isInWater() && !isVehicle()) {
                var away=position().add(course.scale(5));
                getNavigation().moveTo(away.x,away.y,away.z,1.12);
            }
        }
        return true;
    }
    private boolean ahead(Vec3 dir) {
        var next=BlockPos.containing(position().add(dir.scale(1.55)));
        return level().hasChunkAt(next) && (level().isWaterAt(next) || level().isWaterAt(next.below()));
    }
    private void steer() {
        var flow=level().getFluidState(blockPosition());
        var current=flow.is(FluidTags.WATER)?flow.getFlow(level(),blockPosition()).multiply(1,0,1):Vec3.ZERO;
        if (course.horizontalDistanceSqr()<.01) course=Vec3.directionFromRotation(0,getYRot());
        if (alarm==0) {
            if (current.horizontalDistanceSqr()>.01) course=current.normalize();
            else if (getFirstPassenger() instanceof Player player) course=Vec3.directionFromRotation(0,player.getYRot());
            else if (--turn<=0) {
                turn=50+random.nextInt(50);
                course=Vec3.directionFromRotation(0,getYRot()+random.nextFloat()*85-42.5f);
            }
        }
        if (horizontalCollision || !ahead(course)) {
            var right=course.yRot((float)Math.PI/2);
            course=ahead(right)?right:ahead(right.reverse())?right.reverse():course.reverse();
            turn=30;
        }
        float goal=(float)Math.toDegrees(Math.atan2(-course.x,course.z));
        setYRot(Mth.approachDegrees(getYRot(),goal,13));
        yHeadRot=yBodyRot=getYRot();
    }
    void drift(Vec3 motion) {
        if (isVehicle()) {
            double h=1.8;
            for (var passenger:getPassengers()) h=Math.max(h,passenger.getBbHeight());
            if (!clearance(motion,h)) {
                motion=Vec3.ZERO;
                course=course.reverse();
            }
        }
        setDeltaMovement(motion);
        var prev=position();
        move(MoverType.SELF,motion);
        var travel=position().subtract(prev);
        if (impact==0 && travel.horizontalDistanceSqr()>.19*.19) {
            for (var crab:level().getEntitiesOfClass(RiffleGrappler.class,getBoundingBox().inflate(.07,.12,.07),
                    e->e.isAlive() && !e.isPassenger() && !e.hasCustomName() && hasLineOfSight(e))) {
                crab.swept(travel);
                impact=30;
                break;
            }
        }
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi()) return;
        if (impact>0) impact--;
        if (alarm>0) alarm--;
        if (!isInWater() || !level().isWaterAt(blockPosition())) {
            super.travel(input);
            return;
        }
        var p=blockPosition();
        if (tickCount%4==0 || course==Vec3.ZERO || horizontalCollision) steer();
        var fluid=level().getFluidState(p);
        double rise=level().isWaterAt(p.above())?.15:Math.clamp((p.getY()+fluid.getHeight(level(),p)-getY()-.4)*.32,-.13,.13);
        boolean rapid=fluid.is(FluidTags.WATER) && fluid.getFlow(level(),p).horizontalDistanceSqr()>.01;
        double speed=rapid?.32:alarm>0?.23:isVehicle()?.17:.093;
        Vec3 heading=Vec3.directionFromRotation(0,getYRot());
        drift(heading.scale(speed).add(0,rise,0));
    }
    @Override public void tick() {
        super.tick();
        oldSwim=swim;
        swim=Mth.approach(swim,isInWater()?1:0,.09f);
    }
    float swim(float t) { return Mth.lerp(t,oldSwim,swim); }
}
