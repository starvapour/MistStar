package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Broad imbricate wings in ordinary light. Model space +Y down, -Z forward. No entity state. */
public final class GoldscaleButterflyGeometry {
    private GoldscaleButterflyGeometry() {}
    public static final String ID="goldscale_butterfly";
    public static final int ATLAS=256, CYCLE=66;
    public static final float SCALE=.38f;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d,
                      float ix,float iy,float iz) {}
    public record Section(String id,String parent,float x,float y,float z,int index,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible) {}
    private static final class Build {
        final List<Section> sections=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        final int[] sky=new int[ATLAS];
        void box(String mat,float x,float y,float z,int w,int h,int d,float ix,float iy,float iz){
            int du=2*(w+d),dv=d+h,u=-1,v=ATLAS;
            for(int q=1;q+du<ATLAS;q++){
                int top=1;
                for(int j=q;j<=q+du;j++)top=Math.max(top,sky[j]);
                if(top<v){v=top;u=q;}
            }
            if(u<0||v+dv>=ATLAS)throw new IllegalStateException("Atlas overflow");
            for(int j=u;j<=u+du;j++)sky[j]=v+dv+1;
            boxes.add(new Box(mat,u,v,x,y,z,w,h,d,ix,iy,iz));
        }
        void section(String id,String parent,float x,float y,float z,int i){
            sections.add(new Section(id,parent,x,y,z,i,List.copyOf(boxes)));
            boxes.clear();
        }
    }
    private static final int[] LEAD={-4,-6,-7,-9,-10,-11,-12,-13,-14,-15,-16,-16,-16,-15,-15,-14,-13,-12,-10};
    private static final int[] FORE_END={4,5,6,6,6,5,5,4,4,3,2,1,0,-1,-2,-3,-4,-6,-8};
    private static final int[] HIND_START={-2,-1,-1,0,0,0,0,1,1,1,2,2,3,4};
    private static final int[] HIND_END={5,7,8,10,11,12,12,13,12,12,11,10,8,7};
    private static void sideBox(Build a,int side,String mat,float x,float y,float z,int w,int h,int d,float ix,float iy,float iz){
        a.box(mat,side>0?x:-x-w,y,z,w,h,d,ix,iy,iz);
    }
    private static void wing(Build a,int side,boolean rear){
        var min=rear?HIND_START:LEAD;var max=rear?HIND_END:FORE_END;String name=rear?"hind":"fore";
        for(int i=0;i<min.length;i++){
            float y=-.56f-.01171875f*i+(rear?.07f:-.06f);
            float xx=i-.6875f;
            sideBox(a,side,name,xx,y,min[i]-.03f,2,1,max[i]-min[i],.50f,.352f,0f);
            // Sparse matte relief lamellae remain part of the wing sheets, not separate drop items.
            if(i>=3&&i<(rear?10:16)&&i%2==1){
                int z=min[i]+2+(i%3==0?1:0),deep=Math.min(3,max[i]-z-1);
                sideBox(a,side,name+"Relief",i-.13f,y-.15f,z+.08f,1,1,deep,.16f,.417f,.07f);
            }
        }
    }
    private static List<Section> build(){
        var a=new Build();
        a.box("thorax",-2.15f,-2.07f,-4.6f,4,4,7,.09f,.28f,.12f);
        a.box("thorax",-1.66f,-1.83f,-2.92f,3,3,7,0,.01f,0);
        a.box("collar",-1.65f,-1.61f,-5.84f,3,3,2,.05f,.09f,0);
        a.box("head",-1.75f,-1.49f,-7.55f,3,3,3,.03f,.09f,.13f);
        a.box("abdomen",-1.59f,-1.32f,1.65f,3,3,6,.09f,.28f,.12f);
        a.box("abdomen",-1.09f,-1.14f,6.27f,2,2,4,.05f,.05f,.13f);
        a.box("abdomen",-.78f,-.98f,9.17f,1,2,2,.06f,.09f,.06f);
        for(int side:new int[]{-1,1}){
            sideBox(a,side,"eye",.83f,-.89f,-7.31f,1,1,1,.06f,.04f,.06f);
            sideBox(a,side,"joint",1.1f,-.77f,-1.78f,2,1,4,.35f,.11f,.16f);
        }
        a.section("body","",0,0,0,0);
        for(int side:new int[]{-1,1}){
            String t=side<0?"l":"r";
            sideBox(a,side,"felt",-.49f,-.49f,-3.99f,1,1,5,.31f,.36f,.05f);
            sideBox(a,side,"felt",-.31f,-.61f,-5.11f,1,1,2,.34f,.36f,.04f);
            sideBox(a,side,"feltTip",-.22f,-.67f,-5.76f,1,1,1,.27f,.29f,.13f);
            a.section("antenna_"+t,"body",side*1.00f,-.96f,-6.55f,side*3);
            for(int i=0;i<3;i++){
                sideBox(a,side,"leg",-.46f,-.42f,-.43f,2,1,1,.12f,.32f,.28f);
                sideBox(a,side,"leg",.77f,-.11f,-.19f,1,2,1,.32f,.13f,.34f);
                sideBox(a,side,"foot",.77f,1.34f,.31f,1,1,1,.36f,.37f,.11f);
                a.section("leg_"+t+i,"body",side*1.28f,1.12f,-3.09f+2.27f*i,side*(4+i));
            }
            wing(a,side,false);
            a.section("fore_"+t,"body",side*1.82f,-.12f,-.84f,side);
            wing(a,side,true);
            a.section("hind_"+t,"fore_"+t,side*.19f,.13f,2.8f,side*2);
        }
        return List.copyOf(a.sections);
    }
    public static final List<Section> SECTIONS=build();
    /** Low-frequency 3.3-second cycle at 20 ticks/second; visual flutter only. */
    public static Pose pose(Section s,float age){
        double t=(Float.isFinite(age)?age%CYCLE:0)*2*Math.PI/CYCLE;
        int i=s.index,sg=Integer.signum(i);
        if(i==0)return new Pose(0,0,0,(float)(.014*Math.cos(t)),0,0,true);
        if(Math.abs(i)==1){
            double u=.5+.5*Math.sin(t+.08*sg);
            return new Pose(s.x,s.y,s.z,(float)(.028*Math.sin(t+.36)),(float)(sg*.038*Math.sin(t)),
                (float)(-sg*(.135+.94*(u*u*(3-2*u)))),true);
        }
        if(Math.abs(i)==2)return new Pose(s.x,s.y,s.z,(float)(.034+.061*Math.sin(t-.49)),
                                      (float)(sg*(.034+.044*Math.cos(t-.23))), (float)(sg*(.053+.083*Math.cos(t-.51))),true);
        if(Math.abs(i)==3)return new Pose(s.x,s.y,s.z,(float)(-.42+.021*Math.sin(t+.21)),
                                      (float)(-sg*(.29+.029*Math.cos(t))),0,true);
        return new Pose(s.x,s.y,s.z,.17f,(float)(sg*(.39+.09*(Math.abs(i)-4))),sg*.20f,true);
    }
}
