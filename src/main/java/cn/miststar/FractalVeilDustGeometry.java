package cn.miststar;

import java.util.*;
import static java.lang.Math.*;

/**
 * An illustrated volume, not a population. Coordinates are relative to the
 * gallery lens centre; degrees of magnification never select an individual.
 */
public final class FractalVeilDustGeometry {
    private FractalVeilDustGeometry() {}
    public enum Layer { MIST, DUST, SILK, GRAIN }
    public record Mark(Layer layer,double x,double y,double z,double width,int rgb,int alpha) {}
    private record Point(double x,double y,double z) {
        Point plus(double a,double b,double c){return new Point(x+a,y+b,z+c);}
        Point mix(Point b,double k){return plus(k*(b.x-x),k*(b.y-y),k*(b.z-z));}
    }
    private record Seed(Point p,Layer layer,double width,int rgb,int alpha,double flicker,boolean extra) {}
    private static final List<Seed> ART = new Plate().bake();
    private static final List<Seed> REVEALED = new Plate().portrait();
    private static final class Plate {
        final Random r=new Random(0x153072526L);
        final ArrayList<Seed> out=new ArrayList<>();
        double g(){return r.nextGaussian();}
        double t(){return r.nextDouble();}
        final int[] palette={0x6481ff,0x46e0f7,0x5cecc5,0xfcc369,0xff8179,0xe968ae,0xb580ff};
        void place(Point p,Layer l,double w,int c,int a,boolean extra){
            out.add(new Seed(p,l,w,c,a,t()*2*PI,extra));
        }
        void vein(Point a,Point b,int n,int order,int color,boolean extra) {
            double bend=g()*.085*order, twist=g()*.074*order;
            Point prev=a;
            for(int i=1;i<=n;i++) {
                double u=(double)i/n,fall=sin(u*PI);
                Point q=a.mix(b,u).plus(twist*fall,.04*order*g()*fall+bend*fall,.032*order*g()*fall);
                double len=hypot(hypot(q.x-prev.x,q.y-prev.y),q.z-prev.z);
                int m=max(1,(int)ceil(len/(.025+.018*order)));
                int c=palette[floorMod(color+(int)(u*2.4),palette.length)];
                for(int j=0;j<m;j++) {
                    Point p=prev.mix(q,(double)j/m);
                    double w=.022+.041*order;
                    place(p,Layer.SILK,w*(.72+.55*t()),order==3?0xcbefff:order==2?0xa3dbff:0x96c1fa,72+order*29,extra);
                }
                if(i%2==0)place(q,Layer.MIST,(.4+.45*t())*order,c,28+order*5,extra);
                for(int k=0;k<order*2+1;k++) {
                    double spread=(.025+.061*order)*(.45+t()*1.7);
                    Point p=q.plus(g()*spread,g()*spread,g()*spread);
                    int tint=t()<.25?palette[floorMod(color+(int)(3*t()),7)]:c;
                    place(p,Layer.DUST,.041+.096*pow(t(),3),tint,100+(int)(t()*132),extra||k>=order+2);
                }
                if(order>1 && i<n && i%(order==3?5:4)==2){
                    double sign=t()<.5?-1:1;
                    double dx=b.x-a.x,dy=b.y-a.y,dz=b.z-a.z;
                    Point tip=q.plus(.21*dx-sign*.25*dy,.21*dy+sign*.25*dx,.18*dz+.19*g());
                    vein(q,tip,order==3?10:5,order-1,color+(int)(u*3)+1,extra||order==2);
                }
                prev=q;
            }
        }
        // Alternate chapter illustration only. Three rings are an artistic
        // reading of "several"; no shell, thread or organ is solid geometry.
        List<Seed> portrait(){
            for(int i=0;i<1650;i++){
                double a=t()*2*PI,b=asin(t()*2-1),f=1+g()*.045;
                Point p=new Point(3.9*cos(a)*cos(b)*f,2.35*sin(b)*f,2.45*sin(a)*cos(b)*f);
                place(p,Layer.DUST,.035+t()*.086,t()<.5?0xb5d3ff:0x7bc3ff,38+(int)(t()*94),false);
                if(i%5==0)place(p,Layer.MIST,.6+t()*1.2,0x6595ed,22,false);
            }
            for(int ring=0;ring<3;ring++){
                double r=ring*.63+.38;
                for(int i=0;i<158;i++){
                    double a=i*2*PI/158,s=(1.68-.24*ring)*cos(a),h=(.44+.14*ring)*sin(a),z=sin(a)*.92;
                    Point p=new Point(s*cos(r)-h*sin(r)+.49*cos(2*r),s*sin(r)+h*cos(r)+.32*sin(2*r),z+.25*ring);
                    place(p,Layer.SILK,.132,0xbbddff,176,false);
                    if(i%5==0)place(p,Layer.MIST,.65,0x5da2ff,62,false);
                    if(i%24==0){
                        double dir=atan2(p.y/2.35,p.x/3.9);
                        double dr=.095+.14*g();
                        for(int k=0;k<110;k++){
                            double u=k/110.,v=u*2,angle=dir+dr*sin(6*u)+u*.11;
                            Point q=p.mix(new Point(3.9*cos(angle),2.35*sin(angle),p.z),v);
                            q=q.plus(.022*g(),.022*g(),sin(v*PI)*.47);
                            place(q,Layer.SILK,.085,0x95ceff,(int)(138*(1-pow(u,2))),false);
                            if(k>53 && k%3==0)place(q,Layer.MIST,.4+u,0x9bbdff,(int)(67*(1-u)),false);
                        }
                    }
                }
            }
            return List.copyOf(out);
        }
        List<Seed> bake(){
            // Each plate has a different broken gesture, not a closed contour.
            double[][] strokes={
              {-6.9,-1.7,-1.5, -4.2,-1.5,-.7, -1.45,.46,.1, .74,.21,1.4, 3.56,2.65,1.6, 6.15,2.95,1},
              {-5.7,2.68,.6, -3.55,2.06,.3, -2.6,.93,-.6, 1,-.55,-1.1, 2.71,-2.2,-1.6, 5.1,-3.2,-2.1},
              {-3.2,-3.36,1.6,-.3,-1.1,1.3,2.0,-1,.18,4.01,.09,.83,6.86,-.08,.6},
              {-2.1,3.54,-2.1,-.16,2.14,-1.7,1.1,2.26,-1.2,3.48,1.46,-1.4}
            };
            int h=0;
            for(double[] s:strokes){
                for(int k=3;k<s.length;k+=3) {
                    Point a=new Point(s[k-3],s[k-2],s[k-1]), b=new Point(s[k],s[k+1],s[k+2]);
                    vein(a,b,h==0?20:16,h==0||h==2?3:2,(h*3+k/3+4)%7,h==3);
                }
                h++;
            }
            for(int i=0;i<900;i++){
                Point p=new Point((t()-.5)*15,(t()-.5)*9,(t()-.5)*6);
                place(p,Layer.GRAIN,.028+t()*.044,0x97add2,28+(int)(t()*48),false);
            }
            return List.copyOf(out);
        }
    }
    /** Radians yaw/pitch; normalized loop phase; opt-in silver pulse and soft
     * close-up fade are presentation controls, not a distance sensor. */
    public static List<Mark> frame(boolean portrait,double yaw,double pitch,boolean dense,boolean pulse,double phase,double close) {
        if(!Double.isFinite(yaw)||!Double.isFinite(pitch)||!Double.isFinite(phase)||!Double.isFinite(close))
            throw new IllegalArgumentException("invalid gallery coordinates");
        double f=portrait?0:min(1,max(0,close)); f=f*f*(3-2*f);
        final double cy=cos(yaw),sy=sin(yaw),cp=cos(pitch),sp=sin(pitch);
        ArrayList<Mark> screen=new ArrayList<>(ART.size());
        for(Seed s:portrait?REVEALED:ART){
            if(s.extra&&!dense)continue;
            Point v=s.p;
            double x=v.x*cy+v.z*sy, d=v.z*cy-v.x*sy, y=v.y*cp-d*sp, z=d*cp+v.y*sp;
            double a=s.alpha,w=s.width; int c=s.rgb;
            if (s.layer==Layer.GRAIN) {
                a*=f;
            } else {
                if(!portrait&&pulse&&s.layer==Layer.SILK){
                    double t=2*PI*(phase-floor(phase))+v.x*1.55-v.y*.81+v.z*.74+s.flicker*.12;
                    double k=pow(.5+.5*cos(t),4);
                    a+=k*53;
                    if(k>.001)c=(int)((c>>16)*(1-k)+229*k)<<16|(int)(((c>>8)&255)*(1-k)+247*k)<<8|255;
                }
                // Same coordinates throughout; local contrast falls into uncorrelated grain.
                a*=(1-f)*(1-f); w*=1+f*.94;
            }
            if(round(a)>0)screen.add(new Mark(s.layer,x,y,z,w,c,(int)round(a)));
        }
        screen.sort(Comparator.comparingDouble(Mark::z));
        return List.copyOf(screen);
    }
}
