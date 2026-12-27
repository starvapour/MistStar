package cn.miststar;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.network.PacketDistributor;

final class LunarSurface extends Feature<NoneFeatureConfiguration> {
    static final int CENTER=96;
    static final int MAIN_STEP=6144;
    private static final int DISTRICT=256;
    private static final int GROUP=3;
    private static final int MARGIN=160;
    private static final Map<String,BlockPos> LANDINGS=Map.of(
            "shuanglin",new BlockPos(CENTER,72,0),
            "gangli",new BlockPos(CENTER,74,0),
            "qingshang",new BlockPos(CENTER,82,0));
    static final Map<String,String> MAIN=Map.of("shuanglin","mirror_dome","gangli","lava_station","qingshang","lightning_archive");
    static final Map<String,String> REMOTE=Map.of("shuanglin","ice_lookout","gangli","crust_overlook","qingshang","assembly_pit");

    LunarSurface() { super(NoneFeatureConfiguration.CODEC); }

    static BlockPos center(String moon) {
        return LANDINGS.get(moon);
    }

    // 与地形采样共用噪声种子。首降点固定，远方主站在各自区域内错开至多 48 个区块
    static BlockPos landmark(String moon,long terrainSeed,int x,int z) {
        int rx=Math.floorDiv(x-CENTER+MAIN_STEP/2,MAIN_STEP),rz=Math.floorDiv(z+MAIN_STEP/2,MAIN_STEP);
        if (rx==0 && rz==0) return center(moon);
        long salt=terrainSeed^moon.hashCode()^0x71646ec347f8c173L;
        long bits=RandomSupport.mixStafford13(salt^ChunkPos.asLong(rx,rz));
        int dx=(int)((bits&0xffffffffL)%97)-48,dz=(int)((bits>>>32)%97)-48;
        return center(moon).offset(rx*MAIN_STEP+dx*16,0,rz*MAIN_STEP+dz*16);
    }

    static BlockPos landmark(ServerLevel level,int x,int z) {
        var state=level.getChunkSource().randomState();
        if (!(state.sampler().continentalness() instanceof LunarDensity density)) return null;
        return landmark(density.moon(),LunarDensity.terrainSeed(state),x,z);
    }

    static BlockPos entrance(String moon) {
        return center(moon).west(switch (moon) {
            case "shuanglin" -> 26;
            case "gangli" -> 23;
            default -> 29;
        }).above();
    }

    // 只保留最近探索的区域，键不持有存档或区块
    private static final Map<RandomState,Map<Long,Optional<BlockPos>>> SITES=new WeakHashMap<>();

    static BlockPos outpost(ServerLevel level,int regionX,int regionZ) {
        var state=level.getChunkSource().randomState();
        if (!(state.sampler().continentalness() instanceof LunarDensity density)) return null;
        var site=outpostInGroup(state,density.moon(),level.getSeed(),Math.floorDiv(regionX,GROUP),Math.floorDiv(regionZ,GROUP));
        return site!=null && Math.floorDiv(site.getX(),DISTRICT)==regionX && Math.floorDiv(site.getZ(),DISTRICT)==regionZ?site:null;
    }

    private static BlockPos outpostInGroup(RandomState state,String moon,long seed,int regionX,int regionZ) {
        long key=ChunkPos.asLong(regionX,regionZ);
        Map<Long,Optional<BlockPos>> cache;
        synchronized (SITES) {
            cache=SITES.computeIfAbsent(state,k->new LinkedHashMap<>());
        }
        synchronized (cache) {
            var known=cache.get(key);
            if (known!=null) return known.orElse(null);
        }
        var result=choose(state,moon,seed,regionX,regionZ);
        synchronized (cache) {
            if (cache.size()>=256) cache.remove(cache.keySet().iterator().next());
            cache.put(key,Optional.ofNullable(result));
        }
        return result;
    }

    // 合并九个地区共享一处候选。地区内退四十格，保证跨区块的地基和入口都由同一地区负责
    private static int offset(RandomSource random) {
        int district=random.nextInt(GROUP)*DISTRICT;
        int min=Math.max(district+40,MARGIN),max=Math.min(district+DISTRICT-40,GROUP*DISTRICT-MARGIN);
        return min+random.nextInt(max-min);
    }

    private static BlockPos choose(RandomState state,String moon,long seed,int rx,int rz) {
        long salt=seed^RandomSupport.mixStafford13(ChunkPos.asLong(rx,rz))^moon.hashCode();
        var random=RandomSource.create(RandomSupport.mixStafford13(salt));
        long terrainSeed=LunarDensity.terrainSeed(state);
        boolean fire=moon.equals("gangli");
        int radius=fire?5:moon.equals("shuanglin")?8:14;
        for (int n=0;n<(fire?384:64);n++) {
            int x=rx*GROUP*DISTRICT+offset(random),z=rz*GROUP*DISTRICT+offset(random);
            var hub=landmark(moon,terrainSeed,x,z);
            if (Math.abs(x-hub.getX())<MARGIN*2 && Math.abs(z-hub.getZ())<MARGIN*2) continue;
            int y=LunarDensity.ground(state,x,z);
            if (fire && (y<64 || y>80 || LunarDensity.ground(state,x+14,z)>62)) continue;
            int min=y,max=y;
            for (int dx=-radius;dx<=radius;dx+=radius) {
                for (int dz=-radius;dz<=radius;dz+=radius) {
                    int h=LunarDensity.ground(state,x+dx,z+dz);
                    min=Math.min(min,h);
                    max=Math.max(max,h);
                }
            }
            // 观熔台在西侧干岸上锚固，平台标高跟随入口而非悬挑段下方的海床
            int base=Math.max(y,max-1);
            if (fire) {
                int bank=LunarDensity.ground(state,x-9,z);
                base=Math.max(67,bank);
                if (bank<66 || base-y>4 || max>base+3 || min<60 || LunarDensity.ground(state,x-7,z)<64) continue;
            } else if (moon.equals("shuanglin")) {
                if (max-min>3 || LunarDensity.sample(state,x+8,z).zone()!=0 || !flatIce(state,x,base,z)) continue;
            } else if (max-min>5 || LunarDensity.sample(state,x,z).zone()==1
                    || Math.abs(LunarDensity.ground(state,x-16,z)-base)>1) continue;
            return new BlockPos(x,base,z);
        }
        return null;
    }

