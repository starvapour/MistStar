package cn.miststar;

import java.util.LinkedHashMap;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.network.chat.Component;

final class CrackleCrown {
    static final String ID="cracklefruit_bearing_tree",LOG=ID+"_log",LEAVES=ID+"_leaves";
    private static final TreeForms FORMS=new TreeForms(ID,"spire","arcade","lee");
    // Hanging positions are below a real log in each of the three templates.
    private static final int[][][] FRUIT={
            {{-2,3,0},{0,5,2},{2,4,0}},
            {{-4,2,0},{-3,2,2},{2,3,2},{4,3,0}},
            {{-1,2,1},{4,4,2},{6,6,0}}};
    static void register(){
        Shore.parts.put(LOG,Miststar.BLOCKS.register(LOG,()->new RotatedPillarBlock(Block.Properties.ofFullCopy(Blocks.OAK_LOG))));
        Shore.parts.put(ID+"_planks",Miststar.BLOCKS.register(ID+"_planks",()->new Block(Block.Properties.ofFullCopy(Blocks.OAK_PLANKS))));
        Shore.parts.put(LEAVES,Miststar.BLOCKS.register(LEAVES,()->new LeavesBlock(Block.Properties.ofFullCopy(Blocks.OAK_LEAVES))));
    }
    static void shape(BlockPos p,int form,int turns,BiConsumer<BlockPos,BlockState> put){
        FORMS.place(p,form,turns,put);
        for(var v:FRUIT[form]){
            var q=p.offset(new BlockPos(v[0],v[1],v[2]).rotate(Rotation.values()[turns]));
            put.accept(q,Shore.block(ReactiveFlora.FRUIT).defaultBlockState().setValue(ReactiveFlora.HANGING,true)
                    .setValue(ReactiveFlora.POPS,100));
        }
    }
    static boolean grow(LevelAccessor w,BlockPos p,int form,int turns,ServerPlayer actor){
        if(actor!=null && actor.level().dimension()==Cocoon.KEY)return false;
        if(!w.hasChunkAt(p) || w.isOutsideBuildHeight(p.below()))return false;
        var soil=w.getBlockState(p.below());
        if(!soil.is(BlockTags.DIRT) || !soil.isFaceSturdy(w,p.below(),Direction.UP))return false;
        var cells=new LinkedHashMap<BlockPos,BlockState>();
        shape(p,form,turns,cells::put);
        for(var b:cells.keySet()){
            if(w.isOutsideBuildHeight(b) || !w.hasChunkAt(b) || !w.getWorldBorder().isWithinBounds(b)
                    || w instanceof WorldGenLevel gen && !gen.ensureCanWrite(b))return false;
            if(!w.isEmptyBlock(b) || actor!=null && (!actor.level().mayInteract(actor,b)
                    || !actor.level().getEntities((net.minecraft.world.entity.Entity)null,new AABB(b),e->e.isAlive() && !e.isSpectator()).isEmpty()))return false;
        }
        for(var e:cells.entrySet()){
            var s=e.getValue();
            if(s.is(Shore.block(ReactiveFlora.FRUIT)) && actor==null && w.getRandom().nextInt(12)==0)
                s=s.setValue(ReactiveFlora.HIDDEN,true);
            w.setBlock(e.getKey(),s,2);
        }
        return true;
    }
    static int admin(ServerPlayer player,BlockPos p){
        int start=player.getRandom().nextInt(3);
        for(int i=0;i<3;i++)if(grow(player.serverLevel(),p,(start+i)%3,player.getDirection().get2DDataValue(),player)){
            player.displayClientMessage(Component.translatable("admin.miststar.cracklefruit_tree"),true);
            return 1;
        }
        return AdminFeather.fail(player,"cracklefruit_tree_fail");
    }
}
