package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Fictional fish anatomy as closed visual geometry. No combat or world motion. +Y down, -Z forward. */
public final class BladefinPelagicFishGeometry {
    private BladefinPelagicFishGeometry(){}
    public static final int ATLAS=128,CYCLE=60;
    public static final float SCALE=5.82f;
    public static final String TEXTURE="miststar:textures/entity/bladefin_pelagic_fish.png";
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
    public record State(List<Unit> skin,Vec hingeA,Vec hingeB,Vec tailPoint,Wing left,Wing right){
        public List<Quad> faces(){return skin.stream().flatMap(u->u.mesh.stream()).toList();}
    }
    private record Motion(double t,float swim){}
    private static final Vec UP=new Vec(0,-1,0);
    private static Vec p(float x,float y,float z){return new Vec(x,y,z);}
    private static float s(double a){return (float)Math.sin(a);}
    private static float c(double a){return (float)Math.cos(a);}
    private static float l(float a,float b,float t){return a+(b-a)*t;}
    private static Vec l(Vec a,Vec b,float t){return a.mul(1-t).add(b.mul(t));}
    private static float cl(float f){return Float.isFinite(f)?Math.max(0,Math.min(1,f)):0;}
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
    public record Wing(Vec root,Vec tip,List<Vec> upper,List<Vec> lower){}
    private static final int SIDES=16,ROWS=24;
    private static final float FRONT=-17.22f,LENGTH=34.16f,KNEE=.644f,HEEL=.897f;
    private static Vec axial(float f){return p(0,-.34f*s(Math.PI*f)+.29f*f,FRONT+LENGTH*f);}
    private static Vec yaw(Vec a,double t){return p(c(t)*a.x+s(t)*a.z,a.y,-s(t)*a.x+c(t)*a.z);}
    private static Vec hump(float f,Motion m){
        var d=axial(f);
        if(f<=KNEE)return d;
        float a=(.028f+.324f*m.swim)*s(m.t),b=(.049f+.419f*m.swim)*s(m.t-1.06);
        var q=axial(KNEE);
        if(f<=HEEL)return q.add(yaw(d.sub(q),a));
        var h=axial(HEEL);
        return q.add(yaw(h.sub(q),a)).add(yaw(d.sub(h),a+b));
    }
    private static Vec spine(float f,Motion m){return hump(f+.0025f,m).sub(hump(f-.0025f,m)).unit();}
    private static Vec up(float f,Motion m){Vec v=spine(f,m);return UP.sub(v.mul(v.dot(UP))).unit();}
    private static Vec side(float f,Motion m){return spine(f,m).cross(up(f,m)).unit();}
    private static Vec at(float f,Motion m,float x,float y,float z){
        return hump(f,m).add(side(f,m).mul(x)).add(up(f,m).mul(y)).add(spine(f,m).mul(z));
    }
    private static Vec skin(float f,double a,Motion t){
        if(f==0||f==1)return hump(f,t);
        float fullness=(float)Math.pow(Math.max(0,s(Math.PI*f)),.56);
        float body=1.08f+.23f*s(4.0*f)-.42f*f;
        float asymmetric=.055f*s(a*5+3*f)+.036f*c(a*3-5*f);
        float x=2.23f*fullness*body*(1+asymmetric*.56f)*s(a);
        float y=3.14f*fullness*body*(.96f+.16f*c(a)+.071f*s(2*a))*c(a);
        if(f<.12f){x*=.83f+.17f*f/.12f;y*=.62f+.38f*f/.12f;}
        return at(f,t,x,y,0);
    }
    private static Unit body(Motion t){
        var fs=new ArrayList<Quad>();
        for(int i=0;i<ROWS;i++)for(int j=0;j<SIDES;j++){
            float f=i/(float)ROWS, g=(i+1)/(float)ROWS;
            double h=j*2*Math.PI/SIDES,l=((j+1)%SIDES)*2*Math.PI/SIDES;
            Vec a=skin(f,h,t),b=skin(f,l,t),c=skin(g,l,t),d=skin(g,h,t);
            var tex=new Patch(2+j*7,2+i*4,7,4);
            if(i==0)fs.add(q(a,c,d,d,false,tex,0,0));
            else if(i+1==ROWS)fs.add(q(a,b,c,c,false,tex,0,0));
            else fs.add(q(a,b,c,d,false,tex,0,0));
        }
        return new Unit(0,"slender uninterrupted pelagic trunk",hump(.42f,t),List.copyOf(fs));
    }
    private record Finned(Wing wing,Unit mesh){}
    private static Finned pectoral(int id,int side,Motion t){
        var widthStart=at(.291f,t,1.65f*side,-.59f,-.06f);
        var widthEnd=at(.476f,t,1.83f*side,-.61f,0);
        float curl=t.swim*s(t.t-.50-.12f*side);
        var tip=tip(side,t);
        var root=l(widthStart,widthEnd,.53f);
        var primary=tip.sub(root).unit();
        var chordDirect=widthEnd.sub(widthStart).unit();
        var ref=chordDirect.cross(primary).unit();
        int rings=12,ribs=14;
        var top=new ArrayList<Vec>();var bottom=new ArrayList<Vec>();
        Vec[][] nodes=new Vec[rings+1][ribs];
        for(int r=0;r<=rings;r++){
            float z=r/(float)rings;
            float bowed=s(Math.PI*z),warp=2.04f*bowed;
            var lead=l(widthStart,tip,z).sub(chordDirect.mul(.59f*bowed));
            var trail=l(widthEnd,tip,z).add(chordDirect.mul(warp));
            var center=l(lead,trail,.5f).add(ref.mul((side<0?-1:1)*(.52f+.28f*curl)*bowed));
            var chord=trail.sub(lead).mul(.5f);
            for(int j=0;j<ribs;j++){
                if(r==0){nodes[r][j]=root.sub(primary.mul(.75f));continue;}
                if(r==rings){nodes[r][j]=tip;continue;}
                double a=j*2*Math.PI/ribs;
                float th=(.17f+.052f*s(Math.PI*z))*((float)Math.pow(1-z,.65));
                float camber=(.13f+.28f*z)*s(a*2)*bowed;
                nodes[r][j]=center.add(chord.mul(s(a))).add(ref.mul(c(a)*th+camber));
            }
            if(r>0&&r<rings){
                var a=nodes[r][0];var b=nodes[r][ribs/2];
                if(a.y<=b.y){top.add(a);bottom.add(b);}else{top.add(b);bottom.add(a);}
            }
        }
        var faces=new ArrayList<Quad>();
        for(int r=0;r<rings;r++)for(int j=0;j<ribs;j++){
            var a=nodes[r][j];var b=nodes[r][(j+1)%ribs];var c=nodes[r+1][(j+1)%ribs];var d=nodes[r+1][j];
            var tile=tile(5);var uv=new Patch(tile.u+(j*7/ribs)*2,tile.v+(r*4/rings)*4,2,4);
            if(r==0)faces.add(q(a,c,d,d,false,uv,id,5));
            else if(r==rings-1)faces.add(q(a,b,c,c,false,uv,id,5));
            else faces.add(q(a,b,c,d,false,uv,id,5));
        }
        return new Finned(new Wing(root,tip,List.copyOf(top),List.copyOf(bottom)),
          new Unit(id,"swept cambered living pectoral fin",root,List.copyOf(faces)));
    }
    private static Unit web(int id,String n,Vec a,Vec b,Vec v,float width,float arch,int color){
       return loft(id,n,a,b,v,width,.19f,.33f,.52f,arch,9,12,color,.041f);
    }
    // 只提取脊柱和鳍尖的关节角，不在每帧生成曲面网格
    public record Pose(float mid,float end,float left,float right){}
    public static Pose joints(float age) {
        var m=new Motion(2*Math.PI*age/CYCLE,1);
        var first=hump(HEEL,m).sub(hump(KNEE,m));
        var last=hump(1.18f,m).sub(hump(HEEL,m));
        float mid=(float)Math.atan2(first.x,first.z);
        float end=(float)Math.atan2(last.x,last.z)-mid;
        return new Pose(mid,end,spread(-1,m),spread(1,m));
    }
    private static float spread(int side,Motion m) {
        var d=tip(side,m).sub(at(.38f,m,1.75f*side,-.6f,0));
        return (float)Math.atan2(d.y,Math.abs(d.x))*side;
    }
    private static Vec tip(int side,Motion t) {
        float curl=t.swim*s(t.t-.50-.12f*side);
        float reach=11.84f+.38f*t.swim*c(t.t+side*.41);
        return at(.616f,t,side*reach,-1.73f+.94f*curl,.08f);
    }
    public static State sample(float age,float swim) {
        double t=Float.isFinite(age)?age/(double)CYCLE:0;
        Motion m=new Motion(2*Math.PI*(t-Math.floor(t)),cl(swim));
        List<Unit> parts=new ArrayList<>();
        parts.add(body(m));
        parts.add(loft(1,"integrated tail foot",hump(.835f,m),hump(1.071f,m),up(.94f,m),.59f,.77f,.31f,.48f,.05f,9,12,1,.032f));
        var high=at(1.184f,m,.07f,4.67f,.47f);var low=at(1.171f,m,-.06f,-3.73f,.54f);
        parts.add(web(2,"tapered upper caudal",at(.959f,m,0,.46f,.13f),high,side(1.05f,m),1.51f,.17f,2));
        parts.add(web(3,"tapered lower caudal",at(.965f,m,.02f,-.37f,.16f),low,side(1.05f,m),1.41f,.18f,2));
        parts.add(web(4,"low elongated dorsal fold",at(.358f,m,.02f,3.01f,0),at(.625f,m,.07f,4.13f,.46f),side(.53f,m),1.20f,.035f,3));
        parts.add(web(5,"low caudal belly fold",at(.603f,m,0,-2.48f,.05f),at(.812f,m,.08f,-2.93f,.23f),side(.72f,m),.87f,.080f,3));
        var a=pectoral(6,-1,m);var b=pectoral(7,1,m);
        parts.add(a.mesh);parts.add(b.mesh);
        for(int sign:new int[]{-1,1}){
            int id=sign<0?8:10;
            parts.add(loft(id,"quiet ocular inset",at(.147f,m,1.24f*sign,.43f,.08f),at(.144f,m,1.61f*sign,.48f,-.06f),
               UP,.37f,.32f,.39f,.47f,.03f,7,10,4,.02f));
            parts.add(web(id+1,"small lower pelvic membrane",at(.563f,m,1.39f*sign,-1.56f,.06f),
               at(.716f,m,3.91f*sign,-2.65f,.21f),up(.67f,m),1.03f,.07f,3));
        }
        return new State(List.copyOf(parts),hump(KNEE,m),hump(HEEL,m),l(high,low,.5f),a.wing,b.wing);
    }
}
