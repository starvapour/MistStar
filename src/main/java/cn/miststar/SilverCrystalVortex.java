package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class SilverCrystalVortex extends PathfinderMob {
    static final String ID="silver_crystal_vortex",DROP=ID+"_observation";
    static DeferredHolder<EntityType<?>, EntityType<SilverCrystalVortex>> TYPE;
    private static final EntityDataAccessor<Long> START=SynchedEntityData.defineId(SilverCrystalVortex.class,EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Boolean> COILED=SynchedEntityData.defineId(SilverCrystalVortex.class,EntityDataSerializers.BOOLEAN);
    private Vec3 course=Vec3.ZERO;
    private int retreat;
    private int preview=-1;

    static void register() {
        TYPE=Wildlife.animal(ID,SilverCrystalVortex::new,.75f,.5625f,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,6).add(Attributes.MOVEMENT_SPEED,.19));
        Wildlife.item(DROP,Shard::new);
    }
    SilverCrystalVortex(EntityType<? extends SilverCrystalVortex> type,Level level) { super(type,level); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(START,Long.MIN_VALUE);
        b.define(COILED,false);
    }
    boolean perched() { return entityData.get(COILED); }
    float gesture(float partial) {
        if (preview>=0) return switch(preview) {
            case 1 -> 43;
            case 2 -> 72;
            case 3 -> 196;
            default -> -1;
        };
        long start=entityData.get(START);
        if (!isAlive() || start==Long.MIN_VALUE) return -1;
        long elapsed=level().getGameTime()-start;
        return elapsed>=0 && elapsed<252?elapsed+partial:-1;
    }
    void preview(int form) {
        if (isAddedToLevel()) return;
        preview=form;
        entityData.set(COILED,form!=0);
    }
    static boolean habitat(EntityType<SilverCrystalVortex> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random) {
        if (reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION || !w.hasChunkAt(p)) return false;
        var box=type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        return w.noCollision(box) && !w.containsAnyLiquid(box) && w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        return w instanceof ServerLevelAccessor s && habitat(TYPE.get(),s,reason,blockPosition(),random);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putLong("GestureStart",entityData.get(START));
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("GestureStart")) entityData.set(START,tag.getLong("GestureStart"));
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (!level().isClientSide) {
            entityData.set(START,Long.MIN_VALUE);
            entityData.set(COILED,false);
            retreat=42;
            var from=source.getSourcePosition();
            if (from!=null) course=position().subtract(from).multiply(1,0,1).normalize();
        }
        return true;
    }
    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        if (player.isSpectator() || !player.isAlive() || !isAlive() || !player.getItemInHand(hand).isEmpty()
                || player.distanceToSqr(this)>16 || !player.hasLineOfSight(this))
            return super.mobInteract(player,hand);
        if (!level().isClientSide && gesture(0)<0 && retreat==0) {
            var delta=player.position().subtract(position());
            setYRot((float)Math.toDegrees(Math.atan2(-delta.x,delta.z)));
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
            entityData.set(START,level().getGameTime());
            Wildlife.award(player,"mist_conversation");
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    // 星茧的渔获留在有支撑的岸上。玩家或外力仍可令其落水，不改变星海判定。
    boolean clearStep(Vec3 step) {
        var box=getBoundingBox().expandTowards(step);
        if (!level().hasChunksAt(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ))
                || !level().noCollision(this,box) || level().containsAnyLiquid(box)) return false;
        for(var b:BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY-.1,box.minZ),BlockPos.containing(box.maxX,box.minY-.1,box.maxZ))) {
            if (level().dimension()==Cocoon.KEY && !Cocoon.island(b.getX(),b.getZ())) return false;
            if (!level().getBlockState(b).isFaceSturdy(level(),b,Direction.UP)) return false;
        }
        return true;
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        var support=level().getBlockState(blockPosition().below());
        boolean tree=onGround() && retreat==0 && (support.is(BlockTags.LEAVES) || support.is(BlockTags.LOGS));
        entityData.set(COILED,tree);
        float g=gesture(0);
        if (g<0 && entityData.get(START)!=Long.MIN_VALUE) entityData.set(START,Long.MIN_VALUE);
        if (!onGround() || isPassenger()) return;
        boolean dark=level().isNight() || level().getMaxLocalRawBrightness(blockPosition())<7;
        if (tree || g>=0 || !dark && retreat<=0) {
            setDeltaMovement(0,getDeltaMovement().y,0);
            return;
        }
        if (course.lengthSqr()<.01) course=Vec3.directionFromRotation(0,getYRot());
        if (retreat>0) retreat--;
        else if ((tickCount+getId())%28==0) course=course.yRot((random.nextFloat()-.5f)*2.35f);
        double speed=retreat>0?.111:.047;
        if (!clearStep(course.scale(speed*3))) {
            course=course.yRot(2.44f);
            setDeltaMovement(0,getDeltaMovement().y,0);
            return;
        }
        setYRot((float)Math.toDegrees(Math.atan2(-course.x,course.z)));
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
        setDeltaMovement(course.scale(speed).add(0,getDeltaMovement().y,0));
    }

    @Override public boolean removeWhenFarAway(double distance) { return false; }

    private static final class Shard extends Item {
        Shard() { super(new Item.Properties()); }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player p,InteractionHand hand) {
            var shard=p.getItemInHand(hand);
            if (p.isSpectator()) return InteractionResultHolder.pass(shard);
            if (w instanceof ServerLevel) {
                p.displayClientMessage(Component.translatable("message.miststar.crystal_echo"),true);
                p.getCooldowns().addCooldown(this,40);
            }
            return InteractionResultHolder.sidedSuccess(shard,w.isClientSide);
        }
    }
}
