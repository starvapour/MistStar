package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.food.Foods;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class Baitfish extends AbstractFish {
    static final String ID="baitfish", DROP=ID+"_raw", BUCKET=ID+"_bucket";
    static DeferredHolder<EntityType<?>, EntityType<Baitfish>> TYPE;
    private static final ResourceLocation SHELF=ResourceLocation.parse("miststar:rainbow_shelf");
    private static final ResourceLocation RIVER=ResourceLocation.parse("miststar:river");
    private Vec3 course=Vec3.ZERO;
    private int flee;
    static void register() {
        TYPE=Wildlife.animal(ID,Baitfish::new,.14f,.0625f,AbstractFish::createAttributes);
        Wildlife.item(DROP,()->new Item(new Item.Properties().food(Foods.COD)));
    }
    Baitfish(EntityType<? extends Baitfish> type,Level level) { super(type,level); }
    @Override protected void registerGoals() {}
    @Override public int getMaxSpawnClusterSize() { return 9; }
    @Override public float getPickRadius() { return .1125f; }
    @Override protected SoundEvent getFlopSound() { return SoundEvents.COD_FLOP; }
    @Override public ItemStack getBucketItemStack() { return new ItemStack(Wildlife.get(BUCKET)); }
    @Override public void saveToBucketTag(ItemStack bucket) {
        super.saveToBucketTag(bucket);
        FishNursery.save(this,bucket);
    }
    @Override public void loadFromBucketTag(CompoundTag tag) {
        super.loadFromBucketTag(tag);
        FishNursery.load(this,tag);
    }
    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        var result=super.mobInteract(player,hand);
        if (isRemoved() && result.consumesAction() && player instanceof net.minecraft.server.level.ServerPlayer sp)
            Wildlife.award(sp,"silver_cloud");
        return result;
    }
    static boolean habitat(EntityType<Baitfish> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (!w.hasChunkAt(p) || !w.isWaterAt(p) || !w.getBlockState(p).getCollisionShape(w,p).isEmpty()) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        if (!w.getBiome(p).is(SHELF) && !w.getBiome(p).is(RIVER)) return false;
        return w.isWaterAt(p.below()) && w.canSeeSkyFromBelowWater(p)
                && w.getEntitiesOfClass(Baitfish.class,new AABB(p).inflate(12),Entity::isAlive).size()<18;
    }
    private boolean open(BlockPos p) {
        return level().hasChunkAt(p) && level().isWaterAt(p) && level().getBlockState(p).getCollisionShape(level(),p).isEmpty();
    }
    private Vec3 forward() {
        return Vec3.directionFromRotation(random.nextFloat()*28-14,random.nextFloat()*360);
    }
    void scatter(Vec3 source) {
        Vec3 away=position().subtract(source).multiply(1,.3,1).normalize();
        course=away.lengthSqr()<.01?forward():away;
        flee=22;
    }
    boolean fleeing() { return flee>0; }
    @Override public boolean hurt(DamageSource hit,float amount) {
        Vec3 at=position();
        if (!super.hurt(hit,amount)) return false;
        if (level() instanceof ServerLevel w) {
            var source=hit.getSourcePosition();
            for (var fish:w.getEntitiesOfClass(Baitfish.class,getBoundingBox().inflate(4),Entity::isAlive))
                fish.scatter(source==null?at:source);
        }
        return true;
    }
    private void steer() {
        var world=(ServerLevel)level();
        var area=getBoundingBox().inflate(3);
        var crab=AiSearch.first(world,RiffleGrappler.class,area,
                e->e.isAlive() && distanceToSqr(e)<2.25 && e.getDeltaMovement().lengthSqr()>.001);
        if (crab!=null) {
            scatter(crab.position());
            return;
        }
        var boat=AiSearch.first(world,Boat.class,area,e->e.isAlive() && e.getDeltaMovement().horizontalDistanceSqr()>.001);
        if (boat!=null) {
            var v=boat.getDeltaMovement();
            var right=new Vec3(-v.z,0,v.x).normalize();
            double side=position().subtract(boat.position()).dot(right);
            course=right.scale(side<0 || side==0 && (getId()&1)==0?-1:1);
            flee=9;
            return;
        }
        // 按邻鱼原有顺序累加各轴，避免每条邻鱼都创建新的合计向量。
        double sx=0,sy=0,sz=0,hx=0,hy=0,hz=0;
        Vec3 separate=Vec3.ZERO;
        int count=0;
        for (var peer:level().getEntitiesOfClass(Baitfish.class,area.inflate(5),e->e!=this && e.isAlive())) {
            double dx=peer.getX()-getX(),dy=peer.getY()-getY(),dz=peer.getZ()-getZ();
            sx+=dx;
            sy+=dy;
            sz+=dz;
            var heading=peer.course;
            hx+=heading.x;
            hy+=heading.y;
            hz+=heading.z;
            if (dx*dx+dy*dy+dz*dz<.09) separate=separate.subtract(new Vec3(dx,dy,dz).normalize());
            count++;
        }
        if (count>0) {
            double cohesion=.75/count,alignment=.7/count;
            course=course.scale(.55).add(sx*cohesion,sy*cohesion,sz*cohesion)
                    .add(hx*alignment,hy*alignment,hz*alignment).add(separate).normalize();
        } else if (random.nextInt(5)==0) course=forward();
    }
    private BlockPos ahead(Vec3 heading) {
        return BlockPos.containing(getX()+heading.x*.3,getY()+heading.y*.3,getZ()+heading.z*.3);
    }
    Vec3 swimVelocity() {
        BlockPos probe=ahead(course);
        boolean clear=open(probe);
        if (!clear) {
            var left=new Vec3(-course.z,0,course.x).normalize();
            if (left.lengthSqr()<.01) left=forward();
            probe=ahead(left);
            clear=open(probe);
            course=clear?left:course.reverse();
        }
        var v=getDeltaMovement().lerp(course.scale(flee>0?.17:.058),flee>0?.52:.21);
        if (flee>0) flee--;
        // 预探与实际落点常在同格。仅在本次移动内复用，转弯和跨格仍按实际落点检测。
        var next=BlockPos.containing(getX()+v.x,getY()+v.y,getZ()+v.z);
        return (next.equals(probe)?clear:open(next))?v:Vec3.ZERO;
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isEffectiveAi() || !isInWater()) { super.travel(input); return; }
        if (course.lengthSqr()<.01) course=forward();
        if (flee==0 && (tickCount+getId())%8==0) steer();
        var v=swimVelocity();
        setDeltaMovement(v);
        move(MoverType.SELF,v);
        if (v.horizontalDistanceSqr()>.00001) setYRot((float)Math.toDegrees(Math.atan2(-v.x,v.z)));
        yHeadRot=yBodyRot=getYRot();
    }
}
