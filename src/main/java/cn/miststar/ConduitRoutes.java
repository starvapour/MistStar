package cn.miststar;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

import static cn.miststar.ConduitPorts.*;
import static cn.miststar.Conduits.*;

final class ConduitRoutes {
    private static boolean busy;
    private boolean current=true;
    private final List<List<End>> paths=new ArrayList<>(java.util.Collections.nCopies(4,null));
    private List<Gap> gaps;
    private int cursor;
    private End firstDisplay;
    private int samples;
    private boolean stagger;

    void invalidate() { current=false; }
    boolean valid() { return current; }

    // FULL 票消失后，边缘区块可降级为生成依赖而不卸载实体，恢复时也不会再发 onLoad
    private record Gap(ConduitEntity border,BlockPos beyond) {}

    private void waitFor(ConduitEntity border,BlockPos beyond) {
        if (gaps==null) gaps=new ArrayList<>();
        gaps.add(new Gap(border,beyond));
    }

    private void checkGaps() {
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

    record Step(ConduitEntity node,Step previous,Direction via,boolean wood,int depth) {
        int limit(int requested) {
            for (Step s=this;s!=null && requested>0;s=s.previous) {
                var e=s.node;
                if (e.isRemoved() || !e.getLevel().hasChunkAt(e.getBlockPos())) return 0;
                requested=Math.min(requested,e.remaining());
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
    private void display(ConduitEntity root,Direction side,End end,boolean outward,Object sample,int moved) {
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

    // 每个入口按两个方向分别建最短路树，热介质另行绕开木段，环路在入队时去重
    private List<End> find(ConduitEntity root,boolean outward,boolean hot) {
        int index=(outward?2:0)+(hot?1:0);
        var known=paths.get(index);
        if (known!=null && valid()) return known;
        var result=new ArrayList<End>();
        var seen=new HashSet<BlockPos>();
        var queue=new ArrayDeque<Step>();
        var level=root.getLevel();
        boolean wood=root.pipe().tier==0;
        seen.add(root.getBlockPos());
        if (!wood || !hot) queue.add(new Step(root,null,null,wood,1));
        while (!queue.isEmpty()) {
            Step step=queue.remove();
            var e=step.node;
            if (e.dirty) e.refresh();
            e.watch(this);
            for (var side:SIDES) {
                int bit=1<<side.ordinal();
                if (!(outward?e.mode(side).output():e.mode(side).input())) continue;
                if (crossesChunk(e.getBlockPos(),side)) {
                    var adjacent=e.getBlockPos().relative(side);
                    if (!VaporCloud.loaded(level,adjacent)) {
                        waitFor(e,adjacent);
                        continue;
                    }
                }
                if ((e.links&bit)==0) continue;
                if ((e.ends&bit)!=0) {
                    result.add(new End(step,side));
                    continue;
                }
                var pos=e.getBlockPos().relative(side);
                if (seen.contains(pos) || !level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof ConduitEntity next)
                        || next.isRemoved() || next.pipe().kind!=root.pipe().kind) continue;
                var mode=next.mode(side.getOpposite());
                if (hot && next.pipe().tier==0 || !(outward?mode.input():mode.output())) {
                    // 单向阀可能从环路另一面再次到达，先刷新脏节点以免新树监听到自己的形状更新
                    if (next.dirty) next.refresh();
                    // 热路径也需记录被排除的木段，换成耐热管后立即重算
                    next.watch(this);
                    continue;
                }
                seen.add(pos);
                queue.add(new Step(next,step,side,step.wood || next.pipe().tier==0,step.depth+1));
            }
        }
        paths.set(index,result);
        return result;
    }

    private static boolean allowed(ConduitEntity e,Direction side,boolean inward) {
        return !busy && e.getLevel() instanceof ServerLevel level && level.getServer().isSameThread()
                && !e.isRemoved() && VaporCloud.loaded(level,e.getBlockPos()) && level.getBlockEntity(e.getBlockPos())==e
                && e.remaining()>0
                && (inward?e.mode(side).input():e.mode(side).output());
    }

    private static ConduitRoutes routes(ConduitEntity root) {
        if (root.routes!=null) root.routes.checkGaps();
        if (root.dirty) root.refresh();
        if (root.routes==null || !root.routes.valid()) root.routes=new ConduitRoutes();
        return root.routes;
    }

    static int put(ConduitEntity e,Direction side,Parcel sample,boolean simulate) {
        if (sample.amount()<=0 || !allowed(e,side,true) || !sample.matches(e.pipe().kind,null)) return 0;
        busy=true;
        try {
            var p=routes(e).route(e,side,true,sample,sample.amount(),null,simulate,null);
            return p==null?0:p.amount();
        } finally { busy=false; }
    }

    static Parcel take(ConduitEntity e,Direction side,int amount,Object filter,boolean simulate) {
        if (amount<=0 || !allowed(e,side,false)) return null;
        busy=true;
        try { return routes(e).route(e,side,false,null,amount,filter,simulate,null); }
        finally { busy=false; }
    }

    static boolean pump(ConduitEntity e,Direction side,boolean pull) {
        if (!allowed(e,side,pull) || e.pending!=null) return false;
        busy=true;
        try {
            var local=terminal(e,side);
            return local!=null && routes(e).route(e,side,pull,null,e.remaining(),null,false,local)!=null;
        } finally { busy=false; }
    }

    static void retry(ConduitEntity e) {
        if (busy || e.remaining()<=0) return;
        busy=true;
        try {
            int n=0;
            if (e.pulled) {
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
        boolean hot=input!=null && !input.cold();
        boolean bypass;
        do {
            bypass=false;
            var ends=find(root,outward,hot);
            int count=ends.size();
            for (int i=0;i<count;i++) {
                int index=(cursor+i)%count;
                var end=ends.get(index);
                if (origin.equals(end.position())) continue;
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
                    if (end.step.wood && !p.cold()) {
                        bypass=true;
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

                    // 模拟或抽取回调可能切换另一端的能力，提交时重新按原位置和朝向取得接口
                    Parcel actual=p.with(n);
                    if (source!=null) {
                        var from=outward?terminal(root,side):end.endpoint();
                        if (from==null || slot>=from.slots() || !valid()) continue;
                        actual=from.withdraw(slot,actual);
                    }
                    if (actual==null) continue;
                    int moved;
                    if (target==null) moved=actual.amount();
                    else if (!valid() || !actual.matches(root.pipe().kind,filter) || end.step.wood && !actual.cold()) moved=0;
                    else {
                        var to=outward?end.endpoint():terminal(root,side);
                        moved=to==null || !valid()?0:to.put(actual,false);
                    }
                    // 外部设备在模拟后缩量时，已抽出的余量随管节保存并优先重试
                    if (local!=null && moved<actual.amount()) {
                        root.pending=actual.with(actual.amount()-moved);
                        root.origin=side;
                        root.pulled=outward;
                        root.setChanged();
                    }
                    int charged=local==null?moved:actual.amount();
                    if (charged<=0) return null;
                    end.step.debit(charged);
                    cursor=(index+1)%count;
                    if (moved>0) display(root,side,end,outward,actual.sample(),moved);
                    return actual.with(charged);
                }
            }
            if (hot || root.pipe().tier==0) break;
            hot=true;
        } while (bypass);
        return null;
    }
}
