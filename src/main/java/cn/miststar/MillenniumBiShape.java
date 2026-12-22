package cn.miststar;

import java.util.*;
import static java.lang.Math.*;

final class MillenniumBiShape {
    record V(double x,double y,double z) {
        V around(double a) { return new V(x*cos(a)-y*sin(a),x*sin(a)+y*cos(a),z); }
        V bow(double a) { return new V(x,y*cos(a)+z*sin(a),z*cos(a)-y*sin(a)); }
        V add(double X,double Y,double Z) { return new V(x+X,y+Y,z+Z); }
    }
    record Face(V a,V b,V c,V d,float u,float v,float U,float end) {}
    static final int HIDE=0,PALE=1,SPOTS=2,KEEL=3,BRASS=4,GOLD=5,EYE=6,IRIS=7;
    static final int SCALE=8,WEB=9,EDGES=10,PLATE=11,PIPE=12,THREAD=13,MACHINE=14,VEIN=15;
    private static final int[][] SIDES={{0,2,3,1},{5,7,6,4},{2,6,7,3},{4,0,1,5},{0,4,6,2},{1,3,7,5}};
    private static final double[] ANGLES={-21,35,-39,41,-29,19};
    private static final double[] REACH={2.48,3.05,3.12,2.82,2.28,1.74};
    private static final double[] WIDTH={1.19,1.24,1.15,1,.86,.64};
    private final List<Face> faces=new ArrayList<>(1600);
    private final int phase,bow;
    private int index;
    private MillenniumBiShape(int phase,int bow) {this.phase=phase;this.bow=bow;}
    static List<Face> pose(int phase,int bow) {
        var m=new MillenniumBiShape(phase,bow);
        m.body();
        return List.copyOf(m.faces);
    }
    static double tilt(int bow) {return bow*PI/36;}
    static double swing(int phase,int pair,int bow) {
        return toRadians(ANGLES[pair]+4*sin(PI*phase/8+pair*.83)+(pair%2==0?9:-10)*bow/8.);
    }
    static V fin(int pair,int side,double distance,int phase,int bow) {
        var x=WIDTH[pair]+REACH[pair]*distance;
        var z=-2.88+pair*1.36+distance*.79;
        return new V(x*side,0,z).around(side*swing(phase,pair,bow)).bow(tilt(bow));
    }
    static V spine(double z,int bow) { return new V(0,0,z).bow(tilt(bow)); }

    private void box(int material,double x,double y,double z,double w,double h,double d) {
        part(material,x,y,z,w,h,d,0,0);
    }
    private void part(int material,double x,double y,double z,double w,double h,double d,double spin,double sweep) {
        V[] pts=new V[8];
        for(int k=0;k<8;k++) {
            double X=((k&1)-.5)*w,Y=((k>>1&1)-.5)*h,Z=((k>>2)-.5)*d;
            pts[k]=new V(x+X*cos(sweep)-Z*sin(sweep),y+Y,z+X*sin(sweep)+Z*cos(sweep)).around(spin).bow(tilt(bow));
        }
        for(int j=0;j<6;j++) {
            var f=SIDES[j];
            double uw=j<2?h:d,vh=j<2?w:j<4?w:h;
            int W=(int)min(63,max(1,round(uw*16))),H=(int)min(63,max(1,round(vh*16)));
            int u=(material%4)*64+floorMod(index*13+j*21,65-W),v=(material/4)*64+floorMod(index*19+j*27,65-H);
            faces.add(new Face(pts[f[0]],pts[f[1]],pts[f[2]],pts[f[3]],(u+.1f)/256,(v+.1f)/256,(u+W-.1f)/256,(v+H-.1f)/256));
        }
        index++;
    }
    private void body() {
        // 有棱角的深色背甲和黄褐斑腹从肩部向尾端收窄
        double[] radius={.67,.93,1.15,1.28,1.32,1.26,1.13,1.02,.87,.73,.55,.38,.25};
        for(int k=0;k<radius.length;k++) {
            double r=radius[k],z=-4.875+k*.9375;
            box(HIDE,0,.08,z,r*2,r*1.11,.9375);
            box(HIDE,0,0,z,r*1.24,r*1.17,.929);
            box(KEEL,0,r*.68+.035,z,1.27*r,.27*r,.9375);
            box(SPOTS,0,-.60*r,z,1.42*r,.33*r,.9375);
            for (int s:new int[]{-1,1}) {
                box(PALE,.80*s*r,-.50*r,z,.36*r,.17*r,.934);
                if (k>2 && k<9 && k%2==0) {
                    box(MACHINE,s*r,.035,z-.1,.15,.26,.4);
                    box(VEIN,s*(r+.08),.035,z-.14,.048,.095,.22);
                }
            }
        }
        box(KEEL,0,0,6.61,.33,.3,.76);
        // 细长的金色闭尖与四条相交的棱冠
        box(BRASS,0,0,-5.62,.77,.77,.58);
        box(GOLD,0,0,-6.20,.49,.49,.61);
        box(GOLD,0,0,-6.74,.24,.24,.51);
        for(int i=0;i<4;i++) {
            double a=i*PI/2;
            for(int j=0;j<5;j++) {
                double r=.26+j*.158;
                part(j<2?GOLD:BRASS,r*.71,0,-6.54+.37*j,r*.75,.116,.42,a,0);
                part(j<2?BRASS:PALE,r*1.09,0,-6.53+.37*j,.086,.136,.42,a,0);
            }
        }
        for(int j=0;j<12;j++) {
            double a=PI*(j+.5)/6;
            part(KEEL,.785,0,-4.57,.25,.345,.405,a,0);
            part(EYE,.905,0,-4.61,.18,.275,.28,a,0);
            part(IRIS,.967,0,-4.655,.12,.16,.156,a,0);
        }
        for(int s:new int[]{-1,1}) for(int k=0;k<6;k++) {
            blade(s,k);
            silk(s,k);
        }
    }
    private void blade(int s,int k) {
        double a=s*swing(phase,k,bow),z=-2.88+k*1.36,L=REACH[k],r=WIDTH[k];
        double chord=1.16-.061*k;
        part(KEEL,s*(r-.11),0,z,.53,.38,chord*.87,a,0);
        for (int j=0;j<5;j++) {
            double q=(j+.5)/5,taper=1-.70*q*q;
            double x=s*(r+q*L),f=z+.79*q,w=L/5,h=.16-.071*q,d=taper*chord;
            part(j==0?WEB:SCALE,x,0,f,w,h,d,a,0);
            part(EDGES,x,0,f-d*.5-.032,w,h*.72,.064,a,0);
            if (j<4) part(WEB,x,h*.5+.016,f-.05,w*.95,.032,.105,a,0);
        }
    }
    private void silk(int s,int k) {
        double r=WIDTH[k],z=-2.82+k*1.36,x=s*r*.36,y=-.71*r;
        part(PLATE,x,y,z,.29,.34,.78,s*.14,0);
        for (int j=-1;j<=1;j++) part(PLATE,x+j*.118,y-.18,z+.28+.07*j*j,.139,.112,.69-.12*j*j,s*.14,j*.15);
        x=x*cos(.14)-s*(y-.18)*sin(.14);
        box(PIPE,x,y-.35,z+.53,.103,.41,.113);
        box(PIPE,x,y-.51,z+.68,.09,.094,.29);
        double length=.34+.14*sin(phase*PI/8+k*.67)+.36*bow/8.;
        box(THREAD,x,y-.53-length*.5,z+.78,.059,length+.03,.072);
        part(THREAD,x,y-.535-length,z+1.04,.095,.042,.56,0,.038*s);
    }
}
