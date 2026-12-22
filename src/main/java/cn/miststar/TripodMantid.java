package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;

final class TripodMantid extends PathfinderMob {
    static final String ID="tripod_mantid", LEG=ID+"_leg_fragment";
    private Wildlife.Leafback prey;
    private Vec3 feedingSite;
    private int nextFullHint;
    private int rest,search,watch,leap,meal,repath;

    TripodMantid(EntityType<? extends TripodMantid> type,Level w) { super(type,w); }
    static boolean habitat(EntityType<TripodMantid> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random) {
        return w.getBlockState(p.below()).is(BlockTags.DIRT) && w.getFluidState(p).isEmpty()
                && w.getBlockState(p).getCollisionShape(w,p).isEmpty()
                && w.getBlockState(p.above()).getCollisionShape(w,p.above()).isEmpty();
    }
    @Override public int getMaxSpawnClusterSize() { return 3; }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.3));
        goalSelector.addGoal(3,new WaterAvoidingRandomStrollGoal(this,.8) {
            @Override public boolean canUse() { return prey==null && feedingSite==null && super.canUse(); }
            @Override public boolean canContinueToUse() { return prey==null && feedingSite==null && super.canContinueToUse(); }
        });
    }
    boolean hunting() { return prey!=null; }
    boolean fed() { return rest>200; }
    private void pause(int ticks) {
        prey=null;
        feedingSite=null;
        watch=leap=meal=repath=0;
        rest=ticks;
        getNavigation().stop();
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("RestTicks",rest);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        rest=Math.clamp(tag.getInt("RestTicks"),0,2400);
    }
    @Override public boolean hurt(DamageSource source,float damage) {
        if (!super.hurt(source,damage)) return false;
        if (!level().isClientSide && isAlive()) pause(Math.max(rest,140));
        return true;
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        var held=player.getItemInHand(hand);
        if (!held.is(Wildlife.get("cooked_leafback"))) return super.mobInteract(player,hand);
        if (!level().isClientSide && !fed()) {
            held.consume(1,player);
            eatRoast();
            Wildlife.award(player,"roast_break");
        } else if (!level().isClientSide && tickCount>=nextFullHint) {
            nextFullHint=tickCount+40;
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.miststar.mantid_full"),true);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    private void eatRoast() {
        heal(5);
        playSound(SoundEvents.GENERIC_EAT,.6f,.93f);
        pause(2400);
    }
    static boolean wild(Wildlife.Leafback animal) {
        return animal.isAlive() && !animal.isBaby() && !animal.isSheared() && !animal.isLeashed()
                && !animal.isPersistenceRequired() && !animal.hasCustomName() && !animal.isInLove()
                && !animal.isPassenger() && !animal.isVehicle();
    }
    private void seek(ServerLevel w) {
        if (--search>0) return;
        search=36+random.nextInt(18);
        double best=16*16;
        for (var leaf:w.getEntitiesOfClass(Wildlife.Leafback.class,getBoundingBox().inflate(16,5,16),TripodMantid::wild)) {
            double d=distanceToSqr(leaf);
            if (d<best && !leaf.isInWaterRainOrBubble() && hasLineOfSight(leaf)) { prey=leaf; best=d; }
        }
        if (prey==null) return;
        int others=0;
        for (var mate:w.getEntitiesOfClass(TripodMantid.class,getBoundingBox().inflate(8),
                e->e!=this && e.isAlive() && !e.hunting() && e.feedingSite==null && e.rest==0 && !e.isLeashed())) {
            mate.prey=prey;
            if (++others==2) break;
        }
    }
    private void circle() {
        if (--repath>0) return;
        repath=12;
        double angle=getId()*2.39996;
        var spot=prey.position().add(Math.cos(angle)*6,0,Math.sin(angle)*6);
        if (distanceToSqr(prey)<16) {
            var away=position().subtract(prey.position()).multiply(1,0,1).normalize();
            spot=prey.position().add(away.scale(6));
        }
        getNavigation().moveTo(spot.x,spot.y,spot.z,1.22);
    }
    private void ignite(ServerLevel w) {
        var back=prey.position().add(0,prey.getBbHeight()*.87,0);
        var mouth=getEyePosition();
        for (int i=0;i<=6;i++) {
            var v=mouth.lerp(back,i/6.);
            w.sendParticles(ParticleTypes.FLAME,v.x,v.y,v.z,3,.08,.06,.08,.012);
        }
        playSound(SoundEvents.FIRECHARGE_USE,.55f,1.45f);
        prey.backFire(this);
        repath=0;
        circle();
    }
    private void feed(ServerLevel w) {
        if (--meal<=0 || distanceToSqr(feedingSite)>24*24) { pause(140); return; }
        if (meal>140 || --repath>0) return;
        repath=10;
        getNavigation().moveTo(feedingSite.x,feedingSite.y,feedingSite.z,1.05);
        if (distanceToSqr(feedingSite)>9 || !w.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) return;
        for (var drop:w.getEntitiesOfClass(ItemEntity.class,new AABB(feedingSite,feedingSite).inflate(2.8),
                item->item.getItem().is(Wildlife.get("cooked_leafback")) && item.getOwner()==null)) {
            if (!hasLineOfSight(drop) || distanceToSqr(drop)>6.25) continue;
            drop.getItem().shrink(1);
            if (drop.getItem().isEmpty()) drop.discard();
            eatRoast();
            break;
        }
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (rest>0) { rest--; return; }
        if (isInWater() || isLeashed() || isPassenger()) { pause(35); return; }
        var w=(ServerLevel)level();
        if (feedingSite!=null) { feed(w); return; }
        if (prey==null) seek(w);
        if (prey==null) return;
        if (prey.level()!=w || distanceToSqr(prey)>26*26 || ++watch>310) { pause(120); return; }
        if (!prey.isAlive()) {
            if (prey.isDeadOrDying() && prey.isOnFire()) {
                feedingSite=prey.position();
                prey=null;
                meal=172;
                repath=0;
            } else pause(120);
            return;
        }
        if (prey.isRemoved() || !wild(prey) || prey.isInWaterRainOrBubble()) { pause(160); return; }
        getLookControl().setLookAt(prey,35,30);
        if (prey.isOnFire()) { leap=0; circle(); return; }
        if (leap>0) {
            if (--leap==0 && distanceToSqr(prey)<16 && hasLineOfSight(prey)) ignite(w);
            return;
        }
        if (distanceToSqr(prey)<11 && onGround() && hasLineOfSight(prey)) {
            var aim=prey.position().subtract(position()).multiply(1,0,1).normalize();
            getNavigation().stop();
            setDeltaMovement(aim.scale(.31).add(0,.58,0));
            hasImpulse=true;
            leap=6;
        } else if (--repath<=0) {
            getNavigation().moveTo(prey,1.24);
            repath=9;
        }
    }
}
