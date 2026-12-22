package cn.miststar;

import java.util.*;
import cn.miststar.RoamingReef.Form;

/** Roaming Reef colonies. -Z forward, +Y down. */
public final class RoamingReefGeometry {
    private RoamingReefGeometry(){}
    public static final int ATLAS=256, CYCLE=112, B=11;
    public static final float SCALE=.92f;
    public static final String TEXTURE="miststar:textures/entity/roaming_reef.png";
    public record Vec(float x,float y,float z){
        public Vec plus(Vec p){return new Vec(x+p.x,y+p.y,z+p.z);}
        public Vec sub(Vec p){return new Vec(x-p.x,y-p.y,z-p.z);}
        public Vec mul(float d){return new Vec(x*d,y*d,z*d);}
        public Vec cross(Vec p){return new Vec(y*p.z-z*p.y,z*p.x-x*p.z,x*p.y-y*p.x);}
        public float dot(Vec p){return x*p.x+y*p.y+z*p.z;}
        public Vec unit(){return mul(1/(float)Math.sqrt(dot(this)));}
    }
    public record Cell(int x,int y,int z){}
    public enum Shade { SKIN, CHALK, PORE, LIP }
    public record Face(Vec a,Vec b,Vec c,Vec d,Shade tag,int tint,int direction,int squares){
        public Vec normal(){return b.sub(a).cross(d.sub(a)).unit();}
    }
    public record Pose(Vec shift,float pitch,float yaw,float roll){}
    public static final List<Cell> OFFSETS=List.of(new Cell(1,0,0),new Cell(-1,0,0),new Cell(0,1,0),new Cell(0,-1,0),new Cell(0,0,1),new Cell(0,0,-1));
    private static Cell add(Cell p,Cell q){return new Cell(p.x+q.x,p.y+q.y,p.z+q.z);}
    private static double ell(double x,double y,double z,double a,double b,double c,double sx,double sy,double sz){
        return ((x-a)/sx)*((x-a)/sx)+((y-b)/sy)*((y-b)/sy)+((z-c)/sz)*((z-c)/sz);
    }
    private static double square(double x){return x*x;}
    private static double scale(double a,double x,double y,double z){
        return a+.093*(Math.sin(x*.94+z*.36)*Math.cos(y*.92-.36)+.56*Math.cos(z*1.12+x*.45));
    }
    public static boolean envelope(double x,double y,double z){
        double a=x+.5,b=y+.5,c=z+.5;
        double limit=scale(1,x,y,z);
        return ell(a,b,c,-1,.2,-.45,7.75,5.6,6.65)<limit
            ||ell(a,b,c,-4.75,-2.47,1.75,3.4,4.15,3.85)<limit
            ||ell(a,b,c,3.6,-1.36,-2.98,4.37,3.68,3.6)<limit
            ||ell(a,b,c,2.87,2.9,3.12,4.6,3.12,3.97)<limit
            ||ell(a,b,c,-3.92,2.5,-3.9,3.71,2.93,3.48)<limit
            ||ell(a,b,c,4.5,.93,-.81,3.71,3.4,4.18)<limit
            ||ell(a,b,c,-1.36,-4.9,-3.7,2.15,1.97,2.3)<limit;
    }
    public static int channel(double x,double y,double z){
        double a=x+.5,b=y+.5,c=z+.5;
        // The major opening runs fore/aft; the secondary opening cuts across near the crown.
        double cx=-2.45+.18*c+.22*Math.sin(c*.75), cy=1.08+.14*c;
        double rx=2.03+.24*Math.cos(c*.73)+.18*Math.sin(c*.4);
        double ry=1.94+.23*Math.sin(c*.76+.36);
        if(square((a-cx)/rx)+square((b-cy)/ry)<1.03)return 1;
        double cz=.12+.31*a+.48*Math.sin(.53*a+.3),yy=-2.68-.10*a+.35*Math.sin(.4*a-.5);
        if(square((c-cz)/(1.58+.17*Math.sin(.72*a)))+square((b-yy)/(1.66+.21*Math.cos(.85*a)))<1.12)return 2;
        // A narrower high lateral opening gives a second distinct window, not paired eyeholes.
        double side=3.3+.13*c+.14*Math.sin(c*.52),bound=-2.23+.13*c+.17*Math.cos(c*.7);
        if(square((a-side)/(1.31+.13*Math.cos(c*.91)))+square((b-bound)/(1.35+.14*Math.cos(c*.84)))<1.1)return 8;
        // A smaller crooked rear scallop and weathered pores do not impose rows or symmetry.
        if(ell(a,b,c,4.65,2.55,1.85,1.67,1.85,3.28)<1.0 && c>-.65)return 3;
        if(ell(a,b,c,-5.98,-2.91,-3.15,2.13,1.58,1.67)<1.0)return 4;
        if(ell(a,b,c,2.63,-4.43,3.35,1.65,2.1,1.91)<1.0)return 5;
        if(ell(a,b,c,-4.13,3.89,5.45,2.54,1.34,1.87)<1.0)return 6;
        if(ell(a,b,c,.68,4.65,-4.72,1.55,1.8,1.84)<1.0)return 7;
        return 0;
    }
    private static boolean crust(Form form,double x,double y,double z) {
        double a=x+.5,b=y+.5,c=z+.5,k=scale(1,x,y,z);
        return switch(form) {
            case MOUND -> envelope(x,y,z);
            // 层层错开的宽檐与细腰状底座
            case TABLE -> ell(a,b,c,-1,-2,.5,9.25,2.45,7.6)<k
                    || ell(a,b,c,2.6,1,-1.1,7.65,1.83,6.2)<k
                    || ell(a,b,c,-2.4,2.6,1.2,5.3,3,4.5)<k
                    || ell(a,b,c,3.8,-3.9,-2.2,3.9,2.4,4.8)<k
                    || ell(a,b,c,-5.4,-3.8,2.9,3.6,1.6,3.2)<k;
            // 裂隙将两片高耸礁冠分开，较低的次峰向海面斜伸
            case TWIN -> ell(a,b,c,0,3,.5,8.9,4.35,6.6)<k
                    || ell(a,b,c,-4.8-.15*b,-3,-1.8,3.35,6.7,3.7)<k
                    || ell(a,b,c,-6.5,-4,1.7,2.8,3.3,2.9)<k
                    || ell(a,b,c,4.7-.15*b,-1.6,2.5,3.65,5.8,4.3)<k
                    || ell(a,b,c,4.4,-1,-3.1,3.15,3.45,3.17)<k;
            // 海蚀拱廊的两端低垂，顶部留出可辨认的横向脊线
            case ARCH -> ell(a,b,c,0,-3.6,.2,8.75,3.13,5.55)<k
                    || ell(a,b,c,-5.7,.9,1.6,4.4,5.6,4.75)<k
                    || ell(a,b,c,-5.8,-1.6,-2.1,3.8,4.25,3.6)<k
                    || ell(a,b,c,5.6,1.8,-1.7,4.62,5.4,5.48)<k
                    || ell(a,b,c,5.6,-1,2.6,3.6,3.1,3.6)<k;
        };
    }

