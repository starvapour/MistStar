package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Closed geometry for a small scorpion-shaped fictional creature. Visual poses only. +Y down, -Z forward. */
public final class SaltGrinderBugGeometry {
    private SaltGrinderBugGeometry(){}
    public static final int ATLAS=128,CYCLE=48;
    public static final float SCALE=.028f;
    public static final String TEXTURE="miststar:textures/entity/salt_grinder_bug.png";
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
    public record State(List<Unit> skin,Claw left,Claw right){
        public List<Quad> faces(){return skin.stream().flatMap(u->u.mesh.stream()).toList();}
    }
    private static final Vec UP=new Vec(0,-1,0);
    private static Vec p(float x,float y,float z){return new Vec(x,y,z);}
    private static float s(double a){return (float)Math.sin(a);}
    private static float c(double a){return (float)Math.cos(a);}
    private static float l(float a,float b,float t){return a+(b-a)*t;}
    private static Vec l(Vec a,Vec b,float t){return a.mul(1-t).add(b.mul(t));}
    private static float cl(float f){return Float.isFinite(f)?Math.max(0,Math.min(1,f)):0;}
    static Patch tile(int k){return new Patch(4+17*(k%7),4+18*(k/7),14,16);}
    private static Quad q(Vec a,Vec b,Vec c,Vec d,boolean reverse,Patch t,int id,int art) {
        if(reverse){
            if(c.equals(d)){Vec x=b;b=c;c=x;d=x;}
            else{Vec x=b;b=d;d=x;}
        }
        return new Quad(a,b,c,d,t.u,t.v,t.w,t.h,id,art);
    }
    private static Unit loft(int id,String name,Vec from,Vec to,Vec up,float wide,float tall,float early,float late,float arch,
                             int rows,int sides,int art,float extra) {
        Vec axis=to.sub(from).unit(),project=up.sub(axis.mul(up.dot(axis)));
        if(project.len()<.00001f)project=p(1,0,0).sub(axis.mul(axis.x));
        Vec v=project.unit(),w=axis.cross(v).unit();
        Vec[][] a=new Vec[rows+1][sides];
        for(int r=0;r<=rows;r++){
            float f=r/(float)rows;
            Vec b=l(from,to,f).add(v.mul(arch*s(f*Math.PI)));
            float factor=(float)Math.pow(Math.max(0,s(f*Math.PI)),l(early,late,f));
            for(int j=0;j<sides;j++){
                if(r==0||r==rows){a[r][j]=(r==0?from:to);continue;}
                double turn=j*2*Math.PI/sides;
                float sp=1+extra*(.47f*c(turn*3+f*2)+.32f*s(turn*2-f*3))*s(Math.PI*f);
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
    public record Claw(Vec palm, Vec hingeA, Vec hingeB, Vec tipA, Vec tipB,float open) {}
    private static Vec yaw(Vec a,double t){return p(c(t)*a.x+s(t)*a.z,a.y,-s(t)*a.x+c(t)*a.z);}
    private static Unit curving(int id,String name,Vec from,Vec to,Vec up,float wide,float tall,
                                float arch,int rows,int sides,int kind){
        return loft(id,name,from,to,up,wide,tall,.38f,.58f,arch,rows,sides,kind,.045f);
    }
    private static Claw claw(List<Unit> parts,int hand,float opening){
        int id=hand<0?22:27;
        var elbow=p(3.75f*hand,.47f,-4.1f);var palm=p(5.38f*hand,.91f,-8.35f);
        parts.add(curving(id,"inner pedipalp",p(1.45f*hand,.27f,-1.77f),elbow.add(p(.36f*hand,.34f,-.57f)),UP,
               .69f,.69f,.08f,9,10,2));
        parts.add(curving(id+1,"outer pedipalp",elbow.add(p(-.44f*hand,-.04f,.55f)),p(5.44f*hand,.81f,-9.37f),UP,
               .78f,.64f,.10f,9,10,2));
        parts.add(curving(id+2,"heavy asymmetric mitten",p(4.74f*hand,.83f,-6.31f),p(5.42f*hand,.83f,-10.61f),UP,
               1.77f,1.03f,.07f,12,12,3));
        Vec[] hinges=new Vec[2],tips=new Vec[2];
        for(int i=0;i<2;i++){
           int dir=i==0?-1:1;
           boolean outside=dir==hand;
           float reach=outside?4.57f:4.45f;
           var root=p(palm.x+dir*(outside?.87f:.68f),palm.y+(outside?.02f:.04f),palm.z-.54f);
           var rel=p(dir*(outside?-.17f:-.22f),outside?-.03f:-.10f,-reach);
           double turn=-dir*((outside?.035f:.016f)+(.32f+(outside?.055f:0))*opening);
           var tip=root.add(yaw(rel,turn));
           hinges[i]=root;tips[i]=tip;
           var cu=yaw(new Vec(dir,0,0),turn);
           parts.add(curving(id+3+i,outside?"thick outer curved claw finger":"thin inner curved claw finger",
               root,tip,cu,outside?.54f:.44f,outside?.58f:.47f,outside?.68f:.56f,12,12,4));
        }
        return new Claw(palm,hinges[0],hinges[1],tips[0],tips[1],opening);
    }

    /** Samples abstract view controls; no interaction, object crushing, toxin, world logic or player effects. */
    public static State sample(float age,float leftOpen,float rightOpen){
        double a=Float.isFinite(age)?age/(double)CYCLE:0;
        double t=2*Math.PI*(a-Math.floor(a));
        var sh=new ArrayList<Unit>();
        sh.add(curving(0,"scorpion-like forward shell",p(0,.02f,-4.85f),p(0,.08f,3.62f),UP,2.53f,1.63f,.18f,13,14,0));
        sh.add(curving(1,"broad pleated abdomen",p(.04f,.36f,1.50f),p(.06f,.55f,8.25f),UP,2.05f,1.30f,.14f,12,14,0));
        sh.add(curving(2,"small face under the forward carapace",p(0,.67f,-5.68f),p(0,.63f,-1.85f),
           UP,1.61f,.86f,.10f,9,12,0));
        Vec[] tail={p(.05f,.26f,6.58f),p(.27f,-.11f,9.34f),p(.70f,-1.65f,11.70f),
                    p(1.11f,-3.49f,12.55f),p(1.42f,-4.65f,10.94f)};
        for(int i=0;i<4;i++){
           Vec lo=i==0?tail[0]:l(tail[i-1],tail[i],.65f);
           Vec hi=i==3?tail[4]:l(tail[i+1],tail[i+2],.32f);
           sh.add(curving(3+i,"rounded shell arc, blunt end",lo,hi,UP,.98f-.14f*i,.91f-.18f*i,.13f,9,12,1));
        }
        for(int hand:new int[]{-1,1}){
           int id=hand<0?8:14;
           sh.add(curving(id,"understated dark eye",p(.82f*hand,-.68f,-3.56f),p(1.16f*hand,-.78f,-3.99f),UP,
                 .40f,.35f,.055f,7,10,5));
           for(int j=0;j<4;j++){
                int n=id+1+j;float z0=-2.24f+1.38f*j;
                var from=p((j==0?1.44f:j==3?1.31f:1.64f)*hand,.39f+.11f*j,z0);
                var to=p((4.12f+.20f*j+.13f*s(t+j))*hand,2.83f-.10f*s(t+j),z0+(-1.45f+1.02f*j));
                sh.add(curving(n,"arched narrow leg",from,to,UP,.28f-.023f*j,.33f-.022f*j,.91f-.05f*j,
                    10,10,6));
           }
        }
        var lc=claw(sh,-1,cl(leftOpen));var rc=claw(sh,1,cl(rightOpen));
        return new State(List.copyOf(sh),lc,rc);
    }
}
