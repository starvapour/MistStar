package cn.miststar;

import java.util.LinkedHashMap;
import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.phys.shapes.CollisionContext;

final class VaporTree {
    static final String FRUIT="vapor_cloud_fruit", ID=FRUIT+"_tree";
    static final String LOG=ID+"_log", LEAVES=ID+"_leaves", BOARD=ID+"_planks";
    private static final TreeForms FORMS=new TreeForms(ID,"basket","awning","fork");

    static void register() {
        Shore.parts.put(LOG,Miststar.BLOCKS.register(LOG,()->new RotatedPillarBlock(Properties.ofFullCopy(Blocks.OAK_LOG))));
        Shore.parts.put(LEAVES,Miststar.BLOCKS.register(LEAVES,Crown::new));
        Shore.parts.put(BOARD,Miststar.BLOCKS.register(BOARD,()->new Block(Properties.ofFullCopy(Blocks.OAK_PLANKS))));
    }

    static void structure(BlockPos base,int form,int turns,java.util.function.BiConsumer<BlockPos,BlockState> put) {
        FORMS.place(base,form,turns,put);
    }

    static boolean wild(WorldGenLevel w,BlockPos p) {
        if (!w.getBiome(p).is(Ghostface.HOME)) return false;
        long seed=net.minecraft.util.Mth.getSeed(p);
        int form=Math.floorMod(seed,3);
        int turns=Math.floorMod(seed>>8,4);
        if (grow(w,p,form,turns,null)) return true;
        // 旧点常落在别的林冠顶，只在同一区块内再找四块林隙
        for (var side:Direction.Plane.HORIZONTAL) {
            var q=p.relative(side,4);
            if ((q.getX()>>4)!=(p.getX()>>4) || (q.getZ()>>4)!=(p.getZ()>>4)) continue;
            var root=w.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG,q);
            if (w.getBiome(root).is(Ghostface.HOME) && grow(w,root,form,turns,null)) return true;
        }
        return false;
    }

    // 先核整棵树与各个果位，生成时不挤占旁树，调试时额外检查区块和玩家权限
    static boolean grow(WorldGenLevel w,BlockPos base,int form,int turns,ServerPlayer player) {
        if (!w.getBlockState(base.below()).is(BlockTags.DIRT)) return false;
        if (player!=null && (!player.mayBuild() || player.isSpectator() || !player.serverLevel().mayInteract(player,base.below()))) return false;
        var plan=new LinkedHashMap<BlockPos,BlockState>();
        structure(base,form,turns,plan::put);
        for (var entry:plan.entrySet()) {
            var pos=entry.getKey();
            if (w.isOutsideBuildHeight(pos) || player==null && !w.ensureCanWrite(pos)) return false;
            if (player!=null && (!w.hasChunkAt(pos) || !player.level().getWorldBorder().isWithinBounds(pos)
                    || !player.serverLevel().mayInteract(player,pos)
                    || !player.serverLevel().isUnobstructed(entry.getValue(),pos,CollisionContext.empty()))) return false;
            if (!w.isEmptyBlock(pos)) return false;
        }
        plan.forEach((pos,s)->w.setBlock(pos,s,Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
        return true;
    }

    static final class Crown extends LeavesBlock {
        Crown() { super(Properties.ofFullCopy(Blocks.OAK_LEAVES)); }

        @Override protected void onRemove(BlockState state,Level world,BlockPos pos,BlockState next,boolean moved) {
            super.onRemove(state,world,pos,next,moved);
            if (moved || !(world instanceof ServerLevel w) || !next.isAir()) return;
            var fruit=w.getBlockState(pos.above());
            if (fruit.is(Shore.block(FRUIT)) || fruit.is(Shore.block(Shore.HUSK))) w.destroyBlock(pos.above(),true);
        }
    }
}
