package cn.miststar;

import java.util.*;
import static java.lang.Math.*;

/** Chapter 389. Anonymous visitor, facing +Z. One block has 16 units. */
final class StarElfShape {
    record V(double x,double y,double z) {
        V add(V b){return new V(x+b.x,y+b.y,z+b.z);}
        V sub(V b){return new V(x-b.x,y-b.y,z-b.z);}
        V mul(double a){return new V(x*a,y*a,z*a);}
        V cross(V v){return new V(y*v.z-z*v.y,z*v.x-x*v.z,x*v.y-y*v.x);}
        double length(){return sqrt(x*x+y*y+z*z);}
        V unit(){return mul(1/length());}
    }
    record Face(V a,V b,V c,V d,V normal,int mat,int w,int h) {}
    static final int SKIN=0,MALLOW=1,SHADE=2,LIP=3,INK=4,SILVER=5,IRIS=6,LIGHT=7,
            HAIR=8,BRAID=9,DUSK=10,HEM=11,DEEP=12,SEA=13,AQUA=14,MINT=15,
            BRASS=16,GOLD=17,HORN=18,DARK=19,WEAVE=20,SILK=21,LEATHER=22,SOLE=23,
            PAINT_A=24,PAINT_B=25,CLAY=26,SHELL=27,TROUSER=28,SKIRT=29,CORD=30,LACE=31;
    private static final V X=new V(1,0,0),Y=new V(0,1,0),Z=new V(0,0,1);
    private V origin=new V(0,0,0),u=X,v=Y,n=Z;
    private final ArrayList<Face> faces=new ArrayList<>(720);
    private final int mode;
    private final boolean walking,studying,giving,guarding,carrying;
    private final double wave,flow,rise,t;
    private StarElfShape(int mode,int beat) {
        this.mode=mode;
        t=beat*PI/6;
        wave=sin(t);flow=cos(t);
        walking=mode==4 || mode==7;
        studying=mode==1 || mode==2;
        giving=mode==2;
        guarding=mode==5 || mode==6;
        carrying=mode!=3 && mode!=6 && mode!=7 && mode!=8;
        rise=walking?.19*abs(wave):guarding?-.43:.067*wave;
    }
    static List<Face> frame(int mode,int beat) {
        var q=new StarElfShape(mode,beat);
        q.torso();
        for(int side:new int[]{-1,1}){q.leg(side);q.sleeve(side);}
        q.head(beat);
        return q.faces;
    }
    private void face(V a,V b,V c,V d,int mat) {
        V x=b.sub(a),y=d.sub(a);
        faces.add(new Face(a,b,c,d,x.cross(y).unit(),mat,
                Math.clamp(round(x.length()),1,16),Math.clamp(round(y.length()),1,16)));
    }
    private void align(V point,V a,V b,V c){origin=point;u=a;v=b;n=c;}
    private void reset(){align(new V(0,0,0),X,Y,Z);}
    private void box(double x,double y,double z,double w,double h,double d,int mat) {
        V center=origin.add(u.mul(x)).add(v.mul(y)).add(n.mul(z));
        V[] c=new V[8];
        for(int k=0;k<8;k++)
            c[k]=center.add(u.mul((k&1)==0?-.5*w:.5*w)).add(v.mul((k&2)==0?-.5*h:.5*h)).add(n.mul((k&4)==0?-.5*d:.5*d));
        face(c[4],c[5],c[7],c[6],mat);face(c[1],c[0],c[2],c[3],mat);
        face(c[5],c[1],c[3],c[7],mat);face(c[0],c[4],c[6],c[2],mat);
        face(c[6],c[7],c[3],c[2],mat);face(c[0],c[1],c[5],c[4],mat);
    }
    private void join(V a,V b,double w,double d,int mat) {
        V axis=b.sub(a).unit();
        V side=axis.cross(abs(axis.z())>.92?Y:Z).unit();
        align(a.add(b).mul(.5),side,axis,side.cross(axis));
        box(0,0,0,w,b.sub(a).length()+.18,d,mat);
        reset();
    }
    private void torso() {
        align(new V(0,rise,0),X,Y,Z);
        box(0,16.3,0,4.82,6.5,3.02,DEEP);
        box(0,19.36,.03,5.45,3.69,3.24,SEA);
        box(0,19.99,.2,5.73,1.81,3.08,AQUA);
        box(0,21.76,0,2.55,2.7,2.48,SHADE);
        box(0,21.11,.025,4.65,1.42,3.54,SILK);
        box(0,21.63,.1,4.97,.49,3.67,MINT);
        box(0,15.27,.025,5.14,1.18,3.32,LEATHER);
        box(0,15.68,.035,5.22,.25,3.4,GOLD);
        box(.13,15.24,1.81,1.42,1.14,.37,BRASS);
        box(.16,15.25,2.035,.72,.69,.11,SHELL);
        box(0,13.6,-.02,5.33,2.32,3.52,WEAVE);
        box(0,12.39,-.1,5.61,.52,3.45,HEM);
        for(int side:new int[]{-1,1}) {
            box(side*1.49,13.56,1.796,1.97,2.16,.27,SKIRT);
            box(side*1.49,12.56,1.815,2.06,.39,.33,LACE);
            box(side*1.93,17.03,1.555,.51,2.24,.26,WEAVE);
            box(side*1.91,17.52,1.72,.53,.62,.21,BRASS);
        }
        reset();
        // Offset crossing sash, folded pleats and split coat behind the knees
        join(new V(-2.22,20.81+rise,1.8),new V(.14,19.02+rise,1.8),.78,.35,SILK);
        join(new V(2.21,20.87+rise,1.88),new V(-1.87,16.04+rise,1.88),.98,.37,WEAVE);
        join(new V(1.84,20.96+rise,2.13),new V(-2.08,16.34+rise,2.13),.25,.17,GOLD);
        box(1.53,20.07+rise,2.31,1.34,1.18,.41,BRASS);
        box(1.54,20.11+rise,2.57,.71,.71,.15,MINT);
        for(int side:new int[]{-1,1}) {
            V a=new V(side*1.17,15+rise,-1.44);
            V b=new V(side*1.59,9.92+rise+.28*side,-2.02-(walking?.78+.51*side*flow:.12*flow));
            V c=b.add(new V(side*.25,-2.29+side*.42,-.28));
            join(a,b,2.26,.75,DEEP);join(b,c,2.13,.72,SKIRT);
            join(c,c.add(new V(0,-.38,0)),2.23,.79,BRASS);
            join(a.add(new V(0,0,-.5)),b.add(new V(0,0,-.51)),.59,.27,WEAVE);
        }
    }
    private void leg(int s) {
        double swing=walking?flow*s:0;
        double step=walking?max(0,wave*s):0;
        double l=step*.85,z=swing*2.29+.22*s;
        V thigh=new V(s*1.34,13.43+rise,0),knee=new V(s*1.42,7.23+.89*l,.28+z*.44+1.07*step);
        V ankle=new V(s*1.52,1.28+l,z);
        join(thigh,knee,2.33,2.52,TROUSER);
        join(knee.add(ankle.sub(knee).mul(.11)),ankle,1.86,2.02,DARK);
        join(knee,knee.add(ankle.sub(knee).mul(.22)),2.22,2.35,LEATHER);
        join(knee.add(ankle.sub(knee).mul(.25)),knee.add(ankle.sub(knee).mul(.30)),2.14,2.26,BRASS);
        box(ankle.x(),1.71+l,z,2.06,1.74,2.38,LEATHER);
        box(ankle.x(),1.05+l,z+.61,2.23,1.08,3.46,DARK);
        box(ankle.x(),.82+l,z+2.03,2.16,.78,1.18,HEM);
        box(ankle.x(),.28+l,z+.66,2.34,.56,3.94,SOLE);
    }
    private void sleeve(int s) {
        V top=new V(s*3.45,20.34+rise,.03);
        boolean hold=s==-1 && carrying;
        boolean raised=hold && studying;
        double swing=walking?-s*flow*1.48:0;
        V elbow=new V(s*(guarding?3.75:4.29),16.55+rise+(guarding?1.27:raised?.75:0),swing*.49+(guarding?1.82:raised?1.52:.23));
        V hand;
        if(hold)hand=new V(raised?-1.61:-3.94,(raised?(giving?17.15:18.41):13.82)+rise+.14*flow,raised?4.22:2.31+.36*swing);
        else if(guarding)hand=new V(s*1.44,20.04+rise,3.49);
        else if(studying)hand=new V(giving?1.26:1.85,17.58+rise+(giving?-.54:.61)+.32*wave,3.28);
        else if(mode==3 && s==1)hand=new V(3.76+.64*flow,20.28+rise,2.53);
        else hand=new V(s*4.45,12.88+rise,.87+swing+.14*wave);
        V bend=hand.sub(elbow);
        join(top.add(elbow.sub(top).mul(.23)),elbow,2.36,2.55,SEA);
        join(top,top.add(elbow.sub(top).mul(.41)),2.67,2.77,WEAVE);
        join(top.add(elbow.sub(top).mul(.45)),top.add(elbow.sub(top).mul(.54)),2.51,2.64,MINT);
        join(elbow,elbow.add(bend.mul(.84)),1.85,2.11,DEEP);
        join(elbow.add(bend.mul(.60)),elbow.add(bend.mul(.78)),2.12,2.28,GOLD);
        join(elbow.add(bend.mul(.79)),hand,1.54,1.7,MALLOW);
        box(hand.x(),hand.y()-.25,hand.z(),1.72,1.71,1.56,SKIN);
        box(hand.x()-.78*s,hand.y()-.17,hand.z()+.46,.62,.92,.91,MALLOW);
        if(hold)palette(hand,raised);
    }
    private void palette(V hand,boolean raised) {
        align(hand.add(new V(raised?.81:.47,-.28,.91)),X,Y,Z);
        box(0,0,0,3.13,3.18,.52,LEATHER);
        box(0,0,.11,2.78,3.93,.52,BRASS);
        box(0,0,.08,4.01,2.39,.42,GOLD);
        box(0,0,.41,3.24,2.96,.32,HORN);
        box(0,.04,.62,1.07,1.04,.21,INK);
        box(0,.05,.76,.59,.56,.12,LIGHT);
        box(-1.05,.72,.68,1.02,1.13,.29,PAINT_A);
        box(1.05,-.57,.68,1.02,1.13,.28,PAINT_B);
        box(.87,.93,.66,.72,.67,.23,CLAY);
        box(-.90,-.93,.65,.79,.81,.21,AQUA);
        reset();
    }
    private void head(int beat) {
        double angle=guarding?.205:studying?.148+.027*wave:.036*wave;
        V up=new V(0,cos(angle),sin(angle)),nose=new V(0,-sin(angle),cos(angle));
        align(new V(0,25.91+rise,guarding?.53:0),X,up,nose);
        box(0,.26,0,6.65,6.12,5.49,SKIN);
        box(0,-2.20,.06,5.95,2.35,5.05,MALLOW);
        box(0,-2.74,.27,4.65,1.39,4.98,SKIN);
        box(0,-1.19,2.77,.63,.85,.38,MALLOW);
        box(0,-2.08,2.806,1.44,studying?.58:.29,.16,LIP);
        box(0,2.97,-.22,7.24,1.32,6.64,HAIR);
        box(0,2.42,-2.24,7.35,1.31,2.38,BRAID);
        box(0,.06,-2.93,6.94,5.06,1.58,HAIR);
        box(-.72,3.53,-.22,4.51,.42,5.36,BRAID);
        box(-1.52,2.13,2.88,4.07,1.23,.73,HAIR);
        box(-2.37,1.42,3.01,1.88,1.17,.71,BRAID);
        box(2.11,2.28,2.76,2.98,1.12,.67,BRAID);
        for(int s:new int[]{-1,1}) {
            // Three stepped segments make a tapering, swept ear
            box(s*3.52,.13,-.62,1.19,2.18,1.41,MALLOW);
            box(s*4.52,.66,-.98,1.26,1.71,1.23,SKIN);
            box(s*5.51,1.22,-1.35,1.07,1.28,.97,SKIN);
            box(s*6.26,1.87,-1.66,.89,.85,.63,MALLOW);
            box(s*4.43,.59,-.28,1.01,.71,.29,SHADE);
            box(s*5.38,1.13,-.78,.75,.51,.26,MALLOW);
            box(s*3.14,-.24,1.78,.82,4.64,1.21,HAIR);
            box(s*3.22,-1.99,1.93,.62,1.75,.96,BRAID);
            box(s*1.75,1.11,2.807,1.78,.31,.22,DUSK);
            box(s*1.74,.25,2.824,2.07,.36,.23,INK);
            if(beat!=10 && !guarding) {
                box(s*1.67,-.36,2.85,1.91,1.17,.31,SILVER);
                box(s*1.46,-.49,3.038,1.18,1.13,.19,IRIS);
                box(s*1.39,-.47,3.17,.42,.84,.15,INK);
                box(s*1.5-.22,-.14,3.271,.35,.39,.09,LIGHT);
            }
            box(s*2.15,-1.31,2.785,.98,.41,.13,MALLOW);
        }
        box(.11,-2.44,-3.13,3.76,2.41,1.49,BRAID);
        box(.11,-3.73,-3.31,2.57,.58,1.33,BRASS);
        V tail=origin.add(up.mul(-3.91)).add(nose.mul(-3.43));
        reset();
        V tip=tail.add(new V(.38*wave,-4.76,-.29-(walking?.44*flow:0)));
        join(tail,tip,2.39,1.38,HAIR);
        join(tip,tip.add(new V(.5,-1.96,.13)),1.81,1.13,BRAID);
        join(tip,tip.add(new V(.15,-.38,.03)),2.41,1.49,GOLD);
    }
}
