package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;

final class CaveBeetle extends WaterAnimal {
    private int grip;
    boolean pinned() { return grip>0; }
    void pin(LivingSpire spire) {
        grip=3;
        setPos(spire.contactPoint().add(0,-.07,0));
        setDeltaMovement(Vec3.ZERO);
    }
    private Vec3 direction=Vec3.ZERO;
    private int escape,meal;

    CaveBeetle(EntityType<? extends CaveBeetle> type,Level world) { super(type,world); }

    static boolean habitat(EntityType<CaveBeetle> type,ServerLevelAccessor world,MobSpawnType reason,BlockPos pos,RandomSource rng) {
        return pos.getY()<world.getSeaLevel() && world.isWaterAt(pos) && !world.canSeeSkyFromBelowWater(pos);
    }

    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        if (pinned()) return InteractionResult.FAIL;
        if (!player.getItemInHand(hand).isEmpty()) return super.mobInteract(player,hand);
        if (!isAlive()) return InteractionResult.PASS;
        if (!level().isClientSide) {
            player.setItemInHand(hand,new ItemStack(Wildlife.get("whole_cave_scavenger_beetle")));
            discard();
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override public boolean hurt(DamageSource hit,float amount) {
        if (!super.hurt(hit,amount)) return false;
        if (level() instanceof ServerLevel world)
            world.sendParticles(ParticleTypes.SPLASH,getX(),getY()+.07,getZ(),4,.05,.03,.05,.02);
        if (isAlive()) {
            escape=24;
            direction=hit.getEntity()==null?getLookAngle().reverse():position().subtract(hit.getEntity().position()).normalize();
        }
        return true;
    }

    private void scavenge() {
        if (!level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) return;
        for (var scraps:level().getEntitiesOfClass(ItemEntity.class,getBoundingBox().inflate(4),
                e->e.isInWater() && e.getOwner()==null && e.getItem().is(Items.ROTTEN_FLESH) && !e.hasPickUpDelay())) {
            if (!hasLineOfSight(scraps)) continue;
            direction=scraps.position().subtract(position()).normalize();
            if (distanceToSqr(scraps)<.16) {
                scraps.getItem().shrink(1);
                if (scraps.getItem().isEmpty()) scraps.discard();
                meal=600;
                heal(1);
            }
            return;
        }
    }

    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (grip>0) { grip--; setDeltaMovement(Vec3.ZERO); return; }
        if (!isInWater()) {
            super.travel(input);
            return;
        }
        if (!isEffectiveAi()) return;
        if (meal>0) meal--;
        if (escape>0) escape--;
        else {
            if (horizontalCollision || tickCount%40==0 || direction.lengthSqr()<.001) {
                double a=random.nextDouble()*Math.PI*2;
                direction=new Vec3(Math.sin(a),horizontalCollision?.65:-.38,Math.cos(a));
            }
            if (meal==0 && tickCount%10==0) scavenge();
        }
        var ahead=BlockPos.containing(position().add(direction.multiply(.38,0,.38)));
        if (!level().isWaterAt(ahead)) direction=direction.multiply(-1,1,-1);
        if (direction.y>0 && !level().isWaterAt(BlockPos.containing(position().add(0,.2,0))))
            direction=direction.multiply(1,-1,1);
        setYRot((float)Math.toDegrees(Math.atan2(-direction.x,direction.z)));
        yHeadRot=yBodyRot=getYRot();
        var delta=direction.scale(escape>0?.19:onGround()?.04:.085);
        setDeltaMovement(delta);
        move(MoverType.SELF,delta);
    }
}
