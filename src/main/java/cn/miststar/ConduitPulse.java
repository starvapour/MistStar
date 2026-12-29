package cn.miststar;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

import static cn.miststar.Conduits.*;

// 一条成功交付的轨迹同时点亮沿途各段，接臂只保留最后一次采样，不排队播放
final class ConduitPulse {
    private static final int HOLD=16, FADE=8;
    private final long[] until=new long[6];
    private final float[] strength;
    private int outgoing,joins;
    private long first=Long.MIN_VALUE;
    final ConduitGlass.Lane corner;
    private ConduitGlass.Lane adjacent;

    ConduitPulse(ConduitEntity lane) {
        corner=ConduitGlass.Lane.of(lane);
        strength=lane.pipe().kind==Kind.ENERGY?new float[6]:null;
    }

    void receive(Direction in,Direction out,long now,float amount,int rate,ConduitPulse previous) {
        if (first==Long.MIN_VALUE || retired(now)) first=now;
        int entry=in.getOpposite().ordinal(),exit=out.ordinal();
        joins&=~(1<<entry|1<<exit);
        // 只在单管这一侧收束到复合管的对应角落，无需在渲染时查询邻居
        if (previous!=null) {
            if (corner==null && previous.corner!=null) {
                joins|=1<<entry;
                adjacent=previous.corner;
            } else if (corner!=null && previous.corner==null) {
                previous.joins|=1<<in.ordinal();
                previous.adjacent=corner;
            }
        }
        if (strength!=null) {
            outgoing=outgoing&~(1<<entry)|1<<exit;
            float load=(float)Math.sqrt(Math.clamp(amount/rate,0f,1f));
            sample(entry,load,now);
            sample(exit,load,now);
        }
        until[entry]=until[exit]=now+HOLD+FADE;
    }

    private boolean retired(long now) {
        for (long tick:until) if (tick>now) return false;
        return true;
    }

    private void sample(int i,float load,long now) {
        strength[i]=until[i]<=now?load:strength[i]+.4f*(load-strength[i]);
    }

    int mask(ConduitEntity pipe,BlockState body,double now) {
        if (pipe.rate()==0 || pipe.opaque()) return 0;
        int mask=0;
        for (int i=0;i<6;i++) if (until[i]>now && body.getValue(LINKS[i])) mask|=1<<i;
        return mask&~pipe.disconnectedMask();
    }

    boolean active(ConduitEntity pipe,double now) {
        return Integer.bitCount(mask(pipe,pipe.getBlockState(),now))>=2;
    }

    // 同一支路的短时断续供给在保持期内不重播亮起动画
    float fade(int mask,double now) {
        long end=0;
        for (int i=0;i<6;i++) if ((mask&1<<i)!=0) end=Math.max(end,until[i]);
        return (float)Math.clamp(Math.min((now-first+1)/4,(end-now)/FADE),0,1);
    }

    boolean outward(int i) { return (outgoing&1<<i)!=0; }
    float power(int i) { return strength[i]; }
    boolean straight(int mask) { return (mask==3 || mask==12 || mask==48) && (mask&joins)==0; }
    ConduitGlass.Lane target(int i) { return (joins&1<<i)==0?corner:adjacent; }
}
