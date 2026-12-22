package cn.miststar;
import java.util.ArrayList;
import java.util.List;

/** Visual model only. Front=-Z, +Y down, anatomical LEFT=+X (black). */
public final class TaijiBirdGeometry {
    private TaijiBirdGeometry(){}
    public static final int ATLAS=256;
    public static final float SCALE=.54f;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d){}
    public record Section(String id,String parent,float x,float y,float z,int side,List<Box> boxes){}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll){}
    private static final class Builder{
        final List<Section> parts=new ArrayList<>();
        final List<Box> cubes=new ArrayList<>();
        final int[] sky=new int[ATLAS];
        void cub(String mat,float x,float y,float z,int w,int h,int d){
            int W=2*(w+d),H=d+h,u=-1,v=ATLAS;
            for(int i=1;i+W<ATLAS;i++){
                int j=1;for(int k=i;k<=i+W;k++)j=Math.max(j,sky[k]);
                if(j<v){u=i;v=j;}
            }
            if(u<1||v+H>=ATLAS)throw new IllegalStateException("Atlas capacity");
            for(int i=u;i<=u+W;i++)sky[i]=v+H+1;
            cubes.add(new Box(mat,u,v,x,y,z,w,h,d));
        }
        void side(int s,String mat,float x,float y,float z,int w,int h,int d){cub(mat,s>0?x:-x-w,y,z,w,h,d);}
        void part(String id,String p,float x,float y,float z,int side){
            parts.add(new Section(id,p,x,y,z,side,List.copyOf(cubes)));cubes.clear();
        }
    }
    public static String plumage(int anatomicalSide){return anatomicalSide>0?"left_black":"right_white";}
    static List<Section> create(){
        var b=new Builder();
        b.cub("back",-5.5f,-4.95f,-8.57f,11,8,18);
        b.cub("mantle",-4.5f,-6.44f,-6.1f,9,4,14);
        b.cub("mantleHigh",-3.5f,-6.95f,-4.28f,7,3,11);
        b.cub("breast",-5.0f,-.57f,-9.75f,10,6,11);
        b.cub("throat",-4.0f,-4.1f,-10.8f,8,6,5);
        b.cub("belly",-4.5f,2.72f,-5.5f,9,4,11);
        b.cub("rump",-4.5f,-3.12f,6.3f,9,7,6);
        b.cub("rumplet",-3.5f,-2.47f,9.48f,7,4,5);
        for(int s:new int[]{-1,1})b.side(s,"flank",4.33f,.0f,-4.9f,2,4,12);
        b.part("body","",0,-13.4f,0,0);
        b.cub("head",-3.5f,-3.4f,-4.75f,7,7,8);
        b.cub("browCap",-3.0f,-4.15f,-4.0f,6,3,6);
        b.cub("crown",-2.5f,-4.68f,-3.65f,5,2,6);
        b.cub("gular",-3,1.15f,-4.8f,6,4,6);
        b.cub("bill",-1.5f,.31f,-6.75f,3,2,3);
        b.cub("billTip",-1,1.03f,-7.9f,2,1,2);
        for(int s:new int[]{-1,1}){
            b.side(s,"cheek",2.73f,-.90f,-4.9f,1,4,5);
            b.side(s,"eye",2.82f,-2.12f,-4.66f,1,2,3);
            b.side(s,"eyeRim",2.90f,-2.59f,-4.23f,1,1,5);
        }
        b.part("head","body",0,-3.15f,-8.77f,0);
        for(int s:new int[]{-1,1}){
            String label=s>0?"_left":"_right";
            // Tall proximal wing profile with upper coverts, tendon-side belly and shingled trailing edge.
            b.side(s,"covert",-1.1f,-2.45f,-3.36f,7,5,10);
            b.side(s,"lifted",.19f,-3.02f,-2.58f,6,2,7);
            b.side(s,"rootBand",1.82f,1.16f,-2.75f,5,2,9);
            b.side(s,"shoulderPane",4.87f,-2.30f,-2.04f,6,4,9);
            b.side(s,"covert",5.91f,-2.64f,-1.32f,5,3,6);
            b.side(s,"upperSecondary",2.09f,-.86f,5.15f,7,3,6);
            b.side(s,"secondary",3.95f,-.02f,8.02f,6,2,5);
            b.side(s,"secondary",6.3f,-.40f,6.56f,5,2,5);
            b.side(s,"wristSeat",9.28f,-1.24f,-.15f,4,3,7);
            b.part("wing"+label,"body",s*5.4f,-2.61f,-3.53f,s);
            b.side(s,"tipCovert",-1.37f,-1.4f,-1.73f,6,3,6);
            b.side(s,"primary",2.65f,-1.09f,-.86f,6,2,5);
            b.side(s,"primary",4.74f,-.76f,-.08f,6,2,4);
            b.side(s,"primary",6.6f,-.68f,1.0f,6,2,4);
            b.side(s,"primary",8.21f,-.49f,2.55f,6,1,4);
            b.side(s,"primaryTip",10.45f,-.38f,4.35f,5,1,3);
            b.side(s,"primaryTip",13.19f,-.28f,5.87f,4,1,2);
            b.side(s,"secondary",3.4f,-.18f,3.95f,6,1,4);
            b.side(s,"secondary",5.42f,-.10f,6.2f,5,1,3);
            b.side(s,"upperSecondary",.37f,-.55f,3.68f,5,2,5);
            b.side(s,"secondary",1.05f,.1f,6.4f,5,1,4);
            b.part("wrist"+label,"wing"+label,s*10.28f,-.19f,1.48f,s);
            b.cub("thigh",-.98f,-1.90f,-1.44f,2,4,3);
            b.cub("leg",-.55f,1.4f,-.59f,1,4,1);
            b.cub("toe",-.51f,5.0f,-2.89f,1,1,4);
            b.side(s,"toe",.33f,5.0f,-2.10f,1,1,3);
            b.side(-s,"toe",.27f,5.0f,-1.84f,1,1,3);
            b.cub("toeBack",-.44f,5,.45f,1,1,2);
            b.part("foot"+label,"body",s*2.94f,7.4f,.83f,s);
        }
        b.cub("tailRoot",-3,-1.2f,-1.48f,6,3,8);
        b.cub("tailSpine",-1.5f,-.5f,2.78f,3,2,11);
        for(int s:new int[]{-1,1}){
            b.side(s,"tail",.88f,-.55f,3.17f,4,1,9);
            b.side(s,"tailTip",2.9f,-.39f,6.05f,3,1,7);
        }
        b.part("tail","body",0,-.49f,10.41f,0);
        return List.copyOf(b.parts);
    }
    public static final List<Section> SECTIONS=create();
    static double sat(float q){return Math.max(0,Math.min(1,q));}
    static float f(double q){return (float)q;}
    public static Pose pose(Section s,float age,float spread,float turn){
        double a=sat(spread),b=sat(turn),q=age*2*Math.PI/13.4,rot=2*Math.PI*b;
        float x=s.x,y=s.y,z=s.z;int k=s.side;
        return switch(s.id){
            case "body" -> new Pose(0,f(y-a*(4.4+.36*Math.cos(q))),0,
                  f(a*(-.055+.085*Math.sin(rot))),f(a*rot),f(a*.61*Math.sin(rot)));
            case "head" -> new Pose(x,y,z,f(-.06*(1-a)+.11*a),0,f(-.21*a*Math.sin(rot)));
            case "wing_left","wing_right" -> new Pose(x,y,z,f(-.76*(1-a)+.11*a*Math.cos(q)),
                  f(k*(-1.46*(1-a)-.12*a+.10*a*Math.cos(q))),f(k*(.26*(1-a)+a*(.052+.58*Math.sin(q)))));
            case "wrist_left","wrist_right" -> new Pose(x,y,z,f(.14*(1-a)+.078*a),
                  f(k*(-.145*(1-a)-.15*a+.16*a*Math.cos(q))),f(k*(.055*(1-a)+.20*a*Math.sin(q-.56))));
            case "tail" -> new Pose(x,y,z,f(-.24*a),0,0);
            default -> new Pose(x,f(y-2.72*a),f(z+2.9*a),f(-.61*a),0,0);
        };
    }
}
