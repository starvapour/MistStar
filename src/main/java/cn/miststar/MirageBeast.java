package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;

final class MirageBeast extends WaterAnimal implements HarvestAnimal.Target {
    @Override public int harvestRemaining(Vec3 hit) { return skinDelay; }

    static final String ID="mirage_beast", SKIN=ID+"_film";
    private static final EntityDataAccessor<Boolean> HIDDEN=SynchedEntityData.defineId(MirageBeast.class,EntityDataSerializers.BOOLEAN);
    private DrapeWorm partner;
    private int frightened,skinDelay,meal;
    private Vec3 drift=Vec3.ZERO;

    MirageBeast(EntityType<? extends MirageBeast> type,Level w) { super(type,w); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(HIDDEN,false);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("SkinDelay",skinDelay);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        skinDelay=Math.clamp(tag.getInt("SkinDelay"),0,HarvestAnimal.MIRAGE_SKIN.max);
    }
    static boolean habitat(EntityType<MirageBeast> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r) {
        if (p.getY()>=w.getSeaLevel()-3 || !w.isWaterAt(p) || !DrapeWorm.marine(w,p)) return false;
        return w.getBiome(p).is(DrapeWorm.ABYSS) && p.getY()<w.getSeaLevel()-16 || !w.canSeeSkyFromBelowWater(p);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        return super.checkSpawnRules(w,reason) && (reason!=MobSpawnType.NATURAL || !(w instanceof ServerLevel s)
                || s.getEntitiesOfClass(MirageBeast.class,getBoundingBox().inflate(16),Entity::isAlive).size()<6);
    }
    @Override public int getMaxSpawnClusterSize() { return 3; }
    boolean ready() { return frightened==0 && partner==null && !isCurrentlyGlowing(); }
    boolean hidden() { return entityData.get(HIDDEN); }
    boolean projectsFor(DrapeWorm worm) { return partner==worm && hidden(); }
    void hide(DrapeWorm worm) {
        partner=worm;
        entityData.set(HIDDEN,true);
    }
    void reveal() {
        if (partner!=null) partner.silence();
        partner=null;
        entityData.set(HIDDEN,false);
        frightened=160;
    }
    private void scatter(Entity from) {
        for (var fish:level().getEntitiesOfClass(MirageBeast.class,getBoundingBox().inflate(7),e->e.isAlive() && hasLineOfSight(e))) {
            fish.reveal();
            if (from!=null) fish.drift=fish.position().subtract(from.position()).normalize();
        }
        playSound(SoundEvents.ALLAY_HURT,.18f,.65f);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (!level().isClientSide) scatter(source.getEntity());
        return true;
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        var tool=player.getItemInHand(hand);
        if (tool.is(Items.SHEARS) && skinDelay>0) HarvestAnimal.waiting(player,skinDelay,"message.miststar.harvest.animal.mirage");
        if (!tool.is(Items.SHEARS) || skinDelay>0 || !isAlive() || !level().mayInteract(player,blockPosition()))
            return super.mobInteract(player,hand);
        if (!level().isClientSide) {
            skinDelay=HarvestAnimal.MIRAGE_SKIN.duration(random);
            spawnAtLocation(Wildlife.get(SKIN));
            tool.hurtAndBreak(1,player,getSlotForHand(hand));
            playSound(SoundEvents.SHEEP_SHEAR,.35f,1.45f);
            scatter(player);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    private void feed() {
        if (!level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) return;
        for (var food:level().getEntitiesOfClass(ItemEntity.class,getBoundingBox().inflate(3),
                e->e.isInWater() && e.getOwner()==null && e.getItem().is(Items.ROTTEN_FLESH) && !e.hasPickUpDelay())) {
            if (!hasLineOfSight(food)) continue;
            drift=food.position().subtract(position()).normalize();
            if (distanceToSqr(food)<.16) {
                food.getItem().shrink(1);
                if (food.getItem().isEmpty()) food.discard();
                heal(1);
                meal=600;
            }
            break;
        }
    }
    @Override protected void customServerAiStep() {
        if (skinDelay>0) skinDelay--;
        if (meal>0) meal--;
        if (frightened>0) frightened--;
        if (partner!=null) {
            if (!partner.isAlive() || !partner.projecting() || level()!=partner.level() || distanceToSqr(partner)>64
                    || !isInWater() || isCurrentlyGlowing()) {
                partner=null;
                entityData.set(HIDDEN,false);
            }
        }
        if (!isInWater() || hidden() || frightened>0) return;
        if ((tickCount+getId())%30==0 || drift==Vec3.ZERO)
            drift=new Vec3(random.nextDouble()-.5,random.nextDouble()*.55-.275,random.nextDouble()-.5).normalize();
        if ((tickCount+getId())%40==0) {
            var neighbors=level().getEntitiesOfClass(MirageBeast.class,getBoundingBox().inflate(6),
                    e->e!=this && e.isAlive() && hasLineOfSight(e));
            if (!neighbors.isEmpty()) {
                var near=neighbors.getFirst();
                if (distanceToSqr(near)>4) drift=near.position().subtract(position()).normalize();
            }
        }
        if (meal==0 && (tickCount+getId())%20==0) feed();
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isInWater()) { super.travel(input); return; }
        if (!isEffectiveAi()) return;
        if (horizontalCollision || verticalCollision || !level().isWaterAt(BlockPos.containing(position().add(drift.scale(.2)))))
            drift=drift.reverse();
        double jet=Math.max(0,Math.sin((tickCount+getId())*2*Math.PI/42));
        var v=drift.scale(hidden()?.001:frightened>125?.052:.007+.024*jet);
        if (!level().isWaterAt(BlockPos.containing(position().add(v)))) v=Vec3.ZERO;
        setYRot((float)Math.toDegrees(Math.atan2(-drift.x,drift.z)));
        yHeadRot=yBodyRot=getYRot();
        setDeltaMovement(v);
        move(MoverType.SELF,v);
    }
    static final class Skin extends Item {
        Skin() { super(new Properties()); }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player player,InteractionHand hand) {
            var stack=player.getItemInHand(hand);
            if (player.hasEffect(MobEffects.INVISIBILITY)) return InteractionResultHolder.pass(stack);
            if (!w.isClientSide && player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY,600,0,false,false))) {
                stack.consume(1,player);
                w.playSound(null,player.blockPosition(),SoundEvents.AMETHYST_BLOCK_RESONATE,SoundSource.PLAYERS,.6f,1.4f);
            }
            return InteractionResultHolder.sidedSuccess(stack,w.isClientSide);
        }
    }
}
