package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Four thin wing lobes; +Y down, -Z forward. No world interactions, activity schedules or navigation. */
public final class NightglowGeometry {
    private NightglowGeometry(){}
    public static final int BODY_ATLAS=128,WING_ATLAS=128,FLAP_CYCLE=8,LIGHT_CYCLE=40;
    public static final float SCALE=.145f;
    public static final String BODY_TEXTURE="miststar:textures/entity/nightglow_butterfly.png";
    public static final String WING_TEXTURE="miststar:textures/entity/nightglow_butterfly_wings.png";
    public static final String GLOW_TEXTURE="miststar:textures/entity/nightglow_butterfly_emissive.png";
    public record Vec(float x,float y,float z){
        public Vec add(Vec p){return new Vec(x+p.x,y+p.y,z+p.z);}
        public Vec sub(Vec p){return new Vec(x-p.x,y-p.y,z-p.z);}
        public Vec mul(float k){return new Vec(x*k,y*k,z*k);}
        public float dot(Vec p){return x*p.x+y*p.y+z*p.z;}
        public Vec cross(Vec p){return new Vec(y*p.z-z*p.y,z*p.x-x*p.z,x*p.y-y*p.x);}
        public Vec unit(){return mul(1/(float)Math.sqrt(dot(this)));}
    }
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d){}
    public record Section(String id,String boss,float x,float y,float z,int sign,List<Box> boxes){}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll){}
    public record Wing(int side,boolean hind,Vec root,int u,int v,List<Vec> edge,Vec hub,float sx,float sz){}
    public record Vertex(Vec p,float u,float v){}
    public record Face(Vertex a,Vertex b,Vertex c,Vertex d,Vec n,boolean panel,int wingIndex,boolean upper){}
    private static final class Bld{
        final List<Section> parts=new ArrayList<>();final List<Box> pending=new ArrayList<>();
        final int[] rows=new int[BODY_ATLAS];
        void box(String m,float x,float y,float z,int w,int h,int d){
            int a=2*(w+d),b=h+d,u=-1,v=BODY_ATLAS;
            for(int q=1;q+a<BODY_ATLAS;q++){
                int t=1;for(int j=q;j<=q+a;j++)t=Math.max(t,rows[j]);
                if(t<v){u=q;v=t;}
            }
            if(u<0||v+b>=BODY_ATLAS)throw new IllegalStateException("atlas");
            for(int q=u;q<=u+a;q++)rows[q]=v+b+1;
            pending.add(new Box(m,u,v,x,y,z,w,h,d));
        }
        void pair(int s,String m,float x,float y,float z,int w,int h,int d){box(m,s>0?x:-x-w,y,z,w,h,d);}
        void done(String n,String p,float x,float y,float z,int s){
            parts.add(new Section(n,p,x,y,z,s,List.copyOf(pending)));pending.clear();
        }
    }
    private static List<Section> body(){
        var p=new Bld();
        p.box("fur",-1.25f,-1.32f,-2.95f,3,3,6);
        p.box("fur",-1.10f,-1.88f,-2.4f,2,2,4);
        p.box("crown",-1.62f,-1.5f,-2.2f,3,2,2);
        p.done("thorax","",0,0,0,0);
        p.box("abdomen",-1.04f,-1.02f,-.85f,2,2,6);
        p.box("abdomen",-1.11f,-.92f,4.5f,2,2,3);
        p.box("band",-.75f,-.75f,6.6f,1,1,1);
        p.done("abdomen","thorax",0,.16f,1.83f,0);
        p.box("head",-1.18f,-1.2f,-1.6f,2,2,3);
        for(int s:new int[]{-1,1})p.pair(s,"eye",.63f,-.91f,-1.69f,1,1,2);
        p.done("head","thorax",0,-.33f,-3.18f,0);
        for(int s:new int[]{-1,1}){
            String k=s<0?"_n":"_p";
            p.box("antenna",-.4f,-.3f,-3.1f,1,1,4);
            p.done("antenna"+k,"head",s*.8f,-.83f,-1.04f,s);
            p.box("tip",-.37f,-.38f,-2.05f,1,1,3);
            p.done("tip"+k,"antenna"+k,0,-.13f,-2.95f,s);
            for(int i=0;i<3;i++){
                p.pair(s,"limb",-.12f,-.45f,-.39f,3,1,1);
                p.pair(s,"foot",2.24f,.30f,-.33f,1,2,1);
                p.done("leg"+k+i,"thorax",s*.88f,.94f,-1.98f+i*1.44f,s);
            }
        }
        return List.copyOf(p.parts);
    }
    public static final List<Section> SECTIONS=body();
    private static List<Vec> contour(float[][] pts){
        List<Vec> o=new ArrayList<>();
        for(float[] a:pts)o.add(new Vec(a[0],a[1],a[2]));
        return List.copyOf(o);
    }
    private static final List<Vec> FORE=contour(new float[][]{
      {0,0,-.76f},{2.55f,-.15f,-3.16f},{5.25f,-.25f,-6.15f},{8.59f,-.41f,-8.32f},
      {11.25f,-.50f,-8.67f},{13.40f,-.34f,-7.55f},{14.21f,-.21f,-5.38f},{13.41f,-.14f,-3.12f},
      {11.62f,.13f,-1.61f},{9.18f,.18f,-.23f},{6.36f,.14f,.96f},{3.04f,.06f,1.72f},{0,0,1.33f}
    });
    private static final List<Vec> HIND=contour(new float[][]{
      {0,0,-1.25f},{2.15f,-.12f,-2.14f},{5.01f,-.20f,-2.31f},{7.84f,-.29f,-1.60f},
      {9.64f,-.25f,.17f},{10.33f,-.15f,2.23f},{9.91f,.10f,4.91f},{8.25f,.22f,6.7f},
      {6.54f,.19f,7.30f},{4.29f,.12f,7.09f},{2.28f,.14f,6.08f},{.71f,.11f,4.02f},{0,0,1.7f}
    });
    public static final List<Wing> WINGS=List.of(
        new Wing(-1,false,new Vec(-1.13f,-1.49f,-1.03f),3,3,FORE,new Vec(6.18f,-.17f,-3.51f),14.55f,-9),
        new Wing(1,false,new Vec(1.13f,-1.49f,-1.03f),37,3,FORE,new Vec(6.18f,-.17f,-3.51f),14.55f,-9),
        new Wing(-1,true,new Vec(-1.13f,-1.17f,.68f),3,37,HIND,new Vec(4.57f,-.03f,2.33f),10.73f,-2.56f),
        new Wing(1,true,new Vec(1.13f,-1.17f,.68f),37,37,HIND,new Vec(4.57f,-.03f,2.33f),10.73f,-2.56f)
    );
    private static float cap(float f){return Float.isFinite(f)?Math.min(1,Math.max(0,f)):0;}
    private static double cycle(float i,int n){return Float.isFinite(i)?Math.IEEEremainder(i,n)*2*Math.PI/n:0;}
    public static Pose pose(Section s,float age,float flap){
        float a=cap(flap),p=0,q=0,l=0;
        float t=(float)cycle(age,FLAP_CYCLE);
        if(s.id.equals("head"))p=.06f*a*(float)Math.sin(t-.33f);
        if(s.id.equals("abdomen"))p=.06f+.13f*a*(float)Math.cos(t-.41f);
        if(s.id.startsWith("antenna")){q=s.sign*.37f;p=-.61f-.05f*a*(float)Math.sin(t);}
        if(s.id.startsWith("tip")){q=s.sign*.19f;p=.42f;}
        if(s.id.startsWith("leg")){l=s.sign*(.72f+.24f*a);q=s.sign*.22f;}
        return new Pose(s.x,s.y,s.z,p,q,l);
    }
    public static Pose wingPose(int i,float age,float flight){
        Wing w=WINGS.get(i);float a=cap(flight),k=w.side;
        double t=cycle(age,FLAP_CYCLE)+(w.hind?-.53:0);
        float l=k*(-.48f*(1-a)+a*(-.17f+.92f*(float)Math.sin(t)));
        float q=k*(w.hind?-.16f:.10f)+k*a*(.11f*(float)Math.cos(t)+.052f*(float)Math.sin(t));
        float p=(w.hind?.035f:-.075f)+a*.12f*(float)Math.cos(t+.44);
        return new Pose(w.root.x,w.root.y,w.root.z,p,q,l);
    }
    /** Only tint opacity for the flight display. Never affects the entity or world lighting. */
    public static int glowAlpha(int w,float age,float strength){
        float a=cap(strength);double t=cycle(age,LIGHT_CYCLE)+WINGS.get(w).side*.26+(WINGS.get(w).hind?.86:0);
        return (int)Math.round(a*255*(.48+.39*Math.sin(t)));
    }
    public static Vec transform(Vec a,Pose p) {
        double sx=Math.sin(p.pitch),cx=Math.cos(p.pitch),sy=Math.sin(p.yaw),cy=Math.cos(p.yaw),sz=Math.sin(p.roll),cz=Math.cos(p.roll);
        double x=a.x,j=a.y*cx-a.z*sx,z=a.y*sx+a.z*cx;
        double i=x*cy+z*sy,y=j,k=-x*sy+z*cy;
        return new Vec(p.x+(float)(i*cz-y*sz),p.y+(float)(i*sz+y*cz),p.z+(float)k);
    }
    private static Vertex point(Wing w,Vec p,float d){
        float v=Math.min(.995f,Math.max(.005f,(p.z-w.sz)/(w.hind?10.26f:11.03f)));
        float u=Math.min(.995f,Math.max(.005f,p.x/w.sx));
        return new Vertex(new Vec(p.x*w.side,p.y+d,p.z),
            (w.u+.5f+31*u)/WING_ATLAS,(w.v+.5f+31*v)/WING_ATLAS);
    }
    private static Face expose(Vertex a,Vertex b,Vertex c,Vertex d,boolean panel,int index,boolean top){
        Vec n=b.p.sub(a.p).cross(c.p.sub(a.p)).unit();
        if(panel && (n.y<0)!=top){
            if(c.equals(d)){var s=b;b=c;c=s;d=s;}
            else {var s=b;b=d;d=s;}
            n=n.mul(-1);
        }
        return new Face(a,b,c,d,n,panel,index,top);
    }
    private static List<Face> faces(){
        List<Face> out=new ArrayList<>();
        for(int i=0;i<WINGS.size();i++){
            Wing w=WINGS.get(i);
            float d=w.hind?.044f:.056f;
            for(int k=0;k<w.edge.size();k++){
                Vec a=w.edge.get(k),b=w.edge.get((k+1)%w.edge.size());
                Vertex h1=point(w,w.hub,-d),a1=point(w,a,-d),b1=point(w,b,-d);
                Vertex h2=point(w,w.hub,d),a2=point(w,a,d),b2=point(w,b,d);
                out.add(expose(h1,a1,b1,b1,true,i,true));
                out.add(expose(h2,a2,b2,b2,true,i,false));
                out.add(w.side>0?expose(a1,a2,b2,b1,false,i,false):expose(a1,b1,b2,a2,false,i,false));
            }
        }
        return List.copyOf(out);
    }
    public static final List<Face> WING_MESH=faces();
}
