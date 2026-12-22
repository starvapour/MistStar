package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Flat crystal boxes. Each segment rotates as a rigid piece, including the light organ. */
public final class EmeraldGlintAntGeometry {
    private EmeraldGlintAntGeometry() {}
    record V(double x,double y,double z) {
        V add(V q) {return new V(x+q.x,y+q.y,z+q.z);}
        V scale(double s) {return new V(x*s,y*s,z*s);}
        V cross(V q) {return new V(y*q.z-z*q.y,z*q.x-x*q.z,x*q.y-y*q.x);}
        V unit() {return scale(1/Math.max(1e-9,Math.sqrt(x*x+y*y+z*z)));}
        V pitch(double a) {return new V(x,y*Math.cos(a)-z*Math.sin(a),y*Math.sin(a)+z*Math.cos(a));}
    }
    record Box(V center,V a,V b,V c,int tile) {
        V point(int i) {
            double x=(i&1)==0?-1:1,y=(i&2)==0?-1:1,z=(i&4)==0?-1:1;
            return new V(center.x+x*a.x+y*b.x+z*c.x,center.y+x*a.y+y*b.y+z*c.y,center.z+x*a.z+y*b.z+z*c.z);
        }
    }
    static final int[][] SIDES={{0,2,3,1},{4,5,7,6},{0,4,6,2},{1,3,7,5},{0,1,5,4},{2,6,7,3}};
    record Frame(double phase,double walk) {}
    static Frame frame(double phase,double walk) {return new Frame(phase*Math.PI/16,walk);}
    record Scene(List<Box> boxes,double floor) {}
    private static final V X=new V(1,0,0),Y=new V(0,1,0),Z=new V(0,0,1);
    private static final class Rig {
        final List<Box> boxes=new ArrayList<>();
        final double fold,roll;
        Rig(double fold,double roll) {this.fold=fold;this.roll=roll;}
        V pivot(double z) {
            double theta=z*.178*fold;
            double radius=fold<1e-7?0:1/(.178*fold);
            return new V(0,4.5+(Math.cos(theta)-1)*radius,fold<1e-7?z:radius*Math.sin(theta)).pitch(roll);
        }
        V local(double joint,double x,double y,double z) {
            return pivot(joint).add(new V(x,y-4.5,z-joint).pitch(joint*.178*fold+roll));
        }
        void block(double joint,double x,double y,double z,double w,double h,double d,int tile) {
            double a=joint*.178*fold+roll;
            boxes.add(new Box(local(joint,x,y,z),X.scale(w*.5),Y.pitch(a).scale(h*.5),Z.pitch(a).scale(d*.5),tile));
        }
        void link(V a,V b,double width,int tile) {
            var c=b.add(a.scale(-1));
            var u=c.unit().cross(Z);
            if (Math.abs(u.x)+Math.abs(u.y)<.15) u=c.unit().cross(X);
            u=u.unit();
            var v=c.unit().cross(u);
            boxes.add(new Box(a.add(b).scale(.5),u.scale(width*.5),v.scale(width*.5),c.scale(.5).add(c.unit().scale(.045)),tile));
        }
    }
    static Scene pose(Frame f,double fold,double roll) {
        Rig r=new Rig(fold,roll);
        // Head, neck, two thoracic segments, narrow petiole and three abdominal segments.
        r.block(-10.7,0,4.55,-10.7,5.3,4.15,5,0);
        r.block(-7.8,0,4.26,-7.8,2.1,2,1.75,2);
        r.block(-4.45,0,4.57,-4.45,4.65,3.75,5.8,1);
        r.block(.72,0,4.26,.72,3.65,2.94,4.78,0);
        r.block(4.7,0,4.34,4.7,1.52,1.65,3.8,2);
        r.block(6.3,0,4.62,6.3,2.14,2.35,2.18,1);
        r.block(9.1,0,4.85,9.1,4.68,4.13,3.8,1);
        r.block(13.54,0,5.1,13.54,6.9,5.86,5.62,0);
        r.block(17.5,0,4.91,17.5,4.87,4.47,3.26,1);
        r.block(17.5,0,5.28,19.41,2.71,2.65,1.16,2);
        r.block(17.5,0,5.28,19.55,2.84,2.78,1.12,7);
        for (int s:new int[]{-1,1}) {
            r.block(-10.7,s*2.65,4.94,-11.61,.69,1.38,1.53,4);
            r.block(-10.7,s*1.16,3.47,-13.53,1,1,1.43,2);
            double h=Math.sin(f.phase+.6+s*.55)*f.walk;
            var root=r.local(-10.7,s*1.42,6.29,-12.34);
            var bend=r.local(-10.7,s*(3.92-1.36*fold),7.51+h*.69-fold,-15.31+2.7*fold);
            var end=r.local(-10.7,s*(4.43-1.67*fold),6.43+h*.83,-19.67+9.8*fold);
            r.link(root,bend,.46,5);
            r.link(bend,end,.36,3);
            for (int i=0;i<3;i++) {
                double a=f.phase+(i%2)*Math.PI+(s>0?Math.PI:0);
                double lift=Math.max(0,Math.sin(a))*f.walk,step=Math.cos(a)*f.walk;
                double z=-5.45+i*2.65,z2=-9.33+i*7.14,side=(i==1?1.09:1);
                var hip=r.local(i==2?.72:-4.45,s*1.65,3.74,z);
                var knee=r.local(z,s*side*(5.25-2.02*fold),4.82+lift*.41-1.77*fold,z+((i-1)*2.15+.34*step)*(1-fold));
                var ankle=r.local(z,s*side*(7.18-4.55*fold),.51+lift*.79+1.04*fold,z2+.56*step+(z-z2)*fold);
                var toe=r.local(z,s*side*(8.15-6.52*fold),.29+lift*.86+1.43*fold,z2+.82*step+(i-1)*.44+(z-z2)*fold);
                r.link(hip,knee,.78,3);
                r.link(knee,ankle,.59,5);
                r.link(ankle,toe,.42,2);
            }
        }
        double floor=Double.POSITIVE_INFINITY;
        for (var b:r.boxes) floor=Math.min(floor,b.center.y-Math.abs(b.a.y)-Math.abs(b.b.y)-Math.abs(b.c.y));
        return new Scene(r.boxes,floor);
    }
}
