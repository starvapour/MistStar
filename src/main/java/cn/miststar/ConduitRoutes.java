package cn.miststar;

import it.unimi.dsi.fastutil.objects.Reference2IntMap;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;

import static cn.miststar.ConduitPorts.*;
import static cn.miststar.Conduits.*;

final class ConduitRoutes {
    private static boolean busy;
    private boolean current=true;
    private List<List<End>> paths;
    private List<Gap> gaps;
    int cursor,chargeCursor;
    private End firstDisplay;
    private int samples;
    private boolean stagger;
    private LogisticsNetwork.Grid grid;
    private final ConduitRoutes survey;

    ConduitRoutes() { this(null); }
    ConduitRoutes(ConduitRoutes survey) { this.survey=survey; }

    void invalidate() {
        if (!current) return;
        current=false;
        if (grid!=null) {
            grid.clear();
            grid=null;
            gaps=null;
        }
    }
    boolean valid() { return current && (survey==null || survey.current); }

    // FULL 票消失后，边缘区块可降级为生成依赖而不卸载实体，恢复时也不会再发 onLoad
    private record Gap(ConduitEntity border,BlockPos beyond) {}

    private void waitFor(ConduitEntity border,BlockPos beyond) {
        if (gaps==null) gaps=new ArrayList<>();
        gaps.add(new Gap(border,beyond));
    }

    void checkGaps() {
        if (gaps==null || !current) return;
        for (var gap:gaps) {
            var level=gap.border.getLevel();
            if (!VaporCloud.loaded(level,gap.beyond) || !VaporCloud.loaded(level,gap.border.getBlockPos())) continue;
            gap.border.dirty=true;
            invalidate();
        }
    }

    private static boolean crossesChunk(BlockPos pos,Direction side) {
        return switch (side) {
            case WEST -> (pos.getX()&15)==0;
            case EAST -> (pos.getX()&15)==15;
            case NORTH -> (pos.getZ()&15)==0;
            case SOUTH -> (pos.getZ()&15)==15;
            default -> false;
        };
    }

    record Step(ConduitEntity node,Step previous,Direction via,int rating,int depth) {
        int limit(int requested) { return limit(requested,null); }

        int limit(int requested,Reference2IntMap<BlockEntity> reserved) {
            // 一次限额检查不访问外设，同一区块的连续管段共用加载状态，每段仍独立核算
            long chunk=0;
            for (Step s=this;s!=null && requested>0;s=s.previous) {
                var e=s.node;
                var pos=e.getBlockPos();
                long key=ChunkPos.asLong(pos);
                if (e.isRemoved() || (s==this || key!=chunk) && !e.getLevel().hasChunkAt(pos)) return 0;
                chunk=key;
                int left=e.remaining();
                requested=Math.min(requested,reserved==null?left:left-reserved.getInt(e));
            }
            return requested;
        }

        void debit(int n) {
            for (Step s=this;s!=null;s=s.previous) s.node.debit(n);
        }
    }

    record End(Step step,Direction side) {
        BlockPos position() { return step.node.getBlockPos().relative(side); }
        Terminal endpoint() { return terminal(step.node,side); }
    }

    // 一圈交付次数恰好是五的倍数时跳过一次采样机会，避免同一组支路始终不显示
    void display(ConduitEntity root,Direction side,End end,boolean outward,Object sample,int moved) {
        var level=root.getLevel();
        if (level.players().isEmpty()) return;
        long now=level.getGameTime();
        if (firstDisplay==null) firstDisplay=end;
        if (firstDisplay==end) {
            if (samples>0 && samples%5==0) stagger=true;
            samples=0;
        }
        samples++;
        if (root.lastTrace>now-5) return;
        if (stagger && root.lastTrace==now-5) {
            stagger=false;
            return;
        }
        root.lastTrace=now;
        ConduitTrace.send(root,side,end,outward,sample,moved);
    }

    // 同一入口按方向和介质温区缓存最短路，只有实际输送深冷液体时才建立低温路径
    List<End> wires(ConduitEntity root) { return find(root,true,0); }

    // 动力信号沿已连通的管段传递。货物仍单独按阀门方向和耐热等级选路。
    List<End> survey(ConduitEntity root,LogisticsNetwork.Grid network) {
        grid=network;
        return find(root,true,0);
    }

