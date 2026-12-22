package cn.miststar;

import java.util.*;
import static java.lang.Math.*;

/** Dorsal view is -Z, forehead points to +Z, 16 units per block */
final class OceanStarShape {
    record V(double x,double y,double z) {
        V add(V p){return new V(x+p.x,y+p.y,z+p.z);}
        V sub(V p){return new V(x-p.x,y-p.y,z-p.z);}
        V mul(double k){return new V(k*x,k*y,k*z);}
        V cross(V p){return new V(y*p.z-z*p.y,z*p.x-x*p.z,x*p.y-y*p.x);}
        V unit(){return mul(1/sqrt(x*x+y*y+z*z));}
    }
    record Face(V a,V b,V c,V d,int argb,int span) {
        V normal(){return b.sub(a).cross(d.sub(a)).unit();}
        int tile(){
            return switch(argb&0xffffff){
                case BASALT,INK,ASH -> 1;
                case HORN,SPUR,LINING -> 2;
                case PEARL,FAWN,EYE -> 3;
                case HINGE,SOFT -> 4;
                case SEAL,FROST -> 5;
                case BROW,RIM -> 6;
                default -> 0;
            };
        }
    }
    static final V X=new V(1,0,0),Y=new V(0,1,0),Z=new V(0,0,1);
    private static final int INK=0x171723,BASALT=0x292b39,ASH=0x454854,FLINT=0x636872,STEEL=0x858c98,
            RIM=0xaab2b8,BROW=0xbec6ca,HINGE=0x4f4347,SOFT=0x826d5c,HORN=0x968372,SPUR=0xd7c5a0,
            LINING=0xc4a687,EYE=0xcd7737,PEARL=0xffe8b4,FAWN=0xfbbf61,SEAL=0x36586f,FROST=0x84d5dc;
    private final List<Face> faces=new ArrayList<>();
    private double t,breath,sway,spin,gesture;
    private int state;
    private V shift(V a,V b,double step){return a.add(b.sub(a).mul(step));}
    private V fold(V a,V b){return shift(a,b,t);}
    static List<Face> frame(int pose,int beat,boolean aperture){
        var m=new OceanStarShape();
        m.state=switch(pose){case 7,8->1;case 9,10->2;default->pose;};
        m.gesture=pose>=7?(pose%2==1?.34:.68):1;
        m.breath=sin(beat*PI/6);
        m.sway=cos(beat*PI/6);
        m.spin=pose==6?beat*PI/6:0;
        m.t=pose>=4&&pose<=6?(pose-3)/3.:0;
        m.body();
        for(int s:new int[]{-1,1}) {
            m.shell(s);
            m.leg(s);
            m.arm(s);
        }
        m.head();
        m.ground();
        if(aperture)m.seam();
        return List.copyOf(m.faces);
    }
    private void solid(V center,V a,V b,V c,int tint,int span) {
        V[] p=new V[8];
        for(int k=0;k<8;k++) p[k]=center.add(a.mul((k&1)==0?-.5:.5)).add(b.mul((k&2)==0?-.5:.5)).add(c.mul((k&4)==0?-.5:.5));
        quad(p[4],p[5],p[7],p[6],tint,span);
        quad(p[1],p[0],p[2],p[3],tint,span);
        quad(p[5],p[1],p[3],p[7],tint,span);
        quad(p[0],p[4],p[6],p[2],tint,span);
        quad(p[6],p[7],p[3],p[2],tint,span);
        quad(p[0],p[1],p[5],p[4],tint,span);
    }
    private void quad(V a,V b,V c,V d,int tint,int span) {
        faces.add(new Face(a,b,c,d,0xff000000|tint,span));
    }
    private void box(V center,double w,double h,double l,int tint) {
        solid(center,X.mul(w),Y.mul(h),Z.mul(l),tint,w+h+l>4?4:1);
    }
    private void link(V a,V b,double w,double h,int tint) {
        V axis=b.sub(a),z=axis.unit();
        V x=(abs(z.y)<.88?Y:X).cross(z).unit(),y=z.cross(x);
        solid(a.add(b).mul(.5),x.mul(w),y.mul(h),axis.add(z.mul(.085)),tint,w+h>1.35?3:w+h>.62?2:1);
    }

