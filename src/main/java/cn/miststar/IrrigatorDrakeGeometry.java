package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Visual-only cliff drake with broad membranous wings, slender web-claws and a throat pouch. */
public final class IrrigatorDrakeGeometry {
    private IrrigatorDrakeGeometry(){}
    public static final int ATLAS=256;
    public static final String ID="irrigator_drake";
    public static final float SCALE=.212f,CYCLE=7.8f;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d){}
    public record Section(String id,String parent,float x,float y,float z,int side,String kind,List<Box> boxes){}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,float sx,float sy,float sz,boolean visible){}
    private static final class Builder {
        final int[] skyline=new int[ATLAS];
        final List<Section> tree=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        void add(String m,float x,float y,float z,int w,int h,int d){
            int du=2*(w+d),dv=h+d,u=-1,v=ATLAS;
            for(int q=1;q+du<ATLAS;q++){
                int t=1;for(int b=q;b<=q+du;b++)t=Math.max(t,skyline[b]);
                if(t<v){u=q;v=t;}
            }
            if(u<0||v+dv>=ATLAS)throw new IllegalStateException("atlas overflow");
            for(int b=u;b<=u+du;b++)skyline[b]=v+dv+1;
            boxes.add(new Box(m,u,v,x,y,z,w,h,d));
        }
        void half(String m,int s,float x,float y,float z,int w,int h,int d){add(m,s>0?x:-w-x,y,z,w,h,d);}
        void end(String id,String p,float x,float y,float z,int s,String kind){
            tree.add(new Section(id,p,x,y,z,s,kind,List.copyOf(boxes)));boxes.clear();
        }
    }
    private static List<Section> build(){
        var a=new Builder();
        a.add("hide",-4.96f,-3.56f,-6.84f,10,7,13);
        a.add("hide",-4.06f,-4.26f,-6.49f,8,4,11);
        a.add("hide",-3.20f,-4.65f,-5.35f,6,2,9);
        a.add("breast",-4.72f,-1.28f,-8.20f,9,6,7);
        a.add("breast",-3.89f,1.65f,-6.25f,8,3,9);
        a.add("belly",-2.98f,3.39f,-3.27f,6,2,8);
        a.add("hide",-3.72f,-2.64f,4.58f,7,5,5);
        a.add("neck",-3.10f,-3.33f,-8.07f,6,5,3);
        a.end("torso","",0,-12.46f,0,0,"torso");

        a.add("head",-3.1f,-2.91f,-4.91f,6,5,6);
        a.add("head",-2.52f,-3.40f,-4.32f,5,3,5);
        a.add("neck",-2.66f,-1.13f,-1.11f,5,5,3);
        a.add("beak",-2.31f,-1.70f,-8.08f,5,3,5);
        a.add("beak",-1.82f,-1.44f,-11.48f,4,2,5);
        a.add("beak",-1.29f,-1.15f,-14.24f,3,2,4);
        a.add("beak_tip",-.85f,-.75f,-15.74f,2,1,3);
        a.add("beakline",-1.19f,.48f,-11.98f,3,1,7);
        a.add("beakline",-1.60f,.56f,-6.16f,3,1,3);
        for(int s:new int[]{-1,1}){
            a.half("eyebrow",s,2.64f,-2.28f,-4.31f,1,2,3);
            a.half("eye",s,2.93f,-1.68f,-3.95f,1,1,2);
        }
        a.end("head","torso",0,-3.08f,-6.76f,0,"head");

        // A continuous real pouch hangs under the beak. It is never visible as a separate prop.
        a.add("pouch_lip",-2.39f,-.26f,-5.92f,5,1,9);
        a.add("pouch_lip",-1.48f,-.21f,-7.31f,3,1,4);
        a.add("pouch",-2.97f,.44f,-4.60f,6,3,6);
        a.add("pouch",-1.88f,.51f,-6.43f,4,2,4);
        a.add("pouch",-2.38f,.58f,.48f,5,2,3);
        a.add("pouch",-2.38f,2.20f,-3.87f,5,2,6);
        a.add("pouch_shadow",-1.85f,3.87f,-2.89f,4,2,5);
        a.add("pouch",-.96f,5.36f,-1.89f,2,1,3);
        a.end("pouch","head",0,.92f,-7.00f,0,"pouch");

        for(int s:new int[]{-1,1}){
            String p=s<0?"_n":"_p";
            a.half("shoulder",s,-1.01f,-1.16f,-2.63f,7,3,5);
            a.half("spar",s,3.44f,-.95f,-2.13f,6,2,3);
            a.half("spar",s,7.67f,-.73f,-1.26f,7,2,3);
            a.half("joint",s,12.34f,-.73f,-1.02f,3,2,3);
            a.half("membrane_inner",s,.02f,.56f,-1.92f,16,0,17);
            a.end("arm"+p,"torso",s*4.27f,-2.51f,-3.27f,s,"arm");
            a.half("joint",s,-.64f,-.76f,-1.53f,3,2,3);
            a.half("spar",s,1.14f,-.56f,-1.49f,6,1,2);
            a.half("spar",s,6.10f,-.44f,-.93f,6,1,2);
            a.half("finger",s,11.19f,-.34f,-.25f,5,1,1);
            a.half("finger",s,15.05f,-.26f,.54f,2,1,1);
            a.half("membrane_outer",s,-.15f,.40f,-1.16f,17,0,14);
            a.end("tip"+p,"arm"+p,s*13.75f,-.06f,.16f,s,"hand");

            a.add("thigh",-1.03f,-.59f,-.89f,2,4,2);
            a.add("leg",-.52f,1.98f,-.46f,1,3,1);
            a.end("leg"+p,"torso",s*2.84f,4.85f,.93f,s,"leg");
            a.add("leg",-.47f,-.10f,-.44f,1,4,1);
            a.add("sole",-.99f,2.60f,-1.45f,2,1,2);
            a.add("foot_web",-2.04f,3.21f,-4.19f,4,0,4);
            a.half("toe",s,-2.02f,3.01f,-3.63f,1,1,3);
            a.half("toe",s,1.04f,3.02f,-3.57f,1,1,3);
            a.add("toe",-.50f,3.02f,-4.3f,1,1,4);
            a.half("claw",s,-1.93f,3.10f,-4.35f,1,1,1);
            a.half("claw",s,1.02f,3.07f,-4.31f,1,1,1);
            a.add("claw",-.40f,3.12f,-5.00f,1,1,1);
            a.end("foot"+p,"leg"+p,s*.07f,3.52f,.02f,s,"foot");
        }
        a.add("hide",-2.70f,-1.21f,-2.53f,5,3,5);
        a.add("tail",-1.96f,-1.06f,1.19f,4,2,5);
        a.add("tail",-1.24f,-.68f,5.01f,3,2,4);
        a.add("tailtip",-.70f,-.39f,8.63f,2,1,3);
        a.end("tail","torso",0,-.92f,8.17f,0,"tail");
        return List.copyOf(a.tree);
    }
    public static final List<Section> SECTIONS=build();
    private static float soft(float z){return Float.isFinite(z)?Math.clamp(z,0f,1f):0;}
    private static float mix(float a,float b,float t){return a+(b-a)*t;}
    /** Purely visual. Fill makes a pouch volume, not stored water, a splash, or any real effect. */
    public static Pose pose(Section s,float age,float flight,float inflate){
        float f=soft(flight),v=soft(inflate);
        f=f*f*(3-2*f);v=v*v*(3-2*v);
        double angle=Float.isFinite(age)?age%CYCLE*(2*Math.PI/CYCLE):0;
        float wave=(float)Math.sin(angle),lead=(float)Math.cos(angle+.11);
        float x=s.x(),y=s.y(),z=s.z(),pitch=0,yaw=0,roll=0,sx=1,sy=1,sz=1;
        int side=s.side();
        switch(s.kind()){
            case "torso" -> {y-=.03f+f*(6.54f+.30f*lead);pitch=f*(-.095f+.09f*wave);}
            case "head" -> {pitch=mix(.117f,-.074f,f);}
            case "pouch" -> {sx=mix(.81f,1.08f,v);sy=mix(.218f,1.16f,v);sz=mix(.94f,1.06f,v);}
            case "arm" -> {
                yaw=side*mix(-1.17f,-.14f+.082f*lead,f);
                pitch=mix(-.17f,-.06f+.153f*lead,f);
                roll=side*mix(.33f,.06f+.62f*wave,f);
            }
            case "hand" -> {
                yaw=side*mix(-.99f,-.24f-.106f*wave,f);
                pitch=mix(.09f,.121f*lead,f);
                roll=side*mix(-.09f,.26f*(float)Math.sin(angle-.55),f);
            }
            case "leg" -> pitch=.82f*f;
            case "foot" -> pitch=-.31f*f;
            case "tail" -> {pitch=-.055f+.23f*f*wave;yaw=.13f*f*(float)Math.sin(angle);}
        }
        return new Pose(x,y,z,pitch,yaw,roll,sx,sy,sz,true);
    }
}
