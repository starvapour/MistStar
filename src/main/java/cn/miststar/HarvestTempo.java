package cn.miststar;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** Only spent harvest points are timed. Leaf decay, support checks and other block ticks stay independent. */
@EventBusSubscriber(modid="miststar")
final class HarvestTempo extends SavedData {
    static final int MINUTE=1200;
    enum Cycle {
        SOFT(18,30), TOUGH(25,35);
        final int min,max;
        Cycle(int a,int b) { min=a*MINUTE; max=b*MINUTE; }
        int duration(ServerLevel w) { return min+w.random.nextInt(max-min+1); }
    }

    interface Growth {
        /** Return false to pause in unsuitable conditions. Stages 1 and 2 mark half and full growth. */
        boolean growBack(ServerLevel w,BlockPos p,BlockState s,int stage);
    }

    private static final int SAMPLE=200;
    private static final Factory<HarvestTempo> FACTORY=new Factory<>(HarvestTempo::new,(tag,lookup)->load(tag),null);
    private final Map<Long,Map<Long,Point>> chunks=new HashMap<>();
    private final TreeSet<Point> active=new TreeSet<>(Comparator.comparingLong((Point x)->x.next).thenComparingLong(x->x.pos.asLong()));

    private static final class Point {
        final BlockPos pos;
        final Block block;
        final int total;
        int left,partial;
        boolean paused;
        long last,next;

        Point(BlockPos pos,Block block,int total,int left) {
            this.pos=pos.immutable();
            this.block=block;
            this.total=total;
            this.left=left;
        }
    }

    static HarvestTempo get(ServerLevel w) {
        return w.getDataStorage().computeIfAbsent(FACTORY,"miststar_harvest_tempo");
    }

    static HarvestTempo load(CompoundTag tag) {
        var data=new HarvestTempo();
        for (var entry:tag.getList("Points",Tag.TAG_COMPOUND)) {
            var point=(CompoundTag)entry;
            var id=ResourceLocation.tryParse(point.getString("Block"));
            if (id==null) continue;
            Block block=BuiltInRegistries.BLOCK.get(id);
            int total=point.getInt("Total"),left=point.getInt("Left");
            if (block==Blocks.AIR || left<=0 || left>total) continue;
            var timer=new Point(BlockPos.of(point.getLong("Pos")),block,total,left);
            timer.partial=Math.clamp(point.getInt("Partial"),0,Math.min(SAMPLE,left)-1);
            data.put(timer);
        }
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider lookup) {
        var points=new ListTag();
        for (var chunk:chunks.values()) for (var point:chunk.values()) {
            var record=new CompoundTag();
            record.putLong("Pos",point.pos.asLong());
            record.putString("Block",BuiltInRegistries.BLOCK.getKey(point.block).toString());
            record.putInt("Total",point.total);
            record.putInt("Left",point.left);
            record.putInt("Partial",point.partial);
            points.add(record);
        }
        tag.put("Points",points);
        return tag;
    }

    private void put(Point point) {
        var chunk=chunks.computeIfAbsent(ChunkPos.asLong(point.pos),k->new HashMap<>());
        var old=chunk.put(point.pos.asLong(),point);
        if (old!=null) active.remove(old);
    }

    private Point find(BlockPos p) {
        var chunk=chunks.get(ChunkPos.asLong(p));
        return chunk==null?null:chunk.get(p.asLong());
    }

    int remaining(BlockPos p,Block block) {
        Point point=find(p);
        return point!=null && point.block==block?point.left:0;
    }

    // 只读提示不推进生长。采样间隔内扣去已加载的部分，卸载时只计算已保存的有效时间。
    private static int ticks(ServerLevel w,BlockPos p,Block block) {
        var data=get(w);
        Point point=data.find(p);
        if (point==null || point.block!=block) return 0;
        int elapsed=point.partial;
        if (!point.paused && data.active.contains(point) && w.isPositionEntityTicking(p))
            elapsed+=Math.clamp(w.getGameTime()-point.last,0,(int)(point.next-point.last));
        return Math.max(1,point.left-elapsed);
    }

    static boolean waiting(Level level,BlockPos p,Block block,Player player,String key) {
        if (!(level instanceof ServerLevel w)) return false;
        int left=ticks(w,p,block);
        if (left<=0) return false;
        if (!player.isSpectator() && player.mayBuild() && w.mayInteract(player,p))
            HarvestAnimal.waiting(player,left,key);
        return true;
    }

    static boolean supported(Block block) {
        if (block instanceof Frontier part) return part.index==(part.sand?7:1);
        if (block instanceof SaltTree salt) return salt.harvestable();
        if (block instanceof Shore.Canopy pool) return pool.harvestable();
        return block instanceof Growth || block instanceof CliffShadowTree || block instanceof DrakeNook
                || block instanceof FissureMoss.Heart || block instanceof SnowMembrane || block instanceof Shore.Resin
                || block instanceof Ironbark.Base || block instanceof Forgewire || block instanceof DawnMist
                || block instanceof SeafloorVelvet;
    }

