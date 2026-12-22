package cn.miststar;
import java.util.ArrayList;
import java.util.List;

/** Flattened fish and articulated membrane fins. All deformation is visual only. */
public final class PelagicWindDancerGeometry {
    private PelagicWindDancerGeometry() {}
    public static final int ATLAS=256, SIDES=16;
    public static final float SCALE=.030f;
    public enum Surface{BODY,CAP,FIN_0,FIN_1,FIN_2,TAIL,EYE,GLAND}
    public record Vec(double x,double y,double z){
       public Vec add(Vec a){return new Vec(x+a.x,y+a.y,z+a.z);}
       public Vec sub(Vec a){return new Vec(x-a.x,y-a.y,z-a.z);}
       public Vec mul(double a){return new Vec(x*a,y*a,z*a);}
       public double dot(Vec a){return x*a.x+y*a.y+z*a.z;}
       public Vec cross(Vec a){return new Vec(y*a.z-z*a.y,z*a.x-x*a.z,x*a.y-y*a.x);}
       public double len(){return Math.sqrt(dot(this));}
       public Vec unit(){double l=len();return l>1e-12?mul(1/l):new Vec(0,-1,0);}
    }
    public record UV(float u,float v){}
    public record Quad(Surface surface,int a,int b,int c,int d,UV aUv,UV bUv,UV cUv,UV dUv){
       public int vertex(int k){return switch(k){case 0->a;case 1->b;case 2->c;case 3->d;default->throw new IndexOutOfBoundsException(k);};}
       public UV uv(int k){return switch(k){case 0->aUv;case 1->bUv;case 2->cUv;case 3->dUv;default->throw new IndexOutOfBoundsException(k);};}
    }
    public record Snapshot(List<Vec> positions,List<Vec> normals,List<Quad> quads,List<Vec> wingAnchors){}
    private static final double[][] BODY={
       {-17.0,2.08,1.04},{-15.35,4.08,1.44},{-12.92,5.89,2.03},{-9.13,7.14,2.40},
       {-4.37,7.52,2.51},{.53,6.89,2.24},{5.13,4.97,1.75},{9.40,3.34,1.25},
       {13.20,1.72,.82},{17.12,.92,.53},{19.63,.65,.38}
    };
    private static UV px(double x,double y){return new UV((float)(x/ATLAS),(float)(y/ATLAS));}
    private static double clean(float v){return Float.isFinite(v)?Math.max(0,Math.min(1,v)):0;}
    private static double u(float val){return Float.isFinite(val)?(val%48f)/48.*m():0;}
    private static double m(){return Math.PI*2;}
    private static final Vec ZERO=new Vec(0,0,0);
    static Vec skin(int i,int k){
      var r=BODY[i];double t=k*m()/SIDES;
      return new Vec(r[1]*Math.cos(t),r[2]*Math.sin(t)+.10*Math.cos((r[0]+4.4)*.16),r[0]);
    }
    private static Vec blend(Vec a,Vec b,double t){return a.mul(1-t).add(b.mul(t));}
    public static Vec gland(int i,int k,double w,double z){
      Vec a=blend(skin(i,k),skin(i,k+1),w);
      Vec b=blend(skin(i+1,k),skin(i+1,k+1),w);
      Vec q=blend(a,b,z);
      return q.add(new Vec((q.x()>0?1:-1)*.044,-.061,0));
    }
    private static class B {
       ArrayList<Vec> p=new ArrayList<>();ArrayList<Quad> q=new ArrayList<>();
       int add(Vec a){int i=p.size();p.add(a);return i;}
       void f(Surface k,Vec a,Vec b,Vec c,Vec d,double x,double y,double X,double Y,boolean reverse){
           int A=add(a),B=add(b),C=add(c),D=add(d);
           if(!reverse)q.add(new Quad(k,A,B,C,D,px(x,y),px(X,y),px(X,Y),px(x,Y)));
           else q.add(new Quad(k,D,C,B,A,px(x,Y),px(X,Y),px(X,y),px(x,y)));
       }
       void side(Surface surf,Vec a,Vec b,Vec c,Vec d,double x,double y,double X,double Y){
          f(surf,a,b,c,d,x,y,X,Y,false);f(surf,a,b,c,d,x,y,X,Y,true);
       }
       Snapshot done(List<Vec> wings){
           Vec[] n=new Vec[p.size()];for(int i=0;i<n.length;i++)n[i]=ZERO;
           for(var f:q){
             var a=p.get(f.a());var b=p.get(f.b());var c=p.get(f.c());var d=p.get(f.d());
             Vec x=b.sub(a).cross(c.sub(a)),y=c.sub(a).cross(d.sub(a));
             n[f.a()]=n[f.a()].add(x).add(y);n[f.b()]=n[f.b()].add(x);
             n[f.c()]=n[f.c()].add(x).add(y);n[f.d()]=n[f.d()].add(y);
           }
           var z=new ArrayList<Vec>();for(var v:n)z.add(v.unit());
           return new Snapshot(List.copyOf(p),List.copyOf(z),List.copyOf(q),List.copyOf(wings));
       }
    }
    private static void torso(B b){
       for(int i=0;i<BODY.length;i++)for(int k=0;k<SIDES;k++) b.add(skin(i,k));
       for(int i=0;i<BODY.length-1;i++)for(int k=0;k<SIDES;k++){
           int a=i*SIDES+k,c=i*SIDES+(k+1)%SIDES,d=(i+1)*SIDES+(k+1)%SIDES,e=(i+1)*SIDES+k;
           double y=4+95.*k/SIDES,Y=4+95.*(k+1)/SIDES,x=4+246.*i/(BODY.length-1),X=4+246.*(i+1)/(BODY.length-1);
           b.q.add(new Quad(Surface.BODY,a,c,d,e,px(x,y),px(x,Y),px(X,Y),px(X,y)));
       }
       for(int h=0;h<2;h++){
           int k0=h==0?0:BODY.length-1;
           var r=BODY[k0];
           int O=b.add(new Vec(0,0,r[0]+(h==0?-.10:.09)));
           for(int k=0;k<SIDES;k++){
               int a=k0*SIDES+k,c=k0*SIDES+(k+1)%SIDES;
               if(h==0){int t=a;a=c;c=t;}
               b.q.add(new Quad(Surface.CAP,a,c,O,O,px(10,107),px(20,109),px(15,113),px(15,113)));
           }
       }
    }
    /** Three true contiguous wing pieces on each side; no feathers, props or nature simulation. */
    private static void wing(B b,int s,double p,double spread,ArrayList<Vec> anchors){
        double a=.52-.26*spread+.058*Math.sin(p+s*.64);
        double elev= .105*Math.sin(p+s*.5)*spread;
        Vec[] centres={new Vec(s*6.04,.12,-5.7),ZERO,ZERO,ZERO};
        double[] life={5.4,5.9,5.8};
        for(int j=0;j<3;j++){
            double t=a+j*.17+.047*Math.sin(p-j*.87+s);
            double e=elev-.065*j+.11*Math.sin(p-j*1.08)*spread;
            centres[j+1]=centres[j].add(new Vec(s*life[j]*Math.cos(t),life[j]*e,life[j]*Math.sin(t)));
        }
        double[][] f={{-7.14,8.9,.84},{-6.36,6.22,.64},{-4.46,3.78,.49},{-2.10,.94,.21}};
        Vec[][] pieces=new Vec[4][4];
        for(int i=0;i<4;i++){
           Vec c=centres[i];anchors.add(c);
           double shift=s*(i==0?-.10:(i==3?-.38:.29));
           pieces[i]=new Vec[]{c.add(new Vec(0,f[i][2]/2,f[i][0])),c.add(new Vec(shift,f[i][2]/2,f[i][1])),
                         c.add(new Vec(shift,-f[i][2]/2,f[i][1])),c.add(new Vec(0,-f[i][2]/2,f[i][0]))};
        }
        Surface[] type={Surface.FIN_0,Surface.FIN_1,Surface.FIN_2};
        for(int i=0;i<3;i++){
           Vec[] A=pieces[i].clone(),C=pieces[i+1].clone();double x=10+i*76,X=x+67;
           // The leading spar stays connected. Each trailing lobe opens independently in a gale.
           if (i>0) for (int j=1;j<=2;j++)
               A[j]=A[j].add(new Vec(s*.24*spread,spread*(.55+.23*Math.cos(p+i+s*.4)),-1.65*spread));
           if (i<2) for (int j=1;j<=2;j++)
               C[j]=C[j].add(new Vec(-s*.28*spread,-spread*(.45+.19*Math.sin(p+i+s*.4)),-1.88*spread));
           Vec[] mid=new Vec[4];
           for(int j=0;j<4;j++){
               double bump=(j==0||j==3)?(-.78+.23*i):(1.46-.25*i);
               mid[j]=blend(A[j],C[j],.45).add(new Vec(0,(j<2?.12:0),bump));
           }
           if(i>0) b.f(type[i],A[3],A[2],A[1],A[0],x,155,x+22,164,s<0);
           if(i<2) b.f(type[i],C[0],C[1],C[2],C[3],X-22,155,X,164,s<0);
           for(int j=0;j<4;j++){
               int n=(j+1)%4;double xm=x+(X-x)*.515;
               b.f(type[i],A[j],A[n],mid[n],mid[j],x,122+j*11,xm,132+j*11,s<0);
               b.f(type[i],mid[j],mid[n],C[n],C[j],xm,122+j*11,X,132+j*11,s<0);
           }
        }
        Vec[] t=pieces[3];b.f(Surface.FIN_2,t[0],t[1],t[2],t[3],164,155,229,166,s<0);
    }
    private static void tail(B b,double p,double g){
       double x=.52*g*Math.sin(p+.83);
       b.side(Surface.TAIL,new Vec(0,.15,17.8),new Vec(x-3.69,.15,22.48),new Vec(x-2.58,.14,24.45),new Vec(x,.12,21.78),12,180,71,224);
       b.side(Surface.TAIL,new Vec(0,.15,17.8),new Vec(x+3.62,.21,22.95),new Vec(x+2.48,.18,24.15),new Vec(x,.12,21.78),15,181,71,224);
    }
    private static Vec eyePatch(int k,double ang,double t){
       Vec v=blend(blend(skin(1,k),skin(1,k+1),ang),blend(skin(2,k),skin(2,k+1),ang),t);
       return v.add(new Vec((v.x()>0?1:-1)*.05,.070,0));
    }
    private static void eyes(B b){
      for(int k:new int[]{1,6}){
        b.f(Surface.EYE,eyePatch(k,.07,.17),eyePatch(k,.93,.17),eyePatch(k,.93,.82),eyePatch(k,.07,.82),
            87,182,122,218,false);
      }
    }
    private static void glands(B b){
        // Only low-contrast markings on ventral-lateral skin. Fixed to the body, visible via a separate mask pass.
        for(int k:new int[]{9,14}){
           for(int i:new int[]{4,5}){
              Vec a=gland(i,k,.15,.14),c=gland(i,k,.78,.14),d=gland(i,k,.78,.83),e=gland(i,k,.15,.83);
              b.f(Surface.GLAND,a,c,d,e,24,30,49,45,false);
           }
        }
    }
    public static Snapshot frame(float phase,float spread){
       double g=clean(spread),p=u(phase);
       var b=new B();var w=new ArrayList<Vec>();
       torso(b);wing(b,-1,p,g,w);wing(b,1,p,g,w);tail(b,p,g);eyes(b);glands(b);
       return b.done(w);
    }
}