    private static int opening(Form form,double x,double y,double z) {
        double a=x+.5,b=y+.5,c=z+.5;
        if (form==Form.ARCH) {
            if (b>1 && Math.abs(a-.07*c)<3.6 || square((a-.07*c)/3.63)+square((b-1)/3.2)<1) return 9;
            if (square((a-6)/1.42)+square((b-3)/1.67)<1) return 1;
        }
        if (form==Form.TWIN && square((a+4.1)/1.28)+square((b+5.8)/1.63)<1) return 3;
        if (form==Form.TABLE && square((a+.32*b)/1.47)+square((c-3)/1.4)<1) return 5;
        // 从底部通入主孔的排水支道，保留大小不同的真实开口
        if (b>.4 && (square(a+2.6+.12*b)+square(c-1.1)<.92
                || square(a-4.4)+square(c-1.7+.15*b)<.72)) return 10;
        if (a<-.5 && square(b-1.6+.12*a)+square(c+2.75)<.68) return 11;
        return channel(x,y,z);
    }

    private static Set<Cell> reef(Form form,int density){
        Set<Cell> l=new HashSet<>();
        int r=B*density;
        for(int x=-r;x<r;x++)for(int y=-r;y<r;y++)for(int z=-r;z<r;z++){
            double a=(x+.5)/density-.5,b=(y+.5)/density-.5,c=(z+.5)/density-.5;
            if(crust(form,a,b,c)&&opening(form,a,b,c)==0)l.add(new Cell(x,y,z));
        }
        // 从连通分量中取主体，滤去孔道边缘被切离的浮块
        Set<Cell> body=Set.of();
        Deque<Cell> q=new ArrayDeque<>();
        while (!l.isEmpty()) {
            var seed=l.iterator().next();
            var connected=new HashSet<Cell>();
            l.remove(seed);
            q.add(seed);
            while (!q.isEmpty()) {
                var a=q.pop();
                connected.add(a);
                for (var b:OFFSETS) {
                    var c=add(a,b);
                    if (l.remove(c)) q.add(c);
                }
            }
            if (connected.size()>body.size()) body=connected;
        }
        return Set.copyOf(body);
    }
    private static Shade shade(Form form,Cell near,int density){
        double x=(near.x+.5)/density-.5,y=(near.y+.5)/density-.5,z=(near.z+.5)/density-.5;
        if(opening(form,x,y,z)!=0 && crust(form,x,y,z)){
            // 断口与管腔露出同一白色骨架，深层孔道呈冷色
            return Math.abs(x)+Math.abs(z)+Math.abs(y)*.76<6.5 ? Shade.PORE : Shade.CHALK;
        }
        if(x+.52*y>3.6 && z< -1.2 && y>1+Math.sin(x+z)*.8)return Shade.CHALK;
        return Shade.SKIN;
    }
    private record Layer(int axis,int plane,int side,Shade shade){}
    private static Vec point(int a,int k,int x,int y,int density){
        return (a==0?new Vec(k,x,y):a==1?new Vec(x,k,y):new Vec(x,y,k)).mul(1f/density);
    }
    private static List<Face> build(Form form,Set<Cell> cells,int density){
        int r=B*density;
        Map<Layer,boolean[][]> groups=new TreeMap<>(Comparator.comparingInt(Layer::axis).thenComparingInt(Layer::plane)
                .thenComparingInt(Layer::side).thenComparing(Layer::shade));
        for(var s:cells){
            int[] v={s.x,s.y,s.z};
            for(int i=0;i<6;i++){
                var d=add(s,OFFSETS.get(i));
                if(cells.contains(d))continue;
                int axis=i/2,plane=v[axis]+(i%2==0?1:0),u=axis==0?s.y:s.x,w=axis==2?s.y:s.z;
                var layer=new Layer(axis,plane,i,shade(form,d,density));
                groups.computeIfAbsent(layer,j->new boolean[2*r][2*r])[w+r][u+r]=true;
            }
        }
        List<Face> out=new ArrayList<>();
        for(var e:groups.entrySet()){
            var k=e.getKey();var m=e.getValue();
            for(int y=0;y<2*r;y++)for(int x=0;x<2*r;x++)if(m[y][x]){
                int w=1,h=1;
                while(x+w<2*r&&m[y][x+w]&&w<4*density)w++;
                outer:while(y+h<2*r&&h<4*density){
                    for(int i=x;i<x+w;i++)if(!m[y+h][i])break outer;
                    h++;
                }
                for(int j=y;j<y+h;j++)Arrays.fill(m[j],x,x+w,false);
                Vec a=point(k.axis,k.plane,x-r,y-r,density),b=point(k.axis,k.plane,x+w-r,y-r,density);
                Vec c=point(k.axis,k.plane,x+w-r,y+h-r,density),d=point(k.axis,k.plane,x-r,y+h-r,density);
                var normal=OFFSETS.get(k.side);
                Vec v=new Vec(normal.x,normal.y,normal.z);
                if(b.sub(a).cross(d.sub(a)).dot(v)<0){Vec p=b;b=d;d=p;}
                out.add(new Face(a,b,c,d,k.shade,form.ordinal(),k.side,w*h));
            }
        }
        if(density==2)clusters(out,form);
        return List.copyOf(out);
    }

