package cn.miststar;
import java.util.ArrayList;
import java.util.List;

/** Independent visual mesh for a luminous threadworm, not a real organism or environmental system. */
public final class LuminousThreadwormGeometry {
    private LuminousThreadwormGeometry(){}
    public static final int ATLAS=256, LENGTH_SPANS=32, AROUND=12;
    public static final int U=9,V=11,SPAN=216,BAND=72;
    public static final float SCALE=.37f;
    public static final double NOMINAL_LENGTH=37.6;
    public record Vec(double x,double y,double z){
        public Vec plus(Vec p){return new Vec(x+p.x,y+p.y,z+p.z);}
        public Vec minus(Vec p){return new Vec(x-p.x,y-p.y,z-p.z);}
        public Vec mul(double a){return new Vec(x*a,y*a,z*a);}
        public double dot(Vec q){return x*q.x+y*q.y+z*q.z;}
        public Vec cross(Vec p){return new Vec(y*p.z-z*p.y,z*p.x-x*p.z,x*p.y-y*p.x);}
        public double len(){return Math.sqrt(dot(this));}
        public Vec unit(){double m=len();if(m<1e-8)throw new IllegalStateException("degenerate axis");return mul(1/m);}
    }
    public record Point(Vec p,float u,float v){}
    public record Face(Point a,Point b,Point c,Point d){}
    public record Swim(float age,float flex,Vec mid,double correction){
        public Vec at(double t){return raw(t,age,flex).minus(mid).mul(correction);}
        public Vec tangent(double t){
            return at(Math.min(1,t+.0007)).minus(at(Math.max(0,t-.0007))).unit();
        }
    }
    public record Light(int red,int green,int blue,int alpha){}
    static double cap(double x){return Math.max(0,Math.min(1,x));}
    static double phase(float age){return (age%88)*Math.PI*2/88;}
    static Vec raw(double t,float age,float flex){
        double a=phase(age),p=cap(flex);
        double t2=2*Math.PI*t;
        double x=34*(t-.5)+(.43+.65*p)*Math.sin(t2-a*.85)*Math.sin(Math.PI*t);
        double y=(1.0+1.97*p)*Math.sin(t2*1.21-a)
              +(.24+.71*p)*Math.sin(t2*2.21-a*.67+.44);
        double z=(1.13+2.22*p)*Math.sin(t2*.84+a*.63+.52)
              +(.37+.49*p)*Math.cos(t2*1.72-a+.95);
        return new Vec(x,y,z);
    }
    public static Swim swimming(float age,float flex){
        var last=raw(0,age,flex);
        var p=last;
        double length=0;
        for(int i=1;i<=96;i++){
            var here=raw(i/96.0,age,flex);
            p=p.plus(here);length+=here.minus(last).len();last=here;
        }
        return new Swim(age,flex,p.mul(1.0/97.0),NOMINAL_LENGTH/length);
    }
    public static double radius(double t){
        if(t<=0||t>=1)return 0.0;
        double lead=Math.sqrt(cap(t/.057)),trail=Math.sqrt(cap((1-t)/.08));
        return lead*trail*(.57+.151*Math.sin(Math.PI*(.19+.81*t))-.345*Math.pow(t,4));
    }
    public static Vec ring(Swim s,double t,int k){return ring(s,t,k,1); }
    private static Vec ring(Swim s,double t,int k,double width){
        Vec n=s.tangent(t);
        Vec seed=new Vec(0,-1,0);Vec U=seed.minus(n.mul(seed.dot(n))).unit();Vec V=n.cross(U).unit();
        double f=(k%AROUND)*2*Math.PI/AROUND;
        double r=width*radius(t)*(1+.25*Math.sin(Math.PI*t));
        return s.at(t).plus(U.mul(r*Math.cos(f))).plus(V.mul(.89*r*Math.sin(f)));
    }
    static Point px(Vec p,double u,double v){return new Point(p,(float)(u/ATLAS),(float)(v/ATLAS));}
    public static List<Face> mesh(float age,float flex){return mesh(age,flex,1); }
    static List<Face> mesh(float age,float flex,double width){
        var s=swimming(age,flex);var out=new ArrayList<Face>(LENGTH_SPANS*AROUND);
        for(int i=0;i<LENGTH_SPANS;i++){
            double t=i/(double)LENGTH_SPANS,u=(i+1)/(double)LENGTH_SPANS;
            for(int k=0;k<AROUND;k++){
                double j=V+k*BAND/(double)AROUND,J=V+(k+1)*BAND/(double)AROUND;
                var a=px(ring(s,t,k,width),U+t*SPAN,j);var b=px(ring(s,t,k+1,width),U+t*SPAN,J);
                var c=px(ring(s,u,k+1,width),U+u*SPAN,J);var d=px(ring(s,u,k,width),U+u*SPAN,j);
                out.add(i==0?new Face(c,d,a,a):new Face(a,b,c,d));
            }
        }
        return List.copyOf(out);
    }
    /** Gentle visible pigment on an optional local overlay. Zero means no overlay, not a behavior state. */
    public static Light faint(boolean active,float amount){
        return new Light(114,128,106,active?(int)Math.round(105*cap(amount)):0);
    }
}
