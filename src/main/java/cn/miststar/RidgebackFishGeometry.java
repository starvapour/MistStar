package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Art-only slender gray fish, pointed jaw and broad dorsal fan with integral bony rays. */
public final class RidgebackFishGeometry {
    private RidgebackFishGeometry(){}
    public static final int ATLAS=256;
    public static final String ID="ridgeback_fish";
    public static final float SCALE=.034f,SWIM_CYCLE=10.8f,LEAP_CYCLE=14.5f;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d){}
    public record Section(String id,String parent,float x,float y,float z,int side,String kind,List<Box> boxes){}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,float sx,float sy,float sz,boolean visible){}
    public record Ray(float z0,float y1,float z1){}
    public static final List<Ray> RAYS=List.of(
        new Ray(-2.72f,-8.10f,-2.65f),new Ray(-1.28f,-12.73f,-.78f),new Ray(.39f,-14.73f,2.80f),
        new Ray(2.61f,-13.89f,5.94f),new Ray(5.06f,-11.95f,9.35f),new Ray(7.77f,-9.67f,12.87f),
        new Ray(10.4f,-6.28f,15.02f)
    );
    private static final class Atlas {
        final int[] skyline=new int[ATLAS];
        final List<Section> parts=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        void add(String m,float x,float y,float z,int w,int h,int d){
            int du=2*(w+d),dv=h+d,u=-1,v=ATLAS;
            for(int q=1;q+du<ATLAS;q++){
                int t=1;for(int b=q;b<=q+du;b++)t=Math.max(t,skyline[b]);
                if(t<v){u=q;v=t;}
            }
            if(u<0||v+dv>=ATLAS)throw new IllegalStateException("Atlas overflow");
            for(int b=u;b<=u+du;b++)skyline[b]=v+dv+1;
            boxes.add(new Box(m,u,v,x,y,z,w,h,d));
        }
        void finish(String name,String par,float x,float y,float z,int s,String kind){
            parts.add(new Section(name,par,x,y,z,s,kind,List.copyOf(boxes)));boxes.clear();
        }
        void side(String m,int s,float x,float y,float z,int w,int h,int d){add(m,s>0?x:-x-w,y,z,w,h,d);}
    }
    private static void volume(Atlas a,String mat,int z0,float[] rx,float[] ry){
        boolean[][][] v=new boolean[12][14][rx.length];
        for(int i=0;i<rx.length;i++)for(int x=0;x<12;x++)for(int y=0;y<14;y++){
            double X=(x-6+.5)/rx[i],Y=(y-7+.5+.13*Math.sin(i*.32))/ry[i];
            v[x][y][i]=X*X+Y*Y<1;
        }
        for(int i=0;i<rx.length;i++)for(int y=0;y<14;y++)for(int x=0;x<12;x++){
            if(!v[x][y][i])continue;
            int w=1,h=1,d=1;
            while(x+w<12&&v[x+w][y][i])w++;
            A:while(y+h<14){
                for(int q=0;q<w;q++)if(!v[x+q][y+h][i])break A;
                h++;
            }
            B:while(i+d<rx.length){
                for(int q=0;q<w;q++)for(int j=0;j<h;j++)if(!v[x+q][y+j][i+d])break B;
                d++;
            }
            for(int q=0;q<w;q++)for(int j=0;j<h;j++)for(int k=0;k<d;k++)v[x+q][y+j][i+k]=false;
            for(int j=0;j<d;j+=7)a.add(mat,x-6,y-7,z0+i+j,w,h,Math.min(d-j,7));
        }
    }
    private static List<Section> build(){
        var a=new Atlas();
        volume(a,"body",-8,
          new float[]{3.10f,3.30f,3.58f,3.88f,4.10f,4.36f,4.51f,4.63f,4.71f,4.65f,4.57f,4.48f,4.40f,4.19f,4.03f,3.92f,3.79f,3.73f},
          new float[]{3.28f,3.52f,3.90f,4.21f,4.43f,4.57f,4.68f,4.72f,4.71f,4.67f,4.58f,4.41f,4.25f,4.15f,4.03f,3.94f,3.82f,3.75f});
        a.finish("body","",0,-3.41f,0,0,"body");
        volume(a,"head",-10,
          new float[]{.91f,1.33f,1.66f,1.92f,2.27f,2.60f,2.94f,3.23f,3.39f,3.56f,3.62f,3.65f},
          new float[]{.88f,1.26f,1.59f,1.91f,2.18f,2.44f,2.80f,3.09f,3.30f,3.45f,3.52f,3.60f});
        for(int s:new int[]{-1,1}){
            a.side("eye_bed",s,1.84f,-1.78f,-5.44f,1,2,3);
            a.side("eye",s,2.26f,-1.22f,-4.92f,1,1,2);
            a.side("jawline",s,1.14f,.74f,-7.23f,1,1,3);
        }
        a.finish("head","body",.018f,.02f,-7.15f,0,"head");
        volume(a,"peduncle",-2,
          new float[]{3.95f,3.78f,3.66f,3.43f,3.17f,2.96f,2.76f,2.55f,2.31f,2.12f,1.93f,1.71f},
          new float[]{3.85f,3.65f,3.53f,3.35f,3.17f,2.90f,2.65f,2.52f,2.23f,2.05f,1.90f,1.74f});
        a.finish("rear","body",-.025f,.11f,8.38f,0,"rear");
        a.add("peduncle",-1.51f,-1.40f,-1.60f,3,3,4);
        a.add("tail_plane",0,-6.18f,-.35f,0,13,10);
        a.finish("tail","rear",.018f,.04f,7.82f,0,"tail");
        for(int s:new int[]{-1,1}){
            a.side("pectoral_base",s,-.55f,-.32f,-1.14f,3,1,3);
            a.side("pectoral_fan",s,-.05f,.29f,-.89f,7,0,8);
            a.finish("pectoral"+(s<0?"_n":"_p"),"body",s*3.52f,1.07f,-4.90f,s,"pectoral");
        }
        a.add("fan_base",-.72f,-.43f,-3.70f,1,2,16);
        a.add("dorsal_plane",.029f,-13.80f,-4.0f,0,15,20);
        a.finish("dorsal","body",0,-3.67f,-3.54f,0,"dorsal");
        for(int i=0;i<RAYS.size();i++){
            var r=RAYS.get(i);
            a.add("bone",-.46f,-7.84f,-.44f,1,8,1);
            a.add("bone_tip",-.42f,-9.0f,-.40f,1,2,1);
            a.finish("ray"+i,"dorsal",0,0,r.z0(),i,"ray");
        }
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();
    private static double phase(float time,float period){
        if(!Float.isFinite(time))return 0;
        double x=(time%period)/period;
        if(x<0)x+=1;
        return x;
    }
    private static float safe(float q){return Float.isFinite(q)?Math.clamp(q,0f,1f):0;}
    /** Pose inputs do not perform world swimming or jumping, attack, particles, or interactions. */
    public static Pose pose(Section s,float age,float water,float leap){
        float w=safe(water),l=safe(leap);
        double p=phase(age,SWIM_CYCLE)*Math.PI*2;
        double k=phase(age,LEAP_CYCLE);
        float arc=(float)Math.sin(Math.PI*k);
        float twist=(float)Math.sin(Math.PI*2*k)*arc;
        float x=s.x(),y=s.y(),z=s.z(),pitch=0,yaw=0,roll=0,sx=1,sy=1,sz=1;
        switch(s.kind()){
            case "body" -> {
                y-=l*4.37f*arc;
                yaw=(float)Math.sin(p)*.052f*w;
                pitch=(float)(-.20f*Math.cos(Math.PI*k)*arc)*l;
                roll=l*.71f*twist;
            }
            case "head" -> yaw=-.081f*w*(float)Math.sin(p+.47);
            case "rear" -> {yaw=.245f*w*(float)Math.sin(p-.81)+.21f*l*twist;roll=.14f*l*twist;}
            case "tail" -> yaw=.338f*w*(float)Math.sin(p-1.38)+.26f*l*twist;
            case "pectoral" -> {pitch=.10f*w*(float)Math.cos(p);roll=s.side()*(.37f+.11f*w*(float)Math.sin(p)+.16f*l*arc);}
            case "dorsal" -> {roll=.087f*w*(float)Math.sin(p-.79)+.11f*l*twist;pitch=.039f*l*arc;}
            case "ray" -> {
                Ray r=RAYS.get(s.side());
                float dz=r.z1()-r.z0();
                pitch=(float)Math.atan2(-dz,-r.y1());
                sy=(float)Math.hypot(dz,r.y1())/9f;
                sx=.65f;sz=.72f;
            }
        }
        return new Pose(x,y,z,pitch,yaw,roll,sx,sy,sz,true);
    }
}
