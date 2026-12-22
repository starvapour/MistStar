package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Rigged visual model only. Cuboid pixels in Y-down space, -Z forward. */
public final class AzureCrownRunnerGeometry {
    private AzureCrownRunnerGeometry(){}
    public static final int ATLAS=256;
    public static final float SCALE=.26f;
    public static final String ID="azure_crown_runner";
    public record Box(String mat,int u,int v,float x,float y,float z,int w,int h,int d,float ix,float iy,float iz){}
    public record Node(String name,String parent,float x,float y,float z,List<Box> boxes){}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll){}
    public enum Scene { RUN, LAND, CREST }
    static final float U=2.48f,L=2.38f;
    private static class UV {
        int u=1,v=1,nv=1;
        Box b(String m,float x,float y,float z,int w,int h,int d){
            return b(m,x,y,z,w,h,d,0,0,0);
        }
        Box b(String m,float x,float y,float z,int w,int h,int d,float ix,float iy,float iz){
            int ww=2*(w+d),hh=d+h;
            if(u+ww>=ATLAS){u=1;v=nv;}
            if(v+hh>=ATLAS)throw new IllegalStateException("atlas");
            var b=new Box(m,u,v,x,y,z,w,h,d,ix,iy,iz);u+=ww+2;nv=Math.max(nv,v+hh+2);
            return b;
        }
    }
    static Node node(String s,String p,float x,float y,float z,Box... b){return new Node(s,p,x,y,z,List.of(b));}
    public static final List<Node> NODES=make();
    static List<Node> make(){
        UV a=new UV();var n=new ArrayList<Node>();
        n.add(node("body","",0,-6,0,
            a.b("blue",-2.4f,-1.90f,-4.15f,5,4,5,.16f,.10f,0),
            a.b("mantle",-2.41f,-2.33f,-3.84f,5,2,5,.20f,.29f,.10f),
            a.b("blue",-1.79f,-1.45f,.35f,4,3,5,.25f,.06f,0),
            a.b("rump",-2.0f,-1.66f,3.36f,4,4,3,.05f,.28f,.06f),
            a.b("ridge",-1.4f,-2.01f,.20f,3,1,5,.10f,.06f,.04f),
            a.b("belly",-1.8f,.72f,-3.65f,4,2,7,.22f,.57f,.26f),
            a.b("gold",-2.17f,-1.28f,-4.83f,4,4,2,.12f,.18f,.04f),
            a.b("blue",-2.72f,-.54f,-3.48f,2,3,3,.35f,.24f,.31f),
            a.b("blue",.72f,-.54f,-3.48f,2,3,3,.35f,.24f,.31f),
            a.b("gold",-2.25f,-1.17f,-3.49f,1,2,4,.05f,.47f,.16f),
            a.b("gold",1.25f,-1.17f,-3.51f,1,2,4,.05f,.47f,.16f)));
        n.add(node("neck","body",0,-.4f,-4.15f,
            a.b("gold",-1.77f,-1.52f,-2.58f,4,4,4,.24f,.17f,.14f),
            a.b("blue",-1.43f,-1.84f,-2.65f,3,2,4,.10f,.24f,.20f),
            a.b("mane",-2.24f,-.93f,-1.85f,5,2,3,.22f,.28f,.13f)));
        n.add(node("head","neck",0,-.64f,-2.37f,
            a.b("blue",-2.08f,-2.04f,-2.14f,4,4,4,.04f,.20f,0),
            a.b("blue",-1.56f,-2.35f,-1.75f,3,2,3,.06f,.13f,.17f),
            a.b("gold",-1.51f,-.30f,-3.31f,3,2,2,.03f,.19f,.04f),
            a.b("belly",-1.41f,.79f,-2.70f,3,1,3,.11f,.19f,.14f),
            a.b("nose",-.61f,-.29f,-3.58f,1,1,1,0,.18f,.26f),
            a.b("gold",-2.03f,-.52f,-1.79f,1,2,3,.10f,.41f,.10f),
            a.b("gold",1.03f,-.52f,-1.79f,1,2,3,.10f,.41f,.10f),
            a.b("eye",-2.21f,-1.70f,-2.01f,1,2,2,.32f,.68f,.33f),
            a.b("eye",1.21f,-1.70f,-2.01f,1,2,2,.32f,.68f,.33f)));
        for(int s:new int[]{-1,1}){
            String id=s<0?"left":"right";
            n.add(node("ear_"+id,"head",s*1.39f,-1.81f,.57f,
                a.b("blue",-.60f,-1.45f,-.49f,1,2,1,.02f,.13f,.05f),
                a.b("ear",-.39f,-1.12f,-.57f,1,1,1,.24f,.14f,.34f)));
        }
        for(int i=0;i<5;i++){
            int s=i-2;float x=s*.61f,y=-2.04f+.045f*Math.abs(s),z=-1.91f+.16f*Math.abs(s);
            n.add(node("plate"+i,"head",x,y,z,
                a.b("crystal",-.50f,-.81f,-.28f,1,1,1,.22f,.10f,.37f),
                a.b("facet",-.47f,-.88f,-.36f,1,1,1,.30f,.32f,.38f)));
        }
        n.add(node("tail","body",0,-.3f,5.97f,
            a.b("rump",-.94f,-.86f,-.57f,2,2,4,.09f,.14f,.05f),
            a.b("blue",-.77f,-.63f,1.64f,2,2,2,.17f,.32f,.10f)));
        n.add(node("tail_tip","tail",0,-.12f,3.34f,
            a.b("blue",-.64f,-.58f,-.47f,2,2,3,.30f,.38f,.08f),
            a.b("gold",-.55f,-.48f,1.84f,1,1,2,.04f,.06f,0)));
        for(int i=0;i<4;i++){
            float x=(i%2==0?-1:1)*(i<2?1.88f:1.72f),z=i<2?-3.02f:4.06f;
            n.add(node("upper"+i,"body",x,1.42f,z,
                a.b(i<2?"mane":"rump",-.96f,-.59f,-.92f,2,4,2,.16f,.23f,.13f),
                a.b("gold",-.78f,.58f,-.83f,2,2,2,.28f,.17f,.30f)));
            n.add(node("lower"+i,"upper"+i,0,U,0,
                a.b("leg",-.62f,-.64f,-.66f,1,4,1,.02f,.36f,.04f),
                a.b("gold",-.81f,.99f,-.83f,2,2,2,.44f,.13f,.47f)));
            n.add(node("paw"+i,"lower"+i,0,L,0,
                a.b("paw",-.79f,-.45f,-.99f,2,1,2,.23f,.05f,.22f),
                a.b("gold",-.58f,-.36f,-1.18f,1,1,1,.00f,.15f,.14f)));
        }
        return List.copyOf(n);
    }
    static float sin(double a){return (float)Math.sin(a);}
    static float cos(double a){return (float)Math.cos(a);}
    static float smooth(float a){a=Math.max(0,Math.min(1,a));return a*a*(3-2*a);}
    static float rootY(Scene s,float t){
        if(s==Scene.RUN){double a=Math.PI*2*t;return -5.78f-.35f*cos(a*2+.6);}
        if(s==Scene.LAND){return -7.12f+1.30f*smooth(t/.58f)-.20f*smooth((t-.63f)/.36f);}
        return -5.91f;
    }
    private static double step(int i,float t){
        double q=t+new double[]{0,.10,.49,.62}[i];return q-Math.floor(q);
    }
    static float targetY(Scene s,int i,float t){
        if(s==Scene.RUN){double q=step(i,t);return q<.31?-.52f:-.52f-1.36f*sin(Math.PI*(q-.31)/.69);}
        if(s==Scene.LAND){return -.52f-1.03f*(1-smooth((t+(i<2?.08f:0))/.53f));}
        return -.52f;
    }
    static float targetZ(Scene s,int i,float t){
        if(s==Scene.RUN){double q=step(i,t);return q<.31?-1.99f+3.98f*smooth((float)(q/.31)):1.99f-3.98f*smooth((float)((q-.31)/.69));}
        if(s==Scene.LAND){return (i<2?-1.19f:.56f)*(1-smooth(t/.57f));}
        return 0;
    }
    static float[] solve(Scene s,int i,float t){
        float y=targetY(s,i,t)-rootY(s,t)-1.42f,z=targetZ(s,i,t);
        double r=Math.max(.2,Math.min(U+L-.015,Math.hypot(y,z)));
        double bend=(i<2?-1:1)*Math.acos(Math.max(-1,Math.min(1,(r*r-U*U-L*L)/(2*U*L))));
        double a=Math.atan2(z,y)-Math.atan2(L*Math.sin(bend),U+L*Math.cos(bend));
        return new float[]{(float)a,(float)bend};
    }
    public static Pose pose(Node p,Scene scene,float t){
        float x=p.x,y=p.y,z=p.z,ax=0,ay=0,az=0;
        String n=p.name;double th=Math.PI*2*t;
        if(n.equals("body"))y=rootY(scene,t);
        if(n.equals("neck"))ax=scene==Scene.RUN?.115f+.09f*sin(th*2+.1):scene==Scene.LAND?.14f*(1-smooth(t/.75f)):.03f;
        if(n.equals("head"))ax=scene==Scene.RUN?.08f*cos(th*2-.57):scene==Scene.LAND?-.10f*(1-smooth(t/.66f)):-.07f;
        if(n.startsWith("ear"))az=(n.endsWith("left")?-1:1)*.28f;
        if(n.startsWith("plate")){
            int i=n.charAt(n.length()-1)-'0',s=i-2;
            // Distinct physical plate pivots. Small, independent, bounded corrections only.
            float m=scene==Scene.CREST?1:.52f;
            ax=-.11f+.052f*Math.abs(s)+m*.088f*sin(th+i*.83);
            ay=s*.14f+m*.061f*cos(th+i*.47);
            az=s*.075f+m*.033f*sin(th+i*.62+.5);
        }
        if(n.equals("tail")){ax=-.13f+.09f*sin(th);ay=.17f*sin(th+.9);}
        if(n.equals("tail_tip")){ax=-.23f+.10f*sin(th-.74);ay=.18f*sin(th-.15);}
        if(n.startsWith("upper")||n.startsWith("lower")||n.startsWith("paw")){
            int i=n.charAt(n.length()-1)-'0';float[] a=solve(scene,i,t);
            ax=n.startsWith("upper")?a[0]:n.startsWith("lower")?a[1]:-a[0]-a[1];
        }
        return new Pose(x,y,z,ax,ay,az);
    }
}
