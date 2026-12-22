package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;

final class Furball extends Animal {
    private static final EntityDataAccessor<Boolean> PRISM = SynchedEntityData.defineId(Furball.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> GIANT = SynchedEntityData.defineId(Furball.class, EntityDataSerializers.BOOLEAN);
    private boolean pendingGiant;

    @Override public int getAmbientSoundInterval() { return 240; }
    @Override protected net.minecraft.sounds.SoundEvent getAmbientSound() {
        return (giant() ? WildSound.GIANT : WildSound.FURBALL).sound();
    }
    @Override protected net.minecraft.sounds.SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) {
        return (giant() ? WildSound.GIANT_HURT : WildSound.FURBALL_HURT).sound();
    }
    @Override protected net.minecraft.sounds.SoundEvent getDeathSound() {
        return (giant() ? WildSound.GIANT_DEATH : WildSound.FURBALL_DEATH).sound();
    }

    Furball(EntityType<? extends Furball> type, Level level) {
        super(type, level);
        if (!level.isClientSide) {
            getAttribute(Attributes.SCALE).setBaseValue((85 + random.nextInt(31)) / 100.0);
            refreshDimensions();
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(PRISM, false);
        builder.define(GIANT, false);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Giant", giant());
        tag.putBoolean("PendingGiant", pendingGiant);
        tag.putBoolean("Prismatic", prismatic());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(GIANT, tag.getBoolean("Giant"));
        pendingGiant = !giant() && tag.getBoolean("PendingGiant");
        entityData.set(PRISM, tag.getBoolean("Prismatic"));
        refreshDimensions();
    }

    int prismFrame() {
        return Math.floorMod(level().getGameTime()/4+(getUUID().hashCode() & 15),12);
    }

    @Override public void aiStep() {
        super.aiStep();
        if (pendingGiant && !isBaby() && tickCount % 20 == 0) tryGrowGiant();
        if (!level().isClientSide || !prismatic() || !isAlive() || isInvisible()) return;
        if ((tickCount+getId()) % (getBbWidth()>1 ? 2 : 5) != 0) return;
        double angle = random.nextDouble()*Math.PI*2;
        double radius = getBbWidth()*.56+.05;
        int rgb = net.minecraft.util.Mth.hsvToRgb((prismFrame()+random.nextFloat()*3)%12/12F,.72F,1);
        var color = new org.joml.Vector3f((rgb>>16 & 255)/255F,(rgb>>8 & 255)/255F,(rgb & 255)/255F);
        level().addParticle(new net.minecraft.core.particles.DustParticleOptions(color,getBbWidth()>1 ? .78F : .44F),
                getX()+radius*Math.cos(angle),getY(random.nextDouble()),getZ()+radius*Math.sin(angle),0,.025,0);
    }

    boolean giant() { return entityData.get(GIANT); }
    boolean prismatic() { return entityData.get(PRISM); }

    void applyTraits(boolean large, boolean colorful) {
        entityData.set(PRISM, colorful);
        if (!large) return;
        pendingGiant = false;
        entityData.set(GIANT, true);
        getAttribute(Attributes.SCALE).setBaseValue(6.5);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(30);
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(4);
        setHealth(getMaxHealth());
        refreshDimensions();
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType reason, SpawnGroupData group) {
        var data = super.finalizeSpawn(level, difficulty, reason, group);
        boolean large = !isBaby() && random.nextInt(100) == 0;
        boolean colorful = random.nextInt(200) == 0;
        applyTraits(large && level.noCollision(this, getType().getDimensions().scale(6.5F).makeBoundingBox(position())), colorful);
        return data;
    }

    // UUID 随实体存档和同步，六个等概率槽位中三个为雪白
    int coat() { return Math.max(0, Math.floorMod(getUUID().hashCode(), 6) - 2); }

    @Override
    public int getMaxSpawnClusterSize() { return 3; }

    static AttributeSupplier attributes() {
        return createMobAttributes().add(Attributes.ATTACK_DAMAGE, 0).add(Attributes.MAX_HEALTH, 3).add(Attributes.MOVEMENT_SPEED, 0.24).build();
    }

    static void placements(RegisterSpawnPlacementsEvent event) {
        event.register(Miststar.FURBALL.get(), SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Animal::checkAnimalSpawnRules,
                RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }

    static boolean summonGroup(ServerPlayer player, BlockPos pos, String action) {
        var level = player.serverLevel();
        if (!playerMaySummon(player, pos)) return false;
        if (!action.equals("furball")) {
            boolean large = !action.equals("prism");
            if (large) {
                for (var check : BlockPos.betweenClosed(pos.offset(-1,0,-1), pos.offset(1,2,1)))
                    if (!level.mayInteract(player, check) || !level.getFluidState(check).isEmpty()) return false;
            }
            return summon(level, pos, large, !action.equals("giant"));
        }
        if (!summon(level, pos, false, false)) return false;
        int remaining = level.random.nextInt(3);
        int start = level.random.nextInt(4);
        for (int i = 0; i < 4 && remaining > 0; i++) {
            var neighbor = pos.relative(Direction.from2DDataValue((start+i)%4));
            if (playerMaySummon(player, neighbor) && summon(level, neighbor, false, false)) remaining--;
        }
        return true;
    }

    private static boolean playerMaySummon(ServerPlayer player, BlockPos pos) {
        var level = player.serverLevel();
        return level.mayInteract(player, pos) && level.mayInteract(player, pos.below());
    }

    static boolean summon(ServerLevel level, BlockPos pos, boolean large, boolean colorful) {
        if (!level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                || !level.getFluidState(pos).isEmpty()) return false;
        var animal = Miststar.FURBALL.get().create(level);
        if (animal == null) return false;
        animal.applyTraits(large, colorful);
        animal.moveTo(pos.getX()+0.5, pos.getY(), pos.getZ()+0.5, level.random.nextFloat()*360, 0);
        return level.noCollision(animal) && level.isUnobstructed(animal) && level.addFreshEntity(animal);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this) {
            @Override
            public boolean canUse() { return giant() && super.canUse(); }
        });
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.2, false));
        goalSelector.addGoal(1, new PanicGoal(this, 1.9) {
            @Override
            public boolean canUse() { return !giant() && super.canUse(); }
        });
        goalSelector.addGoal(2, new BreedGoal(this, 1));
        goalSelector.addGoal(3, new TemptGoal(this, 1.2, this::isFood, false));
        goalSelector.addGoal(4, new FollowParentGoal(this, 1.15));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 1));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 5));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    @Override
    public boolean isFood(ItemStack food) {
        return food.is(Wildlife.FORAGE);
    }

    @Override
    public Furball getBreedOffspring(ServerLevel level, AgeableMob mate) {
        var child = Miststar.FURBALL.get().create(level);
        if (child != null) {
            child.pendingGiant = random.nextInt(100) == 0;
            child.entityData.set(PRISM, random.nextInt(200) == 0);
        }
        return child;
    }

    @Override protected void ageBoundaryReached() {
        super.ageBoundaryReached();
        if (pendingGiant && !isBaby()) tryGrowGiant();
    }

    // 繁育时还没有决定幼体位置，等成年且身体能完全展开时再兑现巨型特征
    private void tryGrowGiant() {
        if (!(level() instanceof ServerLevel world) || !isAddedToLevel() || !isAlive() || isPassenger()) return;
        var box = getType().getDimensions().scale(6.5F).makeBoundingBox(position());
        if (!world.hasChunksAt(BlockPos.containing(box.minX, box.minY, box.minZ),
                BlockPos.containing(box.maxX, box.maxY, box.maxZ))) return;
        if (!world.noCollision(this, box) || world.containsAnyLiquid(box)
                || !world.getEntities(this, box, e -> e instanceof net.minecraft.world.entity.LivingEntity
                        && e.isAlive() && !e.isSpectator()).isEmpty()) return;
        applyTraits(true, prismatic());
    }

    // 原表已经在这一回调之前结算毛球皮、肉与货币，额外产物只走这里
    @Override protected void dropCustomDeathLoot(ServerLevel world, DamageSource source, boolean playerKill) {
        super.dropCustomDeathLoot(world, source, playerKill);
        spawnAtLocation(new ItemStack(prismatic() ? Miststar.PRISM_FUR.get() : Miststar.FUR.get(),
                giant() ? 3 + random.nextInt(3) : 1));
        if (giant()) spawnAtLocation(new ItemStack(Miststar.PELT.get(), 2 + random.nextInt(2)));
    }
}
