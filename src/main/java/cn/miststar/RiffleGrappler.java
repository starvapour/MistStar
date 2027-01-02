package cn.miststar;

import java.util.Optional;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class RiffleGrappler extends PathfinderMob {
    static final String ID="riffle_grappler", DROP=ID+"_adhesive";
    static DeferredHolder<EntityType<?>, EntityType<RiffleGrappler>> TYPE;
    private static final ResourceLocation RIVER=ResourceLocation.parse("miststar:river");
    private static final ResourceLocation BAIT=ResourceLocation.parse("miststar:baitfish");
    private static final EntityDataAccessor<Optional<BlockPos>> LINE=SynchedEntityData.defineId(RiffleGrappler.class,EntityDataSerializers.OPTIONAL_BLOCK_POS);
    private static final EntityDataAccessor<Boolean> TUCK=SynchedEntityData.defineId(RiffleGrappler.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Optional<BlockPos>> DEN=SynchedEntityData.defineId(RiffleGrappler.class,EntityDataSerializers.OPTIONAL_BLOCK_POS);
    private static final EntityDataAccessor<Integer> MOUTH=SynchedEntityData.defineId(RiffleGrappler.class,EntityDataSerializers.INT);
    private static final int HUNTING=0, HOMEWARD=1, SHELTER=2, OUTWARD=3;
    private int stage,wait,patrol=45;
    private boolean study;
    BlockPos bank(){return entityData.get(DEN).orElse(null);}
    Direction opening(){return Direction.from3DDataValue(entityData.get(MOUTH));}
    void study(){if(!isAddedToLevel())study=true;}
    boolean visiting(){return stage==SHELTER || stage==OUTWARD;}
    boolean showing(){return study;}
    private void route(RiffleBank route) {
        entityData.set(DEN,Optional.ofNullable(route==null?null:route.floor()));
        entityData.set(MOUTH,route==null?Direction.SOUTH.get3DDataValue():route.out().get3DDataValue());
    }
    private void leaveDen(){
        stage=HUNTING;
        wait=0;
        patrol=180;
        route(null);
    }
    private boolean fitsBank(){
        return getBbWidth()<=.3125f && getBbHeight()<=.1725f && !isLeashed() && !isPassenger() && !isVehicle();
    }
    private void faceRiver(Direction d){
        setYRot(d.toYRot());
        yBodyRot=yHeadRot=getYRot();
    }
    private boolean alongBank(){
        var bank=RiffleBank.between(rock,bank());
        if(bank==null || !fitsBank() || !bank.usable(level())){leaveDen();return false;}
        if(stage==HUNTING)return false;
        if(++wait>180){leaveDen();return false;}
        if(stage==SHELTER){
            motion=Vec3.ZERO;
            faceRiver(bank.out());
            if(distanceToSqr(bank.entrance())>.0064){leaveDen();return false;}
            if(wait>=88){stage=OUTWARD;wait=0;}
            return true;
        }
        boolean back=stage==HOMEWARD;
        Vec3 goal=back?bank.entrance():bank.shore();
        var delta=goal.subtract(position());
        double dist=delta.horizontalDistance();
        var axis=Vec3.atLowerCornerOf(bank.out().getNormal());
        if(Math.abs(delta.x*axis.z-delta.z*axis.x)>.1 || Math.abs(delta.y)>.12){leaveDen();return false;}
        if(dist<.022 && Math.abs(delta.y)<.01) {
            wait=0;
            if(back) {
                stage=SHELTER;
                motion=Vec3.ZERO;
                faceRiver(bank.out());
                return true;
            }
            stage=HUNTING;
            patrol=3600;
            pulling=0;
            return false;
        }
        // Cross on the surface. Leave room at both lips to clear the feet before touching land.
        double depth=back && dist>1.80 && dist<bank.span()-.80?.086:0;
        double speed=back && dist>1.50?.091:.040;
        motion=Math.abs(delta.y)>.01 && depth==0?new Vec3(0,delta.y,0):
                delta.multiply(1,0,1).normalize().scale(Math.min(speed,dist)).add(0,delta.y-depth,0);
        if(!level().noCollision(this,getBoundingBox().expandTowards(motion))){
            leaveDen();
            motion=Vec3.ZERO;
        }
        return true;
    }
    private void considerBank() {
        if(rest>0 || !fitsBank() || --patrol>0)return;
        patrol=300;
        var route=RiffleBank.find(this,rock);
        if(route==null)return;
        route(route);
        stage=HOMEWARD;
        wait=0;
    }

    private BlockPos rock;
    private Vec3 motion, escape, stroll=Vec3.ZERO;
    private int search, flee, rest, dive, pulling;

    static void register() {
        TYPE=Wildlife.animal(ID,RiffleGrappler::new,.24f,.13f,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,4).add(Attributes.ATTACK_DAMAGE,5).add(Attributes.MOVEMENT_SPEED,.16));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    RiffleGrappler(EntityType<? extends RiffleGrappler> type,Level w) { super(type,w); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(LINE,Optional.empty());
        b.define(DEN,Optional.empty());
        b.define(MOUTH,Direction.SOUTH.get3DDataValue());
        b.define(TUCK,false);
    }
    @Override protected int decreaseAirSupply(int air) { return air; }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public float getPickRadius() { return .08f; }
    @Override public boolean checkSpawnObstruction(LevelReader w) { return w.isUnobstructed(this); }
    @Override public boolean isPushedByFluid() { return tether()==null; }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(5); }
    BlockPos tether() { return entityData.get(LINE).orElse(null); }
    boolean tucked() { return entityData.get(TUCK); }
    private void line(BlockPos anchor) {
        if (!java.util.Objects.equals(anchor,tether())) entityData.set(LINE,Optional.ofNullable(anchor));
    }
    static Vec3 top(BlockPos p) { return Vec3.atBottomCenterOf(p.above()); }

    static boolean exposed(LevelReader w,BlockPos p) {
        if (!w.hasChunkAt(p)) return false;
        var base=w.getBlockState(p);
        if (!(base.is(BlockTags.BASE_STONE_OVERWORLD) || base.is(Blocks.GRAVEL) || base.is(Blocks.COBBLESTONE))
                || !base.isFaceSturdy(w,p,Direction.UP) || !w.isEmptyBlock(p.above())) return false;
        for (var side:Direction.Plane.HORIZONTAL) {
            var q=p.relative(side);
            if (w.hasChunkAt(q) && (w.isWaterAt(q) || w.isEmptyBlock(q) && w.isWaterAt(q.below()))) return true;
        }
        return false;
    }
    private static BlockPos nearest(LevelReader w,BlockPos p,java.util.List<RiffleGrappler> others) {
        for (var q:BlockPos.withinManhattan(p,3,1,3)) {
            if (!exposed(w,q)) continue;
            boolean claimed=false;
            for (var other:others) if (q.equals(other.rock)) { claimed=true; break; }
            if (!claimed) return q.immutable();
        }
        return null;
    }
    static boolean habitat(EntityType<RiffleGrappler> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (!w.hasChunkAt(p) || !w.getBlockState(p).getCollisionShape(w,p).isEmpty()) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION)
            return w.isWaterAt(p) || w.getFluidState(p).isEmpty() && w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP);
        if (!w.getBiome(p).is(RIVER) || !w.isWaterAt(p) || w.isWaterAt(p.above()) || !w.canSeeSky(p.above())) return false;
        var others=w.getEntitiesOfClass(RiffleGrappler.class,new AABB(p).inflate(16),Entity::isAlive);
        return others.size()<4 && nearest(w,p,others)!=null;
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("FedTicks",rest);
        if(bank()!=null && rock!=null){
            tag.putLong("GrapplerRoot",bank().asLong());
            tag.putInt("GrapplerStage",stage);
            tag.putInt("GrapplerStep",wait);
            tag.putInt("GrapplerPatrol",patrol);
        }
        if (rock!=null) tag.putLong("Reef",rock.asLong());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        rest=Math.clamp(tag.getInt("FedTicks"),0,1200);
        rock=tag.contains("Reef")?BlockPos.of(tag.getLong("Reef")):null;
        if(tag.contains("GrapplerRoot")){
            var saved=RiffleBank.between(rock,BlockPos.of(tag.getLong("GrapplerRoot")));
            if(saved!=null){
                route(saved);
                stage=Math.clamp(tag.getInt("GrapplerStage"),0,OUTWARD);
                wait=Math.clamp(tag.getInt("GrapplerStep"),0,180);
                patrol=Math.clamp(tag.getInt("GrapplerPatrol"),0,3600);
            }
        }
    }
    private void evade(Vec3 from) {
        leaveDen();
        escape=position().subtract(from).multiply(1,0,1).normalize();
        if (escape.lengthSqr()<.01) escape=Vec3.directionFromRotation(0,random.nextFloat()*360);
        flee=8;
        setTarget(null);
        line(null);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (isAlive() && isEffectiveAi()) evade(source.getSourcePosition()==null?position():source.getSourcePosition());
        return true;
    }
    private boolean prey(LivingEntity target) {
        return target instanceof AbstractFish fish && fish.isAlive() && fish.level()==level() && fish.isInWater()
                && !fish.fromBucket() && !fish.hasCustomName() && !fish.isLeashed()
                && (fish.getType()==Wildlife.SILVER.get() || BAIT.equals(BuiltInRegistries.ENTITY_TYPE.getKey(fish.getType())));
    }
    private boolean clear(Vec3 a,Vec3 b) {
        return level().clip(new ClipContext(a,b,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()==HitResult.Type.MISS;
    }
    void swept(Vec3 v) {
        abandon();
        escape=v.multiply(1,0,1).normalize();
        flee=10;
        rest=100;
        entityData.set(TUCK,true);
    }
    private void abandon() {
        leaveDen();
        rock=null;
        line(null);
        pulling=0;
        search=40;
        setTarget(null);
    }

    // 先离开礁面再下扎，不能越过实体方块直接夹住水下的鱼
    private void strike(LivingEntity fish) {
        if (!prey(fish) || --dive<0 || fish.distanceToSqr(top(rock))>12) {
            setTarget(null);
            rest=60;
            return;
        }
        var aim=fish.getBoundingBox().getCenter();
        var delta=aim.subtract(getBoundingBox().getCenter());
        if (delta.lengthSqr()<.18 && hasLineOfSight(fish)) {
            if (doHurtTarget(fish)) {
                rest=fish.isAlive()?120:1200;
                if (!fish.isAlive()) heal(1);
            }
            setTarget(null);
            motion=Vec3.ZERO;
        } else {
            if (blockPosition().below().equals(rock)) delta=delta.multiply(1,0,1);
            motion=delta.normalize().scale(.36);
        }
    }
    private void approach() {
        Vec3 goal=top(rock);
        Vec3 delta=goal.subtract(position());
        if (++pulling>55 || distanceToSqr(goal)>25) { abandon(); return; }
        // 先浮出水面，拉索到礁顶的路径必须畅通
        if (!clear(position().add(0,.07,0),goal.add(0,.025,0))) {
            line(null);
            if (delta.y>.01 && isInWater()) motion=new Vec3(0,.16,0);
            else abandon();
            return;
        }
        line(rock);
        if (delta.y>.00001) motion=new Vec3(0,Math.min(.19,delta.y),0);
        else motion=delta.normalize().scale(Math.min(.22,delta.length()));
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        motion=null;
        if (rest>0) rest--;
        if (flee==0 && tickCount%5==0) {
            var above=getBoundingBox().inflate(.8,0,.8).expandTowards(0,2.5,0);
            for (var e:level().getEntities(this,above,
                    e->(e instanceof LivingEntity || e instanceof Projectile) && e.isAlive() && e.getY()>getY()+.4 && e.getDeltaMovement().y<-.08 && !e.isSpectator()
                            && !(e instanceof Player p && p.isCreative()) && hasLineOfSight(e))) {
                evade(e.position());
                break;
            }
        }
        entityData.set(TUCK,flee>0);
        if (flee>0) {
            motion=escape.scale(.16).add(0,flee>5?.12:-.09,0);
            flee--;
            return;
        }
        if (rock!=null && (!exposed(level(),rock) || distanceToSqr(top(rock))>25)) abandon();
        if (rock==null && --search<=0) {
            search=45+random.nextInt(21);
            rock=nearest(level(),blockPosition(),level().getEntitiesOfClass(RiffleGrappler.class,
                    getBoundingBox().inflate(9),e->e!=this && e.isAlive()));
        }
        if (rock==null) {
            if (isInWater()) {
                motion=new Vec3(0,level().isWaterAt(blockPosition().above())?.095:.01,0);
            } else if (onGround()) {
                if (tickCount%42==0 || horizontalCollision || stroll==Vec3.ZERO)
                    stroll=Vec3.directionFromRotation(0,random.nextFloat()*360).scale(.045);
                var next=BlockPos.containing(position().add(stroll.scale(6)));
                if (level().hasChunkAt(next) && (level().isWaterAt(next.below())
                        || level().getBlockState(next.below()).isFaceSturdy(level(),next.below(),Direction.UP)))
                    motion=stroll;
                else stroll=Vec3.ZERO;
            }
            return;
        }
        if(bank()!=null && (stage!=HUNTING || tickCount%20==0) && alongBank())return;
        if (getTarget()!=null) {
            strike(getTarget());
            return;
        }
        if (distanceToSqr(top(rock))>.0064) { approach(); return; }
        pulling=0;
        line(null);
        motion=Vec3.ZERO;
        considerBank();
        if(stage==HOMEWARD)return;
        if (rest==0 && tickCount%20==0) {
            for (var fish:level().getEntitiesOfClass(AbstractFish.class,getBoundingBox().inflate(2.4,1.8,2.4),this::prey)) {
                var surface=new Vec3(fish.getX(),getY()+.1,fish.getZ());
                if (fish.distanceToSqr(top(rock))>9 || !clear(position().add(0,.1,0),surface)
                        || !clear(surface,fish.getBoundingBox().getCenter())) continue;
                setTarget(fish);
                dive=14;
                break;
            }
        }
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isEffectiveAi() || motion==null) {
            super.travel(input);
            return;
        }
        if (motion.horizontalDistanceSqr()>.00001) {
            float yaw=(float)Math.toDegrees(Math.atan2(-motion.x,motion.z));
            setYRot(tether()==null?yaw:yaw+180);
            yBodyRot=yHeadRot=getYRot();
        }
        setDeltaMovement(motion);
        move(MoverType.SELF,motion);
    }
}
