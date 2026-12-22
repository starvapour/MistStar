package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Broad faceted translucent wings and a short cluster of solid grains. +Y down, -Z forward. */
public final class PrismDancerGeometry {
    private PrismDancerGeometry(){}
    public static final int ATLAS=128,CYCLE=80, GRAINS=11;
    public static final float SCALE=.30f;
    public static final String BASE_TEXTURE="miststar:textures/entity/prism_dancer.png";
    public static final String OPTICS_TEXTURE="miststar:textures/entity/prism_dancer_optics.png";
    public record Vec(float x,float y,float z){
        public Vec plus(Vec q){return new Vec(x+q.x,y+q.y,z+q.z);}
        public Vec sub(Vec q){return new Vec(x-q.x,y-q.y,z-q.z);}
        public Vec mul(float f){return new Vec(x*f,y*f,z*f);}
        public float dot(Vec q){return x*q.x+y*q.y+z*q.z;}
        public Vec cross(Vec q){return new Vec(y*q.z-z*q.y,z*q.x-x*q.z,x*q.y-y*q.x);}
        public Vec unit(){float k=(float)Math.sqrt(dot(this));return k<1e-6f?new Vec(0,1,0):mul(1/k);}
        public float len(){return (float)Math.sqrt(dot(this));}
    }
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll){}
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d){}
    public record Section(String id,String parent,float x,float y,float z,List<Box> boxes){}
    public record Vertex(Vec p,float u,float v){}
    public record Face(Vertex a,Vertex b,Vertex c,Vertex d,Vec normal,int unit,int facet,boolean wing,boolean panel){}
    public record Grain(int i,Vec center,float radius,boolean visible){}
    private static final class Bld {
        final List<Section> nodes=new ArrayList<>();final List<Box> boxes=new ArrayList<>();final int[] crest=new int[ATLAS];
        void box(String m,float x,float y,float z,int w,int h,int d){
            int du=2*(w+d),dv=h+d,u=-1,v=ATLAS;
            for(int q=1;q+du<ATLAS;q++){
                int y0=1;for(int k=q;k<=q+du;k++)y0=Math.max(y0,crest[k]);
                if(y0<v){v=y0;u=q;}
            }
            if(u<0||v+dv>=ATLAS)throw new IllegalStateException("atlas full");
            for(int q=u;q<=u+du;q++)crest[q]=v+dv+1;
            boxes.add(new Box(m,u,v,x,y,z,w,h,d));
        }
        void done(String n,String p,float x,float y,float z){nodes.add(new Section(n,p,x,y,z,List.copyOf(boxes)));boxes.clear();}
    }
    private static List<Section> body(){
        var a=new Bld();
        a.box("mantle",-3.08f,-2.58f,-5.9f,6,5,10);
        a.box("back",-2.42f,-3.20f,-4.3f,5,2,8);
        a.box("belly",-2.52f,.76f,-4.2f,5,2,8);
        a.box("root_scale",-3.0f,-2.31f,-2.08f,6,2,5);
        a.done("body","",0,0,0);
        a.box("head",-2.04f,-1.63f,-2.68f,4,3,5);
        a.box("snout",-1.55f,-.74f,-3.65f,3,2,3);
        a.box("brow",-1.58f,-1.99f,-2.36f,3,1,3);
        a.box("eye",-2.24f,-1.10f,-2.44f,1,1,2);
        a.box("eye",1.44f,-1.10f,-2.44f,1,1,2);
        a.done("head","body",0,-.19f,-5.06f);
        a.box("tail",-1.94f,-1.85f,-1.72f,4,4,6);
        a.box("tail",-1.3f,-1.38f,3.66f,3,3,4);
        a.box("tail",-1.2f,-1.05f,6.91f,2,2,4);
        a.box("tip",-.89f,-.82f,10.04f,2,2,2);
        a.done("tail","body",0,.16f,3.1f);
        return List.copyOf(a.nodes);
    }
    public static final List<Section> SECTIONS=body();
    public static final Vec TAIL_END=new Vec(0,0,12.06f);
    public static final List<Vec> ROOTS=List.of(new Vec(-2.47f,-1.98f,-1.51f),new Vec(2.47f,-1.98f,-1.51f));
    private static final List<Vec> WING=List.of(
        new Vec(0,0,-1.55f),new Vec(3.35f,-.42f,-4.33f),new Vec(7.52f,-.74f,-6.03f),
        new Vec(12.00f,-1.12f,-6.58f),new Vec(16.7f,-.95f,-4.98f),new Vec(20.66f,-.41f,-1.31f),
        new Vec(18.35f,-.12f,1.14f),new Vec(15.42f,.19f,1.88f),new Vec(13.55f,.22f,4.42f),
        new Vec(9.30f,.36f,5.98f),new Vec(6.04f,.44f,7.12f),new Vec(2.79f,.11f,4.27f),
        new Vec(0,0,2.05f));
    private static final Vec HUB=new Vec(8.09f,-1.86f,.12f);
    private static final float[][] TINT={{1,.80f,.78f},{1,.94f,.77f},{.81f,1,.78f},{.77f,.94f,1},{.85f,.78f,1},{1,.80f,.92f}};
    private static float cap(float f){return Float.isFinite(f)?Math.min(1,Math.max(0,f)):0;}
    private static double time(float age){return Float.isFinite(age)?(age%CYCLE+CYCLE)%CYCLE*2*Math.PI/CYCLE:0;}
    public static Pose pose(Section s,float age,float turn){
        double t=time(age);float a=cap(turn),rx=0,ry=0;
        if(s.id.equals("head")){rx=a*.072f*(float)Math.sin(t+.67);ry=a*.043f*(float)Math.sin(t);}
        if(s.id.equals("tail")){rx=a*.11f*(float)Math.sin(t-1.1);ry=a*.28f*(float)Math.sin(t-.71);}
        return new Pose(s.x,s.y,s.z,rx,ry,0);
    }
    public static Pose wingPose(int i,float age,float turn){
        Vec r=ROOTS.get(i);int side=i==0?-1:1;float a=cap(turn);double t=time(age);
        return new Pose(r.x,r.y,r.z,a*.14f*(float)Math.cos(t+side*.2),
            side*(.09f+a*.14f*(float)Math.cos(t+side*.29)),
            side*(-.14f+a*(-.16f+.56f*(float)Math.sin(3*t+side*.28))));
    }
    public static Vec transform(Vec p,Pose a,boolean norm){
        double sx=Math.sin(a.pitch),cx=Math.cos(a.pitch),sy=Math.sin(a.yaw),cy=Math.cos(a.yaw),sz=Math.sin(a.roll),cz=Math.cos(a.roll);
        double x=p.x,y=p.y*cx-p.z*sx,z=p.y*sx+p.z*cx;
        double f=x*cy+z*sy,k=-x*sy+z*cy;
        return new Vec((float)(f*cz-y*sz)+(norm?0:a.x),(float)(f*sz+y*cz)+(norm?0:a.y),(float)k+(norm?0:a.z));
    }
    private static Vertex membranePoint(Vec q,int side,float lift) {
        float u=Math.min(.996f,Math.max(.004f,q.x/21.15f)),v=Math.min(.996f,Math.max(.004f,(q.z+7.0f)/14.7f));
        return new Vertex(new Vec(q.x*(side==0?-1:1),q.y+lift,q.z),
            ((side==0?3:41)+.5f+35*u)/ATLAS,(3.5f+35*v)/ATLAS);
    }
    private static Face face(Vertex a,Vertex b,Vertex c,Vertex d,int i,int j,boolean wing,boolean panel,boolean top,Vec out){
        Vec n=b.p.sub(a.p).cross(c.p.sub(a.p)).unit();
        if((wing&&panel&&(n.y<0)!=top)||(!panel&&n.dot(out)<0)){
            if(c.equals(d)){var x=b;b=c;c=x;d=x;}
            else{var x=b;b=d;d=x;}
            n=n.mul(-1);
        }
        return new Face(a,b,c,d,n,i,j,wing,panel);
    }
    private static List<Face> wingMesh(){
        List<Face> out=new ArrayList<>();float h=.046f;
        for(int i=0;i<2;i++)for(int k=0;k<WING.size();k++){
            var q=WING.get(k);var s=WING.get((k+1)%WING.size());
            var a=membranePoint(q,i,-h);var b=membranePoint(s,i,-h);
            var c=membranePoint(q,i,h);var d=membranePoint(s,i,h);
            var n=membranePoint(HUB,i,-h);var l=membranePoint(HUB,i,h);
            out.add(face(n,a,b,b,i,k,true,true,true,new Vec(0,-1,0)));
            out.add(face(l,c,d,d,i,k,true,true,false,new Vec(0,1,0)));
            out.add(face(a,c,d,b,i,k,true,false,false,a.p.plus(b.p).mul(.5f).sub(n.p)));
        }
        return List.copyOf(out);
    }
    public static final List<Face> WING_MESH=wingMesh();
    /** Discrete suspended solids behind the tail, not gas, a sound or a gameplay particle emitter. */
    public static List<Grain> grains(float age,float turn){
        double t=time(age);float a=cap(turn);var tail=pose(SECTIONS.getLast(),age,a);
        Vec anchor=transform(TAIL_END,tail,false);
        Vec back=transform(new Vec(0,0,1),tail,true);
        Vec across=transform(new Vec(1,0,0),tail,true);
        List<Grain> ls=new ArrayList<>();
        for(int i=0;i<GRAINS;i++){
            float r=.181f+(i%5)*.039f,d=.94f+.74f*i+.035f*(i%3);
            double wave=1.42+i*1.93+t*(i%2==0?1:-1);
            Vec o=anchor.plus(back.mul(d)).plus(across.mul((float)Math.sin(wave)*(.55f+.117f*i)*(.59f+.41f*a)))
                .plus(new Vec(0,(float)Math.cos(wave)*(.49f+.104f*i),0));
            ls.add(new Grain(i,o,r,true));
        }
        return List.copyOf(ls);
    }
    private static Vertex grainVertex(Vec p,float u,float v){return new Vertex(p,u/ATLAS,v/ATLAS);}
    public static List<Face> grainMesh(float age,float turn){
        List<Face> out=new ArrayList<>();
        for(var k:grains(age,turn)){
            Vec p=k.center;float r=k.radius;
            Vec g=new Vec(p.x+.25f*r,p.y-1.20f*r,p.z);
            Vec h=new Vec(p.x-.18f*r,p.y+.78f*r,p.z+.10f*r);
            Vec[] rim={p.plus(new Vec(r,0,0)),p.plus(new Vec(0,0,r*.94f)),p.plus(new Vec(-r*.81f,0,0)),p.plus(new Vec(0,0,-r*.92f))};
            for(int i=0;i<4;i++){
                var a=rim[i];var b=rim[(i+1)%4];
                for(int half=0;half<2;half++){
                    Vec c=half==0?g:h;
                    float u=3+8*(i+4*half),v=46;
                    out.add(face(grainVertex(a,u+.5f,v+.5f),grainVertex(b,u+7.5f,v+.5f),
                        grainVertex(c,u+7.5f,v+7.5f),grainVertex(c,u+7.5f,v+7.5f),k.i,2*i+half,false,false,false,a.plus(b).plus(c).mul(1f/3).sub(p)));
                }
            }
        }
        return List.copyOf(out);
    }
    /** View-dependent pigment modulation that can only attenuate ordinary lit colours. No refraction shader. */
    public static int color(Face f,Vec view,float strength){
        float p=cap(strength);
        if(p==0)return 0xffffff;
        Vec q=view.unit();
        int index=f.wing?f.facet:f.unit;
        double spin=Math.atan2(q.x,q.z);
        int b=Math.floorMod((int)Math.floor((index*.69+spin*1.28)+.7),TINT.length);
        float weight=p*(f.wing?.92f:1f)*(.82f+.18f*(float)Math.abs(q.y));
        float[] c=TINT[b];
        return Math.round((1-weight*(1-c[0]))*255)<<16|Math.round((1-weight*(1-c[1]))*255)<<8|Math.round((1-weight*(1-c[2]))*255);
    }
}
