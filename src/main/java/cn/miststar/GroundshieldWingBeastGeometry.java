package cn.miststar;

import java.util.ArrayList;
import java.util.List;


/** A walking quadruped and two spreading non-flight wings. Independent visual geometry only. */
public final class GroundshieldWingBeastGeometry {
    private GroundshieldWingBeastGeometry() {}
    public static final int ATLAS_EDGE=128, TILE=16;
    public static final int FUR=0, CHEEK=1, SHADE=2, TOE=3, NOSE=4, IRIS=5, EYE=6, EAR=7, WING_TOP=8, WING_UNDER=9, WING_RIM=10, TAIL=11;
    public static final String TEXTURE="miststar:textures/entity/groundshield_wing_beast.png";
    public static final double STUDY_CYCLE=2.2,UNIT=.117;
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
    public record Mesh(List<Triangle> triangles,List<Leg> supports, double wingFraction) {}
    @FunctionalInterface public interface SurfaceSink {
        void triangle(String part,int material,Vertex a,Vertex b,Vertex c);
    }
    private static Point p(double x,double y,double z){return new Point(x,y,z);}
    private static final Point X=p(1,0,0),Y=p(0,1,0),Z=p(0,0,1);
    private static final class B {
        final ArrayList<Triangle> t=new ArrayList<>();
        final ArrayList<Leg> foot=new ArrayList<>();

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
            double du=Math.max(1,Math.min(15,Math.round(Math.sqrt(a.sub(b).dot(a.sub(b)))*1.9)))/15.;
            double dv=Math.max(1,Math.min(15,Math.round(Math.sqrt(d.sub(a).dot(d.sub(a)))*1.9)))/15.;
            var u=uv(a,m,0,0);var v=uv(b,m,du,0);var w=uv(c,m,du,dv);var x=uv(d,m,0,dv);
            tri(n,m,u,v,w,direction);tri(n,m,u,w,x,direction);
        }
        void box(String n,int m,double x,double y,double z,double w,double h,double d) {
            Point[] k={p(x,y,z),p(x+w,y,z),p(x+w,y+h,z),p(x,y+h,z),p(x,y,z+d),p(x+w,y,z+d),p(x+w,y+h,z+d),p(x,y+h,z+d)};
            int[][] faces={{0,1,2,3},{5,4,7,6},{4,0,3,7},{1,5,6,2},{3,2,6,7},{4,5,1,0}};
            Point[] norm={Z.mul(-1),Z,X.mul(-1),X,Y,Y.mul(-1)};
            for(int i=0;i<6;i++){int[] f=faces[i];q(n,m,k[f[0]],k[f[1]],k[f[2]],k[f[3]],norm[i]);}
        }

