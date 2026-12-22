package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Flexible translucent airborne sac and thin trailing anatomy. Forward -Z and local +Y down.
 * Visual movement is in-place only; this class does not query weather or water, and cannot attack. */
public final class AirSacJellyfishGeometry {
    private AirSacJellyfishGeometry(){}
    public static final String ID="air_sac_jellyfish";
    public static final int ATLAS=256,CYCLE=92;
    public static final float SCALE=.24f;
    public static final int SAC_SECTORS=8,SAC_RINGS=11,SAC_U=17,SAC_V=19,SAC_W=222,SAC_H=116;
    public static final int TENDRILS=11, TENDRIL_SIDES=6,TENDRIL_RINGS=16;
    public static final int CORD_FIRST=13,CORD_STRIDE=21,CORD_W=14,CORD_V=164,CORD_H=72;
    public record Sample(double x,double y,double z){
        Sample plus(Sample b){return new Sample(x+b.x,y+b.y,z+b.z);}
        Sample mul(double s){return new Sample(x*s,y*s,z*s);}
        Sample minus(Sample b){return new Sample(x-b.x,y-b.y,z-b.z);}
        double len(){return Math.sqrt(x*x+y*y+z*z);}
        Sample unit(){return mul(1/len());}
        Sample cross(Sample b){return new Sample(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x);}
    }
    public record Vertex(double x,double y,double z,float u,float v){}
    public record Quad(Vertex a,Vertex b,Vertex c,Vertex d,int strip){}
    private static final double[] LENGTH={14.2,22.5,17.3,25.5,20.3,27.2,12.3,22.5,17.9,23.4,15.7};
    private static double unit(float a){return Float.isFinite(a)?Math.max(0,Math.min(a,1)):0;}
    private static double smooth(double a){return a*a*(3-2*a);}
    private static double t(float age){return Float.isFinite(age)?age*2*Math.PI/CYCLE:0;}
    private static Sample orientation(Sample a,float age,float breeze){
        double u=unit(breeze),t=t(age), r=.11*u*Math.sin(t),p=.082*u*Math.sin(.5*t-.24);
        double y=a.y*Math.cos(p)-a.z*Math.sin(p),z=a.y*Math.sin(p)+a.z*Math.cos(p);
        return new Sample(a.x*Math.cos(r)-y*Math.sin(r)+.50*u*Math.sin(t),
            a.x*Math.sin(r)+y*Math.cos(r)+.24*u*Math.cos(t*.5),z);
    }
    // 同高的相邻两圈形成水平折边，顶端小方孔在排气时张开
    private static final double[] WIDTH={0,1,1,10,10,13,13,11,11,8,8,0};
    private static final double[] HEIGHT={-8,-8,-10,-10,-8,-8,4,4,6,6,7,7};

