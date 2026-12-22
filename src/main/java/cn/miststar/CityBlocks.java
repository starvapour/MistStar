package cn.miststar;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.registries.DeferredHolder;

final class CityBlocks {
    private static DeferredHolder<Block, Block> books,sun,nerve;
    private static final Map<ServerPlayer,Integer> guided=new WeakHashMap<>();
    static Block books(){return books.get();}
    static Block sun(){return sun.get();}
    static Block nerve(){return nerve.get();}
    static void register(){
        books=Miststar.BLOCKS.register("magnetic_archive",Archive::new);
        sun=Miststar.BLOCKS.register("sun_housing",()->new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK)
                .strength(14,60).lightLevel(s->15)));
        nerve=Miststar.BLOCKS.register("pulsing_nerve",()->new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.CALCITE)
                .strength(1.5f).lightLevel(s->8)));
        for(var entry:List.of(books,sun,nerve)) Miststar.ITEMS.register(entry.getId().getPath(),
                ()->new BlockItem(entry.get(),new Item.Properties()));
    }
    static final class Archive extends Block {
        Archive(){super(Properties.ofFullCopy(Blocks.COPPER_BLOCK).strength(2).lightLevel(s->4));}
        @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit){
            if(player instanceof ServerPlayer p){
                var c=CityWorld.find(p.serverLevel(),pos);
                if(c==null || c.kind()!=CityGrid.Kind.SEA || Math.abs(c.u(pos.getX(),pos.getZ()))>28 ||
                        Math.abs(c.v(pos.getX(),pos.getZ())+55)>35 || pos.getY()>8) return InteractionResult.PASS;
                boolean joke=p.isShiftKeyDown();
                p.sendSystemMessage(Component.translatable(joke?"city.miststar.age":"city.miststar.exit"));
                if(!joke) guided.put(p,p.tickCount+2400);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
    }
    // 书墙连通树保存通往主井的前一间，指引只发给问路者，不查询远处方块
    static void guide(ServerPlayer p,CityGrid.City c){
        if(guided.getOrDefault(p,0)<=p.tickCount) return;
        int x=c.u(p.getBlockX(),p.getBlockZ()),z=c.v(p.getBlockX(),p.getBlockZ());
        if(Math.abs(x)>29 || z < -91 || z> -19 || p.getBlockY()>=9){guided.remove(p);return;}
        int room=Math.clamp(Math.floorDiv(x+27,6),0,8)+9*Math.clamp(Math.floorDiv(z+75,6),0,8);
        var route=CityWorld.plan(c).route;
        if(z< -74 || p.getBlockY()<2){
            light(p,c.pos(0,-9,-77));light(p,c.pos(0,-7,-73));light(p,c.pos(0,-5,-72));
            return;
        }
        for(int j=0;j<3;j++){
            int next=room==49?49:route[room];
            int dx=next%9-room%9,dz=next/9-room/9;
            for(int i=0;i<6;i++) light(p,c.pos((room%9-4)*6+dx*i,room==49?i-5:-5,(room/9-4)*6-48+dz*i));
            if(room==49) break;
            room=next;
        }
    }
    private static void light(ServerPlayer p,BlockPos pos){
        p.serverLevel().sendParticles(p,ParticleTypes.END_ROD,false,pos.getX()+.5,pos.getY()+.25,pos.getZ()+.5,1,0,0,0,0);
    }
}
