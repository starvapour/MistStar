package cn.miststar;

import java.util.*;

/** 第 1355–1360 章，湿舱中招呼同族的普通攸海人。+Y 向上，+Z 朝前，每格十六像素。返回实绘的两层几何，姿态与图鉴共用。 */
final class YouhaiShape {
    private YouhaiShape() {}
    record V(double x,double y,double z) {
        V add(V b) { return new V(x+b.x,y+b.y,z+b.z); }
        V sub(V b) { return new V(x-b.x,y-b.y,z-b.z); }
        V mul(double t) { return new V(x*t,y*t,z*t); }
        V cross(V b) { return new V(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x); }
        double length() { return Math.sqrt(x*x+y*y+z*z); }
        V unit() { return mul(1/length()); }
    }
    record Face(V a,V b,V c,V d,V normal,int mat,int w,int h) {}
    record Frame(List<Face> body,List<Face> skin,int bodyFaces) {}
    private static final V X=new V(1,0,0),Y=new V(0,1,0),Z=new V(0,0,1);
    static final int DARK=0,RIM=1,COPPER=2,DUSK=3,WATER=4,SCUTE=5,HIDE=6,BELLY=7,
            PUPIL=8,IRIS=9,GLINT=10,EDGE=11,KNOT=12,GLASS=13,WEB=14,ROSE=15;
    private final List<Face> body=new ArrayList<>(),skin=new ArrayList<>();


