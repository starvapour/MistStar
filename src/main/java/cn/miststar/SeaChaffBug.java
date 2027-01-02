package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;

/** Chapters 886–887. Haixing livestock, not an aquatic animal of Mist Star. */
final class SeaChaffBug extends PathfinderMob implements HarvestAnimal.Target {
    @Override public int harvestRemaining(Vec3 hit) { return maturity; }

    static final String ID="sea_chaff_bug",DROP=ID+"_venom_abdomen",EGG=ID+"_egg";
    static final float WIDTH=.59375f,HEIGHT=.28125f,EYE=.124f,SIZE=.5f;
    static final int BROOD=200,CLUTCH=3;
    static DeferredHolder<EntityType<?>, EntityType<SeaChaffBug>> TYPE;
    private static final EntityDataAccessor<Boolean> LAYING=SynchedEntityData.defineId(SeaChaffBug.class,EntityDataSerializers.BOOLEAN);
    private int left,maturity;
    private int preview=-1;
    static void register() {
        TYPE=Wildlife.animal(ID,SeaChaffBug::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,5).add(Attributes.MOVEMENT_SPEED,.138));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
        Wildlife.item(EGG,Egg::new);
    }
    SeaChaffBug(EntityType<? extends SeaChaffBug> type,Level w) { super(type,w); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(LAYING,false);
    }
    boolean laying() { return entityData.get(LAYING); }
    int preview() { return preview; }
    void preview(int form) {
        if (isAddedToLevel()) return;
        preview=form;
        entityData.set(LAYING,form==1);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("ChaffBrood",left);
        tag.putInt("ChaffGrowth",maturity);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        left=Math.clamp(tag.getInt("ChaffBrood"),0,BROOD);
        maturity=tag.getInt("ChaffGrowth");
        entityData.set(LAYING,left>0);
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.44));
        goalSelector.addGoal(3,new WaterAvoidingRandomStrollGoal(this,.75,94) {
            @Override public boolean canUse() { return !laying() && super.canUse(); }
            @Override public boolean canContinueToUse() { return !laying() && super.canContinueToUse(); }
        });
    }
    static boolean habitat(EntityType<SeaChaffBug> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random) {
        if (reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION || !w.hasChunkAt(p)
                || w.isOutsideBuildHeight(p) || w.isOutsideBuildHeight(p.below()) || !w.getWorldBorder().isWithinBounds(p)) return false;
        var box=type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        return w.getFluidState(p.below()).isEmpty() && w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP) && w.noCollision(box) && !w.containsAnyLiquid(box);
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        var food=player.getItemInHand(hand);
        if (!food.is(Miststar.MEAT.get())) return super.mobInteract(player,hand);
        if (!isAlive() || laying() || player.isSpectator()) return InteractionResult.FAIL;
        if (maturity>0) {
            HarvestAnimal.waiting(player,maturity,"message.miststar.harvest.animal.chaff");
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (!onGround() || level().containsAnyLiquid(getBoundingBox())) return InteractionResult.FAIL;
        if (!level().isClientSide) {
            food.consume(1,player);
            left=BROOD;
            entityData.set(LAYING,true);
            getNavigation().stop();
            setPersistenceRequired();
            playSound(SoundEvents.GENERIC_EAT,.38f,1.45f);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    @Override public void aiStep() {
        super.aiStep();
        if (!(level() instanceof ServerLevel w) || !isAlive() || isNoAi() || (maturity==0 && left<=0) || !onGround()
                || w.containsAnyLiquid(getBoundingBox())) return;
        if (maturity>0) {
            maturity--;
            return;
        }
        if (--left>0) return;
        entityData.set(LAYING,false);
        // Only a completed brood yields eggs. A normal death still has the species loot table.
        hurt(w.damageSources().genericKill(),Float.MAX_VALUE);
        if (!isAlive() && w.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT))
            spawnAtLocation(new ItemStack(Wildlife.get(EGG),CLUTCH));
    }
    private static final class Egg extends Item {
        Egg() { super(new Properties().food(new FoodProperties.Builder().nutrition(5).saturationModifier(.72f).build())); }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player player,InteractionHand hand) {
            return player.isShiftKeyDown()?InteractionResultHolder.fail(player.getItemInHand(hand)):super.use(w,player,hand);
        }
        @Override public InteractionResult useOn(UseOnContext ctx) {
            var player=ctx.getPlayer();
            if (player==null || !player.isShiftKeyDown()) return InteractionResult.PASS;
            if (player.isSpectator() || !player.mayBuild() || ctx.getClickedFace()!=Direction.UP) return InteractionResult.FAIL;
            if (!(ctx.getLevel() instanceof ServerLevel w)) return InteractionResult.SUCCESS;
            var p=ctx.getClickedPos().above();
            if (!habitat(TYPE.get(),w,MobSpawnType.BREEDING,p,w.random)
                    || !w.mayInteract(player,p.below()) || !w.mayInteract(player,p)
                    || !player.mayUseItemAt(p,Direction.UP,ctx.getItemInHand())) return InteractionResult.FAIL;
            var box=TYPE.get().getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
            if (!w.getEntities((Entity)null,box,e->e instanceof LivingEntity && e.isAlive()).isEmpty()
                    || w.getEntitiesOfClass(SeaChaffBug.class,box.inflate(6),Entity::isAlive).size()>=6) return InteractionResult.FAIL;
            var child=TYPE.get().create(w);
            if (child==null) return InteractionResult.FAIL;
            child.moveTo(Vec3.atBottomCenterOf(p),w.random.nextFloat()*360,0);
            child.maturity=HarvestAnimal.CHAFF_MATURITY.duration(child.random);
            child.setPersistenceRequired();
            if (!w.addFreshEntity(child)) return InteractionResult.FAIL;
            ctx.getItemInHand().consume(1,player);
            Wildlife.award(player,"one_for_tomorrow");
            return InteractionResult.CONSUME;
        }
    }
}
