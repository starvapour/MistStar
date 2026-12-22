package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Small white rabbit with non-emissive snow loft, not exposed crystal. Local +Y down, -Z forward. */
public final class SnowCrystalRabbitGeometry {
    private SnowCrystalRabbitGeometry() {}
    public static final String ID="snow_crystal_rabbit";
    public static final int ATLAS=256;
    public static final float SCALE=.0255f;
    public static final float HOP_CYCLE=12f;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d) {}
    public record Section(String id,String parent,float x,float y,float z,int side,String kind,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible) {}
    private static final class Atlas {
        final int[] skyline=new int[ATLAS];
        final List<Section> parts=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        void put(String m,float x,float y,float z,int w,int h,int d){
            int du=2*(w+d),dv=h+d,u=-1,v=ATLAS;
            for(int q=1;q+du<ATLAS;q++){
                int t=1;
                for(int k=q;k<=q+du;k++)t=Math.max(t,skyline[k]);
                if(t<v){u=q;v=t;}
            }
            if(u<0||v+dv>=ATLAS)throw new IllegalStateException("Rabbit UV exceeded");
            for(int k=u;k<=u+du;k++)skyline[k]=v+dv+1;
            boxes.add(new Box(m,u,v,x,y,z,w,h,d));
        }
        void half(String m,int s,float x,float y,float z,int w,int h,int d){put(m,s>0?x:-x-w,y,z,w,h,d);}
        void finish(String n,String p,float x,float y,float z,int s,String group){
            parts.add(new Section(n,p,x,y,z,s,group,List.copyOf(boxes)));boxes.clear();
        }
    }
    private static List<Section> build(){
        var a=new Atlas();
        a.put("fur",-4.05f,-4.70f,-5.75f,8,9,9);
        a.put("neck",-3.72f,-3.35f,-6.32f,7,8,4);
        a.put("belly",-3.53f,1.25f,-4.40f,7,4,6);
        a.put("pack",-3.52f,-5.63f,-5.01f,7,2,7);
        a.put("powder",-3.18f,-6.36f,-2.70f,5,2,5);
        a.put("powder",.51f,-6.61f,-1.23f,3,2,4);
        a.put("pack",-4.58f,-4.7f,-3.49f,3,3,4);
        a.put("pack",2.49f,-4.52f,-3.63f,2,3,5);
        a.put("powder",-3.80f,-5.52f,-1.57f,3,2,4);
        a.put("snow_edge",3.18f,-3.14f,-1.18f,2,2,3);
        a.finish("torso","",0,-10.68f,0,0,"torso");

        a.put("fur",-5.02f,-4.45f,-2.56f,10,9,9);
        a.put("fur",-4.56f,-5.16f,-.60f,9,9,7);
        a.put("rump",-4.11f,-4.08f,5.48f,8,8,3);
        a.put("rump",-3.49f,-3.25f,7.69f,7,6,2);
        a.put("pack",-5.65f,-4.4f,-1.22f,3,4,6);
        a.put("pack",2.69f,-4.28f,-1.51f,3,4,7);
        a.put("pack",-4.94f,-5.87f,-1.80f,10,3,8);
        a.put("powder",-3.96f,-6.54f,-.89f,5,3,7);
        a.put("powder",.18f,-6.81f,.89f,4,3,5);
        a.put("powder",-2.82f,-7.24f,.90f,5,2,4);
        a.put("powder",-3.71f,-6.94f,2.31f,3,2,4);
        a.put("pack",-3.53f,-5.10f,5.22f,7,3,4);
        a.put("snow_edge",-5.12f,-2.55f,2.85f,2,3,4);
        a.put("snow_edge",3.93f,-2.70f,3.10f,2,3,4);
        a.put("powder",-5.76f,-3.43f,-.18f,2,2,3);
        a.put("powder",3.79f,-4.92f,4.07f,2,2,3);
        a.finish("haunch","torso",0,.05f,.96f,0,"rump");

        a.put("fur",-3.67f,-3.51f,-3.32f,7,7,6);
        a.put("forehead",-3.13f,-4.02f,-2.60f,6,3,5);
        a.put("cheek",-4.11f,-.65f,-3.15f,4,4,4);
        a.put("cheek",.25f,-.49f,-3.20f,4,4,4);
        a.put("muzzle",-2.65f,-.68f,-5.09f,5,3,3);
        a.put("muzzle",-1.94f,-.26f,-5.53f,4,2,2);
        a.put("nose",-.75f,-.39f,-5.85f,2,1,1);
        a.put("pack",-3.07f,-4.79f,-1.98f,6,2,4);
        a.put("powder",-2.71f,-5.21f,-.77f,5,2,3);
        a.put("snow_edge",-3.84f,-3.37f,-2.98f,2,2,3);
        a.put("snow_edge",1.96f,-3.85f,-2.42f,2,2,3);
        for(int s:new int[]{-1,1}){
            a.half("eye_bed",s,2.56f,-2.39f,-3.67f,1,3,3);
            a.half("eye",s,3.48f,-1.88f,-3.24f,1,2,2);
        }
        a.finish("head","torso",0,-2.64f,-4.90f,0,"head");

        for(int s:new int[]{-1,1}){
            String k=s<0?"_n":"_p";
            a.put("ear_shell",-1.04f,-5.28f,-.86f,2,6,2);
            a.put("ear_shell",-1.51f,-10.03f,-.86f,3,5,2);
            a.put("ear_shell",-1.05f,-12.05f,-.79f,2,3,2);
            a.put("ear_shell",-.54f,-12.91f,-.64f,1,2,2);
            a.put("ear_inner",-1.05f,-9.91f,-1.12f,2,7,1);
            a.put("ear_inner",-.51f,-11.04f,-1.04f,1,2,1);
            a.put("powder",s>0?.89f:-1.82f,-3.72f,-.32f,1,3,2);
            a.finish("ear"+k,"head",s*1.95f,-3.18f,.64f,s,"ear");

            a.half("limb",s,-1.05f,-.54f,-1.24f,2,5,3);
            a.half("powder",s,-.88f,-.74f,-1.36f,2,2,2);
            a.finish("front_shoulder"+k,"torso",s*3.27f,1.89f,-3.90f,s,"front");
            a.half("limb",s,-.81f,-.18f,-.93f,2,3,2);
            a.half("paw",s,-.95f,1.50f,-2.19f,2,3,3);
            a.half("toe",s,-.78f,1.91f,-2.84f,2,2,2);
            a.finish("front_paw"+k,"front_shoulder"+k,.024f*s,4.04f,.12f,s,"front_paw");

            a.half("limb",s,-1.18f,-2.19f,-2.66f,4,6,5);
            a.half("powder",s,-.49f,-2.81f,-1.97f,3,3,4);
            a.half("pack",s,1.27f,-1.28f,-1.58f,2,3,4);
            a.finish("rear_thigh"+k,"haunch",s*3.65f,1.90f,4.04f,s,"rear");
            a.half("limb",s,-.88f,-.42f,-.79f,2,4,2);
            a.half("paw",s,-1.00f,2.02f,-4.62f,3,2,6);
            a.half("toe",s,-.79f,2.20f,-5.85f,2,2,3);
            a.finish("rear_paw"+k,"rear_thigh"+k,.55f*s,3.85f,.57f,s,"rear_paw");
        }
        a.put("tail",-1.60f,-1.25f,-.08f,3,3,4);
        a.put("powder",-1.07f,-2.02f,.75f,2,2,3);
        a.put("pack",-.93f,-.99f,2.68f,2,2,2);
        a.finish("tail","haunch",0,.53f,8.08f,0,"tail");
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();

    private static float smooth(float v){
        if(!Float.isFinite(v))return 0;
        float t=Math.clamp(v,0f,1f);return t*t*(3f-2f*t);
    }
    private static float mix(float a,float b,float t){return a+(b-a)*t;}

    /** Pure visual hop and fright tuck; no locomotion, trigger, camouflage or effects. */
    public static Pose pose(Section s,float age,float hop,float curl) {
        float c=smooth(curl), h=smooth(hop)*(1-c);
        float q=Float.isFinite(age)?(age%HOP_CYCLE)/HOP_CYCLE:0;
        if(q<0)q+=1f;
        float arc=(float)Math.sin(Math.PI*q);
        float wave=(float)Math.sin((q-.16f)*2*Math.PI);
        float fore=(float)Math.sin((q-.20f)*2*Math.PI);
        float x=s.x(),y=s.y(),z=s.z(),pitch=0,yaw=0,roll=0;
        switch(s.kind()){
            case "torso" -> { y+=2.34f*c-.65f*(float)Math.sin(Math.PI*c)-4.33f*arc*h; pitch=(.14f*wave-.07f)*h; }
            case "rump" -> { z-=2.10f*c; y+=.23f*c; pitch=-.18f*c+.11f*wave*h; }
            case "head" -> { z+=2.12f*c; y+=3.37f*c; pitch=.80f*c-.13f*wave*h; }
            case "ear" -> {
                pitch=mix(-.06f-(s.side()<0?.08f:0),-2.08f,c)-(.14f+.34f*arc)*h;
                yaw=s.side()*mix(.11f,-.11f,c);
                roll=s.side()*mix(.14f,.18f,c);
                y+=.36f*c; z+=.38f*c;
            }
            case "front" -> { x-=s.side()*.51f*c;y-=.66f*c;z+=.18f*c;pitch=-.13f-.67f*fore*h+.88f*c;roll=s.side()*.095f*c; }
            case "front_paw" -> { pitch=.06f+.38f*arc*h-1.38f*c; }
            case "rear" -> { x-=s.side()*.62f*c;y-=.38f*c;z-=.44f*c;pitch=.24f+.75f*wave*h+.88f*c; }
            case "rear_paw" -> { pitch=-.22f+.24f*fore*h-1.91f*c; }
            case "tail" -> { z-=1.07f*c; y-=.12f*c; pitch=.34f*c-.16f*arc*h; }
        }
        return new Pose(x,y,z,pitch,yaw,roll,true);
    }
}
