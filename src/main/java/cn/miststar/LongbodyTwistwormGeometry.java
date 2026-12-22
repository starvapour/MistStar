package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Translucent segmented soft worm; +Y down, -Z forward. Model pixels before SCALE. */
public final class LongbodyTwistwormGeometry {
    private LongbodyTwistwormGeometry() {}
    public static final String ID="longbody_twistworm";
    public static final int ATLAS=256, CYCLE=54;
    public static final float SCALE=.084f;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d) {}
    public record Section(String id,String parent,float x,float y,float z,int index,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,float scaleX,float scaleY,float scaleZ,boolean visible) {}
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
        void finish(String id,String parent,float x,float y,float z,int i){
            sections.add(new Section(id,parent,x,y,z,i,List.copyOf(boxes)));
            boxes.clear();
        }
    }
    public enum Pass { CORE, SKIN, GLOW }
    public static final int SEGMENTS=10;
    private static final int[] WIDTH={5,5,6,6,6,6,5,5,4,3};
    private static final int[] HEIGHT={4,4,5,5,5,5,4,4,3,3};
    private static List<Section> build(){
        var a=new Build();
        // Retreat is tail-first: -Z is the blunt forked nose, +Z the taper.
        for(int i=0;i<SEGMENTS;i++){
            int w=WIDTH[i],h=HEIGHT[i];
            float crown=-h-.14f;
            float d0=i==0?-1.57f:-1.69f;
            a.box("skinFlank",-.49f*w,crown+.68f,d0,w,h-1,4);
            if(w>3) a.box("skinCrown",-.49f*(w-2),crown- .16f,d0+.12f,w-2,1,3);
            a.box("skinRim",-.49f*(w-1),-1.12f,d0+.07f,w-1,1,4);
            // Texture pores and nodes mark soft tissue, not a discrete armour shell.
            if(i==0) {
                a.box("skinNose",-2.01f,-3.16f,-2.48f,4,3,2);
                a.box("skinFork",-1.65f,-2.66f,-4.47f,1,2,3);
                a.box("skinFork", .67f,-2.55f,-4.29f,1,2,3);
                a.box("skinTip",-1.51f,-2.45f,-5.04f,1,1,1);
                a.box("skinTip", .70f,-2.34f,-4.89f,1,1,1);
            }
            if(i==SEGMENTS-1){
                a.box("skinTip",-.94f,-2.36f,1.34f,2,2,2);
                a.box("skinTip",-.53f,-1.91f,2.95f,1,1,1);
            }
            a.box("strand",-.48f,-h*.54f,-1.37f,1,1,3);
            if(i>0&&i<SEGMENTS-1){
                float x=i%2==0?-.94f:.39f;
                a.box("node",x,-h+.94f,-.90f+(i%3)*.12f,1,1,1);
                if(i%3==0)a.box("node",-x-.36f,-h+1.37f,.30f,1,1,1);
            } else if(i==0) a.box("node",-.82f,-2.81f,-1.38f,1,1,1);
            a.finish("ring"+i,"body",0,0,0,i);
        }
        // An empty transform root is placed first without inventing more geometry.
        var built=new ArrayList<Section>();
        built.add(new Section("body","",0,0,0,-1,List.of()));
        built.addAll(a.sections);
        return List.copyOf(built);
    }
    public static final List<Section> SECTIONS=build();
    public static boolean isSkin(Box b){return b.material().startsWith("skin");}
    public static boolean isGlow(Box b){return b.material().equals("node");}
    public static boolean inPass(Box b,Pass p){return switch(p){
        case CORE -> !isSkin(b);
        case SKIN -> isSkin(b);
        case GLOW -> isGlow(b);
    };}
    private static double unit(float x){return Float.isFinite(x)?Math.min(1,Math.max(0,x)):0;}
    private static double mix(double a,double b,double x){return a+(b-a)*x;}
    /** Smooth positive-Z model-only withdrawal, separate from the travelling shape wave. */
    public static Pose pose(Section s,float age,float wriggle,float withdraw){
        double f=unit(wriggle),q=unit(withdraw),r=q*q*(3-2*q);
        double t=f==0?0:(Float.isFinite(age)?age%CYCLE:0)*(2*Math.PI/CYCLE);
        if(s.index<0)return new Pose(0,-.10f,(float)(5.4*r),0,0,0,1,1,1,true);
        int i=s.index;
        double theta=i*.72+t; // increasing age advances the bulge toward the nose
        double widen=f*Math.cos(theta-.64);
        double x=(.50+1.29*f)*Math.sin(theta-.62)+.48*Math.sin(i*.46);
        if(f==0)x=.50*Math.sin(i*.72-.62)+.48*Math.sin(i*.46);
        double z=(i-4.65)*(2.99-.29*r)+.32*f*Math.sin(theta-.3);
        double tangent=(.50+1.29*f)*.72*Math.cos(theta-.62)+.22*Math.cos(i*.46);
        double yaw=Math.atan2(tangent,2.99-.29*r+.23*f*Math.cos(theta-.3));
        return new Pose((float)x,-.22f,(float)z,0,(float)yaw,0,(float)(1+.175*widen),
             (float)(1+.12*widen),(float)(1+.072*widen),true);
    }
}
