package cn.miststar;
import java.util.ArrayList;
import java.util.List;

/** Pure visual source. Front=-Z, +Y down. The tabletop/ground review plane is Y=0. */
public final class GreyRingCraneGeometry {
    private GreyRingCraneGeometry(){}
    public static final int ATLAS=256;
    public static final float SCALE=.51f;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d){}
    public record Section(String id,String parent,float x,float y,float z,int side,List<Box> boxes){}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll){}
    private static final class Builder{
        final List<Section> parts=new ArrayList<>();
        final List<Box> cubes=new ArrayList<>();
        final int[] sky=new int[ATLAS];
        void b(String m,float x,float y,float z,int w,int h,int d){
            int W=2*(w+d),H=d+h,u=-1,v=ATLAS;
            for(int i=1;i+W<ATLAS;i++){
                int j=1;for(int k=i;k<=i+W;k++)j=Math.max(j,sky[k]);
                if(j<v){u=i;v=j;}
            }
            if(u<0||v+H>=ATLAS)throw new IllegalStateException("atlas capacity");
            for(int i=u;i<=u+W;i++)sky[i]=v+H+1;
            cubes.add(new Box(m,u,v,x,y,z,w,h,d));
        }
        void side(int s,String m,float x,float y,float z,int w,int h,int d){b(m,s>0?x:-x-w,y,z,w,h,d);}
        void done(String id,String parent,float x,float y,float z,int side){
            parts.add(new Section(id,parent,x,y,z,side,List.copyOf(cubes)));cubes.clear();
        }
    }
    static List<Section> build(){
        var a=new Builder();
        a.b("mantle",-3.55f,-3.75f,-5.28f,7,6,13);
        a.b("saddle",-2.53f,-4.72f,-4.29f,5,3,10);
        a.b("breast",-3.1f,-1.13f,-6.12f,6,5,8);
        a.b("belly",-2.37f,2.13f,-3.80f,5,3,8);
        a.b("rump",-2.52f,-2.48f,5.21f,5,5,5);
        a.b("rump",-2.0f,-1.15f,8.87f,4,3,3);
        for(int s:new int[]{-1,1})a.side(s,"flank",2.67f,-2.7f,-4.11f,1,4,6);
        a.done("body","",0,-13.15f,0,0);
        a.b("neckRoot",-2.02f,-3.52f,-1.92f,4,5,4);
        a.b("neck",-1.50f,-6.03f,-2.47f,3,5,3);
        a.b("throat",-1.43f,-5.12f,-3.06f,3,4,2);
        a.b("neck",-1.39f,-7.32f,-2.81f,3,3,3);
        a.done("neck","body",0,-2.66f,-4.96f,0);
        a.b("head",-2.50f,-2.45f,-3.52f,5,4,6);
        a.b("crown",-2.04f,-3.43f,-3.13f,4,2,5);
        a.b("head",-1.81f,-1.16f,1.05f,4,3,2);
        a.b("chin",-1.74f,.48f,-3.62f,4,2,4);
        a.b("bill",-1.05f,.17f,-5.87f,2,1,3);
        a.b("billTip",-.51f,.43f,-7.02f,1,1,2);
        for(int s:new int[]{-1,1}){
            // Actual feather tufts surround the dark eye rather than tinting the iris grey.
            a.side(s,"ringTop",1.75f,-2.36f,-3.58f,1,1,3);
            a.side(s,"ringDown",1.84f,-.27f,-3.28f,1,1,3);
            a.side(s,"ringFront",1.96f,-1.61f,-4.01f,1,2,1);
            a.side(s,"ringBack",1.88f,-1.66f,-1.09f,1,2,1);
            a.side(s,"ringTop",1.73f,-2.10f,-.97f,1,1,2);
            a.side(s,"eye",1.971f,-1.38f,-3.15f,1,1,2);
        }
        a.done("head","neck",0,-6.78f,-1.43f,0);
        for(int s:new int[]{-1,1}){
            String side=s>0?"_l":"_r";
            a.side(s,"covert",-.76f,-1.26f,-2.18f,6,3,7);
            a.side(s,"wingBar",.41f,-1.68f,-1.83f,4,2,5);
            a.side(s,"secondary",3.19f,-.34f,2.90f,5,1,5);
            a.side(s,"covert",4.08f,-1.08f,-.53f,4,2,5);
            a.side(s,"secondary",1.86f,.03f,4.14f,4,1,4);
            a.side(s,"wristSeat",6.42f,-.8f,.45f,3,2,4);
            a.done("wing"+side,"body",s*3.18f,-2.74f,-2.88f,s);
            a.side(s,"tipCover",-.83f,-.81f,-1.60f,5,2,4);
            a.side(s,"primary",1.43f,-.64f,-.75f,4,1,4);
            a.side(s,"primary",3.27f,-.43f,.64f,4,1,4);
            a.side(s,"primary",5.08f,-.38f,2.07f,4,1,3);
            a.side(s,"tip",6.85f,-.31f,3.22f,3,1,3);
            a.side(s,"secondary",2.45f,-.16f,3.06f,4,1,4);
            a.side(s,"secondary",.04f,-.01f,3.61f,4,1,3);
            a.done("wrist"+side,"wing"+side,s*6.93f,-.24f,1.19f,s);
            a.b("thigh",-.92f,-1.38f,-1.16f,2,4,2);
            a.b("leg",-.52f,.84f,-.53f,1,4,1);
            a.done("leg"+side,"body",s*1.85f,4.15f,.43f,s);
            a.b("shin",-.52f,-.65f,-.43f,1,5,1);
            a.b("toe",-.47f,3.40f,-2.64f,1,1,4);
            a.side(s,"toe",.33f,3.40f,-1.97f,1,1,3);
            a.side(-s,"toe",.27f,3.40f,-1.78f,1,1,2);
            a.b("toeBack",-.43f,3.40f,.57f,1,1,2);
            a.done("foot"+side,"leg"+side,0,4.60f,.03f,s);
        }
        a.b("tailRoot",-2.48f,-.98f,-1.21f,5,2,7);
        a.b("tail",-1.34f,-.55f,3.49f,3,1,7);
        for(int s:new int[]{-1,1})a.side(s,"tail",.74f,-.47f,2.36f,2,1,6);
        a.done("tail","body",0,-.34f,10.15f,0);
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();
    static double sat(float a){return Math.max(0,Math.min(1,a));}
    static float f(double x){return (float)x;}
    /** Practice is an authored state, not juvenile growth. Lift never exceeds a few model pixels. */
    public static Pose pose(Section s,float age,float practice,float hop){
        double p=sat(practice),q=age*2*Math.PI/9.4,h=p*sat(hop);
        double rise=h*(1.47+.52*Math.sin(q*.5+.63));
        double t=s.side;
        float x=s.x,y=s.y,z=s.z;
        return switch(s.id){
            case "body" -> new Pose(x,f(y-rise),z,f(p*(.09*h-.045*Math.cos(q))),0,0);
            case "neck" -> new Pose(x,y,z,f(.04+p*(.15-.07*Math.cos(q))),0,0);
            case "head" -> new Pose(x,y,z,f(-.07-p*(.11-.08*Math.cos(q))),f(.077*p*Math.sin(q/2)),0);
            case "wing_l","wing_r" -> new Pose(x,y,z,f(-.68*(1-p)-.025*p+.12*p*Math.cos(q)),
                   f(t*(-1.46*(1-p)-.27*p)),f(t*(.22*(1-p)+p*(.055+.68*Math.sin(q)))));
            case "wrist_l","wrist_r" -> new Pose(x,y,z,f(.12*(1-p)+.10*p),
                   f(t*(-.13*(1-p)-.20*p+.15*p*Math.cos(q))),f(t*(.044*(1-p)+.22*p*Math.sin(q-.40))));
            case "leg_l","leg_r" -> new Pose(x,y,z,f(-.61*h),0,0);
            case "foot_l","foot_r" -> new Pose(x,y,z,f(.68*h),0,0);
            default -> new Pose(x,y,z,f(-.08-.12*p),0,0);
        };
    }
}
