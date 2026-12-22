package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Small ground-running woodland rodent, model forward -Z, +Y down and substrate Y=0. All offsets in model pixels, angles in radians.
 * Shape, colour, pose amplitudes and dimensions are artistic interpretations. */
public final class ForestMouseGeometry {
    private ForestMouseGeometry() {}
    public static final int ATLAS=256;
    public static final String ID="forest_mouse";
    public static final float SCALE=.29f;
    public static final int CYCLE=18;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d) {}
    public record Section(String id,String parent,float x,float y,float z,int side,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible) {}
    private static final class Builder {
        final List<Section> parts=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        final int[] sky=new int[ATLAS];
        void box(String material,float x,float y,float z,int w,int h,int d) {
            int du=2*(w+d),dv=h+d,u=-1,v=ATLAS;
            for(int q=1;q+du<ATLAS;q++){
                int t=1;
                for(int j=q;j<=q+du;j++) t=Math.max(t,sky[j]);
                if(t<v){u=q;v=t;}
            }
            if(u<0||v+dv>=ATLAS) throw new IllegalStateException("Atlas overflow");
            for(int k=u;k<=u+du;k++) sky[k]=v+dv+1;
            boxes.add(new Box(material,u,v,x,y,z,w,h,d));
        }
        void finish(String id,String parent,float x,float y,float z,int i){
            parts.add(new Section(id,parent,x,y,z,i,List.copyOf(boxes)));
            boxes.clear();
        }
        void pair(int side,String m,float inner,float y,float z,int w,int h,int d){
            box(m,side<0?-inner-w:inner,y,z,w,h,d);
        }
    }
    private static List<Section> build(){
        var a=new Builder();
        a.box("pelt",-4.65f,-3.0f,-4.9f,9,6,12);
        a.box("pelt",-3.96f,-3.9f,-5.5f,8,3,13);
        a.box("pelt",-3.35f,-4.68f,-4.1f,7,3,11);
        a.box("pelt",-2.4f,-5.08f,-2.25f,5,2,7);
        a.box("haunch",-4.18f,-2.44f,3.42f,8,6,6);
        a.box("haunch",-3.37f,-1.93f,7.50f,7,5,3);
        a.box("haunch",-2.55f,-.86f,9.38f,5,3,2);
        a.box("belly",-3.79f,2.01f,-4.9f,8,3,12);
        a.box("belly",-2.8f,3.42f,-3.7f,6,2,10);
        a.box("shoulder",-3.5f,-3.02f,-7.62f,7,7,6);
        a.box("throat",-2.69f,.58f,-7.95f,5,4,6);
        a.finish("body","",0,-9.8f,0,0);
        a.box("pelt",-3.31f,-2.88f,-4.84f,7,6,8);
        a.box("pelt",-2.56f,-3.61f,-3.64f,5,2,5);
        a.box("cheek",-3.23f,-1.1f,-5.3f,6,4,6);
        a.box("muzzle",-2.46f,-1.17f,-6.53f,5,3,3);
        a.box("muzzle",-1.46f,-.58f,-8.27f,3,2,3);
        a.box("throat",-1.69f,.89f,-7.25f,3,2,6);
        a.box("nose",-.95f,-.38f,-8.78f,2,1,1);
        for(int s:new int[]{-1,1}){
            a.pair(s,"eye_rim",2.92f,-1.96f,-4.7f,1,2,3);
            a.pair(s,"eye",3.46f,-1.45f,-4.38f,1,1,2);
            a.pair(s,"muzzle",2.00f,-.16f,-6.07f,1,2,3);
        }
        a.finish("head","body",0,-1.43f,-6.45f,0);
        for(int s:new int[]{-1,1}){
            String side=s<0?"n":"p";
            // Low round ear silhouette with velvet front and dark rim.
            a.box("ear_edge",-1.77f,-3.37f,-.77f,4,4,2);
            a.box("ear_edge",-2.14f,-2.70f,-.54f,4,3,2);
            a.box("ear_edge",-1.25f,-3.84f,-.59f,3,3,2);
            a.box("ear_inner",-1.14f,-2.98f,-1.15f,3,3,1);
            a.box("ear_inner",-.70f,-3.39f,-1.12f,2,3,1);
            a.finish("ear_"+side,"head",s*2.48f,-2.10f,.89f,s);
            for(int q=0;q<2;q++){
                boolean front=q==0;
                String id="leg_"+(front?"front_":"rear_")+side;
                float x=s*(front?2.41f:2.87f),z=front?-4.98f:5.37f;
                a.pair(s,front?"upper":"haunch",-1.02f,-1.43f,-1.38f,front?2:3,4,front?3:4);
                a.box("pelt",-.73f,.69f,-.73f,2,3,front?2:3);
                a.finish(id,"body",x,2.38f,z,s);
                a.box("paw",-.77f,-.75f,-.57f,2,3,2);
                a.box("paw",-.78f,1.25f,front?-1.75f:-2.32f,2,2,3);
                a.box("toe",-.66f,1.67f,front?-2.29f:-2.81f,2,1,2);
                a.finish(id+"_paw",id,s*.11f,3.02f,front?.24f:.96f,s);
            }
        }
        // Ground-following tapered tail, not a fox brush or a rabbit bob.
        for(int q=0;q<5;q++){
            if(q<2) a.box("tail",-.94f,-.9f,-.92f,2,2,5);
            else a.box("tail",-.44f,-.52f,-.67f,1,1,q==4?4:5);
            a.finish("tail_"+q,q==0?"body":"tail_"+(q-1),q==0?0:(q%2==0?.18f:.04f),
                q==0?1.44f:0,q==0?9.4f:q<3?3.90f:4.02f,0);
        }
        a.box("fruit_skin",-1.8f,-.52f,-2.83f,4,3,4);
        a.box("fruit_skin",-1.22f,-1.26f,-2.36f,3,4,3);
        a.box("fruit_skin",-2.1f,.22f,-2.39f,4,2,3);
        a.box("fruit_crown",-.66f,-1.72f,-2.02f,2,1,2);
        a.box("fruit_stem",.02f,-1.93f,-1.62f,1,1,1);
        a.finish("fruit","head",.23f,.92f,-8.22f,0);
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();
    private static float unit(float v){return Float.isFinite(v)?Math.min(1,Math.max(0,v)):0;}
    private static float sin(float f){return (float)Math.sin(f);}
    private static float cos(float f){return (float)Math.cos(f);}
    /** Gait and mouth prop only. fruit toggle is visual and defaults to false in the client adapter. */
    public static Pose pose(Section s,float age,float walk,float sprint,boolean carry){
        float run=unit(sprint),g=Math.max(unit(walk),run),b=g*g;
        float t=Float.isFinite(age)?(float)(age*2*Math.PI/CYCLE):0;
        float x=s.x,y=s.y,z=s.z,p=0, yaw=0,roll=0;
        boolean visible=true;
        switch(s.id){
            case "body"->{p=.04f*b-.057f*run*cos(2*t);roll=.045f*g*sin(t);z-=run*.35f;}
            case "head"->{p=-.11f*run+.05f*g*cos(2*t);yaw=.077f*(1-g)*sin(t*.5f);
                z-=run*.64f;y+=run*.31f;}
            case "ear_n","ear_p"->{p=.03f+.19f*run+.085f*g*cos(t+s.side*.3f);
                yaw=s.side*(.11f+.055f*g*sin(t));roll=s.side*(.17f+.051f*cos(t*.5f));}
            case "fruit"->{p=.11f;y+=.075f*g*cos(2*t);visible=carry;}
            default->{
                if(s.id.startsWith("tail_")){
                    int j=s.id.charAt(5)-'0';
                    p=j==0?-.20f+run*.15f+.05f*g*sin(t): .032f+.018f*j+.035f*g*sin(t-j*.7f);
                    yaw=(j<2?.14f:-.13f)+(.04f+.073f*g)*sin(.5f*t-j*.72f);
                }else if(s.id.startsWith("leg_")){
                    boolean front=s.id.startsWith("leg_front_");
                    boolean paw=s.id.endsWith("_paw");
                    float f=t+(s.side<0?0:(float)Math.PI)+(front?0:((float)Math.PI-.97f*run));
                    if(paw){p=.16f+(front?.06f:-.13f)+g*(.36f*Math.max(0,sin(f))-.21f*cos(f));}
                    else {p=(front?.13f:-.26f)+g*(.44f+.21f*run)*cos(f);
                          y-=g*(.76f+.13f*run)*Math.max(0,sin(f));
                          roll=s.side*(.045f+.034f*g*cos(f));}
                }else throw new IllegalArgumentException(s.id);
            }
        }
        return new Pose(x,y,z,p,yaw,roll,visible);
    }
    public static double[] matrix(Pose p){
        double c=Math.cos(p.pitch),a=Math.sin(p.pitch),d=Math.cos(p.yaw),b=Math.sin(p.yaw),f=Math.cos(p.roll),g=Math.sin(p.roll);
        return new double[]{f*d,f*b*a-g*c,f*b*c+g*a,p.x, g*d,g*b*a+f*c,g*b*c-f*a,p.y, -b,d*a,d*c,p.z};
    }
    public static double[] combine(double[] a,double[] b){
        double[] n=new double[12];
        for(int i=0;i<3;i++)for(int j=0;j<4;j++){
            int h=i*4;n[h+j]=a[h]*b[j]+a[h+1]*b[4+j]+a[h+2]*b[8+j]+(j==3?a[h+3]:0);
        }
        return n;
    }
    /** Pure visual foot-contact offset, independent of the accessory and world collision. */
    public static float groundOffset(float age,float walk,float sprint){
        var maps=new java.util.HashMap<String,double[]>();
        maps.put("",new double[]{1,0,0,0,0,1,0,0,0,0,1,0});
        double bottom=Double.NEGATIVE_INFINITY;
        for(var s:SECTIONS){
            if(s.id.equals("fruit"))continue;
            var m=combine(maps.get(s.parent),matrix(pose(s,age,walk,sprint,false)));
            maps.put(s.id,m);
            if(!s.id.endsWith("_paw"))continue;
            for(var b:s.boxes())bottom=Math.max(bottom,m[7]+m[4]*(b.x+(m[4]>0?b.w:0))+m[5]*(b.y+(m[5]>0?b.h:0))+m[6]*(b.z+(m[6]>0?b.d:0)));
        }
        return (float)-bottom;
    }
}
