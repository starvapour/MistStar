package cn.miststar;

import java.util.ArrayList;
import java.util.List;
import static java.lang.Math.*;

/** Vinefolk 0.1.0 at authored scale, foot origin and Y up */
final class VinefolkShape {
    private VinefolkShape(){}
    public record V(double x,double y,double z){
        public V add(V b){return new V(x+b.x,y+b.y,z+b.z);}
        public V mul(double k){return new V(x*k,y*k,z*k);}
        public V cross(V b){return new V(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x);}
        public double dot(V b){return x*b.x+y*b.y+z*b.z;}
        public V unit(){return mul(1/sqrt(dot(this)));}
    }
    public record Box(String name,V center,V x,V y,V z,int material){
        public V normal(int f){return (f<2?x:f<4?y:z).unit().mul((f&1)==0?1:-1);}
        public V point(int f,int k){
            int b=FACES[f][k];
            return center.add(x.mul((b&1)-.5)).add(y.mul(((b>>1)&1)-.5)).add(z.mul(((b>>2)&1)-.5));
        }
    }
    private static final int[][] FACES={{5,1,3,7},{0,4,6,2},{6,7,3,2},{0,1,5,4},{4,5,7,6},{1,0,2,3}};
    public static float u(int material,int f,int k){return material==16?(k==1||k==2?63.96f:48.04f)/64:(8*f+(k==1||k==2?7.96f:.04f))/64;}
    public static float v(int material,int f,int k){return material==16?(k>=2?.04f:15.96f)/128:(8*material+(k>=2?.04f:7.96f))/128;}
    private static final V BACK=new V(0,0,1), UP=new V(0,1,0);
    private final ArrayList<Box> boxes=new ArrayList<>();
    private V beam(String name,V a,V b,V face,double w,double d,int color,double joint){
        V length=b.add(a.mul(-1)), y=length.unit(), x=y.cross(face).unit(), z=x.cross(y);
        boxes.add(new Box(name,a.add(b).mul(.5),x.mul(w),length.add(y.mul(joint)),z.mul(d),color));
        return b;
    }
    private static V radial(double a){return new V(cos(a),0,sin(a));}
    private double rest,wave,move,step;
    private void foot(int i,double a,double reach){
        V dir=radial(a),side=radial(a+PI/2);
        double t=step+(i%2)*PI;
        var offset=new V(0,1.04*move*max(0,sin(t)),move*cos(t)*1.32);
        V p=new V(0,3.5,0);
        p=beam("root"+i+".elbow",p,dir.mul(reach*.53).add(UP.mul(1.34)).add(offset.mul(.58)),side,.96,.94,1,.18);
        p=beam("root"+i+".heel",p,dir.mul(reach*.81).add(UP.mul(.46)).add(side.mul(.53)).add(offset),side,.66,.59,0,.11);
        beam("root"+i+".pad",p,p.add(dir.mul(reach*.31)).add(side.mul(.55)),side,.92,.68,0,.06);
    }
    private void leaf(String id,V p,double az,double pitch,double size,double curl,double jitter){
        V h=radial(az),across=radial(az+PI/2);
        double[] widths={.78,1.57,1.98,1.34,.64};
        double[] crinkle={0,-.65,.12,-.83,-1.50};
        for(int i=0;i<5;i++){
            double t=pitch-.17*i+curl*crinkle[i]+jitter;
            V dir=h.mul(cos(t)).add(UP.mul(sin(t)));
            V face=h.mul(-sin(t)).add(UP.mul(cos(t))).add(across.mul(-.94-.16*i));
            p=beam(id+"."+i,p,p.add(dir.mul(size*.96)),face,size*widths[i]*1.16,size*(.32-.018*i),5+i,.10);
        }
    }
    private void branch(int n,V start,double az,double sweep,double lift,double curl,double phase){
        V p=start;
        for(int i=0;i<6;i++){
            double pitch=lift+(n==0?.88*wave:0)+.22*sin(i*.96)+.15*curl+.056*phase;
            double a=az+(n==0?.26*wave*sin(2*step):0)+sweep*(i-1.8)*.11;
            V v=radial(a).mul(cos(pitch)).add(UP.mul(sin(pitch)));
            p=beam("branch"+n+"."+i,p,p.add(v.mul(1.26)),radial(a+PI/2),.73-i*.067,.68-i*.05,3+i/4,.11);
            if(i==1||i==3||i==5){
                double delta=i==1?1.37*sweep:i==3?-1.21*sweep:0;
                double angle=i==1?.71:i==3?.23:.90;
                leaf("branch"+n+".leaf"+i,p,a+delta,angle,i==5?1.13:1.04,curl,phase*.075);
            }
        }
    }
    private void sculpt(double angle,double droop){
        double s=sin(angle),c=cos(angle);
        foot(0,.71,4.7); foot(1,2.39,4.1);foot(2,3.93,4.95);foot(3,5.52,4.58);
        if(rest>.01){
            for (int i=0;i<7;i++){
                double a=i*2*PI/7;
                boxes.add(new Box("soil."+i,radial(a).mul(3.55).add(UP.mul(.34*rest)),radial(a).mul(2.8),UP.mul(.68*rest),radial(a+PI/2).mul(3.54),16));
            }
            boxes.add(new Box("soil",new V(0,.41*rest,0),new V(4.9,0,0),UP.mul(.82*rest),new V(0,0,5.4),16));
        }
        V p=new V(0,3.50,0);
        for(int j=0;j<12;j++){
            double t=(j+1)/12.0;
            V next=new V(1.38*sin(2*PI*t)+t*.62*s,3.5+19.15*t,.62*sin(PI*t)+.4*t*c);
            var lowered=new V(-2.6*sin(2*PI*t),3.5+5.1*sin(PI*t*.94)+.25*s*t,9*t-1.2*sin(1.9*PI*t));
            next=next.mul(1-rest).add(lowered.mul(rest));
            p=beam("stem."+j,p,next,BACK,1.74-.73*t,1.45-.48*t,2+j/4,.13);
            if(j==3) branch(0,p,-.18+.12*s-.53*rest,1,.31-.18*rest,droop,c);
            if(j==7) branch(1,p,PI+.16+.13*s+.28*rest,1,.42-.16*rest,droop,-c);
            if(j==5) leaf("back",p,1.5+.3*c,.60,.91,droop,s*.09);
            if(j==1) leaf("lower",p,3.35+.11*s,.28,.79,droop,c*.08);
        }
        double[] widths={1.05,1.5,2.04,1.67,1.04,.58};
        for(int j=0;j<6;j++){
            double tilt=.12+.092*j+.075*s-.25*cos(j*.85)+droop*.22*(j+1);
            V dir=new V(-sin(tilt),cos(tilt),.15*sin(.5*j+angle)).unit();
            dir=dir.mul(1-rest).add(new V(-.66,.19+.07*c,.41).mul(rest)).unit();
            p=beam("bud."+j,p,p.add(dir.mul(.88)),BACK,widths[j],.83*widths[j],10+j,.06);
        }
    }
    static List<Box> pose(int frame,int mode,int weight) {
        var m=new VinefolkShape();
        m.step=frame*2*PI/32;
        double strength=weight/8.;
        m.rest=mode==2?strength:0;
        m.wave=mode==1?strength:0;
        m.move=(mode==3 || mode==4)?strength:0;
        double curl=mode==4?.88*strength:mode==2?.54*strength:0;
        m.sculpt(m.step,curl);
        return m.boxes;
    }
}
