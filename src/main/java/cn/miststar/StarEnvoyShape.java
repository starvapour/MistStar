package cn.miststar;

import java.util.*;
import static java.lang.Math.*;

/** Tianyuan transport chamber, +Z towards the controls, 16 units per block */
final class StarEnvoyShape {
    record V(double x,double y,double z) {
        V add(V v){return new V(x+v.x,y+v.y,z+v.z);}
        V sub(V v){return new V(x-v.x,y-v.y,z-v.z);}
        V mul(double q){return new V(x*q,y*q,z*q);}
        V cross(V v){return new V(y*v.z-z*v.y,z*v.x-x*v.z,x*v.y-y*v.x);}
        double length(){return sqrt(x*x+y*y+z*z);}
        V unit(){return mul(1/length());}
    }
    record Face(V a,V b,V c,V d,V normal,int mat,int w,int h) {}
    record Frame(List<Face> body,List<Face> skin) {}
    static final int SKIN=0,SHADOW=1,RIDGE=2,TIPS=3,CREASE=4,FOLD=5,WET=6,SOFT=7,
            TITANIUM=8,LINK=9,COPPER=10,SLATE=11,ENAMEL=12,EDGE=13,DARK=14,FOOT=15,
            ACID=16,LIME=17,FILM=18,SEAL=19,GLARE=20,FLUID=21,INDIGO=22,VEIN=23,
            TEAL=24,ORANGE=25,OFF=26,SILK=27,GLINT=28,AMBER=29,CABLE=30,RIB=31;
    private final List<Face> body=new ArrayList<>(),skin=new ArrayList<>();
    private static final V X=new V(1,0,0),Y=new V(0,1,0),Z=new V(0,0,1);
    private double wave,flow,lift;
    private int mode;
    static Frame frame(int mode,int phase) {
        var shape=new StarEnvoyShape();
        shape.mode=mode;
        shape.wave=sin(phase*PI/6);
        shape.flow=cos(phase*PI/6);
        shape.lift=mode==1?.47:mode==2||mode==4?.92:mode==5?.74:mode==6?.07:.12;
        shape.sling();
        shape.body();
        shape.panel();
        shape.cartridge();
        shape.membrane();
        return new Frame(List.copyOf(shape.body),List.copyOf(shape.skin));
    }
    private void quad(V a,V b,V c,V d,int mat) {
        V u=b.sub(a),v=d.sub(a);
        int w=Math.clamp(round(u.length()),1,16),h=Math.clamp(round(v.length()),1,16);
        var target=mat==FILM || mat==SEAL || mat==GLARE || mat==FLUID?skin:body;
        target.add(new Face(a,b,c,d,u.cross(v).unit(),mat,w,h));
    }
    private void prism(V center,V x,V y,V z,int mat) {
        V[] c=new V[8];
        for(int k=0;k<8;k++)
            c[k]=center.add(x.mul((k&1)==0?-.5:.5)).add(y.mul((k&2)==0?-.5:.5)).add(z.mul((k&4)==0?-.5:.5));
        quad(c[4],c[5],c[7],c[6],mat);
        quad(c[1],c[0],c[2],c[3],mat);
        quad(c[5],c[1],c[3],c[7],mat);
        quad(c[0],c[4],c[6],c[2],mat);
        quad(c[6],c[7],c[3],c[2],mat);
        quad(c[0],c[1],c[5],c[4],mat);
    }
    private void box(double x,double y,double z,double w,double h,double d,int mat) {
        prism(new V(x,y,z),X.mul(w),Y.mul(h),Z.mul(d),mat);
    }
    private void bar(V a,V b,double w,double h,int mat) {
        V v=b.sub(a),n=v.unit(),x=(abs(n.y)>.85?Z:Y).cross(n).unit(),y=n.cross(x);
        prism(a.add(b).mul(.5),x.mul(w),y.mul(h),v.add(n.mul(.14)),mat);
    }
    private void thread(int mat,double width,V... knots) {
        for(int i=1;i<knots.length;i++) {
            bar(knots[i-1],knots[i],width,width*.86,mat);
            width*=.92;
        }
    }
    private void sling() {
        for(int s:new int[]{-1,1}) {
            for(int t:new int[]{-1,1}) {
                box(s*10.5,.72,t*6.2,5.1,1.44,3.8,FOOT);
                box(s*10.5,1.64,t*6.2,4.12,.91,3.5,EDGE);
                box(s*11.96,2.77,t*6.2,2.22,2.0,3.8,SLATE);
            }
            box(0,2.29,7.84*s,24.7,1.38,1.53,LINK);
            box(0,2.41,8.52*s,18.65,.56,.42,COPPER);
            box(12.27*s,2.44,0,2.1,1.56,15.32,LINK);
            box(13.84*s,2.34,0,1.05,1.07,9.32,TITANIUM);
            for(int t:new int[]{-1,1})box(13.26*s,2.44,4.61*t,1.61,1.1,1.28,SLATE);
            double x=s*6.1;
            box(x,5.12,-1.2,2.15,4.96,4.1,SLATE);
            box(x,7.85,-1.27,2.8,1.12,5.88,ENAMEL);
            box(x,8.8,-1.46,2.29,1.24,5.55,DARK);
            box(x,9.6,-1.52,1.8,.68,4.06,RIB);
            bar(new V(x,8.25,-3.54),new V(x,12.17,-4.49),1.6,.91,ENAMEL);
        }
        box(0,2.54,0,23.6,1.05,14.93,SLATE);
        box(0,3.16,-1.22,20.93,.41,10.44,INDIGO);
        box(0,5.13,-5.46,14.77,3.65,2.21,ENAMEL);
        for(int k=-3;k<=3;k++)box(k*1.9,5.26,-6.55,.8,1.91,.43,DARK);
        for(int s:new int[]{-1,1}) {
            thread(CABLE,.89,new V(s*8.02,13,-3.18),new V(s*9.48,11,-4.5),
                    new V(s*9.57,6.16,-4.65),new V(s*6,5.57,-5.5));
            thread(COPPER,.35,new V(s*8.67,12.1,-2.38),new V(s*10.48,9.5,-3.65),
                    new V(s*10.51,4.8,-4.3),new V(s*6.5,4.8,-5.92));
        }
    }
    private void body() {
        double b=wave*.12;
        box(-.4,11.96+b,-1.46,17.2,4.34,3.95,SKIN);
        box(-.5,12.22+b,-1.24,14.61,5.37,3.11,SHADOW);
        box(-.2,12.06+b,-1.82,14.1,3.38,4.43,SHADOW);
        box(-.68,14.62+b,-1.53,13.86,.91,2.6,RIDGE);
        box(-8.38,12.52+b,-1.73,3.27,4.65,3.82,SKIN);
        box(-9.81,12.86+b,-1.18,2.57,3.13,3.01,RIDGE);
        box(-10.93,12.13+b,-.82,1.53,1.8,2.46,SKIN);
        box(8.47,11.95+b,-1.72,2.72,3.23,2.89,SKIN);
        box(9.92,12.26+b,-1.73,1.26,2.65,1.89,SHADOW);
        box(-9.56,13.11+b,.31,2.54,.73,.48,SHADOW);
        box(-9.48,13.18+b,.54,1.68,.37,.22,AMBER);
        for(int i=0;i<6;i++) {
            box(-6.19+i*2.61,11.98+b,-4.07,1.41,2.68,.34,i%2==0?SKIN:RIDGE);
            box(-6.19+i*2.61,14.14+b,-2.93,1.3,1.19,.68,SKIN);
        }
        // The exposed lateral strip runs lengthwise below a staggered array of chips
        box(-.36,12.38+b,.32,15.55,4.55,.91,CREASE);
        box(-.47,12.38+b,.81,14.91,4.05,.86,FOLD);
        for(int i=0;i<9;i++) {
            double x=-7.23+1.69*i,t=(i%3-1)*.29;
            bar(new V(x-.29,10.38+b,1.35),new V(x+.36,11.89+b+t,1.48),1.05,.73,SOFT);
            bar(new V(x+.36,11.89+b+t,1.48),new V(x-.23,13.39+b,1.42),1.08,.74,i%3==1?FOLD:WET);
            bar(new V(x-.23,13.39+b,1.42),new V(x+.18,14.25+b+t,1.14),.86,.67,SOFT);
            box(x+.27,10.81+b,1.81,.34,.66,.22,WET);
        }
        for(int row=0;row<2;row++)for(int i=0;i<7;i++) {
            double x=-6.8+1.91*i+.67*row,y=11.9+row*1.3+b+.18*sin(i*3.7+row);
            double z=1.95+row*.14;
            box(x,y,z,1.57,1.12,.35,LINK);
            box(x-.11,y+.12,z+.205,1.25,.81,.25,(i+row)%3==0?SLATE:TITANIUM);
            box(x+.6,y-.47,z+.18,.26,.43,.38,COPPER);
            box(x-.53,y+.46,z+.12,.22,.45,.27,EDGE);
        }
        for(int s:new int[]{-1,1}) {
            thread(SKIN,.81,new V(s*5.68,11.02+b,-3.17),new V(s*5.1,8.38,-4.67),
                    new V(s*3.84,7.73,-5.36),new V(s*3.15+wave*.21,6.83,-5.26));
            thread(RIDGE,.58,new V(s*2.54,10.64+b,-1.1),new V(s*2.82,8.52,-.42),
                    new V(s*3.9,6.86,.8+flow*.33),new V(s*4.41,6.26,2.22));
        }
        // The forward feeler folds in greeting and reaches the two controls in turn
        V elbow=new V(-9.51,9.54+b,1.84);
        V wrist=new V(-8.4+lift*1.47,9.01+lift*4.47+wave*.34,4.69);
        V tip=new V(-7.66+lift*2.47,8.04+lift*6.27,5.45+flow*.45);
        thread(SKIN,.78,new V(-9.04,11.84+b,-.16),elbow,wrist);
        bar(wrist,tip,.47,.49,TIPS);
        double drift=mode==3||mode==5?1.76:0;
        thread(RIDGE,.61,new V(-3.3,10.64+b,.74),new V(-3.1,8.75,3.4),
                new V(-4.1+drift,7.97+flow*.21,4.67),new V(-4.42+drift,6.6,6.46));
        thread(SKIN,.75,new V(3.7,10.85+b,.74),new V(2.93,8.48,2.57),
                new V(1.07+wave*.37,8.13,5.48),new V(.74+wave*.26,6.45,6.28));
    }
    private void panel() {
        box(-1.62,4.48,5.69,11.42,3.19,4.18,SLATE);
        box(-1.62,4.57,7.94,10.56,2.71,.64,ENAMEL);
        box(-1.62,4.53,8.36,9.15,1.95,.44,DARK);
        for(int i=0;i<2;i++) {
            int aim=(mode==1+2*i)?ORANGE:(mode>=2+2*i && mode<=5)?TEAL:OFF;
            double x=-4.09+i*4.79;
            box(x,4.62,8.68,3.09,1.18,.33,aim);
            box(x,6.14,6.53,2.7,.35,1.25,aim);
            box(x,4.38,-7.46,3.08,1.03,.25,aim);
        }
        for(int s:new int[]{-1,1}) {
            box(s*12.87,3.36,-1.04,.52,1.36,5.12,SLATE);
            box(s*13.17,3.49,-1.02,.22,.64,3.75,mode==1||mode==3?ORANGE:mode>0&&mode<=5?TEAL:OFF);
        }
    }
    private void cartridge() {
        box(8.54,3.83,4.87,5.93,1.29,5.81,LINK);
        box(8.54,4.46,4.87,5.24,.54,5.22,ACID);
        box(8.54,7.37,4.87,5.22,5.85,4.96,FLUID);
        box(8.54,10.28+wave*.055,4.87,5.14,.15,4.97,LIME);
        box(8.54,7.88,4.87,5.58,7.05,5.41,FILM);
        box(8.54,11.31,4.87,5.83,.74,5.64,TITANIUM);
        box(8.54,11.69,4.87,3.94,.44,3.87,DARK);
        for(int s:new int[]{-1,1}) {
            box(8.54+s*2.72,7.67,4.93,.28,6.58,5.35,SEAL);
            for(int i=0;i<4;i++)box(8.54+s*2.06,5.52+1.3*i,7.68,i%2==0?.86:.52,.18,.14,LIME);
        }
        // This appendage stays in the chamber fluid in every pose
        thread(RIDGE,.88,new V(7.23,12.98+wave*.12,-.64),new V(9.73,13.36,1.57),
                new V(9.03,13.13,4.19),new V(8.24,11.49,4.86));
        thread(SKIN,.73,new V(8.24,11.49,4.86),new V(7.64,8.56,5.77),new V(8.15+wave*.44,6.22,5.97),
                new V(9.62+wave*.24,5.77+flow*.33,5.97));
        for(int i=0;i<3;i++)box(9.1+i*.48,7.28+.77*i+flow*.29,6.56,.28,.26,.26,LIME);
    }
    private void membrane() {
        // A clear cover with a raised centre and low handholds at both ends
        box(0,10.58,0,25.15,15.62,17.60,SEAL);
        box(0,18.56,0,21.18,.61,14.54,FILM);
        for(int s:new int[]{-1,1}) {
            box(0,18.19,s*8.53,24.98,.62,.83,EDGE);
            box(s*12.51,18.16,.04,.62,.64,16.59,EDGE);
            box(0,18.96,s*6.68,17.67,.22,.36,GLARE);
            for(int t:new int[]{-1,1}) {
                box(12.15*s,10.59,8.49*t,.69,15.27,.68,SLATE);
                box(12.15*s,5.26,8.49*t,.96,3.74,.97,ENAMEL);
                box(12.15*s,17.48,8.49*t,.89,1.91,.89,TITANIUM);
                box(12.15*s,16.41,8.91*t,.37,2.7,.15,GLARE);
                box(10.71*s,17.56,8.91*t,3.23,.31,.14,GLARE);
            }
        }
    }
}
