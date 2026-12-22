package cn.miststar;

import java.util.*;

/** 第 999、1005、1013、1015、1021 章。+Y 向上，+Z 朝前，每格十六像素。返回实绘的两层几何，姿态与图鉴共用。 */
final class IrisRecordShape {
    private IrisRecordShape() {}
    record V(double x,double y,double z) {
        V add(V b) { return new V(x+b.x,y+b.y,z+b.z); }
        V sub(V b) { return new V(x-b.x,y-b.y,z-b.z); }
        V mul(double t) { return new V(x*t,y*t,z*t); }
        V cross(V b) { return new V(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x); }
        double length() { return Math.sqrt(x*x+y*y+z*z); }
        V unit() { return mul(1/length()); }
    }
    record Face(V a,V b,V c,V d,V normal,int mat,int w,int h) {}
    record Frame(List<Face> body,List<Face> skin,int soles) {}
    private static final V X=new V(1,0,0),Y=new V(0,1,0),Z=new V(0,0,1);
    private static final int DEEP=0,MUSCLE=1,BLUE=2,FROST=3,GEL=4,POOL=5,IRIS=6,PEARL=7,
            TAPE=8,WOVEN=9,CLASP=10,FRAME=11,GLOW=12,CLEAR=13,THIN=14,PAD=15;
    private final List<Face> body=new ArrayList<>(),skin=new ArrayList<>();
    private int soles;

