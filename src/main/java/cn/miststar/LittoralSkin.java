package cn.miststar;

import static java.lang.Math.*;

final class LittoralSkin {
    static final int STEPS=24;
    private static final double[] STILL={0,.21,.38,.54,.70,.88,1.04,1.19,1.29,1.34,1.28,1.12,.78,.40,0};
    private static final double[] LEVEL={.897,.895,.894,.891,.886,.877,.86,.832,.79,.63,.35,.19,.108,.066,.048};
    private static final double[] OPEN={0,.23,.34,.35,.41,.42,.47,.72,1,1.26,1.22,1.07,.77,.4,0};
    private static final double[] HEIGHT={1,.995,.93,.71,.695,.48,.427,.407,.354,.292,.202,.134,.086,.052,.032};
    private static final double[] REACH={1,1,1,.98,.96,.87,.7,.48,.23,.075,0,0,0,0,0};
    static final int RINGS=STILL.length;
    static void sample(float[] v,double ticks,double rise,double x,double y,double z) {
        double t=ticks*.074;
        double top=clamp(y,1.13,2.35);
        for (int i=0;i<RINGS;i++) {
            double k=REACH[i]*rise;
            double base=STILL[i]+(OPEN[i]-STILL[i])*rise;
            double h=LEVEL[i]+(top*HEIGHT[i]-LEVEL[i])*rise;
            for(int j=0;j<STEPS;j++) {
                // Six samples on each face. Keep the gel's surface ripple but turn the rim at block corners.
                int side=j/6;
                double along=(j%6-3)/3.;
                double dx=switch (side) { case 0->1; case 1->-along; case 2->-1; default->along; };
                double dz=switch (side) { case 0->along; case 1->1; case 2->-along; default->-1; };
                double a=2*PI*(j-3)/STEPS;
                double corner=1-.091*pow(along,4);
                double r=base*(1+.027*cos(3*a+t*.81+i*.09)+.012*cos(5*a-t*.67));
                int at=(i*STEPS+j)*3;
                v[at]=(float)(x*k+r*dx*corner);
                v[at+1]=(float)(h+base*(.009*sin(2*a+t+i*.19)+.006*cos(a-t)));
                v[at+2]=(float)(z*k+r*dz*corner*.963);
            }
        }
    }
    static int index(int r,int c) { return (r*STEPS+c%STEPS)*3; }
}
