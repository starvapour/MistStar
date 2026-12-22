package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import static java.lang.Math.*;

/** The observed fan is NOT an anatomical reconstruction. Right-handed, Y-up, +Z towards viewer. */
public final class PhantomPlumeQiyiGeometry {
    private PhantomPlumeQiyiGeometry() {}
    public static final int ATLAS=256, PLUMES=52, RINGS=10;
    public static final float UNIT=1f/16f;
    public record V(double x,double y,double z) {
        public V plus(V p){return new V(x+p.x,y+p.y,z+p.z);}
        public V minus(V p){return new V(x-p.x,y-p.y,z-p.z);}
        public V mul(double s){return new V(x*s,y*s,z*s);}
        public V cross(V p){return new V(y*p.z-z*p.y,z*p.x-x*p.z,x*p.y-y*p.x);}
        public double dot(V p){return x*p.x+y*p.y+z*p.z;}
        public double length(){return sqrt(dot(this));}
        public V unit(){return mul(1/length());}
        V around(double a){return new V(x*cos(a)-z*sin(a),y,x*sin(a)+z*cos(a));}
    }
    /** Coordinates are texel-edge units before the final /256. */
    public record Quad(int owner,int a,int b,int c,int d,int u,int v,int w,int h){
        public int vertex(int i){return switch(i){case 0->a;case 1->b;case 2->c;case 3->d;default->throw new IndexOutOfBoundsException();};}
        public float texU(int i){return (u+(i==0||i==3?.025f:w-.025f))/ATLAS;}
        public float texV(int i){return (v+(i<2?.025f:h-.025f))/ATLAS;}
    }
    public record Frame(List<V> vertices,List<Quad> quads,V root){}
    private static final double[] T={0,.14,.32,.49,.56,.62,.77,.81,.91,1};
    private static final double[] LEFT={.22,.58,.87,1,.68,.94,.78,.71,.45,.086};
    private static final double[] RIGHT={.20,.46,.75,.85,.81,.80,.63,.38,.45,.057};
    private static final class Loom{
        final ArrayList<V> points=new ArrayList<>(PLUMES*RINGS*4);
        final ArrayList<Quad> faces=new ArrayList<>(PLUMES*(4*(RINGS-1)+2));
        final double phase,air;
        int count;
        Loom(double phase,double air){this.phase=phase;this.air=air;}
        // All roots share one internal point: no free-floating solids or visible surrogate body.
        void weave(int side,int layer,int j,double length,double degrees,double yaw,
                   double bow,double forward,double breadth,double twist){
            int k=count++, base=points.size(),ux=(k%8)*32,uy=(k/8)*32;
            double beat=phase-.43*j+.85*layer+.17*side;
            double swing=sin(beat), spread=layer<2?(air*7+2.6*swing):1.7*swing;
            double a=toRadians(degrees+spread);
            double b=toRadians(yaw+side*(2.4*cos(beat)+air*(layer<2?-5:0)));
            V ray=new V(side*cos(a),sin(a),0).around(b);
            V arc=new V(-side*sin(a),cos(a),0).around(b);
            V depth=new V(0,0,1).around(b);
            V curve=arc.mul(bow+.23*swing).plus(depth.mul(forward+.25*cos(beat)));
            for(int n=0;n<RINGS;n++){
                double t=T[n];
                V m=ray.mul(length*t).plus(curve.mul(4*t*(1-t)));
                V along=ray.mul(length).plus(curve.mul(4-8*t)).unit();
                V ref=arc.minus(along.mul(arc.dot(along))).unit();
                V across=ref.mul(cos(twist*t)).plus(along.cross(ref).mul(sin(twist*t)));
                V out=along.cross(across);
                double thick=(.10+.23*sin(PI*t))*(1-.3*t);
                points.add(m.plus(across.mul(breadth*LEFT[n])));
                points.add(m.plus(out.mul(thick)));
                points.add(m.minus(across.mul(breadth*RIGHT[n])));
                points.add(m.minus(out.mul(thick*.88)));
            }
            // Each long facet has its own 5x18 strip; the two closed ends use separate islands.
            for(int n=0;n<RINGS-1;n++)for(int s=0;s<4;s++){
                int l=base+n*4+s, r=base+n*4+(s+1)%4;
                faces.add(new Quad(k,l,r,r+4,l+4,ux+2+7*s,uy+2+n*2,5,2));
            }
            int z=base+(RINGS-1)*4;
            faces.add(new Quad(k,base+3,base+2,base+1,base,ux+2,uy+22,4,3));
            faces.add(new Quad(k,z,z+1,z+2,z+3,ux+9,uy+22,4,3));
        }
        Frame finish(){
            if(count!=PLUMES)throw new AssertionError(count);
            double low=points.stream().mapToDouble(V::y).min().orElseThrow();
            V root=new V(0,air*(6+.55*sin(phase))-low,0);
            points.replaceAll(p->p.plus(root));
            return new Frame(List.copyOf(points),List.copyOf(faces),root);
        }
    }
    /** phaseCycles loops in turns. ascent is a local visual slider, not world locomotion. */
    public static Frame frame(double phaseCycles,double ascent) {
        if(!Double.isFinite(phaseCycles)||!Double.isFinite(ascent))throw new IllegalArgumentException();
        var g=new Loom((phaseCycles-floor(phaseCycles))*2*PI,max(0,min(1,ascent)));
        for(int s:new int[]{-1,1}){
            // Swept primary fan, recessed behind two shorter sheets.
            for(int j=0;j<7;j++)g.weave(s,0,j,13.5+j*1.48,-25+j*10.6,
                    s*(-40+j*7.0),-2.85+.15*j,-1.45,2.14,s*(.68+j*.043));
            for(int j=0;j<5;j++)g.weave(s,1,j,9.45+j*1.65,-33+j*15.7,
                    s*(7+5.0*j),-2.25,1.55,2.14,s*(-.62+.04*j));
            for(int j=0;j<4;j++)g.weave(s,2,j,9.45+j*.72,-74+j*28,
                    s*(40+j*8),1.25,.9,2.06,s*.39);
            for(int j=0;j<4;j++)g.weave(s,3,j,9.6-j*.82,-71+j*31,
                    s*(-62-j*7),1.36,-.65,2.06,s*.73);
            // Two long curving ribbon-feathers that veil the central seam.
            g.weave(s,4,0,11.6,-84,s*79,1.9,2.2,1.84,s*.95);
            g.weave(s,4,1,8.6,32,s*51,-2.4,1.8,1.95,s*1.15);
        }
        // Short veiling vanes curl over the common joint. Irregular rather than a head/crest.
        for(int face:new int[]{1,-1})for(int j=0;j<4;j++){
            double angle=-37+90*j+16*face;
            g.weave(1,5,j+2,6.4,angle,0,-2.35,face*5.4,2.45,.53*face);
        }
        return g.finish();
    }
}
