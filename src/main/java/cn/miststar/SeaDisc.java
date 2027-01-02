package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(modid="miststar")
final class SeaDisc extends WaterAnimal {
    static final String ID="silt_disc_animal", LINING=ID+"_digestive_lining";
    static final float WIDTH=14.8f;
    private static final EntityDataAccessor<Integer> VICTIM=SynchedEntityData.defineId(SeaDisc.class,EntityDataSerializers.INT);
    private LivingEntity meal;
    private Vec3 pocket;
    private int held,quiet,struggle,started;
    private Vec3 course=Vec3.ZERO;

    SeaDisc(EntityType<? extends SeaDisc> type,Level w) { super(type,w); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(VICTIM,-1);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key==VICTIM) started=tickCount;
    }
    int victim() { return entityData.get(VICTIM); }
    int elapsed() { return tickCount-started; }
    @Override public void addAdditionalSaveData(CompoundTag t) {
        super.addAdditionalSaveData(t);
        t.putInt("Recovery",meal==null?quiet:160);
    }
    @Override public void readAdditionalSaveData(CompoundTag t) {
        super.readAdditionalSaveData(t);
        release(Math.clamp(t.getInt("Recovery"),0,600));
    }
    @Override public boolean isPushable() { return false; }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public boolean isPushedByFluid(net.neoforged.neoforge.fluids.FluidType f) { return false; }
    @Override protected void pushEntities() {}
    @Override public boolean canBeLeashed() { return false; }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(2,4,2); }

    // Return the water cell just above the bed, or a sentinel if the shelf ends.
    static int floor(LevelReader w,BlockPos p,int depth) {
        if (!w.hasChunkAt(p) || !w.isWaterAt(p)) return Integer.MIN_VALUE;
        for (int i=1;i<=depth;i++) {
            var q=p.below(i);
            var s=w.getBlockState(q);
            if (s.isFaceSturdy(w,q,Direction.UP)) return q.getY()+1;
            if (!w.isWaterAt(q)) break;
        }
        return Integer.MIN_VALUE;
    }
    static boolean habitat(EntityType<SeaDisc> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (w.getSeaLevel()-p.getY()<14 || !w.isWaterAt(p.above()) || !w.getBiome(p).is(DrapeWorm.ABYSS)) return false;
        for (int i=-6;i<=6;i+=6) for (int k=-6;k<=6;k+=6) {
            var at=p.offset(i,0,k);
            int y=floor(w,at,5);
            if (y==Integer.MIN_VALUE || !w.getBiome(at).is(DrapeWorm.ABYSS)) return false;
            if (reason==MobSpawnType.NATURAL && AbyssBed.poor(w,at.atY(y))) return false;
        }
        return true;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        return super.checkSpawnRules(w,reason) && (reason!=MobSpawnType.NATURAL || !(w instanceof ServerLevel s)
                || s.getEntitiesOfClass(SeaDisc.class,getBoundingBox().inflate(96),Entity::isAlive).isEmpty());
    }

    static boolean covers(double x,double z) {
        return x*x/55+z*z/43 <= 1;
    }
    private boolean eligible(LivingEntity e) {
        if (!e.isAlive() || e.level()!=level() || e.isRemoved() || !e.isInWater() || e.isSpectator()
                || e.isPassenger() || e.isVehicle()) return false;
        if (e instanceof Player p) return !p.isCreative() && level().getDifficulty()!=Difficulty.PEACEFUL;
        return e instanceof WaterAnimal mob && e.getBbWidth()<=1.15f && e.getBbHeight()<1.1f
                && !mob.isPersistenceRequired() && !mob.hasCustomName() && !mob.isLeashed()
                && !(e instanceof DrapeWorm) && !(e instanceof Bucketable b && b.fromBucket());
    }
    private boolean onSkin(LivingEntity e) {
        if (!eligible(e) || !covers(e.getX()-getX(),e.getZ()-getZ())) return false;
        var p=e.blockPosition().atY(getBlockY());
        var bed=floor(level(),p,4);
        return bed!=Integer.MIN_VALUE && e.getY()>=bed-.05 && e.getY()<bed+.65;
    }
    private void release(int delay) {
        quiet=delay;
        meal=null;
        pocket=null;
        held=struggle=0;
        entityData.set(VICTIM,-1);
    }
    private void free(boolean cut) {
        if (meal==null) return;
        var e=meal;
        release(240);
        e.setDeltaMovement(e.getDeltaMovement().add(0,.32,0));
        e.hurtMarked=true;
        if (e instanceof Player player) {
            player.displayClientMessage(Component.translatable(cut?"disc.miststar.cut":"disc.miststar.free"),true);
            if (cut) Wildlife.award(player,"open_sky_below");
        }
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (!level().isClientSide) {
            free(false);
            quiet=240;
            var origin=source.getSourcePosition();
            if (origin!=null) course=position().subtract(origin).multiply(1,0,1).normalize();
        }
        return true;
    }
    @Override protected SoundEvent getHurtSound(DamageSource s) { return SoundEvents.GHAST_HURT; }
    @Override protected float getSoundVolume() { return .55f; }
    @Override public float getVoicePitch() { return .62f; }

    private static boolean open(Player player,InteractionHand hand) {
        var shears=player.getItemInHand(hand);
        if (!shears.is(Items.SHEARS) || !player.isAlive()) return false;
        for (var disc:player.level().getEntitiesOfClass(SeaDisc.class,player.getBoundingBox().inflate(10,5,10),
                e->e.isAlive() && e.victim()==player.getId())) {
            if (!player.level().isClientSide && disc.meal==player) {
                disc.free(true);
                shears.hurtAndBreak(1,player,getSlotForHand(hand));
                disc.hurt(player.damageSources().playerAttack(player),6);
                player.playSound(SoundEvents.SHEEP_SHEAR,1,.82f);
            }
            return true;
        }
        return false;
    }
    @SubscribeEvent public static void cutInside(PlayerInteractEvent.RightClickItem event) {
        if (open(event.getEntity(),event.getHand())) {
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
            event.setCanceled(true);
        }
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        if (victim()==player.getId() && open(player,hand)) return InteractionResult.sidedSuccess(level().isClientSide);
        return super.mobInteract(player,hand);
    }
    private void digest(ServerLevel w) {
        var e=meal;
        if (!eligible(e) || !isInWater() || e.distanceToSqr(pocket)>6.25 || !covers(e.getX()-getX(),e.getZ()-getZ())) {
            release(100);
            return;
        }
        if (e instanceof Player p) {
            struggle=p.isShiftKeyDown()?struggle+1:0;
            if (struggle>=40 || held>=160) { free(false); return; }
        } else if (held>=160) { release(160); return; }
        if ((held++%10)==0)
            w.sendParticles(ParticleTypes.BUBBLE,e.getX(),e.getY()+.1,e.getZ(),7,.5,.25,.5,.03);
        var pull=pocket.subtract(e.position());
        e.setDeltaMovement(e.getDeltaMovement().scale(.4).add(pull.scale(.15)));
        if (e instanceof Player) e.hurtMarked=true;
        if (held>=50 && (held-50)%25==0) {
            e.hurt(damageSources().mobAttack(this),2);
            if (meal==null) return;
            playSound(SoundEvents.FIRE_EXTINGUISH,.32f,1.2f);
            if (!e.isAlive()) { heal(4); release(600); }
        }
    }
    @Override protected void customServerAiStep() {
        if (quiet>0) quiet--;
        var w=(ServerLevel)level();
        if (meal!=null) { digest(w); return; }
        if (quiet>0 || !isInWater() || (getId()+tickCount)%8!=0 || !onGround()) return;
        var victims=w.getEntitiesOfClass(LivingEntity.class,getBoundingBox().expandTowards(0,-3,0).inflate(0,.2,0),this::onSkin);
        if (victims.isEmpty()) return;
        meal=victims.getFirst();
        pocket=meal.position();
        held=struggle=0;
        entityData.set(VICTIM,meal.getId());
        if (meal instanceof Player player) player.displayClientMessage(Component.translatable("disc.miststar.swallowed"),true);
        playSound(SoundEvents.SLIME_SQUISH,.7f,.53f);
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi()) return;
        if (meal!=null) { setDeltaMovement(Vec3.ZERO); return; }
        if (horizontalCollision || course.lengthSqr()<.01 || tickCount%260==0) {
            course=Vec3.directionFromRotation(0,random.nextFloat()*360);
        }
        double speed=isInWater() && onGround()?(quiet>200?.009:.0028)*(1+.65*Math.sin(tickCount*.18)):0;
        var ahead=BlockPos.containing(position().add(course.scale(8)));
        if (speed>0 && (!level().hasChunkAt(ahead) || !level().isWaterAt(ahead))) {
            course=course.reverse();
            speed=0;
        }
        var velocity=course.scale(speed).add(0,isNoGravity()?0:-.105,0);
        move(MoverType.SELF,velocity);
        setDeltaMovement(Vec3.ZERO);
    }
}
