package cn.miststar;

/** An archive viewed through a link. All dimensions are in the link's unscaled local frame. */
final class RefugeForest {
    static final int OFF=0,YESTERDAY=1,TODAY=2,INSTRUMENT=3;
    static final int HOLD=20,COMPARE=100,REPORT=50;
    static final double LEFT=-.75,RIGHT=.75,BOTTOM=.015625,TOP=1.890625;
    static final double MARK_X=LEFT+135./128,MARK_Y=TOP-133./128;
    private int left;
    int begin() {
        left=HOLD;
        return YESTERDAY;
    }
    int report() {
        left=REPORT;
        return INSTRUMENT;
    }
    int advance(int state) {
        if (state==OFF || --left<=0) {
            if (state==YESTERDAY) {
                left=COMPARE;
                return TODAY;
            }
            left=0;
            return OFF;
        }
        return state;
    }

    // Intersect the gaze with the display plane, not with the front wall of the wide rift box.
    // Reject the centre (undefined yaw), a rearward ray, and the adjacent genuine columns.
    static double range(double x,double y,double z,double vx,double vy,double vz,double scale) {
        double r=Math.hypot(x,z),toward=-(x*vx+z*vz);
        if (!(scale>0 && r>.1 && toward>1.0e-5)) return -1;
        double d=r*r/toward;
        double u=d*(vx*z-vz*x)/(r*scale),v=(y+d*vy)/scale;
        return Math.abs(u-MARK_X)<=.17 && Math.abs(v-MARK_Y)<=.205?d:-1;
    }
}
