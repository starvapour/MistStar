package cn.miststar;

import java.util.*;

final class WakeShape {
    record P(double x,double y,double z) {
        P add(P a) {return new P(x+a.x,y+a.y,z+a.z);}
        P shift(double dx,double dy,double dz) {return new P(x+dx,y+dy,z+dz);}
        P sub(P a) {return new P(x-a.x,y-a.y,z-a.z);}
        P mul(double n) {return new P(x*n,y*n,z*n);}
        P cross(P a) {return new P(y*a.z-z*a.y,z*a.x-x*a.z,x*a.y-y*a.x);}
        double norm() {return Math.sqrt(x*x+y*y+z*z);}
        P unit() {return mul(1/norm());}
    }
    interface Sink {void face(int light,int alpha,P a,P b,P c,P d,double u,double v,double U,double V);}
    private static final int[][] WIND={{0,4,6,2},{5,1,3,7},{0,1,5,4},{6,7,3,2},{1,0,2,3},{4,5,7,6}};
    private static final int SEAL=0,SUIT=1,RIM=2,PLATE=3,RUST=4,COPPER=5,GOLD=6,STAR=7,LIT=8,TRACK=9,SLATE=10,WRAP=11,WEAVE=12;
    private final Face[] hull;
    private final P[] rest;
    private record Face(float[] row,int a,int b,int c,int d) {}
    /** The whole source is one surface, including the six weight-bearing tips. There is no pedestal. */
    WakeShape(float[][] rows) {
        var points=new LinkedHashMap<P,Integer>();
        var faces=new ArrayList<Face>();
        for(var r:rows) {
            var ids=new int[4];
            int i=0;
            for(int k:WIND[(int)r[6]]) {
                P p=new P(r[(k&1)*3],r[1+((k>>1)&1)*3],r[2+(k>>2)*3]);
                ids[i++]=points.computeIfAbsent(p,q->points.size());
            }
            faces.add(new Face(r,ids[0],ids[1],ids[2],ids[3]));
        }
        hull=faces.toArray(Face[]::new);
        rest=points.keySet().toArray(P[]::new);
    }
    private static void beam(Sink out,int t,int glow,P a,P b,double w,double d) {
        var y=b.sub(a).mul(.5);
        var mid=a.add(y);
        var x=y.cross(Math.abs(y.z/y.norm())<.93?new P(0,0,1):new P(1,0,0)).unit().mul(w*.5);
        shell(out,t,glow,mid,x,y,x.cross(y).unit().mul(d*.5));
    }
    private static void box(Sink out,int t,int light,P c,double w,double h,double d) {
        shell(out,t,light,c,new P(w*.5,0,0),new P(0,h*.5,0),new P(0,0,d*.5));
    }
    private static void shell(Sink out,int t,int glow,P c,P x,P y,P z) {
        var p=new P[8];
        for(int i=0;i<8;i++)p[i]=c.add((i&1)==0?x.mul(-1):x).add((i&2)==0?y.mul(-1):y).add((i&4)==0?z.mul(-1):z);
        for(var f:WIND) {
            var a=p[f[0]];var b=p[f[1]];var e=p[f[2]];var d=p[f[3]];
            double u=t%8*16+.03,v=128+t/8*16+.03;
            out.face(glow,255,a,b,e,d,u,v,u+Math.clamp(Math.rint(a.sub(b).norm()*19),1,15)-.04,
                     v+Math.clamp(Math.rint(a.sub(d).norm()*19),1,15)-.04);
        }
    }
    private static P map(P a,double age,double write) {
        double x=(a.x-8)*.096,y=a.y*.10,z=(a.z-8)*.10;
        double leg=Math.clamp((.53-y)*3,0,1);
        double phase=age*.124+z*8+(x>0?0:Math.PI);
        double shift=leg*Math.sin(phase)*.035*(1-write);
        double lift=leg*Math.max(0,Math.cos(phase))*.038*(1-write);
        double press=write*Math.clamp((.36-z)*.097,0,.067);
        return new P(x+.009*Math.sin(age*.065)*(1-leg),.038+y+lift+(1-leg)*(.012*Math.sin(age*.097)-press),
                z+.087+shift+.04*Math.cos(age*.049)*(1-write));
    }
    private static P base(double x,double y,double z,double age,double write) {
        return map(new P(x,y,z),age,write);
    }
    private static P trace(double t) {return new P(WakeMotion.x(t),.062,WakeMotion.z(t));}
    void draw(double age,double phase,int point,boolean recorded,Sink out) {
        double write=phase<0?0:Math.clamp(phase/14,0,1);
        var q=new P[rest.length];
        for(int i=0;i<rest.length;i++)q[i]=map(rest[i],age,write);
        for(var f:hull) {
            float[] r=f.row;
            out.face(3,255,q[f.a],q[f.b],q[f.c],q[f.d],r[7]+.016,r[8]+.016,r[9]-.016,r[10]-.016);
        }
        // Separate suit collar, flexible side gaiters, dorsal fastening and visor rim.
        var back=base(8,8.9,8.92,age,write);
        box(out,SUIT,3,back,.771,.263,.57);
        box(out,RIM,3,back.shift(0,.12,.02),.643,.126,.53);
        box(out,WEAVE,3,back.shift(0,.18,.033),.508,.09,.396);
        for(int s:new int[]{-1,1}) {
            var lens=base(8+3.61*s,8.13,4.44,age,write);
            box(out,SEAL,3,lens,.111,.326,.145);
            box(out,COPPER,4,lens.shift(s*.028,.008,-.062),.078,.267,.083);
            box(out,PLATE,4,lens.shift(s*.031,.056,-.106),.054,.073,.034);
            var top=base(8+s*2.66,10.2,5.24,age,write);
            beam(out,SUIT,3,lens.shift(0,.122,0),top,.106,.125);
            beam(out,RUST,3,lens.shift(-.004*s,.122,-.069),top.shift(0,.006,-.049),.05,.074);
            var anchor=base(8+s*3.70,6.46,6,age,write);
            beam(out,SEAL,3,lens.shift(0,-.125,0),anchor,.135,.113);
            var tank=back.shift(.377*s,-.105,.08);
            box(out,SLATE,3,tank,.155,.326,.625);
            for(int i=0;i<3;i++) {
                var rib=tank.shift(s*.039,.012,-.19+i*.193);
                box(out,i==1?COPPER:RIM,3,rib,.14,.337,.089);
                box(out,i==1?RUST:SUIT,3,rib.shift(s*.058,0,0),.068,.235,.097);
            }
            box(out,PLATE,3,tank.shift(0,-.033,.314),.128,.163,.058);
            var lower=base(8+s*2.32,6.7,4.52,age,write);
            box(out,SUIT,3,lower,.273,.113,.109);
            box(out,COPPER,3,lower.shift(0,-.047,-.043),.218,.054,.046);
            var buckle=base(8+1.74*s,10.72,7.81,age,write);
            box(out,SUIT,3,buckle,.113,.115,.54);
            box(out,COPPER,4,buckle.shift(0,.058,-.081),.139,.05,.127);
            box(out,PLATE,4,buckle.shift(0,.069,-.093),.069,.049,.053);
            // Three individually seated ankle rings on either side. No claim about species-wide arm counts.
            for(int i=0;i<3;i++) {
                var ring=base(8+s*(i==2?5.11:5.7),2.36,5.25+i*3.38,age,write);
                box(out,SUIT,3,ring,.183,.095,.165);
                box(out,i==0?WRAP:RIM,3,ring.shift(0,.037,.013),.208,.042,.137);
            }
        }
        var brow=base(8,10.49,5.5,age,write);
        box(out,SUIT,3,brow,.612,.099,.177);
        box(out,COPPER,4,brow.shift(0,.017,-.078),.49,.079,.065);
        box(out,PLATE,4,brow.shift(0,.021,-.114),.167,.056,.048);
        var clasp=base(8,6.64,4.08,age,write);
        box(out,SEAL,3,clasp,.245,.133,.123);
        for(int i=-1;i<=1;i++)box(out,RIM,3,clasp.shift(i*.059,-.003,-.066),.03,.091,.036);
        // The port writing tip is anchored to an original corner of the extending left arm.
        var root=base(4.5,2.5,1,age,write);
        box(out,SEAL,4,root.shift(.022,.026,.022),.124,.128,.109);
        box(out,COPPER,4,root.shift(.018,.006,-.017),.099,.066,.094);
        double progress=Math.clamp((phase-14)/(WakeMotion.DRAW-14.),0,1);
        var pen=root.shift(-.034,-.052,-.082).mul(1-write).add(trace(progress).shift(0,.017,0).mul(write));
        P prior=root;
        for(int i=1;i<=9;i++) {
            double u=i/9.,s=Math.sin(u*Math.PI);
            var b=root.mul(1-u).add(pen.mul(u)).shift(-.102*s,.081*s,-.055*s);
            var delta=b.sub(prior);
            beam(out,i==3||i==6?RIM:i==9?PLATE:WEAVE,3,prior.sub(delta.mul(.09)),b.add(delta.mul(.09)),.079-.004*i,.067-.003*i);
            prior=b;
        }
        for(int i=0;i<42 && i/42.<progress;i++) {
            var a=trace(i/42.);
            var b=trace(Math.min(progress,(i+1.)/42));
            if(a.sub(b).norm()<.000001)continue;
            boolean covered=(i+1.)/42<(point/3.);
            beam(out,recorded?PLATE:covered?LIT:TRACK,recorded?7:covered?12:8,a,b,.032,.026);
        }
        if(phase>=WakeMotion.DRAW && point<3 && !recorded) {
            var a=trace(WakeMotion.target(point));
            var p=new P(a.x,WakeMotion.MARK_HEIGHT,a.z);
            box(out,GOLD,14,p,.118,.119,.09);
            box(out,STAR,15,p.shift(0,0,-.034),.067,.067,.05);
            double d=.101+.013*Math.sin(age*.28);
            for(int s:new int[]{-1,1})box(out,GOLD,14,p.shift(s*d,0,0),.022,.085,.02);
        }
        // Optical corners distinguish the recording from a live arrival.
        for(int i:new int[]{-1,1}) for(int d:new int[]{-1,1}) {
            var a=new P(i*.636,.014,d*.616);
            box(out,TRACK,7,a.shift(-.053*i,0,0),.139,.021,.023);
            box(out,LIT,9,a.shift(0,0,-.062*d),.023,.016,.126);
        }
    }
}
