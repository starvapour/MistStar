package cn.miststar;

import java.util.LinkedHashMap;
import net.minecraft.core.BlockPos;

// 机组和网线窄段各自分摊带宽，只统计上刻真正申请的核心，空闲机器没有预留份额
// 预算外的余数轮流分配，避免多个负载因区块刻顺序固定而永久饿死
final class ComputeShare {
    private static final class Claim {
        int demand,used,limit=Integer.MAX_VALUE;
    }

    private long tick=Long.MIN_VALUE;
    private BlockPos first;
    private int firstRequest;
    private LinkedHashMap<BlockPos,Claim> requests;

    private void divide(long now,int capacity) {
        requests.values().removeIf(c->c.demand==0);
        if (requests.size()<2) {
            requests=null;
            return;
        }
        long total=0;
        for (var c:requests.values()) total+=c.demand;
        // 反转刻序的低位，使相邻两刻的取整方向交替，非等额申请也能分到不足一单位的份额
        double offset=Integer.toUnsignedLong(Integer.reverse((int)now))*0x1.0p-32;
        long prefix=0;
        int previous=0;
        for (var c:requests.values()) {
            prefix+=c.demand;
            int next=(int)(capacity*((double)prefix/total)+offset);
            c.limit=total>capacity?next-previous:Integer.MAX_VALUE;
            c.demand=c.used=0;
            previous=next;
        }
    }

    int allow(long now,BlockPos core,int requested,int capacity) {
        if (tick!=now) {
            if (now!=tick+1) requests=null;
            else if (requests!=null) divide(now,capacity);
            tick=now;
            first=core;
            firstRequest=requested;
        }
        if (requests==null) {
            if (core.equals(first)) {
                firstRequest=Math.max(firstRequest,requested);
                return requested;
            }
            // 单机独占的长线路无需为每段分配映射表
            requests=new LinkedHashMap<>();
            var claim=new Claim();
            claim.demand=firstRequest;
            requests.put(first,claim);
        }
        var claim=requests.computeIfAbsent(core,k->new Claim());
        claim.demand=Math.max(claim.demand,requested);
        return Math.min(requested,Math.max(0,claim.limit-claim.used));
    }

    void debit(BlockPos core,int moved) {
        if (requests!=null) requests.get(core).used+=moved;
    }
}
