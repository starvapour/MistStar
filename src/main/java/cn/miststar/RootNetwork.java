package cn.miststar;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

// 只在巨株能落地后找出口，沿两侧独立试探，不在生成区外读取或申请区块
final class RootNetwork {
    static int connect(WorldGenLevel world,BlockPos mouth,int turns,Map<BlockPos,BlockState> tree) {
        var rotation=Rotation.values()[turns];
        int links=0;
        for (int side:new int[]{-1,1}) {
            Direction out=rotation.rotate(side>0?Direction.SOUTH:Direction.NORTH);
            var wall=mouth.offset(new BlockPos(side>0?5:4,-5,side>0?3:-2).rotate(rotation));
            if (branch(world,mouth,wall,out,tree)) links++;
        }
        return links;
    }

    private static boolean available(WorldGenLevel w,BlockPos p) {
        return !w.isOutsideBuildHeight(p) && w.ensureCanWrite(p) && w.hasChunkAt(p);
    }

    private static boolean landing(WorldGenLevel w,BlockPos p) {
        if (water(w,p.below())) return (w.isEmptyBlock(p) || water(w,p)) && (w.isEmptyBlock(p.above()) || water(w,p.above()));
        return w.isEmptyBlock(p) && w.isEmptyBlock(p.above()) && w.getBlockState(p.below()).isFaceSturdy(w,p.below(),Direction.UP)
                && w.getFluidState(p.below()).isEmpty();
    }

    private static boolean water(WorldGenLevel w,BlockPos p) {
        return w.getBlockState(p).is(Blocks.WATER) && w.getFluidState(p).isSource();
    }

    private static boolean branch(WorldGenLevel w,BlockPos mouth,BlockPos wall,Direction out,Map<BlockPos,BlockState> tree) {
        for (int length:new int[]{3,5,7}) {
            var shaft=wall.relative(out,length);
            if (Math.abs(shaft.getX()-mouth.getX())>14 || Math.abs(shaft.getZ()-mouth.getZ())>14
                    || !available(w,shaft.relative(out,1))) break;
            // 井口背靠外墙，脚下的攀附根须向原通道敞开
            for (var face:List.of(out,out.getClockWise(),out.getCounterClockWise())) {
                for (int run=2;run<=9;run++) {
                    var target=shaft.relative(face,run);
                    // 装饰阶段只能改动来源区块及其一圈邻居，先按坐标裁掉过远的候选
                    if (Math.abs(target.getX()-mouth.getX())>14 || Math.abs(target.getZ()-mouth.getZ())>14
                            || !available(w,target.relative(face))) break;
                    var min=Math.max(w.getMinBuildHeight()+3,wall.getY()-80);
                    for (int y=wall.getY()-6;y>=min;y--) {
                        var p=target.atY(y);
                        if (!w.isEmptyBlock(p) && !water(w,p) || w.getBlockState(p.below()).isAir() || !w.getBiome(p).is(GlowEyeVulture.CAVE)) continue;
                        if (join(w,wall,out,length,face,run,y,tree)) return true;
                    }
                }
            }
        }
        return false;
    }

    static boolean join(WorldGenLevel w,BlockPos wall,Direction out,int length,Direction face,
                                int run,int floor,Map<BlockPos,BlockState> tree) {
        var shaft=wall.relative(out,length);
        var outlet=shaft.atY(floor).relative(face,run);
        if (!landing(w,outlet)) return false;
        var next=outlet.relative(face);
        if (water(w,outlet.below())) {
            if (!water(w,next.below()) || !water(w,outlet.below(2))) return false;
        } else if (!w.isEmptyBlock(next) || !w.isEmptyBlock(next.above())) return false;
        var wood=Shore.block(InvertedRoot.WOOD).defaultBlockState();
        var grip=Shore.block(InvertedRoot.GRIP).defaultBlockState().setValue(LadderBlock.FACING,face);
        var air=Blocks.AIR.defaultBlockState();
        var plan=new LinkedHashMap<BlockPos,BlockState>();
        // 根须附在出口的反侧。上端从通道直接登上梯子，下端在同高度接上天然洞底
        for (int y=floor;y<=shaft.getY();y++) {
            var p=shaft.atY(y);
            for (var dir:Direction.Plane.HORIZONTAL) plan.put(p.relative(dir),wood);
            plan.put(p,grip);
        }
        plan.put(shaft.atY(floor-1),wood);
        plan.put(shaft.above(2),wood);
        plan.put(shaft.above(),air);
        for (var dir:Direction.Plane.HORIZONTAL) plan.put(shaft.above().relative(dir),wood);
        for (int i=0;i<length;i++) tube(plan,wall.relative(out,i),out,wood,air);
        for (int i=1;i<run;i++) tube(plan,shaft.atY(floor).relative(face,i),face,wood,air);
        // 井顶第一段的根须若贴在入口会失去支撑，改贴通道外侧
        if (face==out) plan.put(shaft,grip.setValue(LadderBlock.FACING,out.getOpposite()));
        // 水面下保留水源和可攀根须，完全淹没的洞口加木质气室，向下开口
        if (water(w,outlet.below())) {
            if (water(w,outlet) || water(w,outlet.above()) || water(w,outlet.above(2))
                    || !w.isEmptyBlock(outlet.relative(face)) || !w.isEmptyBlock(outlet.relative(face).above())
                    || w.isWaterAt(outlet.relative(face.getClockWise())) || w.isWaterAt(outlet.relative(face.getCounterClockWise()))) {
                tube(plan,outlet,face,wood,air);
                plan.put(outlet.relative(face),wood);
                plan.put(outlet.relative(face).above(),wood);
            }
            plan.put(outlet.below(),grip.setValue(LadderBlock.WATERLOGGED,true));
        }
        for (var e:plan.entrySet()) {
            var p=e.getKey();
            if (!available(w,p)) return false;
            var old=w.getBlockState(p);
            if (old.hasBlockEntity() || !old.isAir() && !InvertedRoot.earth(old) && !water(w,p)) return false;
            if (!old.getFluidState().isEmpty() && !water(w,p)) return false;
        }
        tree.putAll(plan);
        return true;
    }

    private static void tube(Map<BlockPos,BlockState> plan,BlockPos p,Direction face,BlockState wood,BlockState air) {
        plan.put(p.below(),wood);
        plan.put(p.above(2),wood);
        for (int y=0;y<2;y++) {
            plan.put(p.above(y),air);
            for (var side:List.of(face.getClockWise(),face.getCounterClockWise())) plan.put(p.above(y).relative(side),wood);
        }
    }
}
