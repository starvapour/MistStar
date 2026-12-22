package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Small fish with a shallow, physically modelled sucker mouth; +Y down, -Z forward. Model pixels before SCALE. */
public final class CleanerSuckerfishGeometry {
    private CleanerSuckerfishGeometry() {}
    public static final String ID="cleaner_suckerfish";
    public static final int ATLAS=256, CYCLE=58;
    public static final float SCALE=.27f;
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
    private static void sideBox(Build a,int s,String m,float x,float y,float z,int w,int h,int d){
        a.box(m,s<0?-x-w:x,y,z,w,h,d);
    }
    private static List<Section> build(){
        var a=new Build();
        // Low, small fusiform body with a gently peaked ridge and curved pale belly.
        a.box("side",-2.95f,-2.30f,-5.04f,6,5,11);
        a.box("back",-2.52f,-3.41f,-3.93f,5,2,8);
        a.box("crown",-1.62f,-3.74f,-2.41f,3,1,5);
        a.box("belly",-2.36f,.79f,-4.38f,5,3,9);
        a.box("side",-2.32f,-2.41f,4.67f,5,4,4);
        a.box("side",-1.74f,-1.83f,7.71f,3,3,4);
        a.box("head",-2.56f,-1.87f,-7.51f,5,4,5);
        a.box("brow",-2.06f,-2.55f,-6.57f,4,2,4);
        a.box("jaw",-1.87f,.89f,-7.47f,4,2,3);
        for(int s:new int[]{-1,1}){
            sideBox(a,s,"cheek",2.04f,-1.44f,-6.05f,2,3,3);
            sideBox(a,s,"eye",2.51f,-1.23f,-6.21f,1,2,2);
            sideBox(a,s,"operculum",2.01f,-1.46f,-3.37f,2,3,2);
        }
        a.box("dorsal",-1.02f,-4.59f,-2.57f,2,2,4);
        a.box("dorsal",-.57f,-5.19f,-1.52f,1,2,3);
        a.box("dorsal",-.51f,-4.86f,.91f,1,2,3);
        a.box("pelvic",-.52f,2.29f,3.48f,1,2,3);
        a.finish("body","",0,0,0,-1);

        // The centre remains open at the rim, with a visible recessed back; no attachment logic.
        a.box("cupBack",-2.07f,-1.48f,.6f,4,3,2);
        a.box("cupInside",-1.63f,-1.15f,.27f,3,2,1);
        a.box("cupShoulder",-2.3f,-1.08f,-.03f,1,2,2);
        a.box("cupShoulder",1.31f,-1.04f,-.04f,1,2,2);
        a.box("lip",-1.88f,-1.97f,-1.13f,4,1,2);
        a.box("lip",-1.79f,1.03f,-1.01f,4,1,2);
        a.box("lip",-2.73f,-.95f,-1.41f,1,2,2);
        a.box("lip",1.95f,-.89f,-1.37f,1,2,2);
        a.box("lipCorner",-2.28f,-1.44f,-1.32f,1,1,2);
        a.box("lipCorner",1.39f,-1.46f,-1.27f,1,1,2);
        a.box("lipCorner",-2.24f,.71f,-1.24f,1,1,2);
        a.box("lipCorner",1.42f,.75f,-1.20f,1,1,2);
        a.finish("cup","body",0,.74f,-7.95f,-1);
        for(int s:new int[]{-1,1}){
            sideBox(a,s,"fin",-.28f,-.42f,-.17f,3,1,4);
            sideBox(a,s,"fin",2.19f,-.40f,1.11f,2,1,3);
            sideBox(a,s,"finTip",3.81f,-.37f,2.05f,1,1,2);
            a.finish(s<0?"pectoralN":"pectoralP","body",s*2.44f,1.30f,-2.87f,s);
        }

        a.box("side",-1.50f,-1.30f,-.93f,3,3,4);
        a.box("tailStem",-.94f,-1.09f,2.44f,2,2,3);
        a.finish("peduncle","body",0,.01f,10.24f,0);
        a.box("caudal",-.52f,-2.46f,-.72f,1,5,4);
        a.box("caudal",-.49f,-3.45f,.93f,1,2,4);
        a.box("caudalEdge",-.45f,-4.26f,2.25f,1,1,4);
        a.box("caudal",-.49f,1.46f,.89f,1,2,4);
        a.box("caudalEdge",-.47f,2.96f,2.08f,1,1,3);
        a.finish("fork","peduncle",0,.09f,4.85f,1);
        return List.copyOf(a.sections);
    }
    public static final List<Section> SECTIONS=build();
    public static float insetY(String m){return m.equals("fin")||m.equals("finTip")?.14f:0;}
    public static float insetX(String m){return m.startsWith("caudal")?.14f:0;}
    private static double unit(float x){return Float.isFinite(x)?Math.min(1,Math.max(0,x)):0;}
    /** Light tail swing with no displacement, autonomous decisions, suction or host interaction. */
    public static Pose pose(Section s,float age,float swim){
        double a=unit(swim),t=a==0?0:(Float.isFinite(age)?age%CYCLE:0)*2*Math.PI/CYCLE;
        float p=0,j=0,r=0;
        switch(s.id){
            case "cup" -> p=.117f;
            case "peduncle" -> j=(float)(.215*a*Math.sin(t));
            case "fork" -> j=(float)(.190*a*Math.sin(t-.69));
            case "pectoralN","pectoralP" -> r=(float)(s.index*(.15+.041*a*Math.cos(t)));
            default -> {}
        }
        return new Pose(s.x,s.y,s.z,p,j,r,true);
    }
}
