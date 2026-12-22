package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Hollow-vine fruit mimic, static study; +Y down, -Z forward. Model pixels before SCALE. */
public final class HollowVineFruitMimicGeometry {
    private HollowVineFruitMimicGeometry() {}
    public static final String ID="hollow_vine_fruit_mimic";
    public static final int ATLAS=256;
    public static final float SCALE=.16f;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d) {}
    public record Section(String id,String parent,float x,float y,float z,int index,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible) {}
    public record Vec(double x,double y,double z) {
        Vec plus(Vec q){return new Vec(x+q.x,y+q.y,z+q.z);}
        Vec minus(Vec q){return new Vec(x-q.x,y-q.y,z-q.z);}
        Vec mul(double s){return new Vec(x*s,y*s,z*s);}
        double dot(Vec q){return x*q.x+y*q.y+z*q.z;}
        double len(){return Math.sqrt(dot(this));}
    }
    public record Limb(Vec hip,Vec knee,Vec foot) {}
    public static final int LINKS=12;
    public static final double UPPER=4.5, LOWER=5.5;
    // Keep one full texel on slender faces while reducing their physical thickness.
    public static float inset(String material){
        return switch(material){
            case "hip" -> .28f;
            case "knee" -> .38f;
            case "leg","shin","tip" -> .12f;
            default -> 0;
        };
    }
    private static final class Build {
        final List<Section> sections=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        final int[] sky=new int[ATLAS];
        void box(String mat,float x,float y,float z,int w,int h,int d){
            int du=2*(w+d),dv=d+h,u=-1,v=ATLAS;
            for(int q=1;q+du<ATLAS;q++){
                int top=1;
                for(int j=q;j<=q+du;j++) top=Math.max(top,sky[j]);
                if(top<v){v=top;u=q;}
            }
            if(u<0||v+dv>=ATLAS) throw new IllegalStateException("Atlas overflow");
            for(int j=u;j<=u+du;j++) sky[j]=v+dv+1;
            boxes.add(new Box(mat,u,v,x,y,z,w,h,d));
        }
        void band(String mat,int x,int z,int y,int w,int d,int h){
            int u=Math.round(d*.37f),v=Math.round(d*.72f);
            int[] cuts={-d,-v,-u,u,v,d};
            int[] ws={w-3,w-1,w,w-1,w-3};
            for(int i=0;i<5;i++){
                int half=Math.max(2,ws[i]);
                box(mat,x-half+(i==1?1:0),y,z+cuts[i],2*half,h,cuts[i+1]-cuts[i]);
            }
        }
        void finish(String id,String parent,float x,float y,float z,int i){
            sections.add(new Section(id,parent,x,y,z,i,List.copyOf(boxes)));
            boxes.clear();
        }
    }
    private static List<Section> define(){
        var a=new Build();
        // Core below the rind; same parts in fruit and extended states.
        a.box("underside",-3.96f,2,-4.98f,8,4,11);
        a.box("collar",-3.29f,2.65f,-6.2f,7,3,5);
        a.box("underside",-1.43f,5.06f,-1.72f,3,2,5);
        a.finish("body","",0,0,0,-1);
        // Squat low belly; asymmetric, tapered, narrow neck and folded stipules.
        a.band("basal", 0,0,6,6,5,2);
        a.band("peel", 0,0,4,8,7,2);
        a.band("peel", 0,0,-1,9,8,5);
        a.band("peel", 0,0,-4,8,7,3);
        a.band("peel", 0,1,-7,6,6,3);
        a.band("peel", 1,1,-10,5,5,3);
        a.band("crown", 1,1,-12,4,4,2);
        a.box("calyx",-.84f,-13.98f,-.69f,3,2,3);
        a.box("calyx",.35f,-15.56f,-.21f,2,2,2);
        a.box("bract",-2.42f,-13.28f,-1.5f,3,2,2);
        a.box("bract",-4.17f,-14.13f,-1.38f,2,2,2);
        a.box("bract",1.33f,-13.19f,.85f,3,2,2);
        a.box("bract",3.43f,-14.04f,.98f,2,2,2);
        a.finish("rind","body",0,0,0,-1);
        a.box("head",-2.95f,-1.43f,-2.97f,6,4,6);
        a.box("face",-2.36f,-.93f,-4.13f,5,3,2);
        a.box("brow",-2.51f,-2.43f,-2.78f,5,2,3);
        a.box("eye",-3.3f,-.58f,-2.98f,1,2,2);
        a.box("eye",2.37f,-.63f,-2.96f,1,2,2);
        a.box("chin",-1.68f,1.88f,-3.48f,3,1,3);
        a.box("throat",-1.44f,-.43f,-4.35f,3,2,1);
        a.finish("head","body",0,0,0,-1);
        for(int i=0;i<2;i++){
            int side=i==0?-1:1;
            a.box("palp",-.98f,-.89f,-2.82f,2,3,3);
            a.box("tooth",-.49f-side*.49f,.17f,-3.58f,1,1,2);
            a.box("tooth",-.52f-side*.39f,-.75f,-3.12f,1,1,1);
            a.finish("mouth"+i,"head",side*2f,.18f,-3.23f,i);
        }
        for(int i=0;i<LINKS;i++){
            a.box("hip",-.94f,-.6f,-.96f,2,2,2);
            a.box("leg",-.49f,.72f,-.51f,1,4,1);
            a.box("knee",-.97f,3.38f,-.92f,2,2,2);
            a.finish("upper"+i,"body",0,0,0,i);
            a.box("shin",-.48f,-.43f,-.5f,1,4,1);
            a.box("tip",-.49f,3.47f,-.51f,1,2,1);
            a.finish("lower"+i,"body",0,0,0,i);
        }
        return List.copyOf(a.sections);
    }
    public static final List<Section> SECTIONS=define();
    /** Two neutral poses. No controller, clock, easing or interaction. */
    public enum View { CLOSED, DISPLAY }
    public static Limb limb(int i,View view){
        int s=i<6?-1:1,row=i%6;
        double z=(row-2.5)*1.8;
        Vec hip=new Vec(s*3.62,3.45,z);
        double x=10.35-.31*Math.pow(row-2.5,2);
        Vec foot=view==View.DISPLAY?new Vec(s*x,10.4,z*1.98):new Vec(s*1.6,5.8,z*.62);
        Vec d=foot.minus(hip);double distance=d.len();
        Vec v=d.mul(1/distance);
        Vec up=new Vec(s*.54,-1,0);
        Vec normal=up.minus(v.mul(v.dot(up)));
        double a=(UPPER*UPPER-LOWER*LOWER+distance*distance)/(2*distance);
        Vec knee=hip.plus(v.mul(a)).plus(normal.mul(Math.sqrt(UPPER*UPPER-a*a)/normal.len()));
        return new Limb(hip,knee,foot);
    }
    private static Pose point(Vec a,Vec b){
        Vec q=b.minus(a);
        return new Pose((float)a.x,(float)a.y,(float)a.z,
            (float)Math.atan2(q.z,Math.hypot(q.x,q.y)),0,(float)-Math.atan2(q.x,q.y),true);
    }
    public static Pose pose(Section s, View view){
        boolean open=view==View.DISPLAY;
        String id=s.id;
        if(id.startsWith("upper")||id.startsWith("lower")){
            Limb l=limb(s.index,view);
            return id.startsWith("upper")?point(l.hip,l.knee):point(l.knee,l.foot);
        }
        if(id.equals("body")) return new Pose(0,open?-10.643f:-9.5f,0,0,0,0,true);
        if(id.equals("rind")) return new Pose(0,open?0:1.5f,open?2.48f:0,open?-.21f:0,0,0,true);
        if(id.equals("head")) return new Pose(0,open?4.29f:1,open?-8.05f:0,open?.12f:0,0,0,true);
        if(id.startsWith("mouth"))return new Pose(s.x,s.y,s.z,.05f,s.index==0?.19f:-.19f,0,true);
        throw new IllegalArgumentException(id);
    }
}
