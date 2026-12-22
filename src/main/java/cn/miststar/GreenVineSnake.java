package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

final class GreenVineSnake extends PathfinderMob {
    static final String ID="green_vine_snake", DROP=ID+"_specimen";
    static DeferredHolder<EntityType<?>, EntityType<GreenVineSnake>> TYPE;
    private static final ResourceLocation BARRENS=ResourceLocation.parse("miststar:tianhuang_barrens");
    private static final EntityDimensions HANGING=EntityDimensions.scalable(.76f,1.70f);
    private static final EntityDataAccessor<Byte> WALL=SynchedEntityData.defineId(GreenVineSnake.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> GRIP=SynchedEntityData.defineId(GreenVineSnake.class,EntityDataSerializers.INT);
    private int cooldown, hold, startled;
    private LivingEntity alarm;
    int actionStart;

    static void register() {
        TYPE=Wildlife.animal(ID,GreenVineSnake::new,.76f,.19f,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,7).add(Attributes.MOVEMENT_SPEED,.18).add(Attributes.ATTACK_DAMAGE,3));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    GreenVineSnake(EntityType<? extends GreenVineSnake> type,Level level) { super(type,level); }
    @Override protected NarrowNavigation createNavigation(Level level) {
        return new NarrowNavigation(this,level);
    }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(3,new WaterAvoidingRandomStrollGoal(this,.72,65) {
            @Override public boolean canUse() { return !hanging() && hold==0 && super.canUse(); }
            @Override public boolean canContinueToUse() { return !hanging() && hold==0 && super.canContinueToUse(); }
        });
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(WALL,(byte)-1);
        b.define(GRIP,-1);
    }
    boolean hanging() { return entityData.get(WALL)>=0; }
    Direction wall() { return Direction.from3DDataValue(entityData.get(WALL)); }
    int grip() { return entityData.get(GRIP); }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key==WALL) refreshDimensions();
        if (key==GRIP) actionStart=tickCount;
    }
    @Override protected EntityDimensions getDefaultDimensions(Pose pose) {
        return hanging()?HANGING:super.getDefaultDimensions(pose);
    }
    @Override public boolean isPushable() { return !hanging() && super.isPushable(); }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(1.5); }
    @Override public int getMaxSpawnClusterSize() { return 3; }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putByte("Cliff",entityData.get(WALL));
        tag.putInt("Rest",cooldown);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        byte side=tag.getByte("Cliff");
        entityData.set(WALL,side>=2 && side<=5?side:(byte)-1);
        cooldown=Math.clamp(tag.getInt("Rest"),0,100);
    }

    private static boolean rock(LevelReader w,BlockPos p,Direction side) {
        if (!w.hasChunkAt(p)) return false;
        var b=w.getBlockState(p);
        return (b.is(BlockTags.BASE_STONE_OVERWORLD) || b.is(BlockTags.TERRACOTTA)
                || b.is(Blocks.SANDSTONE) || b.is(Blocks.RED_SANDSTONE)) && b.isFaceSturdy(w,p,side.getOpposite());
    }
    private static boolean cliff(LevelReader w,BlockPos p,Direction side) {
        var near=p.relative(side);
        return rock(w,near,side) && rock(w,near.above(),side);
    }
    private static Direction face(LevelReader w,BlockPos p) {
        for (Direction side:Direction.Plane.HORIZONTAL) if (cliff(w,p,side)) return side;
        return null;
    }
    static boolean habitat(EntityType<GreenVineSnake> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (!w.hasChunkAt(p) || !w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)) return false;
        var pos=Vec3.atBottomCenterOf(p);
        boolean natural=reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION;
        var box=(natural?HANGING:type.getDimensions()).makeBoundingBox(pos);
        if (!w.noCollision(box) || w.containsAnyLiquid(box)) return false;
        if (!natural) return true;
        return w.getBiome(p).is(BARRENS) && w.canSeeSky(p.above()) && face(w,p)!=null
                && w.getEntitiesOfClass(GreenVineSnake.class,new AABB(p).inflate(18),Entity::isAlive).size()<6;
    }
    private void cling(ServerLevelAccessor w) {
        var p=blockPosition();
        var side=face(w,p);
        if (side==null || !w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)) return;
        var base=Vec3.atBottomCenterOf(p).add(Vec3.atLowerCornerOf(side.getNormal()).scale(.10));
        var box=HANGING.makeBoundingBox(base);
        if (!w.noCollision(this,box) || w.containsAnyLiquid(box)) return;
        getNavigation().stop();
        setPos(base);
        entityData.set(WALL,(byte)side.get3DDataValue());
        setYRot(side.getOpposite().toYRot());
        yHeadRot=yBodyRot=getYRot();
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor w,DifficultyInstance difficulty,MobSpawnType reason,SpawnGroupData group) {
        var result=super.finalizeSpawn(w,difficulty,reason,group);
        cling(w);
        return result;
    }
    private boolean eligible(LivingEntity e) {
        if (e==null || !e.isAlive() || e.level()!=level() || e.isSpectator() || e instanceof GreenVineSnake || isAlliedTo(e)) return false;
        if (e instanceof Player p && (p.isCreative() || level().getDifficulty()==Difficulty.PEACEFUL)) return false;
        return distanceToSqr(e)<2.25 && hasLineOfSight(e);
    }
    private void grab(LivingEntity e) {
        if (!isEffectiveAi() || !isAlive() || hold>0 || cooldown>0 || !eligible(e)) return;
        getNavigation().stop();
        setTarget(e);
        entityData.set(GRIP,e.getId());
        hold=14;
        FieldEffects.ambush(e,this,new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,16,1));
    }
    @Override public void playerTouch(Player p) {
        super.playerTouch(p);
        if (getBoundingBox().intersects(p.getBoundingBox())) grab(p);
    }
    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand) {
        if (!p.getItemInHand(hand).isEmpty() || p.isCreative() || p.isSpectator()) return super.mobInteract(p,hand);
        if (!level().isClientSide) grab(p);
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (level() instanceof ServerLevel world && source.getEntity() instanceof LivingEntity attacker
                && !(attacker instanceof GreenVineSnake)) {
            grab(attacker);
            // 抓扯只惊动被碰的个体，真的受伤才有机会惊醒同伴
            for (var other:world.getEntitiesOfClass(GreenVineSnake.class,getBoundingBox().inflate(4),
                    s->s!=this && s.isAlive() && s.hanging() && s.hasLineOfSight(this))) {
                if (!other.random.nextBoolean()) continue;
                other.startled=65;
                other.alarm=attacker;
                other.grab(attacker);
            }
        }
        return true;
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (cooldown>0) cooldown--;
        if (hanging()) {
            if (!cliff(level(),blockPosition(),wall()) || !level().getFluidState(blockPosition()).isEmpty())
                entityData.set(WALL,(byte)-1);
        } else if (onGround() && hold==0 && tickCount%40==0 && getNavigation().isDone() && level() instanceof ServerLevel w) cling(w);
        if (startled>0) {
            if (--startled==0) alarm=null;
            else if (hold==0 && cooldown==0 && tickCount%5==0) grab(alarm);
        }
        if (hold==0) return;
        var victim=getTarget();
        if (!eligible(victim)) hold=0;
        else if (--hold==5 && distanceToSqr(victim)<1.44 && doHurtTarget(victim)) {
            if (!DayNightEcology.active(level())) victim.addEffect(new MobEffectInstance(MobEffects.POISON,60,0),this);
            FieldEffects.ambush(victim,this,new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,55,1));
        }
        if (hold==0) {
            setTarget(null);
            entityData.set(GRIP,-1);
            cooldown=80;
        }
    }
    @Override public void travel(Vec3 input) {
        if (hanging()) {
            setDeltaMovement(Vec3.ZERO);
            return;
        }
        super.travel(input);
    }
}
