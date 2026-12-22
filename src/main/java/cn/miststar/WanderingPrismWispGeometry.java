package cn.miststar;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** A joined, thin, three-dimensional prism haze. No entity registration, temperature or movement physics. */
public final class WanderingPrismWispGeometry {
    private WanderingPrismWispGeometry(){}
    public static final int LENGTH_SEGMENTS=31, RADIAL_SEGMENTS=8, RIBBONS=3;
    public static final int VERTICES=(LENGTH_SEGMENTS+1)*(1+RIBBONS*RADIAL_SEGMENTS);
    public static final double STUDY_SECONDS=9.2;
    public static final String MATERIAL="miststar:textures/entity/wandering_prism_wisp.png";
    public static final String OPTIONAL_DIM_MASK="miststar:textures/entity/wandering_prism_wisp_dim_mask.png";
    public record Position(double x,double y,double z) {}
    public record Corner(int position,double u,double v) {}
    public record Triangle(Corner a,Corner b,Corner c,int ribbon) {}
    public record Mesh(List<Position> positions,List<Triangle> triangles) {}
    @FunctionalInterface public interface SurfaceSink {void triangle(Position a,double au,double av,Position b,double bu,double bv,Position c,double cu,double cv,int ribbon);}
    private static final double TAU=2*Math.PI;
    private static final double[] ORDER={.19,2.27,4.31};
    private static int idx(int i,int k,int j) {
        if(j==0)return i;
        return LENGTH_SEGMENTS+1+(k*(LENGTH_SEGMENTS+1)+i)*RADIAL_SEGMENTS+j-1;
    }
    private static Corner uv(int i,int k,int j) {
        double u=(k*32+.5+31*j/(double)RADIAL_SEGMENTS)/96.;
        double v=(.5+63.*i/LENGTH_SEGMENTS)/64.;
        return new Corner(idx(i,k,j),u,v);
    }
    private static List<Triangle> topology(){
        ArrayList<Triangle> f=new ArrayList<>();
        for(int k=0;k<RIBBONS;k++)for(int i=0;i<LENGTH_SEGMENTS;i++)for(int j=0;j<RADIAL_SEGMENTS;j++){
            var a=uv(i,k,j);var b=uv(i,k,j+1);var c=uv(i+1,k,j+1);var d=uv(i+1,k,j);
            f.add(new Triangle(a,b,c,k));f.add(new Triangle(a,c,d,k));
        }
        return List.copyOf(f);
    }
    private static final List<Triangle> TRIANGLES=topology();
    /** Visual studio unit and loop length are authored values, not source body dimensions or timing. */
    public static Mesh atSeconds(double seconds){
        if(!Double.isFinite(seconds))throw new IllegalArgumentException("nonfinite pose");
        double phase=TAU*(seconds%STUDY_SECONDS)/STUDY_SECONDS;
        double quiet=.5+.5*Math.sin(phase-.56), scale=.78+.33*quiet, length=.88+.20*quiet;
        Position[] p=new Position[VERTICES];
        for(int i=0;i<=LENGTH_SEGMENTS;i++){
            double t=i/(double)LENGTH_SEGMENTS;
            double ox=(.58+.23*Math.sin(phase+.23))*Math.sin(4.42*t-.95)+.24*Math.sin(phase+1.4*t)*t;
            double oz=.36*Math.sin(4.33*t+.69)-.23*t+.12*Math.cos(phase+3*t);
            double oy=(t*7.15-3.45)*length+.06*Math.sin(phase+8.0*t);
            p[idx(i,0,0)]=new Position(ox,oy,oz);
            for(int k=0;k<RIBBONS;k++){
                double T=StrictMath.pow(Math.max(.012,Math.sin(Math.PI*t)),.74);
                double arm=(1.70+.24*Math.sin(k*2.03))*T*(.85+.25*Math.sin(6.2*t+k*.81)+.11*Math.cos(13.3*t-k*2.2));
                double env=scale*arm*(1+.21*Math.sin(phase-3.7*t+k*.66));
                for(int j=1;j<=RADIAL_SEGMENTS;j++){
                    double r=j/(double)RADIAL_SEGMENTS;
                    double theta=ORDER[k]+.99*t+.27*Math.sin(6.27*t+k*.54+phase)+.51*r+.21*Math.sin(t*8.3+k*1.4)*r*r;
                    double r1=r*env*(1+.16*r*Math.sin(18.0*t+k*1.42+phase));
                    double x=ox+Math.cos(theta)*r1;
                    double z=oz+Math.sin(theta)*r1*.84;
                    double y=oy+r1*(.37*Math.sin(5.6*t+k*1.9)+.16*r)+.083*r*Math.sin(16*t+k+phase);
                    p[idx(i,k,j)]=new Position(x,y,z);
                }
            }
        }
        return new Mesh(List.copyOf(Arrays.asList(p)),TRIANGLES);
    }
    public static void emitTriangles(Mesh mesh,SurfaceSink sink){
        for(var t:mesh.triangles){
            var a=t.a;var b=t.b;var c=t.c;
            sink.triangle(mesh.positions.get(a.position),a.u,a.v,mesh.positions.get(b.position),b.u,b.v,mesh.positions.get(c.position),c.u,c.v,t.ribbon);
        }
    }
}
