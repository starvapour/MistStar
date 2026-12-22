package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.particles.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.joml.Vector3f;

@EventBusSubscriber(modid="miststar")
final class LivingSpire extends PathfinderMob {
    static final String ID="living_cavern_spire", SAMPLE=ID+"_observation";
    static final String BEETLE="cave_scavenger_beetle_specimen";
    private static final EntityDataAccessor<Byte> POSE=SynchedEntityData.defineId(LivingSpire.class,EntityDataSerializers.BYTE);
    static final byte STONE=0, DENT=1, CRUSH=2, CLEAN=3, OFFERED=4;
    private int remaining,cooldown;
    private CaveBeetle prey;
    private Player touching;

    LivingSpire(EntityType<? extends LivingSpire> type,Level w) { super(type,w); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(POSE,STONE);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("MealDelay",cooldown);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        cooldown=Math.clamp(tag.getInt("MealDelay"),0,400);
    }
    byte phase() { return entityData.get(POSE); }
    private void phase(byte state,int duration) {
        remaining=duration;
        entityData.set(POSE,state);
    }
    @Override public boolean isPushable() { return false; }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public boolean isPushedByFluid(net.neoforged.neoforge.fluids.FluidType fluid) { return false; }
    @Override public boolean canBeLeashed() { return false; }
    @Override protected int decreaseAirSupply(int air) { return air; }
    @Override protected void pushEntities() {}
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public void travel(Vec3 v) {
        setDeltaMovement(Vec3.ZERO);
        if (isEffectiveAi() && !isPassenger() && !isNoGravity() && (getY()-getBlockY()>.001 || !support(level(),blockPosition())))
            move(MoverType.SELF,new Vec3(0,-.12,0));
    }

