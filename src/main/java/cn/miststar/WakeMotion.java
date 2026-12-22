package cn.miststar;

/** Shared display and observation coordinates. The historical trace is in front of the crew member (-Z). */
final class WakeMotion {
    static final int DRAW=60, POINTS=3;
    static double x(double t) {return -.434+.868*t;}
    static double z(double t) {return -.714-.078*Math.sin(6*Math.PI*t);}
    static double target(int index) {return (index+.25)/POINTS;}
    static final double MARK_HEIGHT=.125;
    static boolean aiming(double x,double y,double z,double vx,double vy,double vz) {
        double along=x*vx+y*vy+z*vz;
        return along>0 && x*x+y*y+z*z-along*along<=.125*.125;
    }
}
