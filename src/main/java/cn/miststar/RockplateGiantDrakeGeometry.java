package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Neutral visual only. Independent articulated rocky plates over a continuous animal. +Y down, -Z forward. */
public final class RockplateGiantDrakeGeometry {
    private RockplateGiantDrakeGeometry(){}
    public static final int ATLAS=128,CYCLE=64;
    public static final float SX=.151f,SY=.31f,SZ=.311f;
    public static final String TEXTURE="miststar:textures/entity/rockplate_giant_drake.png";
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
    public record Leg(Vec hip,Vec knee,Vec ankle,Vec foot){}
    public record Plate(int id,int row,int order,int host,Vec anchor,List<Vec> corners){}
    public record State(List<Unit> parts,List<Leg> legs,List<Plate> plates,Vec head){
        public List<Quad> faces(){return parts.stream().flatMap(q->q.mesh.stream()).toList();}
    }
    private static final Vec UP=new Vec(0,-1,0),OVER=new Vec(1,0,0);
    private static Vec p(float x,float y,float z){return new Vec(x,y,z);}
    private static float s(double a){return (float)Math.sin(a);}
    private static float c(double a){return (float)Math.cos(a);}
    private static float l(float a,float b,float t){return a+(b-a)*t;}
    private static Vec l(Vec a,Vec b,float t){return a.mul(1-t).add(b.mul(t));}
    private static float cl(float f){return Float.isFinite(f)?Math.max(0,Math.min(1,f)):0;}
    private static float smooth(float f){f=cl(f);return f*f*(3-2*f);}
    private static Patch tile(int k){return new Patch(3+17*(k%7),3+20*(k/7),14,16);}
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
    private static Vec body(float z,float lift){
        float f=cl((z+13)/32);
        float h=8.66f+lift*(5.32f-1.15f*f)+.64f*c(f*Math.PI*.96);
        return p(0,-h,z);
    }
    private static Vec longitudinal(float z,float r){return body(z+.1f,r).sub(body(z-.1f,r)).unit();}
    private static Vec tail(float f,float p,double t){
        return p(.78f*f+.87f*f*f*s(t-3*f),l(-7.89f,-12.0f,p)+5.28f*f+.23f*s(t-f*4.94)*f,
            13.5f+30.2f*f);
    }
    private static float volume(float f){
        return (float)Math.pow(Math.max(0,s(Math.PI*f)),.43);
    }
    private static Vec shell(float z,float a,float lift){
        float f=cl((z+13)/32);
        float grow=volume(f);
        Vec longAxis=longitudinal(z,lift),up=UP.sub(longAxis.mul(UP.dot(longAxis))).unit();
        return body(z,lift).add(p(6.56f*s(a)*grow*(.99f+.056f*c(f*7.2f)),0,0))
            .add(up.mul((5.21f+.31f*c(f*8.7))*c(a)*grow));
    }
    private static Unit trunk(float lift){
        List<Quad> out=new ArrayList<>();
        int H=20,L=16;
        for(int i=0;i<H;i++)for(int j=0;j<L;j++){
            float u=-13+32*i/(float)H,v=-13+32*(i+1)/(float)H;
            float a=(float)(j*Math.PI*2/L),b=(float)(((j+1)%L)*Math.PI*2/L);
            Vec x=i==0?body(u,lift):shell(u,a,lift),y=i==0?x:shell(u,b,lift),z=i+1==H?body(v,lift):shell(v,b,lift),w=i+1==H?z:shell(v,a,lift);
            Patch tex=new Patch(19+(j%8)*10,44+i*4,10,4);
            // Longitudinal texture is mapped separately from smaller procedural anatomy patches.
            if(i==0)out.add(q(x,z,w,w,false,tex,0,0));
            else if(i+1==H)out.add(q(x,y,z,z,false,tex,0,0));
            else out.add(q(x,y,z,w,false,tex,0,0));
        }
        return new Unit(0,"continuous animal hide",body(1,lift),List.copyOf(out));
    }
    private static final float[][] RING={{-1,-.52f},{-.51f,-1},{.46f,-1},{.96f,-.51f},
        {1,.50f},{.65f,1},{-.54f,1},{-.98f,.54f}};
    private static Unit rock(int id,int row,int ix,int host,Vec anchor,Vec up,Vec longAxis,
                             float span,float length,float relief,List<Plate> records){
        return rock(id,row,ix,host,anchor,up,longAxis,span,length,relief,.67f,.54f,1f,records);
    }
    private static Unit rock(int id,int row,int ix,int host,Vec anchor,Vec up,Vec longAxis,
                             float span,float length,float relief,float sunk,float shoulder,float grade,List<Plate> records){
        Vec z=longAxis.unit();Vec y=up.sub(z.mul(up.dot(z))).unit();Vec x=z.cross(y).unit();
        Vec[][] cage=new Vec[3][8];
        for(int r=0;r<3;r++)for(int k=0;k<8;k++){
            float fx=RING[k][0],fz=RING[k][1];
            float m0=r==0?.82f:r==1?1:.80f;
            float odd=.10f*s(k*1.42+id*.38)+.082f*c(k*2.21-id);
            float h=r==0?-sunk:r==1?shoulder:relief+odd*.76f*grade;
            cage[r][k]=anchor.add(x.mul(fx*span*(m0+odd*.38f))).add(z.mul(fz*length*(m0+odd*.47f)))
                .add(y.mul(h+.18f*fz*grade)).add(x.mul(r==2?.10f*s(id*.91)*grade:0));
        }
        List<Quad> faces=new ArrayList<>();
        Patch bed=tile(10),rib=tile(8+id%2),top=tile(7);
        for(int k=0;k<8;k++){
            int j=(k+1)%8;
            for(int r=0;r<2;r++){
                var a=cage[r][k];var b=cage[r][j];var c=cage[r+1][j];var d=cage[r+1][k];
                faces.add(q(a,b,c,d,false,rib,id,8+id%2));
            }
            Vec floor=anchor.add(y.mul(-sunk)),roof=anchor.add(y.mul(relief+.14f*grade)).add(x.mul(.10f*s(id*.91)*grade));
            faces.add(q(floor,cage[0][k],cage[0][j],cage[0][j],true,bed,id,10));
            faces.add(q(roof,cage[2][k],cage[2][j],cage[2][j],false,top,id,7));
        }
        List<Vec> read=new ArrayList<>();
        for(Vec[] r:cage)for(var x0:r)read.add(x0);
        records.add(new Plate(id,row,ix,host,anchor,List.copyOf(read)));
        return new Unit(id,"individual weathered rock armor panel",anchor,List.copyOf(faces));
    }
    /** Get a stable anatomical mount from precisely the same skin surface the renderer draws. */
    private static float hit(Vec o,Vec ray,Vec a,Vec b,Vec c){
        Vec e=b.sub(a),f=c.sub(a),h=ray.cross(f);float det=e.dot(h);
        if(Math.abs(det)<1e-6f)return Float.POSITIVE_INFINITY;
        Vec v=o.sub(a);float u=v.dot(h)/det;
        if(u<-.00001f||u>1.00001f)return Float.POSITIVE_INFINITY;
        Vec w=v.cross(e);float j=ray.dot(w)/det;
        if(j<-.00001f||u+j>1.00001f)return Float.POSITIVE_INFINITY;
        float at=f.dot(w)/det;
        return at>1e-4f?at:Float.POSITIVE_INFINITY;
    }
    private static Vec surface(Unit host,Vec o,Vec normal,float inset){
        Vec ax=normal.unit();
        float near=Float.POSITIVE_INFINITY;
        for(var q:host.mesh()){
            near=Math.min(near,hit(o,ax,q.a(),q.b(),q.c()));
            if(!q.c().equals(q.d()))near=Math.min(near,hit(o,ax,q.a(),q.c(),q.d()));
        }
        if(!Float.isFinite(near)||near<inset)throw new IllegalStateException("no armour mount "+host.id());
        return o.add(ax.mul(near-inset));
    }
    private static void addTile(int id,int row,int ord,Unit host,Vec origin,Vec normal,Vec axis,
                                float w,float h,float relief,List<Unit> out,List<Plate> rec){
        Vec z=axis.unit(),n=normal.sub(z.mul(normal.dot(z))).unit();
        Vec a=surface(host,origin,n,.19f);
        out.add(rock(id,row,ord,host.id(),a,n,z,w,h,relief,.31f,.26f,.59f,rec));
    }
    private static Vec normalAt(Vec axis,Vec reference,float angle){
        Vec z=axis.unit(),up=reference.sub(z.mul(reference.dot(z))).unit();
        return up.mul(c(angle)).add(z.cross(up).unit().mul(s(angle)));
    }
    private static final float[] LOW_Z={-8.35f,-4.15f,.05f,4.27f,8.50f,12.78f};
    private static void girdle(float lift,Unit core,List<Unit> out,List<Plate> rec) {
        // Five independent rings below the previous upper rows: lateral-caudal flanks,
        // paired ventrolateral panels, then a staggered belly keel. Leave flex joins.
        for(int i=0;i<LOW_Z.length;i++){
            float z=LOW_Z[i];
            for(int side:new int[]{-1,1}){
                for(int tier=0;tier<=1;tier++){
                    boolean jointRelief=tier==0&&(i==0||i==4);
                    float v=z+(tier==0?.39f:-.16f)*side+(jointRelief?(i==0?-.58f:.23f):0);
                    double a=(tier==0?1.98:2.53)*side;
                    Vec n=p(s(a),-c(a),0);
                    addTile(160+((side+1)/2)*30+tier*10+i,10+tier*2+(side+1)/2,i,core,body(v,lift),n,longitudinal(v,lift),
                            (tier==0?1.34f:1.10f)-(i==0?.11f:0)-(jointRelief?.26f:0)-(i==5?.08f:0),jointRelief?1.03f:1.86f,tier==0?.91f:.76f,out,rec);
                }
            }
            float v=z+(.19f*(i%2));
            addTile(225+i,14,i,core,body(v,lift),p(0,1,0),longitudinal(v,lift),1.34f-(i==0?.13f:0),1.79f,.83f,out,rec);
        }
    }
    private static void collar(Unit neck,Vec from,Vec to,List<Unit> out,List<Plate> rec){
        Vec axis=to.sub(from),up=UP.sub(axis.unit().mul(axis.unit().dot(UP))).unit();
        for(int i=0;i<2;i++){
            float f=i==0?.42f:.57f;
            Vec o=l(from,to,f).add(up.mul(.56f*s(Math.PI*f)));
            for(int k=-2;k<=2;k++){
                if(i==1&&k!=0)continue;
                float turn=i==1?(float)Math.PI:.98f*k+.12f;
                addTile(250+i*10+k+2,20+i,k+2,neck,o,normalAt(axis,UP,turn),axis,1.14f,Math.abs(k)==2?.85f:.98f,.73f,out,rec);
            }
        }
    }
    private static void headTiles(Unit head,Unit nose,Vec hf,Vec hr,Vec mf,Vec mr,List<Unit> out,List<Plate> rec){
        Vec axis=hr.sub(hf);
        for(int i=0;i<2;i++){
            float f=i==0?.23f:.625f;
            Vec o=l(hf,hr,f).add(normalAt(axis,UP,0).mul(.11f*s(f*Math.PI)));
            for(int k=-1;k<=1;k++){
                float a=k*.88f;
                addTile(280+i*10+k+1,24+i,k+1,head,o,normalAt(axis,UP,a),axis,1.00f,i==0?.92f:1.11f,.78f,out,rec);
            }
        }
        // Inner cheek plates sit beneath and aft of the two eye recesses.
        for(int side:new int[]{-1,1}){
            float f=.73f;
            Vec o=l(hf,hr,f).add(normalAt(axis,UP,0).mul(.11f*s(f*Math.PI)));
            addTile(301+(side+1)/2,26,(side+1)/2,head,o,normalAt(axis,UP,side*1.87f),axis,.77f,1.04f,.78f,out,rec);
        }
        Vec ma=mr.sub(mf);
        Vec o=l(mf,mr,.42f).add(normalAt(ma,UP,0).mul(.56f*s(Math.PI*.42)));
        addTile(304,27,0,nose,o,normalAt(ma,UP,0),ma,1.44f,1.30f,.66f,out,rec);
        for(int side:new int[]{-1,1}){
            Vec sn=l(mf,mr,.40f).add(normalAt(ma,UP,0).mul(.56f*s(Math.PI*.40)));
            addTile(306+(side+1)/2,28,side,nose,sn,normalAt(ma,UP,side*1.29f),ma,.65f,1.25f,.63f,out,rec);
            float r=.33f;
            Vec fr=l(hf,hr,r).add(normalAt(axis,UP,0).mul(.11f*s(r*Math.PI)));
            addTile(309+(side+1)/2,29,side,head,fr,normalAt(axis,UP,side*2.03f),axis,.79f,.97f,.69f,out,rec);
        }
        // Small below-jaw shield, separated from the lips by the tapered tip.
        Vec chin=l(mf,mr,.52f).add(normalAt(ma,UP,0).mul(.56f*s(Math.PI*.52)));
        addTile(312,28,0,nose,chin,normalAt(ma,UP,(float)Math.PI),ma,.92f,1.09f,.61f,out,rec);
    }
    private static void limbTile(int id,int j,Unit u,Vec from,Vec to,Vec hint,float arc,List<Unit> out,List<Plate> rec){
        float f=id==320?.50f:.68f;
        Vec axis=to.sub(from);Vec up=normalAt(axis,hint,0);
        Vec o=l(from,to,f).add(normalAt(axis,UP,0).mul(arc*s(f*Math.PI)));
        for(int i=0;i<(id==320?2:1);i++){
            Vec n=normalAt(axis,hint,i==0?0f:1.05f);
            addTile(id+j*4+i,30+j,i,u,o,n,axis,(id==320?.90f:.56f),(id==320?1.62f:1.12f),.61f,out,rec);
        }
    }

