package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.*;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class AncientDrillCrab extends WaterAnimal {
    static final String ID="ancient_drill_crab", DROP=ID+"_carapace_observation";
    static DeferredHolder<EntityType<?>, EntityType<AncientDrillCrab>> TYPE;
    private static final EntityDataAccessor<Byte> DEPTH=SynchedEntityData.defineId(AncientDrillCrab.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> ACTIVE=SynchedEntityData.defineId(AncientDrillCrab.class,EntityDataSerializers.BOOLEAN);
    private WaterAnimal quarry;
    private int wait,rest,chase,grip;

    static void register() {
        TYPE=Wildlife.animal(ID,AncientDrillCrab::new,6.8f,1.85f,()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,110)
                .add(Attributes.ARMOR,16).add(Attributes.KNOCKBACK_RESISTANCE,.95));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    AncientDrillCrab(EntityType<? extends AncientDrillCrab> type,Level level) { super(type,level); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(DEPTH,(byte)0);
        b.define(ACTIVE,false);
    }
    int depth() { return entityData.get(DEPTH); }
    boolean active() { return entityData.get(ACTIVE); }
    boolean holding() { return grip>0; }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    static boolean habitat(EntityType<AncientDrillCrab> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (!w.hasChunkAt(p) || !w.isWaterAt(p)) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        if (!w.getBiome(p).is(DrapeWorm.ABYSS) || w.getSeaLevel()-p.getY()<12) return false;
        var q=p;
        for (int i=0;i<7 && w.isWaterAt(q);i++) q=q.below();
        if (!w.getBlockState(q).isFaceSturdy(w,q,Direction.UP)) return false;
        for (int x=-3;x<=3;x+=3) for (int z=-3;z<=3;z+=3) {
            var check=p.offset(x,0,z);
            if (!w.hasChunkAt(check) || !w.isWaterAt(check) || !w.isWaterAt(check.above())) return false;
        }
        return w.getEntitiesOfClass(AncientDrillCrab.class,new AABB(p).inflate(64),Entity::isAlive).isEmpty();
    }
    private boolean prey(WaterAnimal e) {
        if (!e.isAlive() || e.level()!=level() || !e.isInWater() || e.isBaby() || e.isPassenger()
                || e.isPersistenceRequired() || e.hasCustomName() || e.isLeashed()) return false;
        if (!(e instanceof SighWhale || e instanceof OceanSquid || e instanceof EchoBasinWhale)) return false;
        return e.getHealth()<e.getMaxHealth() && distanceToSqr(e)<=14*14 && hasLineOfSight(e);
    }
    private void surface(ServerLevel w) {
        wait=0;
        if (depth()==0) return;
        entityData.set(DEPTH,(byte)0);
        var state=w.getBlockState(blockPosition().below());
        if (!state.isAir()) w.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,state),getX(),getY()+.45,getZ(),64,1.6,.35,1.6,.1);
        playSound(SoundEvents.GENERIC_EXPLODE.value(),.65f,.55f);
        for (int i=0;i<16;i++) {
            double angle=i*Math.PI/4;
            double r=1.3+i*.13;
            w.sendParticles(ParticleTypes.BUBBLE,getX()+Math.cos(angle)*r,getY()+.13*i,getZ()+Math.sin(angle)*r,4,.13,.1,.13,.05);
        }
    }
    private void release() {
        entityData.set(ACTIVE,false);
        quarry=null;
        grip=0;
        rest=140;
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (level() instanceof ServerLevel w) {
            surface(w);
            if (amount>=6) release();
        }
        return true;
    }
    private void seize(ServerLevel w) {
        if (--chase<=0 || !prey(quarry)) { release(); return; }
        var delta=quarry.position().subtract(position());
        setYRot((float)Math.toDegrees(Math.atan2(-delta.x,delta.z))+90);
        yHeadRot=yBodyRot=getYRot();
        if (!getBoundingBox().inflate(.35,.6,.35).intersects(quarry.getBoundingBox())) {
            if (grip>0 || Math.abs(delta.y)>5) { release(); return; }
            var step=delta.normalize().scale(.145);
            if (!w.hasChunkAt(BlockPos.containing(position().add(step))) || !w.noCollision(this,getBoundingBox().move(step))) {
                release();
                return;
            }
            move(MoverType.SELF,step);
            return;
        }
        // 只施加短时向内下方的牵引，碰撞交给实际移动处理，不传送或骑乘绑定
        var target=quarry;
        var pull=delta.multiply(1,0,1).normalize().scale(-.13).add(0,-.14,0);
        target.setDeltaMovement(pull);
        if (w.noCollision(target,target.getBoundingBox().move(pull))) target.move(MoverType.SELF,pull);
        if (grip%16==0) {
            if (!target.hurt(damageSources().mobAttack(this),CombatTiers.damage(this)) || quarry!=target) { release(); return; }
            if (grip==0) for (var p:w.players()) if (distanceToSqr(p)<=24*24 && p.hasLineOfSight(this)) Wildlife.award(p,"spiral_grip");
        }
        if (++grip>=64 || !target.isAlive()) release();
    }
    @Override public void travel(Vec3 input) {
        if (ShellCombat.travel(this)) {
            if (quarry!=null) release();
            return;
        }
        if (!isEffectiveAi() || !isInWater()) {
            if (!level().isClientSide && !isInWater()) {
                entityData.set(DEPTH,(byte)0);
                if (quarry!=null) release();
            }
            super.travel(input);
            return;
        }
        var w=(ServerLevel)level();
        setDeltaMovement(Vec3.ZERO);
        if (rest>0) rest--;
        if (quarry!=null) { seize(w); return; }
        var bottom=blockPosition().below();
        if (!w.getBlockState(bottom).isFaceSturdy(w,bottom,Direction.UP) || getY()-blockPosition().getY()>.01) {
            wait=0;
            entityData.set(DEPTH,(byte)0);
            move(MoverType.SELF,new Vec3(0,-.09,0));
            return;
        }
        if (rest>0) return;
        if (getTarget()!=null && getTarget().isInWater() && DayNightEcology.active(w)) {
            surface(w);
            var dir=getTarget().position().subtract(position()).multiply(1,0,1).normalize();
            setYRot((float)Math.toDegrees(Math.atan2(-dir.x,dir.z))+90);
            yHeadRot=yBodyRot=getYRot();
            move(MoverType.SELF,dir.scale(.14));
            return;
        }
        if (wait<60) wait++;
        if (wait>40 && depth()<10) entityData.set(DEPTH,(byte)(depth()+1));
        if (depth()<10 || (tickCount+getId())%10!=0) return;
        double best=Double.MAX_VALUE;
        for (var victim:w.getEntitiesOfClass(WaterAnimal.class,getBoundingBox().inflate(11,5,11),this::prey)) {
            double d=distanceToSqr(victim);
            if (d<best) { best=d; quarry=victim; }
        }
        if (quarry!=null) {
            surface(w);
            entityData.set(ACTIVE,true);
            chase=110;
        }
    }
}
