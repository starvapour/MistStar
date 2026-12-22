package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Art-only long-bodied hot-spring swimmer. -Z forward in model basis; local -Y up. */
public final class SpringDrakeGeometry {
    private SpringDrakeGeometry(){}
    public static final String ID="spring_drake";
    public static final int ATLAS=256;
    public static final float SCALE=.051f,CYCLE=30f;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d){}
    public record Segment(String id,String parent,float x,float y,float z,int phase,List<Box> boxes){}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible){}
    private static final class Atlas {
        final int[] skyline=new int[ATLAS];
        final List<Box> boxes=new ArrayList<>();
        final List<Segment> parts=new ArrayList<>();
        void cube(String m,float x,float y,float z,int w,int h,int d){
            int du=2*(w+d),dv=h+d,u=-1,v=ATLAS;
            for(int i=1;i+du<ATLAS;i++){
                int t=1;
                for(int k=i;k<=i+du;k++)t=Math.max(t,skyline[k]);
                if(t<v){u=i;v=t;}
            }
            if(u<0||v+dv>=ATLAS)throw new IllegalStateException("texture atlas overflow");
            for(int k=u;k<=u+du;k++)skyline[k]=v+dv+1;
            boxes.add(new Box(m,u,v,x,y,z,w,h,d));
        }
    }
    private static void body(Atlas a,String id,String parent,float x,float y,float z,int phase,int z0,
                             float[] width,float[] height,boolean eyed){
        boolean[][][] shape=new boolean[16][14][width.length];
        for(int l=0;l<width.length;l++){
            double sway=.10*Math.sin((phase*1.4+l*.24));
            double Y=.16*Math.cos(phase*.76+l*.40);
            for(int q=0;q<16;q++)for(int k=0;k<14;k++){
                double u=(q-8+.5-sway)/width[l],v=(k-7+.5-Y)/height[l];
                if(u*u+v*v<1.0)shape[q][k][l]=true;
            }
        }
        for(int j=0;j<width.length;j++)for(int y0=0;y0<14;y0++)for(int x0=0;x0<16;x0++){
            if(!shape[x0][y0][j])continue;
            int w=1,h=1,d=1;
            while(x0+w<16&&shape[x0+w][y0][j])w++;
            A:while(y0+h<14){
                for(int q=0;q<w;q++)if(!shape[x0+q][y0+h][j])break A;
                h++;
            }
            B:while(j+d<width.length){
                for(int q=0;q<w;q++)for(int k=0;k<h;k++)if(!shape[x0+q][y0+k][j+d])break B;
                d++;
            }
            for(int q=0;q<w;q++)for(int k=0;k<h;k++)for(int t=0;t<d;t++)shape[x0+q][y0+k][j+t]=false;
            // Microscopic phase offsets remove coincident side planes where neighboring meshes overlap.
            for(int i=0;i<d;i+=7)a.cube("skin",x0-8+.014f*phase,y0-7+.009f*phase,j+z0+i,w,h,Math.min(d-i,7));
        }
        if(eyed)for(int s:new int[]{-1,1}){
            a.cube("eye_fold",s>0?2.99f:-3.99f,-1.82f,-5.14f,1,2,2);
            a.cube("eye",s>0?3.29f:-4.29f,-1.46f,-5.14f,1,1,2);
        }
        a.parts.add(new Segment(id,parent,x,y,z,phase,List.copyOf(a.boxes)));
        a.boxes.clear();
    }
    private static List<Segment> build(){
        Atlas a=new Atlas();
        body(a,"middle","",0,-.57f,0,0,-5,
            new float[]{4.74f,4.91f,5.19f,5.34f,5.40f,5.49f,5.56f,5.56f,5.51f,5.41f,5.27f,5.19f},
            new float[]{3.85f,4.03f,4.11f,4.20f,4.29f,4.44f,4.43f,4.41f,4.32f,4.21f,4.15f,4.10f},false);
        body(a,"fore","middle",-.11f,-.16f,-6.4f,-1,-8,
            new float[]{4.24f,4.23f,4.36f,4.48f,4.61f,4.70f,4.75f,4.83f,4.92f,4.95f},
            new float[]{3.56f,3.59f,3.66f,3.72f,3.81f,3.89f,3.94f,4.07f,4.11f,4.12f},false);
        body(a,"neck","fore",.05f,-.09f,-7.6f,-2,-8,
            new float[]{3.51f,3.61f,3.67f,3.73f,3.84f,3.94f,4.12f,4.25f,4.32f,4.38f},
            new float[]{3.04f,3.12f,3.16f,3.23f,3.35f,3.50f,3.59f,3.64f,3.69f,3.71f},false);
        body(a,"head","neck",.03f,.02f,-6.9f,-3,-9,
            new float[]{1.94f,2.95f,3.41f,3.68f,3.81f,3.89f,3.98f,3.92f,3.75f,3.62f,3.54f},
            new float[]{1.50f,2.21f,2.60f,2.85f,3.02f,3.33f,3.38f,3.34f,3.16f,3.07f,3.02f},true);
        body(a,"hind","middle",.06f,.14f,5.8f,1,-1,
            new float[]{5.22f,5.13f,5.10f,4.99f,4.89f,4.81f,4.71f,4.61f,4.54f,4.44f,4.35f},
            new float[]{4.11f,4.10f,4.05f,3.95f,3.87f,3.79f,3.69f,3.59f,3.48f,3.43f,3.37f},false);
        body(a,"taper","hind",.02f,.12f,9.0f,2,-2,
            new float[]{4.56f,4.46f,4.31f,4.23f,4.12f,4.02f,3.91f,3.77f,3.64f,3.47f,3.29f,3.15f},
            new float[]{3.48f,3.41f,3.34f,3.27f,3.16f,3.06f,2.98f,2.91f,2.82f,2.75f,2.70f,2.64f},false);
        body(a,"tail_base","taper",-.02f,.11f,8.9f,3,-2,
            new float[]{3.47f,3.30f,3.14f,3.01f,2.89f,2.76f,2.67f,2.61f,2.53f,2.42f,2.34f,2.25f},
            new float[]{2.77f,2.72f,2.63f,2.56f,2.48f,2.45f,2.42f,2.37f,2.33f,2.30f,2.24f,2.22f},false);
        body(a,"tail_mid","tail_base",.04f,.09f,8.8f,4,-1,
            new float[]{2.34f,2.27f,2.19f,2.12f,2.07f,1.98f,1.89f,1.83f,1.78f,1.70f,1.63f},
            new float[]{2.25f,2.19f,2.15f,2.11f,2.08f,2.08f,2.03f,1.98f,1.94f,1.87f,1.79f},false);
        body(a,"tail_tip","tail_mid",0,.08f,8.9f,5,-2,
            new float[]{1.80f,1.69f,1.58f,1.49f,1.34f,1.24f,1.13f,.96f,.82f},
            new float[]{1.97f,1.90f,1.81f,1.71f,1.64f,1.51f,1.40f,1.11f,.86f},false);
        return List.copyOf(a.parts);
    }
    public static final List<Segment> SEGMENTS=build();
    /** No AI and no world translation; curved connected sections make gentle body waves. */
    public static Pose pose(Segment s,float age,float swim){
        double t=Float.isFinite(age)?(age%CYCLE)*2*Math.PI/CYCLE:0;
        float f=Float.isFinite(swim)?Math.clamp(swim,0f,1f):0;
        double ph=s.phase();
        double a=t-.83*ph;
        float x=s.x(),y=s.y(),z=s.z();
        float amplitude=(float)(ph<0?.108+.012*ph:.111+.019*ph);
        float yaw=(float)(.053*Math.sin(1.39*ph)+amplitude*f*Math.sin(a));
        float pitch=(float)(.025*f*Math.cos(a)+(ph==-3?-.055:0));
        float roll=(float)(.028*f*Math.sin(a+.52));
        if(s.parent().isEmpty()){y+=.26f*f*(float)Math.sin(t);pitch*=.68f; yaw*=.61f;}
        return new Pose(x,y,z,pitch,yaw,roll,true);
    }
}
