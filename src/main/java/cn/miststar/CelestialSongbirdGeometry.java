package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Light small songbird; perch plane at Y=0; forward is -Z; local Y points down. All offsets in model pixels, angles in radians.
 * Shape, colour, pose amplitudes and dimensions are artistic interpretations. */
public final class CelestialSongbirdGeometry {
    private CelestialSongbirdGeometry() {}
    public static final int ATLAS=256;
    public static final String ID="celestial_songbird";
    public static final float SCALE=.23f;
    public static final int CYCLE=5;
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
        a.box("cape",-4.5f,-4,-8,9,7,15);
        a.box("cape",-3.5f,-5.45f,-6,7,3,9);
        a.box("breast",-4,-1.65f,-8.8f,8,6,10);
        a.box("breast",-3.5f,1.15f,-7.8f,7,5,9);
        a.box("belly",-3.0f,4.2f,-5.1f,6,3,8);
        a.box("rump",-3.5f,-2.5f,5.6f,7,5,5);
        a.box("bib",-3.5f,-3.35f,-9.1f,7,5,4);
        a.finish("body","",0,-11,0,0);
        a.box("head",-3.99f,-4,-5.2f,8,7,8);
        a.box("brow",-3,-4.8f,-4.4f,6,2,7);
        a.box("brow",-2.5f,-5.15f,-3.9f,5,1,5);
        a.box("cheek",-3.5f,0,-5.65f,7,4,5);
        a.box("bill",-1.5f,.6f,-7.45f,3,2,3);
        a.box("bill",-1.0f,1.35f,-8.37f,2,1,2);
        for(int s:new int[]{-1,1}){
            a.pair(s,"mask",3.1f,-2.45f,-5.45f,1,3,5);
            a.pair(s,"eye",3.6f,-1.95f,-5.6f,1,3,3);
        }
        a.finish("head","body",0,-3,-5,0);
        for(int s:new int[]{-1,1}){
            // Coverts, stepped secondaries and individually staggered primaries.
            a.pair(s,"covert",-.65f,-1.1f,-2.5f,7,3,8);
            a.pair(s,"coupling",.3f,-.45f,4.65f,5,2,3);
            a.pair(s,"wingbar",1.05f,-1.5f,-1.65f,5,2,4);
            a.pair(s,"secondary",3.9f,-.05f,3.3f,6,1,5);
            a.pair(s,"secondary",6.1f,-.4f,-.5f,4,2,6);
            a.pair(s,"primary",7.4f,-.85f,.0f,5,2,5);
            a.pair(s,"primary",9.5f,-.72f,1.5f,5,1,3);
            a.pair(s,"primary",10.7f,-.54f,4.1f,4,1,3);
            a.pair(s,"primary_tip",12.9f,-.37f,6.1f,3,1,2);
            a.finish(s<0?"wing_n":"wing_p","body",4.1f*s,-2.5f,-3,s);
        }
        a.box("tail_root",-2.85f,-1.05f,-2,6,2,7);
        for(int s:new int[]{-1,1}){
            a.pair(s,"tail",.33f,-.52f,2.85f,3,1,6);
            a.pair(s,"tail_tip",1.12f,-.38f,6.9f,2,1,4);
        }
        a.finish("tail","body",0,-.5f,9,0);
        for(int s:new int[]{-1,1}){
            a.box("leg",-.45f,-2.3f,-.45f,1,5,1);
            a.box("toe",-.45f,2,-2.6f,1,1,4);
            a.pair(s,"toe",.4f,1.92f,-2,1,1,2);
            a.pair(-s,"toe",.15f,1.88f,-1.65f,1,1,2);
            a.finish(s<0?"foot_n":"foot_p","body",s*2.6f,8,-1,s);
        }
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();
    private static float saturate(float a){return Math.max(0,Math.min(1,a));}
    /** Visual blending only; flight and hover in [0,1], age in ticks. */
    public static Pose pose(Section s,float age,float flight,float hover){
        float a=saturate(flight),b=a*saturate(hover);
        float f=(float)(age*2*Math.PI/CYCLE),sin=(float)Math.sin(f),cos=(float)Math.cos(f);
        float x=s.x,y=s.y,z=s.z,rx=0,ry=0,rz=0;
        switch(s.id){
            case "body" -> {
                rx=a*(.075f-.165f*b);
                y-=a*(2.25f+.34f*cos);
            }
            case "head" -> {
                rx=.08f*(1-a)+a*(-.06f+.12f*b);
                ry=(1-a)*.135f*(float)Math.sin(f/16);
            }
            case "wing_n","wing_p" -> {
                ry=s.side*(-1.39f*(1-a)+a*(-.07f-.14f*b+.085f*cos));
                rz=s.side*(.18f*(1-a)+a*(.06f+(.84f+.25f*b)*sin));
                rx=-.83f*(1-a)+a*(-.035f+.12f*cos);
                y-=.34f*a;
            }
            case "tail" -> {rx=-.04f-a*(.15f+.16f*b+.04f*cos);}
            default -> {
                rx=a*.68f;
                y-=3.03f*a;
                z+=2.2f*a;
            }
        }
        return new Pose(x,y,z,rx,ry,rz,true);
    }
}
