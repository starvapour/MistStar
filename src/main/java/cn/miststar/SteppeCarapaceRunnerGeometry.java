package cn.miststar;
import java.util.ArrayList;
import java.util.List;

/** Naturally ridged terrestrial animal and six independently posed visual limbs. No AI or gameplay. */
public final class SteppeCarapaceRunnerGeometry {
    private SteppeCarapaceRunnerGeometry(){}
    public static final int ATLAS=256, NUM_SECTORS=10;
    public static final float SCALE=.106f;
    public enum Surface{BACK,RIDGE,FLANK,BELLY,HEAD,HIDE,FOOT,EYE,MUZZLE}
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
             // face winding defined outward, with separate corners for sharp hard-edge shade.
             face(k,C[j[3]],C[j[2]],C[j[1]],C[j[0]],u,v,w,h);
          }
       }
       void link(Surface k,Vec a,Vec b,double w,double d,double ew,double ed,
                           double u,double v,double U,double V){
          Vec T=b.sub(a).unit(),R=T.cross(up).unit(),Y=R.cross(T).unit();
          // Preserve enough internal overlap between each anatomical joint, never a detached paddle.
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
    /** Long thorax with dorsal ridges continuous with the outer non-detachable carapace. */
    private static void shell(Build b){
       final double[][] R={
         {-20.7,3.50,10.09,16.7,17.7},{-16.4,5.10,9.41,18.7,20.6},
         {-12.9,6.70,8.68,19.5,23.9},{-9.1,6.82,8.40,18.66,21.55},
         {-5.9,7.20,7.99,19.10,24.5},{-1.7,7.15,7.88,18.45,21.86},
         {2.3,6.92,7.69,18.35,23.6},{6.5,6.55,7.63,16.74,20.71},
         {9.3,6.30,7.40,16.24,21.67},{12.4,5.60,7.30,14.66,17.57},
         {16.0,4.23,7.58,13.63,16.42},{19.0,2.38,7.92,11.77,13.64}};
       final int m=NUM_SECTORS;
       for(int i=0;i<R.length;i++){
          double z=R[i][0],w=R[i][1],bot=R[i][2],top=R[i][3],tip=R[i][4];
          b.p(new Vec(-.92*w,bot+.91,z)); b.p(new Vec(-w,bot+3.0,z));
          b.p(new Vec(-.97*w,top-4.1,z));b.p(new Vec(-.49*w,top-1.18,z));
          b.p(new Vec(.26*Math.sin(i*.62),tip,z));
          b.p(new Vec(.48*w,top-.94,z));b.p(new Vec(.951*w,top-4.45,z));
          b.p(new Vec(w,bot+3.0,z));b.p(new Vec(.92*w,bot+.88,z));
          b.p(new Vec(.04,bot-.12,z));
       }
       for(int i=0;i<R.length-1;i++)for(int k=0;k<m;k++){
           int n=(k+1)%m; int a=i*m+k,p=i*m+n,q=(i+1)*m+n,r=(i+1)*m+k;
           Surface mark=(k==3||k==4)?Surface.RIDGE:
             ((k==2||k==5)?Surface.BACK:((k==0||k==7||k==8||k==9)?Surface.BELLY:Surface.FLANK));
           double x=4.+244.*i/(R.length-1),X=4.+244.*(i+1)/(R.length-1);
           double y=5.+111.*k/m,Y=5.+111.*(k+1)/m;
           b.Q.add(new Quad(mark,r,q,p,a,uv(X,y),uv(X,Y),uv(x,Y),uv(x,y)));
       }
       for(int i:new int[]{0,R.length-1}){
          int centre=b.p(new Vec(0,(R[i][2]+R[i][3])*0.5,R[i][0]+(i==0?-.03:.01)));
          for(int k=0;k<m;k++){
             int nn=(k+1)%m;
             int a=i*m+k,c=i*m+nn;
             if(i>0){int swap=a;a=c;c=swap;}
             b.f(Surface.FLANK,a,c,centre,centre,10,122,37,144);
          }
       }
    }
    public record Track(Vec root,Vec knee,Vec toe,boolean planted){}
    private static double period(double x){return Double.isFinite(x)?x-Math.floor(x):0;}
    public static Track foot(int side,int pair,float walkPhase,float run){
        if(Math.abs(side)!=1||pair<0||pair>2)throw new IllegalArgumentException("leg anatomy");
        double g=clamp(run);
        double p=period(walkPhase+(side<0?0:.5)+.5*(pair%2)), contact=.67;
        boolean planted=g==0||p<=contact;
        double a=planted?p/contact:(p-contact)/(1-contact);
        double st=planted?(-.5+a):.5-Math.pow(a,2)*(3.-2.*a);
        double rise=planted?0:g*Math.sin(Math.PI*a);
        double baseline=new double[]{-14.66,-2.17,10.6}[pair];
        double z=baseline+st*g*(5.1+pair*.64);
        double x=side*(10.45+.51*pair+.78*Math.sin(pair*1.35));
        Vec root=new Vec(side*new double[]{4.75,5.48,4.74}[pair],new double[]{11.54,10.53,9.76}[pair],baseline+1.51);
        Vec knee=new Vec(side*(new double[]{9.49,10.31,9.41}[pair]),new double[]{7.89,7.43,6.79}[pair]+rise*1.15,
                           baseline+new double[]{-1.62,.61,2.05}[pair]+(z-baseline)*.51);
        return new Track(root,knee,new Vec(x,rise*2.90,z),planted);
    }
    public static Snapshot frame(float phase,float run){
       double g=clamp(run),p=period(phase)*2*Math.PI;
       var b=new Build();shell(b);
       var finals=new ArrayList<Vec>();
       var neck=new Vec(.40*g*Math.sin(p+.3),11.47+.23*g*Math.sin(p),-19.7);
       var head=new Vec(.66*g*Math.sin(p+.3),11.02+.39*g*Math.sin(p+.5),-24.1);
       b.link(Surface.HIDE,neck,head,5.89,5.2,4.35,4.01,78,154,112,179);
       b.box(Surface.HEAD,head,new Vec(7.56,5.72,6.85),0,.07*g*Math.sin(p),0,10,190,48,219);
       b.box(Surface.HEAD,head.add(new Vec(0,1.66,.7)),new Vec(5.65,2.86,4.9),0,.07*g*Math.sin(p),0,13,192,45,219);
       b.box(Surface.MUZZLE,head.add(new Vec(0,-1.32,-3.26)),new Vec(5.37,2.63,2.4),0,.06*g*Math.sin(p),0,171,190,207,218);
       for(int s:new int[]{-1,1}){
          b.box(Surface.EYE,head.add(new Vec(s*3.77,.77,-1.69)),new Vec(.58,1.26,1.75),
                 0,s*.11,0,214,161,234,177);
          for(int j=0;j<3;j++){
             var q=foot(s,j,phase,run);
             double t=j==0?3.65:3.91;
             b.link(Surface.HIDE,q.root(),q.knee(),t,t*.93,2.47,2.52,67,152,115,182);
             b.link(Surface.FOOT,q.knee(),q.toe().add(new Vec(0,1.16,0)),2.73,2.83,1.88,1.96,14,219,71,250);
             Vec f=q.toe().add(new Vec(0,.58,-.44));
             b.box(Surface.FOOT,f,new Vec(2.45,1.16,2.87),0,s*.19,0,22,219,69,250);
             finals.add(q.toe());
          }
       }
       return b.finish(finals);
    }
}
