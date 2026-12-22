package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Porous living sac fused to a plain white cone; anterior -Z and model Y down. All offsets in model pixels, angles in radians.
 * Shape, colour, pose amplitudes and dimensions are artistic interpretations. */
public final class SkyConeSnailGeometry {
    private SkyConeSnailGeometry() {}
    public static final int ATLAS=256;
    public static final String ID="sky_cone_snail";
    public static final float SCALE=.48f;
    public static final int CYCLE=72;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d) {}
    public record Section(String id,String parent,float x,float y,float z,int side,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible,float sx,float sy,float sz) {}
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
    public static final double[] VENT={.838,-.308,-.455};
    public static final int WINDOW_BANDS=3,WINDOWS_AROUND=8;
    private static final float[] WINDOW_Y={12.35f,15.49f,18.52f};
    private static final float[] WINDOW_R={5.0f,4.07f,3.28f};
    private static boolean sac(double x,double y,double z){
        double r=Math.sqrt(x*x/(12.55*12.55)+y*y/(11.85*11.85)+z*z/(12.6*12.6));
        if (r>1+.016*Math.sin(.57*z+.42*y)+.012*Math.cos(.5*x-.43*z))return false;
        // One demonstrated actual vent connects to the hollow sac. The other specks are raised nodules.
        if(r<.525)return false;
        double dot=x*VENT[0]+y*VENT[1]+z*VENT[2],r2=x*x+y*y+z*z-dot*dot;
        double aperture=1.87*(.77+.25*Math.max(0,Math.min(1,(dot-5.5)/4.3)));
        return dot>5.5&&r2<aperture*aperture?false:true;
    }
    /** Maximal row intervals under consecutive z levels, then identical x/z footprint extends through y. */
    private static void sacBoxes(Builder a){
        int n=28;boolean[][][] mask=new boolean[n][n][n];
        for(int y=0;y<n;y++)for(int z=0;z<n;z++)for(int x=0;x<n;x++)
            mask[y][z][x]=sac(x-n/2+.5,y-n/2+.5,z-n/2+.5);
        for(int y=0;y<n;y++)for(int z=0;z<n;z++)for(int x=0;x<n;x++)if(mask[y][z][x]){
            int w=0,h=1,d=1;while(x+w<n&&mask[y][z][x+w])w++;
            depths:
            for(int q=z+1;q<n;q++){
               for(int r=x;r<x+w;r++)if(!mask[y][q][r])break depths;
               d++;
            }
            heights:
            for(int q=y+1;q<n;q++){
               for(int j=z;j<z+d;j++)for(int i=x;i<x+w;i++)if(!mask[q][j][i])break heights;
               h++;
            }
            for(int j=y;j<y+h;j++)for(int k=z;k<z+d;k++)for(int i=x;i<x+w;i++)mask[j][k][i]=false;
            a.box("tissue",x-n/2,y-n/2,z-n/2,w,h,d);
        }
    }
    private static void collar(Builder a,String mat,float y,int h,int w,int d){
        int core=Math.max(1,Math.round(d*.66f)), step=Math.max(1,Math.round(w*.70f));
        int front=(d-core)/2, back=d-core-front;
        a.box(mat,-w*.5f,y,-core*.5f,w,h,core);
        if(front>0)a.box(mat,-step*.5f,y,-core*.5f-front,step,h,front);
        if(back>0)a.box(mat,-step*.5f,y,core*.5f,step,h,back);
    }
    private static String facet(int level,int side){return "facet_"+level+"_"+side;}
    private static List<Section> build(){
        var a=new Builder();
        a.finish("root","",0,0,0,0);
        sacBoxes(a);
        for(int i=0;i<39;i++){
            // Nodules are modeled as a fine dense surface, not assigned pores or abilities.
            double w=1-(i+.5)*2/39,t=i*2.399963;
            double h=Math.sqrt(Math.max(0,1-w*w));
            double x=12.18*h*Math.cos(t),y=11.55*w,z=12.16*h*Math.sin(t);
            double dot=x*VENT[0]+y*VENT[1]+z*VENT[2];
            if(dot>7 && x*x+y*y+z*z-dot*dot<14.5)continue;
            a.box(i%4==0?"nodule_dusk":"nodule",(float)x-.42f,(float)y-.52f,(float)z-.45f,1,i%7==0?2:1,1);
        }
        a.finish("sac","root",0,0,0,0);
        // The white tapered shell points down (+Y); broad end joins the sac.
        collar(a,"saddle",-3.4f,5,14,13);
        collar(a,"shell",.24f,5,15,14);
        collar(a,"shell",3.94f,4,13,12);
        collar(a,"shell",7.03f,4,11,11);
        collar(a,"shell",9.78f,2,10,10);
        // Ring sills between rows close off the wet internal chamber behind the windows.
        collar(a,"shell",13.52f,2,6,6);
        collar(a,"shell",16.54f,2,5,5);
        collar(a,"chamber",11.69f,9,4,4);
        collar(a,"shell",19.83f,2,6,6);
        collar(a,"shell",21.55f,2,4,4);
        collar(a,"shell",23.24f,2,3,3);
        collar(a,"point",24.86f,2,2,2);
        collar(a,"point",26.58f,1,1,1);
        a.finish("cone","root",0,9.7f,0,0);
        // Tissue skirts run down a little way on the expanded sac, never become the cone itself.
        for(int i=0;i<5;i++){
            float t=(float)(Math.PI*i*2/5+.42),x=(float)Math.cos(t),z=(float)Math.sin(t);
            int h=i%3==0?8:7;
            a.box("fold",x*5.17f-2.4f,-1.60f,z*5.17f-2.15f,5,h,5);
            a.box("fold",x*5.51f-1.96f,3.02f,z*5.51f-1.72f,4,i%2==0?8:7,4);
            a.box("fold",x*4.8f-1.33f,9.23f,z*4.8f-1.15f,3,i%3==0?5:4,3);
            if(i%2==0)a.box("fold",x*4.50f-.96f,11.42f,z*4.50f-.99f,2,3,2);
        }
        a.finish("drape","root",0,9.6f,0,0);
        for(int level=0;level<WINDOW_BANDS;level++) for(int k=0;k<WINDOWS_AROUND;k++){
            float theta=(float)(k*Math.PI/4+(level%2)*Math.PI/8),r=WINDOW_R[level];
            String f=facet(level,k);
            // Open aperture of the proper shell, with solid lintels and left/right pillars.
            int span=level==0?5:level==1?4:3, hole=span-2;
            a.box("shell_lintel",-span*.5f,-1.60f,-.60f,span,1,2);
            a.box("shell_lintel",-span*.5f,.65f,-.61f,span,1,2);
            a.box("shell_post",-span*.5f,-.72f,-.61f,1,2,2);
            a.box("shell_post",span*.5f-1,-.72f,-.61f,1,2,2);
            a.finish(f,"cone",-(float)Math.sin(theta)*r,WINDOW_Y[level],-(float)Math.cos(theta)*r,0);
            a.box("eye_white",-1.03f,-1.06f,.73f,2,2,2);
            a.box("eye_lobe",-1.04f,-1.07f,.59f,2,2,1);
            a.box("eye_dark",-.49f,-.55f,.24f,1,1,1);
            a.box("eye_glint",-.67f,-.77f,.15f,1,1,1);
            a.finish("ocular_"+level+"_"+k,f,0,-.02f,0,0);
            // Thin clear solid sited in the opening in front of the represented ocular body.
            a.box("crystal",-(hole+1)*.5f+.02f,-.89f,-.79f,hole+1,2,1);
            a.finish("crystal_"+level+"_"+k,f,0,0,0,0);
        }
        return List.copyOf(a.parts);
    }
    public static final List<Section> SECTIONS=build();
    private static float unit(float a){return Float.isFinite(a)?Math.max(0,Math.min(1,a)):0;}
    private static float sin(float a){return (float)Math.sin(a);}
    private static float cos(float a){return (float)Math.cos(a);}
    /** Three dimensional insets leave genuine clear eye openings, while keeping clean integral UV widths. */
    public static double[] inset(String material){ return switch(material){
        case "crystal"->new double[]{0,0,.395};
        case "shell_post"->new double[]{.23,0,0};
        case "shell_lintel"->new double[]{0,.15,0};
        case "eye_white"->new double[]{.28,.29,.17};
        case "eye_lobe"->new double[]{.46,.46,.08};
        case "eye_dark"->new double[]{.155,.17,.39};
        case "eye_glint"->new double[]{.33,.33,.465};
        default->new double[]{0,0,0};
    }; }
    /** Two independently selectable art blends, not flight or weather. eye fixed in its chamber. */
    public static Pose pose(Section s,float age,float contraction,float floating){
        float b=unit(contraction),f=unit(floating),t=Float.isFinite(age)?(float)(age*2*Math.PI/CYCLE):0;
        float w=b*b*(3-2*b),ax=1-.207f*w,ay=1-.308f*w,az=1-.194f*w;
        float x=s.x,y=s.y,z=s.z,p=0,j=0,r=0;
        switch(s.id){
          case "root"->{y-=.75f*f*cos(t);p=.062f*f*sin(t);j=.08f*f*cos(.5f*t);r=.067f*f*sin(t+.27f);ax=ay=az=1;}
          case "cone"->{y*=ay;ax=ay=az=1;}
          case "drape"->{y*=ay; ax=az=1-.035f*w;ay=1-.72f*w;}
          case "sac"->{}
          default->{
              if(s.id.startsWith("facet_"))j=(float)(Integer.parseInt(s.id.substring(s.id.lastIndexOf('_')+1))*Math.PI/4+((s.id.charAt(6)-'0')%2)*Math.PI/8);
              ax=ay=az=1;
          }
        }
        return new Pose(x,y,z,p,j,r,true,ax,ay,az);
    }
}
