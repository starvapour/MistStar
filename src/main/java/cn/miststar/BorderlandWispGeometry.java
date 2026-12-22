package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** In-place visual pose sampler. +Y down. A plotted point is a visual sample, never a single creature. */
public final class BorderlandWispGeometry {
    private BorderlandWispGeometry() {}
    public static final int ATLAS=32,CYCLE=160,COUNT=242;
    public static final float PREVIEW_UNIT=.075f;
    public static final String BODY="miststar:textures/entity/borderland_wisp.png";
    public static final String LOCAL="miststar:textures/entity/borderland_wisp_local.png";
    public record V(float x,float y,float z) {
        public V add(V p){ return new V(x+p.x,y+p.y,z+p.z); }
        public V sub(V p){ return new V(x-p.x,y-p.y,z-p.z); }
        public V scale(float k){return new V(x*k,y*k,z*k);}
        public float dot(V k){return x*k.x+y*k.y+z*k.z;}
        public V cross(V k){return new V(y*k.z-z*k.y,z*k.x-x*k.z,x*k.y-y*k.x);}
        public float len(){return (float)Math.sqrt(dot(this));}
        public V unit(){return scale(1/Math.max(1e-8f,len()));}
    }
    public record Triangle(V a,V b,V c) { public V normal(){return b.sub(a).cross(c.sub(a)).unit();}}
    public record Mote(int index,V center,float radius,int ordinary,int local,List<Triangle> shell){}
    public record Pose(double cycle,float spread,float shift,List<Mote> motes){}
    private record Seed(V loose,V first,float diameter,float strength,int slot){}
    private static final V ZERO=p(0,0,0);
    private static final V[] tips={p(1,0,0),p(-1,0,0),p(0,1,0),p(0,-1,0),p(0,0,1),p(0,0,-1)};
    private static final int[][] indices={{0,2,4},{0,5,2},{0,3,5},{0,4,3},{1,4,2},{1,2,5},{1,5,3},{1,3,4}};
    private static final List<Seed> bank=init();
    private static V p(float x,float y,float z){return new V(x,y,z);}
    private static float sin(double x){return (float)Math.sin(x);}
    private static float cos(double x){return (float)Math.cos(x);}
    private static float clamp(float x){return Math.max(0,Math.min(1,x));}
    private static float ease(float x){x=clamp(x);return x*x*x*(x*(x*6-15)+10);}
    private static V mix(V a,V b,float k){return a.scale(1-k).add(b.scale(k));}
    private static float mix(float a,float b,float k){return a+(b-a)*k;}
    private static float u(int i,int b){
        int x=i*0x1b873593+b*0x632be59b+0x1f7a28d5;
        x=(x^(x>>>16))*0x7feb352d;x=(x^(x>>>15))*0x846ca68b;
        return ((x^(x>>>16))>>>8)*0x1.0p-24f;
    }
    private static V ellipsoid(int i,V center,V rad) {
        // Analytic sampling of a true volume, not pixels on a card.
        double theta=2*Math.PI*u(i,1);
        float depth=2*u(i,2)-1,q=(float)Math.cbrt(u(i,3)),c=(float)Math.sqrt(1-depth*depth);
        return center.add(p(rad.x*q*c*cos(theta),rad.y*q*depth,rad.z*q*c*sin(theta)));
    }
    private static V assemble(int i){
        if(i<30) return ellipsoid(i,p(0,-7.37f,-.03f),p(1.65f,2.20f,1.43f)); // face-free head volume
        if(i<102)return ellipsoid(i,p(.04f,-2.37f,0),p(2.47f,4.28f,1.80f));
        if(i<132)return ellipsoid(i,p(-2.93f,-2.52f,.13f),p(2.48f,1.60f,1.23f));
        if(i<155)return ellipsoid(i,p(2.89f,-2.10f,-.38f),p(2.35f,1.70f,1.05f));
        if(i<209) {
            V v=ellipsoid(i,p(.06f,2.91f,.2f),p(2.30f,4.26f,1.68f));
            return p(v.x*(1-.070f*Math.max(0,v.y)),v.y,v.z);
        }
        V t=ellipsoid(i,p(0,1.31f,.10f),p(4.62f,8.21f,2.48f));
        return t;  // fringe points: no legs, outer skin, fixed face or hard edge
    }
    private static List<Seed> init(){
        var a=new ArrayList<Seed>();
        for(int i=0;i<COUNT;i++){
            V shape=assemble(i);
            V loose=ellipsoid(i+10071,p(0,-.3f,0),p(11.5f,9.20f,6.25f));
            a.add(new Seed(loose,shape,mix(.137f,.505f,(float)Math.pow(u(i,4),1.95)),
                    mix(.36f,1.0f,u(i,5)),(i*109+31)%COUNT));
        }
        return List.copyOf(a);
    }
    private static V second(V a){
        // Modest lean and asymmetric arms, no assumption about normal anatomy.
        float q=(a.y+1)*.099f; float k=clamp((a.x-1.05f)/2.7f);
        return p(.92f*a.x+q+.30f,a.y-1.45f*k+(a.y<-6?.36f:0),a.z+.15f*a.x);
    }
    private static List<Triangle> shell(V c,float r,int i,double ang){
        V[] v=new V[6];
        float a=.83f*u(i,17)+.2f*sin(ang),b=6.28f*u(i,19)+.40f*sin(ang+.23*i);
        for(int j=0;j<6;j++){
            V h=tips[j];
            float x=h.x*cos(a)+h.z*sin(a),z=-h.x*sin(a)+h.z*cos(a);
            float length=(1+.18f*(u(i,j+56)-.5f))*r;
            v[j]=c.add(p(x*cos(b)-h.y*sin(b),x*sin(b)+h.y*cos(b),z).scale(length));
        }
        var f=new ArrayList<Triangle>(8);
        for(var k:indices)f.add(new Triangle(v[k[0]],v[k[1]],v[k[2]]));
        return List.copyOf(f);
    }
    public static Pose sample(float age){ return sample(age,-1,1); }
    public static Pose sample(float age,float mimic,int step){
        if (step<1) throw new IllegalArgumentException("step");
        double day=Float.isFinite(age)?age/(double)CYCLE:0;
        float t=(float)(day-Math.floor(day));
        float spread=t<.155f?0:t<.344f?ease((t-.155f)/.189f):t<.438f?1:
                     t<.647f?1-ease((t-.438f)/.209f):t<.77f?0:t<.895f?ease((t-.77f)/.125f):1-ease((t-.895f)/.105f);
        if (mimic>=0) spread=1-ease(mimic);
        float phaseB=ease((t-.365f)/.072f)*(1-ease((t-.876f)/.043f));
        double a=2*Math.PI*t;
        var sample=new ArrayList<Mote>((COUNT+step-1)/step);
        for(int i=0;i<COUNT;i+=step){
            var s=bank.get(i);var q=bank.get(s.slot);
            V form=mix(s.first,second(q.first),phaseB);
            V loose=s.loose.add(p(.35f*sin(a),.30f*sin(a*2+.17*i),.38f*cos(a+.25*i)));
            V pos=mix(form,loose,spread).add(p(.19f*sin(a+.29*i),.16f*cos(a*2+.18*i),.16f*sin(a*2+.37*i)));
            boolean rim=i>=209;
            float variation=s.strength*(.88f+.12f*cos(a*2+u(i,8)*6.28));
            int normal=Math.round((rim?78:114)*variation*mix(1,.74f,spread));
            int light=Math.round((rim?53:94)*variation*mix(1,.78f,spread));
            // The independent cosmetic layer is deliberately capped.
            sample.add(new Mote(i,pos,s.diameter,normal,light,shell(pos,s.diameter,i,a)));
        }
        return new Pose(t,spread,phaseB,List.copyOf(sample));
    }
}
