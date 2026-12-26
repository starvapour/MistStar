package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;

final class SandSponge extends PathfinderMob {
    static final String ID="sand_sponge", TISSUE=ID+"_tissue";
    private int touches, quiet, retreat, crawl, recovery;
    private float bearing;
    int arch;

    SandSponge(EntityType<? extends SandSponge> type,Level level) { super(type,level); }

    @Override public boolean checkSpawnObstruction(LevelReader w) {
        return w.isWaterAt(blockPosition()) ? w.isUnobstructed(this) : super.checkSpawnObstruction(w);
    }

    static boolean habitat(EntityType<SandSponge> type,ServerLevelAccessor world,MobSpawnType reason,BlockPos p,RandomSource rng) {
        return world.getBlockState(p.below()).is(BlockTags.SAND)
            && (world.getFluidState(p).isEmpty() || world.isWaterAt(p));
    }

    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        if (!player.getItemInHand(hand).isEmpty() || !isAlive()) return super.mobInteract(player,hand);
        if (!level().isClientSide) {
            quiet=180;
            if (++touches<=2) level().broadcastEntityEvent(this,(byte)70);
            else Wildlife.award(player,"quiet_touch");
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override public void handleEntityEvent(byte id) {
        if (id==70) arch=18;
        else super.handleEntityEvent(id);
    }

    @Override public void tick() {
        super.tick();
        if (arch>0) arch--;
    }

    @Override public boolean hurt(DamageSource source,float amount) {
        boolean intact=getHealth()==getMaxHealth();
        if (!super.hurt(source,amount)) return false;
        if (level() instanceof ServerLevel server && isAlive()) {
            if (!(source.getEntity() instanceof TidalHorseshoe) && intact && getHealth()<getMaxHealth() && server.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT))
                spawnAtLocation(Wildlife.get(TISSUE));
            server.broadcastEntityEvent(this,(byte)70);
            server.sendParticles(new DustParticleOptions(new org.joml.Vector3f(.88f,.66f,.17f),.55f),
                    getX(),getY()+.09,getZ(),5,.12,.035,.12,0);
            var origin=source.getSourcePosition();
            bearing=origin==null?random.nextFloat()*360:(float)Math.toDegrees(Math.atan2(origin.x-getX(),getZ()-origin.z));
            retreat=120;
            recovery=200;
        }
        return true;
    }

    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (quiet>0 && --quiet==0) touches=0;
        if (getHealth()<getMaxHealth() && --recovery<=0) { heal(1); recovery=100; }
        if (retreat==0 && crawl==0 && random.nextInt(280)==0) {
            bearing=random.nextFloat()*360;
            crawl=50;
        }
        if (retreat>0 || crawl>0) {
            boolean alarm=retreat>0;
            if (alarm) retreat--; else crawl--;
            if (horizontalCollision) bearing+=100+random.nextFloat()*120;
            setYRot(bearing);
            setYBodyRot(bearing);
            if (onGround() || isInWater()) {
                double step=(alarm?.024:.009)*(1+.35*Math.sin(tickCount*.39));
                double angle=Math.toRadians(bearing);
                setDeltaMovement(-Math.sin(angle)*step,getDeltaMovement().y,Math.cos(angle)*step);
            }
        } else setSpeed(0);
    }
}
