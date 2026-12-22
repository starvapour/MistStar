package cn.miststar;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Seasonal rock rubbing on loaded, level ground. The contact face is on the local +X side. */
final class StonehideMolt extends Goal {
    static final String ITEM="stonehide_molt";
    static final int RUB=100,REGROW=160;
    private static final long YEAR=8L*24000;
    private final Wildlife.Stonehide mob;
    private long last=Long.MIN_VALUE,check;
    private int age,approach,heal;
    private BlockPos rock;
    private Direction normal;
    private Vec3 stand;
    private long cycle;

    StonehideMolt(Wildlife.Stonehide mob) {
        this.mob=mob;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.JUMP));
    }
    static boolean season(long time) { return Math.floorMod(time,YEAR)<48000L; }
    boolean ready(long day) {
        return season(day) && Math.floorDiv(day,YEAR)>last && heal==0 && mob.isAlive() && !mob.isNoAi()
                && !mob.isBaby() && !mob.isSaddled() && !mob.isPassenger() && !mob.isVehicle() && !mob.isLeashed()
                && !mob.isInLove() && mob.onGround() && !mob.isOnFire() && !mob.isInWaterOrBubble() && !mob.isInLava()
                && mob.hurtTime==0 && mob.getTarget()==null && Math.abs(mob.getScale()-1)<.001;
    }
    private boolean stone(BlockPos p) {
        var w=mob.level();
        if (!w.hasChunkAt(p)) return false;
        var block=w.getBlockState(p);
        return (block.is(BlockTags.BASE_STONE_OVERWORLD) || block.is(Blocks.COBBLESTONE))
                && block.isCollisionShapeFullBlock(w,p) && block.getFluidState().isEmpty();
    }
    private boolean clear(AABB box) {
        var w=mob.level();
        if (!w.getWorldBorder().isWithinBounds(box)) return false;
        if (!w.hasChunksAt(BlockPos.containing(box.minX-1,box.minY,box.minZ-1),
                BlockPos.containing(box.maxX+1,box.maxY,box.maxZ+1))) return false;
        return w.noCollision(mob,box) && !w.containsAnyLiquid(box);
    }
    boolean plan(long day) {
        if (!ready(day)) return false;
        var p=mob.blockPosition();
        if (Math.abs(mob.getY()-p.getY())>.015) return false;
        for(int r=1;r<=4;r++) for(var side:Direction.Plane.HORIZONTAL) {
            var candidate=p.relative(side,r);
            if (!stone(candidate)) continue;
            int x=side.getStepX(),z=side.getStepZ();
            var feet=Vec3.atBottomCenterOf(candidate).add(-1.125*x,0,-1.125*z);
            Vec3 delta=feet.subtract(mob.position());
            if (delta.horizontalDistanceSqr()>16) continue;
            var body=mob.getBoundingBox();
            var corridor=body.expandTowards(delta);
            if (!clear(corridor)) continue;
            var coat=body.move(delta).inflate(x==0?.88:.012,.0,z==0?.88:.012).expandTowards(0,.14,0);
            if (!clear(coat)) continue;
            boolean grounded=true;
            for(int i=1;i<=r;i++) {
                var floor=candidate.relative(side.getOpposite(),i).below();
                if (!mob.level().getBlockState(floor).isFaceSturdy(mob.level(),floor,Direction.UP)) {
                    grounded=false;
                    break;
                }
            }
            if (!grounded) continue;
            rock=candidate;
            normal=side;
            stand=feet;
            cycle=Math.floorDiv(day,YEAR);
            return true;
        }
        return false;
    }
    @Override public boolean canUse() {
        if (!(mob.level() instanceof ServerLevel level) || level.getGameTime()<check) return false;
        check=level.getGameTime()+80+mob.getRandom().nextInt(41);
        return PlanetEcology.nativeWorld(level) && plan(level.getDayTime());
    }
    @Override public void start() {
        mob.getNavigation().stop();
        age=approach=0;
    }
    @Override public boolean requiresUpdateEveryTick() { return true; }
    private boolean valid(long day) {
        return rock!=null && ready(day) && cycle==Math.floorDiv(day,YEAR) && stone(rock)
                && Math.abs(mob.getY()-stand.y)<.02 && approach<65;
    }
    @Override public boolean canContinueToUse() { return valid(mob.level().getDayTime()); }
    @Override public void tick() { progress(mob.level().getDayTime()); }
    void progress(long day) {
        if (!valid(day)) { stop();return; }
        var delta=stand.subtract(mob.position()).multiply(1,0,1);
        if (delta.horizontalDistanceSqr()>.000001) {
            if (age!=0) { stop();return; }
            var step=delta.length()>.085?delta.normalize().scale(.085):delta;
            if (!clear(mob.getBoundingBox().expandTowards(step))) { stop();return; }
            approach++;
            // Turn broadside before the overhanging tusks could reach the stone.
            float yaw=delta.length()<1.16?normal.toYRot()+90:(float)Math.toDegrees(Math.atan2(-step.x,step.z));
            mob.setYBodyRot(yaw);
            mob.setYRot(yaw);
            mob.setYHeadRot(yaw);
            mob.move(MoverType.SELF,step.add(0,-.02,0));
            return;
        }
        var body=mob.getBoundingBox().inflate(normal.getStepX()==0?.88:.012,.0,normal.getStepZ()==0?.88:.012);
        if (!clear(body.expandTowards(0,.14,0))) { stop();return; }
        float yaw=normal.toYRot()+90;
        mob.setYRot(yaw);
        mob.setYHeadRot(yaw);
        mob.setYBodyRot(yaw);
        if (++age<RUB) {
            if (age==1 || age%4==0) mob.moltPose(age);
            return;
        }
        last=cycle;
        heal=REGROW;
        mob.moltPose(-heal);
        mob.spawnAtLocation(Wildlife.get(ITEM));
        stop();
    }
    @Override public void stop() {
        rock=null;
        if (heal==0) mob.moltPose(0);
        age=approach=0;
    }
    void recover() {
        if (age>0 && mob.isNoAi()) stop();
        if (heal>0 && --heal%8==0) mob.moltPose(-heal);
    }
    void save(CompoundTag tag) {
        if (last!=Long.MIN_VALUE) tag.putLong("StonehideLastMolt",last);
        if (heal>0) tag.putInt("StonehideRegrowing",heal);
    }
    void load(CompoundTag tag) {
        last=tag.contains("StonehideLastMolt")?tag.getLong("StonehideLastMolt"):Long.MIN_VALUE;
        heal=Math.clamp(tag.getInt("StonehideRegrowing"),0,REGROW);
        rock=null;
        age=approach=0;
        mob.moltPose(-heal);
    }
}
