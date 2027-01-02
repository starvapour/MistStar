package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class VineAnemone extends WaterAnimal {
    static final String ID="vine_anemone", DROP=ID+"_tentacle";
    static DeferredHolder<EntityType<?>, EntityType<VineAnemone>> TYPE;
    private static final ResourceLocation SHELF=ResourceLocation.parse("miststar:rainbow_shelf");
    static final byte REST=0, STEP=1, GRAZE=2;
    private static final EntityDataAccessor<Byte> MODE=SynchedEntityData.defineId(VineAnemone.class,EntityDataSerializers.BYTE);
    private BlockPos food;
    private int recovery,pause;
    private Vec3 course=Vec3.ZERO;
    static void register() {
        TYPE=Wildlife.animal(ID,VineAnemone::new,1.24f,.72f,()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,12));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    VineAnemone(EntityType<? extends VineAnemone> type,Level level) { super(type,level); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE,REST);
    }
    @Override public int getMaxSpawnClusterSize() { return 2; }
    byte mode() { return entityData.get(MODE); }
    void preview(int form) { if (!isAddedToLevel()) entityData.set(MODE,form==1?REST:STEP); }
    @Override public boolean isPushedByFluid() { return !onGround(); }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("MistRecovery",recovery);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        recovery=Math.clamp(tag.getInt("MistRecovery"),0,300);
    }
    private static boolean supported(LevelReader w,BlockPos p) {
        var floor=p.below();
        return w.hasChunkAt(p) && w.isWaterAt(p) && w.getBlockState(p).getCollisionShape(w,p).isEmpty()
                && w.getBlockState(floor).isFaceSturdy(w,floor,Direction.UP);
    }
    static BlockPos meadow(LevelReader w,BlockPos p) {
        for (var q:BlockPos.withinManhattan(p,4,0,4))
            if (w.hasChunkAt(q) && w.getBlockState(q).is(Shore.block("meadow_seagrass")) && supported(w,q)) return q.immutable();
        return null;
    }
    static boolean habitat(EntityType<VineAnemone> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (!w.hasChunkAt(p) || !w.isWaterAt(p) || !w.getBlockState(p).getCollisionShape(w,p).isEmpty()) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        if (!w.getBiome(p).is(SHELF)) return false;
        var q=p;
        for (int i=0;i<12 && w.isWaterAt(q.below());i++) q=q.below();
        if (!supported(w,q) || !w.isWaterAt(q.above()) || meadow(w,q)==null) return false;
        return w.getEntitiesOfClass(VineAnemone.class,new AABB(q).inflate(16),Entity::isAlive).size()<4;
    }
    private void repel(ServerLevel w,LivingEntity attacker) {
        recovery=300;
        pause=40;
        entityData.set(MODE,REST);
        boolean shield=attacker instanceof AuroraFish;
        for (int i=0;i<8;i++) {
            double a=Math.PI*i/4;
            w.sendParticles(shield?ParticleTypes.ELECTRIC_SPARK:ParticleTypes.SQUID_INK,
                    getX()+.42*Math.cos(a),getY()+.1,getZ()+.42*Math.sin(a),3,.09,.09,.09,.018);
        }
        if (!shield) attacker.addEffect(new MobEffectInstance(MobEffects.POISON,60,0),this);
    }
    @Override public boolean hurt(DamageSource hit,float amount) {
        if (!super.hurt(hit,amount)) return false;
        if (isAlive() && level() instanceof ServerLevel w) {
            pause=25;
            if (recovery==0 && getHealth()<=4 && isInWater() && hit.getEntity() instanceof LivingEntity attacker
                    && attacker.isAlive() && attacker.isInWater() && distanceToSqr(attacker)<6.25 && hasLineOfSight(attacker)
                    && (!(attacker instanceof Player player) || !player.isCreative() && !player.isSpectator() && w.getDifficulty()!=Difficulty.PEACEFUL))
                repel(w,attacker);
        }
        return true;
    }
    private boolean footing(Vec3 p) {
        double r=.39*getScale();
        for (int i=0;i<4;i++) if (!supported(level(),BlockPos.containing(p.add((i&1)==0?r:-r,0,(i&2)==0?r:-r)))) return false;
        return supported(level(),BlockPos.containing(p));
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isEffectiveAi() || !isInWater()) { super.travel(input); return; }
        if (recovery>0) recovery--;
        var p=blockPosition();
        if (!supported(level(),p) || getY()-p.getY()>.001) {
            entityData.set(MODE,REST);
            var fall=new Vec3(0,-.08,0);
            setDeltaMovement(fall);
            move(MoverType.SELF,fall);
            return;
        }
        setDeltaMovement(Vec3.ZERO);
        if (pause>0) {
            pause--;
            entityData.set(MODE,REST);
            return;
        }
        if (food!=null && (!level().hasChunkAt(food) || !level().getBlockState(food).is(Shore.block("meadow_seagrass")))) food=null;
        if ((tickCount+getId())%40==0) food=meadow(level(),p);
        if (food!=null) {
            var d=Vec3.atBottomCenterOf(food).subtract(position());
            if (d.lengthSqr()<.16) {
                entityData.set(MODE,GRAZE);
                if ((tickCount+getId())%60==0) {
                    heal(1);
                    if (level() instanceof ServerLevel w)
                        for (var player:w.players()) if (distanceToSqr(player)<=36 && player.isUnderWater() && player.hasLineOfSight(this))
                            Wildlife.award(player,"vine_on_foot");
                }
                return;
            }
            course=d.multiply(1,0,1).normalize();
        } else if (course.lengthSqr()<.01 || (tickCount+getId())%100==0) {
            course=Vec3.directionFromRotation(0,random.nextFloat()*360);
            pause=12;
        }
        var v=course.scale(.65/16*5.3/(.6*32));
        if (!footing(position().add(v)) || !level().noCollision(this,getBoundingBox().move(v))) {
            course=course.reverse();
            food=null;
            pause=14;
            entityData.set(MODE,REST);
            return;
        }
        entityData.set(MODE,STEP);
        setDeltaMovement(v);
        move(MoverType.SELF,v);
        setYRot((float)Math.toDegrees(Math.atan2(-v.x,v.z)));
        yHeadRot=yBodyRot=getYRot();
    }
}
