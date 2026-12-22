package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Closed low sponge-like observation model. +Y down, -Z forward. No host coupling or live clock logic. */
public final class TimewheelColonyGeometry {
    private TimewheelColonyGeometry(){}
    public static final int ATLAS=128, DETAIL=16, CYCLE=60, TOKENS=24;
    /** Unmeasured preview unit convention; does not specify an in-world or canonical size. */
    public static final float SCALE=.50f;
    public static final String BASE="miststar:textures/entity/timewheel_colony.png";
    public static final String MARK="miststar:textures/entity/timewheel_colony_marks.png";
    public record Vec(float x,float y,float z){
        public Vec add(Vec p){return new Vec(x+p.x,y+p.y,z+p.z);}
        public Vec sub(Vec p){return new Vec(x-p.x,y-p.y,z-p.z);}
        public Vec mul(float r){return new Vec(x*r,y*r,z*r);}
        public float dot(Vec p){return x*p.x+y*p.y+z*p.z;}
        public Vec cross(Vec p){return new Vec(y*p.z-z*p.y,z*p.x-x*p.z,x*p.y-y*p.x);}
        public float len(){return (float)Math.sqrt(dot(this));}
        public Vec unit(){float l=len();return l<1e-8f?new Vec(0,1,0):mul(1/l);}
    }
    public record Quad(Vec a,Vec b,Vec c,Vec d,int u,int v,int w,int h,int kind){
        public Vec normal(){return b.sub(a).cross(c.sub(a)).unit();}
    }
    public record Stripe(int index,float fill,List<Quad> faces){}
    public record State(List<Quad> body,List<Stripe> stripes){}
    private static final int SEG=24, RINGS=14;
    private static final double TURN=2*Math.PI;
    private static final Vec UP=new Vec(0,-1,0);
    private static Vec p(float x,float y,float z){return new Vec(x,y,z);}
    private static float s(double a){return (float)Math.sin(a);}
    private static float c(double a){return (float)Math.cos(a);}
    private static float clamp(float a,float b){return Float.isFinite(a)?Math.max(0,Math.min(a,b)):0;}
    private static double sq(double a){return a*a;}

    private static Vec skin(float r,double a,boolean top,double phase,float swell) {
        if(r==0)return p(0,top?-1.57f:-.14f,0);
        float rim=1+.041f*c(5*a+.35)+.021f*s(8*a-1.1)+.032f*c(3*a+.7);
        float bend=swell*(.46f*s(phase*2+3*a+4.2*r)+.15f*s(phase-a+7*r))*(r*r*r);
        float in=1+.023f*s(2*phase-3.2*a)*swell*r*r;
        float x=9.0f*r*c(a)*rim*in;
        float z=7.96f*r*s(a)*(1+.034f*c(4*a+.2))*rim*in;
        float y;
        if(top)y=-.68f-.89f*(1-r*r)+.105f*s(7*r)*r*c(3*a-.1);
        else y=.50f+.13f*(1-r)+1.04f*(float)Math.exp(-sq((r-.47f)/.126f))-.77f*(float)Math.exp(-sq(r/.325f));
        y+=bend;
        return p(x,y,z);
    }
    private static Quad q(Vec a,Vec b,Vec c,Vec d,boolean reverse,int u,int v,int w,int h,int kind){
        if(reverse){
            if(c.equals(d)){var x=b;b=c;c=x;d=x;}
            else{var x=b;b=d;d=x;}
        }
        return new Quad(a,b,c,d,u,v,w,h,kind);
    }
    private static List<Quad> body(double m,float r){
        List<Quad> fs=new ArrayList<>();
        for(int j=0;j<SEG;j++){
            double a=j*TURN/SEG,b=((j+1)%SEG)*TURN/SEG;
            for(boolean top:new boolean[]{true,false})for(int k=0;k<RINGS;k++){
                float f=k/(float)RINGS,g=(k+1)/(float)RINGS;
                Vec u=skin(f,a,top,m,r),v=skin(g,a,top,m,r),w=skin(g,b,top,m,r),z=skin(f,b,top,m,r);
                int tex=(top?4:62)+k*(top?4:3);
                fs.add(q(u,v,w,k==0?w:z,!top,3+j*84/SEG,tex,3,top?4:3,top?0:1));
            }
            fs.add(q(skin(1,a,true,m,r),skin(1,a,false,m,r),skin(1,b,false,m,r),skin(1,b,true,m,r),false,
                  3+j*84/SEG,107,3,8,2));
        }
        return List.copyOf(fs);
    }

    // Barycentric interpolation on the exact skin triangles, not a flat translucent plane.
    private static Vec onTop(float r,double a,double t,float motion){
        float f=r*RINGS;int i=(int)f;float u=f-i;
        double turn=a/TURN;turn-=Math.floor(turn);
        double w=turn*SEG;int j=(int)w;float v=(float)(w-j);
        double a0=j*TURN/SEG,a1=((j+1)%SEG)*TURN/SEG;
        Vec A=skin(i/(float)RINGS,a0,true,t,motion),B=skin((i+1)/(float)RINGS,a0,true,t,motion);
        Vec C=skin((i+1)/(float)RINGS,a1,true,t,motion),D=skin(i/(float)RINGS,a1,true,t,motion);
        Vec x=u>=v?A.mul(1-u).add(B.mul(u-v)).add(C.mul(v)):A.mul(1-v).add(C.mul(u)).add(D.mul(v-u));
        return x.add(UP.mul(.027f));
    }
    private static Vec inkPoint(int j,float u,int side,double phase,float motion){
        var a=j*TURN/8-.11+.065*s(j*1.74)+.96*u-.60*u*u+.21*u*u*u;
        float width=(.021f+.033f*s(Math.PI*u))*(1+.17f*c(j));
        float r=.263f+.55f*u+.026f*s(j*.97)+side*.0049f*s(Math.PI*u);
        return onTop(r,a+side*width,phase,motion);
    }
    private static Stripe stripe(int j,float reveal,double phase,float motion){
        List<Quad> fs=new ArrayList<>();
        for(int k=0;k<TOKENS;k++){
            float a=k/(float)TOKENS,b=Math.min(reveal,(k+1)/(float)TOKENS);
            if(b-a<.000003f)break;
            var c0=inkPoint(j,a,-1,phase,motion);var c1=inkPoint(j,a,1,phase,motion);
            var d0=inkPoint(j,b,-1,phase,motion);var d1=inkPoint(j,b,1,phase,motion);
            fs.add(q(c0,d0,d1,c1,false,2,3,10,6,3));
        }
        return new Stripe(j,reveal,List.copyOf(fs));
    }
    /** show is a manual visual reveal budget 0..8. Caller supplies an ordinary-light opaque pass and ordinary mark pass. */
    public static State sample(float age,float ripple,float show,boolean fading){
        double dt=Float.isFinite(age)?age/(double)CYCLE:0;
        double phase=TURN*(dt-Math.floor(dt));
        float motion=clamp(ripple,1),amount=clamp(show,8);
        var bands=new ArrayList<Stripe>();
        for(int i=0;i<8;i++)bands.add(stripe(i,clamp(amount-(fading?7-i:i),1),phase,motion));
        return new State(body(phase,motion),List.copyOf(bands));
    }
}
