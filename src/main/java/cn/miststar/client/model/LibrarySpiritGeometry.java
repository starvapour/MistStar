package cn.miststar.client.model;

import java.util.ArrayList;
import java.util.List;
import static java.lang.Math.*;

/** Art study. Local art units, 64 per block, Y up. No gameplay dependencies. */
public final class LibrarySpiritGeometry {
    private LibrarySpiritGeometry(){}
    public record V(double x,double y,double z){
        public V add(V b){return new V(x+b.x,y+b.y,z+b.z);}
        public V mul(double k){return new V(x*k,y*k,z*k);}
        public V cross(V b){return new V(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x);}
        public double dot(V b){return x*b.x+y*b.y+z*b.z;}
        public V unit(){return mul(1/sqrt(dot(this)));}
    }
    public record Box(String name,V center,V x,V y,V z,int material){
        public V normal(int f){return (f<2?x:f<4?y:z).unit().mul((f&1)==0?1:-1);}
        public V point(int f,int k){
            int b=FACES[f][k];
            return center.add(x.mul((b&1)-.5)).add(y.mul(((b>>1)&1)-.5)).add(z.mul(((b>>2)&1)-.5));
        }
    }
    private static final int[][] FACES={{5,1,3,7},{0,4,6,2},{6,7,3,2},{0,1,5,4},{4,5,7,6},{1,0,2,3}};
    public static float u(int material,int f,int k){return (8*f+(k==1||k==2?7.96f:.04f))/64;}
    public static float v(int material,int f,int k){return (8*material+(k>=2?.04f:7.96f))/128;}
    private static final V BACK=new V(0,0,1), UP=new V(0,1,0);
    private final ArrayList<Box> boxes=new ArrayList<>();
    private V beam(String name,V a,V b,V face,double w,double d,int color,double joint){
        V length=b.add(a.mul(-1)), y=length.unit(), x=y.cross(face).unit(), z=x.cross(y);
        boxes.add(new Box(name,a.add(b).mul(.5),x.mul(w),length.add(y.mul(joint)),z.mul(d),color));
        return b;
    }
    public static final int UNIT=64;
    public static final double CEILING=5.0;
    public enum Pose { WATER, ON_CEILING }
    private void cube(String id,double x,double y,double z,double dx,double dy,double dz,int mat){
        boxes.add(new Box(id,new V(x,y,z),new V(dx,0,0),new V(0,dy,0),new V(0,0,dz),mat));
    }
    private void shell(){
        // Interlocking porcelain-coloured steps over a dark ribbon seam.
        cube("seam",0,0,0,6.4,1,6,0);
        cube("rim",0,0,3.55,4.86,.96,1.10,0);
        cube("tail",0,0,-3.50,4.36,.94,1.0,0);
        cube("front.trim",0,0,4.39,3.24,.84,.58,1);
        cube("rear.trim",0,0,-4.32,2.41,.75,.64,1);
        for(int s:new int[]{-1,1}){
            cube("plate"+s,0,s*.955,0,6.18,.91,5.83,s==1?4:3);
            cube("step"+s,0,s*1.68,0,4.76,.54,5.25,s==1?5:4);
            cube("front"+s,0,s*.904,3.44,4.62,.848,1.05,s==1?5:4);
            cube("beak"+s,0,s*.796,4.233,2.94,.752,.536,4);
            cube("front.ridge"+s,0,s*1.545,3.016,3.21,.434,.782,5);
            cube("aft"+s,0,s*.879,-3.366,4.10,.818,.902,3);
            cube("aft.ridge"+s,0,s*1.504,-3.004,2.44,.432,.758,4);
            cube("end"+s,0,s*.702,-4.119,2.09,.654,.604,2);
            cube("rail"+s,s*3.14,.924,.04,.10,.578,4.30,2);
            for(int k=-1;k<=1;k++)
                cube("mark"+s+"."+k,s*3.255,.921,.02+k*.98,.13,.352,.68,k==0?8:7);
            cube("spacer"+s,s*1.947,.86,4.05,.55,.615,.17,6);
            cube("gold"+s,s*1.50,1.843,2.25,.67,.374,.56,7);
            cube("spark"+s,s*1.744,-1.96,.18,.45,.24,2.34,13);
            cube("lower.band"+s,s*.867,-2.045,0,.25,.19,3.65,2);
        }
        cube("ventral",0,-2.05,0,1.48,.20,4.26,1);
        cube("belly.light",0,-2.21,0,1.03,.12,3.45,15);
        cube("belly.pin",0,-2.311,0,.67,.082,1.04,14);
        cube("back",0,2.01,-.58,.96,.12,3.62,2);
        cube("back.light",0,2.125,-.17,.48,.11,2.65,13);
        cube("cap",0,2.045,1.871,1.2,.19,1.28,7);
        cube("cap.top",0,2.205,1.83,.69,.13,.75,8);
        cube("keel",0,1.877,2.953,.81,.23,.64,6);
        cube("flash",0,0,4.735,2.72,.51,.11,14);
        cube("tail.flash",0,0,-4.695,1.71,.40,.11,13);
    }
    private void top(int s,boolean rest){
        String id="hold"+s;
        cube(id+".base",s*1.50,2.055,-.63,.73,.21,.96,1);
        V a=new V(s*1.50,2.13,-.63);
        V b=rest?new V(s*2.1,3.43,-1.38):new V(s*1.70,2.45,-1.69);
        V c=rest?new V(s*2.44,4.77,-.44):new V(s*1.74,2.50,-2.65);
        beam(id+".elbow",a,b,new V(1,0,0),.34,.45,9,.12);
        beam(id+".tip",b,c,new V(1,0,0),.29,.389,10,.11);
        cube(id+".pad",c.x(),rest?4.845:2.54,c.z(),.945,.31,.90,6);
    }
    private void fringe(int s,int i,double t,boolean rest){
        String id="fringe"+s+"."+i;
        double z=(i-3.5)*.729;
        double w=rest?0:sin(t+i*.712+s*.085);
        double l=.798+.235*cos((i-3.5)*.60);
        V a=new V(3.17*s,-.13,z);
        V b=a.add(new V(.82*s,-.36,-.14).mul(l));
        V c=b.add(new V((rest?.16:.72+.05*w)*s,rest?-.85:-.36+.21*w,rest?-.07:-.46+.13*w).mul(l));
        V d=c.add(new V((rest?-.09:.44+.15*w)*s,rest?-.79:-.41+.40*w,rest?.13:-.57+.19*w).mul(l));
        beam(id+".root",a,b,BACK,.285,.37,9,.07);
        beam(id+".middle",b,c,BACK,.218,.276,10,.06);
        beam(id+".end",c,d,BACK,.166,.221,11,.04);
    }
    /** Local origin is the casing centre; ON_CEILING has its two pads exactly at +5/64 block. */
    public static List<Box> pose(Pose pose,double turns){
        if(!Double.isFinite(turns)||pose==null) throw new IllegalArgumentException("Pose required");
        var g=new LibrarySpiritGeometry();
        g.shell();
        for(int s:new int[]{-1,1}){
            g.top(s,pose==Pose.ON_CEILING);
            for(int i=0;i<8;i++)g.fringe(s,i,2*PI*(turns%1),pose==Pose.ON_CEILING);
        }
        return List.copyOf(g.boxes);
    }
    /** Only affects the surfaces of the luminescent inserts, never nearby blocks. */
    public static int gleam(Pose pose,double turns){
        return pose==Pose.ON_CEILING?5:9+(int)Math.round(6*pow(.5+.5*cos(2*PI*(turns%1)),2));
    }
}
