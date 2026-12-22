package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import static java.lang.Math.*;

// 吸附盘为原点，局部 Y 轴朝下
public final class BranchstreamerGeometry {
    private BranchstreamerGeometry() {}

    public static final int ATLAS=64,PERIOD=80;
    public static final float SCALE=.5f;
    private static final double[] LENGTH={2.1,3.3,3.2,3.4,3.3,3.2,2.9,2.0};
    private static final double[] WIDTH={1.35,2.2,1.65,1.35,1.16,1.02,.87,.68};
    private static final double[] DEPTH={1.15,1.54,1.26,1.1,1,.9,.78,.62};

    public record Vec(double x,double y,double z) {
        Vec plus(Vec b) { return new Vec(x+b.x,y+b.y,z+b.z); }
        Vec minus(Vec b) { return new Vec(x-b.x,y-b.y,z-b.z); }
        Vec times(double t) { return new Vec(x*t,y*t,z*t); }
        Vec cross(Vec b) { return new Vec(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x); }
        Vec normal() { return times(1/sqrt(x*x+y*y+z*z)); }
    }
    public record Point(Vec p,float u,float v) {}
    public record Face(Point a,Point b,Point c,Point d) {}
    private record Joint(Vec origin,Vec x,Vec y,Vec z) {
        Vec point(double u,double v,double w) {
            return origin.plus(x.times(u)).plus(y.times(v)).plus(z.times(w));
        }
        Joint move(double u,double v,double w) {
            return new Joint(point(u,v,w),x,y,z);
        }
        Joint roll(double a) {
            return new Joint(origin,x.times(cos(a)).plus(z.times(sin(a))),y,z.times(cos(a)).minus(x.times(sin(a))));
        }
    }
    private record Tile(int u,int v,int w,int h) {
        Point point(Vec p,boolean right,boolean bottom) {
            float x=right?u+w-.01f:u+.01f;
            float y=bottom?v+h-.01f:v+.01f;
            return new Point(p,x/ATLAS,y/ATLAS);
        }
        Face quad(Vec a,Vec b,Vec c,Vec d,boolean mirror) {
            return new Face(point(a,mirror,false),point(b,mirror,true),point(c,!mirror,true),point(d,!mirror,false));
        }
    }
    private record Skin(Tile front,Tile back,Tile side,Tile top,Tile bottom) {}

    private static Skin skin(int v,int w,int h) {
        return new Skin(new Tile(1,v,w,h),new Tile(5,v,w,h),new Tile(9,v,1,h),new Tile(11,v,w,1),new Tile(15,v,w,1));
    }

    private static void box(List<Face> faces,Joint j,double w,double h,double d,Skin skin,boolean mirror) {
        var a=j.point(-w/2,-h/2,-d/2);
        var b=j.point(-w/2, h/2,-d/2);
        var c=j.point( w/2, h/2,-d/2);
        var e=j.point( w/2,-h/2,-d/2);
        var f=j.point(-w/2,-h/2, d/2);
        var g=j.point(-w/2, h/2, d/2);
        var k=j.point( w/2, h/2, d/2);
        var l=j.point( w/2,-h/2, d/2);
        faces.add(skin.front.quad(a,b,c,e,mirror));
        faces.add(skin.back.quad(l,k,g,f,!mirror));
        faces.add(skin.side.quad(f,g,b,a,false));
        faces.add(skin.side.quad(e,c,k,l,false));
        faces.add(skin.top.quad(f,a,e,l,mirror));
        faces.add(skin.bottom.quad(b,g,k,c,mirror));
    }

    // 每片膜翼用三段折面兜风，靠身一段最宽，外两段逐级收短并向背面翻
    private static void wing(List<Face> faces,Joint joint,int pair,int side,double phase,double wind) {
        double pulse=phase*3-1.52*pair+.38*side;
        double flex=wind*(.22*sin(pulse)+.12*sin(phase*5-2.3*pair+side));
        double flare=(pair==0?.83:pair==1?1:.72);
        int u=19+7*pair,v=side>0?1:12;
        var hinge=joint.move(side*(pair==0?.46:.25),0,0);
        for (int i=0;i<3;i++) {
            double fold=i==0?.30+flex:i==1?-.18+1.45*flex:-.68+1.95*flex;
            double span=(i==0?1.75:.92)*flare;
            double height=(6-2*i)*(pair==0?.91:pair==1?1:.95);
            var plane=hinge.roll(side*fold);
            var center=plane.move(side*span/2,i*(pair==2?-.30:.32),0);
            int offset=i==0?0:i+1;
            int w=i==0?2:1;
            var skin=new Skin(new Tile(u+offset,v+i,w,6-2*i),new Tile(u+offset+22,v+i,w,6-2*i),
                    new Tile(u,25+i,1,6-2*i),new Tile(u+offset,33,w,1),new Tile(u+offset,35,w,1));
            box(faces,center,span+.055,height,.42-.075*i,skin,side<0);
            hinge=plane.move(side*span,0,0);
        }
    }

    public static List<Face> mesh(float age,float wind) {
        var faces=new ArrayList<Face>(180);
        double phase=2*PI*(age%PERIOD)/PERIOD;
        var grip=new Joint(new Vec(0,0,0),new Vec(1,0,0),new Vec(0,1,0),new Vec(0,0,1));
        box(faces,grip.move(0,.36,0),2.55,.72,1.86,skin(26,3,1),false);
        box(faces,grip.move(0,.94,0),1.86,.62,1.46,skin(28,2,1),false);

        var pivot=grip.point(0,1,0);
        var previous=grip;
        for (int i=0;i<LENGTH.length;i++) {
            // 固定节长，让两股错相的波从吸附端一直传到尾尖
            double t=(i+.5)/LENGTH.length;
            double wave=2*phase-7*t+.35;
            double bend=wind*(.29*sin(wave)+.09*t*sin(4*phase-9*t));
            double sway=(.17+.4*(wind-1))*sin(phase)+.18*wind*cos(wave-.65);
            double twist=wind*t*(1.22*sin(phase-3.1*t+1.4)+.35*sin(wave));
            var y=new Vec(sin(bend)*cos(sway),cos(bend)*cos(sway),sin(sway));
            var x=new Vec(cos(bend),-sin(bend),0);
            var j=new Joint(pivot,x,y,x.cross(y)).roll(twist);
            box(faces,j.move(0,LENGTH[i]/2,0),WIDTH[i],LENGTH[i]+.21,DEPTH[i],skin(1+3*i,i<3?2:1,3),false);
            if (i==1) for (int s:new int[]{-1,1})
                box(faces,j.move(s*.68,1.40,-.84),.73,.86,.44,skin(30,2,2),s<0);
            if (i==2 || i==4 || i==6) {
                var along=previous.y.plus(j.y).normal();
                var outer=previous.x.plus(j.x);
                var normal=outer.cross(along).normal();
                var root=new Joint(pivot,along.cross(normal),along,normal);
                wing(faces,root,i/2-1,-1,phase,wind);
                wing(faces,root,i/2-1,1,phase,wind);
            }
            previous=j;
            pivot=j.point(0,LENGTH[i],0);
        }
        return List.copyOf(faces);
    }
}
