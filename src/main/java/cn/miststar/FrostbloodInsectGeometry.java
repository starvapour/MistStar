package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** One inferred small deep-blue individual. No item container, gameplay, or environmental effects. +Y down, -Z forward. */
public final class FrostbloodInsectGeometry {
    private FrostbloodInsectGeometry(){}
    public static final int ATLAS=128,CYCLE=36;
    public static final float SCALE=.24f;
    public static final String TEXTURE="miststar:textures/entity/frostblood_insect.png";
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
    public record Leg(Vec base,Vec knee,Vec ankle,Vec tip){}
    public record Antenna(Vec base,Vec joint,Vec tip){}
    public record State(List<Unit> parts,List<Leg> legs,List<Antenna> feelers) {
        public List<Quad> faces(){return parts.stream().flatMap(p->p.mesh.stream()).toList();}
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
    private static Unit loft(int id,String name,Vec from,Vec to,Vec up,float wide,float tall,float early,float late,float arch,
                             int rows,int sides,int art,float extra) {
        Vec axis=to.sub(from).unit(),v=up.sub(axis.mul(up.dot(axis))).unit(),w=axis.cross(v).unit();
        Vec[][] a=new Vec[rows+1][sides];
        for(int r=0;r<=rows;r++){
            float f=r/(float)rows;
            Vec b=l(from,to,f).add(v.mul(arch*s(f*Math.PI)));
            float factor=(float)Math.pow(Math.max(0,s(f*Math.PI)),l(early,late,f));
            for(int j=0;j<sides;j++){
                if(r==0||r==rows){a[r][j]=(r==0?from:to);continue;}
                double turn=j*2*Math.PI/sides;
                float sp=1+extra*(.47f*c(turn*3+f*2)+.32f*s(turn*2-f*3))*s(Math.PI*f);
                if(art==0){
                    float top=Math.max(0,c(turn)),pulse=0;
                    for(float seam:new float[]{.50f,.614f,.724f,.826f})
                        pulse+=(float)Math.exp(-Math.pow((f-seam)/.026,2));
                    sp-=pulse*(.058f+.070f*top);
                    sp+=.045f*top*s(f*1.43*Math.PI);
                }
                a[r][j]=b.add(v.mul(tall*factor*c(turn)*sp)).add(w.mul(wide*factor*s(turn)*sp));
            }
        }
        List<Quad> out=new ArrayList<>();
        for(int r=0;r<rows;r++)for(int j=0;j<sides;j++){
            int k=(j+1)%sides;
            var u=a[r][j];var e=a[r][k];var b=a[r+1][k];var d=a[r+1][j];
            var tile=tile(art);
            // Shared materials are deliberate; each patch maps a full ring longitudinally.
            int band=(j*7)/sides, line=(r*4)/rows;
            Patch uv=new Patch(tile.u+band*2,tile.v+line*4,2,4);
            // Tangential angular edge crossed with longitudinal axis yields the outward normal.
            if(r==0)out.add(q(u,b,d,d,false,uv,id,art));
            else if(r+1==rows)out.add(q(u,e,b,b,false,uv,id,art));
            else out.add(q(u,e,b,d,false,uv,id,art));
        }
        return new Unit(id,name,from,List.copyOf(out));
    }
    public static State sample(float age,float attentive) {
        double time=Float.isFinite(age)?age/(double)CYCLE:0;
        double phase=2*Math.PI*(time-Math.floor(time));
        float f=cl(attentive);
        List<Unit> mesh=new ArrayList<>();
        List<Leg> legs=new ArrayList<>();
        List<Antenna> feelers=new ArrayList<>();
        // A tapered oval mantle with softly nested transverse divisions; no crystal, talon, or bulb.
        mesh.add(loft(0,"lower hull",p(0,-2.58f,-6.56f),p(0,-2.39f,7.73f),UP,
            2.65f,1.84f,.53f,.50f,.34f+.17f*f*s(phase),25,14,0,.14f));
        mesh.add(loft(1,"front shield",p(0,-3.10f,-6.46f),p(0,-2.66f,1.03f),UP,
            2.44f,1.44f,.37f,.45f,.27f,10,12,1,.08f));
        mesh.add(loft(7,"head",p(0,-2.74f,-8.82f),p(0,-2.64f,-4.71f),UP,1.69f,1.15f,.37f,.54f,.05f,8,12,4,.08f));
        for(int side:new int[]{-1,1}){
            int first=side<0?15:40;
            Vec eye0=p(1.35f*side,-3.06f,-7.16f),eye1=p(1.75f*side,-3.01f,-7.49f);
            mesh.add(loft(first,"inset eye",eye0,eye1,UP,.30f,.30f,.38f,.45f,0,5,8,5,0));
            var root=p(side*.80f,-2.64f,-7.86f);
            var joint=p(side*1.26f,-2.64f-.31f*f*s(phase-side*.6),-9.43f);
            var tip=p(side*(2.15f+.36f*f*s(phase*2.0+side*.75)),-2.47f-f*.53f*s(phase+side*.6),-10.09f-.29f*f*c(phase*2+1.1));
            mesh.add(loft(first+1,"proximal feeler",root,joint.add(joint.sub(root).unit().mul(.24f)),UP,.20f,.18f,.24f,.39f,.09f,5,8,6,0));
            mesh.add(loft(first+2,"distal feeler",joint.sub(tip.sub(joint).unit().mul(.20f)),tip,UP,.16f,.14f,.26f,.49f,.09f,5,8,6,0));
            feelers.add(new Antenna(root,joint,tip));
            for(int j=0;j<3;j++){
                float z=-3.24f+j*2.58f;
                float drift=f*.14f*s(phase+j*.91+side*.58);
                Vec base=p(side*(1.62f+j*.06f),-2.18f,z);
                Vec knee=p(side*(2.93f+.12f*j+drift),-1.89f-.19f*(j==1?1:0),z+(.35f*j-.18f)+drift);
                Vec ankle=p(side*(3.71f-.17f*(j==1?1:0)), -.58f,z+(j-1)*.58f);
                Vec foot=p(side*(3.87f+.02f*j),-.025f,z+(j-1)*.84f-.28f);
                Vec tx=ankle.sub(knee).unit(),fx=knee.sub(base).unit(),ax=foot.sub(ankle).unit();
                mesh.add(loft(first+3+j*3,"femur",base,knee.add(fx.mul(.32f)),UP,.32f,.26f,.23f,.36f,.055f,5,8,7,0));
                mesh.add(loft(first+4+j*3,"tibia",knee.sub(tx.mul(.32f)),ankle.add(tx.mul(.17f)),UP,.22f,.18f,.25f,.51f,.049f,5,8,8,0));
                mesh.add(loft(first+5+j*3,"tarsus",ankle.sub(ax.mul(.22f)),foot,p(0,-1,.1f),.13f,.12f,.28f,.51f,.03f,5,8,9,0));
                legs.add(new Leg(base,knee,ankle,foot));
            }
        }
        return new State(List.copyOf(mesh),List.copyOf(legs),List.copyOf(feelers));
    }
}
