package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Lateral silver-scaled fish; forward is -Z, Y down, no behavior or world flow. All offsets in model pixels, angles in radians.
 * Shape, colour, pose amplitudes and dimensions are artistic interpretations. */
public final class SilverBreamGeometry {
    private SilverBreamGeometry() {}
    public static final int ATLAS=256;
    public static final String ID="silver_bream";
    public static final float SCALE=.405f;
    public static final int CYCLE=25;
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
        a.box("scales",-3.28f,-4.31f,-8.03f,7,10,16);
        a.box("scales",-2.81f,-5.98f,-5.97f,6,12,13);
        a.box("back",-2.26f,-7.12f,-4.37f,5,4,10);
        a.box("back",-1.80f,-7.65f,-2.70f,4,3,6);
        a.box("belly",-2.47f,3.61f,-5.05f,5,4,11);
        a.box("belly",-1.76f,5.38f,-2.92f,4,3,7);
        a.box("scales",-3.82f,-3.52f,-5.02f,8,8,10);
        a.box("scales",-2.95f,-4.79f,4.83f,6,9,5);
        a.box("shoulder",-2.81f,-3.76f,-9.46f,6,8,6);
        a.box("back",-2.19f,-5.23f,4.44f,5,4,7);
        a.box("flank",-2.41f,-2.85f,8.43f,5,6,5);
        a.finish("body","",0,0,0,0);
        a.box("head",-2.78f,-3.84f,-3.88f,6,8,7);
        a.box("head",-2.22f,-4.41f,-2.80f,5,4,5);
        a.box("head",-2.41f,-2.80f,-5.79f,5,6,4);
        a.box("snout",-1.81f,-1.94f,-7.31f,4,4,3);
        a.box("snout",-1.37f,-.86f,-8.38f,3,3,2);
        a.box("lip",-1.03f,.78f,-8.86f,2,1,2);
        a.box("belly",-1.87f,1.74f,-6.19f,4,2,5);
        for(int s:new int[]{-1,1}){
            a.pair(s,"socket",2.27f,-2.57f,-5.35f,1,3,3);
            a.pair(s,"eye",2.99f,-1.99f,-5.17f,1,1,2);
            a.pair(s,"gill",2.83f,-1.17f,-.61f,1,4,1);
        }
        a.finish("head","body",0,.06f,-7.69f,0);
        for(int s:new int[]{-1,1}){
            String tag=s<0?"n":"p";
            a.pair(s,"fin",-.50f,-.49f,-.93f,4,1,4);
            a.pair(s,"fin",2.27f,-.46f,.51f,4,1,4);
            a.pair(s,"fin_edge",5.34f,-.41f,2.06f,3,1,3);
            a.pair(s,"fin_edge",6.85f,-.38f,3.43f,2,1,2);
            a.finish("pectoral_"+tag,"body",s*3.52f,2.89f,-4.48f,s);
            a.pair(s,"fin",-.52f,-.38f,-.39f,3,1,4);
            a.pair(s,"fin_edge",1.79f,-.36f,.91f,2,1,4);
            a.finish("pelvic_"+tag,"body",s*2.37f,5.30f,2.90f,s);
        }
        a.box("fin",-.60f,-2.82f,-2.54f,1,4,7);
        a.box("fin",-.58f,-5.58f,-1.14f,1,5,5);
        a.box("fin_edge",-.54f,-6.01f,.02f,1,4,3);
        a.box("fin_edge",-.51f,-3.61f,2.79f,1,4,4);
        a.finish("dorsal_fin","body",0,-6.4f,.31f,0);
        a.box("fin",-.49f,-.10f,-2.86f,1,3,9);
        a.box("fin",-.48f,1.19f,-1.15f,1,4,6);
        a.box("fin_edge",-.46f,3.35f,.72f,1,2,5);
        a.box("fin_edge",-.43f,2.22f,4.3f,1,2,3);
        a.finish("anal_fin","body",0,5.00f,5.95f,0);
        a.box("peduncle",-2.49f,-2.53f,-2.0f,5,5,6);
        a.box("peduncle",-1.71f,-1.93f,2.87f,4,4,5);
        a.box("peduncle",-1.22f,-1.34f,6.83f,2,3,4);
        a.finish("tail_stem","body",0,-.04f,11.57f,0);
        a.box("caudal",-.65f,-1.87f,-1.59f,1,4,5);
        a.box("caudal",-.63f,-3.72f,.87f,1,4,6);
        a.box("caudal",-.61f,-5.21f,2.34f,1,3,6);
        a.box("fin_edge",-.55f,-6.46f,3.79f,1,3,5);
        a.box("fin_edge",-.51f,-7.27f,6.49f,1,2,4);
        a.box("caudal",-.63f,1.09f,.93f,1,4,6);
        a.box("caudal",-.59f,3.24f,2.87f,1,3,6);
        a.box("fin_edge",-.54f,4.75f,4.38f,1,3,6);
        a.finish("caudal_fin","tail_stem",0,.08f,9.57f,0);
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();
    private static float unit(float a){return Float.isFinite(a)?Math.max(0,Math.min(1,a)):0;}
    private static float sin(float a){return (float)Math.sin(a);}
    private static float cos(float a){return (float)Math.cos(a);}
    /** stroke is an in-place swimming blend; current is only a fin-spread/head angle blend.
     * Nothing reads a fluid or moves the entity root in world space. */
    public static Pose pose(Section s,float age,float stroke,float current){
        float pressure=unit(current),a=Math.max(unit(stroke),pressure*.70f);
        float t=Float.isFinite(age)?(float)(age*2*Math.PI/CYCLE):0;
        float x=s.x,y=s.y,z=s.z,p=0,j=0,r=0;
        switch(s.id){
          case "body"->{p=-.124f*pressure+.025f*a*cos(2*t);j=.109f*a*sin(t+.38f);r=.058f*a*cos(t);
              z-=.62f*pressure+.16f*a*sin(2*t);y+=.13f*a*cos(t*.5f);}
          case "head"->{j=-.061f*a*sin(t);p=-.046f*pressure-.023f*a*cos(2*t);}
          case "dorsal_fin"->{r=.079f*a*sin(t-.3f)-.055f*pressure*cos(t);}
          case "anal_fin"->{r=.14f*a*sin(t-.55f);}
          case "tail_stem"->{j=.03f+(.37f+.13f*pressure)*a*sin(t-.60f);r=.071f*a*cos(t-.53f);}
          case "caudal_fin"->{j=.022f+(.47f+.14f*pressure)*a*sin(t-1.06f);r=.097f*a*cos(t-.76f);}
          case "pectoral_n","pectoral_p" -> {
             j=s.side*(-.33f-.33f*pressure+.22f*a*cos(t+s.side*.36f));
             r=s.side*(.22f+.19f*pressure+.071f*a*sin(t-.2f));
             p=.078f*a*cos(2*t);
          }
          case "pelvic_n","pelvic_p"->{
             j=s.side*(-.61f-.18f*pressure-.13f*a*sin(t));r=s.side*(.26f+.10f*pressure);}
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
