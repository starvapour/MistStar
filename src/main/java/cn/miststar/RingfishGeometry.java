package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Long fish with two attached annular organs; visual geometry only. +Y down, -Z forward. */
public final class RingfishGeometry {
    private RingfishGeometry(){}
    public static final int ATLAS=256, CYCLE=48, MAJOR=16, TUBE=6;
    public static final float SCALE=1.16f;
    public static final String BASE_TEXTURE="miststar:textures/entity/ringfish.png";
    public static final String GLOW_TEXTURE="miststar:textures/entity/ringfish_emissive.png";
    public record Box(String material,int u,int v,float x,float y,float z,int w,int h,int d) {}
    public record Section(String id,String parent,float x,float y,float z,int side,List<Box> boxes) {}
    public record Pose(float x,float y,float z,float pitch,float yaw,float roll,boolean visible) {}
    public record Vec(float x,float y,float z){
        public Vec plus(Vec q){return new Vec(x+q.x,y+q.y,z+q.z);}
        public Vec sub(Vec q){return new Vec(x-q.x,y-q.y,z-q.z);}
        public Vec cross(Vec q){return new Vec(y*q.z-z*q.y,z*q.x-x*q.z,x*q.y-y*q.x);}
        public float dot(Vec q){return x*q.x+y*q.y+z*q.z;}
        public Vec unit(){float l=(float)Math.sqrt(dot(this));return new Vec(x/l,y/l,z/l);}
    }
    public record RingDef(int index,float z,float rx,float ry,float tube,int u,int v) {}
    public record Quad(int index,int arc,int strip,int u,int v,Vec a,Vec b,Vec c,Vec d){
        public Vec normal(){return b.sub(a).cross(d.sub(a)).unit();}
    }
    public static final List<RingDef> RINGS=List.of(new RingDef(0,-8.1f,10.85f,10.52f,2.04f,4,215),
                                                 new RingDef(1,9.5f,10.7f,10.31f,1.98f,80,215));
    private static final class Builder{
        final List<Section> nodes=new ArrayList<>();
        final List<Box> boxes=new ArrayList<>();
        final int[] heights=new int[ATLAS];
        void box(String m,float x,float y,float z,int w,int h,int d){
            int u=-1,v=212,du=2*(w+d),dv=h+d;
            for(int a=1;a+du<ATLAS;a++){
                int b=1;for(int j=a;j<=a+du;j++)b=Math.max(b,heights[j]);
                if(b<v){u=a;v=b;}
            }
            if(u<0||v+dv>=211)throw new IllegalStateException("Body atlas full");
            for(int a=u;a<=u+du;a++)heights[a]=v+dv+1;
            boxes.add(new Box(m,u,v,x,y,z,w,h,d));
        }
        void side(int s,String m,float x,float y,float z,int w,int h,int d){box(m,s>0?x:-x-w,y,z,w,h,d);}
        void part(String n,String p,float x,float y,float z,int side){
            nodes.add(new Section(n,p,x,y,z,side,List.copyOf(boxes)));boxes.clear();
        }
    }
    private static List<Section> build(){
        var a=new Builder();
        a.box("side",-9.35f,-7.05f,-21.8f,19,14,43);
        a.box("back",-8.2f,-9.4f,-19.8f,16,5,39);
        a.box("belly",-8.1f,5.2f,-19.65f,16,5,38);
        a.box("belly",-6.7f,8.8f,-14.4f,13,2,27);
        a.box("back",-6.8f,-10.32f,-16.55f,13,2,29);
        a.box("dorsal",-1.05f,-14.2f,-4.9f,2,6,18);
        a.box("dorsal",-1.05f,-17.17f,.5f,2,4,12);
        a.box("dorsal",-1.05f,-18.5f,6.5f,2,2,5);
        a.part("trunk","",0,0,0,0);
        a.box("head",-8.9f,-6.65f,-13.8f,18,13,18);
        a.box("head",-7.8f,-7.5f,-9.5f,15,3,15);
        a.box("snout",-7.7f,-5.25f,-19.75f,15,9,7);
        a.box("snout",-6.1f,-3.82f,-23.8f,12,7,6);
        a.box("jaw",-6.7f,3.1f,-23.1f,13,3,11);
        a.box("jaw",-7.4f,4.15f,-15.9f,15,3,16);
        for(int s:new int[]{-1,1}){
            a.side(s,"gill",8.78f,-4.02f,-4.75f,1,8,5);
            a.side(s,"eye_rim",7.82f,-4.25f,-12.2f,1,5,5);
            a.side(s,"eye",8.15f,-3.65f,-11.63f,1,4,4);
        }
        a.part("head","trunk",0,.21f,-21.2f,0);
        a.box("tail_body",-8.05f,-7.35f,-2.9f,16,14,15);
        a.box("tail_side",-6.75f,-6.4f,8.45f,13,12,12);
        a.box("tail_belly",-5.3f,4.3f,1.7f,10,3,15);
        a.box("tail_back",-5.85f,-8.29f,-1.6f,11,3,16);
        a.box("anal",-1.1f,5.85f,4.6f,2,5,12);
        a.box("anal",-1.1f,9.1f,7.3f,2,4,7);
        a.part("peduncle","trunk",0,0,19.7f,0);
        a.box("tail_side",-4.85f,-5.3f,-2.7f,9,10,12);
        a.box("tail_body",-2.9f,-3.45f,6.6f,5,7,9);
        a.part("tail","peduncle",0,-.65f,17.65f,0);
        a.box("finbase",-2.52f,-4.3f,-1.4f,5,8,8);
        a.box("fin_top",-1.1f,-11.3f,.35f,2,11,9);
        a.box("fin_top",-1.1f,-16.15f,4.05f,2,7,8);
        a.box("fin_top",-1.1f,-19.35f,7.9f,2,5,5);
        a.box("fin_btm",-1.1f,1.65f,1.15f,2,10,8);
        a.box("fin_btm",-1.1f,9.5f,4.35f,2,7,7);
        a.box("fin_btm",-1.1f,15.25f,8.25f,2,3,4);
        a.part("caudal","tail",0,0,13.6f,0);
        for(int s:new int[]{-1,1}){
            var k=s<0?"_n":"_p";
            a.side(s,"pectoral",-.7f,-1.55f,-4.45f,6,3,10);
            a.side(s,"pectoral",4.65f,-.88f,-1.4f,7,2,8);
            a.side(s,"pectoral_edge",10.5f,-.52f,.7f,5,1,5);
            a.side(s,"pectoral_edge",14.3f,-.36f,3.1f,3,1,2);
            a.part("pectoral"+k,"trunk",s*7.8f,3.7f,-15.05f,s);
            a.side(s,"pelvic",-.5f,-.77f,-1.55f,6,2,8);
            a.side(s,"pelvic",4.6f,-.39f,.7f,4,1,5);
            a.part("pelvic"+k,"peduncle",s*5.25f,5.04f,4.35f,s);
        }
        return List.copyOf(a.nodes);
    }
    public static final List<Section> SECTIONS=build();

