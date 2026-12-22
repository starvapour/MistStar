package cn.miststar;

/** Wind direction follows the shared canopy bearing, without any one creature's local flutter. */
final class SailTrim {
    static final double REQUIRED=8, LIMIT=.52;
    private SailTrim() {}
    static double bearing(long ticks) {
        double t=Math.floorMod(ticks,144000)*Math.PI/72000;
        return t*31+Math.sin(t*53)*.7;
    }
    static int course(long ticks) {
        return Math.floorMod((int)Math.round(bearing(ticks)*2/Math.PI),4);
    }
    static double gain(long ticks,float yaw) {
        double dot=Math.sin(bearing(ticks)-Math.toRadians(yaw));
        return Math.max(0,(dot-.20)/.80);
    }
    static double lift(double gain,double speed,boolean forward) {
        return forward?Math.max(0,Math.min(.014*gain,LIMIT-speed)):0;
    }
    static double record(double prior,double forward,double distanceSquared) {
        if(distanceSquared>1.44 || forward<-.01)return 0;
        return Math.min(REQUIRED,prior+Math.max(0,forward));
    }
}
