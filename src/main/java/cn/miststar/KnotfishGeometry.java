package cn.miststar;

import net.minecraft.util.Mth;

final class KnotfishGeometry {
    static final int COUNT=15;
    static final float SCALE=.0125f;
    // 中间九节收拢为环，颈部从上方越过尾柄，头和尾向不同方向探出
    private static final float[] KNOT={-104,-119,-139,-160,-120,-80,-40,0,40,80,120,160,190,175,132};
    private final float[] x=new float[COUNT+1],y=new float[COUNT+1],z=new float[COUNT+1];
    private final float[] sin=new float[COUNT],cos=new float[COUNT];
    private final float[] rimX=new float[COUNT+1],rimZ=new float[COUNT+1];
    private final float[] run=new float[COUNT];
    float flutter,probe,tail;

    static int length(int i) { return i==0?6:4; }
    static int width(int i) { return i==0?4:i<8?3:i<14?2:1; }
    static int height(int i) { return Math.max(2,width(i)); }

    private static float smooth(float x) {
        x=Mth.clamp(x,0,1);
        return x*x*(3-2*x);
    }

    void pose(float wrap,float tick,float motion) {
        float coil=smooth(wrap);
        float wave=tick*Mth.TWO_PI/128;
        float lift=smooth(1.5f*wrap);
        flutter=(.5f+.5f*Mth.cos(wave))*motion*(1-coil);
        tail=.64f+.75f*(1-coil)+.25f*flutter;
        probe=.5f+.5f*Mth.sin(2*wave);
        for (int i=0;i<=COUNT;i++) {
            float rise=2.08f-4.12f*smooth((i-4)/6f);
            y[i]=1.612f+rise*lift+.55f*motion*(1-lift)*Mth.sin(wave-.48f*i);
        }
        x[0]=z[0]=0;
        for (int i=0;i<COUNT;i++) {
            float motionAngle=(.49f+.035f*i)*Mth.sin(wave-.55f*i)+.032f*(i-7);
            float angle=Mth.lerp(coil,-18.7f*Mth.DEG_TO_RAD+motionAngle*motion,KNOT[i]*Mth.DEG_TO_RAD);
            sin[i]=Mth.sin(angle);
            cos[i]=Mth.cos(angle);
            float h=y[i+1]-y[i],d=length(i);
            run[i]=Mth.sqrt(d*d-h*h);
            x[i+1]=x[i]+run[i]*sin[i];
            z[i+1]=z[i]-run[i]*cos[i];
        }
        // 每个转角共用同一条斜接边，内外侧都保留方形截面
        float radius=5.494955f; // 边长 4 的正九边形内切半径
        float midX=(x[7]+x[8])*.5f+radius*smooth(2*wrap)/Math.max(.5f,coil);
        float midZ=(z[7]+z[8])*.5f;
        for (int i=0;i<=COUNT;i++) {
            x[i]-=midX;
            z[i]-=midZ;
            int a=Math.max(i-1,0),b=Math.min(i,COUNT-1);
            float div=1+cos[a]*cos[b]+sin[a]*sin[b];
            rimX[i]=(cos[a]+cos[b])/div;
            rimZ[i]=(sin[a]+sin[b])/div;
        }
    }

    void vertex(org.joml.Vector3f p,int i,float side,float down,float along,boolean joint) {
        if (joint) {
            int k=along==0?i:i+1;
            p.set(x[k]+side*rimX[k],y[k]-down,z[k]+side*rimZ[k]);
        } else {
            float t=along/length(i);
            p.set(x[i]+side*cos[i]+t*run[i]*sin[i],Mth.lerp(t,y[i],y[i+1])-down,z[i]+side*sin[i]-t*run[i]*cos[i]);
        }
        p.mul(SCALE);
    }
}
