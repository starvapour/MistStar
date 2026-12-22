package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Micro-scale nocturnal flying insect; +Y down, -Z forward. Model pixels before SCALE. */
public final class GlowdanceInsectGeometry {
    private GlowdanceInsectGeometry() {}
    public static final String ID="glowdance_insect";
    public static final int ATLAS=256, CYCLE=12;
    public static final float SCALE=.22f;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d) {}
    public record Section(String id,String parent,float x,float y,float z,int index,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible) {}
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
    private static void strip(Build a,int sign,String mat,float start,float y,float z,int w,int h,int d){
        a.box(mat,sign<0?-start-w:start,y,z,w,h,d);
    }
    private static List<Section> build(){
        var a=new Build();
        a.box("thorax",-2.84f,-2.55f,-3.49f,6,5,7);
        a.box("ridge",-1.97f,-3.19f,-2.63f,4,2,5);
        a.box("neck",-1.82f,-1.96f,-4.55f,4,3,2);
        a.box("belly",-2.06f,1.52f,-3.11f,4,2,6);
        a.box("collar",-2.39f,-1.39f,2.33f,5,3,2);
        a.finish("thorax","",0,0,0,0);
        a.box("head",-2.42f,-2.13f,-2.17f,5,4,4);
        a.box("brow",-1.89f,-2.63f,-1.69f,4,2,3);
        a.box("eye",-2.86f,-1.59f,-2.41f,2,3,2);
        a.box("eye",1.06f,-1.57f,-2.45f,2,3,2);
        a.box("jaw",-1.03f,.19f,-3.18f,2,1,2);
        a.finish("head","thorax",0,-.13f,-4.58f,0);
        for(int i=0;i<2;i++){
            int side=i==0?-1:1;
            a.box("feel",-.46f,-1.33f,-1.71f,1,2,2);
            a.box("feel",-.5f+side*.35f,-1.96f,-2.62f,1,1,2);
            a.box("feelTip",-.45f+side*.66f,-2.32f,-3.34f,1,1,1);
            a.finish("feel"+i,"head",side*1.13f,-1.07f,-1.61f,side);
        }
        a.box("shell",-2.36f,-2.19f,-.61f,5,5,4);
        a.box("shell",-3.32f,-2.65f,1.16f,7,5,5);
        a.box("dorsal",-2.46f,-3.11f,1.92f,5,2,4);
        a.box("shell",-2.55f,-2.11f,5.63f,5,4,3);
        a.box("casing",-1.79f,-1.41f,8.12f,4,3,2);
        a.box("casing",-1.11f,-.99f,9.62f,2,2,1);
        // Three small patches at the abdomen end. These share the substrate shape in both passes.
        a.box("lantern",-2.26f,.17f,6.84f,4,2,2);
        a.box("lantern",-1.47f,-.18f,8.56f,3,2,2);
        a.box("lantern",-1.13f,-.43f,10.11f,2,1,1);
        a.finish("abdomen","thorax",0,.27f,3.17f,0);
        for(int side:new int[]{-1,1}){
            for(int row=0;row<2;row++){
                String tag=side<0?"n":"p";
                float z=row==0?-.91f:.64f;
                if(row==0){
                    strip(a,side,"wingFront",.0f,-.52f,-1.13f,3,1,3);
                    strip(a,side,"wingFront",3,-.52f,-1.75f,3,1,5);
                    strip(a,side,"wingFront",6,-.52f,-1.28f,3,1,5);
                    strip(a,side,"wingFront",9,-.52f,-.78f,3,1,5);
                    strip(a,side,"wingFront",12,-.52f,.17f,2,1,3);
                } else {
                    strip(a,side,"wingRear",.0f,-.52f,.32f,3,1,3);
                    strip(a,side,"wingRear",3,-.52f,.52f,3,1,4);
                    strip(a,side,"wingRear",6,-.52f,1.06f,3,1,4);
                    strip(a,side,"wingRear",9,-.52f,1.87f,2,1,3);
                }
                a.finish("wing"+row+tag,"thorax",side*2.12f,-1.55f+row*.40f,z,side);
            }
            for(int i=0;i<3;i++){
                strip(a,side,"leg",-.45f,-.35f,-.42f,2,1,1);
                strip(a,side,"ankle",1.16f,.32f,-.23f,1,2,1);
                strip(a,side,"leg",1.02f,1.86f,.46f,1,2,1);
                strip(a,side,"foot",.43f,3.21f,.94f,1,1,1);
                a.finish("leg"+i+(side<0?"n":"p"),"thorax",side*2.47f,1.25f,-2.27f+i*1.92f,side);
            }
        }
        return List.copyOf(a.sections);
    }
    public static final List<Section> SECTIONS=build();
    public static float insetY(String material){return material.startsWith("wing")?.417f:0f;}
    public static boolean isGlow(Box b){return b.material.equals("lantern");}
    public static final float OVERLAY_INFLATE=.004f;
    private static double unit(float v){return Float.isFinite(v)?Math.max(0,Math.min(1,v)):0;}
    /** In-place hover pose, always the same for a matching phase; does not emit or toggle world light. */
    public static Pose pose(Section s,float age,float flight){
        double f=unit(flight),t=f==0?0:(Float.isFinite(age)?age%CYCLE:0)*2*Math.PI/CYCLE;
        String id=s.id;float p=0,yaw=0,r=0;
        float x=s.x,y=s.y,z=s.z;
        if(id.equals("thorax")){
            y=(float)(-.7*f*Math.cos(t));p=(float)(.036*f*Math.sin(t));
            r=(float)(.027*f*Math.cos(t));
        } else if(id.equals("abdomen")) {
            p=(float)(-.13+.08*f*Math.sin(t-.64));
        } else if(id.startsWith("wing")){
            int row=id.charAt(4)-'0',side=s.index;
            yaw=(float)(-side*(row==0?.18:.48));
            r=(float)(side*(-.12+.065*row+(.78-.12*row)*f*Math.sin(t-.52*row)));
            p=(float)((.064+.055*row)*f*Math.cos(t-.47*row));
        } else if(id.startsWith("leg")){
            yaw=(float)(-.26*s.index);
            p=(float)(.36+.12*f*Math.sin(t+(id.charAt(3)-'0')*.53));
            r=(float)(.19*s.index);
        } else if(id.startsWith("feel")){
            yaw=(float)(-.24*s.index+.043*f*Math.cos(t-.7*s.index));
            p=(float)(.16+.043*f*Math.sin(t+s.index));
        }
        return new Pose(x,y,z,p,yaw,r,true);
    }
}
