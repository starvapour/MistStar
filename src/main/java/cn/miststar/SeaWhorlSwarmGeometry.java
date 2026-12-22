package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** One small shrimp-like animal; +Y down and -Z forward. This class contains no swarm behavior. */
public final class SeaWhorlSwarmGeometry {
    private SeaWhorlSwarmGeometry() {}
    public static final String ID="sea_whorl_swarm";
    public static final int ATLAS=256, CYCLE=33;
    public static final float SCALE=.13f;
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
    private static void sideBox(Build a,int side,String mat,float x,float y,float z,int w,int h,int d,float ix,float iy,float iz){
        a.box(mat,side>0?x:-x-w,y,z,w,h,d,ix,iy,iz);
    }
    private static List<Section> build(){
        var a=new Build();
        a.box("shield",-2.98f,-2.84f,-6.05f,6,4,8,.22f,.12f,.09f);
        a.box("keel",-2.45f,-3.42f,-4.98f,5,3,7,.22f,.20f,.08f);
        a.box("ventral",-2.31f,-.25f,-5.98f,5,2,8,.29f,.14f,.12f);
        a.box("rostrum",-1.14f,-2.40f,-8.51f,2,2,4,.17f,.30f,.11f);
        a.box("rostrum",-.59f,-2.55f,-10.50f,1,1,3,.18f,.19f,.11f);
        for(int side:new int[]{-1,1}){
            sideBox(a,side,"cheek",1.58f,-1.76f,-7.77f,2,2,4,.16f,.14f,.11f);
            sideBox(a,side,"orbit",1.97f,-2.09f,-7.02f,1,2,1,.03f,.03f,.04f);
            sideBox(a,side,"eye",2.41f,-2.12f,-7.26f,1,1,1,.15f,.09f,.05f);
        }
        a.section("head","",0,0,0,0);

        for(int side:new int[]{-1,1}){
            String t=side<0?"l":"r";
            sideBox(a,side,"whisker",-.5f,-.5f,-5.22f,1,1,6,.35f,.34f,.03f);
            sideBox(a,side,"whisker",-.35f,-.60f,-7.72f,1,1,3,.36f,.37f,.10f);
            sideBox(a,side,"whiskerTip",-.23f,-.66f,-8.82f,1,1,2,.39f,.39f,.11f);
            a.section("feel_"+t,"head",side*1.72f,-1.69f,-7.53f,side*7);
            for(int i=0;i<3;i++){
                sideBox(a,side,"paddle",-.63f,-.59f,-.57f,2,1,1,.20f,.27f,.20f);
                sideBox(a,side,"paddle",.53f,-.48f,-.52f,1,2,1,.34f,.11f,.20f);
                sideBox(a,side,"paddleTip",.53f,.89f,-.57f,1,1,2,.35f,.24f,.11f);
                a.section("swim_"+t+i,"head",side*2.1f,.86f,-4.68f+i*1.67f,side*(8+i));
            }
        }
        String parent="head";
        for(int i=0;i<5;i++){
            int w=5-i/2-(i==4?1:0),h=Math.max(2,4-i/2),d=i>2?3:4;
            a.box(i%2==0?"carapaceA":"carapaceB",-.5f*w,-.48f*h,-.73f,w,h,d,.18f,.24f,.02f);
            a.box("seam",-.5f*w+.24f,-.49f*h-.11f,-.48f,w,2,1,.31f,.17f,.08f);
            if(w>3)a.box("ventral",-.5f*(w-1),.27f*h,-.37f,w-1,2,d,.38f,.30f,.08f);
            if(i<3)for(int side:new int[]{-1,1}){
                sideBox(a,side,"paddle",.62f,1.07f,.62f,1,2,2,.29f,.18f,.14f);
            }
            a.section("abd_"+i,parent,0,i==0?-.47f:0f,i==0?1.08f:(i==4?2.19f:2.83f),i+1);
            parent="abd_"+i;
        }
        a.box("tailFan",-1.12f,-.55f,-.68f,2,1,3,.07f,.27f,.07f);
        a.box("tailFan",-.52f,-.51f,1.28f,1,1,2,.08f,.29f,.08f);
        a.section("fan",parent,0,.04f,1.58f,6);
        for(int side:new int[]{-1,1}){
            sideBox(a,side,"tailFan",-.34f,-.51f,-.62f,2,1,3,.22f,.30f,.06f);
            sideBox(a,side,"tailMargin",.02f,-.56f,1.43f,1,1,2,.11f,.30f,.10f);
            a.section("fan_"+(side<0?"l":"r"),"fan",side*.67f,-.08f,.09f,side*11);
        }
        return List.copyOf(a.sections);
    }
    public static final List<Section> SECTIONS=build();
    /** Swim pose is visual only. In particular body origin never travels and no individuals are generated. */
    public static Pose pose(Section s,float age){
        double t=(Float.isFinite(age)?age%CYCLE:0)*2*Math.PI/CYCLE;
        int i=s.index,side=Integer.signum(i),n=Math.abs(i);
        if(n==0)return new Pose(0,0,0,(float)(-.021*Math.sin(t)),0,(float)(.029*Math.sin(t)),true);
        if(n<=5)return new Pose(s.x,s.y,s.z,(float)(-.110-.041*n-.075*Math.sin(t-.58*n)),
            (float)(.035*Math.sin(t-.56*n)),0,true);
        if(n==6)return new Pose(s.x,s.y,s.z,(float)(-.09+.071*Math.sin(t-2.86)),0,0,true);
        if(n==7)return new Pose(s.x,s.y,s.z,(float)(.05-.045*Math.sin(t)),(float)(side*(.25+.049*Math.sin(t+.27))),-side*.061f,true);
        if(n<=10)return new Pose(s.x,s.y,s.z,(float)(.24+.35*Math.sin(t-.7*(n-8))),side*.28f,(float)(-side*(.13+.12*Math.cos(t-.65*(n-8)))),true);
        return new Pose(s.x,s.y,s.z,.035f,(float)(side*(.37+.075*Math.cos(t-.53))),side*.056f,true);
    }
}
