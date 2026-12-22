package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Earth-yellow dark-marked fish, model forward -Z, Y down, reference water plane Y=0. All offsets in model pixels, angles in radians.
 * Shape, colour, pose amplitudes and dimensions are artistic interpretations. */
public final class MudstripeFishGeometry {
    private MudstripeFishGeometry() {}
    public static final int ATLAS=256;
    public static final String ID="mudstripe_fish";
    public static final float SCALE=.39f;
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
        a.box("flank",-3.35f,-4.37f,-6.96f,7,9,16);
        a.box("back",-2.57f,-5.40f,-5.13f,5,4,12);
        a.box("back",-1.75f,-5.99f,-2.7f,4,2,7);
        a.box("flank",-3.97f,-2.93f,-4.71f,8,6,11);
        a.box("belly",-2.68f,3.46f,-4.15f,5,3,10);
        a.box("belly",-2.5f,3.12f,4.02f,5,2,6);
        a.box("flank",-2.77f,-3.6f,6.93f,5,7,6);
        a.box("back",-2.64f,-4.44f,-7.55f,5,5,6);
        a.finish("body","",0,2.15f,0,0);
        a.box("head",-3.11f,-3.49f,-4.16f,6,7,7);
        a.box("head",-2.41f,-4.0f,-3.21f,5,4,5);
        a.box("head",-2.55f,-2.77f,-6.2f,5,6,3);
        a.box("muzzle",-1.79f,-1.73f,-7.75f,4,4,3);
        a.box("muzzle",-1.21f,-1.16f,-8.68f,3,3,2);
        a.box("lip",-1.29f,.48f,-8.94f,3,1,2);
        a.box("belly",-2.43f,1.85f,-6.27f,5,2,6);
        for(int s:new int[]{-1,1}){
            a.pair(s,"eye_rim",2.41f,-2.18f,-5.2f,1,3,3);
            a.pair(s,"eye",3.0f,-1.59f,-4.86f,1,1,2);
            a.pair(s,"gill",3.02f,-.50f,-.97f,1,3,1);
        }
        a.finish("head","body",0,-.29f,-7.26f,0);
        for(int s:new int[]{-1,1}){
            String tag=s<0?"n":"p";
            a.pair(s,"fin",-.46f,-.47f,-1.14f,3,1,4);
            a.pair(s,"fin",1.66f,-.42f,.20f,4,1,4);
            a.pair(s,"fin_edge",4.60f,-.38f,1.64f,2,1,3);
            a.pair(s,"fin_edge",6.03f,-.35f,2.99f,1,1,2);
            a.finish("pectoral_"+tag,"body",s*3.31f,2.54f,-3.73f,s);
            a.pair(s,"fin",-.35f,-.35f,-.41f,3,1,3);
            a.pair(s,"fin_edge",2.11f,-.36f,.76f,2,1,3);
            a.finish("pelvic_"+tag,"body",s*2.61f,3.07f,5.50f,s);
        }
        a.box("fin",-.47f,-3.13f,-1.72f,1,4,5);
        a.box("fin",-.48f,-4.46f,-.42f,1,4,4);
        a.box("fin_edge",-.44f,-3.42f,2.73f,1,3,3);
        a.finish("dorsal_fin","body",0,-5.09f,1.04f,0);
        a.box("fin",-.44f,.31f,.06f,1,3,4);
        a.box("fin_edge",-.40f,1.72f,1.13f,1,2,3);
        a.finish("anal_fin","body",0,3.7f,9.15f,0);
        a.box("peduncle",-2.52f,-2.98f,-1.96f,5,6,5);
        a.box("peduncle",-1.93f,-2.41f,2.58f,4,5,6);
        a.box("peduncle",-1.5f,-1.55f,7.22f,3,3,4);
        a.finish("tail_root","body",0,-.15f,11.39f,0);
        a.box("caudal",-.59f,-2.18f,-1.02f,1,4,6);
        a.box("caudal",-.58f,-4.01f,1.99f,1,3,6);
        a.box("caudal",-.54f,-5.49f,3.32f,1,3,5);
        a.box("fin_edge",-.48f,-6.28f,4.96f,1,2,4);
        a.box("caudal",-.58f,1.05f,1.75f,1,3,6);
        a.box("caudal",-.54f,2.69f,3.12f,1,3,5);
        a.box("fin_edge",-.48f,4.24f,4.85f,1,2,4);
        a.finish("caudal_fin","tail_root",0,-.05f,9.75f,0);
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();
    private static float u(float x){return Float.isFinite(x)?Math.min(1,Math.max(0,x)):0;}
    private static float sin(float f){return (float)Math.sin(f);}
    private static float cos(float f){return (float)Math.cos(f);}
    /** Swim is amplitude. Leap is normalized manual preview progress, not a motion trigger.
     * Twist blends an axial air-pose and has no meaning outside the visible jump arc. */
    public static Pose pose(Section s,float age,float swim,float leap,float twist){
        float w=u(swim),l=u(leap),b=u(twist);
        float a=sin((float)Math.PI*l),arc=a*a;
        if(l<=0||l>=1){a=0;arc=0;}
        float t=Float.isFinite(age)?(float)(age*2*Math.PI/CYCLE):0;
        float sx=sin(t),cx=cos(t),x=s.x,y=s.y,z=s.z,p=0,j=0,r=0;
        switch(s.id){
          case "body"->{ // World motion comes from RiverFish. Rotate around the live body anchor.
             p=-.55f*sin((float)(2*Math.PI*l))+.055f*w*cx*(1-arc);
             j=.105f*w*sin(t+.58f);r=.047f*w*cx+.88f*arc*b;}
          case "head"->{p=.07f*a; j=-.090f*w*sx-.084f*arc*b;r=-.16f*arc*b;}
          case "tail_root"->{j=.078f+.43f*w*sin(t-.68f)+.27f*arc*b;p=-.18f*arc;r=.16f*arc*b;}
          case "caudal_fin"->{j=.025f+.48f*w*sin(t-1.1f)+.19f*arc*b;p=-.13f*arc;r=.24f*arc*b;}
          case "dorsal_fin"->{r=.11f*arc*b+.063f*w*sx;}
          case "anal_fin"->{r=.13f*arc*b+.091f*w*sx;}
          case "pectoral_n","pectoral_p"->{
             j=s.side*(-.35f-.39f*arc+.22f*w*cos(t+s.side*.75f));
             r=s.side*(.24f+.40f*arc+.07f*w*sx);
          }
          case "pelvic_n","pelvic_p"->{j=s.side*(-.53f-.18f*arc-.17f*w*sx);r=s.side*(.21f+.23f*arc);}
          default->throw new IllegalArgumentException(s.id);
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
}
