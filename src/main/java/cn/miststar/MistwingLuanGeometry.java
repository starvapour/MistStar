package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Light white bird, with physical wings and an optional mist fringe; +Y down, -Z forward. Model pixels before SCALE. */
public final class MistwingLuanGeometry {
    private MistwingLuanGeometry() {}
    public static final String ID="mistwing_luan";
    public static final int ATLAS=256, CYCLE=32;
    public static final float SCALE=.36f;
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
            boxes.add(mat.equals("eye")?new Box(mat,40,72,x,y,z,w,h,d):new Box(mat,u,v,x,y,z,w,h,d));
        }
        void finish(String id,String parent,float x,float y,float z,int i){
            sections.add(new Section(id,parent,x,y,z,i,List.copyOf(boxes)));
            boxes.clear();
        }
    }
    public enum Pass { BODY, WING_MIST }
    private static void sideBox(Build a,int s,String mat,float from,float y,float z,int w,int h,int d){
        a.box(mat,s<0?-from-w:from,y,z,w,h,d);
    }
    private static List<Section> build(){
        var a=new Build();
        a.box("body",-3.73f,-3.18f,-5.91f,8,6,12);
        a.box("back",-3.07f,-4.15f,-5.16f,6,3,10);
        a.box("breast",-3.36f,-1.07f,-6.77f,7,5,8);
        a.box("belly",-2.91f,1.42f,-3.02f,6,3,7);
        a.box("rump",-2.68f,-2.27f,4.71f,5,4,4);
        a.box("rump",-1.83f,-1.65f,7.13f,4,3,2);
        a.finish("body","",0,0,0,-1);
        a.box("neck",-1.94f,-2.92f,-3.57f,4,5,4);
        a.box("neck",-1.56f,-4.74f,-3.61f,3,4,3);
        a.box("throat",-1.54f,-1.94f,-4.04f,3,4,3);
        a.finish("neck","body",0,-1.92f,-5.16f,-1);
        a.box("head",-2.05f,-1.92f,-2.39f,4,4,5);
        a.box("crown",-1.57f,-2.58f,-1.52f,3,1,4);
        a.box("cheek",-1.82f,-.62f,-3.13f,4,3,2);
        a.box("beak",-1.01f,-.13f,-4.57f,2,1,2);
        a.box("beakTip",-.58f,.01f,-5.49f,1,1,1);
        a.box("eye",-2.25f,-.91f,-2.81f,1,1,1);
        a.box("eye",1.29f,-.91f,-2.81f,1,1,1);
        a.finish("head","neck",0,-3.18f,-2.75f,-1);
        for(int s:new int[]{-1,1}){
            String tag=s<0?"N":"P";
            sideBox(a,s,"foot",.0f,-.21f,-.79f,1,2,2);
            sideBox(a,s,"toe",.04f,1.13f,.24f,1,1,2);
            a.boxes.add(new Box("claw",6,72,s<0?-.81f:-.19f,1.72f,-1.79f,1,1,3));
            a.boxes.add(new Box("claw",6,72,s<0?-1.63f:.63f,1.69f,-1.17f,1,1,2));
            a.finish("foot"+tag,"body",s*1.65f,2.69f,2.44f,s);
            // White anatomical wings remain present when the optional wisps are turned off.
            sideBox(a,s,"shoulder",-.61f,-1.03f,-2.81f,4,2,7);
            sideBox(a,s,"wing",2.51f,-.87f,-2.35f,5,2,7);
            sideBox(a,s,"wing",6.92f,-.58f,-1.87f,4,1,7);
            sideBox(a,s,"covert",.29f,-1.38f,-1.78f,5,1,4);
            sideBox(a,s,"covert",4.42f,-1.24f,-1.22f,5,1,4);
            sideBox(a,s,"feather",1.04f,-.56f,3.18f,3,1,4);
            sideBox(a,s,"feather",3.72f,-.63f,3.81f,3,1,4);
            sideBox(a,s,"feather",6.38f,-.64f,3.94f,3,1,4);
            sideBox(a,s,"feather",8.07f,-.49f,4.39f,3,1,3);
            a.finish("wing"+tag,"body",s*3.07f,-2.45f,-2.29f,s);

            sideBox(a,s,"wing",-.31f,-.64f,-1.62f,4,1,6);
            sideBox(a,s,"wing",3.14f,-.60f,-1.09f,4,1,6);
            sideBox(a,s,"covert",.54f,-.98f,-.58f,4,1,4);
            sideBox(a,s,"covert",4.32f,-.86f,.11f,3,1,4);
            sideBox(a,s,"feather",.51f,-.52f,3.83f,3,1,4);
            sideBox(a,s,"feather",3.17f,-.45f,3.86f,3,1,5);
            sideBox(a,s,"feather",5.82f,-.38f,3.07f,2,1,5);
            sideBox(a,s,"feather",6.94f,-.43f,1.91f,3,1,5);
            sideBox(a,s,"feather",8.71f,-.37f,1.68f,3,1,4);
            sideBox(a,s,"feather",10.16f,-.24f,2.14f,3,1,3);
            a.finish("outer"+tag,"wing"+tag,s*9.73f,-.05f,1.26f,s);

            sideBox(a,s,"mistRoot",-.34f,-.14f,.27f,3,1,4);
            sideBox(a,s,"mistRoot",2.14f,-.36f,.83f,4,1,5);
            sideBox(a,s,"mistWisp",5.41f,-.21f,1.74f,4,1,5);
            sideBox(a,s,"mistWisp",8.44f,-.55f,1.25f,4,1,4);
            sideBox(a,s,"mistEnd",11.85f,-.48f,.98f,4,1,4);
            sideBox(a,s,"mistEnd",13.43f,-.37f,2.88f,4,1,3);
            a.finish("wingMist"+tag,"outer"+tag,0,.17f,4.45f,s);
        }
        a.box("tailBase",-2.36f,-.86f,-.93f,5,2,6);
        a.box("tailFeather",-1.11f,-.78f,4.29f,2,1,7);
        a.box("tailFeather",-2.99f,-.62f,3.72f,2,1,6);
        a.box("tailFeather",.99f,-.58f,3.82f,2,1,6);
        a.box("tailFeather",-3.48f,-.51f,4.29f,1,1,4);
        a.box("tailFeather",2.67f,-.49f,4.12f,1,1,5);
        a.boxes.add(new Box("vermillion",22,72,-1.11f,-.78f,11.29f,2,1,4));
        a.boxes.add(new Box("vermillion",22,72,-2.99f,-.62f,9.72f,2,1,2));
        a.boxes.add(new Box("vermillion",22,72,.99f,-.58f,9.82f,2,1,2));
        a.finish("tail","body",0,-1.81f,6.89f,-1);
        return List.copyOf(a.sections);
    }
    public static final List<Section> SECTIONS=build();
    public static boolean isMist(Box b){return b.material.startsWith("mist");}
    public static boolean inPass(Box b,Pass p){return isMist(b)==(p==Pass.WING_MIST);}
    public static float insetY(String m){
        return m.startsWith("mist")?.391f:m.equals("feather")||m.equals("tailFeather")||m.equals("vermillion")?.24f:0;
    }
    private static double unit(float x){return Float.isFinite(x)?Math.min(1,Math.max(0,x)):0;}
    /** Low-amplitude flight study. No effects, pathing, timing triggers or entity motion. */
    public static Pose pose(Section s,float age,float glide){
        double u=unit(glide),t=u==0?0:(Float.isFinite(age)?age%CYCLE:0)*2*Math.PI/CYCLE;
        String id=s.id;float x=s.x,y=s.y,z=s.z,p=0,j=0,r=0;
        if(id.equals("body")){ y=(float)(-.33*u*Math.cos(t));p=(float)(.033*u*Math.sin(t));r=(float)(.025*u*Math.cos(t)); }
        else if(id.equals("tail")){p=(float)(-.039+.073*u*Math.sin(t-.63));}
        else if(id.equals("head")){p=(float)(.024*u*Math.sin(t+.4));}
        else if(id.startsWith("wing")&&!id.startsWith("wingMist")){
            r=(float)(s.index*(.065+.315*u*Math.sin(t)));j=(float)(s.index*(.052+.026*u*Math.cos(t+.29)));
        } else if(id.startsWith("outer")){
            r=(float)(s.index*(-.027+.119*u*Math.sin(t-.64)));j=(float)(s.index*(-.032+.026*u*Math.sin(t-.43)));
        } else if(id.startsWith("wingMist")){
            p=(float)(.048*u*Math.sin(t-.8));
        } else if(id.startsWith("foot"))p=.39f*glide;
        return new Pose(x,y,z,p,j,r,true);
    }
}
