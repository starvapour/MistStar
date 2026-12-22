package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Eyeless, limbless striped larva with a narrow everted leaf-like collar. No world state. +Y down, -Z anterior. */
public final class LacquerBorerGeometry {
    private LacquerBorerGeometry() {}
    public static final int ATLAS=128, BODY=22, SIDES=12, VALVES=6, LENGTH=4, WIDTH=4, CYCLE=48;
    public static final String TEXTURE="miststar:textures/entity/lacquer_borer.png";
    public static final float SCALE=.19f;
    private static final int MOUTH_ROW=4;
    public record Vec(float x,float y,float z){
        public Vec add(Vec p){return new Vec(x+p.x,y+p.y,z+p.z);}
        public Vec sub(Vec p){return new Vec(x-p.x,y-p.y,z-p.z);}
        public Vec mul(float a){return new Vec(x*a,y*a,z*a);}
        public float dot(Vec p){return x*p.x+y*p.y+z*p.z;}
        public Vec cross(Vec p){return new Vec(y*p.z-z*p.y,z*p.x-x*p.z,x*p.y-y*p.x);}
        public Vec unit(){float l=len();return l<1e-7f?new Vec(1,0,0):mul(1/l);}
        public float len(){return (float)Math.sqrt(dot(this));}
    }
    public record Quad(Vec a,Vec b,Vec c,Vec d,int u,int v,int w,int h,int limb,int kind){
        public Vec normal(){return b.sub(a).cross(c.sub(a)).unit();}
    }
    public record Ring(Vec center,Vec tangent,Vec low,Vec side,float radius){}
    public record Valve(int index,Vec anchor,Vec tip,float spread) {}
    public record State(List<Quad> mantle,List<Quad> appendages,List<Ring> spine,List<Valve> reading){}
    private static final double[] FAZ={.39,1.48,2.52,3.62,4.66,5.70};
    private static final float[] SHAPE={.83f,1.00f,.92f,.94f,.87f,.98f};
    private static float clamp(float x){return Float.isFinite(x)?Math.max(0,Math.min(1,x)):0;}
    private static float sin(double a){return (float)Math.sin(a);}
    private static float cos(double a){return (float)Math.cos(a);}
    private static float lerp(float a,float b,float x){return a+(b-a)*x;}
    private static Vec at(double t,float s){
        float length=21.5f+1.05f*sin(t-.22);
        float sway=sin(t-7.2*s)*.38f+sin(t*2-9.1*s)*.11f;
        float x=.68f*sin(s*Math.PI*.96)-.31f+(.42f+.72f*s)*sway-.22f*sin(s*5.91);
        float y=-2.50f+.43f*s*sin(s*4.4)+.21f*sin(t-6.2*s);
        return new Vec(x,y,(s-.5f)*length);
    }
    private static List<Ring> rings(double t){
        var r=new ArrayList<Ring>();
        Vec prev=new Vec(0,-1,0);
        for(int i=0;i<=BODY;i++){
            float q=i/(float)BODY;
            Vec c=at(t,q),beam=at(t,q+.005f).sub(at(t,q-.005f)).unit();
            Vec ridge=prev.sub(beam.mul(prev.dot(beam))).unit();
            Vec side=beam.cross(ridge).unit();
            float sh=(float)Math.pow(Math.max(0,sin(Math.PI*q)),.32);
            float front=.52f*(float)Math.exp(-Math.pow((q-.18)/.12,2));
            float ripple=.08f*cos(t-20*q)*sh;
            float r0=(2.32f-.66f*q)*sh+front+ripple;
            if(i==0||i==BODY)r0=0;
            r.add(new Ring(c,beam,ridge,side,r0));prev=ridge;
        }
        return List.copyOf(r);
    }
    private static Vec radial(Ring r,double a){return r.low.mul(cos(a)).add(r.side.mul(sin(a)));}
    private static Vec point(Ring p,int j){
        if(p.radius==0)return p.center;
        double a=(j%SIDES)*2*Math.PI/SIDES;
        return p.center.add(p.low.mul(cos(a)*p.radius*.92f)).add(p.side.mul(sin(a)*p.radius));
    }
    private static Quad face(Vec a,Vec b,Vec c,Vec d,Vec normal,int u,int v,int w,int h,int i,int k){
        if(b.sub(a).cross(c.sub(a)).dot(normal)<0){
            if(c.equals(d)){Vec temp=b;b=c;c=temp;d=temp;}
            else{Vec temp=b;b=d;d=temp;}
        }
        return new Quad(a,b,c,d,u,v,w,h,i,k);
    }
    private static List<Quad> body(List<Ring> slots){
        List<Quad> out=new ArrayList<>();
        for(int i=0;i<BODY;i++)for(int j=0;j<SIDES;j++){
            var l=slots.get(i);var r=slots.get(i+1);
            Vec a=point(l,j),b=point(l,j+1),c=point(r,j+1),d=point(r,j);
            Vec n=radial(l,(j+.5)*2*Math.PI/SIDES);
            int u=3+j*10,v=2+i*4;
            if(i==0)out.add(face(a,c,d,d,n,u,v,10,4,-1,0));
            else if(i+1==BODY)out.add(face(a,b,c,c,n,u,v,10,4,-1,0));
            else out.add(face(a,b,c,d,n,u,v,10,4,-1,0));
        }
        return List.copyOf(out);
    }

