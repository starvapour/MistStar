package cn.miststar;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.fml.LogicalSide;
import net.neoforged.neoforge.common.util.LogicalSidedProvider;

// 只索引装配图的固定成员，机头仍负责核验整机是否成立
final class FactoryLookup {
    private FactoryLookup() {}

    private record Candidate(Factories.Cell cell,Direction front,int dx,int dy,int dz) {}
    private static final Map<String,Candidate[][]> CANDIDATES=candidates();
    private static final Map<Level,Long2ObjectOpenHashMap<WeakReference<FactoryPorts.Binding>>> worlds=new WeakHashMap<>();

    // 从成员反推机头，用图纸坐标去重，核心没有单列在 members 中
    private static Map<String,Candidate[][]> candidates() {
        var result=new HashMap<String,Candidate[][]>();
        var offset=new BlockPos.MutableBlockPos();
        int tiers=MachineGuide.TIERS.size();
        for (int tier=0;tier<tiers;tier++) {
            var parts=new HashMap<String,LinkedHashSet<Candidate>>();
            for (var plan:Factories.PLANS) {
                if (tier<plan.tier()) continue;
                for (var front:Direction.Plane.HORIZONTAL) {
                    var right=front.getCounterClockWise();
                    parts.computeIfAbsent(plan.kind(),key->new LinkedHashSet<>())
                            .add(new Candidate(null,front,right.getStepX(),0,right.getStepZ()));
                    for (var cell:plan.members()) {
                        if (cell.part().equals(plan.id())) continue;
                        var part=cell.part().startsWith("@")?cell.part().substring(1):cell.part();
                        cell.locate(offset,BlockPos.ZERO,front);
                        parts.computeIfAbsent(part,key->new LinkedHashSet<>()).add(new Candidate(cell,front,
                                right.getStepX()-offset.getX(),-offset.getY(),right.getStepZ()-offset.getZ()));
                    }
                }
            }
            for (var entry:parts.entrySet()) {
                var byTier=result.computeIfAbsent(entry.getKey(),key->new Candidate[tiers][]);
                byTier[tier]=entry.getValue().toArray(Candidate[]::new);
            }
        }
        return result;
    }

    static Factories.Anchor find(Level level,BlockPos pos) {
        var binding=binding(level,pos);
        return binding==null?null:binding.anchor();
    }

    static FactoryPorts.Binding binding(Level level,BlockPos pos) {
        var side=level.isClientSide?LogicalSide.CLIENT:LogicalSide.SERVER;
        if (!LogicalSidedProvider.WORKQUEUE.get(side).isSameThread()) return null;
        var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        if (chunk==null) return null;
        var state=chunk.getBlockState(pos);
        if (!(state.getBlock() instanceof Factories.Module module) || !module.option())
            return member(level,chunk,pos,state);

        // 插件可跨档装拆且不改变绑定，从同列底座确认实际槽位，不占用空槽上方的坐标
        if (module.ice) return null;
        var below=pos.below();
        var base=chunk.getBlockState(below);
        if (!(base.getBlock() instanceof Factories.Module bed) || !bed.part.equals("bed")) return null;
        var owner=member(level,chunk,below,base);
        if (owner==null) return null;
        var cursor=new BlockPos.MutableBlockPos();
        for (var slot:owner.plan().sockets())
            if (slot.locate(cursor,owner.core().getBlockPos(),owner.front()).equals(pos)) return owner;
        return null;
    }

    private static FactoryPorts.Binding member(Level level,LevelChunk chunk,BlockPos pos,BlockState state) {
        if (!(state.getBlock() instanceof Machines.Housing block) || block.tier<2 || block.tier>=MachineGuide.TIERS.size()) return null;
        if (block instanceof Factories.Head)
            return chunk.getBlockEntity(pos) instanceof Factories.Anchor anchor?FactoryPorts.refresh(anchor):null;
        String part;
        if (block instanceof Factories.Module module) part=module.part;
        else if (block instanceof Machines.Processor processor) part=processor.kind;
        else if (block instanceof GridPower.Unit unit) part=unit.kind;
        else return null;
        var turns=CANDIDATES.get(part);
        if (turns==null || turns[block.tier]==null) return null;
        var old=cached(level,pos.asLong());
        if (old!=null && FactoryPorts.refresh(old.anchor())==old) return old;

        // 初次装配或原绑定变化时只探测已加载的候选机头，辅机朝向可以独立于核心
        var cursor=new BlockPos.MutableBlockPos();
        for (var probe:turns[block.tier]) {
            if (probe.cell==null && state.getValue(Machines.FACING)!=probe.front) continue;
            cursor.setWithOffset(pos,probe.dx,probe.dy,probe.dz);
            int cx=cursor.getX()>>4,cz=cursor.getZ()>>4;
            if (chunk==null || chunk.getPos().x!=cx || chunk.getPos().z!=cz)
                chunk=level.getChunkSource().getChunkNow(cx,cz);
            if (chunk==null) continue;
            var cap=chunk.getBlockState(cursor);
            if (!(cap.getBlock() instanceof Factories.Head head) || head.tier!=block.tier
                    || cap.getValue(Machines.FACING)!=probe.front
                    || !(chunk.getBlockEntity(cursor) instanceof Factories.Anchor anchor)) continue;
            var found=FactoryPorts.refresh(anchor);
            if (found!=null && (probe.cell==null || found.plan().members().contains(probe.cell))) return found;
        }
        return null;
    }

    // 客户端和集成服共用索引，锁内只读写坐标及弱引用，区块访问和整机核验均在锁外
    private static synchronized FactoryPorts.Binding cached(Level level,long pos) {
        var index=worlds.get(level);
        if (index==null) return null;
        var ref=index.get(pos);
        if (ref==null) return null;
        var owner=ref.get();
        if (owner!=null && owner.anchor().ports==owner && owner.anchor().getLevel()==level) return owner;
        index.remove(pos);
        if (index.isEmpty()) worlds.remove(level);
        return null;
    }

    static synchronized void changed(FactoryPorts.Binding old,FactoryPorts.Binding next) {
        if (old!=null) index(old,false);
        if (next!=null) index(next,true);
    }

    private static void index(FactoryPorts.Binding binding,boolean add) {
        var level=binding.anchor().getLevel();
        if (level==null) return;
        var index=add?worlds.computeIfAbsent(level,key->new Long2ObjectOpenHashMap<>()):worlds.get(level);
        if (index==null) return;
        var ref=add?new WeakReference<>(binding):null;
        var origin=binding.core().getBlockPos();
        var cursor=new BlockPos.MutableBlockPos();
        var members=binding.plan().members();
        for (int i=-1;i<members.size();i++) {
            long pos=i<0?origin.asLong():members.get(i).locate(cursor,origin,binding.front()).asLong();
            if (add) index.put(pos,ref);
            else {
                var previous=index.get(pos);
                if (previous!=null && previous.refersTo(binding)) index.remove(pos);
            }
        }
        if (index.isEmpty()) worlds.remove(level);
    }
}
