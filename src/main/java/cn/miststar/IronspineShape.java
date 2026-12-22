package cn.miststar;

/** Shipboard pressure suit. Units are 1/16 block. No ship radiators or bare anatomy. */
final class IronspineShape {
    record P(double x,double y,double z) {
        P plus(P v) {return new P(x+v.x,y+v.y,z+v.z);}
        P minus(P v) {return new P(x-v.x,y-v.y,z-v.z);}
        P shift(double a,double b,double c) {return new P(x+a,y+b,z+c);}
        P mul(double a) {return new P(x*a,y*a,z*a);}
        P cross(P v) {return new P(y*v.z-z*v.y,z*v.x-x*v.z,x*v.y-y*v.x);}
        double length() {return Math.sqrt(x*x+y*y+z*z);}
        P unit() {return mul(1/length());}
    }
    interface Sink {
        void face(int glow,P a,P b,P c,P d,double u,double v,double U,double V);
    }
    // Sixteen 16 px swatches in each 64 px square, with separate joint and pressure seal finishes.
    private static final int ALLOY=8, SHAFT=9, SEAL=10, RIM=11, DARK=12, BRASS=13, CERAMIC=14, SENSOR=15;
    private final Sink sink;
    private int serial;
    private IronspineShape(Sink out) {sink=out;}
    private void panel(int tile,int glow,P a,P b,P c,P d) {
        double w=Math.clamp(Math.rint(b.minus(a).length()),1,16),h=Math.clamp(Math.rint(d.minus(a).length()),1,16);
        int r=++serial*13+tile*7;
        double u=tile%8*16+r%(int)(17-w),v=tile/8*16+(r/17)%(int)(17-h);
        sink.face(glow,a.mul(.0625),b.mul(.0625),c.mul(.0625),d.mul(.0625),u+.01,v+.01,u+w-.01,v+h-.01);
    }
    private void solid(int t,int l,P o,P x,P y,P z) {
        var a=o.minus(x).minus(y).minus(z);
        var b=o.plus(x).minus(y).minus(z);
        var c=o.plus(x).plus(y).minus(z);
        var d=o.minus(x).plus(y).minus(z);
        var e=o.minus(x).minus(y).plus(z);
        var f=o.plus(x).minus(y).plus(z);
        var g=o.plus(x).plus(y).plus(z);
        var h=o.minus(x).plus(y).plus(z);
        panel(t,l,e,f,g,h);
        panel(t,l,b,a,d,c);
        panel(t,l,f,b,c,g);
        panel(t,l,a,e,h,d);
        panel(t,l,h,g,c,d);
        panel(t,l,a,b,f,e);
    }
    private void box(int t,P o,double w,double h,double d,double lean) {
        var x=new P(Math.cos(lean),Math.sin(lean),0);
        var y=new P(-x.y,x.x,0);
        solid(t,0,o,x.mul(w*.5),y.mul(h*.5),new P(0,0,d*.5));
    }
    private void link(int t,int l,P a,P b,double w,double d) {
        var up=b.minus(a).mul(.5);
        var edge=up.cross(new P(0,0,1)).unit();
        solid(t,l,a.plus(up),edge.mul(w*.5),up,edge.cross(up).unit().mul(d*.5));
    }
    private static double wave(double angle) {
        // Almost constant joint speed, with smooth reversals.
        return Math.asin(.996*Math.sin(angle))*.68;
    }
    static void emit(int mode,int side,double time,double age,double step,double stride,Sink out) {
        new IronspineShape(out).body(mode,side,time,age,step,stride);
    }
    private void body(int mode,int side,double time,double age,double step,double stride) {
        boolean replying=mode==2, startled=mode==3;
        double k=startled?Math.sin(time*.84)*Math.cos(time*.37)*.68:0;
        double speak=mode==1?Math.clamp(time/38.,0,1):replying?1:mode==4?Math.max(0,1-time/28):0;
        double swing=wave(age*.036);
        double x=.38*swing+k;
        double y=.45*wave(age*.042)-.45*speak+.23*stride*Math.cos(step*2);
        var core=new P(x,19.5+y,0);
        // Four nested ankle assemblies, each with four independently flexing joints.
        for(int s:new int[]{-1,1}) for(int f:new int[]{-1,1}) {
            double phase=step+(s*f<0?Math.PI:0);
            double lift=Math.max(0,Math.sin(phase))*1.65*stride;
            var foot=new P(s*7.35,lift,5.5*f+1.2*stride*Math.cos(phase));
            box(12,foot.shift(0,.72,0),5.3,1.44,5.5,0);
            box(f>0?1:2,foot.shift(0,2.35,0),5.8,2.27,5.2,0);
            box(5,foot.shift(s*.21,2.09,f*2.45),4.6,1.8,1.21,0);
            P prev=foot.shift(0,2.2,0);
            for(int j=0;j<4;j++) {
                double q=wave(age*.033+j*.43+s*.72+f*1.09);
                var joint=core.shift(s*(8.55-.25*j*j+.36*q),-14.5+3.44*j+.33*q,f*(5.66-.16*j*j)+q*.42);
                if(j==0)joint=joint.shift(0,lift*.6,Math.cos(phase)*stride*.56);
                link(SHAFT,0,prev,joint,3.6,3.1);
                box(j%2==0?ALLOY:RIM,joint,4.7,1.57,4.32,s*(q*.16+.045));
                box(SEAL,joint.shift(0,.18,f*2.07),2.5,1.16,.77,s*.08);
                var to=joint.shift(s*(j==3?-1.2:-.35),3.18,f*-.34);
                link((4+j+s+f+8)%8,0,joint.shift(0,.49,0),to,j==2?5.9:5.17,4.85);
                if(j==1 || j==3)box(j==1?5:0,joint.shift(s*2.26,1.43,.05),1.68,3.35,3.74,s*.16);
                prev=joint;
            }
        }
        // Recessed waist, central load, offset dark pressure shells. No head or exposed eyes.
        box(SEAL,core.shift(0,-3,0),12,6.1,9.4,.03*swing);
        box(2,core,14.85,7.37,11.19,.06*swing);
        box(6,core.shift(-2.17,3.82,-.72),12.2,7.8,11.65,-.15);
        box(3,core.shift(3.6,7.4,-1.15),10.43,7.27,9.49,.18+.033*swing);
        box(7,core.shift(-.39,9.8,.44),12.44,5.1,8.45,-.15);
        // Broken skyline of unequal, stepped basalt-like blocks. Each rises from an alloy knuckle.
        for(int i=0;i<5;i++) {
            double a=wave(age*.033+i*.84)*.48;
            double ex=(i-2)*3.57;
            double ty=switch(i){case 0->12.1;case 1->18.45;case 2->15.24;case 3->12.95;default->10.24;};
            double front=i%2==0?1.4:-2.9;
            var root=core.shift(ex*.87,6.26+(i==1?1.67:0),front);
            var tip=core.shift(ex+a,ty+a+1.22*speak*(i%2)-Math.abs(k)*1.24,front+.54*speak);
            var mid=root.plus(tip).mul(.5);
            link(SHAFT,0,root,tip,3.2,3.83);
            box((i+5)%8,mid.shift(0,-.77,0),4.17,ty*.33,5.36,.09*(2-i)+a*.09);
            box(ALLOY,mid.shift(0,ty*.153,0),3.57,1.42,4.7,.07*(2-i));
            link((i+2)%8,0,mid.shift(0,ty*.173,0),tip.shift(0,1.58,0),4.12,5.02);
            box(1+i,tip.shift(.23,1.29,-.47),3.39,1.88,4.15,.115*(i-2)+a*.11);
            if(i<4)box(5,tip.shift(-1.1,.25,2.55),1.56,2.62,1.28,-.05);
        }
        for(int s:new int[]{-1,1}) {
            // External overlapping knuckles articulate from back to front around the suit.
            for(int i=0;i<5;i++) {
                double a=wave(age*.043+i*.68+s*1.13);
                var n=core.shift(s*(6.5+Math.sin(i*.82)*1.9+.49*a),1.88+i*1.09+.78*a,-6.04+i*2.67);
                box(i%2==1?ALLOY:SHAFT,n,4.59,4.2,2.82,-s*.16);
                box(i<2?3+i:7-i,n.shift(s*1.56,.46,0),3.51,5.01-i*.22,2.87,-s*(.14+a*.11));
                box(7,n.shift(0,2.76,0),3.53,1.49,2.77,s*.11);
            }
            var vent=core.shift(s*(8.31+.42*wave(age*.051+s)),11.14+s*.73+1.7*speak,3.77);
            var bend=core.shift(s*(9.54+.89*speak),8.44+s*.48+1.43*speak,6.75);
            var elbow=core.shift(s*(8.24+.64*speak),2.47+s*.28,8.77);
            var inlet=core.shift(s*3.19,1.43,9.2);
            link(RIM,0,core.shift(6.84*s,6.87,2.24),vent,3.17,3.41);
            box(2,vent.shift(-s*.57,0,-.86),4.15,3.83,4.33,-s*.15);
            tube(vent,bend,0,s,mode,side,age,time);
            tube(bend,elbow,1,s,mode,side,age,time);
            tube(elbow,inlet,2,s,mode,side,age,time);
            for(P joint:new P[]{vent,bend,elbow,inlet}) {
                box(RIM,joint,2.51,2.41,2.62,.16*s);
                box(BRASS,joint.shift(0,0,1.17),1.45,1.38,.54,.16*s);
            }
            // Rear overlap and locking devices for the pressure shell.
            var clasp=core.shift(s*3.94,2.53,-6.33);
            box(4,clasp,5.3,9.2,3.76,-.09*s);
            box(RIM,clasp.shift(0,.24,-1.85),1.72,7.3,.7,.13*s);
            box(0,clasp.shift(.27*s,-.74,-2.21),3.43,3.66,.85,.08*s);
        }
        // Translation equipment hung from a central carrier. Interleaved bars slide open to reply.
        var module=core.shift(0,1.31,8.42);
        box(10,module.shift(0,0,-1.83),8.64,8.52,4.5,0);
        box(RIM,module,7.53,7.13,3.47,0);
        box(BRASS,module.shift(0,.14,1.34),6.18,6.48,1.19,0);
        box(DARK,module.shift(0,.23,1.92),4.78,4.71,.88,0);
        for(int j=-1;j<=1;j++) {
            double f=speak*(.68+.32*Math.cos(age*.16+j*1.59));
            box(j==0?CERAMIC:SENSOR,module.shift(j*1.37,.25+j*f,2.52),.86,1.4+2*f,.59,0);
        }
        for(int s:new int[]{-1,1}) {
            double l=s*(2.48+1.73*speak);
            box(1,module.shift(l,.97+s*.35*speak,2.28),2.31,5.53,1.31,s*.12*speak);
            box(SHAFT,module.shift(s*2.02,-2.81,2.13),1.29,.82,.61,0);
        }
    }
    private void tube(P a,P b,int i,int s,int mode,int side,double age,double time) {
        boolean selected=mode==2 && s==side;
        double t=mode==3?time*.16:mode==2?time*.05:age*.029;
        P delta=b.minus(a);
        var edge=delta.cross(new P(0,0,1)).unit();
        var front=edge.cross(delta).unit();
        link(12,0,a,b,1.77,1.45);
        for(int d:new int[]{-1,1}) {
            var offset=edge.mul(.727*d).plus(front.mul(.54));
            link(SHAFT,0,a.plus(offset),b.plus(offset),.53,.74);
        }
        int pieces=i==1?5:3;
        for(int j=0;j<pieces;j++) {
            double k=t-(i+j/(double)pieces)/3;
            boolean pulse=k-Math.floor(k)<(selected?.55:mode==3?.48:.27);
            int light=mode==3?(pulse?15:10):selected?(pulse?15:8):mode==2?2:pulse?11:5;
            int tex=mode==3||selected?(pulse?19:17):mode==2?16:pulse?18:16;
            var shift=front.mul(.76);
            link(tex,light,a.plus(delta.mul(j/(double)pieces)).plus(shift),a.plus(delta.mul((j+1.)/pieces)).plus(shift),.99,.35);
        }
    }
}
