package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import org.joml.Quaternionf;

public final class FloatingThornfruitGeometry {
    private FloatingThornfruitGeometry(){}
    public static final int ATLAS=128, MERIDIANS=14, LATITUDES=8, CYCLE=132, SPINES=15;
    public static final float SCALE=.50f;
    public static final String TEXTURE="miststar:textures/entity/floating_thornfruit.png";
    public record Vec(float x,float y,float z){
        public Vec plus(Vec q){return new Vec(x+q.x,y+q.y,z+q.z);}
        public Vec sub(Vec q){return new Vec(x-q.x,y-q.y,z-q.z);}
        public Vec mul(float k){return new Vec(x*k,y*k,z*k);}
        public float dot(Vec q){return x*q.x+y*q.y+z*q.z;}
        public Vec cross(Vec q){return new Vec(y*q.z-z*q.y,z*q.x-x*q.z,x*q.y-y*q.x);}
        public Vec unit(){return mul(1f/(float)Math.sqrt(dot(this)));}
    }
    public record Quad(Vec a,Vec b,Vec c,Vec d,int u,int v,int w,int h,int spike,int segment) {
        public Vec normal(){return b.sub(a).cross(d.equals(c)?c.sub(a):d.sub(a)).unit();}
    }
    public record Spine(Vec foot,Vec shaft,Vec bend,Vec tip,Vec direction,int index){}
    public record Pose(float y,float yaw,float pitch,float roll) {}
    private static final Vec CENTRE=new Vec(0,0,0);
    private static final float TAU=(float)(2*Math.PI);
    private static Vec radial(double t,double p){
        float h=(float)Math.cos(t);
        return new Vec(h*(float)Math.cos(p),(float)Math.sin(t),h*(float)Math.sin(p));
    }
    private static Vec skin(double theta,double phi){
        var u=radial(theta,phi);
        float wave=(float)(.30*Math.sin(3*phi+theta*3)+.26*Math.cos(4*phi-theta*2))*Math.abs(u.x+u.z)*.61f;
        return new Vec(u.x*(9.30f+wave)+.19f*u.y,u.y*(8.12f+wave)+.24f*u.x,
                       u.z*(8.87f+wave)-.31f*u.y);
    }
    private static Vec band(int j,int i){
        if(j==0)return new Vec(-.19f,-8.12f,.31f);
        if(j==LATITUDES)return new Vec(.19f,8.12f,-.31f);
        return skin((j/(float)LATITUDES-.5)*Math.PI,(i%MERIDIANS)*2*Math.PI/MERIDIANS);
    }
    private static Quad outward(Vec a,Vec b,Vec c,Vec d,int u,int v,int w,int h,int sp,int seg,Vec from){
        Vec mid=a.plus(b).plus(c).plus(d).mul(.25f);
        Vec n=b.sub(a).cross(c.sub(a));
        if(n.dot(mid.sub(from))<0){
            if(c.equals(d))return new Quad(a,c,b,b,u,v,w,h,sp,seg);
            return new Quad(a,d,c,b,u,v,w,h,sp,seg);
        }
        return new Quad(a,b,c,d,u,v,w,h,sp,seg);
    }
    private static List<Spine> spikes(){
        List<Spine> out=new ArrayList<>();
        double golden=2.399963229728653;
        for(int k=0;k<SPINES;k++){
            double y=(-.92+(1.86*(k+.21))/(SPINES-.4));
            double t=Math.asin(y),p=k*golden+.27*(k%4)+.33;
            Vec d=radial(t,p).unit(), left=d.cross(new Vec(0,1,0)).unit(), up=left.cross(d).unit();
            Vec s=skin(t,p).sub(d.mul(.84f));
            float length=7.12f+.54f*(k%4)+.42f*(k%3)+.68f*((k%5)==2?1:0);
            Vec sh=s.plus(d.mul(1.99f)).plus(up.mul(.19f*((k%3)-1)));
            Vec b=s.plus(d.mul(length*.66f)).plus(left.mul(.40f*(k%2==0?1:-1))).plus(up.mul(.25f));
            Vec tip=s.plus(d.mul(length)).plus(left.mul(.79f*(k%2==0?1:-1))).plus(up.mul(.32f+(k%3)*.17f));
            out.add(new Spine(s,sh,b,tip,d,k));
        }
        return List.copyOf(out);
    }
    public static final List<Spine> SPIKES=spikes();
    // 刺根固定在气囊上，各刺沿自身弯曲方向倾伏，膨起时依次回到直立姿态
    static Quaternionf fold(Spine spine,float elapsed) {
        var d=spine.direction();
        var axis=d.cross(spine.tip().sub(spine.foot())).unit();
        float start=(spine.index()%4)*.45f;
        float t=Math.clamp((elapsed-start)/(Thornfruit.BURST_TICKS-1-start),0f,1f);
        float angle=(.88f+.05f*(spine.index()%3))*(1-t*t*(3-2*t));
        return new Quaternionf().rotationAxis(angle,axis.x(),axis.y(),axis.z());
    }

    private static Vec rim(Vec p,Vec u,Vec v,float r,int k){
        double t=(k%5+.45)*2*Math.PI/5;
        return p.plus(u.mul((float)(r*Math.cos(t)))).plus(v.mul((float)(r*Math.sin(t))));
    }
    private static List<Quad> mesh(){
        List<Quad> out=new ArrayList<>();
        for(int j=0;j<LATITUDES;j++)for(int i=0;i<MERIDIANS;i++){
            Vec a=band(j,i),b=band(j,i+1),c=band(j+1,i+1),d=band(j+1,i);
            int u=2+i*5,v=2+j*5;
            if(j==0)out.add(outward(a,c,d,d,u,v,5,5,-1,j,CENTRE));
            else if(j==LATITUDES-1)out.add(outward(a,b,c,c,u,v,5,5,-1,j,CENTRE));
            else out.add(outward(a,b,c,d,u,v,5,5,-1,j,CENTRE));
        }
        for(var s:SPIKES){
            Vec d=s.direction,u=d.cross(new Vec(0,1,0)).unit(),v=d.cross(u).unit();
            for(int j=0;j<5;j++){
                int a=4+j*7,b=53+(s.index%3)*6;
                Vec low=rim(s.foot,u,v,1.02f,j),low2=rim(s.foot,u,v,1.02f,j+1),mid=rim(s.shaft,u,v,.88f,j),mid2=rim(s.shaft,u,v,.88f,j+1);
                Vec top=rim(s.bend,u,v,.47f,j),top2=rim(s.bend,u,v,.47f,j+1);
                out.add(outward(low,low2,mid2,mid,a,b,6,6,s.index,0,s.foot.plus(s.shaft).mul(.5f)));
                out.add(outward(mid,mid2,top2,top,a+38,b,6,6,s.index,1,s.shaft.plus(s.bend).mul(.5f)));
                out.add(outward(top,top2,s.tip,s.tip,a+76,b,6,6,s.index,2,s.bend.plus(s.tip).mul(.5f)));
            }
        }
        return List.copyOf(out);
    }
    public static final List<Quad> MESH=mesh();
    public static Pose pose(float age){
        float p=Float.isFinite(age)?(age%CYCLE+CYCLE)%CYCLE/CYCLE:0;
        double t=p*2*Math.PI;
        return new Pose((float)(Math.sin(2*t)*1.16+.27*Math.cos(t)),TAU*p,
            (float)(.23*Math.sin(t)+.105*Math.cos(2*t)),(float)(.15*Math.sin(2*t+.4)+.08*Math.cos(t)));
    }
}
