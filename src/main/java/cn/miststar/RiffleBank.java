package cn.miststar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Ch.390. A rooted bank with a short mud run and a direct crossing to a bare reef. */
record RiffleBank(BlockPos floor,Direction out,int span) {
    BlockPos edge(){return floor.relative(out);}
    BlockPos reef(){return floor.relative(out,span);}
    Vec3 entrance(){return RiffleGrappler.top(floor);}
    Vec3 shore(){return RiffleGrappler.top(edge());}
    static RiffleBank between(BlockPos rock,BlockPos floor){
        if(rock==null || floor==null || rock.getY()!=floor.getY())return null;
        int x=rock.getX()-floor.getX(),z=rock.getZ()-floor.getZ();
        int n=Math.abs(x)+Math.abs(z);
        if(n<3 || n>4 || (x!=0 && z!=0))return null;
        return new RiffleBank(floor,Direction.getNearest(x,0,z),n);
    }
    private boolean dry(LevelReader w,BlockPos p){
        if(!w.hasChunkAt(p) || !w.isEmptyBlock(p.above()))return false;
        var bed=w.getBlockState(p);
        return (bed.is(BlockTags.DIRT) || bed.is(Blocks.CLAY) || bed.is(Blocks.PACKED_MUD))
                && bed.isFaceSturdy(w,p,Direction.UP) && bed.isCollisionShapeFullBlock(w,p);
    }
    boolean usable(LevelReader w){
        if(!dry(w,floor) || !dry(w,edge()))return false;
        boolean root=false;
        for(var side:Direction.Plane.HORIZONTAL) {
            if(side==out)continue;
            var p=floor.relative(side);
            if(w.hasChunkAt(p) && w.getBlockState(p.above()).is(BlockTags.LOGS)
                    && w.getBlockState(p).isFaceSturdy(w,p,Direction.UP)){root=true;break;}
        }
        if(!root)return false;
        for(int i=2;i<span;i++) {
            var p=floor.relative(out,i);
            if(!w.hasChunkAt(p) || !w.isWaterAt(p) || !w.isEmptyBlock(p.above())
                    || !w.getBlockState(p).getCollisionShape(w,p).isEmpty())return false;
        }
        return true;
    }
    static RiffleBank find(RiffleGrappler mob,BlockPos rock){
        var w=mob.level();
        for(int n=3;n<=4;n++)for(var side:Direction.Plane.HORIZONTAL){
            var route=new RiffleBank(rock.relative(side,n),side.getOpposite(),n);
            if(!route.usable(w))continue;
            if(w.getEntitiesOfClass(RiffleGrappler.class,mob.getBoundingBox().inflate(10),
                    other->other!=mob && other.isAlive() && other.bank()!=null
                            && (route.contains(other.bank()) || route.contains(other.bank().relative(other.opening())))).isEmpty())return route;
        }
        return null;
    }
    private boolean contains(BlockPos p){return floor.equals(p) || edge().equals(p);}
}
