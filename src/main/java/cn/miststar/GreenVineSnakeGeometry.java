package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Elongated emerald snake suspended near a cliff face; +Y down, -Z forward. Model pixels before SCALE. */
public final class GreenVineSnakeGeometry {
    private GreenVineSnakeGeometry() {}
    public static final String ID="green_vine_snake";
    public static final int ATLAS=256, CYCLE=118;
    public static final float SCALE=.43f;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d) {}
    public record Section(String id,String parent,float x,float y,float z,int index,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible) {}
    private static final class Build {
        final List<Section> sections=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        final int[] sky=new int[ATLAS];
        void box(String mat,float x,float y,float z,int w,int h,int d){
            int du=2*(w+d),dv=d+h,u=-1,v=ATLAS;
            for(int q=1;q+du<ATLAS;q++){
                int top=1;
                for(int j=q;j<=q+du;j++) top=Math.max(top,sky[j]);
                if(top<v){v=top;u=q;}
            }
            if(u<0||v+dv>=ATLAS) throw new IllegalStateException("Atlas overflow");
            for(int j=u;j<=u+du;j++) sky[j]=v+dv+1;
            boxes.add(new Box(mat,u,v,x,y,z,w,h,d));
        }
        void finish(String id,String parent,float x,float y,float z,int i){
            sections.add(new Section(id,parent,x,y,z,i,List.copyOf(boxes)));
            boxes.clear();
        }
    }
    public static final int LINKS=17;
    private static final int[] W={1,1,2,2,3,3,3,4,4,4,4,4,3,3,3,3,3};
    private static final int[] D={1,1,1,2,2,2,2,2,2,2,2,2,2,2,2,2,2};
    private static List<Section> build(){
        var a=new Build();
        for(int i=0;i<LINKS;i++){
            int w=W[i],d=D[i];
            float j=i*.0031f;
            a.box("greenSkin",-w*.50f,-.35f+j,-d*.50f,w,4,d);
            if(w>=3){
                a.box("keel",-(w-2)*.5f+.09f,-.21f+j,-d*.5f-.33f,w-2,3,1);
                a.box("belly",-(w-1)*.5f-.14f,.09f+j,d*.5f-.64f,w-1,3,1);
            } else if(i==0){
                a.box("tailTip",-.47f,-1.16f,-.49f,1,2,1);
            }
            a.finish("coil"+i,"",0,0,0,i);
        }
        a.box("neck",-1.56f,-.79f,-1.03f,3,3,2);
        a.box("head",-2.04f,.63f,-1.37f,4,3,3);
        a.box("brow",-1.60f,.82f,-1.71f,3,3,1);
        a.box("head",-1.31f,3.13f,-1.21f,3,2,2);
        a.box("snout",-.98f,4.58f,-1.03f,2,2,2);
        a.box("tip",-.47f,5.98f,-.89f,1,1,1);
        a.box("jaw",-1.08f,2.35f,.54f,2,3,1);
        a.box("eye",-2.06f,1.37f,-1.52f,1,1,1);
        a.box("eye",1.15f,1.31f,-1.55f,1,1,1);
        a.finish("head","",0,0,0,LINKS);
        return List.copyOf(a.sections);
    }
    public static final List<Section> SECTIONS=build();
    private static double unit(float x){return Float.isFinite(x)?Math.min(1,Math.max(0,x)):0;}
    private static double x(double i,double t,double a){
        double y=Math.max(0,i/LINKS);
        double fixed=1.51*Math.sin(.55*i-.29)-.64*Math.sin(.28*i+.48)+.064*i;
        return fixed+(1.56*y*y+.11*y)*a*Math.sin(t-.47*i);
    }
    private static double z(double i,double t,double a){
        double r=Math.max(0,i/LINKS);
        // Rear skin approaches, but never crosses, the virtual wall z=0.
        double away=.77*Math.sin(.42*i+.27);
        return -1.35-.43*away*away-.51*r*r-.68*r*r*a*(.5+.5*Math.cos(t-.61*i));
    }
    /** Wall-adjacent display only. Highest endpoint stays anchored; no climbing or interaction hooks. */
    public static Pose pose(Section s,float age,float sway) {
        double a=unit(sway),t=a==0?0:(Float.isFinite(age)?age%CYCLE:0)*2*Math.PI/CYCLE;
        int i=s.index;
        double dx=x(i+.45,t,a)-x(i-.45,t,a);
        double dz=z(i+.45,t,a)-z(i-.45,t,a);
        double dy=.90*3.18;
        return new Pose((float)x(i,t,a),i*3.18f,(float)z(i,t,a),
            (float)Math.atan2(dz,Math.hypot(dx,dy)),0,(float)-Math.atan2(dx,dy),true);
    }
}
