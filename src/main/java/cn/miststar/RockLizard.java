package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.network.syncher.*;
import net.minecraft.tags.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.navigation.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class RockLizard extends PathfinderMob {
    static final String ID="rock_lizard", DROP="rock_lizard_specimen";
    static DeferredHolder<EntityType<?>, EntityType<RockLizard>> TYPE;
    private static final EntityDataAccessor<Byte> WALL=SynchedEntityData.defineId(RockLizard.class,EntityDataSerializers.BYTE);
    private int chase,cooldown;

    static void register() {
        TYPE=Wildlife.animal(ID,RockLizard::new,.17f,.07f,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,3).add(Attributes.MOVEMENT_SPEED,.22).add(Attributes.ATTACK_DAMAGE,1));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    RockLizard(EntityType<? extends RockLizard> type,Level w) { super(type,w); }
    @Override protected PathNavigation createNavigation(Level level) { return new WallClimberNavigation(this,level); }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(2,new WaterAvoidingRandomStrollGoal(this,.75,50) {
            @Override public boolean canUse() { return getTarget()==null && super.canUse(); }
            @Override public boolean canContinueToUse() { return getTarget()==null && super.canContinueToUse(); }
        });
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(WALL,(byte)-1);
    }
    @Override public boolean onClimbable() { return entityData.get(WALL)>=0; }
    Direction wall() { return Direction.from3DDataValue(entityData.get(WALL)); }
    @Override public float getPickRadius() { return .11f; }
    @Override public int getMaxSpawnClusterSize() { return 5; }

    private static boolean stone(LevelReader w,BlockPos p) {
        var rock=w.getBlockState(p);
        return rock.is(BlockTags.BASE_STONE_OVERWORLD) || rock.is(BlockTags.TERRACOTTA)
                || rock.is(net.minecraft.world.level.block.Blocks.SANDSTONE)
                || rock.is(net.minecraft.world.level.block.Blocks.BASALT)
                || rock.is(net.minecraft.world.level.block.Blocks.SMOOTH_BASALT)
                || rock.is(net.minecraft.world.level.block.Blocks.BLACKSTONE)
                || rock.is(net.minecraft.world.level.block.Blocks.CALCITE)
                || rock.is(net.minecraft.world.level.block.Blocks.TUFF);
    }
    static boolean habitat(EntityType<RockLizard> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random) {
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return true;
        if (!stone(w,p.below()) || !w.isEmptyBlock(p)) return false;
        for (Direction side:Direction.Plane.HORIZONTAL) {
            var ledge=p.relative(side);
            if (stone(w,ledge) || w.isEmptyBlock(ledge.below()) && w.isEmptyBlock(ledge.below(2)))
                return w.getEntitiesOfClass(RockLizard.class,new AABB(p).inflate(12)).size()<8;
        }
        return false;
    }

    private void challenge(LivingEntity foe) {
        if (getVehicle() instanceof RockplateGiantDrake) return;
        if (cooldown>0 || !canAttack(foe)) return;
        setTarget(foe);
        chase=40;
        getNavigation().stop();
        var leap=foe.position().subtract(position()).multiply(1,0,1).normalize().scale(.29);
        setDeltaMovement(leap.add(0,.31,0));
        hasImpulse=true;
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        if (!player.getItemInHand(hand).isEmpty()) return super.mobInteract(player,hand);
        if (!level().isClientSide) challenge(player);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (!level().isClientSide && isAlive() && source.getEntity() instanceof LivingEntity foe) challenge(foe);
        return true;
    }

    private void scavenge() {
        if (!level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) return;
        for (var meat:level().getEntitiesOfClass(ItemEntity.class,getBoundingBox().inflate(3),
                e->e.isAlive() && e.getAge()<600 && e.getOwner()==null && (e.getItem().is(Wildlife.get("sunback")) || e.getItem().is(Wildlife.get("leafback"))))) {
            if (meat.isInWater() || !hasLineOfSight(meat)) continue;
            if (distanceToSqr(meat)>.25) getNavigation().moveTo(meat,1);
            else {
                var stack=meat.getItem().copy();
                stack.shrink(1);
                if (stack.isEmpty()) meat.discard();
                else meat.setItem(stack);
                heal(1);
                cooldown=300;
            }
            return;
        }
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (getVehicle() instanceof RockplateGiantDrake) {
            entityData.set(WALL,(byte)-1);
            setTarget(null);
            getNavigation().stop();
            return;
        }
        byte wall=-1;
        if (horizontalCollision) for (var dir:Direction.Plane.HORIZONTAL) {
            var contact=BlockPos.containing(position().relative(dir,.1));
            if (stone(level(),contact)) {
                wall=(byte)dir.get3DDataValue();
                break;
            }
        }
        entityData.set(WALL,wall);
        if (cooldown>0) cooldown--;
        var foe=getTarget();
        if (foe==null) {
            if (cooldown==0 && tickCount%40==0) scavenge();
            if (cooldown==0 && tickCount%60==0 && random.nextInt(4)==0)
                for (var spider:level().getEntitiesOfClass(Understory.class,getBoundingBox().inflate(3),s->s.spider() && s.isAlive())) {
                    if (!hasLineOfSight(spider)) continue;
                    challenge(spider);
                    break;
                }
            return;
        }
        if (--chase<=0 || !canAttack(foe) || distanceToSqr(foe)>25) {
            setTarget(null);
            getNavigation().stop();
            return;
        }
        getNavigation().moveTo(foe,1.15);
        if (!getBoundingBox().inflate(.24).intersects(foe.getBoundingBox()) || !hasLineOfSight(foe)) return;
        // 尖牙咬不穿缚丝蛛，只会引来反击
        if (foe instanceof Understory spider && spider.spider()) spider.setTarget(this);
        else doHurtTarget(foe);
        setTarget(null);
        getNavigation().stop();
        cooldown=80;
    }
}
