package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Spherical, wingless and footless, with a dorsal mouth and two continuous curved bodily appendages. */
public final class PaleHoverOrbGeometry {
    private PaleHoverOrbGeometry() {}
    public static final String ID="pale_hover_orb";
    public static final int ATLAS=256,CYCLE=103;
    public static final float SCALE=.79f;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d,float ix,float iy,float iz) {}
    public record Section(String id,String parent,float x,float y,float z,float pitch,float roll,int index,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible) {}
    private static final class Build {
        final List<Section> sections=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        final int[] sky=new int[ATLAS];
        void b(String mat,float x,float y,float z,int w,int h,int d,float ix,float iy,float iz){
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
        void box(String mat,float x,float y,float z,int w,int h,int d){b(mat,x,y,z,w,h,d,0,0,0);}
        void add(String id,String parent,float x,float y,float z,float p,float r,int i){
            sections.add(new Section(id,parent,x,y,z,p,r,i,List.copyOf(boxes)));
            boxes.clear();
        }
    }
    /** Shell built in contiguous cross sections, leaving a shallow dorsal recess in its upper crown. */
    private static void sphere(Build a){
        for(int y=-9;y<=8;y++){
            double py=y+.50;
            double radius=Math.sqrt(Math.max(0,9.42*9.42-py*py));
            int r=(int)Math.round(radius*.955);
            int step=y<=-6?1:2;
            for(int z=-r;z<r;z+=step){
                int d=Math.min(step,r-z);
                double pz=(z+.5*d)*1.035;
                int rx=Math.max(1,(int)Math.round(Math.sqrt(Math.max(0,radius*radius-pz*pz))*
                    (1.02+.026*Math.sin(.44*z-.66*y))));
                float shifted=.24f*(float)Math.sin(.44f*z+.62f*y);
                if(y<=-7&&z>=-2&&z<2){
                    int slit=(z==-1||z==0)?3:(z==-2?2:1);
                    if(y==-7)slit=Math.max(1,slit-1);
                    slit=Math.min(slit,rx);
                    if(rx>slit){
                        a.box("crown",shifted-rx,y,z,rx-slit,1,d);
                        a.box("crown",shifted+slit,y,z,rx-slit,1,d);
                    }
                }else a.box(y<-4?"crown":y>3?"underskin":"shell",shifted-rx,y,z,2*rx,1,d);
            }
        }
        // The darker living recess points up. No teeth, no interface, no moving jaws.
        a.b("recess",-2.20f,-6.91f,-1.67f,5,1,3,.24f,.03f,.22f);
        a.b("fold",-3.08f,-9.47f,-1.54f,1,2,2,.17f,.12f,.12f);
        a.b("fold",2.17f,-9.37f,-1.25f,1,2,2,.15f,.09f,.11f);
        a.b("fold",-2.58f,-9.4f,-2.13f,2,2,1,.12f,.13f,.11f);
        a.b("fold",.31f,-9.23f,-2.47f,2,2,1,.08f,.12f,.18f);
        a.b("fold",-1.14f,-9.25f,-2.62f,2,2,1,.08f,.10f,.10f);
        a.b("fold",-2.31f,-9.06f,1.46f,3,2,1,.11f,.12f,.09f);
        a.b("fold",.12f,-8.94f,1.13f,3,2,1,.15f,.14f,.11f);
        for(int side:new int[]{-1,1}){
            a.b("anchor",(side>0?5.19f:-9.19f),-4.91f,-5.89f,4,4,4,.15f,.15f,.13f);
            a.b("anchor",(side>0?6.43f:-9.43f),-4.65f,-4.88f,3,3,3,.19f,.17f,.1f);
        }
    }
    private static final float[] HX={6.62f,8.95f,11.15f,12.59f,12.75f,11.72f,10.08f};
    private static final float[] HY={-3.33f,-4.19f,-5.96f,-8.10f,-9.98f,-11.15f,-11.28f};
    private static final float[] HZ={-4.58f,-5.05f,-5.91f,-7.05f,-8.10f,-8.86f,-8.93f};
    private static void curved(Build a,int side){
        for(int i=0;i<HX.length-1;i++){
            float x=side*HX[i],y=HY[i],z=HZ[i];
            double dx=side*HX[i+1]-x,dy=HY[i+1]-y,dz=HZ[i+1]-z;
            double len=Math.sqrt(dx*dx+dy*dy+dz*dz);
            int W=i<2?3:2,D=i<2?3:2,H=(int)Math.ceil(len+.48);
            float t=(float)(H-len-.48)*.5f, q=i==0?.20f:i==1?.37f:i==2?.13f:i==3?.29f:i==4?.36f:.48f;
            a.b(i<2?"hookRoot":i==5?"hookEnd":"hookCurve",-.5f*W,-.24f-t,-.5f*D,W,H,D,q,t,q+.04f);
            if(i==5){
                // End is rounded and remains attached to the living curved shape.
                a.b("hookEnd",-1f,(float)len-.52f,-1f,2,1,2,.59f,.10f,.62f);
            }
            double pitch=Math.atan2(dz,Math.hypot(dx,dy)),roll=Math.atan2(-dx,dy);
            a.add("hook"+(side<0?"L":"R")+i,"orb",x,y,z,(float)pitch,(float)roll,side*(i+1));
        }
    }
    private static List<Section> build(){
        var a=new Build();
        sphere(a);
        a.add("orb","",0,0,0,0,0,0);
        curved(a,-1);curved(a,1);
        return List.copyOf(a.sections);
    }
    public static final List<Section> SECTIONS=build();
    public static final float PREVIEW_FLOOR=11.75f;
    /** Rest in place: horizontal coordinates are zero and the paired anatomy remains fixed to the sphere. */
    public static Pose pose(Section s,float age){
        double t=(Float.isFinite(age)?age%CYCLE:0)*2*Math.PI/CYCLE;
        if(s.index==0)return new Pose(0,(float)(-.82*Math.sin(t)),0,(float)(.049*Math.sin(t+.27)),
                     (float)(.080*Math.sin(t-.63)),(float)(.032*Math.sin(t+.52)),true);
        return new Pose(s.x,s.y,s.z,s.pitch,0,s.roll,true);
    }
}