    private static Sample bell(double v,double angle,float shrink){
        double f=smooth(unit(shrink)),ring=Math.clamp(v,0,1)*SAC_RINGS;
        int i=Math.min((int)ring,SAC_RINGS-1);
        double a=ring-i;
        double width=WIDTH[i]+a*(WIDTH[i+1]-WIDTH[i]);
        double y=HEIGHT[i]+a*(HEIGHT[i+1]-HEIGHT[i]);
        if (ring<=2) width*=1+f;
        double x=Math.cos(angle),z=Math.sin(angle);
        double radius=width*(1-.26*f)/Math.max(Math.abs(x),Math.abs(z));
        return new Sample(radius*x,y*(1-.17*f),radius*z);
    }
    public static Sample bodyPoint(double v,double angle,float age,float shrink,float breeze){
        return orientation(bell(v,angle,shrink),age,breeze);
    }
    private static double tetherAngle(int i){return .28+i*2*Math.PI/TENDRILS;}
    private static double tetherLat(int i){return (10.18+(i%3)*.14)/SAC_RINGS;}
    public static Sample anchor(int i,float age,float shrink,float breeze){
        double a=tetherAngle(i);
        return orientation(bell(tetherLat(i),a,shrink)
            .plus(new Sample(-.18*Math.cos(a),-.38,-.18*Math.sin(a))),age,breeze);
    }
    public static Sample cordCenter(int i,double v,float age,float shrink,float breeze){
        double a=tetherAngle(i),f=unit(breeze),c=smooth(unit(shrink)),t=t(age);
        var base=bell(tetherLat(i),a,shrink).plus(new Sample(-.18*Math.cos(a),-.38,-.18*Math.sin(a)));
        double wave=v*v*(2-v),length=LENGTH[i]*(1-.265*c);
        double dx=wave*((.99+.22*(i%5))*Math.cos(a)+1.17*Math.sin(v*5.7+i*.69)+f*(1.02*Math.sin(.50*t+v*4.8+i*.32)+1.53*Math.sin(t)));
        double dz=wave*((.93+.19*(i%4))*Math.sin(a)+.97*Math.cos(v*4.65+i*.56)+f*(.95*Math.cos(.50*t+v*4.1+i*.53)+.88*Math.sin(t+.41)));
        var p=base.plus(new Sample(dx,length*v,dz));
        return orientation(p,age,breeze);
    }
    private static Vertex vertex(Sample p,double u,double v){return new Vertex(p.x,p.y,p.z,(float)(u/ATLAS),(float)(v/ATLAS));}
    public static List<Quad> mesh(float age,float shrink,float breeze){
        var out=new ArrayList<Quad>();
        Vertex[][] r=new Vertex[SAC_RINGS+1][SAC_SECTORS+1];
        for(int i=0;i<=SAC_RINGS;i++)for(int j=0;j<=SAC_SECTORS;j++){
            double v=(double)i/SAC_RINGS,theta=j==SAC_SECTORS?0:j*2*Math.PI/SAC_SECTORS;
            r[i][j]=vertex(bodyPoint(v,theta,age,shrink,breeze),SAC_U+.5+j*(SAC_W-1.0)/SAC_SECTORS,SAC_V+.5+v*(SAC_H-1));
        }
        for(int i=0;i<SAC_RINGS;i++)for(int j=0;j<SAC_SECTORS;j++)
            out.add(new Quad(r[i][j],r[i+1][j],r[i+1][j+1],r[i][j+1],-1));
        for(int i=0;i<TENDRILS;i++){
            Vertex[][] skin=new Vertex[TENDRIL_RINGS+1][TENDRIL_SIDES+1];
            for(int j=0;j<=TENDRIL_RINGS;j++){
                double v=(double)j/TENDRIL_RINGS,a=Math.max(0,v-.0005),b=Math.min(1,v+.0005);
                var p=cordCenter(i,v,age,shrink,breeze);
                var t=cordCenter(i,b,age,shrink,breeze).minus(cordCenter(i,a,age,shrink,breeze)).unit();
                var orth=new Sample(0,0,1).cross(t).unit();var other=t.cross(orth).unit();
                double r0=(.46+.031*(i%4))*(1-.9*Math.pow(v,1.15));
                if(j==TENDRIL_RINGS)r0=0;
                for(int k=0;k<=TENDRIL_SIDES;k++){
                    double theta=k==TENDRIL_SIDES?0:k*2*Math.PI/TENDRIL_SIDES;
                    var s=p.plus(orth.mul(r0*Math.cos(theta))).plus(other.mul(r0*Math.sin(theta)));
                    skin[j][k]=vertex(s,CORD_FIRST+i*CORD_STRIDE+.5+k*(CORD_W-1.0)/TENDRIL_SIDES,CORD_V+.5+v*(CORD_H-1));
                }
            }
            for(int j=0;j<TENDRIL_RINGS;j++)for(int k=0;k<TENDRIL_SIDES;k++)
                out.add(new Quad(skin[j][k],skin[j][k+1],skin[j+1][k+1],skin[j+1][k],i));
        }
        return List.copyOf(out);
    }
}
