package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** An extremely thin, slowly folding near-floor sheet. Visual only, +Y down. +Y down, -Z forward. */
public final class SiltDiscAnimalGeometry {
    private SiltDiscAnimalGeometry(){}
    public static final int ATLAS=128,CYCLE=84,RINGS=12,SECT=34;
    public static final float SCALE=.72f;
    public static final String TEXTURE="miststar:textures/entity/silt_disc_animal.png";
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
    public record Node(Vec top,Vec underside,float radius){}
    public record State(List<Quad> upper,List<Quad> lower,List<Quad> hem,List<Node> nodes){
        public List<Quad> faces(){return java.util.stream.Stream.of(upper,lower,hem).flatMap(List::stream).toList();}
    }
    private static final Vec UP=new Vec(0,-1,0),OVER=new Vec(1,0,0);
    private static Vec p(float x,float y,float z){return new Vec(x,y,z);}
    private static float s(double a){return (float)Math.sin(a);}
    private static float c(double a){return (float)Math.cos(a);}
    private static float l(float a,float b,float t){return a+(b-a)*t;}
    private static Vec l(Vec a,Vec b,float t){return a.mul(1-t).add(b.mul(t));}
    private static float cl(float f){return Float.isFinite(f)?Math.max(0,Math.min(1,f)):0;}
    private static float smooth(float f){return f*f*(3-2*f);}
    private static Patch tile(int k){return new Patch(3+17*(k%7),3+19*(k/7),14,16);}
    private static Quad q(Vec a,Vec b,Vec c,Vec d,boolean reverse,Patch t,int id,int art) {
        if(reverse){
            if(c.equals(d)){Vec x=b;b=c;c=x;d=x;}
            else{Vec x=b;b=d;d=x;}
        }
        return new Quad(a,b,c,d,t.u,t.v,t.w,t.h,id,art);
    }
    private static Node cell(float r,int i,double ph,float activity){
        double a=(i%SECT)*2*Math.PI/SECT;
        float e=1+.064f*c(2*a+.52)+.044f*s(3*a-1.09)+.038f*s(5*a+.14)+.034f*c(7*a-1.18)+.021f*s(9*a+.38)-.088f*(float)Math.exp(-mSq((float)(a-1.17)/.28f));
        // The asymmetry comes from the membrane edge, not fins or a rigid circular skeleton.
        float pulse=s(2*a-ph-1.7*r),grain=s(3*a-ph*1.0-3.2*r);
        float edge=1+activity*r*r*(.040f*pulse+.019f*grain+.014f*s(5*a-ph*2+r));
        float x=(float)((15.88f*r*e*edge)*mcos(a))+.62f*r*r*c(2*a+.9)-.45f;
        float z=(float)((13.77f*r*e*edge)*msin(a))+.77f*r*r*s(a-1.12)+.20f;
        float along=r*c(a),across=r*s(a);
        float fold1=(float)Math.exp(-mSq((across-.20f-.39f*along-.22f*along*along)/.18f));
        float fold2=(float)Math.exp(-mSq((along+.44f-.23f*across)/.19f));
        float bend=.061f+.154f*fold1*(1-.50f*r)+.135f*fold2*(.60f+.16f*s(ph))*r+.029f*s(12*along+7*across);
        float edgeGate=cl((r-.44f)/.51f);
        float ridge=cl((1.13f*pulse+.25f*grain+.16f*s(5*a-ph*2+.4*r)+.035f)/1.48f);
        float curler=activity*(.92f*ridge*ridge)*edgeGate + .068f*activity*s(ph+3*a+3*r)*r;
        float lev=Math.max(0,bend-.182f+curler);
        float thin=.15f+.20f*(1-r)*(1-r)+.027f*r*(.55f+.45f*c(3*a+6*r));
        if(r==0){
            x=-.45f;z=.20f;lev=0;thin=.35f;
        }
        return new Node(p(x,-lev-thin,z),p(x,-lev,z),r);
    }
    private static double mcos(double a){return Math.cos(a);}
    private static double msin(double a){return Math.sin(a);}
    private static float mSq(float a){return a*a;}
    private static Patch art(int type,int i,int j){
        return switch(type){
            case 0->new Patch(3+3*j,2+i*6,3,6);
            case 1->new Patch(3+3*j,78+i*3,3,3);
            default->new Patch(3+3*j,119,3,5);
        };
    }
    public static State sample(float age,float ripple){
        double t=Float.isFinite(age)?age/(double)CYCLE:0;
        double ph=2*Math.PI*(t-Math.floor(t));float f=cl(ripple);
        var meshTop=new ArrayList<Quad>();var meshLow=new ArrayList<Quad>();var sides=new ArrayList<Quad>();
        var physical=new ArrayList<Node>();
        Node[][] g=new Node[RINGS+1][SECT];
        for(int z=0;z<=RINGS;z++){
            float sigma=z/(float)RINGS;
            for(int a=0;a<SECT;a++){
                g[z][a]=cell(sigma,a,ph,f);
                if(z>0||a==0)physical.add(g[z][a]);
            }
        }
        for(int i=0;i<RINGS;i++)for(int j=0;j<SECT;j++){
            int k=(j+1)%SECT;
            var a=g[i][j];var b=g[i][k];var c=g[i+1][k];var d=g[i+1][j];
            if(i==0){
                meshTop.add(q(a.top,c.top,d.top,d.top,true,art(0,i,j),0,0));
                meshLow.add(q(a.underside,c.underside,d.underside,d.underside,false,art(1,i,j),1,1));
            }else{
                meshTop.add(q(a.top,b.top,c.top,d.top,true,art(0,i,j),0,0));
                meshLow.add(q(a.underside,b.underside,c.underside,d.underside,false,art(1,i,j),1,1));
            }
            if(i==RINGS-1)sides.add(q(d.top,c.top,c.underside,d.underside,true,art(2,0,j),2,2));
        }
        return new State(List.copyOf(meshTop),List.copyOf(meshLow),List.copyOf(sides),List.copyOf(physical));
    }
}