        void beam(String n,int mat,Point a,Point end,Point outward,double height,double width){
            Point axis=end.sub(a).unit(),up=outward.sub(axis.mul(outward.dot(axis))).unit(),across=axis.cross(up);
            Point x=across.mul(width),y=up.mul(height),z=end.sub(a);
            Point c=a.sub(x.add(y).mul(.5));
            Point[] k={c,c.add(x),c.add(x).add(y),c.add(y),c.add(z),c.add(x).add(z),c.add(x).add(y).add(z),c.add(y).add(z)};
            int[][] faces={{0,1,2,3},{5,4,7,6},{4,0,3,7},{1,5,6,2},{3,2,6,7},{4,5,1,0}};
            Point[] norm={axis.mul(-1),axis,across.mul(-1),across,up,up.mul(-1)};
            for(int i=0;i<6;i++){
                int[] f=faces[i];
                int tile=mat==WING_TOP?(i==4?mat:i==5?WING_UNDER:WING_RIM):mat;
                q(n,tile,k[f[0]],k[f[1]],k[f[2]],k[f[3]],norm[i]);
            }
        }
    }
    private static double clamp(double x){return Math.max(0,Math.min(1,x));}
    private static Point lerp(Point a,Point b,double f){return a.mul(1-f).add(b.mul(f));}
    private static void leg(B b,String id,int side,boolean fore,double phase,boolean idle){
        double str=idle?0:1.02*Math.cos(phase);
        double lift=idle?0:.92*Math.max(0,Math.sin(phase));
        double x=side*(fore?2.15:2.06),z=fore?4.06:-4.71;
        double stepZ=z+.27+str,y=fore?9.38:8.70,width=fore?1.94:1.88,d=fore?2.45:2.25;
        Point[] centers={p(x,y,z),p(x+side*.10,fore?6.81:6.17,z+(fore?.19:-.97)),p(x+side*.03,fore?3.92:3.67,z+(fore?.28:-.44)+str*.48),p(x,1.23+lift,stepZ-.12)};

        b.beam(id+"_haunch",FUR,centers[0],centers[1],Z,fore?2.29:2.63,fore?1.95:2.23);
        b.beam(id+"_shin",SHADE,centers[1],centers[2],Z,1.42,1.36);
        b.beam(id+"_heel",FUR,centers[2],centers[3],Z,1.04,.94);
        b.box(id+"_paw",TOE,x-width/2,lift,stepZ-d/2,width,.82,d);
        for(int j=-1;j<=1;j++){
            double cx=x+j*.565;
            b.box(id+"_toe",CHEEK,cx-.27,lift+.12,stepZ+.42,.54,.72,1.03);
            b.box(id+"_claw",12,cx-.168,lift+.025,stepZ+1.27,.336,.36,(fore?.51:.75)-Math.abs(j)*.14);
        }
        b.box(id+"_heel",CHEEK,x-.49,lift+.73,stepZ-.54,.98,.79,1.02);
        b.foot.add(new Leg(id,lift<1e-8,p(x,lift,stepZ),width));
    }
    private static final double[][][] TUCK={
        {{2.48,11.98,4.20},{2.43,10.28,-.84}},
        {{3.52,11.83,1.30},{3.64,7.62,-.75}},
        {{3.99,11.12,-2.44},{4.09,6.94,-3.79}},
        {{4.14,10.00,-5.72},{4.24,6.68,-7.49}},
        {{4.06,8.45,-8.90},{4.12,6.35,-10.25}},
    };
    private static final double[][][] EXTEND={
        {{2.48,11.98,4.20},{2.43,10.28,-.84}},
        {{6.20,13.65,3.00},{6.25,11.40,-4.63}},
        {{10.98,14.24,1.83},{10.87,11.72,-7.00}},
        {{14.83,14.10,-.55},{14.57,11.39,-7.40}},
        {{17.15,12.82,-3.81},{16.36,11.73,-6.76}},
    };
    private static Point from(double[] v){return p(v[0],v[1],v[2]);}

    // The outer plates hinge around the shoulder. They form a buckler in front of the muzzle.
    private static final Point[] SHIELD={p(2.48,11.13,1.68),p(5.95,10.88,4.97),p(6.11,10.23,10.22),
            p(3.77,9.62,12.61),p(.10,9.15,13.23)};
    private static void wing(B b,int side,double f,double guard){
        String id=side<0?"wing_left":"wing_right";
        Point prev=null;
        for(int i=0;i<5;i++){
            Point lead=lerp(from(TUCK[i][0]),from(EXTEND[i][0]),f);
            Point trail=lerp(from(TUCK[i][1]),from(EXTEND[i][1]),f);
            Point q=lerp(lerp(lead,trail,.5),SHIELD[i],guard);
            double arc=Math.sin(Math.PI*guard)*i*.25;
            Point mid=p((q.x+arc*i*1.34)*side,q.y+.42*arc,q.z+arc*1.55);
            if(i>0){
                Point axis=mid.sub(prev).unit();
                Point normal=lerp(p(side*(1-f),.18+f,-.07+.20*f),p(side*(i>2?.07:1),.06,i>2?1:.14),guard);
                Point up=normal.sub(axis.mul(axis.dot(normal))).unit();
                Point along=axis.cross(up);
                double chord=lerpD(lerpD(new double[]{4.76,4.48,4.13,3.09}[i-1],new double[]{6.45,8.21,7.11,4.31}[i-1],f),
                    new double[]{4.83,6.73,7.62,7.01}[i-1],guard);
                double thickness=.78-i*.066;
                Point a=prev.sub(axis.mul(.32)),e=mid.add(axis.mul(i==4?.06:.34));
                b.beam(id,WING_TOP,a,e,up,thickness,chord);
                Point rib=up.mul(thickness*.49).add(along.mul(chord*.27));
                b.beam(id+"_ridge",WING_RIM,a.add(rib),e.add(rib),up,.16,.44);
                Point rim=along.mul(-chord*.49);
                b.beam(id+"_edge",13,a.add(rim),e.add(rim),up,thickness*.67,.23);
            }
            prev=mid;
        }
    }
    private static double lerpD(double a,double b,double f){return a+(b-a)*f;}
    public static Mesh atSeconds(double seconds,double spread){return posed(seconds,spread,0);}
    public static Mesh posed(double seconds,double wingSpread,double guard){
        if(!Double.isFinite(seconds)||!Double.isFinite(wingSpread))throw new IllegalArgumentException("invalid visual pose");
        double t=clamp(wingSpread),f=t*t*(3-2*t),phase=2*Math.PI*(seconds%STUDY_CYCLE)/STUDY_CYCLE;
        boolean idle=seconds<0;
        var b=new B();

        b.box("torso",FUR,-2.79,6.78,-5.69,5.58,5.04,9.31);
        b.box("shoulder",SHADE,-3.26,7.39,2.19,6.52,5.98,3.67);
        b.box("rump",SHADE,-2.42,6.91,-6.99,4.84,4.40,2.88);
        b.box("belly",CHEEK,-1.98,6.31,-4.1,3.96,1.17,6.7);
        b.box("neck",FUR,-2.88,9.22,4.78,5.76,4.61,2.84);
        b.box("skull",FUR,-2.63,10.09,6.87,5.26,4.06,3.18);
        b.box("cat_short_muzzle",CHEEK,-1.55,10.86,9.64,3.10,1.09,1.30);
        b.box("cat_nose",NOSE,-.77,11.50,10.89,1.54,.45,.28);
        b.box("true_lower_jaw",SHADE,-1.21,10.76,9.66,2.42,.38,1.20);
        for(int side:new int[]{-1,1}){

            b.box("ear",SHADE,side*1.83-.81,13.99,7.39,1.62,1.42,1.06);
            b.box("ear_tip",SHADE,side*2.11-.53,15.29,7.57,1.06,1.03,.72);
            b.box("inner_ear",EAR,side*1.84-.46,14.21,8.42,.92,.86,.15);
            b.box("fang",12,side*.93-.20,10.34,10.73,.40,.84,.31);
            b.box("brow",SHADE,side*1.61-.89,12.82,9.87,1.78,.52,.58);
            double x=side*1.64;
            b.box("face_eye_socket_"+side,SHADE,x-.47,12.03,9.70,.94,.66,.47);
            b.box("face_eye_"+side,IRIS,x-.31,12.13,10.04,.62,.43,.22);
            b.box("face_pupil_"+side,EYE,x-.092,12.18,10.232,.184,.36,.066);
            wing(b,side,f,clamp(guard));
            leg(b,"fore_"+side,side,true,phase+(side<0?0:Math.PI),idle);
            leg(b,"hind_"+side,side,false,phase+(side<0?Math.PI:0),idle);
        }
        double g=idle?0:.55*Math.sin(phase+.47);

        Point[] path={p(0,8.03,-6.54),p(.13,7.64,-8.06),p(.44,6.69,-10.40),p(.63+g*.33,5.49,-12.19),p(.74+g*.68,4.66,-13.96),p(.79+g,4.48,-15.23)};
        for(int i=0;i<5;i++) b.beam("tail",TAIL,path[i],path[i+1],Y,1.02-.15*i,1.02-.15*i);
        return new Mesh(List.copyOf(b.t),List.copyOf(b.foot),f);
    }
    public static void emitTriangles(Mesh mesh,SurfaceSink sink){for(var t:mesh.triangles)sink.triangle(t.part,t.material,t.a,t.b,t.c);}
}
