package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Pointed silver serpent and a folding soft tail fan; +Y down, -Z forward. Model pixels before SCALE. */
public final class MirrorSnakeGeometry {
    private MirrorSnakeGeometry() {}
    public static final String ID="mirror_snake";
    public static final int ATLAS=256, CYCLE=86;
    public static final float SCALE=.68f;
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
    public static final int RINGS=15, PLEATS=9;
    private static final int[] WIDTH={4,5,6,6,6,6,6,6,5,5,5,4,4,3,3};
    private static final int[] PLEAT_LENGTH={7,9,10,11,12,11,10,9,7};
    private static List<Section> build(){
        var a=new Build();
        for(int i=0;i<RINGS;i++){
            int w=WIDTH[i],h=i>=12?2:3;
            float z=.0051f*i;
            a.box("skin",-w*.5f+.033f,-h-.39f,z-2.11f,w,h,5);
            a.box("dorsal",-(w-2)*.5f-.05f,-h-1.28f,z-1.87f,w-2,1,4);
            a.box("belly",-(w-1)*.5f+.096f,-1.03f,z-2.06f,w-1,1,5);
            if(i==0){
                a.box("head",-2.18f,-3.04f,-4.08f,4,3,4);
                a.box("head",-1.63f,-2.78f,-5.81f,3,2,3);
                a.box("head",-1.03f,-2.64f,-6.92f,2,2,2);
                a.box("snout",-.51f,-2.05f,-7.49f,1,1,1);
                a.box("brow",-1.51f,-3.64f,-4.29f,3,1,3);
                a.box("lip",-1.29f,-1.57f,-5.13f,3,1,3);
                a.box("eye",-2.45f,-2.64f,-4.07f,1,1,1);
                a.box("eye", 1.16f,-2.61f,-4.12f,1,1,1);
            }
            if(i==RINGS-1) a.box("tailStem",-.95f,-2.3f,1.14f,2,2,3);
            a.finish("ring"+i,"",0,0,0,i);
        }
        a.box("tailStem",-1.04f,-.63f,-.64f,2,1,3);
        a.finish("fan","ring"+(RINGS-1),0,-2.02f,2.96f,0);
        for(int j=0;j<PLEATS;j++){
            int length=PLEAT_LENGTH[j];
            int inner=length/2;
            a.box("rib",-.48f,-.49f,-.37f,1,1,inner+1);
            a.box("fanWeb",-1.03f,-.52f,inner*.30f,2,1,inner);
            a.finish("rib"+j,"fan",0,0,0,j);
            int outer=length-inner;
            a.box("fanWeb",-1.55f,-.51f,-.47f,3,1,outer);
            a.box("scallop",-1.09f,-.5f,outer-.81f,2,1,2);
            a.finish("edge"+j,"rib"+j,0,0,inner,j);
        }
        return List.copyOf(a.sections);
    }
    public static final List<Section> SECTIONS=build();
    public static float insetY(String s){return s.equals("fanWeb")||s.equals("scallop")?.393f:s.equals("rib")?.323f:0;}
    private static double unit(float v){return Float.isFinite(v)?Math.min(1,Math.max(0,v)):0;}
    private static double blend(double a,double b,double x){return a+(b-a)*x;}
    private static double x(double i,double t,double w){
        return 4.68*Math.sin(i*.43-.98)+.93*Math.sin(i*.86+.31)+w*1.31*Math.sin(t-i*.46);
    }
    /** No forward motion or attacks; all authored states share an identical set of physical parts. */
    public static Pose pose(Section s,float age,float sway,float spread){
        double w=unit(sway),p=unit(spread),e=p*p*(3-2*p);
        double t=w==0?0:(Float.isFinite(age)?age%CYCLE:0)*2*Math.PI/CYCLE;
        var id=s.id;int i=s.index;
        if(id.startsWith("ring")){
            double dx=x(i+.5,t,w)-x(i-.5,t,w);
            return new Pose((float)x(i,t,w),-.04f-.012f*i,(float)((i-6.5)*3.11),0,(float)Math.atan2(dx,3.11),0,true);
        }
        if(id.equals("fan"))
            return new Pose(s.x,s.y,s.z,(float)blend(.011,.035,e),0,(float)(.041*w*Math.sin(t+.7)),true);
        if(id.startsWith("rib")){
            double d=i-4;
            return new Pose((float)(d*blend(.093,.17,e)),(float)(d*blend(.195,.038,e)),s.z,
                (float)blend(-.03+.015*d,-.025+.006*d,e),(float)(d*blend(.034,.235,e)),
                (float)blend(d*.13,((i&1)==0?.095:-.095),e),true);
        }
        if(id.startsWith("edge")){
            return new Pose(s.x,s.y,s.z,(float)blend(.025+.02*(i-4),-.031,e),
                (float)((i-4)*blend(.002,.009,e)),(float)blend(.04*(i-4),.02*(i-4),e),true);
        }
        return new Pose(s.x,s.y,s.z,0,0,0,true);
    }
}
