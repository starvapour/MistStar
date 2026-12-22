package cn.miststar;
import java.util.ArrayList;
import java.util.List;

/** Fictional quadrupedal visual study, with an isolated local short-hop pose slider. */
public final class DarkeyeVaultRunnerGeometry {
    private DarkeyeVaultRunnerGeometry(){}
    public static final int ATLAS=256;
    public static final float SCALE=.038f;
    public enum Surface { TRUNK, HEAD, TAIL, TAIL_SAC, LEG, SOLE, EYE }
    public record V(double x,double y,double z) {
        public V add(V a){return new V(x+a.x,y+a.y,z+a.z);}
        public V sub(V a){return new V(x-a.x,y-a.y,z-a.z);}
        public V mul(double f){return new V(x*f,y*f,z*f);}
        public V cross(V a){return new V(y*a.z-z*a.y,z*a.x-x*a.z,x*a.y-y*a.x);}
        public double dot(V a){return x*a.x+y*a.y+z*a.z;}
        public double len(){return Math.sqrt(dot(this));}
        V unit(){double d=len();return d>1e-10?mul(1/d):new V(0,1,0);}
    }
    public record UV(float u,float v){}
    public record Face(Surface surface,int a,int b,int c,int d,UV aUv,UV bUv,UV cUv,UV dUv) {
        public int vertex(int k){return switch(k){case 0->a;case 1->b;case 2->c;case 3->d;default->throw new IndexOutOfBoundsException();};}
        public UV uv(int k){return switch(k){case 0->aUv;case 1->bUv;case 2->cUv;case 3->dUv;default->throw new IndexOutOfBoundsException();};}
    }
    public record Frame(List<V> positions,List<V> normals,List<Face> quads,List<V> footCenters,List<V> hipCenters,
                        List<V> headProfile,List<V> tailWidths,double lift){}
    private record Ring(double z,double x,double y,double w,double h){}
    private static Ring r(double z,double x,double y,double w,double h){return new Ring(z,x,y,w,h);}
    private static final Ring[] BODY={r(-13.10,0,8.5,.57,.64),r(-11.92,0,8.23,.82,.88),
      r(-10.50,0,7.76,1.26,1.08),r(-8.95,0,7.42,1.7,1.31),r(-7.49,0,7.24,2.05,1.75),
      r(-5.03,0,7.18,2.35,2.08),r(-2.24,0,7.15,2.31,2.18),r(.63,0,7.24,1.92,1.82),
      r(2.82,0,7.33,1.87,1.78),r(5.01,0,7.42,2.12,1.93),r(7.08,0,7.58,1.54,1.51),
      r(8.64,0,7.61,.92,.97),r(9.45,0,7.57,.66,.68)};
    private static final Ring[] HEAD={r(-17.21,0,8.48,.44,.37),r(-16.68,0,8.77,1.06,.82),
       r(-15.83,0,9.11,1.99,1.48),r(-14.68,0,9.21,2.66,1.93),
       r(-13.40,0,9.15,2.34,1.62),r(-12.35,0,8.81,1.61,1.14),r(-11.71,0,8.53,.74,.67)};
    // Eight dominant outline corners plus two shallow cheeks. The brow is broad, the lower end tapers.
    private static final double[][] FACE={{.91,.56},{.78,.89},{.35,.95},{-.35,.95},{-.78,.89},{-.91,.56},
      {-.64,-.10},{-.26,-.76},{0,-.98},{.26,-.76},{.64,-.10}};
    private static final Ring[] TAIL={r(9.16,.04,7.61,.63,.63),r(11.08,.20,7.51,.59,.58),r(13.02,.53,7.20,.52,.51),
      r(14.89,1.02,6.79,.48,.45),r(16.68,1.54,6.25,.46,.46),r(18.08,1.87,5.87,.68,.64),
      r(19.09,2.03,5.62,1.13,.93),r(20.40,2.09,5.46,1.57,1.39),r(21.93,2.24,5.47,1.66,1.51),
      r(23.25,2.21,5.52,1.39,1.29),r(24.20,2.14,5.57,.87,.87),r(24.82,2.09,5.57,.37,.38)};
    private static V v(double x,double y,double z){return new V(x,y,z);}
    private static UV px(double x,double y){return new UV((float)(x/ATLAS),(float)(y/ATLAS));}
    private static final class B {
       final List<V> pt=new ArrayList<>(),n=new ArrayList<>();
       final List<Face> f=new ArrayList<>();
       final double lift,bob,pitch,arc;
       B(double k){
          double s=Math.sin(Math.PI*k);
          this.arc=s*s;this.lift=4.46*arc;
          this.bob=.19*Math.sin(2*Math.PI*k)*arc;
          this.pitch=.123*Math.cos(Math.PI*k)*arc;
       }
       V tilt(V p){double s=Math.sin(pitch),c=Math.cos(pitch);return v(p.x(),p.y()*c-p.z()*s,p.y()*s+p.z()*c);}
       V body(V p){return tilt(p.sub(v(0,7.25,0))).add(v(0,7.25+lift+bob,0));}
       int add(V p,V d){pt.add(p);n.add(d.unit());return pt.size()-1;}
       void q(Surface s,int a,int c,int d,int e,double x,double y,double X,double Y){
          f.add(new Face(s,a,c,d,e,px(x,y),px(x,Y),px(X,Y),px(X,y)));
       }
       void tri(Surface s,int a,int c,int d,double x,double y){
          f.add(new Face(s,a,c,d,d,px(x-1,y-1),px(x+1,y-1),px(x,y+1),px(x,y+1)));
       }
       Frame done(List<V> feet,List<V> hips,List<V> face,List<V> tail){
          return new Frame(List.copyOf(pt),List.copyOf(n),List.copyOf(f),List.copyOf(feet),List.copyOf(hips),
             List.copyOf(face),List.copyOf(tail),lift);
       }
    }
    private static void bodyTube(B b,Ring[] r,Surface s,int n,double x,double X,double y,double Y,
                  List<V> marks) {
       int[][] k=new int[r.length][n];
       boolean head=s==Surface.HEAD,tail=s==Surface.TAIL;
       for(int i=0;i<r.length;i++){
         Ring a=r[i];
         Ring prev=r[Math.max(0,i-1)],next=r[Math.min(r.length-1,i+1)];
         double dw=(next.w-prev.w)/(next.z-prev.z);
         double dh=(next.h-prev.h)/(next.z-prev.z);
         double dx=tail?b.arc*.44*Math.sin((a.z-9)*.28):0;
         for(int j=0;j<n;j++){
           double p=j*2*Math.PI/n,sn=head?FACE[j][1]:Math.sin(p),cs=head?FACE[j][0]:Math.cos(p);
           V q=v(a.x+dx+a.w*cs,a.y+a.h*sn,a.z);
           k[i][j]=b.add(b.body(q),b.tilt(v(cs/a.w,sn/a.h,-cs*cs*dw/a.w-sn*sn*dh/a.h)));
         }
         if(head&&i==3)for(int j=0;j<n;j++)marks.add(b.pt.get(k[i][j]));
         if(tail) {
            marks.add(b.pt.get(k[i][0]));
            marks.add(b.pt.get(k[i][n/2]));
         }
       }
       for(int i=0;i<r.length-1;i++)for(int j=0;j<n;j++){
         int p=(j+1)%n;
         Surface layer=tail&&i>=6?Surface.TAIL_SAC:s;
         double a=x+(X-x)*i/(r.length-1),c=x+(X-x)*(i+1)/(r.length-1);
         b.q(layer,k[i][j],k[i][p],k[i+1][p],k[i+1][j],a,y+(Y-y)*j/n,c,y+(Y-y)*(j+1)/n);
       }
       for(int i:new int[]{0,r.length-1}){
         Ring a=r[i];int end=i==0?-1:1;
         int C=b.add(b.body(v(a.x+(tail?b.arc*.44*Math.sin((a.z-9)*.28):0),a.y,a.z+.09*end)),b.tilt(v(0,0,end)));
         for(int j=0;j<n;j++){
           int p=(j+1)%n;
           b.tri(tail&&end>0?Surface.TAIL_SAC:s,k[i][end<0?p:j],k[i][end<0?j:p],C,end<0?x+4:X-4,(y+Y)*.5);
         }
       }
    }
    private static void limbTube(B b,Surface s,V[] p,double[] r,int ends,double x,double y,double X,double Y) {
       int[][] K=new int[p.length][ends];V[] axis=new V[p.length];
       for(int i=0;i<p.length;i++){
          V d=p[Math.min(i+1,p.length-1)].sub(p[Math.max(i-1,0)]).unit();
          V u=v(0,1,0).cross(d);if(u.len()<.19)u=v(0,0,1).cross(d);
          u=u.unit();V w=d.cross(u).unit();axis[i]=d;
          for(int j=0;j<ends;j++){
             double a=2*Math.PI*j/ends;
             V n=u.mul(Math.cos(a)).add(w.mul(Math.sin(a)));
             K[i][j]=b.add(p[i].add(n.mul(r[i])),n);
          }
       }
       for(int i=0;i<p.length-1;i++)for(int j=0;j<ends;j++){
          int k=(j+1)%ends;
          b.q(s,K[i][j],K[i][k],K[i+1][k],K[i+1][j],x+(X-x)*i/(p.length-1),
            y+(Y-y)*j/ends,x+(X-x)*(i+1)/(p.length-1),y+(Y-y)*(j+1)/ends);
       }
       for(int i:new int[]{0,p.length-1}){
          int d=i==0?-1:1,o=b.add(p[i].add(axis[i].mul(.025*d)),axis[i].mul(d));
          for(int j=0;j<ends;j++){
            int k=(j+1)%ends;b.tri(s,K[i][d<0?k:j],K[i][d<0?j:k],o,x+4,(y+Y)/2);
          }
       }
    }
    private static void sole(B b,V f,double s,boolean fore){
       // Broad rounded pressure pad rather than grasping claws; ordinary blunt toes.
       double[][] rim={{-.59,-.62},{0,-.80},{.59,-.62},{.73,-.13},{.55,.49},{0,.65},{-.55,.49},{-.73,-.13}};
       int[][] row=new int[3][rim.length];
       for(int i=0;i<3;i++)for(int j=0;j<rim.length;j++){
           double x=rim[j][0],z=rim[j][1],u=i==1?1:i==0?.90:.72;
           V p=v(f.x()+x*u+(fore?0:s*.05),f.y()+new double[]{0,.18,.48}[i],f.z()+z*u*(fore?1:1.09));
           row[i][j]=b.add(p,v(x,i==0?-.58:i==2?.66:.13,z));
       }
       for(int i=0;i<2;i++)for(int j=0;j<rim.length;j++){
         int k=(j+1)%rim.length;
         b.q(Surface.SOLE,row[i][j],row[i+1][j],row[i+1][k],row[i][k],176+7*i,112+3*j,183+7*i,115+3*j);
       }
       for(int i:new int[]{0,2}){
         int sign=i==0?-1:1;
         int c=b.add(f.add(v(0,i==0?0:.51,0)),v(0,sign,0));
         for(int j=0;j<rim.length;j++){
           int k=(j+1)%rim.length;b.tri(Surface.SOLE,row[i][sign>0?k:j],row[i][sign>0?j:k],c,192,130);
         }
       }
    }
    private static void limb(B b,boolean fore,int s,List<V> feet,List<V> hips) {
       double l=b.arc;
       double z=fore?-5.75:5.56;
       V H=b.body(v(s*(fore?1.55:1.48),6.96,z));hips.add(H);
       V foot=v(s*((fore?1.85:1.89)-.17*l),l*(fore?5.14:4.73),z+(fore?-1.11*l:1.31*l));
       feet.add(foot);
       V knee=v(s*(fore?1.91:2.08),3.92+b.lift+(fore?.31:-.08)*l,z+(fore?-1.11:1.34)+(fore?.43:-.68)*l);
       V shin=v(s*(fore?1.85:1.94),1.13+foot.y()-.16*l,foot.z()+(fore?.29:-.33));
       V point=foot.add(v(0,.44,.08));
       limbTube(b,Surface.LEG,new V[]{H,H.mul(.48).add(knee.mul(.52)).add(v(s*.12,.12,0)),knee,shin,point},
             new double[]{fore?.63:.71,fore?.64:.70,.52,.35,.36},8,5,109,161,162);
       sole(b,foot,s,fore);
    }
    private static void eye(B b,int s){
       // Rounded inset oval, not a rectangular housing, mapped through only ordinary packed light.
       V O=v(s*1.954,10.09,-15.58),out=v(s*.64,.12,-.77).unit();
       V U=v(0,1,0).cross(out).unit(),W=out.cross(U).unit();
       double[] z={-.22,-.12,-.025,.060,.096},scale={.28,.73,1.,.77,.32};
       int[][] ring=new int[5][12];
       for(int i=0;i<5;i++)for(int j=0;j<12;j++){
           double a=j*Math.PI/6.;V u=U.mul(Math.cos(a)),w=W.mul(Math.sin(a));
           V pos=O.add(out.mul(z[i])).add(u.mul(.470*scale[i])).add(w.mul(.348*scale[i]));
           V n=out.mul(z[i]*8.3).add(u.mul(.67)).add(w.mul(.71));
           ring[i][j]=b.add(b.body(pos),b.tilt(n));
       }
       for(int i=0;i<4;i++)for(int j=0;j<12;j++){
          int k=(j+1)%12;
          b.q(Surface.EYE,ring[i][j],ring[i][k],ring[i+1][k],ring[i+1][j],
             208+8*i,232+17.*j/12.,216+8*i,232+17.*(j+1)/12.);
       }
       for(int i:new int[]{0,4}){
          int d=i==0?-1:1;
          int o=b.add(b.body(O.add(out.mul(z[i]+.012*d))),b.tilt(out.mul(d)));
          for(int j=0;j<12;j++){
             int k=(j+1)%12;b.tri(Surface.EYE,ring[i][d<0?k:j],ring[i][d<0?j:k],o,226,240);
          }
       }
    }
    public static Frame frame(float phase) {
       double k=Float.isFinite(phase)?Math.max(0,Math.min(1,phase)):0;
       if(k==1)k=0;
       var b=new B(k);
       var ft=new ArrayList<V>();var hp=new ArrayList<V>();var face=new ArrayList<V>();var tail=new ArrayList<V>();
       bodyTube(b,BODY,Surface.TRUNK,16,6,247,6,90,null);
       bodyTube(b,HEAD,Surface.HEAD,FACE.length,6,96,170,228,face);
       bodyTube(b,TAIL,Surface.TAIL,14,105,247,169,228,tail);
       for(int s:new int[]{-1,1}){limb(b,true,s,ft,hp);limb(b,false,s,ft,hp);eye(b,s);}
       return b.done(ft,hp,face,tail);
    }
}
