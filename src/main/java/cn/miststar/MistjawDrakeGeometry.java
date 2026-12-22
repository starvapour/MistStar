package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Grounded drake with amber slits and articulated glass whiskers; +Y down, -Z forward. Model pixels before SCALE. */
public final class MistjawDrakeGeometry {
    private MistjawDrakeGeometry() {}
    public static final String ID="mistjaw_drake";
    public static final int ATLAS=256, CYCLE=104;
    public static final float SCALE=.94f;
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
    public static final int UPPER=7, LOWER=7, LEGS=4;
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
    public enum Pass { BODY, GLASS }
    private static void sideBox(Build a,int s,String mat,float start,float y,float z,int w,int h,int d){
        a.box(mat,s<0?-start-w:start,y,z,w,h,d);
    }
    private static List<Section> build(){
        var a=new Build();
        a.box("flank",-5.39f,-3.26f,-5.92f,11,7,16);
        a.box("saddle",-4.50f,-4.68f,-5.19f,9,2,13);
        a.box("belly",-4.82f,.55f,-5.23f,10,4,14);
        a.box("shoulder",-5.88f,-2.94f,-6.02f,12,6,5);
        a.box("loin",-4.83f,-2.91f,7.66f,10,6,5);
        a.box("ridge",-2.14f,-5.31f,-3.78f,4,1,8);
        a.finish("body","",0,0,0,-1);
        a.box("neck",-3.92f,-4.51f,-4.37f,8,7,8);
        a.box("crest",-3.08f,-5.57f,-3.46f,6,2,6);
        a.box("throat",-3.18f,-.14f,-4.61f,6,4,6);
        a.finish("neck","body",0,-2.02f,-5.32f,-1);
        a.box("head",-4.98f,-4.13f,-4.47f,10,7,8);
        a.box("brow",-4.48f,-4.97f,-4.09f,9,3,6);
        a.box("muzzle",-3.42f,-1.55f,-7.73f,7,3,6);
        a.box("muzzleTip",-2.55f,-.99f,-8.91f,5,2,3);
        a.box("nasal",-2.14f,-1.90f,-7.36f,4,1,3);
        for(int s:new int[]{-1,1}){
            sideBox(a,s,"eyeSocket",3.89f,-3.43f,-4.67f,2,3,4);
            sideBox(a,s,"lens",4.94f,-3.12f,-4.76f,1,2,3);
            sideBox(a,s,"brow",3.97f,-3.90f,-4.84f,2,1,5);
            sideBox(a,s,"nostril",1.42f,-.73f,-9.07f,1,1,1);
            for(int j=0;j<3;j++)sideBox(a,s,"fang",2.29f,.97f,-8.10f+j*1.58f,1,2,1);
        }
        a.finish("head","neck",0,-2.67f,-4.21f,-1);
        a.box("chin",-2.97f,.28f,-5.74f,6,2,6);
        a.box("mouthLine",-2.46f,-.13f,-5.87f,5,1,5);
        a.finish("jaw","head",0,1.21f,-1.97f,-1);
        for(int s:new int[]{-1,1}){
            for(int j=0;j<2;j++){
                int i=(s==1?2:0)+j;
                a.box("glass",-.5f,-.28f,-.5f,1,6,1);
                a.finish("strand"+i,"jaw",s*(2.77f+j*.4f),1.3f,-5.25f+j*2.55f,i);
                a.box("glass",-.5f,-.24f,-.5f,1,6-j,1);
                a.box("bead",-.49f,5.39f-j,-.51f,1,1,1);
                a.finish("drop"+i,"strand"+i,0,5.65f,0,i);
            }
        }
        a.box("tail",-3.20f,-2.62f,-.58f,6,5,7);
        a.box("saddle",-2.20f,-3.20f,.34f,4,2,5);
        a.box("tail",-2.72f,-1.92f,4.34f,5,4,5);
        a.finish("tail0","body",0,-.93f,10.18f,0);
        a.box("tail",-1.77f,-1.38f,-.87f,4,3,6);
        a.box("tail",-1.43f,-1.20f,4.24f,3,2,5);
        a.box("tailTip",-.96f,-.81f,8.28f,2,2,4);
        a.finish("tail1","tail0",-.04f,.01f,7.80f,1);
        for(int i=0;i<LEGS;i++){
            a.box("hip",-2.08f,-.87f,-2.12f,4,4,4);
            a.box("forelimb",-1.55f,1.14f,-1.48f,3,5,3);
            a.box("knee",-1.19f,4.46f,-1.13f,2,3,2);
            a.finish("upper"+i,"",0,0,0,i);
            a.box("shin",-1.12f,-.28f,-1.02f,2,5,2);
            a.box("ankle",-.53f,4.28f,-.50f,1,2,1);
            a.finish("lower"+i,"",0,0,0,i);
            a.box("pad",-1.54f,-.36f,-2.28f,3,1,3);
            a.box("pad",-1.21f,-.39f,-2.63f,2,1,2);
            a.box("ankle",-.57f,-1.08f,-.53f,1,1,1);
            for(int j=0;j<3;j++)a.box("claw",-1.58f+j*1.1f,-.42f,-3.62f+(j==1?0:.36f),1,1,2);
            a.finish("foot"+i,"",0,0,0,i);
        }
        return List.copyOf(a.sections);
    }
    public static final List<Section> SECTIONS=build();
    public static boolean isGlass(Box b){return b.material.equals("glass") || b.material.equals("bead");}
    public static boolean inPass(Box b,Pass p){return isGlass(b)==(p==Pass.GLASS);}
    public static float insetY(String m){return m.equals("mouthLine")?.35f:0;}
    private static double unit(float x){return Float.isFinite(x)?Math.min(1,Math.max(0,x)):0;}
    private static double phase(float t){return Float.isFinite(t)?(t%CYCLE)/CYCLE:0;}
    private static final double[][] HIP={{-4.19,1.39,-4.29},{4.17,1.39,-4.21},{-4.08,1.94,7.98},{4.21,1.88,7.68}};
    private static final double[][] FOOT={{-6.49,-5.23},{6.44,-5.11},{-6.04,8.16},{6.21,8.08}};
    private static Vec body(double t,double a){
        return new Vec(.27*a*Math.sin(2*Math.PI*t),-12.37-.33*a*Math.sin(2*Math.PI*t),0);
    }
    public static Limb limb(int i,float age,float walk){
        double a=unit(walk),t=a==0?0:phase(age),q=t+i*.25;
        q-=Math.floor(q);double w=q>.243?0:Math.sin(Math.PI*q/.243)*a;
        if(w<1e-7)w=0;
        var b=body(t,a);var h=b.plus(new Vec(HIP[i][0],HIP[i][1],HIP[i][2]));
        var f=new Vec(FOOT[i][0],-.64-1.51*w,FOOT[i][1]-1.33*w);
        var v=f.minus(h);double d=v.len();var p=v.mul(1/d);
        var k=new Vec(.34*Math.signum(FOOT[i][0]),-.09,i<2?-.88:.97);
        var bend=k.minus(p.mul(k.dot(p)));
        double qh=(UPPER*UPPER-LOWER*LOWER+d*d)/(2*d);
        var knee=h.plus(p.mul(qh)).plus(bend.mul(Math.sqrt(UPPER*UPPER-qh*qh)/bend.len()));
        return new Limb(h,knee,f,w>0);
    }
    private static Pose point(Vec a,Vec b){
        Vec q=b.minus(a);
        return new Pose((float)a.x,(float)a.y,(float)a.z,
            (float)Math.atan2(q.z,Math.hypot(q.x,q.y)),0,(float)-Math.atan2(q.x,q.y),true);
    }

