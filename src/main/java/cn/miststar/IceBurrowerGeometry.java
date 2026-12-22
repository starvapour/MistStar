package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Ice-dwelling fish-shaped animal, model forward -Z and +Y down. All offsets in model pixels, angles in radians.
 * Shape, colour, pose amplitudes and dimensions are artistic interpretations. */
public final class IceBurrowerGeometry {
    private IceBurrowerGeometry() {}
    public static final int ATLAS=256;
    public static final String ID="ice_burrower";
    public static final float SCALE=.31f;
    public static final int CYCLE=26;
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
    public static final float FILAMENT_INSET=.24f;
    private static final float[] BX={1.15f,2.84f,3.69f,3.48f,1.45f,.75f,.84f,2.53f,1.57f,2.74f};
    private static final float[] BY={-2.40f,-2.22f,-.75f,1.11f,1.89f,-1.01f,.45f,.16f,-.19f,1.59f};
    private static final float[] BZ={-7.08f,-6.91f,-6.60f,-6.72f,-7.45f,-8.43f,-8.48f,-7.92f,-8.69f,-7.58f};
    private static final float[] FAN={-.28f,-.52f,-.88f,-.80f,-.48f,-.13f,-.17f,-.58f,-.33f,-.66f};
    private static final float[] ANG={-.32f,-.24f,-.075f,.17f,.29f,-.08f,.14f,.022f,.048f,.26f};
    private static List<Section> build(){
        var a=new Builder();
        a.box("dorsal",-3.8f,-4.15f,-7.38f,8,7,16);
        a.box("dorsal",-3f,-5.25f,-5.9f,6,4,12);
        a.box("flank",-4.39f,-2.74f,-5.85f,9,6,12);
        a.box("flank",-3.51f,-2.36f,5.05f,7,5,8);
        a.box("belly",-3.37f,1.22f,-6.61f,7,4,14);
        a.box("belly",-2.73f,2.25f,-4.9f,6,3,11);
        a.box("belly",-2.4f,1.64f,6.0f,5,2,6);
        a.box("dorsal",-2.48f,-2.89f,7.25f,5,4,6);
        a.finish("body","",0,0,0,0);
        a.box("head",-3.51f,-3.48f,-5.67f,7,7,7);
        a.box("head",-2.90f,-4.0f,-4.27f,6,4,5);
        a.box("cheek",-4.05f,-1.93f,-5.64f,8,5,6);
        a.box("cheek",-3.38f,-2.26f,-7.68f,7,5,4);
        a.box("face",-2.62f,-1.91f,-8.75f,5,4,4);
        a.box("face",-1.89f,-1.41f,-9.25f,4,3,1);
        a.box("lip",-2.48f,.41f,-8.91f,5,1,2);
        a.box("belly",-2.62f,1.10f,-7.32f,5,2,6);
        for(int s:new int[]{-1,1}){
            a.pair(s,"socket",3.27f,-2.23f,-4.78f,1,3,3);
            a.pair(s,"eye",3.82f,-1.61f,-4.53f,1,1,2);
            a.pair(s,"gill",3.77f,-1.21f,-.84f,1,3,1);
        }
        a.finish("head","body",0,-.19f,-6.94f,0);
        for(int side:new int[]{-1,1}){
            String tag=side<0?"n":"p";
            for(int n=0;n<BX.length;n++){
                // Fine real cuboids, not painted dots. Root stays held in actual face skin.
                int length=2+(n==2||n==3||n==4||n==9?1:0);
                a.box("filament",-.50f,-.50f,-length+.52f,1,1,length);
                a.finish("barbel_"+tag+n,"head",side*BX[n],BY[n],BZ[n],side);
            }
            a.pair(side,"fin",-.64f,-.42f,-.98f,4,1,5);
            a.pair(side,"fin",2.62f,-.40f,-.48f,4,1,5);
            a.pair(side,"fin_edge",5.38f,-.38f,.47f,3,1,4);
            a.pair(side,"fin_edge",7.05f,-.34f,1.18f,2,1,3);
            a.finish("fin_"+tag,"body",side*3.99f,1.59f,-2.22f,side);
            a.pair(side,"fin",-.57f,-.37f,.33f,4,1,4);
            a.pair(side,"fin_edge",2.59f,-.35f,1.26f,2,1,3);
            a.finish("pelvic_"+tag,"body",side*2.47f,2.36f,6.39f,side);
        }
        a.box("fin",-.68f,-3.81f,-2.17f,1,4,6);
        a.box("fin",-.69f,-4.61f,-.82f,1,4,5);
        a.box("fin_edge",-.65f,-3.72f,2.42f,1,3,3);
        a.finish("dorsal_fin","body",0,-4.09f,2.19f,0);
        a.box("peduncle",-2.44f,-2.67f,-2.33f,5,5,7);
        a.box("peduncle",-1.70f,-2.02f,3.09f,4,4,5);
        a.box("peduncle",-1.49f,-1.35f,6.65f,3,3,4);
        a.finish("tail_root","body",0,.04f,11.04f,0);
        a.box("caudal",-.63f,-2.15f,-1.37f,1,5,5);
        a.box("caudal",-.63f,-4.13f,.52f,1,4,6);
        a.box("caudal",-.60f,-5.34f,2.12f,1,3,6);
        a.box("fin_edge",-.56f,-6.46f,4.21f,1,2,5);
        a.box("fin_edge",-.55f,-7.12f,6.68f,1,2,3);
        a.box("caudal",-.60f,1.19f,.92f,1,4,6);
        a.box("caudal",-.60f,3.32f,2.83f,1,3,5);
        a.box("fin_edge",-.55f,5.1f,4.65f,1,2,4);
        a.finish("tail_fin","tail_root",0,.23f,9.27f,0);
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();
    private static float unit(float v){return Float.isFinite(v)?Math.min(1,Math.max(0,v)):0;}
    private static float sin(float f){return (float)Math.sin(f);}
    private static float cos(float f){return (float)Math.cos(f);}
    /** In-place swimming visual; no world locomotion. Barbels move with small keyed tremor. */
    public static Pose pose(Section s,float age,float stroke,float effort){
        float run=unit(effort),a=Math.max(unit(stroke),run);
        float t=Float.isFinite(age)?(float)(age*2*Math.PI/CYCLE):0;
        float x=s.x,y=s.y,z=s.z,p=0,j=0,r=0;
        switch(s.id){
          case "body"->{j=.139f*a*sin(t+.58f);r=.064f*a*cos(t);y+=.38f*a*cos(t*.5f);}
          case "head"->{j=-.063f*a*sin(t+.24f);p=.029f*a*cos(t);}
          case "dorsal_fin"->{r=.066f*a*sin(t-.28f);}
          case "tail_root"->{j=.089f+.43f*a*sin(t-.74f);r=.052f*a*cos(t-.68f);}
          case "tail_fin"->{j=.06f+.42f*a*sin(t-1.21f);r=.067f*a*cos(t-.87f);}
          case "fin_n","fin_p"->{j=s.side*(-.45f+.23f*a*cos(t+.31f*s.side));
              r=s.side*(.14f+.11f*a*sin(t));p=.11f*a*sin(2*t);}
          case "pelvic_n","pelvic_p"->{j=s.side*(-.61f-.17f*a*sin(t));r=s.side*(.34f+.086f*a*cos(t-.4f));}
          default->{
            if(!s.id.startsWith("barbel_"))throw new IllegalArgumentException(s.id);
            int i=s.id.charAt(s.id.length()-1)-'0';
            j=s.side*(FAN[i]+a*(.044f+.023f*run)*sin(t+i*.65f+s.side*.21f));
            p=ANG[i]+a*.035f*cos(t+i*.52f);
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
}
