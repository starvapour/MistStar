package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Pixel coordinates. Y points down, ground at zero, forward is -Z. */
public final class VineAnemoneGeometry {
    private VineAnemoneGeometry() {}
    public static final int ATLAS=64, LIMBS=8, CYCLE=32;
    public static final float SCALE=1;
    public static final String TEXTURE="miststar:textures/entity/vine_anemone.png";
    public record Vec(float x,float y,float z) {
        public Vec add(Vec p){return new Vec(x+p.x,y+p.y,z+p.z);}
        public Vec sub(Vec p){return new Vec(x-p.x,y-p.y,z-p.z);}
        public Vec mul(float s){return new Vec(x*s,y*s,z*s);}
        public Vec cross(Vec p){return new Vec(y*p.z-z*p.y,z*p.x-x*p.z,x*p.y-y*p.x);}
        public float len(){return (float)Math.sqrt(x*x+y*y+z*z);}
        public Vec unit(){float n=len();return n<1e-7f?new Vec(0,1,0):mul(1/n);}
    }
    public record Quad(Vec a,Vec b,Vec c,Vec d,int u,int v,int w,int h,int limb,int kind){
        public Vec normal(){return b.sub(a).cross(c.sub(a)).unit();}
    }
    public record Arm(int index,Vec root,Vec foot,boolean stance) {}
    public record State(Vec center,List<Quad> mantle,List<Quad> appendages,List<Arm> arms){}
    private static final Vec X=new Vec(1,0,0),Y=new Vec(0,1,0),Z=new Vec(0,0,1);
    private static final double[] ANG={.13,.83,1.62,2.39,3.21,3.91,4.69,5.51};
    private static final float[] REACH={6.6f,6.9f,6.4f,6.55f,7.05f,6.6f,6.4f,6.8f};
    private static final double[] OFFSET={.00,.49,.27,.72,.09,.60,.38,.87};
    private static void plane(List<Quad> faces,Vec p,Vec a,Vec b,int u,int v,int i) {
        faces.add(new Quad(p,p.add(a),p.add(a).add(b),p.add(b),u,v,
                Math.max(1,Math.round(a.len()+.0001f)),Math.max(1,Math.round(b.len()+.0001f)),i,0));
    }
    private static void block(List<Quad> faces,Vec center,Vec x,Vec y,Vec z,int u,int v,int i) {
        var q=center.sub(x.add(y).add(z).mul(.5f));
        plane(faces,q.add(z),x,y,u,v,i);
        plane(faces,q,y,x,u+10,v,i);
        plane(faces,q,z,y,u+20,v,i);
        plane(faces,q.add(x),y,z,u+30,v,i);
        plane(faces,q,x,z,u+40,v,i);
        plane(faces,q.add(y),z,x,u+50,v,i);
    }
    private static void box(List<Quad> faces,Vec p,float x,float y,float z,int row) {
        block(faces,p,X.mul(x),Y.mul(y),Z.mul(z),0,row,-1);
    }
    private static void segment(List<Quad> faces,Vec from,Vec to,float width,int i,int row) {
        Vec along=to.sub(from).unit();
        Vec across=along.cross(Y).unit();
        Vec depth=across.cross(along);
        block(faces,to.add(from).mul(.5f),across.mul(width),to.sub(from).add(along.mul(.25f)),depth.mul(width),0,row,i);
    }
    public static State sample(float age,float lift){
        float f=Math.clamp(lift,0f,1f);
        double t=age/CYCLE,p=t*Math.PI*2;
        float height=3.05f+4.2f*f+.22f*f*(float)Math.sin(p*2+.34);
        Vec center=new Vec(.20f*f*(float)Math.sin(p),-height,.15f*f*(float)Math.cos(2*p));
        List<Quad> skin=new ArrayList<>(), limbs=new ArrayList<>();
        List<Arm> arms=new ArrayList<>();
        box(skin,center,9,3,7,0);
        for (int sign:new int[]{-1,1})
            box(skin,center.add(Z.mul(4*sign)),6,2.8f,1,10);
        box(skin,center.add(Y.mul(-2)),7,1,6,10);
        box(skin,center.add(Y.mul(-3)),5,1,4,20);
        box(skin,center.add(Y.mul(1.76f)),4,.52f,4,48);
        for (int i=0;i<8;i++) {
            Vec d=new Vec((float)Math.cos(ANG[i]),0,(float)Math.sin(ANG[i]));
            Vec tangent=new Vec(-d.z,0,d.x);
            float lip=1.38f+.12f*(float)Math.sin(2*p)*(1-f);
            box(skin,center.add(d.mul(lip)).add(Y.mul(2.39f)),.77f,1,.77f,56);
            double phase=t+OFFSET[i];
            phase-=Math.floor(phase);
            float stride,up=0;
            if (phase>=.4) stride=(float)(-1.7225+3.445*(phase-.4)/.6);
            else {
                double a=phase/.4;
                stride=(float)(1.7225-3.445*a*a*(3-2*a)+2.29*a*(1-a)*(1-2*a));
                up=f*1.5f*(float)Math.pow(Math.sin(a*Math.PI),2);
            }
            float curl=(i%2==0?1:-1)*(1.1f-.65f*f);
            Vec foot=d.mul(REACH[i]+.45f*(1-f)).add(tangent.mul(curl)).add(new Vec(0,-up,stride*f));
            Vec root=center.add(d.mul(3.3f)).add(Y.mul(.7f));
            Vec knee=d.mul(5.7f+.18f*(i%3)).add(tangent.mul(-.34f*curl))
                    .add(new Vec(0,-1.58f-3.95f*f-.32f*up,stride*.32f*f));
            Vec ankle=foot.sub(Y.mul(.84f));
            segment(limbs,root,knee,2,i,28+(i%2)*6);
            segment(limbs,knee,ankle,1.5f,i,40);
            block(limbs,foot.sub(Y.mul(.5f)),X.mul(1.5f),Y,Z.mul(1.5f),0,46,i);
            arms.add(new Arm(i,root,foot,up<.0001f));
        }
        return new State(center,List.copyOf(skin),List.copyOf(limbs),List.copyOf(arms));
    }
}