    // 成簇的短管有独立外壁、白色唇缘及凹下的内壁，底面由原礁皮封住
    private static void tube(List<Face> out,Face base,Vec origin,Vec u,Vec v,float radius,float height){
        var n=base.normal();
        var outer=new Vec[4];var top=new Vec[4];var inner=new Vec[4];var foot=new Vec[4];
        for(int i=0;i<4;i++){
            var corner=u.mul(i==1||i==2?radius:-radius).plus(v.mul(i>=2?radius:-radius));
            outer[i]=origin.plus(corner);
            top[i]=outer[i].plus(n.mul(height));
            foot[i]=origin.plus(corner.mul(.6f));
            inner[i]=foot[i].plus(n.mul(height));
        }
        for(int i=0;i<4;i++){
            int j=(i+1)%4;
            out.add(new Face(outer[i],outer[j],top[j],top[i],Shade.SKIN,base.tint,-1,1));
            out.add(new Face(top[i],top[j],inner[j],inner[i],Shade.LIP,base.tint,-1,1));
            out.add(new Face(inner[i],inner[j],foot[j],foot[i],Shade.PORE,base.tint,-1,1));
        }
    }
    private static void clusters(List<Face> out,Form form){
        var sites=new ArrayList<Face>();
        for(var f:out)if(f.tag==Shade.SKIN && f.direction!=2 && f.squares>=6)sites.add(f);
        Collections.shuffle(sites,new Random(2086+form.ordinal()));
        for(int i=0;i<Math.min(12,sites.size());i++){
            var f=sites.get(i);
            var u=f.b.sub(f.a).unit();var v=f.d.sub(f.a).unit();
            var center=f.a.plus(f.c).mul(.5f);
            if(f.b.sub(f.a).dot(u)<f.d.sub(f.a).dot(v)){
                var old=u;u=v;v=old.mul(-1);
            }
            float h=.44f+(i%4)*.13f;
            tube(out,f,center.plus(u.mul(-.23f)),u,v,.19f,h);
            tube(out,f,center.plus(u.mul(.19f)),u,v,.16f,h*.68f);
            if(f.b.sub(f.a).dot(f.b.sub(f.a))>=1 && f.d.sub(f.a).dot(f.d.sub(f.a))>=1)
                tube(out,f,center.plus(v.mul(.35f)),u,v,.12f,h*.48f);
        }
    }

