package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Closed geometry for a fictional fish and an independently gated mouth-only light layer. +Y down, -Z forward. */
public final class CascadeBarMouthGeometry {
    private CascadeBarMouthGeometry(){}
    public static final int ATLAS=128,CYCLE=56;
    public static final float SCALE=.55f;
    public static final String TEXTURE="miststar:textures/entity/cascade_bar_mouth.png";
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
    public record State(List<Unit> skin,List<Star> stars,Vec hingeA,Vec hingeB,Vec tailPoint,float opening,float dip){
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
    public static final String STAR_TEXTURE="miststar:textures/entity/cascade_bar_mouth_stars.png";
    public record Star(Vec a,Vec b,Vec c,Vec d,int hue){}
    private static final int SIDES=16,ROWS=24;
    private static final float FRONT=-11.99f,LENGTH=28.84f,KNEE=.615f,HEEL=.876f;
    private static Vec axial(float f){return p(0,-.22f*s(Math.PI*f)+.19f*f,FRONT+LENGTH*f);}
    private static Vec yaw(Vec a,double t){return p(c(t)*a.x+s(t)*a.z,a.y,-s(t)*a.x+c(t)*a.z);}
    private static Vec hump(float f,Motion m){
        var d=axial(f);if(f<=KNEE)return d;
        float a=(.030f+.23f*m.swim)*s(m.t),b=(.04f+.37f*m.swim)*s(m.t-1.09);
        var q=axial(KNEE);if(f<=HEEL)return q.add(yaw(d.sub(q),a));
        var h=axial(HEEL);return q.add(yaw(h.sub(q),a)).add(yaw(d.sub(h),a+b));
    }
    private static Vec spine(float f,Motion m){return hump(f+.0025f,m).sub(hump(f-.0025f,m)).unit();}
    private static Vec up(float f,Motion m){Vec v=spine(f,m);return UP.sub(v.mul(v.dot(UP))).unit();}
    private static Vec side(float f,Motion m){return spine(f,m).cross(up(f,m)).unit();}
    private static Vec at(float f,Motion m,float x,float y,float z){
        return hump(f,m).add(side(f,m).mul(x)).add(up(f,m).mul(y)).add(spine(f,m).mul(z));
    }
    private static Vec skin(float f,double a,Motion t){
        if(f==0||f==1)return hump(f,t);
        float fullness=(float)Math.pow(Math.max(0,s(Math.PI*f)),.53);
        float body=1.14f+.16f*s(5*f)-.43f*f;
        float modify=.045f*s(a*5+3*f)+.036f*c(a*3-5*f);
        float x=2.58f*fullness*body*(1+modify*.47f)*s(a);
        float y=2.40f*fullness*body*(.98f+.10f*c(a)+.045f*s(2*a))*c(a);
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
        return new Unit(0,"small tapering river fish body",hump(.40f,t),List.copyOf(fs));
    }
    private static boolean hole(int row,int col,boolean shut){
        if(shut||row<0||row>=5||col<0||col>=5)return false;
        return ((row==1||row==3)&&col>=1&&col<=3)||(row==2&&col==2);
    }
    private static final float[] XX={-4.04f,-2.62f,-.81f,.81f,2.62f,4.04f};
    private static final float[] YY={-2.98f,-2.04f,-1.02f,1.02f,2.04f,2.98f};
    private static Vec skull(int row,int col,float open,int layer){
        float y=YY[row]*(row==0||row==5?1:.086f+.914f*open);
        float x=XX[col];
        if(row==0||row==5){x*=.85f;y*=.88f+.12f*(1-Math.abs(x)/4);}
        if(col==0||col==5)x*=1-.037f*Math.abs(y);
        float curvature=.54f*(x*x/16)+.12f*(y*y/9);
        float z=-15.74f+curvature;
        if(layer==1){x*=.88f;y=.92f*y+.05f;z=-12.87f+.19f*x*x/16;}
        if(layer==2){x*=.65f;y*=.63f;z=-8.49f-.29f*(x*x+y*y);}
        return p(x,y,z);
    }
    private static Unit mouth(float open) {
        var quads=new ArrayList<Quad>();boolean shut=open<=.041f;
        final int[][] cell={{0,0},{1,0},{1,1},{0,1}}, neighbor={{0,-1},{1,0},{0,1},{-1,0}};
        Patch rim=tile(5), wall=tile(6), normal=tile(1);
        for(int y=0;y<5;y++)for(int x=0;x<5;x++){
            Vec[] front=new Vec[4],back=new Vec[4],rear=new Vec[4];
            for(int k=0;k<4;k++){
                int r=y+cell[k][0],c=x+cell[k][1];
                front[k]=skull(r,c,open,0);back[k]=skull(r,c,open,1);rear[k]=skull(r,c,open,2);
            }
            boolean contains=hole(y,x,shut);
            if(contains){
                Patch uv=new Patch(wall.u+(x*2),wall.v+10,2,6);
                quads.add(q(back[0],back[1],back[2],back[3],false,uv,1,6));
            } else {
                boolean lip=false;
                for(int[] n:neighbor)if(hole(y+n[0],x+n[1],shut))lip=true;
                if(shut&&y==2)lip=true;
                var tile=lip?rim:normal;
                Patch uv=new Patch(tile.u+x*2,tile.v+Math.min(y,3)*4,2,4);
                quads.add(q(front[0],front[1],front[2],front[3],false,uv,1,lip?5:1));
            }
            Patch uv=new Patch(normal.u+x*2,normal.v+Math.min(y,3)*4,2,4);
            quads.add(q(rear[0],rear[1],rear[2],rear[3],true,uv,1,1));
            for(int k=0;k<4;k++){
                int j=(k+1)%4,rr=y+neighbor[k][0],cc=x+neighbor[k][1];
                if(rr<0||rr>=5||cc<0||cc>=5)
                    quads.add(q(front[j],front[k],rear[k],rear[j],false,uv,1,1));
                else if(contains&&!hole(rr,cc,shut)){
                    var uvWall=new Patch(wall.u+(x*2),wall.v+(k%2)*5,2,5);
                    quads.add(q(front[k],front[j],back[j],back[k],false,uvWall,1,6));
                }
            }
        }
        return new Unit(1,"soft head and true I-shaped recessed oral chamber",p(0,0,-9.19f),List.copyOf(quads));
    }
    private static Unit web(int id,String n,Vec a,Vec b,Vec v,float width,float arch,int color){
       return loft(id,n,a,b,v,width,.22f,.37f,.53f,arch,8,12,color,.048f);
    }
    private static Vec dip(Vec v,float down){
        float c=c(.31f*down),s=s(.31f*down);
        return p(v.x,c*v.y-s*v.z+8.42f*down,s*v.y+c*v.z);
    }
    private static final float[][] DOTS={
        {-1.89f,-1.38f,.106f},{-.93f,-1.30f,.143f},{.04f,-1.54f,.107f},{.91f,-1.40f,.073f},{1.63f,-1.29f,.118f},
        {-.28f,-.42f,.121f},{.28f,.44f,.107f},{-.38f,.61f,.066f},
        {-1.52f,1.39f,.142f},{-.66f,1.21f,.073f},{.42f,1.58f,.117f},{1.41f,1.28f,.091f} };
    private static List<Star> stars(float opening,boolean emit,float down){
        if(!emit||opening<.37f)return List.of();
        var list=new ArrayList<Star>();int q=0;
        for(float[] v:DOTS) {
            float x=v[0],y=v[1]*(.086f+.914f*opening)+.035f,z=-13.72f+.060f*x*x;
            float w=v[2],h=w*(.72f+(q%3)*.13f);
            list.add(new Star(dip(p(x-w,y-h,z),down),dip(p(x-w,y+h,z),down),dip(p(x+w,y+h,z),down),dip(p(x+w,y-h,z),down),q++%3));
        }
        return List.copyOf(list);
    }
    /** Pure view controls; no light source, target selection, group lure, event or world motion. */
    public static State sample(float age,float open,float sink,boolean emit){
        double t=Float.isFinite(age)?age/(double)CYCLE:0;
        float jaw=cl(open),lower=cl(sink);
        Motion m=new Motion(2*Math.PI*(t-Math.floor(t)),.48f);
        List<Unit> parts=new ArrayList<>();
        parts.add(body(m));parts.add(mouth(jaw));
        parts.add(loft(2,"slender trailing tail foot",hump(.841f,m),hump(1.045f,m),up(.92f,m),.70f,.87f,.31f,.48f,.05f,8,12,1,.04f));
        var high=at(1.146f,m,.08f,3.03f,.35f);var low=at(1.138f,m,-.06f,-2.46f,.42f);
        parts.add(web(3,"soft upper tail fin",at(.929f,m,0,.29f,.20f),high,side(1.05f,m),1.31f,.14f,2));
        parts.add(web(4,"soft lower tail fin",at(.932f,m,0,-.27f,.19f),low,side(1.05f,m),1.26f,.11f,2));
        parts.add(web(5,"moderate mid back fin",at(.379f,m,0,2.31f,.01f),at(.572f,m,.07f,3.41f,.28f),side(.46f,m),.98f,.08f,3));
        parts.add(web(6,"small ventral fin",at(.578f,m,0,-1.87f,.03f),at(.745f,m,.08f,-2.83f,.25f),side(.65f,m),.88f,.09f,3));
        for(int sign:new int[]{-1,1}){
            int id=sign<0?8:10;
            parts.add(loft(id,"high-set lateral eye outside the oral layer",p(2.70f*sign,-1.04f,-11.69f),p(3.12f*sign,-1.22f,-12.63f),
               UP,.44f,.41f,.41f,.47f,.04f,7,10,4,.02f));
            parts.add(web(id+1,"rounded pectoral web",at(.226f,m,1.59f*sign,-.55f,0),at(.39f,m,3.70f*sign,-1.41f,.22f),
                up(.32f,m),1.03f,.13f,3));
        }
        var posed=parts.stream().map(u->new Unit(u.id,u.name,dip(u.root,lower),u.mesh.stream().map(q->
            new Quad(dip(q.a,lower),dip(q.b,lower),dip(q.c,lower),dip(q.d,lower),q.u,q.v,q.w,q.h,q.limb,q.kind)).toList())).toList();
        return new State(posed,stars(jaw,emit,lower),dip(hump(KNEE,m),lower),dip(hump(HEEL,m),lower),dip(l(high,low,.5f),lower),jaw,lower);
    }
}
