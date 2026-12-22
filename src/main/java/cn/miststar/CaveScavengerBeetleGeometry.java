package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Low aquatic scavenger silhouette; +Y down, -Z forward. Model pixels before SCALE. */
public final class CaveScavengerBeetleGeometry {
    private CaveScavengerBeetleGeometry() {}
    public static final String ID="cave_scavenger_beetle";
    public static final int ATLAS=256, CYCLE=44;
    public static final float SCALE=.34f;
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
    public static final int UPPER=4, LOWER=5, LEGS=8;
    // Keep one full texel on slender faces while reducing their physical thickness.
    public static float inset(String material){
        return switch(material){
            case "hip" -> .28f;
            case "knee" -> .38f;
            case "leg","shin","tip" -> .12f; case "feelTip" -> .10f;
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
        // Compact carapace with inset belly, blunt head and folded shell ridge.
        a.box("carapace",-4.89f,-3.37f,-4.14f,10,5,10);
        a.box("crown",-3.95f,-4.59f,-3.43f,8,2,8);
        a.box("keel",-2.98f,-5.07f,-2.67f,6,1,6);
        a.box("collar",-4.38f,-2.58f,-6.43f,9,4,4);
        a.box("collar",-3.85f,-2.92f,4.2f,8,4,3);
        a.box("belly",-3.42f,.75f,-4.7f,7,2,9);
        a.box("rim",-5.25f,.56f,-3.36f,2,2,7);
        a.box("rim",3.53f,.44f,-3.31f,2,2,7);
        a.finish("body","",0,0,0,-1);
        a.box("head",-3.83f,-2.37f,-2.13f,8,4,4);
        a.box("visor",-3.24f,-2.96f,-2.46f,6,2,4);
        a.box("head",-2.77f,-1.27f,-3.67f,5,2,3);
        a.box("jaw",-2.38f,-.12f,-4.24f,2,1,2);
        a.box("jaw",.6f,-.09f,-4.19f,2,1,2);
        a.box("eye",-4.11f,-1.43f,-2.54f,1,2,2);
        a.box("eye",3.2f,-1.65f,-2.7f,1,2,2);
        a.finish("head","body",0,-.22f,-5.81f,-1);
        for(int i=0;i<2;i++){
            int d=i==0?-1:1;
            a.box("antenna",-.5f,-.88f,-3.39f,1,1,4);
            a.box("antenna",-.48f+d*.38f,-1.24f,-6.21f,1,1,3);
            a.box("feelTip",-.48f+d*.61f,-1.59f,-7.99f,1,1,2);
            a.finish("feel"+i,"head",d*1.65f,-.41f,-3.1f,i);
        }
        // Rounded half-rails and shingled, flexible abdomen. No claws or external body-fluid marking.
        for(int i=0;i<4;i++){
            int w=8-i;
            a.box("abdomen",-w*.5f,-2.99f+.37f*i,-1.34f,w,4,5);
            a.box("ring",-w*.5f-.25f,-2.41f+.41f*i,-.83f,w+1,3,2);
            a.box("crown",-(w-2)*.5f,-3.42f+.43f*i,-1.02f,w-2,2,4);
            a.box("belly",-(w-2)*.5f-.17f,-.15f+.17f*i,-.77f,w-2,2,4);
            a.finish("tail"+i,i==0?"body":"tail"+(i-1),0,i==0?-.10f:.20f,i==0?6.03f:3.63f,i);
        }
        a.box("tailBase",-1.62f,-1.51f,-1.68f,3,2,5);
        a.box("fan",-3.53f,-1.25f,-.38f,3,1,3);
        a.box("fan",.54f,-1.31f,-.42f,3,1,3);
        a.box("fanTip",-2.92f,-1.17f,2.18f,2,1,2);
        a.box("fanTip",.96f,-1.2f,2.14f,2,1,2);
        a.box("fan",-1.51f,-1.31f,1.17f,3,1,4);
        a.finish("fan","tail3",0,.11f,3.34f,4);
        for(int i=0;i<LEGS;i++){
            a.box("hip",-.91f,-.52f,-.91f,2,2,2);
            a.box("leg",-.49f,.66f,-.51f,1,3,1);
            a.box("knee",-.92f,2.83f,-.91f,2,2,2);
            a.finish("upper"+i,"body",0,0,0,i);
            a.box("shin",-.49f,-.31f,-.48f,1,4,1);
            a.box("tip",-.5f,3.08f,-.5f,1,2,1);
            a.finish("lower"+i,"body",0,0,0,i);
        }
        return List.copyOf(a.sections);
    }
    public static final List<Section> SECTIONS=build();
    private static double unit(float x){return Float.isFinite(x)?Math.max(0,Math.min(1,x)):0;}
    private static double phase(float age){return Float.isFinite(age)?(age%CYCLE)/CYCLE:0;}
    private static double mix(double a,double b,double t){return a+(b-a)*t;}
    /** Sand-level small-step loop and a separate swept-foot swimming pose. Locomotion is visual only. */
    public static Limb limb(int i,float age,float step,float swim){
        int sign=i<4?-1:1,row=i%4;
        double u=unit(swim),p=phase(age)+row*.17+(sign<0?.5:0);p-=Math.floor(p);
        double stride=(p<.52?-1+2*p/.52:Math.cos(Math.PI*(p-.52)/.48));
        double lift=p<.52?0:Math.sin(Math.PI*(p-.52)/.48)*unit(step);
        double sweep=2*Math.PI*(phase(age)-.145*row+(sign<0?.07:0));
        Vec hip=new Vec(sign*(row==0?3.9:4.38),.31,-3.48+row*2.53);
        double x=mix(row==3?8.25:8.74,7.7+.58*Math.cos(sweep),u);
        double y=mix(5.82-1.03*lift,3.5-.66*Math.sin(sweep),u);
        double z=mix(hip.z+(row-1.35)*1.15+1.01*unit(step)*stride,hip.z+1.49+1.62*Math.sin(sweep),u);
        Vec foot=new Vec(sign*x,y,z);
        Vec delta=foot.minus(hip);double dist=delta.len();Vec d=delta.mul(1/dist);
        Vec up=new Vec(sign*.29,-1,-.19),off=up.minus(d.mul(d.dot(up)));
        double a=(UPPER*UPPER-LOWER*LOWER+dist*dist)/(2*dist);
        Vec knee=hip.plus(d.mul(a)).plus(off.mul(Math.sqrt(UPPER*UPPER-a*a)/off.len()));
        return new Limb(hip,knee,foot,lift>1e-5);
    }
    private static Pose point(Vec a,Vec b){
        Vec q=b.minus(a);
        return new Pose((float)a.x,(float)a.y,(float)a.z,
          (float)Math.atan2(q.z,Math.hypot(q.x,q.y)),0,(float)-Math.atan2(q.x,q.y),true);
    }
    public static Pose pose(Section s,float age,float step,float swim){
        String id=s.id;
        double u=unit(swim),t=phase(age)*2*Math.PI;
        if(id.startsWith("upper")||id.startsWith("lower")){
            var l=limb(s.index,age,step,swim);
            return id.startsWith("upper")?point(l.hip,l.knee):point(l.knee,l.foot);
        }
        if(id.equals("body"))return new Pose(0,(float)(-6.43-u*(4.63+.27*Math.cos(t))),0,(float)(.049*u*Math.sin(t)),0,(float)(.039*u*Math.cos(t)),true);
        if(id.equals("head"))return new Pose(s.x,s.y,s.z,(float)(-.034*u*Math.cos(t)),0,0,true);
        if(id.startsWith("tail")||id.equals("fan")){
            double v=t-s.index*.64;
            return new Pose(s.x,s.y,s.z,(float)(.027+u*(.144*Math.cos(v)-.044)),
                (float)(u*.073*Math.sin(v+.78)),0,true);
        }
        if(id.startsWith("feel")){
            int d=s.index==0?1:-1;
            return new Pose(s.x,s.y,s.z,(float)(.07+(.04+.08*u)*Math.cos(t+.83*s.index)),
                (float)(d*(.23+(.04+.09*u)*Math.sin(t+.66*s.index))),0,true);
        }
        return new Pose(s.x,s.y,s.z,0,0,0,true);
    }
}
