package cn.miststar;

import static java.lang.Math.*;

/** Plant, opening clasp and the three outer grains in a common space */
final class HoverSeedShape {
    static final int LIFT=80,MATURE=110,FIRST=140,PERIOD=70,LAST=FIRST+2*PERIOD,STOP=LAST+36;
    static final double UNIT=1./18;
    static int shot(int age) { return age<FIRST?-1:min(2,(age-FIRST)/PERIOD); }
    static int elapsed(int age) { return age-FIRST-PERIOD*shot(age); }
    static int dx(int slot) { return slot==0?1:0; }
    static int dz(int slot) { return slot==1?-1:slot==2?1:0; }
    static double reach(double t) { return .167+.109*t-.0009*t*t; }
    static double height(double t) { return .68+.09*t-.0045*t*t; }
    private final double age,open,bumpX,bumpZ,grainTime,cosine,sine;
    private final int slot;
    private final boolean solo,air;
    HoverSeedShape(double age,boolean launched,boolean solo) {
        this.age=age;
        this.solo=solo;
        slot=shot((int)age);
        grainTime=age-FIRST-PERIOD*slot;
        air=launched && slot>=0;
        double lift=clamp((age-LIFT)/12.,0.,1.);
        open=1-pow(1-lift,3)+.11*sin(PI*lift);
        double jolt=slot<0?0:-1.56*sin(.7*grainTime)*exp(-.157*grainTime);
        bumpX=dx(slot)*jolt;
        bumpZ=dz(slot)*jolt;
        double pitch=solo?0:atan2(.09-.009*grainTime,.109-.0018*grainTime);
        cosine=cos(pitch);
        sine=sin(pitch);
    }
    boolean visible(int g) {
        if (solo || g==9) return g==9 && (air || solo);
        if (age<MATURE) return g>=6;
        return g<3 || g<6 && g-3>slot;
    }
    void vertex(int g,double x,double y,double z,float[] p,int i) {
        if (g==9) {
            // Nose follows the glide tangent
            x=(x-8.5)/72;
            y=(y-4.25)/72;
            z=(z-8.25)/72;
            if (!solo) {
                double d=reach(grainTime)+z*cosine-y*sine;
                y=height(grainTime)+y*cosine+z*sine;
                z=dz(slot)*d-dx(slot)*x;
                x=dx(slot)*d+dz(slot)*x;
            }
        } else {
            if (g>=6) {
                // The two thread ends remain embedded while the halves separate
                double k=g==8?clamp((x-6.75)/2.5,0.,1.):g==7?1:0;
                x+=(3.3-6.7*k)*open;
                y+=8.5*k*open;
            } else if (g>0) {
                double k=g==1?(y-2)/6.5:1;
                x+=bumpX*k;
                z+=bumpZ*k;
                if (g>=2 && age<MATURE+16) y=8.5+(y-8.5)*(.36+.64*(age-MATURE)/16.);
            }
            x=(x-8)*UNIT;
            y*=UNIT;
            z=(z-8)*UNIT;
        }
        p[i]=(float)x;
        p[i+1]=(float)y;
        p[i+2]=(float)z;
    }
}
