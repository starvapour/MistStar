package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Compact cold-water seabird art. Plumage and detailed anatomy are explicitly interpretive. */
public final class PolarGullGeometry {
    private PolarGullGeometry(){}
    public static final int ATLAS=256;
    public static final String ID="polar_gull";
    public static final float SCALE=.0225f,CYCLE=5.6f;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d){}
    public record Section(String id,String parent,float x,float y,float z,int side,String kind,List<Box> boxes){}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible){}
    private static final class Strips {
        final int[] skyline=new int[ATLAS];
        final List<Section> parts=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        void cube(String m,float x,float y,float z,int w,int h,int d){
            int du=2*(w+d),dv=h+d,u=-1,v=ATLAS;
            for(int q=1;q+du<ATLAS;q++){
                int t=1;for(int k=q;k<=q+du;k++)t=Math.max(t,skyline[k]);
                if(t<v){u=q;v=t;}
            }
            if(u<0||v+dv>=ATLAS)throw new IllegalStateException("Atlas overfill");
            for(int k=u;k<=u+du;k++)skyline[k]=v+dv+1;
            boxes.add(new Box(m,u,v,x,y,z,w,h,d));
        }
        void half(String m,int s,float x,float y,float z,int w,int h,int d){cube(m,s>0?x:-x-w,y,z,w,h,d);}
        void finish(String id,String p,float x,float y,float z,int side,String kind){
            parts.add(new Section(id,p,x,y,z,side,kind,List.copyOf(boxes)));boxes.clear();
        }
    }
    private static List<Section> build(){
        var a=new Strips();
        a.cube("mantle",-4.98f,-3.94f,-5.41f,10,7,12);
        a.cube("mantle",-4.39f,-4.75f,-4.17f,9,4,9);
        a.cube("dorsal",-3.24f,-5.19f,-3.55f,7,2,8);
        a.cube("breast",-4.31f,-2.04f,-7.15f,9,7,7);
        a.cube("breast",-3.64f,-.83f,-8.28f,7,5,5);
        a.cube("belly",-3.69f,2.84f,-5.48f,7,3,9);
        a.cube("belly",-2.79f,4.49f,-3.68f,6,2,7);
        a.cube("rump",-3.74f,-1.91f,5.59f,8,5,4);
        a.cube("rump",-3.10f,-1.25f,8.31f,6,3,3);
        a.cube("nape",-3.60f,-3.70f,-7.53f,7,5,5);
        a.finish("body","",0,-10.96f,0,0,"body");

        a.cube("cap",-3.42f,-3.16f,-3.42f,7,6,6);
        a.cube("cap",-2.96f,-3.79f,-2.59f,6,2,5);
        a.cube("head",-3.36f,-1.19f,-4.43f,7,4,5);
        a.cube("head",-2.61f,-.69f,-5.08f,5,3,3);
        a.cube("chin",-2.85f,1.69f,-3.87f,6,2,4);
        a.cube("bill",-1.28f,.08f,-6.79f,3,2,3);
        a.cube("bill_tip",-1.09f,.44f,-7.65f,2,1,2);
        a.cube("bill_seam",-1.23f,1.29f,-6.95f,2,1,2);
        for(int s:new int[]{-1,1}){
            a.half("eye_rim",s,2.80f,-1.70f,-4.02f,1,2,3);
            a.half("eye",s,3.02f,-1.23f,-3.89f,1,1,2);
        }
        a.finish("head","body",0,-3.14f,-6.59f,0,"head");
        for(int s:new int[]{-1,1}){
            String suffix=s<0?"_n":"_p";
            a.half("covert",s,-.82f,-1.27f,-2.65f,6,3,8);
            a.half("covert",s,2.45f,-1.05f,-2.95f,5,2,7);
            a.half("secondary",s,3.40f,-.15f,1.79f,5,2,5);
            a.half("secondary",s,5.57f,-.43f,-1.60f,5,2,6);
            a.half("secondary",s,6.20f,-.33f,2.74f,4,1,4);
            a.half("secondary",s,1.84f,.12f,4.26f,4,1,4);
            a.half("covert_bar",s,3.16f,-1.45f,-.96f,4,1,4);
            a.finish("wing_root"+suffix,"body",s*4.19f,-2.51f,-3.25f,s,"arm");
            a.half("outer",s,-.85f,-.65f,-1.40f,6,2,5);
            a.half("outer",s,1.77f,-.65f,-1.63f,6,1,4);
            a.half("outer",s,3.62f,-.38f,.96f,4,1,5);
            a.half("primary",s,5.51f,-.49f,-.87f,5,1,4);
            a.half("primary",s,6.01f,-.35f,1.89f,5,1,4);
            a.half("primary",s,7.60f,-.38f,.08f,5,1,4);
            a.half("wing_tip",s,9.66f,-.36f,-.32f,4,1,3);
            a.half("wing_tip",s,10.93f,-.29f,2.15f,2,1,2);
            a.half("wing_tip",s,12.43f,-.22f,.02f,2,1,2);
            a.finish("wing_tip"+suffix,"wing_root"+suffix,s*8.56f,-.14f,.68f,s,"hand");

            a.cube("leg",-.50f,-1.19f,-.45f,1,4,1);
            a.cube("foot",-1.06f,1.94f,-1.89f,2,1,3);
            a.half("foot",s,.67f,2.05f,-1.68f,1,1,2);
            a.half("toe",s,-.22f,2.06f,-2.45f,1,1,2);
            a.finish("foot"+suffix,"body",s*2.19f,7.98f,.23f,s,"foot");
        }
        a.cube("rump",-3.10f,-.88f,-1.7f,6,2,4);
        a.cube("tail",-3.40f,-.53f,1.20f,7,1,5);
        a.cube("tail_tip",-2.68f,-.42f,5.79f,5,1,2);
        a.finish("tail","body",0,-.44f,9.58f,0,"tail");
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();
    private static float clip(float a,float b,float x){return Float.isFinite(x)?Math.clamp(x,a,b):0;}
    private static float mix(float a,float b,float s){return a+(b-a)*s;}
    /** Caller determines only local posture, wings and bank, not game position or behavior. */
    public static Pose pose(Section s,float age,float flight,float bank){
        float f=clip(0,1,flight),turn=clip(-1,1,bank)*f;
        f=f*f*(3-2*f);
        double u=Float.isFinite(age)?(age%CYCLE)/CYCLE*2*Math.PI:0;
        float wave=(float)Math.sin(u),lead=(float)Math.cos(u+.13);
        float x=s.x(),y=s.y(),z=s.z(),pitch=0,yaw=0,roll=0;
        int side=s.side();
        switch(s.kind()){
            case "body" -> {
                y-=f*(2.23f+.39f*lead);
                pitch=f*(-.074f+.10f*wave);
                yaw=.10f*turn;
                roll=-.55f*turn;
            }
            case "head" -> {
                pitch=mix(.043f,-.03f-.06f*wave,f);
                yaw=.14f*turn;
                roll=.11f*turn;
            }
            case "arm" -> {
                yaw=side*mix(-1.28f,-.09f-.37f*Math.abs(turn)+.095f*lead,f);
                pitch=mix(-.067f,-.052f+.125f*lead,f);
                roll=side*mix(-.07f,-.015f+(.56f-.13f*Math.abs(turn))*wave,f) - .16f*turn;
                y-=.19f*f;
            }
            case "hand" -> {
                yaw=side*mix(-.57f,-.16f-.42f*Math.abs(turn)-.115f*wave,f);
                pitch=mix(-.06f,.16f*lead,f);
                roll=side*mix(.085f,.28f*(float)Math.sin(u-.52),f) + .095f*turn;
            }
            case "tail" -> {pitch=-.06f+f*.14f*wave; yaw=.18f*turn;}
            case "foot" -> {pitch=.96f*f; y-=1.84f*f; z+=1.80f*f;}
        }
        return new Pose(x,y,z,pitch,yaw,roll,true);
    }
}
