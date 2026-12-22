package cn.miststar;
import java.util.ArrayList;
import java.util.List;

/** Independent attached soft-bodied visual. Z=0 is a supplied, neutral contact plane. No host dependence. */
public final class NeedleTreeParasiteGeometry {
    private NeedleTreeParasiteGeometry(){}
    public static final int ATLAS=256, SIDES=28, RINGS=10;
    public static final int TOP_X=8, TOP_Y=8, BACK_X=138, BACK_Y=8, TILE_W=105, TILE_H=145;
    public static final float SCALE=.36f;
    public record Vec(double x,double y,double z){
        public Vec plus(Vec q){return new Vec(x+q.x,y+q.y,z+q.z);}
        public Vec minus(Vec q){return new Vec(x-q.x,y-q.y,z-q.z);}
        public Vec times(double f){return new Vec(x*f,y*f,z*f);}
        public double dot(Vec q){return x*q.x+y*q.y+z*q.z;}
        public Vec cross(Vec o){return new Vec(y*o.z-z*o.y,z*o.x-x*o.z,x*o.y-y*o.x);}
        public double length(){return Math.sqrt(dot(this));}
    }
    public record Point(Vec p,float u,float v){}
    public record Face(boolean seat, Point a,Point b,Point c,Point d){}
    private static final double[] rings={0,.13,.244,.36,.465,.565,.670,.777,.866,.941,1};
    static double cap(double x){return Math.max(0,Math.min(1,x));}
    static double bump(double x,double y,double px,double py,double a,double b){
        double u=(x-px)/a,v=(y-py)/b;return Math.exp(-u*u-v*v);
    }
    public static Vec shell(double r,int i,float age,float motion){
        double a=(i%SIDES)*2*Math.PI/SIDES;
        double l=1+.103*Math.sin(3*a+.73)+.08*Math.cos(5*a+.4)+.026*Math.sin(8*a-.4);
        double x=8.42*l*r*Math.cos(a)+.82*r*r*Math.sin(a)+.69*(1-r);
        double y=10.56*l*r*Math.sin(a)+.85*r*Math.cos(2*a-.71)-.55*(1-r);
        // A broad continuous, matte, irregular mound. Shape and relative volume are visual interpretations.
        double lobes=4.30+3.03*bump(x,y,-3.66,-3.92,3.87,4.18)
                          +2.74*bump(x,y,3.19,1.82,4.09,3.1)
                          +1.62*bump(x,y,-1.69,6.24,3.88,3.82)
                          -.92*bump(x,y,.25,-1.25,2.18,3.08);
        double phase=(age%68)*2*Math.PI/68;
        double move=cap(motion)*(.37*Math.sin(phase+.105*x)+.11*Math.sin(.52*y-phase));
        double taper=Math.pow(Math.max(0,1-r*r),.65);
        // The authored depth progression can move by less than one model pixel; no spreading/contact change.
        return new Vec(x,y,-(lobes+move)*taper);
    }
    static Point uv(Vec p,boolean back){
        double x=(p.x+10.5)/21.0,y=(p.y+12.6)/25.2;
        if(x<0||y<0||x>1||y>1)throw new IllegalStateException("UV island coverage");
        double U=(back?BACK_X:TOP_X)+x*TILE_W,V=(back?BACK_Y:TOP_Y)+y*TILE_H;
        return new Point(p,(float)(U/ATLAS),(float)(V/ATLAS));
    }
    public static List<Face> mesh(float age,float motion){
        var out=new ArrayList<Face>((RINGS+1)*SIDES);
        var p=new Vec[RINGS+1][SIDES];
        for(int r=0;r<=RINGS;r++)for(int k=0;k<SIDES;k++)p[r][k]=shell(rings[r],k,age,motion);
        for(int r=0;r<RINGS;r++)for(int i=0;i<SIDES;i++){
            int j=(i+1)%SIDES;
            // Clockwise when viewed relative to the +Z contact side, with a repeated triangle corner only at the pole.
            Point rim=uv(p[r+1][j],false);
            out.add(new Face(false,uv(p[r+1][i],false),uv(p[r][i],false),r==0?rim:uv(p[r][j],false),rim));
        }
        // Flat closed underside keeps real physical contact along its entire perimeter.
        Vec root=new Vec(.69,-.55,0);
        for(int i=0;i<SIDES;i++){
            int j=(i+1)%SIDES;
            out.add(new Face(true,uv(p[RINGS][i],true),uv(p[RINGS][j],true),uv(root,true),uv(root,true)));
        }
        return List.copyOf(out);
    }
}
