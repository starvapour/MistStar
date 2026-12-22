package cn.miststar;

import java.util.*;
import static java.lang.Math.*;

/** Dorsal view is -Z, feet rest on y=0, 16 units per block */
final class EndseerShape {
    record V(double x,double y,double z) {
        V add(V p){return new V(x+p.x,y+p.y,z+p.z);}
        V sub(V p){return new V(x-p.x,y-p.y,z-p.z);}
        V mul(double k){return new V(k*x,k*y,k*z);}
        V cross(V p){return new V(y*p.z-z*p.y,z*p.x-x*p.z,x*p.y-y*p.x);}
        V unit(){return mul(1/sqrt(x*x+y*y+z*z));}
    }
    record Face(V a,V b,V c,V d,int argb,int span) {
        V normal(){return b.sub(a).cross(d.sub(a)).unit();}
        int tile() {
            return switch(argb&0xffffff) {
                case DEEP,SEA,EDGE -> 1;
                case CREST,PALE,IVORY -> 2;
                case BRASS,HONEY,0xe86553,0xfca04f,0xd74054,0x59d9c2,0x537cdb,0x229fc3 -> 3;
                case DARK,ROOT,INK -> 4;
                case HAZE,GREY -> 5;
                default -> 0;
            };
        }
    }
    static final V X=new V(1,0,0),Y=new V(0,1,0),Z=new V(0,0,1);
    private static final int INK=0x252532,DARK=0x473e49,SKIN=0x8f7168,CREST=0xbc9781,PALE=0xe5caaa,
            ROOT=0x604e4e,IVORY=0xf0ddad,HAZE=0xa9b7c2,GREY=0xd6d9d7,DEEP=0x193d49,SEA=0x326773,
            EDGE=0x7eb1ac,BRASS=0xc69749,HONEY=0xffd479;
    private final List<Face> faces=new ArrayList<>();
    private double roll,sway,lift,bend,rise;
    private int state;
    static List<Face> frame(int pose,int beat) {
        var m=new EndseerShape();
        m.state=pose<6?pose:1+(pose-6)/2;
        m.rise=pose<6?1:((pose-6)%2+1)/3.;
        m.roll=sin(beat*PI/6);
        m.sway=cos(beat*PI/6);
        m.lift=(pose==4?.14*abs(m.roll):.044*m.roll);
        m.bend=pose==3?.34:pose==5?.18:0;
        m.spine();
        for(int sign:new int[]{-1,1}) {
            m.leg(sign);
            m.horn(sign);
            m.arm(sign);
        }
        m.face();
        m.mantle();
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
    private V trunk(double x,double y,double z){return new V(x,y+lift,z);}
    private V head(double x,double y,double z){return trunk(x,y-bend,z+.66*bend);}
    private void spine() {
        box(trunk(0,3.1,-.35),2.74,1.25,1.86,ROOT);
        box(trunk(0,4.23,-.25),2.43,1.78,1.76,SKIN);
        box(trunk(0,5.63,-.17),3.5,1.91,2.04,ROOT);
        box(trunk(0,6.29,-.18),4.1,.96,1.89,SKIN);
        box(trunk(0,6.92,.07),1.68,1.18,1.40,DARK);
        for(int i=0;i<4;i++) {
            box(trunk(0,5.94-.61*i,.88-i*.07),2.26-.33*i,.59,.36, i==0?PALE:i==1?CREST:SKIN);
            box(trunk(0,6.02-.61*i,1.06-i*.07),.31,.56,.12,i%2==0?CREST:ROOT);
        }
    }
    // Three bends on a folded limb and separate front and heel contacts
    private void leg(int s) {
        double gait=state==4?s*roll:0;
        double rise=.46*max(0,gait),step=state==4?s*sway*.46:0;
        V hip=trunk(s*.95,3.32,-.34);
        V knee=new V(s*1.38,2.12+rise,1.32+step*.44);
        V hock=new V(s*1.53,1.31+rise,-1.03+step*.69);
        V ankle=new V(s*1.37,.57+rise,.12+step);
        link(hip,knee,1.05,.87,SKIN);
        box(knee,.98,.89,.91,CREST);
        box(knee.add(Z.mul(.46)),.66,.55,.18,PALE);
        link(knee,hock,.89,.63,DARK);
        box(hock,.8,.68,.8,ROOT);
        link(hock,ankle,.64,.51,SKIN);
        box(ankle,.87,.51,1.7,ROOT);
        for(int i:new int[]{-1,1})
            box(new V(s*1.37,.22+rise,.12+.67*i+step),.95,.44,.72,DARK);
        box(new V(s*1.37,.19+rise,1.22+step),.71,.36,.38,CREST);
    }
    // Horn roots sit directly on the shoulder blades
    private void horn(int s) {
        V[] points={trunk(1.59*s,6.12,-.64),trunk(2.76*s,6.87,-1.01),trunk(3.86*s,7.19,-1.13),
                trunk(4.93*s,7.85,-1.16),trunk(5.64*s,8.84,-.89),trunk(5.83*s,9.67,-.34)};
        int[] color={ROOT,SKIN,CREST,PALE,IVORY};
        for(int i=0;i<5;i++) {
            double width=1.01-.154*i;
            link(points[i],points[i+1],width,width*.85,color[i]);
        }
        box(points[0],1.04,.98,.99,ROOT);
    }
    private void face() {
        box(head(0,8.55,.44),3.55,2.54,2.62,SKIN);
        box(head(0,8.68,-.79),3.38,1.92,1.28,SKIN);
        for(int j=0;j<3;j++){
            box(head(0,9.48-j*.62,-1.34-.05*j),2.03-j*.39,.59,.61,j==0?CREST:SKIN);
            box(head(0,9.55-j*.62,-1.62-.05*j),.44,.48,.22,PALE);
        }
        box(head(0,8.46,.22),4.16,1.88,2.18,ROOT);
        box(head(0,9.87,.20),2.96,.87,2.55,CREST);
        box(head(0,7.58,1.01),2.69,1.37,2.06,CREST);
        box(head(0,8.76,1.75),.65,1.81,.55,PALE);
        for(int s:new int[]{-1,1}) {
            link(head(s*.26,9.98,.85),head(s*1.88,9.50,1.18),.49,.61,PALE);
            box(head(s*1.26,8.88,1.70),1.87,1.15,.51,DARK);
            box(head(s*1.20,8.88,1.74),1.17,1.62,.49,DARK);
            box(head(s*1.19,8.88,1.77),1.57,1.35,.47,INK);
            link(head(s*.35,9.81,1.55),head(s*1.98,9.57,1.54),.48,.34,CREST);
            link(head(s*1.92,9.19,.97),head(s*2.22,8.18,.34),.53,.41,CREST);
            link(head(s*2.22,8.18,.34),head(s*1.84,7.54,-.34),.37,.33,PALE);
            box(head(s*1.19,8.88,1.97),1.37,1.17,.23,0x606173);
            for(int i=0;i<8;i++) {
                double a=i*PI/4;
                V d=new V(cos(a),sin(a),0);
                V c=head(s*1.19,8.88,2.114);
                link(c.add(d.mul(.21)),c.add(d.mul(i%2==0?.60:.49)),.17,.135,i%2==0?GREY:HAZE);
            }
            box(head(s*1.19,8.88,2.144),.45,.44,.17,INK);
            box(head(s*1.19-.17,9.07,2.22),.15,.15,.10,0xf9fbf4);
            box(head(s*1.64,7.87,1.71),.66,.43,.39,PALE);
            box(head(s*1.75,7.50,1.49),.46,.38,.41,CREST);
        }
        box(head(0,7.54,2.05),1.24,.84,.39,DARK);
        for(int a:new int[]{-1,1})for(int b:new int[]{-1,1}) {
            double spread=(state==3?.51:state==1||state==2?.47:.28)+.026*roll;
            link(head(a*.33,7.52+b*.235,2.14),head(a*spread,6.71+b*spread,3.66),.30,.28,b>0?PALE:SKIN);
        }
    }
    private void arm(int s) {
        boolean raised=state==(s<0?1:2);
        double r=raised?rise:state==3?.45:state==5?.6:0;
        double march=state==4?-s*roll*.47:0;
        V root=trunk(s*1.74,5.94,.17);
        V elbow=trunk(s*(2.72+r*.38),4.56+r*.81,.65+march*.55);
        V wrist=trunk(s*(3.21+.84*r),3.29+3.27*r,1.64+march+.26*r);
        link(root,elbow,.79,.86,CREST);
        box(elbow,.79,.73,.85,SKIN);
        link(elbow,wrist,.63,.68,ROOT);
        box(wrist,.67,.77,.70,SKIN);
        for(int i=0;i<2;i++)
            link(wrist.add(X.mul((i-.5)*.36)),wrist.add(new V((i-.5)*.47,-.39+r*.77,.56)),.20,.27,PALE);
        for(int i=0;i<3;i++) {
            V at=elbow.mul(1-.42*i).add(wrist.mul(.42*i));
            V tip=at.add(new V(s*(.79+i*.13),.35-.18*r,-.15+i*.21));
            link(at,tip,.21,.23,IVORY);
            int[] tints=s<0?new int[]{0xe86553,0xfca04f,0xd74054}:new int[]{0x59d9c2,0x537cdb,0x229fc3};
            V bead=tip.add(new V(s*(.16+.11*i+roll*(raised?.22:.05)*(i==1?-1:1)), -(.77+.22*i),.07+.08*sway));
            link(tip,bead,.10,.10,BRASS);
            solid(bead,X.mul(.53),Y.mul(.63),Z.mul(.45),tints[i],2);
            box(bead.add(Y.mul(.31)),.41,.19,.39,HONEY);
            box(bead.add(Y.mul(-.32)),.43,.20,.36,BRASS);
        }
    }
    // A continuous pleated membrane fans out from the vertebrae and trails over the floor
    private V fold(int edge,int row) {
        double k=edge/3.;
        double wave=(state==4?.29:.11)*roll;
        double x=k*new double[]{1.18,1.76,2.13,2.6,2.99}[row]+wave*row/4;
        double y=new double[]{6.44+lift,5.21+lift,3.28+lift*.7,1.03,.13}[row];
        double z=new double[]{-1.13,-1.63,-2.16,-3.02,-4.14}[row]+k*k*.64
                +(abs(edge)%2==1?.23:-.06)+wave*.21*row;
        return new V(x,y,z);
    }
    private void mantle() {
        for(int i=-3;i<3;i++) for(int j=0;j<4;j++) {
            V a=fold(i,j),b=fold(i+1,j),c=fold(i+1,j+1),d=fold(i,j+1);
            V t=Z.mul(.14);
            int tone=j==3?(i%2==0?EDGE:SEA):i%2==0?SEA:DEEP;
            quad(a,b,c,d,tone,4);
            quad(a.add(t),d.add(t),c.add(t),b.add(t),tone,4);
            if(j==3) {
                quad(d,c,c.add(t),d.add(t),EDGE,2);
                link(d,c,.18,.23,EDGE);
            }
            if(j==0) quad(a,a.add(t),b.add(t),b,SEA,2);
            if(i==-3) quad(a,d,d.add(t),a.add(t),EDGE,2);
            if(i==2) quad(b,b.add(t),c.add(t),c,EDGE,2);
        }
        for(int i=0;i<4;i++) link(fold(0,i),fold(0,i+1),.21,.20,EDGE);
        for(int s:new int[]{-1,1})for(int j=1;j<4;j++)
            link(fold(3*s,j),fold(3*s,j+1),.18,.18,HAZE);
    }
}