    private static float cap(float x){return Float.isFinite(x)?Math.max(0,Math.min(1,x)):0;}
    private static double phase(float tick){
        return Float.isFinite(tick)?Math.IEEEremainder(tick,CYCLE)*2*Math.PI/CYCLE:0;
    }
    public static Pose pose(Section s,float tick,float swim){
        float k=cap(swim),x=s.x,y=s.y,z=s.z,p=0,q=0,l=0;
        double t=phase(tick);
        switch(s.id){
            case "head" -> q=(float)Math.sin(t-.27f)*.075f*k;
            case "peduncle" -> q=(float)Math.sin(t-.65f)*.31f*k;
            case "tail" -> q=(float)Math.sin(t-1.27f)*.31f*k;
            case "caudal" -> q=(float)Math.sin(t-1.84f)*.25f*k;
            case "pectoral_n","pectoral_p" -> {q=-.25f*s.side+.11f*k*s.side*(float)Math.sin(t+.46f*s.side);l=s.side*(.29f+.13f*k*(float)Math.sin(t+.68f*s.side));}
            case "pelvic_n","pelvic_p" -> {q=s.side*(-.31f+k*.10f*(float)Math.cos(t));l=s.side*(.21f+.16f*k*(float)Math.cos(t+.34f*s.side));}
            default -> {}
        }
        return new Pose(x,y,z,p,q,l,true);
    }
    private static Vec point(RingDef r,int i,int j,double t,float strength,boolean overlay){
        double a=(i%MAJOR)*Math.PI*2/MAJOR,b=(j%TUBE)*Math.PI*2/TUBE;
        double beat=.85*Math.sin(2*t+r.index*.88)*strength;
        double rho=r.tube+(.17*Math.sin(3*a+r.index)+.12*Math.cos(5*a))*1.05+(overlay?.039:0);
        double xx=(r.rx+beat+rho*Math.cos(b))*Math.copySign(Math.pow(Math.abs(Math.cos(a)),.61),Math.cos(a));
        double yy=(r.ry+beat+rho*Math.cos(b))*Math.copySign(Math.pow(Math.abs(Math.sin(a)),.61),Math.sin(a))+.26;
        double zz=r.z+rho*Math.sin(b)+.37*Math.sin(a*2+r.index*.74)+.20*Math.cos(a*3);
        return new Vec((float)xx,(float)yy,(float)zz);
    }
    public static List<Quad> rings(float age,float pulse,boolean overlay){
        List<Quad> out=new ArrayList<>(MAJOR*TUBE*2);
        double t=phase(age);float k=cap(pulse);
        for(var r:RINGS)for(int a=0;a<MAJOR;a++)for(int b=0;b<TUBE;b++){
            var p=point(r,a,b,t,k,overlay);var q=point(r,a+1,b,t,k,overlay);
            var s=point(r,a,b+1,t,k,overlay);var o=point(r,a+1,b+1,t,k,overlay);
            out.add(new Quad(r.index,a,b,r.u+4*a,r.v+4*b,p,q,o,s));
        }
        return List.copyOf(out);
    }
}
