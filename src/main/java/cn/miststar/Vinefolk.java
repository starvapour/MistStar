package cn.miststar;

import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.util.*;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class Vinefolk extends PathfinderMob implements Specimen.Animated {
    static final String ID="vinefolk",DROP="vinefolk_signal_powder";
    static final float WIDTH=1.6875f,HEIGHT=1.75f;
    static DeferredHolder<EntityType<?>, EntityType<Vinefolk>> TYPE;
    private static final EntityDataAccessor<Integer> MOOD=SynchedEntityData.defineId(Vinefolk.class,EntityDataSerializers.INT);
    private int rest,cooldown,retreat,greeting,together;
    private UUID companion;
    private Vec3 course=Vec3.ZERO;
    private int pose,weight,preview=-1;

    static void register() {
        TYPE=Wildlife.animal(ID,Vinefolk::new,WIDTH,HEIGHT,
                ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,14).add(Attributes.MOVEMENT_SPEED,.135));
        Wildlife.item(DROP,Signal::new);
    }
    Vinefolk(EntityType<? extends Vinefolk> type,Level world) {
        super(type,world);
        setPersistenceRequired();
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MOOD,0);
    }
    @Override public boolean canBeLeashed() { return false; }
    static boolean habitat(EntityType<Vinefolk> type,ServerLevelAccessor w,MobSpawnType why,BlockPos pos,RandomSource rng) {
        var box=type.getSpawnAABB(pos.getX()+.5,pos.getY(),pos.getZ()+.5);
        return CanopyFanbackGiant.allowed(why) && ShimmerMoteColony.air(w,box,null)
                && w.getBlockState(pos.below()).isFaceSturdy(w,pos.below(),Direction.UP)
                && w.getEntitiesOfClass(LivingEntity.class,box,Entity::isAlive).isEmpty();
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor world && habitat(TYPE.get(),world,why,blockPosition(),random);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("VinefolkRest",rest);
        tag.putInt("VinefolkCooldown",cooldown);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        rest=Math.clamp(tag.getInt("VinefolkRest"),0,120);
        cooldown=Math.clamp(tag.getInt("VinefolkCooldown"),rest,600);
        if (rest>0) entityData.set(MOOD,2);
    }
    int mood() { return entityData.get(MOOD); }
    boolean resting() { return rest>0; }
    boolean accompanies(Player p) { return p.getUUID().equals(companion); }
    void preview(int form) {
        if (isAddedToLevel()) return;
        preview=pose=form;
        weight=form==0?0:8;
    }
    @Override public void previewTick(int tick) {
        preview=0;
        int goal=(tick/88)%5;
        if (goal!=pose && weight>0) weight--;
        else {
            pose=goal;
            if (pose!=0) weight=Math.min(8,weight+1);
        }
    }
    int poseIndex() { return pose; }
    int weight() { return weight; }
    int frame(float partial) {
        if (preview<0 && (pose==3 || pose==4)) return Math.floorMod(Math.round(walkAnimation.position(partial)*8),32);
        return Math.floorMod((int)((tickCount+partial)*(preview>=0?.39:pose==1?.7:.39)),32);
    }
    @Override public void tick() {
        super.tick();
        if (!level().isClientSide) return;
        int goal=mood();
        if (goal!=pose && weight>0) weight--;
        else {
            pose=goal;
            if (pose!=0) weight=Math.min(8,weight+1);
        }
    }
    private static Component message(String key) {return Component.translatable("message.miststar.vinefolk."+key);}
    private boolean near(Player p,double range) {
        return isAlive() && !isRemoved() && p.level()==level() && p.isAlive() && !p.isRemoved()
                && !p.isSpectator() && distanceToSqr(p)<=range*range && p.hasLineOfSight(this);
    }
    private void turn(Vec3 offset) {
        setYRot((float)Math.toDegrees(Math.atan2(-offset.x,offset.z)));
        setYBodyRot(getYRot());
        setYHeadRot(getYRot());
    }
    private void pause(int mode) {
        setDeltaMovement(0,getDeltaMovement().y,0);
        entityData.set(MOOD,mode);
    }
    private void part() { companion=null;together=0; }
    private static boolean exchange(ServerPlayer p,InteractionHand hand) {
        var soil=p.getItemInHand(hand);
        var sample=new ItemStack(Wildlife.get(DROP));
        Survey.inventory(p);
        if (soil.getCount()==1 && !p.getAbilities().instabuild) p.setItemInHand(hand,sample);
        else {
            var inventory=p.getInventory();
            if (inventory.getFreeSlot()<0 && inventory.getSlotWithRemainingSpace(sample)<0) return false;
            if (!inventory.add(sample)) return false;
            soil.consume(1,p);
        }
        Survey.inventory(p);
        return true;
    }
    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        boolean soil=stack.is(Shore.block("indigo_mat_soil").asItem()),signal=stack.is(Wildlife.get(DROP));
        if (!near(player,4) || !stack.isEmpty() && !soil && !signal) return super.mobInteract(player,hand);
        if (stack.isEmpty() && hand==InteractionHand.MAIN_HAND && (player.getOffhandItem().is(Shore.block("indigo_mat_soil").asItem())
                || player.getOffhandItem().is(Wildlife.get(DROP)))) return InteractionResult.PASS;
        if (!(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
        String result;
        if (retreat>0 || resting() || companion!=null && !accompanies(p)) result="busy";
        else if (soil) {
            if (cooldown>0) result="later";
            else if (!level().getBlockState(blockPosition().below()).isFaceSturdy(level(),blockPosition().below(),Direction.UP))
                result="ground";
            else if (!exchange(p,hand)) result="full";
            else {
                turn(p.position().subtract(position()));
                part();
                greeting=0;
                rest=120;
                cooldown=600;
                pause(2);
                Wildlife.award(p,"soil_for_the_voyage");
                result="gift";
            }
        } else if (signal && accompanies(p)) {
            part();
            greeting=18;
            pause(1);
            result="stop";
        } else {
            turn(p.position().subtract(position()));
            greeting=signal?12:36;
            pause(1);
            if (signal) {
                companion=p.getUUID();
                together=160;
            }
            result=signal?"walk":"greet";
        }
        player.displayClientMessage(message(result),true);
        return InteractionResult.CONSUME;
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (!level().isClientSide && isAlive()) {
            part();
            greeting=rest=0;
            retreat=40;
            Vec3 from=source.getSourcePosition();
            if(from!=null) course=position().subtract(from).multiply(1,0,1).normalize();
            entityData.set(MOOD,4);
        }
        return true;
    }
    // 行走只沿已有支撑面，不跨水、不下坠、不替来客改变地形
    boolean clearStep(Vec3 v) {
        var box=getBoundingBox().expandTowards(v);
        if (!ShimmerMoteColony.air(level(),box,this)) return false;
        for(var cell:BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY-.05,box.minZ),
                BlockPos.containing(Math.nextDown(box.maxX),box.minY-.05,Math.nextDown(box.maxZ)))) {
            if (level().dimension()==Cocoon.KEY && !Cocoon.island(cell.getX(),cell.getZ())) return false;
            if (!level().getBlockState(cell).isFaceSturdy(level(),cell,Direction.UP)) return false;
        }
        return true;
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        var w=(ServerLevel)level();
        if (cooldown>0) cooldown--;
        if (rest>0) {
            if (w.getBlockState(blockPosition().below()).isFaceSturdy(w,blockPosition().below(),Direction.UP)) {
                rest--;
                pause(2);
                return;
            }
            rest=0;
        }
        if (companion!=null && (--together<=0 || !(w.getEntity(companion) instanceof ServerPlayer p)
                || !near(p,8) || !p.isHolding(Wildlife.get(DROP)))) {
            part();
            greeting=10;
        }
        if (greeting>0) {
            greeting--;
            pause(1);
            return;
        }
        if (!onGround() || isPassenger()) {part();entityData.set(MOOD,0);return;}
        double speed=.029;
        int state=3;
        if (course.horizontalDistanceSqr()<.001) course=Vec3.directionFromRotation(0,getYRot());
        if (retreat>0) {
            retreat--;
            speed=.093;
            state=4;
        } else if (companion!=null) {
            var d=w.getEntity(companion).position().subtract(position()).multiply(1,0,1);
            if (d.lengthSqr()<4) {pause(0);return;}
            course=d.normalize();
            speed=.074;
        } else {
            if ((tickCount+getId())%160>66) {pause(0);return;}
            if ((tickCount+getId())%41==0) course=course.yRot(random.nextFloat()*2.2f-1.1f);
        }
        if (!clearStep(course.scale(speed*3))) {
            if (companion!=null) part();
            course=course.yRot(2.29f);
            pause(state==4?4:0);
            return;
        }
        turn(course);
        entityData.set(MOOD,state);
        setDeltaMovement(course.scale(speed).add(0,getDeltaMovement().y,0));
    }
    private static final class Signal extends Item {
        Signal() { super(new Properties()); }
        @Override public void appendHoverText(ItemStack stack,TooltipContext context,java.util.List<Component> lines,TooltipFlag flag) {
            lines.add(message("hint"));
        }
    }
}
