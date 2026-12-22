package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Open-water cephalopod; mantle leads toward -Z; local Y points down. All offsets in model pixels, angles in radians.
 * Shape, colour, pose amplitudes and dimensions are artistic interpretations. */
public final class ShatterboneSquidGeometry {
    private ShatterboneSquidGeometry() {}
    public static final int ATLAS=256;
    public static final String ID="shatterbone_squid";
    public static final float SCALE=.86f;
    public static final int CYCLE=56;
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
    // Preview anatomy. Number of arms and segment counts are artistic, not canon.
    public static final int ARM_COUNT=8;
    public static final int SEGMENTS=4;
    private static final float[] X={1,.7071f,0,-.7071f,-1,-.7071f,0,.7071f};
    private static final float[] Y={0,.7071f,1,.7071f,0,-.7071f,-1,-.7071f};

    private static List<Section> build(){
        var a=new Builder();
        a.box("mantle",-9,-7.4f,-26,18,15,17);
        a.box("mantle",-7.25f,-6.27f,-34.0f,15,13,12);
        a.box("mantle",-5.15f,-4.74f,-40.7f,10,10,9);
        a.box("apex",-3.1f,-3.41f,-43.1f,6,7,5);
        a.box("apex",-1.55f,-2.53f,-45.2f,3,5,5);
        a.box("dorsal",-6.38f,-8.22f,-28.8f,13,4,17);
        a.box("dorsal",-4.8f,-6.98f,-36.9f,10,4,13);
        a.box("ventral",-5.84f,4.65f,-27.5f,12,4,17);
        a.box("ventral",-5.55f,4.4f,-16.05f,11,5,12);
        a.box("collar",-8.48f,-6.76f,-15.9f,17,14,9);
        a.box("collar",-6.85f,-5.34f,-8.37f,14,12,10);
        a.box("funnel",-2.15f,5.68f,-3.27f,4,5,7);
        a.box("funnel_lip",-1.73f,6.63f,2.7f,4,3,3);
        a.finish("body","",0,0,0,0);

        a.box("head",-7.82f,-6.92f,-6.2f,16,14,15);
        a.box("head_top",-6.24f,-7.67f,-4.87f,12,5,11);
        a.box("collar",-6.9f,-6.35f,6.75f,14,13,6);
        a.box("base",-5.85f,-5.7f,10.5f,12,12,4);
        for(int s:new int[]{-1,1}){
            a.pair(s,"eye_shell",5.8f,-4.85f,-.92f,4,9,9);
            a.pair(s,"eye_shade",7.75f,-3.77f,-.33f,3,7,7);
            a.pair(s,"eye_ball",9.02f,-2.98f,.61f,2,6,5);
            a.pair(s,"eye_ball",8.83f,-2.28f,-.19f,2,4,7);
            a.pair(s,"eye_ball",10.09f,-2.09f,1.19f,1,4,4);
            a.pair(s,"brow",6.5f,-4.36f,-2.18f,4,3,3);
            a.pair(s,"cheek",6.95f,2.7f,5.1f,3,4,4);
        }
        a.finish("head","body",0,0,0,0);

        for(int side:new int[]{-1,1}){
            a.pair(side,"fin",-.7f,-.55f,-6,5,2,14);
            a.pair(side,"fin",3.8f,-.35f,-3,5,1,11);
            a.pair(side,"fin_edge",7.9f,-.27f,.14f,4,1,8);
            a.pair(side,"fin_edge",11.3f,-.16f,2.8f,2,1,4);
            a.pair(side,"fin_edge",3.6f,-.27f,6.72f,4,1,4);
            a.finish(side<0?"fin_n":"fin_p","body",side*6.7f,-1.1f,-35.5f,side);
        }
        for(int n=0;n<ARM_COUNT;n++){
            String parent="head";
            for(int j=0;j<SEGMENTS;j++){
                String id="arm"+n+"_"+j;
                int w=5-j, h=w, d=j<2?11:j==2?10:8;
                a.box("arm",-w*.5f,-h*.5f,-1.65f,w,h,d);
                a.box("seam",-w*.42f,-h*.42f,d-3.88f,Math.max(1,w-1),Math.max(1,h-1),4);
                if(j==3)a.box("tip",-.49f,-.47f,5.55f,1,1,4);
                a.finish(id,parent,j==0?X[n]*4.4f:0,j==0?Y[n]*4.2f:0,j==0?12.55f:j<3?8.55f:7.65f,n);
                if(j<3){
                    // Physical, matching C-shaped margins on each visible arm segment.
                    a.box("ligature",-w*.5f+.09f,-h*.5f-.23f,.12f,1,1,5);
                    a.box("ligature",w*.5f-1.16f,-h*.5f-.19f,.21f,1,1,5);
                    a.box("slot",-w*.5f+.83f,-h*.5f-.33f,1.38f,Math.max(1,w-2),1,2);
                    a.box("ossicle",-w*.5f-.20f,-h*.5f-.46f,4.57f,Math.max(2,w-1),2,3);
                    a.box("ossicle",w*.5f-1.17f,-h*.5f-.44f,4.57f,1,2,3);
                    a.box("slot",-w*.5f+.59f,-h*.5f-.29f,7.37f,Math.max(1,w-2),1,2);
                    a.box("ligature",-w*.5f-.08f,h*.5f-.70f,.28f,w,1,5);
                    a.box("ossicle",-w*.5f-.51f,-h*.5f+.44f,1.98f,1,h-1,4);
                    a.box("ossicle",w*.5f-.46f,-h*.5f+.63f,1.88f,1,h-1,4);
                    a.finish(id+"_bone",id,0,0,0,n);
                }
                parent=id;
            }
        }
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();
    private static float q(float a){return Float.isFinite(a)?Math.max(0,Math.min(1,a)):0;}
    /** Visual jet-swim blend, radial spread and interlocked bone appearance only. */
    public static Pose pose(Section s,float age,float jet,float spread,boolean bones){
        float a=q(jet),b=q(spread)*(1-a*.72f),t=(float)(age*2*Math.PI/CYCLE);
        float x=s.x,y=s.y,z=s.z,rx=0,ry=0,rz=0;
        boolean show=true;
        String name=s.id;
        if(name.equals("body")){rx=-.118f*a+.04f*(float)Math.sin(t);rz=.047f*(float)Math.sin(t*.5f);}
        else if(name.equals("head"))rx=-.045f*(1-a)*(float)Math.sin(t);
        else if(name.startsWith("fin_"))rz=s.side*((.047f+.112f*a)*(float)Math.sin(t*2+s.side*.15f));
        else if(name.endsWith("_bone"))show=bones;
        else if(name.startsWith("arm")){
            int n=s.side,j=name.charAt(5)-'0';
            float wave=(float)Math.sin(t+n*.82f-j*.65f);
            float amp=j==3?.145f:.105f;
            float bend=j==0?.14f+.57f*b:j==1?.045f+.30f*b:j==2?-.06f+.095f*b:-.15f-.085f*b;
            float indexBias=(n%2==0?1:-1)*.052f;
            rx=-Y[n]*(bend+indexBias+amp*wave);
            ry=X[n]*(bend-indexBias+amp*wave);
            rz=j==0?.09f*wave*(1-a):.02f*wave;
            if(j==0)z-=.3f*a;
        }
        return new Pose(x,y,z,rx,ry,rz,show);
    }
}
