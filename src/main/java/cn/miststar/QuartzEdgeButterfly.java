package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.registries.DeferredHolder;

/** Tianyuan, chapters 330–331. Accessed via the Cocoon fishing pool. */
final class QuartzEdgeButterfly extends FlyingMob implements HarvestAnimal.Target {
    @Override public int harvestRemaining(Vec3 hit) { return rest; }

    static final String ID="quartz_edge_butterfly",DROP=ID+"_observation",EGG=ID+"_egg_observation";
    static final float WIDTH=.5625f,HEIGHT=.4375f,LIFT=.1875f,SPAN=.41f;
    static DeferredHolder<EntityType<?>, EntityType<QuartzEdgeButterfly>> TYPE;
    private static final EntityDataAccessor<Boolean> LAYING=SynchedEntityData.defineId(QuartzEdgeButterfly.class,EntityDataSerializers.BOOLEAN);
    private static final DustParticleOptions ACID=new DustParticleOptions(new org.joml.Vector3f(.72f,.92f,.24f),.49f);
    private int shell,rest,defence,draw,digest;
    private Vec3 course=Vec3.ZERO;
    private BlockPos vein;
    private int preview=-1;
    static void register() {
        TYPE=Wildlife.animal(ID,QuartzEdgeButterfly::new,WIDTH,HEIGHT,()->Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH,7).add(Attributes.ARMOR,3));
        Wildlife.item(DROP,()->new Item(new Item.Properties()));
        Wildlife.item(EGG,()->new Item(new Item.Properties()));
    }
    QuartzEdgeButterfly(EntityType<? extends QuartzEdgeButterfly> type,Level w) {
        super(type,w);
        setNoGravity(true);
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(LAYING,false);
    }
    boolean laying() { return entityData.get(LAYING); }
    int preview() { return preview; }
    void preview(int form) {
        if (isAddedToLevel()) return;
        preview=form;
        entityData.set(LAYING,form==1);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("QuartzShell",shell);
        tag.putInt("QuartzRecovery",rest);
        tag.putInt("MineralMeal",digest);
        tag.putInt("AcidDelay",defence);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        shell=Math.clamp(tag.getInt("QuartzShell"),0,60);
        rest=Math.clamp(tag.getInt("QuartzRecovery"),0,HarvestAnimal.CRYSTAL_EGG.max);
        digest=Math.clamp(tag.getInt("MineralMeal"),0,240);
        defence=Math.clamp(tag.getInt("AcidDelay"),0,40);
        entityData.set(LAYING,shell>0);
    }
    static boolean habitat(EntityType<QuartzEdgeButterfly> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource rng) {
        if (reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION || !w.hasChunkAt(p)) return false;
        var box=type.getSpawnAABB(p.getX()+.5,p.getY(),p.getZ()+.5);
        return !w.isOutsideBuildHeight(p) && w.noCollision(box) && !w.containsAnyLiquid(box);
    }
    @Override public boolean checkSpawnRules(LevelAccessor level,MobSpawnType reason) {
        return level instanceof ServerLevelAccessor w && habitat(TYPE.get(),w,reason,blockPosition(),random);
    }
    static boolean mineral(LevelReader w,BlockPos p) {
        if (!w.hasChunkAt(p)) return false;
        var b=w.getBlockState(p);
        return (b.is(Blocks.AMETHYST_BLOCK) || b.is(Blocks.QUARTZ_BLOCK) || b.is(Blocks.BUDDING_AMETHYST))
                && b.isFaceSturdy(w,p,Direction.UP) && w.getFluidState(p.above()).isEmpty()
                && w.getBlockState(p.above()).getCollisionShape(w,p.above()).isEmpty();
    }
    private boolean open(Vec3 start,Vec3 end) {
        return level().hasChunksAt(BlockPos.containing(Math.min(start.x,end.x),Math.min(start.y,end.y),Math.min(start.z,end.z)),
                BlockPos.containing(Math.max(start.x,end.x),Math.max(start.y,end.y),Math.max(start.z,end.z)))
                && level().clip(new ClipContext(start,end,ClipContext.Block.COLLIDER,ClipContext.Fluid.ANY,this)).getType()==HitResult.Type.MISS;
    }
    BlockPos seek() {
        for (var p:BlockPos.withinManhattan(blockPosition(),4,2,4))
            if (mineral(level(),p) && open(position(),p.above().getCenter())) return p.immutable();
        return null;
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if (!stack.is(Items.QUARTZ)) return super.mobInteract(player,hand);
        if (rest>0) HarvestAnimal.waiting(player,rest,"message.miststar.harvest.animal.quartz");
        if (shell>0 || rest>0 || defence>0 || isInWater() || !isAlive()) return InteractionResult.FAIL;
        if (level() instanceof ServerLevel w) {
            stack.consume(1,player);
            shell=60;
            rest=HarvestAnimal.CRYSTAL_EGG.duration(random);
            entityData.set(LAYING,true);
            vein=null;
            setDeltaMovement(Vec3.ZERO);
            heal(2);
            acid(w,getBoundingBox().getCenter());
            Wildlife.award(player,"quartz_supper");
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }
    private void acid(ServerLevel w,Vec3 p) {
        w.sendParticles(ACID,p.x,p.y,p.z,3,.04,.03,.04,.01);
        playSound(SoundEvents.FIRE_EXTINGUISH,.14f,1.7f);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (isAlive() && level() instanceof ServerLevel w && defence==0 && !isInWater()
                && source.getEntity() instanceof LivingEntity attacker && !(attacker instanceof QuartzEdgeButterfly)
                && attacker.isAlive() && attacker.level()==w && !attacker.isSpectator() && !isAlliedTo(attacker)
                && !(attacker instanceof Player p && (p.isCreative() || w.getDifficulty()==Difficulty.PEACEFUL))) {
            var here=getBoundingBox().getCenter();
            var target=attacker.getBoundingBox().getCenter();
            if (here.distanceToSqr(target)<=6.25 && open(here,target)) {
                defence=40;
                boolean edge=!laying() && attacker.getBoundingBox().intersects(getBoundingBox().inflate(.07));
                if (!edge) {
                    for(int i=1;i<6;i++) {
                        var p=here.lerp(target,i/6.);
                        w.sendParticles(ACID,p.x,p.y,p.z,1,.015,.015,.015,.01);
                    }
                    acid(w,target);
                } else playSound(SoundEvents.BEE_STING,.32f,1.88f);
                attacker.hurt(damageSources().mobAttack(this),edge?5:2);
            }
        }
        return true;
    }
    private boolean fly(Vec3 delta) {
        var test=getBoundingBox().expandTowards(delta);
        if (!level().hasChunksAt(BlockPos.containing(test.minX,test.minY,test.minZ),BlockPos.containing(test.maxX,test.maxY,test.maxZ))
                || level().containsAnyLiquid(test) || !level().noCollision(this,test)) {
            setDeltaMovement(Vec3.ZERO);
            return false;
        }
        setDeltaMovement(delta);
        if (delta.horizontalDistanceSqr()>1.e-6) setYRot((float)Math.toDegrees(Math.atan2(-delta.x,delta.z)));
        yBodyRot=yHeadRot=getYRot();
        move(MoverType.SELF,delta);
        return true;
    }
    private boolean feed(ServerLevel w) {
        if (digest>0) return false;
        if (vein!=null && (!mineral(w,vein) || vein.distToCenterSqr(position())>49)) vein=null;
        if (vein==null && (tickCount+getId())%64==0) vein=seek();
        if (vein==null) return false;
        Vec3 spot=Vec3.atBottomCenterOf(vein.above()).add(0,.05,0);
        Vec3 d=spot.subtract(position());
        if (d.lengthSqr()<.02) {
            setDeltaMovement(Vec3.ZERO);
            acid(w,spot);
            heal(1);
            digest=240;
            vein=null;
            return true;
        }
        if (fly(d.normalize().scale(.092))) return true;
        vein=null;
        return false;
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi() || !(level() instanceof ServerLevel w) || !isAlive()) return;
        if (defence>0) defence--;
        if (digest>0) digest--;
        if (rest>0) rest--;
        if (isInWater()) {
            setDeltaMovement(0,.06,0);
            move(MoverType.SELF,getDeltaMovement());
            return;
        }
        if (shell>0) {
            setDeltaMovement(Vec3.ZERO);
            if (--shell==0) {
                entityData.set(LAYING,false);
                spawnAtLocation(new ItemStack(Wildlife.get(EGG)));
            }
            return;
        }
        if ((tickCount+getId())%40==0) playSound(SoundEvents.BEE_LOOP,.11f,1.94f);
        if (feed(w)) return;
        if (--draw<=0 || course.lengthSqr()<.001) {
            double a=random.nextDouble()*Math.PI*2;
            course=new Vec3(Math.sin(a),0,Math.cos(a));
            draw=28+random.nextInt(25);
        }
        int floor=0;
        while (floor<5 && w.getBlockState(blockPosition().below(floor+1)).getCollisionShape(w,blockPosition().below(floor+1)).isEmpty()) floor++;
        course=course.yRot(draw>12?.053f:.005f);
        Vec3 d=course.scale(draw>12?.082:.174).add(0,(1.6-floor)*.022+.013*Math.sin((tickCount+getId())*.4),0);
        if (!fly(d)) {
            course=course.reverse();
            draw=14;
            fly(course.scale(.06));
        }
    }
}
