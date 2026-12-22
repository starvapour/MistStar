package cn.miststar;

import java.util.LinkedHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

final class SpecialGrowth {
    static boolean grow(ServerLevel w,BlockPos p,String tree,RandomSource r) {
        if (!available(w,p) || !available(w,p.below())) return false;
        return switch (tree) {
            case Ironbark.ID -> ironbark(w,p,r);
            case ThawTree.ID -> thaw(w,p,r);
            case InvertedRoot.ID -> inverted(w,p,r);
            default -> false;
        };
    }

    private static boolean available(ServerLevel w,BlockPos p) {
        return !w.isOutsideBuildHeight(p) && w.getWorldBorder().isWithinBounds(p) && w.hasChunkAt(p);
    }

    private static boolean ironbark(ServerLevel w,BlockPos p,RandomSource r) {
        if (!w.getBlockState(p.below()).is(BlockTags.DIRT)) return false;
        int start=r.nextInt(4),height=5+r.nextInt(4),form=r.nextInt(4);
        for (int i=0;i<4;i++) {
            var axis=Direction.from2DDataValue((start+i)%4);
            // 双干模板以桥冠正下方为原点，偏移两格使第一根树脚落在苗位
            var across=axis.getCounterClockWise();
            var soil=p.relative(across,4).below();
            if (!available(w,soil) || !w.getBlockState(soil).is(BlockTags.DIRT)) continue;
            var plan=new LinkedHashMap<BlockPos,BlockState>();
            Ironbark.structure(p.relative(across,2),axis,height,form,plan::put);
            if (SaplingNursery.place(w,plan)) return true;
        }
        return false;
    }

    private static boolean thawSoil(BlockState state) {
        return state.is(BlockTags.DIRT) || state.is(Shore.block(ThawTree.SOIL));
    }

    private static boolean thaw(ServerLevel w,BlockPos p,RandomSource r) {
        var soil=p.below();
        if (!available(w,soil.east()) || !available(w,soil.below())
                || !thawSoil(w.getBlockState(soil)) || !thawSoil(w.getBlockState(soil.east()))) return false;
        // 保留原有煤层，人工树不调用造矿和投放雪晶兔的自然生成入口
        var fuel=w.getBlockState(soil.below());
        if (!fuel.is(Blocks.COAL_ORE) && !fuel.is(Blocks.DEEPSLATE_COAL_ORE) && !fuel.is(Blocks.COAL_BLOCK)) return false;
        var plan=new LinkedHashMap<BlockPos,BlockState>();
        ThawTree.structure(p,ThawTree.variant(r),plan::put);
        return SaplingNursery.place(w,plan);
    }

    private static boolean topsoil(BlockState state) {
        return state.is(Blocks.DIRT) || state.is(Blocks.GRASS_BLOCK);
    }

    private static boolean bed(ServerLevel w,BlockPos p,Direction face) {
        for (int i=0;i<=4;i++) {
            var q=p.relative(face,i);
            if (!available(w,q) || !available(w,q.below(2)) || !w.getBlockState(q).isAir()
                    || !topsoil(w.getBlockState(q.below())) || !w.getBlockState(q.below(2)).is(Blocks.DIRT)) return false;
        }
        return true;
    }

    // 保护依附在土层侧面和底部的物品、装置及邻树
    private static boolean clearAround(ServerLevel w,BlockPos p) {
        for (var d:Direction.values()) {
            var q=p.relative(d);
            if (!available(w,q)) return false;
            var old=w.getBlockState(q);
            if (old.hasBlockEntity() || !old.getFluidState().isEmpty() || !old.isAir() && !InvertedRoot.earth(old)) return false;
        }
        return w.getEntities((Entity)null,new AABB(p).inflate(1.0/16),e->e.isAlive() && !e.isSpectator()).isEmpty();
    }

    private static boolean inverted(ServerLevel w,BlockPos p,RandomSource r) {
        int start=r.nextInt(4);
        for (int i=0;i<4;i++) {
            int turns=(start+i)%4;
            if (!bed(w,p,Rotation.values()[turns].rotate(Direction.EAST))) continue;
            var plan=new LinkedHashMap<BlockPos,BlockState>();
            InvertedRoot.structure(p,turns,false,plan::put);
            if (SaplingNursery.place(w,plan,(q,old)->{
                int depth=p.getY()-q.getY();
                if (depth==0) return old.isAir();
                return (depth==1?topsoil(old):old.is(Blocks.DIRT)) && clearAround(w,q);
            })) return true;
        }
        return false;
    }
}
