package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Heavy snowland omnivore; ground at Y=0; forward is -Z; local Y points down. All offsets in model pixels, angles in radians.
 * Shape, colour, pose amplitudes and dimensions are artistic interpretations. */
public final class SpiralHornDrakeGeometry {
    private SpiralHornDrakeGeometry() {}
    public static final int ATLAS=256;
    public static final String ID="spiral_horn_drake";
    public static final float SCALE=.86f;
    public static final int CYCLE=44;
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
        void finish(String id,String parent,int x,int y,int z,int i){
            parts.add(new Section(id,parent,x,y,z,i,List.copyOf(boxes)));
            boxes.clear();
        }
        void pair(int side,String m,float inner,float y,float z,int w,int h,int d){
            box(m,side<0?-inner-w:inner,y,z,w,h,d);
        }
    }
    private static List<Section> build(){
        var a=new Builder();
        a.box("hide",-11,-27,-12,22,15,23);
        a.box("belly",-9,-16.5f,-11,18,7,21);
        a.box("hump",-9,-30,-14,18,6,18);
        a.box("hump",-6,-32,-12,12,3,10);
        a.box("rump",-9.5f,-26,9,19,13,10);
        a.box("rump",-7,-28.3f,3,14,5,12);
        a.box("neck",-7.5f,-28.1f,-20.5f,15,15,10);
        a.box("belly",-7,-18.3f,-18,14,7,9);
        a.box("neck",-5,-30.6f,-19,10,5,6);
        for(int s:new int[]{-1,1}){
            a.pair(s,"shoulder",8.7f,-26.2f,-13,4,10,10);
            a.pair(s,"shoulder",8.1f,-24.7f,6,4,10,9);
            a.pair(s,"fold",7.2f,-26.4f,-18,2,10,4);
        }
        for(int j=0;j<7;j++) {
            float[] top={-31.7f,-33.4f,-33.1f,-31.4f,-30.9f,-29.4f,-28.95f};
            a.box("ridge",-1.5f,top[j],-16.7f+5*j,3,3,4);
        }
        a.finish("trunk","",0,0,0,0);
        a.box("tail",-6,-5,-2,12,10,11);
        a.box("tail",-5,-3.4f,7,10,8,8);
        a.finish("tail","",0,-20,17,0);
        a.box("tail",-4,-3,-2,8,6,10);
        a.box("tail",-3,-2.4f,6,6,5,8);
        a.finish("tail_mid","tail",0,1,14,0);
        a.box("tail",-2,-2,-2,4,4,8);
        a.box("tip",-1,-1.1f,5,2,2,6);
        a.finish("tail_tip","tail_mid",0,0,13,0);
        for(int s:new int[]{-1,1}) for(int k=0;k<2;k++){
            int w=8+k;
            a.box("thigh",-w*.5f,-2.36f-k,-5.13f,w,11+k,10);
            a.pair(s,"muscle",2.78f,-.7f-k,-3.7f,2,8+k,7);
            a.box("knee",-3.5f,7,-4,7,6,8);
            a.box("leg",-3,11,-2.8f,6,7,6);
            a.box("ankle",-3.5f,15,-3.6f,7,4,7);
            a.box("pad",-4,17,-5,8,3,9);
            for(int j=-1;j<=1;j++)
                a.box("nail",2.6f*j-1,17.87f,-7+Math.abs(j)*.7f,2,2,3);
            a.finish((k==0?"fore_":"hind_")+(s<0?"n":"p"),"",9*s,-20,k==0?-9:11,s);
        }
        a.box("skull",-8,-9,-15,16,13,15);
        a.box("crown",-6,-11,-13,12,4,10);
        a.box("bridge",-5,-7,-19,10,8,7);
        a.box("muzzle",-6,-3.7f,-23,12,6,10);
        a.box("lip",-6,2.3f,-23.2f,12,1,10);
        a.box("jaw",-5.5f,3.2f,-22.5f,11,3,15);
        a.box("throat",-6.5f,2.6f,-12,13,5,11);
        for(int s:new int[]{-1,1}){
            a.pair(s,"cheek",6.35f,-3,-14,3,8,8);
            a.pair(s,"mask",5.45f,-7.3f,-15.5f,3,5,7);
            a.pair(s,"eye",5.9f,-6,-15.8f,3,3,4);
            a.pair(s,"brow",5.4f,-8.94f,-16.3f,4,3,7);
            a.pair(s,"brow",6.2f,-8.8f,-10.4f,4,4,6);
            a.pair(s,"nose",4.2f,-2.9f,-23.3f,2,2,3);
            a.pair(s,"fold",5.3f,-1.5f,-19.7f,1,2,5);
        }
        a.finish("head","",0,-22,-16,0);
        // Centres sweep a conical helix. Each successive solid overlaps its neighbour.
        for(int s:new int[]{-1,1}){
            for(int i=0;i<=32;i++){
                double t=i/32.,angle=8.14*t, r=10.8-7.9*t;
                int w=i<7?5:i<17?4:i<26?3:2;
                float cx=s*(7.2f+.34f*i);
                float cy=(float)(-17+r*Math.cos(angle)),cz=(float)(-10+r*Math.sin(angle));
                a.box("horn"+i,cx-w*.5f,cy-w*.5f,cz-w*.5f,w,w,w);
            }
            a.finish("horn_"+(s<0?"n":"p"),"head",0,0,0,s);
        }
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();
    private static float clamp(float x){return Math.max(0,Math.min(1,x));}
    /** Age in ticks. Walk, toss, brace normalized; look in radians. Neither AI nor loot logic. */
    public static Pose pose(Section s,float age,float walk,float look,float toss,float brace,int horns){
        float x=s.x,y=s.y,z=s.z,rx=0,ry=0,rz=0;
        boolean show=true;
        float f=(float)(age*Math.PI*2/CYCLE),b=clamp(brace),a=clamp(walk)*(1-b);
        float rise=(float)Math.sin(f*.5)*.18f;
        switch(s.id){
            case "trunk" -> y+=rise+.62f*b;
            case "head" -> {
                float h=clamp(toss)*(1-b);
                rx=.28f*b-.115f*h*(float)Math.sin(f*3);
                ry=(1-.7f*b)*Math.max(-.22f,Math.min(.22f,look))+.105f*h*(float)Math.sin(f*4);
                rz=.047f*h*(float)Math.sin(f*4);
                y+=rise+2*b; z-=1.5f*b;
            }
            case "horn_n","horn_p" -> show=(horns&(s.side<0?1:2))!=0;
            case "tail","tail_mid","tail_tip" -> {
                int j=s.id.equals("tail")?0:s.id.equals("tail_mid")?1:2;
                rx=.14f-j*.06f-.06f*b;
                ry=(.035f+.045f*a)*(float)Math.sin(f-j*.8);
            }
            default -> {
                int k=s.id.startsWith("fore")?1:-1;
                float q=k*s.side;
                y-=1.35f*a*Math.max(0,q*(float)Math.sin(f));
                z+=1.8f*a*q*(float)Math.cos(f)-k*b;
                x+=.55f*s.side*b;
            }
        }
        return new Pose(x,y,z,rx,ry,rz,show);
    }
}
