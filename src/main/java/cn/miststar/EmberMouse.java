package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;

final class EmberMouse extends PathfinderMob {
    static final String ID="ember_mouse", FUR=ID+"_red_fur";
    static final ResourceLocation CORE=ResourceLocation.parse("miststar:core_wasteland");
    private int alert,rest,search,listen,hide,stalk;
    private Vec3 flee=Vec3.ZERO;
    private BlockPos cover;
    private Silkfoot prey;

    EmberMouse(EntityType<? extends EmberMouse> type,Level w) { super(type,w); }
    static boolean habitat(EntityType<EmberMouse> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random) {
        return w.isEmptyBlock(p) && w.getBlockState(p.below()).isFaceSturdy(w,p.below(),net.minecraft.core.Direction.UP)
                && LocalWeather.core(w.getBiome(p.atY(192)));
    }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(3,new WaterAvoidingRandomStrollGoal(this,.75) {
            @Override public boolean canUse() { return alert==0 && hide==0 && prey==null && super.canUse(); }
            @Override public boolean canContinueToUse() { return alert==0 && hide==0 && prey==null && super.canContinueToUse(); }
        });
    }
    boolean sheltered() { return level().getBlockState(blockPosition()).is(Shore.block(LightPlatform.ID))
                && getY()-blockPosition().getY()<.45; }
    private BlockPos refuge() {
        for (var p:BlockPos.withinManhattan(blockPosition(),5,1,5))
            if (level().hasChunkAt(p) && level().getBlockState(p).is(Shore.block(LightPlatform.ID))
                    && Math.abs(p.getY()-getY())<.9) return p.immutable();
        return null;
    }
    private void retreat(Vec3 threat,boolean startled) {
        prey=null;
        getNavigation().stop();
        cover=refuge();
        flee=position().subtract(threat).multiply(1,0,1).normalize();
        if (flee.horizontalDistanceSqr()<.01) flee=Vec3.directionFromRotation(0,random.nextFloat()*360);
        alert=startled?23:38;
        hide=0;
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (!level().isClientSide && isAlive())
            retreat(source.getSourcePosition()==null?position():source.getSourcePosition(),true);
        return true;
    }
    private void dash() {
        alert--;
        if (sheltered()) { settle(); return; }
        if (alert>=23) {
            setDeltaMovement(-flee.x*.05,getDeltaMovement().y,-flee.z*.05);
            setYRot((float)Math.toDegrees(Math.atan2(flee.x,-flee.z)));
            return;
        }
        Vec3 dest=cover==null?position().add(flee.scale(3)):Vec3.atBottomCenterOf(cover);
        var velocity=dest.subtract(position()).multiply(1,0,1).normalize().scale(.31);
        setDeltaMovement(velocity.x,getDeltaMovement().y,velocity.z);
        setYRot((float)Math.toDegrees(Math.atan2(-velocity.x,velocity.z)));
        if (horizontalCollision && onGround()) getJumpControl().jump();
        if (alert==0) rest=Math.max(rest,60);
    }
    private void settle() {
        alert=0;
        hide=72;
        setDeltaMovement(0,getDeltaMovement().y,0);
        rest=Math.max(rest,140);
        getNavigation().stop();
    }
    private void nibble(ServerLevel w) {
        playSound(SoundEvents.FIRE_EXTINGUISH,.13f,1.75f);
        w.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,w.getBlockState(blockPosition())),
                getX(),getY()+.62,getZ(),4,.09,.01,.09,.004);
    }
    private boolean edible(Silkfoot silk) {
        return silk.isAlive() && !silk.isRemoved() && silk.level()==level() && !silk.isPersistenceRequired()
                && !silk.hasCustomName() && !silk.isLeashed() && !silk.isPassenger()
                && Math.abs(silk.getY()-getY())<1.3 && distanceToSqr(silk)<64 && hasLineOfSight(silk);
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        var w=(ServerLevel)level();
        if (rest>0) rest--;
        if (isPassenger() || isLeashed() || isInWater()) {
            prey=null;
            alert=hide=0;
            return;
        }
        if (alert>0) { dash(); return; }
        if (hide>0) {
            if (!sheltered()) hide=0;
            else if (--hide==36) nibble(w);
            return;
        }
        if (rest==0 && --listen<=0) {
            listen=10;
            var player=w.getNearestPlayer(getX(),getY(),getZ(),5,true);
            if (player!=null && !player.isShiftKeyDown()
                    && hasLineOfSight(player)) {
                retreat(player.position(),player.isSprinting());
                return;
            }
        }
        if (prey==null && rest==0 && --search<=0) {
            search=34+random.nextInt(20);
            for (var silk:w.getEntitiesOfClass(Silkfoot.class,getBoundingBox().inflate(6,1.3,6),this::edible)) {
                prey=silk;
                stalk=70;
                break;
            }
            if (prey==null && sheltered()) { settle(); return; }
            if (prey==null && random.nextInt(3)==0) {
                cover=refuge();
                if (cover!=null) { getNavigation().stop(); alert=22; }
            }
        }
        if (prey==null) return;
        if (--stalk<=0 || !edible(prey)) { prey=null; getNavigation().stop(); return; }
        getLookControl().setLookAt(prey,45,45);
        if (distanceToSqr(prey)<.35) {
            if (prey.hurt(damageSources().mobAttack(this),2)) {
                playSound(SoundEvents.GENERIC_EAT,.24f,1.8f);
                rest=600;
                heal(1);
            }
            prey=null;
            getNavigation().stop();
        } else if (stalk%6==3) {
            if (distanceToSqr(prey)<2 && prey.getY()-getY()>.35 && onGround()) getJumpControl().jump();
            getNavigation().moveTo(prey,1.15);
        }
    }
}
