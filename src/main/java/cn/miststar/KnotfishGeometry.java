package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Continuous visual fish mesh. The scene rock, placement and timing are not game actions. */
public final class KnotfishGeometry {
    private KnotfishGeometry(){}
    public static final int ATLAS=256, SPACES=72, SIDES=10;
    public static final float SCALE=.013f;
    public static final double ROCK_KEEP_OUT=3.61;
    public record Vec(double x,double y,double z){
        public Vec sub(Vec b){return new Vec(x-b.x,y-b.y,z-b.z);}
        public Vec add(Vec b){return new Vec(x+b.x,y+b.y,z+b.z);}
        public Vec mul(double s){return new Vec(x*s,y*s,z*s);}
        public double dot(Vec b){return x*b.x+y*b.y+z*b.z;}
        public Vec cross(Vec p){return new Vec(y*p.z-z*p.y,z*p.x-x*p.z,x*p.y-y*p.x);}
        public double len(){return Math.sqrt(dot(this));}
        public Vec unit(){double d=len();return d>1e-10?mul(1/d):new Vec(0,1,0);}
    }
    public record UV(float u,float v){}
    public enum Surface {BODY, CAP, DORSAL, PECTORAL, TAIL, EYE, TONGUE}
    public record Quad(Surface surface,int a,int b,int c,int d,UV aUv,UV bUv,UV cUv,UV dUv){
        public int vertex(int k){return switch(k){case 0->a;case 1->b;case 2->c;case 3->d;default->throw new IndexOutOfBoundsException(k);};}
        public UV uv(int k){return switch(k){case 0->aUv;case 1->bUv;case 2->cUv;case 3->dUv;default->throw new IndexOutOfBoundsException(k);};}
    }
    public record PathFrame(Vec position,Vec tangent,Vec up,Vec right,double radius,double high){}
    public record Snapshot(List<Vec> positions,List<Vec> normals,List<PathFrame> spine,List<Quad> quads,double length){}
    private static final double[][] CURVE={
        {13.55,-.68,3.27},{10.0,-.61,3.38},{7.55,-.51,3.38},{6.35,-.39,3.12},
        {5.90,-.12,2.21},{6.15,.32,1.58},{6.32,.72,.88},{6.30,1.54,.35},{6.14,2.34,.04},
        {6.37,3.18,.36},{6.28,4.09,.94},{6.29,5.0,.95},{6.17,5.57,.42},
        {5.64,5.86,-.12},{5.46,6.08,-.14},{6.35,6.22,.38},{8.05,6.15,.79},
        {10.05,5.98,.62},{12.25,5.89,.28},{14.64,6.005,-.19}
    };
    private static final Vec UP=new Vec(0,1,0);
    private static double clamp(double v){return Double.isFinite(v)?Math.max(0,Math.min(1,v)):0;}
    private static double mix(double a,double b,double v){return a+(b-a)*v;}
    private static double smooth(double x){x=clamp(x);return x*x*(3-2*x);}
    private static double length(List<Vec> p){double n=0;for(int i=1;i<p.size();i++)n+=p.get(i).sub(p.get(i-1)).len();return n;}
    private static Vec curvePt(double[] p,double t,double openness,double grow,double tick,double motion){
        double est=(.77+.23*Math.sin(t*Math.PI));
        double held=smooth((openness-.48)/.50);
        double relaxedRadius=6.45+1.85*Math.sin(t*Math.PI)+.42*Math.sin(t*2*Math.PI);
        double rr=mix(relaxedRadius,p[0],held)+grow*est;
        double sweep=mix(-.61+6.615*t,p[1],held);
        double phi=2.86+(sweep-2.86)*openness;
        double y=mix(1.5+.48*Math.cos(t*Math.PI),p[2],held)+.40*motion*Math.sin(t*6.54+tick)*(1-openness)*1.5;
        return new Vec(rr*Math.cos(phi),y,rr*Math.sin(phi));
    }
    private static List<Vec> controlSpline(double openness,double grow,double tick,double motion){
        var proxies=new ArrayList<Vec>();int n=CURVE.length;
        for(int i=0;i<n;i++)proxies.add(curvePt(CURVE[i],i/(n-1.),openness,grow,tick,motion));
        var p=new ArrayList<Vec>();
        for(int i=0;i<n-1;i++){
            var a=proxies.get(Math.max(0,i-1)); var b=proxies.get(i);
            var c=proxies.get(i+1); var d=proxies.get(Math.min(n-1,i+2));
            for(int j=0;j<8;j++){
               double u=j/8.0,u2=u*u,u3=u2*u;
               p.add(b.mul(2.).add(c.sub(a).mul(u)).add(a.mul(2).sub(b.mul(5)).add(c.mul(4)).sub(d).mul(u2))
                  .add(a.mul(-1).add(b.mul(3)).sub(c.mul(3)).add(d).mul(u3)).mul(.5));
            }
        }
        p.add(proxies.getLast());
        return p;
    }
    public static final double TARGET_LENGTH=length(controlSpline(1.,0.,0.,0.));
    private static double width(double t){
        double a=(.86+.24*Math.exp(-Math.pow((t-.08)/.11,2.)))*Math.pow(1.-.82*t,.53);
        return a*(.54+.46*smooth(t/.036));
    }
    private static double height(double t){
        double a=(.98+.39*Math.exp(-Math.pow((t-.12)/.15,2.)))*Math.pow(1.-.88*t,.61);
        return a*(.51+.49*smooth(t/.046));
    }
    public static List<PathFrame> spine(float wrap,float tick,float motion){
        double a=clamp(wrap), b=Float.isFinite(tick)?(tick%128.)/128.*Math.PI*2.:0, c=clamp(motion);
        double openness=mix(.28,1,smooth(a));
        double lo=-.3,hi=52;
        for(int i=0;i<21;i++){
            double k=(lo+hi)*.5;
            if(length(controlSpline(openness,k,b,c))<TARGET_LENGTH)lo=k;else hi=k;
        }
        var line=controlSpline(openness,(lo+hi)*.5,b,c);
        var dist=new double[line.size()];
        for(int i=1;i<dist.length;i++)dist[i]=dist[i-1]+line.get(i).sub(line.get(i-1)).len();
        var out=new ArrayList<PathFrame>();
        double len=dist[dist.length-1];int j=1;
        for(int i=0;i<=SPACES;i++){
            double t=i/(double)SPACES, l=t*len;
            while(j+1<dist.length&&dist[j]<l)j++;
            double v=(l-dist[j-1])/(dist[j]-dist[j-1]);
            var p=line.get(j-1).mul(1-v).add(line.get(j).mul(v));
            var T=line.get(Math.min(line.size()-1,j+1)).sub(line.get(Math.max(0,j-2))).unit();
            var R=UP.cross(T).unit();var U=T.cross(R).unit();
            out.add(new PathFrame(p,T,U,R,width(t),height(t)));
        }
        return List.copyOf(out);
    }
    private static UV pix(double x,double y){return new UV((float)(x/ATLAS),(float)(y/ATLAS));}
    private static int idx(int i,int s){return i*SIDES+Math.floorMod(s,SIDES);}
    private static int pp(List<Vec> p,Vec v){int out=p.size();p.add(v);return out;}
    private static void sq(List<Quad> faces,Surface s,int a,int b,int c,int d,double x0,double y0,double x1,double y1){
       faces.add(new Quad(s,a,b,c,d,pix(x0,y0),pix(x1,y0),pix(x1,y1),pix(x0,y1)));
    }
    private static Vec pt(PathFrame p,double off,double top,double wide){
       return p.position.add(p.tangent.mul(off)).add(p.up.mul(top)).add(p.right.mul(wide));
    }
    private static void sided(List<Vec> p,List<Quad> f,Surface type,double u0,double v0,double u1,double v1,Vec... c){
       int a=pp(p,c[0]),b=pp(p,c[1]),z=pp(p,c[2]),d=pp(p,c[3]);
       sq(f,type,a,b,z,d,u0,v0,u1,v1);
       int A=pp(p,c[0]),D=pp(p,c[3]),Z=pp(p,c[2]),B=pp(p,c[1]);
       sq(f,type,A,D,Z,B,u0,v1,u1,v0);
    }
    public static Snapshot frame(float wrap,float tick,float motion){
        List<PathFrame> W=spine(wrap,tick,motion);
        var f=new ArrayList<Quad>();var v=new ArrayList<Vec>();
        for(var p:W)for(int k=0;k<SIDES;k++){
            double t=k*2*Math.PI/SIDES;
            v.add(pt(p,0,Math.sin(t)*p.high,Math.cos(t)*p.radius));
        }
        for(int i=0;i<SPACES;i++)for(int s=0;s<SIDES;s++){
           int a=idx(i,s),b=idx(i,s+1),c=idx(i+1,s+1),d=idx(i+1,s);
           // Circumference UV wraps explicitly without duplicating topology.
           double u0=4.+246.*i/SPACES,u1=4.+246.*(i+1)/SPACES;
           double v0=4.+90.*s/SIDES,v1=4.+90.*(s+1)/SIDES;
           f.add(new Quad(Surface.BODY,a,b,c,d,pix(u0,v0),pix(u0,v1),pix(u1,v1),pix(u1,v0)));
        }
        var nose=W.getFirst();var tail=W.getLast();
        for(int e=0;e<2;e++){
           var P=e==0?nose:tail;int i=e==0?0:SPACES;
           int ctr=pp(v,pt(P,e==0?-.14:.13,-.054,0));
           for(int s=0;s<SIDES;s++){
               int a=idx(i,s),b=idx(i,s+1);
               if(e==0){int k=a;a=b;b=k;}
               sq(f,Surface.CAP,a,b,ctr,ctr,14,158,22,166);
           }
        }
        // Two low fins per side and one subtler back crest; anatomy design only.
        var beam=W.get(11);var back=W.get(26);var aft=W.get(32);
        for(int s:new int[]{-1,1}){
           sided(v,f,Surface.PECTORAL,16,111,57,150,pt(beam,-.44,-.10,s*.68),
                 pt(beam,1.88,-.53,s*2.14),pt(beam,2.66,-.73,s*1.47),pt(beam,.82,-.46,s*.68));
        }
        sided(v,f,Surface.DORSAL,62,111,109,149,pt(back,-.77,.87,.12),pt(back,1.50,1.95,.1),
            pt(aft,.28,1.18,.11),pt(aft,.87,.69,.10));
        sided(v,f,Surface.TAIL,117,111,171,152,pt(tail,-.74,.33,0),pt(tail,2.26,1.29,.14),
            pt(tail,1.63,.12,.04),pt(tail,.31,-.07,0));
        sided(v,f,Surface.TAIL,117,113,171,152,pt(tail,-.62,-.29,0),pt(tail,2.29,-1.03,-.12),
            pt(tail,1.72,-.18,.02),pt(tail,.29,.07,0));

        // Small real eye patches bulge from the tubular head, front lobes share a local gauge.
        var eye=W.get(3);
        for(int sign:new int[]{-1,1}){
            int base=v.size();
            for(int h=0;h<3;h++)for(int s=0;s<8;s++){
                double t=s*Math.PI/4.,r=(3-h)/3.;
                v.add(pt(eye,-.06+.80*r*Math.cos(t),.40+.81*r*Math.sin(t),
                  sign*(eye.radius*.85+.19*h+.05*Math.cos(t))));
            }
            int end=pp(v,pt(eye,-.06,.40,sign*(eye.radius*.85+.48)));
            for(int s=0;s<8;s++){
                int d=(s+1)%8;
                for(int h=0;h<3;h++){
                    int p=base+h*8+s,r=base+h*8+d,t=h==2?end:base+(h+1)*8+d,u=h==2?end:base+(h+1)*8+s;
                    double rr=(3-h)/3.,ss=(2-h)/3.,z0=s*Math.PI/4.,z1=d*Math.PI/4.;
                    UV P=pix(199+18*rr*Math.cos(z0),129+18*rr*Math.sin(z0));
                    UV Q=pix(199+18*rr*Math.cos(z1),129+18*rr*Math.sin(z1));
                    UV R=pix(199+18*ss*Math.cos(z1),129+18*ss*Math.sin(z1));
                    UV S=pix(199+18*ss*Math.cos(z0),129+18*ss*Math.sin(z0));
                    if(sign<0)f.add(new Quad(Surface.EYE,p,r,t,u,P,Q,R,S));
                    else f.add(new Quad(Surface.EYE,u,t,r,p,S,R,Q,P));
                }
            }
        }
        // Tiny bifid protrusion; preview positioning only, no feeding interaction.
        sided(v,f,Surface.TONGUE,181,160,215,178,pt(nose,-.04,-.14,-.15),pt(nose,-.64,-.28,-.15),
             pt(nose,-.64,-.28,.15),pt(nose,-.04,-.14,.15));
        for(int s:new int[]{-1,1})
          sided(v,f,Surface.TONGUE,188,163,219,181,pt(nose,-.58,-.27,s*.052),pt(nose,-1.26,-.33,s*.29),
              pt(nose,-1.18,-.34,s*.42),pt(nose,-.58,-.29,s*.16));
        Vec[] normals=new Vec[v.size()];for(int i=0;i<v.size();i++)normals[i]=new Vec(0,0,0);
        for(var face:f){
           int p=face.a(), q=face.b(), r=face.c(),s=face.d();
           Vec a=v.get(q).sub(v.get(p)).cross(v.get(r).sub(v.get(p)));
           Vec b=v.get(r).sub(v.get(p)).cross(v.get(s).sub(v.get(p)));
           normals[p]=normals[p].add(a).add(b);normals[q]=normals[q].add(a);
           normals[r]=normals[r].add(a).add(b);normals[s]=normals[s].add(b);
        }
        var out=new ArrayList<Vec>();for(var n:normals)out.add(n.unit());
        return new Snapshot(List.copyOf(v),List.copyOf(out),W,List.copyOf(f),length(W.stream().map(PathFrame::position).toList()));
    }
}
