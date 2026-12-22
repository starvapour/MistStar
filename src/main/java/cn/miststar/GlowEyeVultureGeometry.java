package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Compact nocturnal bird; perch plane at Y=0; forward is -Z; local Y points down. All offsets in model pixels, angles in radians.
 * Shape, colour, pose amplitudes and dimensions are artistic interpretations. */
public final class GlowEyeVultureGeometry {
    private GlowEyeVultureGeometry() {}
    public static final int ATLAS=256;
    public static final String ID="glow_eye_vulture";
    public static final float SCALE=.147f;
    public static final int CYCLE=38;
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
        a.box("back",-5.5f,-5,-7,11,9,18);
        a.box("back",-4.5f,-6.2f,-8,9,3,13);
        a.box("chest",-5,-2.15f,-9.3f,10,8,12);
        a.box("ruff",-3.6f,1.12f,-9.55f,7,4,3);
        a.box("ruff",-2.6f,3.85f,-9.45f,5,2,4);
        a.box("belly",-4,3.9f,-6.4f,8,4,9);
        a.box("rump",-4.5f,-3.5f,8.1f,9,8,7);
        a.box("ruff",-4.8f,-6,-11.45f,10,7,8);
        a.box("ruff",-3.7f,-8.1f,-10.6f,8,4,6);
        a.finish("body","",0,-13,0,0);

        a.box("head",-3.45f,-5,-5.6f,7,8,8);
        a.box("crown",-2.6f,-6,-5.1f,5,3,7);
        a.box("chin",-3.08f,1.25f,-6.4f,6,3,6);
        a.box("cere",-2,-2.25f,-7.8f,4,3,4);
        a.box("beak",-1.5f,-1.8f,-9.15f,3,3,3);
        a.box("beak",-1.06f,-1.26f,-9.88f,2,2,2);
        a.box("hook",-.94f,.23f,-9.72f,2,2,2);
        for(int s:new int[]{-1,1}){
            a.pair(s,"face",2.5f,-3.2f,-5.9f,2,6,6);
            a.pair(s,"eye",3.78f,-2.5f,-6.12f,1,2,3);
            a.pair(s,"brow",3.2f,-3.7f,-6.2f,1,2,4);
        }
        a.finish("head","body",0,-5,-7,0);

        for(int s:new int[]{-1,1}){
            String wing=s<0?"wing_n":"wing_p";
            a.pair(s,"coverts",-.75f,-1.85f,-3.0f,8,3,10);
            a.pair(s,"wing",4.5f,-1.05f,-2.1f,11,2,11);
            a.pair(s,"secondary",2.2f,-.85f,5.8f,8,1,7);
            a.pair(s,"secondary",8.25f,-.8f,7.1f,8,1,7);
            a.pair(s,"secondary",14.15f,-.62f,6f,5,1,7);
            a.pair(s,"primary",14,-.92f,-1.5f,6,2,8);
            a.pair(s,"primary",17.85f,-.7f,-.67f,5,1,6);
            a.pair(s,"primary",19.9f,-.58f,2.4f,5,1,3);
            a.pair(s,"primary",19.1f,-.49f,4.87f,5,1,4);
            a.pair(s,"primary",18.2f,-.43f,8.2f,4,1,3);
            a.finish(wing,"body",5.1f*s,-3,-5,s);
            // The normal material includes a non-emissive version of the pattern.
            a.pair(s,"mark",4.8f,-1.88f,-1.65f,11,1,10);
            a.finish(s<0?"mark_n":"mark_p",wing,0,0,0,s);
            // Slightly closer overlay, identical registered centres and native UV footprint.
            a.pair(s,"glow",4.8f,-1.901f,-1.65f,11,1,10);
            a.finish(s<0?"glow_n":"glow_p",wing,0,0,0,s);
            // Keel shifts over the patch when the bird masks it.
            a.pair(s,"veil",4.12f,-2.26f,-2.02f,12,1,11);
            a.pair(s,"covert_tip",6.5f,-2.37f,7.85f,9,1,3);
            a.finish(s<0?"veil_n":"veil_p",wing,0,0,0,s);
        }
        a.box("tail_root",-3.05f,-.8f,-1,6,2,7);
        for(int s:new int[]{-1,1}){
            a.pair(s,"tail",.04f,-.49f,4.1f,4,1,8);
            a.pair(s,"tail_tip",.64f,-.28f,10.7f,3,1,3);
        }
        a.finish("tail","body",0,-1,12,0);
        for(int s:new int[]{-1,1}){
            a.box("leg",-.48f,-1.2f,-.55f,1,5,1);
            a.box("toe",-.49f,3.2f,-2.2f,1,1,4);
            a.pair(s,"toe",.25f,3.05f,-2,1,1,3);
            a.pair(-s,"toe",.22f,3.08f,-1.85f,1,1,3);
            a.box("claw",-.36f,3.16f,-3.05f,1,1,2);
            a.finish(s<0?"foot_n":"foot_p","body",2.9f*s,8.8f,-1,s);
        }
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();
    private static float saturate(float a){return Math.max(0,Math.min(1,a));}
    /** Visual blends only. Spreading and covert masking are separate inputs. */
    public static Pose pose(Section s,float age,float spread,float cover){
        float a=saturate(spread),b=Math.max(saturate(cover),1-a);
        float f=(float)(age*2*Math.PI/CYCLE),sin=(float)Math.sin(f);
        float x=s.x,y=s.y,z=s.z,rx=0,ry=0,rz=0;
        boolean show=true;
        switch(s.id){
            case "body" -> rx=.06f*a;
            case "head" -> {rx=-.09f*a;ry=.11f*(1-a)*sin;}
            case "wing_n","wing_p" -> {
                rx=-.82f*(1-a)+.82f*a;
                ry=s.side*(-1.46f*(1-a)-.082f*a);
                rz=s.side*(.12f*(1-a)+a*(-.19f+.045f*sin));
            }
            case "tail" -> rx=-.15f-.165f*a;
            case "mark_n","mark_p","glow_n","glow_p" -> show=a>.65f&&b<.52f;
            case "veil_n","veil_p" -> {
                x=-s.side*(1-b)*5;
                show=b>.16f;
                z=(1-b)*5.35f;
                rz=s.side*(-.035f*(1-b));
                // Fully displaced coverts rest near the wing root, not in mid-air.
            }
        }
        return new Pose(x,y,z,rx,ry,rz,show);
    }
}
