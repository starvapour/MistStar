package cn.miststar;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/** Optional visual-only supplement to the exact 0.1.0 body. Coordinates in model pixels. */
public final class EmberRollerFlameGeometry {
    private EmberRollerFlameGeometry() {}
    public enum Mode { OFF, TAIL, MANTLE }
    public static final int ATLAS=128;
    public static final float OUTLET=6.87f;
    public record Box(String color,int u,int v,float x,float y,float z,int w,int h,int d) {}
    public record Effect(String id,String parent,Mode mode,float x,float y,float z,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,float sx,float sy,float sz,boolean visible) {}
    private static final class Builder {
        final int[] skyline=new int[ATLAS];
        final List<Effect> parts=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        void box(String color,float x,float y,float z,int w,int h,int d){
            int du=2*(w+d),dv=h+d,start=-1,min=ATLAS;
            for(int i=1;i+du<ATLAS;i++){
                int j=1;
                for(int k=i;k<=i+du;k++)j=Math.max(j,skyline[k]);
                if(j<min){start=i;min=j;}
            }
            if(start<0||min+dv>=ATLAS)throw new IllegalStateException("Flame atlas overflow");
            for(int i=start;i<=start+du;i++)skyline[i]=min+dv+1;
            boxes.add(new Box(color,start,min,x,y,z,w,h,d));
        }
        void finish(String id,String parent,Mode mode,float x,float y,float z){
            parts.add(new Effect(id,parent,mode,x,y,z,List.copyOf(boxes)));
            boxes.clear();
        }
        void tongue(String id,String parent,float x,float y,float z,int dir,int h){
            box("wash",dir*.56f-1.28f,-2.42f,-3.25f,3,3,6);
            box("wash",dir*.68f-.84f,-1.24f,1.85f,2,2,4);
            box("mantle",-1.45f,-h+1,-1.65f,3,h,3);
            box("crest",dir*.56f-.95f,-h-1,-.95f,2,3,2);
            box("tip",dir*1.13f-.43f,-h-2,-.65f,1,2,1);
            box("heat",-1.05f,-2.6f,-1.15f,2,3,2);
            finish(id,parent,Mode.MANTLE,x,y,z);
        }
    }
    private static List<Effect> build(){
        var a=new Builder();
        // The short luminous root begins at the physical outlet; local +Z is emission direction.
        a.box("root",-1.43f,-1.5f,-.11f,3,3,5);
        a.box("core",-2.12f,-2.13f,3.27f,4,4,9);
        a.box("core",-1.65f,-1.85f,10.84f,4,4,8);
        a.box("slender",-1.34f,-1.26f,17.26f,3,3,6);
        a.box("tip",-.42f,-.78f,22.46f,2,2,4);
        a.box("tip",.27f,-.89f,25.73f,1,1,3);
        a.finish("tail_jet","cup",Mode.TAIL,0,0,OUTLET);
        a.box("rim",-2.37f,-.7f,5.5f,5,2,8);
        a.box("rim",-2.9f,-1.18f,11.6f,6,1,6);
        a.box("lick",-1.1f,-2.61f,12.03f,2,2,7);
        a.box("lick",-1.61f,-2.9f,17.57f,2,2,5);
        a.box("tip",-1.45f,-3.02f,21.35f,1,1,4);
        a.box("tip",1.67f,-.28f,16.55f,1,2,5);
        a.finish("tail_flicker","tail_jet",Mode.TAIL,0,0,0);
        a.tongue("fore_n_glow","fore",-6.2f,-4.95f,-6.4f,-1,4);
        a.tongue("fore_p_glow","fore",6.4f,-4.35f,-5.25f,1,4);
        a.tongue("core_n_glow","body",-7.05f,-4.3f,-.2f,-1,4);
        a.tongue("core_p_glow","body",7.16f,-5.1f,2.4f,1,4);
        a.tongue("mid_glow","body",.3f,-9.15f,-.7f,1,3);
        a.tongue("skirt_n_glow","body",-8.25f,-1.85f,-3.2f,-1,2);
        a.tongue("skirt_p_glow","body",8.08f,-1.65f,.7f,1,2);
        a.tongue("aft_n_glow","aft",-6.22f,-4.9f,5.65f,-1,4);
        a.tongue("aft_p_glow","aft",6.0f,-5.07f,6.13f,1,3);
        return List.copyOf(a.parts);
    }
    public static final List<Effect> EFFECTS=build();
    private static float unit(float x){return Float.isFinite(x)?Math.max(0,Math.min(1,x)):0;}
    private static float sweep(float x){return Float.isFinite(x)?Math.max(-1,Math.min(1,x)):0;}
    private static float prep(Mode m,float a){return m==Mode.TAIL?unit(a*3.7f):0;}
    private static float mix(float a,float b,float t){return a+(b-a)*t;}
    public static Pose bodyPose(EmberRollerGeometry.Section s,float age,float curl,Mode mode,float amount,float fan){
        float a=prep(mode,unit(amount));
        var p=EmberRollerGeometry.pose(s,age,curl*(1-a));
        if(a<=0)return new Pose(p.x(),p.y(),p.z(),p.pitch(),p.yaw(),p.roll(),1,1,1,true);
        float x=p.x(),y=p.y(),z=p.z(),rx=p.pitch(),ry=p.yaw(),rz=p.roll();
        switch(s.id()){
            case "body" -> y+=2*a;
            case "fore" -> {rx=mix(rx,.055f,a);y+=.4f*a;}
            case "aft" -> {rx=mix(rx,.02f,a);y-=.18f*a;}
            case "head" -> {rx=mix(rx,.065f,a); y+=.3f*a;}
            case "tail" -> {rx=mix(rx,1.515f,a);y-=3.12f*a; z+=.46f*a;}
            case "cup" -> {
                rx=mix(rx,1.51f,a);
                rz=mix(rz,.17f*sweep(fan),a);
                z+=.69f*a;
            }
            default -> y-=2.13f*a;
        }
        return new Pose(x,y,z,rx,ry,rz,1,1,1,true);
    }
    public static Pose effectPose(Effect s,float age,Mode mode,float amount){
        float a=unit(amount),f=(float)(age*Math.PI/4);
        float x=s.x,y=s.y,z=s.z,rx=0,ry=0,rz=0,sx=1,sy=1,sz=1;
        boolean show=mode==s.mode&&a>(mode==Mode.TAIL?.275f:.045f);
        if(s.id.equals("tail_jet")){
            float g=unit((a-.27f)/.73f);
            sx=.59f+.41f*g;sy=.60f+.4f*g;sz=.26f+g*(.62f+.12f*(float)Math.sin(f));
        }else if(s.id.equals("tail_flicker")){
            rz=(float)Math.sin(f)*.16f;rx=(float)Math.sin(f+1)*.025f;
            show=show&&a>.44f;
        }else{
            float t=(s.id.hashCode()&15)*.37f+f;
            sx=.70f+.30f*a; sy=(.33f+.67f*a)*(.87f+.13f*(float)Math.sin(t)); sz=sx;
            rz=.095f*(float)Math.sin(t);
        }
        return new Pose(x,y,z,rx,ry,rz,sx,sy,sz,show);
    }
    /** Row-major 3x4 matrix. This pose evaluator matches ModelPart's Z-Y-X rotation. */
    public static double[] matrix(Pose p){
        double c=Math.cos(p.pitch),s=Math.sin(p.pitch),d=Math.cos(p.yaw),e=Math.sin(p.yaw),
            f=Math.cos(p.roll),g=Math.sin(p.roll);
        return new double[]{
            f*d*p.sx,(f*e*s-g*c)*p.sy,(f*e*c+g*s)*p.sz,p.x,
            g*d*p.sx,(g*e*s+f*c)*p.sy,(g*e*c-f*s)*p.sz,p.y,
            -e*p.sx,d*s*p.sy,d*c*p.sz,p.z
        };
    }
    public static double[] compose(double[] a,double[] b){
        var c=new double[12];
        for(int i=0;i<3;i++){
            int k=4*i;
            for(int j=0;j<4;j++)c[k+j]=a[k]*b[j]+a[k+1]*b[4+j]+a[k+2]*b[8+j]+(j==3?a[k+3]:0);
        }
        return c;
    }
    public static float groundOffset(float age,float curl,Mode mode,float amount,float fan){
        if(prep(mode,unit(amount))<=0)return EmberRollerGeometry.groundOffset(age,curl);
        var parent=new HashMap<String,double[]>();
        parent.put("",new double[]{1,0,0,0,0,1,0,0,0,0,1,0});
        double bottom=-1e4;
        for(var s:EmberRollerGeometry.SECTIONS){
            var r=compose(parent.get(s.parent()),matrix(bodyPose(s,age,curl,mode,amount,fan)));
            parent.put(s.id(),r);
            for(var b:s.boxes())
                bottom=Math.max(bottom,r[7]+r[4]*(b.x()+(r[4]>0?b.w():0))+r[5]*(b.y()+(r[5]>0?b.h():0))+r[6]*(b.z()+(r[6]>0?b.d():0)));
        }
        return (float)-bottom;
    }
}
