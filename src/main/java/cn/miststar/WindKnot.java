package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

final class WindKnot extends PathfinderMob {
    private int growth;
    private int recoil;
    private Vec3 drift=Vec3.ZERO;
    static final float RADIUS=.55f;
    private final Quaternionf roll=new Quaternionf(),previous=new Quaternionf();
    private float travelled;
    private int nextTap,taps;

    WindKnot(EntityType<? extends WindKnot> type,Level world) { super(type,world); }

    @Override protected MovementEmission getMovementEmission() { return MovementEmission.EVENTS; }

    // 以世界坐标的实际位移决定转轴，改变方向时保留已经转过的姿态
    static void advance(Quaternionf orientation,double dx,double dz) {
        double distance=Math.hypot(dx,dz);
        if (distance<.0001 || distance>.8) return;
        double half=distance/(2*RADIUS);
        double factor=Math.sin(half)/distance;
        orientation.premul((float)(dz*factor),0,(float)(-dx*factor),(float)Math.cos(half)).normalize();
    }

    Quaternionf rotation(float partial) { return new Quaternionf(previous).slerp(roll,partial); }

    @Override public void tick() {
        super.tick();
        double dx=getX()-xo,dz=getZ()-zo;
        if (level().isClientSide) {
            previous.set(roll);
            if (!isPassenger() && !isInWaterOrBubble() && !isInLava()) advance(roll,dx,dz);
        } else rollSound((float)Math.hypot(dx,dz));
    }

    // 外缘平片逐次着地，隔几次响起较轻的穿管哨音
    void rollSound(float distance) {
        if (distance<.005f || distance>.8f || !onGround() || isInWaterOrBubble()
                || isInLava() || isPassenger() || !isAlive()) return;
        travelled+=distance;
        if (travelled<1.12f || tickCount<nextTap) return;
        travelled%=1.12f;
        nextTap=tickCount+7;
        float phase=(float)Math.sin(getId()*1.91+tickCount*.37);
        if (++taps%4==0 && level().canSeeSky(blockPosition()))
            playSound(SoundEvents.NOTE_BLOCK_FLUTE.value(),.10f,.78f+.13f*phase);
        else playSound(SoundEvents.BAMBOO_HIT,.06f+Math.min(.09f,distance*.55f),1.28f+.12f*phase);
    }

    static boolean habitat(EntityType<WindKnot> type,ServerLevelAccessor world,MobSpawnType reason,BlockPos pos,RandomSource random) {
        var ground=world.getBlockState(pos.below());
        if (!world.getFluidState(pos).isEmpty() || !world.getFluidState(pos.above()).isEmpty()) return false;
        if (ground.is(BlockTags.SAND) || ground.is(BlockTags.DIRT)) return true;
        // 焦原的露天火山岩可以落群，修复、分裂仍须从土沙汲取矿物
        return reason!=MobSpawnType.BREEDING && (ground.is(Blocks.BASALT) || ground.is(Blocks.SMOOTH_BASALT)
                || ground.is(Blocks.BLACKSTONE) || ground.is(Blocks.STONE)) && world.getBiome(pos).is(PlanetEcology.NUCLEAR_WASTELAND)
                && world.getHeight(Heightmap.Types.MOTION_BLOCKING,pos.getX(),pos.getZ())<=pos.getY();
    }

    @Override public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("MineralGrowth",growth);
    }

    @Override public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        growth=tag.getInt("MineralGrowth");
    }

    private void retreat(Entity source) {
        recoil=16;
        var away=position().subtract(source.position()).multiply(1,0,1).normalize();
        drift=away.lengthSqr()>0?away.scale(.16):new Vec3(.16,0,0);
    }

    @Override public boolean hurt(DamageSource hit,float amount) {
        if (!super.hurt(hit,amount)) return false;
        if (isAlive() && hit.getEntity()!=null) retreat(hit.getEntity());
        return true;
    }

    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (isInWaterOrBubble()) {
            getJumpControl().jump();
            return;
        }
        if (!onGround() || isPassenger() || isInLava()) return;
        if (recoil>0) recoil--;
        else if (tickCount%10==0) {
            for (var neighbor:level().getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(.6),
                    e->!(e instanceof WindKnot) && !e.isSpectator() && e.isAlive())) {
                retreat(neighbor);
                break;
            }
        }
        if (recoil==0 && (tickCount%12==0 || drift.horizontalDistanceSqr()<.0001)) {
            if (!level().canSeeSky(blockPosition())) {
                drift=Vec3.ZERO;
                return;
            }
            double time=(level().getGameTime()%144000)*Math.PI/72000;
            double wind=time*31+Math.sin(time*53)*.7+.16*Math.sin(time*71+getId());
            double speed=.092+.027*Math.sin(time*193+getId()*.51);
            drift=new Vec3(Math.cos(wind)*speed,0,Math.sin(wind)*speed);
        }
        var ahead=BlockPos.containing(position().add(drift.scale(8)));
        if (horizontalCollision || !level().hasChunkAt(ahead) || !level().getFluidState(ahead).isEmpty()) {
            drift=drift.yRot((getId()&1)==0?2.05f:-2.05f);
            recoil=32;
            setDeltaMovement(0,getDeltaMovement().y,0);
        } else {
            setDeltaMovement(drift.x,getDeltaMovement().y,drift.z);
            setYRot((float)Math.toDegrees(Math.atan2(-drift.x,drift.z)));
            yHeadRot=yBodyRot=getYRot();
        }
        if (tickCount%20!=0) return;
        var pos=blockPosition();
        if (!level().canSeeSky(pos)) return;
        var world=(net.minecraft.server.level.ServerLevel)level();
        if (!habitat(Wildlife.KNOT.get(),world,MobSpawnType.BREEDING,pos,random)) return;
        if (getHealth()<getMaxHealth()) {
            if (tickCount%200==0) heal(1);
            return;
        }
        growth=Math.min(1200,growth+1);
        if (growth==1200 && divide(world,pos)) growth=0;
    }

    boolean divide(net.minecraft.server.level.ServerLevel world,BlockPos pos) {
        if (world.getEntitiesOfClass(WindKnot.class,getBoundingBox().inflate(12)).size()>=5) return false;
        var type=Wildlife.KNOT.get();
        for (var direction:net.minecraft.core.Direction.Plane.HORIZONTAL) {
            var spot=pos.relative(direction,2);
            if (!habitat(type,world,MobSpawnType.BREEDING,spot,random)
                    || !world.noCollision(type.getSpawnAABB(spot.getX()+.5,spot.getY(),spot.getZ()+.5))) continue;
            var child=type.spawn(world,spot,MobSpawnType.BREEDING);
            if (child!=null && child.isAddedToLevel()) {
                setHealth(getMaxHealth()/2);
                child.setHealth(child.getMaxHealth()/2);
                return true;
            }
        }
        return false;
    }
}