    public static Pose pose(Section s,float age,float walk,float aim){
        String id=s.id;double a=unit(walk),t=a==0?0:phase(age);
        if(id.equals("body")){var b=body(t,a);return new Pose((float)b.x,(float)b.y,(float)b.z,0,0,0,true);}
        if(id.startsWith("upper")||id.startsWith("lower")||id.startsWith("foot")){
            var leg=limb(s.index,age,walk);
            if(id.startsWith("upper"))return point(leg.hip,leg.knee);
            if(id.startsWith("lower"))return point(leg.knee,leg.foot);
            return new Pose((float)leg.foot.x,(float)leg.foot.y,(float)leg.foot.z,0,(s.index%2==0?.13f:-.13f),0,true);
        }
        if(id.equals("head"))return new Pose(s.x,s.y,s.z,(float)(.047*a*Math.sin(t*2*Math.PI+.4)-aim*.31),0,0,true);
        if(id.equals("jaw"))return new Pose(s.x,s.y,s.z,.08f+.41f*aim,0,0,true);
        if(id.startsWith("strand") || id.startsWith("drop")){
            float side=s.index<2?-1:1;
            float sway=(float)(.095*Math.sin(2*Math.PI*phase(age)+s.index));
            float p=id.startsWith("strand")?-.02f-.12f*aim+.14f*(s.index%2):.11f;
            return new Pose(s.x,s.y,s.z,p+sway,0,-side*(.09f+.14f*(s.index%2)+.45f*sway),true);
        }
        if(id.startsWith("tail"))return new Pose(s.x,s.y,s.z,0,(float)(.081+.092*a*Math.sin(t*2*Math.PI-.7*s.index)),0,true);
        return new Pose(s.x,s.y,s.z,0,0,0,true);
    }
}
