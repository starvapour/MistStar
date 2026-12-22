package cn.miststar;

import java.util.*;
import cn.miststar.MoonclackGeometry.*;
import static java.lang.Math.*;

/** Dimensions below in sixteenths. The metal case stays level even when its passenger turns. */
final class MoonclackCase {
    record Face(int layer,V a,V b,V c,V d,float u,float v,float U,float end) {}
    private final List<Face> faces=new ArrayList<>();
    private int index;
    static final double FLOOR=5.5/16,GLASS=14.375/16;
    private MoonclackCase() {}
    static List<Face> shell(int state) {
        var v=new MoonclackCase();
        v.enclose(state);
        return List.copyOf(v.faces);
    }
    static List<Face> body(int stage,int state,boolean detail) {
        var v=new MoonclackCase();
        double phase=stage/32.,t=2*PI*phase;
        var rig=MoonclackGeometry.pose(phase,state==3?0:state==0?.52:1);
        double yaw=.12*sin(t)+(state==2?.19:0),roll=.052*sin(t+.4);
        var anchor=new V(-5.78,.37,7.79);
        for(int j=0;j<rig.size();j++) {
            var b=rig.get(j);
            V[] points=new V[8];
            for(int k=0;k<8;k++) {
                var p=b.corner(k).add(anchor.mul(-1));
                double x=p.x()*cos(roll)-p.y()*sin(roll),y=p.x()*sin(roll)+p.y()*cos(roll);
                var q=new V(x*cos(yaw)+p.z()*sin(yaw),y,p.z()*cos(yaw)-x*sin(yaw)).add(anchor);
                points[k]=q.mul(.01).add(new V(0,detail?-.108:.60,0));
            }
            for(int f=0;f<6;f++) {
                float u=MoonclackGeometry.u(j,f),w=MoonclackGeometry.v(j,f);
                v.faces.add(new Face(0,points[MoonclackGeometry.index(f,0)],points[MoonclackGeometry.index(f,1)],
                        points[MoonclackGeometry.index(f,2)],points[MoonclackGeometry.index(f,3)],
                        (u+.04f)/512,(w+7.96f)/256,(u+7.96f)/512,(w+.04f)/256));
            }
        }
        return List.copyOf(v.faces);
    }

    private void box(int mat,double x,double y,double z,double w,double h,double d) {
        V[] points=new V[8];
        for(int k=0;k<8;k++) points[k]=new V(x+((k&1)-.5)*w,y+(((k>>1)&1)-.5)*h,z+(((k>>2)&1)-.5)*d).mul(1./16);
        for(int j=0;j<6;j++) {
            int W=(int)max(1,round(j<2?h:w)),H=(int)max(1,round(j<4?d:h));
            if(j>=4){int tmp=W;W=H;H=tmp;}
            int u=(mat%4)*32+floorMod(index*17+j*7,33-W),v=(mat/4)*32+floorMod(index*11+j*9,33-H);
            faces.add(new Face(mat==11?2:1,points[MoonclackGeometry.index(j,0)],points[MoonclackGeometry.index(j,1)],
                    points[MoonclackGeometry.index(j,2)],points[MoonclackGeometry.index(j,3)],
                    (u+.05f)/128,(v+.05f)/128,(u+W-.05f)/128,(v+H-.05f)/128));
        }
        index++;
    }
    private void enclose(int state) {
        box(0,0,2.8,0,18,3.6,16);
        box(9,0,4.9,0,18.5,1.2,16.5);
        box(15,0,5.55,0,16,.12,14);
        for(int s:new int[]{-1,1}) {
            box(12,s*7.25,.65,0,3.25,1.3,16.5);
            box(1,s*8.25,9.55,0,1.6,8.4,16.25);
            box(2,s*9.07,8.5,0,.58,6.5,9);
            for(int k=0;k<4;k++)box(4,s*9.44,7.05+k*.95,0,.26,.52,7.1);
            box(1,s*8.45,13.98,0,2.03,1.17,16.25);
            box(0,s*7.23,13.89,0,.43,.89,14.98);
            for(int q:new int[]{-1,1}) {
                box(8,s*8.7,8.13,q*7.23,1.7,11.66,2.03);
                box(3,s*8.74,13.7,q*7.3,1.76,1.96,2.06);
                box(7,s*8.67,14.78,q*7.23,.78,.24,.8);
                box(2,s*8.7,3.1,q*7.22,1.79,2.87,2.13);
                box(12,s*9.67,11.67,q*3.51,1.16,1.1,1.2);
            }
            box(0,s*10.04,11.67,0,.56,.9,7.31);
            box(1,0,9.38,s*7.5,16,8.16,1.76);
            box(1,0,13.94,s*7.35,15.4,1.32,1.93);
            box(0,0,13.9,s*6.24,14,.97,.42);
            box(2,0,8.17,s*8.43,12.14,4.41,.35);
            box(4,0,8.14,s*8.66,10.5,2.69,.27);
            box(8,0,3.48,s*8.16,6.75,1.17,.5);
            for(int q:new int[]{-1,1}) {
                box(7,q*6.35,8.4,s*8.35,.64,3.6,.56);
                box(3,q*5.05,13.6,s*8.24,2.06,1.97,.85);
                box(9,q*5.05,13.52,s*8.72,.94,.94,.23);
            }
            for(int i=0;i<9;i++) {
                double h=new double[]{.53,.71,1.55,.85,.43,.96,1.97,.86,.42}[i];
                box(state==2?5:state==1?3:state==3?10:14,i-4,8.12,s*8.83,.73,h,.16);
            }
            box(0,s*5.81,7.1,0,1.26,3,9.27);
            box(2,s*5.84,8.77,0,1.1,.53,8.81);
            for(int j=0;j<5;j++) box(j==state?5:7,s*5.82,9.1,j*1.43-2.86,.79,.29,.85);
            box(9,s*4.64,8.5,3.87,1.42,6.22,1.61);
            box(4,s*4.64,11.75,3.87,1.59,.61,1.69);
            box(state==2?5:3,s*4.64,12.14,3.87,1.14,.26,1.18);
        }
        // Foot ring fixed to one side, with a separate input plate inside the window.
        box(0,-.925,7.4,1.24,.36,3.67,.43);
        box(3,-.925,9.19,1.24,1.28,.24,.35);
        for(int s:new int[]{-1,1})box(3,-.925+s*.54,9.68,1.24,.19,1.06,.28);
        box(3,-.925,10.14,1.24,1.24,.18,.27);
        box(0,0,9.02,-4.31,5.76,1.1,1.87);
        box(4,0,9.62,-4.25,5.18,.19,1.43);
        for(int j=-2;j<=2;j++)box(state==2?5:7,j*.91,9.77,-4.24,.68,.15,.5);
        box(11,0,14.5,0,14.14,.25,12.14);
    }
}
