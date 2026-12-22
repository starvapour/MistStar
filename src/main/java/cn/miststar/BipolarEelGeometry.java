package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** A single orientable annular band; front material and reverse material share a rim. No organs are inferred. */
public final class BipolarEelGeometry {
    private BipolarEelGeometry(){}
    public static final int ATLAS=256, SECTORS=16, ACROSS=4;
    public static final float SCALE=.044f,CYCLE=37f;
    public static final String ID="bipolar_eel";
    public enum Surface {SCALES, GRAIN, INNER_RIM, OUTER_RIM}
    public record Vec(double x,double y,double z){
        public Vec sub(Vec p){return new Vec(x-p.x,y-p.y,z-p.z);}
        public Vec add(Vec p){return new Vec(x+p.x,y+p.y,z+p.z);}
        public Vec scale(double s){return new Vec(x*s,y*s,z*s);}
        public double dot(Vec p){return x*p.x+y*p.y+z*p.z;}
        public Vec cross(Vec p){return new Vec(y*p.z-z*p.y,z*p.x-x*p.z,x*p.y-y*p.x);}
        public double length(){return Math.sqrt(dot(this));}
        public Vec normal(){return scale(1.0/length());}
    }
    public record UV(float u,float v){}
    public record Quad(Surface surface,int a,int b,int c,int d,UV aUv,UV bUv,UV cUv,UV dUv){
        public int vertex(int k){return switch(k){case 0->a;case 1->b;case 2->c;case 3->d;default->throw new IndexOutOfBoundsException(k);};}
        public UV uv(int k){return switch(k){case 0->aUv;case 1->bUv;case 2->cUv;case 3->dUv;default->throw new IndexOutOfBoundsException(k);};}
    }
    public record Snapshot(List<Vec> positions,List<Vec> normals){}
    public static int idx(int side,int i,int j){return side*SECTORS*(ACROSS+1)+Math.floorMod(i,SECTORS)*(ACROSS+1)+j;}
    private static UV tex(int s,int j,Surface surface){
        float u=(8f+240f*s/SECTORS)/ATLAS;
        float v=switch(surface){
            case SCALES -> 8f+76f*j/ACROSS;
            case GRAIN -> 100f+76f*j/ACROSS;
            case INNER_RIM -> 219f+17f*j/ACROSS;
            case OUTER_RIM -> 191f+17f*j/ACROSS;
        };
        return new UV(u,v/ATLAS);
    }
    private static List<Quad> buildQuads(){
        var faces=new ArrayList<Quad>();
        for(int i=0;i<SECTORS;i++){
            final int n=i+1;
            for(int j=0;j<ACROSS;j++){
                final int k=j+1;
                var U=Surface.SCALES;var L=Surface.GRAIN;
                faces.add(new Quad(U,idx(0,i,j),idx(0,i,k),idx(0,n,k),idx(0,n,j),tex(i,j,U),tex(i,k,U),tex(n,k,U),tex(n,j,U)));
                faces.add(new Quad(L,idx(1,i,j),idx(1,n,j),idx(1,n,k),idx(1,i,k),tex(i,j,L),tex(n,j,L),tex(n,k,L),tex(i,k,L)));
            }
            var I=Surface.INNER_RIM;var O=Surface.OUTER_RIM;
            faces.add(new Quad(I,idx(0,i,0),idx(0,n,0),idx(1,n,0),idx(1,i,0),tex(i,0,I),tex(n,0,I),tex(n,ACROSS,I),tex(i,ACROSS,I)));
            faces.add(new Quad(O,idx(0,i,ACROSS),idx(1,i,ACROSS),idx(1,n,ACROSS),idx(0,n,ACROSS),tex(i,0,O),tex(i,ACROSS,O),tex(n,ACROSS,O),tex(n,0,O)));
        }
        return List.copyOf(faces);
    }
    public static final List<Quad> QUADS=buildQuads();
    public static double smooth(float s){double v=Float.isFinite(s)?Math.clamp(s,0f,1f):0;return v*v*(3-2*v);}
    // Turn each section around the ring's centre line. Inside and outside trade places
    // while the animal stays horizontal. The offset rolls in a wave from front to back.
    public static Snapshot frame(float age,float motion,float flip){
        double tick=Float.isFinite(age)?(age%CYCLE)*2*Math.PI/CYCLE:0;
        double soft=smooth(motion),f=smooth(flip);
        var positions=new ArrayList<Vec>(2*SECTORS*(ACROSS+1));
        for(int side=0;side<2;side++)for(int i=0;i<SECTORS;i++){
            double t=i*2*Math.PI/SECTORS;
            double x=Math.cos(t),z=Math.sin(t);
            double width=3.28+.74*Math.sin(t+.34)+.44*Math.cos(t*3-.41);
            double c=1+.075*Math.sin(t+.42)+.035*Math.cos(t*3+.9);
            double bend=1.15*Math.sin(t*2+.32)+.76*Math.sin(t-.27);
            bend+=soft*(.93*Math.sin(t*2-tick)+.42*Math.cos(t+tick));
            double turn=Math.PI*f+.76*Math.sin(Math.PI*f)*z;
            double sin=Math.sin(turn),cos=Math.cos(turn);
            for(int j=0;j<=ACROSS;j++){
                double u=2.0*j/ACROSS-1;
                double radial=width*u;
                double height=(side==0?-1:1)*(1.32-.38*Math.abs(u));
                double r=radial*cos-height*sin;
                double y=bend+radial*sin+height*cos;
                positions.add(new Vec((16.6*c+r)*x,y,(11.1*c+r)*z));
            }
        }
        var n=new Vec[positions.size()];
        java.util.Arrays.fill(n,new Vec(0,0,0));
        for(var q:QUADS){
            var p=positions.get(q.a());var b=positions.get(q.b());var c2=positions.get(q.c());var d=positions.get(q.d());
            Vec A=b.sub(p).cross(c2.sub(p)), B=c2.sub(p).cross(d.sub(p));
            n[q.a()]=n[q.a()].add(A).add(B);
            n[q.b()]=n[q.b()].add(A);
            n[q.c()]=n[q.c()].add(A).add(B);
            n[q.d()]=n[q.d()].add(B);
        }
        var normals=new ArrayList<Vec>();
        for(var p:n)normals.add(p.normal());
        return new Snapshot(List.copyOf(positions),List.copyOf(normals));
    }
}
