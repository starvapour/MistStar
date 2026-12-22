package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Three woven open ducts. +Y down and -Z forward in local model coordinates; no behavior or audio. */
public final class WindTubeKnotGeometry {
    private WindTubeKnotGeometry(){}
    public static final int ATLAS=128, SIDES=8, CYCLE=72;
    public static final float SCALE=.68f;
    public static final String TEXTURE="miststar:textures/entity/wind_tube_knot.png";
    public record Vec(float x,float y,float z){
        public Vec add(Vec p){return new Vec(x+p.x,y+p.y,z+p.z);}
        public Vec sub(Vec p){return new Vec(x-p.x,y-p.y,z-p.z);}
        public Vec mul(float f){return new Vec(x*f,y*f,z*f);}
        public Vec cross(Vec p){return new Vec(y*p.z-z*p.y,z*p.x-x*p.z,x*p.y-y*p.x);}
        public float dot(Vec p){return x*p.x+y*p.y+z*p.z;}
        public Vec unit(){float k=(float)Math.sqrt(dot(this));return k<1e-6f?new Vec(0,1,0):mul(1/k);}
        public float length(){return (float)Math.sqrt(dot(this));}
    }
    public record Station(Vec center,Vec tangent,Vec u,Vec v,float outer,float inner){}
    public record Duct(int index,Vec hinge,List<Station> stations){}
    public record Quad(Vec a,Vec b,Vec c,Vec d,int u,int v,int w,int h,int duct,int style){
        public Vec normal(){return b.sub(a).cross(d.sub(a)).unit();}
    }
    public record Pose(Vec pivot,float pitch,float yaw,float roll){}
    public record Coupler(Vec a,Vec b,int key){}
    private static Vec p(float x,float y,float z){return new Vec(x,y,z);}
    private static final Vec[][] PATHS={
      {p(5.15f,-7.65f,-7.4f),p(1.5f,-10.75f,-4.4f),p(-6.15f,-10.15f,-2.6f),p(-10.05f,-5.0f,-2.15f),p(-10.16f,3.97f,.8f),p(-5.10f,9.35f,3.89f),p(2.65f,10.11f,5.8f),p(7.43f,5.73f,6.25f),p(8.37f,1.87f,4.31f)},
      {p(10.08f,1.79f,-9.45f),p(10.77f,-3.78f,-4.69f),p(11.41f,-4.08f,2.18f),p(7.69f,-2.61f,7.84f),p(2.15f,-1.68f,10.29f),p(-3.91f,-.65f,10.18f),p(-8.5f,.94f,7.16f),p(-12.86f,1.94f,1.75f),p(-11.52f,.99f,-4.88f),p(-6.63f,3.15f,-8.64f),p(-3.25f,5.5f,-9.88f)},
      {p(-3.87f,-10.9f,4.04f),p(-2.84f,-11.65f,7.8f),p(-.39f,-7.89f,10.7f),p(3.8f,-3.14f,12.85f),p(4.66f,3.55f,10.95f),p(3.46f,6.65f,5.63f),p(1.7f,9.65f,-.08f),p(-1.17f,8.25f,-5.63f),p(-2.6f,2.53f,-7.08f),p(-5.62f,-.13f,-7.42f)}
    };
    private static Vec cat(Vec pa,Vec a,Vec b,Vec pb,float t){
        float u=t*t,v=t*u;
        return a.mul(2).add(b.sub(pa).mul(t)).add(pa.mul(2).sub(a.mul(5)).add(b.mul(4)).sub(pb).mul(u)).add(a.mul(3).sub(b.mul(3)).sub(pa).add(pb).mul(v)).mul(.5f);
    }
    private static List<Duct> ducts(){
        List<Duct> out=new ArrayList<>();
        for(int k=0;k<PATHS.length;k++){
            Vec[] path=PATHS[k];List<Vec> coarse=new ArrayList<>();
            for(int i=0;i<path.length-1;i++){
                coarse.add(path[i]);
                coarse.add(cat(path[Math.max(0,i-1)],path[i],path[i+1],path[Math.min(path.length-1,i+2)],.5f));
            }
            coarse.add(path[path.length-1]);
            Vec old=new Vec(0,1,0);
            List<Station> sections=new ArrayList<>();
            for(int j=0;j<coarse.size();j++){
                Vec t=coarse.get(Math.min(coarse.size()-1,j+1)).sub(coarse.get(Math.max(0,j-1))).unit();
                Vec u=old.sub(t.mul(old.dot(t))).unit(),v=t.cross(u).unit();
                old=u;
                float r=1.25f+k*.08f+.13f*(float)Math.sin(j*.48f+k);
                if(j<2||j>coarse.size()-3)r+=.21f;
                float lumen=r-(j==0||j==coarse.size()-1?.37f:.32f);
                sections.add(new Station(coarse.get(j),t,u,v,r,lumen));
            }
            int hinge=k==1?14:k==2?10:8;
            out.add(new Duct(k,coarse.get(hinge),List.copyOf(sections)));
        }
        return List.copyOf(out);
    }
    public static final List<Duct> DUCTS=ducts();
    public static Vec around(Station p,int i,float radius){
        double t=(i%SIDES)*2*Math.PI/SIDES+.19f;
        return p.center.add(p.u.mul((float)Math.cos(t)*radius)).add(p.v.mul((float)Math.sin(t)*radius));
    }
    private static Quad quad(Vec a,Vec b,Vec c,Vec d,int k,int style,int i,int j,Vec reference,boolean preserve){
        Vec norm=b.sub(a).cross(d.sub(a));
        Vec mid=a.add(b).add(c).add(d).mul(.25f);
        if(!preserve&&norm.dot(mid.sub(reference))<0||preserve&&norm.dot(reference)<0){
            Vec q=b;b=d;d=q;
        }
        int u=2+i*8,v=2+style*23+(j%2)*10;
        return new Quad(a,b,c,d,u,v,8,10,k,style);
    }
    private static Station section(Station f,Vec c,float ro,float ri){
        return new Station(c,f.tangent,f.u,f.v,ro,ri);
    }
    private static void collar(List<Quad> out,Duct d,int j){
        Station b=d.stations.get(j);
        Station s1=section(b,b.center.sub(b.tangent.mul(.68f)),b.outer+.23f,b.outer-.10f);
        Station s2=section(b,b.center.add(b.tangent.mul(.67f)),b.outer+.23f,b.outer-.10f);
        for(int i=0;i<SIDES;i++){
            out.add(quad(around(s1,i,s1.outer),around(s1,i+1,s1.outer),around(s2,i+1,s2.outer),around(s2,i,s2.outer),d.index,3,i,j,b.center,false));
            out.add(quad(around(s1,i,s1.outer),around(s1,i,s1.inner),around(s1,i+1,s1.inner),around(s1,i+1,s1.outer),d.index,3,i,j,s1.tangent.mul(-1),true));
            out.add(quad(around(s2,i,s2.outer),around(s2,i+1,s2.outer),around(s2,i+1,s2.inner),around(s2,i,s2.inner),d.index,3,i,j,s2.tangent,true));
        }
    }
    private static List<Quad> assemble(){
        List<Quad> out=new ArrayList<>();
        for(var d:DUCTS){
            var s=d.stations;
            for(int j=0;j<s.size()-1;j++){
                Station a=s.get(j),b=s.get(j+1);Vec middle=a.center.add(b.center).mul(.5f);
                for(int i=0;i<SIDES;i++){
                    Vec a0=around(a,i,a.outer),a1=around(a,i+1,a.outer),b0=around(b,i,b.outer),b1=around(b,i+1,b.outer);
                    Vec ai=around(a,i,a.inner),aj=around(a,i+1,a.inner),bi=around(b,i,b.inner),bj=around(b,i+1,b.inner);
                    out.add(quad(a0,a1,b1,b0,d.index,0,i,j,middle,false));
                    Vec back=ai.add(aj).add(bi).add(bj).mul(.5f).sub(middle);
                    out.add(quad(ai,bi,bj,aj,d.index,1,i,j,back,false));
                }
            }
            for(int j:new int[]{0,s.size()-1}){
                Station a=s.get(j);
                Vec n=a.tangent.mul(j==0?-1:1);
                for(int i=0;i<SIDES;i++)
                    out.add(quad(around(a,i,a.outer),around(a,i+1,a.outer),around(a,i+1,a.inner),around(a,i,a.inner),d.index,2,i,j,n,true));
            }
            int ci=d.index==1?14:d.index==2?10:8;
            collar(out,d,ci);collar(out,d,ci+3);
        }
        return List.copyOf(out);
    }
    public static final List<Quad> MESH=assemble();
    public static Vec transform(Vec q,Pose p,boolean direction){
        Vec a=direction?q:q.sub(p.pivot);
        double sx=Math.sin(p.pitch),cx=Math.cos(p.pitch),sy=Math.sin(p.yaw),cy=Math.cos(p.yaw),sz=Math.sin(p.roll),cz=Math.cos(p.roll);
        double x=a.x,j=a.y*cx-a.z*sx,z=a.y*sx+a.z*cx;
        double i=x*cy+z*sy,y=j,k=-x*sy+z*cy;
        Vec b=new Vec((float)(i*cz-y*sz),(float)(i*sz+y*cz),(float)k);
        return direction?b:b.add(p.pivot);
    }
    /** Small articulated joining nodes connect the ducts' outside walls, never their bores. */
    public static List<Coupler> joints(float age,float sway){
        int[][] between={{0,7,1,15},{0,13,2,10},{1,8,2,6}};
        List<Coupler> out=new ArrayList<>();
        for(int key=0;key<between.length;key++){
            int[] h=between[key];var a=DUCTS.get(h[0]).stations.get(h[1]);var b=DUCTS.get(h[2]).stations.get(h[3]);
            var pa=pose(h[0],age,sway);var pb=pose(h[2],age,sway);
            Vec x=transform(a.center,pa,false),y=transform(b.center,pb,false),d=y.sub(x).unit();
            Vec at=transform(a.tangent,pa,true),bt=transform(b.tangent,pb,true);
            Vec ra=d.sub(at.mul(d.dot(at))).unit(),rb=d.sub(bt.mul(d.dot(bt))).unit();
            out.add(new Coupler(x.add(ra.mul(a.outer-.13f)),y.sub(rb.mul(b.outer-.13f)),key));
        }
        return List.copyOf(out);
    }
    public static List<Quad> cuffs(float age,float sway){
        List<Quad> fs=new ArrayList<>();
        for(var j:joints(age,sway)){
            Vec t=j.b.sub(j.a).unit();
            Vec u=t.cross(Math.abs(t.y)>.95f?new Vec(0,0,1):new Vec(0,1,0)).unit(),v=t.cross(u).unit();
            Vec mid=j.a.add(j.b).mul(.5f);
            var a=new Station(j.a,t,u,v,.51f,0);
            var b=new Station(j.b,t,u,v,.55f,0);
            var c=new Station(mid,t,u,v,.69f,0);
            for(int q=0;q<SIDES;q++){
                fs.add(quad(around(a,q,a.outer),around(a,q+1,a.outer),around(c,q+1,c.outer),around(c,q,c.outer),-1,3,q,j.key,mid,false));
                fs.add(quad(around(c,q,c.outer),around(c,q+1,c.outer),around(b,q+1,b.outer),around(b,q,b.outer),-1,3,q,j.key,mid,false));
            }
        }
        return List.copyOf(fs);
    }
    /** Visual sway, not a partition, split, sound trigger or physical wind interaction. */
    public static Pose pose(int assembly,float age,float sway){
        var g=DUCTS.get(assembly);
        float t=Float.isFinite(age)?(age%CYCLE+CYCLE)%CYCLE/CYCLE:0;
        float k=Float.isFinite(sway)?Math.min(1,Math.max(0,sway)):0;
        double a=t*2*Math.PI;
        double x=assembly*.67;
        float f=assembly==0?.033f:.105f;
        return new Pose(g.hinge,
             k*f*(float)Math.sin(a+x),
             k*f*(float)Math.cos(a+2*x),
             k*f*.52f*(float)Math.sin(a+x+1.7));
    }
}