    List<End> find(ConduitEntity root,boolean outward,int grade) {
        boolean signal=grid!=null;
        int index=(grade<<1)+(outward?1:0);
        var known=paths!=null && index<paths.size()?paths.get(index):null;
        if (known!=null && valid()) return known;
        var result=new ArrayList<End>();
        var seen=new HashSet<BlockPos>();
        var queue=new ArrayDeque<Step>();
        var level=root.getLevel();
        int rating=root.rating();
        seen.add(root.getBlockPos());
        if (rating>=grade) queue.add(new Step(root,null,null,rating,1));
        while (!queue.isEmpty()) {
            Step step=queue.remove();
            var e=step.node;
            if (e.needsRefresh()) e.refresh();
            if (!valid()) return List.of();
            // 驱动器有限个寻路树共享连通网的一套失效监听，不向每个管段反复登记。
            if (survey==null) e.watch(this);
            if (signal) e.logistics=grid;
            for (var side:SIDES) {
                int bit=1<<side.ordinal();
                if (signal?e.mode(side)==PhaseTank.Mode.OFF:!(outward?e.mode(side).output():e.mode(side).input())) continue;
                if (crossesChunk(e.getBlockPos(),side)) {
                    var adjacent=e.getBlockPos().relative(side);
                    if (!VaporCloud.loaded(level,adjacent)) {
                        if (survey==null) waitFor(e,adjacent);
                        continue;
                    }
                }
                if ((e.links&bit)==0) continue;
                if ((e.ends&bit)!=0) {
                    result.add(new End(step,side));
                    continue;
                }
                var pos=e.getBlockPos().relative(side);
                if (seen.contains(pos) || !level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof ConduitEntity shell))
                    continue;
                var next=shell.lane(root.pipe().kind);
                if (next==null || next.isRemoved() || next.rate()==0) continue;
                var mode=next.mode(side.getOpposite());
                if (signal?mode==PhaseTank.Mode.OFF:next.rating()<grade || !(outward?mode.input():mode.output())) {
                    // 单向阀可能从环路另一面再次到达，先刷新脏节点以免新树监听到自己的形状更新
                    if (next.needsRefresh()) next.refresh();
                    // 升级管段或加装绝热夹层后，经过这里的寻路缓存一并失效
                    if (survey==null && next.rating()<grade) next.watch(this);
                    continue;
                }
                seen.add(pos);
                queue.add(new Step(next,step,side,Math.min(step.rating,next.rating()),step.depth+1));
            }
        }
        if (!signal && survey==null) {
            if (paths==null) paths=new ArrayList<>(Math.max(2,index+1));
            while (paths.size()<=index) paths.add(null);
            paths.set(index,result);
        }
        return result;
    }

    private static boolean allowed(ConduitEntity e,Direction side,boolean inward) {
        return !busy && e.getLevel() instanceof ServerLevel level && level.getServer().isSameThread()
                && !e.isRemoved() && VaporCloud.loaded(level,e.getBlockPos()) && level.getBlockEntity(e.getBlockPos())==e.physical()
                && e.remaining()>0
                && (inward?e.mode(side).input():e.mode(side).output());
    }

    static ConduitRoutes routes(ConduitEntity root) {
        if (root.routes!=null) root.routes.checkGaps();
        if (root.needsRefresh()) root.refresh();
        if (root.routes==null || !root.routes.valid()) root.routes=new ConduitRoutes();
        return root.routes;
    }

    static int put(ConduitEntity e,Direction side,Parcel sample,boolean simulate) {
        if (sample.amount()<=0 || !allowed(e,side,true) || !sample.matches(e.pipe().kind,null)) return 0;
        busy=true;
        try {
            if (e.pipe().kind==Kind.ENERGY)
                return ConduitEnergy.external(e,side,true,sample.amount(),simulate,false);
            var p=routes(e).route(e,side,true,sample,sample.amount(),null,simulate,null);
            return p==null?0:p.amount();
        } finally { busy=false; }
    }

    static Parcel take(ConduitEntity e,Direction side,int amount,Object filter,boolean simulate) {
        if (amount<=0 || !allowed(e,side,false)) return null;
        busy=true;
        try {
            if (e.pipe().kind==Kind.ENERGY) {
                int n=ConduitEnergy.external(e,side,false,amount,simulate,false);
                return n>0?new Parcel(Kind.ENERGY,n):null;
            }
            return routes(e).route(e,side,false,null,amount,filter,simulate,null);
        }
        finally { busy=false; }
    }

    static void power(ConduitEntity e) {
        if (busy || !(e.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()
                || e.isRemoved() || !VaporCloud.loaded(level,e.getBlockPos()) || level.getBlockEntity(e.getBlockPos())!=e.physical()) return;
        busy=true;
        try { ConduitEnergy.distribute(e); }
        finally { busy=false; }
    }

    static boolean pump(ConduitEntity e,Direction side,boolean pull) {
        if (!allowed(e,side,pull) || e.pending!=null || !e.pipe().kind.cargo()) return false;
        busy=true;
        try {
            var local=terminal(e,side);
            return local!=null && routes(e).route(e,side,pull,null,e.remaining(),null,false,local)!=null;
        } finally { busy=false; }
    }

    static int drive(ConduitEntity pipe,int limit,DriverFilter filter) {
        if (busy || !pipe.pipe().kind.cargo()) return 0;
        busy=true;
        try { return LogisticsNetwork.transfer(pipe,limit,filter); }
        finally { busy=false; }
    }

    static void retry(ConduitEntity e) {
        if (busy || e.remaining()<=0) return;
        busy=true;
        try {
            int n=0;
            if (e.pulled && e.pipe().kind==Kind.ENERGY) {
                n=ConduitEnergy.external(e,e.origin,true,e.pending.amount(),false,e.fromStorage);
            } else if (e.pulled) {
                var sent=routes(e).route(e,e.origin,true,e.pending,e.pending.amount(),null,false,null);
                if (sent!=null) n=sent.amount();
            } else if (e.mode(e.origin).output()) {
                var target=terminal(e,e.origin);
                if (target!=null) {
                    n=target.put(e.pending.with(Math.min(e.pending.amount(),e.remaining())),false);
                    if (n>0) e.debit(n);
                }
            }
            if (n>0) {
                e.pending=n>=e.pending.amount()?null:e.pending.with(e.pending.amount()-n);
                e.setChanged();
            }
        } finally { busy=false; }
    }

    // 被动接口只访问另一端，主动接口先同时向两端模拟，成功后只走一条路径
    private Parcel route(ConduitEntity root,Direction side,boolean outward,Parcel input,int limit,Object filter,
                         boolean simulate,Terminal local) {
        var origin=root.getBlockPos().relative(side);
        var storage=StorageTransfer.owner(root.getLevel(),origin);
        int grade=input==null?0:input.grade(),next;
        do {
            next=4;
            var ends=find(root,outward,grade);
            int count=ends.size();
            for (int i=0;i<count;i++) {
                int index=(cursor+i)%count;
                var end=ends.get(index);
                // 端口虽然是不同方块，回到同一核心仍是原库存，不能作为另一端或消耗管路额度。
                if (origin.equals(end.position()) || storage!=null && storage.includes(end.position())) continue;
                int max=end.step.limit(limit);
                if (max<=0) continue;
                var remote=end.endpoint();
                if (remote==null || !valid()) continue;
                Terminal source=outward?local:remote;
                Terminal target=outward?remote:local;
                int slots=source==null?1:source.slots();
                Parcel declined=null;
                for (int slot=0;slot<slots;slot++) {
                    var p=source==null?input.with(max):source.preview(slot,max);
                    if (p==null || !p.matches(root.pipe().kind,filter)) continue;
                    int needed=p.grade();
                    if (needed>end.step.rating) {
                        next=Math.min(next,needed);
                        continue;
                    }
                    // 同一端口本次试投中连续出现的等量同组件货物，只试一次拒收
                    if (declined!=null && p.amount()==declined.amount() && p.sample() instanceof ItemStack item
                            && ItemStack.isSameItemSameComponents(item,(ItemStack)declined.sample())) continue;
                    int n=target==null?p.amount():target.put(p,true);
                    if (!valid()) return null;
                    if (n<=0) {
                        declined=p.sample() instanceof ItemStack?p:null;
                        continue;
                    }
                    declined=null;
                    if (simulate) return p.with(n);

                    var sent=deliver(root,side,end,outward,slot,p.with(n),filter,source!=null,target!=null);
                    if (sent==null) continue;
                    if (sent.amount()<=0) return null;
                    cursor=(index+1)%count;
                    return sent;
                }
            }
            grade=next;
        } while (grade<=root.rating());
        return null;
    }

    // 模拟或抽取回调可能切换另一端的能力，提交时重新按原位置和朝向取得接口。
    Parcel deliver(ConduitEntity root,Direction side,End end,boolean outward,int slot,Parcel actual,Object filter,
                   boolean source,boolean target) {
        if (source) {
            var from=outward?terminal(root,side):end.endpoint();
            if (from==null || slot>=from.slots() || !valid()) return null;
            actual=from.withdraw(slot,actual);
            if (actual==null) return null;
        }
        int moved;
        if (!target) moved=actual.amount();
        else if (!valid() || !actual.matches(root.pipe().kind,filter) || actual.grade()>end.step.rating) moved=0;
        else {
            var to=outward?end.endpoint():terminal(root,side);
            moved=to==null || !valid()?0:to.put(actual,false);
        }
        // 外部设备在模拟后缩量时，已抽出的余量随管节保存并优先重试。
        if (source && target && moved<actual.amount()) {
            root.pending=actual.with(actual.amount()-moved);
            root.origin=side;
            root.pulled=outward;
            root.setChanged();
        }
        int charged=source && target?actual.amount():moved;
        if (charged>0) end.step.debit(charged);
        if (moved>0) display(root,side,end,outward,actual.sample(),moved);
        return actual.with(charged);
    }
}
