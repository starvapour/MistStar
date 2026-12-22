package cn.miststar;

import static java.lang.Math.*;

/** Pure client pose; model pixels, down +Y, forward -Z. No game dependencies. */
public final class SilverCrystalVortexGeometry {
    private SilverCrystalVortexGeometry() {}
    public static final int ATLAS=256;
    public static final float UNIT=.035f, GROUND=22.79f;
    public static int color(float warmth) {
        return warmth<=0?-1:0xff000000|((int)(18+237*warmth)<<16)|((int)(14+83*warmth)<<8)|(int)(23+7*warmth);
    }
    public static float contact(float t) { return t<136 || t>=240?0:Math.min(1,(t-136)/20); }
    public static final double BRANCH_Y = 21.4, BRANCH_Z = 1.35, BRANCH_R = 1.0;
    public record P(double x, double y, double z) {
        P add(P b){return new P(x+b.x,y+b.y,z+b.z);}
        P sub(P b){return new P(x-b.x,y-b.y,z-b.z);}
        P mul(double m){return new P(m*x,m*y,m*z);}
        P cross(P b){return new P(y*b.z-z*b.y,z*b.x-x*b.z,x*b.y-y*b.x);}
        double dot(P b){return x*b.x+y*b.y+z*b.z;}
        P unit(){return mul(1/sqrt(dot(this)));}
    }
    public enum Surface { MEMBRANE, TAIL, FILAMENT, CRYSTAL, SPIRAL, RAYS, LINES, TRIANGLE, BRANCH, MIST }
    public interface Sink {
        /** One outward quad. Atlas coordinates in pixels, not normalized. */
        void quad(int part, Surface surface, P a,P b,P c,P d,P normal,
                  int u,int v,int side,boolean uvSignal,float warmth);
    }
    private static final P X=new P(1,0,0),Y=new P(0,1,0),Z=new P(0,0,1);
    private static final class Builder {
        private final Sink dst;
        private int part,u,v;
        void cloud(double x,double y,double z,double w,double h,double d,int u,int v) {
            this.u=u;this.v=v;
            block(Surface.MIST,x,y,z,w,h,d);
        }
        void cloud(double tick) {
            if (tick<0 || tick>=252)return;
            boolean band=tick>=21 && tick<63, cube=tick>=63 && tick<=95;
            double a=tick*.09;
            // Thin, outward strokes from the membrane. The face mark is a separate signal.
            if (tick<97 || tick>=226) for(int j=0;j<14;j++) {
                int side=j%2==0?-1:1;
                double f=((tick+j*19)%35)/35, size=.19+.28*sin(PI*f);
                double x=side*(1.86+f*(1.94+.83*sin(j))),y=18.4-f*2.1+.32*cos(j+a);
                double z=1.6-j*.27-7*f;
                if(tick>=226) { y=12-f*2;z=4-2.4*f;x=(1.9+3*f)*side; }
                cloud(x,y,z,size,size*.83,size*1.38,8*(j%4),0);
            }
            if (!band && !cube) return;
            double k=band?.86:.575;
            int j=0;
            for(var box:band?SilverCrystalVortexMist.BAND:SilverCrystalVortexMist.CUBE){
                double x=(box[0]+box[3]-16)*.5*k, y=(16-box[1]-box[4])*.5*k, z=(16-box[2]-box[5])*.5*k;
                double turn=cube?.28+.012*(tick-63):0;
                cloud(x*cos(turn)-z*sin(turn),18.8+y+.18*sin(a+j*.1),-11+x*sin(turn)+z*cos(turn),
                      k*(box[3]-box[0]),k*(box[4]-box[1]),k*(box[5]-box[2]),(int)box[6],(int)box[7]);
                j++;
            }
            if (band && tick>=30) for (int index=0;index<3;index++) {
                double x=-3.4+index*3.25;
                int side=index==1?1:-1;
                double y=18.8+side*(1.18+.13*cos(a));
                for(int i=0;i<5;i++)cloud(x,y+side*i*.46,-11.85,.34,.49,.34,0,0);
                for (int dir:new int[]{-1,1}) for(int n=1;n<3;n++)
                    cloud(x+.31*n*dir,y+.32*n*side,-11.85,.43,.44,.34,0,0);
            }
        }
        Builder(Sink dst){this.dst=dst;}
        void box(Surface m,P p,P x,P y,P z,float warm) {
            P[] axis={x,y,z};
            for(int i=0;i<3;i++) {
                P h=axis[i],a=axis[(i+1)%3],b=axis[(i+2)%3];
                for(int sign=-1;sign<=1;sign+=2) {
                    P o=p.add(h.mul(sign)),w=a.mul(sign);
                    int f=2*i+(sign+1)/2;
                    int tile=warm>0 ? 888+((part<75?0:3)+((part<75?74:125)-part))*6+f : part*6+f;
                    dst.quad(part,m,o.sub(w).sub(b),o.add(w).sub(b),o.add(w).add(b),
                        o.sub(w).add(b),h.unit().mul(sign),m==Surface.MIST?u:m==Surface.BRANCH?224:tile%32*8,m==Surface.MIST?v:m==Surface.BRANCH?240:tile/32*8,8,false,warm);
                }
            }
            ++part;
        }
        void block(Surface m,double x,double y,double z,double w,double h,double d) {
            box(m,new P(x,y,z),X.mul(w/2),Y.mul(h/2),Z.mul(d/2),0);
        }
        void join(Surface m,P a,P b,double w,double h,float warmth) {
            P s=b.sub(a),n=s.unit();
            P x=(abs(n.x)<.92?X:Z).cross(n).unit(),y=n.cross(x);
            box(m,a.add(b).mul(.5),x.mul(w/2),y.mul(h/2),s.mul(.5).add(n.mul(.31*min(w,h))),warmth);
        }
        void crystal(P p,double angle) {
            P r=new P(cos(angle),sin(angle),0), t=Z.cross(r);
            box(Surface.CRYSTAL,p.add(r.mul(1.36)),r.mul(.505),t.mul(.39),Z.mul(.168),0);
            P a=r.mul(.9063078).add(t.mul(.4226183)),b=Z.cross(a);
            box(Surface.CRYSTAL,p.add(r.mul(1.39)).sub(Z.mul(.156)),a.mul(.405),b.mul(.337),Z.mul(.12),0);
            box(Surface.CRYSTAL,p.add(r.mul(1.73)).sub(t.mul(.18)).sub(Z.mul(.076)),
                a.mul(.187),b.mul(.17),Z.mul(.105),0);
        }
        void mark(P p, double tick) {
            double u=(tick%240+240)%240, angle;
            Surface m;
            if(u<96) {m=Surface.SPIRAL;angle=u*PI/48;}
            else if(u<133){m=Surface.SPIRAL;angle=-7*PI*max(0,u-100)/33;}
            else if(u<157){m=Surface.RAYS;angle=0;}
            else if(u<174){m=Surface.LINES;angle=0;}
            else {m=Surface.TRIANGLE;angle=8*PI*(u-174)/66;}
            double r=.761+.057*sin(tick*.18);
            P a=new P(cos(angle)*r,sin(angle)*r,0),b=Z.cross(a);
            dst.quad(part,m,p.sub(a).sub(b),p.sub(a).add(b),p.add(a).add(b),p.add(a).sub(b),
                Z.mul(-1),(m.ordinal()-4)*16,240,16,true,0);
        }
    }
    public static void sample(double ticks,float gesture,boolean perched,float stride,boolean haze,Sink dst) {
        Builder b=new Builder(dst);
        float contact=contact(gesture);
        double a=ticks*PI/60, dy=.085*sin(2*a)+(gesture>=0 && gesture<96?.052*sin(gesture*2):0), nod=.165*sin(a)+dy;
        b.block(Surface.MEMBRANE,0,18.02+dy,.27,3.83,3.78,6.05);
        b.block(Surface.MEMBRANE,0,17.82+dy,.77,3.38,3.97,4.58);
        b.block(Surface.MEMBRANE,0,17.97+dy,-2.52,3.34,3.32,2.16);
        b.block(Surface.MEMBRANE,0,17.96+nod,-4.186,4.38,4.24,3.23);
        b.block(Surface.MEMBRANE,0,17.96+nod,-5.715,4.03,4.03,.47);
        P face=new P(0,17.96+nod,-6.027);
        for(int j=0;j<4;j++) b.crystal(face,j*PI/2);
        // Broad plume silhouette built from smooth stepped lobes, not mammalian hairs.
        double swing=gesture>=226?1.6*sin((gesture-226)*.27):1.55*sin(a);
        P[] spine={new P(0,18.25+dy,2.56),new P(.30,18.14,4.57),
            new P(.87+.19*swing,16.65,6.64),new P(1.21+.42*swing,14.36,6.63),
            new P(1.55+.72*swing,12.18,5.73),new P(1.77+.85*swing,10.77,3.82),
            new P(2.07+swing,10.54,1.8),new P(2.31+swing,11.06,.50)};
        double[] widths={1.48,2.53,3.65,4.26,3.97,2.86,1.42};
        for(int j=0;j<7;j++) b.join(Surface.TAIL,spine[j],spine[j+1],widths[j],widths[j]*.88,0);
        for(int s:new int[]{-1,1}) {
            P prev=new P(s*.72,19.41+dy,1.1);
            // Two tight helices, one on each side, resting on an external branch.
            for(int j=0;j<=33;j++) {
                double f=j*PI/6,r=1.12;
                P q=new P(s*(.77+j*.122),BRANCH_Y-r*cos(f),BRANCH_Z+r*sin(f));
                if (!perched) {
                    double t=(j+1)/34., wave=sin(ticks*.46+s*PI/2);
                    q=new P(s*(.74+1.39*t+1.53*sin(PI*t)+.82*sin(4*PI*t)*sin(PI*t)),
                            19.41+3.206*sin(t*PI*.5)+.44*sin(t*PI*4)*sin(PI*t)-.63*t*t*stride*max(0,s*wave),
                            1.1+2.16*t+sin(PI*t)*cos(4*PI*t)+stride*t*wave);
                }
                b.join(Surface.FILAMENT,prev,q,.281-.002*j,.286-.002*j,0); prev=q;
            }
            prev=new P(s*1.65,18.33+dy,-1.85);
            for(int j=1;j<=17;j++) {
                double u=j/17., bulge=sin(PI*u),relax=1-contact;
                double x=(1-u)*1.65+u*(.012+relax*(1.59+.54*sin(a)))+bulge*(2.46+.34*sin(a*2+u*6));
                P q=new P(s*x,18.33+dy+3.52*u+.57*sin(2*PI*u+a*s)*bulge-.60*relax*u*sin(s*a),-1.85-5.17*u-1.13*bulge);
                if (gesture>=0 && gesture<96 && s==1)
                    q=q.add(new P(.62*sin(gesture*.45)*u,-2.36*u,-2.64*u));
                if (!perched && gesture<0)
                    q=new P(q.x,18.33+4.340*u+.37*sin(2*PI*u)*bulge-.53*u*stride*max(0,-sin(ticks*.46+s*PI/2)),
                            -1.85-2.05*u-1.6*bulge+stride*u*sin(ticks*.46+s*PI/2));
                double width=.336-.184*u;
                float warmth=contact<.999f?0:(float)max(0,(u-.83)/.17)*min(1,(gesture-156)/10);
                b.join(Surface.FILAMENT,prev,q,width,width,warmth); prev=q;
            }
        }
        if (perched) {
            // A twig, resting on the sampled wood surface. No airborne support in the ground pose.
            b.block(Surface.BRANCH,0,BRANCH_Y,BRANCH_Z,11.3,1.47,1.47);
            b.block(Surface.BRANCH,0,22.35,BRANCH_Z,1.1,.88,1.22);
        }
        b.mark(new P(0,17.96+nod,-5.964),gesture>=0 && gesture<240?gesture:0);
        if (haze) b.cloud(gesture);
    }
}
