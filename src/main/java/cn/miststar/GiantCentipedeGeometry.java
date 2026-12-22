package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Black segmented articulated invertebrate. Visual pose only. +Y down, -Z forward. */
public final class GiantCentipedeGeometry {
    private GiantCentipedeGeometry(){}
    public static final int ATLAS=128,CYCLE=56,SEG=15;
    public static final float SCALE=.72f;
    public static final String TEXTURE="miststar:textures/entity/giant_centipede.png";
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
    public record Leg(Vec base,Vec knee,Vec ankle,Vec tip,boolean grounded){}
    public record Segment(Vec center,Vec axis,Vec high,Vec side,float width){}
    public record State(List<Unit> parts,List<Leg> legs,List<Segment> spine,List<Antenna> feelers) {
        public List<Quad> faces(){return parts.stream().flatMap(p->p.mesh.stream()).toList();}
    }
    public record Antenna(Vec base,Vec joint,Vec tip){}
    private static final Vec UP=new Vec(0,-1,0),OVER=new Vec(1,0,0);
    private static Vec p(float x,float y,float z){return new Vec(x,y,z);}
    private static float s(double a){return (float)Math.sin(a);}
    private static float c(double a){return (float)Math.cos(a);}
    private static float l(float a,float b,float t){return a+(b-a)*t;}
    private static Vec l(Vec a,Vec b,float t){return a.mul(1-t).add(b.mul(t));}
    private static float cl(float f){return Float.isFinite(f)?Math.max(0,Math.min(1,f)):0;}
    private static float smooth(float f){f=cl(f);return f*f*(3-2*f);}
    private static Patch tile(int k){return new Patch(3+17*(k%7),3+19*(k/7),14,16);}
    private static Quad q(Vec a,Vec b,Vec c,Vec d,boolean reverse,Patch t,int id,int art) {
        if(reverse){
            if(c.equals(d)){Vec x=b;b=c;c=x;d=x;}
            else{Vec x=b;b=d;d=x;}
        }
        return new Quad(a,b,c,d,t.u,t.v,t.w,t.h,id,art);
    }
    private static void box(List<Quad> out,int id,int art,Vec at,Vec x,Vec y,Vec z) {
        Vec[] p=new Vec[8];
        for(int i=0;i<8;i++) p[i]=at.add(x.mul((i&1)==0?-1:1)).add(y.mul((i&2)==0?-1:1)).add(z.mul((i&4)==0?-1:1));
        int variant=art==0?6+id%6:art;
        int side=0;
        for(var face:SIDES) {
            var patch=tile(variant);
            int w=art==3 || art==4 || art==5?3:8;
            int h=art==3 || art==4 || art==5?6:5;
            out.add(q(p[face[0]],p[face[1]],p[face[2]],p[face[3]],false,
                    new Patch(patch.u,patch.v+(side%2)*6,w,h),id,art));
            side++;
        }
    }
    private static final int[][] SIDES={{0,2,3,1},{4,5,7,6},{0,4,6,2},{1,3,7,5},{0,1,5,4},{2,6,7,3}};
    private static Unit bar(int id,String name,Vec from,Vec to,Vec up,float wide,float tall,int art) {
        Vec axis=to.sub(from).unit(),v=up.sub(axis.mul(up.dot(axis))).unit(),w=axis.cross(v).unit();
        var at=l(from,to,.5f);
        Vec x=w.mul(wide),y=v.mul(-tall),z=to.sub(from).mul(.5f);
        var out=new ArrayList<Quad>(18);
        box(out,id,art,at,x,y,z);
        if(art==0 || art==2) {
            box(out,id,12,at.add(v.mul(tall*.96f)),x.mul(.78f),y.mul(.22f),z.mul(.84f));
            if(art==2 && id==100) {
                for(int side:new int[]{-1,1}){
                    box(out,id,13,at.add(x.mul(.88f*side)).add(v.mul(.67f)).sub(z.mul(.51f)),x.mul(.19f),y.mul(.34f),z.mul(.24f));
                    box(out,id,14,from.add(x.mul(.68f*side)).add(y.mul(.39f)),x.mul(.16f),y.mul(.32f),z.mul(.57f));
                }
            }
        }
        return new Unit(id,name,from,List.copyOf(out));
    }
    static List<Segment> spine(double ph,float rear,float swim) {
        Vec start=p(0,0,0);
        var centers=new ArrayList<Vec>();var tangents=new ArrayList<Vec>();
        for(int i=0;i<=SEG+1;i++){
            float f=i/(float)(SEG+1);
            float e=rear*(1-swim);
            double pitch=e*(1.39-1.39*smooth((f-.39f)/.52f))
                +swim*(.047*s(ph-f*6)+.026*c(ph*2-f*8));
            double yaw=.08*s(f*12)-e*.08*s(f*17)+swim*(.21+.065*f)*s(ph-f*8.7);
            Vec axis=p(s(yaw)*c(pitch),s(pitch),c(yaw)*c(pitch));
            if(i>0)start=start.add(tangents.getLast().add(axis).unit().mul(length(i)));
            centers.add(start);tangents.add(axis);
        }
        int floorReference=8;
        Vec origin=centers.get(floorReference);
        float ybase=l(-2.38f,-5.33f,swim);
        var result=new ArrayList<Segment>();
        for(int i=0;i<centers.size();i++){
            Vec mid=centers.get(i).sub(p(origin.x,centers.get(SEG+1).y,origin.z)).add(p(0,ybase,0));
            Vec axis=tangents.get(i);
            Vec up=UP.sub(axis.mul(UP.dot(axis))).unit(),side=axis.cross(up).unit();
            float f=i/(float)(SEG+1);
            float w=3.1f-.2f*f+.65f*s(f*Math.PI)-.85f*smooth((f-.70f)/.30f);
            result.add(new Segment(mid,axis,up,side,w));
        }
        return List.copyOf(result);
    }
    private static float length(int i){float f=i/(float)(SEG+1);return 4.26f+.63f*s(f*Math.PI)-.39f*f;}
    private static Vec local(Segment q,float forward,float sideways,float dorsal){
        return q.center.add(q.axis.mul(forward)).add(q.side.mul(sideways)).add(q.high.mul(dorsal));
    }
    static List<Segment> centers(float tick,float lift,float water) {
        return spine(tick*2.25/CYCLE*2*Math.PI,smooth(lift),smooth(water));
    }
    public static State sample(float age,float lift,float water) {
        double time=Float.isFinite(age)?age/(double)CYCLE:0;
        double phase=2*Math.PI*(time-Math.floor(time));
        float rear=smooth(lift),swim=smooth(water);
        var slots=spine(phase,rear,swim);
        List<Unit> mesh=new ArrayList<>();
        List<Leg> legs=new ArrayList<>();
        List<Antenna> feelers=new ArrayList<>();
        for(int i=0;i<=SEG;i++){
            var g=slots.get(i);
            float scale=g.width,thick=l(1.92f,1.32f,i/(float)SEG);
            if(i==0){
                mesh.add(bar(100,"head shield",local(g,-2.8f,0,0),local(g,2.55f,0,0),g.high,3.60f,1.72f,2));
            }else{
                float span=length(i);
                mesh.add(bar(100+i,"black segment shell",local(g,-span*.439f,0,0),local(g,span*.439f,0,0),g.high,scale,thick,0));
            }
            Vec eq=slots.get(i+1).center;
            Vec k=g.center.sub(eq).unit().mul(.12f);
            mesh.add(bar(200+i,"intershell connector",g.center.add(k),eq.sub(k),g.high,scale*.75f,thick*.77f,1));
            if(i==0)continue;
            for(int side:new int[]{-1,1}){
                int number=300+i*8+(side==1?4:0);
                float f=i/(float)SEG,wave=s(phase-i*1.16+side*.65);
                Vec hip=local(g,.22f,side*(scale*.73f),-.45f);
                Vec knee=local(g,-.20f+swim*1.24f,side*(scale+l(1.27f,.76f,swim)),-.80f+.16f*swim*wave);
                Vec bend=local(g,l(.47f,2.06f,swim),side*(scale+l(2.42f,1.08f,swim)),l(-1.66f,-.72f,swim)-swim*.24f*wave);
                Vec toe=local(g,l(.66f,3.76f,swim)+swim*.26f*wave,side*(scale+l(2.93f,.75f,swim)),-2.81f+swim*(1.65f+.35f*wave));
                float settle=(1-swim)*smooth((3.62f+g.center.y)/1.18f)*smooth((.65f-Math.abs(g.axis.y))/.32f);
                boolean grounded=settle>.99999f;
                if(swim==0){
                    bend=p(bend.x,l(Math.min(-.60f,bend.y),-.60f,settle),bend.z);
                    toe=p(toe.x,l(Math.min(-.08f,toe.y),-.19f,settle),toe.z);
                }
                float step=(1-swim)*settle;
                toe=toe.add(p(0,-Math.max(0,wave)*.79f*step,.61f*step*c(phase-i*1.16+side*.65)));
                bend=bend.add(p(0,-Math.max(0,wave)*.39f*step,0));
                Vec ax=knee.sub(hip).unit(),bx=bend.sub(knee).unit(),cx=toe.sub(bend).unit();
                float width=l(.35f,.25f,f);
                mesh.add(bar(number,"leg first joint",hip,knee.add(ax.mul(.41f)),g.high,width,width*.83f,3));
                mesh.add(bar(number+1,"leg middle joint",knee.sub(bx.mul(.33f)),bend.add(bx.mul(.16f)),g.high,width*.84f,width*.64f,4));
                mesh.add(bar(number+2,"leg terminal joint",bend.sub(cx.mul(.26f)),toe,g.high,width*.60f,width*.52f,4));
                legs.add(new Leg(hip,knee,bend,toe,grounded));
            }
        }
        var end=slots.get(SEG+1);var prev=slots.get(SEG);
        mesh.add(bar(152,"rounded tail shield",local(prev,0,0,0),local(end,1.17f,0,0),end.high,end.width*.81f,1.14f,2));
        var head=slots.getFirst();
        for(int d:new int[]{-1,1}){
            int id=d<0?155:165;
            Vec root=local(head,-1.68f,d*1.11f,.33f),neck=local(head,-3.58f,d*1.64f,.36f);
            Vec tip=local(head,-5.09f,d*(2.83f+swim*.21f*s(phase+d)),.67f+.25f*rear*c(phase+d*.62));
            Vec vang=neck.sub(root).unit(),dang=tip.sub(neck).unit();
            mesh.add(bar(id,"anterior point",root,neck.add(vang.mul(.21f)),head.high,.31f,.24f,5));
            mesh.add(bar(id+1,"sensory filament",neck.sub(dang.mul(.23f)),tip,head.high,.21f,.17f,5));
            feelers.add(new Antenna(root,neck,tip));
        }
        return new State(List.copyOf(mesh),List.copyOf(legs),slots,List.copyOf(feelers));
    }
}
