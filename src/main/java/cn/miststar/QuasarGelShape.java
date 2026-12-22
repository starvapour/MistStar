package cn.miststar;

import java.util.*;
import static java.lang.Math.*;

/** Quasar Gel Folk 0.1.0 adapted to the floating navigator at full size */
final class QuasarGelShape {
    private QuasarGelShape() {}
    public enum Part { NUCLEUS, BELT, MOTES, DEVICE, MANTLE }
    public record V(double x, double y, double z) {
        public V sub(V b){return new V(x-b.x,y-b.y,z-b.z);}
        V add(V b){return new V(x+b.x,y+b.y,z+b.z);}
        V mul(double s){return new V(x*s,y*s,z*s);}
        public double dot(V b){return x*b.x+y*b.y+z*b.z;}
        public V cross(V b){return new V(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x);}
        public V unit(){return mul(1/sqrt(dot(this)));}
        V tx(double a){return new V(x,y*cos(a)-z*sin(a),y*sin(a)+z*cos(a));}
        V tz(double a){return new V(x*cos(a)-y*sin(a),x*sin(a)+y*cos(a),z);}
        V ty(double a){return new V(x*cos(a)-z*sin(a),y,x*sin(a)+z*cos(a));}
        V tilt(){return tx(-.49).tz(.28);}
    }
    // The mantle is a triangular mesh; other faces are planar quads
    public record Face(Part part, int argb, V a, V b, V c, V d, V normal) {}
    private static final int N=16, H=10;
    private static final int[] DOTS={0xfcbbb0,0x7eeef6,0xffd282,0xf5ecfd,0xaba5ff,0x96ffcf,0xe381b8};
    private static int mix(int a,int b,double u) {
        int c=0;
        for(int sh=0;sh<24;sh+=8) c|=((int)round(((a>>sh)&255)*(1-u)+((b>>sh)&255)*u))<<sh;
        return c;
    }
    private static final int[][] SIDE={{0,4,6,2},{1,3,7,5},{0,1,5,4},{2,6,7,3},{0,2,3,1},{4,5,7,6}};
    private static void cube(List<Face> out,Part k,V mid,double dx,double dy,double dz,double turn,int col) {
        V[] p=new V[8];
        for(int i=0;i<8;i++) p[i]=new V((i&1)==0?-dx:dx,(i&2)==0?-dy:dy,(i&4)==0?-dz:dz).ty(turn).add(mid).tilt();
        for(int s=0;s<6;s++){
            int[] w=SIDE[s];
            V a=p[w[0]],b=p[w[1]],c=p[w[2]],d=p[w[3]];
            out.add(new Face(k,0xff000000|col,a,b,c,d,b.sub(a).cross(c.sub(a)).unit()));
        }
    }
    private static V knot(int i,int j,double t) {
        if(j==0) return new V(0,-.496,0);
        if(j==H) return new V(0,.53,0);
        double a=2*PI*i/N, b=PI*(j/(double)H-.5), y=sin(b), l=cos(b);
        double f=.58+.019*sin(t+3*a)*l+.042*sin(3*a-3*b)*l+.026*cos(5*a+2*b)*l;
        f+=.16*pow(max(0,cos(a-.35)*cos(b-.35)),14)+.135*pow(max(0,cos(a-3.1)*cos(b+.39)),12);
        f-=.048*pow(max(0,cos(a-2.3)*cos(b-.18)),8);
        return new V(l*cos(a)*f*1.15, y*f*.925, l*sin(a)*f);
    }
    private static void mantle(List<Face> out,V a,V b,V c,int color){
        V normal=b.sub(a).cross(c.sub(a)).unit();
        out.add(new Face(Part.MANTLE,color,a,b,c,c,normal));
    }
    /** Eight-second art loop. No entity state is read or changed. */
    private static List<Face> build(double ticks){
        double t=2*PI*((ticks%160)/160);
        List<Face> out=new ArrayList<>(792);
        cube(out,Part.NUCLEUS,new V(0,0,0),.06,.054,.06,t,0xfff4b1);
        for(int s:new int[]{-1,1}) cube(out,Part.NUCLEUS,new V(0,s*.066,0),.028,.012,.028,t,0xff9e76);
        for(int i=0;i<16;i++){
            double a=2*PI*i/16+2*t;
            cube(out,Part.BELT,new V(.118*cos(a),0,.118*sin(a)),.010,.008,.019,a,
                mix(0xfb8379,0xffe9ac,.5+.5*sin(2*a+t)));
        }
        for(int i=0;i<64;i++){
            int n=i%32; double q=n/31.0;
            double r=.2+.174*q, a=i/32*PI+q*5.30+t+.003*sin(i*7.59);
            double h=.045*sin(i*5.554)+.029*cos(3*a+t);
            double glow=.5+.5*sin(3*t+9*i+.35*sin(t)), w=.009+.006*glow+.005*(i%7==0?1:0);
            int col=mix(0x625482,DOTS[i%DOTS.length],.55+.45*glow);
            cube(out,Part.MOTES,new V(r*cos(a),h,r*sin(a)),w,w,w,a,col);
        }
        // A small external transducer seated against the near side of the gel
        cube(out,Part.DEVICE,new V(-.211,-.048,-.410),.065,.046,.117,.39,0x45445d);
        cube(out,Part.DEVICE,new V(-.242,-.051,-.480),.083,.053,.015,.39,0xd49362);
        cube(out,Part.DEVICE,new V(-.25,-.055,-.515),.103,.061,.042,.39,0x282541);
        cube(out,Part.DEVICE,new V(-.28,-.055,-.559),.076,.037,.020,.39,0xa06244);
        cube(out,Part.DEVICE,new V(-.29,-.055,-.577),.055,.020,.014,.39,0x70cbdd);
        for(int i:new int[]{-1,1}) cube(out,Part.DEVICE,new V(-.268+.067*i,-.027,-.558+.027*i),.010,.014,.021,.39,0xffc985);
        V[][] p=new V[H+1][N];
        for(int j=0;j<=H;j++)for(int i=0;i<N;i++) p[j][i]=knot(i,j,t);
        for(int j=0;j<H;j++)for(int i=0;i<N;i++){
            int next=(i+1)%N;
            double w=.5+.5*cos(2*PI*i/N+t+j*.57);
            int rgb=mix(mix(0x6646ac,0x2487ae,j/9.0),0x70e9da,w*w*.86);
            int alpha=88+(j<2||j>7?26:0)+(int)(12*cos(i*.79+j+t));
            int c=(alpha<<24)|rgb;
            if(j>0)mantle(out,p[j][i],p[j+1][i],p[j][next],c);
            if(j<H-1)mantle(out,p[j][next],p[j+1][i],p[j+1][next],c);
        }
        return List.copyOf(out);
    }
    private static final List<List<Face>> FRAMES=new ArrayList<>(),POINTER=new ArrayList<>();
    static {
        for (int i=0;i<80;i++) FRAMES.add(build(i*2));
        for (int i=0;i<=8;i++) {
            var faces=new ArrayList<Face>();
            for (int j=0;j<i;j++) {
                double r=.052-.003*j;
                cube(faces,Part.MANTLE,new V(.56+j*.042,-.018*j,-.051-.016*j),.035,r,r,-.32,0x8f74d5cc);
            }
            POINTER.add(List.copyOf(faces));
        }
    }
    static List<Face> body(int frame) { return FRAMES.get(Math.floorMod(frame,80)); }
    static List<Face> arm(int step) { return POINTER.get(step); }
    static int tint(Face f,int mode,int i,int tick) {
        if (mode==0 || f.part()!=Part.MOTES) return f.argb();
        double pulse=.5+.5*cos(2*PI*tick/(mode==1?13:8));
        double brightness=mode==2 && (i/6)%3==0?.20:.32+.68*pulse;
        int rgb=mix(0x1a1733,f.argb(),brightness);
        return 0xff000000|mix(rgb,0xffe8bc,mode==2 && (i/6)%3==0?0:.36*pow(pulse,3));
    }
    static float u(Face f,V v) {return f.part()==Part.MANTLE ? .5f+.46f*(float)v.x():.03125f;}
    static float v(Face f,V v) {return f.part()==Part.MANTLE ? .5f-.82f*(float)v.y():.03125f;}
}
