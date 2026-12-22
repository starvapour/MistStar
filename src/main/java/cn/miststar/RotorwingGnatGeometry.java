package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Closed geometry for a fictional tiny insect. Visual poses only. +Y down, -Z forward. */
public final class RotorwingGnatGeometry {
    private RotorwingGnatGeometry(){}
    public static final int ATLAS=128,CYCLE=48;
    public static final float SCALE=16*.133f/21.66f;
    public static final String TEXTURE="miststar:textures/entity/rotorwing_gnat.png";
    public record Vec(float x,float y,float z){
        public Vec add(Vec p){return new Vec(x+p.x,y+p.y,z+p.z);}
        public Vec sub(Vec p){return new Vec(x-p.x,y-p.y,z-p.z);}
        public Vec mul(float r){return new Vec(x*r,y*r,z*r);}
        public float dot(Vec p){return x*p.x+y*p.y+z*p.z;}
        public Vec cross(Vec p){return new Vec(y*p.z-z*p.y,z*p.x-x*p.z,x*p.y-y*p.x);}
        public float len(){return (float)Math.sqrt(dot(this));}
        public Vec unit(){float l=len();return l<1e-7f?new Vec(0,1,0):mul(1/l);}
    }
    public record Patch(int u,int v,int w,int h){}
    public record Quad(Vec a,Vec b,Vec c,Vec d,int u,int v,int w,int h,int limb,int kind){
        public Vec normal(){return b.sub(a).cross(c.sub(a)).unit();}
    }
    public record Unit(int id,String name,Vec root,List<Quad> mesh){}
    public record State(List<Unit> skin,Vec mantleRoot,Vec rotorA,Vec rotorB,Vec lowRootA,Vec lowRootB,Vec lowA,Vec lowB,float bob){
        public List<Quad> faces(){return skin.stream().flatMap(u->u.mesh.stream()).toList();}
    }
    private static final Vec UP=new Vec(0,-1,0);
    private static Vec p(float x,float y,float z){return new Vec(x,y,z);}
    private static float s(double a){return (float)Math.sin(a);}
    private static float c(double a){return (float)Math.cos(a);}
    private static float l(float a,float b,float t){return a+(b-a)*t;}
    private static float cl(float f){return Float.isFinite(f)?Math.max(0,Math.min(1,f)):0;}
    private static void box(List<Quad> out,int id,int art,Vec root,Vec x,Vec y,Vec z,int u,int v,int w,int h){
        Vec[] corners=new Vec[8];
        for(int i=0;i<8;i++)corners[i]=root.add(x.mul(i&1)).add(y.mul((i>>1)&1)).add(z.mul((i>>2)&1));
        for(var a:new int[][]{{1,0,2,3},{4,5,7,6},{0,4,6,2},{5,1,3,7},{0,1,5,4},{6,7,3,2}}){
            boolean end=a[0]==1 || a[0]==4;
            out.add(new Quad(corners[a[0]],corners[a[1]],corners[a[2]],corners[a[3]],u,v,end?Math.min(w,h):w,h,id,art));
        }
    }
    private static Unit body(int id,String name,float x,float y,float z,float w,float h,float depth,int u,int v,int tw,int th) {
        var out=new ArrayList<Quad>();
        var root=p(x,y,z);
        box(out,id,id==3?2:id,root,p(w,0,0),p(0,h,0),p(0,0,depth),u,v,tw,th);
        return new Unit(id,name,root,List.copyOf(out));
    }
    private static Unit leg(int id,Vec start,Vec end){
        var out=new ArrayList<Quad>();
        var axis=end.sub(start);
        var x=p(axis.y,-axis.x,0).unit().mul(.41f);
        var z=x.cross(axis).unit().mul(.42f);
        box(out,id,6,start.sub(x.add(z).mul(.5f)),x,axis,z,0,42,2,6);
        return new Unit(id,"leg",start,List.copyOf(out));
    }
    private static Vec around(Vec a,double t,float mirror) {
        float x=mirror*a.x,z=mirror*a.z;
        return p(c(t)*x+s(t)*z,a.y,-s(t)*x+c(t)*z+.34f);
    }
    private static Vec position(Vec a,float pitch,float bob) {
        // Centre the swept rotor and the long abdomen within the same turning radius.
        return p(a.x,a.y*c(pitch)-a.z*s(pitch)+bob,a.y*s(pitch)+a.z*c(pitch)-1.86f);
    }
    private static Unit posed(Unit u,float pitch,float bob){
        var mesh=u.mesh.stream().map(f->
          new Quad(position(f.a,pitch,bob),position(f.b,pitch,bob),position(f.c,pitch,bob),position(f.d,pitch,bob),
          f.u,f.v,f.w,f.h,f.limb,f.kind)).toList();
        return new Unit(u.id,u.name,position(u.root,pitch,bob),mesh);
    }
    private static Unit wing(int id,Vec a,Vec b,float width){
        var lateral=b.sub(a).cross(UP).unit().mul(width/2);
        boolean upper=id<=5;
        var face=new Quad(a.sub(lateral),b.sub(lateral),b.add(lateral),a.add(lateral),
                0,upper?56:76,upper?42:26,upper?14:10,id,upper?3:4);
        return new Unit(id,upper?"rotor":"balance",a,List.of(face));
    }
    /** A frame of a freely chosen visual cycle. It has no simulated air, lift force, AI, world position, or events. */
    public static State sample(float age,float motionAmount){
        double ticks=Float.isFinite(age)?age/(double)CYCLE:0;
        double t=2*Math.PI*(ticks-Math.floor(ticks));
        float m=cl(motionAmount),bob=.53f*m*s(2*t-.29),pitch=.038f*m*c(2*t+.38);
        var st=new ArrayList<Unit>();
        st.add(body(0,"abdomen base",-1.24f,-.84f,3.1f,2.48f,2.2f,4.05f,0,0,14,8));
        st.add(body(16,"abdomen middle",-1.02f,-.61f,7.03f,2.04f,1.93f,3.96f,0,10,14,7));
        st.add(body(17,"abdomen tip",-.74f,-.25f,10.89f,1.48f,1.52f,2.62f,0,19,9,5));
        st.add(body(18,"terminal plate",-.53f,.08f,13.41f,1.06f,1.04f,1.35f,8,19,5,5));
        st.add(body(1,"thorax",-1.63f,-1.55f,-2.65f,3.26f,3.08f,6.06f,20,0,20,11));
        st.add(body(2,"head",-1.47f,-1.45f,-6.90f,2.94f,2.66f,4.38f,20,14,15,9));
        var mantleRoot=p(0,-1.40f,.34f);
        st.add(body(3,"collar",-.8f,-2.96f,-.47f,1.6f,1.55f,1.61f,20,26,6,6));
        var rotorA=around(p(10.41f,-2.96f-.27f*m*c(t+.6),1.40f),t,+1);
        var rotorB=around(p(10.06f,-2.90f+.21f*m*c(t+.6),1.75f),t,-1);
        st.add(wing(4,around(p(.18f,-2.19f,.04f),t,+1),rotorA,3.40f));
        st.add(wing(5,around(p(.19f,-2.18f,.08f),t,-1),rotorB,3.40f));
        var lowA=p(5.30f,2.76f+.52f*m*s(2*t+.72),3.45f-.63f*m*c(2*t+.42));
        var lowB=p(-5.27f,2.90f+.42f*m*s(2*t-.54),3.59f+.54f*m*c(2*t-.32));
        var rootA=p(.70f,1.02f,.63f);var rootB=p(-.69f,1.04f,.65f);
        st.add(wing(6,rootA,lowA,2.55f));
        st.add(wing(7,rootB,lowB,2.55f));
        for(int sign:new int[]{-1,1}){
            int n=sign<0?8:12;
            st.add(body(n,"eye",sign*1.49f-.48f,-1.14f,-6.5f,.96f,1.96f,2.21f,0,30,7,7));
            for(int j=0;j<3;j++) {
                var root=p((j==2?.76f:.83f)*sign,.49f+.14f*j,-1.84f+1.30f*j);
                var tip=p((2.0f+.36f*j)*sign,2.00f+.61f*j+.14f*m*s(3*t+j+sign*.3),-2.50f+2.21f*j);
                st.add(leg(n+j+1,root,tip));
            }
        }
        var units=st.stream().map(u->posed(u,pitch,bob)).toList();
        return new State(units,position(mantleRoot,pitch,bob),position(rotorA,pitch,bob),position(rotorB,pitch,bob),
           position(rootA,pitch,bob),position(rootB,pitch,bob),position(lowA,pitch,bob),position(lowB,pitch,bob),bob);
    }
}
