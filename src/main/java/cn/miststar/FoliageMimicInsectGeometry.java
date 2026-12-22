package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Art rig for a leaf-mimicking insect. Does not register entities or drive camouflage AI. */
public final class FoliageMimicInsectGeometry {
    private FoliageMimicInsectGeometry(){}
    public static final String ID="foliage_mimic_insect";
    public static final int ATLAS=128;
    public static final float SCALE=.41f;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d){}
    public record Section(String id,String parent,int side,String link,List<Box> boxes){}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll){}
    static final class Atlas {
        final int[] skyline=new int[ATLAS];
        final List<Box> staging=new ArrayList<>();
        final List<Section> sections=new ArrayList<>();
        void add(String m,float x,float y,float z,int w,int h,int d){
            int W=2*(w+d),H=h+d,u=-1,v=ATLAS;
            for(int i=1;i+W<ATLAS;i++){
                int base=1;
                for(int j=i;j<=i+W;j++)base=Math.max(base,skyline[j]);
                if(base<v){v=base;u=i;}
            }
            if(u<0||v+H>=ATLAS)throw new IllegalStateException("leaf insect atlas");
            for(int i=u;i<=u+W;i++)skyline[i]=v+H+1;
            staging.add(new Box(m,u,v,x,y,z,w,h,d));
        }
        void finish(String n,String p,int s,String link){
            sections.add(new Section(n,p,s,link,List.copyOf(staging)));
            staging.clear();
        }
    }
    private static List<Section> build(){
        var a=new Atlas();
        a.add("chitin",-1.49f,-3.94f,-5.97f,3,2,6);
        a.add("head",-1.23f,-3.68f,-6.80f,2,2,2);
        a.add("chitin",-1.90f,-3.97f,-2.5f,4,3,6);
        a.add("segment",-1.46f,-3.70f,2.80f,3,2,4);
        a.add("segment",-.95f,-3.47f,5.50f,2,2,3);
        a.add("hinge",-1.28f,-4.34f,-5.91f,3,1,2);
        a.finish("body","",0,"body");
        for(int s:new int[]{-1,1}){
            String side=s<0?"left":"right";
            // Horizontal zero-thickness wings have two true faces and independent hinges.
            a.add("leafwing",s<0?-5.45f:-.55f,0,-3.15f,6,0,19);
            a.add("wing_shoulder",s<0?-.80f:-.22f,0f,-.43f,1,1,2);
            a.finish(side+"_wing","body",s,"wing");
            a.add("stalk",-.37f,-.25f,-2.47f,1,1,3);
            a.add("facet_eye",-.56f,-.55f,-2.94f,1,1,1);
            a.finish(side+"_stalk","body",s,"stalk");
            for(int j=0;j<3;j++){
                float z=-3.51f+j*3.10f;
                a.add("leg",s<0?-2.54f:1.54f,-2.77f,z-.36f,2,1,1);
                a.add("leg",s<0?-2.75f:1.78f,-2.21f,z-.26f,1,2,1);
                a.add("toe",s<0?-2.89f:1.92f,-1f,z-.80f,1,1,2);
            }
            a.finish(side+"_legs","body",s,"legs");
        }
        return List.copyOf(a.sections);
    }
    public static final List<Section> SECTIONS=build();
    /** A caller-provided posing fraction only. No wind animation, timer, flight or collision. */
    public static Pose pose(Section s,float openness){
        float u=Math.max(0,Math.min(1,openness));float a=u*u*(3-2*u);int n=s.side;
        return switch(s.link){
            case "wing" -> new Pose(n*.31f,-4.44f+(n>0?.045f:0),-5.58f,
                        -.03f-.17f*a,n*.94f*a,n*(.052f-.53f*a));
            case "stalk" -> new Pose(n*.79f,-3.36f,-5.25f,1.23f-2.06f*a,-n*(.08f+.36f*a),0);
            default -> new Pose(0,0,0,0,0,0);
        };
    }
}
