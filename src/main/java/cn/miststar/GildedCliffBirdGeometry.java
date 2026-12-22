package cn.miststar;
import java.util.ArrayList;
import java.util.List;

/** An unregistered broad-wing golden bird art rig. Two pose parameters only. */
public final class GildedCliffBirdGeometry {
    private GildedCliffBirdGeometry(){}
    public static final int ATLAS=256;
    /** Candidate drawing scale only; never an assertion of a novel body measurement. */
    public static final float SCALE=.0475f;
    public enum Surface { BODY, HEAD, BEAK, EYE, WING, COVERT, PRIMARY, TAIL, SADDLE, FOOT }
    public record V(double x,double y,double z){
       public V add(V a){return new V(x+a.x,y+a.y,z+a.z);}
       public V sub(V a){return new V(x-a.x,y-a.y,z-a.z);}
       public V mul(double d){return new V(x*d,y*d,z*d);}
       public double dot(V a){return x*a.x+y*a.y+z*a.z;}
       public V cross(V a){return new V(y*a.z-z*a.y,z*a.x-x*a.z,x*a.y-y*a.x);}
       public double len(){return Math.sqrt(dot(this));}
       V unit(){double n=len();return n>1e-10?mul(1/n):new V(0,1,0);}
    }
    public record UV(float u,float v){}
    public record Face(Surface surface,int a,int b,int c,int d,UV aUV,UV bUV,UV cUV,UV dUV){
       public int vertex(int i){return switch(i){case 0->a;case 1->b;case 2->c;case 3->d;default->throw new IndexOutOfBoundsException();};}
       public UV uv(int i){return switch(i){case 0->aUV;case 1->bUV;case 2->cUV;case 3->dUV;default->throw new IndexOutOfBoundsException();};}
    }
    public record Frame(List<V> positions,List<V> normals,List<Face> quads,List<V> saddleRoots,List<V> saddleTips,
         List<V> wingBones,List<V> primaryTips,List<V> feet){}
    private record Band(double z,double h,double w,double d){}
    private static Band g(double z,double h,double w,double d){return new Band(z,h,w,d);}
    private static final Band[] BODY={g(-10.9,8.70,.66,.72),g(-9.31,8.13,1.28,1.42),g(-7.60,7.79,2.20,2.10),
      g(-5.63,7.65,3.04,2.82),g(-3.11,7.75,3.81,3.15),g(-.15,7.77,3.96,3.30),
      g(2.67,7.75,3.59,3.00),g(5.15,7.63,2.91,2.48),g(7.46,7.66,1.89,1.55),
      g(9.02,7.75,.96,.95),g(9.61,7.78,.45,.52)};
    private static final Band[] HEAD={g(-14.16,9.17,.49,.57),g(-13.69,9.34,1.09,1.10),g(-12.74,9.54,1.63,1.53),
      g(-11.66,9.50,1.69,1.58),g(-10.63,9.28,1.42,1.40),g(-9.92,8.92,.87,.91)};
    private static final Band[] BEAK={g(-15.67,8.83,.12,.17),g(-15.35,9.01,.38,.29),g(-14.67,9.18,.64,.42),g(-13.79,9.18,.72,.52)};
    private static V v(double x,double y,double z){return new V(x,y,z);}
    private static V lerp(V a,V b,double t){return a.mul(1-t).add(b.mul(t));}
    private static UV px(double x,double y){return new UV((float)(x/ATLAS),(float)(y/ATLAS));}
    private static double finite(float s,double a,double z){return Float.isFinite(s)?Math.max(a,Math.min(z,s)):0;}
    private static final class B {
      List<V> p=new ArrayList<>(),n=new ArrayList<>();List<Face> q=new ArrayList<>();
      int pt(V x,V y){p.add(x);n.add(y.unit());return p.size()-1;}
      void face(Surface m,int a,int c,int d,int e,double x,double y,double X,double Y){
           q.add(new Face(m,a,c,d,e,px(x,y),px(x,Y),px(X,Y),px(X,y)));
      }
      void tri(Surface m,int a,int c,int d,double x,double y){
           q.add(new Face(m,a,c,d,d,px(x-1,y-1),px(x+1,y-1),px(x,y+1),px(x,y+1)));
      }
      Frame done(List<V> sr,List<V> st,List<V> wb,List<V> pt,List<V> feet){
        return new Frame(List.copyOf(p),List.copyOf(n),List.copyOf(q),List.copyOf(sr),List.copyOf(st),
             List.copyOf(wb),List.copyOf(pt),List.copyOf(feet));
      }
    }
    private static void shell(B b,Surface s,Band[] row,int k,double x,double X,double y,double Y) {
       int[][] id=new int[row.length][k];
       for(int i=0;i<row.length;i++){
         Band n=row[i];Band lo=row[Math.max(0,i-1)],hi=row[Math.min(row.length-1,i+1)];
         double dx=(hi.w-lo.w)/(hi.z-lo.z),dy=(hi.d-lo.d)/(hi.z-lo.z);
         for(int j=0;j<k;j++){
           double a=j*2*Math.PI/k,c=Math.cos(a),t=Math.sin(a);
           id[i][j]=b.pt(v(c*n.w,n.h+t*n.d,n.z),v(c/n.w,t/n.d,-c*c*dx/n.w-t*t*dy/n.d));
         }
       }
       for(int i=0;i<row.length-1;i++)for(int j=0;j<k;j++){
         int p=(j+1)%k;
         b.face(s,id[i][j],id[i][p],id[i+1][p],id[i+1][j],x+(X-x)*i/(row.length-1),
                y+(Y-y)*j/k,x+(X-x)*(i+1)/(row.length-1),y+(Y-y)*(j+1)/k);
       }
       for(int i:new int[]{0,row.length-1}){
          Band a=row[i];int end=i==0?-1:1,o=b.pt(v(0,a.h,a.z+.06*end),v(0,0,end));
          for(int j=0;j<k;j++){int p=(j+1)%k;b.tri(s,id[i][end<0?p:j],id[i][end<0?j:p],o,x+3,(y+Y)/2);}
       }
    }
    private static void tube(B b,Surface t,V[] points,double[] rad,int sides,
                    double x,double y,double X,double Y,V terminal){
      int[][] coords=new int[points.length][sides];V[] axis=new V[points.length];
      for(int i=0;i<points.length;i++){
        V tang=points[Math.min(i+1,points.length-1)].sub(points[Math.max(i-1,0)]).unit();axis[i]=tang;
        V U=v(0,1,0).cross(tang);if(U.len()<.18)U=v(0,0,1).cross(tang);
        U=U.unit();V W=tang.cross(U).unit();
        for(int j=0;j<sides;j++){
           double a=j*2*Math.PI/sides;
           V n=U.mul(Math.cos(a)).add(W.mul(Math.sin(a)));
           coords[i][j]=b.pt(points[i].add(n.mul(rad[i])),n);
        }
      }
      for(int i=0;i<points.length-1;i++)for(int j=0;j<sides;j++){
        int k=(j+1)%sides;
        b.face(t,coords[i][j],coords[i][k],coords[i+1][k],coords[i+1][j],
            x+(X-x)*i/(points.length-1),y+(Y-y)*j/sides,x+(X-x)*(i+1)/(points.length-1),y+(Y-y)*(j+1)/sides);
      }
      for(int i:new int[]{0,points.length-1}){
         int d=i==0?-1:1;V p=points[i];
         int o=b.pt(i>0&&terminal!=null?terminal:p.add(axis[i].mul(.018*d)),axis[i].mul(d));
         for(int j=0;j<sides;j++){
           int k=(j+1)%sides;
           b.tri(t,coords[i][d<0?k:j],coords[i][d<0?j:k],o,x+3,(y+Y)/2);
         }
      }
    }
    /** A closed narrow feather loft; even its trailing edge has thickness. */
    private static void blade(B b,Surface m,V from,V end,V top,double width,double curve,double tx,double ty,double TX,double TY) {
       V axis=end.sub(from).unit(),side=top.cross(axis).unit(),N=axis.cross(side).unit();
       int[][] ring=new int[5][4];double[] w={.29,.89,1,.71,.18},s={0,.24,.54,.79,1.};
       for(int i=0;i<5;i++){
           double d=s[i];V c=lerp(from,end,d).add(N.mul(curve*Math.sin(Math.PI*d)));
           double h=(.041+.135*(1-d))*Math.min(1.1,width);
           double g=width*w[i];
           double tilt=width*.068*Math.sin(d*Math.PI*1.2);
           V[] p={c.add(side.mul(g)).add(N.mul(h+tilt)),c.sub(side.mul(g*.91)).add(N.mul(h-tilt)),
                  c.sub(side.mul(g*.91)).sub(N.mul(h+tilt)),c.add(side.mul(g)).sub(N.mul(h-tilt))};
           V[] n={N.add(side.mul(.14)),N.sub(side.mul(.14)),N.mul(-1).sub(side.mul(.13)),N.mul(-1).add(side.mul(.13))};
           for(int j=0;j<4;j++)ring[i][j]=b.pt(p[j],n[j]);
       }
       for(int i=0;i<4;i++)for(int j=0;j<4;j++){
          int k=(j+1)%4;
          double v=ty+(TY-ty)*s[i],V=ty+(TY-ty)*s[i+1];
          b.q.add(new Face(m,ring[i][j],ring[i][k],ring[i+1][k],ring[i+1][j],
                  px(tx,v),px(TX,v),px(TX,V),px(tx,V)));
       }
       for(int i:new int[]{0,4}){
          int[] r=ring[i];
          if(i==0)b.face(m,r[3],r[2],r[1],r[0],tx,ty,TX,ty+1);
          else b.face(m,r[0],r[1],r[2],r[3],tx,TY-1,TX,TY);
       }
    }
    private static double back(double x,double z){
       for(int j=0;j<BODY.length-1;j++){
           Band a=BODY[j],b=BODY[j+1];
           if(a.z<=z&&z<=b.z){
              double t=(z-a.z)/(b.z-a.z),w=a.w*(1-t)+b.w*t,ry=a.d*(1-t)+b.d*t;
              return a.h*(1-t)+b.h*t+ry*Math.sqrt(Math.max(0,1-x*x/(w*w)));
           }
       }
       return 8.;
    }
    private static void saddle(B b,List<V> roots,List<V> tips) {
       // Rounded layered dorsal feathers rising from the back itself, not a crown or sharp spikes.
       for(int row=0;row<4;row++)for(int j=-2;j<=2;j++){
          double x=j*(.67+.04*row)+(row%2==0?0:.21), z=-5.2+row*2.07+Math.abs(j)*.27;
          double tx=x*1.17, tz=z+2.59+.18*Math.cos(j);
          V a=v(x,back(x,z)-.29,z);
          V q=v(tx,back(tx,tz)+.65+.31*(2-Math.abs(j))+.14*row,tz);
          roots.add(a);tips.add(q);
          double u=9+15*((j+2)%5);
          blade(b,Surface.SADDLE,a,q,v(0,1,0),.51+.075*(2-Math.abs(j)),.24,u,173,u+13,226);
       }
    }
    private static void tail(B b,double f) {
       for(int j=-3;j<=3;j++){
         V a=v(j*.34,7.77,8.56+.1*Math.abs(j));
         V c=v(j*(.72+.27*f),7.32+.24*f-.05*Math.abs(j),18.31-.60*Math.abs(j));
         blade(b,Surface.TAIL,a,c,v(0,1,0),.64+.06*(3-Math.abs(j)),.12,123+11*(j+3),105,133+11*(j+3),165);
       }
    }
    private static void eye(B b,int s){
       V p=v(s*1.40,9.83,-13.16);
       tube(b,Surface.EYE,new V[]{p.add(v(-s*.11,0,.02)),p.add(v(s*.075,0,0))},new double[]{.25,.23},10,222,206,242,223,null);
    }
    private static void wing(B b,int s,double f,double stroke,List<V> anchors,List<V> tips){
       double rise=f*stroke;
       V a=v(s*2.69,8.10,-5.27);
       V elbow=lerp(v(s*4.06,7.86,-1.48),v(s*9.10,9.02+rise*.63,-4.42),f);
       V wrist=lerp(v(s*3.79,7.44,2.73),v(s*16.82,9.04+rise*1.56,-3.93),f);
       V outer=lerp(v(s*3.11,7.33,6.75),v(s*23.39,8.77+rise*2.74,-1.05),f);
       anchors.addAll(List.of(a,elbow,wrist,outer));
       tube(b,Surface.WING,new V[]{a,lerp(a,elbow,.57),elbow,wrist,outer},
           new double[]{1.18,1.27,1.01,.72,.42},10,5,104,76,161,null);
       V top=lerp(v(s*.83,.55,0),v(0,1,0),f).unit();
       for(int i=0;i<9;i++){
          double t=i/8.,fr=t*.60;
          V p=(fr<.48?lerp(a,elbow,fr/.48):lerp(elbow,wrist,(fr-.48)/.52)).add(v(s*.22,.29,.10));
          V d=lerp(v(s*(.82+.12*t),-.07+.22*t,7.62+.2*t),v(s*(.39+1.11*t),-.16+rise*.24,8.72+3.18*t),f);
          double u=79+15*(i%3);
          blade(b,Surface.COVERT,p,p.add(d),top,1.16+.19*t,.20,u,104,u+13,157);
          // An independent upper row follows real roots and protects the broad proximal chord.
          if(i%2==0)blade(b,Surface.COVERT,p.add(v(-s*.16,.47,-.17)),p.add(d.mul(.62)).add(v(0,.51,-.09)),top,
                 1.02+.18*t,.17,u,104,u+13,157);
       }
       for(int i=0;i<10;i++){
          double t=i/9.,fr=.04+.96*t;
          V p=(fr<.49?lerp(elbow,wrist,fr/.49):lerp(wrist,outer,(fr-.49)/.51)).add(v(s*.22,.30,.24));
          V d=lerp(v(s*(.53+.45*t),-.06+.28*t,8.72-1.52*t),
             v(s*(1.57+4.48*Math.sin(t*Math.PI*.80)), -.76+rise*(.46+.30*t),11.38-6.27*t*t),f);
          V q=p.add(d);tips.add(q);
          double u=9+16*(i%4);
          blade(b,Surface.PRIMARY,p,q,top,1.16+.12*Math.sin(Math.PI*t)-.19*t,.19,u,106,u+13,163);
       }
       // Real coverts along wrist and tip smooth the leading edge between broader feathers.
       for(int i=0;i<6;i++){
          double t=i/6.;V p=lerp(wrist,outer,t).add(v(s*.14,.46,.01));
          V d=lerp(v(s*.49,.19,4.98-t*.75),v(s*(1.45+.5*t),.01+rise*.33,6.34-1.31*t),f);
          double u=79+15*(i%3);blade(b,Surface.COVERT,p,p.add(d),top,1.09-.11*t,.19,u,104,u+13,157);
       }
    }
    private static void foot(B b,int s,double f,List<V> feet) {
       V a=v(s*1.91,5.43,1.46),k=lerp(v(s*2.51,2.84,3.02),v(s*2.52,4.82,3.19),f);
       V p=lerp(v(s*2.58,.32,3.12),v(s*2.41,4.19,5.20),f);
       tube(b,Surface.FOOT,new V[]{a,k,p},new double[]{.47,.42,.235},9,206,111,244,165,null);
       V o=lerp(v(s*2.59,0,1.63),v(s*2.71,4.10,6.38),f);
       feet.add(o);
       for(int j=-1;j<=1;j++){
         V r=lerp(v(s*(2.63+.43*j),.17+.14*Math.abs(j),1.90+.29*Math.abs(j)),
                  v(s*(2.72+.33*j),4.20,6.18+.12*Math.abs(j)),f);
         V tail=j==0?o:r.add(v(s*.042,-.045,-.16+.35*f));
         tube(b,Surface.FOOT,new V[]{p.add(v(s*.13*j,0,0)),r},new double[]{.151,.095},
              6,205,111,247,165,tail);
       }
       tube(b,Surface.FOOT,new V[]{p,lerp(v(s*2.37,.18,3.86),v(s*2.4,4.15,5.92),f)},new double[]{.126,.078},
            6,206,111,243,165,null);
    }
    public static Frame frame(float flight,float stroke){
      double f=finite(flight,0,1),p=finite(stroke,-1,1);
      var b=new B();var sr=new ArrayList<V>();var st=new ArrayList<V>();var wb=new ArrayList<V>();var q=new ArrayList<V>();var feet=new ArrayList<V>();
      shell(b,Surface.BODY,BODY,18,5,248,6,90);
      shell(b,Surface.HEAD,HEAD,14,5,75,7,90);
      shell(b,Surface.BEAK,BEAK,10,206,248,173,201);
      saddle(b,sr,st);tail(b,f);
      for(int s:new int[]{-1,1}){eye(b,s);wing(b,s,f,p,wb,q);foot(b,s,f,feet);}
      return b.done(sr,st,wb,q,feet);
    }

