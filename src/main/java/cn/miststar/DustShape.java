package cn.miststar;

import java.util.*;
import static java.lang.Math.*;
import static cn.miststar.FractalVeilDustGeometry.*;

final class DustShape {
    private DustShape() {}
    private record Speck(double x,double y,double z,double radius,int color,int alpha,Layer layer) {}
    interface Sink { void mark(float x,float y,float z,float radius,int color,int alpha,boolean halo); }
    private static final List<Speck> VEIL=sample(false),BODY=sample(true);
    private static final double[][] PORES={{-.54,.37,-.74},{.46,-.25,-.85},{.76,.58,.26},{-.8,-.33,.5}};

    // 一次抽样保留母包的光絮与三个环器，避免每帧重新排列上万个光点
    private static List<Speck> sample(boolean core) {
        var marks=frame(core,0,0,false,false,0,core?0:.17);
        var out=new ArrayList<Speck>();
        var index=new int[4];
        for (var m:marks) {
            int step=switch(m.layer()) {
                case GRAIN -> 9;
                case SILK -> core?2:1;
                case DUST -> core?3:4;
                case MIST -> core?4:2;
            };
            boolean ring=core && m.layer()==Layer.SILK && m.rgb()==0xbbddff;
            if (!ring && index[m.layer().ordinal()]++%step!=0) continue;
            double k=core?.21:.146;
            double radius=m.width()*k*(m.layer()==Layer.MIST?.61:ring?.66:m.layer()==Layer.SILK?.77:1.04);
            out.add(new Speck(k*m.x(),k*m.y(),k*m.z(),radius,m.rgb(),m.alpha(),m.layer()));
        }
        return List.copyOf(out);
    }

    static void draw(double age,double exposed,double close,boolean distant,Sink sink) {
        double pulse=age*PI/24;
        if (exposed<1) field(sink,VEIL,pulse,1-exposed,close,distant,false);
        if (exposed<=0) return;
        field(sink,BODY,pulse,exposed,0,distant,true);
        // 椭球外层为断续纤维，保持孔洞周围透明
        for (int j=0;j<5;j++) {
            double a=j*PI/5+.17;
            for (int i=0;i<148;i+=distant?2:1) {
                if ((i+3*j)%31>26) continue;
                double t=2*PI*i/148,twist=a+.21*sin(t*3+.08*pulse);
                double x=.82*cos(t),y=.5*sin(t)*cos(twist),z=.52*sin(t)*sin(twist);
                if (!pore(x,y,z)) put(sink,x,y,z,.016,0x86dce9,exposed*(97+39*sin(t*4+pulse)),false);
            }
        }
        // 四处开孔各有独立的逸气相位
        for (int j=0;j<PORES.length;j++) {
            double[] n=PORES[j];
            double x=n[0]*.82,y=n[1]*.5,z=n[2]*.52;
            for (int i=0;i<10;i++) {
                double t=i*.2*PI;
                put(sink,x+.072*cos(t),y+.055*sin(t),z-.04*cos(t),.019,0xc2e7ff,156*exposed,false);
            }
            for (int i=0;i<9;i++) {
                double t=(age/46+i/9.+j*.17)%1;
                put(sink,x*(1+.54*t)+.03*sin(t*8+j),y*(1+.54*t)+.07*t,z*(1+.54*t),
                        .064+.094*t,0x8cbeff,70*(1-t)*exposed,true);
            }
        }
    }
    private static void field(Sink sink,List<Speck> source,double pulse,double strength,double close,boolean distant,boolean core) {
        int index=0;
        for (var m:source) {
            if (distant && ++index%3!=0) continue;
            double x=m.x,y=m.y,z=m.z,w=m.radius,a=m.alpha;
            int color=m.color;
            if (m.layer==Layer.GRAIN) {
                if (close<=0) continue;
                a=110*close;
                w*=1.4;
            } else {
                double t=pulse+x*8.5-y*5.4+z*3.2;
                if (m.layer==Layer.SILK) {
                    double crest=.5+.5*cos(t);
                    a+=70*crest*crest*crest;
                    if (!core && crest>.86) color=0xe0f7ff;
                    if (core) {
                        z+=.019*sin(t*2);
                        y+=.013*sin(t*1.5);
                    }
                }
                a*=1-close*.88;
                if (!core) {
                    double shrink=.34+.66*strength;
                    x*=shrink;
                    y*=shrink;
                    z*=shrink;
                } else if (m.layer==Layer.DUST && pore(x,y,z)) a=0;
            }
            put(sink,x,y,z,w*(distant?1.68:1),color,a*strength,m.layer==Layer.MIST);
        }
    }
    private static boolean pore(double x,double y,double z) {
        for (double[] n:PORES) {
            double i=x-.82*n[0],j=y-.5*n[1],k=z-.52*n[2];
            if (i*i+j*j+k*k<.005) return true;
        }
        return false;
    }
    private static void put(Sink sink,double x,double y,double z,double r,int color,double a,boolean halo) {
        // 束末端渐隐，任何相机方向的四角都留在一只来客的净空内
        double limit=min(1.394-hypot(x,z),.927-abs(y));
        r=min(r,limit*.70);
        if (r>.003 && a>=1) sink.mark((float)x,(float)y,(float)z,(float)r,color,(int)min(255,round(a)),halo);
    }
}
