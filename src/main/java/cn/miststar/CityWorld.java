package cn.miststar;

import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.MiscOverworldFeatures;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.*;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.neoforged.neoforge.common.NeoForge;
import static cn.miststar.CityGrid.Kind.*;

final class CityWorld extends Feature<NoneFeatureConfiguration> {
    CityWorld(){super(NoneFeatureConfiguration.CODEC);}
    // 生成线程只在同一个城市首次规划时等候，保留最近的四城，不持有世界、区块或玩家
    private static final Map<CityGrid.City,FutureTask<CityPlan>> PLANS=new LinkedHashMap<>(8,.75f,true);
    static CityPlan plan(CityGrid.City c){
        FutureTask<CityPlan> task;
        synchronized(PLANS){
            task=PLANS.computeIfAbsent(c,key->new FutureTask<>(()->new CityPlan(key)));
            if(PLANS.size()>4) PLANS.remove(PLANS.keySet().iterator().next());
        }
        task.run();
        try{return task.get();}
        catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}
        catch(ExecutionException e){throw new IllegalStateException("City "+c,e.getCause());}
    }
    private static CityGrid.City plot(ServerLevel level,BlockPos pos){
        if(!Starplate.onStar(level)) return null;
        var c=CityGrid.lookup(level.getChunkSource().randomState()).at(pos.getX(),pos.getZ());
        return c!=null && c.edge(pos.getX(),pos.getZ())<=0?c:null;
    }
    static CityGrid.City find(ServerLevel level,BlockPos pos){
        var c=plot(level,pos);
        return c!=null && CityFringe.urban(c,pos.getX(),pos.getZ())?c:null;
    }
    static String at(ServerLevel level,BlockPos pos){
        var c=find(level,pos);
        return c==null || !c.layer(pos.getY())?"":c.kind().id;
    }
    static String scan(ServerLevel level,BlockPos pos){
        var c=find(level,pos);
        if(c==null) return "";
        if(c.kind()==CityGrid.Kind.TREE && pos.getY()>c.kind().base+25 && Math.abs(c.u(pos.getX(),pos.getZ()))<103 &&
                Math.abs(c.v(pos.getX(),pos.getZ()))<103 && pos.getY()<=c.kind().base+175) return "ancestral_tree";
        var plan=plan(c);
        if(BankBranch.contains(plan,pos)) return Bank.ENTRY;
        var point=plan.closest(pos,true);
        if(point!=null) return point.id();
        return c.layer(pos.getY())?c.kind().id:"";
    }
    static void register(){
        Miststar.FEATURES.register("protected_lava_lake",ProtectedLake::new);
        CityBlocks.register();
        CityDungeon.register();
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post event)->{
            if(!(event.getEntity() instanceof ServerPlayer p) || (p.tickCount+p.getId())%20!=0 || !Starplate.onStar(p.level())) return;
            var pos=p.blockPosition();
            CityDiscoveries.near(p);
            var c=find(p.serverLevel(),pos);
            if(c==null) return;
            var site=plan(c).closest(pos,true);
            if(c.layer(pos.getY()) || site!=null) CityAtlas.visit(p,c.kind().id,site==null?"":site.id());
            if(c.kind()==SEA) {
                CityBlocks.guide(p,c);
                if(site!=null && (site.id().equals("sacred_library") || site.id().equals("sacred_stacks")))
                    LibrarySpirit.populate(p.serverLevel(),plan(c),pos);
            }
        });
    }
    // 原版湖体可越过发起区块，邻区的湖也要在开挖前检查完整的十六格占地
    static boolean overlapsLake(CityGrid.City city,BlockPos start){
        int lo=start.getY()-4,hi=lo+7;
        boolean layer=city.layer(lo) || city.layer(hi);
        boolean entrance=city.kind()==WALL && lo<=88 && hi>=-24;
        if(!layer && !entrance) return false;
        for(int x=start.getX();x<=start.getX()+15;x++) for(int z=start.getZ();z<=start.getZ()+15;z++){
            if(layer && CityFringe.district(city,x,z)<=0 || entrance && CityFringe.surface(city,x,z)<=0) return true;
        }
        return false;
    }
    private static final class ProtectedLake extends Feature<NoneFeatureConfiguration> {
        ProtectedLake(){super(NoneFeatureConfiguration.CODEC);}
        @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx){
            var w=ctx.level();
            var start=ctx.origin();
            var city=CityGrid.lookup(w.getLevel().getChunkSource().randomState()).at(start.getX()+7,start.getZ()+7);
            if(city!=null && overlapsLake(city,start)) return false;
            return w.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).getOrThrow(MiscOverworldFeatures.LAKE_LAVA)
                    .place(w,ctx.chunkGenerator(),ctx.random(),start);
        }
    }
    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx){
        var w=ctx.level();
        var chunk=new ChunkPos(ctx.origin());
        // 边缘区块的中心可能在城外，不能因此遗漏区块一角的城墙或引道
        var c=plot(w.getLevel(),chunk.getMiddleBlockPosition(0));
        if(c==null) return false;
        var plan=plan(c);
        var part=plan.parts.get(chunk.toLong());
        grade(w,c,chunk);
        if(part!=null) {
            write(w,chunk,part);
            for(var pt:part.points) placePoint(w,plan,pt);
        }
        return true;
    }
    private static void placePoint(WorldGenLevel w,CityPlan plan,CityPlan.Point pt){
        var pos=pt.pos();
        switch(pt.action()){
            case "person" -> CityResidents.spawn(w,pos,pt.role(),pt.key(),plan.jobYaw(pt.key()));
            case "loot" -> CityLoot.place(w,pos,plan.city.kind().id,pt.tier(),pt.owned(),plan.seed^pos.asLong());
            case "fire" -> ColdflameMistbird.roost(w,pos);
            case "library_spirit" -> LibrarySpirit.roost(w,pos);
            case "changming" -> Changming.spawn(w,pos,plan.city.rotation());
            case "ferry" -> {
                for(var dest:plan.docks) if(!dest.equals(pos)){
                    CityFerry.place(w,pos,dest,plan.city.kind()==SEA);
                    break;
                }
            }
            case "sign","bank_sign" -> {
                if(w.getBlockEntity(pos) instanceof SignBlockEntity plaque){
                    boolean bank=pt.action().equals("bank_sign");
                    var text=plaque.getFrontText()
                            .setMessage(1,Component.literal(pt.key()))
                            .setMessage(2,Component.literal(pt.other()));
                    inscription(w,plaque,bank?text.setHasGlowingText(true):text);
                }
            }
        }
    }
    // ProtoChunk 的标牌尚未关联 Level，通过原版序列化入口写入，不向客户端发区块更新
    static void inscription(WorldGenLevel w,SignBlockEntity plaque,net.minecraft.world.level.block.entity.SignText text){
        var encoded=net.minecraft.world.level.block.entity.SignText.DIRECT_CODEC.encodeStart(
                w.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE),text).getOrThrow();
        var tag=plaque.saveWithoutMetadata(w.registryAccess());
        tag.put("front_text",encoded);
        tag.put("back_text",encoded.copy());
        plaque.loadWithComponents(tag,w.registryAccess());
    }
    // 先在区块内合并互相覆盖的墙面、门洞和通道，每个最终位置至多写入一次
    static void write(WorldGenLevel w,ChunkPos chunk,CityPlan.Part part){
        int x0=chunk.getMinBlockX(),z0=chunk.getMinBlockZ();
        int low=w.getMaxBuildHeight(),high=w.getMinBuildHeight();
        for(var box:part.blocks){
            low=Math.min(low,box.y0());high=Math.max(high,box.y1());
        }
        if(low>high) return;
        BlockState[] states=new BlockState[(high-low+1)<<8];
        for(var b:part.blocks){
            int x=Math.max(x0,b.x0())-x0,dx=Math.min(x0+15,b.x1())-x0;
            int z=Math.max(z0,b.z0())-z0,dz=Math.min(z0+15,b.z1())-z0;
            for(int y=b.y0();y<=b.y1();y++) for(int row=z;row<=dz;row++){
                int first=((y-low)<<8)+(row<<4);
                Arrays.fill(states,first+x,first+dx+1,b.state());
            }
        }
        var cursor=new BlockPos.MutableBlockPos();
        for(int i=0;i<states.length;i++){
            var state=states[i];
            if(state==null) continue;
            cursor.set(x0+(i&15),low+(i>>8),z0+((i>>4)&15));
            if(w.getBlockState(cursor)==state) continue;
            w.setBlock(cursor,state,2);
            // 生成区块写入不触发放置回调，给根泉和栽花石盆安排首次明暗检查
            if(state.getBlock() instanceof DishBloom || state.getBlock() instanceof DishBasin && DishBasin.planted(state))
                w.scheduleTick(cursor.immutable(),state.getBlock(),DishBloom.INTERVAL);
        }
    }
    // 远处坡度已由地形密度平滑衔接，现场只修复表层噪声、空洞和水线
    private static void grade(WorldGenLevel w,CityGrid.City c,ChunkPos chunk){
        var pos=new BlockPos.MutableBlockPos();
        for(int x=chunk.getMinBlockX();x<=chunk.getMaxBlockX();x++)
            for(int z=chunk.getMinBlockZ();z<=chunk.getMaxBlockZ();z++) {
                if(CityFringe.surface(c,x,z)>0) continue;
                int floor=c.ground(x,z);
                boolean sea=floor<62;
                boolean beach=c.kind()==PORT && Math.abs(c.u(x,z))<91 && c.v(x,z)>78 && floor>=58 && floor<=63;
                int top=w.getHeight(Heightmap.Types.WORLD_SURFACE_WG,x,z);
                for(int y=Math.max(top-1,sea?62:floor);y>=floor-4;y--){
                    pos.set(x,y,z);
                    var state=w.getBlockState(pos);
                    Block block;
                    if(y>floor) block=y<=62?Blocks.WATER:Blocks.AIR;
                    else if(y==floor) block=beach?Blocks.SAND:sea?Blocks.GRAVEL:Blocks.GRASS_BLOCK;
                    else if(state.isSolid() && state.getFluidState().isEmpty()) continue;
                    else block=sea?Blocks.STONE:Blocks.DIRT;
                    if(!state.is(block)) w.setBlock(pos,block.defaultBlockState(),2);
                }
            }
    }
}
