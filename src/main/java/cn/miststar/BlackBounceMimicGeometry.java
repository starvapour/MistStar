package cn.miststar;
import java.util.ArrayList;
import java.util.List;

/** Local silhouette only; no entity velocity, collision, bounce physics, particles or interactions. */
public final class BlackBounceMimicGeometry {
    private BlackBounceMimicGeometry(){}
    public static final float VISUAL_SCALE=.82f;
    private static final double BASE_RADIUS=6.90, BASE_HEIGHT=13.65;
    private static final double[] PHASE={0,.16,.31,.43,.50,.57,.66,.85,1};
    private static final double[] HEIGHT={6.70,5.95,3.86,0,0,0,2.50,5.92,6.28};
    private static final double[] SQUASH={0,0,.03,.31,.96,.34,0,0,0};
    // Square tiers echo the companion tree's inflated leaf. Each rim keeps the same UV seam.
    private static final double[] LAT={.03,.15,.165,.29,.305,.69,.705,.83,.845,.97};
    private static final double[] H={0,.12,.12,.27,.27,.78,.78,.91,.91,1};
    private static final double[] R={.48,.48,.8,.8,1,1,.8,.8,.48,.48};
    private static final int[][] RIM={{6,4},{4,4},{4,6},{-4,6},{-4,4},{-6,4},
            {-6,-4},{-4,-4},{-4,-6},{4,-6},{4,-4},{6,-4}};
    private static final int LONG=RIM.length;
    public record Vec(double x,double y,double z){
        public Vec add(Vec b){return new Vec(x+b.x,y+b.y,z+b.z);}
        public Vec sub(Vec b){return new Vec(x-b.x,y-b.y,z-b.z);}
        public Vec mul(double k){return new Vec(x*k,y*k,z*k);}
        public double len(){return Math.sqrt(dot(this));}
        public double dot(Vec b){return x*b.x+y*b.y+z*b.z;}
        public Vec cross(Vec b){return new Vec(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x);}
    }
    public record State(double phase,double height,double squash){}
    public record Vertex(Vec p,float u,float v){}
    public record Face(Vertex a,Vertex b,Vertex c,Vertex d){}
    private static double clamp(double n){return Double.isFinite(n)?Math.min(1,Math.max(0,n)):0;}
    private static double curve(double[] y,double a){
        for(int i=0;i+1<PHASE.length;i++){
            if(a<=PHASE[i+1]){
                double t=(a-PHASE[i])/(PHASE[i+1]-PHASE[i]);
                t=t*t*(3-2*t);return y[i]+t*(y[i+1]-y[i]);
            }
        }
        return y[y.length-1];
    }
    /** A caller may hold or scrub this local display, but it never moves or tests a game entity. */
    public static State state(double phase){
        double t=clamp(phase);return new State(t,curve(HEIGHT,t),curve(SQUASH,t));
    }
    public static double localHeight(State s){return BASE_HEIGHT*(1-.455*s.squash);}
    private static Vec shape(int row,int k,State pose){
        double h=H[row];
        double r=BASE_RADIUS*R[row]*(1+pose.squash*(.16+.17*Math.sin(Math.PI*h)))/6;
        return new Vec(RIM[k][0]*r,-pose.height-localHeight(pose)*(1-h),RIM[k][1]*r);
    }
    private static Vertex v(Vec p,double u,double v){return new Vertex(p,(float)((8.5+236*u)/256),(float)((10.5+218*v)/256));}
    public static List<Face> mesh(State q){
        var out=new ArrayList<Face>((LAT.length+1)*LONG);
        for(int h=0;h<LAT.length-1;h++)for(int k=0;k<LONG;k++){
            int i=(k+1)%LONG;double u=k/(double)LONG,U=(k+1d)/LONG,t=LAT[h],T=LAT[h+1];
            out.add(new Face(v(shape(h,k,q),u,t),v(shape(h+1,k,q),u,T),
              v(shape(h+1,i,q),U,T),v(shape(h,i,q),U,t)));
        }
        for(int cap=0;cap<=1;cap++)for(int k=0;k<LONG;k++){
            int i=(k+1)%LONG;double u=k/(double)LONG,U=(k+1d)/LONG;
            int h=cap==0?0:LAT.length-1; double t=LAT[h];
            var a=v(new Vec(0,-q.height-localHeight(q)*(1-cap),0),(u+U)*.5,cap);var b=v(shape(h,k,q),u,t);var c=v(shape(h,i,q),U,t);
            if(cap==0)out.add(new Face(a,b,c,c));
            else out.add(new Face(a,c,b,b));
        }
        return List.copyOf(out);
    }
}