    private void face(V center,V u,V v,int mat) {
        var set=(mat==WATER||mat==GLASS||mat==WEB)?skin:body;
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
    private void sheet(V a,V b,V c,V d,int mat,boolean twoSided) {
        V n=b.sub(a).cross(d.sub(a));
        if (n.length()<.0001) return;
        int w=Math.clamp(Math.round(b.sub(a).length()),1,16);
        int h=Math.clamp(Math.round(d.sub(a).length()),1,16);
        skin.add(new Face(a,b,c,d,n.unit(),mat,w,h));
        if(twoSided)skin.add(new Face(d,c,b,a,n.unit().mul(-1),mat,w,h));
    }
    static Frame frame(int key) {
        var b=new YouhaiShape();
        int motion=key/24;
        double t=(key%24)*Math.PI/12;
        double wave=motion==1?Math.pow(Math.sin(t*.5),.8):0;
        double startled=motion==2?Math.min(1,Math.min((key%24)/4.,(23-key%24)/5.)):0;
        b.swim(t,wave,startled);
        int bodyFaces=b.body.size();
        b.vessel(t);
        return new Frame(List.copyOf(b.body),List.copyOf(b.skin),bodyFaces);
    }

    // 扁平的身体与略内凹的两对眼。六条触手为匿名个体的取舍，未使用漩涡神的臂数。
    private void swim(double t,double wave,double recoil) {
        boolean shy=recoil>.35;
        double y=15.35+Math.sin(t)*.62-2.35*recoil;
        double z=.9+Math.cos(t)*.55-recoil;
        box(0,y,z,10.4,4.8,7.4,SCUTE);
        box(0,y+.45,z-3.75,8.2,3.9,3.9,DUSK);
        box(0,y+.14,z-5.71,5.24,2.74,1.47,SCUTE);
        box(0,y-.16,z-6.47,3.93,1.46,.74,HIDE);
        box(0,y+2.45,z-.6,7.2,1.35,6.1,HIDE);
        box(0,y-2.35,z+.16,8.1,1.56,6.3,BELLY);
        box(0,y-1.2,z+3.78,6.85,1.48,1.66,HIDE);
        box(0,y-.95,z+4.44,2.5,1.2,.68,BELLY);
        box(0,y-1.06,z+4.82,1.35,.48,.26,DUSK);
        box(0,y+1,z+3.85,1.3,1.8,.73,EDGE);
        for(int s:new int[]{-1,1}) {
            for(int fin=0;fin<3;fin++) {
                double span=fin==1?1.34:.98;
                double xo=s*(3.6-fin*1.44);
                double yo=2.08-fin*.15;
                limb(new V(xo,y+yo,z-3.6),new V(xo*.84,y+yo+.42+Math.sin(t+fin)*.41,z-5.32-fin*.82),span,.68,fin==1?EDGE:HIDE);
            }
            box(5.04*s,y+.3,z-.36,1.84,3.3,5.35,HIDE);
            box(4.85*s,y-.8,z+2.31,1.76,1.9,1.8,EDGE);
            for(int i=0;i<3;i++) {
                box(5.97*s,y+.2+.23*i,z-.23-i, .24,1.29,.51,DUSK);
                box((3.75-.78*i)*s,y+2.86,z+1.9-1.59*i,.87,.52,1.22,EDGE);
            }
            // 眼窝的上、外侧缘高于彩色虹膜，内眼为可见光大眼，外侧为较小的暗视眼。
            box(2.35*s,y+.91,z+3.5,3.3,3.24,1.47,DUSK);
            box(2.35*s,y+2.51,z+3.74,3.54,.76,1.86,SCUTE);
            box(3.94*s,y+.82,z+3.52,.61,2.65,1.89,HIDE);
            box(2.27*s,y+.9,z+4.24,2.45,2.31,.42,IRIS);
            box(2.12*s,y+.89,z+4.5,1.22,1.86,.22,PUPIL);
            box(2.12*s-.33,y+1.48,z+4.64,.57,.54,.14,GLINT);
            box(4.84*s,y+1.09,z+2.89,1.62,1.7,1.65,DUSK);
            box(4.83*s,y+1.12,z+3.68,1.08,1.04,.39,PUPIL);
            box(4.62*s,y+1.39,z+3.92,.48,.49,.18,GLINT);
            box(5.66*s,y+1.18,z+2.95,.22,1.02,1.04,PUPIL);
            double show=Math.min(1,wave*(s==1?1.52:.88));
            V[] hub=new V[3],mid=new V[3],tip=new V[3];
            for(int k=0;k<3;k++) {
                double a=t+.91*k+s*.55;
                double arc=Math.sin(a),fin=Math.cos(a);
                double curl=recoil;
                hub[k]=new V((k==0?3.68:4.38)*s,y-.96,z+2.55-3.28*k);
                mid[k]=switch(k) {
                    case 0 -> new V(s*(6.4+1.15*show-.5*curl),y-2.8+show*5+.46*arc,z+4.2-.52*show);
                    case 1 -> new V(s*(8.15+.47*arc-1.05*curl),y-2.5+.84*fin,z-.72);
                    default -> new V(s*(5.8+.43*fin-.5*curl),y-1.52+.82*arc,z-6.66);
                };
                tip[k]=switch(k) {
                    case 0 -> new V(s*(6.05+1.36*arc+1.19*show-1.8*curl),y-6.45+12.5*show+.73*fin,z+6.2-1.3*show-1.1*curl);
                    case 1 -> new V(s*(10.49+.68*fin-3.2*curl),y-4.05+1.0*arc-1.76*curl,z-3.33+.61*fin);
                    default -> new V(s*(4.66+1.23*arc-.8*curl),y-1.76+1.5*fin-2.4*curl,z-10.65+.5*arc+2.3*curl);
                };
                var bend=mid[k].add(tip[k].sub(mid[k]).mul(.62)).add(new V(s*.43,.4*arc,.31*fin));
                limb(hub[k],mid[k],2.01,1.9,SCUTE);
                limb(mid[k],bend,1.46,1.36,HIDE);
                limb(bend,tip[k],1.04,.96,EDGE);
                var bead=tip[k];
                int light=wave>.12 && Math.cos(3*t+.72*k+s*.54)>.04?ROSE:KNOT;
                double r=(k==0?1.84:1.39)*(shy?.74:1);
                box(bead.x,bead.y,bead.z,r,r,r,shy?HIDE:light);
                box(bead.x-.18,bead.y+.16,bead.z+r*.5,r*.47,r*.58,.29,shy?DUSK:(light==ROSE?KNOT:ROSE));
            }
            for(int i=0;i<2;i++) {
                var a=mid[i].add(tip[i].sub(mid[i]).mul(.41));
                var b=mid[i+1].add(tip[i+1].sub(mid[i+1]).mul(.33));
                sheet(hub[i],a,b,hub[i+1],WEB,true);
            }
        }
    }
    private static V rim(int i,double r,double y) {
        double a=(i+.5)*Math.PI/4;
        return new V(Math.sin(a)*r,y,Math.cos(a)*r);
    }
    private void vessel(double t) {
        // 八棱矮舱，薄窗、水线与液面不占地形。环带与圆角底脚均在碰撞范围内。
        for(int i=0;i<8;i++) {
            for(int side:new int[]{0,1}) {
                double h=side==0?1.55:26.4;
                V a=rim(i,13.85,h),b=rim(i+1,13.85,h);
                V z=a.add(b).unit();
                prism(a.add(b).mul(.5),b.sub(a).mul(.52),Y.mul(.7),z.mul(.73),side==1?RIM:DARK);
                prism(a.add(b).mul(.5).add(Y.mul(side==0?.76:-.76)),b.sub(a).mul(.51),Y.mul(.16),z.mul(.53),COPPER);
                prism(a.add(b).mul(.5).add(z.mul(.76)),b.sub(a).mul(.11),Y.mul(.35),z.mul(.19),side==0?RIM:GLINT);
            }
            V v=rim(i,13.8,0);
            box(v.x,1.16,v.z,1.65,2.32,1.65,RIM);
            box(v.x,26.53,v.z,1.43,1.56,1.43,DARK);
            if (i==1 || i==2 || i==5 || i==6) {
                box(v.x,14,v.z,.52,23.46,.52,RIM);
                for(int n=0;n<3;n++)box(v.x,4+n*8,v.z,.82,.61,.82,COPPER);
            }
            sheet(rim(i,13.66,2),rim(i+1,13.66,2),rim(i+1,13.66,26),rim(i,13.66,26),GLASS,false);
            sheet(rim(i,13.48,23.65),rim(i+1,13.48,23.65),rim(i+1,13.48,24.18),rim(i,13.48,24.18),WATER,true);
            sheet(rim(i,13.48,23.9),rim(i+1,13.48,23.9),rim(i+1,.05,23.9),rim(i,.05,23.9),WATER,true);
            for(int j=0;j<2;j++){
                var lo=rim(i,13.66,j==0?1.8:26.1);var hi=rim(i+1,13.66,lo.y);
                sheet(lo,hi,rim(i+1,.05,lo.y),rim(i,.05,lo.y),GLASS,true);
            }
        }
        for(int i=0;i<8;i++) {
            double h=3.34+((t/(2*Math.PI)+.151*i)%1)*19.67;
            var v=rim(i,11.4+Math.sin(t+i)*.39,h);
            double d=i%3==0?.61:.37;
            box(v.x,v.y,v.z,d,d,d,GLINT);
        }
    }
}
