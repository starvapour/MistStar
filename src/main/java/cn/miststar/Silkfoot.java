package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.core.particles.*;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;

final class Silkfoot extends PathfinderMob {
    static final String ID="silkfoot", BEADS="silkfoot_bead_strand";
    private static final ResourceLocation CAVERNS=ResourceLocation.parse("miststar:deep_caverns");
    private static final EntityDataAccessor<Byte> LENGTH=SynchedEntityData.defineId(Silkfoot.class,EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Direction> FOOT=SynchedEntityData.defineId(Silkfoot.class,EntityDataSerializers.DIRECTION);
    private int cycle,fright,walk,listen;
    private Vec3 heading=Vec3.ZERO;
    Silkfoot(EntityType<? extends Silkfoot> type,Level level) { super(type,level); }

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(LENGTH,(byte)0);
        b.define(FOOT,Direction.DOWN);
    }
    Direction attached() { return entityData.get(FOOT); }
    float strand() { return Math.abs(entityData.get(LENGTH))/20f; }
    boolean reeling() { return entityData.get(LENGTH)<0; }
    @Override public int getMaxSpawnClusterSize() { return 1; }
    @Override public float getPickRadius() { return .09f; }
    @Override public boolean isPushable() { return false; }
    private static boolean mount(LevelReader world,BlockPos p,Direction dir) {
        var at=p.relative(dir);
        return world.hasChunkAt(at) && world.getBlockState(at).isFaceSturdy(world,at,dir.getOpposite());
    }
    static boolean support(LevelReader w,BlockPos p) {
        if (!w.getFluidState(p).isEmpty() || !w.getBlockState(p).getCollisionShape(w,p).isEmpty()) return false;
        for (var dir:Direction.values()) if (mount(w,p,dir)) return true;
        return false;
    }
    static boolean habitat(EntityType<Silkfoot> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource random) {
        if (!w.isEmptyBlock(p) || !w.isEmptyBlock(p.below()) || !mount(w,p,Direction.UP)) return false;
        var roof=w.getBlockState(p.above());
        if (!roof.is(BlockTags.BASE_STONE_OVERWORLD) && !roof.is(Blocks.DRIPSTONE_BLOCK)
                && !roof.is(Blocks.TUFF) && !roof.is(Blocks.STONE_BRICKS) && !roof.is(Blocks.BASALT)
                && !roof.is(Blocks.BLACKSTONE) && !roof.is(Blocks.SMOOTH_BASALT)) return false;
        if (w.canSeeSky(p)) return false;
        if (w.getBiome(p).is(CAVERNS)) return true;
        if (!LocalWeather.nuclearRegion(w.getBiome(p))) return false;
        if (DayNightEcology.night(w.getLevel())) return true;
        if (p.getY()<w.getSeaLevel()-5 || roof.is(Blocks.DRIPSTONE_BLOCK)) return true;
        for (var b:BlockPos.withinManhattan(p,2,2,2))
            if (w.hasChunkAt(b) && w.isWaterAt(b)) return true;
        return false;
    }
    @Override public boolean checkSpawnRules(LevelAccessor w,MobSpawnType reason) {
        if (reason==MobSpawnType.NATURAL && w instanceof ServerLevel level
                && level.getEntitiesOfClass(Silkfoot.class,getBoundingBox().inflate(12),e->e!=this && e.isAlive()).size()>=2)
            return false;
        return super.checkSpawnRules(w,reason);
    }
    @Override public SpawnGroupData finalizeSpawn(ServerLevelAccessor w,DifficultyInstance difficulty,MobSpawnType reason,SpawnGroupData group) {
        var result=super.finalizeSpawn(w,difficulty,reason,group);
        anchor(blockPosition());
        return result;
    }
    private void anchor(BlockPos p) {
        anchor(level(),p);
    }
    void anchor(LevelReader world, BlockPos p) {
        var face=Direction.DOWN;
        if (mount(world,p,Direction.UP)) face=Direction.UP;
        else for (var side:Direction.Plane.HORIZONTAL) if (mount(world,p,side)) { face=side; break; }
        entityData.set(FOOT,face);
        boolean supported=mount(world,p,face);
        setNoGravity(supported);
        if (!supported) return;
        if (face==Direction.UP) setPos(getX(),p.getY()+1.0-getBbHeight(),getZ());
        else if (face==Direction.DOWN) setPos(getX(),p.getY(),getZ());
        else if (face.getAxis()==Direction.Axis.X) setPos(p.getX()+.5+face.getStepX()*(.5-getBbWidth()/2),getY(),getZ());
        else if (face.getAxis()==Direction.Axis.Z) setPos(getX(),getY(),p.getZ()+.5+face.getStepZ()*(.5-getBbWidth()/2));
    }
    private void abandon(Vec3 danger) {
        if (strand()>.1 && level() instanceof ServerLevel w)
            w.sendParticles(ParticleTypes.DRIPPING_HONEY,getX(),getY()+.02,getZ(),3,.025,0,.025,.002);
        entityData.set(LENGTH,(byte)0);
        cycle=0;
        fright=84;
        heading=position().subtract(danger).multiply(1,0,1).normalize();
        if (heading.horizontalDistanceSqr()<.01) heading=Vec3.directionFromRotation(0,random.nextFloat()*360);
    }
    @Override public boolean hurt(DamageSource source,float amount) {
        if (!super.hurt(source,amount)) return false;
        if (!level().isClientSide && isAlive()) abandon(source.getEntity()!=null?source.getEntity().position():position());
        return true;
    }
    private boolean threat(LivingEntity e) {
        if (e==this || e instanceof Silkfoot || !e.isAlive() || e.isSpectator() || e.isShiftKeyDown()) return false;
        if (e instanceof Player player)
            return !player.isCreative() && distanceToSqr(player)<10 && (player.isSprinting() || player.walkAnimation.speed()>.07f || player.getDeltaMovement().horizontalDistanceSqr()>.001);
        return e.getBbWidth()>=.2 && e.getBbWidth()<=.85 && distanceToSqr(e)<8;
    }
    private void feed() {
        // A single mouth part handles both feeding and withdrawal. Only transmit changed lengths.
        cycle=(cycle+1)%310;
        int length=cycle<60?cycle/3:cycle<180?20:cycle<260?(260-cycle+3)/4:0;
        // Negative lengths sync the retraction phase without a second packet.
        entityData.set(LENGTH,(byte)(cycle>=180?-length:length));
        if (cycle==260) heal(.5f);
    }
    @Override public void travel(Vec3 input) {
        if (!isEffectiveAi()) return;
        var p=blockPosition();
        if (isInWater() || isPassenger()) {
            setNoGravity(false);
            entityData.set(LENGTH,(byte)0);
            cycle=0;
            super.travel(input);
            return;
        }
        if (!isNoGravity() || !mount(level(),p,attached()) || (attached()!=Direction.UP && tickCount%8==0))
            anchor(p);
        if (fright>0) fright--;
        // 沿附着面接近猎物，悬挂时用垂丝触及正下方的目标
        if (fright==0 && isNoGravity() && getTarget() instanceof Player player && MiststarAggro.eligible(this,player)) {
            var delta=player.position().subtract(position()).multiply(1,0,1);
            boolean hanging=attached()==Direction.UP;
            if (hanging) feed();
            var step=delta.normalize().scale(Math.min(.075,delta.length()));
            if (attached().getAxis().isHorizontal()) step=new Vec3(0,.046,0);
            var next=BlockPos.containing(position().add(step));
            if (level().hasChunkAt(next) && mount(level(),next,attached())) {
                move(MoverType.SELF,step);
                if (step.horizontalDistanceSqr()>.00001) setYRot((float)Math.toDegrees(Math.atan2(-step.x,step.z)));
            }
            setDeltaMovement(Vec3.ZERO);
            if (tickCount%20==0 && getBoundingBox().inflate(.48).expandTowards(0,hanging?-strand()*2:0,0)
                    .intersects(player.getBoundingBox()) && hasLineOfSight(player))
                player.hurt(damageSources().mobAttack(this),CombatTiers.damage(this));
            return;
        }
        if (fright==0 && --listen<=0) {
            listen=12+random.nextInt(6);
            for (var e:level().getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(3.2),this::threat)) {
                abandon(e.position());
                break;
            }
        }
        if (attached()==Direction.UP && isNoGravity() && fright==0) {
            feed();
            setDeltaMovement(Vec3.ZERO);
            return;
        }
        cycle=0;
        entityData.set(LENGTH,(byte)0);
        if (!isNoGravity()) { super.travel(input); return; }
        if (fright==0 && (--walk<=0 || horizontalCollision)) {
            heading=Vec3.directionFromRotation(0,random.nextFloat()*360);
            walk=45+random.nextInt(35);
        }
        var step=heading.scale(fright>0?.068:.018);
        if (attached().getAxis().isHorizontal()) step=new Vec3(0,.046,0);
        var next=BlockPos.containing(position().add(step));
        if (!level().hasChunkAt(next) || !mount(level(),next,attached())) {
            heading=heading.scale(-1);
            step=Vec3.ZERO;
        }
        setDeltaMovement(step);
        var before=position();
        move(MoverType.SELF,step);
        if (horizontalCollision && position().distanceToSqr(before)<.000001) {
            anchor(blockPosition());
            if (fright>0) heading=heading.scale(-1);
        }
        if (step.horizontalDistanceSqr()>.00001) setYRot((float)Math.toDegrees(Math.atan2(-step.x,step.z)));
    }
}
