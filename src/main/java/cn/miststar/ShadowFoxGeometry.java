package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Small terrestrial fox-like quadruped; ground plane at Y=0; forward is -Z; local Y points down. All offsets in model pixels, angles in radians.
 * Shape, colour, pose amplitudes and dimensions are artistic interpretations. */
public final class ShadowFoxGeometry {
    private ShadowFoxGeometry() {}
    public static final int ATLAS=256;
    public static final String ID="shadow_fox";
    public static final float SCALE=.277f;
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
    private static List<Section> build(){
        var a=new Builder();
        a.box("coat",-5.3f,-5.35f,-10,11,9,13);
        a.box("coat",-4.45f,-4.42f,1.8f,9,8,8);
        a.box("rump",-5.05f,-4.73f,7.8f,10,9,7);
        a.box("back",-4.3f,-5.96f,-9.3f,9,3,11);
        a.box("back",-3.5f,-4.78f,.65f,7,3,11);
        a.box("belly",-4.4f,1.67f,-8.2f,9,4,15);
        a.box("belly",-3.35f,1.9f,5.15f,7,3,8);
        a.box("ruff",-4.6f,-4.3f,-13.2f,9,9,6);
        a.box("ruff",-3.75f,3.69f,-11.05f,8,3,7);
        for(int s:new int[]{-1,1}){
            a.pair(s,"mane",3.8f,-4.2f,-11.75f,2,7,6);
            a.pair(s,"flank",4.65f,-2.45f,7.85f,2,6,6);
        }
        a.finish("body","",0,-16,0,0);
        a.box("skull",-4.5f,-4.85f,-6.35f,9,8,7);
        a.box("crown",-3.35f,-5.72f,-4.96f,7,3,6);
        a.box("snout",-2.9f,-1.95f,-9.8f,6,5,6);
        a.box("snout",-2,-1.34f,-12.14f,4,3,4);
        a.box("jaw",-2.65f,.93f,-11.62f,5,3,7);
        a.box("nose",-1.53f,-1.18f,-12.68f,3,2,2);
        for(int s:new int[]{-1,1}){
            a.pair(s,"jowl",3.37f,-1.85f,-5.35f,2,5,6);
            a.pair(s,"jowl",3.65f,-.95f,-3.27f,2,3,5);
            a.pair(s,"eye",3.82f,-3.06f,-6.49f,1,2,3);
            a.pair(s,"brow",3.69f,-4.32f,-6.25f,1,2,4);
        }
        a.finish("head","body",0,-4,-11.4f,0);
        for(int s:new int[]{-1,1}){
            a.pair(s,"ear",-1.04f,-4.58f,-1.2f,5,6,3);
            a.pair(s,"ear",-.03f,-5.88f,-.84f,3,3,3);
            a.pair(s,"ear",.55f,-7.14f,-.31f,2,2,2);
            a.pair(s,"inside",-.24f,-4.42f,-1.32f,3,4,1);
            a.pair(s,"inside",.25f,-5.61f,-1.12f,2,2,1);
            a.finish(s<0?"ear_n":"ear_p","head",s*3.0f,-3.8f,-.15f,s);
        }

        for(int s:new int[]{-1,1})for(int j=0;j<2;j++){
            String n=(j==0?"fore_":"hind_")+(s<0?"n":"p");
            int width=4+j;
            a.box(j==0?"thigh":"hock",-width*.5f,-2.05f,-2.7f,width,8+j,6);
            a.box("leg",-1.52f,4.1f,-2.35f,3,4,5);
            a.finish(n,"body",s*(j==0?3.52f:3.9f),2.15f,j==0?-7.9f:9.35f,s);
            a.box("leg",-1.25f,-1.3f,-1.28f,3,7,3);
            a.box("pad",-1.55f,4.3f,-2.17f,3,2,4);
            for(int k=-1;k<=1;k++)a.box("toe",k*.89f-.45f,5.1f,-2.95f+.31f*Math.abs(k),1,1,2);
            a.finish(n+"_shin",n,0,7.55f,j==0?.33f:1.1f,s);
        }
        a.box("tail",-2.6f,-2.4f,-1.95f,5,5,9);
        a.box("brush",-3.4f,-3.35f,5.95f,7,6,7);
        a.finish("tail","body",0,-1.35f,12.05f,0);
        a.box("brush",-3.42f,-3.15f,-2,7,6,7);
        a.box("brush",-2.88f,-2.68f,4.52f,6,5,6);
        a.finish("tail_mid","tail",0,.31f,11.5f,0);
        a.box("tail_tip",-2.3f,-2.22f,-2,5,4,5);
        a.box("tail_tip",-1.42f,-1.48f,2.94f,3,3,5);
        a.box("tail_tip",-.44f,-.48f,7.56f,1,1,2);
        a.finish("tail_tip","tail_mid",0,.05f,9,0);
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();
    private static float limit(float a){return Float.isFinite(a)?Math.max(0,Math.min(1,a)):0;}
    /** Underlying body stays opaque. Reveal changes a subtle stance, not visibility. */
    public static Pose pose(Section s,float age,float stride,float crouch,float reveal){
        float q=limit(crouch),w=limit(stride)*(1-q),r=limit(reveal);
        float t=(float)(age*2*Math.PI/CYCLE),sine=(float)Math.sin(t);
        float x=s.x,y=s.y,z=s.z,p=0,j=0,k=0;
        switch(s.id){
            case "body" -> {p=.042f*w*sine+.11f*q;k=.032f*w*(float)Math.cos(t);}
            case "head" -> {
                p=.16f*q-.095f*r-.037f*w*sine;
                y+=2.0f*q;
                j=.12f*(1-q)*(float)Math.sin(t*.5f);
            }
            case "ear_n","ear_p" -> {
                k=s.side*(.14f+.31f*q+.06f*(1-r));
                p=.03f+.48f*q+.18f*(1-r);
            }
            case "tail" -> {p=.13f-.19f*q;j=.16f+.22f*w*sine+.16f*q;}
            case "tail_mid" -> {p=.13f-.045f*q;j=.16f+.24f*w*(float)Math.sin(t-.6f)+.15f*q;}
            case "tail_tip" -> {p=-.13f-.04f*q;j=.15f+.18f*w*(float)Math.sin(t-1.2f)+.1f*q;}
            default -> {
                boolean fore=s.id.startsWith("fore");
                float ph=s.side*(fore?1:-1);
                float lift=Math.max(0,ph*sine)*w;
                if(s.id.endsWith("_shin")){
                    p=(fore?-1.87f:1.85f)*q+(fore?1:-1)*.28f*lift;
                    p+=fore?-.05f:.11f;
                }else{
                    p=(fore?1.37f:-1.36f)*q+ph*.26f*w*(float)Math.cos(t);
                    y-=1.48f*lift;
                    x-=s.side*.32f*q;
                }
            }
        }
        return new Pose(x,y,z,p,j,k,true);
    }
    /** Geometric floor alignment (client model pixels only). */
    public static float groundOffset(float age,float stride,float crouch,float reveal){
        var parent=new java.util.HashMap<String,double[]>();
        parent.put("",new double[]{1,0,0,0, 0,1,0,0, 0,0,1,0});
        double bottom=Double.NEGATIVE_INFINITY;
        for(var s:SECTIONS){
            Pose p=pose(s,age,stride,crouch,reveal);
            double c=Math.cos(p.pitch),a=Math.sin(p.pitch),d=Math.cos(p.yaw),b=Math.sin(p.yaw),
                f=Math.cos(p.roll),g=Math.sin(p.roll);
            double[] r={f*d,f*b*a-g*c,f*b*c+g*a,p.x, g*d,g*b*a+f*c,g*b*c-f*a,p.y, -b,d*a,d*c,p.z};
            var m=parent.get(s.parent);
            var n=new double[12];
            for(int i=0;i<3;i++)for(int j=0;j<4;j++){
                int h=i*4;
                n[h+j]=m[h]*r[j]+m[h+1]*r[4+j]+m[h+2]*r[8+j]+(j==3?m[h+3]:0);
            }
            parent.put(s.id,n);
            for(var v:s.boxes){
                double y=n[7]+n[4]*(v.x+(n[4]>0?v.w:0))+n[5]*(v.y+(n[5]>0?v.h:0))+n[6]*(v.z+(n[6]>0?v.d:0));
                bottom=Math.max(bottom,y);
            }
        }
        return (float)-bottom;
    }
}