    private static Quad shellFace(Vec a,Vec b,Vec c,Vec d,boolean reverse,int u,int v,int w,int h,int id,int k){
        return reverse?new Quad(a,d,c,b,u,v,w,h,id,k):new Quad(a,b,c,d,u,v,w,h,id,k);
    }
    private static void valve(int i,Ring shoulder,double t,float openness,List<Quad> ms,List<Valve> reading){
        double az=FAZ[i]+.036*sin(t-FAZ[i]);
        Vec r=radial(shoulder,az),w=shoulder.tangent.cross(r).unit();
        // Hinges are just beneath the front mantle surface. The thin visible lips turn outward.
        Vec anchor=shoulder.center.add(r.mul(shoulder.radius*.79f)).add(shoulder.tangent.mul(.15f));
        float ripple=(.057f+.085f*openness)*(.5f+.5f*sin(t*2-.91*i));
        float angleRad=lerp(.21f,1.51f,openness)+ripple;
        float reach=1.73f*SHAPE[i];
        Vec[][][] patch=new Vec[2][LENGTH+1][WIDTH+1];
        for(int d=0;d<=LENGTH;d++){
            float s=d/(float)LENGTH;
            float hinge=angleRad+.22f*(.53f+.44f*openness)*s*sin(t+i*.9);
            float arc=(float)(sin(s*Math.PI*.79)*.24);
            Vec line=anchor.add(r.mul(reach*(sin(hinge)*s+arc))).add(shoulder.tangent.mul(reach*cos(hinge)*s));
            float width=(.36f+.47f*sin(Math.PI*s*.90))*(1-.65f*s*s)*SHAPE[i];
            for(int m=0;m<=WIDTH;m++){
                float p=(m/(float)WIDTH)*2-1;
                // Thin closed curved blade; across-width curvature creates two readable lit edges.
                float curve=.19f*(1-p*p)*sin(Math.PI*s*.91)-.18f*p*p*s;
                Vec edge=line.add(w.mul(width*p+.16f*s*s)).add(r.mul(curve))
                    .add(shoulder.tangent.mul(s*.35f*p*p));
                float shell=(.070f+.056f*sin(Math.PI*s))*(1-.43f*s);
                Vec thick=r.mul(cos(hinge)).sub(shoulder.tangent.mul(sin(hinge))).unit().mul(shell);
                patch[0][d][m]=edge.add(thick);
                patch[1][d][m]=edge.sub(thick);
            }
        }
        for(int d=0;d<LENGTH;d++)for(int m=0;m<WIDTH;m++)
            for(int n=0;n<2;n++){
                var f=patch[n];
                int u=3+m*12+n*49,v=94+d*5;
                ms.add(shellFace(f[d][m],f[d+1][m],f[d+1][m+1],f[d][m+1],n==0,u,v,12,5,i,n+1));
            }
        for(int j=0;j<LENGTH;j++)for(int side=0;side<2;side++){
            int k=side*WIDTH;
            ms.add(shellFace(patch[0][j][k],patch[0][j+1][k],patch[1][j+1][k],patch[1][j][k],side==1,109,94+j*4,10,4,i,3));
        }
        for(int m=0;m<WIDTH;m++)for(int end=0;end<2;end++){
            int d=end*LENGTH;
            ms.add(shellFace(patch[0][d][m],patch[0][d][m+1],patch[1][d][m+1],patch[1][d][m],end==0,109+m*4,114+end*4,4,4,i,4));
        }
        Vec tip=patch[0][LENGTH][2].add(patch[1][LENGTH][2]).mul(.5f);
        reading.add(new Valve(i,anchor,tip,tip.sub(shoulder.center).dot(r)));
    }
    public static State sample(float age,float expressive){
        double q=Float.isFinite(age)?age/(double)CYCLE:0;
        double t=2*Math.PI*(q-Math.floor(q));
        var slots=rings(t);
        var lips=new ArrayList<Quad>();var markers=new ArrayList<Valve>();
        for(int i=0;i<VALVES;i++)valve(i,slots.get(MOUTH_ROW),t,clamp(expressive),lips,markers);
        return new State(body(slots),List.copyOf(lips),slots,List.copyOf(markers));
    }
}
