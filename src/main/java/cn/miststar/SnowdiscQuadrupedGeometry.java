package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntBinaryOperator;

/** Visual mesh and gait study only. Never registers entities, drops or attack behavior. */
public final class SnowdiscQuadrupedGeometry {
    private SnowdiscQuadrupedGeometry() {}
    public static final int ATLAS_EDGE=128, TILE=16;
    public static final int FUR=0, SNOW=1, SHADOW=2, FEET=3, DISC=4, LIP=5,
        WHIP=6, IVORY=7, NOSE=8, EYE=9, PUPIL=10, EAR=11, CHEST=12;
    public static final String TEXTURE="miststar:textures/entity/snowdisc_quadruped.png";
    public static final double STUDY_CYCLE=2.4;
    public record Point(double x,double y,double z){
        Point add(Point a){return new Point(x+a.x,y+a.y,z+a.z);}
        Point sub(Point a){return new Point(x-a.x,y-a.y,z-a.z);}
        Point mul(double n){return new Point(x*n,y*n,z*n);}
        Point cross(Point a){return new Point(y*a.z-z*a.y,z*a.x-x*a.z,x*a.y-y*a.x);}
        double dot(Point a){return x*a.x+y*a.y+z*a.z;}
        Point unit(){double q=Math.sqrt(dot(this));if(q<1e-10)throw new IllegalStateException("singular geometry");return mul(1/q);}
    }
    public record Vertex(Point p,double u,double v) {}
    public record Triangle(String part,int material,Vertex a,Vertex b,Vertex c) {}
    public record Leg(String id, boolean inContact, Point contact, double width) {}
    public record Whip(String id,List<Point> stations,int terminalMaterialStart) {}
    public record Mesh(List<Triangle> triangles,List<Leg> supports,List<Whip> whips) {}
    @FunctionalInterface public interface SurfaceSink {
        void triangle(String part,int material,Vertex a,Vertex b,Vertex c);
    }
    private static Point p(double x,double y,double z){return new Point(x,y,z);}
    private static final Point X=p(1,0,0),Y=p(0,1,0),Z=p(0,0,1);
    private static final class B {
        final ArrayList<Triangle> t=new ArrayList<>();
        final ArrayList<Leg> foot=new ArrayList<>();
        final ArrayList<Whip> whips=new ArrayList<>();
        Vertex uv(Point q,int m,double u,double v){
            return new Vertex(q,(m%8*TILE+.5+15*u)/ATLAS_EDGE,(m/8*TILE+.5+15*v)/ATLAS_EDGE);
        }
        void tri(String n,int m,Vertex a,Vertex b,Vertex c,Point direction){
            Point cross=b.p.sub(a.p).cross(c.p.sub(a.p));
            if(cross.dot(direction)<0){var k=b;b=c;c=k;}
            if(cross.dot(cross)<1e-12)throw new IllegalStateException("degenerate triangle "+n);
            t.add(new Triangle(n,m,a,b,c));
        }
        void q(String n,int m,Point a,Point b,Point c,Point d,Point direction){
            var u=uv(a,m,0,0);var v=uv(b,m,1,0);var w=uv(c,m,1,1);var x=uv(d,m,0,1);
            tri(n,m,u,v,w,direction);tri(n,m,u,w,x,direction);
        }
        void box(String n,int m,double x,double y,double z,double w,double h,double d) {
            Point[] k={p(x,y,z),p(x+w,y,z),p(x+w,y+h,z),p(x,y+h,z),p(x,y,z+d),p(x+w,y,z+d),p(x+w,y+h,z+d),p(x,y+h,z+d)};
            int[][] faces={{0,1,2,3},{5,4,7,6},{4,0,3,7},{1,5,6,2},{3,2,6,7},{4,5,1,0}};
            Point[] norm={Z.mul(-1),Z,X.mul(-1),X,Y,Y.mul(-1)};
            for(int i=0;i<6;i++){int[] f=faces[i];q(n,m,k[f[0]],k[f[1]],k[f[2]],k[f[3]],norm[i]);}
        }
        // Shared station rings are generated once and used on both sides of every junction.
        void tube(String n,Point[] s,double[] rw,double[] rh,Point ref,int sides,IntBinaryOperator mat){
            var v=new Point[s.length][sides];var tangent=new Point[s.length];
            for(int i=0;i<s.length;i++){
                tangent[i]=s[Math.min(i+1,s.length-1)].sub(s[Math.max(i-1,0)]).unit();
                Point a=ref.cross(tangent[i]).unit(),b=tangent[i].cross(a).unit();
                for(int j=0;j<sides;j++){
                    double a0=Math.PI*2*(j+.5)/sides;
                    v[i][j]=s[i].add(a.mul(Math.cos(a0)*rw[i])).add(b.mul(Math.sin(a0)*rh[i]));
                }
            }
            for(int i=0;i<s.length-1;i++)for(int j=0;j<sides;j++){
                int k=(j+1)%sides;
                var a=v[i][j];var b=v[i][k];var c=v[i+1][k];var d=v[i+1][j];
                Point outward=a.add(b).mul(.5).sub(s[i]).add(c.add(d).mul(.5).sub(s[i+1]));
                q(n,mat.applyAsInt(i,j),a,b,c,d,outward);
            }
            for(int i:new int[]{0,s.length-1})for(int j=0;j<sides;j++){
                int k=(j+1)%sides;
                int m=mat.applyAsInt(Math.min(i,s.length-2),j);
                double ja=2*Math.PI*(j+.5)/sides,ka=2*Math.PI*(k+.5)/sides;
                tri(n,m,uv(s[i],m,.5,.5),uv(v[i][j],m,.5+.5*Math.cos(ja),.5+.5*Math.sin(ja)),uv(v[i][k],m,.5+.5*Math.cos(ka),.5+.5*Math.sin(ka)),tangent[i].mul(i==0?-1:1));
            }
        }
    }
    private static void leg(B b,String id,int side,boolean front,double phase,boolean neutral){
        double sin=neutral?0:Math.sin(phase), stride=neutral?0:1.35*Math.cos(phase);
        double lift=Math.max(0,sin)*1.12;
        double x=side*(front?2.78:2.99),z=front?4.88:-5.18;
        double dx=side*(front?.24:.18), toe=z+(front?.37:.20)+stride;
        var knee=p(x+dx*.4,front?6.12:5.55,z+(front?.80:-1.60)+.42*stride);
        var ankle=p(x+dx,1.75+lift,toe-.11);
        Point[] s={p(x,front?11.48:11.22,z),p(x+dx*.15,front?8.91:8.19,z+(front?.20:-.80)),knee,ankle};
        b.tube(id+"_leg",s,new double[]{front?1.46:1.84,1.39,.94,.65},new double[]{1.75,1.46,.98,.66},Z,8,
            (i,j)->i<1?FUR:i==1?SNOW:FEET);
        double w=front?3.13:3.04,d=front?2.87:2.72;
        double aa=Math.cos(Math.PI/8);
        b.tube(id+"_paw",new Point[]{p(x+dx,lift,toe+.09),p(x+dx,lift+.42,toe+.09),p(x+dx,lift+.99,toe+.09),p(x+dx,lift+1.48,toe+.09)},
             new double[]{.45*w/aa,.5*w/aa,.465*w/aa,.355*w/aa},
             new double[]{.45*d/aa,.50*d/aa,.425*d/aa,.33*d/aa},Z,8,(i,j)->i==0?FEET:i==1?FUR:SNOW);
        b.box(id+"_heel",FUR,x+dx-w*.324,lift+.89,toe-d*.42,w*.648,1.09,d*.77);
        b.foot.add(new Leg(id,lift<1e-8,p(x+dx,lift,toe),w));
    }
    private static void eye(B b,int side,boolean rear) {
        String n=(rear?"dorsal_rear_eye_":"head_eye_")+(side<0?"left":"right");
        if(rear) {
            double x=side*1.79,y=14.37,z=-6.14;
            b.box(n+"_pod",DISC,x-.68,13.64,z+.10,1.36,1.26,1.18);
            b.box(n+"_socket",LIP,x-.57,y-.36,z,1.14,.72,.55);
            b.box(n,EYE,x-.38,y-.235,z-.13,.76,.47,.29);
            b.box(n+"_pupil",PUPIL,x-.14,y-.135,z-.19,.28,.28,.12);
        } else {
            double x=side*2.47,y=14.81,z=10.16;
            b.box(n+"_socket",SHADOW,x-.22,y-.32,z-.35,.44,.64,.92);
            b.box(n,EYE,x+side*.19-.12,y-.211,z-.15,.24,.422,.56);
            b.box(n+"_pupil",PUPIL,x+side*.308-.052,y-.117,z+.05,.104,.234,.245);
        }
    }
    private static void cable(B b,int side,int j,double phase,boolean neutral) {
        var pattern=new double[]{3.89,.41,-3.44};var startX=new double[]{1.75,4.20,2.53};
        var name="whip_"+(side<0?"left_":"right_")+j;
        double zs=pattern[j]-1.0,x=side*startX[j];
        double s=neutral?0:Math.sin(phase-side*.29+j*.56),c=neutral?0:Math.cos(phase+j*.68);
        double fr=j==0?.99:j==1?.06:-1.23;
        Point[] st={
            p(x,15.58,zs),
            p(x+side*.71,15.58,zs+fr*.43),
            p(side*(5.34+.47*(j%2)),15.2+.08*s,zs+fr*.92),
            p(side*(6.08+.58*(j%2))+.22*s,14.38+.35*s,zs+fr*1.24+.16*c),
            p(side*(6.62+.74*(j%2))+.40*s,13.05+.55*s,zs+fr*1.55+.29*c),
            p(side*(6.73+.81*(j%2))+.53*s,11.47+.69*s,zs+fr*1.67+.49*c),
            p(side*(6.58+.75*(j%2))+.70*s,9.94+.77*s,zs+fr*1.74+.74*c),
            p(side*(6.19+.73*(j%2))+.80*s,8.64+.85*s,zs+fr*1.88+1.01*c),
            p(side*(5.69+.75*(j%2))+.87*s,7.82+.91*s,zs+fr*1.99+1.22*c)};
        double[] r={.44,.40,.35,.30,.266,.226,.171,.122,.074};
        b.tube(name,st,r,r,Z,8,(i,k)->i>=6?IVORY:WHIP);
        b.whips.add(new Whip(name,List.of(st),6));
    }
    public static Mesh atSeconds(double seconds) {
        if(!Double.isFinite(seconds))throw new IllegalArgumentException("invalid pose time");
        boolean neutral=seconds<0;double phase=2*Math.PI*(seconds%STUDY_CYCLE)/STUDY_CYCLE;
        var b=new B();
        b.tube("axial_fur_body",new Point[]{p(0,10.81,-7.51),p(0,11.27,-6.84),p(0,11.72,-4.82),p(0,11.87,-1.66),p(0,12.00,1.87),p(0,12.26,4.78),p(0,12.61,6.24),p(0,12.98,7.02)},
          new double[]{1.80,3.03,3.78,3.64,3.56,4.13,3.30,2.29},new double[]{2.03,2.83,3.34,3.38,3.27,3.64,3.10,2.23},Y,12,
          (i,j)->j>=7&&j<=10?CHEST:j==5||j==6?SHADOW:j>=1&&j<=4?SNOW:FUR);
        b.tube("neck_fur_collar",new Point[]{p(0,12.21,4.78),p(0,13.39,6.45),p(0,14.22,8.36)},
          new double[]{3.46,3.63,2.43},new double[]{3.46,3.05,2.17},Y,10,(i,j)->j>4?CHEST:SNOW);
        b.tube("elongated_head",new Point[]{p(0,14.32,7.13),p(0,14.56,8.63),p(0,14.59,9.83),p(0,14.15,11.18),p(0,13.94,12.98),p(0,13.91,13.84)},
          new double[]{2.04,2.79,2.63,1.97,1.44,1.37},new double[]{1.77,2.00,1.82,1.39,1.10,.91},Y,10,(i,j)->j>=5?CHEST:i<2?FUR:SNOW);
        b.box("snout_nose",NOSE,-1.22,13.71,13.63,2.44,.87,.53);
        b.box("lower_jaw",CHEST,-1.31,12.88,11.05,2.62,.69,2.34);
        for(int side:new int[]{-1,1}){
            var ears=new Point[]{p(side*1.86,15.63,8.25),p(side*2.13,17.35,8.14),p(side*2.25,18.81,8.04)};
            b.tube("ear_"+side,ears,new double[]{1.02,.75,.13},new double[]{.67,.48,.12},Z,6,(i,j)->j==1||j==2?EAR:SHADOW);
            eye(b,side,false);eye(b,side,true);
        }
        // Matte low disc on back: no machine hub, light or ornament; rooted atop the torso.
        b.tube("dorsal_disc",new Point[]{p(0,14.15,-1.05),p(0,14.75,-1.05),p(0,15.73,-1.05),p(0,16.33,-1.05)},
          new double[]{3.41,4.33,4.60,3.97},new double[]{3.10,4.19,4.51,3.88},Z,24,(i,j)->i==1?LIP:DISC);
        for(int side:new int[]{-1,1}) {
            for(int j=0;j<3;j++) cable(b,side,j,phase,neutral);
            leg(b,"fore_"+side,side,true,phase+(side<0?0:Math.PI),neutral);
            leg(b,"hind_"+side,side,false,phase+(side<0?Math.PI:0),neutral);
        }
        return new Mesh(List.copyOf(b.t),List.copyOf(b.foot),List.copyOf(b.whips));
    }
    public static void emitTriangles(Mesh mesh,SurfaceSink sink){for(var t:mesh.triangles)sink.triangle(t.part,t.material,t.a,t.b,t.c);}
}
