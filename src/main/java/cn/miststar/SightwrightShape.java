package cn.miststar;

import java.util.*;

/** 第 339 章。+Y 向上，+Z 朝前，每格十六像素。返回实绘的两层几何，姿态与图鉴共用。 */
final class SightwrightShape {
    private SightwrightShape() {}
    record V(double x,double y,double z) {
        V add(V b) { return new V(x+b.x,y+b.y,z+b.z); }
        V sub(V b) { return new V(x-b.x,y-b.y,z-b.z); }
        V mul(double t) { return new V(x*t,y*t,z*t); }
        V cross(V b) { return new V(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x); }
        double length() { return Math.sqrt(x*x+y*y+z*z); }
        V unit() { return mul(1/length()); }
    }
    record Face(V a,V b,V c,V d,V normal,int mat,int w,int h) {}
    record Frame(List<Face> body,List<Face> skin,int marks) {}
    static final int HOP=16,WORK=24;
    private static final V X=new V(1,0,0),Y=new V(0,1,0),Z=new V(0,0,1);
    private static final int TEAL=0,BELLY=1,INK=2,BRIGHT=3,FILM=4,VEIN=5,EYE=6,EDGE=7,
            PLUM=8,AMBER=9,LIME=10,BLUE=11,ROOT=12,CLEAR=13,THIN=14,SOLE=15;
    private final List<Face> body=new ArrayList<>(),skin=new ArrayList<>();
    private int marks;

