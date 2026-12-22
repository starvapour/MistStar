package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Palm-size slender marine arthropod; ground plane at Y=0; forward is -Z; local Y points down. All offsets in model pixels, angles in radians.
 * Shape, colour, pose amplitudes and dimensions are artistic interpretations. */
public final class TridentCrabGeometry {
    private TridentCrabGeometry() {}
    public static final int ATLAS=256;
    public static final String ID="trident_crab";
    public static final float SCALE=.077f;
    public static final int CYCLE=28;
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
        a.box("soft",-5.3f,-3.9f,-8.1f,11,7,17);
        a.box("soft",-4.37f,-2.87f,7.6f,9,6,7);
        a.box("soft",-4.2f,-2.87f,-13.79f,8,6,8);
        a.box("soft_ridge",-3.8f,-4.17f,-7.3f,8,2,13);
        a.box("underside",-4.2f,1.24f,-9.65f,8,3,19);
        a.box("seam",-3.3f,1.76f,8.8f,7,2,5);
        a.box("visor",-3.83f,-3.14f,-14.5f,8,3,4);
        for(int s:new int[]{-1,1}){
            a.pair(s,"socket",2.45f,-3.54f,-14.75f,3,2,5);
            a.pair(s,"eye",4.04f,-3.88f,-15.18f,2,2,3);
            a.pair(s,"palp",1.1f,-.08f,-15.17f,1,1,3);
        }
        a.finish("body","",0,-9,0,0);
        for(int s:new int[]{-1,1}){
            a.pair(s,"scute",.36f,-4.85f,-9.5f,6,4,16);
            a.pair(s,"scute",-.15f,-4.95f+.026f*s,-9.3f,2,3,4);
            a.pair(s,"scute",-.31f,-4.86f+.026f*s,-5.5f,2,3,3);
            a.pair(s,"scute",-.43f,-4.73f+.026f*s,-2.7f,2,3,3);
            a.pair(s,"scute",-.14f,-4.93f+.026f*s,.3f,2,3,6);
            a.pair(s,"scute",.29f,-3.86f,5.75f,5,3,6);
            a.pair(s,"rim",5.31f,-3.48f,-8.2f,2,3,13);
            a.pair(s,"ridge",1.15f,-5.4f,-7.9f,3,2,12);
            a.pair(s,"ridge",.12f,-5.12f,-10.65f,4,2,4);
            a.pair(s,"scute",-.12f,-4.15f+.026f*s,-14.33f,5,3,5);
            a.pair(s,"scute",1.65f,-3.74f,-13.75f,4,3,6);
            a.finish(s<0?"shell_n":"shell_p","body",0,0,0,s);
        }
        a.box("scute",-4.63f,-3.75f,-1,9,4,5);
        a.box("scute",-3.5f,-3.21f,3.52f,7,3,5);
        a.box("ridge",-2.7f,-4.55f,.85f,5,2,6);
        for(int s:new int[]{-1,1}){
            a.pair(s,"rim",3.38f,-3.32f,-1.95f,2,6,7);
            a.pair(s,"scute",3.25f,-3.47f,3.32f,2,6,2);
        }
        a.box("scute",-4.55f,-4.14f,-2,9,3,2);
        a.finish("shell_rear","body",0,0,9,0);
        for(int s:new int[]{-1,1})for(int k=0;k<3;k++){
            String n="leg_"+(s<0?"n":"p")+k;
            a.pair(s,"joint",-.7f,-.95f,-1,3,3,3);
            a.pair(s,"leg_skin",1.8f,-1.49f,-.53f,5,2,2);
            a.pair(s,"leg_skin",6.65f,-.4f,-.41f,3,2,2);
            a.pair(s,"rim",8.2f,.38f,-.76f,2,2,2);
            a.finish(n,"body",s*(k==2?4.7f:5.4f),.55f,-7.5f+k*7.4f,s);
            a.pair(s,"leg_skin",-.85f,-.8f,-.59f,3,4,2);
            a.pair(s,"leg_skin",.95f,1.3f,-.45f,2,4,2);
            a.pair(s,"foot",2.1f,3.95f,-1.19f,2,3,2);
            a.finish(n+"_foot",n,9.17f*s,1.5f,0,s);
        }
        for(int s:new int[]{-1,1}){
            String n=s<0?"arm_n":"arm_p";
            a.box("joint",-1.4f,-1.1f,-3.1f,3,3,5);
            a.pair(s,"arm",-.6f,-.86f,-7.6f,3,2,5);
            a.pair(s,"arm",.6f,-.22f,-10.6f,2,2,4);
            a.finish(n,"body",s*4.63f,-.1f,-10.8f,s);
            a.box("arm",-1.1f,-.8f,-3.05f,3,2,4);
            a.box("collet",-2.06f,-.65f,-4.5f,5,2,3);
            for(int j=-1;j<=1;j++){
                float x=j*1.7f-.28f,z=-8.3f+Math.abs(j)*1.3f;
                a.box("tine",x,-.53f,z,1,1,5);
                for(int rung=0;rung<3;rung++){
                    float ledge=(rung%2==0?.25f:-.03f)*s;
                    a.box("thread",x-ledge,-.84f+.12f*rung,z+.7f+rung,1,1,1);
                }
            }
            a.finish(n+"_fork",n,s*.5f,.4f,-9.3f,s);
        }
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();
    private static float clamp(float a){return Math.max(0,Math.min(1,a));}
    /** Visual legs and shed-shell staging only. No world or inventory edits. */
    public static Pose pose(Section s,float age,float walk,float molt){
        float q=clamp(molt),w=clamp(walk)*(1-q);
        float t=(float)(age*2*Math.PI/CYCLE);
        float x=s.x,y=s.y,z=s.z,rx=0,ry=0,rz=0;
        switch(s.id){
            case "body" -> y+=.31f*q;
            case "shell_n" -> {rz=-.23f*q; x-=1.7f*q; y-=.47f*q; ry=.07f*q;}
            case "shell_p" -> {rz=.51f*q; x+=2.2f*q;y-=2.12f*q; z+=1.85f*q; ry=-.19f*q;}
            case "shell_rear" -> {rx=-.18f*q;z+=.65f*q;y-=.21f*q;}
            case "arm_n","arm_p" -> {ry=s.side*(.15f+.09f*q+.055f*w*(float)Math.sin(t+s.side));rx=-.09f*q;}
            case "arm_n_fork","arm_p_fork" -> {ry=s.side*(-.11f+.13f*q); rx=.11f*q;}
            default -> {
                int k=s.id.charAt(5)-'0';
                float a=(float)Math.sin(t+(k%2==0?0:Math.PI)+(s.side<0?0:Math.PI));
                if(s.id.endsWith("_foot"))rx=-.04f*w*Math.max(0,a);
                else {ry=s.side*(.25f*(k-1)+.19f*w*a);y-=.72f*w*Math.max(0,a);y-=.31f*q;}
            }
        }
        return new Pose(x,y,z,rx,ry,rz,true);
    }
}
