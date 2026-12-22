package cn.miststar.client.model;

import java.util.ArrayList;
import java.util.List;

/** Display-space mesh. Model units, +Y up, head towards -Z. No world state or gameplay. */
public final class QuartzEdgeButterflyGeometry {
    private QuartzEdgeButterflyGeometry() {}
    public static final int ATLAS=256, TILE=12, STRIDE=21, MIST=440;
    public static final double LOOP=80;
    public record Point(double x,double y,double z) {
        public Point add(Point p){return new Point(x+p.x,y+p.y,z+p.z);}
        public Point sub(Point p){return new Point(x-p.x,y-p.y,z-p.z);}
        public Point mul(double t){return new Point(x*t,y*t,z*t);}
        public Point lerp(Point p,double t){return add(p.sub(this).mul(t));}
        public Point cross(Point p){return new Point(y*p.z-z*p.y,z*p.x-x*p.z,x*p.y-y*p.x);}
        public double dot(Point p){return x*p.x+y*p.y+z*p.z;}
        public Point unit(){return mul(1/Math.sqrt(dot(this)));}
        public Point roll(double a){
            double s=Math.sin(a),c=Math.cos(a);
            return new Point(c*x-s*y,s*x+c*y,z);
        }
    }
    public record Face(int side,String part,String material,int tile,Point a,Point b,Point c,Point d) {}
    public interface Surface {
        void draw(Face face, Point a,Point b,Point c,Point d,Point normal,int argb);
    }
    public static int u(int tile){return TILE*(tile%STRIDE)+1;}
    public static int v(int tile){return TILE*(tile/STRIDE)+1;}
    public static final List<Face> FACES = new Builder().make();
    private static final Point UP=new Point(0,1,0);
    private static final Point HAZE_BASE=new Point(0,0,0);
    private static final Face HAZE=new Face(0,"vapour","mist",MIST,HAZE_BASE,HAZE_BASE,HAZE_BASE,HAZE_BASE);
    private static final class Builder {
        private final List<Face> mesh=new ArrayList<>();
        void face(int side,String part,String material,Point a,Point b,Point c,Point d,Point inside){
            if (b.sub(a).cross(c.sub(a)).dot(a.sub(inside)) < 0){
                Point t=b;b=d;d=t;
            }
            mesh.add(new Face(side,part,material,mesh.size(),a,b,c,d));
        }
        // Each vane is a separate, double-bevelled quartz plate; narrow air gaps widen at the tips.
        void plate(int s,int i,double[] tip0,double[] tip1,double z0,double z1) {
            String id=(s<0?"L":"R")+i;
            double gap=(i==4 || i==5)?.038:.012;
            Point a=new Point(s*.48,0,z0),d=new Point(s*.48,0,z1);
            Point b=new Point(s*tip0[0],0,tip0[1]),c=new Point(s*tip1[0],0,tip1[1]);
            Point[] p={a,b.lerp(c,gap),c.lerp(b,gap),d};
            Point mid=a.add(b).add(c).add(d).mul(.25);
            for(int sign:new int[]{1,-1}){
                Point[] cut=new Point[4];
                for(int k=0;k<4;k++)cut[k]=p[k].lerp(mid,.16).add(new Point(0,sign*(.11+.024*(i%3)),0));
                face(s,id,(sign>0?"face":"back")+i,cut[0],cut[1],cut[2],cut[3],mid);
                for(int k=0;k<4;k++){
                    int j=(k+1)%4;
                    face(s,id,"rim"+k,p[k],p[j],cut[j],cut[k],mid);
                }
            }
        }
        // Octagonal thorax and segmented abdomen, centred along Z.
        void body(){
            double[][] spec={{-2.86,.18,.23},{-2.39,.71,.65},{-1.77,.73,.67},{-1.52,.52,.52},
                {-1.10,.91,.80},{.8,.88,.85},{1.29,.56,.51},{1.69,.65,.61},{2.66,.45,.39},{3.7,.12,.12}};
            Point[] old=null;
            for(int k=0;k<spec.length;k++){
                double[] f=spec[k];
                Point[] ring=new Point[8];
                for(int i=0;i<8;i++){
                    double angle=(2*i+1)*Math.PI/8;
                    ring[i]=new Point(f[1]*Math.cos(angle),f[2]*Math.sin(angle),f[0]);
                }
                Point mid=new Point(0,0,k==0?0:(spec[k-1][0]+spec[k][0])*.5);
                if(old!=null)for(int i=0;i<8;i++){
                    int j=(i+1)%8;
                    face(0,"core","core"+k,old[i],old[j],ring[j],ring[i],mid);
                }
                if(k==0 || k==spec.length-1)
                    for(int i=1;i<7;i+=2)face(0,"core","end",ring[0],ring[i],ring[i+1],ring[i+2],mid);
                old=ring;
            }
        }
        void crystal(String id,String mat,Point a,Point b,double r,double q){
            Point n=b.sub(a).unit(),h=n.cross(new Point(0,1,0)).unit(),w=h.cross(n);
            Point mid=a.lerp(b,.5);
            Point[] start=new Point[4],end=new Point[4];
            Point[] dirs={h,w,h.mul(-1),w.mul(-1)};
            for(int i=0;i<4;i++){start[i]=a.add(dirs[i].mul(r));end[i]=b.add(dirs[i].mul(q));}
            for(int i=0;i<4;i++){
                int j=(i+1)%4;
                face(0,id,mat,start[i],start[j],end[j],end[i],mid);
            }
            face(0,id,mat,start[0],start[1],start[2],start[3],mid);
            face(0,id,mat,end[0],end[1],end[2],end[3],mid);
        }
        List<Face> make(){
            body();
            double[][] contour={{5.4,-5.85},{9.35,-7.05},{9,-4.12},{8.12,-2.35},{8.3,-.7},{5.5,.19},
                {6.91,2.08},{5.36,3.24},{4.12,5.36},{2.01,3.73}};
            double[] root={-1.05,-.84,-.63,-.42,-.21,0,.22,.43,.62,.82};
            for(int s:new int[]{-1,1}){
                for(int i=0;i<9;i++)plate(s,i,contour[i],contour[i+1],root[i],root[i+1]);
                crystal("eye"+s,"eye",new Point(.43*s,.09,-2.03),new Point(.67*s,.16,-2.46),.295,.221);
                Point elbow=new Point(.92*s,.59,-3.55);
                crystal("shaft"+s,"stem",new Point(.32*s,.31,-2.22),elbow,.11,.095);
                crystal("tip"+s,"tip",elbow,new Point(1.83*s,.8,-4.16),.18,.057);
            }
            if(mesh.size()>=MIST)throw new IllegalStateException("atlas exhausted");
            return List.copyOf(mesh);
        }
    }
    /** The entity supplies translation. The wing roots remain fixed for each strike. */
    public record Pose(double beat,double bank,Point shift){
        public Point place(Point p,int side){
            if(side!=0){
                Point pivot=new Point(side*.48,0,0);
                p=p.sub(pivot).roll(side*beat).add(pivot);
            }
            return p.roll(bank).add(shift);
        }
    }
    public static Pose pose(double ticks,boolean laying){
        if (laying) return new Pose(.93+.025*Math.sin(.42*ticks),0,new Point(0,0,0));
        double t=2*Math.PI*(ticks%LOOP)/LOOP;
        double phase=16*t+.58*Math.sin(2*t);
        return new Pose(.22+(.67+.145*Math.sin(2*t))*Math.sin(phase),
            .23*Math.sin(t),new Point(0,0,0));
    }
    public static void draw(double ticks,boolean laying,Surface out){
        Pose p=pose(ticks,laying);
        for(Face f:FACES){
            Point a=p.place(f.a,f.side),b=p.place(f.b,f.side),c=p.place(f.c,f.side),d=p.place(f.d,f.side);
            out.draw(f,a,b,c,d,b.sub(a).cross(d.sub(a)).unit(),0xffffffff);
        }
    }
    public static Point gap(double tick,int side) {
        return pose(tick,false).place(new Point(side*3.35,0,.108),side);
    }
}
