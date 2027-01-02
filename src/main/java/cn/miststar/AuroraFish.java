package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;

final class AuroraFish extends WaterAnimal {
    private Vec3 course=Vec3.ZERO;
    private int cooldown,dash,fed;
    boolean calm() { return fed>0; }

    AuroraFish(EntityType<? extends AuroraFish> type,Level level) { super(type,level); }

    // 第91章的彩光随放电短暂显露，按同一时钟在亮带消退后进入隐身期
    int pulsePhase() {
        return Math.floorMod(level().getGameTime()+getUUID().hashCode(),AuroraFishGeometry.CYCLE);
    }

    @Override public void tick() {
        super.tick();
        if (level().isClientSide || !isAlive() || !isInWater() || dash>0 || pulsePhase()!=42) return;
        // 每轮只尝试一次，交给原版到期，不刷新或手动移除其他来源的效果
        if (!isInvisible() && !hasEffect(MobEffects.INVISIBILITY)
                && addEffect(new MobEffectInstance(MobEffects.INVISIBILITY,28,0,false,true,false))) {
            // 原版隐身时粒子稀少。切换瞬间额外冒出两颗同色药水粒子。
            var mote=net.minecraft.core.particles.ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT,
                    0xff000000 | MobEffects.INVISIBILITY.value().getColor());
            ((ServerLevel)level()).sendParticles(mote,getX(),getY(.5),getZ(),2,.12,.07,.12,.01);
        }
    }

    static boolean habitat(EntityType<AuroraFish> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        return p.getY()<=w.getSeaLevel()-15 && w.isWaterAt(p) && w.isWaterAt(p.above()) && w.isWaterAt(p.below());
    }

    @Override public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("TubeFeed",fed);
    }
    @Override public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        fed=Math.clamp(tag.getInt("TubeFeed"),0,600);
    }

    private boolean exposed(LivingEntity e) {
        if (!e.isAlive() || !e.isInWater() || !hasLineOfSight(e) || distanceToSqr(e)>9) return false;
        if (e instanceof Player player) return !player.isCreative() && !player.isSpectator() && level().getDifficulty()!=Difficulty.PEACEFUL;
        return e instanceof VineAnemone || e instanceof SiltMimic || e instanceof Conetooth || e instanceof AbstractFish fish && fish.getType()!=Wildlife.CLEANER.get() && !fish.fromBucket() && !fish.hasCustomName();
    }

    private void discharge(LivingEntity victim,boolean startled) {
        if (!(level() instanceof ServerLevel w) || !isInWater()) return;
        if (dash==0 && victim!=null && (exposed(victim) || startled && victim instanceof Sluicefish
                && victim.isAlive() && victim.isInWater() && distanceToSqr(victim)<=9 && hasLineOfSight(victim))) {
            var delta=victim.getEyePosition().subtract(position());
            for (int i=0;i<8;i++) {
                var q=position().add(delta.scale(i/8.));
                w.sendParticles(ParticleTypes.ELECTRIC_SPARK,q.x,q.y,q.z,startled?3:1,.055,.055,.055,.015);
            }
            playSound(SoundEvents.TRIDENT_HIT,.38f,1.8f);
            if (victim.hurt(damageSources().mobAttack(this),startled?5:2)) Conditions.shock(victim,this,startled?40:24);
        }
        var away=victim==null ? getLookAngle() : position().subtract(victim.position()).normalize();
        course=new Vec3(away.x*.26,startled?.39:.08,away.z*.26);
        cooldown=100;
        dash=startled?16:9;
    }

    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if (isInWater() && (stack.is(Wildlife.get(CurrentAnimal.TISSUE)) || stack.is(Wildlife.get(CurrentAnimal.FEED)))) {
            if (!level().isClientSide && !calm()) {
                stack.consume(1,player);
                fed=600;
                heal(4);
                ((ServerLevel)level()).sendParticles(ParticleTypes.HEART,getX(),getY()+.4,getZ(),3,.17,.08,.17,0);
                Wildlife.award(player,"quiet_current");
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (player.getItemInHand(hand).is(Items.WATER_BUCKET) && isInWater()) {
            if (!calm()) discharge(player,true);
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        return super.mobInteract(player,hand);
    }

    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        fed=0;
        if (isAlive()) discharge(source.getEntity() instanceof LivingEntity attacker?attacker:null,true);
        return true;
    }

    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isInWater()) {
            super.travel(input);
            return;
        }
        if (!isEffectiveAi()) return;
        if (cooldown>0) cooldown--;
        if (dash>0 && --dash==0) course=Vec3.ZERO;
        if (fed>0) fed--;
        if (!calm() && cooldown==0 && tickCount%10==0) {
            for (var prey:level().getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(3),this::exposed)) {
                discharge(prey,false);
                break;
            }
        }
        if (dash==0 && (course.lengthSqr()<.001 || horizontalCollision || verticalCollision || tickCount%42==0)) {
            double angle=random.nextDouble()*Math.PI*2;
            double lift=verticalCollision?.08:Math.clamp((level().getSeaLevel()-getY()-19)*.01,-.07,.07);
            course=new Vec3(.13*Math.sin(angle),lift,.13*Math.cos(angle));
        }
        setYRot((float)Math.toDegrees(Math.atan2(-course.x,course.z)));
        yBodyRot=yHeadRot=getYRot();
        setDeltaMovement(course);
        move(MoverType.SELF,course);
    }
}
