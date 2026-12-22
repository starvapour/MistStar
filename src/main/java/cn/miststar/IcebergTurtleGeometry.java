package cn.miststar;
import java.util.ArrayList;
import java.util.List;

/** Heavy, convex turtle carapace and independently posed visual limbs. No AI or gameplay. */
public final class IcebergTurtleGeometry {
    private IcebergTurtleGeometry(){}
    public static final int ATLAS=256, NUM_SECTORS=24;
    public static final float SCALE=2.58f/52.0f;
    public enum Surface{DOME,SKIRT,PLASTRON,HEAD,HIDE,FOOT,NAIL,EYE,BEAK}
    public record Vec(double x,double y,double z){
       public Vec add(Vec b){return new Vec(x+b.x,y+b.y,z+b.z);}
       public Vec sub(Vec b){return new Vec(x-b.x,y-b.y,z-b.z);}
       public Vec mul(double h){return new Vec(x*h,y*h,z*h);}
       public double dot(Vec b){return x*b.x+y*b.y+z*b.z;}
       public Vec cross(Vec b){return new Vec(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x);}
       public double length(){return Math.sqrt(dot(this));}
       public Vec unit(){double l=length();return l>1e-10?mul(1/l):new Vec(0,1,0);}
    }
    public record UV(float u,float v){}
    public record Quad(Surface surface,int a,int b,int c,int d,UV aUv,UV bUv,UV cUv,UV dUv){
        public int vertex(int k){return switch(k){case 0->a;case 1->b;case 2->c;case 3->d;default->throw new IndexOutOfBoundsException(k);};}
        public UV uv(int k){return switch(k){case 0->aUv;case 1->bUv;case 2->cUv;case 3->dUv;default->throw new IndexOutOfBoundsException(k);};}
    }
    public record Snapshot(List<Vec> positions,List<Vec> normals,List<Quad> quads,List<Vec> feet){}
    private static final Vec up=new Vec(0,1,0), zero=new Vec(0,0,0);
    private static double clamp(float x){return Float.isFinite(x)?Math.max(0,Math.min(x,1)):0;}
    private static UV uv(double x,double y){return new UV((float)(x/ATLAS),(float)(y/ATLAS));}
    private static Vec rot(Vec v,double a,double b,double c){
       double x=v.x,y=v.y*Math.cos(a)-v.z*Math.sin(a),z=v.y*Math.sin(a)+v.z*Math.cos(a);
       double X=x*Math.cos(b)+z*Math.sin(b),Z=-x*Math.sin(b)+z*Math.cos(b);
       return new Vec(X*Math.cos(c)-y*Math.sin(c),X*Math.sin(c)+y*Math.cos(c),Z);
    }
    private static final class Build {
       final ArrayList<Vec> P=new ArrayList<>();
       final ArrayList<Quad> Q=new ArrayList<>();
       int p(Vec p){int i=P.size();P.add(p);return i;}
       void f(Surface k,int a,int b,int c,int d,double u,double v,double U,double V){
           Q.add(new Quad(k,a,b,c,d,uv(u,v),uv(U,v),uv(U,V),uv(u,V)));
       }
       void face(Surface k,Vec a,Vec b,Vec c,Vec d,double u,double v,double U,double V){
           f(k,p(a),p(b),p(c),p(d),u,v,U,V);
       }
       void box(Surface k,Vec origin,Vec dim,double ax,double ay,double az,
                          double u,double v,double w,double h){
          Vec[] C=new Vec[8];int at=0;
          for(int x:new int[]{-1,1}) for(int y:new int[]{-1,1})for(int z:new int[]{-1,1}){
                Vec p=new Vec(x*dim.x*.5,y*dim.y*.5,z*dim.z*.5);
                C[at++]=origin.add(rot(p,ax,ay,az));
          }
          for(int[] j:new int[][]{{0,4,6,2},{1,3,7,5},{0,2,3,1},{4,5,7,6},{2,6,7,3},{0,1,5,4}}){
             // 独立角点使外表面保留硬边
             face(k,C[j[3]],C[j[2]],C[j[1]],C[j[0]],u,v,w,h);
          }
       }
       void link(Surface k,Vec a,Vec b,double w,double d,double ew,double ed,
                           double u,double v,double U,double V){
          Vec T=b.sub(a).unit(),R=T.cross(up).unit(),Y=R.cross(T).unit();
          // 肢节彼此交叠以免游动时脱节
          a=a.sub(T.mul(.55));b=b.add(T.mul(.58));
          Vec[] P=new Vec[8];int n=0;
          for(int i:new int[]{0,1}){
            var e=i==0?a:b;double hh=i==0?w:ew, dd=i==0?d:ed;
            for(int j=0;j<4;j++){
              double ss=(j==0||j==3)?1:-1,tt=j<2?1:-1;
              P[n++]=e.add(R.mul(ss*hh*.5)).add(Y.mul(tt*dd*.5));
            }
          }
          for(int j=0;j<4;j++)face(k,P[j+4],P[(j+1)%4+4],P[(j+1)%4],P[j],u,v,U,V);
          face(k,P[0],P[1],P[2],P[3],u,v,U,V);
          face(k,P[7],P[6],P[5],P[4],u,v,U,V);
       }
       Snapshot finish(List<Vec> feet){
          Vec[] normal=new Vec[P.size()];for(int i=0;i<normal.length;i++)normal[i]=zero;
          for(var q:Q){
            var a=P.get(q.a());var b=P.get(q.b());var c=P.get(q.c());var d=P.get(q.d());
            var n=b.sub(a).cross(c.sub(a));var m=c.sub(a).cross(d.sub(a));
            normal[q.a()]=normal[q.a()].add(n).add(m);normal[q.b()]=normal[q.b()].add(n);
            normal[q.c()]=normal[q.c()].add(n).add(m);normal[q.d()]=normal[q.d()].add(m);
          }
          var out=new ArrayList<Vec>();for(Vec v:normal)out.add(v.unit());
          return new Snapshot(List.copyOf(P),List.copyOf(out),List.copyOf(Q),List.copyOf(feet));
       }
    }
    /** A faceted carapace, not an iceberg or another carried object. */
    static void shell(Build b){
       // 逐圈改变半径和高度形成背甲弧度
       final double[][] section={{.68,-.1},{.86,1.36},{.975,3.74},{1.0,5.72},{.925,8.43},{.762,12.63},{.536,15.06},{.286,16.30},{.13,16.72}};
       final int start=b.P.size(), L=section.length;
       for(int i=0;i<L;i++){
          var q=section[i];
          for(int j=0;j<NUM_SECTORS;j++){
             double t=j*2*Math.PI/NUM_SECTORS;
             double sway=.19*Math.cos(t*2)+.135*Math.sin(t*5+.5);
             double widen=1+.028*Math.cos(t*4)-.023*Math.sin(t);
             double X=15.35*q[0]*Math.cos(t)*widen;
             double Z=18.70*q[0]*Math.sin(t)*(1+.044*Math.cos(t*2))+.40*(1-q[0]);
             double Y=q[1]+sway*(1.1-.20*i/8.);
             b.p(new Vec(X,Y,Z));
          }
       }
       for(int i=0;i<L-1;i++) for(int k=0;k<NUM_SECTORS;k++){
          int n=(k+1)%NUM_SECTORS;
          int a=start+i*NUM_SECTORS+k,c=start+i*NUM_SECTORS+n,d=start+(i+1)*NUM_SECTORS+n,e=start+(i+1)*NUM_SECTORS+k;
          double x=4.+k*244./NUM_SECTORS,X=4.+(k+1)*244./NUM_SECTORS;
          double y=6+i*13.0,Y=6+(i+1)*13.0;
          if(i==0)b.f(Surface.PLASTRON,a,e,d,c,13,156,46,171);
          else b.Q.add(new Quad(i<3?Surface.SKIRT:Surface.DOME,a,e,d,c,uv(x,y),uv(x,Y),uv(X,Y),uv(X,y)));
       }
       int bot=b.p(new Vec(0,-.25,0)), top=b.p(new Vec(0,16.87,.44));
       for(int k=0;k<NUM_SECTORS;k++){
           int n=(k+1)%NUM_SECTORS;
           b.f(Surface.PLASTRON,start+k,start+n,bot,bot,12,158,45,171);
           b.f(Surface.DOME,start+(L-1)*NUM_SECTORS+n,start+(L-1)*NUM_SECTORS+k,top,top,10,111,46,124);
       }
    }
    public static Snapshot frame(float phase,float paddle){
       double p=Float.isFinite(phase)?(phase%64f)*2*Math.PI/64.:0,sw=clamp(paddle);
       var b=new Build();shell(b);
       var feet=new ArrayList<Vec>();
       double pitch=.02+.08*sw*Math.sin(p+.39),yaw=.16*sw*Math.sin(p*.87);
       var neck=new Vec(.34*sw*Math.sin(p),1.83,-17.6);
       var jaw=new Vec(.69*sw*Math.sin(p),1.39+.42*sw*Math.sin(p+.55),-23.35-.36*sw);
       b.link(Surface.HIDE,neck,jaw,7.0,5.15,5.05,4.05,70,151,102,180);
       b.box(Surface.HEAD,jaw.add(new Vec(0,.12,-1.32)),new Vec(7.1,5.8,6.84),pitch,yaw,0,16,188,53,219);
       b.box(Surface.HEAD,jaw.add(new Vec(0,1.33,-.79)),new Vec(6.3,2.60,5.40),pitch,yaw,0,22,190,50,217);
       b.box(Surface.BEAK,jaw.add(new Vec(0,-1.17,-4.25)),new Vec(5.15,1.92,2.9),pitch,yaw,0,162,187,202,216);
       b.box(Surface.BEAK,jaw.add(new Vec(0,-2.03,-3.15)),new Vec(5.45,1.5,3.25),pitch,yaw,0,180,203,212,234);
       for(int s:new int[]{-1,1}){
          b.box(Surface.EYE,jaw.add(rot(new Vec(s*3.5,.85,-2.48),pitch,yaw,0)),
             new Vec(.53,1.80,2.38),pitch,yaw,0,214,159,237,179);
       }
       b.link(Surface.HIDE,new Vec(0,1.2,16.6),new Vec(.58*sw*Math.sin(p),.71,21.45),
           2.75,2.25,1.42,1.37,96,164,140,182);
       b.link(Surface.HIDE,new Vec(.58*sw*Math.sin(p),.71,21.45),new Vec(.95*sw*Math.sin(p+.23),.37,22.2),
           1.46,1.34,.75,.67,96,164,140,182);
       for(int s:new int[]{-1,1})for(int j=0;j<2;j++){
          double a=p+(s<0?0:Math.PI)+j*.88, v0=sw*Math.sin(a),v1=sw*Math.cos(a);
          boolean front=j==0;
          Vec root=new Vec(s*(front?10.1:10.36),front?2.07:1.79,front?-10.8:10.06);
          Vec el=new Vec(s*(front?16.54:15.34)-s*sw*.87*(1-Math.cos(a)),
              (front?.96:.63)+v1*2.04, (front?-12.62:11.24)+v0*3.34);
          Vec hand=new Vec(s*(front?22.04:19.42)-s*sw*(1.14+.85*Math.sin(a)),
              (front?-.43:-.68)+v1*3.07,(front?-14.09:13.42)+v0*(front?4.04:3.21));
          b.link(Surface.HIDE,root,el,front?6.1:5.4,front?4.8:4.22,front?5.0:4.7,2.94,73,152,113,182);
          b.link(Surface.FOOT,el,hand,front?5.30:5.27,front?2.83:2.66,front?4.55:4.33,1.89,15,218,69,250);
          Vec T=hand.sub(el).unit();Vec R=T.cross(up).unit();
          b.link(Surface.FOOT,hand.sub(T.mul(.82)),hand.add(T.mul(1.85)),front?4.64:4.38,1.95,3.47,1.33,23,219,69,250);
          for(int k:new int[]{-1,1}){
             Vec start=hand.add(T.mul(1.59)).add(R.mul(.74*k));
             b.link(Surface.NAIL,start,start.add(T.mul(.63)),.67,.48,.39,.21,126,187,142,207);
          }
          feet.add(hand);
       }
       return b.finish(feet);
    }
}
