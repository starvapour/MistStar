package cn.miststar;
import java.util.ArrayList;
import java.util.List;

/** Independent visual surface, not an entity, scale claim, movement or behavior implementation. */
public final class EchoBasinWhaleGeometry {
    private EchoBasinWhaleGeometry(){}
    public static final float VISUAL_SCALE=1.70f, ADULT_SCALE=1.35f;
    private static final double TAU=2*Math.PI;
    public record Vec(double x,double y,double z) {
        public Vec add(Vec q){return new Vec(x+q.x,y+q.y,z+q.z);}
        public Vec sub(Vec q){return new Vec(x-q.x,y-q.y,z-q.z);}
        public Vec mul(double k){return new Vec(x*k,y*k,z*k);}
        public double dot(Vec q){return x*q.x+y*q.y+z*q.z;}
        public Vec cross(Vec q){return new Vec(y*q.z-z*q.y,z*q.x-x*q.z,x*q.y-y*q.x);}
        public double len(){return Math.sqrt(dot(this));}
        public Vec ry(double t){return new Vec(x*Math.cos(t)+z*Math.sin(t),y,z*Math.cos(t)-x*Math.sin(t));}
        public Vec rz(double t){return new Vec(x*Math.cos(t)-y*Math.sin(t),x*Math.sin(t)+y*Math.cos(t),z);}
        public Vec rx(double t){return new Vec(x,y*Math.cos(t)-z*Math.sin(t),y*Math.sin(t)+z*Math.cos(t));}
    }
    public enum Mat {
        BODY(8,8,154,96), FIN(8,120,110,48), FLUKE(132,120,112,48), EYE(8,188,28,24);
        final int x,y,w,h;
        Mat(int x,int y,int w,int h){this.x=x;this.y=y;this.w=w;this.h=h;}
    }
    public enum Part { BODY, FIN_L, FIN_R, FLUKE, EYE_L, EYE_R }
    public record Vtx(Vec p,float u,float v){}
    public record Face(Part part,Mat mat,Vtx a,Vtx b,Vtx c,Vtx d){}
    public record Pose(double phase,double amplitude){}
    private record Station(double z,double xRadius,double dorsal,double ventral,double cy){}
    private record Foil(double x,double leading,double trailing,double height,double thick){}
    private static double finite(double v){return Double.isFinite(v)?v:0;}
    private static double saturate(double v){return Math.min(1,Math.max(0,finite(v)));}
    public static Pose pose(double phase,double amount){double a=saturate(amount);return new Pose(a==0?0:(finite(phase)%160)/160*TAU,a);}
    private static final Station[] AXIS={
        new Station(-39.7,1.8,1.12,1.12,.76), new Station(-39.4,3.05,1.81,1.82,.72),
        new Station(-38.5,4.52,2.56,2.92,.65), new Station(-36.4,6.17,3.46,3.68,.48),
        new Station(-33.4,7.47,4.3,4.76,.34), new Station(-29.5,8.53,5.15,5.57,.25),
        new Station(-25.0,9.58,5.92,6.39,.01), new Station(-20,10.45,6.64,7.06,-.03),
        new Station(-14.8,10.73,6.94,7.30,-.12), new Station(-9,10.30,7.10,7.35,-.11),
        new Station(-3.0,9.67,6.86,6.96,-.06), new Station(3.0,8.69,6.27,6.42,.02),
        new Station(8.8,7.30,5.55,5.62,.10), new Station(14.0,5.76,4.58,4.60,.27),
        new Station(18.7,4.26,3.55,3.44,.38), new Station(22.7,3.29,2.81,2.74,.41),
        new Station(26.2,2.60,1.97,2.05,.34), new Station(29.6,2.17,1.50,1.58,.22),
        new Station(32.6,1.66,1.04,1.06,.17), new Station(34.9,.86,.64,.62,.15)};
    private static final Foil[] FLIPPER={
        new Foil(7.24,-14.86,-4.28,.42,1.29), new Foil(9.53,-16.96,-2.85,.74,1.48),
        new Foil(12.10,-17.65,-.72,1.37,1.20), new Foil(15.02,-16.78,1.10,2.31,.92),
        new Foil(17.81,-14.49,2.79,3.11,.77), new Foil(20.31,-11.20,4.64,3.82,.58),
        new Foil(22.61,-7.75,6.55,4.63,.43), new Foil(24.66,-3.55,8.51,5.67,.28),
        new Foil(26.40,.59,9.52,6.80,.20), new Foil(27.34,5.10,9.43,8.23,.13),
        new Foil(27.66,7.60,8.63,8.90,.086)};
    private static final Foil[] HALF_TAIL={
        new Foil(0,25.92,33.03,.13,1.00), new Foil(2.74,25.35,34.36,.09,1.11),
        new Foil(5.42,25.02,36.01,.02,.98), new Foil(8.03,25.06,37.25,.02,.79),
        new Foil(10.70,25.48,38.62,-.15,.64), new Foil(13.33,26.45,40.01,-.46,.44),
        new Foil(15.79,28.33,40.98,-.81,.31), new Foil(18.27,30.96,42.41,-1.22,.20),
        new Foil(20.30,34.40,43.12,-1.68,.133), new Foil(21.54,37.91,43.22,-2.11,.092),
        new Foil(22.17,41.60,43.04,-2.46,.064)};
    private static final double[] CHORD={.012,.084,.234,.422,.644,.837,.967,.998,.956,.823,.626,.401,.207,.067};
    private static final double[] THICK={0,-.53,-.84,-.91,-.76,-.52,-.24,0,.20,.35,.46,.57,.55,.35};
    private static final int N=24;
    private static Vec ring(Station b,int k){
        double a=k*TAU/N;
        double sx=Math.sin(a),sy=-Math.cos(a);
        return new Vec(b.xRadius*sx,b.cy+sy*(sy<0?b.dorsal:b.ventral),b.z);
    }
    public static Vec bend(Vec p,Pose q){
        double u=saturate((p.z-3)/42);
        return p.add(new Vec(q.amplitude*1.62*u*u*Math.sin(q.phase-1.92*u+.18),
            q.amplitude*5.12*u*u*Math.sin(q.phase-1.33*u-.7),0));
    }
    private static Vtx v(Mat m,Vec p,double s,double t){
        return new Vtx(p,(float)((m.x+.5+m.w*s)/256),(float)((m.y+.5+m.h*t)/256));
    }
    private static void add(List<Face> f,Part pt,Mat m,Vec interior,Vtx a,Vtx b,Vtx c,Vtx d){
        var q=b.p.sub(a.p).cross(c.p.sub(a.p));
        if(q.dot(a.p.add(b.p).add(c.p).mul(1d/3).sub(interior))<0){
            if(c.p.equals(d.p))f.add(new Face(pt,m,a,c,b,b));
            else f.add(new Face(pt,m,a,d,c,b));
        }else f.add(new Face(pt,m,a,b,c,d));
    }
    private static void oriented(List<Face> f,Part pt,Mat m,boolean flip,Vtx a,Vtx b,Vtx c,Vtx d){
        if(!flip)f.add(new Face(pt,m,a,b,c,d));
        else if(c.p.equals(d.p))f.add(new Face(pt,m,a,c,b,b));
        else f.add(new Face(pt,m,a,d,c,b));
    }
    private static void fuselage(List<Face> to,Pose q){
        Mat m=Mat.BODY;
        int L=AXIS.length;
        for(int j=0;j<L-1;j++){
            var A=AXIS[j];var B=AXIS[j+1];double s=.047+.906*j/(L-1),t=.047+.906*(j+1)/(L-1);
            var center=bend(new Vec(0,(A.cy+B.cy)/2,(A.z+B.z)/2),q);
            for(int k=0;k<N;k++){
                int kn=(k+1)%N;double u=k/(double)N,uu=(k+1d)/N;
                add(to,Part.BODY,m,center,v(m,bend(ring(A,k),q),s,u),v(m,bend(ring(B,k),q),t,u),
                    v(m,bend(ring(B,kn),q),t,uu),v(m,bend(ring(A,kn),q),s,uu));
            }
        }
        for(int cap=0;cap<=1;cap++){
            var b=AXIS[cap==0?0:L-1];
            var center=bend(new Vec(0,b.cy,b.z+(cap==0?-.105:.13)),q);
            var internal=bend(new Vec(0,b.cy,b.z+(cap==0?.25:-.25)),q);
            for(int k=0;k<N;k++){
                double u=k/(double)N,t=(k+1d)/N;
                var last=v(m,bend(ring(b,(k+1)%N),q),cap==0?.047:.953,t);
                add(to,Part.BODY,m,internal,v(m,center,cap==0?0:1,(u+t)/2),
                    v(m,bend(ring(b,k),q),cap==0?.047:.953,u),last,last);
            }
        }
    }
    public static Vec finPivot(int side){return new Vec(side*7.24,.42,-9.45);}
    private static Vec flap(Vec p,int side,Pose q){
        double w=Math.sin(q.phase+.33*side-.65);
        var pivot=finPivot(side);
        return p.sub(pivot).rz(side*q.amplitude*.119*w).ry(side*q.amplitude*.046*Math.cos(q.phase+.4*side)).add(pivot);
    }
    private static Vec wingPoint(Foil b,int k,int side,boolean tail,Pose q){
        double t=CHORD[k], arch=Math.sin(Math.PI*t);
        double z=b.leading+t*(b.trailing-b.leading);
        var p=new Vec(side*b.x,b.height+b.thick*THICK[k]+.15*arch,z);
        return tail?bend(p,q):flap(p,side,q);
    }
    public static Vec finTip(int side,Pose q){
        var b=FLIPPER[FLIPPER.length-1];
        return flap(new Vec(side*b.x,b.height,.49*b.leading+.51*b.trailing),side,q);
    }
    public static Vec tailTip(int side,Pose q){
        var b=HALF_TAIL[HALF_TAIL.length-1];
        return bend(new Vec(side*b.x,b.height,.46*b.leading+.54*b.trailing),q);
    }
    private static void foilSpan(List<Face> to,Foil[] bs, int side,boolean tail,Pose q){
        var m=tail?Mat.FLUKE:Mat.FIN;var part=tail?Part.FLUKE:side>0?Part.FIN_L:Part.FIN_R;
        int n=CHORD.length;
        for(int j=0;j<bs.length-1;j++){
            var A=bs[j];var B=bs[j+1];
            double s=.031+.938*j/(bs.length-1),t=.031+.938*(j+1)/(bs.length-1);
            for(int k=0;k<n;k++){
                int k2=(k+1)%n;double v0=k/(double)n,v1=(k+1d)/n;
                var a=wingPoint(A,k,side,tail,q);var b=wingPoint(B,k,side,tail,q);
                var c=wingPoint(B,k2,side,tail,q);var d=wingPoint(A,k2,side,tail,q);
                oriented(to,part,m,side<0,v(m,a,s,v0),v(m,b,t,v0),v(m,c,t,v1),v(m,d,s,v1));
            }
        }
        for(int cap=tail?1:0;cap<=1;cap++){
            var b=bs[cap==0?0:bs.length-1];
            double z=(b.leading+b.trailing)*.5;
            var center=new Vec(side*(b.x+(cap==0?-.035:.095)),b.height+.08,z);
            center=tail?bend(center,q):flap(center,side,q);
            for(int k=0;k<n;k++){
                double u=k/(double)n,t=(k+1d)/n,s=cap==0?.031:.969;
                var last=v(m,wingPoint(b,(k+1)%n,side,tail,q),s,t);
                oriented(to,part,m,(cap==1)==(side>0),v(m,center,cap==0?0:1,(u+t)*.5),v(m,wingPoint(b,k,side,tail,q),s,u),last,last);
            }
        }
    }
    private static void eye(List<Face> to,int side){
        var part=side>0?Part.EYE_L:Part.EYE_R;var m=Mat.EYE;
        var c=new Vec(side*8.34,-.93,-29.6);
        var mid=c.add(new Vec(side*.52,0,0));var back=c.add(new Vec(side*(-.47),0,0));int n=12;
        for(int k=0;k<n;k++){
            int j=(k+1)%n;
            double a=k*TAU/n,b=j*TAU/n;
            var A=c.add(new Vec(side*.115,Math.sin(a)*.67,Math.cos(a)*.95));
            var B=c.add(new Vec(side*.115,Math.sin(b)*.67,Math.cos(b)*.95));
            var va=v(m,A,.50+.43*Math.cos(a),.50+.43*Math.sin(a));
            var vb=v(m,B,.50+.43*Math.cos(b),.50+.43*Math.sin(b));
            add(to,part,m,c,v(m,mid,.50,.50),va,vb,vb);
            add(to,part,m,c,v(m,back,.49,.5),vb,va,va);
        }
    }
    public static List<Face> mesh(Pose q){
        var f=new ArrayList<Face>(1200);
        fuselage(f,q);
        for(int dir:new int[]{1,-1}){
            foilSpan(f,FLIPPER,dir,false,q);
            foilSpan(f,HALF_TAIL,dir,true,q);
            eye(f,dir);
        }
        return List.copyOf(f);
    }
}
