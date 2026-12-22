package cn.miststar;

import java.util.List;
import java.util.ArrayList;

/** Silver apparition. Y up, nose -Z. Phase in cycles. Positions are in model units. */
public final class MercuryWingButterflyGeometry {
    private MercuryWingButterflyGeometry(){}
    public static final double UNIT = 1.0 / 64;
    public record V(double x, double y, double z) {
        V sub(V v){return new V(x-v.x,y-v.y,z-v.z);}
        V cross(V v){return new V(y*v.z-z*v.y,z*v.x-x*v.z,x*v.y-y*v.x);}
        double dot(V v){return x*v.x+y*v.y+z*v.z;}
        V norm(){double k=1/Math.sqrt(dot(this));return new V(x*k,y*k,z*k);}
    }
    public record P(V v, double u, double t){}
    public record Face(int part, P a, P b, P c, V normal) {
        public P at(int index){return switch(index){case 0 -> a;case 1 -> b;default -> c;};}
    }

    private static void tri(List<Face> out, int id, V inside, P a, P b, P c){
        V n=b.v.sub(a.v).cross(c.v.sub(a.v));
        if(n.dot(inside.sub(a.v))>0){
            P t=b;b=c;c=t;
            n=b.v.sub(a.v).cross(c.v.sub(a.v));
        }
        out.add(new Face(id,a,b,c,n.norm()));
    }

    // Eight polished sectors meeting a low crown. The root is clipped inside the spindle.
    private static final double[][] RIM={{.42,-1.1},{4.2,-3.1},{9.8,-6.1},{8,-1.9},
        {6.7,1.15},{5,5.12},{2.38,2.25},{.42,.1}};
    private static P facet(int side, double cos, double sin, double x, double y, double z, int tile){
        double u=(tile%8*32+1.5+2.92*x)/256;
        double t=(tile/8*32+1.5+2.52*(z+6.1))/128;
        return new P(new V(side*(.42+(x-.42)*cos-y*sin),(x-.42)*sin+y*cos,z),u,t);
    }
    private static void wing(List<Face> out,int side,double c,double s){
        V inside=facet(side,c,s,4.9,0,-.94,0).v;
        for(int i=0;i<8;i++){
            double[] a=RIM[i],b=RIM[(i+1)%8];
            for(int sign:new int[]{1,-1}){
                int tile=i+(sign==1?0:8);
                var top=facet(side,c,s,4.9,sign==1?.88:-.53,-.94,tile);
                var inA=facet(side,c,s,4.9+.905*(a[0]-4.9),sign*.166,-.94+.905*(a[1]+.94),tile);
                var inB=facet(side,c,s,4.9+.905*(b[0]-4.9),sign*.166,-.94+.905*(b[1]+.94),tile);
                tri(out,side,inside,top,inA,inB);
                int rim=tile+16;
                var A=facet(side,c,s,a[0],0,a[1],rim);
                var B=facet(side,c,s,b[0],0,b[1],rim);
                var U=new P(inA.v,inA.u,inA.t+.5);
                var W=new P(inB.v,inB.u,inB.t+.5);
                tri(out,side,inside,A,B,W);
                tri(out,side,inside,W,U,A);
            }
        }
    }
    private static V point(double r,double z,int i){
        double a=(i%8)*Math.PI/4;
        return new V(Math.cos(a)*r,Math.sin(a)*r*.885,z);
    }
    private static P silver(V v,int i){
        return new P(v,((i%8)*32+1.5)/256,126.5/128);
    }
    private static void spindle(List<Face> out){
        V o=new V(0,0,0);
        double[] z={-3.42,-2.28,-1.22,.35,1.76,3.95};
        double[] r={0,.55,.91,.86,.51,0};
        for(int i=0;i<8;i++)for(int j=0;j<5;j++){
            int k=(i+(j==0?1:j==4?7:0))%8;
            var a=silver(point(r[j],z[j],i),k);
            var b=silver(point(r[j],z[j],i+1),k);
            var c=silver(point(r[j+1],z[j+1],i+1),k);
            var d=silver(point(r[j+1],z[j+1],i),k);
            if(j>0)tri(out,0,o,a,b,c);
            if(j<4)tri(out,0,o,c,d,a);
        }
    }
    public static final double LIFT=.80535*UNIT;
    public record Mark(double x,double y,double size,int u,int v){}
    public static Mark speck(int i,double age){
        int type=i%3;
        double phase=(age*.028+i*.392)%1;
        double x=(i-4)*.042+.012*Math.sin(age*.12+i*3.3);
        double y=-.019-.084*phase-.007*Math.sin(2*i);
        return new Mark(x,y,type==1?.036:.048,type==0?9:type==1?1:5,type==2?9:2);
    }
    public static double degrees(double cycles,double fold){
        double flying=21-18*Math.cos((cycles%1)*2*Math.PI);
        return flying+(78-flying)*fold;
    }
    public static List<Face> pose(double cycles){
        return pose(cycles,0);
    }
    public static List<Face> pose(double cycles,double fold){
        if(!Double.isFinite(cycles))throw new IllegalArgumentException("cycles");
        return poseAtDegrees(degrees(cycles,fold));
    }
    public static List<Face> poseAtDegrees(double degrees){
        var out=new ArrayList<Face>(160);
        double angle=Math.toRadians(degrees);
        double c=Math.cos(angle),s=Math.sin(angle);
        spindle(out);
        wing(out,-1,c,s);
        wing(out,1,c,s);
        return List.copyOf(out);
    }
}
