package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Low terrestrial quadruped; ground plane at Y=0; forward is -Z; local Y points down. All offsets in model pixels, angles in radians.
 * Shape, colour, pose amplitudes and dimensions are artistic interpretations. */
public final class EmberRollerGeometry {
    private EmberRollerGeometry() {}
    public static final int ATLAS=256;
    public static final String ID="ember_roller";
    public static final float SCALE=.34f;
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
    private static void scute(Builder a,float x,float y,float z,int w,int d){
        a.box("lip",x-w*.5f,y,z,w,2,d);
        a.box("flint",x-(w-1)*.5f,y-1.24f,z+.5f,w-1,2,d-1);
        a.box("rib",x-(w-3)*.5f,y-2.2f,z+1.2f,w-3,2,d-2);
    }
    private static void mantle(Builder a,int rows,int first,float y,float outer){
        for(int j=0;j<rows;j++){
            int z=first+j*5;
            scute(a,0,y+.1f*(j%2),z,6,5);
            for(int s:new int[]{-1,1})scute(a,s*outer,y+1.65f,z-.45f,5,5);
        }
    }
    private static List<Section> build(){
        var a=new Builder();
        a.box("skin",-8,-4.4f,-5.65f,16,10,12);
        a.box("back",-7,-6.85f,-5.43f,14,5,11);
        a.box("belly",-6.6f,3.35f,-5,13,4,11);
        mantle(a,2,-4,-7.8f,5.7f);
        a.finish("body","",0,-12,0,0);
        a.box("skin",-7.6f,-4.2f,-7.1f,15,9,10);
        a.box("back",-6.71f,-5.41f,-7.13f,13,4,10);
        a.box("belly",-6.05f,2.71f,-5.9f,12,4,9);
        mantle(a,1,-6,-6.25f,5.2f);
        a.finish("fore","body",0,0,-6,0);
        a.box("skin",-7.85f,-4.28f,-2.6f,15,9,11);
        a.box("back",-6.95f,-5.53f,-2.71f,13,4,9);
        a.box("belly",-5.5f,3.11f,-1.9f,11,3,9);
        mantle(a,2,0,-6.31f,4.9f);
        a.finish("aft","body",0,0,5,0);
        a.box("skull",-4.5f,-4.9f,-7.7f,9,8,10);
        a.box("snout",-3.65f,-2.53f,-10.8f,7,5,6);
        a.box("jaw",-3.35f,1.58f,-9.95f,7,3,8);
        a.box("nose",-2.45f,-1.18f,-11.04f,5,2,2);
        a.box("crown",-3.5f,-5.75f,-6.8f,7,3,7);
        for(int s:new int[]{-1,1}){
            a.pair(s,"cheek",3.64f,-2.75f,-7.9f,2,5,8);
            a.pair(s,"eye",4.83f,-2.08f,-8.2f,1,3,3);
            a.pair(s,"crown",3.77f,-3.55f,-7.25f,2,2,4);
        }
        a.finish("head","fore",0,-1,-5.5f,0);
        for(int s:new int[]{-1,1})for(int q=0;q<2;q++){
            a.box("thigh",-2.75f,-2.5f,-3.4f,6,6,7);
            a.box("ankle",-1.85f,2.12f,-2.37f,4,5,5);
            a.box("paw",-2.7f,5.6f,-3.8f,5,2,6);
            for(int j=-1;j<=1;j++)a.box("claw",j*1.55f-.46f,6.62f,-5.25f+.55f*Math.abs(j),1,1,3);
            a.finish((q==0?"fore_":"aft_")+(s<0?"n":"p"),q==0?"fore":"aft",s*(q==0?6.25f:6.6f),4.4f,q==0?-2:5,s);
        }
        a.box("tail",-3.33f,-2.66f,-2.8f,7,6,7);
        a.box("tail",-2.8f,-2.5f,3.25f,6,5,5);
        scute(a,0,-3.5f,.4f,5,5);
        a.finish("tail","aft",0,1,6,0);
        // An actual recess opened toward +Z. Plug sits five pixels behind the lip.
        a.box("cup",-3.5f,-3.5f,-1.8f,7,7,3);
        a.box("well",-2.35f,-2.34f,1.14f,5,5,1);
        a.box("flint",-2.5f,-4.31f,.6f,5,2,5);
        a.box("cup",-3.49f,-3.51f,.85f,7,1,6);
        a.box("cup",-3.49f,2.48f,.85f,7,1,6);
        a.box("cup",-3.5f,-2.59f,.87f,1,6,6);
        a.box("cup",2.5f,-2.59f,.87f,1,6,6);
        a.finish("cup","tail",0,0,7,0);
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();
    private static float clamp(float f){return Math.max(0,Math.min(1,f));}
    /** Visual articulation only, not a rolling attack or collision model. */
    public static Pose pose(Section s,float age,float curl){
        float q=clamp(curl),t=(float)(age*2*Math.PI/CYCLE);
        float x=s.x,y=s.y,z=s.z,p=0,r=0;
        switch(s.id){
            case "body" -> {p=.055f*q*(float)Math.sin(t);r=.12f*q*(float)Math.sin(t);}
            case "fore" -> {p=1.07f*q;z+=.93f*q;}
            case "aft" -> {p=-.86f*q;z-=.65f*q;}
            case "head" -> {p=.86f*q;y+=1.67f*q;z+=1.8f*q;}
            case "tail" -> {p=-1.29f*q;z-=1.22f*q;}
            case "cup" -> {p=-.37f*q;z-=.82f*q;}
            default -> {
                y-=5.18f*q;
                x-=s.side*2.05f*q;
                if(s.id.startsWith("fore_")){z+=2.5f*q;p=-1.13f*q;}
                else {z-=1.85f*q;p=.86f*q;}
            }
        }
        return new Pose(x,y,z,p,0,r,true);
    }
    /** Floors the lowest actual cuboid corner at y=0 for each visual pose. */
    public static float groundOffset(float age,float curl){
        var parent=new java.util.HashMap<String,double[]>();
        parent.put("",new double[]{0,0,0, 1,0,0, 0,1,0, 0,0,1});
        double bottom=Double.NEGATIVE_INFINITY;
        for(var s:SECTIONS){
            Pose p=pose(s,age,curl);
            double cx=Math.cos(p.pitch),sx=Math.sin(p.pitch),cz=Math.cos(p.roll),sz=Math.sin(p.roll);
            double[] r={cz,-sz*cx,sz*sx, sz,cz*cx,-cz*sx, 0,sx,cx};
            var m=parent.get(s.parent);
            var n=new double[12];
            for(int i=0;i<3;i++){
                int a=3+3*i;
                n[i]=m[i]+m[a]*p.x+m[a+1]*p.y+m[a+2]*p.z;
                for(int j=0;j<3;j++)n[a+j]=m[a]*r[j]+m[a+1]*r[3+j]+m[a+2]*r[6+j];
            }
            parent.put(s.id,n);
            for(var b:s.boxes){
                double v=n[1]+n[6]*(b.x+(n[6]>0?b.w:0))+n[7]*(b.y+(n[7]>0?b.h:0))+n[8]*(b.z+(n[8]>0?b.d:0));
                bottom=Math.max(bottom,v);
            }
        }
        return (float)-bottom;
    }
}
