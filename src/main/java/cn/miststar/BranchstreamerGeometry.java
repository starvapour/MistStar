package cn.miststar;
import java.util.ArrayList;
import java.util.List;

/** Pure visual ribbon animal; origin is the held end, +Y hangs downward. Neither tree nor biome is part of this mesh. */
public final class BranchstreamerGeometry {
    private BranchstreamerGeometry(){}
    public static final int ATLAS=256, SPANS=27, CORE_RING=10, WEB_SPANS=24;
    public static final float SCALE=.41f;
    private static final double[] Q={0,.20,.43,.66,.86,1};
    public record Vec(double x,double y,double z){
        public Vec plus(Vec p){return new Vec(x+p.x,y+p.y,z+p.z);}
        public Vec minus(Vec p){return new Vec(x-p.x,y-p.y,z-p.z);}
        public Vec times(double a){return new Vec(x*a,y*a,z*a);}
        public double dot(Vec v){return x*v.x+y*v.y+z*v.z;}
        public Vec cross(Vec v){return new Vec(y*v.z-z*v.y,z*v.x-x*v.z,x*v.y-y*v.x);}
        public double length(){return Math.sqrt(dot(this));}
        public Vec normal(){var q=length();if(q<1e-8)throw new IllegalStateException("small tangent");return times(1/q);}
    }
    public record Frame(Vec t,Vec u,Vec v){}
    public record Point(Vec p,float u,float v){}
    public record Face(String kind, int side,Point a,Point b,Point c,Point d){}
    static double clamp(float v){return Math.min(1,Math.max(0,v));}
    static double phase(float age){return age*2*Math.PI/121;}
    static double gustAt(double t){return t<.045?0:Math.pow((t-.045)/(.955),1.45);}
    public static Vec rail(double t,float age,float wind){
        var f=clamp(wind);var p=phase(age);var q=gustAt(t);
        double x=.70*t*t+1.41*Math.sin(Math.PI*t)*t + 3.1*f*q*Math.sin(p+6.65*t)+1.28*f*t*Math.sin(Math.PI*t)*Math.sin(p+7.6*t);
        double y=29.62*t-.62*f*q*(.52+.48*Math.cos(p-1.15*t));
        double z=-.81*t*t+1.42*Math.sin(t*Math.PI)*t+2.64*f*q*Math.cos(p-5.77*t-.61);
        return new Vec(x,y,z);
    }
    public static Frame frame(double t,float age,float wind){
        Vec axis=t<=1e-8?new Vec(0,1,0):rail(Math.min(t+.0005,1),age,wind).minus(rail(Math.max(0,t-.0005),age,wind)).normal();
        Vec x=new Vec(1,0,0),u=x.minus(axis.times(x.dot(axis))).normal(), v=axis.cross(u).normal();
        double angle=.22*t*Math.sin(3.77*t)+.43*clamp(wind)*gustAt(t)*Math.sin(phase(age)+4.29*t);
        return new Frame(axis,u.times(Math.cos(angle)).plus(v.times(Math.sin(angle))),
                          v.times(Math.cos(angle)).minus(u.times(Math.sin(angle))));
    }
    public static double coreRadius(double t){
        if(t==1)return 0;
        return Math.sqrt(Math.min(1,(1-t)/.092))*(.45+.304*Math.exp(-Math.pow((t-.23)/.18,2))-.25*t*t);
    }
    public static Vec spine(double t,int k,float age,float wind){
        var p=rail(t,age,wind);var f=frame(t,age,wind);double a=2*Math.PI*(k%CORE_RING)/CORE_RING,r=coreRadius(t);
        return p.plus(f.u.times(r*Math.cos(a))).plus(f.v.times(.64*r*Math.sin(a)));
    }
    public static Vec web(int side,double t,double q,int layer,float age,float wind){
        var p=rail(t,age,wind);var f=frame(t,age,wind);
        double m=Math.max(0,Math.min(1,(t-.09)/.875));
        double s=(t<=.09||t>=.965)?0:Math.pow(Math.sin(Math.PI*m),.74);
        double bias=1+.074*side*Math.sin(m*6.13+.21)+.063*Math.cos(m*11.23-.43*side);
        // 两侧各三片膜翼共用中轴，在翼间收窄外缘并分别鼓起
        double lobe=Math.pow(Math.abs(Math.sin(3*Math.PI*m)),.52);
        double reach=(4.58-1.10*m)*s*bias*(.23+.77*lobe);
        double x=side*(.62*coreRadius(t)+q*reach);
        double bend=s*(.55*Math.sin(q*Math.PI)*(.66+.34*Math.cos(m*8.7+side*.41))+.42*q*q*Math.sin(6.52*m+side*.89));
        bend+=s*q*lobe*(.66+.32*Math.sin(phase(age)+5*m+side));
        bend+=layer*s*.102*Math.sin(Math.PI*q)*(.72+.28*Math.cos(m*7.19));
        return p.plus(f.u.times(x)).plus(f.v.times(bend));
    }
    public static Vec eyeCenter(int side,float age,float wind){
        double t=.228;var f=frame(t,age,wind);
        return rail(t,age,wind).plus(f.u.times(side*.402)).plus(f.v.times(.385));
    }
    static Point point(Vec v,double u,double y){return new Point(v,(float)(u/ATLAS),(float)(y/ATLAS));}
    static Face poly(String m,int s,Vec a,Vec b,Vec c,Vec d,double u,double U,double v,double V){
        // Collapse a repeated endpoint into one real triangle while keeping that endpoint on the UV island.
        if(a.minus(b).length()<1e-7)return new Face(m,s,point(c,U,V),point(d,U,v),point(a,u,v),point(a,u,v));
        if(b.minus(c).length()<1e-7)return new Face(m,s,point(a,u,v),point(b,u,V),point(d,U,v),point(d,U,v));
        if(d.minus(a).length()<1e-7)return new Face(m,s,point(a,u,v),point(b,u,V),point(c,U,V),point(c,U,V));
        return new Face(m,s,point(a,u,v),point(b,u,V),point(c,U,V),point(d,U,v));
    }
    static void core(List<Face> g,float age,float wind){
        for(int j=0;j<SPANS;j++){
            double a=j/(double)SPANS,b=(j+1)/(double)SPANS;
            for(int k=0;k<CORE_RING;k++){
                double c=8+45*k/(double)CORE_RING,d=8+45*(k+1)/(double)CORE_RING;
                g.add(poly("spine",0,spine(a,k,age,wind),spine(a,k+1,age,wind),spine(b,k+1,age,wind),spine(b,k,age,wind),8+153*a,8+153*b,c,d));
            }
        }
        var origin=rail(0,age,wind);
        for(int k=0;k<CORE_RING;k++){
            double a=8+45*k/(double)CORE_RING,b=8+45*(k+1)/(double)CORE_RING;
            g.add(poly("spine",0,spine(0,k+1,age,wind),spine(0,k,age,wind),origin,origin,8.12,8.88,a,b));
        }
    }
    static void membrane(List<Face> g,float age,float wind){
        for(int s:new int[]{-1,1})for(int layer:new int[]{-1,1}){
            int w=s<0?8:128;
            for(int j=0;j<WEB_SPANS;j++){
                double t=.09+(j/(double)WEB_SPANS)*.875,u=.09+((j+1)/(double)WEB_SPANS)*.875;
                for(int k=0;k<Q.length-1;k++){
                    double v=68+60*Q[k], V=68+60*Q[k+1],x=w+110*j/(double)WEB_SPANS,X=w+110*(j+1)/(double)WEB_SPANS;
                    var a=web(s,t,Q[k],layer,age,wind);var b=web(s,t,Q[k+1],layer,age,wind);
                    var c=web(s,u,Q[k+1],layer,age,wind);var d=web(s,u,Q[k],layer,age,wind);
                    if(layer*s<0)g.add(poly("web",s,a,b,c,d,x,X,v,V));
                    else g.add(poly("web",s,d,c,b,a,X,x,v,V));
                }
            }
        }
    }
    static void eyes(List<Face> g,float age,float wind){
        for(int s:new int[]{-1,1}){
            var c=eyeCenter(s,age,wind);var F=frame(.228,age,wind);int u=s<0?167:206;
            Vec[] pa=new Vec[8],pb=new Vec[8];
            for(int j=0;j<5;j++){
                var a=j*Math.PI/5;var b=(j+1)*Math.PI/5;
                for(int k=0;k<8;k++){
                    double v=k*2*Math.PI/8;
                    pa[k]=c.plus(F.v.times(-.265*Math.cos(a))).plus(F.u.times(.29*Math.sin(a)*Math.cos(v))).plus(F.t.times(-.39*Math.sin(a)*Math.sin(v)));
                    pb[k]=c.plus(F.v.times(-.265*Math.cos(b))).plus(F.u.times(.29*Math.sin(b)*Math.cos(v))).plus(F.t.times(-.39*Math.sin(b)*Math.sin(v)));
                }
                for(int k=0;k<8;k++){
                    int q=(k+1)%8;
                    g.add(poly("eye",s,pa[k],pa[q],pb[q],pb[k],u+30*j/5.0,u+30*(j+1)/5.0,8+35*k/8.0,8+35*(k+1)/8.0));
                }
            }
        }
    }
    public static List<Face> mesh(float age,float wind){
        var g=new ArrayList<Face>(840);
        core(g,age,wind);membrane(g,age,wind);eyes(g,age,wind);
        return List.copyOf(g);
    }
}
