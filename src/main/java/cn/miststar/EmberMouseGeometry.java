package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Compact red-furred mouse. The +Y-down model uses Y=0 as the art contact plane. */
public final class EmberMouseGeometry {
    private EmberMouseGeometry(){}
    public static final int ATLAS=128,CYCLE=18;
    public static final float SCALE=.27f;
    public static final String TEXTURE="miststar:textures/entity/ember_mouse.png";
    public record Vec(float x,float y,float z){}
    public record Box(String m,int u,int v,float x,float y,float z,int w,int h,int d) {}
    public record Section(String id,String parent,String kind,float x,float y,float z,int side,int pair,List<Box> boxes){}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll){}
    public record Step(Vec local,float upper,float lower,float contact){}
    private static final float Y=-8.45f;
    private static final float[] HIP_Y={.06f,-.25f}, HIP_Z={-4.36f,4.39f}, HIP_X={2.88f,3.01f};
    private static final float[] UPPER={4.18f,4.39f},LOWER={4.37f,4.47f};
    private static final class Bld{
        final List<Section> list=new ArrayList<>();final List<Box> boxes=new ArrayList<>();final int[] skyline=new int[ATLAS];
        void box(String m,float x,float y,float z,int w,int h,int d){
            int du=2*(w+d),dv=h+d,u=-1,v=ATLAS;
            for(int k=1;k+du<ATLAS;k++){
                int t=1;for(int j=k;j<=k+du;j++)t=Math.max(t,skyline[j]);
                if(t<v){v=t;u=k;}
            }
            if(u<0||v+dv>=ATLAS)throw new IllegalStateException("atlas space");
            for(int q=u;q<=u+du;q++)skyline[q]=v+dv+1;
            boxes.add(new Box(m,u,v,x,y,z,w,h,d));
        }
        void side(int s,String m,float x,float y,float z,int w,int h,int d){box(m,s>0?x:-x-w,y,z,w,h,d);}
        void part(String id,String par,String kind,float x,float y,float z,int s,int p){
            list.add(new Section(id,par,kind,x,y,z,s,p,List.copyOf(boxes)));boxes.clear();
        }
    }
    private static List<Section> build(){
        var a=new Bld();
        a.box("coat",-4.32f,-4.88f,-6.2f,9,7,13);
        a.box("ruff",-3.95f,-5.78f,-6.23f,8,4,7);
        a.box("coat",-3.56f,-4.92f,2.0f,7,5,6);
        a.box("under",-3.68f,.78f,-5.52f,7,3,11);
        a.box("under",-2.67f,1.73f,-4.8f,5,2,10);
        a.box("mane",-2.75f,-6.02f,-4.6f,6,2,7);
        a.box("hip",-3.16f,-3.25f,6.5f,6,5,3);
        for(int s:new int[]{-1,1}){
            a.side(s,"ruff",3.4f,-3.37f,-4.6f,2,4,5);
            a.side(s,"hip",2.58f,-2.83f,2.29f,2,4,5);
        }
        a.part("trunk","","trunk",0,Y,0,0,0);
        a.box("face",-3.42f,-3.78f,-3.65f,7,6,6);
        a.box("face",-2.82f,-4.40f,-3.18f,6,3,5);
        a.box("mask",-2.18f,-2.77f,-5.34f,4,4,4);
        a.box("muzzle",-1.72f,-1.29f,-6.84f,3,3,3);
        a.box("muzzle",-1.25f,-.52f,-7.20f,3,2,2);
        a.box("nose",-.86f,-1.16f,-7.75f,2,1,1);
        a.box("under",-1.93f,.93f,-5.51f,4,1,4);
        for(int s:new int[]{-1,1}){
            a.side(s,"cheek",2.55f,-1.00f,-4.32f,1,3,4);
            a.side(s,"eye",2.94f,-2.42f,-4.15f,1,2,2);
            a.side(s,"whisker",1.40f,.12f,-5.98f,2,1,1);
        }
        a.part("head","trunk","head",0,-.88f,-4.28f,0,0);
        for(int s:new int[]{-1,1}){
            String k=s<0?"_n":"_p";
            a.side(s,"ear",-.65f,-3.82f,-.65f,3,4,2);
            a.side(s,"ear",-.22f,-4.35f,-.49f,2,2,2);
            a.side(s,"ear_lining",-.28f,-3.29f,-.97f,2,3,1);
            a.part("ear"+k,"head","ear",s*2.33f,-2.62f,-.23f,s,0);
            for(int j=0;j<2;j++){
                String id=k+j;
                a.box(j==0?"ruff":"hip",-1.07f,-1.05f,-1.23f,2,j==0?5:6,3);
                a.box("sleeve",-1.03f,1.3f,-.94f,2,3,2);
                a.part("upper"+id,"trunk","upper",HIP_X[j]*s,HIP_Y[j],HIP_Z[j],s,j);
                a.box("sleeve",-.83f,-.68f,-.54f,2,4,1);
                a.box("sleeve",-.69f,2.62f,-.35f,1,1,1);
                a.part("lower"+id,"upper"+id,"lower",0,UPPER[j],0,s,j);
                a.box("sleeve",-.62f,-1.20f,-.49f,1,1,1);
                a.box("paw",-1.02f,-.48f,-1.7f,2,1,3);
                a.box("paw_tip",-.78f,-.31f,-2.45f,2,1,1);
                a.part("foot"+id,"lower"+id,"foot",0,LOWER[j],0,s,j);
            }
        }
        a.box("tail_base",-1.62f,-1.35f,-.91f,3,3,5);
        a.box("tail_fur",-1.45f,-1.45f,.51f,3,2,3);
        a.part("tail0","trunk","tail0",0,-.13f,7.8f,0,0);
        a.box("tail_fur",-1.22f,-1.02f,-.51f,2,2,5);
        a.box("tail_tuft",-.88f,-1.22f,2.71f,2,2,2);
        a.part("tail1","tail0","tail1",0,-.10f,3.46f,0,0);
        a.box("tail_tuft",-.89f,-.93f,-.32f,2,2,3);
        a.box("tail_tip",-.63f,-.77f,2.1f,1,1,2);
        a.part("tail2","tail1","tail2",0,-.18f,3.83f,0,0);
        return List.copyOf(a.list);
    }
    public static final List<Section> SECTIONS=build();
    private static float cap(float a){return Float.isFinite(a)?Math.max(0,Math.min(1,a)):0;}
    private static float ss(double a){return (float)Math.sin(a);}
    private static float cc(double a){return (float)Math.cos(a);}
    private static float cycle(float t){return Float.isFinite(t)?(t%CYCLE+CYCLE)%CYCLE/CYCLE:0;}
    private static float acos(float v){return (float)Math.acos(Math.max(-1,Math.min(1,v)));}
    public static Pose trunk(float age,float crouch,float sprint){
        float c=cap(crouch),r=cap(sprint)*(1-.46f*c);
        double t=cycle(age)*2*Math.PI;
        return new Pose(0,Y+1.66f*c+.10f*r*(1+cc(2*t)),0,.083f*c+.052f*r*ss(t-.41),0,0);
    }
    public static Step step(int side,int i,float age,float crouch,float run){
        float c=cap(crouch),r=cap(run)*(1-.52f*c);
        float t=cycle(age)+(side<0?.34f:0)+(i==0?.0f:.53f);t-=(float)Math.floor(t);
        float fly=t<.61f?0:(t-.61f)/.39f;
        float step=t<.61f?2*t/.61f-1:cc(fly*Math.PI);
        float up=ss(fly*Math.PI)*r;
        var root=trunk(age,c,run);
        float targetZ=HIP_Z[i]+(i==0?-.61f:.91f)+step*r*(i==0?2.27f:2.86f);
        float targetY=-.69f-up*(1.1f+i*.38f);
        float yy=(targetY-root.y)*cc(root.pitch)+targetZ*ss(root.pitch);
        float zz=-(targetY-root.y)*ss(root.pitch)+targetZ*cc(root.pitch);
        float y=yy-HIP_Y[i],z=zz-HIP_Z[i],d=(float)Math.hypot(y,z);
        float direction=(float)Math.atan2(z,y),k=i==0?1:-1;
        float a=UPPER[i],b=LOWER[i];
        float q0=direction+k*acos((d*d+a*a-b*b)/(2*d*a));
        float q1=direction-k*acos((d*d+b*b-a*a)/(2*d*b));
        return new Step(new Vec(HIP_X[i]*side,targetY,targetZ),q0,q1,up);
    }
    public static Pose pose(Section section,float age,float crouch,float sprint){
        float c=cap(crouch),r=cap(sprint)*(1-.46f*c);
        var s=section;float x=s.x,y=s.y,z=s.z,p=0,q=0,l=0,t=cycle(age)*(float)(2*Math.PI);
        switch(s.kind){
            case "trunk" -> {return trunk(age,c,sprint);}
            case "head" -> {y+=.61f*c;z-=.42f*c;p=-.12f*c-.062f*r*ss(t);}
            case "ear" -> {
                p=-.18f-.82f*c-.06f*r*ss(t);
                q=s.side*(.30f+.15f*c);l=s.side*(-.17f-.18f*c);
            }
            case "tail0" -> {p=-.21f+.34f*c+.18f*r*ss(t-.51);q=.20f*r*ss(t-.42);}
            case "tail1" -> {p=.12f-.25f*c+.17f*r*ss(t-.77);q=.18f-.24f*r*ss(t-1.02);}
            case "tail2" -> {p=.17f-.15f*c+.13f*r*ss(t-1.21);q=.09f-.20f*r*ss(t-1.37);}
            case "upper","lower","foot" -> {
                var v=step(s.side,s.pair,age,c,sprint);
                p=s.kind.equals("upper")?v.upper:s.kind.equals("lower")?v.lower-v.upper:-v.lower-trunk(age,c,sprint).pitch;
            }
            default -> {}
        }
        return new Pose(x,y,z,p,q,l);
    }
}
