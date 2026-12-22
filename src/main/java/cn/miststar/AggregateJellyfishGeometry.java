package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Many linked small bells and wide common translucent tissue. No movement or world effects. +Y down, -Z forward. */
public final class AggregateJellyfishGeometry {
    private AggregateJellyfishGeometry(){}
    public static final int ATLAS=64,CYCLE=64;
    public static final float SCALE=1f;
    public static final String TEXTURE="miststar:textures/entity/aggregate_jellyfish.png";
    public record Vec(float x,float y,float z){
        public Vec add(Vec p){return new Vec(x+p.x,y+p.y,z+p.z);}
        public Vec sub(Vec p){return new Vec(x-p.x,y-p.y,z-p.z);}
        public Vec mul(float r){return new Vec(x*r,y*r,z*r);}
        public float dot(Vec p){return x*p.x+y*p.y+z*p.z;}
        public Vec cross(Vec p){return new Vec(y*p.z-z*p.y,z*p.x-x*p.z,x*p.y-y*p.x);}
        public float len(){return (float)Math.sqrt(dot(this));}
        public Vec unit(){float l=len();return l<1e-7f?new Vec(0,1,0):mul(1/l);}
    }
    record Quad(Vec a,Vec b,Vec c,Vec d,int u,int v,int w,int h){
        Vec normal(){return b.sub(a).cross(c.sub(a)).unit();}
        float depth(Vec dir){return a.dot(dir)+c.dot(dir);}
    }
    private static final Vec X=new Vec(1,0,0),Y=new Vec(0,1,0),Z=new Vec(0,0,1);
    private static final int[][] BELLS={
        {-18,-4,-11},{-6,-7,-12},{6,-7,-12},{18,-4,-11},
        {-13,-7,0},{0,-10,0},{13,-7,0},
        {-18,-4,11},{-6,-7,12},{6,-7,12},{18,-4,11}
    };
    private static final int[] LENGTH={19,25,23,17};
    private static float wave(double t){return (float)Math.sin(t);}

    // One 16×16 tile per material. Side strip at the top, end grain below it.
    private final List<Quad> faces=new ArrayList<>(400);
    private void panel(Vec center,Vec a,Vec b,int tile,boolean cap){
        int u=tile%4*16,v=tile/4*16;
        faces.add(new Quad(center.sub(a).sub(b),center.add(a).sub(b),
                center.add(a).add(b),center.sub(a).add(b),u,cap?v+6:v,10,cap?10:6));
    }
    private void cuboid(Vec center,Vec x,Vec y,Vec z,int tile,boolean bottom){
        panel(center.sub(z),x.mul(-1),y,tile,false);
        panel(center.add(z),x,y,tile,false);
        panel(center.add(x),z.mul(-1),y,tile,false);
        panel(center.sub(x),z,y,tile,false);
        panel(center.sub(y),x,z,tile,true);
        if(bottom) panel(center.add(y),x,z.mul(-1),tile,true);
    }
    private void box(Vec center,float w,float h,float d,int tile,boolean bottom){
        cuboid(center,X.mul(w*.5f),Y.mul(h*.5f),Z.mul(d*.5f),tile,bottom);
    }
    private void joint(Vec start,Vec end,float w,float d,int tile){
        Vec axis=end.sub(start),side=axis.cross(Z).unit();
        cuboid(start.add(end).mul(.5f),side.mul(w*.5f),axis.mul(.5f),
                side.cross(axis).unit().mul(d*.5f),tile,true);
    }

    static List<Quad> sample(float age,float pulse){
        var model=new AggregateJellyfishGeometry();
        model.build(age*2*Math.PI/CYCLE,pulse);
        return model.faces;
    }
    // Ch. 50. The tiny swimming polyps are distinct from the networked bells.
    private void swimmers(Vec bell,int i,double phase,float grip) {
        if(i%2!=0)return;
        float t=(float)(phase+i*1.61);
        float swing=wave(t*2+i);
        Vec base=bell.add(new Vec(1.10f*wave(t),-1.18f+.31f*swing,1.12f*wave(t+1.45)));
        Vec mouth=base.add(new Vec(.30f*swing,-1.40f,.23f*wave(t-.9)));
        joint(base,mouth,.65f,.72f,11);
        box(mouth,.87f,.52f,.84f,12,true);
        for(int j=0;j<4;j++) {
            double a=j*Math.PI*.5+t;
            float r=(.56f+.10f*wave(t+j))*(1-.27f*grip);
            Vec tip=mouth.add(new Vec(r*wave(a),-.68f-.18f*wave(t-j),r*wave(a+Math.PI*.5)));
            joint(mouth,tip,.20f,.23f,12);
        }
    }

    // The terminal isolates one real bell at its local origin.
    static List<Quad> detail(float age) {
        var model=new AggregateJellyfishGeometry();
        double phase=age*2*Math.PI/CYCLE;
        model.chamber(new Vec(0,0,0),12*(1-.055f*(wave(phase)+1)*.5f),2,phase,0);
        return model.faces;
    }
    private void chamber(Vec bell,float width,int i,double phase,float grip) {
        box(bell.add(Y.mul(-3.5f)),width-6,2,width-6,0,false);
        box(bell.add(Y.mul(-1)),width-2,3,width-2,1,false);
        box(bell.add(Y.mul(1.5f)),width,2,width,i%3==0?3:2,true);
        box(bell.add(Y.mul(2.75f)),4,1.75f,4,4,true);
        swimmers(bell,i,phase,grip);
    }

    private void build(double phase,float pulse){
        float beat=(wave(phase)+1)*.5f;
        float grip=Math.clamp((pulse-.55f)/.45f,0,1);
        float scale=1-.055f*beat-.07f*grip;
        float ventral=3+beat;
        // Branches meet at the ventral mouth. All bells are parts of one animal.
        for(int i=0;i<BELLS.length;i++){
            int[] pos=BELLS[i];
            float swell=.5f+.5f*wave(phase-.09f*pos[0]+.05f*pos[2]);
            float width=(i==5?14:12)*scale;
            Vec bell=new Vec(pos[0]*scale,pos[1]+swell,pos[2]*scale);
            chamber(bell,width,i,phase,grip);
            float anchor=Math.round(pos[0]/6f)*5*scale;
            joint(bell.add(Y.mul(3)),new Vec(anchor,ventral,0),2,2,5);
        }
        box(new Vec(0,ventral,0),32*scale,2,3,5,true);
        box(new Vec(0,ventral+1,0),9,3,8,4,true);
        box(new Vec(0,ventral+3,0),6,1,5,6,true);
        // Hinged wide ribbons follow the pulse with increasing delay toward the tips.
        for(int i=0;i<4;i++){
            float sign=i<2?-1:1;
            float x=(i*10-15)*scale;
            Vec root=new Vec(x,ventral,0);
            float length=LENGTH[i]*(1-.22f*grip);
            for(int k=1;k<=4;k++){
                float t=k*.25f;
                double delay=phase-k*.9+i*.85;
                Vec next=new Vec(x+t*(sign*(3-6*grip)+2*wave(delay)),
                        ventral+length*t, t*(4*wave(delay+.7)+(i%2==0?3:-3)));
                joint(root,next,k==1?4:k==4?3:6,1.5f,6+k);
                root=next;
            }
        }
    }
}