    /** 瞄准部位指向采集计时所在的根或花心。查询不强载相邻区块。 */
    static int remaining(ServerLevel level,BlockPos pos) {
        if (!level.hasChunkAt(pos)) return 0;
        var state=level.getBlockState(pos);
        var block=state.getBlock();
        if (!supported(block)) return 0;
        if (block instanceof DawnMist) return DawnMist.remaining(level,pos,state);
        if (block instanceof Ironbark.Base) return Ironbark.Base.remaining(level,pos,state);
        if (block instanceof Forgewire) return Forgewire.remaining(level,pos,state);
        if (block instanceof SeafloorVelvet) return state.getValue(SeafloorVelvet.FORM)==3?scheduled(level,pos,block):0;
        if (block instanceof CliffShadowTree) pos=CliffShadowTree.root(pos,state);
        else if (block instanceof WildPlants.Cane cane) pos=cane.root(level,pos);
        else if (block instanceof Shore.Canopy canopy) pos=canopy.center(level,pos);
        return pos!=null && level.hasChunkAt(pos) && level.getBlockState(pos).is(block)?ticks(level,pos,block):0;
    }

    // 短封口与藤段沿用原版计划刻。只有瞄准这两种生长中的方块才读取所在区块的计划队列。
    static int scheduled(ServerLevel w,BlockPos p,Block block) {
        var chunk=w.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4);
        if (chunk==null || !(chunk.getBlockTicks() instanceof net.minecraft.world.ticks.LevelChunkTicks<?> queue)) return 0;
        return queue.getAll().filter(t->t.type()==block && p.equals(t.pos())).findFirst()
                .map(t->Math.clamp(t.triggerTick()-w.getGameTime(),1,Integer.MAX_VALUE)).orElse(0);
    }

    void clear(BlockPos p) {
        var key=ChunkPos.asLong(p);
        var chunk=chunks.get(key);
        if (chunk==null) return;
        var old=chunk.remove(p.asLong());
        if (old==null) return;
        active.remove(old);
        if (chunk.isEmpty()) chunks.remove(key);
        setDirty();
    }

    static boolean growing(ServerLevel w,BlockPos p,Block block) {
        return get(w).remaining(p,block)>0;
    }

    static void start(ServerLevel w,BlockPos p,Cycle cycle) {
        start(w,p,cycle.duration(w));
    }

    static void start(ServerLevel w,BlockPos p,int duration) {
        var data=get(w);
        var point=new Point(p,w.getBlockState(p).getBlock(),duration,duration);
        data.put(point);
        data.schedule(point,w.getGameTime(),1+w.random.nextInt(SAMPLE));
        data.setDirty();
    }

    private void schedule(Point point,long now,int delay) {
        point.last=now;
        point.next=now+Math.max(1,Math.min(delay,point.left)-point.partial);
        active.add(point);
    }

    // 只把已加载区块的采收点放进队列。按剩余有效时间存盘，跳夜、卸载与关服不补时。
    void loaded(long key,long now,boolean load) {
        var chunk=chunks.get(key);
        if (chunk==null) return;
        for (var point:chunk.values()) {
            if (active.remove(point) && !load) {
                point.partial+=Math.clamp(now-point.last,0,(int)(point.next-point.last)-1);
                setDirty();
            }
            if (load) schedule(point,now,1+Math.floorMod(point.pos.hashCode(),SAMPLE));
        }
    }

    @SubscribeEvent public static void enter(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel w)
            get(w).loaded(event.getChunk().getPos().toLong(),w.getGameTime(),true);
    }

    @SubscribeEvent public static void leave(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel w)
            get(w).loaded(event.getChunk().getPos().toLong(),w.getGameTime(),false);
    }

    @SubscribeEvent public static void tick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel w) get(w).advance(w,w.getGameTime());
    }

    void advance(ServerLevel w,long now) {
        while (!active.isEmpty() && active.first().next<=now) {
            var point=active.pollFirst();
            var p=point.pos;
            if (w.isPositionEntityTicking(p) && w.hasChunkAt(p)) {
                int elapsed=(int)(point.next-point.last)+point.partial;
                point.partial=0;
                progress(w,p,elapsed);
            }
            if (find(p)==point) schedule(point,now,SAMPLE);
        }
    }

    void progress(ServerLevel w,BlockPos p,int elapsed) {
        var point=find(p);
        if (point==null || elapsed<=0) return;
        var state=w.getBlockState(p);
        if (!state.is(point.block)) {
            clear(p);
            return;
        }
        int left=Math.max(0,point.left-elapsed);
        int stage=left==0?2:point.left>point.total/2 && left<=point.total/2?1:0;
        point.paused=point.block instanceof Growth plant && !plant.growBack(w,p,state,stage);
        if (point.paused) return;
        if (find(p)!=point) return;
        point.left=left;
        setDirty();
        if (left==0) {
            clear(p);
            w.sendParticles(ParticleTypes.HAPPY_VILLAGER,p.getX()+.5,p.getY()+.8,p.getZ()+.5,6,.24,.18,.24,0);
        }
    }
}
