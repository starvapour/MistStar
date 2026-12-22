package cn.miststar;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.saveddata.SavedData;

// 地标建成后在主线程登记，按玩家周围九个区块查询，空选址和失败的建筑不会解锁
final class CityDiscoveries extends SavedData {
    private record Entry(BlockPos pos,Landmark landmark,Settlement settlement){}
    private final Map<Long,List<Entry>> places=new HashMap<>();
    private static CityDiscoveries data(ServerLevel level){
        return level.getDataStorage().computeIfAbsent(new Factory<>(CityDiscoveries::new,(tag,lookup)->{
            var d=new CityDiscoveries();
            for(var site:Landmark.values()) for(long val:tag.getLongArray("l"+site.name())) d.add(new Entry(BlockPos.of(val),site,null));
            for(var site:Settlement.values()) for(long val:tag.getLongArray("s"+site.id)) d.add(new Entry(BlockPos.of(val),null,site));
            return d;
        },null),"miststar_discoveries");
    }
    private void add(Entry e){
        var list=places.computeIfAbsent(new ChunkPos(e.pos).toLong(),k->new ArrayList<>());
        if(!list.contains(e)) list.add(e);
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider provider){
        Map<String,List<Long>> grouped=new HashMap<>();
        for(var list:places.values()) for(var e:list) grouped.computeIfAbsent(e.landmark==null?
                "s"+e.settlement.id:"l"+e.landmark.name(),k->new ArrayList<>()).add(e.pos.asLong());
        grouped.forEach(tag::putLongArray);
        return tag;
    }
    static void mark(WorldGenLevel level,BlockPos pos,Landmark l,Settlement s){
        var server=level.getLevel();
        var e=new Entry(pos.immutable(),l,s);
        server.getServer().execute(()->{
            var d=data(server);
            d.add(e);
            d.setDirty();
        });
    }
    static void near(ServerPlayer p){
        var map=data(p.serverLevel()).places;
        var c=p.chunkPosition();
        for(int i=-1;i<=1;i++) for(int j=-1;j<=1;j++){
            var list=map.get(ChunkPos.asLong(c.x+i,c.z+j));
            if(list==null) continue;
            for(var e:list) if(e.pos.closerToCenterThan(p.position(),10)){
                if(e.landmark!=null) CityAtlas.visitLandmark(p,e.landmark);
                else CityAtlas.visitSettlement(p,e.settlement);
            }
        }
    }
}
