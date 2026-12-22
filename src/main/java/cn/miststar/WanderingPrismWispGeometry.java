package cn.miststar;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** A joined, thin, three-dimensional prism haze. No entity registration, temperature or movement physics. */
public final class WanderingPrismWispGeometry {
    private WanderingPrismWispGeometry(){}
    public static final int LENGTH_SEGMENTS=31, RADIAL_SEGMENTS=8, RIBBONS=3;
    public static final int VERTICES=(LENGTH_SEGMENTS+1)*(1+RIBBONS*RADIAL_SEGMENTS);
    public static final int LOOP_TICKS=160;
    public static final double STUDY_SECONDS=LOOP_TICKS/20.;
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
        // 两次收放的节奏不同，雾团展开时横向漫开，收拢时向上拉长
        double swell=.5+.5*Math.cos(2*phase+.58*Math.sin(phase));
        double length=7.27-1.68*swell;
        double twist=.73+2.36*Math.sin(phase-.48);
        double sweep=.84*Math.sin(phase)+.43*Math.sin(3*phase+.26);
        Position[] p=new Position[VERTICES];
        for(int i=0;i<=LENGTH_SEGMENTS;i++){
            double t=i/(double)LENGTH_SEGMENTS;
            // 烟柱中线沿高度传递相位，顶部和底部先后改变弯曲方向
            double taper=Math.pow(Math.max(.012,Math.sin(Math.PI*t)),.74);
            double curl=6.3*t-2*phase;
            double ox=.51*Math.sin(curl)+.25*Math.sin(10*t-3*phase)+.28*(t-.5)*Math.cos(phase);
            double oz=.47*Math.cos(5.1*t-2*phase)+.23*Math.sin(8*t+phase);
            double oy=(t-.5)*length+.14*taper*Math.sin(8*t-3*phase);
            p[idx(i,0,0)]=new Position(ox,oy,oz);
            for(int k=0;k<RIBBONS;k++){
                // 三层雾带共用中线，各自向外翻卷，波纹沿边缘爬升
                double billow=curl+ORDER[k];
                double ripple=14*t+1.8*k-4*phase;
                double env=(1.36+.95*swell)*taper*(.91+.21*Math.sin(billow)+.1*Math.cos(ripple));
                double angle=ORDER[k]+sweep+(t-.5)*twist+.52*Math.sin(billow);
                double fold=.42+.6*Math.cos(2*phase-5*t+k);
                double lift=.36*Math.cos(billow)+.15*Math.sin(ripple);
                for(int j=1;j<=RADIAL_SEGMENTS;j++){
                    double r=j/(double)RADIAL_SEGMENTS;
                    double theta=angle+r*fold+.19*r*r*Math.sin(ripple);
                    double radius=r*env*(1+.09*r*Math.sin(ripple+2*r));
                    double x=ox+Math.cos(theta)*radius;
                    double z=oz+Math.sin(theta)*radius*.94;
                    double y=oy+radius*(lift+.19*r*Math.sin(11*t+k-3*phase));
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
