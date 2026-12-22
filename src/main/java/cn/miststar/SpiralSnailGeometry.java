package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Spiral-bored shell; travel axis -Z, bore axis X, model Y down, local substrate Y=0. All offsets in model pixels, angles in radians.
 * Shape, colour, pose amplitudes and dimensions are artistic interpretations. */
public final class SpiralSnailGeometry {
    private SpiralSnailGeometry() {}
    public static final int ATLAS=256;
    public static final String ID="spiral_snail";
    public static final float SCALE=1.1f;
    public static final int CYCLE=36;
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
    private static final int LIM=18;
    private static boolean filled(int layer,double y,double z){
        double h=(y+.3)*1.035, k=z*.965;
        double r=Math.hypot(h,k);
        double a=Math.atan2(h,k);
        double theta=(a+2*Math.PI+.28)%(2*Math.PI);
        double lip=.31*Math.sin(3*a+.48)+.28*Math.cos(a-.31);
        double outer=(layer==0?16.25:layer==1?15.18:14.43)+lip;
        double bore=(layer==0?5.47:layer==1?5.85:6.08)+.27*Math.sin(a+.37);
        if(r>=outer||r<=bore)return false;
        if(layer!=2)return true;
        // Deliberate missing voxels give the side groove a real floor below the flanks.
        double groove=5.42+1.316*theta;
        double gap=1.035+.11*Math.sin(theta);
        return Math.abs(r-groove)>gap;
    }
    private static void shell(Builder a,int layer,String material,float x,int axial){
        int n=2*LIM;
        boolean[][] vox=new boolean[n][n];
        for(int y=0;y<n;y++)for(int z=0;z<n;z++)vox[y][z]=filled(layer,y-LIM+.5,z-LIM+.5);
        int bestArea;
        do{
            int by=0,bz=0,bh=0,bd=0;
            bestArea=0;
            for(int y=0;y<n;y++)for(int z=0;z<n;z++)if(vox[y][z]){
                int w=n-z;
                for(int k=y;k<n && vox[k][z];k++){
                    int hh=k-y+1,ww=0;
                    for(;ww<w&&vox[k][z+ww];ww++){}
                    w=Math.min(w,ww);
                    if(hh*w>bestArea){bestArea=hh*w;by=y;bz=z;bh=hh;bd=w;}
                }
            }
            if(bestArea>0){
                a.box(material,x,by-LIM,bz-LIM,axial,bh,bd);
                for(int y=0;y<bh;y++)for(int z=0;z<bd;z++)vox[by+y][bz+z]=false;
            }
        }while(bestArea>0);
    }
    private static List<Section> build(){
        var a=new Builder();
        shell(a,0,"rim_core",-5,10);
        // Low plain carrier silhouette, not eyes, legs, a hub, or an inferred mouth.
        a.box("carrier",-3.52f,12.05f,-7.8f,7,4,17);
        a.box("carrier",-4.03f,13.1f,-5.5f,8,3,12);
        a.box("carrier",-2.65f,14.0f,-10.5f,5,2,5);
        a.finish("body","",0,-16.12f,0,0);
        for(int s:new int[]{-1,1}){
            String tag=s<0?"n":"p";
            shell(a,1,"shoulder",s<0?-7.86f:4.86f,3);
            a.finish("bevel_"+tag,"body",0,0,0,s);
            shell(a,2,"flank",s<0?-10.60f:7.60f,3);
            a.finish("flank_"+tag,"bevel_"+tag,0,0,0,s);
        }
        a.box("hinge",-2.25f,-.96f,-3.9f,5,3,8);
        a.box("hinge",-3.25f,-.63f,1.8f,7,3,6);
        a.box("plate_side",-4.30f,-.30f,5.09f,9,2,12);
        a.box("plate_side",-5.85f,-.94f,7.52f,12,3,13);
        a.box("plate_face",-5.15f,-1.47f,9.38f,10,2,12);
        a.box("plate_side",-4.62f,-.44f,18.5f,9,2,8);
        a.box("plate_face",-3.39f,-.64f,22.06f,7,2,5);
        a.box("plate_edge",-2.77f,-.28f,25.52f,6,1,3);
        // Dome groups have blunt profiles, not independent eggs or spikes.
        for(int s:new int[]{-1,1}){
            a.pair(s,"knob",2.37f,-2.16f,11.6f,2,2,3);
            a.pair(s,"knob",1.77f,-2.21f,17.03f,3,2,3);
            a.pair(s,"knob",.93f,-1.27f,22.27f,2,1,3);
        }
        a.box("knob",-1.01f,-2.26f,9.66f,2,1,3);
        a.finish("brood_plate","body",0,13.0f,8.78f,0);
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();
    private static float unit(float v){return Float.isFinite(v)?Math.min(1,Math.max(0,v)):0;}
    private static float smooth(float x){return x*x*(3-2*x);}
    /** Visual-only transition. The wheel-like body never rotates. Flanks pulse slightly along the bore axis. */
    public static Pose pose(Section s,float age,float lift,float vibration){
        float f=Float.isFinite(age)?(float)(age*2*Math.PI/CYCLE):0;
        float l=smooth(unit(lift)), v=unit(vibration), cycle=(float)Math.sin(f), fast=(float)Math.sin(4*f);
        float x=s.x,y=s.y,z=s.z,p=0, yaw=0,roll=0;
        switch(s.id){
            case "body"->{y-=l*(6.35f+.32f*cycle);z-=l*(2.25f+.13f*cycle);}
            case "flank_n","flank_p"->x+=s.side*(.154f*fast*v*(.35f+.65f*l));
            case "brood_plate"->p=-l*(.051f+.034f*cycle);
            default->{}
        }
        return new Pose(x,y,z,p,yaw,roll,true);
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
}
