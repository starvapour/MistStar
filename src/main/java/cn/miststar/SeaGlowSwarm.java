package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

/** Chapters 137, 249. A moving cloud made up of many species over the sea. */
final class SeaGlowSwarm extends FlyingMob implements Specimen.Animated {
    static final String ID="sea_glow_swarm",DROP=ID+"_observation";
    static DeferredHolder<EntityType<?>, EntityType<SeaGlowSwarm>> TYPE;
    private static final ResourceLocation ISLES=ResourceLocation.parse("miststar:star_isles");
    private static final ResourceLocation SHELF=ResourceLocation.parse("miststar:rainbow_shelf");
    private static final EntityDataAccessor<Integer> LIFT=SynchedEntityData.defineId(SeaGlowSwarm.class,EntityDataSerializers.INT);
    static final float WIDTH=3.875f;
    private int retreat;
    static void register() {
        TYPE=Wildlife.animal(ID,SeaGlowSwarm::new,WIDTH,.375f,()->Mob.createMobAttributes().add(Attributes.MAX_HEALTH,5));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
    }
    SeaGlowSwarm(EntityType<? extends SeaGlowSwarm> type,Level level) {
        super(type,level);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(LIFT,0);
    }
    static EntityDimensions size(int lift) { return EntityDimensions.scalable(WIDTH,.375f+lift*.21875f); }
    @Override protected EntityDimensions getDefaultDimensions(Pose pose) { return size(lift()); }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key==LIFT) refreshDimensions();
    }
    int lift() { return entityData.get(LIFT); }
    void preview(int form) { if (!isAddedToLevel()) entityData.set(LIFT,form==1?8:0); }
    @Override public void previewTick(int tick) {
        int cur=lift(),target=(tick/80)%2==1?8:0;
        entityData.set(LIFT,cur+Integer.signum(target-cur));
    }
    @Override public boolean isPushable() { return false; }
    @Override protected void pushEntities() {}
    @Override public boolean canBeLeashed() { return false; }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public boolean shouldRenderAtSqrDistance(double d) { return d<72*72; }
    static float dusk(long time) {
        int t=Math.floorMod(time,24000);
        return Math.clamp(Math.min(t-11750,23500-t)/600f,0f,1f);
    }
    static boolean clear(LevelReader w,BlockPos p) {
        for (var q:BlockPos.betweenClosed(p.offset(-2,0,-2),p.offset(2,0,2)))
            if (!w.hasChunkAt(q) || !w.isWaterAt(q.below()) || !w.getBlockState(q).isAir()) return false;
        return true;
    }
    static boolean habitat(EntityType<SeaGlowSwarm> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (!w.isWaterAt(p.below()) || !w.getBlockState(p).isAir()) return false;
        if (reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION) return clear(w,p);
        var b=w.getBiome(p);
        return (b.is(ISLES)||b.is(SHELF)) && p.getY()==w.getSeaLevel() && w.canSeeSky(p)
                && dusk(w.getLevelData().getDayTime())>0 && clear(w,p)
                && w.getEntitiesOfClass(SeaGlowSwarm.class,new AABB(p).inflate(40,8,40),Entity::isAlive).isEmpty();
    }
    private boolean open(AABB area) {
        var w=level();
        for (var q:BlockPos.betweenClosed(BlockPos.containing(area.minX,area.minY,area.minZ),
                BlockPos.containing(Math.nextDown(area.maxX),Math.nextDown(area.maxY),Math.nextDown(area.maxZ)))) {
            if (!w.hasChunkAt(q) || !w.getBlockState(q).isAir()) return false;
            if (q.getY()==blockPosition().getY() && !w.isWaterAt(q.below())) return false;
        }
        return w.noCollision(this,area);
    }
    void advance(float night) {
        int n=lift();
        int goal=retreat>0 || !open(getBoundingBox())?0:Math.round(8*night);
        if (goal<n) entityData.set(LIFT,n-1);
        else if (goal>n && open(size(n+1).scale(getScale()).makeBoundingBox(position()))) entityData.set(LIFT,n+1);
    }
    @Override public void travel(Vec3 input) {
        setDeltaMovement(Vec3.ZERO);
        if (!isEffectiveAi()) return;
        if (retreat>0) retreat--;
        if ((tickCount+getId())%6!=0) return;
        var w=level();
        float night=dusk(w.getDayTime());
        if (w.isWaterAt(blockPosition()) && w.getBlockState(blockPosition().above()).isAir()) {
            if (w.noCollision(this,getBoundingBox().move(0,1,0))) move(MoverType.SELF,new Vec3(0,1,0));
            return;
        }
        advance(night);
        if (night==0 || !w.isWaterAt(blockPosition().below())) return;
        double phase=(tickCount+getId()*113)*.006;
        var step=new Vec3(.09*Math.sin(phase),0,.09*Math.cos(phase));
        if (open(getBoundingBox().move(step))) move(MoverType.SELF,step);
        if (lift()>2 && random.nextInt(13)==0)
            playSound(SoundEvents.BEE_LOOP,.11f,1.52f+random.nextFloat()*.3f);
    }
    @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource damage,float amount) {
        if (!super.hurt(damage,amount)) return false;
        retreat=90;
        return true;
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        if (!player.getItemInHand(hand).isEmpty() || lift()<5 || dusk(level().getDayTime())<=0)
            return super.mobInteract(player,hand);
        if (!level().isClientSide) {
            retreat=90;
            if (player instanceof ServerPlayer sp) Wildlife.award(sp,"part_the_lights");
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
}