    private void face(V center,V u,V v,int mat) {
        var set=(mat==GEL||mat==CLEAR||mat==THIN)?skin:body;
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
    static Frame frame(int phase) {
        var b=new IrisRecordShape();
        b.make(phase);
        return new Frame(List.copyOf(b.body),List.copyOf(b.skin),b.soles);
    }
    private void rotateEye(V p,double w,double h,double d,double angle,int mat) {
        double c=Math.cos(angle),s=Math.sin(angle);
        prism(p,new V(c*w*.5,s*w*.5,0),new V(-s*h*.5,c*h*.5,0),Z.mul(d*.5),mat);
    }
    private void make(int n) {
        // 九十六帧包括原地踏步，躯干收拢时横向展开
        double a=n*Math.PI/48,roll=Math.sin(a);
        double fold=ramp((n-43)/13.)*ramp((93-n)/15.);
        double step=ramp((n-21)/7.)*ramp((49-n)/7.);
        double swing=Math.sin((n-22)*Math.PI/13)*step;
        double sway=(.42*roll+.86*swing)*(1-fold);
        double belt=11.82-6.55*fold-.48*Math.abs(swing)+.22*Math.sin(a*2);
        double chest=belt+5.45-2.33*fold;
        double head=chest+6.45-1.89*fold;
        double hx=sway+.35*Math.sin(3*a),hz=1.05+1.19*fold;
        double turn=Math.toRadians(134*Math.sin(3*a));
        // 四个断开的测绘角限定历史记录，非肢体
        for(int s:new int[]{-1,1})for(int k:new int[]{-1,1}) {
            box(8*s,.175,k*6.6,2.13,.35,.4,FRAME);
            box(8.86*s,.175,k*5.63,.4,.35,2.35,FRAME);
            box(8.86*s,.73,k*6.6,.37,.97,.4,GLOW);
        }
        // 躯干的内肌束和承重支带，外层保留气孔
        double trunkH=8.85-3.45*fold,trunkW=6.24+4.21*fold;
        double ty=belt+2.7-1.81*fold;
        box(sway,ty,0,trunkW,trunkH,4.54+2.5*fold,MUSCLE);
        box(sway,ty,0,trunkW+1.22,trunkH+.7,5.88+2.46*fold,GEL);
        box(sway,chest,0,7.96+2.54*fold,4.65-1.23*fold,5.41+1.57*fold,BLUE);
        box(sway,chest,0,8.49+2.54*fold,4.86-1.08*fold,5.91+1.67*fold,THIN);
        box(sway,belt-.16,.15,7.58+3.97*fold,2.11,6.54+2.53*fold,WOVEN);
        box(sway,belt-.16,3.58+1.25*fold,2.31,1.51,.84,CLASP);
        double collar=chest+1.31-.75*fold;
        box(sway,collar,.28,7.69+1.54*fold,1.06,6.48+2.5*fold,TAPE);
        box(sway,collar+.56,.19,7.04+1.54*fold,.67,6.09+2.53*fold,CLASP);
        box(sway,collar-.2,3.66+1.24*fold,1.16,1.43,.43,GLOW);
        // 柔软而无毛的顶叶在放松时沉入肩部，瞳孔随纵向旋转露出不对称亮斑
        double skullW=8.02+2.25*fold,skullH=7.14-1.7*fold;
        box(hx,head-1,hz,skullW-1.51,skullH+1.4,5.59,BLUE);
        box(hx,head+.25,hz,skullW-2.88,skullH+1.96,5.17,MUSCLE);
        box(hx,head+.2,hz,skullW-.68,skullH+.32,6.42,POOL);
        box(hx,head+.21,hz,skullW+1.22,skullH+.51,6.98,THIN);
        box(hx,head+.23,hz,skullW-.77,skullH+2.22,6.34,CLEAR);
        for(int i:new int[]{-1,1}){
            box(hx+i*(3.21+.79*fold),head-1.26,hz+.42,2.22+fold,2.87,5.87,THIN);
            box(hx+i*(3.64+.98*fold),head-1.86,hz+.32,1.64+.53*fold,1.71,4.72,BLUE);
        }
        box(hx,head-2.36+.69*fold,hz+2.97,2.11,.39,1.12,DEEP);
        for(int s:new int[]{-1,1}) {
            double x=hx+s*(2.38+.38*fold),y=head+.31,z=hz+3.49;
            box(x,y,z,2.95,2.93,.78,DEEP);
            box(x,y,z+.43,2.64,2.7,.39,IRIS);
            rotateEye(new V(x,y,z+.71),1.09,2.23,.29,turn,POOL);
            rotateEye(new V(x-.65*Math.sin(turn),y+.65*Math.cos(turn),z+.94),.74,.72,.23,turn,PEARL);
            box(hx+s*(skullW*.5-.28),head-.93,hz+.12,1.55,2.77,3.08,GEL);
            // 支带连腰与肩，腹部仍能随实测轮廓横向扩展
            for (int side:new int[]{-1,1}) {
                var c=new V(sway+s*(3.22+.68*fold),collar,side*(2.87+1.26*fold));
                var b=new V(sway+s*(2.55+2.06*fold),belt,side*(3.01+1.31*fold));
                limb(c,b,1.05,.71,TAPE);
                box(b.x,b.y+.57,b.z,.95,.55,.85,CLASP);
            }
            double footY=.65+Math.max(0,s*swing)*1.35;
            double footZ=.67+s*swing*3.7+2.41*fold;
            double footX=s*(2.44+1.42*fold);
            V hip=new V(sway+s*(1.89+1.79*fold),belt-.6,.1);
            V knee=new V(sway*.45+s*(2.47+1.73*fold),belt*.48+.54+Math.max(0,s*swing),footZ*.53+1.72*fold);
            V ankle=new V(footX,footY+.24+.71*fold,footZ-.43);
            double legW=2.65+2.15*fold;
            if (fold<.93) {
                limb(hip,knee,legW,legW+.26,MUSCLE);
                limb(knee,ankle,legW-.34,legW-.1,BLUE);
                limb(hip,knee,legW+.54,legW+.74,GEL);
                limb(knee,ankle,legW+.28,legW+.41,THIN);
            } else {
                box(footX,2.54,footZ-1.51,4.54,3.74,5.16,MUSCLE);
                box(footX,2.51,footZ-1.34,4.91,3.93,5.51,GEL);
            }
            if (fold>.04) {
                double pooling=ramp((fold-.04)/.96);
                double side=footX+s*(.42+1.41*pooling);
                box(side,2.23+.62*(1-pooling),1.22,1.36+4.33*pooling,1.87+1.18*pooling,4.53+2.2*pooling,BLUE);
                box(side,1.51+.5*(1-pooling),1.26,1.48+6.02*pooling,1.87+.97*pooling,5.82+2.14*pooling,THIN);
                box(footX,1.11+.71*(1-pooling),-.77,2.37+3.4*pooling,1.77,3.59+2.75*pooling,POOL);
            }
            box(knee.x,knee.y,knee.z,legW+.41,1.28,legW+.63,BLUE);
            box(footX,footY,footZ,3.35+1.5*fold,1.3,4.5,PAD);
            box(footX,footY+.36,footZ+.82,3.54+1.55*fold,1.44,3.84,THIN);
            if (Math.abs(footY-.65)<1e-7) soles++;
            // 两条无骨手臂以曲线向内回收，末梢保持钝圆
            V shoulder=new V(sway+s*(4+2.41*fold),chest+.3,0);
            V elbow=new V(sway+s*(6.1+2.24*fold),chest-3.56+.85*fold,-.56-1.41*s*swing);
            V tip=new V(sway+s*(6.37-.92*fold),chest-7.76+4.04*fold+.44*roll,1.17+3.42*fold-s*swing*3.51);
            limb(shoulder,elbow,2.22,2.12,BLUE);
            limb(shoulder,elbow,2.8,2.76,THIN);
            limb(elbow,tip,1.91,2.03,MUSCLE);
            limb(elbow,tip,2.47,2.65,GEL);
            box(elbow.x,elbow.y,elbow.z,2.48,2.32,2.54,BLUE);
            box(tip.x,tip.y,tip.z,2.1,1.7,2.47,FROST);
            box(tip.x,tip.y-.21,tip.z+.2,2.47,1.98,2.63,CLEAR);
        }
    }
}