    private V p(double x,double y,double z){
        return new V(x,y+(1-t)*breath*.095,z);
    }
    private void body(){
        // A flexible ribbed waist joins two heavier chitin sections
        box(p(0,10.2,-.8),9.25,6.7,7.7,BASALT);
        box(p(0,14.6,-.5),10.6,5.6,8.7,ASH);
        box(p(0,17.15,-.9),12,2.7,7.6,BASALT);
        for(int i=0;i<4;i++){
            double y=8.25+i*2.22;
            double z=i<2?3.1+.49*i:3.95;
            double w=6.3+i*.82;
            box(p(0,y,z),w,2.22,1.8,i==3?STEEL:FLINT);
            box(p(0,y+.84,z+.96),w-.35,.46,.31,i==3?BROW:STEEL);
            box(p(0,y-.17,z+1.05),1.55,1.36,.63,ASH);
            for(int s:new int[]{-1,1}) {
                box(p((w/2+.21)*s,y+.12,z-1.14),1.95,1.79,2.62,i%2==0?ASH:BASALT);
                box(p((w/2+.64)*s,y+.3,z+.18),.94,.57,.39,HORN);
            }
        }
    }
    // Two rows of overlapping valves fan from the spine around the tucked body.
    private void shell(int s){
        for(int i=0;i<8;i++) {
            double f=(i-3.5)/3.5;
            double theta=PI+f*(1.43+1.31*t)+.014*breath*(1-t);
            double c=cos(theta),h=sin(theta);
            V n=new V(0,h,c),b=new V(0,c,-h);
            double radius=7.16+3.62*t+(.76+1.28*(1-t))*abs(f);
            double height=13.96-2.48*t;
            V pivot=p(0,height,0).add(n.mul(radius));
            double width=5.05-1.14*abs(f)+.45*t;
            double stride=4.03+4.66*t;
            V base=pivot.add(X.mul(s*(width*.5+.19)));
            solid(base.add(n.mul(-.62)),X.mul(width+.29),b.mul(stride+.33),n.mul(1.6),BASALT,4);
            solid(base,X.mul(width),b.mul(stride),n.mul(1.22),i%3==0?STEEL:FLINT,4);
            solid(base.add(n.mul(.68)).add(b.mul(-stride*.3)),X.mul(width-.18),b.mul(.87),n.mul(.29),i%3==0?RIM:STEEL,3);
            solid(base.add(n.mul(.76)).add(X.mul(.23*s)),X.mul(width*(.29+.19*abs(f))),b.mul(stride*.59),n.mul(.42),i==0||i==7?FLINT:ASH,3);
            solid(base.add(n.mul(.86)).add(X.mul(1.13*s)).add(b.mul(stride*.25)),X.mul(1.22),b.mul(stride*.29),n.mul(.43),i==2||i==5?RIM:STEEL,2);
            solid(base.add(n.mul(.84)).add(X.mul(-1.41*s)).add(b.mul(stride*.07)),X.mul(.57),b.mul(stride*.46),n.mul(.48),BASALT,2);
            V elbow=base.add(X.mul(s*(width*.5+.75))).add(n.mul(-1.25));
            solid(elbow,X.mul(1.94),b.mul(stride-.21),n.mul(3.43),i%2==0?FLINT:ASH,4);
            solid(elbow.add(X.mul(s)).add(n.mul(-.9)),X.mul(.61),b.mul(stride-.87),n.mul(2.63),i%2==0?ASH:BASALT,3);
            solid(elbow.add(X.mul(1.24*s)).add(n.mul(.36)),X.mul(.54),b.mul(.88),n.mul(1.46),STEEL,2);
        }
        // Lateral shield anchored behind the shoulder, over the folded joints
        V hub=fold(p(s*6.3,13.6,-3.6),p(s*8.23,11.44,-.58));
        box(hub,2.8,8.7,5.8,BASALT);
        box(hub.add(X.mul(s*1.07)),1.54,6.8,7.43,ASH);
        box(hub.add(X.mul(s*1.39)),1.32,8.37,4.8,FLINT);
        box(hub.add(X.mul(s*1.96)),.8,4.94,5.63,STEEL);
        box(hub.add(X.mul(s*2.32)),.74,3.21,3.7,BASALT);
        box(hub.add(X.mul(s*2.64)),.56,1.91,1.93,HORN);
        for(int j:new int[]{-1,1}){
            V root=hub.add(new V(s*1.81,j*1.53,.93));
            V edge=hub.add(new V(s*2.61,j*3.71,-1.66));
            link(root,edge,1.32,.78,STEEL);
            link(edge,edge.add(new V(-s*.29,j*1.2,-1.63)),.82,.56,RIM);
        }
    }
    private void head(){
        V root=fold(p(0,20.62,2.45),p(0,16.69,3.66));
        box(root,9.75,5.96,6.14,ASH);
        box(root.add(Y.mul(2.14)),8.83,2.88,6.59,FLINT);
        box(root.add(Y.mul(3.3)),6.75,1.58,5.15,STEEL);
        box(root.add(Z.mul(2.97)),7.96,4.32,1.84,BASALT);
        box(root.add(Z.mul(3.55)).add(Y.mul(.42)),1.76,4.99,2.24,FLINT);
        box(root.add(Z.mul(4.73)).add(Y.mul(1.02)),1.5,2.21,.56,RIM);
        for(int s:new int[]{-1,1}){
            V eye=root.add(new V(s*3.25,.37,3.45));
            box(eye,3.67,3.67,2.22,INK);
            box(eye.add(Z.mul(1.01)),2.88,2.46,.63,EYE);
            box(eye.add(Z.mul(1.31)).add(X.mul(s*.31)),1.82,2.06,.41,FAWN);
            box(eye.add(Z.mul(1.56)),.88,1.98,.19,INK);
            box(eye.add(Z.mul(1.72)).add(new V(-.64,.65,0)),.84,.75,.29,PEARL);
            box(eye.add(new V(0,2.07,.34)),4.47,1.14,2.48,RIM);
            box(eye.add(new V(-s*1.28,1.76,1.44)),1.75,.61,.48,BROW);
            link(eye.add(new V(s*.2,1.91,1.37)),eye.add(new V(s*2.35,2.6,-1.5)),1.09,.79,BROW);
            link(eye.add(new V(s*1.54,.21,-.63)),eye.add(new V(s*1.84,-1.72,.61)),.68,.91,STEEL);
            box(eye.add(new V(s*1.52,-.3,-2.29)),1.82,3.3,3.66,FLINT);
            box(eye.add(new V(s*2,-.23,-1.35)),1.19,1.87,2.14,ASH);
            V jaw=root.add(new V(s*2.22,-2.12,3.15));
            box(jaw,2.51,2.32,2.37,STEEL);
            box(jaw.add(new V(-s*.28,-.55,1.16)),1.28,1.63,.95,HORN);
            box(jaw.add(new V(-s*.67,-1.13,1.6)),.88,.79,.68,SPUR);
        }
        box(root.add(new V(0,-2.02,3.67)),2.25,2.14,1.44,INK);
        for(int i=0;i<3;i++)box(root.add(new V(0,-1.49-.53*i,4.42)),1.81,.22,.23,SOFT);
    }
    private void leg(int s){
        V hip=p(s*3.61,8.52,-.81);
        V knee=fold(p(s*5.46,5.09,2.35),p(s*5.33,6.58,3.76));
        V heel=fold(new V(s*5.5,2.13,-1.71),p(s*5.18,6.19,-.17));
        link(hip,knee,3.18,3.78,HINGE);
        link(shift(hip,knee,.2),knee,3.71,3.95,ASH);
        box(knee,3.85,3.33,3.45,FLINT);
        box(knee.add(Z.mul(1.52)),3.16,2.29,1.19,STEEL);
        box(knee.add(Z.mul(2.02)),1.22,1.69,.46,ASH);
        link(knee.add(new V(s*1.19,.99,.74)),knee.add(new V(s*1.84,-.69,2.23)),.91,.87,RIM);
        link(knee,heel,2.59,2.52,BASALT);
        box(heel,3.15,2.73,2.71,ASH);
        V pad=fold(new V(s*5.48,1,.02),p(s*4.2,4.28,1.12));
        box(pad,3.64,2,4.59,BASALT);
        box(pad.add(Z.mul(1.28)),3.41,1.88,3.22,FLINT);
        for(int j:new int[]{-1,1}){
            box(pad.add(new V(j*1.04,-.22,2.89)),1.28,1.56,2.36,ASH);
            box(pad.add(new V(j*1.04,-.49,4)),1.06,.99,.81,HORN);
        }
    }
    private void arm(int s){
        boolean up=state==1&&s==1, no=state==2&&s==-1;
        V base=fold(p(s*5.91,16.53,.88),p(s*5.43,14.68,1.96));
        V elbow=p(s*9.11,12.86,1.96);
        V wrist=p(s*8.73,10.54,6.93);
        V direction=new V(-s*.45,-.7,.52);
        if(up||no){
            elbow=shift(elbow,up?p(s*10.11,18.26,2.38):p(s*10.46,15.82,3.49),gesture);
            wrist=shift(wrist,up?p(s*10.64+.27*sway,23.64,2.84):p(s*10.14+.77*sway,19.52,6.74),gesture);
            direction=shift(direction,up?new V(s*.21,1,.16):new V(.82,-.38,.37),gesture);
        } else if(state==3){
            elbow=p(s*7.69,13.42,4.27);
            wrist=p(s*(3.54+.23*sway),14.21,8.4);
            direction=new V(-s,.25,.1);
        }
        elbow=fold(elbow,p(s*6.59,10.2,3.7));
        wrist=fold(wrist,p(s*3.72,11.09,7.3));
        direction=fold(direction,new V(-s,.24,.08)).unit();
        box(base,3.92,3.95,4.03,FLINT);
        box(base.add(Y.mul(1.64)),4.17,1.4,3.39,STEEL);
        link(base,elbow,2.54,2.61,HINGE);
        link(shift(base,elbow,.2),shift(base,elbow,.8),2.96,2.94,ASH);
        box(elbow,2.86,2.79,2.8,BASALT);
        box(elbow.add(X.mul(s*1.34)),.75,1.79,1.93,HORN);
        link(elbow,wrist,1.67,1.76,SOFT);
        link(shift(elbow,wrist,.13),shift(elbow,wrist,.69),2.16,2.23,STEEL);
        V tooth=shift(elbow,wrist,.44).add(X.mul(s*.66));
        link(tooth,tooth.add(new V(s*1.56,.82,-.56)),.68,.8,SPUR);
        box(wrist,2.13,2,2.09,BASALT);
        V spread=direction.cross(Z).unit();
        V grip=wrist.add(direction.mul(1.42));
        link(wrist,grip,1.55,1.68,FLINT);
        for(int f:new int[]{-1,1}){
            V tip=grip.add(direction.mul(1.59)).add(spread.mul(f*.84));
            link(grip,tip,.79,.78,LINING);
            V nail=tip.add(direction.mul(no?.12:.79)).add(spread.mul(f*-.43));
            link(tip,nail,.54,.48,SPUR);
        }
    }
    private V turn(V a){
        double dy=a.y-11.5;
        return new V(a.x,11.5+dy*cos(spin)-a.z*sin(spin),dy*sin(spin)+a.z*cos(spin));
    }
    private void ground(){
        double minY=100;
        for(var face:faces) for(var v:List.of(face.a,face.b,face.c,face.d))minY=min(minY,turn(v).y);
        var shift=new V(0,-minY,0);
        faces.replaceAll(f->new Face(turn(f.a).add(shift),turn(f.b).add(shift),turn(f.c).add(shift),turn(f.d).add(shift),f.argb,f.span));
    }
    private void seam(){
        for(int s:new int[]{-1,1}) {
            for(int i=0;i<3;i++){
                double a=(i*29+8)*PI/180;
                V c=new V(s*13.93*cos(a),.22,13.93*sin(a));
                box(c,1.41,.41,.76,i==0?FROST:SEAL);
                box(c.add(Z.mul(-1.8)),.73,.3,3.33,SEAL);
            }
            V edge=new V(s*13.27,2.17,-4.48);
            box(edge,1.02,4.19,1.04,SEAL);
            box(edge.add(Y.mul(.69)).add(Z.mul(.43)),.51,1.66,.65,FROST);
            box(edge.add(Y.mul(5.4)),.58,2.27,.51,FROST);
        }
    }
}
