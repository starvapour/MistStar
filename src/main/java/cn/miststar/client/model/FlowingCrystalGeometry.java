package cn.miststar.client.model;
import java.util.*;
import static java.lang.Math.*;

/** Client-only visual mesh. Y up; coordinates are blocks relative to the floating centre. */
public final class FlowingCrystalGeometry {
    private FlowingCrystalGeometry(){}
    public enum Shape { KNOT, SPLINTER, SHELF }
    public enum Layer { HEART, VEIN, TRACE, GLASS, ECHO, SIGNAL }
    public record V(double x,double y,double z) {
        public V add(V b){return new V(x+b.x,y+b.y,z+b.z);}
        public V mul(double t){return new V(x*t,y*t,z*t);}
        public double dot(V b){return x*b.x+y*b.y+z*b.z;}
        public V cross(V b){return new V(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x);}
        public V unit(){return mul(1/sqrt(dot(this)));}
        public V yaw(double t){return new V(x*cos(t)+z*sin(t),y,z*cos(t)-x*sin(t));}
    }
    public record Vertex(V point, double u, double v){}
    public record Tri(Layer layer,Vertex a,Vertex b,Vertex c,V normal,int argb,boolean glow){}
    private record Face(V n, V mid, List<V> corners){}
    private static final V O=new V(0,0,0);
    // Halfspaces n dot p <= 1. Hand-cut asymmetry rather than six symmetric crystal spines.
    private static final List<List<Face>> MESH=List.of(build(0),build(1),build(2));
    private static List<Face> build(int shape){
        double[][] planes={
          {1,0,0},{-1,0,0},{0,1,0},{0,-1,0},{0,0,1},{0,0,-1},
          { .90, .52, .14},{-.47, .88,-.12},{-.74,-.68,0},{ .62,-.66, .04},
          { .29, .79, .59},{-.12,-.67, .65},{ .14,.49,-.82},{-.32,-.86,-.46},
          { .71, .02, .71},{-.59,.07,.69},{-.82,0,-.48},{ .58,-.03,-.75},
          {-.45, .47,.55},{ .53,-.48,-.48},{ .42,-.50,.53},{-.48, .48,-.53}};
        double[][] extra={{-.22,-.19,.96},{-.63,-.28,.68},{.34,-.14,.92}};
        V[] p=new V[planes.length+1];
        for(int i=0;i<p.length;i++){
            double[] a=i==planes.length?extra[shape]:planes[i];
            p[i]=new V(a[0],a[1],a[2]).mul(1+(i<6?0:.08*sin((shape+1)*(i+2)*2.11)));
        }
        ArrayList<V> all=new ArrayList<>();
        for(int i=0;i<p.length;i++)for(int j=i+1;j<p.length;j++)for(int k=j+1;k<p.length;k++){
            V a=p[i], b=p[j], c=p[k]; double det=a.dot(b.cross(c)); if(abs(det)<1e-8)continue;
            V pt=b.cross(c).add(c.cross(a)).add(a.cross(b)).mul(1/det);
            if(Arrays.stream(p).allMatch(q->q.dot(pt)<=1.00000001)&&all.stream().noneMatch(u->dist(u,pt)<1e-6))all.add(pt);
        }
        ArrayList<Face> out=new ArrayList<>();
        for(V q:p){
            List<V> corners=new ArrayList<>();
            for(V v:all) if(abs(q.dot(v)-1)<1e-7){
                double x=v.x,y=v.y,z=v.z;
                corners.add(switch(shape){
                    case 0->new V((x+.065*y)*.5,.433*y,.401*z);
                    case 1->new V(.299*x+.137*y,.5*y,.344*z-.052*y);
                    default->new V(.5*x,.282*y-.092*x,.441*z+.072*y);
                });
            }
            if(corners.size()<3)continue;
            V mid=corners.stream().reduce(O,V::add).mul(1.0/corners.size());
            V ex=corners.get(0).add(mid.mul(-1)).unit(), n=ex.cross(corners.get(1).add(mid.mul(-1))).unit();
            if(n.dot(mid)<0)n=n.mul(-1);
            V ey=n.cross(ex);
            corners.sort(Comparator.comparingDouble(v->atan2(ey.dot(v)-ey.dot(mid),ex.dot(v)-ex.dot(mid))));
            out.add(new Face(n,mid,List.copyOf(corners)));
        }
        return List.copyOf(out);
    }
    public static double dist(V p,V q){V d=p.add(q.mul(-1));return sqrt(d.dot(d));}
    public static int faceCount(Shape shape){return MESH.get(shape.ordinal()).size();}
    private static double wrap(double u){return u-floor(u);}
    private static Vertex vertex(Layer l, V v, V x, V y,double t,double size,double angle,V offset,int i){
        double u=.5,vv=.5;
        switch(l){
            case HEART, ECHO -> {u=.5+.68*v.dot(x);vv=.5-.68*v.dot(y);}
            case VEIN -> {u=(.50+.52*v.x+.28*v.z+wrap(t/9.0))*.5;vv=.50-.62*v.y+.09*v.x-.12*v.z;}
            case TRACE -> {u=(.50-.40*v.x+.31*v.z+wrap(-t/13.0))*.5;vv=.49-.31*v.y-.34*v.x+.06*v.z;}
            case SIGNAL -> {u=(.5+.6*v.dot(x)+wrap(t/6.0))*.5;vv=.5-.63*v.dot(y);}
            case GLASS -> {u=i==0?.5:(i==1?.03:.97);vv=i==0?.97:.015;}
        }
        return new Vertex(v.mul(size).yaw(angle).add(offset),u,vv);
    }
    /** span is the long-axis reference length. Set project only for the observed encounter. */
    public static List<Tri> sample(Shape shape, double seconds, double span, boolean luminous, boolean project){
        if(!Double.isFinite(seconds)||!Double.isFinite(span)||span<=0)throw new IllegalArgumentException("pose");
        ArrayList<Tri> t=new ArrayList<>();
        double yaw=.25+seconds*.13;
        V off=new V(0,span*.036*sin(seconds*.79),0);
        for(Layer l:Layer.values()){
            boolean echo=l==Layer.ECHO||l==Layer.SIGNAL;
            boolean lit=l!=Layer.HEART&&l!=Layer.GLASS;
            if((echo&&!project)||(lit&&!luminous))continue;
            double size=span*switch(l){case HEART->.950;case VEIN->.956;case TRACE->.961;case GLASS->1;case ECHO->.29;case SIGNAL->.294;};
            V offset=echo?off.add(new V(.89,.16+.045*sin(seconds*1.4),.10).mul(span)):off;
            for(Face f:MESH.get(shape.ordinal())){
                V n=f.n.yaw(yaw);
                V axis=abs(f.n.z)>.65?new V(0,1,0):new V(0,0,1);
                V x=axis.cross(f.n).unit(),y=f.n.cross(x);
                double k=max(0,min(1,.5+.37*n.y-.26*n.x+.095*n.z));
                int s=(int)(94+161*k);
                int color=switch(l){
                    case HEART -> 0xff000000 | (s<<16) | (s<<8) | min(255,s+45);
                    case VEIN -> 0xe6ffffff;
                    case TRACE -> 0xcaebebff;
                    case GLASS -> ((int)(105+145*k)<<24)|0xffffff;
                    case ECHO -> 0x9ed7deff;
                    case SIGNAL -> ((int)(145+95*sin(seconds*2.65+f.mid.x*8+f.mid.z*6))<<24)|0xffffff;
                };
                Vertex m=vertex(l,f.mid,x,y,seconds,size,yaw,offset,0);
                for(int j=0;j<f.corners.size();j++){
                    Vertex a=vertex(l,f.corners.get(j),x,y,seconds,size,yaw,offset,1);
                    Vertex b=vertex(l,f.corners.get((j+1)%f.corners.size()),x,y,seconds,size,yaw,offset,2);
                    t.add(new Tri(l,m,a,b,n,color,lit));
                }
            }
        }
        return t;
    }
}
