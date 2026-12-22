package cn.miststar;

import java.util.ArrayList;
import java.util.List;

/** Metres per model unit. Up +Y, forward -Z. */
final class DragonbirdGeometry {
    static final float SCALE=.059f;
    static final int ATLAS=128;
    record V(double x,double y,double z) {
        V add(V b){return v(x+b.x,y+b.y,z+b.z);}
        V sub(V b){return v(x-b.x,y-b.y,z-b.z);}
        V mul(double k){return v(x*k,y*k,z*k);}
        V cross(V b){return v(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x);}
        V unit(){return mul(1/Math.max(1e-9,Math.sqrt(x*x+y*y+z*z)));}
        V mix(V b,double t){return mul(1-t).add(b.mul(t));}
    }
    static V v(double x,double y,double z){return new V(x,y,z);}
    record Face(V a,V b,V c,V d,V normal,int tile) {}
    private final ArrayList<Face> faces=new ArrayList<>();
    private static final V X=v(1,0,0),Y=v(0,1,0),Z=v(0,0,1);
    private static final int[][] FACES={{1,0,2,3},{4,5,7,6},{0,4,6,2},{5,1,3,7},{0,1,5,4},{6,7,3,2}};
    private void box(int t,V center,V x,V y,V z) {
        var p=new V[8];
        for(int i=0;i<8;i++)p[i]=center.add(x.mul((i&1)-.5)).add(y.mul(((i>>1)&1)-.5)).add(z.mul(((i>>2)&1)-.5));
        for(var order:FACES) {
            var a=p[order[0]];var b=p[order[1]];var c=p[order[2]];var d=p[order[3]];
            faces.add(new Face(a,b,c,d,b.sub(a).cross(c.sub(a)).unit(),t));
        }
    }
    private void block(int t,double x,double y,double z,double w,double h,double d) {
        box(t,v(x,y,z),X.mul(w),Y.mul(h),Z.mul(d));
    }
    private void spar(int t,V a,V b,V up,double w,double h) {
        V axis=b.sub(a),x=up.cross(axis).unit(),y=axis.cross(x).unit();
        box(t,a.mix(b,.5),x.mul(w),y.mul(h),axis.mul(1.035));
    }
    private void trunk(double tilt){
        block(0,0,8.2,-.3,7,6.4,10);
        block(1,0,8.44,-5.4,5.6,5.25,5.6);
        block(2,0,8.15,5.65,5.75,5,6);
        block(3,0,9.55,-8.7,3.5,3.75,5.5);
        block(2,0,7.55,-7.35,3.9,2.2,4.5);
        block(4,0,10.45+tilt,-12.53,3.54,3.35,4.62);
        block(5,0,11.97+tilt,-12.2,2.55,.84,3.54);
        block(7,0,10.14+tilt,-15.26,1.91,1.07,1.72);
        block(8,0,9.87+tilt,-16.38,1.13,.76,1.12);
        block(9,0,9.44+tilt,-16.72,.65,.57,.5);
        for(int s:new int[]{-1,1}) {
            block(6,s*1.77,10.79+tilt,-13.66,.31,1.27,1.54);
            block(5,s*1.76,11.52+tilt,-13.43,.42,.34,1.92);
            block(3,s*1.71,9.95+tilt,-12.39,.49,.72,2.77);
        }
    }
    private void ring(double trim) {
        for(int row=0;row<2;row++)for(int i=0;i<16;i++){
            double angle=(i+row*.5)*Math.PI/8;
            double x=Math.sin(angle),y=Math.cos(angle);
            double longBack=row==0 && Math.min(i,16-i)<=1?(i==0?6.6:4.7):0;
            var a=v(3.05*x,8.3+2.9*y,row==0?3.45:1.75);
            var b=v((row==0?4.47:3.87)*x,8.3+(row==0?4.03:3.61)*y+longBack*(.19+.063*trim),
                    (row==0?8.39:5.96)+.43*Math.cos(angle*5)+longBack);
            spar(row==0?10+i%3:13+i%3,a,b,v(x,y,0),row==0?1.69:1.43,row==0?.49:.55);
        }
    }
    private void wing(int side,double f,double beat,double step,double trim) {
        double s=side,lift=Math.max(0,s*step)*(1-f);
        V a=v(s*2.55,8.57,-4.38);
        V elbow=v(s*4.36,7.22,-1.08).mix(v(s*9.22,9.26+beat*1.5,-.66),f);
        V wrist=v(s*5.1,4.93+lift*.64,-4.21).mix(v(s*15.68,9.03+beat*3,-3.43),f);
        V tip=v(s*5.85,1.96+lift,-7.25+s*step).mix(v(s*21.6,8.37+beat*4,-2.16),f);
        spar(1,a,elbow,Y,2.15,2.2);
        spar(3,elbow,wrist,Y,1.69,1.8);
        spar(4,wrist,tip,Y,1.31,1.36);
        V up=v(s,.12,0).mix(Y,f);
        for(int i=0;i<7;i++){
            double t=i/6.;
            V root=i<3?a.mix(elbow,i/3.):elbow.mix(wrist,(i-3)/4.);
            var end=root.add(v(s*(.7+t),1.36,6.2-t).mix(v(s*(1.2+t),-.44,7.6-t),f));
            spar(16+i%3,root,end,up,1.95,.72);
        }
        for(int i=0;i<8;i++) {
            double t=i/7.;
            V root=(i<4?elbow.mix(wrist,t*2):wrist.mix(tip,(t-.5)*2)).add(up.mul(.58));
            V end=root.add(v(s*(.42+t*.38),2.65+t*1.82,9.7+2*t).mix(v(s*(2.25+7.56*t),-.89+t*trim,8.15-3.46*t+trim*.89*t),f));
            spar(19+i%3,root,end,up,1.93,.43);
        }
        V palm=v(s*6.09,.79+lift,-8.15+s*step).mix(tip.add(v(s*.72,-.45,-.32)),f);
        spar(7,tip,palm,Y,.85,.89);
        claw(s,palm,f);
        var hip=v(s*1.83,6.85,2.08);
        var knee=v(s*2.82,3.31,4.82).mix(v(s*2.44,5.23,5.53),f);
        var ankle=v(s*3.63,.79+Math.max(0,-s*step),5.98-s*step).mix(v(s*2.81,4.65,10.21),f);
        spar(2,hip,knee,X,1.67,1.53);
        spar(7,knee,ankle,X,.8,.83);
        claw(s,ankle,f);
    }
    private void claw(double s,V palm,double f){
        for(int i=-1;i<=1;i++){
            var finger=palm.add(v(i*.48,-.51,-1.13+Math.abs(i)*.33+2.3*f));
            spar(8,palm,finger,Y,.326,.325);
            block(9,finger.x,finger.y-.1,finger.z,.31,.36,.52);
        }
    }
    static List<Face> frame(float flight,float phase,float stride){
        var b=new DragonbirdGeometry();
        double t=phase*Math.PI*2,flap=Math.sin(t),trim=Math.sin(t-.61);
        b.trunk(.15*trim);
        b.ring(trim);
        for(int i=-2;i<=2;i++)b.spar(22+Math.abs(i),v(.43*i,8.44,7.83),
                v(i*(.85+flight*.39),8.17+.48*trim,20.09-Math.abs(i)*.95),Y,1.49,.45);
        for(int s:new int[]{-1,1})b.wing(s,flight,flap,flap*stride,trim);
        return List.copyOf(b.faces);
    }
}