    private static boolean flatIce(RandomState state,int x,int y,int z) {
        if (Math.abs(LunarDensity.ground(state,x-11,z)-y)>1) return false;
        for (int dx=-10;dx<=8;dx++) for (int dz=-6;dz<=6;dz++)
            if (Math.abs(LunarDensity.ground(state,x+dx,z+dz)-y)>2) return false;
        return true;
    }

    static boolean intersects(ChunkPos chunk,BlockPos pos,int radius) {
        return pos!=null && chunk.getMinBlockX()<=pos.getX()+radius && chunk.getMaxBlockX()>=pos.getX()-radius
                && chunk.getMinBlockZ()<=pos.getZ()+radius && chunk.getMaxBlockZ()>=pos.getZ()-radius;
    }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel world=context.level();
        var level=world.getLevel();
        if (!Transit.lunar(level) || !(level.getChunkSource().randomState().sampler().continentalness() instanceof LunarDensity)) return false;
        String moon=level.dimension().location().getPath();
        ChunkPos chunk=new ChunkPos(context.origin());
        var hub=landmark(level,chunk.getMiddleBlockX(),chunk.getMiddleBlockZ());
        var remote=outpost(level,Math.floorDiv(chunk.x,16),Math.floorDiv(chunk.z,16));
        boolean near=intersects(chunk,hub,36),secondary=intersects(chunk,remote,16);
        var random=context.random();
        boolean placed=MoonRocks.decorate(world,chunk,moon,random);
        if (!near && !secondary) placed|=LunarDetails.place(world,chunk,moon,random);
        if (!intersects(chunk,hub,28) && !secondary) placed|=MoonOres.place(world,chunk,moon,random);
        if (moon.equals("gangli") && (near || secondary || chunk.x>=-1 && chunk.x<=6 && (chunk.z==-1 || chunk.z==0)))
            clearFire(world,chunk,hub,remote);
        if (intersects(chunk,hub,28)) {
            var plot=new LunarPlot(world,chunk,hub,MAIN.get(moon));
            switch (moon) {
                case "shuanglin" -> ShuanglinSites.landmark(plot);
                case "gangli" -> GangliSites.landmark(plot);
                case "qingshang" -> QingshangSites.landmark(plot);
            }
            placed=true;
        }
        if (secondary) {
            var plot=new LunarPlot(world,chunk,remote,REMOTE.get(moon));
            switch (moon) {
                case "shuanglin" -> ShuanglinSites.outpost(plot);
                case "gangli" -> GangliSites.outpost(plot);
                case "qingshang" -> QingshangSites.outpost(plot);
            }
            placed=true;
        }
        return placed;
    }

    private static void clearFire(WorldGenLevel world,ChunkPos chunk,BlockPos hub,BlockPos remote) {
        for (int x=chunk.getMinBlockX();x<=chunk.getMaxBlockX();x++) for (int z=chunk.getMinBlockZ();z<=chunk.getMaxBlockZ();z++) {
            boolean home=Math.abs(x-hub.getX())<=25 && Math.abs(z-hub.getZ())<=22
                    || Math.abs(x)<=12 && Math.abs(z)<=12 || x>=-12 && x<CENTER && Math.abs(z)<=5;
            boolean station=remote!=null && Math.abs(x-remote.getX())<=12 && Math.abs(z-remote.getZ())<=12;
            if (home || station) {
                var top=new BlockPos(x,LunarDensity.ground(world.getLevel().getChunkSource().randomState(),x,z)+1,z);
                if (world.getBlockState(top).is(BlockTags.FIRE)) world.setBlock(top,Blocks.AIR.defaultBlockState(),18);
            }
        }
    }

    // 只向观察者同步当前区块内实际落成的塔井，不下发世界种子或远处地标列表
    static void sendVents(ChunkWatchEvent.Sent event) {
        var chunk=event.getPos();
        var hub=landmark(event.getLevel(),chunk.getMiddleBlockX(),chunk.getMiddleBlockZ());
        if (!intersects(chunk,hub,28)) return;
        for (var offset:QingshangSites.VENTS) {
            var pos=hub.offset(offset);
            if (chunk.equals(new ChunkPos(pos)) && event.getChunk().getBlockState(pos.below(14)).is(Blocks.PURPLE_STAINED_GLASS))
                PacketDistributor.sendToPlayer(event.getPlayer(),new LunarDetails.Well(pos,true));
        }
    }
}
