package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.*;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class SpiralSnail extends PathfinderMob {
    static final String ID="spiral_snail", PLATE=ID+"_brood_plate";
    static DeferredHolder<EntityType<?>, EntityType<SpiralSnail>> TYPE;
    private static final EntityDataAccessor<Boolean> SHED=SynchedEntityData.defineId(SpiralSnail.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> CHEW=SynchedEntityData.defineId(SpiralSnail.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> FLY=SynchedEntityData.defineId(SpiralSnail.class,EntityDataSerializers.BOOLEAN);
    private int feeding,trust,flight,rest=180;
    private float lift,previous;

    static void register() {
        TYPE=Wildlife.animal(ID,SpiralSnail::new,1.9f,2.24f,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,32).add(Attributes.ARMOR,6));
        Wildlife.item(PLATE,()->new Item(new Item.Properties()));
    }
    SpiralSnail(EntityType<? extends SpiralSnail> type,Level level) { super(type,level); }

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(SHED,false);
        b.define(CHEW,false);
        b.define(FLY,false);
    }
    boolean shed() { return entityData.get(SHED); }
    boolean chewing() { return entityData.get(CHEW); }
    float lift(float partial) { return Mth.lerp(partial,previous,lift); }

    static boolean habitat(EntityType<SpiralSnail> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        var ground=w.getBlockState(p.below());
        if (!(ground.is(BlockTags.DIRT) || ground.is(Shore.block("indigo_mat_soil"))) || !w.canSeeSky(p.above(2))) return false;
        return w.getEntitiesOfClass(SpiralSnail.class,new AABB(p).inflate(32,16,32),Entity::isAlive).isEmpty();
    }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Shed",shed());
        tag.putInt("Trust",trust);
        tag.putInt("Flight",flight);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(SHED,tag.getBoolean("Shed"));
        trust=tag.getInt("Trust");
        flight=tag.getInt("Flight");
    }

    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand) {
        var stack=p.getItemInHand(hand);
        if (stack.is(Shore.block("indigo_mat_soil").asItem()) && !chewing() && !isVehicle() && onGround()) {
            if (!level().isClientSide) {
                stack.consume(1,p);
                feeding=48;
                entityData.set(CHEW,true);
                heal(4);
                trust=1200;
                playSound(SoundEvents.GENERIC_EAT,1,.65f);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (stack.isEmpty() && !p.isSecondaryUseActive() && !shed() && !isVehicle()) {
            if (!level().isClientSide) {
                if (trust<=0 || feeding>0 || !onGround()) {
                    p.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.miststar.snail_feed"),true);
                } else if (p.startRiding(this)) {
                    trust=0;
                    launch(160);
                }
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.mobInteract(p,hand);
    }

    private void launch(int duration) {
        flight=duration;
        rest=400+random.nextInt(500);
        playSound(SoundEvents.ELYTRA_FLYING,.65f,.55f);
    }
    @Override public boolean hurt(DamageSource hit,float amount) {
        if (!super.hurt(hit,amount)) return false;
        if (!level().isClientSide && isAlive() && !isVehicle()) {
            if (!shed() && getHealth()<=getMaxHealth()*.3f && level().getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT)) {
                entityData.set(SHED,true);
                spawnAtLocation(Wildlife.get(PLATE));
            }
            feeding=trust=0;
            entityData.set(CHEW,false);
            launch(90);
        }
        return true;
    }
    @Override public boolean causeFallDamage(float distance,float multiplier,DamageSource source) { return false; }
    @Override public void tick() {
        super.tick();
        previous=lift;
        lift=Mth.approach(lift,entityData.get(FLY)?1:0,.1f);
    }

    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi()) return;
        if (feeding>0 && --feeding==0) entityData.set(CHEW,false);
        if (trust>0) trust--;
        if (flight==0 && onGround() && !isVehicle() && trust==0 && --rest<=0) {
            setYRot(random.nextFloat()*360);
            launch(60+random.nextInt(70));
        }
        // 飞行结束后缓降，接地前保留乘员
        boolean flying=flight>0;
        entityData.set(FLY,flying);
        Vec3 motion;
        if (flying) {
            flight--;
            double vertical=.075*Math.sin(tickCount*.1);
            if (getFirstPassenger() instanceof Player rider) {
                setYRot(Mth.approachDegrees(getYRot(),rider.getYRot(),9));
                vertical=Mth.clamp(-rider.getXRot()*.006,-.3,.35);
            } else if (horizontalCollision) setYRot(getYRot()+90);
            if (onGround() || !level().isEmptyBlock(blockPosition().below(2))) vertical=.28;
            yHeadRot=yBodyRot=getYRot();
            var ahead=Vec3.directionFromRotation(0,getYRot()).scale(isVehicle()?.45:shed()?.38:.21);
            motion=ahead.add(0,vertical,0);
            if (!level().hasChunkAt(BlockPos.containing(position().add(motion.scale(4))))
                    || isVehicle() && !level().noCollision(this,getBoundingBox().expandTowards(motion).expandTowards(0,1.9,0))) {
                flight=0;
                motion=Vec3.ZERO;
            }
        } else {
            if (onGround() && isVehicle()) ejectPassengers();
            motion=isInWater()?new Vec3(0,.05,0):new Vec3(0,-.18,0);
        }
        setDeltaMovement(motion);
        boolean grounded=onGround();
        move(MoverType.SELF,motion);
        if (grounded && flying && motion.y>0 && !onGround() && getFirstPassenger() instanceof Player rider)
            Wildlife.award(rider,"snail_flight");
    }
}
