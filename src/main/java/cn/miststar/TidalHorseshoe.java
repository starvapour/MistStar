package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;

final class TidalHorseshoe extends PathfinderMob {
    static final String ID="tidal_horseshoe", SHELL=ID+"_carapace";
    private int satiated, escape;
    private Vec3 heading=Vec3.ZERO;
    private Entity food;

    TidalHorseshoe(EntityType<? extends TidalHorseshoe> type,Level level) { super(type,level); }

    @Override public boolean checkSpawnObstruction(LevelReader w) {
        return w.isWaterAt(blockPosition()) ? w.isUnobstructed(this) : super.checkSpawnObstruction(w);
    }

    static boolean habitat(EntityType<TidalHorseshoe> type,ServerLevelAccessor world,MobSpawnType reason,BlockPos p,RandomSource rng) {
        return world.getBlockState(p.below()).is(BlockTags.SAND)
            && (world.getFluidState(p).isEmpty() || world.isWaterAt(p));
    }

    @Override public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Satiated",satiated);
    }

    @Override public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        satiated=Math.clamp(tag.getInt("Satiated"),0,600);
    }

    private void retreat(Vec3 from) {
        escape=32;
        food=null;
        heading=position().subtract(from).multiply(1,0,1).normalize();
        if (heading.lengthSqr()<.1) heading=Vec3.directionFromRotation(0,random.nextFloat()*360);
    }

    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        if (!player.getItemInHand(hand).isEmpty() || !isAlive() || escape>0) return super.mobInteract(player,hand);
        if (!level().isClientSide) {
            player.hurt(damageSources().mobAttack(this),1);
            retreat(player.position());
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (source.getSourcePosition()!=null) retreat(source.getSourcePosition());
        return true;
    }

    private boolean edible(Entity other) {
        if (!other.isAlive() || !hasLineOfSight(other)) return false;
        if (other instanceof SandSponge sponge) return sponge.getHealth()==sponge.getMaxHealth() && sponge.getHealth()>1;
        return other instanceof ItemEntity item && (item.getItem().is(Wildlife.get(SandSponge.TISSUE))
                || item.getItem().is(Items.ROTTEN_FLESH));
    }

    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (satiated>0) satiated--;
        if (escape==0 && isInWater() && tickCount%5==0) {
            var swimmers=level().getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(4),
                e->e!=this && !e.isSpectator() && e.isInWater() && e.getBbWidth()>.55 && e.getDeltaMovement().horizontalDistanceSqr()>.003);
            if (!swimmers.isEmpty()) retreat(swimmers.getFirst().position());
        }
        if (escape>0) escape--;
        else if (satiated==0) {
            if (food!=null && (!edible(food) || distanceToSqr(food)>49)) food=null;
            if (food==null && tickCount%10==0) {
                food=level().getEntities(this,getBoundingBox().inflate(5,1,5),this::edible).stream()
                    .min(java.util.Comparator.comparingDouble(e->distanceToSqr(e))).orElse(null);
            }
            if (food!=null) {
                heading=food.position().subtract(position()).multiply(1,0,1).normalize();
                if (distanceToSqr(food)<.36) {
                    var meal=food;
                    if (meal instanceof SandSponge sponge) {
                        if (!sponge.hurt(damageSources().mobAttack(this),1)) return;
                        for (var player:((ServerLevel)level()).players())
                            if (distanceToSqr(player)<=36 && player.hasLineOfSight(this)) Wildlife.award(player,"one_bite");
                    } else if (meal instanceof ItemEntity item) {
                        var rest=item.getItem().copy();
                        rest.shrink(1);
                        if (rest.isEmpty()) item.discard(); else item.setItem(rest);
                    }
                    heal(1);
                    satiated=600;
                    retreat(meal.position());
                }
            }
        }
        if (escape==0 && food==null) {
            if (tickCount%75==0) heading=Vec3.directionFromRotation(0,random.nextFloat()*360);
            if (tickCount%75>=22) return;
        }
        if (horizontalCollision) heading=heading.yRot(1.6f);
        setYRot((float)Math.toDegrees(Math.atan2(-heading.x,heading.z)));
        setYBodyRot(getYRot());
        double speed=escape>0?.145:food!=null?.12:.052;
        if (onGround() || isInWater()) setDeltaMovement(heading.x*speed,getDeltaMovement().y,heading.z*speed);
    }
}
