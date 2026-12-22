package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Tall forest arthropod with three, and only three, ground limbs; +Y down, -Z forward. Model pixels before SCALE. */
public final class TripodMantidGeometry {
    private TripodMantidGeometry() {}
    public static final String ID="tripod_mantid";
    public static final int ATLAS=256, CYCLE=66;
    public static final float SCALE=1.08f;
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
    public static final int UPPER=13, LOWER=15, LEGS=3;
    // Keep one full texel on slender faces while reducing their physical thickness.
    public static float inset(String material){
        return switch(material){
            case "hip" -> .23f;
            case "knee" -> .33f;
            case "leg" -> .14f;
            case "shin" -> .28f;
            case "shank","tip","feel" -> .15f;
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
        // Keep the original atlas layout for all three walking legs.
        a.box("thorax",-3.65f,-3.24f,-3.17f,7,5,8);
        a.box("ridge",-2.98f,-4.51f,-2.19f,6,2,6);
        a.box("lower",-3.17f,-.61f,-1.18f,6,3,6);
        a.box("collar",-2.63f,-4.51f,-5.27f,5,5,4);
        a.box("collar",-2.02f,-5.74f,-6.26f,4,4,3);
        a.box("join",-2.27f,-2.88f,3.58f,5,4,3);
        a.finish("body","",0,0,0,-1);
        a.box("abdomen",-3.96f,-3.18f,-.72f,8,5,9);
        a.box("saddle",-3.17f,-4.46f,.34f,6,2,7);
        a.box("ribs",-4.42f,-1.61f,.73f,9,2,5);
        a.box("abdomen",-3.17f,-2.59f,6.52f,6,4,4);
        a.box("abdomen",-2.13f,-1.55f,9.29f,4,3,2);
        a.box("tipBody",-1.13f,-.83f,10.72f,2,2,2);
        a.finish("abdomen","body",0,-.30f,3.61f,-1);
        a.box("head",-3.31f,-2.68f,-1.99f,7,4,4);
        a.box("brow",-2.38f,-3.48f,-1.64f,5,2,3);
        a.box("head",-2.64f,-1.67f,-3.07f,5,3,2);
        a.box("chin",-1.49f,.41f,-3.21f,3,2,2);
        a.box("eye",-3.68f,-2.06f,-2.31f,2,2,3);
        a.box("eye",1.73f,-2.01f,-2.35f,2,2,3);
        a.finish("head","body",0,-5.29f,-6.16f,-1);
        for(int j=0;j<2;j++){
            int s=j==0?-1:1;
            a.box("feel",-.47f,-1.28f,-1.94f,1,2,2);
            a.box("feel",-.42f+s*.28f,-2.02f,-3.18f,1,1,2);
            a.box("feel",-.44f+s*.46f,-2.36f,-4.51f,1,1,2);
            a.finish("feel"+j,"head",s*1.37f,-2.39f,-1.39f,j);
        }
        for(int i=0;i<LEGS;i++){
            a.box("hip",-1.41f,-.61f,-1.43f,3,3,3);
            a.box("leg",-1.01f,1.76f,-1.03f,2,8,2);
            a.box("leg",- .98f,8.67f,-.91f,2,4,2);
            a.box("knee",-1.43f,11.81f,-1.42f,3,2,3);
            a.finish("upper"+i,"",0,0,0,i);
            a.box("shin",-.92f,-.41f,-1.04f,2,9,2);
            a.box("shank",-.47f,7.81f,-.46f,1,5,1);
            a.box("tip",-.53f,12.34f,-.52f,1,2,1);
            a.finish("lower"+i,"",0,0,0,i);
            a.box("foot",-.58f,-.30f,-1.72f,1,1,3);
            a.box("foot",-.50f,-.28f,-2.37f,1,1,1);
            a.box("ankle",-.57f,-1.09f,-.51f,1,1,1);
            a.finish("foot"+i,"",0,0,0,i);
        }
        // Chapter 78, lines 5205–5206. Folded forelimbs have separate pivots and never bear weight.
        for (int side:new int[]{-1,1}) {
            String arm=side<0?"left":"right";
            a.boxes.add(new Box("hip",146,2,-1.4f,-1.4f,-1.6f,3,3,3));
            a.boxes.add(new Box("leg",86,1,-1f,.2f,-1.1f,2,7,2));
            a.boxes.add(new Box("knee",199,9,-1.4f,5.1f,-1.55f,3,3,3));
            a.finish(arm+"_arm","body",side*3.14f,-2.48f,-3.76f,side);
            a.boxes.add(new Box("shin",150,1,-.93f,-.6f,-.93f,2,8,2));
            a.boxes.add(new Box("edge",86,1,-.5f,1.15f,-1.94f,1,5,2));
            a.boxes.add(new Box("edge",117,9,-.5f,5.8f,-2.63f,1,3,2));
            a.boxes.add(new Box("tip",118,10,-.5f,8.6f,-3.08f,1,2,1));
            a.finish(arm+"_hook",arm+"_arm",0,6.84f,0,side);
        }
        return List.copyOf(a.sections);
    }
    public static final List<Section> SECTIONS=build();
    private static double unit(float x){return Float.isFinite(x)?Math.min(1,Math.max(0,x)):0;}
    private static double frac(double t){return t-Math.floor(t);}
    private static double time(float a){return Float.isFinite(a)?(a%CYCLE)/CYCLE:0;}
    private static final double[][] ROOT_HIP={{-2.85,.08,-2.0},{2.67,.14,-1.84},{.39,-.29,4.02}};
    private static final double[][] STAND={{-12.1,-10.52},{12.64,-8.31},{.77,15.63}};
    private static final float TOE_Y=.72f;
    private static double swing(int i,double t){
        double q=frac(t+i/3.0);return q<.286?q/.286:0;
    }
    private static Vec torso(double t,double a){
        double x=0,z=0,y=0;
        for(int k=0;k<LEGS;k++){
            double q=Math.sin(Math.PI*swing(k,t))*a;
            x-=.051*q*STAND[k][0];z-=.051*q*STAND[k][1];y-=.36*q;
        }
        return new Vec(x,-19.64+y,z);
    }
    /** At most one swinging foot. Others are anchored to their exact contact point. */
    public static Limb limb(int i,float age,float walk){
        double a=unit(walk),t=a==0?0:time(age),p=swing(i,t),w=Math.sin(Math.PI*p)*a;
        if(w<1e-7)w=0;
        Vec core=torso(t,a);
        Vec hip=core.plus(new Vec(ROOT_HIP[i][0],ROOT_HIP[i][1],ROOT_HIP[i][2]));
        Vec foot=new Vec(STAND[i][0]+.66*w*(i==0?-1:i==1?1:.2),-TOE_Y-3.12*w,
            STAND[i][1]-1.94*w+.46*w*Math.sin(2*Math.PI*p));
        Vec delta=foot.minus(hip);double d=delta.len();Vec q=delta.mul(1/d);
        Vec out=new Vec(STAND[i][0]*.094,-.59,STAND[i][1]*.072);
        Vec bend=out.minus(q.mul(out.dot(q)));
        double knee=(UPPER*UPPER-LOWER*LOWER+d*d)/(2*d);
        Vec k=hip.plus(q.mul(knee)).plus(bend.mul(Math.sqrt(UPPER*UPPER-knee*knee)/bend.len()));
        return new Limb(hip,k,foot,w>0);
    }
    private static Pose point(Vec a,Vec b){
        Vec q=b.minus(a);
        return new Pose((float)a.x,(float)a.y,(float)a.z,
            (float)Math.atan2(q.z,Math.hypot(q.x,q.y)),0,(float)-Math.atan2(q.x,q.y),true);
    }
    public static Pose pose(Section s,float age,float walk){
        double a=unit(walk),t=a==0?0:time(age);String id=s.id;
        if(id.equals("body")){
            var q=torso(t,a);return new Pose((float)q.x,(float)q.y,(float)q.z,0,0,0,true);
        }
        if(id.startsWith("upper")||id.startsWith("lower")||id.startsWith("foot")){
            var q=limb(s.index,age,walk);
            if(id.startsWith("upper"))return point(q.hip,q.knee);
            if(id.startsWith("lower"))return point(q.knee,q.foot);
            var f=q.foot;
            return new Pose((float)f.x,(float)f.y,(float)f.z,0,s.index==0?.53f:s.index==1?-.41f:2.83f,0,true);
        }
        if(id.endsWith("_arm"))return new Pose(s.x,s.y,s.z,-.74f+(float)(.09*a*Math.sin(2*Math.PI*t+s.index)),
                -.17f*s.index,-.29f*s.index,true);
        if(id.endsWith("_hook"))return new Pose(s.x,s.y,s.z,-1.82f+(float)(.09*a*Math.cos(2*Math.PI*t)),0,0,true);
        if(id.equals("abdomen"))return new Pose(s.x,s.y,s.z,(float)(.052*a*Math.sin(2*Math.PI*t)),0,0,true);
        if(id.equals("head"))return new Pose(s.x,s.y,s.z,(float)(.034*a*Math.cos(2*Math.PI*t)),0,0,true);
        if(id.startsWith("feel"))return new Pose(s.x,s.y,s.z,
             (float)(.044*a*Math.sin(2*Math.PI*t+s.index)),s.index==0?.19f:-.19f,0,true);
        return new Pose(s.x,s.y,s.z,0,0,0,true);
    }
}
