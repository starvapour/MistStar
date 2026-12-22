package cn.miststar;

/** Ch.158: tip first, sack draped over the collar, braces spread, then buoyancy returns. */
final class SkyRecovery {
    private SkyRecovery(){}
    record Point(double x,double y,double z) {
        Point add(Point b){return new Point(x+b.x,y+b.y,z+b.z);}
        Point sub(Point b){return new Point(x-b.x,y-b.y,z-b.z);}
        Point scale(double a){return new Point(x*a,y*a,z*a);}
        Point cross(Point b){return new Point(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x);}
        Point unit(){return scale(1/Math.max(1e-8,Math.sqrt(x*x+y*y+z*z)));}
    }
    interface Sink {void face(int tile,Point a,Point b,Point c,Point d);}
    private static final Point UP=new Point(0,1,0);
    private static double ease(double f){f=Math.clamp(f,0,1);return f*f*(3-2*f);}
    static float inflation(float t){return (float)ease((t-106)/134);}
    static float brace(float t){return (float)(ease((t-12)/31)*(1-ease((t-201)/39)));}
    static float angle(float t){return (float)((.245+.031*Math.sin(t*.19)*brace(t))*(1-ease((t-158)/82)));}
    static float seat(float t){return (float)(1.1184*Math.cos(angle(t))-.023+.106*inflation(t));}
    static float reach(float amount){return .31f+.69f*amount;}
    static float inset(float amount){return 3.18f+6.52f*amount;}
    static float lookout(float reach){return (float)ease(1-reach*3.8);}
    private static void link(Sink out,int tile,Point a,Point b,double width) {
        var axis=b.sub(a);var x=axis.cross(UP).unit().scale(width*.5);var y=axis.cross(x).unit().scale(width*.5);
        var A=a.sub(x).sub(y);var B=a.add(x).sub(y);var C=a.add(x).add(y);var D=a.sub(x).add(y);
        var E=A.add(axis);var F=B.add(axis);var G=C.add(axis);var H=D.add(axis);
        out.face(tile,A,B,F,E);out.face(tile,B,C,G,F);out.face(tile,C,D,H,G);out.face(tile,D,A,E,H);
        out.face(tile,A,D,C,B);out.face(tile,E,F,G,H);
    }
    // In ocular-local model pixels, between the crystal cover and sclera.
    static void capillaries(Sink out) {
        for(int side=-1;side<=1;side+=2) {
            var fork=new Point(.49*side,.03*side,.837);
            link(out,0,new Point(.66*side,.40*side,.837),fork,.096);
            link(out,0,fork,new Point(.32*side,-.24*side,.837),.074);
            link(out,0,fork,new Point(.64*side,-.39*side,.837),.063);
        }
    }
    static void arms(float t,Sink out) {
        double r=brace(t),a=angle(t);
        if(r<.018)return;
        double y=seat(t)-.291*Math.cos(a);
        double x=(.291-1.1184)*Math.sin(a);
        for(int i=0;i<7;i++) {
            double b=i*Math.PI*2/7+.13;
            double c=Math.cos(b),s=Math.sin(b);
            boolean support=i%2==0;
            var root=new Point(x+.146*c,y+.045*c,.146*s);
            var elbow=new Point(x+(.15+.145*r)*c,y+r*(support?-.13:.115+.065*Math.sin(t*.28+i)),(.15+.19*r)*s);
            var tip=support?new Point(.543*c,.019,.543*s):
                    new Point(.57*c,.59+.21*Math.cos(t*.21+i),.57*s);
            var wrist=elbow.scale(.47).add(tip.scale(.53)).add(new Point(c*.073,support?.071:.105,s*.073));
            var end=root.scale(1-r).add(tip.scale(r));
            var mid=root.scale(1-r).add(wrist.scale(r));
            link(out,0,root,elbow,.078*r);
            link(out,0,elbow,mid,.057*r);
            link(out,1,mid,end,.032*r);
        }
    }
}
