package cn.miststar;

import net.minecraft.core.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.phys.AABB;

final class LandmarkLife {
    private LandmarkLife() {}

    // 只在首次生成时写入区块实体列表，读档、交易或动物死亡不补刷
    static void populate(LandmarkFeature.Plot plot,long seed) {
        var level=plot.w.getLevel();
        switch (plot.site) {
            case LODGE -> {
                resident(plot,NpcRole.QIYUE_SENTINEL,1,1,0,3,1,5);
                var kit=Wildlife.SNOW_RABBIT.get().create(level);
                kit.kit(24000);
                place(plot,kit,plot.at(3,1,-4),false);
                place(plot,Wildlife.PUFF.get().create(level),plot.at(2,1,-3),false);
            }
            case HIGHLAND -> {
                resident(plot,NpcRole.XINYU_RESIDENT,0,1,-1,0,1,-1);
                place(plot,Wildlife.CRAWLER.get().create(level),plot.at(-7,1,2),false);
            }
            case STREAM -> resident(plot,NpcRole.QIYUE_FORAGER,-1,1,0,-2,1,0);
            case TIDE -> {
                resident(plot,NpcRole.XIHAI_WANDERER,0,1,0,0,1,-2);
                var fish=plot.at(5,2,4);
                if (Math.floorMod(seed,5)==0 && AbyssFish.habitat(Wildlife.EEL.get(),plot.w,MobSpawnType.STRUCTURE,fish,plot.w.getRandom()))
                    place(plot,Wildlife.EEL.get().create(level),fish,true);
            }
            case DOME -> {
                var p=plot.at(1,3,4);
                if (plot.w.getBlockState(p.above()).isFaceSturdy(plot.w,p.above(),Direction.DOWN)
                        && plot.w.isEmptyBlock(p.below())) place(plot,Wildlife.SILKFOOT.get().create(level),p,false);
            }
            default -> {}
        }
    }

    private static void resident(LandmarkFeature.Plot plot,NpcRole role,int x,int y,int z,int sx,int sy,int sz) {
        var npc=role.type.get().create(plot.w.getLevel());
        var home=plot.at(x,y,z);
        npc.bindSite(plot.site,home,plot.at(sx,sy,sz));
        place(plot,npc,home,role.aquatic);
    }

    private static void place(LandmarkFeature.Plot plot,Mob mob,BlockPos p,boolean water) {
        WorldGenLevel w=plot.w;
        var facing=plot.rot.rotate(plot.site==Landmark.STREAM ? Direction.NORTH : Direction.SOUTH);
        mob.moveTo(p.getX()+.5,p.getY(),p.getZ()+.5,facing.toYRot(),0);
        if (mob instanceof Silkfoot silk) silk.anchor(w,p);
        // 世界生成线程的碰撞与水体检查只读取当前生成窗，不能向主线程索取完整区块
        var b=mob.getBoundingBox().deflate(.001);
        for (var q:BlockPos.betweenClosed(BlockPos.containing(b.minX,b.minY,b.minZ),BlockPos.containing(b.maxX,b.maxY,b.maxZ))) {
            if (water ? !w.isWaterAt(q) : !w.getFluidState(q).isEmpty()) return;
            for (AABB box:w.getBlockState(q).getCollisionShape(w,q).toAabbs()) if (box.move(q).intersects(b)) return;
            if (!water && !(mob instanceof Silkfoot) && q.getY()==p.getY()
                    && !w.getBlockState(q.below()).isFaceSturdy(w,q.below(),Direction.UP)) return;
        }
        if (!(mob instanceof AbyssFish)) mob.setPersistenceRequired();
        w.addFreshEntity(mob);
    }
}
