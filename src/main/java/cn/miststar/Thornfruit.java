package cn.miststar;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

final class Thornfruit extends FlyingMob {
    static final int BURST_TICKS=12;
    static final String ID="floating_thornfruit",SEED=ID+"_seed_spine";
    private static final EntityDataAccessor<Integer> SWELL=SynchedEntityData.defineId(Thornfruit.class,EntityDataSerializers.INT);
    private static final net.minecraft.resources.ResourceLocation ISLES=net.minecraft.resources.ResourceLocation.parse("miststar:star_isles");
    private UUID observer;
    private int lift;

    Thornfruit(EntityType<? extends Thornfruit> type,Level level) {
        super(type,level);
        setNoGravity(true);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(SWELL,0);
    }
    int swelling() { return entityData.get(SWELL); }

    static boolean habitat(EntityType<Thornfruit> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r) {
        if (!w.isEmptyBlock(p) || !w.canSeeSky(p)) return false;
        int height=p.getY()-w.getHeight(Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ());
        return height>=0 && height<=12 && w.getEntitiesOfClass(Thornfruit.class,new AABB(p).inflate(20)).size()<4;
    }

    static boolean release(ServerLevel w,BlockPos p) {
        var type=Wildlife.THORNFRUIT.get();
        if (!w.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                || !habitat(type,w,MobSpawnType.NATURAL,p,w.random)) return false;
        var fruit=type.create(w);
        if (fruit==null) return false;
        fruit.moveTo(p,0,0);
        return w.noCollision(fruit) && w.addFreshEntity(fruit);
    }

    static void ripen(ServerLevel w,BlockPos whorl) {
        if (w.getBiome(whorl).is(ISLES) && w.getNearestPlayer(whorl.getX(),whorl.getY(),whorl.getZ(),48,false)!=null)
            release(w,whorl.above(5));
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Swell",swelling());
        if (observer!=null) tag.putUUID("Observer",observer);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(SWELL,tag.getInt("Swell"));
        observer=tag.hasUUID("Observer")?tag.getUUID("Observer"):null;
    }

    private void disturb() {
        if (swelling()==0 && isAlive()) entityData.set(SWELL,1);
    }

    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        if (!player.getItemInHand(hand).isEmpty() || !isAlive()) return super.mobInteract(player,hand);
        if (!level().isClientSide && swelling()==0) {
            observer=player.getUUID();
            disturb();
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override public void aiStep() {
        super.aiStep();
        if (!(level() instanceof ServerLevel w) || !isAlive() || isNoAi()) return;
        if (swelling()>0) {
            setDeltaMovement(0,.005,0);
            if (swelling()>=BURST_TICKS) burst(w);
            else entityData.set(SWELL,swelling()+1);
            return;
        }
        if (horizontalCollision || verticalCollision || hurtTime>0 || (tickCount+getId())%4==0 &&
                !w.getEntities(this,getBoundingBox().inflate(.65),e->!e.isSpectator() && e.getDeltaMovement().lengthSqr()>.12).isEmpty()) {
            disturb();
            return;
        }
        if (lift==0 || (tickCount+getId())%40==0)
            lift=w.getHeight(Heightmap.Types.MOTION_BLOCKING,getBlockX(),getBlockZ())+4+getId()%5;
        double breeze=w.getGameTime()*.0004;
        double y=net.minecraft.util.Mth.clamp((lift-getY())*.025,-.065,.065)+.017*Math.sin((tickCount+getId())*.08);
        setDeltaMovement(.032*Math.cos(breeze),y,.032*Math.sin(breeze));
    }

    private void burst(ServerLevel w) {
        playSound(SoundEvents.SLIME_BLOCK_BREAK,.65f,1.45f);
        w.sendParticles(ParticleTypes.POOF,getX(),getY()+.36,getZ(),14,.38,.35,.38,.04);
        for (var other:w.getEntitiesOfClass(Thornfruit.class,getBoundingBox().inflate(3),
                e->e!=this && e.swelling()==0 && distanceToSqr(e)<=9 && hasLineOfSight(e))) other.disturb();
        // 只向下寻找首个落点，不穿过树冠或屋顶
        if (w.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
            var seed=Shore.block(PhantomTree.SEEDLING).defaultBlockState();
            var p=blockPosition();
            for (int i=0;i<16 && w.isEmptyBlock(p);i++,p=p.below()) {
                if (w.isEmptyBlock(p.below())) continue;
                if (seed.canSurvive(w,p) && w.setBlockAndUpdate(p,seed)
                        && observer!=null && w.getPlayerByUUID(observer) instanceof ServerPlayer sp)
                    Wildlife.award(sp,"scatter_stars");
                break;
            }
        }
        hurt(w.damageSources().genericKill(),Float.MAX_VALUE);
    }
}
