package cn.miststar;

import java.util.*;
import static java.lang.Math.*;

final class SkybridgeShape {
    record V(double x,double y,double z) {}
    record Quad(V a,V b,V c,V d,float u,float v,float U,float V) {}
    static final double LIFT_W=.285,LIFT_J=.24;
    private static final int[][] F={{0,2,3,1},{5,7,6,4},{2,6,4,0},{7,3,1,5},{4,5,1,0},{2,3,7,6}};
    private static V map(double x,double y,double z,boolean w) {
        return new V(x/16,(w?LIFT_W:LIFT_J)-y/16,z/16);
    }
    private static V map(CloudWeaverGeometry.P p) { return map(p.x(),p.y(),p.z(),true); }
    static List<Quad> pose(boolean w,int phase,int sweep) {
        double turns=(phase&63)/64.,angle=turns*PI*2;
        List<Quad> result=new ArrayList<>(w?384:540);
        if (w) for (var f:CloudWeaverGeometry.pose(turns)) {
            result.add(new Quad(map(f.d()),map(f.c()),map(f.b()),map(f.a()),
                (f.u()+.015f)/256,(f.v()+f.h()-.015f)/256,(f.u()+f.w()-.015f)/256,(f.v()+.015f)/256));
        }
        double fold=clamp(sweep,0,8)/8.;
        for (var p:w?SkybridgeParts.WEAVER:SkybridgeParts.GLIDER) {
            V[] corners=new V[8];
            for (int i=0;i<8;i++) {
                double x=p[0]+(i&1)*p[3],y=p[1]+(i>>1&1)*p[4],z=p[2]+(i>>2&1)*p[5];
                if (w) {
                    double wing=p[2]<-5 || p[2]>=14?0:max(0,abs(x)-4);
                    double tail=p[2]>=6?max(0,z-6):0;
                    x+=tail*.19*sin(angle-.8);
                    y+=wing*(.245*sin(angle)-.06)+tail*.17*sin(angle+.8);
                    z+=max(0,wing-4)*.09*cos(angle);
                } else if (p[6]!=0) {
                    double arm=max(0,abs(x)-3);
                    x-=p[6]*arm*fold*.63;
                    y+=arm*(.11*sin(angle)+.125*fold);
                    z+=arm*.49*fold;
                } else if (p[2]>=8 && p[1]<-1) {
                    x+=max(0,-y-1.4)*(.18*sin(angle)-.16*fold);
                }
                corners[i]=map(x,y,z,w);
            }
            for (int k=0;k<6;k++) {
                var a=F[k];
                float u=(float)p[7+k*2],v=(float)p[8+k*2];
                float width=(float)(k<2?p[4]:k<4?p[5]:p[3]),height=(float)(k<2?p[3]:k<4?p[4]:p[5]);
                // Faces 0 and 1 run along Y then X. The atlas gives these islands their original XY orientation.
                if (k<2) {
                    result.add(new Quad(corners[a[0]],corners[a[3]],corners[a[2]],corners[a[1]],
                            (u+.015f)/256,(v+.015f)/256,(u+height-.015f)/256,(v+width-.015f)/256));
                } else result.add(new Quad(corners[a[0]],corners[a[1]],corners[a[2]],corners[a[3]],
                        (u+.015f)/256,(v+.015f)/256,(u+width-.015f)/256,(v+height-.015f)/256));
            }
        }
        return List.copyOf(result);
    }
}
