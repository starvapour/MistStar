package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Purely visual closed geometry for a large fictional crab. +Y down, -Z forward. */
public final class AncientDrillCrabGeometry {
    private AncientDrillCrabGeometry(){}
    public static final int ATLAS=128,CYCLE=64;
    public static final float SCALE=6.35f, WORLD_SCALE=.258f;
    public static final String TEXTURE="miststar:textures/entity/ancient_drill_crab.png";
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
    public record State(List<Unit> skin,List<Leg> legs){
        public List<Quad> faces(){return skin.stream().flatMap(u->u.mesh.stream()).toList();}
    }
    private static final Vec UP=new Vec(0,-1,0);
    private static Vec p(float x,float y,float z){return new Vec(x,y,z);}
    private static float s(double a){return (float)Math.sin(a);}
    private static float c(double a){return (float)Math.cos(a);}
    private static float l(float a,float b,float t){return a+(b-a)*t;}
    private static Vec l(Vec a,Vec b,float t){return a.mul(1-t).add(b.mul(t));}
    private static float cl(float f){return Float.isFinite(f)?Math.max(0,Math.min(1,f)):0;}
    private static Patch tile(int k){return new Patch(62+16*((k-1)%4),84+18*((k-1)/4),14,16);}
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
    public record Leg(int index,Vec hip,Vec knee,Vec ankle,Vec toe,boolean stance){}
    private static final int SAMPLES=34,CHECKS=12;
    private static final float GROUND=8.36f;
    private static Vec carapace(float r,float t,boolean upper) {
        float scallop=1+.027f*c(10*t+.42)+.036f*c(2*t-.12)+.018f*s(5*t);
        float a=14.16f*r*c(t)*scallop,b=9.76f*r*s(t)*(1+.031f*c(8*t))+.22f*r*s(2*t);
        float d=(float)Math.pow(Math.max(0,1-r*r),.7);
        float y=(upper?-1.15f-5.19f*d:1.07f+1.53f*d)+.24f*r*s(6*t+.4)+.34f*r*r*s(t);
        if(r<=0)return upper?p(0,-6.34f,0):p(0,2.60f,0);
        return p(a,y,b);
    }
    private static Patch shellTex(int j,int k,int art) {
        if(art==0)return new Patch(3+3*j,4+k*4,3,4);
        return new Patch(3+3*j,(art==6?56:68)+Math.min(1,k/6)*6,3,6);
    }
    private static Unit shell() {
        var g=new ArrayList<Quad>();
        for(int j=0;j<SAMPLES;j++){
            float a=j*(float)(2*Math.PI/SAMPLES),b=((j+1)%SAMPLES)*(float)(2*Math.PI/SAMPLES);
            for(boolean top:new boolean[]{true,false}){
                int art=top?0:6;
                for(int r=0;r<CHECKS;r++){
                    float f=r/(float)CHECKS,k=(r+1)/(float)CHECKS;
                    Vec h=carapace(f,a,top),i=carapace(k,a,top),l=carapace(k,b,top),m=carapace(f,b,top);
                    var uv=shellTex(j,r,art);
                    if(r==0)g.add(q(h,i,l,l,!top,uv,0,art));
                    else g.add(q(h,i,l,m,!top,uv,0,art));
                }
            }
            var uv=shellTex(j,0,7);
            g.add(q(carapace(1,a,true),carapace(1,a,false),carapace(1,b,false),carapace(1,b,true),
              false,uv,0,7));
        }
        return new Unit(0,"wide, hard, scalloped dorsal shell",p(0,-1,0),List.copyOf(g));
    }
    private static float approximateShellTop(float x,float z){
        float s0=(x/14.2f)*(x/14.2f)+(z/9.7f)*(z/9.7f);
        return -1.15f-5.19f*(float)Math.pow(Math.max(0,1-s0),.7);
    }
    private static Unit relief(int id,float x,float z,int flavor) {
        float blunt=.13f*s(flavor*2.4f);
        Vec from=p(x-.13f,approximateShellTop(x-.13f,z+.90f)+1.04f,z+.90f);
        Vec to=p(x+.17f*s(flavor),approximateShellTop(x,z)-2.01f-.26f*c(flavor*.84f),z-.75f+blunt);
        return loft(id,"raised lance-shaped organic shell ornament",from,to,p(0,0,-1),
            .35f+.07f*s(flavor*1.72f),.40f,.36f,.64f,.02f,7,10,2,.065f);
    }
    static final int TERMINAL_RINGS=26,TERMINAL_SIDES=28; // only visual tessellation
    private static Unit terminal(int id,Vec from,Vec to,int leg) {
        Vec axis=to.sub(from).unit(),u=p(0,0,1).sub(axis.mul(axis.z())).unit(),v=axis.cross(u).unit();
        int row=TERMINAL_RINGS,n=TERMINAL_SIDES;var out=new ArrayList<Quad>();
        Vec[][] tube=new Vec[row+1][n];
        float vertical=(float)Math.hypot(u.y(),v.y());
        for(int i=0;i<=row;i++){
            float t=i/(float)row;
            Vec center=l(from,to,t);
            // An ordinary curved biological fold, built into the closed skin. It does not rotate.
            double sweep=(1.37*t+.106*leg+.11*Math.sin(t*3.5))*2*Math.PI;
            float emergence=(float)(Math.pow(Math.sin(Math.PI*t),.64));
            float base=(float)Math.pow(s(Math.PI*t),.40f)*(.83f-.27f*t);
            float floorRadius=(to.y()-center.y()-.012f)/Math.max(.02f,vertical);
            for(int j=0;j<n;j++){
                if(i==0||i==row){tube[i][j]=i==0?from:to;continue;}
                double a=j*2*Math.PI/n;
                float shoulder=(float)Math.pow(Math.max(0,(c(a-sweep)+.30f)/1.30f),3.6f);
                float pucker=.96f+.065f*c(a*2+t*2.1f);
                float folded=base*(pucker+(.90f*shoulder-.075f)*emergence);
                float r=Math.min(folded,Math.max(.012f,floorRadius));
                tube[i][j]=center.add(u.mul(c(a)*r)).add(v.mul(s(a)*r*.87f));
            }
        }
        for(int i=0;i<row;i++)for(int j=0;j<n;j++){
            Vec a=tube[i][j],b=tube[i][(j+1)%n],c=tube[i+1][(j+1)%n],d=tube[i+1][j];
            // Reuse the old terminal island; adjacent parts retain byte-identical UV coordinates.
            var uv=new Patch(3+(j/2)*4,84+(i/2)*3,4,3);
            if(i==0)out.add(q(a,c,d,d,false,uv,id,8));
            else if(i==row-1)out.add(q(a,b,c,c,false,uv,id,8));
            else out.add(q(a,b,c,d,false,uv,id,8));
        }
        return new Unit(id,"closed terminal with one organic coiling relief",from,List.copyOf(out));
    }
    private static Unit member(int id,String name,Vec a,Vec b,float rad,int art) {
        return loft(id,name,a,b,UP,rad,.92f*rad,.29f,.39f,.11f,10,10,art,.04f);
    }
    private static Leg addLeg(List<Unit> m,int j,int side,double t,float stride) {
        int id=60+(side>0?24:0)+j*5;
        float startZ=-6.82f+4.35f*j;
        float hipX=new float[]{9.52f,12.12f,12.44f,10.30f}[j];
        float reach=new float[]{28.42f,31.52f,30.40f,27.94f}[j];
        double ph=t+(j%2)*.5+(side<0?.5:0)+.05*(j/2);
        ph-=Math.floor(ph);
        boolean grounded=stride==0||ph<.58;
        float u=grounded?(float)(ph/.58):(float)((ph-.58)/.42);
        float rise=grounded?0:stride*3.52f*s(Math.PI*u);
        float fore=(u-.5f)*3.24f*(grounded?1:-1)*stride;
        Vec toe=p((reach+(grounded?0:.46f*rise))*side,GROUND-rise,startZ*1.91f+fore);
        Vec hip=p(hipX*side,.06f,startZ);
        Vec knee=p((18.48f+(j==0||j==3?-1.23f:.54f)+.15f*rise)*side,
             -2.98f+.44f*j-rise*.28f,startZ*1.45f+fore*.45f);
        Vec ankle=p((reach-2.90f+.22f*rise)*side,4.08f-rise,startZ*1.87f+fore*.87f);
        Vec upperRoot=hip.sub(knee.sub(hip).unit().mul(1.22f));
        Vec upperEnd=knee.add(knee.sub(hip).unit().mul(.82f));
        m.add(member(id,"fine upper biological leg",upperRoot,upperEnd,1.02f,3));
        m.add(member(id+1,"rounded biological knee",knee.sub(ankle.sub(knee).unit().mul(.96f)),
          knee.add(ankle.sub(knee).unit().mul(1.28f)),.91f,4));
        m.add(member(id+2,"long slender distal biological leg",knee.sub(ankle.sub(knee).unit().mul(.67f)),
          ankle.add(ankle.sub(knee).unit().mul(.94f)),.79f,3));
        m.add(member(id+3,"small rounded ankle shell",ankle.sub(toe.sub(ankle).unit().mul(1.18f)),
          ankle.add(toe.sub(ankle).unit().mul(1.06f)),.69f,4));
        m.add(terminal(id+4,ankle.sub(toe.sub(ankle).unit().mul(.66f)),toe,j));
        return new Leg(side<0?j:j+4,hip,knee,ankle,toe,grounded);
    }
    /** Local pose only, with an alternating stance and an optional visual pace sample. No world effects. */
    public static State sample(float age,float pace){
        double raw=Float.isFinite(age)?age/(double)CYCLE:0;
        double t=raw-Math.floor(raw);
        List<Unit> all=new ArrayList<>();List<Leg> legs=new ArrayList<>();
        all.add(shell());
        all.add(loft(1,"broad ventral head shell",p(0,.13f,-11.68f),p(0,.59f,-4.07f),UP,
              3.79f,1.62f,.31f,.62f,.09f,12,14,1,.06f));
        for(int j=0;j<2;j++){
            int sign=j==0?-1:1;
            all.add(loft(2+j,"low lateral eye",p(2.07f*sign,-.25f,-8.82f),p(2.23f*sign,-.52f,-10.24f),
                UP,.51f,.49f,.31f,.46f,.03f,8,10,5,.025f));
        }
        int id=4;
        for(int r=0;r<5;r++)for(int k=0;k<7;k++){
            float x=(k-3)*2.93f+.27f*s((r+1)*5+k*3);
            float z=(r-2)*2.64f+.32f*c(r*3+k*1.2f);
            if(x*x/(12.2f*12.2f)+z*z/(7.22f*7.22f)>.98f)continue;
            all.add(relief(id++,x,z,r*7+k));
        }
        for(int s:new int[]{-1,1})for(int j=0;j<4;j++)legs.add(addLeg(all,j,s,t,cl(pace)));
        return new State(List.copyOf(all),List.copyOf(legs));
    }
}
