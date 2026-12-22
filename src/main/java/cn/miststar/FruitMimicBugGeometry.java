package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Hundred-split-fruit mimic silhouette; +Y down, -Z forward. Model pixels before SCALE. */
public final class FruitMimicBugGeometry {
    private FruitMimicBugGeometry() {}
    public static final String ID="fruit_mimic_bug";
    public static final int ATLAS=256, CYCLE=48;
    public static final float SCALE=.55f;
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
    public record Limb(Vec hip,Vec knee,Vec foot) {}
    public static final int LINKS=6;
    public static final double UPPER=4.5, LOWER=5.5;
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
        void band(String mat,int x,int z,int y,int w,int d,int h){
            int u=Math.round(d*.37f),v=Math.round(d*.72f);
            int[] cuts={-d,-v,-u,u,v,d};
            int[] ws={w-3,w-1,w,w-1,w-3};
            for(int i=0;i<5;i++){
                int half=Math.max(2,ws[i]);
                box(mat,x-half+(i==1?1:0),y,z+cuts[i],2*half,h,cuts[i+1]-cuts[i]);
            }
        }
        void finish(String id,String parent,float x,float y,float z,int i){
            sections.add(new Section(id,parent,x,y,z,i,List.copyOf(boxes)));
            boxes.clear();
        }
    }
    private static List<Section> define(){
        var a=new Build();
        // Core below the rind; same parts in fruit and extended states.
        a.box("underside",-3.96f,2,-4.98f,8,4,11);
        a.box("collar",-3.29f,2.65f,-6.2f,7,3,5);
        a.box("underside",-1.43f,5.06f,-1.72f,3,2,5);
        a.finish("body","",0,0,0,-1);
        a.band("basal", 0,1,   6, 5,5,2);
        a.band("peel",  0,0,   4, 8,7,2);
        a.band("peel",  0,0,   2, 9,8,2);
        a.band("peel", -1,0,  -2,10,9,4);
        a.band("peel", -1,0,  -5, 9,8,3);
        a.band("peel",  0,1,  -8, 8,7,3);
        a.band("crown", 1,1, -10, 5,5,2);
        a.box("calyx",-.95f,-11.77f,-.48f,4,2,4);
        a.box("calyx",1.53f,-12.38f,.3f,2,2,3);
        a.box("bract",-3.35f,-10.62f,.63f,3,1,2);
        a.box("bract",3.04f,-10.49f,.8f,3,1,2);
        a.box("bract",1.14f,-10.61f,-2.25f,2,1,3);
        a.finish("rind","body",0,0,0,-1);
        a.box("head",-2.95f,-1.43f,-2.97f,6,4,5);
        a.box("face",-2.36f,-.93f,-4.13f,5,3,2);
        a.box("brow",-2.51f,-2.43f,-2.78f,5,2,3);
        a.box("eye",-3.3f,-.58f,-2.89f,1,2,2);
        a.box("eye",2.37f,-.63f,-2.83f,1,2,2);
        a.box("chin",-1.68f,1.88f,-3.48f,3,1,3);
        a.finish("head","body",0,0,0,-1);
        for(int i=0;i<2;i++){
            int side=i==0?-1:1;
            a.box("antenna",-.44f,-1.57f,-1.81f,1,2,2);
            a.box("antenna",-.46f+side*.4f,-2.41f,-3.33f,1,1,2);
            a.box("antennaEnd",-.44f+side*.85f,-2.76f,-4.16f,1,1,1);
            a.finish("antenna"+i,"head",side*1.76f,-1.19f,-2.44f,i);
        }
        for(int i=0;i<LINKS;i++){
            a.box("hip",-.94f,-.6f,-.96f,2,2,2);
            a.box("leg",-.49f,.72f,-.51f,1,4,1);
            a.box("knee",-.97f,3.38f,-.92f,2,2,2);
            a.finish("upper"+i,"body",0,0,0,i);
            a.box("shin",-.48f,-.43f,-.5f,1,4,1);
            a.box("tip",-.49f,3.47f,-.51f,1,2,1);
            a.finish("lower"+i,"body",0,0,0,i);
        }
        // 复用头甲和触须末节纹理，受惊时展开两对带钩的口器
        for (int i=0;i<4;i++) {
            int side=i%2==0?-1:1;
            a.sections.add(new Section("clasp"+i,"head",side*(i<2?2.24f:1.34f),i<2?.8f:2f,-3.2f,i,
                    List.of(new Box("jaw",25,38,-1,-.5f,-2.8f,2,1,3),
                            new Box("tip",144,41,-.5f,-1.35f,-3.2f,1,2,1),
                            new Box("hook",52,39,-.5f-side*.64f,-1.49f,-3.2f,1,1,1))));
        }
        return List.copyOf(a.sections);
    }
    public static final List<Section> SECTIONS=define();
    public static double ease(float p){
        double t=Float.isFinite(p)?Math.max(0,Math.min(1,p)):0;
        return t*t*(3-2*t);
    }
    private static double mix(double a,double b,double t){return a+(b-a)*t;}
    private static double phase(float age){return Float.isFinite(age)?(age%CYCLE)*2*Math.PI/CYCLE:0;}
    /** Pure local transforms. Petiole-like crown, head and legs are the same cubes across both states. */
    public static Limb limb(int i,float opening){
        var s=i<3?-1:1;int row=i%3;double q=ease(opening);
        double z=(row-1)*3.5;
        Vec hip=new Vec(s*3.62,3.45,z);
        Vec foot=new Vec(s*mix(1.5,row==1?10.2:8.55,q),mix(5.9,10.9,q),z*mix(.61,1.98,q));
        Vec d=foot.minus(hip);double distance=d.len();
        Vec v=d.mul(1/distance);
        Vec up=new Vec(s*.54,-1,0);
        Vec normal=up.minus(v.mul(v.dot(up)));
        double a=(UPPER*UPPER-LOWER*LOWER+distance*distance)/(2*distance);
        Vec knee=hip.plus(v.mul(a)).plus(normal.mul(Math.sqrt(UPPER*UPPER-a*a)/normal.len()));
        return new Limb(hip,knee,foot);
    }
    private static Pose point(Vec a,Vec b){
        Vec q=b.minus(a);
        return new Pose((float)a.x,(float)a.y,(float)a.z,
            (float)Math.atan2(q.z,Math.hypot(q.x,q.y)),0,(float)-Math.atan2(q.x,q.y),true);
    }
    public static Pose pose(Section s,float age,float opening){
        double q=ease(opening),t=phase(age);
        String id=s.id;
        if(id.startsWith("upper")||id.startsWith("lower")){
            Limb l=limb(s.index,opening);
            return id.startsWith("upper")?point(l.hip,l.knee):point(l.knee,l.foot);
        }
        if(id.equals("body")) return new Pose(0,(float)mix(-8.36,-11.63,q),0,0,0,0,true);
        if(id.equals("rind")) return new Pose(0,0,(float)(1.18*q),(float)(-.05*q),0,0,true);
        if(id.equals("head")) return new Pose(0,(float)mix(2.74,4.29,q),(float)mix(-1.86,-9.75,q),
             (float)mix(.27,-.08+.024*Math.sin(t),q),0,0,true);
        if (id.startsWith("clasp")) {
            float side=s.index%2==0?-1:1;
            float spread=(float)(q*(.48+.12*Math.sin(t*2)));
            return new Pose(s.x,s.y,s.z,(float)mix(1.32,s.index<2?-.12:.46,q),-side*spread,side*.21f,true);
        }
        if(id.startsWith("antenna")){
            float side=s.index==0?1:-1;
            return new Pose(s.x,s.y,s.z,(float)mix(-.75,.07+.08*Math.cos(t+s.index),q),
                (float)(side*mix(-.07,.34+.08*Math.sin(t+s.index),q)),0,true);
        }
        return new Pose(s.x,s.y,s.z,0,0,0,true);
    }
}
