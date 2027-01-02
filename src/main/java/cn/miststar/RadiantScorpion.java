package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

final class RadiantScorpion extends WaterAnimal {
    static final String ID="radiant_sea_scorpion", SHELL=ID+"_shell_fragment";
    private static final EntityDataAccessor<Boolean> HOST=SynchedEntityData.defineId(RadiantScorpion.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> HIDING=SynchedEntityData.defineId(RadiantScorpion.class,EntityDataSerializers.BOOLEAN);
    private Vec3 heading=Vec3.ZERO;
    private int choice, escape;

    RadiantScorpion(EntityType<? extends RadiantScorpion> type,Level world) { super(type,world); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(HOST,false);
        b.define(HIDING,false);
    }
    boolean host() { return entityData.get(HOST); }
    boolean hiding() { return entityData.get(HIDING); }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    static boolean habitat(EntityType<RadiantScorpion> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        return RockbedAnimal.rockFloor(w,p);
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor level,DifficultyInstance difficulty,MobSpawnType reason,SpawnGroupData group) {
        entityData.set(HOST,reason==MobSpawnType.COMMAND || reason==MobSpawnType.SPAWN_EGG || random.nextInt(4)==0);
        return super.finalizeSpawn(level,difficulty,reason,group);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Timewheel",host());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(HOST,tag.getBoolean("Timewheel"));
    }

    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (!level().isClientSide && isAlive() && source.getDirectEntity() instanceof LivingEntity attacker
                && !(attacker instanceof Player p && (p.isCreative() || p.isSpectator()))) {
            heading=position().subtract(attacker.position()).multiply(1,0,1).normalize();
            boolean defend=escape==0;
            escape=48;
            if (defend && distanceToSqr(attacker)<4 && attacker.getArmorValue()<12
                    && level().getDifficulty()!=net.minecraft.world.Difficulty.PEACEFUL && hasLineOfSight(attacker)) {
                if (attacker.hurt(damageSources().mobAttack(this),CombatTiers.damage(this)))
                    attacker.addEffect(new MobEffectInstance(MobEffects.POISON,60),this);
            }
        }
        return true;
    }
    private void seekShelter() {
        var origin=blockPosition();
        int best=0;
        Vec3 path=Vec3.ZERO;
        for (var pos:BlockPos.withinManhattan(origin,3,1,3)) {
            if (pos.distManhattan(origin)>3 || !level().hasChunkAt(pos) || !level().isWaterAt(pos)
                    || !level().getBlockState(pos.below()).isFaceSturdy(level(),pos.below(),Direction.UP)) continue;
            int score=0;
            for (var side:Direction.Plane.HORIZONTAL) {
                var neighbour=pos.relative(side);
                if (!level().hasChunkAt(neighbour)) continue;
                var wall=level().getBlockState(neighbour);
                if (wall.is(BlockTags.BASE_STONE_OVERWORLD) || wall.is(Blocks.GRAVEL)) score++;
            }
            if (score>best) {
                best=score;
                path=Vec3.atBottomCenterOf(pos).subtract(position());
                if (score>=2) break;
            }
        }
        boolean safe=best>0 && path.lengthSqr()<.49;
        entityData.set(HIDING,safe);
        heading=safe?Vec3.ZERO:best>0?path.normalize():Vec3.directionFromRotation(0,random.nextFloat()*360);
        choice=safe?100:28+random.nextInt(15);
    }
    @Override public void travel(Vec3 input) {
        if (!level().isClientSide && SeaFishing.busy(this)) return;
        if (!isEffectiveAi() || !isInWater()) { super.travel(input); return; }
        if (escape>0) {
            escape--;
            choice=0;
            entityData.set(HIDING,false);
        } else if (--choice<=0) seekShelter();
        if (escape==0 && getTarget()!=null && DayNightEcology.active(level())) {
            heading=getTarget().position().subtract(position()).multiply(1,0,1).normalize();
            entityData.set(HIDING,false);
        }
        if (heading.horizontalDistanceSqr()>.00001) {
            setYRot((float)Math.toDegrees(Math.atan2(-heading.x,heading.z)));
            yBodyRot=yHeadRot=getYRot();
        }
        double speed=escape>0?.11:.038;
        setDeltaMovement(heading.x*speed,horizontalCollision && level().isWaterAt(blockPosition().above())?.047:-.04,heading.z*speed);
        move(MoverType.SELF,getDeltaMovement());
    }

    static final class Shell extends Item {
        Shell() { super(new Properties().food(new FoodProperties.Builder().nutrition(0).saturationModifier(0).alwaysEdible().build())); }
        static final int STUDY=140;
        static float fade(long age) {
            float t=Math.clamp(age/120f,0f,1f);
            return (1-t)*(1-t);
        }
        static boolean qualifies(boolean underwater,int light) { return underwater && light>=0 && light<=4; }
        static int ambient(Player p) {
            return p.level().getMaxLocalRawBrightness(BlockPos.containing(p.getEyePosition()));
        }
        @Override public net.minecraft.world.InteractionResultHolder<ItemStack> use(Level w,Player p,net.minecraft.world.InteractionHand hand) {
            if (!p.isShiftKeyDown()) return super.use(w,p,hand);
            var held=p.getItemInHand(hand);
            if (p.isSpectator() || !p.isAlive() || !held.is(this))
                return net.minecraft.world.InteractionResultHolder.pass(held);
            if (w.isClientSide) ShellReading.begin(p,hand);
            else if (qualifies(p.isUnderWater(),ambient(p))) Wildlife.award(p,"shell_last_light");
            return net.minecraft.world.InteractionResultHolder.sidedSuccess(held,w.isClientSide);
        }
        @Override public ItemStack finishUsingItem(ItemStack stack,Level world,LivingEntity user) {
            var result=super.finishUsingItem(stack,world,user);
            if (!world.isClientSide) {
                user.removeEffect(MobEffects.POISON);
                user.removeEffect(MobEffects.CONFUSION);
            }
            return result;
        }
    }
}