    static boolean support(LevelReader w,BlockPos p) {
        return w.hasChunkAt(p) && (w.isEmptyBlock(p) || w.getBlockState(p).is(Blocks.WATER))
                && w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP);
    }
    static boolean habitat(EntityType<LivingSpire> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r) {
        if (p.getY()>=w.getSeaLevel() || !w.getBiome(p).is(GlowEyeVulture.CAVE)
                || !support(w,p) || w.canSeeSkyFromBelowWater(p)) return false;
        var floor=w.getBlockState(p.below());
        if (!floor.is(BlockTags.BASE_STONE_OVERWORLD) && !floor.is(Blocks.DRIPSTONE_BLOCK)
                && !floor.is(Blocks.CALCITE) && !floor.is(Blocks.GRAVEL)) return false;
        if (w.isWaterAt(p)) return true;
        for (var dir:Direction.Plane.HORIZONTAL) {
            var near=p.relative(dir);
            if (w.hasChunkAt(near) && w.isWaterAt(near)) return true;
        }
        return false;
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {
        return support(w,blockPosition()) && w.isUnobstructed(this);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        if (reason==MobSpawnType.NATURAL && w instanceof ServerLevel server) {
            var neighbors=server.getEntitiesOfClass(LivingSpire.class,getBoundingBox().inflate(24),Entity::isAlive);
            if (neighbors.size()>=3 || neighbors.stream().anyMatch(e->distanceToSqr(e)<2.25)) return false;
        }
        return super.checkSpawnRules(w,reason);
    }
    private void face(Entity other) {
        setYRot((float)Math.toDegrees(Math.atan2(getX()-other.getX(),other.getZ()-getZ())));
        yHeadRot=yBodyRot=getYRot();
    }
    private void seize(CaveBeetle bug) {
        prey=bug;
        if (bug!=null) {
            face(bug);
            bug.pin(this);
        }
        phase(bug==null?OFFERED:CRUSH,16);
        playSound(SoundEvents.SILVERFISH_HURT,.45f,1.45f);
    }
    private void digest(ServerLevel w) {
        if (prey!=null) {
            boolean killed=prey.hurt(damageSources().mobAttack(this),12) && !prey.isAlive();
            prey=null;
            if (!killed) { phase(DENT,25); return; }
        }
        cooldown=400;
        heal(2);
        playSound(SoundEvents.TURTLE_EGG_CRACK,.8f,.9f);
        var at=contactPoint();
        w.sendParticles(new DustParticleOptions(new Vector3f(.42f,.78f,.95f),.65f),
                at.x,at.y,at.z,7,.06,.09,.06,.02);
        phase(CLEAN,25);
    }
    Vec3 contactPoint() { return position().add(0,.54,0).add(Vec3.directionFromRotation(0,getYRot()).scale(.22)); }
    @SubscribeEvent public static void swallowed(LivingDropsEvent e) {
        if (e.getEntity() instanceof CaveBeetle bug && e.getSource().getEntity() instanceof LivingSpire spire
                && spire.prey==bug) e.getDrops().clear();
    }
    @Override public boolean hurt(DamageSource src,float amount) {
        if (!super.hurt(src,amount)) return false;
        if (isAlive() && phase()==STONE) {
            if (src.getEntity()!=null) face(src.getEntity());
            phase(DENT,35);
        }
        return true;
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        boolean offer=stack.is(Wildlife.get(BEETLE));
        if (!offer && !stack.isEmpty()) return super.mobInteract(player,hand);
        if (!isAlive() || !level().mayInteract(player,blockPosition())) return InteractionResult.FAIL;
        if (!level().isClientSide) {
            if (phase()!=STONE || offer && cooldown>0) {
                player.displayClientMessage(Component.translatable("spire.miststar.recovering"),true);
            } else if (offer) {
                face(player);
                stack.consume(1,player);
                seize(null);
            } else {
                face(player);
                touching=player;
                phase(DENT,20);
                player.displayClientMessage(Component.translatable("spire.miststar.grip"),true);
                playSound(SoundEvents.SLIME_SQUISH_SMALL,.6f,.75f);
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    @Override protected void customServerAiStep() {
        var w=(ServerLevel)level();
        if (cooldown>0) cooldown--;
        if (phase()==STONE) {
            if (cooldown==0 && tickCount%5==0 && support(w,blockPosition())) {
                for (var bug:w.getEntitiesOfClass(CaveBeetle.class,getBoundingBox().inflate(.02),
                        e->e.isAlive() && !e.hasCustomName() && !e.isPersistenceRequired()
                            && !e.isLeashed() && !e.isPassenger() && !e.pinned())) {
                    if (hasLineOfSight(bug)) { seize(bug); break; }
                }
            }
            return;
        }
        if (touching!=null) {
            if (touching.level()!=w || !touching.isAlive() || touching.isRemoved() || touching.isShiftKeyDown()
                    || touching.distanceToSqr(this)>16 || remaining==1) {
                touching=null;
                remaining=30;
            } else if (!touching.isCreative() && !touching.isSpectator()) {
                var slow=touching.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
                if (slow==null || slow.getAmplifier()==1 && slow.endsWithin(2) && !slow.isVisible())
                    touching.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,5,1,false,false,false),this);
            }
        }
        if (prey!=null) {
            if (!prey.isAlive() || prey.isRemoved() || prey.level()!=w || distanceToSqr(prey)>2) {
                prey=null;
                phase(DENT,25);
                return;
            }
            prey.pin(this);
        }
        if (--remaining<=0) {
            if (phase()==CRUSH || phase()==OFFERED) digest(w);
            else phase(STONE,0);
        }
    }
    static final class Skin extends Item {
        Skin() { super(new Properties()); }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player player,InteractionHand hand) {
            var stack=player.getItemInHand(hand);
            if (!player.hasEffect(MobEffects.POISON) && !player.hasEffect(MobEffects.HUNGER)
                    && !player.hasEffect(MobEffects.WEAKNESS)) return InteractionResultHolder.pass(stack);
            if (!w.isClientSide) {
                boolean cleaned=player.removeEffect(MobEffects.POISON);
                cleaned|=player.removeEffect(MobEffects.HUNGER);
                cleaned|=player.removeEffect(MobEffects.WEAKNESS);
                if (cleaned) {
                    stack.consume(1,player);
                    w.playSound(null,player.blockPosition(),SoundEvents.SPONGE_ABSORB,SoundSource.PLAYERS,.65f,1.25f);
                }
            }
            return InteractionResultHolder.sidedSuccess(stack,w.isClientSide);
        }
    }
}