    private static Vec knee(Vec base,Vec end,Vec pole,float a,float b){
        Vec axis=end.sub(base).unit();
        float d=end.sub(base).len();
        float advance=(a*a-b*b+d*d)/(2*d);
        float radius=(float)Math.sqrt(Math.max(.001f,a*a-advance*advance));
        Vec soft=pole.sub(axis.mul(pole.dot(axis))).unit();
        return base.add(axis.mul(advance)).add(soft.mul(radius));
    }
    private static void leg(boolean fore,int side,float lifted,float step,List<Unit> out,List<Leg> traces){
        int id=(fore?40:67)+(side==1?13:0);
        float z=fore?-7.1f:10.6f;
        Vec root=body(z,lifted).add(p(side*(fore?4.19f:4.09f),1.47f,fore?.26f:-.19f));
        float angle=step+(fore== (side>0)?0:(float)Math.PI);
        float reach=Float.isFinite(step)?1.49f*c(angle):0;
        float rise=Float.isFinite(step)?-.98f*Math.max(0,s(angle)):0;
        Vec heel=p(side*(fore?9.11f:8.22f),-1.74f+rise,(fore?-10.56f:11.07f)+reach);
        Vec sole=p(side*(fore?9.12f:8.31f),-.38f+rise,(fore?-11.58f:10.22f)+reach);
        Vec joint=knee(root,heel,p(side*.96f,-.22f,fore?.66f:-.61f),fore?7.30f:7.13f,fore?7.48f:7.00f);
        Vec first=joint.sub(root).unit(),second=heel.sub(joint).unit();
        out.add(loft(id,"muscular proximal limb",root,joint.add(first.mul(1.40f)),p(0,-1,.15f),fore?2.30f:2.64f,2.20f,
                .36f,.41f,.25f,10,12,1,.08f));
        out.add(loft(id+1,"angled support limb",joint.sub(second.mul(1.32f)),heel.add(second.mul(.49f)),p(.11f,-1,.14f),1.42f,1.52f,
                .39f,.50f,.16f,9,12,2,.05f));
        out.add(loft(id+2,"heel and foot pad",heel.add(p(0,-.49f,.78f)),sole.add(p(0,-.34f,-1.08f)),UP,1.89f,.58f,.29f,.38f,.02f,8,12,2,0));
        for(int j=0;j<4;j++){
            float delta=(j-1.5f)*.60f;
            Vec a=heel.add(p(delta*.96f,.76f,-.25f));
            Vec b=sole.add(p(delta,.333f,-1.31f+.13f*Math.abs(delta)));
            out.add(loft(id+3+j,"wide grounded toe",a,b,p(.27f,-.95f,.11f),.42f,.32f,.22f,.40f,.03f,5,8,6,0));
        }
        traces.add(new Leg(root,joint,heel,sole));
    }
    private static Vec tailPoint(int i,int j,float mode,double phase){
        float q=(i/30f)*1.16f-.13f;
        Vec c=tail(q,mode,phase);
        if(i==0||i==30)return c;
        float s=i/30f;
        float e=(float)(Math.pow(s,.24)*Math.pow(1-s,.71))*1.66f;
        float a=(j%14)*(float)(Math.PI*2/14);
        var line=tail(q+.01f,mode,phase).sub(tail(q-.01f,mode,phase)).unit();
        var up=UP.sub(line.mul(line.dot(UP))).unit();
        var side=line.cross(up).unit();
        return c.add(side.mul(s(a)*4.09f*e)).add(up.mul(c(a)*2.98f*e));
    }
    private static Unit tailSkin(float lift,double phase){
        List<Quad> faces=new ArrayList<>();
        for(int i=0;i<30;i++)for(int j=0;j<14;j++){
            Vec a=tailPoint(i,j,lift,phase),b=tailPoint(i,j+1,lift,phase),c=tailPoint(i+1,j+1,lift,phase),d=tailPoint(i+1,j,lift,phase);
            var t=tile(5);var uv=new Patch(t.u+2*(j/2),t.v+4*(i*4/30),2,4);
            if(i==0)faces.add(q(a,c,d,d,false,uv,28,5));
            else if(i==29)faces.add(q(a,b,c,c,false,uv,28,5));
            else faces.add(q(a,b,c,d,false,uv,28,5));
        }
        return new Unit(28,"continuous tapered tail",tail(.08f,lift,phase),List.copyOf(faces));
    }
    public static State sample(float age,float stand,float sip,boolean walk) {
        float step=walk?age*(float)(2*Math.PI/CYCLE):Float.NaN;
        double t=Float.isFinite(age)?age/(double)CYCLE:0;
        double ph=2*Math.PI*(t-Math.floor(t));float f=smooth(stand);
        var parts=new ArrayList<Unit>();var legs=new ArrayList<Leg>();var stones=new ArrayList<Plate>();
        var core=trunk(f);parts.add(core);
        Vec throat=body(-8.5f,f).add(p(0,1.05f,1f));
        Vec nape=p(.14f,-l(8.26f,17.20f,f),-14.33f-.65f*f);
        Vec forehead=p(.28f,-l(7.44f,17.51f,f),-18.82f-.31f*f);
        Vec muzzle=p(.21f,-l(5.54f,15.91f,f),-23.38f+.71f*f);
        float bow=smooth(sip)*(1-f);
        nape=nape.add(p(0,1.45f*bow,0));
        forehead=forehead.add(p(0,3.19f*bow,0));
        muzzle=muzzle.add(p(0,4.86f*bow,.37f*bow));
        Vec rearHead=nape.add(p(0,.87f,3.60f));
        Vec nt=nape.add(p(0,.2f,-2.15f)),hf=forehead.add(p(0,.25f,-1.70f)),mr=forehead.add(p(0,.83f,2.37f));
        Unit neck=loft(1,"connected thick rising neck",throat,nt,UP,4.26f,3.96f,.35f,.45f,.56f,12,14,1,.09f);
        Unit skull=loft(2,"blunt broad skull",hf,rearHead,UP,4.04f,2.99f,.32f,.46f,.11f,12,14,3,.076f);
        Unit nose=loft(3,"closed blunt muzzle",muzzle,mr,UP,2.97f,1.66f,.31f,.45f,.56f,9,12,3,.044f);
        parts.add(neck);parts.add(skull);parts.add(nose);
        for(int side:new int[]{-1,1}){
            int id=side==1?8:5;
            Vec pos=l(forehead,rearHead,.37f).add(p(side*3.41f,-.70f,-.12f));
            parts.add(loft(id,"dark yellow ordinary eye",pos.add(p(-side*.36f,.10f,.39f)),pos.add(p(side*.41f,-.05f,-.36f)),UP,
                .65f,.53f,.39f,.41f,.04f,7,10,4,0));
            parts.add(loft(id+1,"shale brow",pos.add(p(-side*.33f,-.75f,-1.23f)),pos.add(p(-side*.49f,-.88f,1.29f)),UP,1.18f,.62f,.39f,.41f,.21f,7,10,3,0));
        }
        parts.add(tailSkin(f,ph));
        int[] z={-7,-2,3,8,13};
        for(int i=0;i<z.length;i++){
            float q0=z[i];
            var long0=longitudinal(q0,f);
            Vec s=taperStone(q0,0,f);
            float span=3.24f-.12f*Math.abs(2-i)+.06f*c(i);
            parts.add(rock(100+i,0,i,0,s,UP,long0,span,2.13f+.075f*c(i*1.1),1.55f+.31f*s(i*.93),stones));
            for(int side:new int[]{-1,1}){
                float z0=q0+.35f*side;
                float a=side*1.05f;
                Vec n=p(.84f*side,-.54f,.05f);
                var mount=taperStone(z0,a,f);
                parts.add(rock((side<0?110:120)+i,side,i,0,mount,n,longitudinal(z0,f),
                    1.57f+.07f*c(i*.75),2.10f+.06f*s(i+.2),1.29f+.20f*c(i*1.92+.64),stones));
            }
        }
        for(int i=0;i<3;i++){
            float q=.215f+.16f*i;
            Vec a=tail(q,f,ph).add(p(0,-(2.36f-.33f*i),0));
            Vec ax=tail(q+.05f,f,ph).sub(tail(q-.05f,f,ph)).unit();
            parts.add(rock(140+i,2,i,28,a,UP,ax,1.72f-.24f*i,1.88f-.17f*i,1.15f-.15f*i,stones));
        }
        int lbase=parts.size();
        leg(true,-1,f,step,parts,legs);leg(true,1,f,step,parts,legs);leg(false,-1,f,step,parts,legs);leg(false,1,f,step,parts,legs);
        girdle(f,core,parts,stones);
        collar(neck,throat,nt,parts,stones);
        headTiles(skull,nose,hf,rearHead,muzzle,mr,parts,stones);
        for(int i=0;i<4;i++){
            Leg l=legs.get(i);
            Vec upper=l.knee().sub(l.hip()).unit(),lower=l.ankle().sub(l.knee()).unit();
            int side=i%2==0?-1:1;
            limbTile(320,i,parts.get(lbase+7*i),l.hip(),l.knee().add(upper.mul(1.40f)),p(side,.08f,-.20f),.25f,parts,stones);
            limbTile(350,i,parts.get(lbase+7*i+1),l.knee().sub(lower.mul(1.32f)),l.ankle().add(lower.mul(.49f)),p(side,.08f,-.20f),.16f,parts,stones);
        }
        return new State(List.copyOf(parts),List.copyOf(legs),List.copyOf(stones),forehead);
    }
    private static Vec taperStone(float z,float angle,float stand){
        var wall=shell(z,angle,stand);
        return l(wall,body(z,stand),.087f);
    }
}
