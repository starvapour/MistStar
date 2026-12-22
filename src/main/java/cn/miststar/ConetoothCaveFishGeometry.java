package cn.miststar;
import java.util.ArrayList;
import java.util.List;

/** Independent fish form. Teeth are static anatomy; the pose is only an unbound visual. */
public final class ConetoothCaveFishGeometry {
    private ConetoothCaveFishGeometry(){}
    public static final float VISUAL_SCALE=1.68f;
    private static final int BODY_SIDES=24, FOIL_SIDES=12;
    private static final double TAU=2*Math.PI;
    private static final double START=-44, END=52, STEP=.25, PIVOT=-8;
    public record Vec(double x,double y,double z){
        public Vec add(Vec q){return new Vec(x+q.x,y+q.y,z+q.z);}
        public Vec sub(Vec q){return new Vec(x-q.x,y-q.y,z-q.z);}
        public Vec mul(double k){return new Vec(x*k,y*k,z*k);}
        public double dot(Vec q){return x*q.x+y*q.y+z*q.z;}
        public Vec cross(Vec q){return new Vec(y*q.z-z*q.y,z*q.x-x*q.z,x*q.y-y*q.x);}
        public double len(){return Math.sqrt(dot(this));}
    }
    public enum Mat {
        HIDE(8,8,145,92), JAW(170,8,74,42), FIN(8,117,110,54), TAIL(132,117,111,54), TOOTH(8,188,56,48), EYE(85,188,35,32);
        final int x,y,w,h;
        Mat(int x,int y,int w,int h){this.x=x;this.y=y;this.w=w;this.h=h;}
    }
    public enum Part { BODY, JAW, FIN_L, FIN_R, DORSAL, CAUDAL, TEETH, EYES }
    public record Vtx(Vec p,float u,float v){}
    public record Face(Part part,Mat mat,int detail,Vtx a,Vtx b,Vtx c,Vtx d){}
    public record Pose(double phase,double amount){}
    public record Anatomy(int id,boolean upper,int side,Vec root,Vec tip){}
    private record Station(double z,double width,double high,double low,double cy){}
    private record Foil(double lateral,double origin,double front,double rear,double thick){}
    private static final Station[] UPPER={
        new Station(-42.40,1.19,.62,.44,-.79),new Station(-42,2.04,.87,.49,-.90),new Station(-41.1,3.12,1.29,.53,-1.02),
        new Station(-39.5,4.46,1.72,.54,-1.15),new Station(-37,5.63,2.30,.60,-1.36),
        new Station(-34.5,6.62,3.20,.73,-1.42),new Station(-31.5,7.81,4.27,.99,-1.27),
        new Station(-28.5,8.88,5.33,1.88,-1.02),new Station(-24.8,9.83,6.27,3.78,-.61),
        new Station(-19.6,10.45,7.16,5.57,-.24),new Station(-13.9,10.66,7.45,6.27,.03),
        new Station(-7.9,10.24,7.33,6.49,.20),new Station(-2,9.64,6.98,6.14,.23),
        new Station(4.1,8.54,6.25,5.71,.29),new Station(9.90,7.05,5.43,5.05,.40),
        new Station(15.06,5.62,4.50,4.33,.44),new Station(19.73,4.35,3.61,3.71,.40),
        new Station(24.14,3.30,2.75,3.04,.24),new Station(28.15,2.42,2.03,2.24,.10),
        new Station(32.18,1.93,1.50,1.55,.01),new Station(34.95,1.57,1.12,1.10,0),
        new Station(37.03,.94,.91,.85,0),new Station(39.36,.62,.51,.57,0)};
    private static final Station[] LOWER={
        new Station(-41.26,1.28,.52,.44,2.26),new Station(-40.72,2.74,.65,.66,2.32),
        new Station(-39.5,3.99,.76,.88,2.42),new Station(-37,5.10,.89,1.19,2.58),
        new Station(-34.5,6.10,.96,1.43,2.67),new Station(-31.5,7.06,1.13,1.65,2.59),
        new Station(-28.5,7.89,1.30,1.64,2.43),new Station(-25.5,8.26,1.56,1.31,2.10),
        new Station(-23.5,7.32,1.18,1.11,1.70),new Station(-22.6,5.50,.81,.81,1.33)};
    private static final Foil[] PECTORALS={
        new Foil(7.50,2.19,-20.1,-7.50,1.17),new Foil(10.16,2.87,-21.1,-5.98,1.31),
        new Foil(12.27,4.24,-18.5,-4.80,.97),new Foil(14.56,5.32,-14.85,-2.93,.78),
        new Foil(16.51,6.18,-11.25,-.72,.51),new Foil(18.23,7.17,-7.65,1.25,.32),
        new Foil(19.66,8.08,-3.45,2.67,.21),new Foil(20.74,8.90,1.01,3.52,.13)};
    private static final Foil[] BACK={
        new Foil(0,-4.50,-5.0,17.8,1.35),new Foil(0,-7.03,-4.60,14.03,1.03),
        new Foil(0,-8.84,-1.27,11.60,.72),new Foil(0,-10.29,2.74,9.47,.43),
        new Foil(0,-11.05,6.30,8.00,.23)};
    private static final Foil[] T_UP={
        new Foil(0,0,33.58,42.14,1.27),new Foil(0,-2.22,33.09,43.38,1.13),
        new Foil(0,-4.66,33.37,45.12,.94),new Foil(0,-7.21,34.34,46.63,.72),
        new Foil(0,-9.48,35.63,47.88,.51),new Foil(0,-11.36,37.13,48.69,.32),
        new Foil(0,-12.93,39.33,49.24,.22),new Foil(0,-14.05,42.07,49.54,.14),
        new Foil(0,-14.60,46.16,49.01,.09)};
    private static final Foil[] T_DOWN={
        new Foil(0,0,33.58,42.14,1.27),new Foil(0,2.20,33.42,43.31,1.11),
        new Foil(0,4.34,34.16,44.18,.91),new Foil(0,6.36,35.11,45.52,.67),
        new Foil(0,8.06,36.88,46.25,.48),new Foil(0,9.87,39.47,46.85,.30),
        new Foil(0,11.23,42.10,47.01,.14),new Foil(0,12,45.42,46.67,.12)};
    private static final double[] CHORD={.006,.131,.323,.56,.78,.938,1,.923,.741,.492,.268,.100};
    private static final double[] WIDTH={0,-.64,-.90,-.76,-.52,-.26,0,.27,.55,.73,.73,.46};
    private static double sane(double p){return Double.isFinite(p)?p:0;}
    private static double clamp(double a){return Math.min(1,Math.max(0,sane(a)));}
    public static Pose pose(double phase,double stroke){
        double a=clamp(stroke);return new Pose(a==0?0:(sane(phase)%150)/150*TAU,a);
    }
    public static final class Spine {
        private final double[] x,z;
        private final Pose q;
        private final int pivot;
        public Spine(Pose q){
            this.q=q;
            int n=1+(int)Math.round((END-START)/STEP);
            x=new double[n];z=new double[n];pivot=(int)Math.round((PIVOT-START)/STEP);
            for(int i=1;i<n;i++){
                double a=theta(START+(i-.5)*STEP);
                x[i]=x[i-1]+STEP*Math.sin(a);z[i]=z[i-1]+STEP*Math.cos(a);
            }
        }
        public double theta(double s){
            double a=clamp((s+26)/76),b=clamp((s-5)/45),p=q.phase;
            return q.amount*(.325*Math.sin(p-.34)+.75*Math.pow(a,1.48)*Math.sin(p-.94)+.33*b*b*Math.sin(p-1.83));
        }
        public Vec center(double s){
            double i=Math.min(x.length-1,Math.max(0,(s-START)/STEP));
            int k=Math.min(x.length-2,(int)i);double u=i-k;
            return new Vec(x[k]+(x[k+1]-x[k])*u-x[pivot],0,z[k]+(z[k+1]-z[k])*u-z[pivot]+PIVOT);
        }
        public Vec map(Vec p){
            var c=center(p.z);double a=theta(p.z);
            return new Vec(c.x+p.x*Math.cos(a),p.y,c.z-p.x*Math.sin(a));
        }
    }
    private static Vtx uv(Spine s,Mat m,Vec p,double x,double y){
        return new Vtx(s.map(p),(float)((m.x+.5+x*m.w)/256),(float)((m.y+.5+y*m.h)/256));
    }
    private static void quad(List<Face> a,Part p,Mat m,int id,Vtx v,Vtx x,Vtx y,Vtx z,boolean inv){
        a.add(inv?new Face(p,m,id,v,z,y,x):new Face(p,m,id,v,x,y,z));
    }
    private static void tri(List<Face> a,Part p,Mat m,int id,Vtx v,Vtx x,Vtx y,boolean inv){
        a.add(inv?new Face(p,m,id,v,y,x,x):new Face(p,m,id,v,x,y,y));
    }
    private static Vec axle(Station t,int k){
        double a=k*TAU/BODY_SIDES, y=-Math.cos(a);
        return new Vec(t.width*Math.sin(a),t.cy+y*(y<0?t.high:t.low),t.z);
    }
    private static void hull(List<Face> a,Spine s,Station[] b,Part p,Mat m){
        int j0=b.length-1;
        for(int j=0;j<j0;j++)for(int k=0;k<BODY_SIDES;k++){
            int t=(k+1)%BODY_SIDES;double u=.024+.952*j/j0,U=.024+.952*(j+1)/j0,v=k/(double)BODY_SIDES,V=(k+1d)/BODY_SIDES;
            quad(a,p,m,0,uv(s,m,axle(b[j],k),u,v),uv(s,m,axle(b[j+1],k),U,v),
                uv(s,m,axle(b[j+1],t),U,V),uv(s,m,axle(b[j],t),u,V),true);
        }
        for(int tip=0;tip<=1;tip++){
            var t=b[tip==0?0:j0];var c=new Vec(0,t.cy,t.z+(tip==0?-.15:.14));
            for(int k=0;k<BODY_SIDES;k++){
                double u=k/(double)BODY_SIDES,U=(k+1d)/BODY_SIDES,r=tip==0?.024:.976;
                tri(a,p,m,0,uv(s,m,c,tip,(u+U)*.5),uv(s,m,axle(t,k),r,u),uv(s,m,axle(t,(k+1)%BODY_SIDES),r,U),tip==0);
            }
        }
    }
    private static Vec web(Foil b,int k,int s,boolean vertical){
        double z=b.front+(b.rear-b.front)*CHORD[k],y=WIDTH[k]*b.thick;
        return vertical?new Vec(y,b.origin,z):new Vec(s*b.lateral,b.origin+y,z);
    }
    private static void fin(List<Face> a,Spine s,Foil[] fs,int side,boolean vertical,boolean split,Part p,Mat m){
        int n=fs.length-1;
        boolean invert=vertical?(fs[n].origin>fs[0].origin):(side<0);
        for(int j=0;j<n;j++)for(int k=0;k<FOIL_SIDES;k++){
            int b=(k+1)%FOIL_SIDES;double u=.04+.92*j/n,U=.04+.92*(j+1)/n,v=k/(double)FOIL_SIDES,V=(k+1d)/FOIL_SIDES;
            quad(a,p,m,0,uv(s,m,web(fs[j],k,side,vertical),u,v),uv(s,m,web(fs[j+1],k,side,vertical),U,v),
                uv(s,m,web(fs[j+1],b,side,vertical),U,V),uv(s,m,web(fs[j],b,side,vertical),u,V),invert);
        }
        for(int e=split?1:0;e<=1;e++){
            var f=fs[e==0?0:n];
            var c=vertical?new Vec(0,f.origin+(e==0?-.11:.11)*(invert?1:-1),(f.front+f.rear)/2)
               :new Vec(side*(f.lateral+(e==0?-.08:.15)),f.origin,(f.front+f.rear)/2);
            for(int k=0;k<FOIL_SIDES;k++){
                int b=(k+1)%FOIL_SIDES;double u=k/(double)FOIL_SIDES,U=(k+1d)/FOIL_SIDES,v=e==0?.04:.96;
                tri(a,p,m,0,uv(s,m,c,e,(u+U)/2),uv(s,m,web(f,k,side,vertical),v,u),
                    uv(s,m,web(f,b,side,vertical),v,U),invert!=(e==1));
            }
        }
    }
    private static Station interp(Station[] arr,double z){
        for(int i=1;i<arr.length;i++){
            if(z<=arr[i].z){
                var a=arr[i-1];var b=arr[i];double t=clamp((z-a.z)/(b.z-a.z));
                return new Station(z,a.width+(b.width-a.width)*t,a.high+(b.high-a.high)*t,a.low+(b.low-a.low)*t,a.cy+(b.cy-a.cy)*t);
            }
        }
        return arr[arr.length-1];
    }
    public static double sectionRatio(Vec p,boolean upper){
        var b=interp(upper?UPPER:LOWER,p.z);
        double d=p.y-b.cy;
        return Math.hypot(p.x/b.width,d/(d<0?b.high:b.low));
    }
    public static List<Anatomy> teeth(){
        var ls=new ArrayList<Anatomy>(24);int id=0;
        for(int d:new int[]{-1,1})for(boolean up:new boolean[]{true,false}){
            for(int j=0;j<(up?6:5);j++){
                double z=(up?-40.12:-39.22)+j*1.70;var b=interp(up?UPPER:LOWER,z);
                double side=(up?.76:.72),y=b.cy+(up?b.low:-b.high)*Math.sqrt(1-side*side)+(up?-.16:.16);
                double len=up?1.12+.22*Math.sin(.87*j):.63+.15*Math.sin(.51*j+.3);
                var root=new Vec(d*side*b.width,y,z);
                var tip=root.add(new Vec(d*.17,(up?1:-1)*len,.22));
                ls.add(new Anatomy(id++,up,d,root,tip));
            }
        }
        return List.copyOf(ls);
    }
    private static void tooth(List<Face> a,Spine s,Anatomy b){
        var m=Mat.TOOTH;double r=b.upper?.39:.31;int n=7;
        for(int i=0;i<n;i++){
            double u=i/(double)n,U=(i+1d)/n,ang=TAU*u,an=TAU*((i+1)%n)/n;
            var p=b.root.add(new Vec(r*Math.cos(ang),0,r*Math.sin(ang)));var q=b.root.add(new Vec(r*Math.cos(an),0,r*Math.sin(an)));
            var R=b.root.mul(.54).add(b.tip.mul(.46));var X=R.add(new Vec(r*.51*Math.cos(ang),0,r*.51*Math.sin(ang)));
            var Y=R.add(new Vec(r*.51*Math.cos(an),0,r*.51*Math.sin(an)));
            var v=uv(s,m,p,u,.92);var w=uv(s,m,q,U,.92);var x=uv(s,m,X,u,.48);var y=uv(s,m,Y,U,.48);
            quad(a,Part.TEETH,m,b.id,v,x,y,w,!b.upper);
            tri(a,Part.TEETH,m,b.id,x,uv(s,m,b.tip,(u+U)*.5,.02),y,!b.upper);
            tri(a,Part.TEETH,m,b.id,uv(s,m,b.root,(u+U)*.5,1),v,w,!b.upper);
        }
    }
    private static void eyes(List<Face> a,Spine s,int side){
        var m=Mat.EYE;
        var c=new Vec(side*8.72,-2.72,-27.13);var top=c.add(new Vec(side*.95,0,0));var back=c.add(new Vec(side*(-.48),0,0));
        int n=12;
        for(int i=0;i<n;i++){
            double p=TAU*i/n,q=TAU*((i+1)%n)/n;
            var j=c.add(new Vec(side*.41,.82*Math.sin(p),1.37*Math.cos(p)));
            var k=c.add(new Vec(side*.41,.82*Math.sin(q),1.37*Math.cos(q)));
            var v=uv(s,m,j,.5+.46*Math.cos(p),.5+.46*Math.sin(p));
            var w=uv(s,m,k,.5+.46*Math.cos(q),.5+.46*Math.sin(q));
            tri(a,Part.EYES,m,side,uv(s,m,top,.5,.5),v,w,side>0);
            tri(a,Part.EYES,m,side,uv(s,m,back,.42,.43),w,v,side>0);
        }
    }
    public static List<Face> mesh(Pose q){
        var s=new Spine(q);var a=new ArrayList<Face>(2500);
        hull(a,s,UPPER,Part.BODY,Mat.HIDE);hull(a,s,LOWER,Part.JAW,Mat.JAW);
        for(int side:new int[]{-1,1}){fin(a,s,PECTORALS,side,false,false,side<0?Part.FIN_L:Part.FIN_R,Mat.FIN);eyes(a,s,side);}
        fin(a,s,BACK,1,true,false,Part.DORSAL,Mat.FIN);
        fin(a,s,T_UP,1,true,true,Part.CAUDAL,Mat.TAIL);fin(a,s,T_DOWN,1,true,true,Part.CAUDAL,Mat.TAIL);
        for(var t:teeth())tooth(a,s,t);
        return List.copyOf(a);
    }
}
