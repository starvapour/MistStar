package cn.miststar;

import java.util.*;
import static java.lang.Math.*;

/** Interpretive anatomy. Coordinates are 1/32 of a block. +Y up, -Z forward. */
final class EchoMoteShape {
    record V(double x,double y,double z) {}
    record Quad(V a,V b,V c,V d,float u,float v,float U,float V) {}
    private static final int[][] F={{0,2,3,1},{5,7,6,4},{2,6,4,0},{7,3,1,5},{4,5,1,0},{2,3,7,6}};
    private static final int SHADOW=0,MANTLE=1,SPINE=2,RIM=3,LINING=4,SEAM=5,PALE=6,RETURN=7;
    private final List<Quad> out=new ArrayList<>(390);
    private final double t,spread;
    private int side,serial;
    private double angle;
    private EchoMoteShape(int frame,int opening) {
        t=(frame&63)*PI/32;
        spread=max(0,min(8,opening))/8.;
    }
    static List<Quad> pose(int frame,int opening) {
        var rig=new EchoMoteShape(frame,opening);
        rig.body();
        return List.copyOf(rig.out);
    }
    private V vertex(double x,double y,double z) {
        if (side!=0) {
            double reach=z+1.65;
            double lateral=x-side*2.26;
            x=side*2.26+lateral*cos(angle)-side*reach*sin(angle);
            z=-1.65+reach*cos(angle)+side*lateral*sin(angle);
            y+=max(0,-reach)*(.049*sin(t+side*.4)+.078*spread);
        } else if (z>1) {
            double arm=z-1;
            x+=arm*.124*sin(t*2-arm*.38);
            y+=arm*.081*cos(t-arm*.41);
        }
        double tilt=.08*sin(t+.72);
        return new V((x*cos(tilt)-y*sin(tilt))/32, .15625+(y*cos(tilt)+x*sin(tilt))/32,z/32);
    }
    private void box(double cx,double cy,double cz,double w,double h,double l,int material) {
        V[] corners=new V[8];
        for(int i=0;i<8;i++)corners[i]=vertex(cx+((i&1)-.5)*w,cy+((i>>1&1)-.5)*h,cz+((i>>2&1)-.5)*l);
        for(int i=0;i<6;i++) {
            var f=F[i];
            double a=i<2?h:i<4?l:w,b=i<2?w:i<4?h:l;
            float u=(float)(material*8+.04),v=(float)(((serial*3+i)%8)*8+.04);
            out.add(new Quad(corners[f[0]],corners[f[1]],corners[f[2]],corners[f[3]],
                    u/64,v/64,(float)(u+max(.9,min(7.9,a-.08)))/64,(float)(v+max(.9,min(7.9,b-.08)))/64));
        }
        serial++;
    }
    private void body() {
        // Staggered mantle plates over a dark elastic keel.
        box(0,0,-.4,5.5,4.6,7.6,SHADOW);
        box(0,-.36,-3.62,3.2,3,3.1,LINING);
        box(0,.09,-5.08,1.7,1.7,1.08,spread>.6?RETURN:SEAM);
        box(0,-2.04,-1.2,3.95,1.38,4.8,MANTLE);
        for(int i=0;i<5;i++) {
            double z=-2.68+1.94*i;
            double w=new double[]{5.04,6.27,5.38,4.09,2.62}[i];
            double y=new double[]{.78,1.02,.8,.36,.12}[i];
            box(0,y,z,w,3.1-i*.17,2.08,i%2==0?MANTLE:SPINE);
            box(0,y+1.6-i*.078,z-.4,w*.69,.77,1.37,i<2?SPINE:MANTLE);
            for(int s:new int[]{-1,1}) {
                box(s*(w*.5-.03),y-.87,z,1.02,2.91-i*.26,1.82,i==1?RIM:MANTLE);
                if(i<3)box(s*(w*.5+.41),y-.66,z-.38,.63,.72,1.06,i==1?PALE:SEAM);
            }
        }
        box(0,-.59,4.52,2.9,2.01,3.55,SHADOW);
        box(0,-.09,6.04,2.11,2.18,2.36,MANTLE);
        box(0,-.21,7.46,1.2,1.2,1.55,RIM);
        for(int s:new int[]{-1,1}) {
            side=s;
            angle=.13+.052*sin(t+s*.17)+.69*spread;
            // Two independently flexing folded receivers. Their warm lining is exposed by opening.
            box(s*2.42,.03,-2.55,1.74,3.44,2.66,SHADOW);
            box(s*3.11,.23,-4.46,1.69,4.6,3.88,MANTLE);
            box(s*3.52,.36,-4.31,1.23,3.32,2.91,RIM);
            box(s*3.03,.16,-6.52,1.51,3.56,2.38,SPINE);
            box(s*2.14,.18,-7.43,2.26,2.28,1.63,RIM);
            box(s*1.35,.31,-6.99,1.18,1.26,1.65,PALE);
            box(s*1.98,.16,-4.33,1.12,2.82,2.72,LINING);
            box(s*1.78,.11,-5.82,.83,2.29,1.56,spread>.5?RETURN:SEAM);
            for(int k=0;k<3;k++) {
                box(s*4.02,.63-k*.79,-4.53+.24*k,.69,.46,1.8,k==1?PALE:SPINE);
                box(s*1.45,.97-k*.77,-4.81+.16*k,.49,.43,1.11,spread>.35?RETURN:RIM);
            }
        }
    }
}
