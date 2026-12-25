package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

/** North Yuan inland subspecies of the sea gel in chapters 94 and 317 */
final class IceLittoralGel extends WaterAnimal implements Specimen.Animated {
    static final String ID="ice_littoral_gel",FILM=ID+"_film";
    static final float WIDTH=2.875f,HEIGHT=.9375f;
    static DeferredHolder<EntityType<?>, EntityType<IceLittoralGel>> TYPE;
    private static final EntityDataAccessor<Integer> PREY=SynchedEntityData.defineId(IceLittoralGel.class,EntityDataSerializers.INT);
    private LivingEntity victim;
    private SkyReaper insect;
    private int elapsed,rest,search;
    private float rise,oldRise;
    private Vec3 crest=Vec3.ZERO;
    private boolean display,armed;
    static void register() {
        TYPE=Wildlife.animal(ID,IceLittoralGel::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,26).add(Attributes.KNOCKBACK_RESISTANCE,.9));
        Wildlife.item(FILM,()->new Item(new Item.Properties()));
        GelPool.register();
    }
    IceLittoralGel(EntityType<? extends IceLittoralGel> type,Level level) {
        super(type,level);
        setPersistenceRequired();
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(PREY,-1);
    }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public boolean isPushedByFluid(net.neoforged.neoforge.fluids.FluidType f) { return false; }
    @Override public boolean isPushable() { return false; }
    @Override protected void pushEntities() {}
    @Override public boolean canBeLeashed() { return false; }
    @Override protected boolean canRide(Entity e) { return false; }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(2*getScale()); }
    boolean holds(LivingEntity e) { return isAlive() && e!=null && level()==e.level() && (e==victim || e==insect); }
    boolean holding() { return entityData.get(PREY)>=0; }
    float pressure(float partial) { return oldRise+(rise-oldRise)*partial; }
    Vec3 crest() { return crest; }
    void preview(int form) {
        if (isAddedToLevel()) return;
        display=true;
        rise=oldRise=form==0?0:1;
        crest=new Vec3(.95,1.85,.1);
    }
    @Override public void previewTick(int tick) {
        display=true;
        crest=new Vec3(.95,1.85,.1);
        oldRise=rise;
        rise=Specimen.approach(rise,(tick/72)%2==1?1:0,.1f);
    }
    @Override public void tick() {
        super.tick();
        if (level().isClientSide && !display) {
            oldRise=rise;
            var target=holding()?level().getEntity(entityData.get(PREY)):null;
            if (target!=null && isAlive()) {
                Vec3 d=target.getBoundingBox().getCenter().subtract(position()).scale(1/getScale());
                crest=new Vec3(Math.clamp(d.x,-1.6,1.6),Math.clamp(d.y+target.getBbHeight()*.44/getScale(),1.1,2.35),Math.clamp(d.z,-1.6,1.6));
                rise=Math.min(1,rise+.05f);
            } else rise=Math.max(0,rise-.16f);
        }
    }
    static boolean shallow(LevelReader w,BlockPos p) {
        if (w.isOutsideBuildHeight(p.above()) || w.isOutsideBuildHeight(p.below())) return false;
        for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++) {
            var q=p.offset(dx,0,dz);
            if (!w.hasChunkAt(q) || !w.isWaterAt(q) || !w.getFluidState(q).isSource()
                    || !w.getBlockState(q).getCollisionShape(w,q).isEmpty()
                    || !w.getBlockState(q.below()).isFaceSturdy(w,q.below(),Direction.UP)
                    || !w.getFluidState(q.above()).isEmpty() || !w.getBlockState(q.above()).getCollisionShape(w,q.above()).isEmpty()) return false;
        }
        return true;
    }
    static boolean habitat(EntityType<IceLittoralGel> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        return reason!=MobSpawnType.NATURAL && reason!=MobSpawnType.CHUNK_GENERATION && shallow(w,p)
                && w.getEntitiesOfClass(IceLittoralGel.class,new AABB(p).inflate(2),Entity::isAlive).isEmpty();
    }
    private boolean eligible(LivingEntity target) {
        if (target==this || !target.isAlive() || target.isRemoved() || target.level()!=level() || target.isSpectator()
                || target.isPassenger() || target.isVehicle() || !target.isInWater()) return false;
        if (target instanceof Player p) return !p.isCreative() && level().getDifficulty()!=Difficulty.PEACEFUL;
        return !target.hasCustomName() && !(target instanceof TamableAnimal) && !(target instanceof Bucketable b && b.fromBucket())
                && !(target instanceof AmbushAnimal) && !(target instanceof IceLittoralGel)
                && (target instanceof Animal || target instanceof WaterAnimal || target instanceof SkyReaper)
                && target.getBbWidth()<=1.8 && target.getBbHeight()<=2.2;
    }
    private boolean clear(LivingEntity target) {
        return level().clip(new ClipContext(position().add(0,.64,0),target.getBoundingBox().getCenter(),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()==HitResult.Type.MISS;
    }
    private boolean touching(LivingEntity target) {
        return eligible(target) && getBoundingBox().deflate(.09,0,.09).intersects(target.getBoundingBox()) && clear(target);
    }
    private void release(int ticks) {
        victim=null;
        insect=null;
        elapsed=0;
        rest=ticks;
        entityData.set(PREY,-1);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (!level().isClientSide) release(80);
        return true;
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        if (!holding() || !player.getItemInHand(hand).isEmpty() || !player.isShiftKeyDown()) return super.mobInteract(player,hand);
        if (level().isClientSide) return InteractionResult.SUCCESS;
        if (victim==null || player==victim || player.isSpectator() || !player.isAlive()
                || player.distanceToSqr(victim)>9 || !player.hasLineOfSight(victim) || !clear(player)) return InteractionResult.FAIL;
        release(100);
        playSound(SoundEvents.FISHING_BOBBER_RETRIEVE,.65f,.74f);
        Wildlife.award(player,"shore_rescue");
        return InteractionResult.CONSUME;
    }
    private void drawIn(LivingEntity e) {
        var pull=position().subtract(e.position());
        if (pull.lengthSqr()>1) pull=pull.normalize();
        e.setDeltaMovement(e.getDeltaMovement().scale(.53).add(pull.scale(.067)));
        if (e instanceof Player) e.hurtMarked=true;
        if (elapsed%10==0) {
            FieldEffects.ambush(e,this,new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,14,1,false,false,true));
            if (elapsed>=40) e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS,25,0,false,false,true),this);
        }
        if (elapsed>0 && elapsed%20==0) e.hurt(damageSources().mobAttack(this),2);
    }
    private void ambush(ServerLevel w) {
        if (rest>0) { rest--;return; }
        if (victim==null && --search<=0) {
            search=6;
            for(var e:w.getEntitiesOfClass(LivingEntity.class,getBoundingBox(),this::touching)) {
                if (victim==null || e instanceof Player) victim=e;
                if (victim instanceof Player) break;
            }
            if (victim==null) return;
            entityData.set(PREY,victim.getId());
            if (victim instanceof SkyReaper bug) bug.trap(this);
        }
        if (victim==null) return;
        if (!touching(victim) || elapsed>=100) { release(70);return; }
        if (insect!=null && !touching(insect)) insect=null;
        if (elapsed%8==0 && insect==null && !(victim instanceof SkyReaper)) {
            for(var bug:w.getEntitiesOfClass(SkyReaper.class,getBoundingBox(),this::touching)) {
                insect=bug;
                bug.trap(this);
                break;
            }
        }
        drawIn(victim);
        if (victim==null) return;
        if (insect!=null) drawIn(insect);
        if (victim!=null) elapsed++;
    }
    @Override public void travel(Vec3 input) {
        if (!(level() instanceof ServerLevel w) || !isEffectiveAi()) return;
        if (!isInWater()) {
            if (holding()) release(70);
            setNoGravity(false);
            super.travel(input);
            return;
        }
        setNoGravity(true);
        setDeltaMovement(Vec3.ZERO);
        if (holding() || tickCount<2 || (tickCount+getId())%20==0) armed=shallow(w,blockPosition());
        if (!armed) {
            if (holding()) release(25);
            return;
        }
        ambush(w);
    }
}