    record Model(List<Face> faces,List<Face> distant,float diameter,float height,float center) {}
    private static final Map<Form,Model> MODELS=new EnumMap<>(Form.class);
    static {
        // 大型近景每轴加密一倍，小型及远景沿用原采样间距
        for (Form form:Form.values()) {
            var cells=reef(form,2);
            int low=B*2,high=-B*2;
            double radius=0;
            for (Cell v:cells) {
                low=Math.min(low,v.y);
                high=Math.max(high,v.y+1);
                radius=Math.max(radius,Math.hypot(Math.abs(v.x+.5)+.5,Math.abs(v.z+.5)+.5));
            }
            MODELS.put(form,new Model(build(form,cells,2),build(form,reef(form,1),1),
                    (float)(radius*SCALE/16),(high-low)*SCALE/32,(low+high)*SCALE/64));
        }
    }
    static Model model(Form form) { return MODELS.get(form); }
    /** Gentle wind-down/free drifting pose in an isolated viewer. Does not move any world object. */
    public static Pose pose(float ticks,float amount){
        float f=Float.isFinite(amount)?Math.max(0,Math.min(1,amount)):0;
        double t=Float.isFinite(ticks)?((ticks%CYCLE+CYCLE)%CYCLE)/CYCLE*2*Math.PI:0;
        return new Pose(new Vec(f*.37f*(float)Math.sin(t),f*(.81f*(float)Math.sin(t)+.25f*(float)Math.sin(2*t)),f*.37f*(float)(Math.cos(t)-1)),
            f*(.14f*(float)Math.sin(t+.27)+.09f*(float)Math.sin(2*t)),f*.38f*(float)Math.sin(t),
            f*(.13f*(float)Math.sin(t-.35)));
    }
}
