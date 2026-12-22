package cn.miststar;

import java.util.*;
import java.util.function.BiConsumer;
import net.minecraft.core.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

// 自然生长、羽毛与图鉴共用同一套逐格树形
final class Crown {
    private final Map<BlockPos,BlockState> wood=new LinkedHashMap<>();
    private final Set<BlockPos> leaves=new LinkedHashSet<>();
    private final BlockState log,leaf;
    Crown(String id) {
        this(Shore.block(id+"_log").defaultBlockState(),Shore.block(id+"_leaves").defaultBlockState());
    }
    Crown(BlockState log,BlockState leaf) {
        this.log=log;
        this.leaf=leaf;
    }
    void trunk(BlockPos p,int height) {
        for(int i=0;i<height;i++) wood.put(p.above(i),log);
    }
    void special(BlockPos p,BlockState state) { wood.put(p,state); }
    void branch(BlockPos p,Direction d,int length) {
        for(int i=1;i<=length;i++) wood.put(p.relative(d,i),log.setValue(RotatedPillarBlock.AXIS,d.getAxis()));
    }
    void disc(BlockPos p,int radius,int trim) {
        for(int x=-radius;x<=radius;x++) for(int z=-radius;z<=radius;z++)
            if (Math.abs(x)+Math.abs(z)<=2*radius-trim) leaves.add(p.offset(x,0,z));
    }
    void foliage(BlockPos p) { leaves.add(p); }

    void ordinary(BlockPos p,String id,int form) {
        boolean light=id.equals(Grove.LIGHT);
        int height=(light?10:7)-(form==0?0:form==1?2:1);
        int bend=form==2?1:0;
        trunk(p,height-2);
        if (id.equals(Grove.MOON)) for (int i=0;i<height-2;i++) special(p.above(i),Heartbind.section(i+1));
        var joint=p.above(height-3);
        if (bend>0) branch(joint,Direction.EAST,1);
        var top=joint.east(bend).above(2);
        trunk(top.below(),2);
        for(var d:Direction.Plane.HORIZONTAL) {
            int reach=form==1 || light?2:1;
            var fork=top.below(d.getAxis()==Direction.Axis.X?1:2);
            if (bend==1 && fork.getY()==joint.getY() && d==Direction.WEST) continue;
            branch(fork,d,reach);
            if (light) {
                var end=fork.relative(d,reach);
                disc(end.above(),1,1);
                disc(end,1,0);
                foliage(end.below());
                foliage(end.below(2));
            }
        }
        disc(top.below(2),2,1);
        disc(top.below(),form==1?3:2,form==1?2:0);
        disc(top,2,1);
        disc(top.above(),1,0);
        if(form!=1) disc(top.above(2),1,1);
    }

    private void column(int x,int y,int z,int radius) {
        for (int i=-radius;i<=radius;i++) for(int j=-radius;j<=radius;j++)
            if (i*i+j*j<=radius*radius+1) wood.put(new BlockPos(x+i,y,z+j),log);
    }
    private void tuft(BlockPos center,int radius) {
        for(int dy=-2;dy<=2;dy++) {
            int r=radius-Math.abs(dy);
            for(int x=-r;x<=r;x++) for(int z=-r;z<=r;z++) {
                var q=center.offset(x,dy,z);
                if (x*x+z*z<=r*r+1 && Math.abs(q.getX())<=22 && Math.abs(q.getZ())<=22) foliage(q);
            }
        }
    }

    void ancestor() {
        // 主干从九格根盘逐层收束，八道拱撑保留柱间通道
        for (int y=0;y<110;y++) column(0,y,0,y<9?4:y<40?3:y<75?2:y<100?1:0);
        for(int arm=0;arm<8;arm++) {
            double a=arm*Math.PI/4;
            for(int y=0;y<=29;y++) {
                double r=10-8*Math.pow(y/29.,1.8);
                column((int)Math.round(Math.cos(a)*r),y,(int)Math.round(Math.sin(a)*r),1);
            }
        }
        // 主枝交错上扬，以横向原木连接每一个转折，枝端托住相邻的叶团
        for(int tier=0;tier<5;tier++) {
            int rays=12-tier;
            for(int i=0;i<rays;i++) {
                double a=i*Math.PI*2/rays+tier*.46;
                var v=new BlockPos(0,48+tier*12+i%3*2,0);
                int length=new int[]{19,21,18,14,8}[tier]-i%3;
                for(int n=1;n<=length;n++) {
                    int x=(int)Math.round(Math.cos(a)*n),z=(int)Math.round(Math.sin(a)*n);
                    if (x!=v.getX()) {
                        v=new BlockPos(x,v.getY(),v.getZ());
                        wood.put(v,log.setValue(RotatedPillarBlock.AXIS,Direction.Axis.X));
                    }
                    if (z!=v.getZ()) {
                        v=new BlockPos(x,v.getY(),z);
                        wood.put(v,log.setValue(RotatedPillarBlock.AXIS,Direction.Axis.Z));
                    }
                    if (n%2==1 || n<=4) {
                        v=v.above();
                        wood.put(v,log);
                    }
                    if (n<length/2) wood.put(v.below(),log);
                    if (n>=length/3 && (n%4==0 || n==length)) {
                        tuft(v.above(),4);
                        var side=Direction.fromYRot(Math.toDegrees(a)+(i%2==0?0:180));
                        branch(v,side,2);
                        tuft(v.relative(side,2),3);
                    }
                }
            }
        }
        tuft(new BlockPos(0,109,0),5);
    }

    void send(BiConsumer<BlockPos,BlockState> put) {
        wood.forEach(put);
        // 从原木向外计算六面距离，生成时即排除悬空叶片
        leaves.removeAll(wood.keySet());
        Collection<BlockPos> edge=wood.keySet();
        for(int n=1;n<=6 && !edge.isEmpty();n++) {
            var next=new ArrayList<BlockPos>();
            for(var p:edge) for(var d:Direction.values()) {
                var q=p.relative(d);
                if (!leaves.remove(q)) continue;
                put.accept(q,leaf.setValue(LeavesBlock.DISTANCE,n));
                next.add(q);
            }
            edge=next;
        }
    }
}
