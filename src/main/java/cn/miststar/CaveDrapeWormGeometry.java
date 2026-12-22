package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Independent visual animal. Z=0 is the notional mounting surface; +Y downward, -Z out from it. */
public final class CaveDrapeWormGeometry {
    private CaveDrapeWormGeometry(){}
    public static final int ATLAS=256, SPANS=38, AROUND=16, U=9,V=11,W=214,H=72;
    public static final float SCALE=.42f;
    /** A height used only in the review shot, not a game liquid or environment rule. */
    public static final double PREVIEW_WATER_Y=8.25;
    public record Vec(double x,double y,double z){
        public Vec plus(Vec q){return new Vec(x+q.x,y+q.y,z+q.z);}
        public Vec minus(Vec q){return new Vec(x-q.x,y-q.y,z-q.z);}
        public Vec mul(double v){return new Vec(x*v,y*v,z*v);}
        public double dot(Vec q){return x*q.x+y*q.y+z*q.z;}
        public Vec cross(Vec q){return new Vec(y*q.z-z*q.y,z*q.x-x*q.z,x*q.y-y*q.x);}
        public double len(){return Math.sqrt(dot(this));}
        public Vec unit(){double l=len();if(l<1e-8)throw new IllegalStateException("degenerate tape");return mul(1/l);}
    }
    public record Frame(Vec n,Vec u,Vec v){}
    public record Point(Vec p,float u,float v){}
    public record Face(boolean heldFoot,Point a,Point b,Point c,Point d){}
    static double clamp(float c){return Math.min(1,Math.max(0,c));}
    static double phi(float a){return (a%104)*2*Math.PI/104;}
    static double loose(double t){return t<=.29?0:Math.pow((t-.29)/.71,1.36);}
    public static Vec centre(double t,float age,float sway){
        double p=phi(age),w=clamp(sway)*loose(t);
        double x=1.83*t*t+1.02*Math.sin(Math.PI*t)*t +6.08*w*Math.sin(p-2.78*t);
        double y=31.2*t-.51*w*(.3+.7*Math.sin(p-.37-2.11*t));
        double z=-3.24*(1-Math.exp(-9*t))-1.96*t+.61*Math.sin(Math.PI*t)*t+2.58*w*Math.cos(p+3.21*t);
        return new Vec(x,y,z);
    }
    public static Frame frame(double t,float age,float sway){
        Vec axis=t==0?new Vec(0,0,-1):centre(Math.min(t+.0006,1),age,sway).minus(centre(Math.max(t-.0006,0),age,sway)).unit();
        Vec x=new Vec(1,0,0),u=x.minus(axis.mul(axis.dot(x))).unit(),v=axis.cross(u).unit();
        double angle=.22*t*Math.sin(6.58*t+.2)+.64*clamp(sway)*loose(t)*Math.sin(phi(age)+3.9*t);
        return new Frame(axis,u.mul(Math.cos(angle)).plus(v.mul(Math.sin(angle))),
                         v.mul(Math.cos(angle)).minus(u.mul(Math.sin(angle))));
    }
    public static double halfWidth(double t){
        if(t==1)return 0;
        double tip=Math.sqrt(Math.min(1,(1-t)/.115));double body=1.04+1.78*Math.pow(Math.sin(Math.PI*t),.82);
        body+=.19*Math.sin(9.6*t)*Math.sin(Math.PI*t);
        return tip*body;
    }
    public static double halfDepth(double t){
        if(t==1)return 0;
        return Math.sqrt(Math.min(1,(1-t)/.115))*(.32+.175*Math.sin(Math.PI*t)+.04*Math.sin(12*t));
    }
    public static Vec at(double t,int k,float age,float sway){
        var c=centre(t,age,sway);var f=frame(t,age,sway);
        double a=2*Math.PI*(k%AROUND)/AROUND,co=Math.cos(a),si=Math.sin(a);
        double asym=1+.035*Math.sin(6.2*t+a)*Math.sin(Math.PI*t);
        double shallowFold=.205*Math.sin(Math.PI*t)*co*co*Math.sin(t*8.92+.31*co);
        return c.plus(f.u.mul(halfWidth(t)*co*asym)).plus(f.v.mul(halfDepth(t)*si+shallowFold));
    }
    static Point px(Vec q,double u,double v){return new Point(q,(float)(u/ATLAS),(float)(v/ATLAS));}
    static Face face(boolean mount,Vec a,Vec b,Vec c,Vec d,double u,double U,double v,double V){
        return new Face(mount,px(a,u,v),px(b,u,V),px(c,U,V),px(d,U,v));
    }
    /** Keep the authored spine and atlas. Step the two edges independently at each joint. */
    static List<Face> jointed(float age,float sway) {
        int count=14;
        var faces=new ArrayList<Face>(count*6);
        for (int j=0;j<count;j++) {
            double a=j/(double)count,b=(j+1)/(double)count,t=(a+b)*.5;
            Vec start=centre(a,age,sway),end=centre(b,age,sway);
            double w=Math.max(.5,Math.rint(halfWidth(t)*2)/2);
            double d=j==0?.65:j<count-3?.5:.33;
            double twist=.23*t+.39*loose(t)*sway*Math.sin(phi(age)+t*3.9);
            Vec side=new Vec(Math.cos(twist),0,Math.sin(twist)).mul(w);
            Vec depth=new Vec(-Math.sin(twist),0,Math.cos(twist)).mul(d);
            Vec[] ring={side.plus(depth),side.minus(depth),side.plus(depth).mul(-1),depth.minus(side)};
            double u=U+W*a,v=U+W*b;
            double[] strip={0,6,36,42,72};
            for(int k=0;k<4;k++) {
                Vec left=ring[k],right=ring[(k+1)%4];
                faces.add(face(j==0,start.plus(left),start.plus(right),end.plus(right),end.plus(left),
                        u,v,V+strip[k],V+strip[k+1]));
            }
            faces.add(face(j==0,start.plus(ring[3]),start.plus(ring[2]),start.plus(ring[1]),start.plus(ring[0]),u,u+2,V+7,V+35));
            faces.add(face(false,end.plus(ring[0]),end.plus(ring[1]),end.plus(ring[2]),end.plus(ring[3]),v-2,v,V+7,V+35));
        }
        return List.copyOf(faces);
    }
    public static List<Face> mesh(float age,float sway){
        var g=new ArrayList<Face>((SPANS+1)*AROUND);
        Vec[][] p=new Vec[SPANS+1][AROUND];
        for(int j=0;j<=SPANS;j++)for(int i=0;i<AROUND;i++)p[j][i]=at(j/(double)SPANS,i,age,sway);
        for(int j=0;j<SPANS;j++)for(int i=0;i<AROUND;i++){
            int k=(i+1)%AROUND;
            double a=U+W*j/(double)SPANS,b=U+W*(j+1)/(double)SPANS,c=V+i*H/(double)AROUND,d=V+(i+1)*H/(double)AROUND;
            g.add(face(false,p[j][i],p[j][k],p[j+1][k],p[j+1][i],a,b,c,d));
        }
        var q=centre(0,age,sway);
        for(int j=0;j<AROUND;j++){
            int k=(j+1)%AROUND;
            g.add(face(true,p[0][k],p[0][j],q,q,U+.06,U+.98,V+j*H/(double)AROUND,V+(j+1)*H/(double)AROUND));
        }
        return List.copyOf(g);
    }
}
