package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class Conetooth extends WaterAnimal {
    static final String ID="conetooth_cave_fish", DROP=ID+"_observation";
    static DeferredHolder<EntityType<?>, EntityType<Conetooth>> TYPE;
    private BlockPos den;
    private int flee,rest,hunt;
    private Vec3 heading=Vec3.ZERO;

    static void register() {
        TYPE=Wildlife.animal(ID,Conetooth::new,4.4f,2.6f,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,76).add(Attributes.ATTACK_DAMAGE,9));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    Conetooth(EntityType<? extends Conetooth> type,Level w) { super(type,w); }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(4); }
    static boolean habitat(EntityType<Conetooth> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION) {
            if (p.getY()>w.getSeaLevel()-10 || !w.getBiome(p).is(DrapeWorm.ABYSS)) return false;
            if (!w.getEntitiesOfClass(Conetooth.class,new AABB(p).inflate(64),Entity::isAlive).isEmpty()) return false;
        }
        for (var q:BlockPos.betweenClosed(p.offset(-2,0,-2),p.offset(2,2,2)))
            if (!w.hasChunkAt(q) || !w.isWaterAt(q)) return false;
        return true;
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (den!=null) tag.putLong("Den",den.asLong());
        tag.putInt("Rest",rest);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Den")) den=BlockPos.of(tag.getLong("Den"));
        rest=tag.getInt("Rest");
    }
    @Override public boolean hurt(DamageSource hit,float amount) {
        boolean electric=hit.getEntity() instanceof AuroraFish || hit.is(DamageTypes.LIGHTNING_BOLT);
        if (electric) amount*=2;
        else if (!hit.is(DamageTypeTags.BYPASSES_ARMOR) && (hit.is(DamageTypeTags.IS_FIRE) || hit.is(DamageTypes.MOB_ATTACK))) amount*=.45f;
        if (!super.hurt(hit,amount)) return false;
        if (electric) {
            flee=100;
            rest=200;
            setTarget(null);
            var from=hit.getSourcePosition();
            heading=from==null?getLookAngle():position().subtract(from).normalize();
        } else if (hit.getEntity() instanceof LivingEntity attacker && freeTarget(attacker) && flee==0) {
            setTarget(attacker);
            hunt=100;
        }
        return true;
    }
    void chase(LivingEntity e) {
        if (rest>0 || flee>0 || getTarget()==e || !freeTarget(e)) return;
        setTarget(e);
        hunt=80;
    }
    boolean freeTarget(LivingEntity e) {
        if (!e.isAlive() || !e.isInWater() || !hasLineOfSight(e)) return false;
        if (e instanceof Player p) return !p.isCreative() && !p.isSpectator() && level().getDifficulty()!=Difficulty.PEACEFUL;
        return e instanceof AbstractFish fish && !fish.fromBucket() && !fish.hasCustomName() && fish.getType()!=Wildlife.CLEANER.get();
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi() || !isInWater()) {
            super.travel(input);
            return;
        }
        if (den==null) den=blockPosition();
        if (rest>0) rest--;
        if (flee>0) flee--;
        if (getTarget()==null && rest==0 && tickCount%20==0 && den.distSqr(blockPosition())<900) {
            for (var prey:level().getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(9,4,9),this::freeTarget)) {
                setTarget(prey);
                hunt=80;
                break;
            }
        }
        var prey=getTarget();
        if (prey!=null) {
            if (--hunt<=0 || !freeTarget(prey) || den.distSqr(blockPosition())>1600) {
                setTarget(null);
                rest=120;
            } else {
                heading=prey.getBoundingBox().getCenter().subtract(getBoundingBox().getCenter()).normalize();
                var snout=getBoundingBox().getCenter().add(heading.scale(3.8));
                if (prey.getBoundingBox().inflate(1.25).contains(snout) || getBoundingBox().intersects(prey.getBoundingBox())) {
                    doHurtTarget(prey);
                    setTarget(null);
                    rest=240;
                }
            }
        } else if (horizontalCollision || verticalCollision || heading==Vec3.ZERO || flee==0 && tickCount%64==0) {
            double angle=random.nextDouble()*Math.PI*2;
            var aim=den.getCenter().add(20*Math.cos(angle),random.nextInt(9)-4,20*Math.sin(angle));
            heading=aim.subtract(position()).normalize();
        }
        var v=getDeltaMovement().lerp(heading.scale(flee>0?.43:getTarget()==null?.16:.34),.22);
        setDeltaMovement(v);
        move(MoverType.SELF,v);
        setYRot((float)Math.toDegrees(Math.atan2(-v.x,v.z)));
        yBodyRot=yHeadRot=getYRot();
    }
}
