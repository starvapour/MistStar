package cn.miststar;
import java.util.ArrayList;
import java.util.List;

/** Four soft arms with through-openings and four real eye basins. Local rendering, not a tool. */
public final class FourarmCurrentSpinnerGeometry {
    private FourarmCurrentSpinnerGeometry(){}
    public static final float VISUAL_SCALE=.75f;
    private static final double EDGE=3.4;
    private static final double TAU=2*Math.PI;
    private static final double RADIAL_EYE=.79;
    public record Vec(double x,double y,double z){
        public Vec add(Vec q){return new Vec(x+q.x,y+q.y,z+q.z);}
        public Vec sub(Vec q){return new Vec(x-q.x,y-q.y,z-q.z);}
        public Vec mul(double f){return new Vec(x*f,y*f,z*f);}
        public double len(){return Math.sqrt(dot(this));}
        public double dot(Vec b){return x*b.x+y*b.y+z*b.z;}
        public Vec cross(Vec b){return new Vec(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x);}
    }
    private record XY(double x,double z){
        XY mix(XY q,double a){return new XY(snap(x+a*(q.x-x)),snap(z+a*(q.z-z)));}
        XY turn(int q){return switch(q){case 1->new XY(-z,x);case 2->new XY(-x,-z);case 3->new XY(z,-x);default->this;};}
    }
    public enum Mat { TOP, UNDERSIDE, RIM, WALL, EYE, PORT }
    public enum Area { CENTER, ARM, INNER_PORT, OUTER_EDGE, EYE_DEPRESSION }
    public record Vtx(Vec p,float u,float v){}
    public record Face(Mat mat,Area area,int patch,Vtx a,Vtx b,Vtx c,Vtx d){}
    public record Pose(double yaw,double pitch,double roll){}
    private record Skin(XY p,double y){}
    static double snap(double a){double b=Math.rint(a*1e8)*1e-8;return b==0?0:b;}
    private static final XY[] EXT={
        new XY(3.11,4.15),new XY(2.78,4.89),new XY(2.50,5.67),new XY(2.34,6.47),
        new XY(2.31,7.21),new XY(2.41,8.03),new XY(2.46,8.87),new XY(2.26,9.68),
        new XY(1.89,10.24),new XY(1.37,10.59),new XY(.67,10.78),new XY(.01,10.71),
        new XY(-.65,10.51),new XY(-1.21,10.14),new XY(-1.61,9.64),new XY(-1.87,8.99),
        new XY(-1.95,8.29),new XY(-1.98,7.58),new XY(-2.07,6.87),new XY(-2.29,6.13),
        new XY(-2.63,5.32),new XY(-3.01,4.42)
    };
    private static final double[] A={0,.4,.73,.88,1}, E={0,.26,.53,.73,1};
    private static final XY HOLE=new XY(.30,8.60);
    private static double sane(double q){return Double.isFinite(q)?q:0;}
    private static double clamp(double a){return Math.min(1,Math.max(0,sane(a)));}
    public static Pose pose(double step,double drift){
        double t=(sane(step)%210)*TAU/210,d=clamp(drift);
        return new Pose(t*d,.116*d*Math.sin(t+.25),.087*d*Math.sin(.6+t));
    }
    public static Vec transform(Vec q,Pose t){
        double a=t.yaw,c=t.pitch,r=t.roll;
        double x=q.x*Math.cos(a)+q.z*Math.sin(a),z=q.z*Math.cos(a)-q.x*Math.sin(a);
        double y=q.y*Math.cos(c)-z*Math.sin(c);z=q.y*Math.sin(c)+z*Math.cos(c);
        return new Vec(x*Math.cos(r)-y*Math.sin(r),y*Math.cos(r)+x*Math.sin(r),z);
    }
    private static double yTop(XY s){
        double r2=s.x*s.x+s.z*s.z;
        return snap(-.34-1.28*Math.exp(-r2/12.7)-.10*Math.sin(.22*r2+.22)*Math.exp(-r2/80));
    }
    public static double unsocketedTop(double x,double z){return yTop(new XY(x,z));}
    private static double yBottom(XY s){
        double r2=s.x*s.x+s.z*s.z;
        return snap(.39+.87*Math.exp(-r2/15.1)+.084*Math.cos(.15*r2)*Math.exp(-r2/100));
    }
    private static XY ec(int arm){return new XY(1.59,1.60).turn(arm);}
    public static Vec eyeCenter(int arm){var q=ec(arm);return new Vec(q.x,yTop(q)+.42,q.z);}
    public static Vec portCenter(int arm){var p=HOLE.turn(arm);return new Vec(p.x,0,p.z);}
    private static Vtx vertex(Skin s,Mat mat,double U,double V,Pose g){
        var q=s.p;
        double u,v;
        switch(mat){
            case TOP->{u=8.5+(q.x+11.15)/22.3*111;v=8.5+(q.z+11.15)/22.3*111;}
            case UNDERSIDE->{u=135.5+(q.x+11.15)/22.3*111;v=8.5+(q.z+11.15)/22.3*111;}
            case RIM->{u=8.5+U*101;v=147.5+V*17;}
            case WALL->{u=132.5+U*107;v=147.5+V*17;}
            case EYE->{u=84.5+U*55;v=190.5+V*42;}
            case PORT->{u=163.5+U*72;v=190.5+V*42;}
            default->throw new AssertionError();
        }
        return new Vtx(transform(new Vec(q.x,s.y,q.z),g),(float)(u/256),(float)(v/256));
    }
    private static void quad(List<Face> to,Mat m,Area a,int idx,Vtx p,Vtx q,Vtx r,Vtx s,boolean invert){
        to.add(invert?new Face(m,a,idx,p,s,r,q):new Face(m,a,idx,p,q,r,s));
    }
    private static void fan(List<Face> to,Mat m,Area a,int part,Vtx p,Vtx q,Vtx r,boolean invert){
        to.add(invert?new Face(m,a,part,p,r,q,q):new Face(m,a,part,p,q,r,r));
    }
    /** Square quadrants tile a seamless flattened sac. */
    private static List<XY> square(int k){
        var pts=new ArrayList<XY>(24);
        for(int j=0;j<6;j++)pts.add(new XY(snap(EDGE*j/6),0).turn(k));
        for(int j=0;j<6;j++)pts.add(new XY(EDGE,snap(EDGE*j/6)).turn(k));
        for(int j=0;j<6;j++)pts.add(new XY(snap(EDGE*(6-j)/6),EDGE).turn(k));
        for(int j=0;j<6;j++)pts.add(new XY(0,snap(EDGE*(6-j)/6)).turn(k));
        return pts;
    }
    private static List<XY> perimeter(int arm){
        var out=new ArrayList<XY>(35);
        for(int j=0;j<=12;j++)out.add(new XY(snap(EDGE*(j-6)/6),EDGE).turn(arm));
        for(var p:EXT)out.add(new XY(snap(p.x),snap(p.z)).turn(arm));
        return out;
    }
    private static XY ring(XY c,XY outer,double rx,double rz){
        // Angle relative to the face perimeter, retaining real breaks and matching its seam.
        double X=outer.x-c.x,Z=outer.z-c.z,a=Math.atan2(Z,X),b=.022*Math.cos(4*a-.9)+.018*Math.sin(7*a);
        return new XY(snap(c.x+(rx+b)*Math.cos(a)),snap(c.z+(rz+b)*Math.sin(a)));
    }
    private static Skin armVertex(XY p,boolean down){
        return new Skin(p,down?yBottom(p):yTop(p));
    }
    private static Skin eyeVertex(XY p,XY c,double t){
        double dip=.56*(1-t)*(1-t);
        return new Skin(p,snap(yTop(p)+dip));
    }
    private static double[] uvEye(XY c,XY p){return new double[]{clamp(.5+(p.x-c.x)/1.91),clamp(.5+(p.z-c.z)/1.91)};}
    private static Vtx eyes(Skin s,Mat m,XY c,Pose q){
        var u=uvEye(c,s.p);return vertex(s,m,u[0],u[1],q);
    }
    private static void core(List<Face> to,int idx,Pose g){
        var border=square(idx);var center=ec(idx);
        int n=border.size();
        for(int k=0;k<n;k++){
            int j=(k+1)%n;
            var B=border.get(k);var C=border.get(j);
            var P=ring(center,B,RADIAL_EYE,RADIAL_EYE*.87);
            var Q=ring(center,C,RADIAL_EYE,RADIAL_EYE*.87);
            for(int l=0;l<E.length-1;l++){
                double a=E[l],b=E[l+1];
                var i0=eyeVertex(P.mix(B,a),center,a);var o0=eyeVertex(P.mix(B,b),center,b);
                var i1=eyeVertex(Q.mix(C,a),center,a);var o1=eyeVertex(Q.mix(C,b),center,b);
                var mat=Mat.TOP;
                quad(to,mat,l<2?Area.EYE_DEPRESSION:Area.CENTER,idx,eyes(i0,mat,center,g),eyes(o0,mat,center,g),
                    eyes(o1,mat,center,g),eyes(i1,mat,center,g),false);
            }
            var crest=new Skin(center,snap(yTop(center)+.42));
            var p0=eyeVertex(P,center,0);var q0=eyeVertex(Q,center,0);
            var innerP=P.mix(center,.52);var innerQ=Q.mix(center,.52);
            var iP=new Skin(innerP,snap(yTop(innerP)+.48));var iQ=new Skin(innerQ,snap(yTop(innerQ)+.48));
            quad(to,Mat.EYE,Area.EYE_DEPRESSION,idx,eyes(iP,Mat.EYE,center,g),eyes(p0,Mat.EYE,center,g),eyes(q0,Mat.EYE,center,g),eyes(iQ,Mat.EYE,center,g),false);
            fan(to,Mat.EYE,Area.EYE_DEPRESSION,idx,eyes(crest,Mat.EYE,center,g),eyes(iP,Mat.EYE,center,g),eyes(iQ,Mat.EYE,center,g),false);
            // Solid inward underside of the same sac, no underside eyes.
            fan(to,Mat.UNDERSIDE,Area.CENTER,idx,vertex(armVertex(center,true),Mat.UNDERSIDE,0,0,g),vertex(armVertex(B,true),Mat.UNDERSIDE,0,0,g),
               vertex(armVertex(C,true),Mat.UNDERSIDE,0,0,g),true);
        }
    }
    private static void arm(List<Face> to,int idx,Pose g){
        var center=HOLE.turn(idx);var edge=perimeter(idx);
        int n=edge.size();
        for(int k=0;k<n;k++){
            int j=(k+1)%n;
            var B=edge.get(k);var C=edge.get(j);
            var b=ring(center,B,.80,.85);var c=ring(center,C,.80,.85);
            boolean leading=(k>=14&&k<24);
            double u=k/(double)n,uu=(k+1d)/n;
            for(boolean down:new boolean[]{false,true})for(int i=0;i<A.length-1;i++){
                double t=A[i],T=A[i+1];boolean ridge=leading&&i==A.length-2&&!down;
                var m=ridge?Mat.RIM:down?Mat.UNDERSIDE:Mat.TOP;
                quad(to,m,Area.ARM,idx,vertex(armVertex(b.mix(B,t),down),m,u,.15,g),vertex(armVertex(b.mix(B,T),down),m,u,.64,g),
                  vertex(armVertex(c.mix(C,T),down),m,uu,.64,g),vertex(armVertex(c.mix(C,t),down),m,uu,.15,g),down);
            }
            var m=Mat.PORT;
            quad(to,m,Area.INNER_PORT,idx,vertex(armVertex(b,false),m,u,0,g),vertex(armVertex(c,false),m,uu,0,g),
              vertex(armVertex(c,true),m,uu,1,g),vertex(armVertex(b,true),m,u,1,g),false);
            if(k>=12){
                m=leading?Mat.RIM:Mat.WALL;
                quad(to,m,Area.OUTER_EDGE,idx,vertex(armVertex(C,false),m,uu,.52,g),vertex(armVertex(B,false),m,u,.52,g),
                  vertex(armVertex(B,true),m,u,1,g),vertex(armVertex(C,true),m,uu,1,g),false);
            }
        }
    }
    public static List<Face> mesh(Pose g){
        var to=new ArrayList<Face>(2600);
        for(int i=0;i<4;i++){core(to,i,g);arm(to,i,g);}
        return List.copyOf(to);
    }
}
