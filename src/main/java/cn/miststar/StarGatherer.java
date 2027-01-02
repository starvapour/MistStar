package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;

/** Only the messenger bubble crosses the rift. Its sender remains beyond the sea. */
final class StarGatherer extends FlyingMob implements Specimen.Animated {
    static final String ID="star_gatherer", DROP=ID+"_blessing_film";
    static final float WIDTH=.875f, HEIGHT=.875f;
    static final int LIFETIME=3600, FAREWELL=100;
    static DeferredHolder<EntityType<?>, EntityType<StarGatherer>> TYPE;
    private static final EntityDataAccessor<Byte> STATE=SynchedEntityData.defineId(StarGatherer.class,EntityDataSerializers.BYTE);
    private int remaining=LIFETIME,study=-1;
    private float focus,prevFocus,wave,prevWave;

    static void register() {
        TYPE=Wildlife.animal(ID,StarGatherer::new,WIDTH,HEIGHT,
                ()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,4).add(Attributes.MOVEMENT_SPEED,.01));
        Wildlife.item(DROP,Film::new);
    }
    StarGatherer(EntityType<? extends StarGatherer> type,Level w) {
        super(type,w);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(STATE,(byte)0);
    }
    static boolean habitat(EntityType<StarGatherer> type,ServerLevelAccessor w,MobSpawnType why,BlockPos p,RandomSource rng) {
        return CanopyFanbackGiant.allowed(why) && ShimmerMoteColony.air(w,type.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(p)),null);
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType why) {
        return w instanceof ServerLevelAccessor world && habitat(TYPE.get(),world,why,blockPosition(),random);
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {
        return super.checkSpawnObstruction(w) && ShimmerMoteColony.air(w,getBoundingBox(),this);
    }
    @Override public boolean removeWhenFarAway(double d) { return false; }
    @Override public boolean canBeLeashed() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override protected void pushEntities() {}
    @Override protected MovementEmission getMovementEmission() { return MovementEmission.NONE; }
    @Override protected boolean shouldDropLoot() { return !sent() && super.shouldDropLoot(); }
    @Override public boolean shouldRenderAtSqrDistance(double d) { return d<64*64; }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("ContactLeft",remaining);
        tag.putBoolean("FilmSent",sent());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        boolean sent=tag.getBoolean("FilmSent");
        entityData.set(STATE,(byte)(sent?2:0));
        int limit=sent?FAREWELL:LIFETIME;
        remaining=tag.contains("ContactLeft")?Math.clamp(tag.getInt("ContactLeft"),1,limit):limit;
    }
    int study() { return study; }
    boolean sent() { return entityData.get(STATE)==2; }
    int state() { return entityData.get(STATE); }
    float focus(float t) { return prevFocus+t*(focus-prevFocus); }
    float wave(float t) { return prevWave+t*(wave-prevWave); }
    void preview(int form) {
        if (isAddedToLevel()) return;
        study=form;
        prevFocus=focus=form==0?0:1;
        prevWave=wave=form==2?1:0;
    }
    @Override public void previewTick(int tick) {
        int form=(tick/72)%3;
        study=form;
        prevFocus=focus;focus=Specimen.approach(focus,form==0?0:1,.1f);
        prevWave=wave;wave=Specimen.approach(wave,form==2?1:0,.1f);
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi() || !(level() instanceof ServerLevel w)) return;
        setDeltaMovement(Vec3.ZERO);
        // Oscillate about a fixed position, with no drift or pressure on neighbours.
        double t=tickCount*.08;
        double dy=.09*(Math.cos(t-.08)-Math.cos(t));
        var step=new Vec3(0,dy,0);
        if (ShimmerMoteColony.air(w,getBoundingBox().expandTowards(step),this)) move(MoverType.SELF,step);
    }
    @Override public void tick() {
        super.tick();
        if (!isAlive()) return;
        if (level() instanceof ServerLevel w) {
            if (--remaining<=0) { discard(); return; }
            if (!sent() && tickCount%8==0) {
                var p=w.getNearestPlayer(this,7);
                boolean near=p!=null && !p.isSpectator() && p.isAlive() && p.hasLineOfSight(this);
                entityData.set(STATE,(byte)(near?1:0));
            }
        }
        prevFocus=focus;
        prevWave=wave;
        focus=Math.clamp(focus+(state()==0?-.045f:.05f),0f,1f);
        wave=Math.clamp(wave+(sent()?.045f:-.06f),0f,1f);
    }
    @Override protected InteractionResult mobInteract(Player p,InteractionHand hand) {
        if (!isAlive() || p.level()!=level() || p.isSpectator() || !p.isAlive() || sent()
                || distanceToSqr(p)>16 || !p.hasLineOfSight(this)) return InteractionResult.FAIL;
        if (!p.getItemInHand(hand).isEmpty()) {
            if (!level().isClientSide) p.displayClientMessage(Component.translatable("message.miststar.gatherer_open_hand"),true);
            return InteractionResult.FAIL;
        }
        if (level() instanceof ServerLevel) {
            entityData.set(STATE,(byte)2);
            remaining=FAREWELL;
            p.setItemInHand(hand,new ItemStack(Wildlife.get(DROP)));
            Wildlife.award(p,"a_blessing_across_space");
            p.displayClientMessage(Component.translatable("message.miststar.gatherer_film"),true);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    private static final class Film extends Item {
        Film() { super(new Item.Properties()); }
        @Override public InteractionResultHolder<ItemStack> use(Level w,Player p,InteractionHand hand) {
            var stack=p.getItemInHand(hand);
            if (!p.isEyeInFluid(net.minecraft.tags.FluidTags.WATER) || p.isSpectator() || p.hasEffect(MobEffects.WATER_BREATHING))
                return InteractionResultHolder.pass(stack);
            if (!w.isClientSide) {
                if (!p.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING,600)))
                    return InteractionResultHolder.fail(stack);
                p.setAirSupply(p.getMaxAirSupply());
                stack.consume(1,p);
            }
            return InteractionResultHolder.sidedSuccess(stack,w.isClientSide);
        }
    }
}
