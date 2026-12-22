package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Large dark-blue adult whale with dorsal white filaments and gill relief; +Y down, -Z forward. Model pixels before SCALE. */
public final class SighWhaleGeometry {
    private SighWhaleGeometry() {}
    public static final String ID="sigh_whale";
    public static final int ATLAS=256, CYCLE=148;
    public static final float SCALE=2.42f;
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
    private static final int[] CZ={-28,-25,-20,-14,-8,-1,6,12,17};
    private static final int[] HALFW={7,10,12,13,13,12,10,7};
    public static final int WHISKERS=5;
    private static void tier(Build a,String m,int y,int h,int taper,int zPad){
        for(int i=0;i<HALFW.length;i++){
            int w=Math.max(2,HALFW[i]-taper),d=CZ[i+1]-CZ[i];
            float x=-w+.15f*(i%3)-.18f,z=CZ[i]+zPad;
            a.box(m,x,y,z,2*w,h,d);
        }
    }
    private static void sideBox(Build a,int s,String mat,float from,float y,float z,int w,int h,int d){
        a.box(mat,s<0?-from-w:from,y,z,w,h,d);
    }
    private static List<Section> build(){
        var a=new Build();
        // Continuously closed, faceted back: no opening or attachment disguised as a blowhole.
        tier(a,"crown",-9,2,5,1);
        tier(a,"back",-7,3,2,0);
        tier(a,"side",-4,5,0,0);
        tier(a,"side",1,3,1,0);
        tier(a,"belly",4,3,3,1);
        tier(a,"belly",7,2,5,2);
        a.box("snout",-5.46f,-3.13f,-30.41f,11,4,5);
        a.box("lip",-6.11f,.41f,-29.35f,12,2,7);
        a.box("neckSlope",-7.08f,-5.43f,-24.6f,14,3,8);
        a.box("chin",-5.73f,2.37f,-29.01f,11,2,6);
        for(int s:new int[]{-1,1}){
            sideBox(a,s,"cheek",9.27f,-2.75f,-22.72f,3,5,9);
            sideBox(a,s,"eye",11.18f,-1.29f,-21.71f,2,2,3);
            // Dark relief between actual gill folds, on each flank, not on the back.
            sideBox(a,s,"gillTissue",11.69f,-1.62f,-14.23f,2,5,12);
            for(int j=0;j<5;j++){
                sideBox(a,s,"gillRidge",12.71f,-1.93f+.19f*j,-14.52f+j*2.18f,2,5,1);
                sideBox(a,s,"gillRidge",12.47f,1.82f-.13f*j,-13.96f+j*2.18f,2,2,1);
            }
            sideBox(a,s,"gillRim",12.12f,-2.19f,-14.51f,2,1,11);
            sideBox(a,s,"gillRim",11.98f,2.91f,-14.39f,2,1,12);
        }
        a.finish("body","",0,0,0,-1);

        a.box("flank",-6.57f,-4.07f,-2.78f,13,9,12);
        a.box("saddle",-4.95f,-5.51f,-.66f,10,2,8);
        a.box("flank",-4.27f,-3.11f,6.76f,8,7,8);
        a.box("belly",-4.64f,2.46f,.44f,9,3,11);
        a.finish("peduncle","body",0,.11f,13.76f,0);
        a.box("flank",-3.64f,-2.57f,-2.88f,7,6,8);
        a.box("tailStem",-2.50f,-1.93f,3.95f,5,4,7);
        for(int s:new int[]{-1,1}){
            sideBox(a,s,"fluke",-.31f,-1.08f,6.42f,6,2,7);
            sideBox(a,s,"fluke",5.11f,-.93f,7.26f,5,2,7);
            sideBox(a,s,"fluke",9.56f,-.75f,9.11f,5,2,5);
            sideBox(a,s,"flukeEdge",13.71f,-.62f,10.88f,3,1,4);
            sideBox(a,s,"flukeEdge",15.91f,-.50f,12.49f,2,1,2);
        }
        a.finish("tail","peduncle",0,.09f,12.13f,1);
        for(int s:new int[]{-1,1}){
            sideBox(a,s,"flipper",-.76f,-1.68f,-2.45f,6,3,8);
            sideBox(a,s,"flipper",4.61f,-1.41f,-1.78f,6,2,8);
            sideBox(a,s,"flipper",10.18f,-1.16f,-.44f,4,2,7);
            sideBox(a,s,"flipperEdge",13.61f,-.79f,1.41f,3,1,5);
            sideBox(a,s,"flipperEdge",15.91f,-.45f,3.24f,2,1,3);
            a.finish(s<0?"finN":"finP","body",s*10.31f,3.48f,-8.33f,s);
        }

        // Individually flexing pale dorsal filaments, not respiratory holes or effects.
        final float[] x={-3.88f,-.92f,2.94f,4.31f,.82f}, z={-9.26f,-5.60f,-2.82f,1.76f,5.89f};
        final int[] lens={5,7,6,5,4};
        for(int j=0;j<WHISKERS;j++){
            int n=lens[j];
            a.box("whiteRoot",-1.04f,-n+.13f,-.94f,2,n+1,2);
            a.finish("whisker"+j,"body",x[j],-8.67f,z[j],j);
            a.box("whiteFilament",-.50f,-n+.16f,-.49f,1,n+1,1);
            a.finish("bend"+j,"whisker"+j,0,-n+.36f,0,j);
            a.box("whiteTip",-.48f,-n+1.08f,-.49f,1,n,1);
            a.finish("tip"+j,"bend"+j,0,-n+.46f,0,j);
        }
        return List.copyOf(a.sections);
    }
    public static final List<Section> SECTIONS=build();
    public static float insetXZ(String m){return m.equals("whiteRoot")?.46f:m.equals("whiteFilament")?.12f:m.equals("whiteTip")?.22f:0;}
    private static double unit(float v){return Float.isFinite(v)?Math.min(1,Math.max(0,v)):0;}
    /** In-place gentle sway only. There is no breathing, rider, calf, movement or drop behavior. */
    public static Pose pose(Section s,float age,float sway){
        double f=unit(sway),t=f==0?0:(Float.isFinite(age)?age%CYCLE:0)*2*Math.PI/CYCLE;
        String id=s.id;
        float p=0,j=0,r=0;
        if(id.equals("peduncle"))p=(float)(.04*f*Math.sin(t-.19));
        else if(id.equals("tail"))p=(float)(-.07*f*Math.sin(t-.54));
        else if(id.startsWith("fin"))r=(float)(s.index*(.27+.087*f*Math.sin(t-.45)));
        else if(id.startsWith("whisker")){
            p=(float)(-.44-.026*s.index+.14*f*Math.sin(t-.66*s.index));
            r=(float)((s.index-2)*.105+.093*f*Math.cos(t-.47*s.index));
        } else if(id.startsWith("bend")){
            p=(float)(-.29+.16*f*Math.sin(t-.68*s.index-.53));
            r=(float)(.046*s.index+.13*f*Math.cos(t-.63*s.index-.57));
        } else if(id.startsWith("tip")){
            p=(float)(-.18+.147*f*Math.sin(t-.62*s.index-.89));
            r=(float)(-.077+.12*f*Math.cos(t-.61*s.index-.73));
        }
        return new Pose(s.x,s.y,s.z,p,j,r,true);
    }
}
