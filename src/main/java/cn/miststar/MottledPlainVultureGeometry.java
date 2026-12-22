package cn.miststar;
import java.util.ArrayList;
import java.util.List;

/** Ordinary-lit barred plumage and articulated vulture flights. All transforms are local visuals. */
public final class MottledPlainVultureGeometry {
    private MottledPlainVultureGeometry() {}
    public static final int ATLAS=256, SIDES=12;
    public static final float SCALE=.030f;
    public enum Surface{BODY,CAP,HEAD,BEAK,INNER,COVERT,PRIM,TAIL,EYE,FOOT}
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
    private static UV px(double x,double y){return new UV((float)(x/256),(float)(y/256));}
    private static Vec lerp(Vec a,Vec b,double v){return a.mul(1-v).add(b.mul(v));}
    private static double clean(float v){return Float.isFinite(v)?Math.max(0,Math.min(1,v)):0;}
    private static double turn(float v){return Float.isFinite(v)?(v%48.)/48.*Math.PI*2.:0;}
    private static final Vec ZERO=new Vec(0,0,0);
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
    private static final double[][] FORM={
      {-14.96,1.42,1.62,1.54},{-13.43,2.55,2.04,1.55},{-11.61,2.89,2.09,1.36},
      {-9.76,2.35,2.16,1.14},{-7.75,3.07,3.32,.42},{-4.46,4.22,3.93,.05},
      {-.19,4.77,4.28,-.16},{4.69,4.34,3.78,-.42},{8.61,3.25,2.87,-.45},
      {12.72,1.97,1.75,-.33},{16.1,.87,.82,-.24}
    };
    static Vec body(int i,int j){
       double a=j*2*Math.PI/SIDES;var f=FORM[i];
       return new Vec(f[1]*Math.cos(a),f[2]*Math.sin(a)+f[3],f[0]);
    }
    private static void torso(B b){
       int R=FORM.length;
       for(int j=0;j<R;j++)for(int i=0;i<SIDES;i++)b.add(body(j,i));
       for(int j=0;j<R-1;j++)for(int i=0;i<SIDES;i++){
          int v=j*SIDES+i,a=j*SIDES+(i+1)%SIDES,z=a+SIDES,e=v+SIDES;
          double x=6+j*243./(R-1),X=6+(j+1)*243./(R-1),y=5+i*82./SIDES,Y=5+(i+1)*82./SIDES;
          b.q.add(new Quad(j<4?Surface.HEAD:Surface.BODY,v,a,z,e,px(x,y),px(x,Y),px(X,Y),px(X,y)));
       }
       for(int h=0;h<2;h++){
          int i=h==0?0:R-1;int c=b.add(new Vec(0,FORM[i][3],FORM[i][0]+(h==0?-.04:.08)));
          for(int j=0;j<SIDES;j++){
             int a=i*SIDES+j,q=i*SIDES+(j+1)%SIDES;
             if(h==0){int k=a;a=q;q=k;}
             b.q.add(new Quad(Surface.CAP,a,q,c,c,px(8,92),px(19,92),px(12,100),px(12,100)));
          }
       }
    }
    private static Vec patch(int j,int k,double u,double v){
       Vec a=lerp(body(j,k),body(j,k+1),u),b=lerp(body(j+1,k),body(j+1,k+1),u);
       Vec c=lerp(a,b,v);
       return c.add(new Vec(c.x()>=0?.047:-.047,.039,0));
    }
    private static void face(B b){
       for(int k:new int[]{0,5}){
           b.f(Surface.EYE,patch(1,k,.25,.22),patch(1,k,.85,.22),patch(1,k,.85,.80),patch(1,k,.25,.80),
                 182,194,209,219,false);
       }
       Vec a=new Vec(-1.17,2.21,-14.56),e=new Vec(1.17,2.21,-14.56);
       Vec c=new Vec(.75,1.45,-17.02),d=new Vec(-.75,1.45,-17.02);
       Vec q=new Vec(-.15,.23,-17.39),r=new Vec(.15,.23,-17.39);
       b.side(Surface.BEAK,a,e,c,d,215,193,246,211);
       b.side(Surface.BEAK,d,c,r,q,218,210,248,216);
       b.side(Surface.BEAK,new Vec(-.89,.77,-14.75),new Vec(.89,.77,-14.75),r,q,216,213,248,221);
       b.side(Surface.BEAK,a,d,q,new Vec(-.89,.77,-14.75),215,193,246,221);
       b.side(Surface.BEAK,e,c,r,new Vec(.89,.77,-14.75),215,193,246,221);
    }
    private static void wing(B b,int sign,double phase,double flap,ArrayList<Vec> anchors){
        // All coordinates refer to one body; angle variations move the real shoulder, elbow, wrist, and tip.
        double[] length={6.16,6.87,5.62};
        Vec[] J={new Vec(sign*3.36,1.13,-5.84),null,null,null};
        for(int i=0;i<3;i++){
           double lift=.20*flap*Math.sin(phase-i*.81+sign*.09)-.05*i;
           double sweep= -.055+i*.137+.136*flap*Math.sin(phase-i*.74+sign*.36);
           J[i+1]=J[i].add(new Vec(sign*length[i]*Math.cos(sweep),length[i]*lift,length[i]*Math.sin(sweep)));
        }
        double[][] c={{-3.41,9.11,1.03},{-3.62,9.98,1.07},{-2.77,8.63,.78},{-.94,5.24,.42}};
        Vec[][] R=new Vec[4][4];
        for(int i=0;i<4;i++){
           var t=J[i];anchors.add(t);
           R[i]=new Vec[]{t.add(new Vec(0,c[i][2]/2,c[i][0])),t.add(new Vec(0,c[i][2]/2,c[i][1])),
                t.add(new Vec(0,-c[i][2]/2,c[i][1])),t.add(new Vec(0,-c[i][2]/2,c[i][0]))};
        }
        Surface[] t={Surface.INNER,Surface.COVERT,Surface.PRIM};
        for(int i=0;i<3;i++)for(int k=0;k<4;k++){
            int j=(k+1)%4;double x=7.+i*79.,X=x+72.;
            b.f(t[i],R[i][k],R[i][j],R[i+1][j],R[i+1][k],x,108+k*12,X,120+k*12,sign<0);
        }
        Vec[] last=R[3];
        b.f(Surface.PRIM,last[0],last[1],last[2],last[3],179,147,237,154,sign<0);
        // Individual broad distal flight feathers, slightly offset and softly slotted rather than a saw edge.
        for(int n=0;n<7;n++){
           final int q=n<2?0:(n<4?1:2);
           double local=(n<2?n*.46+.22:(n<4?(n-2)*.45+.21:(n-4)*.27+.18));
           Vec anchor=lerp(J[q],J[q+1],local);
           double chord=c[q][1]+(c[q+1][1]-c[q][1])*local;
           double distal=(n<2?1.05+n*.44:(n<4?1.84+(n-2)*.67:3.32+(n-4)*1.28));
           double back=(n<2?2.78+n*.43:(n<4?3.62+(n-2)*.32:3.95-(n-4)*.63));
           double ww=n<4?1.66:1.41;
           Vec root=anchor.add(new Vec(0,.037,chord-1.7));
           Vec tip=root.add(new Vec(sign*distal,-.33+flap*.32*Math.sin(phase-n*.35),back+1.55));
           Vec tipFront=tip.add(new Vec(sign*ww*.39,0,-1.11));
           Vec tipBack=tip.add(new Vec(-sign*ww*.48,-.02,.24));
           Vec soft=lerp(tipFront,tipBack,.46).add(new Vec(sign*.19,-.04,.48));
           b.side(Surface.PRIM,root.add(new Vec(-sign*ww,.035,0)),root.add(new Vec(sign*ww*.68,.05,-1.62)),
                  tipFront,tipBack,10+n*32,158,38+n*32,191);
           b.side(Surface.PRIM,tipBack,tipFront,soft,soft,13+n*32,178,37+n*32,191);
        }
        // A last soft tapered primary, not separate hardware or an attack appendage.
        var C0=J[3];
        b.side(Surface.PRIM,C0.add(new Vec(sign*-.53,.13,.45)),C0.add(new Vec(sign*.39,.13,-.88)),
            C0.add(new Vec(sign*3.61,-.36,1.02)),C0.add(new Vec(sign*3.10,-.37,2.31)),217,159,248,190);
    }
    private static void tail(B b,double p,double flap){
        for(int j=-2;j<=2;j++){
           double x=j*.77;double z=20.14-.30*Math.abs(j);
           Vec a=new Vec(x-.88,.39,12.45),c=new Vec(x+.61,.4,12.6);
           Vec d=new Vec(j*1.44+.66,-.39+flap*.24*Math.sin(p+.32),z-.51);
           Vec e=new Vec(j*1.44-.61,-.5+flap*.2*Math.sin(p+.21),z);
           b.side(Surface.TAIL,a,c,d,e,9+(j+2)*29,196,35+(j+2)*29,243);
        }
    }
    // Preserve the shoulder attachment while the distal feathers sweep back along the flanks.
    private static Vec tuck(Vec v,double fold){
       double d=Math.max(0,Math.abs(v.x())-3.36);
       return new Vec(v.x()-Math.signum(v.x())*.82*d*fold,
              v.y()*(1-.42*fold)+.056*d*fold,v.z()+.52*d*fold);
    }
    private static void limb(B b,Vec a,Vec c,double w){
       Vec dir=c.sub(a).unit();
       Vec u=dir.cross(new Vec(1,0,0)).unit().mul(w),v=dir.cross(u);
       Vec[] q={u,v,u.mul(-1),v.mul(-1)};
       for(int i=0;i<4;i++) {
           int j=(i+1)%4;
           b.f(Surface.FOOT,a.add(q[i]),a.add(q[j]),c.add(q[j]),c.add(q[i]),220,196,229,206,false);
       }
       b.f(Surface.FOOT,c.add(u),c.add(v),c.sub(u),c.sub(v),226,208,230,212,false);
    }
    private static void feet(B b,double fold){
       for(int s:new int[]{-1,1}){
           Vec hip=new Vec(s*1.8,-2.75,1.6);
           Vec knee=lerp(new Vec(s*2,-3.3,4.45),new Vec(s*2.1,-5.2,2.75),fold);
           Vec foot=lerp(new Vec(s*2,-3.25,6.7),new Vec(s*2.1,-8.27,.6),fold);
           limb(b,hip,knee,.67);
           limb(b,knee,foot,.44);
           for(int i=-1;i<=1;i++) limb(b,foot,foot.add(new Vec(i*.78,-.10,1.6-4.45*fold+.33*Math.abs(i))),.23);
           limb(b,foot,foot.add(new Vec(0,0,1.35)),.21);
       }
    }
    public static Snapshot frame(float age,float bank,float stroke){return frame(age,bank,stroke,0);}
    public static Snapshot frame(float age,float bank,float stroke,float rest){
       double fold=clean(rest);
       double p=turn(age),f=clean(stroke)*(1-fold),b=Float.isFinite(bank)?Math.max(-.46,Math.min(bank,.46))*(1-fold):0;
       var a=new B();var w=new ArrayList<Vec>();torso(a);face(a);tail(a,p,f);
       int start=a.p.size();
       wing(a,-1,p,f,w);wing(a,1,p,f,w);
       int end=a.p.size();
       feet(a,fold);
       final double roll=b*.33+.030*f*Math.sin(p),yaw=b*.16+.083*f*Math.sin(p*.94);
       double dip=fold*(.67+.26*Math.sin(p*4));
       for(int i=0;i<a.p.size();i++) {
           Vec v=a.p.get(i);
           if(i>=start && i<end) v=tuck(v,fold);
           else if(i<start && v.z()<-6.5) {
               double z=v.z()+6.5;
               v=new Vec(v.x(),v.y()*Math.cos(dip)+z*Math.sin(dip),
                          -6.5+z*Math.cos(dip)-v.y()*Math.sin(dip));
           }
           a.p.set(i,rotate(v,roll,yaw));
       }
       var arcs=new ArrayList<Vec>();for(var k:w)arcs.add(rotate(tuck(k,fold),roll,yaw));
       return a.done(arcs);
    }

    static Vec rotate(Vec v,double roll,double yaw){
       double x=v.x*Math.cos(roll)-v.y*Math.sin(roll),y=v.x*Math.sin(roll)+v.y*Math.cos(roll);
       return new Vec(x*Math.cos(yaw)+v.z*Math.sin(yaw),y,-x*Math.sin(yaw)+v.z*Math.cos(yaw));
    }
}