    // 20261218 / #318. Independent short strokes, exact approved shaft, vane and web layout.
    private static final int[][] SIDES={{0,2,3,1},{1,3,7,5},{5,7,6,4},{4,6,2,0},{4,0,1,5},{2,6,7,3}};
    private static void patch(B b,V a,V c,V d,V e,int u,int y,int U,int Y){
        V n=c.sub(a).cross(d.sub(a)).unit();
        b.face(Surface.SADDLE,b.pt(a,n),b.pt(c,n),b.pt(d,n),b.pt(e,n),u,y,U,Y);
    }
    private static void rail(B b,V a,V end,double w,double depth,int u,int y,int U,int Y){
        V e=end.sub(a).unit(),r=e.cross(v(1,0,0)).unit(),s=e.cross(r);
        V[] p=new V[8];
        for(int i=0;i<8;i++)p[i]=(i<4?a:end).add(r.mul(i%2==0?-w:w)).add(s.mul(i%4<2?-depth:depth));
        for(var f:SIDES)patch(b,p[f[0]],p[f[1]],p[f[2]],p[f[3]],u,y,U,Y);
    }
    private static V at(V root,int j,double h,double lean,double beat,double t){
        return root.add(v(h*t*(lean+.105*beat),h*t*(.93+.061*beat),(.21+.05*j)*h*Math.pow(t,1.7)));
    }
    static Frame stabilizers(double phase){
        B base=new B(),b=new B();
        saddle(base,new ArrayList<>(),new ArrayList<>());
        int[] slots={1,8,12,10,19};
        double[] height={3.22,4.25,5.22,3.68,2.89},slope={-.14,.14,.02,-.22,.21},width={.96,1.13,1.36,1.06,.8};
        for(int j=0;j<5;j++){
            int k=slots[j],u=9+15*(k%5);
            V root=null;
            for(var face:base.q.subList(18*k,18*k+18))for(int i=0;i<4;i++){
                V p=base.p.get(face.vertex(i));
                if(root==null || p.y>root.y)root=p;
            }
            root=root.add(v(0,-.53,0));
            double beat=Math.sin(phase*2*Math.PI+j*1.36);
            for(int i=0;i<7;i++){
                double t=i/7.;
                V a=at(root,j,height[j],slope[j],beat,t),c=at(root,j,height[j],slope[j],beat,(i+1)/7.);
                rail(b,a,c,.061,.071,u,173,u+2,182);
                for(int side:new int[]{-1,1}){
                    double factor=(.4+.6*Math.sin((.11+.77*t)*Math.PI))*(1-t*t*t);
                    double chord=1.42*side*width[j]*factor*(side<0?.43:.82);
                    V v=v(.055*side,.18+.19*t,chord).mul(i==6?.53:1);
                    rail(b,lerp(a,c,.02),c.add(v),.074,.055,u+2,174+i*7,u+12,181+i*7);
                    patch(b,a,a.add(v.mul(.84)),c.add(v),c,u+2,174+i*7,u+12,181+i*7);
                }
            }
        }
        return b.done(List.of(),List.of(),List.of(),List.of(),List.of());
    }
}
