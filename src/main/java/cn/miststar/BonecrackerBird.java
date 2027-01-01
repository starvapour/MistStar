package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class BonecrackerBird extends TamableAnimal implements HarvestAnimal.Target {
    @Override public int harvestRemaining(Vec3 hit) { return isBaby()?0:laying; }

    static final String ID="bonecracker_bird", DROP=ID+"_pecked_bone", EGG=ID+"_egg";
    static DeferredHolder<EntityType<?>, EntityType<BonecrackerBird>> TYPE;
    private static final EntityDataAccessor<Boolean> PECK=SynchedEntityData.defineId(BonecrackerBird.class,EntityDataSerializers.BOOLEAN);
    private int meal,alert,escape;
    private int laying=HarvestAnimal.BONE_EGG.duration(random);
    private Vec3 destination;
    private BlockPos perch;

    static void register() {
        TYPE=Wildlife.animal(ID,BonecrackerBird::new,.55f,.78f,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,10).add(Attributes.MOVEMENT_SPEED,.26));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
        Wildlife.item(EGG,Egg::new);
    }
    BonecrackerBird(EntityType<? extends BonecrackerBird> type,Level level) {
        super(type,level);
        setNoGravity(true);
    }
    @Override public boolean isFood(ItemStack item) { return false; }
    @Override public AgeableMob getBreedOffspring(ServerLevel w,AgeableMob mate) { return TYPE.get().create(w); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(PECK,false);
    }
    boolean pecking() { return entityData.get(PECK); }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Lay",laying);
        tag.putInt("Peck",meal);
        if (perch!=null) tag.putLong("Perch",perch.asLong());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Lay")) laying=tag.getInt("Lay");
        meal=tag.getInt("Peck");
        entityData.set(PECK,meal>0);
        if (tag.contains("Perch")) perch=BlockPos.of(tag.getLong("Perch"));
    }
    @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if (stack.is(Items.BONE) && !pecking()) {
            if (!level().isClientSide) {
                stack.consume(1,player);
                meal=100;
                if (isOwnedBy(player)) Wildlife.award(player,"clean_bones");
                entityData.set(PECK,true);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (isOwnedBy(player) && stack.isEmpty()) {
            if (!level().isClientSide) {
                setOrderedToSit(!isOrderedToSit());
                setInSittingPose(isOrderedToSit());
                perch=blockPosition();
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.mobInteract(player,hand);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        escape=55;
        var pos=source.getSourcePosition();
        var away=pos==null?Vec3.ZERO:position().subtract(pos).normalize().scale(7);
        destination=position().add(away).add(0,4,0);
        return true;
    }
    @Override public boolean causeFallDamage(float d,float mult,DamageSource source) { return false; }
    @Override public void aiStep() {
        super.aiStep();
        if (level().isClientSide || !isAlive()) return;
        if (meal>0) {
            if (meal%5==0) playSound(SoundEvents.WOOD_HIT,.24f,1.7f);
            if (--meal==0) {
                heal(4);
                entityData.set(PECK,false);
            }
        }
        if (!isBaby() && --laying<=0 && onGround() && level().getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT)) {
            spawnAtLocation(Wildlife.get(EGG));
            playSound(SoundEvents.CHICKEN_EGG,.7f,.85f);
            laying=HarvestAnimal.BONE_EGG.duration(random);
        }
        if (alert>0) alert--;
        if (isTame() && alert==0 && tickCount%40==0 && getOwner() instanceof Player owner && distanceToSqr(owner)<400) {
            for (var threat:level().getEntitiesOfClass(Mob.class,owner.getBoundingBox().inflate(14),m->m.getTarget()==owner)) {
                if (!hasLineOfSight(threat)) continue;
                owner.displayClientMessage(net.minecraft.network.chat.Component.translatable("bird.miststar.warning",threat.getDisplayName()),true);
                playSound(SoundEvents.PARROT_AMBIENT,1,1.4f);
                alert=200;
                break;
            }
        }
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi()) return;
        if (DiveCombat.travel(this)) return;
        if (perch==null) perch=blockPosition();
        var owner=getOwner();
        boolean follow=owner!=null && !isOrderedToSit();
        if (follow) perch=owner.blockPosition();
        if (!isTame() && pecking()) perch=blockPosition();
        boolean rest=pecking() || isOrderedToSit() || isTame() && !follow || level().isNight() && !follow;
        if (escape>0) escape--;
        else if (rest) destination=Vec3.atBottomCenterOf(perch);
        else if (follow && distanceToSqr(owner)>16) destination=owner.position().add(0,1.6,0);
        else if (destination==null || tickCount%100==0 || horizontalCollision) {
            var q=perch.offset(random.nextInt(11)-5,0,random.nextInt(11)-5);
            int floor=level().getHeight(Heightmap.Types.MOTION_BLOCKING,q.getX(),q.getZ());
            destination=Vec3.atBottomCenterOf(q.atY(Math.min(perch.getY()+6,floor+(random.nextBoolean()?0:3))));
        }
        var delta=destination.subtract(position());
        var speed=escape>0?.45:follow?.34:.22;
        var desired=delta.lengthSqr()>.16?delta.normalize().scale(speed):new Vec3(0,-.08,0);
        if (!isTame() && !pecking() && getTarget()!=null && DayNightEcology.active(level()))
            desired=getTarget().getBoundingBox().getCenter().subtract(getBoundingBox().getCenter()).normalize().scale(.29);
        if (horizontalCollision || isInWater()) desired=new Vec3(desired.x,.22,desired.z);
        var v=getDeltaMovement().lerp(desired,.3);
        setDeltaMovement(v);
        move(MoverType.SELF,v);
        if (v.horizontalDistanceSqr()>.001) setYRot((float)Math.toDegrees(Math.atan2(-v.x,v.z)));
        yBodyRot=yHeadRot=getYRot();
    }
    static final class Egg extends Item {
        Egg() { super(new Item.Properties().stacksTo(16)); }
        @Override public InteractionResult useOn(UseOnContext ctx) {
            var player=ctx.getPlayer();
            var w=ctx.getLevel();
            var p=ctx.getClickedPos().above();
            if (player==null || ctx.getClickedFace()!=Direction.UP || !w.mayInteract(player,p)
                    || !w.isEmptyBlock(p) || !w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)) return InteractionResult.FAIL;
            if (w instanceof ServerLevel server) {
                var chick=TYPE.get().create(server);
                chick.setBaby(true);
                chick.setPos(Vec3.atBottomCenterOf(p));
                if (!server.noCollision(chick) || !server.isUnobstructed(chick)) return InteractionResult.FAIL;
                chick.tame(player);
                if (!server.addFreshEntity(chick)) return InteractionResult.FAIL;
                ctx.getItemInHand().consume(1,player);
            }
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
    }
}
