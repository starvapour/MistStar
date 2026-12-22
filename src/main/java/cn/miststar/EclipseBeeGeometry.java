package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Unregistered miniature eclipser bee. +Y down, -Z forward; coordinates in model pixels. */
public final class EclipseBeeGeometry {
    private EclipseBeeGeometry() {}
    public static final String ID = "eclipse_bee";
    public static final int ATLAS = 256;
    public static final float SCALE = .0105f;
    public static final float VISUAL_CYCLE = 3.2f;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d) {}
    public record Section(String id,String parent,float x,float y,float z,int side,String kind,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible) {}
    private static final class Atlas {
        final List<Section> all=new ArrayList<>();
        final List<Box> local=new ArrayList<>();
        final int[] skyline=new int[ATLAS];
        void put(String m,float x,float y,float z,int w,int h,int d) {
            int du=2*(w+d),dv=h+d,u=-1,v=ATLAS;
            for (int q=1;q+du<ATLAS;q++) {
                int t=1;
                for (int k=q;k<=q+du;k++) t=Math.max(t,skyline[k]);
                if(t<v) {u=q;v=t;}
            }
            if(u<0 || v+dv>=ATLAS)throw new IllegalStateException("Atlas packed out of bounds");
            for(int k=u;k<=u+du;k++)skyline[k]=v+dv+1;
            local.add(new Box(m,u,v,x,y,z,w,h,d));
        }
        void finish(String id,String parent,float x,float y,float z,int s,String k){
            all.add(new Section(id,parent,x,y,z,s,k,List.copyOf(local)));local.clear();
        }
        void half(String k,int s,float x,float y,float z,int w,int h,int d){
            put(k,s>0?x:-x-w,y,z,w,h,d);
        }
    }
    private static List<Section> build(){
        var a=new Atlas();
        a.put("thorax",-3.45f,-2.91f,-4.15f,7,6,7);
        a.put("shoulder",-2.4f,-3.40f,-3.2f,5,1,4);
        a.put("thorax",-2.83f,-2.58f,1.85f,6,5,2);
        a.put("sternum",-2.0f,2.11f,-3.5f,4,2,5);
        a.finish("thorax","",0,-7.47f,0,0,"root");
        a.put("head",-2.59f,-2.28f,-3.12f,5,5,4);
        a.put("head",-2.16f,-2.62f,-2.48f,4,2,3);
        a.put("face",-1.5f,-1.24f,-3.77f,3,3,2);
        a.put("jaw",-.98f,1.16f,-4.10f,2,1,2);
        for(int s:new int[]{-1,1}){
            a.half("eye",s,1.83f,-1.92f,-3.32f,2,4,3);
            a.half("eye_edge",s,1.73f,-2.43f,-2.24f,2,1,2);
        }
        a.finish("head","thorax",0,-.41f,-3.37f,0,"body");

        a.put("neck",-1.69f,-1.31f,-.55f,3,3,3);
        a.put("abdomen",-2.84f,-2.26f,1.25f,6,5,2);
        a.put("abdomen",-3.40f,-2.46f,2.94f,7,5,4);
        a.put("abdomen",-3.02f,-2.19f,6.80f,6,4,2);
        a.put("rear",-2.47f,-1.84f,8.42f,5,4,2);
        a.put("rear",-1.86f,-1.40f,10.15f,4,3,2);
        a.put("rear",-.97f,-.69f,11.62f,2,2,1);
        a.finish("abdomen","thorax",0,.06f,1.48f,0,"abdomen");

        for(int s:new int[]{-1,1}){
            String suf=s>0?"_p":"_n";
            a.half("antenna",s,0,-.61f,-2.25f,1,1,3);
            a.half("antenna",s,.31f,-1.04f,-2.75f,1,1,1);
            a.half("feelertip",s,.78f,-.95f,-4.05f,1,1,2);
            a.finish("antenna"+suf,"head",s*1.23f,-1.73f,-3.21f,s,"antenna");

            for(int k=0;k<3;k++){
                float reach=1.82f+(k==1?.35f:.05f);
                float z=-2.86f+k*2.43f;
                a.half("leg",s,-.18f,-.32f,-.44f,2,2,1);
                a.half("leg_joint",s,1.53f,.75f,-.42f,1,1,1);
                a.finish("leg"+k+suf,"thorax",s*2.63f,2.06f,z,s,"thigh");
                a.half("leg",s,-.24f,0,-.4f,1,2,1);
                a.half("leg",s,.20f,1.45f,-.35f,1,2,1);
                a.half("foot",s,.54f,3.07f,-.86f,1,1,2);
                a.finish("foot"+k+suf,"leg"+k+suf,reach*s,1.16f,0,s,"shin");
            }
            // Opposing zero-thickness quads have their own UVs and conform to the thin membrane.
            a.half("forewing",s,0,0,-1.52f,14,0,7);
            a.finish("forewing"+suf,"thorax",s*2.86f,-2.77f,-2.26f,s,"forewing");
            a.half("hindwing",s,0,0,-.95f,10,0,5);
            a.finish("hindwing"+suf,"thorax",s*2.60f,-2.19f,.07f,s,"hindwing");
        }
        return List.copyOf(a.all);
    }
    public static final List<Section> SECTIONS=build();
    private static float mix(float a,float b,float t){return a+(b-a)*t;}
    /** A visual approximation of quick flutter — not a literal biological rate or simulation. */
    public static Pose pose(Section s,float age,float hover){
        float t=Float.isFinite(hover)?Math.clamp(hover,0f,1f):0f;
        t=t*t*(3f-2f*t);
        double u=Float.isFinite(age)?(age%VISUAL_CYCLE)/VISUAL_CYCLE*Math.PI*2:0;
        float z=s.z(),y=s.y(),x=s.x(),pitch=0f,yaw=0f,roll=0f;
        int sign=s.side();
        switch(s.kind()){
            case "root" -> { y+=t*(-1.83f+.49f*(float)Math.sin(u));pitch=-.10f*t; }
            case "forewing" -> {
                pitch=mix(.08f,.07f+.21f*(float)Math.cos(u),t);
                yaw=sign*mix(-1.26f,-.22f+.12f*(float)Math.sin(u+.45),t);
                roll=-sign*mix(.18f,.14f+.66f*(float)Math.sin(u),t);
            }
            case "hindwing" -> {
                pitch=mix(.15f,.09f+.23f*(float)Math.cos(u-.23),t);
                yaw=sign*mix(-1.52f,-.40f+.11f*(float)Math.sin(u+.15),t);
                roll=-sign*mix(.15f,.07f+.54f*(float)Math.sin(u-.23),t);
            }
            case "antenna" -> yaw=sign*mix(-.18f,-.27f+.06f*(float)Math.sin(u),t);
            case "abdomen" -> pitch=mix(-.025f,-.20f+.03f*(float)Math.sin(u+1.52),t);
            case "thigh" -> { yaw=sign*(.13f*(z+1f)-.38f*t);roll=sign*mix(.09f,.36f,t); }
            case "shin" -> { roll=sign*mix(-.08f,.66f,t);pitch=.55f*t; }
        }
        return new Pose(x,y,z,pitch,yaw,roll,true);
    }
}
