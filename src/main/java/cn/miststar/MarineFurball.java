package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.food.Foods;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class MarineFurball extends WaterAnimal {
    static final String ID="marine_furball", DROP=ID+"_down", FLESH=ID+"_flesh";
    static DeferredHolder<EntityType<?>, EntityType<MarineFurball>> TYPE;
    private static final ResourceLocation ISLES=ResourceLocation.parse("miststar:star_isles");
    private Vec3 course=Vec3.ZERO;
    private int flee;
    private boolean violet;

    static void register() {
        TYPE=Wildlife.animal(ID,MarineFurball::new,.19f,.17f,()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,3));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
        Wildlife.item(FLESH,Flesh::new);
    }
    MarineFurball(EntityType<? extends MarineFurball> type,Level level) { super(type,level); }
    @Override public float getPickRadius() { return .09f; }
    @Override public int getMaxSpawnClusterSize() { return 4; }
    void preview(int form) { violet=form==1; }
    boolean tide() { return isAddedToLevel()?(getUUID().getLeastSignificantBits()&3)==0:violet; }

    static boolean habitat(EntityType<MarineFurball> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (!w.hasChunkAt(p) || !w.isWaterAt(p) || !w.getBlockState(p).getCollisionShape(w,p).isEmpty()) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        int depth=w.getSeaLevel()-p.getY();
        return depth>=1 && depth<=10 && w.getBiome(p).is(ISLES) && w.isWaterAt(p.below())
                && w.getEntitiesOfClass(MarineFurball.class,new AABB(p).inflate(16),Entity::isAlive).size()<10;
    }
    private boolean open(Vec3 next) {
        var p=BlockPos.containing(next);
        return level().hasChunkAt(p) && level().isWaterAt(p) && level().getBlockState(p).getCollisionShape(level(),p).isEmpty();
    }
    @Override public boolean hurt(DamageSource hit,float amount) {
        if (!super.hurt(hit,amount)) return false;
        if (isAlive() && level() instanceof ServerLevel) {
            var from=hit.getSourcePosition();
            course=from==null?getLookAngle().reverse():position().subtract(from).normalize();
            flee=30;
        }
        return true;
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isEffectiveAi() || !isInWater()) { super.travel(input); return; }
        if (course.lengthSqr()<.01 || horizontalCollision || verticalCollision || flee==0 && (tickCount+getId())%52==0)
            course=Vec3.directionFromRotation(random.nextFloat()*58-29,random.nextFloat()*360);
        if (!open(position().add(course.scale(.42)))) course=course.reverse();
        double pace=flee>0?.14:.023+.012*Math.sin((tickCount+getId())*Math.PI/20);
        if (flee>0) flee--;
        var v=getDeltaMovement().lerp(course.scale(pace),.24);
        if (!open(position().add(v))) v=Vec3.ZERO;
        setDeltaMovement(v);
        move(MoverType.SELF,v);
        if (v.horizontalDistanceSqr()>.00001) setYRot((float)Math.toDegrees(Math.atan2(-v.x,v.z)));
        yHeadRot=yBodyRot=getYRot();
    }
    private static final class Flesh extends Item {
        Flesh() { super(new Properties().food(Foods.COD)); }
        @Override public ItemStack finishUsingItem(ItemStack stack,Level level,LivingEntity user) {
            var rest=super.finishUsingItem(stack,level,user);
            if (user instanceof net.minecraft.server.level.ServerPlayer player) Wildlife.award(player,"know_your_catch");
            return rest;
        }
    }
}
