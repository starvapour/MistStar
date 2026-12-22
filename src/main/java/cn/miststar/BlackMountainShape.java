package cn.miststar;

/** Adult, upright posture. Three soft supporting feet and three retractile climbing limbs. Units are 1/16 block. */
final class BlackMountainShape {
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
    // 24 independent 16px tiles. The carrier uses ordinary world light.
    private static final int BODY=0,BELLY=1,JOINT=2,EDGE=3,HAIR=4,PAD=5,TOE=6,CLAW=7,
            HOOD=8,STRAP=9,VALVE=10,LIQUID=11,EYE=12,IRIS=13,SPARK=14,THROAT=15,
            BROW=16,SIDE=17,RIB=18,TONGUE=19,FAT=20,SPINE=21,CREASE=22,LIP=23;
    private final Sink sink;
    private int serial;
    private BlackMountainShape(Sink out) {sink=out;}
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
        var edge=up.cross(Math.abs(up.z)>.93*up.length()?new P(0,1,0):new P(0,0,1)).unit();
        solid(t,l,a.plus(up),edge.mul(w*.5),up,edge.cross(up).unit().mul(d*.5));
    }
    static void emit(int mode,double time,double age,double phase,double step,Sink out) {
        new BlackMountainShape(out).pose(mode,time,age,phase,step);
    }
    private static double ease(double k) {double v=Math.clamp(k,0.,1.);return v*v*(3-2*v);}
    private static double band(double age,double a,double b,double c,double d){return ease((age-a)/(b-a))*(1-ease((age-c)/(d-c)));}
    private static P lerp(P a,P b,double amount) {return a.plus(b.minus(a).mul(amount));}
    private void axisBox(int tile,P center,P out,double width,double height,double depth) {
        solid(tile,0,center,new P(out.z,0,-out.x).mul(width*.5),new P(0,height*.5,0),out.mul(depth*.5));
    }
    private void base(int index,double spread,double bow,double wave,double step) {
        double a=index*Math.PI*2/3;
        var dir=new P(Math.sin(a),0,-Math.cos(a));
        var across=new P(dir.z,0,-dir.x);
        double cycle=wave-a;
        double lift=Math.max(0,(Math.cos(cycle)-.5)*2)*step;
        double distance=7.18+2.7*spread;
        var hip=dir.mul(1.65).shift(0,13.9+bow,0);
        var knee=dir.mul(6.63+1.5*spread).shift(0,9.24+1.15*lift+bow*.61,0);
        var heel=dir.mul(distance).shift(0,1.63+lift*1.43,.98*Math.sin(cycle)*step);
        link(BODY,0,hip,knee,2.35,2.11);
        link(SIDE,0,hip.plus(dir.mul(.88)).shift(0,.71,0),lerp(hip,knee,.77).plus(dir.mul(.76)),.82,1.14);
        axisBox(EDGE,knee,dir,2.28,1.88,2.24);
        axisBox(RIB,knee.plus(dir.mul(.92)),dir,1.63,1.11,.92);
        link(SPINE,0,knee,heel,1.73,1.52);
        link(BELLY,0,lerp(knee,heel,.13).minus(dir.mul(.63)),lerp(knee,heel,.77).minus(dir.mul(.54)),.91,.75);
        axisBox(PAD,heel,dir,2.02,1.62,1.94);

        axisBox(TOE,heel.shift(0,-1.1899,0),dir,2.85+spread*.81,.88,2.56);
        for(int l=-1;l<=1;l++) {
            var pad=heel.plus(dir.mul(l==0?1.73:1.34)).plus(across.mul(l*(.92+spread*.52))).shift(0,-1.3249,0);
            axisBox(PAD,pad,dir,1.01,.61,l==0?2.25:1.85);
            axisBox(BELLY,pad.plus(dir.mul(.52)).shift(0,.31,0),dir,.72,.32,1.12);
        }
        axisBox(PAD,heel.minus(dir.mul(1.27)).shift(0,-1.2849,0),dir,1.72,.69,1.37);
    }
    private void trunk(double bend,double breath) {
        box(BODY,new P(0,14.62+bend,0),5.22,4.03,4.65,0);
        box(BELLY,new P(0,15.31+bend,1.83),3.65,3.89,1.52,0);
        box(SIDE,new P(0,14.85+bend,-2.08),3.95,3.24,1.56,0);
        box(JOINT,new P(0,18.24+bend,0),3.63,4.56,3.83,0);
        box(RIB,new P(0,17.33+bend,1.97),2.36,1.07,.74,0);
        box(BODY,new P(0,22.72+bend,0),5.41,7.22,4.42,0);
        box(BELLY,new P(0,22.33+bend,2.11),3.12,6.05,1.04+breath,0);
        box(SPINE,new P(0,21.34+bend,-2.19),1.56,8.7,1.37,0);
        for(int i=0;i<3;i++){
            double q=1.52*i;
            box(RIB,new P(0,25.13-q+bend,-2.84),2.22-q*.19,.82,.62,0);
            for(int s:new int[]{-1,1}) {
                box(i==1?SIDE:EDGE,new P(s*(2.65-q*.16),24.61-q+bend,.27),1.36,.97,4.15,.24*s);
                box(RIB,new P(s*(1.98-q*.13),24.31-q+bend,2.32+breath),1.35,.71,1.1,.31*s);
            }
        }
        box(EDGE,new P(0,26.18+bend,.2),5.71,1.18,4.3,0);
        box(THROAT,new P(0,27.26+bend,.29),3.46,2.36,3.14,0);
        box(BELLY,new P(0,26.97+bend,1.85),2.32,1.65,.69,0);
        for(int s:new int[]{-1,1}){
            link(SIDE,0,new P(s*1.38,18.76+bend,-1.41),new P(s*2.94,26.36+bend,-1.5),1.21,1.32);
            link(EDGE,0,new P(s*1.32,19.33+bend,1.65),new P(s*1.65,25.83+bend,1.81),.71,.64);
        }
    }
    private void grip(int index,double fold,double shy,double taste,double lift,double bend,double swing,double age) {
        int s=index==0?0:index==1?1:-1;
        boolean back=s==0;
        var shoulder=new P(3.16*s,24.72+bend,back?-2.14:0);
        var elbow=new P(s*(7.72+1.63*shy),22.15+bend+s*.32*swing,back?-7.43:-2.1+1.67*fold);
        var wrist=new P(s*8.71,16.94+bend,back?-8.63:1.93+swing*s);
        var tip=new P(s*8.36,13.51+bend,back?-7.64:5.93+swing*s);
        if(back){
            elbow=elbow.shift(0,1.64*fold+.67*shy,.97*fold);
            wrist=lerp(wrist,new P(0,19.76+bend,-5.47),fold);
            tip=lerp(tip,new P(0,21+bend,-3.73),fold);
        } else {
            elbow=elbow.shift(-s*.88*fold,2.31*shy,1.23*shy);
            wrist=lerp(wrist,new P(s*5.84,19.56+bend,4.33),fold);
            tip=lerp(tip,new P(s*2.55,21.51+bend,4.12),fold);
            wrist=lerp(wrist,new P(s*5.4,28.34+bend,3.46),shy);
            tip=lerp(tip,new P(s*2.1,31.42+bend,5.41),shy);
            if(s==1) {
                elbow=lerp(elbow,new P(7.06,21.21+bend,3.13),lift);
                wrist=lerp(wrist,new P(5.33,23.91+bend,7.41),lift);
                tip=lerp(tip,new P(1.92,25.4+bend,8.36),lift);
            }
        }
        box(EDGE,shoulder,2.13,2.41,2.54,s*.36);
        link(BODY,0,shoulder,elbow,1.67,1.64);
        link(SIDE,0,lerp(shoulder,elbow,.24).shift(0,.48,0),elbow.shift(0,.58,0),1.42,1.48);
        box(JOINT,elbow,1.95,2.05,1.93,-s*.34);
        link(BODY,0,elbow,wrist,1.28,1.43);
        link(RIB,0,lerp(elbow,wrist,.34),lerp(elbow,wrist,.78),1.46,1.58);
        box(EDGE,wrist,1.89,1.88,1.77,s*.38);
        for(int j=0;j<3;j++) {
            double f=.21+j*.27;
            var a=lerp(wrist,tip,f-.24);
            var b=lerp(wrist,tip,f+.05);
            link(j==0?SPINE:CLAW,0,a,b,1.39-j*.36,1.54-j*.39);
            var h=b.shift(back?.24:s*.31,0,back?-.17:.18);
            link(HAIR,0,h,h.shift((back?1:s)*(.96-.1*j),.34+.22*Math.sin(age*.39+j*1.2),back?-.64:-.34),.19,.21);
        }
        link(TOE,0,lerp(wrist,tip,.77),tip,.34,.33);
        var spur=lerp(wrist,tip,.49).shift(-s*.74,.43,back?.6:.25);
        link(CLAW,0,wrist,spur,.58,.74);
        link(TOE,0,spur,lerp(wrist,tip,.77).shift(-s*.34,.37,back?.47:.1),.33,.31);
        if(s==1 && lift>.01 && taste<.98) {
            var ration=tip.shift(-.64,.59,.12);
            double z=1.-ease((taste-.6)/.4);
            box(FAT,ration,1.44*z,.81*z,1.05*z,-.23);
            box(BELLY,ration.shift(.3*z,.39*z,.04),.86*z,.24*z,.75*z,.18);
        }
    }
    private void face(double bend,double breath,double age,double shy,double mask,double tongue,double taste) {
        var o=new P(0,31.51+bend-.86*shy,.66+.35*shy);
        box(BODY,o,6.65,6.8,5.73,0);
        box(BROW,o.shift(0,3.09,-.23),5.58,1.65,4.91,0);
        box(EDGE,o.shift(0,3.82,-.56),3.94,.93,3.74,0);
        box(SIDE,o.shift(0,.12,-2.53),4.37,4.83,1.58,0);
        box(LIP,o.shift(0,-1.66,2.67),3.94,1.71,1.18,0);
        box(THROAT,o.shift(0,-1.39,3.25),2.71,.79,.35,0);
        double blink=ease((Math.sin(age*.092)-.972)/.028);
        for(int s:new int[]{-1,1}){
            var cheek=o.shift(s*2.51,.85,1.81);
            box(EDGE,cheek,2.8,3.83,2.74,.14*s);
            var eye=cheek.shift(0,.12,.7);
            box(EYE,eye,2.55,2.91,1.89,.15*s);
            box(IRIS,eye.shift(-.19*s,.08,.83),1.72,2.41,.67,.15*s);
            box(SPARK,eye.shift(-.54*s,.71,1.26),.74,.65,.29,.15*s);
            box(BROW,eye.shift(-.23*s,1.52-blink*.93,1.06),3.01,.69+blink*1.95,.91,.21*s);
            box(SIDE,o.shift(s*3.44,-.84,.61),1.17,2.63,2.77,.17*s);
            box(STRAP,o.shift(s*3.71,-.99,-.32),.57,.91,4.95,.17*s);
            link(STRAP,0,o.shift(s*3.62,-1.07,1.68),o.shift(s*2.78,-1.33-mask*1.61,3.59-mask*.8),.49,.78);
            box(VALVE,o.shift(s*3.81,-.95,.73),.54,1.21,1.38,.18*s);
            link(BROW,0,o.shift(s*2.5,2.61,-1.08),o.shift(s*3.12,3.36,-2.14),.88,1.31);
        }
        box(STRAP,o.shift(0,-1.16,-3.13),6.71,.86,.48,0);
        box(EDGE,o.shift(0,1.49,2.64),2.06,2.33,1.31,0);
        var m=o.shift(0,-1.84-2.27*mask,3.33-.89*mask+.19*breath);
        box(HOOD,m,5.63,2.59,2.08,0);
        box(STRAP,m.shift(0,1.11,.32),4.48,.58,1.45,0);
        box(HOOD,m.shift(0,-1.16,.11),4.26,1.26,1.8,0);
        box(VALVE,m.shift(0,-.08,1.06),2.63,1.94,.74,0);
        box(THROAT,m.shift(0,-.08,1.47),1.93,1.27,.25,0);
        box(LIQUID,m.shift(0,-.37+.05*breath,1.61),1.49,.56,.27,0);
        for(int s:new int[]{-1,1}){
            box(STRAP,m.shift(s*2.04,-.27,1.04),.54,2.09,.56,.27*s);
            box(VALVE,m.shift(s*1.79,-.87,1.31),.49,.67,.32,.28*s);
        }
        if(tongue>.02) {
            var mouth=o.shift(0,-1.4,3.42);
            var a=mouth.shift(.21,-.17,1.73*tongue);
            var b=mouth.shift(.48,-1.34*tongue,3.91*tongue);
            var end=mouth.shift(1.4,-4.12*tongue,4.51*tongue);
            link(TONGUE,0,mouth,a,.49,.5);
            link(TONGUE,0,a,b,.41,.44);
            link(TONGUE,0,b,end,.39,.39);
            link(LIP,0,end,end.shift(-.83,.29,.08),.31,.32);
        }
    }
    private void pose(int mode,double time,double age,double phase,double step) {
        double stretch=mode==1?ease(time/22.):mode==2?1:mode==5?1-ease(time/44.):0;
        double fold=mode==2?ease(time/19.):mode==5?1:0;
        double shy=mode==3?band(time,0,8,53,81):0;
        double lift=mode==4?band(time,0,23,43,65):0;
        double taste=mode==4?ease((time-32)/8):0;
        double mask=mode==4?band(time,11,22,45,59):0;
        double tongue=mode==4?band(time,21,33,37,45):0;
        double breath=.15*Math.sin(age*.123);
        double bend=breath+.19*step*Math.sin(phase*3)-.75*stretch-1.52*shy-.6*lift;
        for(int i=0;i<3;i++)base(i,stretch,bend,phase,step);
        trunk(bend,breath);
        for(int i=0;i<3;i++)grip(i,fold,shy,taste,lift,bend,step*Math.sin(phase),age);
        face(bend,breath,age,shy,mask,tongue,taste);
    }
}