    private void face(V center,V u,V v,int mat) {
        var set=(mat==FILM||mat==CLEAR||mat==THIN)?skin:body;
        int w=Math.clamp(Math.round(2*u.length()),1,16),h=Math.clamp(Math.round(2*v.length()),1,16);
        set.add(new Face(center.sub(u).sub(v),center.add(u).sub(v),center.add(u).add(v),center.sub(u).add(v),
                u.cross(v).unit(),mat,w,h));
    }
    private void prism(V p,V x,V y,V z,int mat) {
        for (int s:new int[]{1,-1}) {
            face(p.add(x.mul(s)),z.mul(-s),y,mat);
            face(p.add(y.mul(s)),x,z.mul(-s),mat);
            face(p.add(z.mul(s)),x.mul(s),y,mat);
        }
    }
    private void box(double x,double y,double z,double w,double h,double d,int mat) {
        prism(new V(x,y,z),X.mul(w*.5),Y.mul(h*.5),Z.mul(d*.5),mat);
    }
    private void limb(V a,V b,double width,double depth,int mat) {
        V y=b.sub(a).unit(),x=y.cross(Math.abs(y.z)>.91?X:Z).unit(),z=x.cross(y);
        prism(a.add(b).mul(.5),x.mul(width*.5),b.sub(a).mul(.5).add(y.mul(.13)),z.mul(depth*.5),mat);
    }
    private static double ramp(double t) {
        double u=Math.max(0,Math.min(1,t));
        return u*u*(3-2*u);
    }
    static Frame frame(int index) {
        var mesh=new SightwrightShape();
        mesh.make(index);
        return new Frame(List.copyOf(mesh.body),List.copyOf(mesh.skin),mesh.marks);
    }
    // 0–15 呼吸，16–23 收足，24–144 托膜、扫印、消散、收须。
    private void make(int frame) {
        boolean airborne=frame>=HOP && frame<WORK;
        double t=frame-WORK;
        double pulse=t<0 && !airborne?.24*Math.sin(frame*Math.PI/8):0;
        double tuck=airborne?(frame-HOP+1)/8.:0;
        double lift=ramp(t/16)*ramp((120-t)/12),sweep=ramp((t-15)/34);
        double working=lift*ramp((84-t)/27);
        double y=15.7+pulse-.84*lift-.6*tuck;
        // 体柱采用逐级收束的横截面，背囊下根嵌在体柱后侧。
        box(0,y+.05,2.35,8,10.5,6,TEAL);
        box(0,y-.32,2.35,6.24,12,4.75,BELLY);
        box(0,y-.44,5.25,6.45,7,2.25,BELLY);
        box(0,y-4.75,.7,7.2,2.85,5.9,INK);
        box(0,y-2.1,-.42,8.65,5.24,5.12,TEAL);
        box(0,y+4.4,3.22,6.8,2.66,4.86,TEAL);
        box(0,y+3.2,5.98,5.8,2.32,1.41,INK);
        for (int s:new int[]{-1,1}) {
            box(2.18*s,y+3.08,6.64,1.36,1.38,.79,EYE);
            box(1.94*s,y+3.41,7.06,.57,.54,.25,EDGE);
            box(2.34*s,y+4.34,6.02,2.17,.52,1.88,BRIGHT);
            box(3.5*s,y+.45,4.22,1.7,4.5,2.8,BRIGHT);
        }
        double sac=y+3.9+.44*pulse-.78*tuck;
        box(0,sac,-3.7,8.5,10.75,7.42,TEAL);
        box(0,sac+1.36,-4.32,7.52,6.37,8.24,ROOT);
        box(0,sac+5.03,-3.67,6.43,2.35,5.82,BRIGHT);
        box(0,sac-.25,-7.6,6.55,7.48,2.23,VEIN);
        box(0,sac-.25,-8.92,6.83,7.7,.26,CLEAR);
        box(0,sac-4.23,-5.38,7.55,2.22,5.3,INK);
        for (int s:new int[]{-1,1}) {
            box(4.35*s,sac-.18,-3.9,1.31,7.76,6.03,VEIN);
            box(5.13*s,sac-.18,-3.9,.21,7.91,6.19,THIN);
            box(4.2*s,sac+3.81,-3.78,1.77,1.55,6.63,BRIGHT);
            box(4.19*s,sac-4.1,-4.25,1.55,1.85,5.7,ROOT);
            box(3.73*s,sac+.6,-7.35,1.13,6.35,2.43,BRIGHT);
            for (int j=0;j<3;j++) {
                // 三对软足交错着地。跳起时前后足向内翻，足垫不穿地。
                int k=j-1;
                double spread=(9.78-2.79*Math.abs(k))*(1-.29*tuck);
                double fz=(7.16-2.3*tuck)*k+.29,fy=.59+(2.3+.45*k)*tuck;
                var a=new V(s*(2.76-.33*Math.abs(k)),y-4.69,k*2.05+.47);
                var b=new V(s*(7.38-2.22*Math.abs(k)+.55*tuck),8.57+pulse+.5*k+.56*tuck,k*5.85+.45);
                var c=new V(s*(spread-.43),3.81+.52*k+1.13*tuck,fz-.79);
                var d=new V(s*spread,fy,fz);
                limb(a,b,1.85,1.81,TEAL);
                limb(b,c,1.43,1.48,BELLY);
                limb(c,d,1.13,1.2,INK);
                box(b.x,b.y,b.z,1.91,1.88,1.93,BRIGHT);
                box(d.x,d.y,d.z,1.75,1.18,2.32,SOLE);
                box(d.x,d.y-.24,d.z+.94,1.67,.7,1.7,BRIGHT);
            }
            // 辅助肢托住两边膜角。
            double panelY=9.5+3.62*lift;
            var wrist=new V(s*(5.3-.72*lift),panelY,8.82+1.04*lift);
            var elbow=new V(s*(6.61+.5*lift),y-3.12,6.22);
            limb(new V(s*3.18,y-.5,3.84),elbow,1.24,1.25,TEAL);
            limb(elbow,wrist,.87,.87,BRIGHT);
            box(wrist.x,wrist.y,wrist.z,1.03,.91,1.32,EDGE);
            // 两侧各二根背肢由肩后生出，末端各分出两股触须。
            for(int j=0;j<2;j++) {
                var base=new V(s*(3.35+j*.48),sac+3.21-5.46*j,-1.81);
                var knuckle=new V(s*(6.12+1.6*j+1.12*working),sac+3.32-4.13*j+.92*working,-.42+2.1*working);
                var tip=new V(s*(6.29+1.68*j),y+3.09-4.5*j+working*2.35,4.39+2.2*working);
                limb(base,knuckle,1.33,1.32,ROOT);
                limb(knuckle,tip,.97,1.06,TEAL);
                box(tip.x,tip.y,tip.z,1.18,1.25,1.3,BRIGHT);
                for(int k=0;k<2;k++) {
                    int col=(s<0?3:4)+s*(2*j+k);
                    var end=new V((1-working)*(tip.x+s*(k-.5)*1.34)+working*(col-3.5),
                            (1-working)*(tip.y-1.88-k*1.1+pulse*s)+working*(16.57-sweep*5.98),
                            (1-working)*(tip.z+1.97-.28*k)+working*9.72);
                    var fork=new V(tip.x+s*(k-.5)*1.1-working*s*(1.41-.82*j),
                            tip.y-.6+.62*k+.2*pulse,tip.z+1.25);
                    limb(tip,fork,.49,.49,EDGE);
                    limb(fork,end,.38,.37,BRIGHT);
                    box(end.x,end.y,end.z,.51,.56,.47,AMBER+(col%3));
                }
            }
        }
        if (t>=9 && t<113) {
            double mid=9.5+3.62*lift,h=6.78;
            box(0,mid+.44,9.99,8.8,h,.22,FILM);
            for (int j:new int[]{-1,1}) box(0,mid+.44+h*.5*j,9.99,8.96,.25,.31,EDGE);
            for (int i=0;i<8;i++) for(int j=0;j<6;j++) {
                int v=(i*13+j*7+i*j*3+11)%29;
                if (t<16 || j>sweep*6 || v%5==0 || t>=56+v*1.77) continue;
                box(i-3.5,mid+2.94-j,10.16,.83,.82,.09,PLUM+v%4);
                marks++;
            }
        }
    }
}
