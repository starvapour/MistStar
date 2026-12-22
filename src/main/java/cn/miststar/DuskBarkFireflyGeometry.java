package cn.miststar;
import java.util.ArrayList;
import java.util.List;

/** Small no-wing visual. +Y down, where y=0 is any caller-supplied visual support plane; front=-Z. */
public final class DuskBarkFireflyGeometry {
    private DuskBarkFireflyGeometry(){}
    public static final int ATLAS=256,LEG_PINS=6,AROUND=12;
    public static final float SCALE=.19f;
    private static final double[] Z={-4.27,-3.94,-3.18,-2.46,-1.65,-.66,.44,1.69,2.87,3.81,4.48,4.79};
    private static final double[] RX={0,.72,1.08,1.26,1.49,1.92,2.11,2.02,1.85,1.41,.78,0};
    private static final double[] RY={0,.52,.77,.86,.99,1.37,1.50,1.53,1.37,1.10,.59,0};
    private static final double[] CY={-2.03,-2.08,-2.16,-2.20,-2.25,-2.29,-2.32,-2.33,-2.29,-2.20,-2.17,-2.15};
    public record Vec(double x,double y,double z){
        public Vec plus(Vec v){return new Vec(x+v.x,y+v.y,z+v.z);}
        public Vec minus(Vec v){return new Vec(x-v.x,y-v.y,z-v.z);}
        public Vec times(double t){return new Vec(x*t,y*t,z*t);}
        public Vec dotless(Vec a){return minus(a.times(dot(a)));}
        public double dot(Vec v){return x*v.x+y*v.y+z*v.z;}
        public Vec cross(Vec v){return new Vec(y*v.z-z*v.y,z*v.x-x*v.z,x*v.y-y*v.x);}
        public double len(){return Math.sqrt(dot(this));}
        public Vec unit(){double n=len();if(n<1e-7)throw new IllegalStateException("zero vector");return times(1/n);}
    }
    public record Point(Vec p,float u,float v){}
    public record Face(String material,int appendage,Point a,Point b,Point c,Point d){}
    public record Light(int red,int green,int blue,int alpha){}
    static double unit(float a){return Math.max(0,Math.min(1,a));}
    static Point p(Vec t,double u,double v){return new Point(t,(float)(u/ATLAS),(float)(v/ATLAS));}
    static Face face(String m,int i,Vec a,Vec b,Vec c,Vec d,double u,double U,double v,double V){
        return new Face(m,i,p(a,u,v),p(b,u,V),p(c,U,V),p(d,U,v));
    }
    static void spool(List<Face> g,String m,int i,Vec[] a,Vec[] b,double u,double U,double v,double V){
        for(int j=0;j<a.length;j++){
            int k=(j+1)%a.length;double y=v+(V-v)*j/a.length,Y=v+(V-v)*(j+1)/a.length;
            if(a[j].minus(a[k]).len()<1e-7)g.add(face(m,i,b[k],b[j],a[j],a[j],U,u,y,Y));
            else g.add(face(m,i,a[j],a[k],b[k],b[j],u,U,y,Y));
        }
    }
    static void body(List<Face> g){
        Vec[] a=new Vec[AROUND],b=new Vec[AROUND];
        for(int i=0;i<Z.length-1;i++){
            for(int j=0;j<a.length;j++){
                double t=2*Math.PI*j/a.length;
                a[j]=new Vec(RX[i]*Math.cos(t),CY[i]+RY[i]*Math.sin(t),Z[i]);
                b[j]=new Vec(RX[i+1]*Math.cos(t),CY[i+1]+RY[i+1]*Math.sin(t),Z[i+1]);
            }
            spool(g,"body",-1,a,b,8+152.0*i/11,8+152.0*(i+1)/11,8,69);
        }
    }
    static void eyes(List<Face> g){
        for(int k:new int[]{-1,1}){
            Vec[] a=new Vec[8],b=new Vec[8];int u=k<0?172:209;
            for(int i=0;i<5;i++){
                double p=Math.PI*i/5,q=Math.PI*(i+1)/5;
                for(int j=0;j<a.length;j++){
                    double v=2*Math.PI*j/a.length;
                    a[j]=new Vec(k*.89+.34*Math.sin(p)*Math.cos(v),-2.23+.37*Math.sin(p)*Math.sin(v),-3.27-.39*Math.cos(p));
                    b[j]=new Vec(k*.89+.34*Math.sin(q)*Math.cos(v),-2.23+.37*Math.sin(q)*Math.sin(v),-3.27-.39*Math.cos(q));
                }
                spool(g,"eye",k,a,b,u+31.0*i/5,u+31.0*(i+1)/5,8,37);
            }
        }
    }
    static Vec ring(Vec p,Vec normal,double r,int i,int n){
        double t=2*Math.PI*(i%n)/n;
        Vec seed=new Vec(.056,1,.17).dotless(normal);
        if(seed.len()<.12)seed=new Vec(0,0,1).dotless(normal);
        Vec u=seed.unit(),v=normal.cross(u).unit();
        return p.plus(u.times(r*Math.cos(t))).plus(v.times(r*.92*Math.sin(t)));
    }
    static void strip(List<Face> g,String m,int id,List<Vec> centers,double[] radius,double u,double U,double v,double V){
        int d=centers.size();
        Vec[] normal=new Vec[d];Vec[][] ring=new Vec[d][6];
        for(int j=0;j<d;j++)normal[j]=centers.get(Math.min(d-1,j+1)).minus(centers.get(Math.max(0,j-1))).unit();
        for(int j=0;j<d;j++)for(int k=0;k<6;k++)ring[j][k]=ring(centers.get(j),normal[j],radius[j],k,6);
        for(int j=0;j<d-1;j++)spool(g,m,id,ring[j],ring[j+1],u+(U-u)*j/(d-1),u+(U-u)*(j+1)/(d-1),v,V);
    }
    /** Six staged footholds. The visual model does not climb or find a surface. */
    public static List<Vec> feet(){
        var p=new ArrayList<Vec>();
        for(int s:new int[]{-1,1})for(int j=0;j<3;j++){
            double z=j*2.10-2.12,sweep=(j-1)*.98;
            p.add(new Vec((4.04-.40*Math.abs(j-1))*s,0,z+sweep*1.14));
        }
        return List.copyOf(p);
    }
    static void legs(List<Face> g){
        var tips=feet();
        int i=0;
        for(int s:new int[]{-1,1})for(int j=0;j<3;j++){
            double z=j*2.10-2.12, sweep=(j-1)*.98;Vec tip=tips.get(i);
            var p0=new Vec((1.12+.35*j)*s,-2.19,z);
            var p1=new Vec((2.24+.16*j)*s,-1.46,z+sweep*.39);
            var p2=new Vec((2.73+.17*(j==1?1:0))*s,-.69,z+sweep*.69);
            var p3=new Vec(tip.x()-.31*s,-.205,tip.z()+.11);
            strip(g,"leg",i,List.of(p0,p1,p2,p3,tip),new double[]{.287,.258,.181,.113,0},8,54,94,124);i++;
        }
    }
    static void antenna(List<Face> g,float pose){
        double f=unit(pose);
        for(int s:new int[]{-1,1}){
            var p0=new Vec(.62*s,-2.34,-3.73);
            var p1=new Vec(.95*s,-2.61,-4.24);
            var p2=new Vec((1.32+.22*f)*s,-2.71-.16*f,-4.76);
            var p3=new Vec((1.57+.22*f)*s,-2.67-.19*f,-5.09+.20*f);
            strip(g,"antenna",s,List.of(p0,p1,p2,p3),new double[]{.154,.129,.083,0},67,110,94,121);
        }
    }
    public static List<Face> mesh(float pose){
        var g=new ArrayList<Face>(392);
        body(g);eyes(g);legs(g);antenna(g,pose);return List.copyOf(g);
    }
    /** Independent visual setting; no clock, environment, synchronized state, or behavior. */
    public static Light glow(boolean enabled,float amount){return new Light(155,137,86,enabled?(int)Math.round(114*unit(amount)):0);}
}
