package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Stocky quadrupedal drake with per-row separate plate and interleaved feathers. Forward is -Z, local Y down. All offsets in model pixels, angles in radians.
 * Shape, colour, pose amplitudes and dimensions are artistic interpretations. */
public final class IridescentArmoredDrakeGeometry {
    private IridescentArmoredDrakeGeometry() {}
    public static final int ATLAS=256;
    public static final String ID="iridescent_armored_drake";
    public static final float SCALE=1.64f;
    public static final int CYCLE=58;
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
    public static final int PLATE_ROWS=7;
    private static final float[] ARCH={-7.40f,-8.30f,-8.65f,-8.03f,-7.37f,-6.64f,-5.74f};
    private static final float[] LOC={-12.3f,-7.5f,-2.7f,2.1f,6.9f,11.7f,16.5f};
    private static List<Section> build(){
        var a=new Builder();
        a.box("flank",-7.49f,-5.8f,-13.8f,15,12,29);
        a.box("shoulder",-7.48f,-6.31f,-13.9f,15,13,10);
        a.box("belly",-5.92f,3.94f,-13.21f,12,5,27);
        a.box("rump",-6.86f,-4.98f,11.13f,14,12,10);
        a.box("flank",-5.73f,-4.35f,17.66f,12,10,6);
        a.box("dorsum",-6.65f,-7.01f,-11.06f,13,4,25);
        a.box("dorsum",-5.94f,-5.94f,9.85f,12,3,10);
        a.box("belly",-5.20f,5.39f,7.31f,10,3,13);
        a.finish("body","",0,0,0,0);
        a.box("neck",-4.24f,-2.55f,-6.18f,8,7,10);
        a.box("neck",-3.49f,-3.10f,-9.01f,7,7,6);
        a.box("throat",-3.14f,1.74f,-7.28f,6,4,10);
        a.finish("neck","body",0,-.84f,-11.18f,0);
        a.box("head",-4.06f,-2.84f,-4.62f,8,6,8);
        a.box("head",-3.50f,-3.28f,-3.83f,7,5,7);
        a.box("muzzle",-3.14f,-1.45f,-7.79f,6,4,5);
        a.box("muzzle",-2.45f,-.72f,-9.06f,5,3,2);
        a.box("jaw",-3.21f,.96f,-7.12f,6,2,7);
        a.box("throat",-2.67f,1.77f,-5.82f,5,2,7);
        for(int s:new int[]{-1,1}){
            a.pair(s,"socket",3.11f,-2.03f,-5.16f,1,2,3);
            a.pair(s,"eye",3.73f,-1.69f,-4.87f,1,1,2);
            a.pair(s,"tiny_plate",.25f,-3.99f,-5.03f,2,2,2);
            a.pair(s,"tiny_plate",1.99f,-4.35f,-2.81f,2,2,2);
            a.pair(s,"tiny_plate",.27f,-4.55f,-2.47f,2,2,2);
            a.pair(s,"tiny_plate",.83f,-3.81f,.13f,2,2,2);
        }
        a.box("tiny_plate",-.85f,-4.56f,-.94f,2,2,2);
        a.finish("head","neck",0,-.13f,-7.58f,0);
        for(int i=0;i<PLATE_ROWS;i++){
            // A dorsal row is a discrete visual part, not a color stripe on a continuous box.
            int w=i==0?7:i>=5?6:8;
            float mid=.18f*((i*7)%5-2);
            a.box("plate",mid-w*.5f,-2.17f,-2.0f,w,4,4);
            a.box("plate_high",mid-(w-2)*.5f,-2.76f,-1.71f,w-2,2,3);
            a.box("plate_edge",mid-(w-1)*.5f,-.44f,-1.97f,w-1,2,4);
            for(int s:new int[]{-1,1}){
                float inner=w*.5f+.08f;
                int W=i>=5?3:4;
                a.pair(s,"plate",inner,-1.55f,-1.91f,W,4,4);
                a.pair(s,"plate_high",inner+.17f,-2.02f,-1.62f,W-1,2,3);
                a.pair(s,"plate_edge",inner+.51f,.27f,-1.62f,W,2,3);
                a.pair(s,"side_plate",inner+W-.55f,1.30f,-1.23f,2,2,3);
            }
            a.finish("plate_row_"+i,"body",0,ARCH[i],LOC[i],0);
            if(i<PLATE_ROWS-1){
                a.box("plume_root",-2.35f,-.28f,-.12f,5,2,1);
                for(int s:new int[]{-1,1})for(int k=0;k<3;k++){
                    float x=2.84f+2.11f*k,h=(k==1?-.65f:-.12f)+.3f*(i%2);
                    a.pair(s,"feather_root",x,h,-.17f,2,2,1);
                    a.pair(s,"feather",x-.05f,h-1.19f,-.23f,2,2+(k%2),1);
                    a.pair(s,"feather_tip",x+.35f,h-1.90f-(k%2)*.19f,-.14f,1,2,1);
                }
                for(int s:new int[]{-1,1}){
                    float wing=8.04f+(i<4?.42f:-.21f);
                    a.pair(s,"feather_root",wing,.27f,-.12f,2,2,1);
                    a.pair(s,"feather",wing+.96f,-.71f,-.15f,2,2,1);
                    a.pair(s,"feather_tip",wing+2.35f,-1.31f-(i%2)*.31f,-.12f,1,2,1);
                }
                a.finish("seam_"+i,"body",0,(ARCH[i]+ARCH[i+1])*.5f+1.43f,LOC[i]+1.99f,0);
            }
        }
        for(int s:new int[]{-1,1})for(boolean fore:new boolean[]{true,false}){
            String id=(fore?"fore_":"hind_")+(s<0?"n":"p");
            a.pair(s,"leg",-.6f,-1.92f,-3.94f,fore?6:7,7,8);
            a.pair(s,"leg",.21f,3.25f,-3.38f,5,6,7);
            a.pair(s,"knee",-.19f,2.41f,-3.61f,6,4,7);
            a.finish(id,"body",s*(fore?6.21f:5.81f),4.92f,fore?-9.04f:12.07f,s);
            a.pair(s,"paw",-1.39f,-1.70f,-3.0f,5,6,6);
            a.pair(s,"paw",-1.61f,2.55f,-4.85f,6,3,7);
            a.pair(s,"toe",-1.48f,3.08f,-5.75f,6,2,3);
            a.pair(s,"claw",-.84f,3.29f,-6.87f,1,2,2);
            a.pair(s,"claw",.92f,3.24f,-6.65f,1,2,2);
            a.pair(s,"claw",2.72f,3.21f,-6.36f,1,2,2);
            a.finish(id+"_paw",id,s*1.51f,6.32f,.28f,s);
        }
        a.box("flank",-3.76f,-2.62f,-2.93f,8,6,10);
        a.box("dorsum",-2.85f,-3.29f,-1.75f,6,4,7);
        a.box("flank",-2.85f,-2.05f,5.15f,6,5,7);
        a.box("flank",-2.03f,-1.45f,10.51f,4,4,6);
        a.finish("tail_root","body",0,-.73f,20.75f,0);
        a.box("tail",-1.53f,-1.39f,-1.45f,3,3,7);
        a.box("tail",-1.07f,-.86f,4.41f,2,2,5);
        a.finish("tail_end","tail_root",0,.18f,15.22f,0);
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();
    private static float unit(float a){return Float.isFinite(a)?Math.max(0,Math.min(1,a)):0;}
    private static float sin(float a){return (float)Math.sin(a);}
    private static float cos(float a){return (float)Math.cos(a);}
    /** Slow four-foot demonstration only, not attacking, travel, a carrying mechanic or a recording. */
    public static Pose pose(Section s,float age,float stride,float graze){
        float a=unit(stride),t=Float.isFinite(age)?(float)(age*2*Math.PI/CYCLE):0;
        float x=s.x,y=s.y,z=s.z,p=0,j=0,r=0,k=s.side;
        switch(s.id){
           case "body"->{}
           case "neck"->{z-=3.25f*graze;y+=1.1f*graze;p=.115f+.054f*a*cos(t-.33f)+.94f*graze;j=.052f*a*sin(t*.5f);}
           case "head"->{p=-.115f-.028f*a*cos(t)+.27f*graze;}
           case "tail_root"->{j=.095f+.188f*a*sin(t-.77f);p=.08f;}
           case "tail_end"->{j=.074f+.233f*a*sin(t-1.01f);p=.05f;}
           default->{
              if(s.id.startsWith("plate_row_")){}
              else if(s.id.startsWith("seam_")){
                int i=s.id.charAt(s.id.length()-1)-'0';
                p=.041f*a*sin(t+.62f*i);r=.041f*a*sin(t+.48f*i);
              }else{
                boolean fore=s.id.startsWith("fore_"),paw=s.id.endsWith("_paw");
                float f=t+(k<0?0:(float)Math.PI)+(fore?0:(float)Math.PI+.24f);
                float step=cos(f),lift=Math.max(0,sin(f));
                // Cancel leg pitch at the ankle and keep all three claws level during stance.
                float bend=a*(fore?.29f:.26f)*step;
                if(paw) p=-bend;
                else {p=bend; y+=6.32f*(1-cos(p))+.28f*sin(p)-1.24f*a*lift;}
              }
           }
        }
        return new Pose(x,y,z,p,j,r,true);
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
    public static float groundOffset(float age,float stride){
        var maps=new java.util.HashMap<String,double[]>();
        maps.put("",new double[]{1,0,0,0,0,1,0,0,0,0,1,0});
        double bottom=Double.NEGATIVE_INFINITY;
        for(var s:SECTIONS){
            double[] m=combine(maps.get(s.parent),matrix(pose(s,age,stride,0)));
            maps.put(s.id,m);
            if(!s.id.endsWith("_paw"))continue;
            for(var b:s.boxes())bottom=Math.max(bottom,m[7]+m[4]*(b.x+(m[4]>0?b.w:0))+m[5]*(b.y+(m[5]>0?b.h:0))+m[6]*(b.z+(m[6]>0?b.d:0)));
        }
        return (float)-bottom;
    }
}
