package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Small pale fish in a shallow-sand visual pose. No world movement or group behavior. +Y down, -Z forward. */
public final class ShoalSandfishGeometry {
    private ShoalSandfishGeometry(){}
    public static final int ATLAS=128,CYCLE=48;
    public static final float SCALE=.080f;
    public static final String TEXTURE="miststar:textures/entity/shoal_sandfish.png";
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
    public record State(List<Unit> skin,Vec hingeA,Vec hingeB,Vec tailPoint,Vec headCenter,float localLift){
        public List<Quad> faces(){return skin.stream().flatMap(u->u.mesh.stream()).toList();}
    }
    private record Motion(double t,float launch,float swim){}
    private static final Vec UP=new Vec(0,-1,0),OVER=new Vec(1,0,0);
    private static Vec p(float x,float y,float z){return new Vec(x,y,z);}
    private static float s(double a){return (float)Math.sin(a);}
    private static float c(double a){return (float)Math.cos(a);}
    private static float l(float a,float b,float t){return a+(b-a)*t;}
    private static Vec l(Vec a,Vec b,float t){return a.mul(1-t).add(b.mul(t));}
    private static float cl(float f){return Float.isFinite(f)?Math.max(0,Math.min(1,f)):0;}
    private static float smooth(float f){f=cl(f);return f*f*(3-2*f);}
    private static Patch tile(int k){return new Patch(3+17*(k%7),104,14,16);}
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
    private static final int SIDES=16,ROWS=24;
    private static final float FRONT=-12.48f,LENGTH=26.94f;
    private static final float KNEE=.69f,HEEL=.925f;
    private static Vec axial(float u){ return p(0,.36f*s(u*Math.PI)+.15f*u,FRONT+u*LENGTH); }
    private static Vec yaw(Vec a,float q){return p(c(q)*a.x+s(q)*a.z,a.y,-s(q)*a.x+c(q)*a.z);}
    private static Vec pitch(Vec a,float q){return p(a.x,c(q)*a.y-s(q)*a.z,s(q)*a.y+c(q)*a.z);}
    private static float a1(Motion m){return (.043f+.38f*m.swim)*s(m.t);}
    private static float a2(Motion m){return (.078f+.47f*m.swim)*s(m.t-.91);}
    private static Vec hinge(float f,Motion es){
        var direct=axial(f);
        if(f<=KNEE)return direct;
        Vec anchor=axial(KNEE);
        if(f<=HEEL)return anchor.add(yaw(direct.sub(anchor),a1(es)));
        var heel=axial(HEEL);
        return anchor.add(yaw(heel.sub(anchor),a1(es))).add(yaw(direct.sub(heel),a1(es)+a2(es)));
    }
    private static Vec tailAxis(float f,Motion motion){return hinge(f+.002f,motion).sub(hinge(f-.002f,motion)).unit();}
    private static Vec inUp(float f,Motion t){
        Vec a=tailAxis(f,t);
        return UP.sub(a.mul(a.dot(UP))).unit();
    }
    private static Vec flank(float f,Motion t){return tailAxis(f,t).cross(inUp(f,t)).unit();}
    private static Vec at(float t,Motion es,float x,float y,float z){
        return hinge(t,es).add(flank(t,es).mul(x)).add(inUp(t,es).mul(y)).add(tailAxis(t,es).mul(z));
    }
    private static Vec world(Vec v,Motion t){
        var p= pitch(v,-.56f*t.launch);
        return p.add(new Vec(0,.53f-14.57f*t.launch,0));
    }
    private static Vec contour(int i,int j,Motion m){
        float f=i/(float)ROWS;
        if(i==0||i==ROWS)return hinge(f,m);
        float a=(float)((j%SIDES)*2*Math.PI/SIDES);
        float vol=(float)Math.pow(Math.max(0,s(Math.PI*f)),.56);
        float neck=(.95f+.32f*s(3.72*f)-.26f*f);
        float wiggle=.025f*c(a*3+f*9)+.038f*c(a*2-.28);
        float dx=1.98f*s(a)*vol*neck*(1-wiggle);
        float dy=2.02f*c(a)*vol*neck*(.95f+.145f*c(a)+wiggle);
        return at(f,m,dx,dy,0);
    }
    private static Unit coat(Motion t){
        var fs=new ArrayList<Quad>();
        for(int i=0;i<ROWS;i++)for(int j=0;j<SIDES;j++){
            Vec a=contour(i,j,t),b=contour(i,j+1,t),c=contour(i+1,j+1,t),d=contour(i+1,j,t);
            var tex=new Patch(2+j*7,2+i*4,7,4);
            if(i==0)fs.add(q(a,c,d,d,false,tex,0,0));
            else if(i+1==ROWS)fs.add(q(a,b,c,c,false,tex,0,0));
            else fs.add(q(a,b,c,d,false,tex,0,0));
        }
        return new Unit(0,"pale continuous trunk",hinge(.45f,t),List.copyOf(fs));
    }
    private static Unit fin(int i,String name,Vec a,Vec b,Vec up,float wide,float bend,int art){
        return loft(i,name,a,b,up,wide,.18f,.32f,.40f,bend,7,10,art,.05f);
    }
    public static State sample(float age,float escapeLift,float tailStroke){
        double a=Float.isFinite(age)?age/(double)CYCLE:0;
        Motion m=new Motion(2*Math.PI*(a-Math.floor(a)),smooth(escapeLift),cl(tailStroke));
        List<Unit> s=new ArrayList<>();
        s.add(coat(m));
        s.add(loft(1,"skin joining caudal hinges",hinge(.86f,m),hinge(1.072f,m),inUp(.97f,m),.75f,.92f,.26f,.42f,.05f,8,12,2,.06f));
        Vec top=at(1.151f,m,.12f,2.46f,.25f),bottom=at(1.143f,m,.12f,-2.04f,.24f);
        s.add(fin(2,"shallow notched caudal web",at(.962f,m,0,0,0),at(1.125f,m,0,0,.21f),flank(1.05f,m),1.43f,.12f,1));
        s.add(fin(3,"rounded superior caudal rim",at(.975f,m,0,.35f,.01f),top,flank(1.05f,m),.96f,.14f,1));
        s.add(fin(4,"rounded inferior caudal rim",at(.978f,m,0,-.30f,.04f),bottom,flank(1.05f,m),.94f,.13f,1));
        s.add(fin(5,"low first dorsal",at(.331f,m,0,1.73f,0),at(.512f,m,.10f,2.83f-.32f*(1-m.launch),.15f),
             flank(.42f,m),.77f,.11f,3));
        s.add(fin(6,"small posterior dorsal web",at(.601f,m,0,1.17f,-.02f),at(.789f,m,.21f,1.91f,.08f),
             flank(.68f,m),.65f,.07f,3));
        s.add(fin(7,"lower crescent web",at(.614f,m,0,-1.43f,.1f),at(.759f,m,.14f,-1.96f-.12f*m.launch,.08f),
             flank(.69f,m),.66f,.11f,3));
        for(int sign:new int[]{-1,1}){
            int id=sign<0?10:14;
            Vec a0=at(.166f,m,1.08f*sign,.70f,.03f);
            Vec a1=at(.156f,m,1.65f*sign,.77f,-.15f);
            s.add(loft(id,"small raised dark eye",a0,a1,UP,.34f,.33f,.37f,.43f,.01f,6,10,4,0));
            Vec b0=at(.284f,m,1.20f*sign,-.25f,.1f);
            Vec b1=at(.437f,m,(1.74f+.75f*m.launch+.11f*m.swim*s(m.t+sign*.58f))*sign,
                 -.55f-.42f*m.launch,.19f);
            s.add(fin(id+1,"clipped short pectoral fin",b0,b1,UP,.67f,.07f,3));
        }
        var posed=s.stream().map(u->new Unit(u.id,u.name,world(u.root,m),u.mesh.stream().map(f->
                 new Quad(world(f.a,m),world(f.b,m),world(f.c,m),world(f.d,m),f.u,f.v,f.w,f.h,f.limb,f.kind)).toList())).toList();
        return new State(posed,world(hinge(KNEE,m),m),world(hinge(HEEL,m),m),world((top.add(bottom)).mul(.5f),m),
            world(hinge(.14f,m),m),m.launch);
    }
}
