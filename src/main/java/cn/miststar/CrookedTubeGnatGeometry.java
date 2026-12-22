package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Candidate insect art rig: an actual hollow curled mouth and two pairs of transparent small wings. */
public final class CrookedTubeGnatGeometry {
    private CrookedTubeGnatGeometry(){}
    public static final String ID="crooked_tube_gnat";
    public static final int ATLAS=128;
    // Head to last tergite, without the curled tube. Keep the lip hollow at field scale.
    public static final float SCALE=16*.133f/18.37f;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d){}
    public record Section(String id,String parent,int side,String tag,boolean membrane, Pose neutral,List<Box> boxes){}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll){}
    public record P(double x,double y,double z){}
    public static final List<P> TUBE_ARC=List.of(
        new P(0,-1.1,-4.87),new P(0,-1.03,-6.27),new P(0,-.28,-7.07),
        new P(0,1.38,-7.66),new P(0,3.02,-7.38),new P(.06,3.92,-6.28),
        new P(.42,3.53,-5.04),new P(1.40,2.75,-4.13),new P(3.18,2.34,-4.16),new P(5.02,2.14,-4.34)
    );
    private static final class Atlas {
        final int[] height=new int[ATLAS];
        final List<Box> staging=new ArrayList<>();
        final List<Section> result=new ArrayList<>();
        void add(String tag,float x,float y,float z,int w,int h,int d){
            int W=2*(w+d),H=h+d,u=-1,v=ATLAS;
            for(int i=1;i+W<ATLAS;i++){
                int y0=1;for(int j=i;j<=i+W;j++)y0=Math.max(y0,height[j]);
                if(y0<v){u=i;v=y0;}
            }
            if(u<0||v+H>=ATLAS)throw new IllegalStateException("gnat atlas overflow");
            for(int i=u;i<=u+W;i++)height[i]=v+H+1;
            staging.add(new Box(tag,u,v,x,y,z,w,h,d));
        }
        void part(String n,String par,int s,String tag,boolean film,Pose p){
            result.add(new Section(n,par,s,tag,film,p,List.copyOf(staging)));staging.clear();
        }
    }
    private static Pose at(double x,double y,double z){
        return new Pose((float)x,(float)y,(float)z,0,0,0);
    }
    private static Pose tubePose(P a,P b){
        double dx=b.x-a.x,dy=b.y-a.y,dz=b.z-a.z;
        double length=Math.sqrt(dx*dx+dy*dy+dz*dz);
        return new Pose((float)a.x,(float)a.y,(float)a.z,(float)-Math.asin(dy/length),(float)Math.atan2(dx,dz),0);
    }
    private static void tube(Atlas a,int i){
        P p=TUBE_ARC.get(i),q=TUBE_ARC.get(i+1);
        if(i==8){
            // Organic octagonal flare: a cross-shaped air opening, no surface spanning its centre.
            for(float k:new float[]{-2.5f,1.5f}){
                a.add("bell_lip",k,-1.5f,.78f,1,3,1);
                a.add("bell_lip",-1.5f,k,.78f,3,1,1);
            }
            for(float x:new float[]{-1.82f,.82f})for(float y:new float[]{-1.82f,.82f})
                a.add("bell_lip",x,y,.78f,1,1,1);
            a.add("tube_wall",-2f,-2f,-.52f,1,4,2);
            a.add("tube_wall",1f,-2f,-.52f,1,4,2);
            a.add("tube_wall",-1f,-2f,-.52f,2,1,2);
            a.add("tube_wall",-1f,1f,-.52f,2,1,2);
        } else {
            int radius=i==7?4:3;
            float low=-radius*.5f,high=radius*.5f-1,inside=low+1;
            a.add("tube_wall",low,low,-.52f,1,radius,3);
            a.add("tube_wall",high,low,-.52f,1,radius,3);
            a.add("tube_wall",inside,low,-.52f,radius-2,1,3);
            a.add("tube_wall",inside,high,-.52f,radius-2,1,3);
        }
        a.part("tube_"+i,"body",0,"tube",false,tubePose(p,q));
    }
    private static List<Section> build(){
        var a=new Atlas();
        a.add("chitin",-1.85f,-2.45f,-3.52f,4,3,6);
        a.add("chitin",-1.34f,-2.80f,-3.01f,3,1,5);
        a.add("abdomen",-1.54f,-2.12f,1.98f,3,3,4);
        a.add("abdomen",-1.23f,-1.94f,5.65f,2,2,3);
        // Stagger the narrowing plates. Sample the same chitin patch without shifting
        // the following atlas entries for the eyes, translucent wings and tube.
        var plate=a.staging.getLast();
        a.staging.add(new Box("abdomen",plate.u,plate.v,-.90f,-1.72f,8.05f,2,2,3));
        a.add("abdomen",-.58f,-1.42f,10.65f,1,1,2);
        a.add("head",-1.52f,-2.48f,-5.72f,3,3,3);
        a.add("eye",-1.73f,-1.93f,-5.49f,1,1,2);
        a.add("eye",1.04f,-1.90f,-5.44f,1,1,2);
        a.part("body","",0,"body",false,at(0,0,0));
        for(int s:new int[]{-1,1}){
            String side=s<0?"left":"right";
            for(int j=0;j<3;j++){
                float z=-2.31f+j*1.83f;
                a.add("small_leg",s<0?-2.8f:1.51f,-.32f,z,2,1,1);
                a.add("small_leg",s<0?-3.03f:2.19f,.12f,z+.24f,1,2,1);
                a.add("small_leg",s<0?-3.37f:2.41f,1.54f,z+.29f,1,1,2);
            }
            a.part(side+"_legs","body",s,"leg",false,at(0,0,0));
            for(int k=0;k<2;k++){
                int length=k==0?9:7;int depth=k==0?5:4;
                a.add(k==0?"forewing_film":"hindwing_film",s<0?-length+.25f:-.25f,0,-depth*.5f,length,0,depth);
                a.part(side+(k==0?"_forewing":"_hindwing"),"body",s,k==0?"fore":"hind",true,at(s*(k==0?1.20:1.07),k==0?-1.72:-1.53,k==0?-1.63:1.94));
            }
        }
        for(int i=0;i<TUBE_ARC.size()-1;i++)tube(a,i);
        return List.copyOf(a.result);
    }
    public static final List<Section> SECTIONS=build();
    /** phase and bank are display inputs; no position, sound, force or biological behavior changes. */
    public static Pose pose(Section s,float phase,float bank){
        var b=s.neutral;float v=(float)Math.sin(Math.TAU*phase+(s.tag.equals("hind")?.56:0));
        if(s.tag.equals("body"))return new Pose(0,.37f,-1.39f,-.075f,0,Math.max(-.40f,Math.min(.40f,bank)));
        if(s.membrane){
            float a=s.tag.equals("fore")?.39f:.29f;
            float y=s.side*(s.tag.equals("fore")?.17f:-.21f);
            return new Pose(b.x,b.y,b.z,.022f*v,y,s.side*(.048f+a*v));
        }
        return b;
    }
}
