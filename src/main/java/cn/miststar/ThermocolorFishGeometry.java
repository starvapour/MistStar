package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Oval fish with a true lateral tail wave. Pigment is separate, never emissive. +Y down, -Z forward. +Y down, -Z forward. */
public final class ThermocolorFishGeometry {
    private ThermocolorFishGeometry(){}
    public static final int ATLAS=128,CYCLE=36;
    public static final float SCALE=.57f;
    public static final String TEXTURE="miststar:textures/entity/thermocolor_fish.png";
    public static final String PIGMENT_MASK="miststar:textures/entity/thermocolor_fish_chromatic_mask.png";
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
    public record State(List<Unit> skin,Vec tailRoot,Vec tailPoint){
        public List<Quad> faces(){return skin.stream().flatMap(q->q.mesh.stream()).toList();}
    }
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
    private static final int SIDES=20,LENGTH=24;
    private static Vec flow(float f,double clock){
        float k=Math.max(0,f);
        float x=2.95f*k*k*s(clock-4.20f*f)+.11f*s(clock*2-f*4.9f)*k;
        float y=.59f*s(f*Math.PI)-.16f*f+.18f*s(clock-8*f)*k*k;
        return p(x,y,-12.4f+26.5f*f);
    }
    private static Vec normal(float f,double t){return flow(f+.0025f,t).sub(flow(f-.0025f,t)).unit();}
    private static Vec ridge(float f,double t){
        Vec n=normal(f,t);
        return UP.sub(n.mul(UP.dot(n))).unit();
    }
    private static Vec flank(float f,double t){return normal(f,t).cross(ridge(f,t)).unit();}
    private static Vec at(float f,double t,float x,float y,float z){
        return flow(f,t).add(flank(f,t).mul(x)).add(ridge(f,t).mul(y)).add(normal(f,t).mul(z));
    }
    private static Vec contour(int ix,int j,double t){
        float f=ix/(float)LENGTH;
        if(ix==0||ix==LENGTH)return flow(f,t);
        double a=(j%SIDES)*Math.PI*2/SIDES;
        float narrow=(float)Math.pow(Math.max(0,s(Math.PI*f)),.49);
        float fore=.94f+.28f*s(Math.PI*f*1.55)-.20f*f;
        float broad=1f+.07f*c(2*a-.2f)+.040f*s(a*3+f*1.5f);
        float y=4.0f*c(a)*narrow*fore*(1+.078f*c(a))*broad;
        float x=2.52f*s(a)*narrow*fore*(1-.07f*c(a));
        return at(f,t,x,y,0);
    }
    private static Unit hull(double t){
        var shape=new ArrayList<Quad>();
        for(int i=0;i<LENGTH;i++)for(int j=0;j<SIDES;j++){
            var a=contour(i,j,t);var b=contour(i,j+1,t);var c=contour(i+1,j+1,t);var d=contour(i+1,j,t);
            var uv=new Patch(3+j*6,2+i*4,6,4);
            if(i==0)shape.add(q(a,c,d,d,false,uv,0,0));
            else if(i+1==LENGTH)shape.add(q(a,b,c,c,false,uv,0,0));
            else shape.add(q(a,b,c,d,false,uv,0,0));
        }
        return new Unit(0,"deep oval nonemissive flanks",flow(.46f,t),List.copyOf(shape));
    }
    private static Unit fin(int id,String name,Vec from,Vec to,Vec up,float wide,float arch,int art){
        return loft(id,name,from,to,up,wide,.21f,.32f,.44f,arch,7,10,art,.075f);
    }
    public static State sample(float age){
        double phase=Float.isFinite(age)?age/(double)CYCLE:0;
        double t=2*Math.PI*(phase-Math.floor(phase));
        var skin=new ArrayList<Unit>();
        skin.add(hull(t));
        Vec junction=flow(.94f,t);
        skin.add(loft(1,"tapered caudal base",flow(.865f,t),flow(1.06f,t),ridge(.95f,t),
              .82f,1.17f,.33f,.46f,.12f,8,12,2,.075f));
        skin.add(fin(2,"leading cleft caudal web",at(.976f,t,0,0,0),at(1.101f,t,0,.09f,.25f),flank(1.06f,t),1.96f,.15f,1));
        Vec u=at(1.178f,t,.22f*s(t),3.68f,.25f);
        Vec d=at(1.157f,t,.15f*c(t),-3.37f,.26f);
        skin.add(fin(3,"upper caudal half",at(.969f,t,0,.49f,.02f),u,flank(1.02f,t),1.63f,.18f,1));
        skin.add(fin(4,"lower caudal half",at(.978f,t,0,-.51f,-.12f),d,flank(1.02f,t),1.54f,.14f,1));
        skin.add(fin(5,"rounded dorsal sail",at(.343f,t,0,3.52f,0),at(.578f,t,.19f*s(t),5.92f,.09f),
                 flank(.42f,t),1.66f,.13f,3));
        skin.add(fin(6,"dorsal back membrane",at(.521f,t,0,2.98f,0),at(.735f,t,.28f*s(t),4.34f,.30f),
                 flank(.63f,t),1.25f,.12f,3));
        skin.add(fin(7,"subcaudal membrane",at(.611f,t,.02f,-2.77f,0),at(.805f,t,0,-4.18f,-.15f),
                 flank(.72f,t),1.21f,.12f,3));
        for(int d0:new int[]{-1,1}){
            int k=d0<0?10:14;
            var near=at(.149f,t,1.36f*d0,1.12f,.13f);var far=at(.153f,t,2.05f*d0,1.20f,-.10f);
            skin.add(loft(k,"conventional small eye",near,far,UP,.49f,.52f,.39f,.45f,.04f,6,10,4,0));
            var gill=at(.254f,t,1.78f*d0,-.47f,-.14f);
            var fin=at(.421f,t,(4.08f+.34f*s(t+d0*.48))*d0,-1.59f,.18f);
            skin.add(fin(k+1,"paired pectoral fan",gill,fin,p(.03f*d0,-1,-.12f),1.04f,.23f,3));
            skin.add(fin(k+2,"short abdominal fin",at(.420f,t,.81f*d0,-2.57f,.05f),
                at(.532f,t,(2.13f+.12f*s(t+d0*.69))*d0,-4.07f,.19f),p(.37f*d0,-.84f,.1f),.72f,.1f,3));
        }
        return new State(List.copyOf(skin),junction,at(1.178f,t,0,0,0));
    }
}
