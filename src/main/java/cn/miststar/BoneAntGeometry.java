package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Tiny conservative ant silhouette; +Y down, -Z forward. Model pixels before SCALE. */
public final class BoneAntGeometry {
    private BoneAntGeometry() {}
    public static final String ID="bone_ant";
    public static final int ATLAS=256, CYCLE=36;
    public static final float SCALE=.24f;
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d) {}
    public record Section(String id,String parent,float x,float y,float z,int index,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible) {}
    public record Vec(double x,double y,double z) {
        Vec plus(Vec q){return new Vec(x+q.x,y+q.y,z+q.z);}
        Vec minus(Vec q){return new Vec(x-q.x,y-q.y,z-q.z);}
        Vec mul(double s){return new Vec(x*s,y*s,z*s);}
        double dot(Vec q){return x*q.x+y*q.y+z*q.z;}
        double len(){return Math.sqrt(dot(this));}
    }
    public record Limb(Vec hip,Vec knee,Vec foot,boolean lifting) {}
    public static final int UPPER=6, LOWER=8;
    // Keep one full texel on slender faces while reducing their physical thickness.
    public static float inset(String material){
        return switch(material){
            case "hip" -> .28f;
            case "knee" -> .38f;
            case "leg","shin","tip" -> .12f;
            default -> 0;
        };
    }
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
    private static List<Section> build(){
        var a=new Build();
        a.box("thorax",-2.49f,-6.21f,-3.65f,5,4,7);
        a.box("saddle",-1.96f,-7.17f,-2.78f,4,2,4);
        a.box("thorax",-2.11f,-6.86f,-4.76f,4,4,3);
        a.box("shoulder",-2.82f,-5.18f,-2.65f,6,2,5);
        a.box("neck",-1.54f,-5.99f,-5.55f,3,3,2);
        a.box("waist",-1.14f,-5.03f,2.78f,2,2,4);
        a.box("node",-1.53f,-5.73f,4.32f,3,3,2);
        a.finish("thorax","",0,0,0,-1);
        a.box("belly",-2.57f,-1.61f,-1.35f,5,4,3);
        a.box("gaster",-3.08f,-2.33f,.85f,6,5,4);
        a.box("gaster",-2.62f,-2.11f,3.92f,5,4,3);
        a.box("gaster",-1.65f,-1.54f,6.37f,3,3,2);
        a.box("rear",-1.04f,-1.14f,8.12f,2,2,1);
        a.box("crest",-2.04f,-2.97f,1.32f,4,2,4);
        a.finish("gaster","",0,-4.97f,6.52f,-1);
        a.box("head",-3.02f,-2.25f,-2.26f,6,4,5);
        a.box("face",-2.48f,-2.72f,-3.1f,5,4,2);
        a.box("face",-2.11f,-2.54f,1.84f,4,4,2);
        a.box("pate",-2.53f,-2.9f,-1.35f,5,2,3);
        a.box("eye",-3.42f,-1.52f,-2.02f,1,2,2);
        a.box("eye",2.44f,-1.47f,-2.08f,1,2,2);
        a.box("jaw",-2.28f,.21f,-4.47f,2,1,3);
        a.box("jaw",.48f,.16f,-4.38f,2,1,3);
        a.box("jawtip",-1.73f,.31f,-5.23f,1,1,1);
        a.box("jawtip",.65f,.25f,-5.25f,1,1,1);
        a.finish("head","",0,-5.09f,-7.16f,-1);
        // Optional held composite flake. Mounted in the grasp, never modeled as living ant anatomy.
        a.box("slate",-3.38f,-1.38f,-2.51f,6,2,4);
        a.box("shell",-3.85f,-1.52f,-.85f,3,2,3);
        a.box("slate",1.72f,-1.26f,-3.42f,3,2,3);
        a.box("shell",-2.09f,-2.01f,-1.71f,3,1,3);
        a.box("facet",-.13f,-2.27f,-2.83f,3,1,2);
        a.box("binder",-.94f,.11f,-.58f,3,1,3);
        a.finish("cargo","head",0,.31f,-5.32f,-1);
        for(int i=0;i<2;i++){
            int s=i==0?-1:1;
            a.box("antenna",-.51f,-2.35f,-2.54f,1,3,3);
            a.box("antenna",s*.53f-.5f,-3.25f,-3.37f,1,1,2);
            a.box("antennaEnd",s*1.04f-.5f,-3.59f,-5.04f,1,1,2);
            a.finish("feel"+i,"head",s*1.62f,-1.7f,-2.32f,i);
        }
        for(int i=0;i<6;i++){
            a.box("hip",-.89f,-.57f,-.91f,2,2,2);
            a.box("leg",-.5f,.82f,-.49f,1,5,1);
            a.box("knee",-.96f,4.71f,-.95f,2,2,2);
            a.finish("upper"+i,"",0,0,0,i);
            a.box("shin",-.47f,-.35f,-.49f,1,6,1);
            a.box("tip",-.49f,5.08f,-.48f,1,3,1);
            a.finish("lower"+i,"",0,0,0,i);
        }
        return List.copyOf(a.sections);
    }
    public static final List<Section> SECTIONS=build();
    private static double unit(float x){return Float.isFinite(x)?Math.min(1,Math.max(0,x)):0;}
    private static double phase(float age){
        return Float.isFinite(age)?(age%CYCLE)/CYCLE:0;
    }
    /** Symmetric alternating tripods. A two-link knee solve keeps each planted tip close to substrate.
     * Only visual motion; no pathing, attacking, fragment pickup or behavior hooks. */
    public static Limb limb(int i,float age,float walk){
        var s=i<3?-1:1;var row=i%3;
        double t=phase(age)+((i%2==0)?0:.5);t-=Math.floor(t);
        double w=unit(walk), stride=row==1?1.18:1.34;
        double swept=(t<.5?(-1+4*t):Math.cos((t-.5)*2*Math.PI))*stride*w;
        double lift=(t<.5?0:Math.sin(2*Math.PI*(t-.5)))*1.34*w;
        Vec hip=new Vec(s*2.22,-4.14,-2.71+row*2.39);
        Vec foot=new Vec(s*(row==1?10.52:8.97),-.67-lift,
          (row==0?-8.28:row==1?.03:10.13)+swept);
        Vec delta=foot.minus(hip);
        double dist=delta.len();
        double fromHip=(UPPER*UPPER-LOWER*LOWER+dist*dist)/(2*dist);
        Vec d=delta.mul(1/dist), up=new Vec(0,-1,0);
        Vec off=up.minus(d.mul(d.dot(up)));
        Vec knee=hip.plus(d.mul(fromHip)).plus(off.mul(Math.sqrt(UPPER*UPPER-fromHip*fromHip)/off.len()));
        return new Limb(hip,knee,foot,lift>1e-5);
    }
    private static Pose point(Vec a,Vec b){
        Vec q=b.minus(a);
        return new Pose((float)a.x,(float)a.y,(float)a.z,
            (float)Math.atan2(q.z,Math.hypot(q.x,q.y)),0,(float)-Math.atan2(q.x,q.y),true);
    }
    public static Pose pose(Section s,float age,float walk,boolean carrying){
        double t=2*Math.PI*phase(age),w=unit(walk);
        String id=s.id;
        if(id.startsWith("upper")||id.startsWith("lower")){
            Limb l=limb(s.index,age,walk);
            return id.startsWith("upper")?point(l.hip,l.knee):point(l.knee,l.foot);
        }
        float p=0,yaw=0,r=0;
        if(id.equals("gaster")){p=(float)(.036*w*Math.sin(t));yaw=(float)(.04*w*Math.cos(t));}
        else if(id.equals("head")){p=(float)(.023*w*Math.sin(t+.22));}
        else if(id.startsWith("feel")){
            yaw=(s.index==0?.41f:-.41f)+(float)(.11*w*Math.sin(t+.98*s.index));
            p=(float)(.058*w*Math.cos(t+.71*s.index));
        } else if(id.equals("cargo")){yaw=-.32f;r=.19f;}
        return new Pose(s.x,s.y,s.z,p,yaw,r,!id.equals("cargo")||carrying);
    }
}
