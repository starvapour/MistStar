package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Small golden pool fish; cling plane at Y=0; forward is -Z; local Y points down. All offsets in model pixels, angles in radians.
 * Shape, colour, pose amplitudes and dimensions are artistic interpretations. */
public final class CanopyFishGeometry {
    private CanopyFishGeometry() {}
    public static final int ATLAS=256;
    public static final String ID="canopy_fish";
    public static final float SCALE=.20f;
    public static final int CYCLE=24;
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
        // Torso pivot on swim axis. Layered chords taper into a narrow joint.
        a.box("scale",-4.5f,-5,-8,9,10,12);
        a.box("back",-3.5f,-6.45f,-7,7,3,11);
        a.box("belly",-3.5f,3.5f,-6,7,3,10);
        a.box("scale",-3.5f,-4.35f,3,7,9,4);
        a.box("cap",-3,-4.3f,-12,6,9,5);
        a.box("face",-3.5f,-3.3f,-13,7,7,5);
        a.box("snout",-2.5f,-1.9f,-14,5,5,3);
        a.box("mouth",-1.5f,1,-14.3f,3,1,2);
        a.box("chin",-2,2.35f,-13.5f,4,2,4);
        for(int s:new int[]{-1,1}){
            a.pair(s,"cheek",2.1f,-3.8f,-10.8f,2,9,4);
            a.pair(s,"gill",3.7f,-3.5f,-8.4f,1,8,2);
            a.pair(s,"orbit",2.6f,-3.1f,-13.08f,2,5,5);
            a.pair(s,"eye",2.8f,-2.65f,-13.18f,2,4,4);
        }
        a.box("dorsal",-1,-8.1f,-4.5f,2,3,9);
        a.box("ray",-.5f,-9.35f,-3,1,3,7);
        a.box("ray",-.5f,-10.35f,-1.4f,1,1,4);
        a.box("keel",-.5f,3.1f,3.2f,1,4,5);
        a.finish("body","",0,-10,0,0);
        for(int s:new int[]{-1,1}){
            a.box("pectoral",-.5f,-1.25f,-.8f,1,3,5);
            a.box("tine",-.5f,1.75f,.2f,1,1,5);
            a.finish(s<0?"fin_n":"fin_p","body",s*4,2,-6,s);
        }
        a.box("scale",-2.5f,-3.45f,-1.4f,5,7,6);
        a.box("wrist",-1.5f,-2.2f,3.8f,3,5,4);
        a.finish("peduncle","body",0,0,7,0);
        a.box("fan",-1,-2.8f,-1,2,6,4);
        a.box("ray",-.5f,-4.6f,1,1,10,4);
        for(int k:new int[]{-1,1}){
            a.box("fan",-.5f,k<0?-5.8f:2.6f,5,1,4,2);
            a.box("tip",-.5f,k<0?-6.8f:4.6f,7,1,3,2);
        }
        a.finish("tail","peduncle",0,0,7,0);
        // A recessed centre bounded by a low lip. Contact plane lies at y=0.
        a.box("disc",-2,-.25f,-2,4,3,4);
        a.box("well",-1.5f,2.6f,-1.5f,3,1,3);
        a.box("rim",-2.5f,2,-1.5f,1,2,3);
        a.box("rim",1.5f,2,-1.5f,1,2,3);
        a.box("rim",-1.5f,2,-2.5f,3,2,1);
        a.box("rim",-1.5f,2,1.5f,3,2,1);
        a.finish("contact","body",0,6,-2,0);
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();
    /** Age in ticks, effort in [0,1]. Pure visual state; no movement or capture code. */
    public static Pose pose(Section s,float age,float swim,boolean cling){
        float x=s.x,y=s.y,z=s.z,rx=0,ry=0,rz=0;
        float a=cling?.12f:Math.max(0,Math.min(1,swim));
        float t=(float)(age*2*Math.PI/(cling?CYCLE*3:CYCLE));
        switch(s.id){
            case "body" -> {
                if(!cling){
                    y+=.26f*(float)Math.sin(t);
                    ry=(.03f+.065f*a)*(float)Math.sin(t);
                    rz=.045f*a*(float)Math.cos(t);
                }
            }
            case "fin_n","fin_p" -> {
                ry=s.side*(cling?.29f:.5f+.21f*(float)Math.sin(t+.75));
                rx=cling?-.055f:-.21f-.12f*(float)Math.cos(t);
            }
            case "peduncle" -> ry=(.08f+.22f*a)*(float)Math.sin(t-1.1);
            case "tail" -> ry=(.11f+.33f*a)*(float)Math.sin(t-2.2);
            case "contact" -> {return new Pose(x,y,z,0,0,0,cling);}
        }
        return new Pose(x,y,z,rx,ry,rz,true);
    }
}
