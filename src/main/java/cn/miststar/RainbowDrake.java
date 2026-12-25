package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.util.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;

final class RainbowDrake extends PathfinderMob implements Specimen.Animated {
    static final String ID="iridescent_armored_drake", STONE=ID+"_memory_stone";
    static final float WIDTH=2.75f,HEIGHT=2.925f;
    private static final ResourceLocation DESERT=ResourceLocation.parse("miststar:qiumo_desert");
    private static final EntityDataAccessor<Boolean> SHINE=SynchedEntityData.defineId(RainbowDrake.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> BROWSE=SynchedEntityData.defineId(RainbowDrake.class,EntityDataSerializers.BOOLEAN);
    private int grazing;
    private float lower,oldLower;
    private boolean studio;
    RainbowDrake(EntityType<? extends RainbowDrake> type,Level w) { super(type,w); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(SHINE,false);
        b.define(BROWSE,false);
    }
    void preview(int form) {
        studio=true;
        lower=oldLower=form==2?1:0;
        entityData.set(SHINE,form!=1);
    }
    @Override public void previewTick(int tick) {
        studio=true;
        entityData.set(SHINE,true);
        oldLower=lower;lower=Specimen.approach(lower,(tick/76)%2==1?1:0,.1f);
    }
    boolean shine() { return entityData.get(SHINE); }
    float graze(float partial) { return Mth.lerp(partial,oldLower,lower); }
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(3.5,.12,3.5); }
    @Override public int getMaxSpawnClusterSize() { return 4; }
    @Override protected void registerGoals() {
        goalSelector.addGoal(0,new FloatGoal(this));
        goalSelector.addGoal(1,new PanicGoal(this,1.18));
        goalSelector.addGoal(3,new WaterAvoidingRandomStrollGoal(this,.72,80) {
            @Override public boolean canUse() { return grazing==0 && super.canUse(); }
            @Override public boolean canContinueToUse() { return grazing==0 && super.canContinueToUse(); }
        });
    }
    @Override public void move(MoverType type,Vec3 movement) {
        if (level() instanceof ServerLevel w && onGround() && !isInWater()
                && type==MoverType.SELF && movement.horizontalDistanceSqr()>1e-6) {
            var next=position().add(movement.x,0,movement.z);
            if (!longClear(w,next,yBodyRot,this) && (w.noCollision(this,getBoundingBox().move(movement.x,0,movement.z))
                    || !longClear(w,next.add(0,1,0),yBodyRot,this))) {
                getNavigation().stop();
                movement=new Vec3(0,movement.y,0);
            }
        }
        super.move(type,movement);
    }
    static boolean longClear(LevelReader w,Vec3 base,float yaw) {
        return longClear(w,base,yaw,null);
    }
    private static boolean longClear(LevelReader w,Vec3 base,float yaw,Entity self) {
        // Additional space for the head, shoulders and articulated tail beyond the central body box.
        var f=Vec3.directionFromRotation(0,yaw);
        for (int i=-2;i<=4;i++) {
            double half=i== -2?1.06:1.31;
            var mid=base.add(f.scale(-i));
            var box=new AABB(mid.x-half,mid.y+(i>=-1 && i<=1?0:.10),mid.z-half,
                    mid.x+half,mid.y+HEIGHT,mid.z+half);
            var min=BlockPos.containing(box.minX,box.minY,box.minZ);
            var max=BlockPos.containing(box.maxX,box.maxY,box.maxZ);
            if (!w.hasChunksAt(min,max) || !w.getWorldBorder().isWithinBounds(min) || !w.getWorldBorder().isWithinBounds(max)
                    || w.isOutsideBuildHeight(max) || !w.noCollision(self,box) || w.containsAnyLiquid(box)) return false;
        }
        return true;
    }
    static boolean habitat(EntityType<RainbowDrake> type,ServerLevelAccessor w,MobSpawnType reason,BlockPos p,RandomSource r) {
        if (!w.hasChunkAt(p) || !w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)) return false;
        var pos=Vec3.atBottomCenterOf(p);
        if (!w.noCollision(type.getDimensions().makeBoundingBox(pos))) return false;
        if (reason==MobSpawnType.NATURAL || reason==MobSpawnType.CHUNK_GENERATION) {
            var biome=w.getBiome(p);
            if (!(Habitat.grassland(biome) || biome.is(DESERT)) || !w.canSeeSky(p)
                    || w.getEntitiesOfClass(RainbowDrake.class,new AABB(p).inflate(36),Entity::isAlive).size()>=6) return false;
        }
        for (var d:Direction.Plane.HORIZONTAL) if (longClear(w,pos,d.toYRot())) return true;
        return false;
    }
    @Override public boolean checkSpawnObstruction(LevelReader w) {
        if (!super.checkSpawnObstruction(w)) return false;
        for (var d:Direction.Plane.HORIZONTAL) {
            float yaw=d.toYRot();
            if (longClear(w,position(),yaw,this)) {
                setYRot(yaw);setYBodyRot(yaw);setYHeadRot(yaw);
                return true;
            }
        }
        return false;
    }
    static boolean admin(ServerPlayer player,BlockPos p) {
        var w=player.serverLevel();
        var drake=Wildlife.RAINBOW_DRAKE.get().create(w);
        var pos=Vec3.atBottomCenterOf(p);
        var yaw=player.getDirection().getOpposite().toYRot();
        if (drake==null || !w.hasChunkAt(p) || !w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)
                || !longClear(w,pos,yaw)) return false;
        drake.moveTo(pos.x,pos.y,pos.z,yaw,0);
        drake.setYHeadRot(yaw);
        drake.setYBodyRot(yaw);drake.yBodyRotO=yaw;
        for (var q:BlockPos.betweenClosed(BlockPos.containing(drake.getBoundingBox().minX,p.getY(),drake.getBoundingBox().minZ),
                BlockPos.containing(drake.getBoundingBox().maxX,p.getY()+HEIGHT,drake.getBoundingBox().maxZ)))
            if (!w.mayInteract(player,q)) return false;
        return w.noCollision(drake) && w.addFreshEntity(drake);
    }
    static boolean daylight(ServerLevel w,BlockPos p) {
        return w.isDay() && openAbove(w,p) && w.canSeeSky(p) && w.getBrightness(LightLayer.SKY,p)>=13
                && !LocalWeather.obscured(w,p);
    }
    static boolean openAbove(ServerLevel w,BlockPos p) {
        // Light updates can trail a freshly placed roof by a tick
        int top=w.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ());
        if(top<=p.getY()+1) return true;
        var column=p.mutable();
        for(int y=p.getY()+1;y<top;y++) {
            column.setY(y);
            if(w.getBlockState(column).getLightBlock(w,column)>0) return false;
        }
        return true;
    }
    private void herd(ServerLevel w) {
        if (getLastHurtByMob()!=null || isInWater() || !onGround()) return;
        RainbowDrake lead=this;
        for (var other:w.getEntitiesOfClass(RainbowDrake.class,getBoundingBox().inflate(27,6,27),Entity::isAlive))
            if (other.getId()<lead.getId()) lead=other;
        if (lead!=this && distanceToSqr(lead)>100) {
            getNavigation().moveTo(lead,.82);
            return;
        }
        var ahead=position().add(Vec3.directionFromRotation(0,yBodyRot).scale(1.9));
        var p=BlockPos.containing(ahead);
        if (w.hasChunkAt(p) && (w.getBlockState(p).is(Shore.block("line_leaf_grass"))
                || w.getBlockState(p).is(Shore.block(TallGrass.ID))) && random.nextInt(3)==0) {
            grazing=50;
            getNavigation().stop();
            return;
        }
        if (lead==this && getNavigation().isDone() && random.nextInt(3)==0) {
            int x=getBlockX()+10,z=getBlockZ()+random.nextInt(9)-4;
            var q=new BlockPos(x,getBlockY(),z);
            if (w.hasChunkAt(q)) {
                var dest=w.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,q);
                if (longClear(w,Vec3.atBottomCenterOf(dest),-90)) getNavigation().moveTo(x+.5,dest.getY(),z+.5,.75);
            }
        }
    }
    @Override public void aiStep() {
        super.aiStep();
        if (!isAlive() || studio) return;
        if (level() instanceof ServerLevel w) {
            if ((tickCount+getId())%10==0) entityData.set(SHINE,daylight(w,blockPosition().above(2)));
            if (hurtTime>0 || isNoAi()) grazing=0;
            if (grazing>0) grazing--;
            else if (!isNoAi() && (tickCount+getId())%40==0) herd(w);
            entityData.set(BROWSE,grazing>0);
        }
        oldLower=lower;
        lower=Mth.clamp(lower+(entityData.get(BROWSE)?.075f:-.09f),0,1);
    }
}
